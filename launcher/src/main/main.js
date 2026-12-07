'use strict';

const { app, BrowserWindow, dialog, ipcMain, nativeImage, net, safeStorage, screen, shell } = require('electron');
const { AsyncLocalStorage } = require('node:async_hooks');
const fs = require('node:fs');
const fsp = require('node:fs/promises');
const path = require('node:path');
const { AccountManager } = require('./account');
const { SETTINGS_EXTENSION, exportFlow, importFlow } = require('./client-settings');
const { DEFAULT_MINECRAFT: MINECRAFT_VERSION, EXTERNAL_HOSTS, LOADER_VERSION, RELEASES_URL, USER_AGENT } = require('./constants');
const { LauncherError } = require('./errors');
const { quickStatus } = require('./game-files');
const { createGameRunningCheck } = require('./game-running');
const http = require('./http');
const importer = require('./importer');
const { createInFlight } = require('./in-flight');
const installer = require('./installer');
const { openLoginWindow } = require('./login-window');
const { installMod } = require('./mod-installer');
const { applyModUpdate, checkModUpdates } = require('./mod-updater');
const { ModManager, baseName } = require('./mods');
const { isOfficialLauncherRunning, launchOfficialLauncher } = require('./official-launcher');
const paths = require('./paths');
const { playDirect, repairDirect } = require('./play-direct');
const { PROFILE_EXTENSION } = require('./profile');
const profileFlow = require('./profile-flow');
const { loadPatchNotes } = require('./patch-notes');
const { createPageWindows, pageName, sectionName } = require('./page-windows');
const screenshots = require('./screenshots');
const { SkinService } = require('./skins');
const { SettingsStore } = require('./settings');
const { createUnsavedSettings } = require('./unsaved-settings');
const { UpdateManager, createAttemptStore } = require('./updater');
const curseforge = require('./sources/curseforge');
const modrinth = require('./sources/modrinth');

const SEARCH_PAGE_SIZE = 20;
const MAX_DROPPED_FILES = 200;
/** 스크린샷 썸네일의 최대 크기. */
const THUMBNAIL_SIZE = { width: 320, height: 180 };
/** 끌 때 커서 옆에 보여 줄 작은 그림의 너비. */
const DRAG_ICON_WIDTH = 96;
/** 크게 보기로 보내는 스크린샷 파일의 최대 크기. 이보다 크면 보여 주지 않는다. */
const MAX_PREVIEW_BYTES = 64 * 1024 * 1024;
/** 화면에 보낼 그림의 형식 (확장자 → MIME). */
const IMAGE_TYPES = { '.png': 'image/png', '.jpg': 'image/jpeg', '.jpeg': 'image/jpeg' };
/** 페이지 창의 처음 크기와 가장 작은 크기. */
const PAGE_WINDOW_SIZES = {
  screenshots: { width: 960, height: 680, minWidth: 640, minHeight: 440 },
  patchnotes: { width: 640, height: 720, minWidth: 480, minHeight: 420 },
  settings: { width: 860, height: 680, minWidth: 720, minHeight: 500 },
};
/** 페이지 창의 제목 (작업 표시줄에 보인다). */
const PAGE_TITLES = { screenshots: '스크린샷', patchnotes: '패치노트', settings: '설정' };

// 테스트나 휴대용 설치에서 런처 데이터 위치를 바꿀 수 있게 한다.
if (process.env.CAFETERIA_USER_DATA) {
  app.setPath('userData', process.env.CAFETERIA_USER_DATA);
}

app.userAgentFallback = USER_AGENT;

const resourcesDir = app.isPackaged ? process.resourcesPath : path.join(__dirname, '..', '..', 'resources');
/** 공식 런처 없이 바로 실행하는 것은 Windows x64 에서만 지원한다. */
const directSupported = process.platform === 'win32' && process.arch === 'x64';

/** @type {BrowserWindow | null} */
let window = null;
/** 스크린샷·패치노트·설정 창 (페이지마다 하나). 열린 창이 바뀌면 런처 창의 알약 칸에 알린다. */
const pageWindows = createPageWindows({
  create: createPageWindow,
  onChange: (pages) => {
    if (window && !window.isDestroyed()) {
      window.webContents.send('page-windows', pages);
    }
  },
});
/** 지금 처리 중인 요청을 보낸 창. 대화상자를 그 창에 띄우고, 창 버튼(최소화·닫기)이 그 창을 다룬다. */
const requestWindow = new AsyncLocalStorage();
/** @type {SettingsStore} */
let settings;
/** @type {AccountManager} */
let account;
let skins;
/** @type {UpdateManager} */
let updates;
let playing = false;
/** 로그인 창이 열려 있는 동안 true. 동시에 두 개를 띄우지 않는다. */
let loggingIn = false;
/**
 * 바로 실행으로 띄운 게임 프로세스. 없으면 null.
 * @type {import('node:child_process').ChildProcess | null}
 */
let game = null;
/**
 * 이번 실행에서 공식 런처를 띄운 적이 있는지. 공식 런처에서 켠 게임은 언제 꺼지는지 런처가 알 수 없어서,
 * 한 번 띄운 뒤로는 런처를 끌 때까지 업데이트를 설치하려고 스스로 다시 시작하지 않는다 (createUpdateManager 의 isBusy).
 * 받아 둔 업데이트는 런처를 끌 때 조용히 설치되거나(autoInstallOnAppQuit) 다음에 켰을 때 설치된다.
 */
let officialLaunched = false;
let identifyingMods = false;
/**
 * 마지막으로 확인한 모드 업데이트. 화면에는 이름과 버전만 넘기고, 실제로 받을 주소는 여기 보관한 것만 쓴다.
 * @type {{updates: import('./mod-updater').ModUpdate[], checked: number, unknown: string[], notes: string[], checkedAt: number | null}}
 */
let modUpdates = { updates: [], checked: 0, unknown: [], notes: [], checkedAt: null };
/** 진행 중인 업데이트 확인. 동시에 두 번 확인하지 않는다. */
let modUpdateCheck = null;
/**
 * 화면이 보낸 요청 가운데 아직 처리 중인 것. 요청이 하나 끝날 때마다 런처가 한가해졌는지,
 * 자동 업데이트 설정이 바뀌었는지 볼 수 있게 받아 둔 런처 업데이트를 다시 판단한다. updates 는 앱이 준비된 뒤에 만들어진다.
 */
const inFlight = createInFlight(() => {
  if (updates) {
    updates.reconsider();
  }
});
/**
 * 화면의 설정 페이지에 저장하지 않은 변경 사항이 있는지 (화면이 settings:dirty 로 알려 준다). 있는 동안은 런처가 업데이트를 설치하려고
 * 스스로 다시 시작하지 않는다 (createUpdateManager 의 isBusy). 값이 바뀌면(저장, 되돌리기, 화면을 다시 읽음) 받아 둔 업데이트를 다시 판단한다.
 */
const unsavedSettings = createUnsavedSettings(() => {
  if (updates) {
    updates.reconsider();
  }
});

function gameDir() {
  return settings.get('gameDir') || paths.defaultGameDir();
}

function modManager() {
  return new ModManager(gameDir());
}

function screenshotsDir() {
  return screenshots.screenshotsDir(gameDir());
}

/**
 * 스크린샷의 썸네일을 data: 주소로 만든다. 그림으로 읽지 못하면 null.
 * Windows·macOS 는 운영체제가 만들어 둔 썸네일을 먼저 쓰고(빠르다), 없거나 다른 OS 면 그림을 읽어 줄인다.
 */
async function screenshotThumbnail(file) {
  let image = null;

  if (process.platform === 'win32' || process.platform === 'darwin') {
    image = await nativeImage.createThumbnailFromPath(file, THUMBNAIL_SIZE).catch(() => null);
  }

  if (!image || image.isEmpty()) {
    const full = nativeImage.createFromPath(file);

    if (full.isEmpty()) {
      return null;
    }

    image = full.resize({ width: THUMBNAIL_SIZE.width, quality: 'good' });
  }

  return `data:image/jpeg;base64,${image.toJPEG(80).toString('base64')}`;
}

/** 처리 중인 요청을 보낸 창. 요청 밖이면 런처 창. */
function senderWindow() {
  return requestWindow.getStore() || window;
}

/** 런처 창과, 그 알림을 쓰는 페이지 창(page-windows.js 의 PAGE_EVENTS)에 알린다. */
function send(channel, payload) {
  for (const target of [window, ...pageWindows.recipients(channel)]) {
    if (target && !target.isDestroyed()) {
      target.webContents.send(channel, payload);
    }
  }
}

function sendProgress(scope, progress) {
  send('progress', { scope, ...progress });
}

/** 지금 쓸 실행 방식. 바로 실행을 지원하지 않는 환경에서는 설정과 상관없이 공식 런처를 쓴다. */
function launchMode() {
  return directSupported && settings.get('launchMode') === 'direct' ? 'direct' : 'official';
}

/** 바로 실행한 게임 프로세스를 지켜보고, 시작과 종료를 화면에 알린다. */
function trackGame(child) {
  game = child;
  send('game', { running: true, exitCode: null });
  child.once('exit', (code) => {
    if (game === child) {
      game = null;
      send('game', { running: false, exitCode: code });
      // 런처를 켜 둔 채 게임을 하다 껐으면 이제 한가하다. 받아 둔 런처 업데이트를 설치해도 되는지 다시 판단한다.
      updates.reconsider();
    }
  });
}

/**
 * 게임이 켜져 있는지. 바로 실행한 게임뿐 아니라 런처가 띄우지 않은 게임(공식 런처로 켠 게임, 런처를 닫았다 다시 연 뒤에도
 * 켜져 있는 게임)도 게임 폴더의 표지 파일로 알아본다. Promise 로 답하므로 직접 부를 때는 await 한다.
 * 게임이 쓰는 파일을 바꾸는 흐름(game-running.js 의 assertGameNotRunning)에 넘긴다.
 */
const isGameRunning = createGameRunningCheck({ gameDir, child: () => game });

/**
 * 모드 프로필 가져오기 흐름. 사용자가 가져오기 창에서 요약을 보고 있는 프로필의 경로와 지문을 기억한다 (화면에는 넘기지 않는다).
 * 요약을 보고 있는 동안에는 런처가 업데이트를 설치하려고 스스로 다시 시작하지 않는다 (createUpdateManager 의 isBusy).
 */
const profileImport = profileFlow.createProfileImport({
  modManager,
  gameDir,
  identifyFiles: modrinth.identifyFiles,
  isGameRunning,
  exclusive,
  onProgress: (progress) => sendProgress('profile', progress),
});

/**
 * 자동 업데이트 관리자를 만든다. 설치 파일로 설치한 Windows 런처에서만 스스로 설치까지 하고,
 * 압축본으로 실행 중이면 새 버전이 있다는 것만 알려 준다.
 * 다 받은 업데이트는 자동 업데이트가 켜져 있고 런처가 하는 일이 없을 때(처리 중인 요청, 플레이 준비, 로그인, 켜져 있는 게임,
 * 가져오기 창에서 요약을 보고 있는 프로필, 설정 페이지의 저장하지 않은 변경 사항이 없고 이번 실행에서 공식 런처를 띄운 적도 없을 때)
 * 스스로 다시 시작해서 설치한다.
 */
function createUpdateManager() {
  const supported = app.isPackaged && process.platform === 'win32';
  const autoUpdater = supported ? require('electron-updater').autoUpdater : null;
  // NSIS 설치 프로그램은 실행 파일 옆에 언인스톨러를 둔다. 그 파일이 없으면 압축을 풀어서 쓰는 중이다.
  const installed = supported && fs.existsSync(path.join(path.dirname(process.execPath), `Uninstall ${app.getName()}.exe`));

  return new UpdateManager({
    autoUpdater,
    canInstall: installed,
    unsupportedReason: supported
      ? '압축본으로 실행 중이라 자동으로 설치할 수 없습니다. 새 설치 파일을 받아 주세요.'
      : '설치 파일로 설치한 Windows 런처에서만 자동 업데이트를 지원합니다.',
    onChange: (state) => send('update', state),
    autoInstall: () => settings.get('autoUpdate'),
    isBusy: () =>
      inFlight.active() > 0 || playing || loggingIn || game !== null || officialLaunched || profileImport.isPending() || unsavedSettings.active(),
    attempts: createAttemptStore(path.join(app.getPath('userData'), 'update-state.json')),
    log: (message, code) => console.error('[update]', message, code),
  });
}

/** 화면에 넘겨도 되는 모드 업데이트 정보 (받을 주소는 뺀다). */
function publicModUpdates() {
  return {
    updates: modUpdates.updates.map(({ fileName, name, source, currentVersion, newVersion }) => ({ fileName, name, source, currentVersion, newVersion })),
    checked: modUpdates.checked,
    unknown: modUpdates.unknown,
    notes: modUpdates.notes,
    checkedAt: modUpdates.checkedAt,
  };
}

function setModUpdates(next) {
  modUpdates = next;
  send('mod-updates', publicModUpdates());
}

/** 설치된 모드의 새 버전이 있는지 확인하고 결과를 화면에 알린다. */
function refreshModUpdates() {
  if (!modUpdateCheck) {
    modUpdateCheck = checkModUpdates({ modManager: modManager(), curseforgeKey: settings.curseforgeKey() })
      .then((result) => {
        setModUpdates({ ...result, checkedAt: Date.now() });
        return publicModUpdates();
      })
      .finally(() => {
        modUpdateCheck = null;
      });
  }

  return modUpdateCheck;
}

/** 모드 파일이 바뀌었을 때(삭제, 켜기/끄기, 교체) 보관해 둔 업데이트 목록을 그에 맞춘다. */
function forgetModUpdate(fileName, renamedTo = null) {
  const updates = modUpdates.updates
    .map((update) => (baseName(update.fileName) === baseName(fileName) ? renamedTo && { ...update, fileName: renamedTo } : update))
    .filter(Boolean);
  setModUpdates({ ...modUpdates, updates });
}

async function updateOneMod(fileName) {
  const update = modUpdates.updates.find((candidate) => candidate.fileName === fileName);

  if (!update) {
    throw new LauncherError('NO_UPDATE', '업데이트 정보를 찾을 수 없습니다. "업데이트 확인"을 다시 눌러 주세요.');
  }

  const result = await applyModUpdate({
    modManager: modManager(),
    update,
    resolveFile: sourceApi(update.source).resolveFile,
    onProgress: (progress) => sendProgress(`update:${fileName}`, progress),
  });
  forgetModUpdate(fileName);
  return { name: update.name, version: update.newVersion, ...result };
}

/** 직접 넣은 모드의 이름·아이콘을 Modrinth 에서 찾아 두고, 새로 알아낸 것이 있으면 화면에 알린다. */
function identifyModsInBackground(manager) {
  if (identifyingMods) {
    return;
  }

  identifyingMods = true;
  manager
    .identifyLocalMods()
    .then((found) => {
      if (found) {
        send('mods-updated');
      }
    })
    .catch((error) => console.error('[mods:identify]', error))
    .finally(() => {
      identifyingMods = false;
    });
}

function createWindow() {
  window = new BrowserWindow({
    width: 1040,
    height: 680,
    minWidth: 920,
    minHeight: 600,
    frame: false,
    show: false,
    backgroundColor: '#17120f',
    title: 'Cafeteria',
    icon: path.join(resourcesDir, 'icon.png'),
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
    },
  });

  window.removeMenu();
  // 런처 화면은 내장 페이지 하나뿐이다. 다른 페이지로 이동하거나 새 창을 여는 것은 모두 막는다.
  window.webContents.setWindowOpenHandler(() => ({ action: 'deny' }));
  window.webContents.on('will-navigate', (event) => event.preventDefault());
  window.once('ready-to-show', () => {
    window.show();

    if (settings.get('autoUpdate')) {
      updates.check(false);
    }

    // 모드의 새 버전은 확인만 해 두고 "내 모드"에 표시한다. 인터넷이 없으면 조용히 넘어간다.
    if (settings.get('modUpdateCheck')) {
      refreshModUpdates().catch((error) => console.error('[mods:checkUpdates]', error.message));
    }
  });
  // 런처 창을 닫으면 페이지 창도 닫는다. 설정 창은 저장하지 않은 변경 사항을 먼저 저장하고 닫힌다. 마지막 창이 닫히면 앱이 끝난다.
  window.on('close', () => pageWindows.closeAll());
  window.on('closed', () => {
    window = null;
  });
  window.loadFile(path.join(__dirname, '..', 'renderer', 'index.html'));
}

/**
 * 페이지 창을 만든다. 런처 창과 같은 화면을 그 페이지만 보이게 띄우고(index.html?page=), 런처 창 가운데에 놓는다.
 * 페이지 창이 보낼 수 있는 요청은 page-windows.js 의 목록으로 정한다 (handle).
 */
function createPageWindow(page, section) {
  const size = PAGE_WINDOW_SIZES[page];
  const pageWindow = new BrowserWindow({
    ...size,
    ...centeredOnLauncher(size),
    frame: false,
    show: false,
    backgroundColor: '#17120f',
    title: `${PAGE_TITLES[page]} - Cafeteria`,
    icon: path.join(resourcesDir, 'icon.png'),
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
    },
  });

  pageWindow.removeMenu();
  pageWindow.webContents.setWindowOpenHandler(() => ({ action: 'deny' }));
  pageWindow.webContents.on('will-navigate', (event) => event.preventDefault());
  // 작업 표시줄에는 화면의 <title>(Cafeteria) 대신 페이지 이름을 보여 준다.
  pageWindow.on('page-title-updated', (event) => event.preventDefault());
  pageWindow.once('ready-to-show', () => pageWindow.show());

  if (page === 'settings') {
    // 설정 창을 다시 읽거나 화면 프로세스가 죽거나 창이 닫히면 초안도 없어진다. 업데이트를 계속 막지 않게 지운다.
    unsavedSettings.watch(pageWindow.webContents);
    pageWindow.on('closed', () => unsavedSettings.set(false));
  }

  pageWindow.loadFile(path.join(__dirname, '..', 'renderer', 'index.html'), { query: section ? { page, section } : { page } });
  return pageWindow;
}

/** 런처 창 가운데에 오는 위치. 런처 창이 있는 화면 안으로 맞춘다. 런처 창이 없으면 빈 객체(운영체제가 정한다). */
function centeredOnLauncher({ width, height }) {
  if (!window || window.isDestroyed()) {
    return {};
  }

  const bounds = window.getBounds();
  const area = screen.getDisplayMatching(bounds).workArea;
  const x = Math.round(bounds.x + (bounds.width - width) / 2);
  const y = Math.round(bounds.y + (bounds.height - height) / 2);
  return {
    x: Math.max(area.x, Math.min(x, area.x + area.width - width)),
    y: Math.max(area.y, Math.min(y, area.y + area.height - height)),
  };
}

/** 로그에 남겨도 되는 오류 정보 키. 토큰이나 실행 인수가 들어갈 수 있는 값은 넣지 않는다. */
const LOGGED_DETAIL_KEYS = ['step', 'status', 'cause', 'url', 'algorithm', 'javaPath'];

/** 오류 details 에서 위 키만 골라 한 줄로 만든다. 없으면 빈 문자열. */
function loggableDetails(details) {
  const picked = {};

  for (const key of LOGGED_DETAIL_KEYS) {
    if (details && details[key] !== undefined) {
      picked[key] = details[key];
    }
  }

  return Object.keys(picked).length ? JSON.stringify(picked) : '';
}

/**
 * IPC 처리기를 등록한다. 결과는 항상 { ok, data } 또는 { ok: false, error } 형태로 돌려줘서
 * 화면이 한국어 안내문을 그대로 보여 줄 수 있게 한다.
 */
function handle(channel, handler) {
  ipcMain.handle(channel, async (event, ...args) => {
    // 런처 창은 모든 요청을, 페이지 창은 page-windows.js 의 목록에 있는 요청만 보낼 수 있다.
    const fromLauncher = Boolean(window) && event.sender === window.webContents;

    if (!fromLauncher && !pageWindows.allows(event.sender, channel)) {
      return { ok: false, error: { code: 'FORBIDDEN', message: '허용되지 않은 요청입니다.' } };
    }

    const from = BrowserWindow.fromWebContents(event.sender);

    try {
      return { ok: true, data: await requestWindow.run(from, () => inFlight.run(() => handler(...args))) };
    } catch (error) {
      if (error instanceof LauncherError) {
        // 로그인 창을 닫은 것은 사용자가 고른 일이라 남기지 않는다.
        if (error.code !== 'LOGIN_CANCELLED') {
          console.error(`[${channel}]`, error.code, error.message, loggableDetails(error.details));
        }

        return { ok: false, error: { code: error.code, message: error.message, details: error.details } };
      }

      console.error(`[${channel}]`, error);
      return { ok: false, error: { code: 'UNEXPECTED', message: `예상하지 못한 오류가 발생했습니다: ${error.message}` } };
    }
  });
}

async function currentState() {
  const minecraftDir = paths.minecraftDir();
  const status = await installer.checkStatus({ minecraftDir, gameDir: gameDir(), resourcesDir });
  const mode = launchMode();

  // 바로 실행은 공식 런처 프로필이 필요 없다. Cafeteria 모드와 게임 파일이 있으면 설치된 것으로 본다.
  if (mode === 'direct') {
    status.installed = status.modInstalled && (await quickStatus(paths.dataDir()));
  }

  return {
    appVersion: app.getVersion(),
    minecraftVersion: MINECRAFT_VERSION,
    loaderVersion: LOADER_VERSION,
    platform: process.platform,
    minecraftDir,
    gameDir: gameDir(),
    status,
    settings: settings.publicView(),
    update: updates.state,
    releasesUrl: RELEASES_URL,
    account: account.publicView(),
    game: { running: Boolean(game) },
    launch: { mode, directSupported },
  };
}

/** 설치 작업(플레이 준비, 설치 복구)이 동시에 두 번 돌지 않게 한다. */
async function exclusive(task) {
  if (playing) {
    throw new LauncherError('BUSY', '이미 준비하고 있습니다. 잠시만 기다려 주세요.');
  }

  playing = true;

  try {
    return await task();
  } finally {
    playing = false;
  }
}

function install(scope, repair) {
  return installer.ensureInstalled({
    minecraftDir: paths.minecraftDir(),
    gameDir: gameDir(),
    resourcesDir,
    profile: settings.profileOptions(),
    modManager: modManager(),
    repair,
    onProgress: (progress) => sendProgress(scope, progress),
  });
}

/** 바로 실행에 쓰는 값. 플레이와 설치 복구가 같이 쓴다. */
function directOptions(scope) {
  return {
    gameDir: gameDir(),
    dataDir: paths.dataDir(),
    seedDir: paths.minecraftDir(),
    resourcesDir,
    modManager: modManager(),
    onProgress: (progress) => sendProgress(scope, progress),
  };
}

/**
 * Cafeteria 모드에 같은 기능이 들어 있는 모드가 켜져 있으면 꺼 둔다. 함께 켜지면 기능이 겹치기 때문에 플레이할 때마다 먼저 확인한다.
 *
 * @returns {Promise<string[]>} 꺼 둔 모드의 이름 (이름이 없는 모드는 파일 이름)
 */
async function disableSupersededMods() {
  const manager = modManager();
  const disabled = await manager.disableSuperseded();

  if (disabled.length === 0) {
    return [];
  }

  const mods = await manager.list();
  const names = [];

  for (const fileName of disabled) {
    const mod = mods.find((candidate) => baseName(candidate.fileName) === fileName);
    // 파일 이름이 바뀌었으니 보관해 둔 업데이트 정보도 새 이름을 따라가게 한다.
    forgetModUpdate(fileName, mod ? mod.fileName : null);
    names.push(mod ? mod.name : fileName);
  }

  send('mods-updated');
  return names;
}

function play() {
  return exclusive(async () => {
    // 설정 창에 저장하지 않은 변경 사항이 있으면 실행하지 않는다. 그대로 켜면 저장하기 전의 설정으로 게임이 켜진다.
    if (unsavedSettings.active()) {
      pageWindows.open('settings');
      throw new LauncherError('SETTINGS_UNSAVED', '설정 창에 저장하지 않은 변경 사항이 있습니다. 저장하거나 되돌린 뒤에 다시 눌러 주세요.');
    }

    const superseded = await disableSupersededMods();

    if (launchMode() === 'direct') {
      if (game) {
        throw new LauncherError('ALREADY_RUNNING', '게임이 이미 실행 중입니다.');
      }

      const child = await playDirect({ ...directOptions('play'), account, launcherVersion: app.getVersion(), options: settings.profileOptions() });
      trackGame(child);

      if (settings.get('closeOnLaunch')) {
        // 게임이 곧바로 꺼지면(설정 오류 등) 런처를 남겨서 알 수 있게 한다.
        setTimeout(() => {
          if (game === child) {
            app.quit();
          }
        }, 8000);
      }

      return { launched: true, mode: 'direct', superseded };
    }

    // 공식 런처가 떠 있는 동안에는 프로필 파일을 바꿔도 반영되지 않을 수 있어서 미리 확인해 둔다.
    const wasRunning = await isOfficialLauncherRunning();
    await install('play', false);
    const result = await launchOfficialLauncher({ customPath: settings.get('launcherPath') });

    if (result.launched) {
      officialLaunched = true;
    }

    if (result.launched && settings.get('closeOnLaunch')) {
      setTimeout(() => app.quit(), 1500);
    }

    return { launched: result.launched, wasRunning, mode: 'official', superseded };
  });
}

/** 직접 고른 jar 파일을 추가한다. 같은 모드의 예전 파일이 교체됐으면 그 파일의 업데이트 정보도 지운다. */
async function addLocalMods(filePaths) {
  const result = await modManager().addLocalFiles(filePaths);

  for (const fileName of [...result.added, ...result.replaced.map((entry) => entry.old)]) {
    forgetModUpdate(fileName);
  }

  return result;
}

function sourceApi(source) {
  if (source === 'modrinth') {
    return { search: (query, page) => modrinth.search(query, page), resolveFile: (id) => modrinth.resolveFile(id) };
  }

  if (source === 'curseforge') {
    const key = settings.curseforgeKey();
    return { search: (query, page) => curseforge.search(query, page, key), resolveFile: (id) => curseforge.resolveFile(id, key) };
  }

  throw new LauncherError('BAD_SOURCE', '알 수 없는 모드 사이트입니다.');
}

function registerHandlers() {
  handle('state:get', currentState);
  handle('game:play', play);

  handle('game:repair', () =>
    exclusive(async () => {
      if (launchMode() !== 'direct') {
        return install('repair', true);
      }

      // 실행 중인 게임이 쓰고 있는 파일을 바꾸지 않는다.
      if (await isGameRunning()) {
        throw new LauncherError('GAME_RUNNING', '게임이 실행 중일 때는 설치를 복구할 수 없습니다. 게임을 끈 뒤 다시 시도해 주세요.');
      }

      return repairDirect(directOptions('repair'));
    }),
  );
  handle('game:removeProfile', () => exclusive(() => installer.removeProfile(paths.minecraftDir())));

  handle('game:openFolder', async () => {
    await fsp.mkdir(gameDir(), { recursive: true });
    await shell.openPath(gameDir());
  });

  handle('game:openLogs', async () => {
    const directory = path.join(gameDir(), 'logs');
    await fsp.mkdir(directory, { recursive: true });
    await shell.openPath(directory);
  });

  handle('mods:list', async () => {
    const manager = modManager();
    const mods = await manager.list();
    identifyModsInBackground(manager);
    return mods;
  });

  handle('mods:addDialog', async () => {
    const result = await dialog.showOpenDialog(senderWindow(), {
      title: '추가할 모드 파일 선택',
      filters: [{ name: 'Minecraft 모드 (*.jar)', extensions: ['jar'] }],
      properties: ['openFile', 'multiSelections'],
    });

    return result.canceled ? { added: [], rejected: [], replaced: [] } : addLocalMods(result.filePaths);
  });

  handle('mods:addPaths', (filePaths) => {
    if (!Array.isArray(filePaths) || filePaths.length > MAX_DROPPED_FILES || filePaths.some((file) => typeof file !== 'string')) {
      throw new LauncherError('BAD_REQUEST', '추가할 파일 목록이 올바르지 않습니다.');
    }

    return addLocalMods(filePaths);
  });

  handle('mods:setEnabled', async (fileName, enabled) => {
    const renamed = await modManager().setEnabled(fileName, Boolean(enabled));
    forgetModUpdate(fileName, renamed);
    return renamed;
  });
  handle('mods:remove', async (fileName) => {
    await modManager().remove(fileName);
    forgetModUpdate(fileName);
  });

  handle('mods:getUpdates', publicModUpdates);
  handle('mods:checkUpdates', refreshModUpdates);
  handle('mods:update', (fileName) => exclusive(() => updateOneMod(fileName)));
  handle('mods:updateAll', () =>
    exclusive(async () => {
      const updated = [];
      const failed = [];
      const warnings = [];

      // 하나가 실패해도 나머지는 계속 진행하고, 무엇이 실패했는지 알려 준다.
      for (const update of [...modUpdates.updates]) {
        try {
          const result = await updateOneMod(update.fileName);
          updated.push(`${result.name} ${result.version}`.trim());
          warnings.push(...result.warnings);
        } catch (error) {
          failed.push(`${update.name}: ${error.message}`);
        }
      }

      return { updated, failed, warnings };
    }),
  );

  handle('mods:openFolder', async () => {
    const directory = modManager().modsDir;
    await fsp.mkdir(directory, { recursive: true });
    await shell.openPath(directory);
  });

  handle('browse:search', async (source, query, page) => {
    const api = sourceApi(source);
    const offset = Math.max(0, Math.floor(Number(page) || 0)) * SEARCH_PAGE_SIZE;
    const result = await api.search(String(query || '').trim().slice(0, 100), { offset, limit: SEARCH_PAGE_SIZE });
    const installed = await modManager().installedProjects(source);

    return {
      total: result.total,
      pageSize: SEARCH_PAGE_SIZE,
      items: result.items.map((item) => ({ ...item, installed: installed.has(item.id) })),
    };
  });

  handle('browse:install', (source, projectId) => {
    const api = sourceApi(source);

    if (typeof projectId !== 'string' || !/^[\w-]{1,64}$/.test(projectId)) {
      throw new LauncherError('BAD_REQUEST', '모드 정보가 올바르지 않습니다.');
    }

    return installMod({
      source,
      projectId,
      resolveFile: api.resolveFile,
      modManager: modManager(),
      onProgress: (progress) => sendProgress(`install:${source}:${projectId}`, progress),
    });
  });

  // 스크린샷: 화면은 파일 이름만 보내고, 여기서 이름을 검사한 뒤에만 읽거나 끌어 준다 (screenshots.js 의 resolveScreenshot).
  handle('screenshots:list', async (request) => {
    const { offset, order } = request && typeof request === 'object' ? request : {};
    const { total, items } = await screenshots.listScreenshots(screenshotsDir(), { offset, order: order === 'oldest' ? 'oldest' : 'newest' });
    const shown = [];

    for (const { name, file, size, modified } of items) {
      shown.push({ name, size, modified, thumbnail: await screenshotThumbnail(file) });
    }

    return { total, pageSize: screenshots.SCREENSHOT_PAGE_SIZE, items: shown };
  });

  handle('screenshots:view', async (name) => {
    const file = screenshots.resolveScreenshot(screenshotsDir(), name);
    const info = await fsp.stat(file);

    if (info.size > MAX_PREVIEW_BYTES) {
      throw new LauncherError('SCREENSHOT_TOO_LARGE', '파일이 너무 커서 크게 보여 줄 수 없습니다. 스크린샷 폴더에서 열어 주세요.');
    }

    const data = await fsp.readFile(file);
    return `data:${IMAGE_TYPES[path.extname(file).toLowerCase()]};base64,${data.toString('base64')}`;
  });

  // 스크린샷 지우기: 바로 지우지 않고 휴지통으로 옮긴다 (실수로 지워도 되살릴 수 있게). 이름 검사는 다른 요청과 같다.
  handle('screenshots:delete', async (name) => {
    const file = screenshots.resolveScreenshot(screenshotsDir(), name);

    try {
      await shell.trashItem(file);
    } catch (error) {
      throw new LauncherError('SCREENSHOT_TRASH_FAILED', '스크린샷을 휴지통으로 옮기지 못했습니다.', { cause: error.message });
    }
  });

  handle('screenshots:openFolder', async () => {
    const directory = screenshotsDir();
    await fsp.mkdir(directory, { recursive: true });
    await shell.openPath(directory);
  });

  handle('import:find', () => importer.findSources({ gameDir: gameDir() }));

  handle('import:chooseFolder', async () => {
    const result = await dialog.showOpenDialog(senderWindow(), {
      title: '설정을 가져올 게임 폴더 선택 (options.txt 나 config 폴더가 들어 있는 곳)',
      properties: ['openDirectory'],
    });

    return result.canceled ? null : importer.describeSource(result.filePaths[0], '직접 고른 폴더');
  });

  handle('import:run', (sourceDirectory, itemIds, overwrite) =>
    importer.importItems({ sourceDirectory, itemIds, gameDir: gameDir(), overwrite: Boolean(overwrite) }),
  );

  // 순서와 검사는 client-settings.js 의 exportFlow, importFlow 에 있다. 여기서는 대화상자만 댄다.
  handle('clientSettings:export', () =>
    exportFlow({
      gameDir: gameDir(),
      appVersion: app.getVersion(),
      chooseFile: async () => {
        const result = await dialog.showSaveDialog(senderWindow(), {
          title: 'Cafeteria 설정 내보내기',
          defaultPath: `Cafeteria-설정.${SETTINGS_EXTENSION}`,
          filters: [{ name: 'Cafeteria 설정', extensions: [SETTINGS_EXTENSION] }],
        });

        return result.canceled ? null : result.filePath;
      },
    }),
  );

  handle('clientSettings:import', () =>
    importFlow({
      gameDir: gameDir(),
      isGameRunning,
      chooseFile: async () => {
        const result = await dialog.showOpenDialog(senderWindow(), {
          title: '가져올 Cafeteria 설정 파일 선택',
          filters: [
            { name: 'Cafeteria 설정', extensions: [SETTINGS_EXTENSION] },
            { name: '모든 파일 (*.*)', extensions: ['*'] },
          ],
          properties: ['openFile'],
        });

        return result.canceled ? null : result.filePaths[0];
      },
      confirm: async () => {
        const answer = await dialog.showMessageBox(senderWindow(), {
          type: 'question',
          buttons: ['가져오기', '취소'],
          defaultId: 0,
          cancelId: 1,
          message: 'Cafeteria 설정을 가져올까요?',
          detail: '지금 설정을 덮어씁니다. 기존 설정은 cafeteria.json.bak 으로 남깁니다.',
        });

        return answer.response === 0;
      },
    }),
  );

  // 순서와 검사는 profile-flow.js 에 있다. 여기서는 대화상자를 대고, 적용한 뒤 화면에 알린다.
  handle('profile:export', (name, includeSettings) =>
    profileFlow.exportFlow({
      name,
      includeSettings,
      exclusive,
      modManager: modManager(),
      gameDir: gameDir(),
      appVersion: app.getVersion(),
      identifyFiles: modrinth.identifyFiles,
      chooseFile: async (suggestedName) => {
        const result = await dialog.showSaveDialog(senderWindow(), {
          title: '모드 프로필 내보내기',
          defaultPath: suggestedName,
          filters: [{ name: 'Cafeteria 프로필', extensions: [PROFILE_EXTENSION] }],
        });

        return result.canceled ? null : result.filePath;
      },
    }),
  );

  // 받은 파일의 확장자가 바뀌어(브라우저·메신저가 이름을 고침) 프로필 필터에 안 보이는 경우가 있어서 "모든 파일"도 고를 수 있게 한다.
  // 어떤 파일을 골라도 inspectProfile 이 내용을 검사한다.
  handle('profile:choose', () =>
    profileImport.choose(async () => {
      const result = await dialog.showOpenDialog(senderWindow(), {
        title: '가져올 프로필 파일 선택',
        filters: [
          { name: 'Cafeteria 프로필', extensions: [PROFILE_EXTENSION] },
          { name: '모든 파일 (*.*)', extensions: ['*'] },
        ],
        properties: ['openFile'],
      });

      return result.canceled ? null : result.filePaths[0];
    }),
  );

  // 창에 끌어다 놓은 프로필. 화면은 파일 내용만 보내고(경로는 보내지 않는다), 그 뒤는 대화상자로 고른 것과 같다.
  handle('profile:chooseData', (data) => profileImport.chooseData(data));

  // 프로필을 적용하는 동안 다른 모드 작업(켜기·끄기, 삭제, 추가, 설치)이 끼어들면 안 된다. exclusive 는 플레이, 복구, 모드 업데이트만 막는다.
  // 나머지는 화면이 막는다: 적용하는 동안 가져오기 창이 showModal() 로 떠 있어서 그 뒤의 화면을 누를 수 없다.
  handle('profile:apply', async (disableOthers, applySettings) => {
    const result = await profileImport.apply(disableOthers, applySettings);

    // 모드 파일이 여럿 바뀌었다. 보관해 둔 업데이트 목록은 예전 파일 기준이므로 버리고, 런처를 켤 때처럼 다시 확인해 둔다.
    setModUpdates({ updates: [], checked: 0, unknown: [], notes: [], checkedAt: null });

    if (settings.get('modUpdateCheck')) {
      refreshModUpdates().catch((error) => console.error('[mods:checkUpdates]', error.message));
    }

    send('mods-updated');
    return result;
  });

  // 화면이 가져오기 창을 적용 없이 닫을 때 부른다.
  handle('profile:cancel', () => profileImport.cancel());

  handle('account:login', async () => {
    if (loggingIn) {
      throw new LauncherError('BUSY', '이미 로그인 창이 열려 있습니다.');
    }

    loggingIn = true;
    let code;

    try {
      code = await openLoginWindow({ parent: window });
    } finally {
      loggingIn = false;
    }

    return account.completeLogin(code);
  });
  handle('account:logout', () => account.logout());

  handle('update:check', () => updates.check(true));
  // 설정 창에 저장하지 않은 변경 사항이 있으면 설치하지 않는다. 설치 프로그램이 런처를 닫으면 그 변경 사항을 잃는다.
  handle('update:install', () => {
    if (unsavedSettings.active()) {
      pageWindows.open('settings');
      throw new LauncherError('SETTINGS_UNSAVED', '설정 창에 저장하지 않은 변경 사항이 있습니다. 저장한 뒤에 다시 눌러 주세요.');
    }

    return updates.install();
  });

  handle('app:patchNotes', () => loadPatchNotes());

  // 게임 폴더가 바뀌면 모드 목록도 달라지므로, 예전 폴더 기준의 업데이트 목록은 버린다.
  handle('settings:update', async (partial) => {
    const before = settings.get('gameDir');
    const view = await settings.update(partial);

    if (view.gameDir !== before) {
      setModUpdates({ updates: [], checked: 0, unknown: [], notes: [], checkedAt: null });
    }

    // 설정 창에서 저장하면 런처 창(플레이 방식, 모드 목록)과 스크린샷 창(게임 폴더)이 따라 바뀐다.
    send('settings-saved', { settings: view, curseforge: false });
    return view;
  });
  handle('settings:defaults', () => settings.defaultsView());
  // 설정 페이지에 저장하지 않은 변경 사항이 생기거나 없어질 때 화면이 알려 준다. 답할 것이 없어서 handle 이 아니라 on 으로 받는다.
  ipcMain.on('settings:dirty', (event, dirty) => {
    if (pageWindows.pageOf(event.sender) === 'settings') {
      unsavedSettings.set(dirty);
    }
  });

  // 고르기만 하고 저장하지 않는다. 저장은 화면의 저장 버튼(settings:update)이 한다.
  handle('settings:chooseJava', async () => {
    const result = await dialog.showOpenDialog(senderWindow(), {
      title: 'Java 실행 파일 선택 (javaw.exe 또는 java)',
      filters: process.platform === 'win32' ? [{ name: 'Java 실행 파일 (javaw.exe, java.exe)', extensions: ['exe'] }] : [],
      properties: ['openFile'],
    });

    return result.canceled ? null : result.filePaths[0];
  });
  handle('settings:setCurseforgeKey', async (key) => {
    const view = await settings.setCurseforgeKey(key);
    send('settings-saved', { settings: view, curseforge: true });
    return view;
  });

  handle('settings:chooseLauncher', async () => {
    const result = await dialog.showOpenDialog(senderWindow(), {
      title: '공식 Minecraft 런처 실행 파일 선택',
      filters: process.platform === 'win32' ? [{ name: '실행 파일 (*.exe)', extensions: ['exe'] }] : [],
      properties: ['openFile'],
    });

    return result.canceled ? null : result.filePaths[0];
  });

  handle('settings:chooseGameDir', async () => {
    const result = await dialog.showOpenDialog(senderWindow(), {
      title: '게임 폴더 선택 (모드와 설정이 저장될 곳)',
      properties: ['openDirectory', 'createDirectory'],
    });

    return result.canceled ? null : result.filePaths[0];
  });

  handle('skins:get', () => skins.getSkins());
  // 고른 파일의 경로와 내용은 메인만 기억한다. 화면에는 이름과 미리보기만 보낸다.
  handle('skins:choose', async () => {
    skins.clearPending();
    const result = await dialog.showOpenDialog(senderWindow(), {
      title: '스킨 파일 선택 (64x64 또는 64x32 PNG)',
      filters: [{ name: 'PNG 이미지 (*.png)', extensions: ['png'] }],
      properties: ['openFile'],
    });

    return result.canceled ? null : skins.chooseFilePath(result.filePaths[0]);
  });
  handle('skins:add', (name, variant) => skins.addSkin(name, variant));
  handle('skins:remove', (id) => skins.removeSkin(id));
  handle('skins:apply', (options) => skins.applySkin(options || {}));

  handle('app:openExternal', async (url) => {
    let parsed;

    try {
      parsed = new URL(String(url));
    } catch {
      parsed = null;
    }

    if (!parsed || parsed.protocol !== 'https:' || !EXTERNAL_HOSTS.includes(parsed.hostname)) {
      throw new LauncherError('UNTRUSTED_URL', '열 수 없는 주소입니다.');
    }

    await shell.openExternal(parsed.toString());
  });

  // 창 버튼은 요청을 보낸 창을 다룬다 (런처 창 또는 페이지 창).
  handle('window:minimize', () => senderWindow().minimize());
  handle('window:maximize', () => {
    const target = senderWindow();
    return target.isMaximized() ? target.unmaximize() : target.maximize();
  });
  handle('window:close', () => senderWindow().close());
  // 스크린샷·패치노트·설정 창을 연다 (이미 열려 있으면 앞으로). 런처 창만 보낼 수 있다.
  handle('page:open', (name, section) => {
    const page = pageName(name);

    if (!page) {
      throw new LauncherError('BAD_REQUEST', '열 수 없는 창입니다.');
    }

    pageWindows.open(page, sectionName(page, section));
  });

  // 스크린샷을 창 밖(탐색기, 메신저 등)으로 끌어 놓기. startDrag 는 끌기가 시작된 그때 불러야 해서 handle 이 아니라 on 으로 받는다 (답이 없다).
  ipcMain.on('screenshots:drag', (event, name) => {
    if (!pageWindows.allows(event.sender, 'screenshots:drag')) {
      return;
    }

    try {
      const file = screenshots.resolveScreenshot(screenshotsDir(), name);
      const picture = nativeImage.createFromPath(file);
      const icon = picture.isEmpty() ? nativeImage.createFromPath(path.join(resourcesDir, 'icon.png')) : picture.resize({ width: DRAG_ICON_WIDTH });
      event.sender.startDrag({ file, icon });
    } catch (error) {
      console.error('[screenshots:drag]', error.code || '', error.message);
    }
  });
}

if (!app.requestSingleInstanceLock()) {
  app.quit();
} else {
  app.on('second-instance', () => {
    // 런처 창을 닫았는데 설정 창이 남아 있으면(저장하지 못해 닫지 않기로 했을 때) 그 창을 보여 준다.
    const target = window || pageWindows.get('settings');

    if (target) {
      if (target.isMinimized()) {
        target.restore();
      }

      target.focus();
    }
  });

  app.whenReady().then(async () => {
    // 시스템 프록시 설정을 따르는 Chromium 네트워크 스택으로 요청한다.
    http.setFetch((url, options) => net.fetch(url, options));
    // 설정(CurseForge 키)과 계정(refresh 토큰)이 같은 OS 보안 저장소를 쓴다.
    const vault = {
      isAvailable: () => safeStorage.isEncryptionAvailable(),
      encrypt: (text) => safeStorage.encryptString(text),
      decrypt: (data) => safeStorage.decryptString(data),
    };
    settings = await new SettingsStore(path.join(app.getPath('userData'), 'settings.json'), vault).load();
    account = await new AccountManager({ file: path.join(app.getPath('userData'), 'account.json'), vault }).load();
    // 스킨 탭을 열 때마다 공식 런처에 등록한 스킨을 가져온다 (공식 런처 폴더는 읽기만 한다).
    skins = new SkinService({ account, dir: path.join(app.getPath('userData'), 'skins'), officialDir: () => paths.minecraftDir() });
    updates = createUpdateManager();
    registerHandlers();
    createWindow();
  });

  app.on('window-all-closed', () => app.quit());
}
