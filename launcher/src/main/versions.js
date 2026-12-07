'use strict';

const { FABRIC_LOADER, LOADERS, LOADER_VERSION, VERSIONS } = require('./constants');
const { LauncherError } = require('./errors');

function entryFor(minecraft) {
  if (!Object.hasOwn(VERSIONS, minecraft)) {
    throw new LauncherError('BAD_VERSION', `지원하지 않는 Minecraft 버전입니다: ${String(minecraft).slice(0, 20)}`);
  }

  return VERSIONS[minecraft];
}

/** game-files.js 가 받을 파일을 정하는 고정값. 바닐라면 fabric 이 null 이다. */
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
  };
}

/** 공식 런처의 versions 폴더에 들어가는 이름. Fabric 은 공식 설치기와 같은 규칙을 쓴다. */
function versionId(minecraft, loader) {
  entryFor(minecraft);
  return loader === 'fabric' ? `fabric-loader-${LOADER_VERSION}-${minecraft}` : minecraft;
}

function fabricProfileUrl(minecraft) {
  return `https://meta.fabricmc.net/v2/versions/loader/${entryFor(minecraft).minecraft}/${LOADER_VERSION}/profile/json`;
}

function hasCafeteria(minecraft) {
  return entryFor(minecraft).cafeteria;
}

module.exports = { entryFor, pinsFor, versionId, fabricProfileUrl, hasCafeteria };
