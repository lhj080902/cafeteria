'use strict';

const { contextBridge, ipcRenderer, webUtils } = require('electron');

const invoke = (channel, ...args) => ipcRenderer.invoke(channel, ...args);

function subscribe(channel, callback) {
  const listener = (_event, payload) => callback(payload);
  ipcRenderer.on(channel, listener);
  return () => ipcRenderer.removeListener(channel, listener);
}

/** 화면(renderer)에서 쓸 수 있는 기능 목록. 여기 없는 것은 화면에서 호출할 수 없다. */
contextBridge.exposeInMainWorld('cafeteria', {
  getState: () => invoke('state:get'),
  play: () => invoke('game:play'),
  repair: () => invoke('game:repair'),
  /** 공식 런처에 등록한 "Cafeteria" 항목을 지운다 (프로필 폴더는 그대로). 지웠으면 true. */
  removeLauncherProfile: () => invoke('game:removeProfile'),
  openLogsFolder: () => invoke('game:openLogs'),
  /** 런처 폴더(프로필과 게임 파일이 있는 폴더)를 연다. */
  openLauncherFolder: () => invoke('launcher:openFolder'),

  /**
   * 계정은 id 로만 가리킨다. 셋 다 새 계정 상태를 돌려준다 (getState 의 account 와 같다):
   * { loggedIn: 선택한 계정을 지금 쓸 수 있는지, id, name, expired?, accounts: [{ id, name, expired }] }
   */
  /** Microsoft 로그인 창을 띄우고, 로그인한 계정을 추가해 선택한다 (있던 계정이면 다시 로그인한 것이 된다). */
  login: () => invoke('account:login'),
  selectAccount: (id) => invoke('account:select', id),
  /** 그 계정을 이 PC 에서 지운다. 선택한 계정이었으면 남은 계정을 선택한다. */
  logout: (id) => invoke('account:logout', id),

  listMods: () => invoke('mods:list'),
  addModFiles: () => invoke('mods:addDialog'),
  /** 끌어다 놓은 파일(File 객체 배열)을 mods 폴더에 추가한다. */
  addDroppedFiles: (files) => invoke('mods:addPaths', Array.from(files, (file) => webUtils.getPathForFile(file)).filter(Boolean)),
  setModEnabled: (fileName, enabled) => invoke('mods:setEnabled', fileName, enabled),
  /** 모드 여러 개를 한꺼번에 켜거나 끈다. { changed: [{ from, to }], failed: [파일 이름] } 을 돌려준다. */
  setModsEnabled: (fileNames, enabled) => invoke('mods:setEnabledMany', fileNames, enabled),
  /** 그 프로필의 모드 파일을 휴지통으로 보낸다. */
  removeMod: (profileId, fileName) => invoke('mods:remove', profileId, fileName),
  openModsFolder: () => invoke('mods:openFolder'),
  /** 마지막으로 확인해 둔 모드 업데이트 목록. */
  getModUpdates: () => invoke('mods:getUpdates'),
  /** 설치된 모드의 새 버전이 있는지 지금 확인한다. */
  checkModUpdates: () => invoke('mods:checkUpdates'),
  updateMod: (fileName) => invoke('mods:update', fileName),
  updateAllMods: () => invoke('mods:updateAll'),

  searchMods: (source, query, page) => invoke('browse:search', source, query, page),
  /** 고른 프로필에 설치한 모드들의 그 사이트 프로젝트 번호. */
  installedProjects: (source) => invoke('browse:installed', source),
  installMod: (source, projectId) => invoke('browse:install', source, projectId),

  findImportSources: () => invoke('import:find'),
  chooseImportFolder: () => invoke('import:chooseFolder'),
  runImport: (sourceDirectory, itemIds, overwrite) => invoke('import:run', sourceDirectory, itemIds, overwrite),

  /** 게임 안 Cafeteria 설정을 파일로 내보낸다. 저장할 곳을 고르지 않으면 null, 아니면 { modules }. */
  exportClientSettings: () => invoke('clientSettings:export'),
  /** 내보낸 Cafeteria 설정 파일을 골라 게임 폴더에 넣는다. 취소하면 null, 아니면 { modules, backedUp }. */
  importClientSettings: () => invoke('clientSettings:import'),
  /** 그 프로필의 Cafeteria 설정에 문구를 적은 매크로가 있는지 (true/false). 매크로 안내를 보일지 정한다. 읽지 못하면 false. */
  hasMacros: (profileId) => invoke('clientSettings:hasMacros', profileId),

  /** 켜 둔 모드 구성을 프로필 파일로 내보낸다. 저장할 곳을 고르지 않으면 null, 아니면 { mods, embedded, hasSettings }. */
  exportProfile: (name, includeSettings) => invoke('profile:export', name, includeSettings),
  /** 가져올 프로필 파일을 고르게 하고 그 안에 든 것의 요약을 돌려준다 (취소하면 null). 고른 파일은 메인 프로세스가 기억한다. */
  chooseProfile: () => invoke('profile:choose'),
  /** 끌어다 놓은 프로필 파일의 내용(Uint8Array)을 보내고 chooseProfile 과 같은 요약을 받는다. 경로는 보내지 않는다. */
  chooseDroppedProfile: (data) => invoke('profile:chooseData', data),
  /** 방금 요약을 본 프로필을 게임 폴더에 적용한다. */
  applyProfile: (disableOthers, applySettings) => invoke('profile:apply', disableOthers, applySettings),
  /** 요약을 본 프로필을 적용하지 않고 그만둔다. */
  cancelProfile: () => invoke('profile:cancel'),

  /** 스크린샷 창의 홈: 프로필마다 [{ profileId, name, minecraft, loader, total, thumbnail, unavailable, unreadable }] (프로필 순서, thumbnail 은 가장 최근 1장의 data: 주소 또는 null). */
  listScreenshotFolders: () => invoke('screenshots:folders'),
  /**
   * 아래 스크린샷 요청은 프로필 id(profileId)로 폴더를 정한다. 지운 프로필이면 NO_PROFILE. profileId 를 넘기지 않아도 NO_PROFILE.
   * 스크린샷 목록(최신순)을 offset 번째부터 한 쪽만큼 받는다: { total, pageSize, items: [{ name, size, modified }] }.
   */
  listScreenshots: (offset, order, profileId) => invoke('screenshots:list', { profileId, offset, order }),
  /** 스크린샷 하나의 썸네일(data: 주소). 그림으로 읽지 못하면 null. */
  screenshotThumbnail: (name, profileId) => invoke('screenshots:thumbnail', { profileId, name }),
  /** 스크린샷 하나를 크게 보여 줄 data: 주소. 스크린샷은 파일 이름으로만 가리킨다. */
  viewScreenshot: (name, profileId) => invoke('screenshots:view', { profileId, name }),
  /** 그림을 클립보드에 넣는다. */
  copyScreenshot: (name, profileId) => invoke('screenshots:copy', { profileId, name }),
  /** 그 프로필의 screenshots 폴더를 연다. profileId 가 null 이면 프로필 폴더들이 든 profiles 폴더. */
  openScreenshotsFolder: (profileId) => invoke('screenshots:openFolder', { profileId }),
  deleteScreenshot: (name, profileId) => invoke('screenshots:delete', { profileId, name }),
  /** 여러 장(최대 200)을 휴지통으로 옮긴다: { deleted, failed } (파일 이름들). */
  deleteScreenshots: (names, profileId) => invoke('screenshots:deleteMany', { profileId, names }),
  /** 스크린샷을 창 밖으로 끌어 놓을 수 있게 운영체제의 끌기를 시작한다. dragstart 처리기 안에서 부른다. */
  startScreenshotDrag: (name, profileId) => ipcRenderer.send('screenshots:drag', { profileId, name }),

  /**
   * 프로필. 프로필은 id 로만 가리킨다 (폴더 경로는 보내지도 받지도 않는다). 프로필 하나는
   * { id, name, minecraft, loader, javaPath, createdAt, lastPlayedAt, external, cafeteria, unavailable, fresh, running, mods }.
   * 목록은 getState 의 profiles, 고른 프로필은 profile, 만들 수 있는 버전은 versions: [{ minecraft, cafeteria, optifine }].
   * optifine 은 그 버전의 옵티파인 정식판 { fileName(사용자가 받을 파일 이름), label(판 이름, 예: 'HD U J3') } 이고 없으면 null.
   */
  /** 새 프로필을 만든다 ({ name, minecraft, loader }). 만든 프로필을 돌려준다. */
  createProfile: (fields) => invoke('profiles:create', fields),
  /** 이름·로더를 바꾼다 ({ name, loader } 가운데 바꿀 것만). 버전은 바꿀 수 없다. */
  updateProfile: (id, changes) => invoke('profiles:update', id, changes),
  /** Java 실행 파일을 고르게 하고(메인이 대화상자를 연다) 그 프로필에 저장한다. 취소하면 null. */
  chooseProfileJava: (id) => invoke('profiles:chooseJava', id),
  /** 그 프로필의 Java 경로를 비운다 (버전에 맞는 Java 를 런처가 알아서 쓴다). */
  clearProfileJava: (id) => invoke('profiles:clearJava', id),
  /** 그 프로필을 고르고 새 상태(getState 와 같은 모양)를 돌려준다. */
  selectProfile: (id) => invoke('profiles:select', id),
  /** 프로필을 지운다 (폴더는 휴지통으로, profiles 밖의 폴더는 목록에서만 뺀다). 확인을 받은 뒤 부른다. { profiles, selected } 를 돌려준다. */
  removeProfile: (id) => invoke('profiles:remove', id),
  openProfileFolder: (id) => invoke('profiles:openFolder', id),
  /** 그 프로필로 설정을 가져올 수 있는 다른 프로필: { sources: [{ id, name, minecraft, loader, lastPlayedAt, parts, cafeteria }], targetFresh } (parts: 각자 가진 설정, cafeteria: 그 프로필에 Cafeteria 모드가 있는 버전·로더인지, targetFresh: 받는 쪽이 한 번도 켜지 않은 새 프로필인지). */
  settingsSources: (targetId) => invoke('profiles:settingsSources', targetId),
  /** sourceId 프로필의 고른 설정(parts: { cafeteria, keys, options, servers } 의 참/거짓)을 targetId 프로필로 복사한다. { copied } 를 돌려준다. */
  importProfileSettings: (request) => invoke('profiles:importSettings', request),
  /** 그 프로필의 설정 백업 목록 (새 것부터). [{ id, createdAt, kind, from, files }] */
  listSettingsBackups: (profileId) => invoke('profiles:listBackups', profileId),
  /** 고른 백업의 상태로 설정을 되돌린다. 둘 다 id 로만 가리킨다. { files } */
  restoreSettingsBackup: (profileId, backupId) => invoke('profiles:restoreBackup', profileId, backupId),

  checkForUpdates: () => invoke('update:check'),
  installUpdate: () => invoke('update:install'),

  /** 설정을 저장한다. 게임 폴더와 Java 경로는 프로필마다 정하므로 여기서 바뀌지 않는다. */
  updateSettings: (partial) => invoke('settings:update', partial),
  /** 기본값의 화면용 사본. CurseForge 키 유무는 지금 값이다. */
  getSettingsDefaults: () => invoke('settings:defaults'),
  /** 설정 페이지에 저장하지 않은 변경 사항이 있는지(true/false) 바뀔 때마다 알린다. 있는 동안은 런처가 업데이트하려고 스스로 다시 시작하지 않는다. */
  setSettingsDirty: (dirty) => ipcRenderer.send('settings:dirty', dirty === true),
  setCurseforgeKey: (key) => invoke('settings:setCurseforgeKey', key),
  /** 공식 런처 실행 파일을 고르게 한다. 고른 경로(취소하면 null)만 돌려주고 저장하지 않는다. */
  chooseLauncher: () => invoke('settings:chooseLauncher'),

  /** 버전별 패치노트 (최신이 맨 앞). */
  getPatchNotes: () => invoke('app:patchNotes'),

  /** 스킨 상태 { loggedIn, profileError, current, capes, library }. 로그인했으면 프로필을 새로 받는다. texture 는 data: 주소 string 이거나 읽을 수 없으면 null. */
  getSkins: () => invoke('skins:get'),
  /** 스킨 PNG 를 고르게 한다 (취소하면 null). 고른 파일은 메인 프로세스가 보류해 둔다. */
  chooseSkinFile: () => invoke('skins:choose'),
  /** 보류한 파일을 라이브러리에 등록한다. variant 는 'classic' | 'slim'. */
  addSkin: (name, variant) => invoke('skins:add', name, variant),
  removeSkin: (id) => invoke('skins:remove', id),
  /** skin 은 'current' 또는 라이브러리 id, cape 는 망토 id 또는 null(벗기). */
  applySkin: (options) => invoke('skins:apply', options),

  openExternal: (url) => invoke('app:openExternal', url),

  /** 버전마다 받아 둔 옵티파인 파일이 확인됐는지 (정식판이 있는 버전만). 예: { '1.20.1': false, '1.21.4': true }. */
  optiFineStatus: () => invoke('optifine:status'),
  /** 옵티파인 받는 곳(optifine.net)을 브라우저로 연다. 런처는 옵티파인을 받지 않는다. */
  openOptiFineDownloads: () => invoke('optifine:openDownloads'),
  /** 받은 옵티파인 파일을 고르게 하고(메인이 대화상자를 연다) 확인해서 받아 둔다. { minecraft, fileName } 또는 취소하면 { canceled: true }. */
  chooseOptiFineFile: () => invoke('optifine:chooseFile'),

  /** 스크린샷·패치노트·설정 창을 연다 (이미 열려 있으면 앞으로 가져온다). section 은 설정 창에서 보여 줄 섹션 id (예: 'settings-curseforge'). */
  openPage: (name, section) => invoke('page:open', name, section),
  /** 아래 셋은 이 화면이 떠 있는 창을 다룬다 (런처 창 또는 페이지 창). */
  minimize: () => invoke('window:minimize'),
  toggleMaximize: () => invoke('window:maximize'),
  close: () => invoke('window:close'),

  /** 설치·다운로드 진행 상황을 받는다. 돌려주는 함수를 부르면 구독을 끊는다. */
  onProgress: (callback) => subscribe('progress', callback),
  /** 런처 업데이트 상태가 바뀔 때마다 받는다. */
  onUpdateState: (callback) => subscribe('update', callback),
  /** 런처가 스스로 모드 목록을 바꿨을 때 받는다 (이름·아이콘이 새로 채워짐, 플레이 전에 겹치는 모드를 끔). */
  onModsUpdated: (callback) => subscribe('mods-updated', callback),
  /** 플레이나 설치 복구가 성능 모드를 넣거나, 끄고 켰거나, 받지 못했을 때 받는다 ({ added, failed, off: [{ title, other }], on }). 런처 창만 받는다. */
  onPerformanceMods: (callback) => subscribe('performance-mods', callback),
  /** 모드 업데이트 목록이 바뀔 때마다 받는다. */
  onModUpdates: (callback) => subscribe('mod-updates', callback),
  /** 런처를 켤 때 미리 갱신하다가 로그인이 만료된 것을 알았을 때 받는다 ({ loggedIn, id, name, expired, accounts }). 런처 창만 받는다. */
  onAccount: (callback) => subscribe('account', callback),
  /** 바로 실행한 게임이 시작하거나 끝날 때 받는다 ({ running, exitCode, profileId }). */
  onGameState: (callback) => subscribe('game', callback),
  /** 설정 창에서 설정을 저장할 때마다 받는다 ({ settings, curseforge }: 저장된 설정, CurseForge 키를 바꿨는지). */
  onSettingsSaved: (callback) => subscribe('settings-saved', callback),
  /** 열린 페이지 창 목록(['screenshots', 'patchnotes', 'settings'] 가운데)이 바뀔 때마다 받는다. 런처 창만 받는다. */
  onPageWindows: (callback) => subscribe('page-windows', callback),
  /** 이미 열린 설정 창이 보여 줄 섹션 id 를 받는다. */
  onPageSection: (callback) => subscribe('page-section', callback),
  /** 프로필이 바뀔 때마다(만들기·바꾸기·고르기·지우기·설정 가져오기) 받는다. 내용은 없다: 필요한 것을 다시 묻는다. */
  onProfilesChanged: (callback) => subscribe('profiles-changed', callback),
});
