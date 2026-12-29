'use strict';

const { FABRIC_LOADER, LOADERS, LOADER_VERSION, OPTIFINE, VERSIONS } = require('./constants');
const { LauncherError } = require('./errors');
const { libraryPath } = require('./version-meta');

function entryFor(minecraft) {
  if (!Object.hasOwn(VERSIONS, minecraft)) {
    throw new LauncherError('BAD_VERSION', `지원하지 않는 Minecraft 버전입니다: ${String(minecraft).slice(0, 20)}`);
  }

  return VERSIONS[minecraft];
}

/** 그 버전에 옵티파인 정식판이 없을 때(26.x)의 오류. 프로필은 만들어 둘 수 있고, 플레이 등 옵티파인 파일이 필요한 일만 이 오류로 거절한다. */
function optiFineUnsupported(minecraft) {
  return new LauncherError('OPTIFINE_UNSUPPORTED', `Minecraft ${minecraft} 용 옵티파인이 아직 나오지 않았습니다. 나오면 런처 업데이트 후 플레이할 수 있습니다.`);
}

/** 버전 표의 옵티파인 항목. 정식판이 없으면 OPTIFINE_UNSUPPORTED. */
function optiFineEntry(entry) {
  if (!entry.optifine) {
    throw optiFineUnsupported(entry.minecraft);
  }

  return entry.optifine;
}

/**
 * 옵티파인 실행 구성. 라이브러리는 옵티파인 설치기가 공식 런처에 만드는 것과 같은 이름이다:
 * Patcher 로 만든 옵티파인 라이브러리, 옵티파인 jar 에서 꺼낸 launchwrapper-of 순서.
 */
function optiFinePins(entry) {
  const { build, fileName, size, sha1, libraryDigest } = optiFineEntry(entry);
  const names = [`optifine:OptiFine:${entry.minecraft}_${build}`, `optifine:launchwrapper-of:${OPTIFINE.launchwrapper.version}`];

  return {
    build,
    fileName,
    size,
    sha1,
    libraryDigest,
    mainClass: OPTIFINE.mainClass,
    tweakClass: OPTIFINE.tweakClass,
    libraries: names.map((name) => ({ name, path: libraryPath(name) })),
  };
}

/** game-files.js 가 받을 파일을 정하는 고정값. Fabric 이 아니면 fabric 이, 옵티파인이 아니면 optifine 이 null 이다. */
function pinsFor(minecraft, loader) {
  const entry = entryFor(minecraft);

  if (!LOADERS.includes(loader)) {
    throw new LauncherError('BAD_VERSION', `지원하지 않는 로더입니다: ${String(loader).slice(0, 20)}`);
  }

  return {
    minecraftVersion: entry.minecraft,
    version: entry.versionJson,
    runtime: entry.javaRuntime,
    fabric: loader === 'fabric'
      ? { mainClass: FABRIC_LOADER.mainClass, jvmArgs: FABRIC_LOADER.jvmArgs, mavenUrl: FABRIC_LOADER.mavenUrl, libraries: entry.fabricLibraries }
      : null,
    optifine: loader === 'optifine' ? optiFinePins(entry) : null,
  };
}

/** 공식 런처의 versions 폴더에 들어가는 이름. Fabric 과 옵티파인은 각자의 공식 설치기와 같은 규칙을 쓴다. */
function versionId(minecraft, loader) {
  const entry = entryFor(minecraft);

  if (loader === 'optifine') {
    return `${minecraft}-OptiFine_${optiFineEntry(entry).build}`;
  }

  return loader === 'fabric' ? `fabric-loader-${LOADER_VERSION}-${minecraft}` : minecraft;
}

function fabricProfileUrl(minecraft) {
  return `https://meta.fabricmc.net/v2/versions/loader/${entryFor(minecraft).minecraft}/${LOADER_VERSION}/profile/json`;
}

function hasCafeteria(minecraft) {
  return entryFor(minecraft).cafeteria;
}

/** 그 버전의 게임에 딸린 Java 가 몇인지 (17, 21, 25). */
function javaMajor(minecraft) {
  return Number.parseInt(entryFor(minecraft).javaRuntime.version, 10);
}

/** 그 버전에 옵티파인 정식판이 있는가 (옵티파인 프로필을 만들 수 있는가). */
function hasOptiFine(minecraft) {
  return Boolean(entryFor(minecraft).optifine);
}

module.exports = { entryFor, pinsFor, versionId, fabricProfileUrl, hasCafeteria, hasOptiFine, javaMajor, optiFineUnsupported };
