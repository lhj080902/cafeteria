'use strict';

/*
 * 빌드된 Cafeteria 모드 jar 를 런처 리소스 폴더로 복사한다. Minecraft 버전마다 하나씩, 다섯을 넣는다.
 * 먼저 ../mod (1.21.4, JDK 21), ../mod-1.20.1 (1.20.1, JDK 21), ../mod-26.3 (26.3, JDK 25), ../mod-26.4 (26.4, JDK 25)에서 각각 `./gradlew build` 를,
 * 이어서 ../mod-26.4 에서 한 번 더 `./gradlew build "-Pminecraft_version=26.4.1"` 을 실행해 두어야 한다 (그 폴더가 26.4.1 의 jar 도 만든다).
 */
const fs = require('node:fs');
const path = require('node:path');

const BUILD = './gradlew build';
/** [모드 폴더, 그 모드가 만드는 Minecraft 버전, 그 폴더에서 그 jar 를 만드는 명령]. PowerShell 은 따옴표가 없으면 -P 값을 점에서 둘로 나눈다. */
const MOD_JARS = [
  ['mod', '1.21.4', BUILD],
  ['mod-26.3', '26.3', BUILD],
  ['mod-26.4', '26.4', BUILD],
  ['mod-26.4', '26.4.1', `${BUILD} "-Pminecraft_version=26.4.1"`],
  ['mod-1.20.1', '1.20.1', BUILD],
];

/** entries 가운데 그 Minecraft 버전의 cafeteria-client jar 중 가장 새 것의 이름 (-sources.jar 는 뺀다). 없으면 null. */
function pickJar(entries, minecraft) {
  const suffix = `+${minecraft}.jar`;
  const matches = entries
    .filter(({ name }) => name.startsWith('cafeteria-client-') && name.endsWith(suffix))
    .sort((a, b) => b.mtimeMs - a.mtimeMs);
  return matches.length > 0 ? matches[0].name : null;
}

/**
 * 버전마다의 jar 를 resourcesDir/mods 로 복사하고 복사한 이름을 돌려준다.
 * 하나라도 없거나 이름의 버전이 version(기본값은 런처 버전)과 다르면 resources/mods 를 건드리지 않고 오류를 낸다.
 */
function copyMods({ root, resourcesDir, version = require('../package.json').version }) {
  const picked = MOD_JARS.map(([folder, minecraft, build]) => {
    const libs = path.join(root, folder, 'build', 'libs');
    const entries = fs.existsSync(libs)
      ? fs.readdirSync(libs).map((name) => ({ name, mtimeMs: fs.statSync(path.join(libs, name)).mtimeMs }))
      : [];
    const name = pickJar(entries, minecraft);

    if (!name) {
      throw new Error(`모드 jar 를 찾을 수 없습니다: ${folder}/build/libs — 먼저 ${folder} 에서 실행해 주세요: ${build}`);
    }

    // 한 쪽만 다시 빌드하지 않아 옛 버전 jar 가 남았으면 그 jar 를 설치 파일에 넣지 않는다.
    if (name !== `cafeteria-client-${version}+${minecraft}.jar`) {
      throw new Error(`모드 jar 의 버전이 런처 버전(${version})과 다릅니다: ${folder}/build/libs/${name} — 먼저 ${folder} 에서 실행해 주세요: ${build}`);
    }

    return { source: path.join(libs, name), name };
  });

  const modsDir = path.join(resourcesDir, 'mods');
  fs.mkdirSync(modsDir, { recursive: true });

  for (const name of fs.readdirSync(modsDir)) {
    if (name.endsWith('.jar')) {
      fs.rmSync(path.join(modsDir, name));
    }
  }

  for (const { source, name } of picked) {
    fs.copyFileSync(source, path.join(modsDir, name));
  }

  return picked.map(({ name }) => name);
}

if (require.main === module) {
  try {
    const copied = copyMods({ root: path.join(__dirname, '..', '..'), resourcesDir: path.join(__dirname, '..', 'resources') });
    console.log(`모드 복사 완료: ${copied.join(', ')}`);
  } catch (error) {
    console.error(error.message);
    process.exit(1);
  }
}

module.exports = { copyMods, pickJar };
