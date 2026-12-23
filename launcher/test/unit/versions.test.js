'use strict';

const assert = require('node:assert/strict');
const { test } = require('node:test');
const { SUPPORTED_MINECRAFT } = require('../../src/main/constants');
const { fabricProfileUrl, hasCafeteria, hasOptiFine, pinsFor, versionId } = require('../../src/main/versions');

test('바닐라의 pins 는 fabric 이 null 이고, 버전 정보와 Java 는 그 버전의 것이다', () => {
  const pins = pinsFor('26.3', 'vanilla');
  assert.equal(pins.fabric, null);
  assert.equal(pins.minecraftVersion, '26.3');
  assert.equal(pins.version.sha1, '1b9e8c024b5f63994b6fe842d1adec0ea25bc264');
  assert.equal(pins.runtime.component, 'java-runtime-epsilon');
});

test('Fabric 의 pins 는 그 버전의 intermediary 를 담고, 26.3 은 intermediary 가 없다', () => {
  const names = (minecraft) => pinsFor(minecraft, 'fabric').fabric.libraries.map((library) => library.name);
  assert.ok(names('1.20.1').includes('net.fabricmc:intermediary:1.20.1'));
  assert.ok(names('1.21.4').includes('net.fabricmc:intermediary:1.21.4'));
  assert.ok(names('26.3').every((name) => !name.includes('intermediary')));
  assert.equal(names('26.3').length, 7);
  assert.equal(names('1.20.1').length, 8);

  const { fabric } = pinsFor('1.20.1', 'fabric');
  assert.equal(fabric.mainClass, 'net.fabricmc.loader.impl.launch.knot.KnotClient');
  assert.equal(fabric.mavenUrl, 'https://maven.fabricmc.net/');
  assert.ok(fabric.jvmArgs.length > 0);
});

test('1.21.4 의 Java 는 예전 고정값 21.0.7 그대로다', () => {
  assert.deepEqual(
    { component: pinsFor('1.21.4', 'fabric').runtime.component, version: pinsFor('1.21.4', 'fabric').runtime.version },
    { component: 'java-runtime-delta', version: '21.0.7' },
  );
});

test('버전 id: Fabric 은 fabric-loader-0.20.1-<버전>, 바닐라는 버전 그대로', () => {
  assert.equal(versionId('26.3', 'fabric'), 'fabric-loader-0.20.1-26.3');
  assert.equal(versionId('1.21.4', 'fabric'), 'fabric-loader-0.20.1-1.21.4');
  assert.equal(versionId('1.20.1', 'vanilla'), '1.20.1');
});

test('Fabric 메타 주소', () => {
  assert.equal(fabricProfileUrl('26.3'), 'https://meta.fabricmc.net/v2/versions/loader/26.3/0.20.1/profile/json');
});

test('모르는 버전·로더는 BAD_VERSION', () => {
  for (const call of [
    () => pinsFor('1.19.2', 'fabric'),
    () => pinsFor('26.5', 'vanilla'),
    () => pinsFor('1.21.4', 'forge'),
    () => pinsFor('__proto__', 'fabric'),
    () => versionId('1.19.2', 'fabric'),
    () => fabricProfileUrl('1.19.2'),
    () => hasCafeteria('1.19.2'),
  ]) {
    assert.throws(call, { code: 'BAD_VERSION' });
  }
});

test('Cafeteria 모드는 1.20.1, 1.21.4, 26.3, 26.4, 26.4.1 에 있다', () => {
  assert.deepEqual(SUPPORTED_MINECRAFT.filter(hasCafeteria), ['1.20.1', '1.21.4', '26.3', '26.4', '26.4.1']);
  assert.equal(hasCafeteria('1.20.1'), true);
});

test('옵티파인의 pins: 바닐라 위에 옵티파인 라이브러리 둘과 launchwrapper 실행 구성', () => {
  const pins = pinsFor('1.21.4', 'optifine');
  assert.equal(pins.fabric, null);
  assert.equal(pins.minecraftVersion, '1.21.4');
  assert.equal(pins.version.sha1, 'c88775961e316f2be09859c54e13017660ee7770');
  assert.deepEqual(pins.optifine.libraries, [
    { name: 'optifine:OptiFine:1.21.4_HD_U_J3', path: 'optifine/OptiFine/1.21.4_HD_U_J3/OptiFine-1.21.4_HD_U_J3.jar' },
    { name: 'optifine:launchwrapper-of:2.3', path: 'optifine/launchwrapper-of/2.3/launchwrapper-of-2.3.jar' },
  ]);
  assert.equal(pins.optifine.mainClass, 'net.minecraft.launchwrapper.Launch');
  assert.equal(pins.optifine.tweakClass, 'optifine.OptiFineTweaker');
  assert.deepEqual(
    { build: pins.optifine.build, fileName: pins.optifine.fileName, size: pins.optifine.size, sha1: pins.optifine.sha1, libraryDigest: pins.optifine.libraryDigest },
    { build: 'HD_U_J3', fileName: 'OptiFine_1.21.4_HD_U_J3.jar', size: 7423659, sha1: 'bcc6a7a140320566a985b1499a59fcb085255d14', libraryDigest: '8201ba68c2f72bb53824b941188906559b99320e' },
  );
  assert.equal(pinsFor('1.20.1', 'optifine').optifine.libraries[0].path, 'optifine/OptiFine/1.20.1_HD_U_I6/OptiFine-1.20.1_HD_U_I6.jar');
  assert.equal(pinsFor('1.20.1', 'optifine').runtime.component, 'java-runtime-gamma');
  assert.equal(pinsFor('1.21.4', 'fabric').optifine, null);
  assert.equal(pinsFor('1.21.4', 'vanilla').optifine, null);
});

test('옵티파인 정식판이 없는 26.3 은 OPTIFINE_UNSUPPORTED', () => {
  assert.throws(() => pinsFor('26.3', 'optifine'), { code: 'OPTIFINE_UNSUPPORTED', message: 'Minecraft 26.3 용 옵티파인이 아직 나오지 않았습니다. 나오면 런처 업데이트 후 플레이할 수 있습니다.' });
  assert.throws(() => versionId('26.3', 'optifine'), { code: 'OPTIFINE_UNSUPPORTED' });
  assert.deepEqual(SUPPORTED_MINECRAFT.filter(hasOptiFine), ['1.20.1', '1.21.4']);
  assert.throws(() => hasOptiFine('1.19.2'), { code: 'BAD_VERSION' });
});

test('버전 id: 옵티파인은 <버전>-OptiFine_<판> (옵티파인 설치기와 같은 이름)', () => {
  assert.equal(versionId('1.20.1', 'optifine'), '1.20.1-OptiFine_HD_U_I6');
  assert.equal(versionId('1.21.4', 'optifine'), '1.21.4-OptiFine_HD_U_J3');
});
