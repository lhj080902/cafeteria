'use strict';

const installer = require('./installer');
const gameFiles = require('./game-files');
const gameLaunch = require('./game-launch');
const optiFine = require('./optifine');
const versionMeta = require('./version-meta');
const { pinsFor, versionId } = require('./versions');

const DEFAULT_DEPS = {
  ensureMods: installer.ensureMods,
  prepareLoaderSwitch: installer.prepareLoaderSwitch,
  ensureGameFiles: gameFiles.ensureGameFiles,
  ensureOptiFine: optiFine.ensureOptiFine,
  launchLibraries: versionMeta.launchLibraries,
  buildArgs: gameLaunch.buildArgs,
  launchGame: gameLaunch.launchGame,
};

/** 안쪽 단계의 진행률(0~1)을 전체의 start~end 구간으로 옮긴다. 문구와 남은 시간은 그대로 전달한다. */
function stage(onProgress, start, end) {
  return (progress) => {
    const fraction = Math.min(1, Math.max(0, Number(progress.fraction) || 0));
    onProgress({ ...progress, fraction: start + (end - start) * fraction });
  };
}

/**
 * 공식 런처 없이 게임을 바로 실행한다 (Windows x64).
 *  1. 로그인 세션 확인 (필요하면 갱신)  2. (Fabric) 모드  3. 게임 파일  (옵티파인) 옵티파인 라이브러리  4. 조작키 보관/되살리기  5. 실행
 * 로그인이 안 돼 있으면 아무것도 받지 않고 LOGIN_REQUIRED 로 멈춘다.
 *
 * @param {object} params
 * @param {{session: () => Promise<object>}} params.account AccountManager
 * @param {{dir: string, minecraft: string, loader: 'fabric' | 'vanilla' | 'optifine', javaPath?: string}} params.profile 실행할 프로필
 * @param {string} params.dataDir 게임 파일(라이브러리, 에셋, Java) 폴더
 * @param {string | null} params.seedDir 파일을 먼저 복사해 올 공식 런처의 .minecraft 폴더
 * @param {string} params.resourcesDir 런처 리소스 폴더
 * @param {import('./mods').ModManager} params.modManager
 * @param {string} params.launcherVersion
 * @param {{memoryGb: number, jvmArgs: string, javaPath: string, resolution: {width: number, height: number} | null}} params.options
 *   settings.profileOptions() 의 결과 (javaPath 는 쓰지 않고 프로필의 것을 쓴다)
 * @param {(progress: {message: string, fraction: number}) => void} [params.onProgress]
 * @param {(result: import('./performance-mods').PerformanceResult) => void} [params.onPerformanceMods] (Fabric) 성능 모드를 준비한 결과
 * @param {object} [params.deps] 테스트에서 바꿔 끼우는 모듈 함수
 * @returns {Promise<import('node:child_process').ChildProcess>}
 */
async function playDirect({ account, profile, dataDir, seedDir, resourcesDir, modManager, launcherVersion, options, onProgress = () => {}, onPerformanceMods, deps = {} }) {
  const { ensureMods, prepareLoaderSwitch, ensureGameFiles, ensureOptiFine, launchLibraries, buildArgs, launchGame } = { ...DEFAULT_DEPS, ...deps };
  const gameDir = profile.dir;
  const pins = pinsFor(profile.minecraft, profile.loader);
  const { fabric, optifine } = pins;
  // 옵티파인은 게임 파일 다음에 옵티파인 라이브러리를 준비하는 구간(0.85~0.97)이 있다.
  const filesEnd = optifine ? 0.85 : 0.97;

  onProgress({ message: '로그인을 확인하는 중...', fraction: 0 });
  const session = await account.session();
  onProgress({ message: '로그인을 확인하는 중...', fraction: 0.03 });

  if (profile.loader === 'fabric') {
    await ensureMods({ gameDir, resourcesDir, modManager, minecraft: profile.minecraft, onProgress: stage(onProgress, 0.03, 0.1), onPerformanceMods });
  }

  const { versionJson, layout } = await ensureGameFiles({ dataDir, seedDir, pins, repair: false, onProgress: stage(onProgress, 0.1, filesEnd) });

  if (optifine) {
    // Patcher 는 받은 Java(layout.javaPath)로 돌린다. 프로필의 Java 경로는 게임을 켤 때만 쓴다.
    await ensureOptiFine({ dataDir, pins, layout, repair: false, onProgress: stage(onProgress, filesEnd, 0.97) });
  }

  onProgress({ message: '게임을 시작하는 중...', fraction: 0.97 });
  const args = buildArgs({
    versionJson,
    layout,
    libraries: launchLibraries(versionJson, fabric, optifine),
    session,
    gameDir,
    launcherVersion,
    memoryGb: options.memoryGb,
    jvmArgs: options.jvmArgs,
    compactHeaders: installer.usesCompactHeaders(profile),
    resolution: options.resolution,
    fabric,
    optifine,
    versionName: versionId(profile.minecraft, profile.loader),
  });
  // 파일이 모두 준비된 뒤에 조작키를 맞춘다 (내려받기가 실패하면 options.txt 는 그대로다).
  await prepareLoaderSwitch({ gameDir, loader: profile.loader });
  const javaPath = typeof profile.javaPath === 'string' ? profile.javaPath.trim() : '';
  const child = await launchGame({ javaPath: javaPath || layout.javaPath, args, gameDir });
  onProgress({ message: '게임을 시작하는 중...', fraction: 1 });
  return child;
}

/**
 * 바로 실행용 설치 복구. 로그인과 실행 없이 모드와 게임 파일을 모두 다시 확인한다 (게임 파일은 해시까지 검사).
 * 옵티파인 프로필은 그다음 옵티파인 라이브러리를 다시 만든다 (Patcher 를 다시 돌려 지문을 통과한 결과로만 바꾼다. launchwrapper 는 sha1 확인).
 *
 * @param {object} params playDirect 와 같은 이름의 값 (account, launcherVersion, options 는 쓰지 않는다)
 * @returns {Promise<void>}
 */
async function repairDirect({ profile, dataDir, seedDir, resourcesDir, modManager, onProgress = () => {}, onPerformanceMods, deps = {} }) {
  const { ensureMods, ensureGameFiles, ensureOptiFine } = { ...DEFAULT_DEPS, ...deps };
  const pins = pinsFor(profile.minecraft, profile.loader);
  const filesEnd = pins.optifine ? 0.9 : 1;

  if (profile.loader === 'fabric') {
    await ensureMods({ gameDir: profile.dir, resourcesDir, modManager, minecraft: profile.minecraft, repair: true, onProgress: stage(onProgress, 0, 0.1), onPerformanceMods });
  }

  const { layout } = await ensureGameFiles({ dataDir, seedDir, pins, repair: true, onProgress: stage(onProgress, 0.1, filesEnd) });

  if (pins.optifine) {
    await ensureOptiFine({ dataDir, pins, layout, repair: true, onProgress: stage(onProgress, filesEnd, 1) });
  }
}

module.exports = { playDirect, repairDirect };
