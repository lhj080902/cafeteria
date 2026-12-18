'use strict';

/*
 * Windows 에 설치한 런처처럼 켜는 장치. run.js 가 `electron -r test/e2e/installed.js .` 로 main.js 보다 먼저 읽게 한다.
 *
 * 바로 실행과 자동 업데이트는 설치한 Windows 런처에만 있어서 CI(리눅스)에서 그냥 켜면 볼 수 없다. 그래서 main.js 에게만 Windows 로 보이게 하고
 * (경로 규칙처럼 실제 운영체제를 따라야 하는 다른 모듈은 그대로), electron-updater 와 로그인 서버와 OS 보안 저장소를 가짜로 바꾼다.
 * 그 밖의 서버는 모두 끊긴 것으로 답한다. 로그인 갱신은 CAFETERIA_E2E_LOGIN 이 'expired' 면 만료, 아니면 성공이다.
 * 실행 파일 옆에 언인스톨러가 있다고 답해서 설치 파일(Setup.exe)로 설치한 런처처럼 스스로 설치까지 하게 한다.
 * 새 버전 확인은 새 버전이 없다고 답한다. CAFETERIA_E2E_UPDATE 에 버전을 주면 그 버전을 찾아서 다 받았다고 답한다.
 *
 * 일어난 일의 이름을 차례대로 globalThis.e2eLog 에 적는다:
 * window(런처 창이 보임), state(첫 화면의 상태를 줌), electron-updater(읽음), check(새 버전 확인), refresh(로그인 갱신),
 * quitAndInstall(받아 둔 새 버전을 설치하려고 런처를 끄려 함. 가짜라서 끄지는 않는다).
 */
const { app, ipcMain, safeStorage } = require('electron');
const { EventEmitter } = require('node:events');
const fs = require('node:fs');
const Module = require('node:module');
const path = require('node:path');

const launcherDir = path.join(__dirname, '..', '..');
const mainFile = path.join(launcherDir, 'src', 'main', 'main.js');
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

/** 로그인 서버의 답: 호스트 → [상태 코드, 본문]. */
const logins = {
  'login.live.com': () => {
    log.push('refresh');
    return process.env.CAFETERIA_E2E_LOGIN === 'expired' ? [400, { error: 'invalid_grant' }] : [200, { access_token: 'microsoft', refresh_token: 'next' }];
  },
  'user.auth.xboxlive.com': () => [200, { Token: 'xbox', DisplayClaims: { xui: [{ uhs: 'uhs' }] } }],
  'xsts.auth.xboxlive.com': () => [200, { Token: 'xsts' }],
  'api.minecraftservices.com': (url) =>
    url.pathname === '/minecraft/profile' ? [200, { id: 'e2e', name: 'E2E_Player' }] : [200, { access_token: 'minecraft', expires_in: 86_400 }],
};
const http = require(path.join(launcherDir, 'src', 'main', 'http.js'));
http.setFetch(async (address) => {
  const url = new URL(address);

  if (!logins[url.hostname]) {
    throw new Error('끊김');
  }

  const [status, body] = logins[url.hostname](url);
  return Response.json(body, { status });
});
// main.js 가 진짜 네트워크(net.fetch)로 바꿔 끼우지 못하게 한다.
http.setFetch = () => {};
