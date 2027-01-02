'use strict';

/*
 * 런처를 실제로 띄워서 주요 흐름을 처음부터 끝까지 확인하는 테스트.
 *
 *   node test/e2e/run.js            (화면이 없는 환경: xvfb-run -a node test/e2e/run.js)
 *
 * - Playwright 가 설치돼 있어야 한다 (런처 실행에는 필요 없는 개발용 도구).
 * - 진짜 .minecraft 는 건드리지 않고 임시 폴더에 가짜 공식 런처 환경을 만들어 쓴다.
 * - Modrinth 와 Fabric 서버에는 실제로 접속한다.
 * - 운영체제 대화상자(파일 고르기, 저장할 곳 고르기, 확인)는 누를 수 없어서, 메인 프로세스의 dialog 함수를 바꿔치기해 정해 둔 답을 돌려주게 한다.
 * - 휴지통(shell.trashItem)도 바꿔치기한다 (CI 의 리눅스에는 휴지통이 없을 수 있다). 휴지통으로 보낸 경로를 적어 두고, 파일(모드)은 치운다.
 *   폴더(프로필 지우기)는 적어 두기만 하고, 그 폴더가 맞는지 확인한 뒤 테스트가 지운다.
 * - 스크린샷은 test/e2e/output 에 저장된다.
 */
const assert = require('node:assert/strict');
const crypto = require('node:crypto');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const zlib = require('node:zlib');
const { _electron: electron } = require('playwright');

const launcherDir = path.join(__dirname, '..', '..');
/** 버전마다의 고정값 (옵티파인 파일 이름 등), 로그인에 쓰는 우리 앱 */
const { MSA, VERSIONS } = require(path.join(launcherDir, 'src', 'main', 'constants'));
const outputDir = path.join(__dirname, 'output');
const root = fs.mkdtempSync(path.join(os.tmpdir(), 'cafeteria-e2e-'));
const minecraftDir = path.join(root, '.minecraft');
const gameDir = path.join(root, '.cafeteria');
/** 처음 켤 때 옛 구조의 게임 폴더가 옮겨지는 첫 프로필의 폴더. 모드·설정·스크린샷은 여기에 있다. */
const profileDir = path.join(gameDir, 'profiles', '1.21.4-fabric');
const userDataDir = path.join(root, 'user-data');
const launchedMarker = path.join(root, 'official-launcher-started');
const profilesFile = path.join(minecraftDir, 'launcher_profiles.json');
const settingsFile = path.join(userDataDir, 'settings.json');
const modsDir = path.join(profileDir, 'mods');
/** 게임 안 Cafeteria 설정 파일 (게임이 저장하는 것). 설정 공유와 프로필이 읽고 쓴다. */
const clientSettingsFile = path.join(profileDir, 'config', 'cafeteria.json');
/** 설정을 바꾸기 전의 상태를 남기는 곳 (설정 되돌리기). 백업마다 폴더 하나, 파일은 그 안의 files/ 에 있다. */
const backupsDir = path.join(profileDir, '.cafeteria-backups');
/** 가장 새 백업에 남은 그 설정 파일의 내용 (JSON). */
const latestBackedUpSettings = () => {
  const latest = fs.readdirSync(backupsDir).sort().pop();
  return JSON.parse(fs.readFileSync(path.join(backupsDir, latest, 'files', 'config', 'cafeteria.json'), 'utf8'));
};
/** 내보낸 설정 파일과 프로필 파일을 두는 곳 */
const shareDir = path.join(root, 'shared');
/**
 * 1.x 의 구조로 게임 폴더에 넣어 두는 파일. 처음 켤 때 첫 프로필 폴더로 옮겨져야 한다.
 * options.txt 는 프로필끼리 클라이언트 설정 가져오기의 원본이 된다 (조작키 두 줄과 다른 설정 한 줄). 다른 클라이언트 설정 가져오기 검사 전에 치운다.
 */
const legacyGameFiles = {
  'saves/E2E 월드/level.dat': 'level',
  'logs/latest.log': 'log',
  'options.txt': 'mouseSensitivity:0.5\nkey_key.attack:key.mouse.left\nkey_key.use:key.mouse.right\n',
};

/** 게임이 저장해 둔 것처럼 넣어 둘 Cafeteria 설정과, 그것과 구별되는 다른 설정 */
const clientSettings = { modules: { zoom: { enabled: true, settings: { zoom_factor: 6 } }, fps: { enabled: false, x: 4, y: 8 }, fullbright: { enabled: true } } };
const otherClientSettings = { modules: { zoom: { enabled: false, settings: { zoom_factor: 3 } } } };
/** 매크로에 문구를 적어 둔 Cafeteria 설정 (게임이 저장하는 모양). 이 설정을 내보내려 하면 매크로 안내가 나온다. */
const macroClientSettings = {
  modules: { ...clientSettings.modules, macro: { enabled: true, settings: {}, macros: [{ key: 71, modifiers: 0, text: '' }, { key: 72, modifiers: 0, text: '/login e2e-password' }] } },
};
/** 매크로 안내 (설정 창의 Cafeteria 설정 내보내기 옆, 모드팩 내보내기 창) */
const macroNoticeText = '매크로 문구도 함께 저장됩니다. 비밀번호가 들어 있지 않은지 확인하세요.';

// E2E 의 프로필은 1.21.4 Fabric 이라 그 버전의 jar 를 고른다 (resources/mods 에는 다섯 버전의 jar 가 있다).
const bundledMod = fs.readdirSync(path.join(launcherDir, 'resources', 'mods')).find((name) => /^cafeteria-client-.*\+1\.21\.4\.jar$/.test(name));
/** 직접 넣은 모드 검사에 쓸 실제 모드 파일 (없으면 그 검사는 건너뛴다) */
const realModJar = process.env.CAFETERIA_E2E_REAL_MOD;
/** 1.21.4 Fabric 프로필을 처음 플레이하면 런처가 넣는 성능 모드의 파일: 모드 id → 파일 이름 */
const performanceFiles = Object.fromEntries(
  Object.entries(require(path.join(launcherDir, 'src', 'main', 'performance-mods.json')).files['1.21.4']).map(([modId, { fileName }]) => [modId, fileName]),
);

const readJson = (file) => JSON.parse(fs.readFileSync(file, 'utf8'));
const cafeteriaProfile = () => readJson(profilesFile).profiles['cafeteria-client'];
const sha1 = (data) => crypto.createHash('sha1').update(data).digest('hex');

/** PNG 의 CRC32 표 */
const CRC_TABLE = Array.from({ length: 256 }, (_, index) => {
  let value = index;

  for (let bit = 0; bit < 8; bit++) {
    value = value & 1 ? 0xedb88320 ^ (value >>> 1) : value >>> 1;
  }

  return value >>> 0;
});

function crc32(buffer) {
  let crc = 0xffffffff;

  for (const byte of buffer) {
    crc = CRC_TABLE[(crc ^ byte) & 0xff] ^ (crc >>> 8);
  }

  return (crc ^ 0xffffffff) >>> 0;
}

function pngChunk(type, data) {
  const length = Buffer.alloc(4);
  length.writeUInt32BE(data.length);
  const body = Buffer.concat([Buffer.from(type, 'ascii'), data]);
  const crc = Buffer.alloc(4);
  crc.writeUInt32BE(crc32(body));
  return Buffer.concat([length, body, crc]);
}

/** 스킨 검사에 쓸 PNG(8비트 RGBA)를 만든다. pixel(x, y) 는 [r, g, b, a] (0~255). */
function encodePng(width, height, pixel) {
  const header = Buffer.alloc(13);
  header.writeUInt32BE(width, 0);
  header.writeUInt32BE(height, 4);
  header[8] = 8;
  header[9] = 6;
  // 줄마다 맨 앞 1바이트는 필터 종류(0: 없음)다.
  const rows = Buffer.alloc(height * (1 + width * 4));

  for (let y = 0; y < height; y++) {
    for (let x = 0; x < width; x++) {
      Buffer.from(pixel(x, y)).copy(rows, y * (1 + width * 4) + 1 + x * 4);
    }
  }

  return Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    pngChunk('IHDR', header),
    pngChunk('IDAT', zlib.deflateSync(rows)),
    pngChunk('IEND', Buffer.alloc(0)),
  ]);
}

/**
 * 게임 폴더에서 프로필과 설정 공유가 바꿀 수 있는 것들의 지금 모습: mods 폴더의 파일 이름 → 내용의 sha1, Cafeteria 설정과 남아 있는 설정 백업의 이름.
 * 바뀐 것이 없는지 비교할 때 쓴다. (모드 출처 기록 cafeteria-mods.json 은 런처가 뒤에서 채우기도 해서 넣지 않는다.)
 */
function gameFilesNow() {
  return {
    mods: Object.fromEntries(fs.readdirSync(modsDir).sort().map((name) => [name, sha1(fs.readFileSync(path.join(modsDir, name)))])),
    settings: fs.existsSync(clientSettingsFile) ? fs.readFileSync(clientSettingsFile, 'utf8') : null,
    backups: fs.existsSync(backupsDir) ? fs.readdirSync(backupsDir).sort() : [],
  };
}

function prepareFakeComputer() {
  fs.mkdirSync(minecraftDir, { recursive: true });
  fs.mkdirSync(userDataDir, { recursive: true });
  fs.mkdirSync(shareDir, { recursive: true });
  // 이전 실행의 스크린샷이 섞이지 않게 비우고 시작한다.
  fs.rmSync(outputDir, { recursive: true, force: true });
  fs.mkdirSync(outputDir, { recursive: true });
  fs.writeFileSync(profilesFile, JSON.stringify({ profiles: { vanilla: { name: '', type: 'latest-release', lastVersionId: 'latest-release' } }, settings: {} }));

  // 다른 클라이언트에서 쓰던 설정 (설정 가져오기 검사용)
  const oldFiles = {
    'options.txt': 'mouseSensitivity:0.31\nkey_key.attack:key.mouse.left\n',
    'servers.dat': 'server list',
    'config/xaero/minimap/client.cfg': 'current_profile = default\n',
    'config/xaerohud.txt': 'hud',
    'xaero/minimap/Multiplayer_example/waypoints.txt': 'waypoint:base',
    'resourcepacks/pvp.zip': 'pack',
  };

  for (const [relative, content] of Object.entries(oldFiles)) {
    fs.mkdirSync(path.dirname(path.join(minecraftDir, relative)), { recursive: true });
    fs.writeFileSync(path.join(minecraftDir, relative), content);
  }

  // 1.x 가 쓰던 구조의 게임 폴더 (프로필 없이 게임 폴더 바로 아래에 월드·로그). 처음 켜면 첫 프로필 폴더로 옮겨진다.
  for (const [relative, content] of Object.entries(legacyGameFiles)) {
    fs.mkdirSync(path.dirname(path.join(gameDir, relative)), { recursive: true });
    fs.writeFileSync(path.join(gameDir, relative), content);
  }

  // "공식 런처" 역할을 하는 가짜 프로그램: 실행되면 표시 파일을 남긴다.
  const fakeLauncher = path.join(root, 'fake-official-launcher.sh');
  fs.writeFileSync(fakeLauncher, `#!/bin/sh\necho started > "${launchedMarker}"\n`, { mode: 0o755 });
  fs.writeFileSync(settingsFile, JSON.stringify({ launcherPath: fakeLauncher }));
}

async function main() {
  prepareFakeComputer();

  // CAFETERIA_E2E_EXECUTABLE 을 주면 빌드된(패키징된) 런처 실행 파일을 대상으로 같은 검사를 한다.
  const packaged = process.env.CAFETERIA_E2E_EXECUTABLE;
  /**
   * 런처를 켠다. 맨 끝에서 몇 번 더 켠다 (고른 프로필의 폴더를 찾을 수 없을 때, Windows 에 설치한 런처일 때).
   * env 는 바꿀 환경 변수, preload 는 런처보다 먼저 읽을 파일 (installed.js).
   */
  const launch = ({ env = {}, preload = null } = {}) =>
    electron.launch({
      // 기본은 런처 폴더에 설치된 Electron 으로 소스를 바로 실행한다 (require('electron') 은 실행 파일 경로를 돌려준다).
      executablePath: packaged || require('electron'),
      cwd: launcherDir,
      // --no-sandbox 는 컨테이너에서 root 로 돌릴 때만 필요한 옵션. 일반 PC에서는 없어도 된다.
      args: [...(process.getuid && process.getuid() === 0 ? ['--no-sandbox'] : []), ...(preload ? ['-r', preload] : []), ...(packaged ? [] : ['.'])],
      // CAFETERIA_DATA_DIR 은 바로 실행(Windows)에서만 쓰이지만, 어디서 돌려도 진짜 게임 폴더를 보지 않게 같이 임시 폴더로 돌린다.
      env: {
        ...process.env,
        CAFETERIA_MINECRAFT_DIR: minecraftDir,
        CAFETERIA_GAME_DIR: gameDir,
        CAFETERIA_DATA_DIR: path.join(root, 'data'),
        CAFETERIA_USER_DATA: userDataDir,
        ...env,
      },
    });
  const app = await launch();
  const page = await app.firstWindow();
  const consoleErrors = [];
  // 화면의 물음(window.confirm)에는 기본으로 "확인"한다. dismissNextDialog 를 켜 두면 다음 한 번만 "취소"한다.
  // 닫기를 멈추는 beforeunload 도 Playwright 에 물음으로 온다. 실제 런처(Electron 은 묻지 않고 멈춘다)처럼 머무르기로 답하고,
  // Electron 이 이미 답해서 Playwright 가 답할 물음이 없다는 오류가 나면 넘긴다. dismissNextDialog 는 쓰지 않는다.
  let dismissNextDialog = false;
  /** 다음 물음에 "확인"하기 전에 할 일 (물음이 떠 있는 동안 다른 창에서 한 일). 그 창의 화면은 물음에 답할 때까지 멈춰 있다. */
  let whileAsked = null;
  /**
   * 런처 창과 페이지 창(스크린샷·패치노트·설정)의 화면 오류를 모으고 물음에 답한다. 움직임은 끈 채(reduce) 돌린다:
   * 기다리는 시간이 늘지 않고 스크린샷이 움직이는 중에 찍히지 않는다. 움직임은 "움직임" 검사만 켜서 잰다.
   */
  const watchWindow = async (target) => {
    target.on('console', (message) => {
      if (message.type() === 'error') {
        consoleErrors.push(message.text());
      }
    });
    target.on('pageerror', (error) => consoleErrors.push(String(error)));
    target.on('dialog', async (dialog) => {
      if (dialog.type() === 'beforeunload') {
        return dialog.dismiss().catch(() => {});
      }

      if (dismissNextDialog) {
        dismissNextDialog = false;
        return dialog.dismiss().catch(() => {});
      }

      const first = whileAsked;
      whileAsked = null;
      await first?.();
      return dialog.accept();
    });
    await target.emulateMedia({ reducedMotion: 'reduce' });
  };
  await watchWindow(page);

  // 운영체제 대화상자는 Playwright 가 누를 수 없다. 메인 프로세스의 dialog 함수를 바꿔치기해서, 정해 둔 답을 돌려주고 불린 것을 적어 두게 한다.
  await app.evaluate(({ dialog, shell }) => {
    // 휴지통으로 보내는 대신 보낸 경로를 적어 두고(takeTrashed) 파일은 치운다. 폴더는 테스트가 확인한 뒤 지운다.
    const { rmSync, statSync } = process.getBuiltinModule('node:fs');
    globalThis.e2eTrashed = [];
    shell.trashItem = async (target) => {
      if (statSync(target).isFile()) {
        rmSync(target);
      }

      globalThis.e2eTrashed.push(target);
    };
    // 폴더를 여는 대신 그 경로를 적어 둔다 (takeOpened).
    globalThis.e2eOpened = [];
    shell.openPath = async (target) => {
      globalThis.e2eOpened.push(target);
      return '';
    };
    const fake = { save: null, open: null, message: null, hold: null, calls: [] };
    const realMessageBox = dialog.showMessageBox;
    globalThis.e2eDialogs = fake;
    dialog.showSaveDialog = async (_window, options) => {
      fake.calls.push({ kind: 'save', title: options.title, defaultPath: options.defaultPath });
      return fake.save ? { canceled: false, filePath: fake.save } : { canceled: true, filePath: '' };
    };
    dialog.showOpenDialog = async (_window, options) => {
      // 파일 종류 목록(오른쪽 아래)이 있는 대화상자는 그 이름들도 적어 둔다.
      fake.calls.push({ kind: 'open', title: options.title, ...(options.filters ? { filters: options.filters.map((filter) => filter.name) } : {}) });
      // holdDialogs 로 잡아 두었으면 releaseDialogs 를 부를 때까지 답하지 않는다.
      await fake.hold;
      return fake.open ? { canceled: false, filePaths: [fake.open] } : { canceled: true, filePaths: [] };
    };
    // Electron 은 화면의 window.confirm 도 이 함수로 띄운다. 그쪽은 Playwright 가 받아서 답하므로(page.on('dialog')),
    // 답을 정해 두지 않은 동안에는 원래 함수에 맡긴다.
    dialog.showMessageBox = async (...args) => {
      if (fake.message === null) {
        return realMessageBox.apply(dialog, args);
      }

      fake.calls.push({ kind: 'message', message: args[args.length - 1].message });
      return { response: fake.message };
    };
  });
  /**
   * 대화상자가 돌려줄 답을 정한다: save(저장할 파일), open(열 파일), message(확인 상자에서 누를 버튼의 번호).
   * save 와 open 은 null 이면 취소한 것이 되고, message 는 null 이면 바꿔치기하지 않는다.
   */
  const answerDialogs = (answers) =>
    app.evaluate((_electron, next) => {
      Object.assign(globalThis.e2eDialogs, next);
    }, answers);
  /** 지금까지 뜬 대화상자의 기록을 꺼내고 비운다. */
  const takeDialogCalls = () => app.evaluate(() => globalThis.e2eDialogs.calls.splice(0));
  /** 지금까지 휴지통으로 보낸 경로를 꺼내고 비운다. */
  const takeTrashed = () => app.evaluate(() => globalThis.e2eTrashed.splice(0));
  /** 지금까지 연 폴더의 경로를 꺼내고 비운다. 아직 하나도 없으면 잠깐 기다린다. */
  const takeOpened = () =>
    app.evaluate(async () => {
      for (let tries = 0; tries < 100 && globalThis.e2eOpened.length === 0; tries += 1) {
        await new Promise((resolve) => setTimeout(resolve, 50));
      }

      return globalThis.e2eOpened.splice(0);
    });
  /** 다음 열기 대화상자가 releaseDialogs 를 부를 때까지 답하지 않게 한다 (창이 메인의 답을 기다리는 동안의 화면을 보려고). */
  const holdDialogs = () =>
    app.evaluate(() => {
      globalThis.e2eDialogs.hold = new Promise((resolve) => {
        globalThis.e2eDialogs.release = resolve;
      });
    });
  /** 잡아 둔 열기 대화상자가 답하게 한다. */
  const releaseDialogs = () =>
    app.evaluate(() => {
      globalThis.e2eDialogs.release();
      globalThis.e2eDialogs.hold = null;
    });
  /**
   * 창(기본은 런처 창)의 크기를 바꾸고 화면이 그 크기가 될 때까지 기다린다. 테두리가 없는 창이라 창의 크기가 곧 화면의 크기다.
   * 창은 주소의 page 값으로 찾는다 (런처 창은 page 가 없다).
   */
  const resizeWindow = async (width, height, target = page) => {
    const name = await target.evaluate(() => new URLSearchParams(location.search).get('page'));
    await app.evaluate(
      ({ BrowserWindow }, [size, pageName]) =>
        BrowserWindow.getAllWindows()
          .find((win) => new URL(win.webContents.getURL()).searchParams.get('page') === pageName)
          .setContentSize(...size),
      [[width, height], name],
    );
    await target.waitForFunction(([w, h]) => window.innerWidth === w && window.innerHeight === h, [width, height]);
  };

  let step = 0;
  /**
   * 아래 도우미(shot, text, waitForText, toastGone, setSlider, sectionInView)가 다루는 창. 처음은 런처 창이고,
   * 페이지 창을 검사하는 동안은 그 창이다 (openPage 가 바꾸고 closePageWindow 가 런처 창으로 되돌린다).
   */
  let ui = page;
  const shot = async (name) => {
    step += 1;
    await ui.screenshot({ path: path.join(outputDir, `${String(step).padStart(2, '0')}-${name}.png`) });
  };
  const text = (selector) => ui.locator(selector).innerText();
  const waitForText = (selector, expected) => ui.locator(selector, { hasText: expected }).first().waitFor({ timeout: 60_000 });
  const nav = (view) => page.locator(`.nav-item[data-view="${view}"]`).click();
  /** 알림이 사라지기를 기다린다. 오래 떠 있는 오류와 경고는 눌러서 닫고, 마우스가 놓인 알림은 남으므로 마우스를 치운다. */
  const toastGone = async () => {
    await ui.mouse.move(1, 1);
    await ui.evaluate(() => document.querySelectorAll('.toast.error .toast-close, .toast.warn').forEach((target) => target.click()));
    await ui.locator('.toast').first().waitFor({ state: 'detached', timeout: 15_000 }).catch(() => {});
  };
  /**
   * 런처 창에 알림을 셋 쌓고 스크롤 칸을 모두 맨 아래까지 내렸을 때, selector 에 맞는 것 가운데 알림에 덮이는 것의 글을 돌려준다.
   * 알림을 치우면 아래 여백도 되돌아와야 한다.
   */
  const coveredByToasts = async (selector) => {
    const painted = () => page.evaluate(() => new Promise((resolve) => requestAnimationFrame(() => requestAnimationFrame(resolve))));
    await page.evaluate(() => {
      notice(['눌러서 닫는 알림', '둘째 줄']);
      toast('오류 알림', 'error');
      toast('버튼이 있는 알림', 'success', { action: { label: '되돌리기', run: () => {} } });
    });
    await painted();
    const covered = await page.evaluate((controls) => {
      for (const node of document.querySelectorAll('.content, .view.active *')) {
        node.scrollTop = node.scrollHeight;
      }

      const toasts = document.querySelector('#toasts').getBoundingClientRect();
      const under = (box) => box.bottom > toasts.top && box.top < toasts.bottom && box.right > toasts.left && box.left < toasts.right;
      const shown = [...document.querySelectorAll(controls)].filter((node) => node.getBoundingClientRect().width > 0);
      return shown.length === 0 ? [`보이는 ${controls} 가 없다`] : shown.filter((node) => under(node.getBoundingClientRect())).map((node) => node.textContent.trim() || node.className);
    }, selector);
    await page.evaluate(() => document.querySelector('#toasts').replaceChildren());
    await painted();
    assert.equal(await page.locator('.content').evaluate((node) => getComputedStyle(node).paddingBottom), '0px', '알림이 다 사라지면 아래 여백이 되돌아온다');
    return covered;
  };
  /** selector 의 글 가운데 낱말 중간에서 줄이 바뀐 낱말들. */
  const brokenWords = (selector) =>
    ui.locator(selector).evaluate((node) => {
      const walker = document.createTreeWalker(node, NodeFilter.SHOW_TEXT);
      const broken = [];

      while (walker.nextNode()) {
        const { currentNode } = walker;

        for (const { 0: word, index } of currentNode.data.matchAll(/\S+/g)) {
          const range = document.createRange();
          range.setStart(currentNode, index);
          range.setEnd(currentNode, index + word.length);
          const tops = [...range.getClientRects()].map((box) => box.top);

          if (Math.max(...tops) - Math.min(...tops) > 8) {
            broken.push(word);
          }
        }
      }

      return broken;
    });
  /** 런처 창의 selector 글이 바뀔 때마다 적어 둔다. takeTexts 로 꺼낸다. */
  const watchText = (selector) =>
    page.locator(selector).evaluate((node) => {
      globalThis.e2eTexts = [];
      new MutationObserver(() => globalThis.e2eTexts.push(node.textContent)).observe(node, { childList: true });
    });
  const takeTexts = () => page.evaluate(() => globalThis.e2eTexts.splice(0));
  /**
   * 메인이 인터넷에 묻는 것을 바꿔치기한다. 'offline' 은 모두 끊기고, 'forbidden' 은 모두 403 이고, 'chat-heads-needs-krypton' 은 진짜 답에서
   * Chat Heads 의 버전마다 필수 모드로 Krypton 을 넣는다. null 이면 진짜 서버로 되돌린다.
   */
  const fakeServers = (kind) =>
    app.evaluate(
      ({ net }, [mainFile, fake]) => {
        const real = (url, options) => net.fetch(url, options);
        const fakes = {
          offline: () => Promise.reject(new Error('끊김')),
          forbidden: async () => new Response('', { status: 403 }),
          'chat-heads-needs-krypton': async (url, options) => {
            const response = await real(url, options);

            if (!String(url).includes('/project/Wb5oqrBJ/version')) {
              return response;
            }

            const versions = await response.json();
            return Response.json(versions.map((version) => ({ ...version, dependencies: [{ project_id: 'fQEb0iXm', dependency_type: 'required' }] })));
          },
        };
        process.getBuiltinModule('node:module').createRequire(mainFile)('./http').setFetch(fakes[fake] || real);
      },
      [path.join(launcherDir, 'src', 'main', 'main.js'), kind],
    );
  /** 열린 페이지 창: 페이지 이름 → 그 창의 화면 */
  const pageWindows = new Map();
  const windowCount = () => app.evaluate(({ BrowserWindow }) => BrowserWindow.getAllWindows().length);
  /**
   * 스크린샷·패치노트·설정 창을 연다. 기본은 런처 창 맨 아래 알약 칸을 누르는 것이고, open 으로 다른 버튼을 누를 수 있다.
   * 따로 뜬 창의 화면을 돌려주고 도우미가 그 창을 다루게 한다 (ui). 이미 열린 창이면 누른 뒤 그 창을 돌려준다.
   */
  const openPage = async (name, open = () => page.locator(`#footer-pill [data-page="${name}"]`).click()) => {
    const known = pageWindows.get(name);
    let target = known;

    if (known && !known.isClosed()) {
      await open();
    } else {
      [target] = await Promise.all([app.waitForEvent('window', { timeout: 15_000 }), open()]);
      await watchWindow(target);
      pageWindows.set(name, target);
    }

    await target.locator(`#page-${name}`).waitFor();
    assert.equal(new URL(target.url()).searchParams.get('page'), name);

    // 창은 먼저 뜨고 내용은 메인에서 받아 온다. 설정 창은 초안이 생겨 컨트롤이 풀릴 때까지, 패치노트 창은 목록이 나올 때까지 기다린다.
    if (name === 'settings') {
      await target.waitForFunction(() => state.settingsPage.draft !== null && !document.querySelector('#page-settings .settings-body').inert);
    } else if (name === 'patchnotes') {
      await target.waitForFunction(() => document.querySelectorAll('#patchnotes-list .patchnote').length > 0);
    }

    ui = target;
    return target;
  };
  /**
   * openPage 를 거치지 않고 다른 런처(다시 켠 런처, 설치한 런처)에서 연 설정 창이 초안을 만들어 컨트롤을 풀 때까지 기다린다.
   * 창이 뜬 직후에는 app.js 가 아직 돌지 않아 state 가 없고, waitForFunction 은 그 ReferenceError 로 다시 시도하지 않고 바로 실패한다.
   * 그래서 openPage 처럼 app.js 가 보이게 하는 #page-settings 를 먼저 기다린다.
   */
  const settingsDraftReady = async (target) => {
    await target.locator('#page-settings').waitFor();
    await target.waitForFunction(() => state.settingsPage.draft !== null && !document.querySelector('#page-settings .settings-body').inert);
  };
  /**
   * 페이지 창을 닫는 동작(close)을 하고 창이 정말 닫힐 때까지 기다린 뒤, 도우미를 런처 창으로 되돌린다. 창이 닫히는 것이 클릭을
   * 마무리하는 것보다 빠르면 클릭이 "닫혔다"는 오류로 끝나므로 그 오류 하나만 넘긴다 (맨 끝의 런처 창 닫기와 같다).
   */
  const closePageWindow = async (target, close) => {
    await Promise.all([
      target.waitForEvent('close', { timeout: 15_000 }),
      close().catch((error) => {
        if (!/Target page, context or browser has been closed/.test(error.message)) {
          throw error;
        }
      }),
    ]);
    ui = page;
  };
  /** 머리 줄의 X 를 거치지 않고(Alt+F4, 작업 표시줄) 페이지 창을 닫으려 한다. */
  const closeFromOutside = (name) =>
    app.evaluate(
      ({ BrowserWindow }, pageName) =>
        BrowserWindow.getAllWindows()
          .find((win) => new URL(win.webContents.getURL()).searchParams.get('page') === pageName)
          .close(),
      name,
    );
  /** 범위 입력(메모리)을 사람이 끈 것처럼 바꾼다. */
  const setSlider = (selector, value) =>
    ui.locator(selector).evaluate((slider, next) => {
      slider.value = next;
      slider.dispatchEvent(new Event('input', { bubbles: true }));
      slider.dispatchEvent(new Event('change', { bubbles: true }));
    }, value);
  /** 설정 창의 섹션이 스크롤 칸 위쪽에 보일 때까지 기다린다. */
  const sectionInView = (id) =>
    ui.waitForFunction((sectionId) => {
      const scroller = document.querySelector('#settings-scroll').getBoundingClientRect();
      const top = document.getElementById(sectionId).getBoundingClientRect().top;
      return top >= scroller.top - 1 && top <= scroller.top + scroller.height / 3;
    }, id);

  try {
    // ── 홈: 설치 전 상태 ──
    await waitForText('#install-status', '설치 전');

    // ── 처음 켤 때 옛 구조의 게임 폴더가 첫 프로필(1.21.4 Fabric)의 폴더로 옮겨진다 ──
    for (const [relative, content] of Object.entries(legacyGameFiles)) {
      assert.equal(fs.readFileSync(path.join(profileDir, relative), 'utf8'), content, `${relative} 가 프로필 폴더로 옮겨져야 한다`);
    }

    assert.deepEqual(fs.readdirSync(gameDir), ['profiles'], '게임 폴더 바로 아래에는 profiles 만 남는다');
    assert.deepEqual(fs.readdirSync(path.join(gameDir, 'profiles')).sort(), ['1.21.4-fabric', 'profiles.json'], '옮기기 기록(.migration.json)과 옮기던 폴더(.migrating-*)는 남지 않는다');
    assert.deepEqual(fs.readdirSync(profileDir).sort(), ['cafeteria-profile.json', 'logs', 'options.txt', 'saves']);
    const firstProfile = readJson(path.join(profileDir, 'cafeteria-profile.json'));
    assert.deepEqual([firstProfile.name, firstProfile.minecraft, firstProfile.loader], ['1.21.4 Fabric', '1.21.4', 'fabric']);
    assert.equal(readJson(path.join(gameDir, 'profiles', 'profiles.json')).selected, firstProfile.id);
    // 사이드바 아래 버전 표시와 홈 머리글은 고른 프로필을 따른다.
    assert.equal(await text('#version-label'), '1.21.4 · Fabric');
    assert.equal(await text('#hero-subtitle'), 'Minecraft 1.21.4 · Fabric Loader 0.20.1');
    // 공식 제품이 아니라는 문구가 홈에 있다 (Mojang 이 정한 영어 문장 그대로와 한국어).
    assert.match(await text('#unofficial-note'), /^Minecraft 공식 제품이 아닙니다\. /);
    assert.ok((await text('#unofficial-note')).includes('NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.'));
    /**
     * 화면이 받는 상태(getState)에는 PC 의 경로(공식 런처 폴더, 프로필 폴더)가 없다. 예외는 사용자가 고른 파일 둘이다: 설정의 공식 런처 위치는
     * 설정 창에, 프로필의 javaPath 는 프로필 편집 창에 보인다. 그 둘만 빼고 나머지를 모두 본다. 받은 상태를 돌려준다 (예외인 값은 따로 확인한다).
     */
    const stateWithoutPcPaths = async () => {
      const shown = (await page.evaluate(() => window.cafeteria.getState())).data;
      assert.equal('gameDir' in shown || 'minecraftDir' in shown, false);
      const { settings: shownSettings, profile, profiles, ...rest } = shown;
      const withoutJava = ({ javaPath, ...view }) => view;
      const checked = { ...rest, profile: profile && withoutJava(profile), profiles: profiles.map(withoutJava) };
      assert.ok(!JSON.stringify(checked).includes(root), '상태에 PC 경로가 없어야 한다 (예외: 프로필의 javaPath)');
      assert.equal(JSON.stringify(shownSettings).includes(gameDir), false);
      return shown;
    };
    await stateWithoutPcPaths();

    // 사이드바는 홈 / 프로필 / 내 모드 / 모드 찾기 / 스킨. 스크린샷·패치노트·설정은 맨 아래 알약 버튼으로 연다.
    assert.deepEqual(await page.locator('.sidebar .nav-item').evaluateAll((items) => items.map((item) => item.dataset.view)), ['home', 'profiles', 'mods', 'browse', 'skins']);

    // ── 홈: 프로필이 하나이고 한 번도 켜지 않았으면 쓰던 설정을 가져올 수 있다고 알려 주고, 설정 창의 그 자리를 연다 ──
    assert.equal(await page.locator('#home-first-profile').isHidden(), true, '게임을 켠 적이 있으면 보이지 않는다');
    const playedOptions = path.join(profileDir, 'options.txt');
    fs.renameSync(playedOptions, path.join(root, 'options.txt'));
    await page.evaluate(() => refreshState());
    assert.equal(await text('#home-first-profile span'), '루나 클라이언트나 마인크래프트에서 쓰던 설정을 가져올 수 있습니다');
    assert.equal(await page.locator('#home-fresh-profile').isHidden(), true, '가져올 다른 프로필이 없다');
    await shot('home-first-profile');
    const firstImportWindow = await openPage('settings', () => page.locator('#home-first-import').click());
    await sectionInView('settings-import');
    await closePageWindow(firstImportWindow, () => firstImportWindow.keyboard.press('Escape'));
    fs.renameSync(path.join(root, 'options.txt'), playedOptions);
    await page.evaluate(() => refreshState());
    await page.locator('#home-first-profile').waitFor({ state: 'hidden' });

    // 예상 못 한 파일 오류(mods 폴더 자리에 파일이 있음)의 글에도 PC 의 경로가 없다.
    fs.writeFileSync(modsDir, '');
    const unexpected = await page.evaluate(() => window.cafeteria.listMods());
    assert.deepEqual([unexpected.ok, unexpected.error.code], [false, 'UNEXPECTED']);
    assert.ok(!JSON.stringify(unexpected).includes(root), unexpected.error.message);
    // 그래도 런처의 상태는 온다 (아니면 프로필 목록도 [플레이]도 없어서 다른 프로필로 갈 수 없다). 이 프로필로 설정을 가져오는 창도 열린다.
    const stillWorks = await page.evaluate((id) => Promise.all([window.cafeteria.getState(), window.cafeteria.settingsSources(id)]), firstProfile.id);
    assert.deepEqual(stillWorks.map(({ ok }) => ok), [true, true], 'mods 폴더를 읽을 수 없어도 상태와 설정을 가져올 프로필 목록은 온다');
    fs.rmSync(modsDir);

    // ── 프로필 탭: 옮겨진 1.21.4 Fabric 카드 하나 ──
    const profilesIndex = path.join(gameDir, 'profiles', 'profiles.json');
    const profileCards = page.locator('#profiles-list .profile-card');
    const cardOf = (id) => page.locator(`#profiles-list .profile-card[data-profile-id="${id}"]`);
    const cardCount = (count) => page.waitForFunction((expected) => document.querySelectorAll('#profiles-list .profile-card').length === expected, count);
    const versionLabel = (expected) => page.waitForFunction((label) => document.querySelector('#version-label').textContent === label, expected);
    const popupMenu = page.locator('#popup-menu');
    /**
     * 카드의 [⋯] 를 눌러 메뉴를 열고 다 펼쳐질 때까지 기다린다 (스크린샷과 자리 검사가 펼쳐지는 중에 찍히지 않게). target 은 런처 창 (다시 켠 런처는 그 창).
     * 카드가 다시 그려지면 열린 메뉴는 닫힌다. 앞 일의 알림으로 다시 그리는 것이 메뉴를 연 뒤에 끝나지 않도록 먼저 지금 상태로 그려 둔다.
     */
    const openCardMenu = async (id, target = page) => {
      await target.evaluate(() => refreshState());
      await target.locator(`#profiles-list .profile-card[data-profile-id="${id}"] .profile-more`).click();
      await target.locator('#popup-menu').waitFor();
      await target.locator('#popup-menu').evaluate((menu) => Promise.all(menu.getAnimations().map((animation) => animation.finished)).then(() => true));
    };
    /** 카드의 [⋯] 메뉴에서 항목(data-action: edit, folder, import, restore, remove)을 누른다. 누르면 메뉴는 닫힌다. */
    const cardMenu = async (id, action, target = page) => {
      await openCardMenu(id, target);
      await target.locator(`#popup-menu [data-action="${action}"]`).click();
      await target.locator('#popup-menu').waitFor({ state: 'hidden' });
    };
    /** 열린 [⋯] 메뉴의 차례: 항목은 그 글, 줄은 '―'. */
    const cardMenuTexts = (target = page) =>
      target.locator('#popup-menu').evaluate((menu) => [...menu.children].map((node) => (node.getAttribute('role') === 'separator' ? '―' : node.textContent)));
    /** 키보드 포커스가 있는 메뉴 항목의 data-action (항목이 아니면 그 요소의 class). */
    const focusedAction = (target = page) => target.evaluate(() => document.activeElement.dataset.action || document.activeElement.className);
    /** 카드의 빈 곳(버튼이 없는 오른쪽 가운데)을 누른다. */
    const clickCard = async (id, target = page) => {
      const card = target.locator(`#profiles-list .profile-card[data-profile-id="${id}"]`);
      const box = await card.boundingBox();
      await card.click({ position: { x: box.width - 12, y: box.height / 2 } });
    };
    await nav('profiles');
    await profileCards.first().waitFor();
    assert.equal(await profileCards.count(), 1);
    const firstCard = cardOf(firstProfile.id);
    const firstMore = firstCard.locator('.profile-more');
    assert.equal(await firstCard.locator('.profile-card-name').innerText(), '1.21.4 Fabric');
    assert.equal(await firstCard.locator('.profile-card-kind').count(), 0, '이름이 버전과 로더를 이미 말하면 `1.21.4 · Fabric` 줄은 없다');
    assert.equal(await firstCard.locator('.chip', { hasText: '선택됨' }).count(), 1);
    // 카드에 보이는 버튼은 [플레이] 와 [⋯] 뿐이다. 나머지는 [⋯] 메뉴에 있고, 프로필이 하나면 설정 가져오기와 삭제가 없다.
    assert.deepEqual(await firstCard.locator('.profile-card-actions button').allInnerTexts(), ['플레이', '⋯']);
    assert.equal(await firstCard.locator('.profile-play').isDisabled(), false, '이미 선택한 프로필도 카드에서 바로 플레이한다');
    await openCardMenu(firstProfile.id);
    assert.deepEqual(await cardMenuTexts(), ['편집', '폴더 열기', '이전 설정으로 되돌리기']);
    await popupMenu.locator('[data-action="folder"]').click();
    await popupMenu.waitFor({ state: 'hidden' });
    assert.deepEqual(await takeOpened(), [profileDir], '[⋯] → 폴더 열기는 그 프로필의 폴더를 연다');
    await shot('profiles-one');

    // ── 새 프로필: 26.3 바닐라. 폴더는 비어 있는 채로 시작하고, 만들기만 하고 고르지는 않는다 ──
    const profileDialog = page.locator('#profile-dialog');
    await page.locator('#profile-new').click();
    await profileDialog.waitFor();
    assert.deepEqual(await page.locator('#profile-version option').allInnerTexts(), ['1.20.1', '1.21.4', '26.3', '26.4', '26.4.1']);
    // Cafeteria 가 없는 버전이 있을 때만 버전마다 있는지 적는다.
    await page.evaluate(() => {
      document.querySelector('#profile-dialog').close();
      state.info.versions[0].cafeteria = false;
      openProfileDialog(null);
    });
    assert.deepEqual(await page.locator('#profile-version option').allInnerTexts(), ['1.20.1 · Cafeteria 준비 중', '1.21.4 · Cafeteria 있음', '26.3 · Cafeteria 있음', '26.4 · Cafeteria 있음', '26.4.1 · Cafeteria 있음']);
    await page.evaluate(() => {
      document.querySelector('#profile-dialog').close();
      state.info.versions[0].cafeteria = true;
      openProfileDialog(null);
    });
    assert.equal(await page.locator('#profile-version').inputValue(), '1.21.4', '처음에는 Cafeteria 가 있는 버전');
    assert.equal(await page.locator('#profile-name').inputValue(), '1.21.4 Fabric 2', '기본 이름은 <버전> <로더>, 같은 이름이 있으면 번호를 붙인다');
    assert.equal(await page.locator('#profile-loader [data-loader="forge"]').isDisabled(), true, '포지는 준비 중');
    assert.equal(await text('#profile-loader [data-loader="forge"]'), '포지 (준비 중)');
    assert.equal(await page.locator('#profile-java-field').isHidden(), true, 'Java 경로는 편집 창에서만 고른다');
    assert.equal(await page.locator('#profile-new-note').count(), 0, '새 프로필 창에는 설정 가져오기 안내가 없다 (만든 뒤 홈이 알려 준다)');
    await page.locator('#profile-version').selectOption('26.3');
    assert.equal(await page.locator('#profile-loader [data-loader="optifine"]').isDisabled(), false, '26.3 은 옵티파인 정식판이 없어도 프로필을 만들어 둘 수 있다');
    assert.equal(await page.locator('#profile-loader-note').isHidden(), true, '옵티파인을 고르기 전에는 안내가 없다');
    await page.locator('#profile-loader [data-loader="vanilla"]').click();
    assert.equal(await page.locator('#profile-name').inputValue(), '26.3 바닐라');
    await page.locator('#profile-vanilla-warning').waitFor();
    assert.equal(await text('#profile-vanilla-warning'), '바닐라로 켜면 모드가 모두 꺼집니다. 모드가 추가한 블록·아이템이 든 싱글 월드를 바닐라로 열면 그것이 사라질 수 있습니다.');
    await shot('profile-new-vanilla');
    await page.locator('#profile-save').click();
    await profileDialog.waitFor({ state: 'hidden' });
    await cardCount(2);
    const vanillaDir = path.join(gameDir, 'profiles', '26.3-vanilla');
    assert.deepEqual(fs.readdirSync(vanillaDir), ['cafeteria-profile.json'], '새 프로필 폴더에는 프로필 기록만 있다');
    const vanillaProfile = readJson(path.join(vanillaDir, 'cafeteria-profile.json'));
    assert.deepEqual([vanillaProfile.name, vanillaProfile.minecraft, vanillaProfile.loader], ['26.3 바닐라', '26.3', 'vanilla']);
    assert.equal(readJson(profilesIndex).selected, firstProfile.id, '만들기만 하고 고르지는 않는다');
    assert.equal(await text('.toast.success'), '‘26.3 바닐라’ 프로필을 만들었습니다.');
    const vanillaCard = cardOf(vanillaProfile.id);
    const vanillaMore = vanillaCard.locator('.profile-more');
    assert.equal(await vanillaCard.locator('.profile-card-name').innerText(), '26.3 바닐라');
    assert.equal(await vanillaCard.locator('.profile-card-kind').count(), 0, '‘26.3 바닐라’ 도 이름이 버전과 로더를 말한다');
    await toastGone();
    await shot('profiles-two');

    // ── 카드의 [⋯]: 눌러도 선택은 그대로다. 프로필이 둘이면 메뉴에 설정 가져오기와 (줄 아래) 삭제가 생긴다 ──
    await openCardMenu(vanillaProfile.id);
    assert.deepEqual(await cardMenuTexts(), ['편집', '폴더 열기', '설정 가져오기', '이전 설정으로 되돌리기', '―', '삭제']);
    // 설정 가져오기의 안내(창의 한 줄, 끝난 알림, 메인의 확인 상자)는 이 항목을 `프로필의 [⋯] → 이전 설정으로 되돌리기` 로 가리킨다.
    const restoreLabel = await popupMenu.locator('[data-action="restore"]').innerText();
    assert.equal(restoreLabel, '이전 설정으로 되돌리기');
    assert.ok((await page.locator('#settings-import-dialog p.muted').textContent()).includes(`프로필의 [${await vanillaMore.innerText()}] → ${restoreLabel}`));
    const menuBelow = [await vanillaMore.boundingBox(), await popupMenu.boundingBox()];
    assert.ok(menuBelow[1].y >= menuBelow[0].y + menuBelow[0].height, `자리가 있으면 메뉴는 [⋯] 아래에 열린다: ${JSON.stringify(menuBelow)}`);
    await shot('profile-card-menu');
    await page.waitForTimeout(300);
    assert.equal(readJson(profilesIndex).selected, firstProfile.id, '[⋯] 를 눌러도 그 카드가 선택되지 않는다');
    assert.equal(await vanillaCard.locator('.chip', { hasText: '선택됨' }).count(), 0);
    assert.equal(await vanillaMore.getAttribute('aria-expanded'), 'true');
    // 열면 첫 항목에 포커스가 있다. 위·아래 방향키는 홈의 프로필 목록처럼 끝에서 처음으로 돈다. Esc 로 닫으면 [⋯] 로 포커스가 돌아온다.
    const menuKeys = [await focusedAction()];

    for (const key of ['ArrowDown', 'ArrowDown', 'ArrowDown', 'ArrowDown', 'ArrowDown', 'ArrowUp']) {
      await page.keyboard.press(key);
      menuKeys.push(await focusedAction());
    }

    assert.deepEqual(menuKeys, ['edit', 'folder', 'import', 'restore', 'remove', 'edit', 'remove']);
    await page.keyboard.press('Escape');
    await popupMenu.waitFor({ state: 'hidden' });
    assert.equal(await vanillaMore.evaluate((button) => document.activeElement === button), true, 'Esc 로 닫으면 [⋯] 로 포커스가 돌아온다');
    assert.equal(await vanillaMore.getAttribute('aria-expanded'), 'false');
    // 바깥을 누르면 닫힌다. 메뉴는 한 번에 하나라서 다른 카드의 [⋯] 를 누르면 그 카드로 옮겨 가고, 같은 [⋯] 를 다시 누르면 닫힌다.
    await vanillaMore.click();
    await popupMenu.waitFor();
    await page.locator('#view-profiles h1').click();
    await popupMenu.waitFor({ state: 'hidden' });
    await vanillaMore.click();
    await popupMenu.waitFor();
    await firstMore.click();
    await popupMenu.waitFor();
    assert.deepEqual([await vanillaMore.getAttribute('aria-expanded'), await firstMore.getAttribute('aria-expanded')], ['false', 'true']);
    assert.equal(await focusedAction(), 'edit', '옮겨 연 메뉴도 첫 항목에 포커스');
    await firstMore.click();
    await popupMenu.waitFor({ state: 'hidden' });

    // ── 카드를 누르면 그 프로필이 선택된다: 빈 곳을 누르거나, 이름에 포커스를 두고 Enter ──
    await clickCard(vanillaProfile.id);
    await vanillaCard.locator('.chip', { hasText: '선택됨' }).waitFor();
    await versionLabel('26.3 · 바닐라');
    assert.equal(readJson(profilesIndex).selected, vanillaProfile.id);
    await firstCard.locator('.profile-card-name').press('Enter');
    await firstCard.locator('.chip', { hasText: '선택됨' }).waitFor();
    await versionLabel('1.21.4 · Fabric');
    assert.equal(readJson(profilesIndex).selected, firstProfile.id);

    // ── [⋯] 메뉴가 열린 채 카드가 다시 그려지면(다른 프로필이 생겨 알림이 옴) 메뉴가 닫힌다. 허공에 남지 않는다 ──
    await openCardMenu(vanillaProfile.id);
    const extraProfile = await page.evaluate(() => window.cafeteria.createProfile({ name: '메뉴 검사', minecraft: '1.21.4', loader: 'vanilla' }));
    assert.equal(extraProfile.ok, true, JSON.stringify(extraProfile));
    await cardCount(3);
    await popupMenu.waitFor({ state: 'hidden' });
    assert.equal(await vanillaMore.evaluate((button) => document.activeElement === button), true, '키보드 포커스는 다시 그려진 그 카드의 [⋯] 로 돌아온다');
    const extraDir = path.join(gameDir, 'profiles', '1.21.4-vanilla');
    assert.equal(readJson(path.join(extraDir, 'cafeteria-profile.json')).id, extraProfile.data.id);
    await takeTrashed();
    assert.equal((await page.evaluate((id) => window.cafeteria.removeProfile(id), extraProfile.data.id)).ok, true);
    await cardCount(2);
    assert.deepEqual(await takeTrashed(), [extraDir]);
    fs.rmSync(extraDir, { recursive: true });

    // ── 이름이 버전과 로더를 말하지 않으면 `1.21.4 · Fabric` 줄이 보인다. 가장 긴 이름(32자)도 가장 작은 창에서 카드 밖으로 넘치지 않는다 ──
    const renameFirst = async (name) => {
      const renamed = await page.evaluate(([id, next]) => window.cafeteria.updateProfile(id, { name: next }), [firstProfile.id, name]);
      assert.equal(renamed.ok, true, JSON.stringify(renamed));
      await page.evaluate(() => refreshState());
    };
    await renameFirst('내 PvP');
    assert.equal(await firstCard.locator('.profile-card-kind').innerText(), '1.21.4 · Fabric');
    const longName = '가나다라마바사아자차카타파하거너더러머버서어저처커터퍼허고노도로';
    assert.equal(longName.length, 32, '프로필 이름의 최대 길이');
    await renameFirst(longName);
    const roomySize = await page.evaluate(() => [window.innerWidth, window.innerHeight]);
    await resizeWindow(920, 600);
    const longCard = await firstCard.evaluate((card) => {
      const content = document.querySelector('.content');
      const right = card.getBoundingClientRect().right;
      return {
        name: card.querySelector('.profile-card-name').textContent,
        // 전체 이름은 잘리는 이름 글에만 뜬다 (카드 전체로 늘어난 이름 버튼에 달면 카드의 빈 곳에서도 뜬다).
        titles: [card.querySelector('.profile-card-name').title, card.querySelector('.profile-card-name > span').title],
        content: [content.scrollWidth, content.clientWidth],
        card: [card.scrollWidth, card.clientWidth],
        // 선택됨 표시와 두 버튼은 카드 안에 있다 (밀려나지 않는다).
        pushedOut: [...card.querySelectorAll('.chip, .profile-card-actions .button')].filter((node) => node.getBoundingClientRect().right > right).map((node) => node.textContent),
      };
    });
    assert.equal(longCard.name, longName);
    assert.deepEqual(longCard.titles, ['', longName]);
    assert.equal(longCard.content[0], longCard.content[1], `920x600 에서 본문이 옆으로 넘친다: ${JSON.stringify(longCard)}`);
    assert.equal(longCard.card[0], longCard.card[1], `920x600 에서 카드가 옆으로 넘친다: ${JSON.stringify(longCard)}`);
    assert.deepEqual(longCard.pushedOut, []);
    await shot('profiles-long-name');
    await resizeWindow(...roomySize);
    await renameFirst('1.21.4 Fabric');
    assert.equal(await firstCard.locator('.profile-card-kind').count(), 0);

    // 알림이 쌓여 있어도 맨 아래까지 내리면 마지막 카드의 버튼을 누를 수 있다 (가장 작은 창, 카드 열 장).
    const firstSize = await page.evaluate(() => [window.innerWidth, window.innerHeight]);
    await resizeWindow(920, 600);
    await page.evaluate(() => {
      state.info.profiles = Array.from({ length: 10 }, (_, index) => ({ ...state.info.profiles[index % 2], id: `p-e2e-${index}` }));
      renderProfileCards();
    });
    assert.deepEqual(await coveredByToasts('#profiles-list .profile-card-actions button'), []);
    // [⋯] 메뉴를 연 채 본문을 굴려 그 [⋯] 가 보이지 않게 되면 메뉴는 닫힌다. 키보드 포커스는 [⋯] 로 돌아오되, 본문을 그쪽으로 되돌려 굴리지는 않는다.
    await page.locator('.content').evaluate((content) => content.scrollTo({ top: 0 }));
    await page.locator('#profiles-list .profile-card .profile-more').first().click();
    await popupMenu.waitFor();
    const scrolledAway = await page.evaluate(async () => {
      const content = document.querySelector('.content');
      const more = document.querySelector('#profiles-list .profile-card .profile-more');
      content.scrollTop = content.scrollHeight;
      const target = content.scrollTop;
      // 굴렀다는 알림(scroll)은 다음 그리기 때 온다.
      await new Promise((resolve) => requestAnimationFrame(() => requestAnimationFrame(resolve)));
      return {
        moved: target > 0,
        hidden: more.getBoundingClientRect().bottom <= content.getBoundingClientRect().top,
        kept: content.scrollTop === target,
        closed: state.menu === null,
        focused: document.activeElement === more,
      };
    });
    assert.deepEqual(scrolledAway, { moved: true, hidden: true, kept: true, closed: true, focused: true }, '굴려서 닫힌 메뉴는 본문을 [⋯] 쪽으로 되돌려 굴리지 않는다');
    await page.evaluate(() => refreshState());
    await cardCount(2);
    await resizeWindow(...firstSize);

    // ── 프로필 편집: 버전은 보여 주기만 하고(다른 버전은 새 프로필로), Java 는 편집 창에서만 고른다 ──
    await cardMenu(vanillaProfile.id, 'edit');
    await profileDialog.waitFor();
    assert.equal(await text('#profile-dialog-title'), '프로필 편집');
    assert.equal(await text('#profile-save'), '저장');
    assert.equal(await page.locator('#profile-name').inputValue(), '26.3 바닐라');
    assert.deepEqual(await page.locator('#profile-version option').allInnerTexts(), ['26.3']);
    assert.equal(await page.locator('#profile-version').isDisabled(), true, '편집에서는 버전을 바꾸지 않는다');
    assert.equal(await text('#profile-version-note'), '버전을 바꾸려면 새 프로필을 만드세요');
    assert.equal(await page.locator('#profile-loader [data-loader="vanilla"]').getAttribute('class'), 'segment active');
    assert.equal(await page.locator('#profile-java-field').isVisible(), true);
    assert.match(await text('#profile-java'), /^자동 /, 'Java 경로를 정하지 않은 프로필은 자동');
    assert.equal(await page.locator('#profile-java-clear').isDisabled(), true, '비어 있으면 비울 것이 없다');
    await shot('profile-edit');
    // 런처가 지은 이름(26.3 바닐라)은 로더를 바꾸면 따라 바뀐다.
    await page.locator('#profile-loader [data-loader="fabric"]').click();
    assert.equal(await page.locator('#profile-name').inputValue(), '26.3 Fabric');
    await page.locator('#profile-loader [data-loader="vanilla"]').click();
    assert.equal(await page.locator('#profile-name').inputValue(), '26.3 바닐라');
    await page.locator('#profile-cancel').click();
    await profileDialog.waitFor({ state: 'hidden' });
    assert.equal(readJson(path.join(vanillaDir, 'cafeteria-profile.json')).name, '26.3 바닐라', '취소하면 아무것도 바꾸지 않는다');

    // ── 홈에서 고르기: 설정 창이 열려 있으면 프로필 알림을 받아 Cafeteria 설정 공유 버튼을 막고 까닭을 적는다 ──
    const shareWindow = await openPage('settings');
    assert.equal(await shareWindow.locator('#client-settings-export').isDisabled(), false, '1.21.4 Fabric 은 Cafeteria 설정을 주고받을 수 있다');
    assert.equal(await shareWindow.locator('#client-settings-blocked').isHidden(), true);
    // 고른 프로필에 일하는 항목에는 그 프로필을 적는다 (화면 차례: 로그 폴더, Cafeteria 설정 공유, 설치 복구). 설정 가져오기에는 프로필 선택 칸이 있다.
    // 그 프로필에 무언가를 적용하는 항목(가져오기가 있는 Cafeteria 설정 공유, 설치 복구)은 "적용할 프로필"이고,
    // 여는 것·내보내는 것만 하는 항목(로그 폴더)은 "프로필"이다. 프로필 폴더 줄은 설명에 이름을 적는다.
    const settingTargets = () => shareWindow.locator('.setting-profile').allInnerTexts();
    const settingsPicked = () => shareWindow.locator('#settings-profile-picker .profile-picker-name').innerText();
    const profileFolderText = () => shareWindow.locator('#setting-profile-folder-text').innerText();
    assert.deepEqual(await settingTargets(), ['프로필: 1.21.4 Fabric', '적용할 프로필: 1.21.4 Fabric', '적용할 프로필: 1.21.4 Fabric']);
    assert.equal(await settingsPicked(), '1.21.4 Fabric');
    assert.equal(await profileFolderText(), '‘1.21.4 Fabric’의 모드, 월드, 스크린샷');
    ui = page;
    await nav('home');
    assert.equal(await text('#profile-picker-name'), '1.21.4 Fabric');
    assert.equal(await text('#profile-picker-kind'), '1.21.4 · Fabric');

    // ── 알림: 모두 몇 초 뒤에 서서히 사라진다(오류와 경고는 더 오래 떠 있다). 마우스를 올린 동안과 창이 보이지 않는 동안은 남는다. 오류는 복사할 수 있다 ──
    const errorToast = page.locator('.toast.error');
    await page.evaluate(() => {
      toast('검사용 오류\n둘째 줄', 'error');
      notice(['검사용 경고']);
      toast('검사용 알림');
    });
    // [복사] 를 누르면 그 버튼에 포커스가 남지만, 그래도 사라져야 한다.
    await errorToast.locator('.button', { hasText: '복사' }).click();
    await waitForText('.toast.error .button', '복사했습니다');
    assert.equal(await app.evaluate(({ clipboard }) => clipboard.readText()), '검사용 오류\n둘째 줄');
    await page.locator('.toast.info').hover();
    await page.waitForTimeout(6_500);
    assert.equal(await page.locator('.toast').count(), 3, '마우스를 올린 알림은 5초가 지나도 남고, 오류와 경고는 더 오래 떠 있다');
    await page.locator('#hero-subtitle').hover();
    // 저절로 사라질 때는 눌러서 닫을 때(--motion-out)보다 서서히 흐려진다. 다른 검사는 움직임을 끄고 돌므로 이때만 켠다.
    await page.emulateMedia({ reducedMotion: 'no-preference' });
    const fading = (kind) => page.waitForFunction((selector) => {
      const node = document.querySelector(selector);
      return node && getComputedStyle(node).transitionDuration;
    }, `.toast.${kind}.leaving`, { timeout: 12_000 }).then((handle) => handle.jsonValue());
    const fades = await Promise.all(['error', 'warn', 'info'].map(fading));
    assert.deepEqual(fades, ['0.7s', '0.7s', '0.7s']);
    await page.waitForFunction(() => document.querySelectorAll('.toast').length === 0);
    await page.emulateMedia({ reducedMotion: 'reduce' });
    // 창이 보이지 않는 동안에는 세지 않는다. 다시 보이면 그때부터 센다. 오류는 [닫기] 로 바로 닫을 수도 있다.
    await page.evaluate(() => {
      Object.defineProperty(document, 'hidden', { configurable: true, value: true });
      toast('숨은 창의 알림');
    });
    await page.waitForTimeout(6_500);
    assert.equal(await page.locator('.toast.info').count(), 1, '창이 보이지 않는 동안에는 사라지지 않는다');
    await page.evaluate(() => {
      delete document.hidden;
      toast('바로 닫는 오류', 'error');
    });
    await errorToast.locator('.toast-close').click();
    await errorToast.waitFor({ state: 'detached', timeout: 2_000 });
    // 아래 알림을 닫으면 위의 것이 가만히 있는 마우스 밑으로 내려온다. 그래도 사라진다.
    await page.locator('.toast.info').waitFor({ state: 'detached', timeout: 7_000 });
    // 같은 글은 하나로 합치고 많아야 셋만 둔다. 넘으면 오류와 경고가 아닌 것을 먼저, 그다음 오래된 것을 지운다.
    const toastTexts = () => page.locator('.toast .toast-text').allInnerTexts();
    await page.evaluate(() => ['오류 1', '오류 2', '오류 1'].forEach((message) => toast(message, 'error')));
    assert.deepEqual(await toastTexts(), ['오류 2', '오류 1']);
    await page.evaluate(() => ['알림 1', '알림 2'].forEach((message) => toast(message)));
    assert.deepEqual(await toastTexts(), ['오류 2', '오류 1', '알림 2']);
    await page.evaluate(() => ['오류 3', '오류 4'].forEach((message) => toast(message, 'error')));
    assert.deepEqual(await toastTexts(), ['오류 1', '오류 3', '오류 4']);
    await toastGone();
    // 버튼이 있는 알림은 맨 나중에 지운다 (되돌리기를 누를 수 있어야 한다).
    await page.evaluate(() => {
      ['오류 1', '오류 2'].forEach((message) => toast(message, 'error'));
      toast('모드 2개를 껐습니다', 'success', { action: { label: '되돌리기', run: () => {} } });
      toast('오류 3', 'error');
    });
    assert.deepEqual(await toastTexts(), ['오류 2', '모드 2개를 껐습니다', '오류 3']);
    await page.evaluate(() => document.querySelector('#toasts').replaceChildren());
    // 모드 업데이트의 경고는 여럿이어도 알림 하나다. 하나씩 띄우면 업데이트하지 못한 모드의 목록을 밀어낸다.
    await page.evaluate(() => {
      toast('업데이트하지 못한 모드:\n모드 가', 'error');
      reportModUpdate({ warnings: ['경고 1', '경고 2'], installed: ['모드 나'] });
    });
    assert.deepEqual(await toastTexts(), ['업데이트하지 못한 모드:\n모드 가', '경고 1\n경고 2', '함께 필요한 모드를 설치했습니다: 모드 나']);
    await page.evaluate(() => document.querySelector('#toasts').replaceChildren());

    // ── 움직임: 누른 것에 대한 대답만 움직이고(나타날 때 --motion-in, 사라질 때 --motion-out, 200ms 이하), 움직임을 끈 사람에게는 움직이지 않는다 ──
    // E2E 의 창은 모두 움직임을 끈 채(reduce) 돈다 (watchWindow). 이 검사만 움직임을 켜서 재고, 끝나면 다시 끈다.
    /** 계산된 길이 글('0.16s, 0.11s')이 모두 0 보다 크고 200ms 이하인지(moves), 모두 0 인지(still). */
    const lengthsOf = (text) => String(text).split(',').map((part) => parseFloat(part) * (part.trim().endsWith('ms') ? 1 : 1000));
    const moves = (text) => lengthsOf(text).every((ms) => ms > 0 && ms <= 200);
    const still = (text) => lengthsOf(text).every((ms) => ms === 0);
    /**
     * 홈에서 프로필 탭으로 갔다가, 카드의 [⋯] 메뉴를 열고 Esc 로 닫고, 홈으로 돌아와 프로필 선택 칸을 열고 닫고, 새 프로필 창과 알림을 열고 닫으며
     * 그때 계산된 움직임 길이를 잰다. 여닫는 것과 재는 것을 한 번에 해서 움직이는 중에 잰다. 닫은 것이 사라지는 동안의 모습도 돌려준다
     * (length: 길이, property: 움직이는 속성, pointer: 누를 수 있는지, shown: 아직 보이는지. 문서에서 이미 빠졌으면 length 는 null).
     * 대화상자는 닫은 바로 그때(close() 와 같은 evaluate 안에서) 안이 키보드 포커스를 받는지(interactivity)도 잰다.
     */
    const measureMotion = () =>
      page.evaluate(() => {
        const css = (node, pseudo) => getComputedStyle(node, pseudo);
        const escape = () => document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
        const leaving = (node, shown) => {
          const style = node.isConnected ? css(node) : null;
          return { length: style && style.transitionDuration, property: style && style.transitionProperty, pointer: style && style.pointerEvents, shown };
        };
        const result = {};
        document.querySelector('.nav-item[data-view="profiles"]').click();
        result.tab = [css(document.querySelector('.sidebar'), '::before').transitionDuration, css(document.querySelector('#view-profiles')).animationDuration];
        const more = document.querySelector('#profiles-list .profile-card .profile-more');
        const menu = document.querySelector('#popup-menu');
        more.click();
        result.menuOpen = css(menu).animationDuration;
        escape();
        result.menuClose = { ...leaving(menu, !menu.hidden), focused: document.activeElement === more };
        document.querySelector('.nav-item[data-view="home"]').click();
        const picker = document.querySelector('#profile-picker');
        const list = document.querySelector('#profile-menu');
        picker.click();
        result.pickerOpen = css(list).animationDuration;
        escape();
        result.pickerClose = { ...leaving(list, !list.hidden), focused: document.activeElement === picker };
        const dialog = document.querySelector('#profile-dialog');
        openProfileDialog(null);
        result.dialogOpen = [css(dialog).transitionDuration, css(dialog, '::backdrop').transitionDuration];
        dialog.close();
        result.inertSupported = CSS.supports('interactivity', 'inert');
        result.dialogClose = {
          ...leaving(dialog, css(dialog).display !== 'none'),
          interactivity: css(dialog).interactivity,
          backdrop: [css(dialog, '::backdrop').transitionDuration, css(dialog, '::backdrop').pointerEvents],
        };
        document.querySelector('#toasts').replaceChildren();
        toast('움직임 검사', 'error');
        const note = document.querySelector('#toasts .toast');
        result.toastIn = css(note).animationDuration;
        note.querySelector('.toast-close').click();
        result.toastOut = leaving(note, note.isConnected);
        result.button = css(document.querySelector('#play-button')).transitionDuration;
        return result;
      });
    /** 사이드바의 선택 표시와 선택한 탭: [표시의 위, 표시의 높이, 탭의 위, 탭의 높이] */
    const tabMarker = () =>
      page.evaluate(() => {
        const tab = document.querySelector('.nav-item.active');
        const marker = getComputedStyle(document.querySelector('.sidebar'), '::before');
        return [new DOMMatrix(marker.transform).f, parseFloat(marker.height), tab.offsetTop, tab.offsetHeight];
      });
    await page.emulateMedia({ reducedMotion: 'no-preference' });
    const moving = await measureMotion();
    assert.ok(moving.tab.every(moves), `탭: 선택 표시가 새 탭으로 옮겨 가고 본문이 나타난다 ${JSON.stringify(moving.tab)}`);

    for (const name of ['menu', 'picker']) {
      const [open, close] = [moving[`${name}Open`], moving[`${name}Close`]];
      assert.ok(moves(open) && moves(close.length), `${name}: 펼칠 때 ${open}, 닫힐 때 ${close.length}`);
      assert.deepEqual(
        [close.property, close.pointer, close.shown, close.focused],
        ['opacity', 'none', true, true],
        `${name}: 닫히는 동안 투명도만 줄고 누를 수 없으며, 키보드 포커스는 연 버튼으로 돌아와 있다`,
      );
    }

    assert.ok(
      [...moving.dialogOpen, moving.dialogClose.length, moving.dialogClose.backdrop[0]].every(moves),
      `대화상자: 열 때 ${JSON.stringify(moving.dialogOpen)}, 닫힐 때 ${JSON.stringify(moving.dialogClose)}`,
    );
    assert.equal(moving.inertSupported, true, 'Electron 의 Chromium 은 interactivity: inert 를 안다');
    assert.deepEqual(
      [moving.dialogClose.property.includes('transform'), moving.dialogClose.pointer, moving.dialogClose.interactivity, moving.dialogClose.backdrop[1], moving.dialogClose.shown],
      [false, 'none', 'inert', 'none', true],
      '대화상자가 닫히는 동안 투명도만 줄고, 상자도 뒤의 어두운 곳도 누를 수 없으며, 상자 안은 키보드 포커스를 받지 않는다',
    );
    assert.ok(moves(moving.toastIn) && moves(moving.toastOut.length), `알림: 나타날 때 ${moving.toastIn}, 사라질 때 ${moving.toastOut.length}`);
    assert.deepEqual([moving.toastOut.property, moving.toastOut.pointer, moving.toastOut.shown], ['opacity', 'none', true], '사라지는 알림은 투명도만 줄고 누를 수 없다');
    assert.ok(moves(moving.button), `버튼: ${moving.button}`);
    await popupMenu.waitFor({ state: 'hidden' });
    await page.locator('#profile-menu').waitFor({ state: 'hidden' });
    await profileDialog.waitFor({ state: 'hidden' });
    await page.locator('.toast').waitFor({ state: 'detached' });
    await page.evaluate(() => Promise.allSettled(document.getAnimations().map((animation) => animation.finished)));
    const markerAtHome = await tabMarker();
    assert.deepEqual(markerAtHome.slice(0, 2), markerAtHome.slice(2), '선택 표시는 옮겨 간 탭에서 멈춘다');

    // 알림 하나가 사라지는 동안 새 알림 셋이 오면 셋이 다 보인다 (사라지는 알림은 셀 때 빠지고 누를 수 없다). 다 사라지면 지워진다.
    const flood = await page.evaluate(() => {
      document.querySelector('#toasts').replaceChildren();
      toast('사라지는 알림', 'error');
      document.querySelector('#toasts .toast-close').click();
      ['알림 가', '알림 나', '알림 다'].forEach((message) => toast(message));
      const texts = (selector) => [...document.querySelectorAll(selector)].map((node) => node.querySelector('.toast-text').textContent);
      const leavingToast = document.querySelector('.toast.leaving');
      const box = leavingToast && leavingToast.getBoundingClientRect();
      return {
        shown: texts('#toasts .toast:not(.leaving)'),
        leaving: texts('#toasts .toast.leaving'),
        clickable: Boolean(box) && leavingToast.contains(document.elementFromPoint(box.x + box.width / 2, box.y + box.height / 2)),
      };
    });
    assert.deepEqual(flood, { shown: ['알림 가', '알림 나', '알림 다'], leaving: ['사라지는 알림'], clickable: false });
    await page.locator('.toast.leaving').waitFor({ state: 'detached' });
    assert.deepEqual(await toastTexts(), ['알림 가', '알림 나', '알림 다']);
    await page.evaluate(() => document.querySelector('#toasts').replaceChildren());

    // 버튼은 누르는 동안 작아진다. [⋯] 를 누른 채 있다가 놓으면 버튼이 제자리로 돌아오는 동안 메뉴가 열린다.
    // 그만큼(1px 안쪽) 버튼의 자리가 달라진 것은 본문이 굴러 버튼이 움직인 것으로 보지 않는다 (메뉴가 닫히지 않는다).
    await nav('profiles');
    await page.evaluate(() => refreshState());
    const moreBox = await firstMore.boundingBox();
    await page.mouse.move(moreBox.x + moreBox.width / 2, moreBox.y + moreBox.height / 2);
    await page.mouse.down();
    const settled = () => firstMore.evaluate((button) => Promise.allSettled(button.getAnimations().map((animation) => animation.finished)));
    await settled();
    assert.equal(await firstMore.evaluate((button) => getComputedStyle(button).transform), 'matrix(0.97, 0, 0, 0.97, 0, 0)', '누르는 동안 작아진다');
    await page.mouse.up();
    await popupMenu.waitFor();
    await settled();
    await page.evaluate(() => document.querySelector('.content').dispatchEvent(new Event('scroll')));
    // 닫히며 흐려지는 메뉴도 아직 보이므로(.closing) 닫히는 중이 아닌지 함께 본다.
    assert.deepEqual(
      [await firstMore.getAttribute('aria-expanded'), await page.locator('#popup-menu:not(.closing)').isVisible()],
      ['true', true],
      '눌렀던 버튼이 제자리로 돌아온 것은 버튼이 움직인 것이 아니다',
    );
    await page.keyboard.press('Escape');
    await popupMenu.waitFor({ state: 'hidden' });

    // 카드를 고르면 카드를 다시 만들지 않고 테두리 색과 선택됨 표시만 바꾼다 (다시 만들면 바뀌는 움직임이 보이지 않는다).
    await page.evaluate(() => {
      window.e2eCards = [...document.querySelectorAll('#profiles-list .profile-card')];
    });
    await clickCard(vanillaProfile.id);
    await vanillaCard.locator('.chip', { hasText: '선택됨' }).waitFor();
    await versionLabel('26.3 · 바닐라');
    const selection = await page.evaluate(() => ({
      same: [...document.querySelectorAll('#profiles-list .profile-card')].every((card, index) => card === window.e2eCards[index]),
      border: getComputedStyle(document.querySelector('#profiles-list .profile-card.selected')).transitionDuration,
    }));
    assert.equal(selection.same, true, '고른 것만 바뀌고 카드는 그대로다');
    assert.ok(moves(selection.border), `테두리 색: ${selection.border}`);
    await firstCard.locator('.profile-card-name').press('Enter');
    await vanillaCard.locator('.chip', { hasText: '선택됨' }).waitFor({ state: 'detached' });
    await versionLabel('1.21.4 · Fabric');
    assert.equal(await firstCard.locator('.chip', { hasText: '선택됨' }).count(), 1);
    await nav('home');

    // 움직임을 끈 사람에게는 같은 것이 움직이지 않고, 닫은 것은 바로 사라진다.
    await page.emulateMedia({ reducedMotion: 'reduce' });
    const reduced = await measureMotion();
    const reducedLengths = [
      ...reduced.tab,
      reduced.menuOpen,
      reduced.menuClose.length,
      reduced.pickerOpen,
      reduced.pickerClose.length,
      ...reduced.dialogOpen,
      reduced.dialogClose.length,
      reduced.dialogClose.backdrop[0],
      reduced.toastIn,
      reduced.toastOut.length,
      reduced.button,
    ];
    assert.ok(reducedLengths.filter((text) => text !== null).every(still), `움직임을 끈 사람에게는 움직이지 않는다: ${JSON.stringify(reduced)}`);
    assert.deepEqual(
      [reduced.menuClose.shown, reduced.menuClose.focused, reduced.pickerClose.shown, reduced.pickerClose.focused, reduced.dialogClose.shown, reduced.toastOut.shown],
      [false, true, false, true, false, false],
    );
    const markerReduced = await tabMarker();
    assert.deepEqual(markerReduced.slice(0, 2), markerReduced.slice(2), '움직임을 꺼도 선택 표시는 선택한 탭에 있다');

    // ── 알림은 플레이 버튼과 프로필 고르기를 가리지 않는다. 가리면 알림이 사라질 때까지 플레이를 누를 수 없다 ──
    await page.evaluate(() => {
      notice(['‘1.21.4 Fabric’에 설정을 가져왔습니다: 조작키', '옮기지 못한 모드: 알림이 두 줄이 되게 하는 이름이 긴 모드 (모드 사이트에 없음)']);
      toast('런처 검사에서 띄운 알림', 'error');
      toast('버튼이 있는 알림', 'success', { action: { label: '되돌리기', run: () => {} } });
    });
    /** 요소의 한가운데를 누르면 그 요소(나 그 안의 것)가 눌리는지. */
    const clickable = (selector) =>
      page.locator(selector).evaluate((node) => {
        const box = node.getBoundingClientRect();
        return node.contains(document.elementFromPoint(box.x + box.width / 2, box.y + box.height / 2));
      });
    const windowSize = await page.evaluate(() => [window.innerWidth, window.innerHeight]);

    for (const size of [windowSize, [920, 600]]) {
      await resizeWindow(...size);
      const toasts = await page.locator('#toasts').boundingBox();

      for (const selector of ['#play-button', '#profile-picker']) {
        const target = await page.locator(selector).boundingBox();
        assert.ok(toasts.y + toasts.height <= target.y, `${size.join('x')}: 알림(아래 끝 ${toasts.y + toasts.height})이 ${selector}(위 끝 ${target.y})를 가리지 않는다`);
        assert.equal(await clickable(selector), true, `${size.join('x')}: 알림이 떠 있어도 ${selector} 를 누를 수 있다`);
      }

      // 공식 제품이 아니라는 문구는 창 안에 다 보이고, 알림이 가리지 않는다.
      const note = await page.locator('#unofficial-note').boundingBox();
      assert.ok(note.y >= 0 && note.y + note.height <= size[1] && note.x + note.width <= size[0], `${size.join('x')}: 문구가 창 안에 있다 (${JSON.stringify(note)})`);
      assert.equal(await clickable('#unofficial-note'), true, `${size.join('x')}: 알림이 떠 있어도 문구가 보인다`);
      assert.deepEqual(await brokenWords('#unofficial-note'), []);
    }

    await shot('home-toasts-small');
    await resizeWindow(...windowSize);
    await page.locator('#profile-picker').click();
    const profileMenu = page.locator('#profile-menu');
    await profileMenu.waitFor();
    // 목록은 펼쳐지며 나타난다. 자리를 재고 스크린샷을 찍기 전에 다 펼쳐지기를 기다린다.
    await profileMenu.evaluate((menu) => Promise.all(menu.getAnimations().map((animation) => animation.finished)).then(() => true));
    assert.equal(await clickable(`#profile-menu [data-profile-id="${vanillaProfile.id}"]`), true, '펼친 프로필 목록은 알림 위에 있다');
    await page.evaluate(() => document.querySelector('#toasts').replaceChildren());
    assert.deepEqual(await profileMenu.locator('[data-profile-id] .profile-menu-name').allInnerTexts(), ['1.21.4 Fabric', '26.3 바닐라']);
    assert.deepEqual(await profileMenu.locator('[data-profile-id] .profile-menu-kind').allInnerTexts(), ['1.21.4 · Fabric', '26.3 · 바닐라']);
    assert.equal(await profileMenu.locator('[aria-checked="true"]').getAttribute('data-profile-id'), firstProfile.id, '고른 프로필에 표시');
    assert.equal(await profileMenu.locator('[data-action="manage"]').isVisible(), true);
    const menuBox = await profileMenu.boundingBox();
    const pickerBox = await page.locator('#profile-picker').boundingBox();
    assert.ok(menuBox.y + menuBox.height <= pickerBox.y + 0.5, '목록은 고르기 버튼 위로 펼쳐진다');
    await shot('home-profile-menu');
    // 위·아래 방향키로 옮겨 다니고(끝에서 처음으로 돈다) Enter 로 누른다. 처음에는 고른 프로필에 있다. 맨 아래는 [새 프로필].
    const focusedItem = () => page.evaluate(() => document.activeElement.textContent);
    const menuOrder = [await focusedItem()];

    for (let i = 0; i < 4; i += 1) {
      await page.keyboard.press('ArrowDown');
      menuOrder.push(await focusedItem());
    }

    assert.deepEqual(menuOrder, ['1.21.4 Fabric1.21.4 · Fabric', '26.3 바닐라26.3 · 바닐라', '프로필 관리', '새 프로필', '1.21.4 Fabric1.21.4 · Fabric']);
    await page.keyboard.press('ArrowUp');
    assert.equal(await focusedItem(), '새 프로필');
    await page.keyboard.press('Enter');
    await profileDialog.waitFor();
    assert.equal(await text('#profile-dialog-title'), '새 프로필');
    assert.equal(await profileMenu.isHidden(), true);
    assert.equal(await page.locator('#view-profiles.active').count(), 1, '만든 프로필의 카드가 보이게 프로필 탭에서 연다');
    await page.locator('#profile-cancel').click();
    await profileDialog.waitFor({ state: 'hidden' });
    await nav('home');
    await page.locator('#profile-picker').press('Enter');
    await profileMenu.waitFor();
    await page.keyboard.press('ArrowDown');
    await page.keyboard.press('Enter');
    await versionLabel('26.3 · 바닐라');
    assert.equal(await profileMenu.isHidden(), true);
    await page.locator('#profile-picker').click();
    await profileMenu.locator(`[data-profile-id="${firstProfile.id}"]`).click();
    await versionLabel('1.21.4 · Fabric');
    await page.locator('#profile-picker').click();
    await profileMenu.locator(`[data-profile-id="${vanillaProfile.id}"]`).click();
    await profileMenu.waitFor({ state: 'hidden' });
    await versionLabel('26.3 · 바닐라');
    assert.equal(readJson(profilesIndex).selected, vanillaProfile.id);
    assert.equal(await text('#hero-subtitle'), 'Minecraft 26.3 · 바닐라');
    assert.equal(await text('#profile-picker-name'), '26.3 바닐라');
    assert.equal(await text('#home-profile-note'), '바닐라: Cafeteria 와 모드 없이 실행됩니다');
    assert.equal(await page.locator('#home-fresh-profile').isVisible(), true, '한 번도 켜지 않은 프로필이면 다른 프로필에서 설정을 가져오라고 알려 준다');
    assert.match(await text('#home-fresh-profile'), /다른 프로필의 설정을 가져올 수 있습니다/);
    await shot('home-vanilla-profile');
    await shareWindow.waitForFunction(() => document.querySelector('#client-settings-export').disabled);
    assert.equal(await shareWindow.locator('#client-settings-import').isDisabled(), true);
    assert.deepEqual(
      await settingTargets(),
      ['프로필: 26.3 바닐라', '적용할 프로필: 26.3 바닐라', '적용할 프로필: 26.3 바닐라'],
      '다른 프로필을 고르면 프로필 줄도 따라 바뀐다',
    );
    assert.equal(await settingsPicked(), '26.3 바닐라', '설정 가져오기의 선택 칸도 따라 바뀐다');
    assert.equal(await profileFolderText(), '‘26.3 바닐라’의 모드, 월드, 스크린샷');
    assert.match(await shareWindow.locator('#client-settings-blocked').innerText(), /26\.3 바닐라.*Cafeteria 모드가 없어서/);
    ui = shareWindow;
    await shareWindow.locator('.settings-toc [data-section="settings-share"]').click();
    await sectionInView('settings-share');
    await shot('settings-share-no-cafeteria');
    await closePageWindow(shareWindow, () => shareWindow.locator('.page:not([hidden]) .page-close').click());

    // ── 내 모드·모드 찾기: 바닐라 프로필이면 목록 대신 안내와 [Fabric 으로 변경] ──
    await nav('mods');
    await page.locator('#mods-vanilla-notice').waitFor();
    assert.match(await text('#mods-vanilla-notice'), /바닐라 프로필에서는 모드를 사용할 수 없습니다/);
    assert.equal(await page.locator('#mods-switch-fabric').isVisible(), true);
    assert.equal(await page.locator('#mods-list').isHidden(), true, '목록 대신 안내가 보인다');
    assert.equal(await page.locator('#mods-tools').isHidden(), true, '찾을 목록이 없으면 검색 줄도 없다');
    /**
     * 프로필 선택 칸(홈 #profile-picker-wrap, 내 모드 #mods-profile-picker, 모드 찾기 #browse-profile-picker)에 보이는 이름과 `버전 · 로더`.
     * 내 모드·모드 찾기의 닫힌 칸은 이름이 버전과 로더를 이미 말하면(`26.3 바닐라`) `버전 · 로더` 를 빼고 '' 다 (프로필 카드와 같다). 홈의 칸은 늘 있다.
     */
    const pickerShows = async (host) => [await text(`${host} .profile-picker-name`), await text(`${host} .profile-picker-kind`)];
    assert.deepEqual(await pickerShows('#mods-profile-picker'), ['26.3 바닐라', ''], '모드를 쓰지 않는 프로필이어도 선택 칸은 있다');
    const modsHeaderButtons = () =>
      page.locator('#view-mods .view-header .actions button').evaluateAll((buttons) => buttons.filter((button) => !button.hidden).map((button) => button.id));
    /** 내 모드 머리글의 [⋯] 를 눌러 메뉴를 열고 다 펼쳐질 때까지 기다린다. 항목의 차례는 cardMenuTexts 로 읽는다 (메뉴는 카드의 [⋯] 와 같은 #popup-menu). */
    const openModsMenu = async () => {
      await page.locator('#mods-menu').click();
      await popupMenu.waitFor();
      await popupMenu.evaluate((menu) => Promise.all(menu.getAnimations().map((animation) => animation.finished)).then(() => true));
    };
    /** 내 모드 머리글의 [⋯] 메뉴에서 항목(data-action: folder, export, import)을 누른다. 누르면 메뉴는 닫힌다. */
    const modsMenu = async (action) => {
      await openModsMenu();
      await popupMenu.locator(`[data-action="${action}"]`).click();
      await popupMenu.waitFor({ state: 'hidden' });
    };
    // 모드를 쓰는 프로필에서만 되는 머리글 버튼은 숨긴다. [⋯] 는 남고, 메뉴에는 바닐라에서도 되는 모드 폴더 열기만 있다.
    assert.deepEqual(await modsHeaderButtons(), ['mods-menu']);
    assert.equal(await page.locator('#mods-drop-hint').isHidden(), true, '모드를 넣을 수 없으니 끌어다 놓기 안내도 없다');
    await openModsMenu();
    assert.deepEqual(await cardMenuTexts(), ['모드 폴더 열기']);
    await page.keyboard.press('Escape');
    await popupMenu.waitFor({ state: 'hidden' });
    await shot('mods-vanilla-profile');
    await nav('browse');
    await page.locator('#browse-vanilla-notice').waitFor();
    assert.deepEqual(await pickerShows('#browse-profile-picker'), ['26.3 바닐라', '']);
    assert.equal(await page.locator('#browse-results .row').count(), 0, '바닐라 프로필이면 모드를 찾지 않는다');

    // ── 홈: 새 프로필에 다른 프로필의 설정 가져오기 (원본 1.21.4, 조작키만) ──
    await nav('home');
    const settingsImportDialog = page.locator('#settings-import-dialog');
    // 여는 동안 누른 버튼이 기다리는 중임을 보여 준다.
    await page.evaluate(() => {
      const button = document.querySelector('#home-import-settings');
      globalThis.e2eLabels = [];
      new MutationObserver(() => globalThis.e2eLabels.push([button.textContent, button.disabled])).observe(button, { childList: true });
    });
    await page.locator('#home-import-settings').click();
    await settingsImportDialog.waitFor();
    assert.deepEqual(await page.evaluate(() => globalThis.e2eLabels), [['불러오는 중...', true], ['설정 가져오기', false]]);
    assert.equal(await text('#settings-import-title'), '설정 가져오기');
    assert.match(await text('#settings-import-target'), /^26\.3 바닐라/, '받는 쪽은 홈에서 고른 프로필');
    assert.equal(await page.locator('#settings-import-source').inputValue(), firstProfile.id, '받는 쪽이 새 프로필이면 최근에 플레이한 다른 프로필을 미리 고른다');
    // 원본에 Cafeteria 설정과 서버 목록이 아직 없어서 그 둘은 막혀 있다. 서버 목록은 있어도 기본으로 꺼져 있다.
    assert.deepEqual(
      await settingsImportDialog.locator('input[type="checkbox"]').evaluateAll((boxes) => boxes.map((box) => [box.id, box.checked, box.disabled])),
      [
        ['import-part-cafeteria', false, true],
        ['import-part-keys', true, false],
        ['import-part-options', true, false],
        ['import-part-servers', false, true],
        ['import-part-mods', false, true],
      ],
    );
    assert.equal(await text('#import-part-mods-note'), 'Fabric 프로필끼리만 옮길 수 있습니다', '받는 쪽이 바닐라라서 모드는 막혀 있다');
    assert.match(await text('#import-part-cafeteria-note'), /한 번 이상 플레이한 프로필만 가져올 수 있습니다/, '1.21.4 에는 Cafeteria 가 있으니 켜서 만들라고 안내한다');
    assert.equal(await text('#import-part-servers-note'), '가져올 프로필에 서버를 추가하면 생깁니다');
    assert.match(await text('#import-part-cafeteria-note'), /적용할 프로필에서는 지금 쓰이지 않습니다/, '받는 쪽(바닐라)에는 Cafeteria 가 없다');
    await shot('settings-import-dialog');
    await page.locator('#import-part-options').uncheck();
    const importAsked = page.waitForEvent('dialog');
    await page.locator('#settings-import-run').click();
    assert.equal(
      (await importAsked).message(),
      '‘1.21.4 Fabric’의 설정을 ‘26.3 바닐라’에 적용할까요?\n바뀌는 설정: 조작키\n지금 설정은 백업됩니다. 프로필의 [⋯] → 이전 설정으로 되돌리기에서 되돌릴 수 있습니다.',
    );
    await settingsImportDialog.waitFor({ state: 'hidden' });
    await waitForText('.toast.success', '‘26.3 바닐라’에 설정을 가져왔습니다: 조작키');
    assert.equal(await text('.toast.success'), '‘26.3 바닐라’에 설정을 가져왔습니다: 조작키\n되돌리려면 프로필의 [⋯] → 이전 설정으로 되돌리기를 누르세요.');
    assert.equal(
      fs.readFileSync(path.join(vanillaDir, 'options.txt'), 'utf8'),
      'version:5023\nkey_key.attack:key.mouse.left\nkey_key.use:key.mouse.right\n',
      'options.txt 에 받는 게임(26.3)의 version 과 조작키 줄만 들어간다',
    );
    assert.deepEqual(fs.readdirSync(vanillaDir).sort(), ['.cafeteria-backups', 'cafeteria-profile.json', 'options.txt'], '.bak 은 없고 백업 폴더만 생긴다');
    await page.locator('#home-fresh-profile').waitFor({ state: 'hidden' });
    await shot('settings-import-done');
    await toastGone();

    // ── 이미 쓰던 프로필로 가져오기: 보내는 프로필을 미리 고르지 않고, 방향이 화살표로 보이며, [방향 바꾸기] 로 뒤집고, 되돌릴 수 있다 ──
    // (사용자가 실제로 겪은 일: 설정이 든 프로필 카드에서 버튼을 눌렀더니 그 프로필이 받는 쪽이 되어 덮어써졌다.)
    const firstOptions = path.join(profileDir, 'options.txt');
    const firstOptionsBefore = fs.readFileSync(firstOptions, 'utf8');
    // lang1 은 26.3 에만 있는 키라서 1.21.4 로 옮기지 않고 알린다
    fs.writeFileSync(path.join(vanillaDir, 'options.txt'), 'key_key.attack:key.keyboard.f\nkey_key.use:key.mouse.right\nkey_key.drop:key.keyboard.lang1\n');
    await nav('profiles');
    // 카드의 [⋯] 에서 열면 프로필 목록을 받는 동안 [⋯] 를 막기만 하고 글은 그대로 둔다 (홈의 [설정 가져오기] 는 '불러오는 중...').
    await page.evaluate(() => refreshState());
    await page.evaluate((id) => {
      const button = document.querySelector(`#profiles-list .profile-card[data-profile-id="${id}"] .profile-more`);
      globalThis.e2eLabels = [];
      new MutationObserver(() => globalThis.e2eLabels.push([button.textContent, button.disabled])).observe(button, {
        childList: true,
        attributes: true,
        attributeFilter: ['disabled'],
      });
    }, firstProfile.id);
    await cardMenu(firstProfile.id, 'import');
    await settingsImportDialog.waitFor();
    assert.deepEqual(await page.evaluate(() => globalThis.e2eLabels), [['⋯', true], ['⋯', false]]);
    assert.match(await text('#settings-import-target'), /^1\.21\.4 Fabric/, '받는 쪽은 버튼을 누른 카드의 프로필');
    assert.equal(await page.locator('#settings-import-source').inputValue(), '', '이미 쓰던 프로필이면 보내는 프로필을 미리 고르지 않는다');
    assert.equal(await page.locator('#settings-import-source').evaluate((select) => select.selectedOptions[0].textContent), '프로필 선택');
    assert.equal(await page.locator('#settings-import-run').isDisabled(), true, '보내는 프로필을 고를 때까지 가져올 수 없다');
    assert.equal(await page.locator('#settings-import-swap').isDisabled(), true, '고르기 전에는 방향을 바꿀 수 없다');
    assert.equal(await page.locator('#import-part-keys').isDisabled(), true);
    await shot('settings-import-direction-unpicked');
    await page.locator('#settings-import-source').selectOption(vanillaProfile.id);
    assert.equal(await page.locator('#settings-import-swap').isDisabled(), false);
    assert.equal(await page.locator('#import-part-keys').isChecked(), true);
    await shot('settings-import-direction-picked');
    // 뒤집으면 지금 보내는 프로필이 받는 쪽이 되고, 항목은 새 보내는 프로필로 다시 묻는다
    await page.locator('#settings-import-swap').click();
    await page.waitForFunction(() => document.querySelector('#settings-import-target').textContent.startsWith('26.3 바닐라'));
    assert.equal(await page.locator('#settings-import-source').inputValue(), firstProfile.id);
    await page.locator('#settings-import-swap').click();
    await page.waitForFunction(() => document.querySelector('#settings-import-target').textContent.startsWith('1.21.4 Fabric'));
    assert.equal(await page.locator('#settings-import-source').inputValue(), vanillaProfile.id);
    await page.locator('#import-part-options').uncheck();
    const usedAsked = page.waitForEvent('dialog');
    await page.locator('#settings-import-run').click();
    assert.equal(
      (await usedAsked).message(),
      '‘26.3 바닐라’의 설정을 ‘1.21.4 Fabric’에 적용할까요?\n바뀌는 설정: 조작키\n지금 설정은 백업됩니다. 프로필의 [⋯] → 이전 설정으로 되돌리기에서 되돌릴 수 있습니다.',
    );
    await settingsImportDialog.waitFor({ state: 'hidden' });
    await waitForText('.toast.success', '‘1.21.4 Fabric’에 설정을 가져왔습니다: 조작키');
    assert.equal(
      await text('.toast.success'),
      '‘1.21.4 Fabric’에 설정을 가져왔습니다: 조작키\n이 버전에 없는 키라서 옮기지 않은 조작키: key.drop\n되돌리려면 프로필의 [⋯] → 이전 설정으로 되돌리기를 누르세요.',
    );
    assert.notEqual(fs.readFileSync(firstOptions, 'utf8'), firstOptionsBefore, '받는 프로필의 조작키가 바뀌었다');
    assert.equal(fs.existsSync(`${firstOptions}.bak`), false);
    await shot('settings-import-used-done');
    await toastGone();

    // 가장 작은 창에서도 두 프로필의 이름(24자)이 잘리지 않는다.
    const longNames = ['가나다라마바사아자차카타파하거너더러머버서어저처', '고노도로모보소오조초코토포호구누두루무부수우주추'];
    const renameBoth = (names) =>
      page.evaluate(async ([ids, next]) => {
        for (const [index, id] of ids.entries()) {
          await window.cafeteria.updateProfile(id, { name: next[index] });
        }

        await refreshState();
      }, [[firstProfile.id, vanillaProfile.id], names]);
    const usualSize = await page.evaluate(() => [window.innerWidth, window.innerHeight]);
    await renameBoth(longNames);
    await resizeWindow(920, 600);
    await cardMenu(firstProfile.id, 'import');
    await settingsImportDialog.waitFor();
    await page.locator('#settings-import-source').selectOption(vanillaProfile.id);
    const nameRoom = await page.evaluate(() => {
      const select = document.querySelector('#settings-import-source');
      const target = document.querySelector('#settings-import-target');
      const style = getComputedStyle(select);
      const label = document.body.appendChild(document.createElement('span'));
      label.style.font = style.font;
      label.style.whiteSpace = 'nowrap';
      label.style.position = 'absolute';
      label.textContent = select.selectedOptions[0].textContent;
      const needed = label.getBoundingClientRect().width;
      label.remove();
      return {
        needed,
        // 24px 는 고르기 칸의 화살표 자리
        room: select.clientWidth - parseFloat(style.paddingLeft) - parseFloat(style.paddingRight) - 24,
        target: [target.scrollWidth, target.clientWidth],
        text: target.textContent,
      };
    });
    assert.equal(nameRoom.text, `${longNames[0]} (1.21.4 · Fabric)`);
    assert.ok(nameRoom.needed <= nameRoom.room, `보내는 프로필의 이름이 잘린다: ${JSON.stringify(nameRoom)}`);
    assert.ok(nameRoom.target[0] <= nameRoom.target[1], `받는 프로필의 이름이 잘린다: ${JSON.stringify(nameRoom)}`);
    await shot('settings-import-long-names');
    await page.locator('#settings-import-cancel').click();
    await settingsImportDialog.waitFor({ state: 'hidden' });
    await renameBoth(['1.21.4 Fabric', '26.3 바닐라']);
    await resizeWindow(...usualSize);

    // 설정 되돌리기: 그 프로필의 백업 목록에서 골라 되돌린다
    await cardMenu(firstProfile.id, 'restore');
    const restoreDialog = page.locator('#settings-restore-dialog');
    await restoreDialog.waitFor();
    assert.equal(await text('#settings-restore-title'), '이전 설정으로 되돌리기');
    const restoreRows = restoreDialog.locator('#settings-restore-list label');
    assert.equal(await restoreRows.count(), 1);
    assert.match(await restoreRows.first().innerText(), /^\d{4}-\d{2}-\d{2} \d{2}:\d{2} · 다른 프로필\(26\.3 바닐라\)에서 가져오기 전 · 조작키·게임 설정$/);
    assert.equal(await restoreDialog.locator('input[type="radio"]:checked').count(), 1);
    await shot('settings-restore-dialog');
    const restoreAsked = page.waitForEvent('dialog');
    await page.locator('#settings-restore-run').click();
    assert.match(
      (await restoreAsked).message(),
      /^‘1\.21\.4 Fabric’의 설정을 \d{4}-\d{2}-\d{2} \d{2}:\d{2} 상태로 되돌릴까요\?\n되돌릴 설정: 조작키·게임 설정\n지금 설정도 백업됩니다\.$/,
    );
    await restoreDialog.waitFor({ state: 'hidden' });
    await waitForText('.toast.success', '‘1.21.4 Fabric’의 설정을 되돌렸습니다: 조작키·게임 설정');
    assert.equal(fs.readFileSync(firstOptions, 'utf8'), firstOptionsBefore, '가져오기 전 파일과 같다');
    await shot('settings-restore-done');
    await toastGone();
    // 되돌린 뒤에는 "되돌리기 전" 백업이 하나 생겨서 다시 되돌릴 수 있다
    await cardMenu(firstProfile.id, 'restore');
    await restoreDialog.waitFor();
    assert.equal(await restoreRows.count(), 2);
    assert.match(await restoreRows.first().innerText(), / · 되돌리기 전 · 조작키·게임 설정$/);
    await page.locator('#settings-restore-cancel').click();
    await restoreDialog.waitFor({ state: 'hidden' });

    // ── 설정 가져오기의 "모드": 같은 버전은 복사, 다른 버전은 받는 버전의 Modrinth 파일로, 못 옮긴 것은 남는 알림으로 ──
    // 이 구간에서만 쓰는 프로필 넷을 API 로 만들고, 끝에서 고른 프로필을 되돌리고 모두 지운다.
    const makeProfile = async (name, minecraft, loader) => {
      const made = await page.evaluate((fields) => window.cafeteria.createProfile(fields), { name, minecraft, loader });
      assert.equal(made.ok, true, JSON.stringify(made));
      return made.data;
    };
    const profileFolder = (id) =>
      fs
        .readdirSync(path.join(gameDir, 'profiles'))
        .map((folder) => path.join(gameDir, 'profiles', folder))
        .find((dir) => fs.existsSync(path.join(dir, 'cafeteria-profile.json')) && readJson(path.join(dir, 'cafeteria-profile.json')).id === id);
    const ModZip = require(path.join(launcherDir, 'node_modules', 'adm-zip'));
    const sameVersionSource = await makeProfile('모드 원본', '1.21.4', 'fabric');
    const sameVersionTarget = await makeProfile('모드 받는 쪽', '1.21.4', 'fabric');
    const newerTarget = await makeProfile('모드 받는 쪽 26.4', '26.4', 'fabric');
    const realSource = await makeProfile('모드 원본 실제', '1.21.4', 'fabric');
    // Modrinth 에 없는 직접 만든 모드 하나를 원본에 둔다.
    const ownModDir = path.join(profileFolder(sameVersionSource.id), 'mods');
    fs.mkdirSync(ownModDir, { recursive: true });
    const ownMod = new ModZip();
    ownMod.addFile('fabric.mod.json', Buffer.from(JSON.stringify({ schemaVersion: 1, id: 'e2e-own-mod', name: '직접 만든 모드', version: '1.0' })));
    ownMod.addFile('dummy.txt', Buffer.from('cafeteria e2e'));
    ownMod.writeZip(path.join(ownModDir, 'e2e-own-mod.jar'));
    // 백업이 없는 프로필에서는 되돌릴 것이 없다고 알린다
    await nav('profiles');
    await cardMenu(sameVersionSource.id, 'restore');
    await page.locator('#settings-restore-dialog').waitFor();
    assert.equal(await text('#settings-restore-empty'), '되돌릴 설정이 없습니다');
    assert.equal(await page.locator('#settings-restore-run').isDisabled(), true);
    await page.locator('#settings-restore-cancel').click();
    await page.locator('#settings-restore-dialog').waitFor({ state: 'hidden' });
    // 창을 열 때는 모드가 있는지만 보고 jar 를 해시하지 않는다 (모드가 많은 프로필이 있어도 바로 열린다).
    await app.evaluate(() => {
      const nodeFs = process.getBuiltinModule('node:fs');
      const { createReadStream } = nodeFs;
      globalThis.e2eHashed = [];
      nodeFs.createReadStream = (file, ...rest) => {
        globalThis.e2eHashed.push(String(file));
        return createReadStream(file, ...rest);
      };
    });
    const openImportOf = async (target, source) => {
      await nav('profiles');
      await cardMenu(target.id, 'import');
      await settingsImportDialog.waitFor();
      await page.locator('#settings-import-source').selectOption(source.id);
    };
    const modsBox = page.locator('#import-part-mods');
    const modFiles = (id) => (fs.existsSync(path.join(profileFolder(id), 'mods')) ? fs.readdirSync(path.join(profileFolder(id), 'mods')).sort() : []);

    // ① 같은 버전 두 Fabric 프로필: 모드만 골라 가져오면 그 jar 가 받는 쪽 mods 에 생긴다
    await openImportOf(sameVersionTarget, sameVersionSource);
    assert.deepEqual(await app.evaluate(() => globalThis.e2eHashed.filter((file) => file.endsWith('e2e-own-mod.jar'))), []);
    assert.equal(await modsBox.isChecked(), true, '옮길 모드가 있으면 기본으로 켜져 있다');
    assert.equal(await modsBox.isDisabled(), false);
    assert.equal(await text('#import-part-mods-note'), '', '같은 버전이면 덧붙이는 설명이 없다');
    const sameAsked = page.waitForEvent('dialog');
    await page.locator('#settings-import-run').click();
    assert.equal(
      (await sameAsked).message(),
      '‘모드 원본’의 설정을 ‘모드 받는 쪽’에 적용할까요?\n바뀌는 설정: 모드\n모드는 추가만 하고, 이미 있는 모드는 그대로 둡니다.',
    );
    await settingsImportDialog.waitFor({ state: 'hidden' });
    await waitForText('.toast.success', '모드 1개');
    assert.deepEqual(modFiles(sameVersionTarget.id), ['e2e-own-mod.jar']);
    assert.equal(await page.locator('.toast.warn').count(), 0, '다 옮겼으면 남는 알림은 없다');
    await toastGone();

    // ③ 체크 상자 상태: 바닐라 원본이면 모드가 꺼지고 까닭을 적는다. 옮길 모드가 없는 Fabric 원본도 같다.
    await openImportOf(sameVersionTarget, vanillaProfile);
    assert.deepEqual([await modsBox.isChecked(), await modsBox.isDisabled()], [false, true]);
    assert.equal(await text('#import-part-mods-note'), 'Fabric 프로필끼리만 옮길 수 있습니다');
    await shot('settings-import-mods-vanilla-source');
    await page.locator('#settings-import-source').selectOption(newerTarget.id);
    assert.deepEqual([await modsBox.isChecked(), await modsBox.isDisabled()], [false, true]);
    assert.equal(await text('#import-part-mods-note'), '옮길 모드가 없습니다');
    // 버전이 다른 Fabric 원본은 받는 버전의 파일로 바꿔서 옮긴다고 알린다.
    await page.locator('#settings-import-cancel').click();
    await openImportOf(newerTarget, sameVersionSource);
    assert.deepEqual([await modsBox.isChecked(), await modsBox.isDisabled()], [true, false]);
    assert.equal(await text('#import-part-mods-note'), 'Minecraft 26.4에 맞는 파일로 바꿔서 옮깁니다');
    await shot('settings-import-mods-other-version');

    // ② 1.21.4 → 26.4: Modrinth 에 없는 모드는 옮기지 못하고, 경고 알림으로 알린다. 누르면 바로 닫힌다
    await page.locator('#settings-import-run').click();
    await settingsImportDialog.waitFor({ state: 'hidden' });
    await waitForText('.toast.success', '모드 0개');
    await waitForText('.toast.warn', '옮기지 못한 모드: 직접 만든 모드 (모드 사이트에 없음)');
    assert.deepEqual(modFiles(newerTarget.id), [], '옮기지 못한 모드는 받는 쪽에 놓이지 않는다');
    await shot('settings-import-mods-notice');
    await page.locator('.toast.warn').click();
    await page.locator('.toast.warn').waitFor({ state: 'detached' });
    await toastGone();

    // ④ 실제 Modrinth: Krypton (1.21.4 와 26.4 에 정식판이 하나씩 있고 Fabric API 말고는 필요한 모드가 없다)을 모드 찾기로 1.21.4 프로필에 설치하고 26.4 프로필로 옮긴다
    await page.evaluate((id) => window.cafeteria.selectProfile(id), realSource.id);
    await nav('browse');
    await page.locator('#browse-query').fill('krypton');
    await page.locator('#browse-form button[type="submit"]').click();
    const kryptonRow = page.locator('#browse-results .row').filter({ has: page.locator('.row-title', { hasText: /^Krypton\s/ }) }).first();
    await kryptonRow.locator('.button.primary', { hasText: '설치' }).waitFor({ timeout: 60_000 });
    await kryptonRow.locator('.button.primary').click();
    await kryptonRow.locator('.button.primary', { hasText: '설치됨' }).waitFor({ timeout: 120_000 });
    const kryptonFiles = modFiles(realSource.id).filter((name) => name.endsWith('.jar'));
    assert.equal(kryptonFiles.length, 1, '1.21.4 프로필에 Krypton jar 가 설치된다');
    await toastGone();
    // 뒤의 모드 찾기 검사가 처음 상태(인기순)에서 시작하도록 검색어를 비운다.
    await page.locator('#browse-query').fill('');
    await page.locator('#browse-form button[type="submit"]').click();
    await page.waitForFunction(() => document.querySelectorAll('#browse-results .row').length === 20, null, { timeout: 60_000 });
    await openImportOf(newerTarget, realSource);
    assert.equal(await modsBox.isChecked(), true);
    await page.locator('#settings-import-run').click();
    await settingsImportDialog.waitFor({ state: 'hidden' });
    await waitForText('.toast.success', 'Minecraft 26.4에 맞는 파일로 바꿈');
    const movedFiles = modFiles(newerTarget.id).filter((name) => name.endsWith('.jar'));
    assert.equal(movedFiles.length, 1, '26.4 프로필 mods 에 Krypton 이 들어온다');
    assert.notEqual(sha1(fs.readFileSync(path.join(profileFolder(newerTarget.id), 'mods', movedFiles[0]))), sha1(fs.readFileSync(path.join(profileFolder(realSource.id), 'mods', kryptonFiles[0]))), '받는 쪽에는 26.4 판 파일이 들어간다');
    assert.equal(await page.locator('.toast.warn').count(), 0, '다 옮겼으면 남는 알림은 없다');
    await shot('settings-import-mods-real');
    await toastGone();

    // ⑤ 1.21.4 로 내보낸 모드 묶음(직접 만든 jar 하나가 파일째 들어 있다)을 26.4 프로필에서 가져온다:
    // 다른 버전용 파일은 넣지 않고, 못 넣은 모드는 남는 알림으로 알린다.
    const { packProfile: packBundle } = require(path.join(launcherDir, 'src', 'main', 'profile-file'));
    const bundleModName = 'e2e-bundle-own.jar';
    const bundleModJar = new ModZip();
    bundleModJar.addFile('fabric.mod.json', Buffer.from(JSON.stringify({ schemaVersion: 1, id: 'e2e-bundle-own-mod', name: '묶음의 직접 만든 모드', version: '1.0' })));
    bundleModJar.addFile('dummy.txt', Buffer.from('cafeteria e2e bundle other version'));
    const bundleModData = bundleModJar.toBuffer();
    const crossBundle = path.join(shareDir, 'cross-version.cafeteria-profile');
    fs.writeFileSync(
      crossBundle,
      packBundle({
        name: '다른 버전 묶음',
        createdWith: 'e2e',
        mods: [{ kind: 'file', title: '묶음의 직접 만든 모드', version: '1.0', fileName: bundleModName, sha1: sha1(bundleModData), size: bundleModData.length, data: bundleModData }],
        settings: null,
        minecraft: '1.21.4',
      }),
    );
    await page.evaluate((id) => window.cafeteria.selectProfile(id), newerTarget.id);
    await nav('mods');
    await answerDialogs({ open: crossBundle });
    await modsMenu('import');
    const crossDialog = page.locator('#profile-import-dialog');
    await crossDialog.waitFor();
    await takeDialogCalls();
    assert.equal(
      await text('#profile-import-version'),
      'Minecraft 1.21.4용 모드팩입니다. 이 프로필(26.4)에 맞는 파일로 추가하고, 맞는 파일이 없는 모드는 제외합니다.',
    );
    assert.equal(await crossDialog.locator('#profile-import-mods .row').count(), 1);
    assert.equal(await crossDialog.locator('#profile-import-mods .row .chip').innerText(), '다른 버전용 · 제외');
    assert.equal(await page.locator('#profile-import-warning').isHidden(), true, '넣지 않는 파일이라 파일째 든 모드 경고는 없다');
    await shot('profile-import-other-version');
    await page.locator('#profile-import-apply').click();
    await crossDialog.waitFor({ state: 'hidden' });
    await waitForText('.toast.warn', '옮기지 못한 모드: 묶음의 직접 만든 모드 (모드 사이트에 없음)');
    assert.equal(modFiles(newerTarget.id).includes(bundleModName), false, '다른 버전용 파일은 받는 쪽에 놓이지 않는다');
    await shot('profile-import-other-version-notice');
    await page.locator('.toast.warn').click();
    await page.locator('.toast.warn').waitFor({ state: 'detached' });
    await toastGone();

    // 이 구간의 프로필을 지우고 고른 프로필을 되돌린다.
    await page.evaluate((id) => window.cafeteria.selectProfile(id), vanillaProfile.id);

    for (const created of [sameVersionSource, sameVersionTarget, newerTarget, realSource]) {
      const folder = profileFolder(created.id);
      const removed = await page.evaluate((id) => window.cafeteria.removeProfile(id), created.id);
      assert.equal(removed.ok, true, JSON.stringify(removed));
      fs.rmSync(folder, { recursive: true, force: true });
    }

    await takeTrashed();
    assert.equal(readJson(profilesIndex).selected, vanillaProfile.id);

    // ── 프로필 편집: Java 경로를 고르고 비운 뒤, 이름과 로더를 바꿔 저장한다 (26.3 바닐라 → 26.3 테스트, Fabric) ──
    await nav('profiles');
    await cardMenu(vanillaProfile.id, 'edit');
    await profileDialog.waitFor();
    // Java 실행 파일은 메인이 대화상자로 고르고 바로 저장한다 (화면은 경로를 보내지 않는다).
    const chosenJava = path.join(root, 'jdk', 'bin', 'java');
    await answerDialogs({ open: chosenJava });
    await page.locator('#profile-java-choose').click();
    await waitForText('#profile-java', chosenJava);
    await answerDialogs({ open: null });
    assert.deepEqual(await takeDialogCalls(), [{ kind: 'open', title: 'Java 실행 파일 선택 (javaw.exe 또는 java)', filters: [] }]);
    assert.equal(readJson(path.join(vanillaDir, 'cafeteria-profile.json')).javaPath, chosenJava);
    assert.equal(await page.locator('#profile-java-clear').isDisabled(), false, '고른 경로는 비울 수 있다');
    assert.equal(await page.locator('#profile-version').isDisabled(), true, '일이 끝나도 편집 창의 버전 칸은 막힌 채로 둔다');
    // 상태에 든 PC 경로는 이 Java 경로뿐이다 (편집 창에 보여 주려고 넣는다).
    assert.equal((await stateWithoutPcPaths()).profile.javaPath, chosenJava);
    await shot('profile-edit-java');
    await page.locator('#profile-java-clear').click();
    await page.waitForFunction(() => document.querySelector('#profile-java-clear').disabled && !document.querySelector('#profile-dialog').classList.contains('busy'));
    assert.match(await text('#profile-java'), /^자동 /);
    assert.equal(readJson(path.join(vanillaDir, 'cafeteria-profile.json')).javaPath, '');
    await page.locator('#profile-name').fill('26.3 테스트');
    await page.locator('#profile-loader [data-loader="fabric"]').click();
    assert.equal(await page.locator('#profile-name').inputValue(), '26.3 테스트', '손으로 적은 이름은 로더를 바꿔도 그대로 둔다');
    assert.equal(await page.locator('#profile-vanilla-warning').isHidden(), true);
    await page.locator('#profile-save').click();
    await profileDialog.waitFor({ state: 'hidden' });
    await waitForText('.toast.success', '‘26.3 테스트’ 프로필을 저장했습니다.');
    const edited = readJson(path.join(vanillaDir, 'cafeteria-profile.json'));
    assert.deepEqual([edited.id, edited.name, edited.minecraft, edited.loader, edited.javaPath], [vanillaProfile.id, '26.3 테스트', '26.3', 'fabric', '']);
    assert.deepEqual(fs.readdirSync(path.join(gameDir, 'profiles')).sort(), ['1.21.4-fabric', '26.3-vanilla', 'profiles.json'], '이름·로더를 바꿔도 폴더는 옮기지 않는다');
    assert.deepEqual(readJson(profilesIndex).order, [firstProfile.id, vanillaProfile.id], 'profiles.json 의 순서는 그대로');
    assert.equal(readJson(profilesIndex).selected, vanillaProfile.id, '고른 프로필도 그대로');
    await versionLabel('26.3 · Fabric');
    assert.equal(await vanillaCard.locator('.profile-card-name').innerText(), '26.3 테스트');
    assert.equal(await vanillaCard.locator('.profile-card-kind').innerText(), '26.3 · Fabric');
    await shot('profile-edited');
    await toastGone();
    await cardMenu(vanillaProfile.id, 'edit');
    await profileDialog.waitFor();
    await page.locator('#profile-loader [data-loader="vanilla"]').click();
    assert.equal(await page.locator('#profile-name').inputValue(), '26.3 테스트', '전에 사람이 지은 이름도 그대로 둔다');
    await page.locator('#profile-cancel').click();
    await profileDialog.waitFor({ state: 'hidden' });

    // ── 고른 프로필(26.3)을 지우면 폴더는 휴지통으로 가고 첫 프로필(1.21.4)이 골라진다 ──
    await nav('profiles');
    const removeAsked = page.waitForEvent('dialog');
    await cardMenu(vanillaProfile.id, 'remove');
    assert.match((await removeAsked).message(), /월드, 스크린샷, 모드도 함께 휴지통으로 이동합니다/);
    await cardCount(1);
    assert.deepEqual(await takeTrashed(), [vanillaDir], '그 프로필의 폴더를 휴지통으로 보낸다');
    fs.rmSync(vanillaDir, { recursive: true });
    assert.equal(readJson(profilesIndex).selected, firstProfile.id);
    await versionLabel('1.21.4 · Fabric');
    assert.equal(await firstCard.locator('.chip', { hasText: '선택됨' }).count(), 1);
    await shot('profiles-after-remove');
    await toastGone();

    // ── 옵티파인 프로필(1.21.4): 받은 파일이 없으면 상태가 "필요함" 이고 플레이가 OPTIFINE_MISSING 문구로 막힌다 ──
    const optiFineFile = VERSIONS['1.21.4'].optifine.fileName;
    await page.locator('#profile-new').click();
    await profileDialog.waitFor();
    assert.equal(await page.locator('#profile-optifine').isHidden(), true, '옵티파인을 고르기 전에는 상태 칸이 없다');
    await page.locator('#profile-loader [data-loader="optifine"]').click();
    assert.equal(await page.locator('#profile-name').inputValue(), '1.21.4 옵티파인');
    await page.locator('#profile-optifine').waitFor();
    assert.equal(await text('#profile-optifine-file'), optiFineFile);
    await waitForText('#profile-optifine-state', '필요함');
    assert.equal(await page.locator('#profile-optifine-open').isVisible(), true);
    assert.equal(await page.locator('#profile-optifine-choose').isVisible(), true);
    assert.match(await text('#profile-vanilla-warning'), /^옵티파인으로 켜면 모드가 모두 꺼집니다/, '바닐라 경고는 옵티파인에도 보인다');
    await shot('profile-new-optifine');
    // 받은 파일을 고르는 동안(메인의 답을 기다리는 동안)에는 창의 버튼·입력·고르기 칸이 모두 막히고, 끝나면 각자 원래 상태로 돌아간다.
    await holdDialogs();
    await page.locator('#profile-optifine-choose').click();
    await page.waitForFunction(() => document.querySelector('#profile-dialog').classList.contains('busy'));
    assert.deepEqual(
      await profileDialog.locator('button, input, select').evaluateAll((controls) => controls.filter((control) => !control.disabled).map((control) => control.id || control.dataset.loader)),
      [],
      '일하는 동안에는 버전 칸까지 막힌다',
    );
    await shot('profile-dialog-busy');
    await releaseDialogs();
    await page.waitForFunction(() => !document.querySelector('#profile-dialog').classList.contains('busy'));
    assert.deepEqual(await takeDialogCalls(), [{ kind: 'open', title: '받은 옵티파인 파일 선택', filters: ['옵티파인 (*.jar)'] }]);
    assert.equal(await page.locator('#profile-version').isDisabled(), false, '새 프로필의 버전 칸은 다시 고를 수 있다');
    assert.equal(await page.locator('#profile-name').isDisabled(), false);
    assert.equal(await page.locator('#profile-loader [data-loader="forge"]').isDisabled(), true, '포지는 계속 막혀 있다');
    await waitForText('#profile-optifine-state', '필요함');
    // 고른 파일을 확인하는 동안 그렇다고 알려 준다. 맞지 않는 파일이면 까닭을 적고 안내는 원래대로 돌아온다.
    const wrongOptiFine = path.join(root, 'not-optifine.jar');
    const optiFineHint = await text('#profile-optifine-message');
    fs.writeFileSync(wrongOptiFine, '옵티파인이 아닌 파일');
    await watchText('#profile-optifine-message');
    await answerDialogs({ open: wrongOptiFine });
    await page.locator('#profile-optifine-choose').click();
    await page.locator('#profile-dialog-error').waitFor();
    assert.deepEqual(await takeTexts(), ['파일을 확인하는 중...', optiFineHint]);
    await answerDialogs({ open: null });
    await takeDialogCalls();
    // 내용이 창보다 길어도(가장 작은 창에서도) 아래 줄의 버튼은 여백을 두고 늘 보인다.
    const dialogSize = await page.evaluate(() => [window.innerWidth, window.innerHeight]);

    for (const size of [dialogSize, [920, 600]]) {
      await resizeWindow(...size);
      const room = await page.evaluate(() => document.querySelector('#profile-dialog').getBoundingClientRect().bottom - document.querySelector('#profile-save').getBoundingClientRect().bottom);
      assert.ok(room >= 16 && room <= 24, `[만들기] 아래 여백 (${size.join('x')}): ${room}px`);
    }

    await shot('profile-dialog-minimum-window');
    await resizeWindow(...dialogSize);
    await page.locator('#profile-save').click();
    await profileDialog.waitFor({ state: 'hidden' });
    await cardCount(2);
    const optiFineDir = path.join(gameDir, 'profiles', '1.21.4-optifine');
    const optiFineProfile = readJson(path.join(optiFineDir, 'cafeteria-profile.json'));
    const optiFineCard = cardOf(optiFineProfile.id);
    assert.equal(await optiFineCard.locator('.profile-card-name').innerText(), '1.21.4 옵티파인');
    assert.equal(await optiFineCard.locator('.profile-card-kind').count(), 0, '이름이 버전과 로더를 말한다');
    await clickCard(optiFineProfile.id);
    await versionLabel('1.21.4 · 옵티파인');
    await toastGone();
    await nav('home');
    assert.equal(await text('#hero-subtitle'), 'Minecraft 1.21.4 · 옵티파인 HD U J3');
    assert.equal(await text('#home-profile-note'), '옵티파인: Cafeteria 와 모드 없이 실행됩니다');
    await page.locator('#play-button').click();
    await waitForText('#home-notice', '옵티파인 파일이 필요합니다');
    assert.equal(await text('#home-notice .notice-text'), `옵티파인 파일이 필요합니다. 프로필 편집에서 받은 파일을 선택해 주세요: ${optiFineFile}`);
    assert.equal(await text('#play-message'), '플레이를 준비하지 못했습니다.');
    assert.equal(cafeteriaProfile(), undefined, '받기 전에 막혀서 공식 런처 항목도 만들지 않는다');
    assert.equal(await page.evaluate(() => document.body.textContent.includes('Cafeteria 프로필')), false, '"프로필"은 런처의 프로필만 뜻한다');
    await shot('home-optifine-missing');
    await page.locator('#home-notice .button', { hasText: '프로필 편집' }).click();
    await profileDialog.waitFor();
    assert.equal(await text('#profile-dialog-title'), '프로필 편집');
    assert.equal(await page.locator('#profile-name').inputValue(), '1.21.4 옵티파인', '고른 프로필의 편집 창이 열린다');
    await page.locator('#profile-cancel').click();
    await profileDialog.waitFor({ state: 'hidden' });
    await nav('mods');
    await waitForText('#mods-vanilla-notice', '옵티파인 프로필에서는 모드를 사용할 수 없습니다');
    assert.deepEqual(await modsHeaderButtons(), ['mods-menu']);
    // [⋯] → 모드 폴더 열기는 모드를 쓰지 않는 프로필에서도 그 프로필의 mods 폴더를 연다.
    await modsMenu('folder');
    assert.deepEqual(await takeOpened(), [path.join(optiFineDir, 'mods')]);

    // ── 내 모드의 [Fabric 으로 변경]: 고른 프로필(옵티파인)의 로더가 Fabric 이 되고, 안내 대신 모드 목록과 머리글 버튼이 보인다 ──
    await page.locator('#mods-switch-fabric').click();
    await waitForText('.toast.success', '‘1.21.4 옵티파인’ 프로필의 로더를 Fabric 으로 바꿨습니다. 이름도 ‘1.21.4 Fabric 2’ 로 바꿨습니다.');
    await page.locator('#mods-vanilla-notice').waitFor({ state: 'hidden' });
    const switched = readJson(path.join(optiFineDir, 'cafeteria-profile.json'));
    assert.deepEqual([switched.loader, switched.name], ['fabric', '1.21.4 Fabric 2'], '런처가 지은 이름은 로더를 따라간다');
    assert.deepEqual(await pickerShows('#mods-profile-picker'), ['1.21.4 Fabric 2', '']);
    assert.equal(await page.locator('#mods-list').evaluate((list) => list.hidden), false);
    // 머리글에는 자주 쓰는 버튼만 보인다: [모드 추가](주 버튼), [업데이트 확인], [⋯]. 나머지는 [⋯] 메뉴에 있다.
    assert.deepEqual(await modsHeaderButtons(), ['mods-add', 'mods-check-updates', 'mods-menu']);
    assert.equal(await page.locator('#mods-drop-hint').isVisible(), true, '모드를 쓰는 프로필이 되면 끌어다 놓기 안내가 보인다');
    assert.equal(await page.locator('#view-mods .view-header .actions .button.primary').getAttribute('id'), 'mods-add');
    await openModsMenu();
    assert.deepEqual(await cardMenuTexts(), ['모드 폴더 열기', '모드팩 내보내기', '모드팩 가져오기']);
    await page.keyboard.press('Escape');
    await popupMenu.waitFor({ state: 'hidden' });
    assert.equal(await page.locator('#mods-menu').evaluate((button) => document.activeElement === button), true, 'Esc 로 닫으면 [⋯] 로 포커스가 돌아온다');
    await shot('mods-switched-fabric');
    await toastGone();

    // 그 프로필도 지운다. 1.21.4 Fabric 하나만 남고 아래 검사는 그 프로필로 이어진다.
    await nav('profiles');
    assert.equal(await optiFineCard.locator('.profile-card-name').innerText(), '1.21.4 Fabric 2');
    assert.equal(await optiFineCard.locator('.profile-card-kind').count(), 0, '로더를 바꾸면서 이름도 그 로더를 말하게 됐다');
    await cardMenu(optiFineProfile.id, 'remove');
    await cardCount(1);
    assert.deepEqual(await takeTrashed(), [optiFineDir]);
    fs.rmSync(optiFineDir, { recursive: true });
    await versionLabel('1.21.4 · Fabric');
    await nav('home');
    await page.locator('#home-profile-note').waitFor({ state: 'hidden' });
    assert.equal(await text('#hero-subtitle'), 'Minecraft 1.21.4 · Fabric Loader 0.20.1');
    assert.equal(await page.locator('#home-notice').isHidden(), true, '다른 프로필을 고르면 앞 프로필의 플레이 안내는 지운다');
    // 홈의 안내와 알림은 낱말 가운데에서 줄이 바뀌지 않는다. 띄어쓰기가 없는 긴 글(파일 이름)은 칸 밖으로 나가지 않게 어디서든 바꾼다.
    const playMessage = await text('#play-message');
    await page.evaluate(() => {
      const words = `${'플레이를누르면 설치확인하고 공식런처를엽니다 '.repeat(8)}${'a'.repeat(300)}`;
      document.querySelector('#play-message').textContent = words;
      setNotice(words);
      document.querySelector('#toasts').replaceChildren();
      toast(words, 'error');
    });

    for (const selector of ['#play-message', '#home-notice', '#toasts .toast-text']) {
      assert.deepEqual((await brokenWords(selector)).filter((word) => !word.startsWith('a')), [], `${selector} 의 낱말이 중간에서 잘린다`);
      assert.ok(await page.locator(selector).evaluate((node) => node.scrollWidth <= node.clientWidth), `${selector} 의 글이 칸 밖으로 나간다`);
    }

    await page.evaluate((message) => {
      document.querySelector('#play-message').textContent = message;
      setNotice(null);
    }, playMessage);
    assert.equal(await page.locator('#home-fresh-profile').isHidden(), true);
    await toastGone();

    // ── 옵티파인 정식판이 없는 26.3: 프로필을 미리 만들어 둘 수 있고, 카드에 옵티파인 출시 대기가 보이며, 플레이는 누를 수 없고 까닭이 보인다 ──
    const waitingText = 'Minecraft 26.3 용 옵티파인이 아직 나오지 않았습니다. 나오면 런처 업데이트 후 플레이할 수 있습니다.';
    await nav('profiles');
    await page.locator('#profile-new').click();
    await profileDialog.waitFor();
    await page.locator('#profile-version').selectOption('26.3');
    await page.locator('#profile-loader [data-loader="optifine"]').click();
    assert.equal(await page.locator('#profile-name').inputValue(), '26.3 옵티파인');
    assert.equal(await text('#profile-loader-note'), waitingText);
    assert.equal(await page.locator('#profile-optifine').isHidden(), true, '정식판이 없으면 옵티파인 파일 칸은 숨긴다');
    await page.locator('#profile-version').selectOption('1.21.4');
    assert.equal(await page.locator('#profile-loader [data-loader="optifine"]').getAttribute('class'), 'segment active', '버전을 바꿔도 로더를 되돌리지 않는다');
    assert.equal(await page.locator('#profile-optifine').isVisible(), true, '정식판이 있는 버전으로 바꾸면 파일 칸이 보인다');
    await page.locator('#profile-version').selectOption('26.3');
    await shot('profile-new-optifine-waiting');
    await page.locator('#profile-save').click();
    await profileDialog.waitFor({ state: 'hidden' });
    await cardCount(2);
    const waitingDir = path.join(gameDir, 'profiles', '26.3-optifine');
    const waitingProfile = readJson(path.join(waitingDir, 'cafeteria-profile.json'));
    assert.deepEqual([waitingProfile.minecraft, waitingProfile.loader], ['26.3', 'optifine']);
    const waitingCard = cardOf(waitingProfile.id);
    assert.equal(await waitingCard.locator('.chip', { hasText: '옵티파인 출시 대기' }).count(), 1);
    assert.equal(await cardOf(readJson(profilesIndex).selected).locator('.chip', { hasText: '옵티파인 출시 대기' }).count(), 0);
    await clickCard(waitingProfile.id);
    await versionLabel('26.3 · 옵티파인');
    await toastGone();
    await nav('home');
    assert.deepEqual(
      await waitingCard.locator('.profile-play').evaluate((button) => [button.disabled, button.title]),
      [true, waitingText],
      '카드의 [플레이] 도 누를 수 없고 까닭이 보인다',
    );
    assert.equal(await page.locator('#play-button').isDisabled(), true, '정식판이 없으면 플레이를 누를 수 없다');
    assert.equal(await page.locator('#play-button').getAttribute('title'), waitingText);
    assert.equal(await text('#home-profile-note'), waitingText);
    assert.equal(await text('#play-message'), '지금은 이 프로필로 플레이할 수 없습니다.');
    // 화면과 따로 메인도 거절한다.
    const waitingRefused = await page.evaluate(() => window.cafeteria.play());
    assert.deepEqual([waitingRefused.ok, waitingRefused.error.code, waitingRefused.error.message], [false, 'OPTIFINE_UNSUPPORTED', waitingText]);
    assert.equal(cafeteriaProfile(), undefined, '받기 전에 막혀서 공식 런처 항목도 만들지 않는다');
    await shot('home-optifine-waiting');
    await nav('profiles');
    // 정식판을 기다리는 옵티파인 프로필이 보내는 쪽이면, 없는 항목은 정식판 뒤에 켜야 생긴다고 안내한다 (cafeteria 는 그대로)
    await cardMenu(firstProfile.id, 'import');
    await settingsImportDialog.waitFor();
    await page.locator('#settings-import-source').selectOption(waitingProfile.id);
    const waitingReason = '옵티파인이 나온 뒤 한 번 이상 플레이한 프로필만 가져올 수 있습니다';
    assert.equal(await text('#import-part-keys-note'), waitingReason);
    assert.equal(await text('#import-part-options-note'), waitingReason);
    assert.equal(await text('#import-part-servers-note'), waitingReason);
    assert.doesNotMatch(await text('#import-part-cafeteria-note'), /옵티파인이 나온 뒤/, 'Cafeteria 설정의 안내는 그대로다');
    await page.locator('#settings-import-cancel').click();
    await settingsImportDialog.waitFor({ state: 'hidden' });
    await cardMenu(waitingProfile.id, 'remove');
    await cardCount(1);
    assert.deepEqual(await takeTrashed(), [waitingDir]);
    fs.rmSync(waitingDir, { recursive: true });
    await versionLabel('1.21.4 · Fabric');
    await nav('home');
    await toastGone();

    // 홈: 포함된 기능 목록 대신 가장 최근 패치노트 하나를 다 보여 준다. 중요한 줄은 굵게.
    const patchNotes = readJson(path.join(launcherDir, 'src', 'main', 'patch-notes.json'));
    const launcherVersion = readJson(path.join(launcherDir, 'package.json')).version;
    const latestItems = patchNotes[0].sections.flatMap((section) => section.items);
    assert.equal(await page.locator('#view-home h2', { hasText: '포함된 PvP 기능' }).count(), 0, '포함된 PvP 기능 목록은 없다');
    assert.equal(await page.locator('#view-home .feature').count(), 0);
    await waitForText('#home-patchnote .patchnote-title', `Cafeteria ${launcherVersion}`);
    assert.equal(await page.locator('#home-patchnote li').count(), latestItems.length);
    assert.equal(await page.locator('#home-patchnote li strong').count(), latestItems.filter((item) => item.important).length);
    assert.ok((await page.locator('#home-patchnote li strong').count()) > 0, '중요한 줄이 굵게 보여야 한다');
    await shot('home-before-install');

    // "모든 패치노트" → 따로 뜨는 패치노트 창 (최신 버전이 맨 위, 제목에 버전). 창이 열려 있는 동안 알약 칸은 눌린 모습이다. X 로 닫는다.
    const patchnotesWindow = await openPage('patchnotes', () => page.locator('#home-patchnote-all').click());
    assert.equal(await windowCount(), 2, '런처 창과 따로 뜬다');
    assert.equal(await patchnotesWindow.locator('#patchnotes-list .patchnote').count(), patchNotes.length);
    assert.equal(await patchnotesWindow.locator('#patchnotes-list .patchnote-title').first().innerText(), `Cafeteria ${launcherVersion}`);
    await page.locator('#footer-pill [data-page="patchnotes"][aria-pressed="true"]').waitFor({ timeout: 5000 });
    // 페이지 창에는 그 페이지만 창 가득 보인다 (제목 줄·사이드바·본문 없음). 머리 줄에 최소화·최대화·닫기가 있고, 작업 표시줄에는 페이지 이름이 보인다.
    const pageLayout = await patchnotesWindow.evaluate(() => ({
      hidden: ['.titlebar', '.sidebar', '.content'].map((selector) => getComputedStyle(document.querySelector(selector)).display),
      box: document.querySelector('#page-patchnotes').getBoundingClientRect().toJSON(),
      size: [window.innerWidth, window.innerHeight],
      buttons: [...document.querySelectorAll('#page-patchnotes .page-window-controls button')].map((button) => button.className),
      shown: [...document.querySelectorAll('.page')].filter((node) => !node.hidden).map((node) => node.id),
    }));
    assert.deepEqual(pageLayout.hidden, ['none', 'none', 'none']);
    assert.deepEqual([pageLayout.box.left, pageLayout.box.top, pageLayout.box.width, pageLayout.box.height], [0, 0, ...pageLayout.size], '페이지가 창 가득');
    assert.deepEqual(pageLayout.buttons, ['page-minimize', 'page-maximize', 'page-close']);
    assert.deepEqual(pageLayout.shown, ['page-patchnotes']);
    assert.equal(
      await app.evaluate(({ BrowserWindow }) => BrowserWindow.getAllWindows().find((win) => win.webContents.getURL().includes('page=patchnotes')).getTitle()),
      '패치노트 - Cafeteria',
    );
    // 페이지 창은 자기 기능만 부를 수 있다: 패치노트 창에서 플레이·로그인·상태·설정 저장·창 열기·스크린샷 목록을 부르면 메인 프로세스가 거절한다.
    for (const call of ['play', 'login', 'getState', 'updateSettings', 'openPage', 'listScreenshots']) {
      const refused = await patchnotesWindow.evaluate((name) => window.cafeteria[name]('settings'), call);
      assert.equal(refused.ok, false, call);
      assert.equal(refused.error.code, 'FORBIDDEN', call);
    }
    await shot('patchnotes-window');
    await closePageWindow(patchnotesWindow, () => patchnotesWindow.locator('.page:not([hidden]) .page-close').click());
    await page.locator('#footer-pill [data-page="patchnotes"][aria-pressed="false"]').waitFor({ timeout: 5000 });

    // 알약: 세 칸이 한 덩어리(같은 부모, 둥근 테두리, 칸 사이 1px 세로선)이고 버전 아래에 있다.
    const pill = await page.locator('#footer-pill').evaluate((node) => {
      const buttons = [...node.querySelectorAll('button[data-page]')];
      const boxes = buttons.map((button) => button.getBoundingClientRect());
      const style = getComputedStyle(node);

      return {
        pages: buttons.map((button) => button.dataset.page),
        sameParent: buttons.every((button) => button.parentElement === node),
        radius: parseFloat(style.borderTopLeftRadius),
        border: parseFloat(style.borderTopWidth),
        height: node.getBoundingClientRect().height,
        gaps: boxes.slice(1).map((box, index) => box.left - boxes[index].right),
        sameRow: boxes.every((box) => Math.abs(box.top - boxes[0].top) < 1),
        separators: buttons.slice(1).map((button) => parseFloat(getComputedStyle(button).borderLeftWidth)),
        belowVersions: node.getBoundingClientRect().top >= document.querySelector('#app-version-label').getBoundingClientRect().bottom - 0.5,
      };
    });
    assert.deepEqual(pill.pages, ['screenshots', 'patchnotes', 'settings']);
    assert.ok(pill.sameParent && pill.sameRow, '세 칸이 한 줄의 한 덩어리여야 한다');
    assert.ok(pill.radius >= 10 && pill.border >= 1, '둥근 테두리가 있어야 한다');
    assert.ok(pill.height >= 30 && pill.height <= 38, `알약 높이는 약 34px (${pill.height})`);
    assert.ok(pill.gaps.every((gap) => Math.abs(gap) < 0.5), `칸 사이가 떨어져 있으면 안 된다 (${pill.gaps})`);
    assert.deepEqual(pill.separators, [1, 1], '칸 사이에 1px 세로선');
    assert.ok(pill.belowVersions, '알약은 버전 아래에 있다');

    // 마우스를 올리면 이름이 바로 보인다.
    for (const [name, label] of [['screenshots', '스크린샷'], ['patchnotes', '패치노트'], ['settings', '설정']]) {
      const tooltip = page.locator(`#footer-pill [data-page="${name}"] .pill-tooltip`);
      assert.equal(await tooltip.isHidden(), true, `${label}: 마우스를 올리기 전에는 이름이 안 보인다`);
      await page.locator(`#footer-pill [data-page="${name}"]`).hover();
      await tooltip.waitFor({ state: 'visible', timeout: 2000 });
      assert.equal(await tooltip.innerText(), label);

      if (name === 'settings') {
        await shot('footer-pill-tooltip');
      }
    }

    await page.mouse.move(600, 300);

    // 칸마다 따로 창이 뜨고 함께 열어 둘 수 있다. 이미 열린 창의 칸을 다시 누르면 새 창을 만들지 않고 그 창을 앞으로 가져온다. Esc 로도 닫힌다.
    const notesAgain = await openPage('patchnotes');
    const shotsAgain = await openPage('screenshots');
    assert.equal(await windowCount(), 3, '런처 창과 페이지 창 두 개');
    await page.locator('#footer-pill [data-page="patchnotes"]').click();
    await page.waitForTimeout(300);
    assert.equal(await windowCount(), 3, '페이지마다 창은 하나뿐이다');
    assert.deepEqual(
      await page.locator('#footer-pill [data-page]').evaluateAll((buttons) => buttons.map((button) => button.getAttribute('aria-pressed'))),
      ['true', 'true', 'false'],
    );
    await closePageWindow(notesAgain, () => notesAgain.keyboard.press('Escape'));
    await closePageWindow(shotsAgain, () => shotsAgain.locator('.page:not([hidden]) .page-close').click());
    assert.equal(await windowCount(), 1);

    // 계정 줄은 사이드바 아래쪽, 버전 바로 위에 있다. 바로 실행 방식이거나 로그인했을 때만 보이므로 이 검사에서는 잠깐 꺼내서 위치를 잰다.
    const account = await page.evaluate(() => {
      const row = document.querySelector('#account-row');
      const wasHidden = row.hidden;
      row.hidden = false;
      const rowBox = row.getBoundingClientRect();
      const versionBox = document.querySelector('#version-label').getBoundingClientRect();
      row.hidden = wasHidden;
      return { inSidebar: Boolean(row.closest('.sidebar-footer')), above: rowBox.height > 0 && rowBox.bottom <= versionBox.top + 0.5, wasHidden };
    });
    assert.ok(account.inSidebar && account.above, '계정 줄은 사이드바의 버전 위에 있다');

    if (process.platform !== 'win32') {
      assert.equal(account.wasHidden, true, '공식 런처로 실행하고 로그인하지 않았으면 계정 줄이 없다');
    }

    // ── 플레이: 설치 + 공식 런처 실행. 준비하는 동안 작업 표시줄에도 진행을 그리고, 끝나거나 실패하면 지운다 ──
    await app.evaluate(({ BrowserWindow }) => {
      globalThis.e2eBar = [];
      BrowserWindow.getAllWindows()[0].setProgressBar = (value) => globalThis.e2eBar.push(value);
    });
    const takeBar = () => app.evaluate(() => globalThis.e2eBar.splice(0));
    const assertBar = async (name) => {
      const bar = await takeBar();
      assert.ok(bar.length > 1 && bar.slice(0, -1).every((value) => value >= 0 && value <= 1), `${name}: ${JSON.stringify(bar)}`);
      assert.equal(bar.at(-1), -1, name);
    };
    await page.locator('#play-button').click();
    await waitForText('#home-notice', '공식 런처에서 "Cafeteria" 항목이 선택돼 있는지');
    assert.match(await text('#home-notice'), /오른쪽 Shift/);
    await waitForText('#install-status', '설치됨');
    assert.equal(await text('#play-message'), '공식 Minecraft 런처를 열었습니다.');
    assert.equal(await text('#play-button'), '플레이');

    const profile = cafeteriaProfile();
    assert.equal(profile.name, 'Cafeteria');
    assert.equal(profile.lastVersionId, 'fabric-loader-0.20.1-1.21.4');
    assert.equal(profile.gameDir, profileDir, '공식 런처 프로필은 고른 프로필의 폴더를 쓴다');
    assert.match(profile.javaArgs, /^-Xmx4G /);
    assert.ok(readJson(profilesFile).profiles.vanilla, '기존 프로필은 남아 있어야 한다');
    assert.ok(fs.existsSync(path.join(minecraftDir, 'versions', 'fabric-loader-0.20.1-1.21.4', 'fabric-loader-0.20.1-1.21.4.json')));
    /** 런처가 넣는 파일들. off 에 적은 파일은 꺼진 이름이다. */
    const managedMods = (...off) =>
      [bundledMod, 'fabric-api-0.119.4+1.21.4.jar', ...Object.values(performanceFiles)].map((name) => (off.includes(name) ? `${name}.disabled` : name)).sort();
    assert.deepEqual(fs.readdirSync(modsDir).sort(), managedMods());
    await waitForText('.toast', '성능 모드를 설치했습니다: Sodium, Lithium, FerriteCore, ImmediatelyFast, Entity Culling. ‘내 모드’에서 켜고 끌 수 있습니다.');
    await shot('home-performance-mods');
    await page.locator('.toast .button', { hasText: '내 모드 보기' }).click();
    await page.locator('#view-mods.active').waitFor();
    await nav('home');
    await toastGone();

    for (let i = 0; i < 100 && !fs.existsSync(launchedMarker); i++) {
      await page.waitForTimeout(50);
    }

    assert.ok(fs.existsSync(launchedMarker), '공식 런처(가짜)가 실행돼야 한다');
    await shot('home-after-play');
    await assertBar('끝나면 지운다');
    // 공식 런처의 프로필 파일이 깨져 있어서 준비하다가 실패한다.
    const officialProfiles = fs.readFileSync(profilesFile);
    fs.writeFileSync(profilesFile, '깨진 파일');
    await page.locator('#play-button').click();
    await waitForText('#play-message', '플레이를 준비하지 못했습니다.');
    fs.writeFileSync(profilesFile, officialProfiles);
    await assertBar('실패해도 지운다');

    // 게임 파일을 받는 동안의 남은 시간 (바로 실행에서만 받으므로 메인의 알림을 흉내 낸다).
    const downloading = (remainingSeconds) =>
      app.evaluate(({ BrowserWindow }, seconds) => {
        BrowserWindow.getAllWindows()[0].webContents.send('progress', { scope: 'play', message: '게임 파일을 내려받는 중... 120.5 / 630.1MB', fraction: 0.23, remainingSeconds: seconds });
      }, remainingSeconds);
    // 플레이가 끝난 뒤에 늦게 닿은 진행 상황은 결과 문구를 덮지 않는다.
    await downloading(170);
    await page.waitForTimeout(300);
    assert.equal(await text('#play-message'), '플레이를 준비하지 못했습니다.');
    await page.evaluate(() => {
      document.querySelector('#play-progress').hidden = false;
      state.playing = true;
    });

    for (const [seconds, expected] of [[170, ' · 약 3분 남음'], [59, ' · 1분 안에 끝납니다'], [null, '']]) {
      await downloading(seconds);
      await page.waitForFunction((message) => document.querySelector('#play-message').textContent === message, `게임 파일을 내려받는 중... 120.5 / 630.1MB${expected}`, { timeout: 5000 });
    }

    const playedSize = await page.evaluate(() => [window.innerWidth, window.innerHeight]);
    await resizeWindow(920, 600);
    await downloading(170);
    await waitForText('#play-message', '약 3분 남음');
    await shot('home-downloading');
    await resizeWindow(...playedSize);
    await page.evaluate(() => {
      document.querySelector('#play-progress').hidden = true;
      state.playing = false;
      state.playMessageFor = null;
      renderPlayButton();
    });

    const AdmZip = require(path.join(launcherDir, 'node_modules', 'adm-zip'));
    /** mods 폴더에 직접 넣은 것처럼 가짜 모드 jar 를 만든다. */
    const putModJar = (fileName, metadata) => {
      const zip = new AdmZip();
      zip.addFile('fabric.mod.json', Buffer.from(JSON.stringify(metadata)));
      zip.writeZip(path.join(modsDir, fileName));
    };
    const modRow = (fileName) => page.locator('#mods-list .row').filter({ hasText: fileName });
    /** 다른 창에 갔다가 런처로 돌아온 것처럼 한다. */
    const comeBack = () => page.evaluate(() => window.dispatchEvent(new Event('focus')));
    /** 지금 보이는 모드의 파일 이름 (화면 순서). */
    const shownMods = () => page.locator('#mods-list .row-meta').evaluateAll((items) => items.map((item) => item.textContent.split(' · ')[1]));
    const filterMods = (label) => page.locator('#mods-filter .segment', { hasText: label }).click();

    // ── 내 모드: 기본 모드 표시 ──
    await nav('mods');
    await waitForText('#mods-list .row-title', 'Cafeteria Client');
    await waitForText('#mods-list .row-title', 'Fabric API');
    assert.equal(await page.locator('#mods-list .row').count(), 7);
    assert.equal(await page.locator('#mods-list .chip', { hasText: '기본 모드' }).count(), 2);
    assert.equal(await page.locator('#mods-list .button.danger').count(), 0, '기본 모드와 성능 모드에는 삭제 버튼이 없다');
    assert.equal(await modRow(bundledMod).locator('.switch').count(), 1, 'Cafeteria 모드는 켜고 끌 수 있다');
    assert.equal(await modRow('fabric-api-').locator('.switch').count(), 0, 'Fabric API 는 잠겨 있다');
    // 성능 모드: 표시가 있고(하는 일은 마우스를 올리면 보인다), 기본 모드 다음에 오고, 켜고 끌 수 있다. 꺼 두면 다시 플레이해도 꺼진 채다.
    const performanceRows = page.locator('#mods-list .row').filter({ has: page.locator('.chip', { hasText: '성능 모드' }) });
    assert.deepEqual((await shownMods()).slice(2).sort(), Object.values(performanceFiles).sort());
    assert.equal(await performanceRows.count(), 5);
    assert.equal(await performanceRows.locator('.switch').count(), 5);
    const sodiumRow = modRow(performanceFiles.sodium);
    assert.match(await sodiumRow.locator('.row-meta').innerText(), /^자동 설치 · /);
    assert.match(await sodiumRow.locator('.chip').getAttribute('title'), /지형을 훨씬 빨리 그립니다/);
    await shot('mods-builtin');
    await sodiumRow.locator('.switch').click();
    await page.locator('#mods-list .row.disabled', { hasText: performanceFiles.sodium }).waitFor();
    assert.deepEqual(fs.readdirSync(modsDir).sort(), managedMods(performanceFiles.sodium));

    // 함께 켤 수 없다고 적힌 모드(breaks)를 켜 두고 플레이하면 성능 모드 쪽을 끄고 알린다. 그 모드를 치우면 다시 켠다. 직접 끈 Sodium 은 그대로다.
    putModJar('e2e-clash-1.0.jar', { id: 'e2e-clash', name: '함께 켤 수 없는 모드', version: '1.0', breaks: { lithium: '*' } });
    await nav('home');
    await page.locator('#play-button').click();
    await waitForText('#home-notice', '공식 런처에서 "Cafeteria" 항목이 선택돼 있는지');
    await waitForText('.toast', '성능 모드를 꺼 두었습니다: Lithium (‘함께 켤 수 없는 모드’ 모드와 함께 켤 수 없음)');
    await shot('home-performance-clash');
    assert.deepEqual(fs.readdirSync(modsDir).sort(), [...managedMods(performanceFiles.sodium, performanceFiles.lithium), 'e2e-clash-1.0.jar'].sort());
    await nav('mods');
    const lithiumRow = modRow(performanceFiles.lithium);
    await lithiumRow.locator('.chip.warn', { hasText: '충돌로 꺼짐' }).waitFor();
    assert.match(await lithiumRow.locator('.chip.warn').getAttribute('title'), /함께 켤 수 없는 모드/);
    assert.equal(await sodiumRow.locator('.chip.warn').count(), 0, '직접 끈 모드에는 충돌 표시가 없다');
    await shot('mods-performance-clash');
    fs.rmSync(path.join(modsDir, 'e2e-clash-1.0.jar'));
    await nav('home');
    await page.locator('#play-button').click();
    await waitForText('.toast', '충돌하던 모드가 없어져서 성능 모드를 다시 켰습니다: Lithium');
    await page.locator('.toast', { hasText: '성능 모드를 꺼 두었습니다' }).waitFor({ state: 'detached' });
    await waitForText('#play-message', '공식 Minecraft 런처를 열었습니다.');
    assert.deepEqual(fs.readdirSync(modsDir).sort(), managedMods(performanceFiles.sodium));
    await toastGone();
    await nav('mods');
    await page.locator('#mods-list .row.disabled', { hasText: performanceFiles.sodium }).locator('.switch').click();
    await page.locator('#mods-list .row.disabled').waitFor({ state: 'detached' });

    // 예전부터 쓰던 프로필처럼 같은 모드가 이미 들어 있으면, 플레이할 때 휴지통으로 보내고 런처의 것으로 바꾼다.
    fs.rmSync(path.join(modsDir, performanceFiles.sodium));
    putModJar('my-sodium-0.6.0.jar', { id: 'sodium', name: '쓰던 Sodium', version: '0.6.0+mc1.21.4' });
    await takeTrashed();
    await nav('home');
    await page.locator('#play-button').click();
    await waitForText('.toast', '이미 있던 모드를 런처의 성능 모드로 교체했습니다: Sodium. 원래 파일은 휴지통에 있습니다.');
    await shot('home-performance-replaced');
    await waitForText('#play-message', '공식 Minecraft 런처를 열었습니다.');
    assert.deepEqual(await takeTrashed(), [path.join(modsDir, 'my-sodium-0.6.0.jar.disabled')]);
    assert.deepEqual(fs.readdirSync(modsDir).sort(), managedMods());
    await toastGone();
    await nav('mods');
    await sodiumRow.locator('.chip.ok', { hasText: '성능 모드' }).waitFor();
    assert.equal(await page.locator('.mods-hint').count(), 0, '성능 모드가 들어간 프로필에는 안내가 없다');

    // ── Cafeteria 모드 끄기: 줄이 흐려지고 홈이 알려 준다. 꺼 둔 채 플레이해도 꺼진 채로 남고, 홈에서 다시 켠다 ──
    await modRow(bundledMod).locator('.switch').click();
    await page.locator('#mods-list .row.disabled', { hasText: bundledMod }).waitFor();
    assert.ok(fs.existsSync(path.join(modsDir, `${bundledMod}.disabled`)));
    await shot('mods-cafeteria-off');
    await nav('home');
    await waitForText('#home-cafeteria-off', 'Cafeteria 모드가 꺼져 있습니다');
    await waitForText('#install-status', '설치됨');
    await page.locator('#play-button').click();
    await waitForText('#home-notice', '공식 런처에서 "Cafeteria" 항목이 선택돼 있는지');
    assert.doesNotMatch(await text('#home-notice'), /오른쪽 Shift/, 'Cafeteria 모드가 꺼져 있으면 게임 안에 그 메뉴가 없다');
    assert.deepEqual(fs.readdirSync(modsDir).sort(), managedMods(bundledMod));
    await shot('home-cafeteria-off');
    await page.locator('#home-cafeteria-on').click();
    await page.locator('#home-cafeteria-off').waitFor({ state: 'hidden' });
    assert.deepEqual(fs.readdirSync(modsDir).sort(), managedMods());

    // ── 게임이 오류로 꺼지면 홈에서 바로 로그 폴더를 열고 설치를 복구한다 (바로 실행한 게임이 꺼졌다는 메인의 알림을 흉내 낸다) ──
    const gameEnded = (profileId) =>
      app.evaluate(({ BrowserWindow }, id) => BrowserWindow.getAllWindows()[0].webContents.send('game', { running: false, exitCode: 1, profileId: id }), profileId);
    await gameEnded(firstProfile.id);
    await waitForText('#home-notice', '게임이 오류로 종료됐습니다 (코드 1). 로그 폴더에서 latest.log 와 launcher-stderr.log 를 확인해 주세요.');
    await waitForText('#home-notice', '모드끼리 충돌했을 수 있습니다. ‘내 모드’에서 모드를 꺼 보세요.');
    await shot('home-game-error');
    await page.locator('#home-notice .button', { hasText: '로그 폴더 열기' }).click();
    assert.deepEqual(await takeOpened(), [path.join(profileDir, 'logs')]);
    await page.locator('#home-notice .button', { hasText: '설치 복구' }).click();
    await waitForText('.toast.success', '설치를 복구했습니다.');
    await waitForText('#home-notice .button', '설치 복구');
    await toastGone();
    // 성능 모드가 까닭인지 가려 보게 한꺼번에 끄고, 알림에서 되돌린다. 더 끌 것이 없으면 그렇게 알린다.
    // 켜 둔 다른 모드에 꼭 필요한 것(Sodium)은 끄면 게임이 켜지지 않으므로 남긴다.
    const turnOffPerformance = page.locator('#home-notice .button', { hasText: '성능 모드 끄기' });
    putModJar('e2e-needs-1.0.jar', { id: 'e2e-needs', name: '셰이더 모드', version: '1.0', depends: { sodium: '*' } });
    await turnOffPerformance.click();
    await waitForText('.toast', '모드 4개를 껐습니다');
    await waitForText('.toast', '끄지 않은 성능 모드: Sodium (‘셰이더 모드’ 모드에 필요)');
    assert.deepEqual(fs.readdirSync(modsDir).sort(), [...managedMods(...Object.values(performanceFiles).filter((name) => name !== performanceFiles.sodium)), 'e2e-needs-1.0.jar'].sort());
    await shot('home-performance-off');
    await page.locator('.toast .button', { hasText: '되돌리기' }).click();
    await waitForText('.toast', '모드 4개를 켰습니다');
    fs.rmSync(path.join(modsDir, 'e2e-needs-1.0.jar'));
    await toastGone();
    await turnOffPerformance.click();
    await waitForText('.toast', '모드 5개를 껐습니다');
    assert.deepEqual(fs.readdirSync(modsDir).sort(), managedMods(...Object.values(performanceFiles)));
    await turnOffPerformance.click();
    await waitForText('.toast', '켜져 있는 성능 모드가 없습니다.');
    await page.locator('.toast .button', { hasText: '되돌리기' }).click();
    await waitForText('.toast', '모드 5개를 켰습니다');
    assert.deepEqual(fs.readdirSync(modsDir).sort(), managedMods());
    await toastGone();
    // 그사이 다른 프로필을 골랐으면 버튼을 두지 않는다 (로그 폴더와 설치 복구는 고른 프로필에 일한다).
    await gameEnded('p-other000');
    await page.waitForFunction(() => document.querySelectorAll('#home-notice .button').length === 0);
    assert.match(await text('#home-notice'), /게임이 오류로 종료됐습니다 \(코드 1\)/);

    // ── 스크린샷 (알약으로 여는 페이지): 없을 때 안내문 → 생기면 최신순 썸네일, 누르면 크게 보기 ──
    // 창은 홈(프로필마다 폴더 한 칸)에서 열린다. 프로필은 하나뿐이고 아직 스크린샷이 없어 0장이다.
    const shotsWindow = await openPage('screenshots');
    // 경로 줄의 칸들을 공백으로 이은 글: 홈은 `~`, 폴더 안은 `~ / <이름>`
    const shotsPath = () => shotsWindow.locator('#screenshots-path').evaluate((node) => [...node.children].map((child) => child.textContent).join(' '));
    const homeCards = () => shotsWindow.locator('#screenshots-folders .shot-folder').count();
    await shotsWindow.locator('#screenshots-folders .shot-folder').first().waitFor();
    assert.equal(await shotsWindow.locator('#screenshots-folders .shot-folder').count(), 1, '프로필 수만큼 폴더 칸');
    assert.equal(await shotsPath(), '~');
    assert.match(await text('#page-screenshots .page-title p'), /끌어다 놓으면 복사됩니다/, '끌어 놓아도 원본은 남는다');
    assert.equal(await shotsWindow.locator('#screenshots-back').isDisabled(), true, '홈에서는 뒤로 갈 곳이 없다');
    assert.equal(await shotsWindow.locator('#screenshots-grid').isHidden(), true, '격자는 폴더 안에서만 보인다');
    assert.equal(await shotsWindow.locator('#screenshots-order').isHidden(), true, '정렬은 폴더 안에서만 보인다');
    assert.equal(await shotsWindow.locator('#screenshots-folders .shot-folder .shot-folder-count').innerText(), '0장');
    assert.equal(await shotsWindow.locator('#screenshots-folders .shot-folder .shot-name').innerText(), '1.21.4 Fabric');
    assert.equal(await shotsWindow.locator('#screenshots-folders .shot-folder .shot-meta').first().innerText(), '1.21.4 · Fabric');
    assert.equal(await shotsWindow.locator('#screenshots-folders .shot-folder .folder-empty').count(), 1, '스크린샷이 없으면 빈 폴더 그림');
    await shot('screenshots-home-empty');

    // 폴더 안: 없을 때 안내문.
    await shotsWindow.locator('#screenshots-folders .shot-folder').first().click();
    await waitForText('#screenshots-grid .empty', '아직 스크린샷이 없습니다.');
    assert.equal(await shotsPath(), '~ / 1.21.4 Fabric', '경로 줄');
    assert.equal(await shotsWindow.locator('#screenshots-pages').isHidden(), true, '한 쪽뿐이면 쪽 번호를 숨긴다');
    await shot('screenshots-empty');
    await shotsWindow.locator('#screenshots-back').click();
    await shotsWindow.locator('#screenshots-folders .shot-folder').first().waitFor();

    const screenshotsDir = path.join(profileDir, 'screenshots');
    fs.mkdirSync(screenshotsDir, { recursive: true });
    const picture = path.join(launcherDir, 'resources', 'icon.png');

    // 두 장의 크기를 다르게 해서 무엇을 복사했는지 알 수 있게 한다.
    for (const [name, seconds, image] of [['2026-01-01_10.00.00.png', 1000, encodePng(160, 90, (x, y) => [x, y * 2, 120, 255])], ['2026-01-02_10.00.00.png', 2000, fs.readFileSync(picture)]]) {
      fs.writeFileSync(path.join(screenshotsDir, name), image);
      fs.utimesSync(path.join(screenshotsDir, name), seconds, seconds);
    }

    fs.writeFileSync(path.join(screenshotsDir, 'notes.txt'), '그림이 아님');
    // 홈의 새로 고침: 1.21.4 칸이 2장(그림이 아닌 파일은 세지 않는다)과 가장 최근 1장의 썸네일을 보여 준다.
    await shotsWindow.locator('#screenshots-refresh').click();
    await shotsWindow.waitForFunction(() => document.querySelector('#screenshots-folders .shot-folder .shot-folder-count')?.textContent === '2장');
    await shotsWindow.waitForFunction(() => [...document.querySelectorAll('#screenshots-folders .shot-folder img.shot-thumb')].every((image) => image.naturalWidth > 0));
    assert.equal(await shotsWindow.locator('#screenshots-folders .shot-folder img.shot-thumb').count(), 1, '폴더 칸에 썸네일');
    assert.equal(await shotsWindow.locator('#screenshots-folders .shot-folder[data-profile-id]').count(), 1);
    await shot('screenshots-home');
    await shotsWindow.locator('#screenshots-folders .shot-folder', { hasText: '1.21.4 Fabric' }).click();
    assert.equal(await shotsPath(), '~ / 1.21.4 Fabric');
    await shotsWindow.waitForFunction(() => document.querySelectorAll('#screenshots-grid .shot').length === 2);
    assert.equal(await shotsWindow.locator('#screenshots-grid').isVisible(), true);
    assert.equal(await shotsWindow.locator('#screenshots-folders').isHidden(), true, '폴더 안에서는 홈 격자를 숨긴다');
    assert.deepEqual(await shotsWindow.locator('#screenshots-grid .shot-name').allInnerTexts(), ['2026-01-02_10.00.00.png', '2026-01-01_10.00.00.png']);
    // 목록에는 이름·크기·시각만 있고 썸네일은 칸마다 따로 온다.
    const thumbnailsShown = (count) =>
      shotsWindow.waitForFunction((expected) => {
        const images = [...document.querySelectorAll('#screenshots-grid img.shot-thumb')];
        return images.length === expected && images.every((image) => image.naturalWidth > 0);
      }, count);
    await thumbnailsShown(2);
    const listed = await shotsWindow.evaluate(() => window.cafeteria.listScreenshots(0, 'newest', state.screenshots.profileId));
    assert.deepEqual(Object.keys(listed.data.items[0]).sort(), ['modified', 'name', 'size']);
    await shot('screenshots-grid');

    await shotsWindow.locator('#screenshots-grid .shot').first().click();
    const screenshotDialog = shotsWindow.locator('#screenshot-dialog');
    await screenshotDialog.waitFor();
    assert.equal(await text('#screenshot-name'), '2026-01-02_10.00.00.png');
    await shotsWindow.waitForFunction(() => document.querySelector('#screenshot-image').naturalWidth > 0);
    await shot('screenshots-preview');
    // 크게 보기: → 로 다음 스크린샷, ← 로 돌아오고, + 로 확대하면 창 밖 끌기 대신 옮겨 보기가 된다.
    assert.equal(await text('#screenshot-position'), '1 / 2');
    // [복사] 와 Ctrl+C 는 보고 있는 그림을 클립보드에 넣는다. 다른 그림으로 넘기면 버튼의 글이 되돌아온다.
    const copyButton = shotsWindow.locator('#screenshot-copy');
    const takeCopied = () =>
      app.evaluate(async ({ clipboard, nativeImage }) => {
        const [item] = await clipboard.read();

        if (!item || !item.types.includes('image/png')) {
          return null;
        }

        // 내용은 read 가 아니라 getType 을 부를 때 클립보드에서 읽는다. 그래서 다 읽은 뒤에 비운다.
        const picture = await item.getType('image/png');
        const { width, height } = nativeImage.createFromBuffer(Buffer.from(await picture.arrayBuffer())).getSize();
        clipboard.clear();
        return [width, height];
      });
    assert.equal(await takeCopied(), null);
    // 가장 작은 창에서도 크게 보기의 버튼이 창 안에 다 보인다.
    const shotsWindowSize = await shotsWindow.evaluate(() => [window.innerWidth, window.innerHeight]);
    const insideWindow = (...selectors) =>
      shotsWindow.evaluate((list) => {
        const inside = ({ left, top, right, bottom }) => left >= 0 && top >= 0 && right <= window.innerWidth && bottom <= window.innerHeight;
        return list.filter((selector) => !inside(document.querySelector(selector).getBoundingClientRect()));
      }, selectors);
    await resizeWindow(640, 440, shotsWindow);
    assert.deepEqual(await insideWindow('#screenshot-name', '#screenshot-zoom-out', '#screenshot-copy', '#screenshot-close'), []);
    await shot('screenshots-preview-minimum-window');
    await resizeWindow(...shotsWindowSize, shotsWindow);
    await copyButton.click();
    await waitForText('#screenshot-copy', '복사됨');
    assert.deepEqual(await takeCopied(), [512, 512]);
    await shotsWindow.keyboard.press('ArrowRight');
    await shotsWindow.waitForFunction(() => document.querySelector('#screenshot-name').textContent === '2026-01-01_10.00.00.png');
    assert.equal(await copyButton.innerText(), '복사');
    await shotsWindow.keyboard.press('Control+c');
    await waitForText('#screenshot-copy', '복사됨');
    assert.deepEqual(await takeCopied(), [160, 90]);
    assert.equal(await text('#screenshot-position'), '2 / 2');
    assert.equal(await shotsWindow.locator('#screenshot-next').isDisabled(), true, '마지막 스크린샷에서는 다음 버튼을 쓸 수 없다');
    await shotsWindow.locator('#screenshot-prev').click();
    await shotsWindow.waitForFunction(() => document.querySelector('#screenshot-name').textContent === '2026-01-02_10.00.00.png');
    await shotsWindow.locator('#screenshot-zoom-in').click();
    assert.equal(await text('#screenshot-zoom-level'), '125%');
    assert.equal(await shotsWindow.evaluate(() => document.querySelector('#screenshot-image').draggable), false, '확대한 동안은 창 밖 끌기를 하지 않는다');
    await shot('screenshots-zoomed');
    await shotsWindow.locator('#screenshot-zoom-reset').click();
    assert.equal(await text('#screenshot-zoom-level'), '100%');
    // 지우기: 물음에서 취소하면 파일이 그대로다 (휴지통으로 옮기기는 CI 의 리눅스에 휴지통이 없을 수 있어 여기서 하지 않는다).
    dismissNextDialog = true;
    await shotsWindow.locator('#screenshot-delete').click();
    assert.equal(fs.existsSync(path.join(screenshotsDir, '2026-01-02_10.00.00.png')), true, '취소했는데 스크린샷이 지워졌다');
    assert.equal(await shotsWindow.locator('#screenshots-grid .shot-delete').count(), 2, '카드마다 삭제 버튼이 있다');
    await shotsWindow.locator('#screenshot-close').click();
    await screenshotDialog.waitFor({ state: 'hidden' });

    // 오래된순으로 바꾸면 순서가 뒤집힌다.
    await shotsWindow.locator('#screenshots-order').selectOption('oldest');
    await shotsWindow.waitForFunction(() => document.querySelector('#screenshots-grid .shot-name')?.textContent === '2026-01-01_10.00.00.png');
    await shotsWindow.locator('#screenshots-order').selectOption('newest');
    await shotsWindow.waitForFunction(() => document.querySelector('#screenshots-grid .shot-name')?.textContent === '2026-01-02_10.00.00.png');

    // 한 쪽(24장)을 넘으면 쪽 번호가 나오고, 2쪽을 누르면 나머지가 보인다.
    for (let i = 0; i < 25; i++) {
      const name = `2025-06-01_10.00.${String(i).padStart(2, '0')}.png`;
      fs.copyFileSync(picture, path.join(screenshotsDir, name));
      fs.utimesSync(path.join(screenshotsDir, name), 100 + i, 100 + i);
    }

    // 썸네일을 만든 그림(리눅스에서는 그림을 읽어 줄인다)과, 화면이 한꺼번에 청한 썸네일의 수를 적어 둔다. 겹치는 것이 보이게 답을 늦춘다.
    await app.evaluate(({ ipcMain, nativeImage, shell }) => {
      const handlers = ipcMain._invokeHandlers;
      const { createFromPath } = nativeImage;
      const { trashItem } = shell;
      const thumbnail = handlers.get('screenshots:thumbnail');
      const seen = { made: [], asked: 0, now: 0, most: 0, locked: '' };
      globalThis.e2eShots = seen;
      nativeImage.createFromPath = (file) => {
        seen.made.push(file.split(/[\\/]/).pop());
        return createFromPath(file);
      };
      handlers.set('screenshots:thumbnail', async (...args) => {
        seen.asked += 1;
        seen.now += 1;
        seen.most = Math.max(seen.most, seen.now);
        await new Promise((resolve) => setTimeout(resolve, 100));
        seen.now -= 1;
        return thumbnail(...args);
      });
      // locked 로 끝나는 파일은 다른 프로그램이 쓰고 있는 것처럼 휴지통으로 옮기지 못한다.
      shell.trashItem = async (target) => {
        if (seen.locked && target.endsWith(seen.locked)) {
          throw new Error(`Failed to move item to trash: ${target}`);
        }

        return trashItem(target);
      };
      globalThis.e2eShotsRestore = () => {
        nativeImage.createFromPath = createFromPath;
        shell.trashItem = trashItem;
        handlers.set('screenshots:thumbnail', thumbnail);
      };
    });
    const takeMade = () => app.evaluate(() => globalThis.e2eShots.made.splice(0).sort());
    const shotNames = () => shotsWindow.locator('#screenshots-grid .shot-name').allInnerTexts();
    const oldShot = (number) => `2025-06-01_10.00.${String(number).padStart(2, '0')}.png`;
    const oldShots = (from, to) => Array.from({ length: to - from + 1 }, (_, index) => oldShot(from + index));

    await shotsWindow.locator('#screenshots-refresh').click();
    await shotsWindow.locator('#screenshots-pages').waitFor();
    await shotsWindow.waitForFunction(() => document.querySelectorAll('#screenshots-grid .shot').length === 24);
    await thumbnailsShown(24);
    assert.deepEqual(await takeMade(), oldShots(3, 24), '새로 보이는 칸의 썸네일만 만든다');
    assert.equal(await app.evaluate(() => globalThis.e2eShots.most), 4, '썸네일은 한 번에 넷씩 청한다');
    await shotsWindow.locator('#screenshots-pages .page-button', { hasText: '2' }).click();
    await shotsWindow.waitForFunction(() => document.querySelectorAll('#screenshots-grid .shot').length === 3);
    await thumbnailsShown(3);
    await shot('screenshots-page-2');
    assert.deepEqual(await takeMade(), oldShots(0, 2));
    // 곧바로 다른 쪽으로 넘기면 앞 쪽의 남은 썸네일은 청하지 않는다 (앞 쪽의 처음 넷과 2쪽의 셋).
    const asked = await app.evaluate(() => globalThis.e2eShots.asked);
    await shotsWindow.evaluate(async () => {
      await loadScreenshots(0);
      await loadScreenshots(1);
    });
    await thumbnailsShown(3);
    assert.equal((await app.evaluate(() => globalThis.e2eShots.asked)) - asked, 7);
    await shotsWindow.locator('#screenshots-pages .page-button', { hasText: '«' }).click();
    await shotsWindow.waitForFunction(() => document.querySelectorAll('#screenshots-grid .shot').length === 24);
    await thumbnailsShown(24);
    assert.deepEqual(await takeMade(), [], '본 적이 있는 썸네일은 다시 만들지 않는다');

    // 한 장을 지우면 그 칸만 없어지고 다음 쪽의 첫 장이 들어온다. 나머지 칸은 그대로고, 목록이 "불러오는 중" 으로 바뀌지 않는다.
    const shotCard = (name) => shotsWindow.locator('#screenshots-grid .shot', { hasText: name });
    const shotGone = (name) => shotCard(name).waitFor({ state: 'detached' });
    await shotsWindow.evaluate(() => {
      const grid = document.querySelector('#screenshots-grid');
      const seen = (globalThis.e2eGrid = { cards: new Set(grid.children), loading: 0 });
      new MutationObserver(() => {
        seen.loading += grid.querySelectorAll('.empty').length;
      }).observe(grid, { childList: true });
    });
    await takeTrashed();
    await shotCard(oldShot(24)).locator('.shot-delete').click();
    await shotGone(oldShot(24));
    await thumbnailsShown(24);
    assert.deepEqual(await takeTrashed(), [path.join(screenshotsDir, oldShot(24))]);
    assert.deepEqual(await shotNames(), ['2026-01-02_10.00.00.png', '2026-01-01_10.00.00.png', ...oldShots(2, 23).reverse()]);
    assert.deepEqual(await takeMade(), [], '나머지 칸의 썸네일을 다시 만들지 않는다');
    assert.deepEqual(
      await shotsWindow.evaluate(() => {
        const { cards, loading } = globalThis.e2eGrid;
        return [[...document.querySelectorAll('#screenshots-grid .shot')].filter((card) => cards.has(card)).length, loading];
      }),
      [23, 0],
    );

    // 여러 장 지우기: 왼쪽 위 네모로 고르기 시작하면 그다음부터는 칸을 눌러도 고른다. 다른 쪽에서 고른 것도 함께 센다.
    const pickedBar = shotsWindow.locator('#screenshots-picked');
    const pickedCount = () => text('#screenshots-picked-count');
    const pickedShots = () => shotsWindow.locator('#screenshots-grid .shot.picked .shot-name').allInnerTexts();
    assert.equal(await pickedBar.isHidden(), true);
    await shotCard(oldShot(23)).locator('.shot-pick').click();
    await shotCard(oldShot(22)).click();
    await shotCard(oldShot(21)).click();
    assert.equal(await pickedCount(), '3장 선택');
    assert.equal(await screenshotDialog.isHidden(), true, '고르는 동안에는 눌러도 크게 보지 않는다');
    await shotCard(oldShot(21)).click();
    assert.deepEqual([await pickedCount(), await pickedShots()], ['2장 선택', [oldShot(23), oldShot(22)]], '한 번 더 누르면 빠진다');
    await shot('screenshots-picking');
    await resizeWindow(640, 440, shotsWindow);
    assert.deepEqual(await insideWindow('#screenshots-picked-count', '#screenshots-picked-cancel', '#screenshots-picked-delete'), []);
    await shot('screenshots-picking-minimum-window');
    await resizeWindow(...shotsWindowSize, shotsWindow);
    await shotsWindow.locator('#screenshots-pages .page-button', { hasText: '2' }).click();
    await shotCard(oldShot(0)).click();
    assert.deepEqual([await pickedCount(), await pickedShots()], ['3장 선택', [oldShot(0)]]);

    // 확인은 한 번이고, 옮기지 못한 것만 고른 채로 남는다. 알림에는 PC 의 경로가 없다.
    const questions = [];
    const noteQuestion = (dialog) => questions.push(dialog.message());
    shotsWindow.on('dialog', noteQuestion);
    await app.evaluate((_electron, name) => {
      globalThis.e2eShots.locked = name;
    }, oldShot(22));
    await shotsWindow.locator('#screenshots-picked-delete').click();
    await waitForText('.toast.error', '1장은 휴지통으로 옮기지 못했습니다');
    shotsWindow.off('dialog', noteQuestion);
    assert.deepEqual(questions, ['스크린샷 3장을 삭제할까요?\n파일은 휴지통으로 이동합니다.']);
    assert.deepEqual(await takeTrashed(), [oldShot(23), oldShot(0)].map((name) => path.join(screenshotsDir, name)));
    assert.equal((await text('.toast.error .toast-text')).includes(root), false);
    await shotsWindow.waitForFunction(() => document.querySelectorAll('#screenshots-grid .shot').length === 24);
    assert.deepEqual([await pickedCount(), await pickedShots()], ['1장 선택', [oldShot(22)]]);
    assert.deepEqual(await shotNames(), ['2026-01-02_10.00.00.png', '2026-01-01_10.00.00.png', ...oldShots(1, 22).reverse()], '남은 것이 한 쪽이면 그 쪽을 보여 준다');
    await toastGone();
    await shot('screenshots-picked-failed');

    // [선택 취소] 와 Esc 는 고르기만 그만둔다. 고르지 않을 때의 Esc 는 창을 닫는다.
    await shotsWindow.locator('#screenshots-picked-cancel').click();
    assert.deepEqual([await pickedBar.isHidden(), await shotsWindow.locator('#screenshots-refresh').isVisible(), await pickedShots()], [true, true, []]);
    await shotCard(oldShot(22)).locator('.shot-pick').click();
    assert.equal(await shotsWindow.locator('#screenshots-refresh').isVisible(), false, '고르는 동안에는 머리 줄에 고른 장 수와 [삭제] 가 보인다');
    await shotsWindow.keyboard.press('Escape');
    await pickedBar.waitFor({ state: 'hidden' });
    assert.equal(shotsWindow.isClosed(), false);
    assert.equal(await shotCard(oldShot(22)).locator('.shot-pick').isChecked(), false);
    await app.evaluate(() => globalThis.e2eShotsRestore());

    // 화면은 파일 이름으로만 가리킬 수 있다. 폴더 밖이나 그림이 아닌 파일은 거절한다. 여러 장 가운데 하나만 그래도 한 장도 지우지 않는다.
    const viewedProfileId = await shotsWindow.evaluate(() => state.screenshots.profileId);

    for (const name of ['../options.txt', '../a.png', '..\\x.png', path.join(screenshotsDir, '2026-01-01_10.00.00.png'), 'notes.txt']) {
      const refused = await shotsWindow.evaluate(
        async ([value, id]) => {
          const { viewScreenshot, screenshotThumbnail, copyScreenshot, deleteScreenshots } = window.cafeteria;
          const answers = [viewScreenshot(value, id), screenshotThumbnail(value, id), copyScreenshot(value, id), deleteScreenshots(['2026-01-01_10.00.00.png', value], id)];
          return (await Promise.all(answers)).map((answer) => (answer.ok ? 'ok' : answer.error.code));
        },
        [name, viewedProfileId],
      );
      assert.deepEqual(refused, ['BAD_REQUEST', 'BAD_REQUEST', 'BAD_REQUEST', 'BAD_REQUEST'], name);
    }

    assert.deepEqual(await takeTrashed(), []);

    // ── 뒤로가기 ──
    const insideFolder = async () => (await shotsWindow.locator('#screenshots-folders').isHidden()) && (await shotsPath()) === '~ / 1.21.4 Fabric';
    const atHome = async () => {
      await shotsWindow.locator('#screenshots-folders .shot-folder').first().waitFor();
      assert.equal(await shotsPath(), '~');
    };
    // 정렬 목록(입력칸)에서 Backspace 는 뒤로가기가 아니다.
    await shotsWindow.locator('#screenshots-order').focus();
    await shotsWindow.keyboard.press('Backspace');
    await shotsWindow.waitForTimeout(300);
    assert.equal(await insideFolder(), true, '입력칸에서 Backspace 로 홈으로 가면 안 된다');
    await shotsWindow.locator('#screenshots-order').evaluate((node) => node.blur());
    // 크게 보기가 열려 있으면 뒤로가기는 그것부터 닫는다 (Backspace).
    await shotsWindow.locator('#screenshots-grid .shot').first().click();
    await screenshotDialog.waitFor();
    await shotsWindow.waitForFunction(() => document.querySelector('#screenshot-image').naturalWidth > 0);
    await shotsWindow.keyboard.press('Backspace');
    await screenshotDialog.waitFor({ state: 'hidden' });
    assert.equal(await insideFolder(), true, '크게 보기만 닫히고 폴더 안에 남는다');
    // Alt+← 는 크게 보기에서 앞 스크린샷으로 넘기지 않고 뒤로간다.
    await shotsWindow.locator('#screenshots-grid .shot').nth(1).click();
    await screenshotDialog.waitFor();
    await shotsWindow.waitForFunction(() => document.querySelector('#screenshot-name').textContent !== '');
    const viewedName = await text('#screenshot-name');
    await shotsWindow.keyboard.press('Alt+ArrowLeft');
    await screenshotDialog.waitFor({ state: 'hidden' });
    assert.equal(viewedName.length > 0 && (await insideFolder()), true);
    // ← 버튼으로 홈.
    await shotsWindow.locator('#screenshots-back').click();
    await atHome();
    assert.equal(await shotsWindow.locator('#screenshots-back').isDisabled(), true);
    // 다시 들어가서 Backspace 로 홈.
    await shotsWindow.locator('#screenshots-folders .shot-folder').first().click();
    await shotsWindow.waitForFunction(() => document.querySelectorAll('#screenshots-grid .shot').length === 24);
    await shotsWindow.keyboard.press('Backspace');
    await atHome();
    // 여러 장 고르는 네모에 초점이 있어도 된다 (글을 쓰는 칸이 아니다).
    await shotsWindow.locator('#screenshots-folders .shot-folder').first().click();
    await shotsWindow.locator('#screenshots-grid .shot-pick').first().press('Backspace');
    await atHome();
    // 홈에서 다시 Backspace 를 눌러도 아무 일이 없다.
    await shotsWindow.keyboard.press('Backspace');
    assert.equal(await shotsPath(), '~');
    // 마우스 뒤로 버튼(button 3)과 경로 줄의 `~` 칸.
    await shotsWindow.locator('#screenshots-folders .shot-folder').first().click();
    await shotsWindow.waitForFunction(() => document.querySelectorAll('#screenshots-grid .shot').length === 24);
    await shotsWindow.evaluate(() => window.dispatchEvent(new MouseEvent('mouseup', { button: 3, bubbles: true, cancelable: true })));
    await atHome();
    await shotsWindow.locator('#screenshots-folders .shot-folder').first().click();
    await shotsWindow.waitForFunction(() => document.querySelectorAll('#screenshots-grid .shot').length === 24);
    await shotsWindow.locator('#screenshots-path [data-crumb="home"]').click();
    await atHome();
    await shot('screenshots-home-again');

    // 프로필 id 가 없거나 모르는 값이면 메인이 NO_PROFILE 로 거절한다 (고른 프로필로 대신 답하지 않는다).
    for (const request of [() => window.cafeteria.listScreenshots(0, 'newest'), () => window.cafeteria.listScreenshots(0, 'newest', 'no-such-profile'), () => window.cafeteria.viewScreenshot('a.png'), () => window.cafeteria.screenshotThumbnail('a.png'), () => window.cafeteria.copyScreenshot('a.png'), () => window.cafeteria.deleteScreenshots(['a.png']), () => window.cafeteria.openScreenshotsFolder()]) {
      const refused = await shotsWindow.evaluate(request);
      assert.equal(refused.ok, false, String(request));
      assert.equal(refused.error.code, 'NO_PROFILE', String(request));
    }

    // 보던 프로필이 없어지면 홈으로: 폴더 안에서 그 프로필이 사라진 것처럼(없는 id) 다시 읽으면 NO_PROFILE 을 받고 홈으로 간다.
    await shotsWindow.locator('#screenshots-folders .shot-folder').first().click();
    await shotsWindow.waitForFunction(() => document.querySelectorAll('#screenshots-grid .shot').length === 24);
    await shotsWindow.evaluate(() => {
      state.screenshots.profileId = 'gone-profile';
    });
    await shotsWindow.locator('#screenshots-refresh').click();
    await atHome();
    assert.equal(await shotsWindow.locator('.toast.error').count(), 0, '홈으로 돌아올 때 오류를 띄우지 않는다');

    // 런처에서 프로필을 하나 만들면 (profiles-changed) 스크린샷 창의 홈 칸이 하나 늘어난다. 새 칸은 0장이다.
    // 여기서는 스크린샷 창이 알림을 받는지만 보므로, 프로필 탭을 거치지 않고 런처 창에서 화면이 쓰는 함수를 바로 부른다.
    const before = await homeCards();
    const created = await page.evaluate(() => window.cafeteria.createProfile({ name: '1.20.1 바닐라', minecraft: '1.20.1', loader: 'vanilla' }));
    assert.equal(created.ok, true, JSON.stringify(created));
    await shotsWindow.waitForFunction((count) => document.querySelectorAll('#screenshots-folders .shot-folder').length === count, before + 1);
    assert.deepEqual(await shotsWindow.locator('#screenshots-folders .shot-folder .shot-name').allInnerTexts(), ['1.21.4 Fabric', '1.20.1 바닐라']);
    assert.equal(await shotsWindow.locator('#screenshots-folders .shot-folder .shot-folder-count').last().innerText(), '0장');
    assert.equal(await shotsWindow.locator('#screenshots-folders .shot-folder .shot-meta').nth(2).innerText(), '1.20.1 · 바닐라');
    await shot('screenshots-home-two-profiles');

    // 폴더를 읽을 수 없는 칸(screenshots 자리에 파일)은 누를 수 없게 그리고 장 수 대신 "폴더를 읽을 수 없음" 을 보인다.
    // 눌러도 폴더 안으로 들어가지 않고 오류도 띄우지 않는다 (누를 수 없는 칸이라 클릭은 강제로 보낸다).
    const vanillaShots = path.join(gameDir, 'profiles', '1.20.1-vanilla', 'screenshots');
    fs.writeFileSync(vanillaShots, '폴더가 아님');
    await shotsWindow.locator('#screenshots-refresh').click();
    const unreadableCard = shotsWindow.locator('#screenshots-folders .shot-folder', { hasText: '1.20.1 바닐라' });
    await unreadableCard.locator('.shot-folder-count', { hasText: '폴더를 읽을 수 없음' }).waitFor({ timeout: 15_000 });
    assert.equal(await unreadableCard.getAttribute('aria-disabled'), 'true');
    assert.equal(await unreadableCard.getAttribute('tabindex'), null, '읽을 수 없는 칸은 키보드로 고를 수 없다');
    assert.equal(await shotsWindow.locator('#screenshots-folders .shot-folder', { hasText: '1.21.4 Fabric' }).getAttribute('aria-disabled'), null);
    await unreadableCard.click({ force: true });
    await shotsWindow.waitForTimeout(500);
    assert.equal(await shotsPath(), '~', '읽을 수 없는 칸을 눌러도 홈에 남는다');
    assert.equal(await shotsWindow.locator('.toast.error').count(), 0, '읽을 수 없는 칸을 눌러도 오류를 띄우지 않는다');
    await shot('screenshots-home-unreadable');
    fs.rmSync(vanillaShots);

    fs.rmSync(screenshotsDir, { recursive: true });

    await closePageWindow(shotsWindow, () => shotsWindow.locator('.page:not([hidden]) .page-close').click());

    // ── 모드 찾기: Modrinth 인기순 → 검색 → 설치 ──
    await nav('browse');
    await page.locator('#browse-results .row').first().waitFor({ timeout: 60_000 });
    assert.equal(await page.locator('#browse-results .row').count(), 20);
    const foundRow = (title) => page.locator('#browse-results .row').filter({ has: page.locator('.row-title', { hasText: new RegExp(`^${title}\\s`) }) }).first();
    // 런처가 늘 넣어 주는 Fabric API 는 받을 것이 없다.
    const fabricApiButton = foundRow('Fabric API').locator('.button.primary');
    assert.deepEqual([await fabricApiButton.innerText(), await fabricApiButton.isDisabled()], ['기본 설치됨', true]);
    await shot('browse-popular');

    // 인터넷이 끊기면 까닭과 [다시 시도] 가 보이고, 누르면 같은 것을 다시 받는다.
    const browseError = page.locator('#browse-results .empty');
    const retry = browseError.locator('.button', { hasText: '다시 시도' });
    await fakeServers('offline');
    await page.locator('#browse-more').click();
    await waitForText('#browse-results .empty', '서버에 연결하지 못했습니다');
    await retry.click();
    await retry.waitFor();
    assert.deepEqual([await browseError.count(), await page.locator('#browse-results .row').count()], [1, 20], '또 실패해도 안내는 하나고 받아 둔 목록은 그대로다');
    await browseError.scrollIntoViewIfNeeded();
    await shot('browse-offline');
    await fakeServers(null);
    await retry.click();
    await page.waitForFunction(() => document.querySelectorAll('#browse-results .row').length === 40, null, { timeout: 60_000 });
    assert.deepEqual([await browseError.count(), await page.locator('#browse-more').isVisible()], [0, true], '[더 보기] 가 다시 보인다');

    // 다른 탭에 다녀와도 보던 자리 그대로다. 처음 여는 탭은 맨 위에서 시작한다.
    const scrolled = () => page.evaluate(() => document.querySelector('.content').scrollTop);
    await page.evaluate(() => {
      document.querySelector('.content').scrollTop = 900;
    });
    await nav('mods');
    await page.locator('#view-mods.active').waitFor();
    assert.equal(await scrolled(), 0);
    await nav('browse');
    await page.locator('#view-browse.active').waitFor();
    assert.equal(await scrolled(), 900);

    await page.locator('#browse-query').fill('sodium');
    await fakeServers('offline');
    await page.locator('#browse-form button[type="submit"]').click();
    await retry.waitFor();
    await fakeServers(null);
    await retry.click();
    await waitForText('#browse-results .row-title', 'Sodium');
    // 런처가 넣은 성능 모드(Sodium)는 이미 있는 것으로 보인다. Sodium 이 필요한 모드를 받아도 Sodium 은 따로 받지 않는다.
    assert.deepEqual([await foundRow('Sodium').locator('.button.primary').innerText(), await foundRow('Sodium').locator('.button.primary').isDisabled()], ['설치됨', true]);
    const extraRow = foundRow('Sodium Extra');
    const installButton = extraRow.locator('.button.primary');
    assert.equal(await installButton.innerText(), '설치');
    await installButton.click();
    await extraRow.locator('.button.primary', { hasText: '설치됨' }).waitFor({ timeout: 120_000 });
    await waitForText('.toast.success', 'Sodium Extra 설치 완료');
    assert.equal(
      await page.locator('.toast.success .toast-text', { hasText: 'Sodium Extra 설치 완료' }).first().innerText(),
      'Sodium Extra 설치 완료',
      '고른 프로필에 그대로 넣었으면 프로필 이름을 적지 않는다',
    );
    const extraFile = fs.readdirSync(modsDir).find((name) => name.startsWith('sodium-extra-'));
    assert.ok(extraFile, 'Sodium Extra jar 가 mods 폴더에 있어야 한다');
    assert.deepEqual(fs.readdirSync(modsDir).filter((name) => name.startsWith('sodium-fabric-')), [performanceFiles.sodium]);
    await page.waitForFunction(() => document.querySelectorAll('#browse-results .row-icon:not(.placeholder)').length > 0);
    await page.waitForTimeout(800);
    await shot('browse-search-installed');

    // 다시 검색하면 처음부터 "설치됨" 으로 나온다
    await page.locator('#browse-form button[type="submit"]').click();
    await extraRow.locator('.button.primary', { hasText: '설치됨' }).waitFor({ timeout: 60_000 });
    assert.equal(await extraRow.locator('.button.primary').isDisabled(), true);

    // ── 내 모드: 끄기 / 켜기 / 삭제 ──
    await nav('mods');
    const extraMod = page.locator('#mods-list .row').filter({ hasText: 'sodium-extra-' });
    await extraMod.waitFor();
    assert.match(await extraMod.locator('.row-meta').innerText(), /^Modrinth · sodium-extra-/);
    await shot('mods-with-sodium-extra');
    await page.evaluate(() => {
      window.e2eModUpdates = 0;
      window.cafeteria.onModUpdates(() => {
        window.e2eModUpdates += 1;
      });
    });

    await extraMod.locator('.switch').click();
    await page.locator('#mods-list .row.disabled').waitFor();
    assert.ok(fs.existsSync(path.join(modsDir, `${extraFile}.disabled`)), '끄면 .disabled 로 바뀐다');
    await page.locator('#mods-list .row.disabled .switch').click();
    await page.locator('#mods-list .row.disabled').waitFor({ state: 'detached' });
    assert.ok(fs.existsSync(path.join(modsDir, extraFile)), '켜면 .jar 로 돌아온다');
    assert.equal(await page.evaluate(() => window.e2eModUpdates), 0, '새 버전 목록에 없는 모드를 끄고 켜면 새 버전 알림이 오지 않는다');

    // 삭제하면 파일은 휴지통으로 간다.
    const modRemoveAsked = page.waitForEvent('dialog');
    await extraMod.locator('.button.danger').click();
    assert.equal((await modRemoveAsked).message(), '‘Sodium Extra’ 모드를 삭제할까요?\n파일은 휴지통으로 이동합니다.');
    await waitForText('.toast.success', 'Sodium Extra 모드를 삭제했습니다');
    await extraMod.waitFor({ state: 'detached' });
    assert.deepEqual(await takeTrashed(), [path.join(modsDir, extraFile)]);
    assert.equal(fs.existsSync(path.join(modsDir, extraFile)), false, '삭제하면 파일이 없어진다');
    await toastGone();
    // 모드 찾기로 돌아가면 지운 모드는 다시 [설치] 다 (찾은 목록은 그대로).
    await nav('browse');
    await extraRow.locator('.button.primary', { hasText: /^설치$/ }).waitFor();
    assert.equal(await extraRow.locator('.button.primary').isDisabled(), false);
    await nav('mods');

    // ── 내 모드: 밖에서 넣고 지운 jar 는 런처로 돌아오면 목록에 맞춰진다 ──
    putModJar('outside-1.0.jar', { id: 'outside', name: '밖에서 넣은 모드', version: '1.0' });
    await comeBack();
    await modRow('outside-1.0.jar').waitFor();
    // 바뀐 것이 없으면 다시 그리지 않는다.
    await modRow('outside-1.0.jar').evaluate((row) => {
      row.e2eSame = true;
    });
    await comeBack();
    await page.evaluate(() => window.cafeteria.listMods());
    await page.waitForTimeout(300);
    assert.equal(await modRow('outside-1.0.jar').evaluate((row) => row.e2eSame), true, '바뀐 것이 없으면 같은 줄이 그대로 있다');
    fs.rmSync(path.join(modsDir, 'outside-1.0.jar'));
    await comeBack();
    await modRow('outside-1.0.jar').waitFor({ state: 'detached' });

    // ── 내 모드: jar 끌어다 놓기 ──
    // 실제 경로가 붙은 File 객체를 만들기 위해 파일 입력 요소를 잠깐 쓰고, 그 파일들로 drop 이벤트를 보낸다.
    const localJar = path.join(root, 'my-local-mod.jar');
    const localZip = new AdmZip();
    localZip.addFile('fabric.mod.json', Buffer.from(JSON.stringify({ id: 'my-local-mod', name: '내가 만든 모드', version: '0.1' })));
    localZip.writeZip(localJar);
    const notJar = path.join(root, 'notes.txt');
    fs.writeFileSync(notJar, 'jar 가 아닌 파일');
    const refusedJars = ['cafeteria', 'fastpack'].map((id) => {
      const zip = new AdmZip();
      zip.addFile('fabric.mod.json', Buffer.from(JSON.stringify({ id, name: id, version: '1.0' })));
      zip.writeZip(path.join(root, `my-${id}.jar`));
      return path.join(root, `my-${id}.jar`);
    });
    await page.evaluate(() => {
      const input = document.createElement('input');
      input.type = 'file';
      input.multiple = true;
      input.id = 'e2e-files';
      document.body.append(input);
    });
    await page.locator('#e2e-files').setInputFiles([localJar, notJar, ...refusedJars]);
    await page.evaluate(() => {
      const transfer = new DataTransfer();

      for (const file of document.querySelector('#e2e-files').files) {
        transfer.items.add(file);
      }

      document.querySelector('#view-mods').dispatchEvent(new DragEvent('drop', { dataTransfer: transfer, bubbles: true, cancelable: true }));
    });
    await waitForText('.toast.success', '모드 1개를 추가했습니다.');
    await waitForText('.toast.error', 'notes.txt');
    assert.equal(
      await text('.toast.error .toast-text'),
      '추가하지 않았습니다:\nnotes.txt: jar 파일이 아닙니다\nmy-cafeteria.jar: 런처가 관리하는 모드입니다\nmy-fastpack.jar: Cafeteria 에 같은 기능이 들어 있습니다',
    );
    const localRow = page.locator('#mods-list .row').filter({ hasText: '내가 만든 모드' });
    await localRow.waitFor();
    assert.match(await localRow.locator('.row-meta').innerText(), /^직접 추가 · my-local-mod\.jar/);
    assert.ok(fs.existsSync(path.join(modsDir, 'my-local-mod.jar')));
    await shot('mods-dropped-file');
    await localRow.locator('.button.danger').click();
    await localRow.waitFor({ state: 'detached' });
    await page.locator('.toast').first().waitFor({ state: 'detached', timeout: 15_000 }).catch(() => {});
    await toastGone();
    await toastGone();

    // ── 내 모드: 이름을 바꿔서 넣은 실제 모드도 이름·아이콘이 나오고, Modrinth 에서 "설치됨"으로 인식된다 ──
    if (realModJar) {
      const renamed = path.join(root, 'my-renamed-mod.jar');
      fs.copyFileSync(realModJar, renamed);
      await page.locator('#e2e-files').setInputFiles([renamed]);
      await page.evaluate(() => {
        const transfer = new DataTransfer();
        transfer.items.add(document.querySelector('#e2e-files').files[0]);
        document.querySelector('#view-mods').dispatchEvent(new DragEvent('drop', { dataTransfer: transfer, bubbles: true, cancelable: true }));
      });
      const realRow = page.locator('#mods-list .row').filter({ hasText: 'my-renamed-mod.jar' });
      await realRow.waitFor();
      assert.match(await realRow.locator('.row-title').innerText(), /^Xaero's Minimap/);
      assert.equal(await realRow.locator('img.row-icon').count(), 1, '모드 아이콘이 보여야 한다');
      await page.waitForFunction(() => document.querySelector('#mods-list img.row-icon').naturalWidth > 0);
      await toastGone();
      await shot('mods-custom-mod-icon');

      // 파일 해시로 Modrinth 프로젝트를 알아내면 검색 화면에서도 설치된 것으로 표시된다
      for (let i = 0; i < 100; i++) {
        const index = fs.existsSync(path.join(profileDir, 'cafeteria-mods.json')) ? readJson(path.join(profileDir, 'cafeteria-mods.json')) : { files: {} };

        if (index.files['my-renamed-mod.jar'] && index.files['my-renamed-mod.jar'].origin === 'modrinth') {
          break;
        }

        await page.waitForTimeout(200);
      }

      assert.equal(readJson(path.join(profileDir, 'cafeteria-mods.json')).files['my-renamed-mod.jar'].projectId, '1bokaNcj');
      await nav('browse');
      await page.locator('#browse-query').fill("xaero's minimap");
      await page.locator('#browse-form button[type="submit"]').click();
      const xaeroRow = page.locator('#browse-results .row').filter({ has: page.locator('.row-title', { hasText: /^Xaero's Minimap\s/ }) }).first();
      await xaeroRow.locator('.button.primary', { hasText: '설치됨' }).waitFor({ timeout: 60_000 });
      await nav('mods');
      await realRow.locator('.button.danger').click();
      await realRow.waitFor({ state: 'detached' });
      await toastGone();
    }

    // ── 내 모드: 새 버전 확인 → 업데이트 ──
    // Modrinth 에 올라와 있는 모드 두 개(Reese's Sodium Options, Chat Heads)의 예전 버전을 "직접 넣은 모드"처럼 넣어 두고,
    // 어느 사이트에도 없는 직접 만든 모드도 하나 둔다.
    const modrinthApi = require(path.join(launcherDir, 'src', 'main', 'sources', 'modrinth'));
    const launcherHttp = require(path.join(launcherDir, 'src', 'main', 'http'));
    const outdated = [];

    for (const [projectId, title] of [['Bh37bMuy', "Reese's Sodium Options"], ['Wb5oqrBJ', 'Chat Heads']]) {
      const releases = (await modrinthApi.listVersions(projectId, { minecraft: '1.21.4' })).filter((candidate) => candidate.version_type === 'release');
      assert.ok(releases.length >= 2, `${title} 의 1.21.4 용 정식 버전이 둘 이상 있어야 한다`);
      const old = await modrinthApi.describeVersion(releases[releases.length - 1], title);
      await launcherHttp.download(old.url, path.join(modsDir, old.fileName), { allowedHosts: ['cdn.modrinth.com'], hashes: old.hashes });
      outdated.push({ title, oldFile: old.fileName, newest: releases[0].version_number, newestFile: releases[0].files.find((file) => file.primary).filename });
    }

    localZip.writeZip(path.join(modsDir, 'my-local-mod.jar'));
    await nav('mods');
    assert.equal(await page.locator('#mods-update-badge').isHidden(), true, '확인하기 전에는 숫자 표시가 없다');
    await fakeServers('chat-heads-needs-krypton');
    await page.locator('#mods-check-updates').click();
    await waitForText('.toast', '업데이트할 모드가 2개 있습니다.');
    assert.equal(await text('#mods-update-badge'), '2');
    /** 내 모드 위쪽의 업데이트 줄에 보이는 글 (한 줄: 첫 마디와, 확인하지 못한 모드가 있으면 ` · ` 뒤에 그 수) 과 그 줄의 높이. */
    const updateBar = () =>
      page.locator('#mods-update-bar .update-bar-text').evaluate((node) => [node.innerText.replace(/\s+/g, ' ').trim(), node.getBoundingClientRect().height]);
    const [foundText, foundHeight] = await updateBar();
    assert.equal(foundText, '업데이트 2개 · 직접 추가한 모드 1개는 확인할 수 없습니다');
    assert.ok(foundHeight > 0 && foundHeight <= 24, `업데이트 줄은 한 줄이다 (${foundHeight}px)`);
    assert.equal(await page.locator('#mods-update-all').isVisible(), true);
    assert.match(await page.locator('#mods-update-bar .update-bar-text').getAttribute('title'), /직접 추가한 모드 1개는 확인할 수 없습니다: 내가 만든 모드/, '이름은 마우스를 올리면 보인다');
    const [optionsOld, headsOld] = outdated;
    const outdatedRow = page.locator('#mods-list .row').filter({ hasText: optionsOld.oldFile });
    assert.equal(await outdatedRow.locator('.chip.update').innerText(), `새 버전 ${optionsOld.newest}`);
    assert.equal(await page.locator('#mods-list .chip.update').count(), 2);
    await filterMods('업데이트');
    assert.deepEqual((await shownMods()).sort(), [optionsOld.oldFile, headsOld.oldFile].sort());
    await filterMods('전체');
    await toastGone();
    await shot('mods-updates-found');

    // "모두 업데이트": 몇 개째인지 보인다. 인터넷이 끊겨 모두 실패하면 까닭을 알리고 예전 파일은 그대로다.
    await fakeServers('offline');
    await watchText('#mods-update-all');
    await page.locator('#mods-update-all').click();
    await waitForText('.toast.error', '업데이트하지 못한 모드');
    await page.locator('#mods-update-all', { hasText: '모두 업데이트' }).waitFor();
    assert.deepEqual(await takeTexts(), ['1/2 업데이트 중', '2/2 업데이트 중', '모두 업데이트']);
    assert.ok([optionsOld, headsOld].every(({ oldFile }) => fs.existsSync(path.join(modsDir, oldFile))), '실패하면 예전 파일이 남는다');
    assert.equal(await text('#mods-update-badge'), '2');
    await fakeServers('chat-heads-needs-krypton');
    await toastGone();

    // 한 개만 업데이트: 새 파일로 바뀌고 예전 파일은 사라진다
    await outdatedRow.locator('.button.primary', { hasText: '업데이트' }).click();
    await waitForText('.toast.success', `Reese's Sodium Options ${optionsOld.newest} 업데이트 완료`);
    await waitForText('#mods-update-badge', '1');
    assert.equal(fs.existsSync(path.join(modsDir, optionsOld.oldFile)), false, '예전 파일은 지워진다');
    assert.ok(fs.existsSync(path.join(modsDir, optionsOld.newestFile)), '새 파일이 있어야 한다');
    assert.equal(readJson(path.join(profileDir, 'cafeteria-mods.json')).files[optionsOld.newestFile].source, 'modrinth');
    await toastGone();

    // 나머지는 "모두 업데이트"
    await page.locator('#mods-update-all').click();
    await waitForText('.toast.success', '모드 1개를 업데이트했습니다');
    // 새 버전에 새로 필요해진 모드는 함께 받고, 무엇을 받았는지 알린다.
    await waitForText('.toast', '함께 필요한 모드를 설치했습니다: Krypton');
    await fakeServers(null);
    const krypton = fs.readdirSync(modsDir).find((name) => name.startsWith('krypton-'));
    assert.ok(krypton, 'Krypton 도 mods 폴더에 있어야 한다');
    await page.locator('#mods-update-badge').waitFor({ state: 'hidden' });
    assert.equal(fs.existsSync(path.join(modsDir, headsOld.oldFile)), false, '예전 Chat Heads 파일은 지워진다');
    assert.ok(fs.existsSync(path.join(modsDir, headsOld.newestFile)), '새 Chat Heads 파일이 있어야 한다');
    // 직접 추가한 모드는 확인하지 못했으므로 "모두 최신 버전입니다" 라고만 하지 않는다.
    assert.equal((await updateBar())[0], '확인한 모드는 모두 최신 버전입니다 · 직접 추가한 모드 1개는 확인할 수 없습니다');
    assert.equal(await page.locator('#mods-list .chip.update').count(), 0);
    await toastGone();
    await shot('mods-updated');
    fs.rmSync(path.join(modsDir, krypton));
    await comeBack();
    await modRow(krypton).waitFor({ state: 'detached' });
    // 다시 확인해도 업데이트가 없으면 알림도 같은 말이다.
    await page.locator('#mods-check-updates').click();
    await waitForText('.toast', '확인한 모드는 모두 최신 버전입니다.');
    await toastGone();
    // 메인의 확인 결과가 다를 때의 업데이트 줄 (결과를 바꿔 넣어 그려 보고 되돌린다). 모두 확인했고 업데이트가 없으면 줄은 없다 (알림만 뜬다).
    // 확인할 수 있는 모드가 없거나 확인하다 실패한 모드가 있으면 그 수를 적고, 자세한 것은 그 줄에 마우스를 올리면 보인다.
    // 확인할 수 있는 모드가 하나도 없으면 첫 마디가 이미 그 말이라 꼬리를 붙이지 않는다 (이름은 title 로 보인다).
    const barFor = (result) =>
      page.evaluate((next) => {
        const saved = state.modUpdates;
        state.modUpdates = { updates: [], checkedAt: Date.now(), ...next };
        renderModUpdates();
        const bar = document.querySelector('#mods-update-bar');
        const line = bar.querySelector('.update-bar-text');
        const shown = bar.hidden ? null : [line.innerText.replace(/\s+/g, ' ').trim(), line.title];
        state.modUpdates = saved;
        renderModUpdates();
        return shown;
      }, result);
    assert.equal(await barFor({ checked: 2, unknown: [], notes: [] }), null);
    assert.deepEqual(await barFor({ checked: 0, unknown: ['가 모드', '나 모드'], notes: [] }), [
      '확인할 수 있는 모드가 없습니다',
      '직접 추가한 모드 2개는 확인할 수 없습니다: 가 모드, 나 모드',
    ]);
    assert.deepEqual(await barFor({ checked: 0, unknown: [], notes: ['"다 모드"의 새 버전을 확인하지 못했습니다: 끊김'] }), [
      '업데이트를 확인하지 못했습니다 · 모드 1개는 확인하지 못했습니다',
      '"다 모드"의 새 버전을 확인하지 못했습니다: 끊김',
    ]);
    assert.deepEqual(await barFor({ checked: 1, unknown: [], notes: ['"다 모드"의 새 버전을 확인하지 못했습니다: 끊김'] }), [
      '확인한 모드는 모두 최신 버전입니다 · 모드 1개는 확인하지 못했습니다',
      '"다 모드"의 새 버전을 확인하지 못했습니다: 끊김',
    ]);
    // 첫 마디는 줄과 알림(업데이트가 없을 때는 첫 마디 + '.')이 함께 쓴다: 업데이트 있음, 모두 확인했고 최신, 일부만 확인, 모두 실패, 확인할 수 있는 모드 없음.
    const failedNote = '"다 모드"의 새 버전을 확인하지 못했습니다: 끊김';
    assert.deepEqual(
      await page.evaluate(
        (note) =>
          [
            { updates: [{}, {}], checked: 3, unknown: [], notes: [] },
            { updates: [], checked: 3, unknown: [], notes: [] },
            { updates: [], checked: 2, unknown: ['가 모드'], notes: [note] },
            { updates: [], checked: 0, unknown: [], notes: [note] },
            { updates: [], checked: 0, unknown: ['가 모드'], notes: [] },
          ].map(modUpdatesHeadline),
        failedNote,
      ),
      ['업데이트 2개', '모두 최신 버전입니다', '확인한 모드는 모두 최신 버전입니다', '업데이트를 확인하지 못했습니다', '확인할 수 있는 모드가 없습니다'],
    );

    // 사이트에 없는 모드는 새 jar 를 넣으면 예전 파일과 바뀐다
    const newerLocalJar = path.join(root, 'my-local-mod-0.2.jar');
    const newerLocalZip = new AdmZip();
    newerLocalZip.addFile('fabric.mod.json', Buffer.from(JSON.stringify({ id: 'my-local-mod', name: '내가 만든 모드', version: '0.2' })));
    newerLocalZip.writeZip(newerLocalJar);
    await takeTrashed();
    await page.locator('#e2e-files').setInputFiles([newerLocalJar]);
    await page.evaluate(() => {
      const transfer = new DataTransfer();
      transfer.items.add(document.querySelector('#e2e-files').files[0]);
      document.querySelector('#view-mods').dispatchEvent(new DragEvent('drop', { dataTransfer: transfer, bubbles: true, cancelable: true }));
    });
    await waitForText('.toast', 'my-local-mod.jar → my-local-mod-0.2.jar');
    assert.deepEqual(await takeTrashed(), [path.join(modsDir, 'my-local-mod.jar')], '같은 모드의 예전 파일은 휴지통으로 간다');
    assert.equal(fs.existsSync(path.join(modsDir, 'my-local-mod.jar')), false);
    assert.ok(fs.existsSync(path.join(modsDir, 'my-local-mod-0.2.jar')));
    assert.equal(await page.locator('#mods-list .row').filter({ hasText: '내가 만든 모드' }).count(), 1);
    await toastGone();

    // ── 내 모드: 이름·설명·파일 이름으로 찾기, 골라 보기 ──
    const modsQuery = page.locator('#mods-query');
    putModJar('bulk-a-1.0.jar', { id: 'bulk-a', name: '묶음 가', version: '1.0', description: '설명에만 적힌 낱말' });
    putModJar('bulk-b-1.0.jar', { id: 'bulk-b', name: '묶음 나', version: '1.0' });
    putModJar('bulk-c-1.0.jar', { id: 'bulk-c', name: '묶음 다', version: '1.0' });
    await comeBack();
    await modRow('bulk-c-1.0.jar').waitFor();

    for (const [typed, fileName] of [['묶음 나', 'bulk-b-1.0.jar'], ['적힌 낱말', 'bulk-a-1.0.jar'], ['BULK-C', 'bulk-c-1.0.jar']]) {
      await modsQuery.fill(typed);
      assert.deepEqual(await shownMods(), [fileName], `검색: ${typed}`);
    }

    await modsQuery.fill('없는 모드');
    assert.equal(await text('#mods-list'), '조건에 맞는 모드가 없습니다');
    await shot('mods-search-empty');
    /** 찾기 줄의 한꺼번에 끄고 켜는 두 버튼: [글, 막혔는지]. 검색하거나 걸러 보는 동안에는 몇 개가 바뀌는지 적는다 (기본 모드는 세지 않고, 성능 모드는 센다). */
    const bulkButtons = () =>
      page.evaluate(() => ['#mods-disable-visible', '#mods-enable-visible'].map((id) => [document.querySelector(id).textContent, document.querySelector(id).disabled]));
    await modsQuery.fill('bulk');
    assert.deepEqual(await bulkButtons(), [['3개 모두 끄기', false], ['모두 켜기', true]], '검색하는 동안에는 몇 개를 끄는지 적고, 켤 것이 없으면 막혀 있다');
    await modRow('bulk-c-1.0.jar').locator('.switch').click();
    await page.locator('#mods-list .row.disabled').waitFor();
    assert.deepEqual(await bulkButtons(), [['2개 모두 끄기', false], ['1개 모두 켜기', false]]);
    await filterMods('꺼짐');
    assert.deepEqual(await shownMods(), ['bulk-c-1.0.jar.disabled']);
    await filterMods('켜짐');
    assert.deepEqual(await shownMods(), ['bulk-a-1.0.jar', 'bulk-b-1.0.jar']);
    await filterMods('전체');

    // ── 내 모드: 보이는 모드 한꺼번에 끄기와 되돌리기. 보이지 않는 모드, 먼저 꺼 둔 모드(bulk-c), 기본 모드는 건드리지 않는다 ──
    const enabledMods = () => fs.readdirSync(modsDir).filter((name) => name.endsWith('.jar')).sort();
    const enabledBefore = enabledMods();
    await page.locator('#mods-disable-visible').click();
    await waitForText('.toast', '모드 2개를 껐습니다');
    assert.deepEqual(enabledMods(), enabledBefore.filter((name) => !name.startsWith('bulk-')));
    await page.waitForFunction(() => document.querySelectorAll('#mods-list .row.disabled').length === 3);
    assert.deepEqual(await bulkButtons(), [['모두 끄기', true], ['3개 모두 켜기', false]], '끌 것이 없으면 막혀 있고 몇 개인지 적지 않는다');
    await shot('mods-disabled-visible');
    await page.locator('.toast .button', { hasText: '되돌리기' }).click();
    await waitForText('.toast', '모드 2개를 켰습니다');
    assert.deepEqual(enabledMods(), enabledBefore, '방금 끈 것만 다시 켠다');
    await page.waitForFunction(() => document.querySelectorAll('#mods-list .row.disabled').length === 1);
    await toastGone();
    // 바꾼 뒤 목록을 다시 읽지 못해도(오류를 알린다) 두 버튼은 받아 둔 목록대로 다시 눌린다. 목록을 묻는 다음 요청 하나만 실패로 답하게 한다.
    await app.evaluate(({ ipcMain }) => {
      const handlers = ipcMain._invokeHandlers;
      const list = handlers.get('mods:list');
      handlers.set('mods:list', async () => {
        handlers.set('mods:list', list);
        return { ok: false, error: { code: 'E2E_LIST', message: '모드 목록을 읽지 못했습니다 (E2E)' } };
      });
    });
    await page.locator('#mods-disable-visible').click();
    await waitForText('.toast.error', '모드 목록을 읽지 못했습니다 (E2E)');
    assert.deepEqual(await bulkButtons(), [['2개 모두 끄기', false], ['1개 모두 켜기', false]], '목록을 다시 읽지 못해도 두 버튼은 다시 눌린다');
    await page.locator('.toast .button', { hasText: '되돌리기' }).click();
    await waitForText('.toast', '모드 2개를 켰습니다');
    assert.deepEqual(enabledMods(), enabledBefore);
    await page.waitForFunction(() => document.querySelectorAll('#mods-list .row.disabled').length === 1);
    await toastGone();
    // 검색도 걸러 보기도 없으면 몇 개인지 적지 않는다. 그사이 없어진 파일은 실패로 알리고 나머지를 끈다.
    await modsQuery.fill('');
    assert.deepEqual(await bulkButtons(), [['모두 끄기', false], ['모두 켜기', false]]);
    fs.rmSync(path.join(modsDir, 'bulk-b-1.0.jar'));
    await page.locator('#mods-disable-visible').click();
    await waitForText('.toast.error', '묶음 나');
    assert.deepEqual(enabledMods(), [bundledMod, 'fabric-api-0.119.4+1.21.4.jar']);
    await page.locator('.toast .button', { hasText: '되돌리기' }).click();
    await waitForText('.toast', '개를 켰습니다');
    assert.deepEqual(enabledMods(), enabledBefore.filter((name) => name !== 'bulk-b-1.0.jar'));
    // 켜기도 한꺼번에 된다: 꺼짐으로 걸러 보면 몇 개를 켜는지 적고, 누르면 꺼 둔 그 둘만 켠다. 다 켜면 켤 것도 끌 것도 없어서 둘 다 막힌다.
    await page.waitForFunction(() => document.querySelectorAll('#mods-list .row.disabled').length === 1);
    await modRow('bulk-a-1.0.jar').locator('.switch').click();
    await page.waitForFunction(() => document.querySelectorAll('#mods-list .row.disabled').length === 2);
    await filterMods('꺼짐');
    assert.deepEqual((await shownMods()).sort(), ['bulk-a-1.0.jar.disabled', 'bulk-c-1.0.jar.disabled']);
    assert.deepEqual(await bulkButtons(), [['모두 끄기', true], ['2개 모두 켜기', false]]);
    await page.locator('#mods-enable-visible').click();
    await waitForText('.toast', '모드 2개를 켰습니다');
    assert.deepEqual(enabledMods(), [...enabledBefore.filter((name) => name !== 'bulk-b-1.0.jar'), 'bulk-c-1.0.jar'].sort(), '꺼 둔 둘만 켠다');
    await waitForText('#mods-list', '조건에 맞는 모드가 없습니다');
    assert.deepEqual(await bulkButtons(), [['모두 끄기', true], ['모두 켜기', true]]);
    await filterMods('전체');
    // 걸러 보는 동안 목록에서 빠진 모드는 [전체] 로 돌아와도 다시 움직이지 않는다 (방금 바꾼 표시는 그리지 않았어도 다음에 그릴 때 지운다).
    // 보이는 줄을 바꾸면 그 줄은 그대로 움직인다. 움직임은 움직임을 켠 사람에게만 붙으므로(playOnce) 이 검사만 움직임을 켠다.
    // 앞의 [2개 모두 켜기] 알림에도 [되돌리기] 가 있으므로 먼저 치운다.
    await toastGone();
    await page.emulateMedia({ reducedMotion: 'no-preference' });
    await modsQuery.fill('bulk');
    await filterMods('켜짐');
    assert.deepEqual(await shownMods(), ['bulk-a-1.0.jar', 'bulk-c-1.0.jar']);
    await page.locator('#mods-disable-visible').click();
    await waitForText('.toast', '모드 2개를 껐습니다');
    await waitForText('#mods-list', '조건에 맞는 모드가 없습니다');
    const replayed = await page.evaluate(() => {
      document.querySelector('#mods-filter [data-filter="all"]').click();
      return document.querySelectorAll('#mods-list .row.switched').length;
    });
    assert.equal(replayed, 0, '걸러 보는 동안 끈 모드는 [전체] 로 돌아와도 다시 움직이지 않는다');
    await page.evaluate(() => {
      const seen = [];
      const observer = new MutationObserver((records) => {
        for (const { target } of records) {
          if (target.classList.contains('switched')) {
            seen.push(target.querySelector('.row-meta').textContent.split(' · ')[1]);
          }
        }
      });
      observer.observe(document.querySelector('#mods-list'), { subtree: true, attributeFilter: ['class'] });
      globalThis.e2eSwitched = { seen, observer };
    });
    await page.locator('.toast .button', { hasText: '되돌리기' }).click();
    await waitForText('.toast', '모드 2개를 켰습니다');
    await page.waitForFunction(() => globalThis.e2eSwitched.seen.length === 2);
    const switchedRows = await page.evaluate(() => {
      globalThis.e2eSwitched.observer.disconnect();
      return globalThis.e2eSwitched.seen.sort();
    });
    assert.deepEqual(switchedRows, ['bulk-a-1.0.jar', 'bulk-c-1.0.jar'], '보이는 줄을 켜거나 끄면 그 줄은 움직인다');
    await page.emulateMedia({ reducedMotion: 'reduce' });
    await modsQuery.fill('');
    await toastGone();

    // ── 내 모드: 다른 버전용 모드와 Fabric 모드가 아닌 파일은 넣되 알려 준다 ──
    const problemJars = [
      ['old-game-1.0.jar', 'fabric.mod.json', JSON.stringify({ id: 'old-game', name: '옛 버전 모드', version: '1.0', depends: { minecraft: '~1.20.1' } })],
      ['forge-only-1.0.jar', 'META-INF/mods.toml', 'modLoader="javafml"'],
    ].map(([fileName, entry, content]) => {
      const zip = new AdmZip();
      zip.addFile(entry, Buffer.from(content));
      zip.writeZip(path.join(root, fileName));
      return path.join(root, fileName);
    });
    await page.locator('#e2e-files').setInputFiles(problemJars);
    await page.evaluate(() => {
      const transfer = new DataTransfer();

      for (const file of document.querySelector('#e2e-files').files) {
        transfer.items.add(file);
      }

      document.querySelector('#view-mods').dispatchEvent(new DragEvent('drop', { dataTransfer: transfer, bubbles: true, cancelable: true }));
    });
    await waitForText('.toast', '이 프로필(1.21.4)에서는 게임이 켜지지 않을 수 있습니다');
    await waitForText('.toast', 'Fabric 이 읽지 않는 파일');
    assert.equal(await modRow('old-game-1.0.jar').locator('.chip.warn').innerText(), '1.20.1 용');
    assert.equal(await modRow('forge-only-1.0.jar').locator('.chip.warn').innerText(), 'Fabric 모드가 아님');
    assert.equal(await page.locator('#mods-list .chip.warn').count(), 2, '맞는 모드에는 표시가 없다');
    await modRow('old-game-1.0.jar').scrollIntoViewIfNeeded();
    await shot('mods-problems');
    await toastGone();

    for (const fileName of ['bulk-a-1.0.jar', 'bulk-c-1.0.jar', 'old-game-1.0.jar', 'forge-only-1.0.jar']) {
      fs.rmSync(path.join(modsDir, fileName));
    }

    await comeBack();
    await modRow('old-game-1.0.jar').waitFor({ state: 'detached' });

    // ── Ctrl+F 는 검색칸으로 간다 ──
    await page.keyboard.press('Control+f');
    assert.equal(await page.evaluate(() => document.activeElement.id), 'mods-query');
    await nav('browse');
    await page.keyboard.press('Control+f');
    assert.equal(await page.evaluate(() => document.activeElement.id), 'browse-query');
    await nav('mods');

    // ── 내 모드: 가장 작은 창(920×600)에서 이름이 32자인 프로필이고 찾기 줄이 `12개 모두 끄기` 여도 머리와 찾기 줄이 잘리지 않는다 ──
    await toastGone();
    // 켜 둔 모드를 12개로 채운다 (지금 켜 둔 것은 성능 모드 다섯과 직접 추가한 모드 셋(Reese's Sodium Options, Chat Heads, 내가 만든 모드)이다).
    const fillers = Array.from({ length: 4 }, (_, index) => `filler-${index + 1}-1.0.jar`);
    fillers.forEach((fileName, index) => putModJar(fileName, { id: `filler-${index + 1}`, name: `채우기 모드 ${index + 1}`, version: '1.0' }));
    await comeBack();
    await modRow(fillers.at(-1)).waitFor();
    await renameFirst(longName);
    await filterMods('켜짐');
    assert.deepEqual(await bulkButtons(), [['12개 모두 끄기', false], ['모두 켜기', true]], '기본 모드(Cafeteria, Fabric API)는 세지 않는다');
    const fullSize = await app.evaluate(({ BrowserWindow }) =>
      BrowserWindow.getAllWindows()
        .find((win) => !new URL(win.webContents.getURL()).searchParams.has('page'))
        .getContentSize(),
    );
    await resizeWindow(920, 600);
    assert.deepEqual(await app.evaluate(({ BrowserWindow }) => BrowserWindow.getAllWindows()[0].getMinimumSize()), [920, 600], '이보다 작게는 줄일 수 없다');
    /** 요소가 줄(row) 안에 있는지, 글이 잘렸는지 (scrollWidth 가 보이는 폭보다 크다). */
    const fits = (selector, rowSelector) =>
      page.evaluate(
        ([itemSelector, rowOf]) =>
          [...document.querySelectorAll(itemSelector)]
            .filter((node) => !node.hidden)
            .map((node) => {
              const box = node.getBoundingClientRect();
              const row = node.closest(rowOf).getBoundingClientRect();
              return { id: node.id, text: node.textContent, inRow: box.left >= row.left - 0.5 && box.right <= row.right + 0.5, cut: node.scrollWidth > node.clientWidth };
            }),
        [selector, rowSelector],
      );
    assert.deepEqual(await fits('#view-mods .view-header .actions .button', '.view-header'), [
      { id: 'mods-add', text: '모드 추가', inRow: true, cut: false },
      { id: 'mods-check-updates', text: '업데이트 확인', inRow: true, cut: false },
      { id: 'mods-menu', text: '⋯', inRow: true, cut: false },
    ]);
    const header = await page.locator('#view-mods .view-header').evaluate((node) => {
      const content = node.closest('.content');
      const name = node.querySelector('.profile-picker-name');
      return {
        title: node.firstElementChild.getBoundingClientRect().width,
        // 머리글은 한 줄이다: 버튼이 제목 옆에 있다 (설명 아래로 내려가지 않는다).
        oneRow: node.querySelector('.actions').getBoundingClientRect().top < node.querySelector('.profile-picker').getBoundingClientRect().top,
        name: [name.textContent, name.title],
        overflow: content.scrollWidth - content.clientWidth,
      };
    });
    assert.deepEqual(header.name, [longName, longName], '긴 이름은 잘리고 전체는 마우스를 올리면 보인다');
    assert.ok(header.overflow <= 0, '화면이 가로로 넘치면 안 된다');
    assert.ok(header.title >= 320, '버튼에 밀려 제목과 설명이 좁아지면 안 된다');
    assert.equal(header.oneRow, true, '버튼 셋은 제목 옆에 들어간다');
    assert.deepEqual(await fits('#mods-tools .button', '#mods-tools'), [
      { id: 'mods-disable-visible', text: '12개 모두 끄기', inRow: true, cut: false },
      { id: 'mods-enable-visible', text: '모두 켜기', inRow: true, cut: false },
    ]);
    // 업데이트 줄은 한 줄이고, 모드는 세 줄 넘게 보인다.
    const modsAtMinimum = await page.evaluate(() => {
      const fileInput = document.querySelector('#e2e-files');
      // 검사가 화면 맨 아래에 붙인 것이라 잴 때는 치운다.
      fileInput.hidden = true;
      const content = document.querySelector('.content').getBoundingClientRect();
      const tools = document.querySelector('#mods-tools');
      const result = {
        noticeHeight: document.querySelector('#mods-update-bar .update-bar-text').getBoundingClientRect().height,
        rows: [...document.querySelectorAll('#mods-list .row')].filter((row) => row.getBoundingClientRect().bottom <= content.bottom).length,
        queryWidth: document.querySelector('#mods-query').getBoundingClientRect().width,
        toolsOverflow: tools.scrollWidth - tools.clientWidth,
      };
      fileInput.hidden = false;
      return result;
    });
    assert.ok(modsAtMinimum.noticeHeight > 0 && modsAtMinimum.noticeHeight <= 24, `업데이트 줄은 한 줄이다 (${modsAtMinimum.noticeHeight}px)`);
    assert.ok(modsAtMinimum.rows >= 3, `모드가 셋 이상 보여야 한다 (${modsAtMinimum.rows}줄)`);
    assert.ok(modsAtMinimum.queryWidth >= 140 && modsAtMinimum.toolsOverflow <= 0, '검색칸이 좁아지거나 줄이 넘치면 안 된다');
    assert.deepEqual(await coveredByToasts('#mods-list .row-actions > *'), [], '알림이 쌓여 있어도 맨 아래까지 내리면 마지막 줄의 버튼을 누를 수 있다');
    // 스크린샷에 제목과 버튼 줄이 다 나오게 맨 위로 올린다.
    await page.locator('#view-mods').evaluate((view) => view.parentElement.scrollTo(0, 0));
    await shot('mods-minimum-window');
    await resizeWindow(...fullSize);
    // 채운 모드와 이름을 되돌린다.
    await filterMods('전체');

    for (const fileName of fillers) {
      fs.rmSync(path.join(modsDir, fileName));
    }

    await comeBack();
    await modRow(fillers.at(-1)).waitFor({ state: 'detached' });
    await renameFirst('1.21.4 Fabric');

    // ── 내 모드: 프로필 내보내기 ──
    // 지금 켜 둔 모드는 Modrinth 에 있는 것 둘(Reese's Sodium Options, Chat Heads)과 어느 사이트에도 없는 직접 만든 모드 하나다.
    const profileName = 'E2E 프로필: 테스트';
    const profileFile = path.join(shareDir, 'e2e.cafeteria-profile');
    const exportDialog = page.locator('#profile-export-dialog');
    fs.mkdirSync(path.dirname(clientSettingsFile), { recursive: true });
    fs.writeFileSync(clientSettingsFile, JSON.stringify(clientSettings));
    // 닫기만 했는데 내보내기가 돌았다면 이 파일이 생긴다.
    await answerDialogs({ save: profileFile });
    const beforeExport = gameFilesNow();
    const openExportDialog = async () => {
      await modsMenu('export');
      await exportDialog.waitFor();
    };
    /** 내보내기 창을 내보내지 않고 닫았을 때: 저장할 곳을 묻지 않았고, 아무것도 만들거나 바꾸지 않았다. */
    const assertNothingExported = async (way) => {
      await exportDialog.waitFor({ state: 'hidden' });
      // 화면이 내보내기를 요청했다면 그 요청이 이 요청보다 먼저 처리돼서, 아래에서 저장 대화상자의 기록이 보인다.
      await page.evaluate(() => window.cafeteria.getModUpdates());
      assert.deepEqual(await takeDialogCalls(), [], `${way}: 저장할 곳을 묻지 않는다`);
      assert.equal(fs.existsSync(profileFile), false, `${way}: 프로필 파일을 만들지 않는다`);
      assert.deepEqual(gameFilesNow(), beforeExport, `${way}: 게임 폴더는 그대로다`);
      assert.equal(await page.locator('.toast').count(), 0, `${way}: 알림이 뜨지 않는다`);
    };

    await openExportDialog();
    assert.equal(await page.locator('#profile-export-name').inputValue(), '내 모드팩');
    assert.equal(await page.locator('#profile-export-settings').isChecked(), true);
    assert.equal(await page.locator('#profile-export-macros').isHidden(), true, '매크로에 문구가 없으면 매크로 안내가 없다');
    await shot('profile-export-dialog');
    await page.locator('#profile-export-name').fill(profileName);
    await page.locator('#profile-export-cancel').click();
    await assertNothingExported('취소 버튼');

    await openExportDialog();
    await page.keyboard.press('Escape');
    await assertNothingExported('Esc');

    // 매크로에 문구를 적어 둔 설정이면 "Cafeteria 설정 포함" 이 켜져 있는 동안만 매크로 안내가 보인다 (문구가 없으면 없는 것은 위의 첫 창).
    const exportMacros = page.locator('#profile-export-macros');
    fs.writeFileSync(clientSettingsFile, JSON.stringify(macroClientSettings));
    await openExportDialog();
    await exportMacros.waitFor();
    assert.equal(await exportMacros.innerText(), macroNoticeText);
    await shot('profile-export-macros');
    // 창의 안내 둘(매크로 문구, 파일째 포함되는 모드)은 낱말 가운데에서 줄이 바뀌지 않는다.
    assert.deepEqual(await brokenWords('#profile-export-dialog'), [], '모드팩 내보내기 창의 안내가 낱말 가운데에서 줄이 바뀐다');
    await page.locator('#profile-export-settings').uncheck();
    assert.equal(await exportMacros.isHidden(), true, 'Cafeteria 설정을 빼면 매크로 안내도 사라진다');
    await page.locator('#profile-export-settings').check();
    assert.equal(await exportMacros.isVisible(), true, '다시 넣으면 안내도 다시 보인다');
    await page.keyboard.press('Escape');
    await exportDialog.waitFor({ state: 'hidden' });
    fs.writeFileSync(clientSettingsFile, JSON.stringify(clientSettings));
    assert.deepEqual(await takeDialogCalls(), [], '창을 닫기만 했으니 저장할 곳을 묻지 않는다');

    // 내보내기: Modrinth 에 있는 모드는 해시만 적히고, 없는 모드는 파일째 들어간다. Cafeteria 설정도 같이 들어간다.
    await openExportDialog();
    await page.locator('#profile-export-name').fill(profileName);
    await page.locator('#profile-export-confirm').click();
    await waitForText('.toast.success', '모드팩을 저장했습니다. (모드 3개, 그중 파일이 포함된 모드 1개, Cafeteria 설정 포함)');
    await exportDialog.waitFor({ state: 'hidden' });
    // 저장 대화상자에 미리 넣는 파일 이름은 프로필 이름에서 파일 이름에 못 쓰는 글자(:)를 뺀 것이다.
    assert.deepEqual(await takeDialogCalls(), [{ kind: 'save', title: '모드팩 내보내기', defaultPath: 'E2E 프로필 테스트.cafeteria-profile' }]);
    const exported = new AdmZip(profileFile);
    const manifest = JSON.parse(exported.readAsText('profile.json'));
    assert.equal(manifest.type, 'cafeteria-profile');
    assert.equal(manifest.name, profileName);
    assert.equal(manifest.hasSettings, true);
    assert.equal(manifest.mods.length, 3);
    assert.deepEqual(Object.fromEntries(manifest.mods.map((mod) => [mod.fileName, mod.kind])), {
      [optionsOld.newestFile]: 'modrinth',
      [headsOld.newestFile]: 'modrinth',
      'my-local-mod-0.2.jar': 'file',
    });
    assert.deepEqual(exported.getEntries().map((entry) => entry.entryName).sort(), ['config/cafeteria.json', 'mods/my-local-mod-0.2.jar', 'profile.json']);
    assert.deepEqual(JSON.parse(exported.readAsText('config/cafeteria.json')), clientSettings);
    await toastGone();

    // 설정도 넣으라고 했는데 게임이 저장해 둔 설정이 없으면, 프로필은 설정 없이 만들어지고 알림이 그렇게 알려 준다.
    const bareProfileFile = path.join(shareDir, 'e2e-no-settings.cafeteria-profile');
    fs.rmSync(clientSettingsFile);
    await answerDialogs({ save: bareProfileFile });
    await openExportDialog();
    await page.locator('#profile-export-name').fill(profileName);
    assert.equal(await page.locator('#profile-export-settings').isChecked(), true);
    await page.locator('#profile-export-confirm').click();
    await waitForText('.toast.success', '모드팩을 저장했습니다. (모드 3개, 그중 파일이 포함된 모드 1개, Cafeteria 설정은 없거나 읽을 수 없어서 포함하지 못함)');
    await exportDialog.waitFor({ state: 'hidden' });
    assert.deepEqual(await takeDialogCalls(), [{ kind: 'save', title: '모드팩 내보내기', defaultPath: 'E2E 프로필 테스트.cafeteria-profile' }]);
    const bareProfile = new AdmZip(bareProfileFile);
    assert.equal(JSON.parse(bareProfile.readAsText('profile.json')).hasSettings, false);
    assert.deepEqual(bareProfile.getEntries().map((entry) => entry.entryName).sort(), ['mods/my-local-mod-0.2.jar', 'profile.json']);
    fs.writeFileSync(clientSettingsFile, JSON.stringify(clientSettings));
    await toastGone();

    // ── 내 모드: 프로필 가져오기 ──
    // 프로필을 받은 사람의 PC 처럼 만든다: 프로필의 모드 둘(사이트 모드 하나, 파일째 든 모드 하나)이 없고,
    // 파일째 든 모드는 예전 버전이 켜져 있고, 프로필에 없는 모드가 하나 켜져 있고, Cafeteria 설정이 다르다.
    const wantedMods = gameFilesNow().mods;

    for (const fileName of [optionsOld.newestFile, 'my-local-mod-0.2.jar']) {
      await modRow(fileName).locator('.button.danger').click();
      await modRow(fileName).waitFor({ state: 'detached' });
      assert.equal(fs.existsSync(path.join(modsDir, fileName)), false);
    }

    putModJar('my-local-mod-0.1.jar', { id: 'my-local-mod', name: '내가 만든 모드', version: '0.1' });
    putModJar('extra-mod.jar', { id: 'e2e-extra-mod', name: '프로필에 없는 모드', version: '1.0' });
    fs.writeFileSync(clientSettingsFile, JSON.stringify(otherClientSettings));
    await toastGone();
    await answerDialogs({ open: profileFile });
    const beforeImport = gameFilesNow();
    const importDialog = page.locator('#profile-import-dialog');
    const summaryRows = importDialog.locator('#profile-import-mods .row');
    const summaryRow = (fileName) => summaryRows.filter({ hasText: fileName });
    const openImportDialog = async () => {
      await modsMenu('import');
      await importDialog.waitFor();
      // 받은 파일의 확장자가 바뀌었어도 고를 수 있게 "모든 파일"도 있다 (모드팩이 먼저).
      assert.deepEqual(await takeDialogCalls(), [{ kind: 'open', title: '가져올 모드팩 파일 선택', filters: ['Cafeteria 모드팩', '모든 파일 (*.*)'] }]);
      // app.js 는 취소 버튼과 Esc 에서 바로 메인 프로세스에 고른 프로필을 잊으라고 알리고, 창이 닫혔다는 이벤트(close)를 받으면 한 번 더 알린다.
      // Chromium 은 그 이벤트를 창이 닫힌 바로 그때가 아니라 조금 뒤에 보낸다. 그 뒤늦은 알림이 다음에 고른 프로필에 걸리지 않게,
      // app.js 다음 차례로 같은 이벤트를 들어 두었다가 그것까지 지나간 뒤에 다음 검사로 넘어간다.
      await importDialog.evaluate((dialog) => {
        window.e2eImportClosed = false;
        dialog.addEventListener('close', () => (window.e2eImportClosed = true), { once: true });
      });
    };
    /** 가져오기 창을 적용하지 않고 닫았을 때: 메인 프로세스가 고른 프로필을 잊었고, 아무것도 바뀌지 않았다. */
    const assertImportAbandoned = async (way) => {
      await importDialog.waitFor({ state: 'hidden' });
      // 창이 안 보이면 바로 묻는다 (close 이벤트를 기다리지 않는다). 닫는 조작에서 바로 알렸으므로 그 알림이 이 요청보다 먼저 처리된다.
      // 한 번만 묻는다. 잊지 않았다면 이 요청이 프로필을 적용해 버리고(그 뒤로는 잊으므로 다시 물으면 가려진다) 아래 비교에서도 걸린다.
      const refused = await page.evaluate(() => window.cafeteria.applyProfile(false, false));
      assert.equal(refused.ok, false, `${way}: 닫은 뒤에는 적용할 프로필이 없어야 한다`);
      assert.equal(refused.error.code, 'NO_PROFILE');
      assert.equal(refused.error.message, '적용할 모드팩을 먼저 선택해 주세요.');
      await page.waitForFunction(() => window.e2eImportClosed);
      assert.deepEqual(gameFilesNow(), beforeImport, `${way}: 게임 폴더는 그대로다`);
      assert.equal(await page.locator('.toast').count(), 0, `${way}: 알림이 뜨지 않는다`);
    };

    // 요약: 프로필 이름, 모드마다 어떻게 들어오는지, 파일째 들어오는 모드에 대한 경고
    await openImportDialog();
    assert.equal(await text('#profile-import-name'), profileName);
    assert.equal(await summaryRows.count(), 3);
    assert.equal(await summaryRow(optionsOld.newestFile).locator('.chip').innerText(), 'Modrinth 에서 받음');
    assert.equal(await summaryRow('my-local-mod-0.2.jar').locator('.chip').innerText(), '파일 포함');
    assert.equal(await summaryRow(headsOld.newestFile).locator('.chip').innerText(), '이미 있음');
    assert.match(await summaryRow('my-local-mod-0.2.jar').locator('.row-title').innerText(), /^내가 만든 모드\s+0\.2$/);
    assert.equal(await page.locator('#profile-import-disable-others').isChecked(), true);
    assert.equal(await page.locator('#profile-import-settings-row').isVisible(), true);
    assert.equal(await page.locator('#profile-import-settings').isChecked(), true);
    assert.match(await text('#profile-import-warning'), /믿을 수 있는 사람의 모드팩만 적용하세요/);
    assert.equal(await text('#profile-import-warning-files'), 'my-local-mod-0.2.jar');
    await shot('profile-import-dialog');
    await page.locator('#profile-import-cancel').click();
    await assertImportAbandoned('취소 버튼');

    await openImportDialog();
    await page.keyboard.press('Escape');
    await assertImportAbandoned('Esc');

    // 끌어다 놓기: 프로필 파일을 "내 모드"에 놓으면 모드로 넣지 않고 같은 가져오기 창이 뜬다. 파일을 고르는 대화상자는 뜨지 않는다.
    await page.locator('#e2e-files').setInputFiles([profileFile]);
    await page.evaluate(() => {
      const transfer = new DataTransfer();
      transfer.items.add(document.querySelector('#e2e-files').files[0]);
      document.querySelector('#view-mods').dispatchEvent(new DragEvent('drop', { dataTransfer: transfer, bubbles: true, cancelable: true }));
    });
    await importDialog.waitFor();
    assert.deepEqual(await takeDialogCalls(), [], '끌어다 놓으면 파일을 고르는 대화상자를 띄우지 않는다');
    assert.equal(await text('#profile-import-name'), profileName);
    assert.equal(await summaryRows.count(), 3);
    assert.equal(await text('#profile-import-warning-files'), 'my-local-mod-0.2.jar');
    await importDialog.evaluate((dialog) => {
      window.e2eImportClosed = false;
      dialog.addEventListener('close', () => (window.e2eImportClosed = true), { once: true });
    });
    await shot('profile-import-dropped');
    await page.locator('#profile-import-cancel').click();
    await assertImportAbandoned('끌어다 놓은 뒤 취소');

    // 적용: 없던 모드 둘이 돌아오고(사이트 모드는 Modrinth 에서 받는다), 예전 버전은 새 버전으로 바뀌고, 프로필에 없는 모드는 꺼지고,
    // 설정이 프로필의 것으로 바뀐다
    await openImportDialog();
    await page.locator('#profile-import-apply').click();
    await waitForText('.toast.success', '모드팩을 적용했습니다. 새로 추가한 모드 2개, 이미 있던 모드 1개, 바꾼 모드 1개, 끈 모드 1개, Cafeteria 설정 적용');
    await importDialog.waitFor({ state: 'hidden' });
    // 내용이 내보낼 때와 같은 파일들이 같은 이름으로 있고(예전 버전은 남지 않는다), 적용하면서 쓴 임시 폴더는 남지 않는다.
    assert.deepEqual(gameFilesNow().mods, { ...wantedMods, 'extra-mod.jar.disabled': beforeImport.mods['extra-mod.jar'] });
    assert.deepEqual(readJson(clientSettingsFile), clientSettings);
    assert.deepEqual(latestBackedUpSettings(), otherClientSettings, '바꾸기 전의 설정은 백업으로 남는다');
    assert.equal(fs.existsSync(`${clientSettingsFile}.bak`), false);
    await modRow(optionsOld.newestFile).waitFor();
    await modRow('my-local-mod-0.2.jar').waitFor();
    await page.locator('#mods-list .row.disabled').filter({ hasText: 'extra-mod.jar.disabled' }).waitFor();
    assert.equal(await page.locator('#mods-list .row.disabled').count(), 1);
    const restored = readJson(path.join(profileDir, 'cafeteria-mods.json')).files;
    assert.equal(restored[optionsOld.newestFile].source, 'modrinth');
    assert.equal(restored[optionsOld.newestFile].projectId, 'Bh37bMuy');
    assert.equal(restored['my-local-mod-0.2.jar'].source, 'local');
    await toastGone();

    // 받을 수 없는 모드가 많은 프로필: 아무것도 바꾸지 않고, 오류 알림은 처음 10줄만 보여 주고 나머지는 개수로 알린다
    const { packProfile } = require(path.join(launcherDir, 'src', 'main', 'profile-file'));
    const missingMods = Array.from({ length: 12 }, (_, index) => {
      const number = String(index + 1).padStart(2, '0');
      // Modrinth 에 없는 해시 (아무 파일의 해시도 아닌 값)
      return { kind: 'modrinth', title: `없는 모드 ${number}`, version: '1.0', fileName: `e2e-missing-mod-${number}.jar`, sha1: sha1(`cafeteria-e2e-missing-${number}`), size: 1000 };
    });
    const brokenProfile = path.join(shareDir, 'missing.cafeteria-profile');
    fs.writeFileSync(brokenProfile, packProfile({ name: '받을 수 없는 프로필', createdWith: 'e2e', mods: missingMods, settings: null, minecraft: '1.21.4' }));
    await answerDialogs({ open: brokenProfile });
    const beforeBroken = gameFilesNow();
    await openImportDialog();
    assert.equal(await summaryRows.count(), 12);
    assert.equal(await summaryRows.locator('.chip', { hasText: 'Modrinth 에서 받음' }).count(), 12);
    assert.equal(await page.locator('#profile-import-settings-row').isHidden(), true, '설정이 없는 프로필에는 설정 적용 체크가 없다');
    assert.equal(await page.locator('#profile-import-warning').isHidden(), true, '파일째 들어오는 모드가 없으면 경고가 없다');
    await page.locator('#profile-import-apply').click();
    const longError = page.locator('.toast.error');
    await longError.waitFor({ timeout: 60_000 });
    assert.equal(
      await longError.locator('.toast-text').textContent(),
      ['모드팩의 모드 일부를 준비하지 못해 아무것도 바꾸지 않았습니다:', ...missingMods.slice(0, 9).map((mod) => mod.fileName), '… 외 3개'].join('\n'),
    );
    const longErrorBox = await longError.boundingBox();
    const viewport = await page.evaluate(() => ({ width: window.innerWidth, height: window.innerHeight }));
    assert.ok(
      longErrorBox.x >= 0 && longErrorBox.y >= 0 && longErrorBox.x + longErrorBox.width <= viewport.width && longErrorBox.y + longErrorBox.height <= viewport.height,
      '긴 오류 알림도 창 안에 다 보여야 한다',
    );
    await importDialog.waitFor({ state: 'hidden' });
    await shot('profile-long-error');
    assert.deepEqual(gameFilesNow(), beforeBroken, '준비하지 못한 모드가 있으면 아무것도 바꾸지 않는다');

    // 프로필 검사에 쓴 것을 치운다 (Cafeteria 설정이 없는 상태는 아래 설정 공유 검사가 쓴다)
    for (const file of [path.join(modsDir, 'extra-mod.jar.disabled'), clientSettingsFile]) {
      fs.rmSync(file);
    }
    fs.rmSync(backupsDir, { recursive: true });

    for (const name of [optionsOld.newestFile, headsOld.newestFile, 'my-local-mod-0.2.jar']) {
      fs.rmSync(path.join(modsDir, name));
    }

    await toastGone();
    await toastGone();

    // ── 내 모드: Cafeteria 에 내장된 기능과 겹치는 모드(FastPack) ──
    // 런처로는 넣을 수 없는 모드라서, 사용자가 mods 폴더에 직접 넣은 것처럼 파일을 둔다.
    putModJar('fastpack-1.0.0.jar', { id: 'fastpack', name: 'FastPack', version: '1.0.0' });
    await nav('mods');
    const overlapRow = modRow('fastpack-1.0.0.jar');
    await overlapRow.waitFor();
    assert.equal(await overlapRow.locator('.chip.warn').innerText(), 'Cafeteria 에 포함됨');
    assert.equal(await overlapRow.locator('.switch input').isDisabled(), false, '켜져 있는 동안에는 직접 끌 수 있다');
    await shot('mods-overlap');

    // 플레이하면 런처가 꺼 두고 무엇을 껐는지 알려 준다
    fs.rmSync(launchedMarker);
    await nav('home');
    await page.locator('#play-button').click();
    await waitForText('.toast', 'Cafeteria 에 같은 기능이 들어 있어서 따로 추가한 모드를 꺼 두었습니다: FastPack');
    await shot('home-overlap-disabled');
    assert.deepEqual(
      fs.readdirSync(modsDir).filter((name) => name.startsWith('fastpack')),
      ['fastpack-1.0.0.jar.disabled'],
    );

    for (let i = 0; i < 100 && !fs.existsSync(launchedMarker); i++) {
      await page.waitForTimeout(50);
    }

    assert.ok(fs.existsSync(launchedMarker), '겹치는 모드를 끈 뒤 공식 런처(가짜)가 실행돼야 한다');

    // 꺼진 뒤에는 다시 켤 수 없다. 지울 수는 있다.
    await nav('mods');
    await page.locator('#mods-list .row.disabled').waitFor();
    assert.equal(await overlapRow.locator('.chip.warn').innerText(), 'Cafeteria 에 포함됨');
    assert.equal(await overlapRow.locator('.switch input').isChecked(), false);
    assert.equal(await overlapRow.locator('.switch input').isDisabled(), true, '꺼진 뒤에는 켜기 스위치가 막혀 있다');
    assert.equal(await overlapRow.locator('.switch').getAttribute('title'), 'Cafeteria 에 같은 기능이 들어 있어서 켤 수 없습니다');
    await toastGone();
    await shot('mods-overlap-locked');
    await overlapRow.locator('.button.danger').click();
    await overlapRow.waitFor({ state: 'detached' });
    assert.equal(fs.existsSync(path.join(modsDir, 'fastpack-1.0.0.jar.disabled')), false);
    await toastGone();

    // ── 내 모드·모드 찾기의 프로필 선택 칸: 그 화면을 떠나지 않고 다른 프로필을 선택한다. 선택은 런처 전체에서 하나다 (홈의 선택도 바뀐다) ──
    // 이 구간에서만 쓰는 프로필 둘(모드 하나가 든 26.3 Fabric, 1.21.4 바닐라)을 만들고 끝에서 지운다.
    const pickerFabric = await makeProfile('26.3 Fabric', '26.3', 'fabric');
    const pickerVanilla = await makeProfile('1.21.4 바닐라', '1.21.4', 'vanilla');
    const pickerModFile = 'picker-mod-1.0.jar';
    const pickerModJar = new AdmZip();
    pickerModJar.addFile('fabric.mod.json', Buffer.from(JSON.stringify({ schemaVersion: 1, id: 'picker-mod', name: '26.3 프로필의 모드', version: '1.0' })));
    fs.mkdirSync(path.join(profileFolder(pickerFabric.id), 'mods'), { recursive: true });
    pickerModJar.writeZip(path.join(profileFolder(pickerFabric.id), 'mods', pickerModFile));
    const homePicker = page.locator('#profile-picker-wrap');
    const modsPicker = page.locator('#mods-profile-picker');
    const browsePicker = page.locator('#browse-profile-picker');
    /** 선택 칸을 눌러 목록을 펼치고 다 펼쳐질 때까지 기다린다. */
    const openPicker = async (picker) => {
      await picker.locator('.profile-picker').click();
      await picker.locator('.profile-menu').waitFor();
      await picker.locator('.profile-menu').evaluate((menu) => Promise.all(menu.getAnimations().map((animation) => animation.finished)).then(() => true));
    };
    /** 선택 칸의 목록에서 프로필을 선택한다. 선택하면 목록은 닫힌다. */
    const pickProfile = async (picker, id) => {
      await openPicker(picker);
      await picker.locator(`.profile-menu [data-profile-id="${id}"]`).click();
      await picker.locator('.profile-menu').waitFor({ state: 'hidden' });
    };
    await nav('mods');
    await modRow(bundledMod).waitFor();
    assert.deepEqual(await pickerShows('#mods-profile-picker'), ['1.21.4 Fabric', ''], '이름이 버전과 로더를 말하면 닫힌 칸에는 `버전 · 로더` 가 없다');
    await openPicker(modsPicker);
    // 홈과 같은 목록이 칸 아래로 펼쳐지고, 선택한 프로필에 표시가 있다.
    const menuNames = (picker) => picker.locator('.profile-menu [data-profile-id] .profile-menu-name').allInnerTexts();
    assert.deepEqual(await menuNames(modsPicker), ['1.21.4 Fabric', '1.20.1 바닐라', '26.3 Fabric', '1.21.4 바닐라']);
    assert.deepEqual(await menuNames(homePicker), await menuNames(modsPicker), '홈과 같은 목록이다');
    assert.deepEqual(await modsPicker.locator('.profile-menu [data-action]').allInnerTexts(), ['프로필 관리', '새 프로필']);
    assert.equal(await modsPicker.locator('.profile-menu [aria-checked="true"]').getAttribute('data-profile-id'), firstProfile.id);
    const downBoxes = [await modsPicker.locator('.profile-picker').boundingBox(), await modsPicker.locator('.profile-menu').boundingBox()];
    assert.ok(downBoxes[1].y >= downBoxes[0].y + downBoxes[0].height, `목록은 칸 아래로 펼쳐진다: ${JSON.stringify(downBoxes)}`);
    await shot('mods-profile-picker');
    await modsPicker.locator(`.profile-menu [data-profile-id="${pickerFabric.id}"]`).click();
    await modRow(pickerModFile).waitFor();
    assert.equal(await modsPicker.locator('.profile-menu').isHidden(), true);
    assert.equal(await page.locator('#view-mods.active').count(), 1, '내 모드를 떠나지 않는다');
    assert.deepEqual(await shownMods(), [pickerModFile], '선택한 프로필의 모드만 보인다');
    assert.match(await text('#mods-list .mods-hint'), /플레이할 때 자동으로 설치됩니다/, '아직 플레이하지 않은 프로필에는 성능 모드가 언제 들어오는지 적는다');
    assert.equal(readJson(profilesIndex).selected, pickerFabric.id);
    await versionLabel('26.3 · Fabric');
    assert.deepEqual(await pickerShows('#profile-picker-wrap'), ['26.3 Fabric', '26.3 · Fabric'], '홈의 선택도 같다');
    await shot('mods-picked-profile');

    // 바닐라 프로필을 선택하면 목록 대신 안내가 나온다. 선택 칸은 그대로 있어서 다시 Fabric 프로필로 돌아올 수 있다.
    await pickProfile(modsPicker, pickerVanilla.id);
    await page.locator('#mods-vanilla-notice').waitFor();
    assert.equal(await page.locator('#mods-list').isHidden(), true);
    assert.deepEqual(await pickerShows('#mods-profile-picker'), ['1.21.4 바닐라', '']);
    await pickProfile(modsPicker, firstProfile.id);
    await page.locator('#mods-vanilla-notice').waitFor({ state: 'hidden' });
    await modRow(bundledMod).waitFor();
    assert.equal(readJson(profilesIndex).selected, firstProfile.id);

    // 검색칸의 글과 걸러 보기는 프로필을 바꾸면 비워진다.
    await page.locator('#mods-query').fill('cafeteria');
    await filterMods('켜짐');
    assert.deepEqual(await shownMods(), [bundledMod]);
    await pickProfile(modsPicker, pickerFabric.id);
    await modRow(pickerModFile).waitFor();
    assert.equal(await page.locator('#mods-query').inputValue(), '');
    assert.equal(await page.locator('#mods-filter .segment.active').getAttribute('data-filter'), 'all');

    // 모드 목록을 받는 사이에 프로필을 바꾸면, 늦게 온 앞 프로필의 목록은 새 프로필 아래에 잠깐도 보이지 않는다.
    // 메인의 답을 붙잡아 두었다가(진짜 처리기는 바로 부르고 답만 늦춘다) 앞 프로필(26.3 Fabric)의 것부터 놓아준다.
    // 붙잡기는 목록을 묻게 하는 일(탭 열기)보다 먼저 건다. 답은 든 파일로 가린다 (picker-mod 는 26.3 Fabric 에만 있다).
    await app.evaluate(({ ipcMain }) => {
      const handlers = ipcMain._invokeHandlers;
      const list = handlers.get('mods:list');
      const held = { answers: [], waiting: [], holding: true };
      globalThis.e2eHeldLists = held;
      handlers.set('mods:list', async (...args) => {
        const answer = await list(...args);

        if (held.holding) {
          const files = answer.ok ? answer.data.map((mod) => mod.fileName) : [];
          await new Promise((release) => {
            held.answers.push({ files, release });

            for (const wait of held.waiting.filter((item) => files.includes(item.fileName))) {
              held.waiting.splice(held.waiting.indexOf(wait), 1);
              wait.found();
            }
          });
        }

        return answer;
      });
      // fileName 이 든 답이 붙잡힐 때까지 기다린다 (이미 붙잡혀 있으면 바로). 30초 안에 붙잡히지 않으면 false.
      held.until = (fileName) =>
        new Promise((resolve) => {
          if (held.answers.some((answer) => answer.files.includes(fileName))) {
            resolve(true);
            return;
          }

          const timer = setTimeout(() => resolve(false), 30_000);
          held.waiting.push({
            fileName,
            found: () => {
              clearTimeout(timer);
              resolve(true);
            },
          });
        });
      // fileName 이 든 답만 놓아준다.
      held.releaseWith = (fileName) => {
        for (const answer of held.answers.filter((item) => item.files.includes(fileName))) {
          held.answers.splice(held.answers.indexOf(answer), 1);
          answer.release();
        }
      };
      held.restore = () => {
        held.holding = false;
        handlers.set('mods:list', list);
        held.answers.splice(0).forEach((answer) => answer.release());
      };
    });
    // app.evaluate 의 함수는 첫 인수로 electron 모듈을 받고, 넘긴 값은 둘째 인수로 받는다.
    const untilHeld = async (fileName) =>
      assert.equal(await app.evaluate((_electron, name) => globalThis.e2eHeldLists.until(name), fileName), true, `${fileName} 이 든 모드 목록을 묻지 않았다`);
    await nav('mods');
    await untilHeld(pickerModFile);
    await pickProfile(modsPicker, firstProfile.id);
    await versionLabel('1.21.4 · Fabric');
    await untilHeld(bundledMod);
    // 목록에 더해진 줄을 모두 적는다. 지금 보이는 줄이 아니라 더해진 노드를 적으므로, 곧바로 다른 목록으로 바뀌어도 한 번 그려진 줄은 남는다.
    await page.locator('#mods-list').evaluate((list) => {
      globalThis.e2eSeenMods = [];
      new MutationObserver((records) => {
        for (const record of records) {
          globalThis.e2eSeenMods.push(...[...record.addedNodes].map((node) => node.textContent));
        }
      }).observe(list, { childList: true, subtree: true });
    });
    // 앞 프로필의 답을 먼저 놓아주고 나머지를 놓아준다. 메인의 답은 놓아준 차례대로 화면에 닿으므로,
    // 새 프로필의 목록이 보일 때에는 화면이 앞 프로필의 답도 이미 받아서 처리했다 (그렸다면 위에서 적었다).
    await app.evaluate((_electron, name) => globalThis.e2eHeldLists.releaseWith(name), pickerModFile);
    await app.evaluate(() => globalThis.e2eHeldLists.restore());
    await modRow(bundledMod).waitFor();
    assert.deepEqual((await page.evaluate(() => globalThis.e2eSeenMods)).filter((seen) => seen.includes(pickerModFile)), [], '앞 프로필의 모드가 새 프로필 아래에 보였다');

    // 앞 프로필의 목록 요청이 늦게 실패해도 새 프로필 아래에 오류 알림이 남지 않는다 (그 프로필은 이미 떠났다).
    // 목록을 묻는 다음 요청 하나(처음 프로필의 것)만 붙잡았다가, 다른 프로필을 선택해 그 목록이 보인 뒤에 실패로 답한다.
    await toastGone();
    await nav('home');
    await app.evaluate(({ ipcMain }) => {
      const handlers = ipcMain._invokeHandlers;
      const list = handlers.get('mods:list');
      const late = {};
      const asked = new Promise((resolve) => {
        late.found = resolve;
      });
      handlers.set('mods:list', async () => {
        handlers.set('mods:list', list);
        await new Promise((release) => {
          late.release = release;
          late.found(true);
        });
        return { ok: false, error: { code: 'E2E_LATE_LIST', message: '앞 프로필의 모드 목록을 읽지 못했습니다 (E2E)' } };
      });
      // 붙잡힐 때까지 기다린다. 30초 안에 묻지 않으면 false.
      late.untilAsked = () => Promise.race([asked, new Promise((resolve) => setTimeout(() => resolve(false), 30_000))]);
      globalThis.e2eLateList = late;
    });
    await nav('mods');
    assert.equal(await app.evaluate(() => globalThis.e2eLateList.untilAsked()), true, '내 모드를 열면 목록을 묻는다');
    await pickProfile(modsPicker, pickerFabric.id);
    await modRow(pickerModFile).waitFor();
    await app.evaluate(() => globalThis.e2eLateList.release());
    // 놓아준 답은 이 요청의 답보다 먼저 화면에 닿는다.
    await page.evaluate(() => window.cafeteria.getState());
    assert.equal(await page.locator('.toast.error').count(), 0, '떠난 프로필의 목록 요청이 늦게 실패해도 알리지 않는다');
    await pickProfile(modsPicker, firstProfile.id);
    await modRow(bundledMod).waitFor();

    // ── 모드 찾기의 선택 칸: 선택하면 그 프로필의 버전으로 다시 찾는다 ──
    // 그 전에 처음 프로필(1.21.4 Fabric)에서 [설치] 를 누르고 메인의 답을 붙잡아 둔다 (진짜 처리기는 바로 부르고 답만 늦춘다).
    // 프로필을 바꾼 뒤 놓아주면 모드는 처음 프로필의 mods 에만 들어가고, 새 프로필의 찾은 목록과 [설치] 는 그대로다.
    await nav('browse');
    await page.locator('#browse-query').fill('');
    await page.locator('#browse-form button[type="submit"]').click();
    await page.waitForFunction(() => document.querySelectorAll('#browse-results .row').length === 20, null, { timeout: 60_000 });
    const firstJars = () => modFiles(firstProfile.id).filter((name) => name.endsWith('.jar'));
    const pickerJars = () => modFiles(pickerFabric.id).filter((name) => name.endsWith('.jar'));
    const jarsBefore = firstJars();
    const heldProject = await page.locator('#browse-results .row .button.primary', { hasText: /^설치$/ }).first().getAttribute('data-project-id');
    await app.evaluate(({ ipcMain }) => {
      const handlers = ipcMain._invokeHandlers;
      const install = handlers.get('browse:install');
      const held = { projects: [] };
      held.answered = new Promise((resolve) => {
        held.release = resolve;
      });
      held.called = new Promise((resolve) => {
        held.wasCalled = resolve;
      });
      globalThis.e2eHeldInstall = held;
      handlers.set('browse:install', async (...args) => {
        // args 는 [이벤트, 사이트, 프로젝트 번호] 다.
        held.projects.push(String(args[2]));
        held.wasCalled();
        const answer = install(...args);
        await held.answered;
        return answer;
      });
      // [설치] 를 눌러 메인에 물을 때까지 기다린다. 30초 안에 묻지 않으면 false.
      held.untilCalled = () =>
        new Promise((resolve) => {
          const timer = setTimeout(() => resolve(false), 30_000);
          held.called.then(() => {
            clearTimeout(timer);
            resolve(true);
          });
        });
      held.restore = () => {
        handlers.set('browse:install', install);
        held.release();
      };
    });
    await page.locator(`#browse-results .button.primary[data-project-id="${heldProject}"]`).click();
    assert.equal(await app.evaluate(() => globalThis.e2eHeldInstall.untilCalled()), true, '[설치] 를 누르면 메인에 묻는다');
    assert.deepEqual(await app.evaluate(() => globalThis.e2eHeldInstall.projects), [heldProject], '누른 모드 하나만 묻는다');
    await page.evaluate(() => document.querySelectorAll('#browse-results .row').forEach((row) => Object.assign(row, { e2eOld: true })));
    await pickProfile(browsePicker, pickerFabric.id);
    assert.equal(await page.locator('#view-browse.active').count(), 1, '모드 찾기를 떠나지 않는다');
    await waitForText('#browse-subtitle', 'Minecraft 26.3 · Fabric 모드');
    assert.equal(await text('#browse-subtitle'), 'Minecraft 26.3 · Fabric 모드');
    assert.deepEqual(await pickerShows('#browse-profile-picker'), ['26.3 Fabric', '']);
    // 26.3 으로 다시 찾은 목록이 다 올 때까지 기다린다 (앞 목록의 줄은 남지 않는다).
    await page.waitForFunction(
      () => {
        const rows = [...document.querySelectorAll('#browse-results .row')];
        return rows.length > 0 && !rows.some((row) => row.e2eOld) && !document.querySelector('#browse-results .empty');
      },
      null,
      { timeout: 60_000 },
    );
    const browseRows = () =>
      page.locator('#browse-results .row').evaluateAll((rows) =>
        rows.map((row) => [row.querySelector('.row-title').textContent, row.querySelector('.button.primary').textContent, row.querySelector('.button.primary').disabled]),
      );
    const rowsBefore = await browseRows();
    await shot('browse-picked-profile');
    await app.evaluate(() => globalThis.e2eHeldInstall.restore());
    // 설치는 누른 때 고른 프로필(1.21.4 Fabric)에 들어갔고 지금은 다른 프로필을 골랐으므로, 알림이 어느 프로필에 넣었는지 말한다.
    const heldToast = page.locator('.toast.success', { hasText: '설치 완료' }).first();
    await heldToast.waitFor({ timeout: 120_000 });
    assert.match(await heldToast.locator('.toast-text').innerText(), /^‘1\.21\.4 Fabric’에 .+ 설치 완료$/);
    assert.deepEqual(await browseRows(), rowsBefore, '새 프로필의 찾은 목록과 [설치] 는 그대로다');
    const newJars = firstJars().filter((name) => !jarsBefore.includes(name));
    assert.ok(newJars.length > 0, '받은 모드는 처음 프로필(1.21.4 Fabric)의 mods 에 들어간다');
    assert.deepEqual(pickerJars(), [pickerModFile], '새 프로필(26.3 Fabric)의 mods 에는 들어가지 않는다');
    await nav('mods');
    await modRow(pickerModFile).waitFor();
    assert.deepEqual(await shownMods(), [pickerModFile], '새 프로필의 내 모드에도 없다');
    await toastGone();

    // ── 이름이 32자인 프로필을 선택해도 가장 작은 창(920x600)에서 선택 칸이 줄을 넘지 않는다. 이름은 … 로 잘리고 전체는 title 로 보인다 ──
    const renamedPicked = await page.evaluate(([id, next]) => window.cafeteria.updateProfile(id, { name: next }), [pickerFabric.id, longName]);
    assert.equal(renamedPicked.ok, true, JSON.stringify(renamedPicked));
    await page.evaluate(() => refreshState());
    assert.deepEqual(await pickerShows('#mods-profile-picker'), [longName, '26.3 · Fabric'], '이름이 버전과 로더를 말하지 않으면 닫힌 칸에도 `버전 · 로더` 가 있다');
    const pickerSize = await page.evaluate(() => [window.innerWidth, window.innerHeight]);
    await resizeWindow(920, 600);

    for (const [view, host] of [['home', '#profile-picker-wrap'], ['mods', '#mods-profile-picker'], ['browse', '#browse-profile-picker']]) {
      await nav(view);
      await page.locator(`#view-${view}.active`).waitFor();
      const fit = await page.locator(host).evaluate((wrap) => {
        const name = wrap.querySelector('.profile-picker-name');
        const box = wrap.querySelector('.profile-picker').getBoundingClientRect();
        const row = wrap.closest('.view-header, .play-bar').getBoundingClientRect();
        const content = document.querySelector('.content');
        const lines = document.createRange();
        lines.selectNodeContents(name);
        return {
          name: name.textContent,
          title: name.title,
          cut: name.scrollWidth > name.clientWidth && getComputedStyle(name).textOverflow === 'ellipsis',
          oneLine: new Set([...lines.getClientRects()].map((line) => Math.round(line.top))).size === 1,
          inRow: box.left >= row.left - 0.5 && box.right <= row.right + 0.5,
          overflow: content.scrollWidth > content.clientWidth,
        };
      });
      assert.deepEqual(fit, { name: longName, title: longName, cut: true, oneLine: true, inRow: true, overflow: false }, `${view} 의 선택 칸 (920x600)`);
    }

    await shot('browse-picker-long-name');
    await resizeWindow(...pickerSize);

    // ── 선택 칸과 [⋯] 메뉴는 연 채 다른 탭으로 가거나 창이 포커스를 잃으면(다른 창으로 가면) 닫힌다 ──
    // 탭 이름을 누르면 바깥 누르기로도 닫히므로, 누르지 않고 탭이 바뀌는 경우는 showView 를 바로 불러 본다.
    await nav('mods');
    await openPicker(modsPicker);
    assert.equal(await modsPicker.locator('.profile-picker').getAttribute('aria-expanded'), 'true');
    await nav('browse');
    await page.locator('#view-browse.active').waitFor();
    assert.equal(await modsPicker.locator('.profile-menu').isHidden(), true, '다른 탭으로 가면 닫힌다');
    assert.equal(await modsPicker.locator('.profile-picker').getAttribute('aria-expanded'), 'false');
    await openPicker(browsePicker);
    await page.evaluate(() => showView('mods'));
    assert.equal(await browsePicker.locator('.profile-menu').isHidden(), true, '누르지 않고 탭이 바뀌어도 닫힌다');
    await openPicker(modsPicker);
    await page.evaluate(() => window.dispatchEvent(new Event('blur')));
    assert.equal(await modsPicker.locator('.profile-menu').isHidden(), true, '창이 포커스를 잃으면 닫힌다');
    // Tab 으로 목록 밖으로 나가면 닫힌다 ([⋯] 메뉴와 같다). 키보드 포커스는 목록 다음 칸으로 간다.
    await openPicker(modsPicker);
    await modsPicker.locator('.profile-menu [data-action="new"]').focus();
    await page.keyboard.press('Tab');
    await modsPicker.locator('.profile-menu').waitFor({ state: 'hidden' });
    assert.equal(await modsPicker.locator('.profile-picker').getAttribute('aria-expanded'), 'false');
    assert.equal(await modsPicker.evaluate((host) => host.contains(document.activeElement)), false, 'Tab 은 선택 칸 다음으로 간다');
    // 목록은 한 번에 하나만 펼친다: 다른 칸의 목록이 펼쳐지면 먼저 펼친 목록은 닫힌다.
    await openPicker(modsPicker);
    await page.evaluate(() => profilePickers.find((picker) => picker.host.id === 'browse-profile-picker').setOpen(true));
    assert.deepEqual(
      await page.evaluate(() => ['#mods-profile-menu', '#browse-profile-menu'].map((id) => document.querySelector(id).hidden)),
      [true, false],
      '다른 칸의 목록을 펼치면 먼저 펼친 목록은 닫힌다',
    );
    assert.equal(await modsPicker.locator('.profile-picker').getAttribute('aria-expanded'), 'false');
    await page.keyboard.press('Escape');
    assert.equal(await page.evaluate(() => document.querySelector('#browse-profile-menu').hidden), true);
    await nav('profiles');
    await openCardMenu(firstProfile.id);
    await page.evaluate(() => showView('home'));
    assert.equal(await popupMenu.isHidden(), true, '[⋯] 메뉴도 탭이 바뀌면 닫힌다');
    await nav('profiles');
    await openCardMenu(firstProfile.id);
    await page.evaluate(() => window.dispatchEvent(new Event('blur')));
    assert.equal(await popupMenu.isHidden(), true, '[⋯] 메뉴도 창이 포커스를 잃으면 닫힌다');

    // ── 선택 칸을 열어 둔 동안 상태 알림이 와서 화면을 다시 그려도 키보드 포커스가 그 항목에 남는다 (홈, 내 모드) ──
    const sendToLauncher = (channel) =>
      app.evaluate(
        ({ BrowserWindow }, name) =>
          BrowserWindow.getAllWindows()
            .find((win) => !new URL(win.webContents.getURL()).searchParams.has('page'))
            .webContents.send(name),
        channel,
      );

    for (const [view, picker] of [['home', homePicker], ['mods', modsPicker]]) {
      await nav(view);
      await page.locator(`#view-${view}.active`).waitFor();
      // 탭을 열 때 받는 상태가 먼저 다 오게 한다.
      await page.evaluate(() => refreshState());
      await picker.locator('.profile-picker').focus();
      await page.keyboard.press('Enter');
      await picker.locator('.profile-menu').waitFor();
      await page.keyboard.press('ArrowDown');
      assert.equal(await page.evaluate(() => document.activeElement.dataset.profileId), pickerVanilla.id, `${view}: 방향키로 다음 프로필로 간다`);
      await watchText('#version-label');
      await sendToLauncher('profiles-changed');
      await page.waitForFunction(() => globalThis.e2eTexts.length > 0);
      assert.equal(await page.evaluate(() => document.activeElement.dataset.profileId), pickerVanilla.id, `${view}: 상태가 와서 다시 그려도 키보드 포커스가 남는다`);
      // 다른 프로필의 이름이 바뀌어 목록을 새로 만들어도 키보드 포커스는 같은 프로필의 (새로 만든) 항목에 있다.
      const renamePicked = (name) =>
        page.evaluate(
          async ([id, next]) => {
            await window.cafeteria.updateProfile(id, { name: next });
            await refreshState();
          },
          [pickerFabric.id, name],
        );
      const pickedName = await page.evaluate((id) => state.info.profiles.find((item) => item.id === id).name, pickerFabric.id);
      const renamedItem = picker.locator('.profile-menu .profile-menu-name', { hasText: '이름을 바꾼 26.3' });
      await renamePicked('이름을 바꾼 26.3');
      await renamedItem.waitFor();
      assert.deepEqual(
        await page.evaluate(() => [document.activeElement.dataset.profileId, document.activeElement.isConnected]),
        [pickerVanilla.id, true],
        `${view}: 목록을 새로 만들어도 키보드 포커스가 같은 프로필에 남는다`,
      );
      await renamePicked(pickedName);
      await renamedItem.waitFor({ state: 'detached' });
      assert.equal(await picker.locator('.profile-menu').isVisible(), true);
      await page.keyboard.press('Escape');
      await picker.locator('.profile-menu').waitFor({ state: 'hidden' });
      assert.equal(await picker.locator('.profile-picker').evaluate((button) => document.activeElement === button), true, `${view}: Esc 로 닫으면 칸으로 포커스가 돌아온다`);
    }

    // 이 구간에서 만든 프로필과 받은 모드를 치우고 1.21.4 Fabric 으로 돌아간다.
    for (const name of newJars) {
      fs.rmSync(path.join(modsDir, name));
    }

    await page.evaluate((id) => window.cafeteria.selectProfile(id), firstProfile.id);

    for (const created of [pickerFabric, pickerVanilla]) {
      const folder = profileFolder(created.id);
      const removed = await page.evaluate((id) => window.cafeteria.removeProfile(id), created.id);
      assert.equal(removed.ok, true, JSON.stringify(removed));
      fs.rmSync(folder, { recursive: true, force: true });
    }

    await takeTrashed();
    await versionLabel('1.21.4 · Fabric');
    await toastGone();

    // ── 설정 가져오기 (설정 창 안의 섹션. 왼쪽 목차를 누르면 그 섹션으로 스크롤한다) ──
    // 옮겨 온 options.txt(프로필끼리 설정 가져오기의 원본)를 치운다. 다른 클라이언트의 options.txt 가 건너뛰지 않고 복사되게 한다.
    fs.rmSync(path.join(profileDir, 'options.txt'));
    await app.evaluate(({ ipcMain }) => {
      const handlers = ipcMain._invokeHandlers;
      const find = handlers.get('import:find');
      globalThis.e2eImportFinds = 0;
      handlers.set('import:find', (...args) => {
        globalThis.e2eImportFinds += 1;
        return find(...args);
      });
    });
    /** 왼쪽 목차에서 그 섹션으로 가서 스크롤이 멈추고 나면, 이 PC 에서 가져올 설정을 지금까지 몇 번 찾았는지. */
    const findsAfterGoingTo = async (id) => {
      await settingsWindow.locator(`.settings-toc [data-section="${id}"]`).click();
      await sectionInView(id);
      await settingsWindow.waitForTimeout(500);
      return app.evaluate(() => globalThis.e2eImportFinds);
    };
    let settingsWindow = await openPage('settings');
    assert.deepEqual(await settingsWindow.locator('.settings-toc .toc-item').allInnerTexts(), ['게임', '런처', '폴더', '설정 가져오기', '공유', 'CurseForge', '업데이트', '관리']);
    // 바로 실행을 지원하지 않는 환경(Linux)은 공식 런처로 실행하므로 공식 런처 위치 줄이 보인다 (바로 실행일 때 숨는 것은 아래의 설치한 런처 검사).
    assert.equal(await settingsWindow.locator('#setting-launcher-row').isVisible(), true, '공식 런처로 실행하면 공식 런처 위치 줄이 보인다');
    assert.equal(await findsAfterGoingTo('settings-game'), 0, '설정 창을 열기만 해서는 PC 의 폴더를 훑지 않는다');
    assert.equal(await findsAfterGoingTo('settings-curseforge'), 0, '지나쳐 가기만 해도 훑지 않는다');
    assert.equal(await findsAfterGoingTo('settings-import'), 1, '설정 가져오기가 보이면 찾는다');
    const source = settingsWindow.locator('#import-sources .source').filter({ hasText: '기본 마인크래프트 폴더' });
    await source.waitFor({ timeout: 30_000 });
    assert.equal(await findsAfterGoingTo('settings-game'), 1);
    assert.equal(await findsAfterGoingTo('settings-import'), 1, '같은 창에서 다시 보여도 찾아 둔 것을 쓴다');
    await settingsWindow.locator('#import-rescan').click();
    await settingsWindow.waitForTimeout(500);
    assert.equal(await app.evaluate(() => globalThis.e2eImportFinds), 2, '[다시 찾기] 는 다시 찾는다');
    await source.waitFor({ timeout: 30_000 });
    assert.equal(await source.locator('.source-path').innerText(), minecraftDir);
    assert.deepEqual(await source.locator('.import-item strong').allInnerTexts(), [
      '게임 설정',
      '서버 목록',
      'Xaero 미니맵·월드맵 설정',
      'Xaero 웨이포인트·지도 데이터',
      '리소스팩',
    ]);
    assert.equal(await source.locator('.import-item input:checked').count(), 5);
    await shot('import-sources');

    // 서버 목록만 빼고 가져온다
    await source.locator('input[data-item="servers"]').uncheck();
    await source.locator('.button.primary').click();
    await waitForText('.toast.success', '파일 5개를 가져왔습니다.');
    assert.match(fs.readFileSync(path.join(profileDir, 'options.txt'), 'utf8'), /^mouseSensitivity:0\.31$/m);
    assert.ok(fs.existsSync(path.join(profileDir, 'config', 'xaero', 'minimap', 'client.cfg')));
    assert.ok(fs.existsSync(path.join(profileDir, 'config', 'xaerohud.txt')));
    assert.ok(fs.existsSync(path.join(profileDir, 'xaero', 'minimap', 'Multiplayer_example', 'waypoints.txt')));
    assert.ok(fs.existsSync(path.join(profileDir, 'resourcepacks', 'pvp.zip')));
    assert.equal(fs.existsSync(path.join(profileDir, 'servers.dat')), false, '고르지 않은 항목은 가져오지 않는다');
    await toastGone();

    // 다시 가져오면 이미 있는 파일은 건너뛰고(options.txt 는 건너뛰지 않고 지금 설정에 합친다), 덮어쓰기를 켜면 바꾼다
    fs.writeFileSync(path.join(profileDir, 'options.txt'), 'version:4189\nmouseSensitivity:0.9\nonlyHere:1\n');
    await source.locator('.button.primary').click();
    await waitForText('.toast.success', '건너뛴 파일 4개');
    await waitForText('.toast.success', 'options.txt: 조작키와 게임 설정을 지금 설정에 합쳤습니다.');
    await waitForText('.toast.success', '되돌리려면 프로필의 [⋯] → 이전 설정으로 되돌리기를 누르세요.');
    const mergedOptions = fs.readFileSync(path.join(profileDir, 'options.txt'), 'utf8');
    assert.match(mergedOptions, /^mouseSensitivity:0\.31$/m);
    assert.match(mergedOptions, /^onlyHere:1$/m);
    await toastGone();
    await source.locator('.source-footer input[type="checkbox"]').check();
    await source.locator('.button.primary').click();
    await waitForText('.toast.success', '파일 5개를 가져왔습니다.');
    assert.match(fs.readFileSync(path.join(profileDir, 'options.txt'), 'utf8'), /^mouseSensitivity:0\.31$/m);
    await toastGone();
    // 다른 클라이언트 가져오기가 남긴 백업은 뒤의 설정 공유 검사(백업이 없는 상태에서 시작)와 섞이지 않게 치운다.
    fs.rmSync(backupsDir, { recursive: true });

    // ── 설정 가져오기의 프로필 선택 칸: 선택은 런처 전체에서 하나라 이 창의 다른 항목과 홈도 따라 바뀌고, 가져오기는 그 프로필의 폴더에 들어간다 ──
    const settingsPicker = settingsWindow.locator('#settings-profile-picker');
    const settingsPickerMenu = settingsPicker.locator('.profile-menu');
    /** 설정 창의 선택 칸에서 그 프로필을 선택하고, 이 창의 다른 항목과 홈이 따라 바뀔 때까지 기다린다. */
    const pickInSettings = async ({ id, name }) => {
      await settingsPicker.locator('.profile-picker').click();
      await settingsPickerMenu.locator(`[data-profile-id="${id}"]`).click();
      await settingsWindow.waitForFunction(
        (wanted) =>
          document.querySelector('#settings-profile-picker .profile-picker-name').textContent === wanted &&
          [...document.querySelectorAll('#page-settings .setting-profile')].every((node) => node.textContent.endsWith(`: ${wanted}`)),
        name,
      );
      await page.waitForFunction((wanted) => document.querySelector('#profile-picker-name').textContent === wanted, name);
      assert.equal(readJson(profilesIndex).selected, id);
      assert.equal(await settingsPickerMenu.isHidden(), true, '선택하면 목록이 닫힌다');
    };
    // 스크린샷 구간에서 만든 1.20.1 바닐라가 아직 있어서 프로필이 둘이다. 지워서 하나만 남으면 가져올 다른 프로필이 없으므로 버튼이 숨고, 다시 만들면 나타난다.
    const fromOtherProfile = settingsWindow.locator('#settings-import-from-profile');
    const removeWithFolder = async (id) => {
      const folder = profileFolder(id);
      assert.equal((await page.evaluate((profileId) => window.cafeteria.removeProfile(profileId), id)).ok, true);
      fs.rmSync(folder, { recursive: true, force: true });
      await takeTrashed();
    };
    assert.equal(await fromOtherProfile.isVisible(), true);
    await removeWithFolder(created.data.id);
    await fromOtherProfile.waitFor({ state: 'hidden' });
    const importTarget = await makeProfile('설정 적용', '1.21.4', 'vanilla');
    const importTargetDir = profileFolder(importTarget.id);
    await fromOtherProfile.waitFor();
    await settingsPicker.locator('.profile-picker').click();
    await settingsPickerMenu.waitFor();
    assert.deepEqual(
      await settingsPickerMenu.locator('button').evaluateAll((buttons) => buttons.map((button) => button.dataset.profileId)),
      [firstProfile.id, importTarget.id],
      '이 창에는 프로필 탭이 없으므로 "프로필 관리"와 "새 프로필"은 없다',
    );
    await shot('settings-import-picker');
    await settingsWindow.keyboard.press('Escape');
    await settingsPickerMenu.waitFor({ state: 'hidden' });
    await settingsWindow.waitForTimeout(500);
    assert.equal(settingsWindow.isClosed(), false, '목록을 펼친 채 Esc 를 누르면 목록만 닫힌다');
    await pickInSettings(importTarget);
    await source.locator('.button.primary').click();
    await waitForText('.toast.success', '파일 5개를 가져왔습니다.');
    assert.match(fs.readFileSync(path.join(importTargetDir, 'options.txt'), 'utf8'), /^mouseSensitivity:0\.31$/m);
    assert.equal(fs.existsSync(backupsDir), false, '앞 프로필에는 아무것도 하지 않는다');
    assert.equal(await app.evaluate(() => globalThis.e2eImportFinds), 2, '프로필을 바꿔도 찾아 둔 설정을 그대로 쓴다');
    await toastGone();

    // ── [다른 프로필에서 가져오기]: 프로필 카드의 설정 가져오기와 같은 창이 설정 창에 뜬다 ──
    fs.writeFileSync(path.join(profileDir, 'options.txt'), 'version:4189\nmouseSensitivity:0.31\nkey_key.attack:key.keyboard.g\n');
    const otherProfileDialog = settingsWindow.locator('#settings-import-dialog');
    await fromOtherProfile.click();
    await otherProfileDialog.waitFor();
    assert.equal(await text('#settings-import-target'), '설정 적용 (1.21.4 · 바닐라)');
    await shot('settings-import-from-profile');
    await settingsWindow.keyboard.press('Escape');
    await otherProfileDialog.waitFor({ state: 'hidden' });
    await settingsWindow.waitForTimeout(500);
    assert.equal(settingsWindow.isClosed(), false, '가져오기 창을 연 채 Esc 를 누르면 그 창만 닫힌다');
    await fromOtherProfile.click();
    await otherProfileDialog.waitFor();
    await settingsWindow.locator('#settings-import-source').selectOption(firstProfile.id);
    await settingsWindow.locator('#import-part-options').uncheck();
    const askedInSettings = settingsWindow.waitForEvent('dialog');
    await settingsWindow.locator('#settings-import-run').click();
    assert.match((await askedInSettings).message(), /^‘1\.21\.4 Fabric’의 설정을 ‘설정 적용’에 적용할까요\?\n바뀌는 설정: 조작키\n/);
    await otherProfileDialog.waitFor({ state: 'hidden' });
    await waitForText('.toast.success', '‘설정 적용’에 설정을 가져왔습니다: 조작키');
    assert.match(fs.readFileSync(path.join(importTargetDir, 'options.txt'), 'utf8'), /^key_key\.attack:key\.keyboard\.g$/m);
    await toastGone();

    // 가장 작은 설정 창에서도 선택 칸과 버튼이 한 줄에 있고, 창 아래쪽에서 펼쳐도 목록이 다 보인다.
    const pickerWindowSize = await settingsWindow.evaluate(() => [window.innerWidth, window.innerHeight]);
    await resizeWindow(720, 500, settingsWindow);
    await settingsPicker.locator('.profile-picker').evaluate((button) => {
      const scroller = document.querySelector('#settings-scroll');
      scroller.scrollTop += button.getBoundingClientRect().bottom - scroller.getBoundingClientRect().bottom;
    });
    await settingsPicker.locator('.profile-picker').click();
    await settingsPickerMenu.waitFor();
    const pickerRoom = await settingsWindow.evaluate(() => {
      const view = document.querySelector('#settings-scroll').getBoundingClientRect();
      const inside = (selector) => {
        const box = document.querySelector(selector).getBoundingClientRect();
        return box.left >= view.left && box.right <= view.right && box.top >= view.top && box.bottom <= view.bottom;
      };
      const middle = (selector) => {
        const box = document.querySelector(selector).getBoundingClientRect();
        return box.top + box.height / 2;
      };
      return {
        list: inside('#settings-profile-menu'),
        button: inside('#settings-import-from-profile'),
        oneLine: Math.abs(middle('#settings-profile-picker') - middle('#settings-import-from-profile')) < 4,
      };
    });
    assert.deepEqual(pickerRoom, { list: true, button: true, oneLine: true });
    await shot('settings-import-picker-minimum-window');
    await settingsWindow.keyboard.press('Escape');
    await settingsPickerMenu.waitFor({ state: 'hidden' });
    await resizeWindow(...pickerWindowSize, settingsWindow);

    // ── 설정 창에서 프로필을 바꾸는 동안 런처 창에 떠 있던 것: 모드팩 창은 닫히고, 삭제 확인은 보던 프로필의 모드를 지운다 (두 프로필에 이름이 같은 파일이 있다) ──
    await pickInSettings(firstProfile);
    putModJar('both.jar', { id: 'both', name: '두 프로필의 모드', version: '1.0' });
    const otherBoth = path.join(importTargetDir, 'mods', 'both.jar');
    fs.mkdirSync(path.dirname(otherBoth), { recursive: true });
    fs.copyFileSync(path.join(modsDir, 'both.jar'), otherBoth);
    await nav('mods');
    await comeBack();
    await modRow('both.jar').waitFor();
    await modsMenu('export');
    await exportDialog.waitFor();
    await pickInSettings(importTarget);
    await exportDialog.waitFor({ state: 'hidden' });
    await pickInSettings(firstProfile);
    whileAsked = () => settingsWindow.evaluate((id) => window.cafeteria.selectProfile(id), importTarget.id);
    await modRow('both.jar').locator('.button.danger').click();
    await page.locator('.toast.success', { hasText: '두 프로필의 모드 모드를 삭제했습니다' }).waitFor();
    assert.equal(readJson(profilesIndex).selected, importTarget.id, '확인이 떠 있는 동안 다른 프로필을 선택했다');
    assert.deepEqual(await takeTrashed(), [path.join(modsDir, 'both.jar')]);
    assert.equal(fs.existsSync(otherBoth), true, '새로 선택한 프로필의 모드는 그대로다');
    ui = page;
    await toastGone();
    ui = settingsWindow;

    // 1.21.4 Fabric 으로 돌아가고 이 구간에서 만든 것을 치운다.
    await pickInSettings(firstProfile);
    await removeWithFolder(importTarget.id);
    await fromOtherProfile.waitFor({ state: 'hidden' });

    // ── 설정 목차: 움직임을 끈 사람에게는 부드럽게 구르지 않고 바로 간다 (누른 바로 그때 이미 그 자리). 움직임을 켜면 부드럽게 구른다 ──
    // (가져올 설정은 위에서 찾아 두었으므로 설정 가져오기를 지나쳐 가도 다시 찾지 않는다.)
    /** 맨 위에서 목차의 그 섹션을 눌렀을 때: [누른 바로 그때의 스크롤 위치, 1초 뒤의 스크롤 위치]. */
    const tocJump = (id) =>
      settingsWindow.evaluate(async (sectionId) => {
        const scroller = document.querySelector('#settings-scroll');
        scroller.scrollTo({ top: 0 });
        document.querySelector(`.settings-toc [data-section="${sectionId}"]`).click();
        const right = scroller.scrollTop;
        await new Promise((resolve) => setTimeout(resolve, 1000));
        return [right, scroller.scrollTop];
      }, id);
    const [jumped, jumpEnd] = await tocJump('settings-update');
    assert.ok(jumpEnd > 0 && jumped === jumpEnd, `움직임을 끈 사람에게는 목차를 누르면 바로 간다: ${jumped} → ${jumpEnd}`);
    await settingsWindow.emulateMedia({ reducedMotion: 'no-preference' });
    const [glided, glideEnd] = await tocJump('settings-update');
    assert.ok(glided < glideEnd, `움직임을 켜면 부드럽게 구른다: ${glided} → ${glideEnd}`);
    await settingsWindow.emulateMedia({ reducedMotion: 'reduce' });

    // ── 설정: 폴더. 세 [열기] 는 차례로 런처 폴더(게임 폴더), 선택한 프로필의 폴더, 그 프로필의 로그 폴더를 연다 ──
    // (가져올 설정을 찾는 검사가 끝난 뒤에 간다. 폴더 섹션 바로 아래가 설정 가져오기라 먼저 가면 찾기가 시작된다.)
    await settingsWindow.locator('.settings-toc [data-section="settings-folders"]').click();
    await sectionInView('settings-folders');
    assert.deepEqual(await settingsWindow.locator('#settings-folders .setting-text > strong').allInnerTexts(), ['런처 폴더', '프로필 폴더', '로그 폴더']);
    assert.deepEqual(await settingsWindow.locator('#settings-folders .setting-text > .muted').allInnerTexts(), [
      '프로필과 게임 파일이 있는 폴더',
      '‘1.21.4 Fabric’의 모드, 월드, 스크린샷',
      '게임이 꺼졌을 때 원인을 확인하는 기록',
    ]);
    assert.deepEqual(await settingsWindow.locator('#settings-folders .setting-profile').allInnerTexts(), ['프로필: 1.21.4 Fabric']);
    /** 설정 창의 버튼을 누르고 메인이 연 폴더들을 받는다. */
    const openedBy = async (selector) => {
      await settingsWindow.locator(selector).click();
      return takeOpened();
    };
    assert.deepEqual(await openedBy('#setting-open-launcher-folder'), [gameDir]);
    assert.deepEqual(await openedBy('#setting-open-profile-folder'), [profileDir]);
    assert.deepEqual(await openedBy('#setting-open-logs'), [path.join(profileDir, 'logs')]);
    assert.equal(await settingsWindow.locator('#settings-manage #setting-open-logs').count(), 0, '로그 폴더는 관리에서 폴더로 옮겼다');
    await shot('settings-folders');
    // 가장 작은 설정 창에서도 세 [열기] 가 잘리지 않는다.
    const foldersSize = await settingsWindow.evaluate(() => [window.innerWidth, window.innerHeight]);
    await resizeWindow(720, 500, settingsWindow);
    await settingsWindow.locator('.settings-toc [data-section="settings-folders"]').click();
    await sectionInView('settings-folders');
    const folderButtonsOut = await settingsWindow.locator('#settings-folders .setting-control .button').evaluateAll((buttons) => {
      const scroller = document.querySelector('#settings-scroll').getBoundingClientRect();
      return buttons.filter((button) => {
        const box = button.getBoundingClientRect();
        return box.width === 0 || box.left < scroller.left || box.right > scroller.right;
      }).length;
    });
    assert.equal(folderButtonsOut, 0, '720x500 에서도 [열기] 가 스크롤 칸 안에 있다');
    await shot('settings-folders-minimum-window');
    await resizeWindow(...foldersSize, settingsWindow);
    // 가져오기는 누르는 즉시 끝난다. 바꾼 설정이 없으므로 닫아도 settings.json 은 그대로다.
    const settingsBeforeClose = fs.readFileSync(settingsFile, 'utf8');
    await closePageWindow(settingsWindow, () => settingsWindow.locator('.page:not([hidden]) .page-close').click());
    assert.equal(fs.readFileSync(settingsFile, 'utf8'), settingsBeforeClose);

    // ── CurseForge: 키가 없으면 안내 후 설정 창의 CurseForge 칸으로 ──
    await nav('browse');
    await page.locator('.segment[data-source="curseforge"]').click();
    await waitForText('#browse-results', 'API 키가 필요합니다');
    const settingsGap = await page.evaluate(() => {
      const button = document.querySelector('#browse-go-settings');
      return button.getBoundingClientRect().top - button.previousElementSibling.getBoundingClientRect().bottom;
    });
    assert.ok(settingsGap >= 8 && settingsGap <= 14, `[설정으로 이동] 은 글과 떨어져 있다 (${settingsGap}px)`);
    await shot('browse-curseforge-no-key');
    settingsWindow = await openPage('settings', () => page.locator('#browse-go-settings').click());
    await sectionInView('settings-curseforge');

    // ── 설정: 바꾼 값은 초안에만 있다가, 저장을 누르면 한꺼번에 저장되고 창이 닫힌다 ──
    const settingsBeforeDraft = fs.readFileSync(settingsFile, 'utf8');
    assert.equal(await settingsWindow.locator('#settings-dirty').isHidden(), true, '바꾸기 전에는 저장하지 않은 변경 사항이 없다');
    await setSlider('#setting-memory', '8');
    await waitForText('#setting-memory-value', '8 GB');
    assert.equal(await settingsWindow.locator('#setting-resolution-width').isDisabled(), true);
    await settingsWindow.locator('#setting-resolution-enabled').check();
    await settingsWindow.waitForFunction(() => !document.querySelector('#setting-resolution-width').disabled);
    await settingsWindow.locator('#setting-resolution-width').fill('1920');
    await settingsWindow.locator('#setting-resolution-width').blur();
    // 지우는 동안 보이는 범위 밖 값(192)은 초안에 넣지 않는다. 범위 안으로 맞추는 것은 칸을 떠날 때다.
    await settingsWindow.locator('#setting-resolution-width').press('End');
    await settingsWindow.locator('#setting-resolution-width').press('Backspace');
    assert.equal(await settingsWindow.locator('#setting-resolution-width').inputValue(), '192');
    assert.equal(await settingsWindow.evaluate(() => state.settingsPage.draft.resolutionWidth), 1920, '쓰는 동안 640 으로 맞춰지지 않는다');
    await settingsWindow.locator('#setting-resolution-width').fill('1920');
    await settingsWindow.locator('#setting-resolution-width').blur();
    await settingsWindow.locator('#setting-resolution-height').fill('99999');
    await settingsWindow.locator('#setting-resolution-height').blur();
    await settingsWindow.waitForFunction(() => document.querySelector('#setting-resolution-height').value === '4320');
    await settingsWindow.locator('#setting-resolution-height').fill('1080');
    await settingsWindow.locator('#setting-resolution-height').blur();
    await settingsWindow.locator('#setting-jvm-args').fill('-Dcafeteria.test=1');
    await settingsWindow.locator('#setting-jvm-args').blur();
    await settingsWindow.waitForFunction(() => document.querySelector('#setting-resolution-height').value === '1080');
    await settingsWindow.locator('#curseforge-key').fill('e2e-dummy-key');
    await settingsWindow.locator('#settings-dirty').waitFor();
    assert.equal(await text('#settings-dirty'), '저장하지 않은 변경 사항');
    await settingsWindow.waitForTimeout(300);
    assert.equal(fs.readFileSync(settingsFile, 'utf8'), settingsBeforeDraft, '저장하기 전에는 settings.json 이 그대로다');
    await shot('settings-draft');
    await closePageWindow(settingsWindow, () => settingsWindow.locator('#settings-save').click());

    // 런처 창도 저장된 설정을 알림으로 받는다 (플레이 방식, 모드 목록 등).
    await page.waitForFunction(() => state.info.settings.memoryGb === 8);
    let saved = readJson(settingsFile);
    assert.equal(saved.memoryGb, 8);
    assert.equal(saved.resolutionEnabled, true);
    assert.equal(saved.resolutionWidth, 1920);
    assert.equal(saved.resolutionHeight, 1080);
    assert.equal(saved.jvmArgs, '-Dcafeteria.test=1');
    assert.ok(saved.curseforgeKey, '입력칸에 쓴 CurseForge 키도 저장된다');

    // ── 설정: 다시 열어 바꾼 뒤 되돌리기 → 화면이 저장값으로 ──
    settingsWindow = await openPage('settings');
    assert.equal(await text('#curseforge-key-state'), '저장됨');
    assert.equal(await settingsWindow.locator('#curseforge-key').inputValue(), '', '저장한 키는 입력칸에 남기지 않는다');
    assert.equal(await settingsWindow.locator('#settings-dirty').isHidden(), true);
    assert.equal(await settingsWindow.locator('#settings-revert').isDisabled(), true, '바꾼 것이 없으면 되돌릴 것도 없다');
    // 메모리 막대 옆에 이 PC 의 메모리를 적고, 절반을 넘기면 주황색으로 알려 준다. 값은 막지 않는다.
    assert.equal(await text('#setting-memory-total'), `이 PC 는 ${Math.round(os.totalmem() / 1024 ** 3)}GB`);
    const memoryWarning = settingsWindow.locator('#setting-memory-warning');
    await settingsWindow.evaluate(() => {
      state.info.totalMemoryGb = 16;
      renderSettingsDraft();
    });
    assert.equal(await text('#setting-memory-total'), '이 PC 는 16GB');
    await setSlider('#setting-memory', '8');
    assert.equal(await memoryWarning.isHidden(), true, '딱 절반은 괜찮다');
    await setSlider('#setting-memory', '9');
    assert.equal(await memoryWarning.innerText(), '절반 넘게 할당하면 다른 프로그램이 느려질 수 있습니다.');
    assert.equal(await text('#setting-memory-value'), '9 GB');
    await shot('settings-memory-over-half');
    const settingsSize = await settingsWindow.evaluate(() => [window.innerWidth, window.innerHeight]);
    await resizeWindow(720, 500, settingsWindow);
    await shot('settings-memory-over-half-minimum-window');
    await resizeWindow(...settingsSize, settingsWindow);
    await setSlider('#setting-memory', '12');
    await waitForText('#setting-memory-value', '12 GB');
    await settingsWindow.locator('#settings-dirty').waitFor();
    await settingsWindow.waitForTimeout(300);
    saved = readJson(settingsFile);
    assert.equal(saved.memoryGb, 8, '저장하기 전에는 메모리가 그대로다');
    await shot('settings-reopened-draft');
    // 기본값은 입력칸에 쓴 CurseForge 키를 그대로 둔다.
    await settingsWindow.locator('#curseforge-key').fill('e2e-typed-key');
    await settingsWindow.locator('#settings-defaults').click();
    await waitForText('#setting-memory-value', '4 GB');
    assert.equal(await settingsWindow.locator('#curseforge-key').inputValue(), 'e2e-typed-key', '기본값을 눌러도 입력칸에 쓴 키는 그대로다');
    await settingsWindow.locator('#settings-revert').click();
    await waitForText('#setting-memory-value', '8 GB');
    assert.equal(await settingsWindow.locator('#curseforge-key').inputValue(), '');
    assert.equal(await settingsWindow.locator('#settings-dirty').isHidden(), true);
    await answerDialogs({ open: null });

    // 자동 업데이트 설명: 받아 둔 새 버전을 스스로 다시 시작해서 설치한다고 알려 준다
    assert.equal(
      await text('#page-settings .setting-text:has(#update-status) > .muted:not(#update-status)'),
      '새 버전이 나오면 자동으로 받아 설치합니다.',
    );

    // 자동 업데이트: 이 실행 방식(개발 실행, Linux)은 지원 대상이 아니므로 안내문이 나오고, 확인을 눌러도 오류가 없어야 한다
    assert.match(await text('#update-status'), /설치 파일로 설치한 Windows 런처에서만 자동 업데이트를 지원합니다/);
    assert.equal(await page.locator('#update-box').isHidden(), true);
    assert.equal(await settingsWindow.locator('#setting-auto-update').isChecked(), true);
    assert.equal(await settingsWindow.locator('#setting-mod-update-check').isChecked(), true, '모드 업데이트 확인은 기본으로 켜져 있다');
    await settingsWindow.locator('#setting-check-update').click();

    // X 로 닫으면 저장된다
    await settingsWindow.locator('#setting-auto-update').uncheck();
    await settingsWindow.locator('#setting-mod-update-check').uncheck();
    await settingsWindow.waitForTimeout(300);
    assert.equal(readJson(settingsFile).autoUpdate, true, '닫기 전에는 저장하지 않는다');
    await closePageWindow(settingsWindow, () => settingsWindow.locator('.page:not([hidden]) .page-close').click());
    saved = readJson(settingsFile);
    assert.equal(saved.autoUpdate, false);
    assert.equal(saved.modUpdateCheck, false);

    // Esc 로 닫아도 저장된다
    settingsWindow = await openPage('settings');
    assert.equal(await settingsWindow.locator('#setting-auto-update').isChecked(), false);
    await settingsWindow.locator('#setting-auto-update').check();
    await settingsWindow.locator('#setting-mod-update-check').check();
    await closePageWindow(settingsWindow, () => settingsWindow.keyboard.press('Escape'));
    saved = readJson(settingsFile);
    assert.equal(saved.autoUpdate, true);
    assert.equal(saved.modUpdateCheck, true);

    // 저장하지 못하면 창을 닫지 않고 알린다. settings.json 자리에 폴더를 두어 메인 프로세스가 파일을 쓰지 못하게 한다.
    /** 메인 프로세스가 지금 들고 있는 설정 */
    const mainSettings = async () => (await page.evaluate(() => window.cafeteria.getState())).data.settings;
    settingsWindow = await openPage('settings');
    await setSlider('#setting-memory', '6');
    const settingsBackup = fs.readFileSync(settingsFile);
    fs.rmSync(settingsFile);
    fs.mkdirSync(settingsFile);
    await settingsWindow.locator('.page:not([hidden]) .page-close').click();
    await waitForText('.toast.error', '설정을 저장하지 못했습니다');
    assert.equal(
      await text('.toast.error .toast-text'),
      '설정을 저장하지 못했습니다.\n다른 프로그램이 설정 파일을 쓰고 있거나 디스크에 쓸 수 없습니다. 잠시 뒤에 다시 시도해 주세요.',
      'PC 의 경로 없이 한국어로 알린다',
    );
    assert.equal(settingsWindow.isClosed(), false, '저장하지 못하면 창이 그대로 있다');
    assert.equal((await mainSettings()).memoryGb, 8, '파일에 쓰지 못하면 메인 프로세스도 저장 전 값을 그대로 들고 있다');
    assert.equal(await settingsWindow.locator('#settings-dirty').isVisible(), true, '저장하지 못한 변경 사항이 있다고 보여 준다');
    await shot('settings-save-failed');
    // 되돌리면 저장할 것이 없으므로, 파일에 여전히 쓸 수 없어도 창이 닫힌다. 화면과 메인 프로세스의 값이 같다.
    await settingsWindow.locator('#settings-revert').click();
    await waitForText('#setting-memory-value', '8 GB');
    assert.equal(await settingsWindow.locator('#settings-dirty').isHidden(), true);
    await closePageWindow(settingsWindow, () => settingsWindow.locator('.page:not([hidden]) .page-close').click());
    assert.equal((await mainSettings()).memoryGb, 8);
    await toastGone();
    await toastGone();
    // 다시 바꾸고 저장하지 못한 뒤, 파일을 되살리고 저장하면 초안의 값이 메인 프로세스와 파일에 들어간다.
    settingsWindow = await openPage('settings');
    await setSlider('#setting-memory', '6');
    await settingsWindow.locator('.page:not([hidden]) .page-close').click();
    // 파일을 되살리기 전에 이 저장이 끝났는지(실패했는지) 확인한다. 저장은 누르는 순간 시작된다.
    await settingsWindow.waitForFunction(() => state.settingsPage.saving === null);
    await waitForText('.toast.error', '설정을 저장하지 못했습니다');
    assert.equal(settingsWindow.isClosed(), false);
    assert.equal((await mainSettings()).memoryGb, 8);
    // 머리 줄의 X 를 거치지 않고 창을 닫아도(Alt+F4, 작업 표시줄, 런처 창을 닫음) 저장하지 않은 설정을 그냥 버리지 않는다: 닫기를 멈추고
    // X 처럼 먼저 저장해 본다. 저장하지 못하면 저장하지 않고 닫을지 묻고, "취소"하면 설정 창이 그대로 있다.
    dismissNextDialog = true;
    const discardAsked = settingsWindow.waitForEvent('dialog', (dialog) => dialog.type() === 'confirm');
    await closeFromOutside('settings');
    assert.match((await discardAsked).message(), /저장하지 않고 설정 창을 닫을까요/);
    await settingsWindow.waitForFunction(() => state.closing === null);
    assert.equal(await windowCount(), 2, '"취소"하면 설정 창이 닫히지 않는다');
    assert.equal(settingsWindow.isClosed(), false);
    assert.equal((await mainSettings()).memoryGb, 8);
    fs.rmSync(settingsFile, { recursive: true });
    fs.writeFileSync(settingsFile, settingsBackup);
    await closePageWindow(settingsWindow, () => settingsWindow.locator('#settings-save').click());
    assert.equal((await mainSettings()).memoryGb, 6, '다시 저장하면 메인 프로세스가 새 값을 들고 있다');
    assert.equal(readJson(settingsFile).memoryGb, 6, '다시 저장하면 파일에도 새 값이 들어간다');
    await toastGone();

    // ── 설정: Cafeteria 설정 공유 ──
    settingsWindow = await openPage('settings');
    await settingsWindow.locator('.settings-toc [data-section="settings-share"]').click();
    await sectionInView('settings-share');
    await shot('settings-share-section');
    // 게임을 한 번도 켜지 않아 내보낼 설정이 없으면, 저장할 곳을 묻기 전에 알려 준다
    const sharedSettingsFile = path.join(shareDir, 'e2e.cafeteria-settings');
    assert.equal(fs.existsSync(clientSettingsFile), false);
    assert.equal(fs.existsSync(backupsDir), false);
    await answerDialogs({ save: sharedSettingsFile, open: sharedSettingsFile, message: 0 });
    await settingsWindow.locator('#client-settings-export').click();
    await waitForText('.toast.error', '저장된 Cafeteria 설정이 없습니다. 게임을 한 번 실행한 뒤 다시 시도해 주세요.');
    assert.deepEqual(await takeDialogCalls(), [], '내보낼 설정이 없으면 저장 대화상자를 띄우지 않는다');
    assert.equal(fs.existsSync(sharedSettingsFile), false);
    await toastGone();

    // 내보내기: 게임이 저장해 둔 설정이 그대로 파일에 담긴다
    fs.writeFileSync(clientSettingsFile, JSON.stringify(clientSettings));
    await settingsWindow.locator('#client-settings-export').click();
    await waitForText('.toast.success', 'Cafeteria 설정을 내보냈습니다. (모듈 3개)');
    assert.deepEqual(await takeDialogCalls(), [{ kind: 'save', title: 'Cafeteria 설정 내보내기', defaultPath: 'Cafeteria-설정.cafeteria-settings' }]);
    assert.equal(readJson(sharedSettingsFile).type, 'cafeteria-settings');
    assert.deepEqual(readJson(sharedSettingsFile).settings, clientSettings);
    await shot('settings-share');
    await toastGone();

    // 가져오기: 그 사이에 바뀐 설정이 내보냈던 내용으로 돌아오고, 바뀌어 있던 내용은 백업으로 남는다
    fs.writeFileSync(clientSettingsFile, JSON.stringify(otherClientSettings));
    await settingsWindow.locator('#client-settings-import').click();
    await waitForText('.toast.success', 'Cafeteria 설정을 가져왔습니다. 다음에 게임을 켜면 적용됩니다.');
    assert.deepEqual(await takeDialogCalls(), [
      { kind: 'open', title: '가져올 Cafeteria 설정 파일 선택', filters: ['Cafeteria 설정', '모든 파일 (*.*)'] },
      { kind: 'message', message: 'Cafeteria 설정을 가져올까요?' },
    ]);
    assert.deepEqual(readJson(clientSettingsFile), clientSettings);
    assert.deepEqual(latestBackedUpSettings(), otherClientSettings, '바뀌어 있던 설정은 백업으로 남는다');
    await toastGone();

    // ── 설정: 매크로에 문구를 적어 둔 설정이면 Cafeteria 설정 내보내기 옆에 매크로 안내가 나온다 ──
    // 설정 창은 창으로 돌아올 때 다시 확인한다 (그사이 게임에서 매크로를 적었을 수 있다). 게임이 설정을 저장하고 돌아온 것처럼 한다.
    const macroNotice = settingsWindow.locator('#client-settings-macros');
    const backToSettings = (settings) => {
      fs.writeFileSync(clientSettingsFile, JSON.stringify(settings));
      return settingsWindow.evaluate(() => window.dispatchEvent(new Event('focus')));
    };
    await backToSettings(clientSettings);
    await settingsWindow.waitForTimeout(300);
    assert.equal(await macroNotice.isHidden(), true, '매크로 문구가 없으면 안내가 없다');
    await backToSettings(macroClientSettings);
    await macroNotice.waitFor();
    assert.equal(await macroNotice.innerText(), macroNoticeText);
    await shot('settings-share-macros');
    // 보안 안내라 가장 작은 설정 창에서도 잘리거나 버튼 밑으로 들어가지 않는다 (줄을 바꿔 다 보인다).
    const shareSize = await settingsWindow.evaluate(() => [window.innerWidth, window.innerHeight]);
    await resizeWindow(720, 500, settingsWindow);
    await settingsWindow.locator('.settings-toc [data-section="settings-share"]').click();
    await sectionInView('settings-share');
    const macroLayout = await macroNotice.evaluate((node) => {
      const range = document.createRange();
      range.selectNodeContents(node);
      const lines = [...range.getClientRects()];
      const scroller = document.querySelector('#settings-scroll');
      return {
        clipped: node.scrollWidth > node.clientWidth || node.scrollHeight > node.clientHeight,
        right: Math.max(...lines.map((line) => line.right)),
        controlsLeft: node.closest('.setting').querySelector('.setting-control').getBoundingClientRect().left,
        sideways: scroller.scrollWidth - scroller.clientWidth,
      };
    });
    assert.ok(!macroLayout.clipped && macroLayout.right <= macroLayout.controlsLeft && macroLayout.sideways <= 0, `720x500 에서도 매크로 안내가 다 보인다 (${JSON.stringify(macroLayout)})`);
    // 설정 창의 글은 낱말 가운데에서 줄이 바뀌지 않는다 (띄어쓰기에서만 바꾼다).
    for (const selector of ['#settings-share', '#settings-curseforge']) {
      assert.deepEqual(await brokenWords(selector), [], `720x500 에서 ${selector} 의 낱말이 중간에서 잘린다`);
    }
    await shot('settings-share-macros-minimum-window');
    await resizeWindow(...shareSize, settingsWindow);
    await backToSettings(clientSettings);
    await macroNotice.waitFor({ state: 'hidden' });

    // 이 창에서 매크로 문구가 든 설정 파일을 가져오면 창으로 돌아오지 않아도(focus 없이) 가져오기가 끝나는 대로 안내가 나오고,
    // 문구가 없는 설정을 다시 가져오면 사라진다. (가져오는 도중에 물음 창이 닫히며 오는 focus 는 파일을 쓰기 전의 내용을 읽을 수 있다)
    const macroSettingsFile = path.join(shareDir, 'e2e-macro.cafeteria-settings');
    fs.writeFileSync(macroSettingsFile, JSON.stringify({ ...readJson(sharedSettingsFile), settings: macroClientSettings }));
    const importSettingsFile = async (file, expected) => {
      await answerDialogs({ open: file, message: 0 });
      await settingsWindow.locator('#client-settings-import').click();
      await waitForText('.toast.success', 'Cafeteria 설정을 가져왔습니다. 다음에 게임을 켜면 적용됩니다.');
      assert.deepEqual(await takeDialogCalls(), [
        { kind: 'open', title: '가져올 Cafeteria 설정 파일 선택', filters: ['Cafeteria 설정', '모든 파일 (*.*)'] },
        { kind: 'message', message: 'Cafeteria 설정을 가져올까요?' },
      ]);
      assert.deepEqual(readJson(clientSettingsFile), expected);
    };
    await importSettingsFile(macroSettingsFile, macroClientSettings);
    await macroNotice.waitFor({ timeout: 10_000 });
    assert.equal(await macroNotice.innerText(), macroNoticeText);
    await shot('settings-share-macros-imported');
    await toastGone();
    await importSettingsFile(sharedSettingsFile, clientSettings);
    await macroNotice.waitFor({ state: 'hidden', timeout: 10_000 });
    await toastGone();

    // ── 설정: 게임이 켜져 있을 때는 설정을 가져오지 않는다 ──
    // 게임이 켜져 있는 동안 Cafeteria 모드가 갱신하는 표지 파일을 방금 시각으로 만들어 둔다.
    const runningMarker = path.join(profileDir, 'config', 'cafeteria.running');
    fs.writeFileSync(clientSettingsFile, JSON.stringify(otherClientSettings));
    fs.writeFileSync(runningMarker, '');
    await settingsWindow.locator('#client-settings-import').click();
    await waitForText('.toast.error', '게임이 실행 중입니다. 게임을 끈 뒤 다시 시도해 주세요.');
    assert.deepEqual(await takeDialogCalls(), [], '게임이 켜져 있으면 파일을 고르게 하기 전에 거절한다');
    assert.deepEqual(readJson(clientSettingsFile), otherClientSettings, '설정 파일은 그대로여야 한다');
    await shot('settings-share-game-running');
    // 설정 되돌리기도 게임이 켜져 있으면 같은 문구로 거절하고, 파일도 백업도 바꾸지 않는다 (카드는 런처 창에 있고 알림도 그 창에 뜬다)
    // (이 앞에서 메인에 정해 둔 message 답은 window.confirm 도 먼저 답해 버리므로, 이 물음은 Playwright 가 답하게 되돌린다)
    await answerDialogs({ message: null });
    const backupsBefore = fs.readdirSync(backupsDir).sort();
    await nav('profiles');
    await cardMenu(firstProfile.id, 'restore');
    await page.locator('#settings-restore-dialog').waitFor();
    await page.locator('#settings-restore-run').click();
    await page.locator('.toast.error', { hasText: '게임이 실행 중입니다. 게임을 끈 뒤 다시 시도해 주세요.' }).first().waitFor({ timeout: 60_000 });
    await page.locator('#settings-restore-dialog').waitFor({ state: 'hidden' });
    assert.deepEqual(readJson(clientSettingsFile), otherClientSettings, '되돌리기를 거절했으니 설정 파일은 그대로여야 한다');
    assert.deepEqual(fs.readdirSync(backupsDir).sort(), backupsBefore, '거절했으면 백업도 늘지 않는다');
    await page.locator('.toast.error .toast-close').click();
    fs.rmSync(runningMarker);
    // 뒤의 검사가 누르는 window.confirm 은 다시 Playwright 가 답하게 한다.
    await answerDialogs({ message: null });
    await toastGone();

    // 머리 줄의 X 를 거치지 않고 닫아도(Alt+F4, 작업 표시줄) 먼저 저장하고 닫힌다.
    await settingsWindow.locator('#setting-mod-update-check').uncheck();
    await settingsWindow.waitForTimeout(300);
    assert.equal(readJson(settingsFile).modUpdateCheck, true, '닫기 전에는 저장하지 않는다');
    await closePageWindow(settingsWindow, () => closeFromOutside('settings'));
    assert.equal(readJson(settingsFile).modUpdateCheck, false);
    await nav('browse');
    await page.locator('#view-browse.active').waitFor();

    // 키가 생기면 CurseForge 에 실제로 요청한다. (가짜 키라서 서버가 거부하거나, 접속이 막힌 환경이면 연결 오류가 나온다.)
    await page.locator('.segment[data-source="curseforge"]').click();
    await page.locator('#browse-results .empty', { hasText: /API 키가 올바르지 않거나|서버에 연결하지 못했습니다|서버가 요청을 거부/ }).waitFor({ timeout: 60_000 });
    console.log(`  CurseForge(가짜 키) 응답: ${(await text('#browse-results .empty')).replace(/\s+/g, ' ')}`);
    await shot('browse-curseforge-dummy-key');
    // 키가 틀렸으면 설정으로 가는 버튼이 있다 (다시 시도해도 되지 않는다).
    await fakeServers('forbidden');
    await page.locator('#browse-form button[type="submit"]').click();
    await waitForText('#browse-results .empty', 'API 키가 올바르지 않거나');
    assert.deepEqual(await page.locator('#browse-results .button').allInnerTexts(), ['설정으로 이동']);
    await fakeServers(null);
    settingsWindow = await openPage('settings', () => page.locator('#browse-go-settings').click());
    await sectionInView('settings-curseforge');
    await closePageWindow(settingsWindow, () => settingsWindow.locator('.page:not([hidden]) .page-close').click());

    // ── 바꾼 설정이 다음 플레이 때 프로필에 반영된다 ──
    fs.rmSync(launchedMarker);
    await nav('home');
    await page.locator('#play-button').click();
    await waitForText('#play-message', '공식 Minecraft 런처를 열었습니다.');
    const updated = cafeteriaProfile();
    assert.match(updated.javaArgs, /^-Xmx6G .* -Dcafeteria\.test=1$/);
    assert.deepEqual(updated.resolution, { width: 1920, height: 1080 });
    assert.equal(updated.created, profile.created);

    // ── 프로필 카드의 [플레이]: 그 프로필을 고르고, 홈으로 가서 시작한다 (이미 고른 프로필이면 바로 시작한다) ──
    const cardProfile = await makeProfile('카드로 켜기', '1.21.4', 'vanilla');

    for (const id of [cardProfile.id, firstProfile.id, firstProfile.id]) {
      fs.rmSync(launchedMarker, { force: true });
      await nav('profiles');
      await cardOf(id).locator('.profile-play').click();
      await page.locator('#view-home.active').waitFor();
      await waitForText('#play-message', '공식 Minecraft 런처를 열었습니다.');
      assert.equal(readJson(profilesIndex).selected, id);
      assert.equal(cafeteriaProfile().gameDir, profileFolder(id), '고른 프로필로 켠다');

      for (let i = 0; i < 100 && !fs.existsSync(launchedMarker); i++) {
        await page.waitForTimeout(50);
      }

      assert.ok(fs.existsSync(launchedMarker), '공식 런처(가짜)가 실행돼야 한다');
    }

    const cardProfileDir = profileFolder(cardProfile.id);
    await takeTrashed();
    assert.equal((await page.evaluate((id) => window.cafeteria.removeProfile(id), cardProfile.id)).ok, true);
    assert.deepEqual(await takeTrashed(), [cardProfileDir]);
    fs.rmSync(cardProfileDir, { recursive: true });

    // ── 스킨: 로그인 전. 등록·미리보기·지우기는 되고, 사용·적용은 막혀 있다 ──
    await nav('skins');
    await page.locator('#view-skins.active').waitFor();
    await page.locator('#skins-login-notice').waitFor();
    assert.equal(await page.locator('#skins-login').isVisible(), true, '로그인 버튼이 있다');
    assert.equal(await page.locator('#skins-capes-field').isHidden(), true, '로그인하기 전에는 망토 목록이 없다');
    assert.equal(await page.locator('#skins-apply').isDisabled(), true);
    assert.equal(await page.locator('#skins-library .skin-card').count(), 0);
    await page.locator('#skins-library .skin-add-card').waitFor();
    await shot('skins-empty');

    // 테스트가 만든 64×64 PNG: 팔 바깥쪽 두 줄(오른팔 x 54~55, 왼팔 x 46~47)이 투명하면 슬림으로 짐작한다.
    const slimPng = path.join(root, 'e2e-slim.png');
    fs.writeFileSync(
      slimPng,
      encodePng(64, 64, (x, y) => {
        const armGap = (x >= 54 && x <= 55 && y >= 20 && y <= 31) || (x >= 46 && x <= 47 && y >= 52 && y <= 63);
        return armGap ? [0, 0, 0, 0] : [40 + x * 3, 60 + y * 2, 150, 255];
      }),
    );
    // 64×32 옛 형식 스킨은 짐작하지 않고 클래식으로 둔다.
    const legacyPng = path.join(root, 'e2e-legacy.png');
    fs.writeFileSync(legacyPng, encodePng(64, 32, (x, y) => [200, 100 + y * 3, x * 4, 255]));
    const skinAddDialog = page.locator('#skin-add-dialog');
    const skinCards = page.locator('#skins-library .skin-card');
    const skinCard = (name) => skinCards.filter({ has: page.locator('.skin-card-name', { hasText: name }) });

    await answerDialogs({ open: slimPng });
    await page.locator('#skins-library .skin-add-card').click();
    await skinAddDialog.waitFor();
    assert.deepEqual(await takeDialogCalls(), [{ kind: 'open', title: '스킨 파일 선택 (64x64 또는 64x32 PNG)', filters: ['PNG 이미지 (*.png)'] }]);
    assert.equal(await page.locator('#skin-add-name').inputValue(), 'e2e-slim');
    assert.equal(await page.locator('#skin-add-variant .segment.active').getAttribute('data-variant'), 'slim', '팔 바깥이 투명하면 슬림으로 짐작한다');
    await page.locator('#skin-add-preview .skin-viewer[data-ready="true"]').waitFor();
    await shot('skins-add-dialog');
    await page.locator('#skin-add-confirm').click();
    await skinAddDialog.waitFor({ state: 'hidden' });
    await skinCard('e2e-slim').waitFor();

    await answerDialogs({ open: legacyPng });
    await page.locator('#skins-library .skin-add-card').click();
    await skinAddDialog.waitFor();
    await takeDialogCalls();
    assert.equal(await page.locator('#skin-add-name').inputValue(), 'e2e-legacy');
    assert.equal(await page.locator('#skin-add-variant .segment.active').getAttribute('data-variant'), 'classic');
    await page.locator('#skin-add-name').fill('옛날 스킨');
    await page.locator('#skin-add-confirm').click();
    await skinAddDialog.waitFor({ state: 'hidden' });
    await answerDialogs({ open: null });
    await page.waitForFunction(() => document.querySelectorAll('#skins-library .skin-card').length === 2);
    assert.deepEqual(await page.locator('#skins-library .skin-card-name').allInnerTexts(), ['옛날 스킨', 'e2e-slim'], '최근에 등록한 스킨이 앞에 온다');
    const skinLibraryFile = path.join(userDataDir, 'skins', 'library.json');
    assert.equal(readJson(skinLibraryFile).entries.length, 2);
    assert.equal(await page.locator('#skins-library .skin-use').count(), 2);
    assert.equal(await page.locator('#skins-library .skin-use:not([disabled])').count(), 0, '로그인하기 전에는 사용을 누를 수 없다');
    await page.waitForFunction(() => document.querySelectorAll('#skins-library .skin-card .skin-viewer[data-ready="true"]').length === 2);

    // 카드를 누르면 오른쪽 큰 미리보기에 나온다. 팔 폭은 클래식이면 몸 폭의 1/2(4px), 슬림이면 3/8(3px).
    const skinPreview = page.locator('#skins-preview .skin-viewer');
    const armRatio = () =>
      skinPreview.evaluate((viewer) => {
        const front = (part) => viewer.querySelector(`[data-part="${part}"] > .skin-face[data-layer="inner"][data-face="front"]`);
        return front('right-arm').offsetWidth / front('body').offsetWidth;
      });
    await skinCard('e2e-slim').locator('.skin-card-main').click();
    await waitForText('#skins-preview-name', 'e2e-slim');
    await page.locator('#skins-preview .skin-viewer[data-ready="true"][data-format="64x64"][data-variant="slim"]').waitFor();
    assert.equal(await armRatio(), 3 / 8);
    await skinCard('옛날 스킨').locator('.skin-card-main').click();
    await waitForText('#skins-preview-name', '옛날 스킨');
    await page.locator('#skins-preview .skin-viewer[data-ready="true"][data-format="64x32"][data-variant="classic"]').waitFor();
    assert.equal(await armRatio(), 1 / 2);
    await page.locator('#skins-variant [data-variant="slim"]').click();
    await page.locator('#skins-preview .skin-viewer[data-variant="slim"]').waitFor();
    assert.equal(await armRatio(), 3 / 8, '슬림으로 바꾸면 팔 폭이 3px 이 된다');
    assert.equal(await page.locator('#skins-apply').isDisabled(), true, '로그인하기 전에는 적용할 수 없다');
    await shot('skins-preview');

    // 끌면 돈다: 미리보기 밖으로 나가도 이어지고, 어디서 놓든 멈춘다. 위아래는 90° 에서 멈추고, 두 번 누르면 처음 각도로 돌아온다.
    const modelTransform = () => page.locator('#skins-preview .skin-viewer-model').evaluate((model) => model.style.transform);
    const startTransform = await modelTransform();
    const previewBox = await skinPreview.boundingBox();
    const middleX = previewBox.x + previewBox.width / 2;
    await page.mouse.move(middleX, previewBox.y + previewBox.height / 2);
    await page.mouse.down();
    await page.mouse.move(previewBox.x - 40, previewBox.y + previewBox.height / 2 - 30, { steps: 6 });
    const draggedTransform = await modelTransform();
    assert.notEqual(draggedTransform, startTransform, '끌면 모델이 돈다');
    await page.mouse.up();
    await page.mouse.move(middleX, previewBox.y + 20, { steps: 3 });
    assert.equal(await modelTransform(), draggedTransform, '놓은 뒤에는 돌지 않는다');
    await page.mouse.move(middleX, previewBox.y + 10);
    await page.mouse.down();
    await page.mouse.move(middleX, (await page.evaluate(() => window.innerHeight)) - 5, { steps: 8 });
    assert.match(await modelTransform(), /^rotateX\(-90deg\) /, '위아래는 90° 에서 멈춘다');
    await page.mouse.up();
    await skinPreview.dblclick();
    assert.equal(await modelTransform(), startTransform, '두 번 누르면 처음 각도로 돌아온다');

    // 지우기: 묻고, 취소하면 그대로, 확인하면 카드가 사라진다.
    dismissNextDialog = true;
    await skinCard('e2e-slim').locator('.skin-delete').click();
    await page.waitForTimeout(300);
    assert.equal(await skinCards.count(), 2, '취소하면 지우지 않는다');
    await skinCard('e2e-slim').locator('.skin-delete').click();
    await skinCard('e2e-slim').waitFor({ state: 'detached' });
    assert.deepEqual(await page.locator('#skins-library .skin-card-name').allInnerTexts(), ['옛날 스킨']);
    assert.equal(readJson(skinLibraryFile).entries.length, 1);

    // 공식 Minecraft 런처에 등록한 스킨은 스킨 탭을 열 때마다 가져온다 (공식 런처 폴더의 launcher_custom_skins.json 을 읽기만 한다).
    // 이름과 모델(슬림/클래식)을 그대로 가져오고 공식 런처에 등록한 때로 줄을 세운다. 그림이 이미 있는 스킨은 건너뛴다.
    const officialSkinsFile = path.join(minecraftDir, 'launcher_custom_skins.json');
    const officialSkin = (name, png, slim, created) => ({
      created,
      id: name,
      modelImage: '',
      name,
      skinImage: `data:image/png;base64,${Buffer.from(png).toString('base64')}`,
      slim,
      textureId: '',
      updated: created,
    });
    fs.writeFileSync(
      officialSkinsFile,
      JSON.stringify({
        customSkins: {
          skin_e2e_new: officialSkin('공식 런처 스킨', encodePng(64, 64, (x, y) => [20 + x * 3, 200 - y * 2, 60, 255]), true, '2020-01-01T00:00:00.000Z'),
          skin_e2e_same: officialSkin('같은 그림', fs.readFileSync(legacyPng), false, '2020-01-02T00:00:00.000Z'),
        },
        version: 1,
      }),
    );
    const officialBefore = fs.readFileSync(officialSkinsFile);
    await nav('home');
    await nav('skins');
    await waitForText('.toast.success', '공식 Minecraft 런처에 등록한 스킨 1개를 가져왔습니다.');
    await skinCard('공식 런처 스킨').waitFor();
    assert.deepEqual(await page.locator('#skins-library .skin-card-name').allInnerTexts(), ['옛날 스킨', '공식 런처 스킨']);
    assert.deepEqual(readJson(skinLibraryFile).officialHandled.sort(), ['skin_e2e_new', 'skin_e2e_same']);
    assert.ok(fs.readFileSync(officialSkinsFile).equals(officialBefore), '공식 런처의 파일은 바꾸지 않는다');
    await skinCard('공식 런처 스킨').locator('.skin-card-main').click();
    await page.locator('#skins-preview .skin-viewer[data-ready="true"][data-format="64x64"][data-variant="slim"]').waitFor();
    await shot('skins-imported-official');
    // Cafeteria 에서 지운 스킨은 다시 가져오지 않는다.
    await skinCard('공식 런처 스킨').locator('.skin-delete').click();
    await skinCard('공식 런처 스킨').waitFor({ state: 'detached' });
    await toastGone();
    assert.equal(await page.evaluate(async () => (await window.cafeteria.getSkins()).data.imported), 0);
    await page.evaluate(() => loadSkins());
    assert.deepEqual(await page.locator('#skins-library .skin-card-name').allInnerTexts(), ['옛날 스킨'], '지운 스킨은 다시 가져오지 않는다');
    assert.equal(readJson(skinLibraryFile).entries.length, 1);

    // 가장 작은 창(920×600)에서도 가로로 넘치지 않고, 오른쪽 칸은 적용 버튼까지 창 안에 있다.
    await resizeWindow(920, 600);
    /** 스킨 화면의 배치: 가로 넘침, 오른쪽 칸과 적용 버튼의 위치, 망토 목록의 크기 */
    const skinsLayout = () =>
      page.evaluate(() => {
        const content = document.querySelector('.content');
        const panel = document.querySelector('.skins-panel');
        const apply = document.querySelector('#skins-apply').getBoundingClientRect();
        const capes = document.querySelector('#skins-capes');
        const cape = capes.querySelector('.skin-cape');
        return {
          overflow: content.scrollWidth - content.clientWidth,
          panelRight: panel.getBoundingClientRect().right,
          panelScroll: panel.scrollHeight - panel.clientHeight,
          applyRight: apply.right,
          applyBottom: apply.bottom,
          width: window.innerWidth,
          height: window.innerHeight,
          capes: capes.querySelectorAll('.skin-cape').length,
          capesHeight: capes.clientHeight,
          capesScroll: capes.scrollHeight - capes.clientHeight,
          capeRow: cape ? cape.getBoundingClientRect().height : 0,
        };
      });
    let layout = await skinsLayout();
    assert.ok(layout.overflow <= 0, '스킨 화면이 가로로 넘치면 안 된다');
    assert.ok(layout.panelRight <= layout.width && layout.applyRight <= layout.width, '미리보기 칸이 창 안에 있어야 한다');
    assert.ok(layout.applyBottom <= layout.height, `적용 버튼이 창 아래로 밀려나면 안 된다 (${JSON.stringify(layout)})`);
    // 로그인 안내의 글은 버튼 옆에서 몇 글자 폭으로 눌리지 않는다 (칸이 좁으면 버튼이 글 아래로 내려간다).
    const loginTextWidth = await page.locator('#skins-login-notice span').evaluate((node) => node.getBoundingClientRect().width);
    assert.ok(loginTextWidth >= 200, `로그인 안내의 글이 좁게 눌린다 (${loginTextWidth}px)`);
    await shot('skins-minimum-window');

    // 로그인해서 망토가 많을 때: 큰 미리보기가 먼저 줄어들고 망토 목록은 안에서 스크롤해서, 적용 버튼은 그대로 창 안에 있다.
    // 이 검사에서는 로그인할 수 없으므로 화면의 스킨 상태만 로그인한 모습으로 바꿔 그린다 (app.js 의 state·renderSkins).
    const capePng = `data:image/png;base64,${encodePng(64, 32, (x, y) => (x <= 21 && y <= 16 ? [170, 30, 40, 255] : [0, 0, 0, 0])).toString('base64')}`;
    const currentPng = `data:image/png;base64,${fs.readFileSync(slimPng).toString('base64')}`;
    await page.evaluate(
      ({ skin, cape }) => {
        state.skins.data = {
          loggedIn: true,
          profileError: null,
          current: { variant: 'slim', texture: skin, libraryId: null },
          capes: Array.from({ length: 11 }, (_, index) => ({ id: `e2e-cape-${index}`, alias: `망토 ${index + 1}`, active: index === 0, texture: cape })),
          library: [],
        };
        resetSkinPreview();
        renderSkins();
      },
      { skin: currentPng, cape: capePng },
    );
    layout = await skinsLayout();
    assert.equal(layout.capes, 12, '"없음"과 망토 11개');
    assert.ok(layout.applyBottom <= layout.height, `망토가 많아도 적용 버튼이 창 안에 있어야 한다 (${JSON.stringify(layout)})`);
    assert.ok(layout.panelScroll <= 1, `오른쪽 칸 자체는 스크롤하지 않는다 (${JSON.stringify(layout)})`);
    assert.ok(layout.capesScroll > 0 && layout.capesHeight >= layout.capeRow / 2, `망토 목록은 보이면서 안에서 스크롤한다 (${JSON.stringify(layout)})`);
    await shot('skins-minimum-window-capes');
    assert.deepEqual(await coveredByToasts('#skins-apply, .skin-add-card'), [], '알림이 쌓여 있어도 맨 아래까지 내리면 적용 버튼을 누를 수 있다');

    // 고르던 스킨·모델·망토는 다른 탭에 다녀와도 그대로다. 고르던 것이 없으면 계정의 지금 모습을 따라간다 (그사이 밖에서 바꿨을 수 있다).
    const fakeSkins = (answer) =>
      app.evaluate(({ ipcMain }, data) => {
        const handlers = ipcMain._invokeHandlers;
        globalThis.e2eGetSkins ||= handlers.get('skins:get');
        handlers.set('skins:get', data ? async () => ({ ok: true, data }) : globalThis.e2eGetSkins);
      }, answer);
    const accountWith = (current) => ({
      loggedIn: true,
      profileError: null,
      imported: 0,
      current,
      capes: [1, 2].map((number) => ({ id: `e2e-cape-${number}`, alias: `망토 ${number}`, active: number === 1, texture: capePng })),
      library: ['가', '나'].map((name) => ({ id: `e2e-skin-${name}`, name: `스킨 ${name}`, variant: 'classic', texture: currentPng, current: current.libraryId === `e2e-skin-${name}` })),
    });
    const skinChoice = () =>
      page.evaluate(() => [
        document.querySelector('#skins-preview-name').textContent,
        document.querySelector('#skins-variant .segment.active').dataset.variant,
        document.querySelector('#skins-capes .skin-cape.active .skin-cape-name').textContent,
        !document.querySelector('#skins-apply').disabled,
      ]);
    /** 홈에 다녀와서 스킨 탭이 새 답으로 다시 그려질 때까지 기다린다. */
    const reopenSkins = async () => {
      const before = await page.locator('#skins-library .skin-card').first().elementHandle();
      await nav('home');
      await nav('skins');
      await page.waitForFunction((card) => !card.isConnected, before);
    };
    await fakeSkins(accountWith({ variant: 'slim', texture: currentPng, libraryId: null }));
    await reopenSkins();
    assert.deepEqual(await skinChoice(), ['지금 쓰는 스킨', 'slim', '망토 1', false]);
    await fakeSkins(accountWith({ variant: 'classic', texture: currentPng, libraryId: 'e2e-skin-가' }));
    await reopenSkins();
    assert.deepEqual(await skinChoice(), ['스킨 가', 'classic', '망토 1', false], '고르던 것이 없으면 계정을 따라간다');
    await skinCard('스킨 나').locator('.skin-card-main').click();
    await page.locator('#skins-variant [data-variant="slim"]').click();
    await page.locator('#skins-capes .skin-cape', { hasText: '망토 2' }).click();
    assert.deepEqual(await skinChoice(), ['스킨 나', 'slim', '망토 2', true]);
    await reopenSkins();
    assert.deepEqual(await skinChoice(), ['스킨 나', 'slim', '망토 2', true]);
    assert.deepEqual(await page.locator('#skins-library .skin-card.selected .skin-card-name').allInnerTexts(), ['스킨 나']);
    await fakeSkins(null);

    // 스킨 탭을 실제 상태(로그인 전)로 되돌린다.
    await page.evaluate(() => loadSkins());
    await page.locator('#skins-login-notice').waitFor();
    await resizeWindow(...fullSize);

    // ── 관리: 설치 복구, 프로필 제거, 기본값 ──
    settingsWindow = await openPage('settings');
    // 목차의 마지막 항목(관리)도 그 섹션을 스크롤 칸 맨 위로 올린다.
    await settingsWindow.locator('.settings-toc [data-section="settings-manage"]').click();
    await settingsWindow.waitForFunction(() => {
      const scroller = document.querySelector('#settings-scroll').getBoundingClientRect();
      return Math.abs(document.getElementById('settings-manage').getBoundingClientRect().top - scroller.top) <= 1;
    });
    const versionJson = path.join(minecraftDir, 'versions', 'fabric-loader-0.20.1-1.21.4', 'fabric-loader-0.20.1-1.21.4.json');
    fs.writeFileSync(versionJson, '손상된 파일');
    await settingsWindow.locator('#setting-repair').click();
    await waitForText('.toast.success', '설치를 복구했습니다.');
    assert.equal(readJson(versionJson).id, 'fabric-loader-0.20.1-1.21.4');
    await toastGone();

    await settingsWindow.locator('#setting-remove-profile').click();
    await waitForText('.toast.success', '공식 런처의 Cafeteria 항목을 제거했습니다.');
    assert.equal(cafeteriaProfile(), undefined);
    assert.ok(fs.existsSync(path.join(modsDir, bundledMod)), '게임 폴더는 남아 있어야 한다');
    await toastGone();

    // 가장 작은 설정 창에서도 아래 저장 줄이 창 안에 보인다.
    await resizeWindow(720, 500, settingsWindow);
    const saveBox = await settingsWindow.locator('#settings-save').boundingBox();
    assert.ok(saveBox.x + saveBox.width <= 720 && saveBox.y + saveBox.height <= 500, '가장 작은 설정 창에서도 저장 버튼이 창 안에 있어야 한다');
    await shot('settings-minimum-window');
    await resizeWindow(860, 680, settingsWindow);

    // 기본값: 화면만 기본값으로 바뀌고(CurseForge 키는 그대로), X 로 닫으면 저장된다.
    await settingsWindow.locator('#settings-defaults').click();
    await waitForText('#setting-memory-value', '4 GB');
    assert.equal(await settingsWindow.locator('#setting-jvm-args').inputValue(), '');
    assert.equal(await settingsWindow.locator('#setting-resolution-enabled').isChecked(), false);
    assert.equal(await settingsWindow.locator('#setting-mod-update-check').isChecked(), true);
    await settingsWindow.waitForTimeout(300);
    assert.equal(readJson(settingsFile).memoryGb, 6, '기본값을 눌러도 저장하기 전에는 그대로다');
    await closePageWindow(settingsWindow, () => settingsWindow.locator('.page:not([hidden]) .page-close').click());
    saved = readJson(settingsFile);
    assert.equal(saved.memoryGb, 4);
    assert.equal(saved.jvmArgs, '');
    assert.equal(saved.resolutionEnabled, false);
    assert.equal(saved.modUpdateCheck, true);
    assert.ok(saved.curseforgeKey, 'CurseForge 키는 유지된다');

    await nav('home');
    await waitForText('#install-status', '설치 전');

    assert.deepEqual(consoleErrors.filter((message) => !/Failed to load resource/.test(message)), [], '화면 스크립트 오류가 없어야 한다');

    // ── 창 닫기 버튼 ──
    // 런처 창을 닫으면 열린 페이지 창도 닫힌다. 설정 창에 저장하지 않은 변경 사항이 있으면 먼저 저장하고 닫힌 뒤 런처가 꺼진다.
    settingsWindow = await openPage('settings');
    await setSlider('#setting-memory', '5');
    await settingsWindow.locator('#settings-dirty').waitFor();
    ui = page;
    // 설정 창에 저장하지 않은 변경 사항이 있는 동안은 플레이하지 않는다 (저장하기 전의 설정으로 게임이 켜지므로). 설정 창을 앞으로 가져온다.
    await page.locator('#play-button').click();
    await waitForText('#play-message', '플레이를 준비하지 못했습니다.');
    assert.match(await text('#home-notice'), /설정 창에 저장하지 않은 변경 사항이 있습니다/);
    assert.equal(cafeteriaProfile(), undefined, '플레이하지 않았으니 프로필도 만들지 않는다');
    assert.equal(await windowCount(), 2);
    assert.equal(await settingsWindow.locator('#settings-dirty').isVisible(), true);
    await shot('play-refused-unsaved-settings');
    // 버튼을 누르면 창이 닫히면서 런처가 꺼진다. 그것이 Playwright 가 클릭을 마무리하는 것보다 빠르면 클릭이 "닫혔다"는 오류로 끝난다.
    // 그 오류 하나만 넘기고, 런처가 정말 꺼졌는지는 close 이벤트로 따로 확인한다. 버튼이 없거나 누를 수 없으면 클릭이 다른 오류
    // (시간 초과)로 끝나고, 눌렸는데 런처가 꺼지지 않으면 close 를 기다리다 실패한다. 클릭이 먼저 실패해야 무엇이 문제인지 보이므로
    // 클릭의 제한 시간을 더 짧게 둔다.
    await Promise.all([
      app.waitForEvent('close', { timeout: 15_000 }),
      page
        .locator('#window-close')
        .click({ timeout: 10_000 })
        .catch((error) => {
          if (!/Target page, context or browser has been closed/.test(error.message)) {
            throw error;
          }
        }),
    ]);
    assert.equal(readJson(settingsFile).memoryGb, 5, '런처 창을 닫으면 설정 창의 변경 사항도 저장된다');

    // ── 다시 켰더니 고른 프로필의 폴더(profiles 밖)를 찾을 수 없다: 머리글·안내·설치 상태·카드가 그렇다고 말하고 플레이를 누를 수 없다 ──
    // 이런 프로필은 런처를 켤 때 profiles.json 의 external 항목에서만 생긴다 (켜져 있는 동안 프로필 폴더를 지워서는 생기지 않는다).
    // 그래서 없는 폴더를 가리키는 항목을 넣어 골라 두고 런처를 다시 켠다.
    const goneId = 'p-gone0001';
    // 폴더를 찾을 수 없는 프로필을 카드에서 누를 때를 보려고 하나 더 둔다 (위의 것은 이미 선택돼 있다).
    const otherGoneId = 'p-gone0002';
    const lastIndex = readJson(profilesIndex);
    fs.writeFileSync(
      profilesIndex,
      JSON.stringify({
        ...lastIndex,
        selected: goneId,
        order: [...lastIndex.order, goneId, otherGoneId],
        external: [
          { id: goneId, dir: path.join(root, '뽑힌 드라이브', 'mc') },
          { id: otherGoneId, dir: path.join(root, '뽑힌 드라이브', 'mc2') },
        ],
      }),
    );
    const again = await launch();
    const home = await again.firstWindow();

    try {
      await watchWindow(home);
      ui = home;
      await waitForText('#install-status', '폴더 없음');
      assert.equal(await home.locator('#install-status').evaluate((chip) => chip.classList.contains('error')), true, '"설치 전" 이 아니라 폴더 없음');
      assert.equal(await text('#hero-subtitle'), '폴더를 찾을 수 없음');
      assert.equal(await text('#version-label'), '폴더를 찾을 수 없음');
      assert.equal(await text('#profile-picker-name'), 'mc');
      const goneText = '프로필 폴더를 찾을 수 없습니다. 드라이브가 연결돼 있는지 확인하거나 다른 프로필을 선택하세요.';
      assert.equal(await text('#home-profile-note span'), goneText);
      assert.equal(await home.locator('#play-button').isDisabled(), true, '폴더가 없으면 플레이를 누를 수 없다');
      assert.equal(await home.locator('#play-button').getAttribute('title'), goneText);
      const goneRefused = await home.evaluate(() => window.cafeteria.play());
      assert.deepEqual(
        [goneRefused.ok, goneRefused.error.code, goneRefused.error.message],
        [false, 'PROFILE_UNAVAILABLE', '이 프로필의 폴더를 읽을 수 없습니다. 폴더가 연결돼 있는지 확인해 주세요.'],
        '화면과 따로 메인도 거절한다',
      );
      await shot('home-profile-folder-missing');

      // 설정 창의 폴더: 런처 폴더는 열 수 있고, 선택한 프로필의 폴더와 로그 폴더만 막히며 그 까닭을 단다.
      // (이 런처에서는 폴더를 여는 함수를 바꿔치기하지 않았으므로 누르지 않는다.)
      const [goneSettings] = await Promise.all([again.waitForEvent('window', { timeout: 15_000 }), home.locator('#footer-pill [data-page="settings"]').click()]);
      await watchWindow(goneSettings);
      await settingsDraftReady(goneSettings);
      assert.deepEqual(
        await goneSettings.locator('#settings-folders .setting-control .button').evaluateAll((buttons) => buttons.map((button) => [button.id, button.disabled, button.title])),
        [
          ['setting-open-launcher-folder', false, ''],
          ['setting-open-profile-folder', true, goneText],
          ['setting-open-logs', true, goneText],
        ],
      );
      assert.equal(await goneSettings.locator('#setting-profile-folder-text').innerText(), '‘mc’의 모드, 월드, 스크린샷');
      ui = goneSettings;
      await goneSettings.locator('.settings-toc [data-section="settings-folders"]').click();
      await sectionInView('settings-folders');
      await shot('settings-folders-profile-missing');

      // 설정 가져오기: 폴더를 읽을 수 없는 프로필이면 그렇게 말하고, 바로 위 선택 칸에서 다른 프로필을 선택하면 그 프로필로 다시 찾는다.
      await goneSettings.locator('.settings-toc [data-section="settings-import"]').click();
      await waitForText('#import-sources', '이 프로필의 폴더를 읽을 수 없습니다.');
      await shot('settings-import-profile-missing');
      await goneSettings.locator('#settings-profile-picker .profile-picker').click();
      await goneSettings.locator(`#settings-profile-menu [data-profile-id="${firstProfile.id}"]`).click();
      await waitForText('#import-sources .source-title', '기본 마인크래프트 폴더');
      assert.equal((await text('#import-sources')).includes('읽을 수 없습니다'), false, '앞 프로필의 오류가 남지 않는다');
      // 아래는 다시 폴더가 없는 프로필이 선택된 채로 본다.
      assert.equal((await home.evaluate((id) => window.cafeteria.selectProfile(id), goneId)).ok, true);
      await home.waitForFunction(() => document.querySelector('#profile-picker-name').textContent === 'mc');
      await Promise.all([
        goneSettings.waitForEvent('close', { timeout: 15_000 }),
        goneSettings
          .locator('.page:not([hidden]) .page-close')
          .click()
          .catch((error) => {
            if (!/Target page, context or browser has been closed/.test(error.message)) {
              throw error;
            }
          }),
      ]);
      ui = home;

      // [프로필 보기] 는 프로필 탭으로 간다. 카드의 [플레이] 는 막혀 있고, [⋯] 메뉴에서는 목록에서 제거만 된다.
      await home.locator('#home-show-profiles').click();
      const goneCard = home.locator(`#profiles-list .profile-card[data-profile-id="${goneId}"]`);
      await goneCard.waitFor();
      assert.equal(await goneCard.locator('.profile-card-kind').innerText(), '폴더를 찾을 수 없음');
      assert.equal(await goneCard.locator('.chip', { hasText: '선택됨' }).count(), 1);
      assert.deepEqual(
        await goneCard.locator('.profile-card-actions button').evaluateAll((buttons) => buttons.map((button) => [button.textContent, button.disabled])),
        [['플레이', true], ['⋯', false]],
      );
      await openCardMenu(goneId, home);
      assert.deepEqual(
        await home.locator('#popup-menu [role="menuitem"]').evaluateAll((items) => items.map((item) => [item.textContent, item.disabled])),
        [['편집', true], ['폴더 열기', true], ['설정 가져오기', true], ['이전 설정으로 되돌리기', true], ['목록에서 제거', false]],
      );
      // 막힌 항목은 방향키로도 건너뛴다: 포커스는 하나 남은 항목에 머문다.
      const goneKeys = [await focusedAction(home)];

      for (const key of ['ArrowDown', 'ArrowUp']) {
        await home.keyboard.press(key);
        goneKeys.push(await focusedAction(home));
      }

      assert.deepEqual(goneKeys, ['remove', 'remove', 'remove']);
      await shot('profiles-folder-missing');
      await home.keyboard.press('Escape');
      await home.locator('#popup-menu').waitFor({ state: 'hidden' });
      // 폴더를 찾을 수 없는 프로필은 카드를 눌러도 선택되지 않는다. 그 프로필도 목록에서 제거는 된다.
      const otherGoneCard = home.locator(`#profiles-list .profile-card[data-profile-id="${otherGoneId}"]`);
      await clickCard(otherGoneId, home);
      await home.waitForTimeout(300);
      assert.equal(readJson(profilesIndex).selected, goneId, '폴더를 찾을 수 없는 프로필은 선택되지 않는다');
      assert.equal(await otherGoneCard.locator('.chip', { hasText: '선택됨' }).count(), 0);
      const otherGoneAsked = home.waitForEvent('dialog');
      await cardMenu(otherGoneId, 'remove', home);
      assert.match((await otherGoneAsked).message(), /^‘mc2’ 프로필을 목록에서 제거할까요\?/);
      await otherGoneCard.waitFor({ state: 'detached' });
      const goneAsked = home.waitForEvent('dialog');
      await cardMenu(goneId, 'remove', home);
      assert.match((await goneAsked).message(), /목록에서 제거할까요\?\n폴더는 그대로 남습니다/);
      await goneCard.waitFor({ state: 'detached' });
      assert.equal(await home.locator('#profiles-list .profile-card').count(), lastIndex.order.length, '다른 프로필은 그대로');
      assert.deepEqual([readJson(profilesIndex).selected, readJson(profilesIndex).external], [firstProfile.id, []], '목록에서만 빼고 첫 프로필을 고른다');
      await waitForText('#version-label', '1.21.4 · Fabric');
      assert.deepEqual(consoleErrors.filter((message) => !/Failed to load resource/.test(message)), [], '다시 켠 런처에도 화면 스크립트 오류가 없어야 한다');
    } catch (error) {
      await home.screenshot({ path: path.join(outputDir, 'failure.png') }).catch(() => {});
      throw error;
    } finally {
      await again.close().catch(() => {});
    }

    // ── Windows 에 설치한 런처 (installed.js 가 그렇게 보이게 한다): 창과 첫 화면이 먼저 뜨고, 업데이트 확인과 로그인 갱신은 그 뒤에 한다 ──
    for (const login of packaged ? [] : ['ok', 'expired', 'old']) {
      const installedDir = path.join(root, `installed-${login}`);
      const accountFile = path.join(installedDir, 'user-data', 'account.json');
      const storedAccount = (name, uuid, token) => ({ name, uuid, refreshToken: { encrypted: Buffer.from(token).toString('base64'), clientId: MSA.clientId } });
      const storedPlayer = storedAccount('E2E_Player', 'e2e', 'player-stored');
      const accountFiles = {
        ok: { selected: 'e2e', accounts: [storedPlayer] },
        // 계정 둘 가운데 선택한 계정의 로그인이 만료됐다.
        expired: { selected: 'e2e', accounts: [storedPlayer, storedAccount('E2E_Alex_2345678', 'e2e-alex', 'alex-stored')] },
        // 2.8.1 까지의 로그인에는 어느 앱의 것인지(clientId)가 없다. 모양은 2.5.3 까지의 것 (계정 하나).
        old: { ...storedPlayer, refreshToken: { encrypted: storedPlayer.refreshToken.encrypted } },
      };
      /** 저장 파일의 선택한 계정과, 계정마다 이름과 refresh 토큰 (만료돼서 지웠으면 null). */
      const storedAccounts = () => {
        const { selected, accounts } = readJson(accountFile);
        return [selected, ...accounts.map(({ name, refreshToken }) => [name, refreshToken && Buffer.from(refreshToken.encrypted, 'base64').toString()])];
      };
      fs.mkdirSync(path.dirname(accountFile), { recursive: true });
      fs.writeFileSync(accountFile, JSON.stringify(accountFiles[login]));
      const installed = await launch({
        preload: path.join(__dirname, 'installed.js'),
        env: {
          CAFETERIA_GAME_DIR: path.join(installedDir, '.cafeteria'),
          CAFETERIA_DATA_DIR: path.join(installedDir, 'data'),
          CAFETERIA_USER_DATA: path.join(installedDir, 'user-data'),
          CAFETERIA_E2E_LOGIN: login,
        },
      });
      const installedPage = await installed.firstWindow();
      /** 그 일이 일어날 때까지(길어도 20초) 기다렸다가, 지금까지 일어난 일의 이름들을 차례대로 받는다. */
      const happened = (name) =>
        installed.evaluate(async (_electron, wanted) => {
          for (let tries = 0; tries < 400 && !globalThis.e2eLog.includes(wanted); tries += 1) {
            await new Promise((resolve) => setTimeout(resolve, 50));
          }

          return [...globalThis.e2eLog];
        }, name);
      /** [계정 전환] 을 눌러 메뉴를 열고 그 차례를 돌려준다: 계정은 이름(선택한 계정은 앞에 ●), 줄은 '―'. */
      const openAccounts = async () => {
        await installedPage.locator('#account-switch').click();
        const menu = installedPage.locator('#popup-menu');
        await menu.waitFor();
        await menu.evaluate((node) => Promise.all(node.getAnimations().map((animation) => animation.finished)).then(() => true));
        return menu.evaluate((node) =>
          [...node.children].map((item) => (item.getAttribute('role') === 'separator' ? '―' : `${item.getAttribute('aria-checked') === 'true' ? '●' : ''}${item.textContent}`)),
        );
      };
      const chooseAccount = (name) => installedPage.locator('#popup-menu [role="menuitemradio"]', { hasText: name }).click();
      /** 계정 줄에서 보이는 버튼들. */
      const accountButtons = () => installedPage.locator('#account-row button:visible').allInnerTexts();

      try {
        await watchWindow(installedPage);
        ui = installedPage;

        if (login === 'ok') {
          // 앞의 것이 먼저 일어났는지. 하나라도 일어나지 않았으면 false.
          const inOrder = (events, ...names) => names.every((name, i) => events.includes(name) && (i === 0 || events.indexOf(names[i - 1]) < events.indexOf(name)));
          const started = await happened('check');
          assert.ok(inOrder(started, 'window', 'electron-updater', 'check') && inOrder(started, 'state', 'electron-updater'), `창과 첫 화면이 나온 뒤에 electron-updater 를 읽는다 (${started})`);
          assert.equal(started.filter((name) => name === 'check').length, 1, '켤 때의 업데이트 확인은 한 번');
          // 플레이를 누르기 전에 로그인을 갱신해 둔다.
          const refreshed = await happened('refresh:player');
          assert.ok(inOrder(refreshed, 'window', 'refresh:player'), `창이 뜬 뒤에 로그인을 갱신한다 (${refreshed})`);
          // 이어진 플레이는 다시 갱신하지 않고, 받을 수 없는(끊김) 모드에서 멈춘다.
          const played = await installedPage.evaluate(() => window.cafeteria.play());
          assert.deepEqual([played.ok, played.error.code], [false, 'NETWORK']);
          assert.equal((await happened('refresh:player')).filter((name) => name === 'refresh:player').length, 1, '플레이가 로그인을 다시 갱신하지 않는다');
          assert.equal(await text('#account-name'), 'E2E_Player');
          assert.deepEqual(await accountButtons(), ['계정 전환', '로그아웃']);
          assert.equal(await installedPage.locator('#account-note').isHidden(), true);

          // 계정을 추가하면 그 계정을 쓰고, 앞 계정도 남는다.
          assert.deepEqual(await openAccounts(), ['●E2E_Player', '―', '계정 추가']);
          await installedPage.locator('#popup-menu [data-action="add"]').click();
          await waitForText('#account-name', 'E2E_Alex_2345678');
          await installedPage.locator('.toast', { hasText: 'E2E_Alex_2345678 계정으로 로그인했습니다.' }).waitFor();
          assert.deepEqual(storedAccounts(), ['e2e-alex', ['E2E_Player', 'player-next'], ['E2E_Alex_2345678', 'alex-next']]);
          assert.deepEqual(readJson(accountFile).accounts.map(({ refreshToken }) => refreshToken.clientId), [MSA.clientId, MSA.clientId], '우리 앱의 로그인이라고 적어 둔다');
          // 이름은 가장 길면 16자다. 이름도 버튼의 글도 잘리지 않고, 두 버튼은 한 줄이다.
          const accountRow = await installedPage.evaluate(() => {
            const nodes = ['#account-name', '#account-switch', '#account-logout'].map((selector) => document.querySelector(selector));
            const { right } = document.querySelector('#account-login').parentElement.getBoundingClientRect();
            return {
              cut: nodes.filter((node) => node.scrollWidth > node.clientWidth).map((node) => node.id),
              outside: nodes.filter((node) => node.getBoundingClientRect().right > right - 10).map((node) => node.id),
              lines: new Set(nodes.slice(1).map((node) => node.getBoundingClientRect().top)).size,
            };
          });
          assert.deepEqual(accountRow, { cut: [], outside: [], lines: 1 });

          // 전환: 선택한 계정이 표시되고, 메뉴는 창 안에 있다.
          assert.deepEqual(await openAccounts(), ['E2E_Player', '●E2E_Alex_2345678', '―', '계정 추가']);
          assert.equal(
            await installedPage.locator('#popup-menu').evaluate((menu) => {
              const box = menu.getBoundingClientRect();
              return box.left >= 0 && box.top >= 0 && box.right <= window.innerWidth && box.bottom <= window.innerHeight;
            }),
            true,
          );
          assert.equal(await installedPage.evaluate(() => document.activeElement.textContent), 'E2E_Alex_2345678', '선택한 계정에서 시작한다');
          await shot('home-account-menu');
          await chooseAccount('E2E_Player');
          await waitForText('#account-name', 'E2E_Player');
          await installedPage.locator('.toast', { hasText: 'E2E_Player 계정으로 전환했습니다.' }).waitFor();
          assert.equal(storedAccounts()[0], 'e2e');

          // 스킨 탭을 연 채 전환하면 탭이 그 계정의 것으로 바뀐다.
          await installedPage.locator('.nav-item[data-view="skins"]').click();
          await waitForText('#skins-capes', 'E2E_Player 망토');

          for (const [name, other] of [['E2E_Alex_2345678', 'E2E_Player'], ['E2E_Player', 'E2E_Alex_2345678']]) {
            await openAccounts();
            await chooseAccount(name);
            await waitForText('#skins-capes', `${name} 망토`);
            assert.equal((await text('#skins-capes')).includes(other), false, '앞 계정의 망토가 남지 않는다');
          }

          await installedPage.locator('.nav-item[data-view="home"]').click();

          // 바로 실행을 지원하는 런처에서는 "공식 Minecraft 런처 위치" 줄이 실행 방식이 공식 런처로 실행일 때만 보인다.
          // 저장하기 전에도 초안에서 바꾸는 즉시 따라 바뀌고, 바로 실행으로 되돌리면 다시 숨는다.
          const [installedSettings] = await Promise.all([
            installed.waitForEvent('window', { timeout: 15_000 }),
            installedPage.locator('#footer-pill [data-page="settings"]').click(),
          ]);
          await watchWindow(installedSettings);
          await settingsDraftReady(installedSettings);
          const launcherRow = installedSettings.locator('#setting-launcher-row');
          assert.equal(await installedSettings.locator('#setting-launch-mode .segment.active').getAttribute('data-launch-mode'), 'direct');
          assert.equal(await launcherRow.isHidden(), true, '바로 실행이면 공식 런처 위치 줄이 없다');
          assert.equal(
            await installedSettings.locator('#settings-launcher .setting:not([hidden])').last().evaluate((row) => getComputedStyle(row).borderBottomWidth),
            '0px',
            '숨은 줄 앞의 줄은 섹션의 마지막 줄처럼 아래 구분선이 없다',
          );
          await installedSettings.locator('#setting-launch-mode [data-launch-mode="official"]').click();
          assert.equal(await launcherRow.isVisible(), true, '공식 런처로 실행을 선택하면 저장하기 전에도 보인다');
          ui = installedSettings;
          await installedSettings.locator('.settings-toc [data-section="settings-launcher"]').click();
          await sectionInView('settings-launcher');
          await shot('settings-launcher-row-official');
          await installedSettings.locator('#setting-launch-mode [data-launch-mode="direct"]').click();
          assert.equal(await launcherRow.isHidden(), true, '바로 실행으로 되돌리면 다시 숨는다');
          await Promise.all([
            installedSettings.waitForEvent('close', { timeout: 15_000 }),
            installedSettings
              .locator('.page:not([hidden]) .page-close')
              .click()
              .catch((error) => {
                if (!/Target page, context or browser has been closed/.test(error.message)) {
                  throw error;
                }
              }),
          ]);
          ui = installedPage;
        } else if (login === 'old') {
          // 2.8.1 까지의 로그인은 쓸 수 없다. 서버에 묻지 않고 이름을 남긴 채 다시 로그인하라고 나오고, 파일의 토큰은 지운다. 오류 알림은 뜨지 않는다.
          assert.deepEqual((await happened('check')).filter((name) => name.startsWith('refresh:')), []);
          await waitForText('#account-note', '다시 로그인해 주세요');
          assert.equal(await text('#account-name'), 'E2E_Player');
          assert.deepEqual(await accountButtons(), ['Microsoft 로그인', '계정 전환', '로그아웃']);
          assert.equal(await text('#install-status'), '로그인 필요');
          assert.deepEqual(storedAccounts(), ['e2e', ['E2E_Player', null]]);
          assert.equal(await installedPage.locator('.toast.error').count(), 0);
          await shot('home-login-old');

          // 같은 계정으로 다시 로그인하면 그 자리에서 풀린다.
          await installedPage.locator('#account-login').click();
          await installedPage.locator('.toast', { hasText: 'E2E_Player 계정으로 로그인했습니다.' }).waitFor();
          assert.equal(await installedPage.locator('#account-note').isHidden(), true);
          assert.deepEqual(await accountButtons(), ['계정 전환', '로그아웃']);
          assert.deepEqual(storedAccounts(), ['e2e', ['E2E_Player', 'player-next']]);
          assert.deepEqual(await openAccounts(), ['●E2E_Player', '―', '계정 추가']);
        } else {
          // 만료된 계정은 이름이 남아서 어느 계정에 다시 로그인해야 하는지 보인다. 다른 계정으로 저절로 바뀌지 않는다.
          await waitForText('#account-note', '다시 로그인해 주세요');
          assert.equal(await text('#account-name'), 'E2E_Player');
          assert.deepEqual(await accountButtons(), ['Microsoft 로그인', '계정 전환', '로그아웃']);
          assert.equal(await text('#install-status'), '로그인 필요');
          assert.deepEqual(storedAccounts(), ['e2e', ['E2E_Player', null], ['E2E_Alex_2345678', 'alex-stored']]);
          assert.deepEqual(await openAccounts(), ['●E2E_Player (다시 로그인 필요)', 'E2E_Alex_2345678', '―', '계정 추가']);
          await shot('home-login-expired');

          // 전환하면 그 계정의 로그인을 미리 갱신하고, 플레이는 그 계정으로 켠다 (다시 갱신하지 않고, 받을 수 없는 모드에서 멈춘다).
          await chooseAccount('E2E_Alex_2345678');
          await waitForText('#account-name', 'E2E_Alex_2345678');
          assert.deepEqual(await accountButtons(), ['계정 전환', '로그아웃']);
          await happened('refresh:alex');
          const played = await installedPage.evaluate(() => window.cafeteria.play());
          assert.deepEqual([played.ok, played.error.code], [false, 'NETWORK']);
          assert.deepEqual((await happened('refresh:alex')).filter((name) => name.startsWith('refresh:')), ['refresh:player', 'refresh:alex']);
          assert.deepEqual(storedAccounts(), ['e2e-alex', ['E2E_Player', null], ['E2E_Alex_2345678', 'alex-next']]);

          // 로그아웃하면 남은 계정이 선택되고, 어느 계정인지 알린다. 더블 클릭해도 한 계정만 로그아웃한다 (사람의 더블 클릭처럼 사이를 둔다).
          await installedPage.locator('#account-logout').hover();

          for (const clickCount of [1, 2]) {
            await installedPage.mouse.down({ clickCount });
            await installedPage.mouse.up({ clickCount });
            await installedPage.waitForTimeout(200);
          }

          await waitForText('#account-name', 'E2E_Player');
          await installedPage.locator('.toast', { hasText: 'E2E_Alex_2345678 계정에서 로그아웃했습니다. E2E_Player 계정은 다시 로그인해야 합니다.' }).waitFor();
          // 마지막 계정에서 로그아웃하면 저장 파일도 없다.
          await installedPage.locator('#account-logout').click();
          await waitForText('#account-name', '로그인하지 않음');
          assert.deepEqual(await accountButtons(), ['Microsoft 로그인']);
          assert.equal(fs.existsSync(accountFile), false);

          // 로그인 페이지가 오류로 끝나면 까닭을 알리고, 다시 로그인할 수 있다. 허용하지 않은 것은 사용자가 고른 일이라 알리지 않는다.
          for (const [reason, notices] of [['access_denied', []], ['server_error', ['로그인하지 못했습니다 (Microsoft 단계, server_error). 잠시 후 다시 시도해 주세요.']]]) {
            await installed.evaluate((_electron, wanted) => {
              globalThis.e2eLoginError = wanted;
            }, reason);
            await installedPage.locator('#account-login').click();
            // 로그인하는 동안 버튼은 막히고 문구가 바뀐다.
            await installedPage.locator('#account-login:not([disabled])', { hasText: 'Microsoft 로그인' }).waitFor();
            assert.deepEqual(await installedPage.locator('.toast.error .toast-text', { hasText: '로그인' }).allInnerTexts(), notices);
            assert.equal(await text('#account-name'), '로그인하지 않음');
            assert.equal(fs.existsSync(accountFile), false);
          }

          await shot('login-page-error');
          await toastGone();

          // 스킨 탭에서 처음 로그인하면 탭과 계정 줄이 그 계정의 것으로 바뀐다.
          await installedPage.locator('.nav-item[data-view="skins"]').click();
          await installedPage.locator('#skins-login-notice [data-login]').click();
          await waitForText('#skins-capes', 'E2E_Alex_2345678 망토');
          assert.equal(await installedPage.locator('#skins-login-notice').isHidden(), true);
          assert.equal(await text('#account-name'), 'E2E_Alex_2345678');
          await installedPage.locator('.toast', { hasText: 'E2E_Alex_2345678 계정으로 로그인했습니다.' }).waitFor();
          assert.deepEqual(storedAccounts(), ['e2e-alex', ['E2E_Alex_2345678', 'alex-next']]);
        }

        assert.deepEqual(consoleErrors.filter((message) => !/Failed to load resource/.test(message)), [], '설치한 런처에도 화면 스크립트 오류가 없어야 한다');
      } catch (error) {
        await installedPage.screenshot({ path: path.join(outputDir, 'failure.png') }).catch(() => {});
        throw error;
      } finally {
        await installed.close().catch(() => {});
      }
    }

    // ── 켜 둔 동안의 새 버전 확인 (installed.js): 자동 업데이트를 끈 채로 켰다가 설정에서 켜고 런처 창으로 돌아오면 한 번 확인한다.
    //    그때 찾은 새 버전은 [재시작해서 설치] 를 기다리고, 런처가 스스로 다시 시작하지 않는다 (켤 때 찾은 새 버전과 다르다) ──
    if (!packaged) {
      const laterDir = path.join(root, 'installed-later-update');
      const laterSettingsFile = path.join(laterDir, 'user-data', 'settings.json');
      fs.mkdirSync(path.dirname(laterSettingsFile), { recursive: true });
      fs.writeFileSync(laterSettingsFile, JSON.stringify({ autoUpdate: false }));
      const later = await launch({
        preload: path.join(__dirname, 'installed.js'),
        env: {
          CAFETERIA_GAME_DIR: path.join(laterDir, '.cafeteria'),
          CAFETERIA_DATA_DIR: path.join(laterDir, 'data'),
          CAFETERIA_USER_DATA: path.join(laterDir, 'user-data'),
          CAFETERIA_E2E_UPDATE: '9.9.9',
        },
      });
      const laterPage = await later.firstWindow();
      /** 그 일이 일어날 때까지(길어도 20초) 기다렸다가, 지금까지 일어난 일의 이름들을 차례대로 받는다. */
      const laterLog = (name) =>
        later.evaluate(async (_electron, wanted) => {
          for (let tries = 0; tries < 400 && !globalThis.e2eLog.includes(wanted); tries += 1) {
            await new Promise((resolve) => setTimeout(resolve, 50));
          }

          return [...globalThis.e2eLog];
        }, name);
      const count = (events, name) => events.filter((event) => event === name).length;

      try {
        await watchWindow(laterPage);
        ui = laterPage;
        const attached = await laterLog('electron-updater');
        assert.ok(attached.includes('electron-updater'), `런처 창이 뜬 뒤에 electron-updater 를 붙인다 (${attached})`);
        assert.equal(count(attached, 'check'), 0, '자동 업데이트를 꺼 두었으면 켤 때 확인하지 않는다');

        // 설정 창에서 자동 업데이트를 켜고 닫는다 (닫으면 저장된다).
        const [laterSettings] = await Promise.all([
          later.waitForEvent('window', { timeout: 15_000 }),
          laterPage.locator('#footer-pill [data-page="settings"]').click(),
        ]);
        await watchWindow(laterSettings);
        await settingsDraftReady(laterSettings);
        assert.equal(await laterSettings.locator('#setting-auto-update').isChecked(), false);
        await laterSettings.locator('#setting-auto-update').check();
        await Promise.all([
          laterSettings.waitForEvent('close', { timeout: 15_000 }),
          laterSettings
            .locator('.page:not([hidden]) .page-close')
            .click()
            .catch((error) => {
              if (!/Target page, context or browser has been closed/.test(error.message)) {
                throw error;
              }
            }),
        ]);
        assert.equal(readJson(laterSettingsFile).autoUpdate, true);

        // 런처 창으로 돌아온다. CI 의 가상 화면에는 창 관리자가 없어서, 운영체제가 초점을 옮겼을 때처럼 런처 창에 focus 를 알린다.
        // 설정 창이 닫히면서 런처 창이 초점을 받았으면 그때 확인했고, 어느 쪽이든 확인은 한 번이다 (한 시간이 지나야 다시 한다).
        await later.evaluate(({ BrowserWindow }) =>
          BrowserWindow.getAllWindows()
            .find((win) => !new URL(win.webContents.getURL()).searchParams.has('page'))
            .emit('focus'),
        );
        const checked = await laterLog('check');
        assert.equal(count(checked, 'check'), 1, `자동 업데이트를 켜고 런처 창으로 돌아오면 한 번 확인한다 (${checked})`);

        // 받아 둔 새 버전은 [재시작해서 설치] 를 기다린다. 곧 스스로 설치하려 했다면 버튼이 숨고 3초 뒤에 설치했다 (updater.js 의 delayMs).
        await laterPage.locator('#update-action', { hasText: '재시작해서 설치' }).waitFor({ timeout: 15_000 });
        assert.equal(await text('#update-text'), '새 버전 9.9.9 준비 완료');
        await laterPage.waitForTimeout(4000);
        const settled = await later.evaluate(() => [...globalThis.e2eLog]);
        assert.equal(count(settled, 'quitAndInstall'), 0, `켜 둔 동안 찾은 새 버전으로는 런처가 스스로 다시 시작하지 않는다 (${settled})`);
        assert.equal(count(settled, 'check'), 1, '그 뒤로 다시 확인하지 않는다');
        assert.equal(await laterPage.locator('#update-action').isVisible(), true);
        assert.equal(await text('#update-text'), '새 버전 9.9.9 준비 완료');
        await shot('update-found-while-open');
        assert.deepEqual(consoleErrors.filter((message) => !/Failed to load resource/.test(message)), [], '켜 둔 동안 새 버전을 찾은 런처에도 화면 스크립트 오류가 없어야 한다');
      } catch (error) {
        await laterPage.screenshot({ path: path.join(outputDir, 'failure.png') }).catch(() => {});
        throw error;
      } finally {
        await later.close().catch(() => {});
      }
    }

    console.log(`E2E 통과: 스크린샷 ${step}장 → ${outputDir}`);
  } catch (error) {
    await page.screenshot({ path: path.join(outputDir, 'failure.png') }).catch(() => {});
    await app.close().catch(() => {});
    throw error;
  } finally {
    fs.rmSync(root, { recursive: true, force: true });
  }
}

main().catch((error) => {
  console.error(error);
  process.exit(1);
});
