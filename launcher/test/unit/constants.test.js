'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { test } = require('node:test');
const { DEFAULT_MINECRAFT, DOWNLOAD_HOSTS, EXTERNAL_HOSTS, FABRIC_LOADER, LOADERS, OPTIFINE, SUPPORTED_MINECRAFT, VERSIONS } = require('../../src/main/constants');
const http = require('../../src/main/http');
const { libraryPath } = require('../../src/main/version-meta');
const { fabricProfileUrl } = require('../../src/main/versions');
const { live, tempDir } = require('./helpers');

test('버전 표는 지원 버전마다 항목이 있고 기본 버전은 그 안에 있다', () => {
  assert.deepEqual(SUPPORTED_MINECRAFT, ['1.20.1', '1.21.4', '26.3', '26.4', '26.4.1']);
  assert.deepEqual(LOADERS, ['fabric', 'vanilla', 'optifine']);
  assert.ok(SUPPORTED_MINECRAFT.includes(DEFAULT_MINECRAFT));
  assert.deepEqual(Object.keys(VERSIONS), SUPPORTED_MINECRAFT);

  for (const minecraft of SUPPORTED_MINECRAFT) {
    assert.equal(VERSIONS[minecraft].minecraft, minecraft);
    assert.match(VERSIONS[minecraft].versionJson.sha1, /^[0-9a-f]{40}$/);
    assert.ok(VERSIONS[minecraft].versionJson.url.includes(VERSIONS[minecraft].versionJson.sha1), '주소가 내용의 sha1 로 정해진다');
    assert.ok(VERSIONS[minecraft].javaRuntime.manifestUrl.includes(VERSIONS[minecraft].javaRuntime.sha1));
  }
});

test('1.21.4 항목은 이 표로 옮기기 전의 고정값과 같다', () => {
  const entry = VERSIONS['1.21.4'];
  assert.equal(entry.cafeteria, true);
  assert.deepEqual(entry.versionJson, { url: 'https://piston-meta.mojang.com/v1/packages/c88775961e316f2be09859c54e13017660ee7770/1.21.4.json', sha1: 'c88775961e316f2be09859c54e13017660ee7770' });
  assert.deepEqual(entry.javaRuntime, { component: 'java-runtime-delta', version: '21.0.7', manifestUrl: 'https://piston-meta.mojang.com/v1/packages/cb4394a27089d19f65d5baa6cf0482c27c3c7865/manifest.json', sha1: 'cb4394a27089d19f65d5baa6cf0482c27c3c7865' });
  assert.equal(entry.fabricApi.fileName, 'fabric-api-0.119.4+1.21.4.jar');
  assert.equal(entry.fabricApi.url, 'https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/0.119.4+1.21.4/fabric-api-0.119.4+1.21.4.jar');
  assert.equal(entry.fabricApi.sha1, '1c7871b6af04edc8b8f0dbad12606d67f6118a11');
  assert.equal(entry.fabricApi.sha512, '16b679f6a42549ca3b6bc147de710b2c8ba2d5e4661ed88df22782c05a4a5f6c1163d7b13867687ed91acde0fdfe5a5037d05662431c946865b58396284e7ee7');
  assert.equal(entry.fabricLibraries.length, 8);
  assert.deepEqual(entry.fabricLibraries.find((library) => library.name === 'net.fabricmc:intermediary:1.21.4'), { name: 'net.fabricmc:intermediary:1.21.4', sha1: 'de610a8c6216662541bf345ba07ab8d099e1ec25', size: 701826 });
});

test('옵티파인 표: 1.21.4 는 HD U J3, 1.20.1 은 HD U I6, 26.3, 26.4, 26.4.1 은 정식판이 없어 null', () => {
  assert.deepEqual(VERSIONS['1.21.4'].optifine, {
    build: 'HD_U_J3', fileName: 'OptiFine_1.21.4_HD_U_J3.jar', size: 7423659, sha1: 'bcc6a7a140320566a985b1499a59fcb085255d14', libraryDigest: '8201ba68c2f72bb53824b941188906559b99320e',
  });
  assert.deepEqual(VERSIONS['1.20.1'].optifine, {
    build: 'HD_U_I6', fileName: 'OptiFine_1.20.1_HD_U_I6.jar', size: 7145205, sha1: '227914ab1037762eae44a2e66a568b87d7a02365', libraryDigest: '591ff04f5db0f1bd2245169257df9e2f005721b2',
  });
  assert.equal(VERSIONS['26.3'].optifine, null);
  assert.equal(VERSIONS['26.4'].optifine, null);
  assert.equal(VERSIONS['26.4.1'].optifine, null);
  assert.deepEqual(OPTIFINE, {
    mainClass: 'net.minecraft.launchwrapper.Launch',
    tweakClass: 'optifine.OptiFineTweaker',
    launchwrapper: { version: '2.3', entry: 'launchwrapper-of-2.3.jar', size: 15930, sha1: '073b25f1667904d481b10f706288c95ea9656f0c' },
    downloadsPage: 'https://optifine.net/downloads',
  });
});

test('옵티파인 받는 곳은 브라우저로만 열 수 있고 런처가 받는 곳이 아니다', () => {
  assert.ok(EXTERNAL_HOSTS.includes('optifine.net'));
  assert.equal(new URL(OPTIFINE.downloadsPage).hostname, 'optifine.net');
  assert.equal(DOWNLOAD_HOSTS.some((host) => host.includes('optifine')), false, '런처는 옵티파인을 받지 않는다');
});

test('에셋 색인 id 가 같은 버전들은 같은 색인을 가리킨다', live, async () => {
  // 색인은 assets/indexes/<id>.json 하나를 함께 쓴다. 내용이 다르면 두 버전을 오갈 때마다 다시 받고, 인터넷이 없으면 켜지지 않는다 (26.4 와 26.4.1 은 둘 다 36).
  const versions = await Promise.all(SUPPORTED_MINECRAFT.map((minecraft) => http.getJson(VERSIONS[minecraft].versionJson.url)));
  const indexes = new Map();

  for (const { id, assetIndex } of versions) {
    const first = indexes.get(assetIndex.id) ?? { id, sha1: assetIndex.sha1 };
    indexes.set(assetIndex.id, first);
    assert.equal(assetIndex.sha1, first.sha1, `${first.id} 과 ${id} 의 에셋 색인 ${assetIndex.id}`);
  }
});

for (const minecraft of SUPPORTED_MINECRAFT) {
  const entry = VERSIONS[minecraft];

  test(`고정한 ${minecraft}.json 과 Java 목록은 주소의 내용이 고정한 sha1 과 같다`, live, async (t) => {
    const directory = tempDir(t);
    await http.download(entry.versionJson.url, path.join(directory, 'version.json'), { allowedHosts: DOWNLOAD_HOSTS, hashes: { sha1: entry.versionJson.sha1 } });
    await http.download(entry.javaRuntime.manifestUrl, path.join(directory, 'runtime.json'), { allowedHosts: DOWNLOAD_HOSTS, hashes: { sha1: entry.javaRuntime.sha1 } });
    const version = JSON.parse(fs.readFileSync(path.join(directory, 'version.json'), 'utf8'));
    assert.equal(version.id, minecraft);
    assert.equal(version.javaVersion.component, entry.javaRuntime.component);
  });

  test(`고정한 ${minecraft} Fabric 구성이 Fabric 서버의 지금 내용과 같다`, live, async () => {
    const profile = await http.getJson(fabricProfileUrl(minecraft));
    assert.equal(profile.mainClass, FABRIC_LOADER.mainClass);
    assert.deepEqual(profile.arguments.jvm, FABRIC_LOADER.jvmArgs);
    assert.deepEqual(profile.arguments.game, []);
    assert.deepEqual(profile.libraries.map((library) => library.name), entry.fabricLibraries.map((library) => library.name));
    assert.equal(entry.fabricLibraries.some((library) => library.name === `net.fabricmc:intermediary:${minecraft}`), !['26.3', '26.4', '26.4.1'].includes(minecraft));

    for (const [index, library] of profile.libraries.entries()) {
      assert.equal(library.url, FABRIC_LOADER.mavenUrl);
      // 서버가 해시를 주는 라이브러리는 고정한 값과 같아야 한다.
      if (library.sha1) {
        assert.equal(library.sha1, entry.fabricLibraries[index].sha1);
        assert.equal(library.size, entry.fabricLibraries[index].size);
      }
    }
  });

  test(`고정한 ${minecraft} 용 Fabric 라이브러리 파일은 Maven 에서 받으면 고정한 sha1·크기와 같다`, live, async (t) => {
    const directory = tempDir(t);

    for (const library of entry.fabricLibraries.filter((item) => item.name.startsWith('net.fabricmc:'))) {
      const file = path.join(directory, path.basename(libraryPath(library.name)));
      await http.download(`${FABRIC_LOADER.mavenUrl}${libraryPath(library.name)}`, file, { allowedHosts: DOWNLOAD_HOSTS, hashes: { sha1: library.sha1 } });
      assert.equal(fs.statSync(file).size, library.size);
    }
  });

  test(`고정한 ${minecraft} 용 Fabric API 는 Maven 에서 받으면 고정한 sha1·sha512 와 같다`, live, async (t) => {
    const file = path.join(tempDir(t), entry.fabricApi.fileName);
    await http.download(entry.fabricApi.url, file, { allowedHosts: DOWNLOAD_HOSTS, hashes: { sha1: entry.fabricApi.sha1, sha512: entry.fabricApi.sha512 } });
  });
}

test('Cafeteria 모드가 있는 버전은 1.20.1, 1.21.4, 26.3, 26.4, 26.4.1 모두다', () => {
  assert.equal(VERSIONS['1.21.4'].cafeteria, true);
  assert.equal(VERSIONS['26.3'].cafeteria, true);
  assert.equal(VERSIONS['26.4'].cafeteria, true);
  assert.equal(VERSIONS['26.4.1'].cafeteria, true);
  assert.equal(VERSIONS['1.20.1'].cafeteria, true);
});
