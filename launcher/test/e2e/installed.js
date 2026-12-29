'use strict';

/*
 * Windows 에 설치한 런처처럼 켜는 장치. run.js 가 `electron -r test/e2e/installed.js .` 로 main.js 보다 먼저 읽게 한다.
 *
 * 바로 실행과 자동 업데이트는 설치한 Windows 런처에만 있어서 CI(리눅스)에서 그냥 켜면 볼 수 없다. 그래서 main.js 에게만 Windows 로 보이게 하고
 * (경로 규칙처럼 실제 운영체제를 따라야 하는 다른 모듈은 그대로), electron-updater 와 로그인 서버와 OS 보안 저장소를 가짜로 바꾼다.
 * 로그인 창은 진짜고 그 안의 Microsoft 페이지만 가짜다. 그 밖의 서버는 모두 끊긴 것으로 답한다.
 * 계정은 둘(people)이다. player 는 옛 앱(OLD_MSA)으로, alex 는 우리 앱으로 로그인했고, player 의 로그인은 CAFETERIA_E2E_LOGIN 이 'expired' 면 만료돼 있다.
 * 실행 파일 옆에 언인스톨러가 있다고 답해서 설치 파일(Setup.exe)로 설치한 런처처럼 스스로 설치까지 하게 한다.
 * 새 버전 확인은 새 버전이 없다고 답한다. CAFETERIA_E2E_UPDATE 에 버전을 주면 그 버전을 찾아서 다 받았다고 답한다.
 *
 * 일어난 일의 이름을 차례대로 globalThis.e2eLog 에 적는다:
 * window(런처 창이 보임), state(첫 화면의 상태를 줌), electron-updater(읽음), check(새 버전 확인), refresh:계정(로그인 갱신),
 * quitAndInstall(받아 둔 새 버전을 설치하려고 런처를 끄려 함. 가짜라서 끄지는 않는다).
 * globalThis.e2eLoginError 에 오류 코드를 적어 두면 다음에 연 로그인 창 하나가 그 오류로 끝난다.
 */
const { app, ipcMain, safeStorage } = require('electron');
const crypto = require('node:crypto');
const { EventEmitter } = require('node:events');
const fs = require('node:fs');
const Module = require('node:module');
const path = require('node:path');

const launcherDir = path.join(__dirname, '..', '..');
const mainFile = path.join(launcherDir, 'src', 'main', 'main.js');
const { MSA, OLD_MSA } = require(path.join(launcherDir, 'src', 'main', 'constants.js'));
const log = [];
globalThis.e2eLog = log;

const define = (target, values) => {
  for (const [name, value] of Object.entries(values)) {
    Object.defineProperty(target, name, { value });
  }
};

// 스택의 첫 줄은 글, 둘째 줄은 이 getter, 셋째 줄이 값을 읽은 곳이다.
const { platform } = process;
Object.defineProperty(process, 'platform', { get: () => (new Error().stack.split('\n')[2].includes(mainFile) ? 'win32' : platform) });
define(process, { resourcesPath: path.join(launcherDir, 'resources') });
define(app, { isPackaged: true });
define(safeStorage, {
  isEncryptionAvailable: () => true,
  encryptString: (text) => Buffer.from(text),
  decryptString: (data) => data.toString(),
});

// main.js 의 createUpdateManager 는 실행 파일 옆의 언인스톨러로 설치 파일로 설치한 런처인지 본다. 앱 이름은 그때 읽는다.
const { existsSync } = fs;
fs.existsSync = (target) => target === path.join(path.dirname(process.execPath), `Uninstall ${app.getName()}.exe`) || existsSync(target);

app.once('browser-window-created', (_event, window) => window.once('show', () => log.push('window')));

const { handle } = ipcMain;
ipcMain.handle = (channel, handler) =>
  handle.call(ipcMain, channel, async (...args) => {
    const answer = await handler(...args);

    if (channel === 'state:get' && !log.includes('state')) {
      log.push('state');
    }

    return answer;
  });

const autoUpdater = Object.assign(new EventEmitter(), {
  checkForUpdates: async () => {
    log.push('check');
    const version = process.env.CAFETERIA_E2E_UPDATE;

    if (version) {
      autoUpdater.emit('update-available', { version });
      autoUpdater.emit('update-downloaded', { version });
    } else {
      autoUpdater.emit('update-not-available', { version: app.getVersion() });
    }
  },
  quitAndInstall: () => log.push('quitAndInstall'),
});
const load = Module._load;
Module._load = function (request, ...rest) {
  if (request !== 'electron-updater') {
    return load.call(this, request, ...rest);
  }

  log.push('electron-updater');
  return { autoUpdater };
};

/** 계정들. 토큰과 코드는 모두 '계정-무엇' 이라서, 로그인 서버들은 받은 것에 적힌 계정으로 답한다. 스킨 탭에는 망토 이름으로 누구의 것인지 보인다. */
const person = (id, name) => ({ id, name, capes: [{ id: `${id}-cape`, state: 'INACTIVE', url: 'http://textures.minecraft.net/texture/cape', alias: `${name} 망토` }] });
const people = { player: person('e2e', 'E2E_Player'), alex: person('e2e-alex', 'E2E_Alex_2345678') };
/** 로그인 창이 마지막으로 연 주소의 code_challenge. */
let challenge = null;
/** Microsoft 의 토큰 주소 하나. 진짜처럼 그 앱(app)으로 로그인한 계정(owner)의 것만 받고, 로그인 창의 코드는 검증값이 맞아야 받는다. */
const microsoft = (owner, app) => (who, _url, sent) => {
  const form = new URLSearchParams(sent);
  let ok = who === owner && form.get('client_id') === app.clientId;

  if (form.get('grant_type') === 'refresh_token') {
    log.push(`refresh:${who}`);
    ok &&= !(who === 'player' && process.env.CAFETERIA_E2E_LOGIN === 'expired');
  } else {
    ok &&= crypto.createHash('sha256').update(String(form.get('code_verifier'))).digest('base64url') === challenge;
  }

  return ok ? [200, { access_token: `${who}-microsoft`, refresh_token: `${who}-next` }] : [400, { error: 'invalid_grant' }];
};
/** 로그인 서버의 답: 호스트 → [상태 코드, 본문]. who 는 계정, sent 는 받은 본문. */
const logins = {
  'login.live.com': microsoft('player', OLD_MSA),
  'login.microsoftonline.com': microsoft('alex', MSA),
  'user.auth.xboxlive.com': (who) => [200, { Token: `${who}-xbox`, DisplayClaims: { xui: [{ uhs: 'uhs' }] } }],
  'xsts.auth.xboxlive.com': (who) => [200, { Token: `${who}-xsts` }],
  'api.minecraftservices.com': (who, url) => (url.pathname === '/minecraft/profile' ? [200, people[who]] : [200, { access_token: `${who}-minecraft`, expires_in: 86_400 }]),
};
const http = require(path.join(launcherDir, 'src', 'main', 'http.js'));
http.setFetch(async (address, { body, headers }) => {
  const url = new URL(address);

  if (!logins[url.hostname]) {
    throw new Error('끊김');
  }

  const sent = String(body || '');

  // 진짜 로그인은 창이 닫힌 뒤 서버 다섯 곳에 차례로 묻느라 몇 초 걸린다.
  if (sent.includes('grant_type=authorization_code')) {
    await new Promise((resolve) => setTimeout(resolve, 500));
  }

  const who = Object.keys(people).find((name) => `${sent} ${headers.Authorization}`.includes(`${name}-`));
  const [status, answer] = logins[url.hostname](who, url, sent);
  return Response.json(answer, { status });
});
// 로그인 창이 여는 Microsoft 페이지. 사람이 alex 로 로그인을 마친 것처럼 곧바로 돌아올 주소로 간다. 디스크에 남지 않는 세션은 로그인 창의 것뿐이다.
// 돌아올 주소로는 서버가 보낼 수도(302) 페이지의 스크립트가 보낼 수도 있어서, 로그인은 앞의 것으로, 오류는 뒤의 것으로 본다.
app.on('session-created', (created) => {
  if (!created.isPersistent()) {
    created.protocol.handle('https', ({ url }) => {
      const asked = new URL(url).searchParams;
      challenge = asked.get('code_challenge');
      const { e2eLoginError } = globalThis;
      globalThis.e2eLoginError = null;

      if (e2eLoginError) {
        return new Response(`<script>location.href = ${JSON.stringify(`${asked.get('redirect_uri')}?error=${e2eLoginError}`)}</script>`, { headers: { 'content-type': 'text/html' } });
      }

      return new Response(null, { status: 302, headers: { location: `${asked.get('redirect_uri')}?code=alex-code` } });
    });
  }
});
// 로그인 창이 닫히면 런처 창이 포커스를 받아 상태를 다시 받는다 (로그인이 끝나기 전이라 앞 계정이 든 상태다). CI 의 가상 화면에는 창 관리자가 없어서 알려 준다.
const loginWindow = require(path.join(launcherDir, 'src', 'main', 'login-window.js'));
const { openLoginWindow } = loginWindow;
loginWindow.openLoginWindow = async ({ parent }) => {
  const login = await openLoginWindow({ parent });
  await parent.webContents.executeJavaScript("window.dispatchEvent(new Event('focus'))");
  return login;
};
// main.js 가 진짜 네트워크(net.fetch)로 바꿔 끼우지 못하게 한다.
http.setFetch = () => {};
