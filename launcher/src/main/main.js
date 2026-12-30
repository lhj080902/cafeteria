'use strict';

const { app, BrowserWindow, clipboard, ClipboardItem, dialog, ipcMain, nativeImage, net, safeStorage, screen, shell } = require('electron');
const { AsyncLocalStorage } = require('node:async_hooks');
const fs = require('node:fs');
const fsp = require('node:fs/promises');
const os = require('node:os');
const path = require('node:path');
const { AccountManager } = require('./account');
const { SETTINGS_EXTENSION, exportFlow, hasMacroText, importFlow } = require('./client-settings');
const { listBackups, restoreBackup } = require('./settings-backups');
const { EXTERNAL_HOSTS, LOADER_VERSION, OPTIFINE, RELEASES_URL, SUPPORTED_MINECRAFT, USER_AGENT, VERSIONS } = require('./constants');
const { LauncherError, unexpectedMessage, withoutPaths } = require('./errors');
const { quickStatus } = require('./game-files');
const { assertGameNotRunning, createGameRunningCheck, profileRunning } = require('./game-running');
const http = require('./http');
const importer = require('./importer');
const { createInFlight } = require('./in-flight');
const installer = require('./installer');
const { openLoginWindow } = require('./login-window');
const { installMod, isBuiltinProject } = require('./mod-installer');
const { ModMetadataCache } = require('./mod-metadata');
const { applyModUpdate, checkModUpdates, updatesAfterChange } = require('./mod-updater');
const { ModManager, baseName } = require('./mods');
const { isOfficialLauncherRunning, launchOfficialLauncher } = require('./official-launcher');
const optiFine = require('./optifine');
const paths = require('./paths');
const { followNeeds } = require('./performance-mods');
const { playDirect, repairDirect } = require('./play-direct');
const { PROFILE_EXTENSION } = require('./profile');
const profileFlow = require('./profile-flow');
const { assertMigrationFinished, migrateIfNeeded, migrationNotices } = require('./profile-migration');
const { hasMovableMods } = require('./profile-mods-import');
const { availableParts, importSettings, isFresh } = require('./profile-settings-import');
const { assertAvailable, profileHasCafeteria, profileOrThrow, profileView } = require('./profile-view');
const { ProfileStore } = require('./profiles');
const { loadPatchNotes } = require('./patch-notes');
const { createPageWindows, pageName, sectionName } = require('./page-windows');
const screenshots = require('./screenshots');
const { SkinService } = require('./skins');
const { SettingsStore } = require('./settings');
const { createUnsavedSettings } = require('./unsaved-settings');
const { UpdateManager, createAttemptStore } = require('./updater');
const { hasCafeteria, hasOptiFine, pinsFor } = require('./versions');
const curseforge = require('./sources/curseforge');
const modrinth = require('./sources/modrinth');

/** 새 프로필 창에서 고를 수 있는 버전 (화면 순서), 그 버전에 Cafeteria 모드가 있는지, 그 버전의 옵티파인 정식판 (없으면 null). */
const VERSION_CHOICES = SUPPORTED_MINECRAFT.map((minecraft) => ({ minecraft, cafeteria: hasCafeteria(minecraft), optifine: optiFineChoice(minecraft) }));
const SEARCH_PAGE_SIZE = 20;
const MAX_DROPPED_FILES = 200;
/** 스크린샷 썸네일의 최대 크기. */
const THUMBNAIL_SIZE = { width: 320, height: 180 };
/** 끌 때 커서 옆에 보여 줄 작은 그림의 너비. */
const DRAG_ICON_WIDTH = 96;
/** 크게 보기로 보내는 스크린샷 파일의 최대 크기. 이보다 크면 보여 주지 않는다. */
const MAX_PREVIEW_BYTES = 64 * 1024 * 1024;
/** 런처 창을 보여 준 뒤 electron-updater 를 읽기까지의 시간. 읽는 동안(0.3~1.5초) 메인이 멈추므로, 창이 뜨자마자 읽으면 첫 화면이 비어 보인다. */
const UPDATER_DELAY_MS = 1000;
/** 페이지 창의 처음 크기와 가장 작은 크기. */
const PAGE_WINDOW_SIZES = {
  screenshots: { width: 960, height: 680, minWidth: 640, minHeight: 440 },
  patchnotes: { width: 640, height: 720, minWidth: 480, minHeight: 420 },
  settings: { width: 860, height: 680, minWidth: 720, minHeight: 500 },
};
/** 페이지 창의 제목 (작업 표시줄에 보인다). */
const PAGE_TITLES = { screenshots: '스크린샷', patchnotes: '패치노트', settings: '설정' };

/** 옵티파인 판 이름을 화면에 보이는 모양으로 바꾼다 (HD_U_J3 → HD U J3). */
function optiFineLabel(build) {
  return build.replaceAll('_', ' ');
}

/** 새 프로필 창에 보여 줄 그 버전의 옵티파인: 사용자가 받을 파일 이름과 판 이름. 정식판이 없으면 null. */
function optiFineChoice(minecraft) {
  const entry = VERSIONS[minecraft].optifine;
  return entry ? { fileName: entry.fileName, label: optiFineLabel(entry.build) } : null;
}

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
/**
 * 프로필 저장소 (profiles.js). 프로필마다 게임 폴더가 따로 있고, 모드·설정·스크린샷은 고른 프로필(또는 요청의 프로필)의 폴더를 쓴다.
 * @type {ProfileStore}
 */
let store;
/**
 * 시작할 때 프로필을 준비하지 못했으면(목록을 읽지 못함, 옮기다 오류가 나 프로필이 없음) 그 오류 코드. 그동안은 프로필을 쓰는 일을 거절한다
 * (읽지 못한 목록 위에 새 목록을 쓰지 않는다). 다시 켜면 다시 읽는다.
 * @type {string | null}
 */
let profilesBroken = null;
/** 시작할 때 사용자에게 알릴 것 (프로필 준비, 옛 게임 폴더 옮기기). 런처 창이 뜬 뒤 한 번 보여 준다. */
const startupNotices = [];
/** @type {AccountManager} */
let account;
let skins;
/** @type {UpdateManager} */
let updates;
let playing = false;
/** 로그인 창이 열려 있는 동안 true. 동시에 두 개를 띄우지 않는다. */
let loggingIn = false;
/**
 * 바로 실행으로 띄운 게임 프로세스와 그 프로필(id, 폴더). 없으면 null.
 * @type {{child: import('node:child_process').ChildProcess, profileId: string, dir: string} | null}
 */
let game = null;
/**
 * 이번 실행에서 공식 런처를 띄운 적이 있는지. 공식 런처에서 켠 게임은 언제 꺼지는지 런처가 알 수 없어서,
 * 한 번 띄운 뒤로는 런처를 끌 때까지 업데이트를 설치하려고 스스로 다시 시작하지 않고(createUpdateManager 의 isBusy)
 * 켜 둔 동안의 새 버전 확인도 하지 않는다 (mayCheck).
 * 받아 둔 업데이트는 런처를 끌 때 조용히 설치되거나(autoInstallOnAppQuit) 다음에 켰을 때 설치된다.
 */
let officialLaunched = false;
let identifyingMods = false;
/** 모드 jar 에서 읽은 정보. 모든 프로필의 모드 관리자(modManagerFor)가 함께 써서, 목록을 받을 때마다 jar 를 다시 열지 않는다. */
const modMetadata = new ModMetadataCache();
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

/** 프로필 저장소. 시작할 때 프로필을 준비하지 못했으면 PROFILES_UNAVAILABLE. */
function readyStore() {
  if (profilesBroken) {
    throw new LauncherError('PROFILES_UNAVAILABLE', '프로필을 준비하지 못했습니다. 런처를 다시 켜 주세요.');
  }

  return store;
}

/** 고른 프로필 (저장소의 기록). 없으면 NO_PROFILE. */
function selectedProfile() {
  return readyStore().selected();
}

/** 고른 프로필. 없거나 프로필을 준비하지 못했으면 던지지 않고 null. */
function selectedOrNull() {
  try {
    return selectedProfile();
  } catch {
    return null;
  }
}

/** 화면이 보낸 id 의 프로필. 지워졌거나 id 가 아니면 NO_PROFILE. */
function requestedProfile(id) {
  return profileOrThrow(readyStore(), id);
}

/** 모드를 받거나 켜는 일(추가, 켜기·끄기, 검색, 설치, 업데이트, 모드 묶음)에 쓸 고른 프로필. 바닐라·옵티파인 프로필은 모드를 쓰지 않으므로 거절한다. */
function moddedProfile() {
  const profile = assertAvailable(selectedProfile());

  if (profile.loader === 'vanilla') {
    throw new LauncherError('VANILLA_PROFILE', '바닐라 프로필은 모드를 쓰지 않습니다. 프로필의 로더를 Fabric 으로 바꾼 뒤 다시 시도해 주세요.');
  }

  if (profile.loader === 'optifine') {
    throw new LauncherError('OPTIFINE_PROFILE', '옵티파인 프로필은 모드를 쓰지 않습니다. 모드를 쓰려면 프로필의 로더를 Fabric 으로 바꿔 주세요.');
  }

  return profile;
}

/** Cafeteria 설정을 파일로 주고받을 고른 프로필. Cafeteria 모드가 없는 프로필(바닐라, 준비 중인 버전)이면 거절한다. */
function cafeteriaProfile() {
  const profile = assertAvailable(selectedProfile());

  if (!profileHasCafeteria(profile)) {
    throw new LauncherError('NO_CAFETERIA', '이 프로필에는 Cafeteria 모드가 없어서 Cafeteria 설정을 주고받을 수 없습니다.');
  }

  return profile;
}

/** 그 프로필의 모드 관리자. Cafeteria 모드가 들어가지 않는 프로필이면 Cafeteria 모드 파일을 기본 모드로 치지 않는다. */
function modManagerFor(profile) {
  return new ModManager(profile.dir, {
    cafeteria: profileHasCafeteria(profile),
    minecraft: profile.minecraft,
    metadata: modMetadata,
    trash: (file) => shell.trashItem(file),
  });
}

/** 설정을 받을 프로필의 Cafeteria 가 켜져 있는지. mods 폴더를 읽을 수 없어도 모드 말고 다른 설정은 가져올 수 있게, 그때는 버전과 로더만 본다. */
function targetHasCafeteria(profile) {
  return modManagerFor(profile)
    .cafeteriaActive()
    .catch(() => profileHasCafeteria(profile));
}

/** 설치·실행 함수(installer.js, play-direct.js)에 넘기는 프로필. */
function launchProfile({ dir, minecraft, loader, javaPath }) {
  return { dir, minecraft, loader, javaPath };
}

/** 그 프로필의 게임이 켜져 있는지: 런처가 띄운 게임이 그 폴더를 쓰거나, 그 폴더의 게임 실행 표지가 새것. */
function isProfileRunning(profile) {
  return profileRunning({ dir: profile.dir, childDir: game ? game.dir : null });
}

/** 스크린샷 요청이 가리키는 screenshots 폴더. 보내지 않았거나 지운 프로필의 id 면 NO_PROFILE. */
function screenshotsDirFor(profileId) {
  return screenshots.profileScreenshotsDir(readyStore(), profileId);
}

/** 화면이 보낸 요청 객체. 객체가 아니면 빈 객체. */
function fields(request) {
  return request && typeof request === 'object' ? request : {};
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

/** 만든 썸네일은 담아 두고 다시 쓴다 (screenshots.js). */
const thumbnails = screenshots.createThumbnails(screenshotThumbnail);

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

  // 플레이 준비와 설치 복구는 창을 내려 두어도 보이게 작업 표시줄에도 그린다 (지우는 것은 exclusive).
  if (scope === 'play' || scope === 'repair') {
    setTaskbarProgress(progress.fraction);
  }
}

/** 작업 표시줄의 런처 버튼에 진행 막대를 그린다 (0~1, -1 이면 지운다). */
function setTaskbarProgress(fraction) {
  if (window && !window.isDestroyed()) {
    window.setProgressBar(fraction);
  }
}

/** 지금 쓸 실행 방식. 바로 실행을 지원하지 않는 환경에서는 설정과 상관없이 공식 런처를 쓴다. */
function launchMode() {
  return directSupported && settings.get('launchMode') === 'direct' ? 'direct' : 'official';
}

/** 바로 실행한 게임 프로세스와 그 프로필을 지켜보고, 시작과 종료를 화면에 알린다. */
function trackGame(child, profile) {
  game = { child, profileId: profile.id, dir: profile.dir };
  send('game', { running: true, exitCode: null, profileId: profile.id });
  child.once('exit', (code) => {
    if (game && game.child === child) {
      game = null;
      send('game', { running: false, exitCode: code, profileId: profile.id });
      // 런처를 켜 둔 채 게임을 하다 껐으면 이제 한가하다. 받아 둔 런처 업데이트를 설치해도 되는지 다시 판단한다.
      updates.reconsider();
    }
  });
}

/**
 * 어느 프로필이든 게임이 켜져 있는지. 바로 실행한 게임뿐 아니라 런처가 띄우지 않은 게임(공식 런처로 켠 게임, 런처를 닫았다 다시 연 뒤에도
 * 켜져 있는 게임)도 프로필 폴더마다 표지 파일로 알아본다. Promise 로 답하므로 직접 부를 때는 await 한다.
 * 모든 프로필이 같이 쓰는 파일(게임 파일)을 바꾸는 흐름에 쓴다. 한 프로필의 파일만 바꾸는 흐름은 그 프로필만 본다 (isProfileRunning).
 */
const isGameRunning = createGameRunningCheck({
  gameDirs: () => store.list().filter((profile) => !profile.unavailable).map((profile) => profile.dir),
  child: () => (game ? game.child : null),
});

/**
 * 모드 묶음 가져오기 흐름. 사용자가 가져오기 창에서 요약을 보고 있는 파일의 경로와 지문을 기억한다 (화면에는 넘기지 않는다).
 * 고른 프로필에 적용한다 (바닐라 프로필이면 거절). 요약을 보는 동안 다른 프로필을 고르면 그 가져오기는 그만둔다 (selectionChanged).
 * 적용은 exclusive 안에서 돌고, 프로필 고르기와 로더 바꾸기도 exclusive 라서 적용하는 동안 아래의 고른 프로필(moddedProfile)은 바뀌지 않는다.
 * 요약을 보고 있는 동안에는 런처가 업데이트를 설치하려고 스스로 다시 시작하지 않는다 (createUpdateManager 의 isBusy).
 */
const profileImport = profileFlow.createProfileImport({
  modManager: () => modManagerFor(moddedProfile()),
  gameDir: () => moddedProfile().dir,
  minecraft: () => moddedProfile().minecraft,
  cafeteria: () => modManagerFor(moddedProfile()).cafeteriaActive(),
  identifyFiles: modrinth.identifyFiles,
  latestVersionsForFiles: modrinth.latestVersionsForFiles,
  resolveFile: modrinth.resolveFile,
  describeVersion: modrinth.describeVersion,
  isGameRunning: () => isProfileRunning(moddedProfile()),
  exclusive,
  onProgress: (progress) => sendProgress('profile', progress),
});

/**
 * 런처 업데이트 상태가 바뀐 횟수. 화면에 넘기는 업데이트 상태에는 그때의 번호(seq)를 붙이고, 화면은 이미 받은 것보다 작은 번호의 상태를
 * 버린다. state:get 의 답은 update 를 맨 끝에 읽어도, 답을 보내기까지의 사이에 확인이 끝나 'update' 알림이 먼저 닿을 수 있다
 * (그러면 옛 답이 [재시작해서 설치] 를 숨긴다).
 */
let updateSeq = 0;

/**
 * 자동 업데이트 관리자를 만든다. 설치 파일로 설치한 Windows 런처에서만 스스로 설치까지 하고,
 * 압축본으로 실행 중이면 새 버전이 있다는 것만 알려 준다.
 * 다 받은 업데이트는 자동 업데이트가 켜져 있고 런처가 하는 일이 없을 때(처리 중인 요청, 플레이 준비, 로그인, 켜져 있는 게임,
 * 가져오기 창에서 요약을 보고 있는 프로필, 설정 페이지의 저장하지 않은 변경 사항이 없고 이번 실행에서 공식 런처를 띄운 적도 없을 때)
 * 스스로 다시 시작해서 설치한다. 켜 둔 동안의 확인(한 시간마다, 런처 창으로 돌아왔을 때)이 찾은 것은 버튼이나 런처를 끌 때 설치한다.
 * 켜 둔 동안의 확인은 자동 업데이트가 켜져 있고 게임이 켜져 있거나(런처가 띄운 게임, 모든 프로필 폴더의 게임 실행 표지) 플레이를 준비하는 중이
 * 아닐 때만 한다 (공식 런처를 띄운 뒤로는 하지 않는다).
 * electron-updater 는 읽는 데 오래 걸려서 여기서 읽지 않고 런처 창을 보여 준 뒤에 붙인다 (createWindow).
 */
function createUpdateManager() {
  const supported = app.isPackaged && process.platform === 'win32';
  // NSIS 설치 프로그램은 실행 파일 옆에 언인스톨러를 둔다. 그 파일이 없으면 압축을 풀어서 쓰는 중이다.
  const installed = supported && fs.existsSync(path.join(path.dirname(process.execPath), `Uninstall ${app.getName()}.exe`));

  return new UpdateManager({
    supported,
    canInstall: installed,
    unsupportedReason: supported
      ? '압축본으로 실행 중이라 자동으로 설치할 수 없습니다. 새 설치 파일을 받아 주세요.'
      : '설치 파일로 설치한 Windows 런처에서만 자동 업데이트를 지원합니다.',
    onChange: (state) => {
      updateSeq += 1;
      send('update', { ...state, seq: updateSeq });
    },
    autoInstall: () => settings.get('autoUpdate'),
    isBusy: () =>
      inFlight.active() > 0 || playing || loggingIn || game !== null || officialLaunched || profileImport.isPending() || unsavedSettings.active(),
    attempts: createAttemptStore(path.join(app.getPath('userData'), 'update-state.json')),
    log: (...parts) => console.error('[update]', ...parts),
    // 런처가 띄우지 않은 게임(런처를 다시 켠 뒤에도 켜져 있는 게임 등)은 프로필 폴더마다의 게임 실행 표지로만 안다 (isGameRunning).
    mayCheck: async () => settings.get('autoUpdate') && !playing && game === null && !officialLaunched && !(await isGameRunning()),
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

/** 보관해 둔 모드 업데이트 목록을 비운다 (모드 파일이 여럿 바뀌었거나 다른 프로필을 골랐을 때). */
function clearModUpdates() {
  setModUpdates({ updates: [], checked: 0, unknown: [], notes: [], checkedAt: null });
}

/**
 * 고른 프로필에 설치된 모드의 새 버전이 있는지 그 프로필의 버전으로 확인하고 결과를 화면에 알린다. 바닐라 프로필이면 거절한다.
 * 확인하는 동안 다른 프로필을 고르거나 로더를 바꿨으면 그 결과는 버린다 (지금 고른 프로필의 모드가 아니다).
 */
async function refreshModUpdates() {
  const profile = moddedProfile();

  if (!modUpdateCheck || modUpdateCheck.profileId !== profile.id) {
    const check = checkModUpdates({ modManager: modManagerFor(profile), curseforgeKey: settings.curseforgeKey(), minecraft: profile.minecraft })
      .then((result) => {
        const current = selectedOrNull();

        if (current && current.id === profile.id && current.loader === profile.loader) {
          setModUpdates({ ...result, checkedAt: Date.now() });
        }

        return publicModUpdates();
      })
      .finally(() => {
        if (modUpdateCheck && modUpdateCheck.promise === check) {
          modUpdateCheck = null;
        }
      });
    modUpdateCheck = { profileId: profile.id, promise: check };
  }

  return modUpdateCheck.promise;
}

/** 모드 업데이트 확인 설정이 켜져 있고 고른 프로필이 모드를 쓰면(Fabric 이면) 조용히 확인해 둔다. 인터넷이 없으면 로그만 남긴다. */
function refreshModUpdatesInBackground() {
  const profile = selectedOrNull();

  if (settings.get('modUpdateCheck') && profile && !profile.unavailable && profile.loader === 'fabric') {
    refreshModUpdates().catch((error) => console.error('[mods:checkUpdates]', error.message));
  }
}

/**
 * 모드 파일이 바뀌었을 때(삭제, 켜기/끄기, 교체) 보관해 둔 업데이트 목록을 그에 맞추고, 바뀐 것이 있을 때만 화면에 한 번 알린다.
 *
 * @param {{from: string, to?: string | null}[]} changes 바뀐 파일과, 이름만 바뀌었으면(켜기/끄기) 새 이름
 */
function forgetModUpdates(changes) {
  const updates = changes.reduce((list, { from, to }) => updatesAfterChange(list, from, to), modUpdates.updates);

  if (updates !== modUpdates.updates) {
    setModUpdates({ ...modUpdates, updates });
  }
}

function forgetModUpdate(fileName, renamedTo = null) {
  forgetModUpdates([{ from: fileName, to: renamedTo }]);
}

/** 고른 프로필(profile)의 모드 하나를 보관해 둔 업데이트 정보대로 바꾼다. 새로 필요한 모드는 그 프로필의 버전으로 받는다. */
async function updateOneMod(profile, fileName) {
  const update = modUpdates.updates.find((candidate) => candidate.fileName === fileName);

  if (!update) {
    throw new LauncherError('NO_UPDATE', '업데이트 정보를 찾을 수 없습니다. "업데이트 확인"을 다시 눌러 주세요.');
  }

  const result = await applyModUpdate({
    modManager: modManagerFor(profile),
    update,
    resolveFile: sourceApi(update.source, profile.minecraft).resolveFile,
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

/**
 * 바로 실행에 쓸 로그인을 미리 갱신한다 (런처 창이 뜬 뒤 한 번, 쓰는 계정이 바뀔 때마다). 이어서 누른 플레이는 다시 갱신하지 않는다 (account.session).
 * 로그인이 만료됐으면 계정 줄에 알린다. 그 밖의 실패(인터넷 없음 등)는 플레이할 때 다시 해 보므로 로그(오류 코드)만 남긴다.
 */
function refreshLoginInBackground() {
  if (launchMode() !== 'direct' || !account.publicView().loggedIn) {
    return;
  }

  // 갱신하면 저장해 둔 로그인이 바뀐다. 그 사이에 런처가 업데이트하려고 스스로 다시 시작하지 않게 처리 중인 일로 센다.
  inFlight
    .run(() => account.session())
    .catch((error) => {
      console.error('[account:refresh]', errorCode(error));

      if (error.code === 'LOGIN_EXPIRED') {
        send('account', account.publicView());
      }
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
    showStartupNotices();
    refreshLoginInBackground();

    if (updates.supported) {
      setTimeout(() => updates.attach(require('electron-updater').autoUpdater), UPDATER_DELAY_MS);
    }

    if (settings.get('autoUpdate')) {
      updates.check(false);
    }

    // 켜 둔 동안에도 한 시간마다, 그리고 한 시간 넘게 지난 뒤 런처 창으로 돌아오면 새 버전을 다시 확인한다 (updater.js 의 checkIfDue).
    // 켤 때의 확인을 청한 뒤에 건다 (한 시간은 그 확인을 청한 때부터 센다). electron-updater 는 위의 타이머가 붙일 때까지 읽지 않는다.
    updates.startPeriodicChecks();
    window.on('focus', () => updates.checkIfDue().catch((error) => console.error('[update]', '켜 둔 동안의 새 버전 확인을 하지 못했습니다.', error && error.code, error && error.name)));

    // 모드의 새 버전은 확인만 해 두고 "내 모드"에 표시한다. 인터넷이 없으면 조용히 넘어간다.
    refreshModUpdatesInBackground();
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
      return { ok: false, error: { code: 'UNEXPECTED', message: unexpectedMessage(error) } };
    }
  });
}

/**
 * 고른 프로필의 설치 상태 (홈 화면 표시용). 프로필이 없거나 그 폴더를 읽을 수 없으면 공식 런처가 있는지만 알려 준다.
 * 바로 실행은 공식 런처 프로필이 필요 없다. 그 프로필의 Cafeteria 모드(들어가는 프로필만)와 그 버전의 게임 파일이 있으면 설치된 것으로 본다.
 * 옵티파인 프로필은 Cafeteria 모드 대신 받아 둔 옵티파인 파일을 본다.
 */
async function installStatus(minecraftDir, profile, mode) {
  // 옵티파인 정식판이 없는 버전(26.x)의 옵티파인 프로필은 만들어 둘 수 있지만, 정식판이 들어오기 전에는 버전 id 가 없어서 설치할 수 없다.
  if (!profile || profile.unavailable || (profile.loader === 'optifine' && !hasOptiFine(profile.minecraft))) {
    return { officialLauncherFound: (await installer.findProfileFiles(minecraftDir)).length > 0, installed: false, modInstalled: false, modDisabled: false };
  }

  const status = await installer.checkStatus({ minecraftDir, dataDir: paths.dataDir(), profile: launchProfile(profile), resourcesDir });

  if (mode === 'direct') {
    status.installed = status.modInstalled && (await quickStatus(paths.dataDir(), pinsFor(profile.minecraft, profile.loader)));
  }

  return status;
}

/** 화면에 넘기는 프로필 목록 (저장소 순서). 폴더 경로는 넣지 않는다. */
function profileViews() {
  const childDir = game ? game.dir : null;
  return Promise.all(readyStore().list().map((profile) => profileView(profile, { childDir })));
}

/** 홈 화면에 보여 줄 로더 버전: Fabric 은 Fabric 로더 버전, 옵티파인은 판 이름(HD U J3), 바닐라는 없음. */
function loaderVersionOf(profile) {
  if (profile && profile.loader === 'fabric') {
    return LOADER_VERSION;
  }

  const entry = profile && profile.loader === 'optifine' ? VERSIONS[profile.minecraft].optifine : null;
  return entry ? optiFineLabel(entry.build) : null;
}

async function currentState() {
  const minecraftDir = paths.minecraftDir();
  const mode = launchMode();
  const profile = selectedOrNull();
  const usable = profile && !profile.unavailable ? profile : null;

  return {
    appVersion: app.getVersion(),
    // 버전과 로더는 고른 프로필을 따른다 (바닐라면 로더 버전 없음, 옵티파인이면 판 이름).
    minecraftVersion: usable ? usable.minecraft : null,
    loaderVersion: loaderVersionOf(usable),
    platform: process.platform,
    // PC 의 경로(공식 런처 폴더, 프로필 폴더)는 화면에 넘기지 않는다. 화면은 프로필을 id 로만 가리킨다.
    status: await installStatus(minecraftDir, usable, mode),
    settings: settings.publicView(),
    releasesUrl: RELEASES_URL,
    launch: { mode, directSupported },
    profile: profile ? await profileView(profile, { childDir: game ? game.dir : null }) : null,
    profiles: profilesBroken ? [] : await profileViews(),
    versions: VERSION_CHOICES,
    totalMemoryGb: Math.round(os.totalmem() / 1024 ** 3),
    // 알림으로도 바뀌는 값은 맨 끝에 읽는다. 위에서 기다리는 사이에 새 버전을 다 받거나 로그인이 만료되거나 게임이 꺼지면
    // 'update'·'account'·'game' 알림이 먼저 가는데, 이 답이 옛 값으로 그것을 덮지 않게 한다 (화면은 답의 update 로 업데이트 알림을 다시 그린다).
    update: { ...updates.state, seq: updateSeq },
    account: account.publicView(),
    game: { running: Boolean(game) },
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
    setTaskbarProgress(-1);
  }
}

/**
 * 공식 런처로 실행하는 프로필을 준비한다 (플레이, 설치 복구). 공식 런처의 "Cafeteria" 항목을 그 프로필(폴더, 버전, 로더, Java)로 다시 쓴다.
 */
function install(profile, scope, repair) {
  return installer.ensureInstalled({
    minecraftDir: paths.minecraftDir(),
    dataDir: paths.dataDir(),
    profile: launchProfile(profile),
    resourcesDir,
    launchOptions: settings.profileOptions(),
    modManager: modManagerFor(profile),
    repair,
    onProgress: (progress) => sendProgress(scope, progress),
    onPerformanceMods: reportPerformanceMods,
  });
}

/** 성능 모드(performance-mods.js)를 넣거나 끄고 켰으면, 또는 받거나 바꾸지 못했으면 화면에 알린다. 런처의 것이 된 모드는 보관해 둔 업데이트 정보에서 뺀다. */
function reportPerformanceMods(result) {
  forgetModUpdates(result.replaced.map(({ fileName }) => ({ from: fileName })));

  if (Object.values(result).some((names) => names.length > 0)) {
    send('performance-mods', result);
  }

  // 새 판으로 바꾼 것처럼 알리지 않는 일로도 내 모드의 파일 이름이 바뀐다.
  send('mods-updated');
}

/** 바로 실행에 쓰는 값. 플레이와 설치 복구가 같이 쓴다. */
function directOptions(profile, scope) {
  return {
    profile: launchProfile(profile),
    dataDir: paths.dataDir(),
    seedDir: paths.minecraftDir(),
    resourcesDir,
    modManager: modManagerFor(profile),
    onProgress: (progress) => sendProgress(scope, progress),
    onPerformanceMods: reportPerformanceMods,
  };
}

/**
 * 옵티파인 프로필인데 받아 둔 옵티파인 파일이 없거나 표와 다르면 OPTIFINE_MISSING (정식판이 없는 버전이면 OPTIFINE_UNSUPPORTED).
 * 플레이·설치 복구가 게임 파일을 받기 시작하기 전에 부른다.
 */
async function assertOptiFineReceived(profile) {
  if (profile.loader === 'optifine') {
    await optiFine.assertReceived(paths.dataDir(), profile.minecraft);
  }
}

/**
 * 그 프로필을 마지막으로 플레이한 때를 적고 화면에 알린다 (프로필 탭의 마지막 플레이, 설정 가져오기 창의 기본 원본이 바뀐다).
 * 적지 못해도 게임은 이미 켜졌으므로 로그(오류 코드)만 남긴다.
 */
async function markPlayed(profile) {
  try {
    await store.touchPlayed(profile.id);
    send('profiles-changed');
  } catch (error) {
    console.error('[game:play] 마지막 플레이 시각을 적지 못했습니다', error.code || error.name);
  }
}

/**
 * Cafeteria 모드에 같은 기능이 들어 있는 모드가 켜져 있으면 꺼 둔다. 함께 켜지면 기능이 겹치기 때문에 플레이할 때마다 먼저 확인한다.
 * Cafeteria 모드가 들어가는 프로필에서만 부른다.
 *
 * @returns {Promise<string[]>} 꺼 둔 모드의 이름 (이름이 없는 모드는 파일 이름)
 */
async function disableSupersededMods(profile) {
  const manager = modManagerFor(profile);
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
      throw new LauncherError('SETTINGS_UNSAVED', '설정 창에 저장하지 않은 변경 사항이 있습니다. 저장하거나 변경을 취소한 뒤에 다시 눌러 주세요.');
    }

    // 고른 프로필을 한 번 읽어 끝까지 쓴다. 준비하는 동안 다른 프로필을 고르거나 이 프로필이 지워져도 이 프로필로 켠다.
    const profile = assertAvailable(selectedProfile());
    // 옛 게임 폴더를 옮기는 일이 끝나지 않았으면 켜지 않는다 (그대로 켜면 게임이 빠진 항목을 옛 폴더에 새로 만들어 데이터가 갈라진다).
    await assertMigrationFinished(store, paths.defaultGameDir(), 'play');
    await assertOptiFineReceived(profile);
    // 같은 기능이 든 모드(FastPack 등)는 Cafeteria 모드가 들어가는 프로필에서만, 그 모드를 켜 두었을 때만 꺼 둔다 (disableSuperseded).
    const superseded = profileHasCafeteria(profile) ? await disableSupersededMods(profile) : [];

    if (launchMode() === 'direct') {
      if (game) {
        throw new LauncherError('ALREADY_RUNNING', '게임이 이미 실행 중입니다.');
      }

      const child = await playDirect({ ...directOptions(profile, 'play'), account, launcherVersion: app.getVersion(), options: settings.profileOptions() });
      trackGame(child, profile);
      await markPlayed(profile);

      if (settings.get('closeOnLaunch')) {
        // 게임이 곧바로 꺼지면(설정 오류 등) 런처를 남겨서 알 수 있게 한다.
        setTimeout(() => {
          if (game && game.child === child) {
            app.quit();
          }
        }, 8000);
      }

      return { launched: true, mode: 'direct', superseded };
    }

    // 공식 런처가 떠 있는 동안에는 프로필 파일을 바꿔도 반영되지 않을 수 있어서 미리 확인해 둔다.
    const wasRunning = await isOfficialLauncherRunning();
    await install(profile, 'play', false);
    const result = await launchOfficialLauncher({ customPath: settings.get('launcherPath') });

    if (result.launched) {
      officialLaunched = true;
      await markPlayed(profile);
    }

    if (result.launched && settings.get('closeOnLaunch')) {
      setTimeout(() => app.quit(), 1500);
    }

    return { launched: result.launched, wasRunning, mode: 'official', superseded };
  });
}

/** 직접 고른 jar 파일을 그 프로필에 추가한다. 같은 모드의 예전 파일이 교체됐으면 그 파일의 업데이트 정보도 지운다. */
async function addLocalMods(profile, filePaths) {
  const result = await modManagerFor(profile).addLocalFiles(filePaths);

  for (const fileName of [...result.added, ...result.replaced.map((entry) => entry.old)]) {
    forgetModUpdate(fileName);
  }

  return result;
}

/** 모드 사이트에 묻는 함수. 찾기와 파일 고르기 모두 그 Minecraft 버전(고른 프로필의 버전)용만 받는다. */
function sourceApi(source, minecraft) {
  if (source === 'modrinth') {
    return {
      search: (query, page) => modrinth.search(query, { ...page, minecraft }),
      resolveFile: (id) => modrinth.resolveFile(id, { minecraft }),
    };
  }

  if (source === 'curseforge') {
    const key = settings.curseforgeKey();
    return {
      search: (query, page) => curseforge.search(query, { ...page, minecraft }, key),
      resolveFile: (id) => curseforge.resolveFile(id, key, { minecraft }),
    };
  }

  throw new LauncherError('BAD_SOURCE', '알 수 없는 모드 사이트입니다.');
}

/** 프로필이 바뀌었을 때(다른 프로필을 고름, 고른 프로필을 지움, 고른 프로필의 로더를 바꿈) 예전 프로필 기준으로 들고 있던 것을 버린다. */
async function selectionChanged() {
  clearModUpdates();
  await profileImport.cancel();
}

/**
 * 시작할 때 프로필 저장소를 열고, 2.0.0 으로 처음 켰으면 옛 게임 폴더를 첫 프로필로 옮긴다. 무엇이 실패해도 런처는 뜬다:
 * 오류 코드만 로그에 남기고(파일 시스템 오류의 메시지에는 경로가 들어 있다) 사용자에게는 창이 뜬 뒤 한국어로 알린다 (startupNotices).
 */
async function openProfiles() {
  store = new ProfileStore({ root: paths.profilesRoot(), trash: (dir) => shell.trashItem(dir), isProfileRunning });

  try {
    await store.load();
  } catch (error) {
    // 읽지 못한 목록 위에 새 목록을 쓰지 않도록 옮기기도 하지 않고 프로필을 쓰는 일을 모두 멈춘다.
    profilesBroken = errorCode(error);
    console.error('[profiles] 프로필 목록을 읽지 못했습니다', profilesBroken);
    startupNotices.push(`프로필 목록을 읽지 못해 프로필을 쓰는 기능을 멈춰 두었습니다. 런처를 다시 켜 주세요. (오류 코드: ${profilesBroken})`);
    return;
  }

  let outcome;

  try {
    // 게임이 켜져 있는지는 옮기기가 옛 폴더의 게임 실행 표지로 본다 (isLegacyRunning 의 기본값).
    // 다 옮기면 공식 런처의 Cafeteria 프로필이 옛 폴더를 가리킬 때 새 폴더로 바꾼다 (공식 런처로 여는 방식. 바꾸지 못하면 로그만 남긴다).
    outcome = await migrateIfNeeded({
      store,
      gameRoot: paths.defaultGameDir(),
      legacyGameDir: settings.get('gameDir'),
      legacyJavaPath: settings.get('javaPath'),
      onMoved: async (dir) => { await installer.repointProfile(paths.minecraftDir(), paths.defaultGameDir(), dir); },
    });
  } catch (error) {
    const code = errorCode(error);
    console.error('[profiles] 옛 게임 폴더를 옮기다가 오류가 났습니다', code);

    // 프로필이 하나도 없으면 새 프로필도 만들지 못하게 한다. 프로필이 생기면 다음 실행이 옛 폴더를 옮기지 않는다.
    if (store.isEmpty()) {
      profilesBroken = code;
    }

    startupNotices.push(`옛 게임 폴더를 프로필 폴더로 옮기다가 오류가 나서 멈췄습니다. 다음에 런처를 켤 때 다시 시도합니다. (오류 코드: ${code})`);
    return;
  }

  startupNotices.push(...migrationNotices(outcome));
}

/** 시작할 때 모아 둔 알림을 런처 창에 한 번 보여 준다. */
function showStartupNotices() {
  const message = startupNotices.splice(0).join('\n\n');

  if (message) {
    dialog.showMessageBox(window, { type: 'warning', title: 'Cafeteria', message }).catch(() => {});
  }
}

/** 로그에 남길 오류 코드. 파일 시스템 오류의 메시지는 경로가 들어 있어서 남기지 않는다. */
function errorCode(error) {
  return (error && (error.code || error.name)) || 'ERROR';
}

/** https 이고 EXTERNAL_HOSTS 에 있는 주소만 기본 브라우저로 연다. 아니면 UNTRUSTED_URL. */
async function openTrustedUrl(url) {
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
}

function registerHandlers() {
  handle('state:get', currentState);
  handle('game:play', play);

  // 설치 복구는 고른 프로필을 복구한다.
  handle('game:repair', () =>
    exclusive(async () => {
      const profile = assertAvailable(selectedProfile());
      await assertOptiFineReceived(profile);

      if (launchMode() !== 'direct') {
        return install(profile, 'repair', true);
      }

      // 실행 중인 게임이 쓰고 있는 파일을 바꾸지 않는다. 게임 파일은 모든 프로필이 같이 쓰므로 어느 프로필이든 켜져 있으면 거절한다.
      if (await isGameRunning()) {
        throw new LauncherError('GAME_RUNNING', '게임이 실행 중일 때는 설치를 복구할 수 없습니다. 게임을 끈 뒤 다시 시도해 주세요.');
      }

      return repairDirect(directOptions(profile, 'repair'));
    }),
  );
  handle('game:removeProfile', () => exclusive(() => installer.removeProfile(paths.minecraftDir())));

  // 로그 폴더는 고른 프로필의 것 (프로필 폴더 열기는 profiles:openFolder). 파일 시스템 오류의 문구에는 경로가 들어 있다 (withoutPaths).
  handle('game:openLogs', async () => {
    const directory = path.join(assertAvailable(selectedProfile()).dir, 'logs');

    await withoutPaths('FOLDER_OPEN_FAILED', '로그 폴더를 열지 못했습니다.', async () => {
      await fsp.mkdir(directory, { recursive: true });
      await shell.openPath(directory);
    });
  });

  // 런처 폴더: 프로필(profiles/)과 게임 파일이 있는 폴더. 경로는 메인이 정하고 화면에서 받지 않는다.
  handle('launcher:openFolder', async () => {
    const directory = paths.defaultGameDir();

    await withoutPaths('FOLDER_OPEN_FAILED', '런처 폴더를 열지 못했습니다.', async () => {
      await fsp.mkdir(directory, { recursive: true });
      await shell.openPath(directory);
    });
  });

  // 모드는 고른 프로필의 mods 폴더 (지우기만 화면이 보던 프로필). 보기·지우기·폴더 열기는 바닐라 프로필에서도 되고, 받거나 켜는 일은 바닐라면 거절한다 (moddedProfile).
  handle('mods:list', async () => {
    const manager = modManagerFor(assertAvailable(selectedProfile()));
    const mods = await manager.list();
    identifyModsInBackground(manager);
    return mods;
  });

  handle('mods:addDialog', async () => {
    const profile = moddedProfile();
    const result = await dialog.showOpenDialog(senderWindow(), {
      title: '추가할 모드 파일 선택',
      filters: [{ name: 'Minecraft 모드 (*.jar)', extensions: ['jar'] }],
      properties: ['openFile', 'multiSelections'],
    });

    return result.canceled ? { added: [], rejected: [], replaced: [] } : addLocalMods(profile, result.filePaths);
  });

  handle('mods:addPaths', (filePaths) => {
    if (!Array.isArray(filePaths) || filePaths.length > MAX_DROPPED_FILES || filePaths.some((file) => typeof file !== 'string')) {
      throw new LauncherError('BAD_REQUEST', '추가할 파일 목록이 올바르지 않습니다.');
    }

    return addLocalMods(moddedProfile(), filePaths);
  });

  handle('mods:setEnabled', async (fileName, enabled) => {
    const profile = moddedProfile();
    const manager = modManagerFor(profile);
    const renamed = await manager.setEnabled(fileName, Boolean(enabled), { isGameRunning: () => isProfileRunning(profile) });
    await followNeeds(manager);
    forgetModUpdate(fileName, renamed);
    return renamed;
  });

  handle('mods:setEnabledMany', async (fileNames, enabled) => {
    if (!Array.isArray(fileNames)) {
      throw new LauncherError('BAD_REQUEST', '바꿀 모드 목록이 올바르지 않습니다.');
    }

    const manager = modManagerFor(moddedProfile());
    const result = await manager.setEnabledMany(fileNames, Boolean(enabled));
    await followNeeds(manager);
    forgetModUpdates(result.changed);
    return result;
  });

  // 화면이 확인을 받는 동안 설정 창에서 다른 프로필을 선택할 수 있어서, 선택한 프로필이 아니라 화면이 보던 프로필의 파일을 지운다.
  handle('mods:remove', async (profileId, fileName) => {
    await modManagerFor(assertAvailable(requestedProfile(profileId))).remove(fileName);
    forgetModUpdate(fileName);
  });

  handle('mods:getUpdates', publicModUpdates);
  handle('mods:checkUpdates', refreshModUpdates);
  handle('mods:update', (fileName) => exclusive(() => updateOneMod(moddedProfile(), fileName)));
  handle('mods:updateAll', () =>
    exclusive(async () => {
      const profile = moddedProfile();
      const updates = [...modUpdates.updates];
      const updated = [];
      const failed = [];
      const installed = [];
      const warnings = [];

      // 하나가 실패해도 나머지는 계속 진행하고, 무엇이 실패했는지 알려 준다.
      for (const [index, update] of updates.entries()) {
        sendProgress('update-all', { message: `${index + 1}/${updates.length} 업데이트 중`, fraction: index / updates.length });

        try {
          const result = await updateOneMod(profile, update.fileName);
          updated.push(`${result.name} ${result.version}`.trim());
          installed.push(...result.installed);
          warnings.push(...result.warnings);
        } catch (error) {
          failed.push(`${update.name}: ${error.message}`);
        }
      }

      return { updated, failed, installed, warnings };
    }),
  );

  handle('mods:openFolder', async () => {
    const directory = modManagerFor(assertAvailable(selectedProfile())).modsDir;

    await withoutPaths('FOLDER_OPEN_FAILED', '모드 폴더를 열지 못했습니다.', async () => {
      await fsp.mkdir(directory, { recursive: true });
      await shell.openPath(directory);
    });
  });

  // 모드 찾기·설치는 고른 프로필의 버전용 파일만 묻는다.
  handle('browse:search', async (source, query, page) => {
    const profile = moddedProfile();
    const api = sourceApi(source, profile.minecraft);
    const offset = Math.max(0, Math.floor(Number(page) || 0)) * SEARCH_PAGE_SIZE;
    const result = await api.search(String(query || '').trim().slice(0, 100), { offset, limit: SEARCH_PAGE_SIZE });
    const installed = await modManagerFor(profile).installedProjects(source);

    return {
      total: result.total,
      pageSize: SEARCH_PAGE_SIZE,
      items: result.items.map((item) => ({ ...item, installed: installed.has(item.id), builtin: isBuiltinProject(source, item.id) })),
    };
  });

  // 찾은 목록의 [설치] 를 다시 맞출 때: 고른 프로필에 설치한 그 사이트의 프로젝트 번호들.
  handle('browse:installed', async (source) => [...(await modManagerFor(moddedProfile()).installedProjects(source))]);

  // 요청을 받은 때 고른 프로필에 넣는다. 받는 동안 다른 프로필을 고를 수 있어서 어느 프로필에 넣었는지(id, 이름)도 돌려준다 (화면의 알림).
  handle('browse:install', async (source, projectId) => {
    const profile = moddedProfile();
    const api = sourceApi(source, profile.minecraft);

    if (typeof projectId !== 'string' || !/^[\w-]{1,64}$/.test(projectId)) {
      throw new LauncherError('BAD_REQUEST', '모드 정보가 올바르지 않습니다.');
    }

    const result = await installMod({
      source,
      projectId,
      resolveFile: api.resolveFile,
      modManager: modManagerFor(profile),
      onProgress: (progress) => sendProgress(`install:${source}:${projectId}`, progress),
    });
    return { ...result, profile: { id: profile.id, name: profile.name } };
  });

  // 스크린샷 창의 홈: 프로필마다 스크린샷 장 수와 가장 최근 1장의 썸네일 (프로필 순서).
  handle('screenshots:folders', () => screenshots.listFolders(readyStore().list(), thumbnails));

  // 스크린샷: 화면은 프로필 id 와 파일 이름만 보낸다. 여기서 id 로 프로필을 찾고(지운 프로필이면 NO_PROFILE) 이름을 검사한 뒤에만
  // 읽거나 끌어 준다 (screenshots.js 의 resolveScreenshot). 썸네일은 만드는 데 시간이 걸려서 목록에 넣지 않고 칸마다 따로 준다.
  handle('screenshots:list', async (request) => {
    const { profileId, offset, order } = fields(request);
    const { total, items } = await screenshots.listScreenshots(screenshotsDirFor(profileId), { offset, order: order === 'oldest' ? 'oldest' : 'newest' });
    return { total, pageSize: screenshots.SCREENSHOT_PAGE_SIZE, items: items.map(({ name, size, modified }) => ({ name, size, modified })) };
  });

  handle('screenshots:thumbnail', (request) => {
    const { profileId, name } = fields(request);
    return thumbnails(screenshots.resolveScreenshot(screenshotsDirFor(profileId), name));
  });

  handle('screenshots:view', async (request) => {
    const { profileId, name } = fields(request);
    const file = screenshots.resolveScreenshot(screenshotsDirFor(profileId), name);
    return screenshots.readPreview(file, MAX_PREVIEW_BYTES);
  });

  // 그림을 클립보드에 넣는다 (메신저에 붙여 넣을 수 있게).
  handle('screenshots:copy', async (request) => {
    const { profileId, name } = fields(request);
    const image = nativeImage.createFromPath(screenshots.resolveScreenshot(screenshotsDirFor(profileId), name));

    if (image.isEmpty()) {
      throw new LauncherError('SCREENSHOT_READ_FAILED', '스크린샷을 읽지 못했습니다.');
    }

    await clipboard.write([new ClipboardItem({ 'image/png': new Blob([image.toPNG()], { type: 'image/png' }) })]);
  });

  // 스크린샷 지우기: 바로 지우지 않고 휴지통으로 옮긴다 (실수로 지워도 되살릴 수 있게). 이름 검사는 다른 요청과 같다.
  handle('screenshots:delete', async (request) => {
    const { profileId, name } = fields(request);
    const file = screenshots.resolveScreenshot(screenshotsDirFor(profileId), name);

    await withoutPaths('SCREENSHOT_TRASH_FAILED', '스크린샷을 휴지통으로 옮기지 못했습니다.', () => shell.trashItem(file));
  });

  handle('screenshots:deleteMany', (request) => {
    const { profileId, names } = fields(request);
    return screenshots.deleteScreenshots(screenshotsDirFor(profileId), names, (file) => shell.trashItem(file));
  });

  // profileId 가 null 이면(스크린샷 창의 홈) 프로필 폴더들이 든 profiles 폴더를 연다.
  handle('screenshots:openFolder', async (request) => {
    const { profileId } = fields(request);
    const directory = profileId === null ? paths.profilesRoot() : screenshotsDirFor(profileId);
    await withoutPaths('FOLDER_OPEN_FAILED', '스크린샷 폴더를 열지 못했습니다.', () => fsp.mkdir(directory, { recursive: true }));
    await shell.openPath(directory);
  });

  // 다른 클라이언트(기본 마인크래프트, 루나)의 설정은 고른 프로필로 가져온다.
  handle('import:find', () => importer.findSources({ gameDir: assertAvailable(selectedProfile()).dir }));

  handle('import:chooseFolder', async () => {
    const result = await dialog.showOpenDialog(senderWindow(), {
      title: '설정을 가져올 게임 폴더 선택 (options.txt 나 config 폴더가 들어 있는 곳)',
      properties: ['openDirectory'],
    });

    return result.canceled ? null : importer.describeSource(result.filePaths[0], '직접 선택한 폴더');
  });

  handle('import:run', (sourceDirectory, itemIds, overwrite) =>
    exclusive(async () => {
      const profile = assertAvailable(selectedProfile());

      // 그 프로필의 게임이 켜져 있으면 거절한다 (게임을 끌 때 options.txt 를 다시 써서 가져온 것이 사라진다).
      return importer.importItems({
        sourceDirectory,
        itemIds,
        gameDir: profile.dir,
        targetMinecraft: profile.minecraft,
        isGameRunning: () => isProfileRunning(profile),
        overwrite: Boolean(overwrite),
      });
    }));

  // 순서와 검사는 client-settings.js 의 exportFlow, importFlow 에 있다. 여기서는 대화상자만 댄다.
  // 고른 프로필의 Cafeteria 설정을 쓴다. Cafeteria 모드가 없는 프로필이면 거절한다 (cafeteriaProfile).
  handle('clientSettings:export', () =>
    exportFlow({
      gameDir: cafeteriaProfile().dir,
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

  // 매크로 안내(Cafeteria 설정 내보내기, 모드팩 내보내기)를 보일지. 화면은 프로필을 id 로만 가리키고, 읽는 파일은 그 프로필 폴더의
  // config/cafeteria.json 하나다. 프로필이 없거나 폴더를 찾을 수 없거나 읽지 못하면 false (안내만 빠진다. 던지지 않는다).
  handle('clientSettings:hasMacros', async (id) => {
    let profile;

    try {
      profile = requestedProfile(id);
    } catch {
      return false;
    }

    return !profile.unavailable && hasMacroText(profile.dir);
  });

  handle('clientSettings:import', () => {
    const profile = cafeteriaProfile();

    // 그 프로필의 게임이 켜져 있으면 거절한다 (게임을 끌 때 설정 파일을 다시 써서 가져온 것이 사라진다).
    return importFlow({
      gameDir: profile.dir,
      isGameRunning: () => isProfileRunning(profile),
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
          detail: '지금 설정을 덮어씁니다. 지금 설정은 백업됩니다. 프로필의 [⋯] → 이전 설정으로 되돌리기에서 되돌릴 수 있습니다.',
        });

        return answer.response === 0;
      },
    });
  });

  // 모드 묶음(.cafeteria-profile) 내보내기·가져오기. 순서와 검사는 profile-flow.js 에 있다. 여기서는 대화상자를 대고, 적용한 뒤 화면에 알린다.
  // 고른 프로필의 모드와 버전을 쓴다. 바닐라 프로필이면 대화상자를 띄우기 전에 거절한다 (moddedProfile).
  handle('profile:export', async (name, includeSettings) => {
    const profile = moddedProfile();

    return profileFlow.exportFlow({
      name,
      includeSettings,
      exclusive,
      modManager: modManagerFor(profile),
      gameDir: profile.dir,
      appVersion: app.getVersion(),
      identifyFiles: modrinth.identifyFiles,
      minecraft: profile.minecraft,
      cafeteria: await modManagerFor(profile).cafeteriaActive(),
      chooseFile: async (suggestedName) => {
        const result = await dialog.showSaveDialog(senderWindow(), {
          title: '모드팩 내보내기',
          defaultPath: suggestedName,
          filters: [{ name: 'Cafeteria 모드팩', extensions: [PROFILE_EXTENSION] }],
        });

        return result.canceled ? null : result.filePath;
      },
    });
  });

  // 받은 파일의 확장자가 바뀌어(브라우저·메신저가 이름을 고침) 모드팩 필터에 안 보이는 경우가 있어서 "모든 파일"도 고를 수 있게 한다.
  // 어떤 파일을 골라도 inspectProfile 이 내용을 검사한다.
  handle('profile:choose', () => {
    moddedProfile();

    return profileImport.choose(async () => {
      const result = await dialog.showOpenDialog(senderWindow(), {
        title: '가져올 모드팩 파일 선택',
        filters: [
          { name: 'Cafeteria 모드팩', extensions: [PROFILE_EXTENSION] },
          { name: '모든 파일 (*.*)', extensions: ['*'] },
        ],
        properties: ['openFile'],
      });

      return result.canceled ? null : result.filePaths[0];
    });
  });

  // 창에 끌어다 놓은 모드 묶음. 화면은 파일 내용만 보내고(경로는 보내지 않는다), 그 뒤는 대화상자로 고른 것과 같다.
  handle('profile:chooseData', (data) => {
    moddedProfile();
    return profileImport.chooseData(data);
  });

  // 모드 묶음을 적용하는 동안 다른 모드 작업(켜기·끄기, 삭제, 추가, 설치)이 끼어들면 안 된다. exclusive 는 플레이, 복구, 모드 업데이트만 막는다.
  // 나머지는 화면이 막는다: 적용하는 동안 가져오기 창이 showModal() 로 떠 있어서 그 뒤의 화면을 누를 수 없다.
  // 그 프로필의 게임이 켜져 있으면 거절한다 (profileImport 의 isGameRunning).
  handle('profile:apply', async (disableOthers, applySettings) => {
    moddedProfile();
    const result = await profileImport.apply(disableOthers, applySettings);

    // 모드 파일이 여럿 바뀌었다. 보관해 둔 업데이트 목록은 예전 파일 기준이므로 버리고, 런처를 켤 때처럼 다시 확인해 둔다.
    clearModUpdates();
    refreshModUpdatesInBackground();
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
    let login;

    try {
      login = await openLoginWindow({ parent: window });
    } finally {
      loggingIn = false;
    }

    return account.completeLogin(login);
  });
  handle('account:select', async (id) => {
    // 준비하던 게임은 누른 때의 계정으로 켜진다. 그 사이에 화면의 계정이 바뀌면 어느 계정으로 켜지는지 알 수 없다.
    if (playing) {
      throw new LauncherError('BUSY', '이미 준비하고 있습니다. 잠시만 기다려 주세요.');
    }

    const view = await account.select(id);
    refreshLoginInBackground();
    return view;
  });
  handle('account:logout', async (id) => {
    const view = await account.logout(id);
    refreshLoginInBackground();
    return view;
  });

  handle('update:check', async () => ({ ...(await updates.check(true)), seq: updateSeq }));
  // 설정 창에 저장하지 않은 변경 사항이 있으면 설치하지 않는다. 설치 프로그램이 런처를 닫으면 그 변경 사항을 잃는다.
  handle('update:install', () => {
    if (unsavedSettings.active()) {
      pageWindows.open('settings');
      throw new LauncherError('SETTINGS_UNSAVED', '설정 창에 저장하지 않은 변경 사항이 있습니다. 저장하거나 변경을 취소한 뒤에 다시 눌러 주세요.');
    }

    return updates.install();
  });

  handle('app:patchNotes', () => loadPatchNotes());

  // 게임 폴더와 Java 경로는 프로필마다 정하므로 설정 저장으로는 바뀌지 않는다 (settings.js 의 update).
  handle('settings:update', async (partial) => {
    const view = await settings.update(partial);

    // 설정 창에서 저장하면 런처 창(플레이 방식, 모드 목록)과 스크린샷 창이 따라 바뀐다.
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

  // 프로필. 화면은 프로필을 id 로만 가리킨다: 메인이 id 로 저장소에서 찾고(requestedProfile) 폴더 경로는 화면에서 받지 않는다.
  // 프로필이 바뀌면 런처 창과 스크린샷·설정 창에 profiles-changed 를 알린다 (화면은 상태나 목록을 다시 묻는다).
  // 저장소의 파일 시스템 오류는 경로가 든 메시지 대신 코드만 남긴다 (withoutPaths).
  const saveProfile = (task) => withoutPaths('PROFILE_SAVE_FAILED', '프로필을 저장하지 못했습니다. 잠시 뒤 다시 시도해 주세요.', task);
  const viewOf = (profile) => profileView(profile, { childDir: game ? game.dir : null });

  handle('profiles:create', async (request) => {
    const { name, minecraft, loader } = fields(request);
    const profile = await saveProfile(() => readyStore().create({ name, minecraft, loader }));
    send('profiles-changed');
    return viewOf(profile);
  });

  // 이름과 로더만 바꾼다 (버전은 바꿀 수 없다). Java 경로는 화면에서 받지 않는다: profiles:chooseJava 에서 메인이 대화상자로 고른다.
  // 로더를 오갈 때 조작키를 지키는 일은 실행할 때 한다 (installer.js·play-direct.js 의 prepareLoaderSwitch).
  // 로더를 바꾸면 그 프로필이 모드를 쓰는지가 달라진다. 플레이 준비나 모드 묶음 적용이 고른 프로필을 쓰는 동안에는 바꾸지 않도록 exclusive 로 돌린다.
  handle('profiles:update', (id, changes) => {
    const before = requestedProfile(id);
    const { name, loader } = fields(changes);
    const update = async () => {
      const profile = await saveProfile(() => readyStore().update(before.id, { name, loader }));
      const selected = selectedOrNull();

      // 고른 프로필의 로더가 바뀌면 예전 로더 기준으로 들고 있던 것을 버린다.
      if (profile.loader !== before.loader && selected && selected.id === profile.id) {
        await selectionChanged();
      }

      send('profiles-changed');
      return viewOf(profile);
    };

    return loader !== undefined && loader !== before.loader ? exclusive(update) : update();
  });

  handle('profiles:chooseJava', async (id) => {
    const target = assertAvailable(requestedProfile(id));
    const result = await dialog.showOpenDialog(senderWindow(), {
      title: 'Java 실행 파일 선택 (javaw.exe 또는 java)',
      filters: process.platform === 'win32' ? [{ name: 'Java 실행 파일 (javaw.exe, java.exe)', extensions: ['exe'] }] : [],
      properties: ['openFile'],
    });

    if (result.canceled) {
      return null;
    }

    const profile = await saveProfile(() => readyStore().update(target.id, { javaPath: result.filePaths[0] }));
    send('profiles-changed');
    return viewOf(profile);
  });

  // Java 경로를 비운다 (그 버전의 Java 를 런처가 알아서 쓴다).
  handle('profiles:clearJava', async (id) => {
    const target = requestedProfile(id);
    const profile = await saveProfile(() => readyStore().update(target.id, { javaPath: '' }));
    send('profiles-changed');
    return viewOf(profile);
  });

  // 플레이 준비, 설치 복구, 모드 묶음 적용은 고른 프로필을 쓴다. 그것들이 도는 동안에는 다른 프로필을 고르지 않도록 고르기도 exclusive 로 돌린다
  // (모드 묶음 적용이 도중에 다른 프로필의 게임을 확인하거나, 고른 것을 잊는 selectionChanged 가 적용 중인 임시 파일을 지우지 않게).
  // 화면에 돌려줄 상태는 잠금을 푼 뒤에 만든다. 설치 상태를 읽는 동안 플레이가 "이미 준비하고 있습니다" 로 거절되지 않게.
  handle('profiles:select', async (id) => {
    await exclusive(async () => {
      const target = requestedProfile(id);
      const before = selectedOrNull();
      await saveProfile(() => readyStore().select(target.id));

      if (!before || before.id !== target.id) {
        await selectionChanged();
      }

      send('profiles-changed');
    });

    return currentState();
  });

  // 화면이 확인을 받은 뒤 부른다. 그 프로필의 게임이 켜져 있으면 저장소가 거절한다 (isProfileRunning). 다른 작업(플레이 준비, 모드 묶음 적용,
  // 설정 가져오기)이 그 폴더를 쓰는 동안 지우지 않도록 exclusive 로 돌린다. 고른 프로필을 지우면 저장소가 첫 프로필을 고른다.
  // 옛 게임 폴더를 옮기는 일이 끝나지 않았으면 플레이처럼 거절한다 (옮기던 폴더가 프로필로 읽혔으면 옮긴 데이터가 휴지통으로 간다).
  handle('profiles:remove', (id) =>
    exclusive(async () => {
      const target = requestedProfile(id);
      await assertMigrationFinished(readyStore(), paths.defaultGameDir(), 'remove');
      const before = selectedOrNull();
      await withoutPaths('PROFILE_REMOVE_FAILED', '프로필을 삭제하지 못했습니다. 그 폴더의 파일을 쓰는 프로그램을 닫고 다시 시도해 주세요.', () =>
        readyStore().remove(target.id),
      );
      const selected = selectedOrNull();

      if (before && (!selected || selected.id !== before.id)) {
        await selectionChanged();
      }

      send('profiles-changed');
      return { profiles: await profileViews(), selected: selected ? selected.id : null };
    }),
  );

  handle('profiles:openFolder', async (id) => {
    const directory = assertAvailable(requestedProfile(id)).dir;

    await withoutPaths('FOLDER_OPEN_FAILED', '프로필 폴더를 열지 못했습니다.', async () => {
      await fsp.mkdir(directory, { recursive: true });
      await shell.openPath(directory);
    });
  });

  // 프로필 → 프로필 클라이언트 설정 가져오기 (profile-settings-import.js). 원본 후보는 받는 쪽과 폴더를 읽을 수 없는 프로필을 뺀 것이고,
  // 각자 가진 설정(parts)과 마지막 플레이 시각(화면이 기본 원본을 고를 때 쓴다)을 함께 준다.
  handle('profiles:settingsSources', async (targetId) => {
    const target = assertAvailable(requestedProfile(targetId));
    const sources = [];
    const withCafeteria = await targetHasCafeteria(target);
    // 받는 쪽이 새 프로필인지는 창을 열 때 다시 본다 (화면의 프로필 목록은 그동안 달라졌을 수 있다). 새 프로필일 때만 보내는 쪽을 미리 고른다.
    const targetFresh = await isFresh(target.dir);

    for (const profile of readyStore().list()) {
      if (profile.id !== target.id && !profile.unavailable) {
        const { id, name, minecraft, loader, lastPlayedAt } = profile;
        const parts = await availableParts(profile.dir);
        // 모드는 양쪽이 Fabric 일 때만 센다 (그 밖에는 jar 를 읽지 않는다). 읽지 못하면 그 원본만 모드 없음으로 본다.
        parts.mods = false;
        if (profile.loader === 'fabric' && target.loader === 'fabric') {
          try {
            parts.mods = await hasMovableMods(modManagerFor(profile), { targetHasCafeteria: withCafeteria });
          } catch {
            // 이 원본만 모드 항목을 끈다.
          }
        }
        sources.push({ id, name, minecraft, loader, lastPlayedAt, parts, cafeteria: profileHasCafeteria(profile) });
      }
    }

    return { sources, targetFresh };
  });

  // 받는 쪽 게임이 켜져 있으면 거절한다 (받는 쪽 프로필만 본다. 원본 쪽은 켜져 있어도 마지막으로 저장된 것을 읽는다).
  handle('profiles:importSettings', (request) =>
    exclusive(async () => {
      const { targetId, sourceId, parts } = fields(request);
      const target = requestedProfile(targetId);
      const source = requestedProfile(sourceId);
      const result = await importSettings({
        source,
        target,
        parts,
        isTargetRunning: () => isProfileRunning(target),
        mods: {
          sourceManager: modManagerFor(source),
          targetManager: modManagerFor(target),
          targetHasCafeteria: await targetHasCafeteria(target),
          modrinth,
          download: http.download,
          onProgress: (progress) => sendProgress('settings-import', progress),
        },
      });
      send('profiles-changed');
      if (result.mods) send('mods-updated');
      return result;
    }),
  );

  // 설정 되돌리기 (settings-backups.js). 프로필도 백업도 id 로만 가리키고, 백업 id 는 listBackups 가 준 것만 받는다.
  handle('profiles:listBackups', async (profileId) => listBackups(assertAvailable(requestedProfile(profileId)).dir));

  // 게임이 켜져 있으면 거절한다 (다른 가져오기와 같다).
  handle('profiles:restoreBackup', (profileId, backupId) =>
    exclusive(async () => {
      const profile = assertAvailable(requestedProfile(profileId));
      await assertGameNotRunning(() => isProfileRunning(profile));
      const result = await restoreBackup(profile.dir, backupId);
      send('profiles-changed');
      return result;
    }),
  );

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

  handle('app:openExternal', openTrustedUrl);

  // 옵티파인. 런처는 옵티파인을 받지 않는다: 받는 곳을 브라우저로 열어 주고, 사용자가 받은 파일을 고르면 크기·sha1 을 확인해 받아 둔다.
  // 고른 파일의 경로는 메인만 다룬다. 셋 다 런처 창에서만 받는다 (페이지 창 목록 PAGE_CHANNELS 에 넣지 않는다).
  handle('optifine:status', () => optiFine.status(paths.dataDir()));
  handle('optifine:openDownloads', () => openTrustedUrl(OPTIFINE.downloadsPage));
  handle('optifine:chooseFile', async () => {
    const result = await dialog.showOpenDialog(senderWindow(), {
      title: '받은 옵티파인 파일 선택',
      defaultPath: app.getPath('downloads'),
      filters: [{ name: '옵티파인 (*.jar)', extensions: ['jar'] }],
      properties: ['openFile'],
    });

    if (result.canceled || result.filePaths.length === 0) {
      return { canceled: true };
    }

    sendProgress('optifine', { message: '파일을 확인하는 중...', fraction: 0 });
    return optiFine.importInstaller({ dataDir: paths.dataDir(), file: result.filePaths[0] });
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
  ipcMain.on('screenshots:drag', (event, request) => {
    if (!pageWindows.allows(event.sender, 'screenshots:drag')) {
      return;
    }

    try {
      const { profileId, name } = fields(request);
      const file = screenshots.resolveScreenshot(screenshotsDirFor(profileId), name);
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
    // 프로필 저장소와 처음 켤 때의 옮기기. 옮기기는 설정에 남은 옛 게임 폴더·Java 경로를 읽으므로 설정 다음에 한다.
    await openProfiles();
    account = await new AccountManager({ file: path.join(app.getPath('userData'), 'account.json'), vault }).load();
    // 스킨 탭을 열 때마다 공식 런처에 등록한 스킨을 가져온다 (공식 런처 폴더는 읽기만 한다).
    skins = new SkinService({ account, dir: path.join(app.getPath('userData'), 'skins'), officialDir: () => paths.minecraftDir() });
    updates = createUpdateManager();
    registerHandlers();
    createWindow();
  });

  app.on('window-all-closed', () => app.quit());
}
