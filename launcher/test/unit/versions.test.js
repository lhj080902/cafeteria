'use strict';

const assert = require('node:assert/strict');
const { test } = require('node:test');
const { SUPPORTED_MINECRAFT } = require('../../src/main/constants');
const { fabricProfileUrl, hasCafeteria, pinsFor, versionId } = require('../../src/main/versions');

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
    () => pinsFor('26.4', 'vanilla'),
    () => pinsFor('1.21.4', 'forge'),
    () => pinsFor('__proto__', 'fabric'),
    () => versionId('1.19.2', 'fabric'),
    () => fabricProfileUrl('1.19.2'),
    () => hasCafeteria('1.19.2'),
  ]) {
    assert.throws(call, { code: 'BAD_VERSION' });
  }
});

test('Cafeteria 모드는 1.21.4 에만 있다', () => {
  assert.deepEqual(SUPPORTED_MINECRAFT.filter(hasCafeteria), ['1.21.4']);
  assert.equal(hasCafeteria('26.3'), false);
});
