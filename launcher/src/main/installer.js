'use strict';

const fsp = require('node:fs/promises');
const path = require('node:path');
const {
  CAFETERIA_MOD_FILE_PREFIX,
  DOWNLOAD_HOSTS,
  PROFILE_KEY,
  PROFILE_NAME,
  VERSIONS,
} = require('./constants');
const { LauncherError } = require('./errors');
const { exists, writeFileAtomic } = require('./fs-util');
const { ensureGameFiles } = require('./game-files');
const http = require('./http');
const { ModManager } = require('./mods');
const optiFine = require('./optifine');
const { keepBeforeVanilla, restoreBeforeFabric } = require('./options-file');
const { ensurePerformanceMods } = require('./performance-mods');
const { fabricProfileUrl, hasCafeteria, javaMajor, pinsFor, versionId } = require('./versions');

/** 공식 런처 종류별 프로필 파일. Fabric 공식 설치기와 같은 두 파일을 다룬다. */
const PROFILE_FILES = ['launcher_profiles.json', 'launcher_profiles_microsoft_store.json'];

/** 테스트에서 바꿔 끼우는 것: 성능 모드 넣기, 옵티파인 프로필의 게임 파일 받기, 옵티파인 준비, 받아 둔 옵티파인 파일 확인 (그 버전 하나). */
const DEFAULT_DEPS = { ensurePerformanceMods, ensureGameFiles, ensureOptiFine: optiFine.ensureOptiFine, optiFineReceived: optiFine.isReceived };

/**
 * 공식 런처의 기본 JVM 옵션에서 최대 메모리만 설정값으로 바꾸고, 사용자가 적은 추가 인수를 뒤에 붙인다.
 * compactHeaders: 객체마다 붙는 머리를 12바이트에서 8바이트로 줄여 메모리를 덜 쓴다 (usesCompactHeaders).
 */
function javaArgs(memoryGb, extraArgs = '', { compactHeaders = false } = {}) {
  const base = `-Xmx${memoryGb}G -XX:+UnlockExperimentalVMOptions -XX:+UseG1GC -XX:G1NewSizePercent=20 -XX:G1ReservePercent=20 -XX:MaxGCPauseMillis=50 -XX:G1HeapRegionSize=32M${compactHeaders ? ' -XX:+UseCompactObjectHeaders' : ''}`;
  return extraArgs ? `${base} ${extraArgs}` : base;
}

/**
 * -XX:+UseCompactObjectHeaders 를 넣을지. 이 옵션은 Java 25 부터 정식이고, 모르는 Java 에 주면 게임이 켜지지 않는다.
 * 그래서 Java 25 를 쓰는 Minecraft(26.x)에서, 게임에 딸린 Java 로 켤 때만 넣는다 (프로필에 적은 Java 는 어떤 것인지 모른다).
 */
function usesCompactHeaders({ minecraft, javaPath }) {
  return javaMajor(minecraft) >= 25 && !cleanJavaPath(javaPath);
}

async function findProfileFiles(minecraftDir) {
  const found = [];

  for (const name of PROFILE_FILES) {
    const file = path.join(minecraftDir, name);

    if (await exists(file)) {
      found.push(file);
    }
  }

  return found;
}

function versionJsonPath(minecraftDir, id) {
  return path.join(minecraftDir, 'versions', id, `${id}.json`);
}

/** 런처에 들어 있는 그 Minecraft 버전용 Cafeteria 모드 jar 를 찾는다. 이름순으로 마지막 것. */
async function findBundledMod(resourcesDir, minecraft) {
  const directory = path.join(resourcesDir, 'mods');
  const names = (await fsp.readdir(directory).catch(() => []))
    .filter((name) => name.startsWith(CAFETERIA_MOD_FILE_PREFIX) && name.endsWith(`+${minecraft}.jar`))
    .sort();

  if (names.length === 0) {
    throw new LauncherError('NO_BUNDLED_MOD', '런처에 Cafeteria 모드 파일이 들어 있지 않습니다. 런처를 다시 설치해 주세요.', { directory, minecraft });
  }

  return path.join(directory, names[names.length - 1]);
}

/**
 * 현재 설치 상태를 확인한다 (홈 화면 표시용). 아무것도 바꾸지 않는다.
 * dataDir(런처 데이터 폴더)는 옵티파인 프로필에서만 쓴다 (받아 둔 옵티파인 파일).
 */
async function checkStatus({ minecraftDir, dataDir, profile, resourcesDir, deps = {} }) {
  const { optiFineReceived } = { ...DEFAULT_DEPS, ...deps };
  const id = versionId(profile.minecraft, profile.loader);
  const profileFiles = await findProfileFiles(minecraftDir);
  let profileInstalled = false;

  for (const file of profileFiles) {
    try {
      const json = JSON.parse(await fsp.readFile(file, 'utf8'));
      profileInstalled ||= Boolean(json && json.profiles && json.profiles[PROFILE_KEY]);
    } catch {
      // 읽을 수 없는 파일은 설치 안 됨으로 본다. 실제 오류는 설치할 때 안내한다.
    }
  }

  // 모드 설치 여부는 Cafeteria 가 있는 Fabric 프로필에서만 뜻이 있다. 옵티파인은 받아 둔 옵티파인 파일이 표와 맞는지를 담는다
  // (바로 실행도 이 값을 본다). 나머지는 true.
  let modInstalled = true;
  let modDisabled = false;

  if (profile.loader === 'fabric' && hasCafeteria(profile.minecraft)) {
    const bundled = await findBundledMod(resourcesDir, profile.minecraft).catch(() => null);
    // mods 폴더를 읽을 수 없으면 설치 전으로 본다. 여기서 던지면 런처의 상태가 통째로 오지 않아 다른 프로필을 고를 수도 없다.
    modDisabled = (await new ModManager(profile.dir).cafeteriaState().catch(() => 'missing')) === 'off';
    // 꺼 둔 모드는 예전 버전이어도 설치된 것으로 본다. 게임이 읽지 않는 파일이라 새 버전은 다음 플레이에 꺼진 채 들어가면 된다.
    modInstalled = bundled ? modDisabled || (await exists(path.join(profile.dir, 'mods', path.basename(bundled)))) : false;
  } else if (profile.loader === 'optifine') {
    modInstalled = await optiFineReceived(dataDir, profile.minecraft);
  }

  // 바닐라는 공식 런처가 버전 정보를 받으므로 versions 폴더를 보지 않는다. Fabric·옵티파인은 런처가 쓴 버전 정보가 있어야 한다.
  const versionReady = profile.loader === 'vanilla' ? true : await exists(versionJsonPath(minecraftDir, id));

  return {
    officialLauncherFound: profileFiles.length > 0,
    installed: profileInstalled && modInstalled && versionReady,
    modInstalled,
    modDisabled,
  };
}

/**
 * 플레이에 필요한 것을 모두 준비한다. 여러 번 실행해도 결과가 같다.
 *  1. (Fabric) 공식 런처의 versions 폴더에 Fabric 버전 정보 저장
 *  2. (Fabric) 프로필 폴더의 mods 에 Cafeteria 모드(있는 버전만)와 Fabric API 넣기
 *     (옵티파인) 런처 데이터 폴더에 게임 파일과 옵티파인 라이브러리를 준비해 공식 런처로 복사하고 버전 정보 저장 (installOptiFine)
 *  3. 공식 런처에 "Cafeteria" 프로필 등록(또는 갱신)
 *  4. 로더에 맞게 options.txt 의 조작키 보관/되살리기 (공식 런처가 바로 게임을 켠다)
 *
 * @param {object} options
 * @param {string} options.minecraftDir 공식 런처의 .minecraft 폴더
 * @param {string} [options.dataDir] 런처 데이터 폴더 (옵티파인 프로필에서만 쓴다)
 * @param {{dir: string, minecraft: string, loader: 'fabric' | 'vanilla' | 'optifine', javaPath?: string}} options.profile 설치할 프로필
 * @param {string} options.resourcesDir 런처 리소스 폴더 (mods/*.jar, profile-icon.png)
 * @param {{memoryGb: number, jvmArgs?: string, resolution?: {width: number, height: number} | null}} options.launchOptions
 *   공식 런처 프로필에 넣을 실행 옵션 (Java 경로는 프로필의 것을 쓴다)
 * @param {import('./mods').ModManager} options.modManager
 * @param {boolean} [options.repair] true 면 이미 있는 Fabric 버전 정보도 새로 받아서 덮어쓴다 (설치 복구. 성능 모드와 옵티파인의 게임 파일은 해시까지 확인한다)
 * @param {(result: import('./performance-mods').PerformanceResult) => void} [options.onPerformanceMods] (Fabric) 성능 모드를 준비한 결과
 * @param {(progress: {message: string, fraction: number}) => void} [options.onProgress]
 */
async function ensureInstalled({ minecraftDir, dataDir, profile, resourcesDir, launchOptions, modManager, repair = false, onProgress = () => {}, onPerformanceMods, deps = {} }) {
  const id = versionId(profile.minecraft, profile.loader);
  const javaPath = cleanJavaPath(profile.javaPath);
  const fabric = profile.loader === 'fabric';
  const profileFiles = await findProfileFiles(minecraftDir);

  if (profileFiles.length === 0) {
    throw new LauncherError(
      'NO_OFFICIAL_LAUNCHER',
      '공식 Minecraft 런처를 찾을 수 없습니다. 공식 런처를 설치하고 한 번 실행(로그인)한 뒤 다시 시도해 주세요.',
      { minecraftDir },
    );
  }

  if (fabric) {
    onProgress({ message: 'Fabric 로더 정보를 준비하는 중...', fraction: 0.05 });
    await installVersionJson(minecraftDir, profile.minecraft, repair);

    // 모드 설치의 0~1 을 이 작업의 0.25~0.85 구간으로 옮긴다.
    await installMods({
      gameDir: profile.dir,
      resourcesDir,
      modManager,
      minecraft: profile.minecraft,
      repair,
      onProgress: (progress) => onProgress({ message: progress.message, fraction: 0.25 + progress.fraction * 0.6 }),
      onPerformanceMods,
      deps,
    });
  } else if (profile.loader === 'optifine') {
    await installOptiFine({ minecraftDir, dataDir, profile, id, repair, onProgress, deps: { ...DEFAULT_DEPS, ...deps } });
  }

  onProgress({ message: '공식 런처에 Cafeteria 항목을 등록하는 중...', fraction: 0.9 });
  const icon = await profileIcon(resourcesDir);

  for (const file of profileFiles) {
    await writeProfile(file, { gameDir: profile.dir, icon, versionId: id, ...launchOptions, javaPath, compactHeaders: usesCompactHeaders(profile) });
  }

  // 공식 런처가 이제 게임을 켠다. 바로 실행과 같이 실행 직전에 조작키를 맞춘다.
  await prepareLoaderSwitch({ gameDir: profile.dir, loader: profile.loader });

  onProgress({ message: '준비 완료', fraction: 1 });
}

/**
 * 옵티파인 프로필을 공식 런처로 켤 수 있게 한다. 옵티파인 라이브러리는 받을 곳이 없어서 공식 런처가 받지 못한다.
 * 그래서 바로 실행과 같이 런처 데이터 폴더에 준비하고(Patcher 에 바닐라 client.jar 가 필요하다) 공식 런처의 libraries 로 복사한 뒤,
 * 옵티파인 설치기와 같은 모양의 버전 정보를 쓴다. 나머지(바닐라 버전)는 inheritsFrom 을 보고 공식 런처가 받는다.
 */
async function installOptiFine({ minecraftDir, dataDir, profile, id, repair, onProgress, deps }) {
  const pins = pinsFor(profile.minecraft, 'optifine');
  const { optifine } = pins;

  // 게임 파일 준비의 0~1 을 0.05~0.7, 옵티파인 준비의 0~1 을 0.7~0.85 로 옮긴다. 공식 런처 폴더에 이미 있는 게임 파일은 받지 않고 복사해 온다.
  const { versionJson, layout } = await deps.ensureGameFiles({
    dataDir,
    seedDir: minecraftDir,
    pins,
    repair,
    onProgress: (progress) => onProgress({ message: progress.message, fraction: 0.05 + progress.fraction * 0.65 }),
  });
  await deps.ensureOptiFine({
    dataDir,
    pins,
    layout,
    repair,
    onProgress: (progress) => onProgress({ message: progress.message, fraction: 0.7 + progress.fraction * 0.15 }),
  });

  onProgress({ message: '공식 런처에 옵티파인을 추가하는 중...', fraction: 0.85 });
  await optiFine.copyLibraries({ pins, from: layout.librariesDir, to: path.join(minecraftDir, 'libraries'), repair });

  // 시간은 sha1 을 확인한 바닐라 버전 정보의 것을 그대로 쓴다 (Mojang·Fabric·옵티파인 설치기가 쓰는 버전 정보에는 모두 있다).
  const json = {
    id,
    inheritsFrom: pins.minecraftVersion,
    time: versionJson.time,
    releaseTime: versionJson.releaseTime,
    type: 'release',
    mainClass: optifine.mainClass,
    arguments: { game: ['--tweakClass', optifine.tweakClass] },
    libraries: optifine.libraries.map(({ name }) => ({ name })),
  };

  try {
    await writeFileAtomic(versionJsonPath(minecraftDir, id), JSON.stringify(json, null, 2));
  } catch (error) {
    // 파일 시스템 오류의 문구에는 경로가 들어 있어서 코드만 남긴다.
    throw new LauncherError(
      'OPTIFINE_PATCH_FAILED',
      '공식 런처에 옵티파인 버전 정보를 쓰지 못했습니다. 공식 런처를 닫고 다시 시도해 주세요.',
      { step: 'versionJson', cause: error.code || error.name },
    );
  }
}

/** settings.js 와 같은 규칙: 문자열만 쓰고 앞뒤 공백은 지운다. 아니면 빈 문자열(지정 안 함). */
function cleanJavaPath(value) {
  return typeof value === 'string' ? value.trim() : '';
}

/**
 * 로더를 오가도 조작키가 남게 한다. 게임을 켜기 직전에 부른다.
 * 바닐라·옵티파인은 Fabric 모드가 없어서 모르는 key_ 줄을 지우므로 먼저 보관하고, Fabric 은 보관본에서 빠진 키를 되살린다.
 *
 * @param {{gameDir: string, loader: 'fabric' | 'vanilla' | 'optifine'}} options
 */
async function prepareLoaderSwitch({ gameDir, loader }) {
  if (loader === 'fabric') {
    await restoreBeforeFabric(gameDir);
  } else {
    await keepBeforeVanilla(gameDir);
  }
}

/**
 * 프로필 폴더의 mods 를 로더와 버전에 맞게 준비한다. 공식 런처가 없어도 된다 (바로 실행용).
 * Cafeteria 가 있는 버전이면 그 버전의 모드 jar 를 넣고, 없으면 남아 있는 cafeteria-client 파일만 지운다.
 * Fabric API 는 그 Minecraft 버전의 고정 파일이고, 성능 모드(performance-mods.js)는 받지 못해도 멈추지 않는다.
 *
 * @param {object} options
 * @param {string} options.gameDir 프로필 폴더
 * @param {string} options.resourcesDir 런처 리소스 폴더 (mods/*.jar)
 * @param {import('./mods').ModManager} options.modManager
 * @param {string} options.minecraft Minecraft 버전
 * @param {boolean} [options.repair] true 면 성능 모드의 파일을 해시까지 확인한다
 * @param {(progress: {message: string, fraction: number}) => void} [options.onProgress] fraction 은 0~1
 * @param {(result: import('./performance-mods').PerformanceResult) => void} [options.onPerformanceMods]
 */
async function ensureMods({ gameDir, resourcesDir, modManager, minecraft, repair = false, onProgress = () => {}, onPerformanceMods, deps = {} }) {
  await installMods({ gameDir, resourcesDir, modManager, minecraft, repair, onProgress, onPerformanceMods, deps });
  onProgress({ message: 'Fabric API를 확인하는 중...', fraction: 1 });
}

/**
 * ensureMods 의 본문. 끝났다는 알림(fraction 1)은 보내지 않아서,
 * ensureInstalled 가 화면에 알리는 문구와 구간이 모드 설치를 떼어 내기 전과 같게 유지된다.
 */
async function installMods({ gameDir, resourcesDir, modManager, minecraft, repair, onProgress, onPerformanceMods = () => {}, deps }) {
  // Cafeteria 가 없는 버전은 Cafeteria 모드를 넣지 않는다 (남은 cafeteria-client 파일만 지운다).
  onProgress({ message: hasCafeteria(minecraft) ? 'Cafeteria 모드를 설치하는 중...' : '모드를 준비하는 중...', fraction: 0 });
  await installBundledMod({ gameDir, resourcesDir, minecraft });

  onProgress({ message: 'Fabric API를 확인하는 중...', fraction: 0.25 });
  await ensureFabricApi({
    modManager,
    fabricApi: VERSIONS[minecraft].fabricApi,
    onProgress: (received, total) => {
      const ratio = total > 0 ? received / total : 0;
      onProgress({ message: 'Fabric API를 내려받는 중...', fraction: 0.25 + ratio * 0.35 });
    },
  });

  const performance = await { ...DEFAULT_DEPS, ...deps }.ensurePerformanceMods({
    modManager,
    minecraft,
    repair,
    onProgress: (ratio) => onProgress({ message: '성능 모드를 내려받는 중...', fraction: 0.6 + ratio * 0.4 }),
  });
  onPerformanceMods(performance);
}

async function installVersionJson(minecraftDir, minecraft, overwrite) {
  const id = versionId(minecraft, 'fabric');
  const file = versionJsonPath(minecraftDir, id);

  if (!overwrite && (await exists(file))) {
    return;
  }

  const json = await http.getJson(fabricProfileUrl(minecraft));

  if (!json || json.id !== id || json.inheritsFrom !== minecraft || !Array.isArray(json.libraries)) {
    throw new LauncherError('BAD_RESPONSE', 'Fabric 서버에서 받은 버전 정보가 예상과 다릅니다. 잠시 후 다시 시도해 주세요.');
  }

  await writeFileAtomic(file, JSON.stringify(json, null, 2));
}

async function installBundledMod({ gameDir, resourcesDir, minecraft }) {
  // Cafeteria 모드가 없는 버전이면 넣지 않고, 남아 있는 cafeteria-client 파일만 지운다.
  const bundled = hasCafeteria(minecraft) ? await findBundledMod(resourcesDir, minecraft) : null;
  const modsDir = path.join(gameDir, 'mods');
  await fsp.mkdir(modsDir, { recursive: true });
  // 내 모드에서 꺼 두었으면 새 버전도 꺼진 채 넣는다.
  const off = (await new ModManager(gameDir).cafeteriaState()) === 'off';
  const target = bundled ? `${path.basename(bundled)}${off ? '.disabled' : ''}` : null;

  // 예전 버전의 Cafeteria 모드(켜진 것, 꺼진 것 모두)는 지워서 한 벌만 남긴다.
  for (const name of await fsp.readdir(modsDir)) {
    if (name.startsWith(CAFETERIA_MOD_FILE_PREFIX) && name !== target && /\.jar(\.disabled)?$/i.test(name)) {
      await fsp.rm(path.join(modsDir, name), { force: true });
    }
  }

  if (target) {
    await fsp.copyFile(bundled, path.join(modsDir, target));
  }
}

/** 켜져 있는 Fabric API 가 없으면 검증된 버전을 내려받는다. */
async function ensureFabricApi({ modManager, fabricApi, onProgress }) {
  const mods = await modManager.list();

  if (mods.some((mod) => mod.modId === 'fabric-api' && mod.enabled)) {
    return;
  }

  await http.download(fabricApi.url, path.join(modManager.modsDir, fabricApi.fileName), {
    allowedHosts: DOWNLOAD_HOSTS,
    hashes: { sha1: fabricApi.sha1, sha512: fabricApi.sha512 },
    onProgress,
  });
  await modManager.record(fabricApi.fileName, { source: 'builtin', title: 'Fabric API' });
}

async function profileIcon(resourcesDir) {
  const data = await fsp.readFile(path.join(resourcesDir, 'profile-icon.png')).catch(() => null);
  // 아이콘 파일이 없으면 공식 런처의 기본 아이콘 이름을 쓴다.
  return data ? `data:image/png;base64,${data.toString('base64')}` : 'Furnace';
}

/**
 * launcher_profiles.json 에 Cafeteria 프로필을 넣거나 갱신한다. 다른 프로필과 설정은 건드리지 않는다.
 * lastUsed 를 지금으로 맞춰서 공식 런처를 열었을 때 Cafeteria 가 선택돼 있게 한다.
 */
async function writeProfile(file, { gameDir, icon, versionId: lastVersionId, memoryGb, jvmArgs = '', javaPath = '', resolution = null, compactHeaders }) {
  const { json, text } = await readProfiles(file);
  // 처음 손대기 전의 원본을 한 번만 백업해 둔다.
  const backup = `${file}.cafeteria-backup`;

  if (!(await exists(backup))) {
    await fsp.writeFile(backup, text);
  }

  const now = new Date().toISOString();
  const existing = json.profiles[PROFILE_KEY] && typeof json.profiles[PROFILE_KEY] === 'object' ? json.profiles[PROFILE_KEY] : {};

  const profile = {
    ...existing,
    name: PROFILE_NAME,
    type: 'custom',
    created: existing.created || now,
    lastUsed: now,
    icon,
    lastVersionId,
    gameDir,
    javaArgs: javaArgs(memoryGb, jvmArgs, { compactHeaders }),
  };

  // 선택 항목은 설정했을 때만 넣고, 끄면 지워서 공식 런처의 기본 동작으로 돌아가게 한다.
  if (resolution) {
    profile.resolution = { width: resolution.width, height: resolution.height };
  } else {
    delete profile.resolution;
  }

  if (javaPath) {
    profile.javaDir = javaPath;
  } else {
    delete profile.javaDir;
  }

  json.profiles[PROFILE_KEY] = profile;
  await writeFileAtomic(file, JSON.stringify(json, null, 2));
}

/** 프로필 파일을 읽는다. 내용을 이해할 수 없는 파일은 덮어쓰지 않도록 오류로 처리한다 (기존 프로필을 날릴 수 있다). */
async function readProfiles(file) {
  const text = await fsp.readFile(file, 'utf8');
  let json;

  try {
    json = JSON.parse(text);
  } catch {
    json = null;
  }

  if (!json || typeof json !== 'object' || Array.isArray(json)) {
    throw new LauncherError(
      'BAD_PROFILES',
      '공식 런처의 설정 파일을 읽을 수 없습니다. 공식 런처를 한 번 실행했다가 종료한 뒤 다시 시도해 주세요.',
      { file },
    );
  }

  if (!json.profiles || typeof json.profiles !== 'object' || Array.isArray(json.profiles)) {
    json.profiles = {};
  }

  return { json, text };
}

/**
 * 공식 런처에서 Cafeteria 프로필만 지운다. 게임 폴더(모드, 설정, 월드)와 다른 프로필은 건드리지 않는다.
 * @returns {Promise<boolean>} 지운 프로필이 있었으면 true
 */
async function removeProfile(minecraftDir) {
  let removed = false;

  for (const file of await findProfileFiles(minecraftDir)) {
    const { json } = await readProfiles(file);

    if (json.profiles[PROFILE_KEY]) {
      delete json.profiles[PROFILE_KEY];
      await writeFileAtomic(file, JSON.stringify(json, null, 2));
      removed = true;
    }
  }

  return removed;
}

/** 두 폴더가 같은 곳인지 (끝의 구분자는 무시하고, Windows 는 대소문자를 가리지 않는다). */
function sameDir(a, b) {
  const left = path.resolve(a);
  const right = path.resolve(b);
  return process.platform === 'win32' ? left.toLowerCase() === right.toLowerCase() : left === right;
}

/**
 * 공식 런처의 Cafeteria 프로필이 옛 게임 폴더(from)를 가리키면 그 gameDir 만 새 폴더(to)로 바꾼다 (옛 게임 폴더를 프로필 폴더로 옮긴 뒤).
 * 프로필이 없거나 다른 폴더를 가리키면 그대로 둔다 (새로 넣지 않는다). 읽거나 쓰지 못한 파일은 경로 없이 로그만 남기고 넘어간다.
 * @returns {Promise<boolean>} 바꾼 프로필이 있었으면 true
 */
async function repointProfile(minecraftDir, from, to, log = console) {
  let changed = false;

  for (const file of await findProfileFiles(minecraftDir)) {
    try {
      const { json } = await readProfiles(file);
      const profile = json.profiles[PROFILE_KEY];

      if (profile && typeof profile === 'object' && typeof profile.gameDir === 'string' && sameDir(profile.gameDir, from)) {
        profile.gameDir = to;
        await writeFileAtomic(file, JSON.stringify(json, null, 2));
        changed = true;
      }
    } catch (error) {
      log.warn(`[installer] 공식 런처의 Cafeteria 프로필이 새 게임 폴더를 가리키게 바꾸지 못했습니다 (${path.basename(file)}, ${error.code || error.name})`);
    }
  }

  return changed;
}

module.exports = { ensureInstalled, ensureMods, findBundledMod, prepareLoaderSwitch, checkStatus, writeProfile, removeProfile, repointProfile, javaArgs, usesCompactHeaders, findProfileFiles, versionJsonPath, PROFILE_FILES };
