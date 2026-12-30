'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { test } = require('node:test');
const { ModMetadataCache, gameLabel, wrongGame, versionMeets } = require('../../src/main/mod-metadata');
const { ModManager } = require('../../src/main/mods');
const { makeJar, tempDir } = require('./helpers');

/** 정보를 함께 쓰는 폴더 하나. main.js 처럼 물을 때마다 관리자를 새로 만든다. */
function folder(t, metadata) {
  const gameDir = tempDir(t);
  return { modsDir: path.join(gameDir, 'mods'), list: () => new ModManager(gameDir, { metadata }).list() };
}

test('모드 목록을 다시 받아도 jar 를 다시 읽지 않고, 바뀐 파일만 다시 읽는다', async (t) => {
  const metadata = new ModMetadataCache();
  const { modsDir, list } = folder(t, metadata);
  makeJar(path.join(modsDir, 'a.jar'), { id: 'a', name: 'A', version: '1.0' });
  makeJar(path.join(modsDir, 'b.jar'), { id: 'b', name: 'B', version: '1.0' });
  makeJar(path.join(modsDir, 'c.jar.disabled'), { id: 'c', name: 'C', version: '1.0' });

  const first = await list();
  assert.deepEqual(first.map((mod) => [mod.modId, mod.version]), [['a', '1.0'], ['b', '1.0'], ['c', '1.0']]);
  assert.equal(metadata.reads, 3);
  assert.deepEqual(await list(), first);
  assert.equal(metadata.reads, 3);

  makeJar(path.join(modsDir, 'b.jar'), { id: 'b', name: 'B', version: '2.0-더 긴 버전' });
  assert.deepEqual((await list()).map((mod) => mod.version), ['1.0', '2.0-더 긴 버전', '1.0']);
  assert.equal(metadata.reads, 4);
});

test('같은 jar 를 동시에 물어도 한 번만 읽는다', async (t) => {
  const metadata = new ModMetadataCache();
  const { modsDir, list } = folder(t, metadata);
  makeJar(path.join(modsDir, 'a.jar'), { id: 'a' });
  await Promise.all([list(), list(), list()]);
  assert.equal(metadata.reads, 1);
});

test('목록에서 사라진 파일의 정보는 버리고, 다른 프로필 폴더의 것은 둔다', async (t) => {
  const metadata = new ModMetadataCache();
  const { modsDir, list } = folder(t, metadata);
  const other = folder(t, metadata);
  const file = path.join(modsDir, 'a.jar');
  makeJar(path.join(modsDir, 'b.jar'), { id: 'b' });
  makeJar(path.join(other.modsDir, 'other.jar'), { id: 'other' });
  // 크기와 수정 시각이 같은 파일로 되살려서, 다시 읽는 까닭이 "버렸다" 하나뿐이게 한다.
  const put = () => {
    makeJar(file, { id: 'a' });
    fs.utimesSync(file, 1000, 1000);
  };
  put();
  await list();
  await other.list();
  assert.equal(metadata.reads, 3);

  fs.rmSync(file);
  await list();
  put();
  await list();
  assert.equal(metadata.reads, 4, '사라졌던 파일은 다시 읽는다');
  await other.list();
  assert.equal(metadata.reads, 4, '다른 폴더의 정보는 그대로 있다');
});

test('읽지 못한 파일은 읽지 못했다고만 답하고, 담아 두지 않아서 다음에 다시 읽는다', async (t) => {
  const metadata = new ModMetadataCache();
  const file = path.join(tempDir(t), 'a.jar');
  // 다른 프로그램이 잡고 있어서 열리지 않는 파일처럼, 있다고 들은 파일이 열리지 않는다.
  const stat = { size: 100, mtimeMs: 1000 };
  assert.deepEqual(await metadata.read(file, stat), { unreadable: true });

  makeJar(file, { id: 'a' });
  assert.equal((await metadata.read(file, stat)).id, 'a');
});

test('zip 이 아닌 파일과 Fabric 모드가 아닌 jar 는 빈 정보이고, 다시 읽지 않는다', async (t) => {
  const metadata = new ModMetadataCache();
  const { modsDir, list } = folder(t, metadata);
  makeJar(path.join(modsDir, 'not-fabric.jar'), null);
  fs.writeFileSync(path.join(modsDir, 'broken.jar'), 'zip 이 아님');

  assert.deepEqual((await list()).map((mod) => [mod.name, mod.modId]), [['broken.jar', undefined], ['not-fabric.jar', undefined]]);
  await list();
  assert.equal(metadata.reads, 2);
});

test('모드가 적어 둔 Minecraft 버전이 확실히 다를 때만 다른 버전용으로 본다', () => {
  const wrong = ['1.20.1', '=1.20.1', '~1.20.1', '1.20.x', '1.20.*', '>=1.20 <1.21', '>1.21.4', '<1.21.4', '<=1.21.3', '>=1.21.5', '^1.22', '~1.21.5', '26.3', ['1.20.1', '1.20.4'], ['1.20.1', '>=1.21.5-']];

  for (const depends of wrong) {
    assert.equal(wrongGame(depends, '1.21.4'), true, JSON.stringify(depends));
  }

  const fine = ['1.21.4', '=1.21.4', '>=1.21', '1.21.x', '1.x', '~1.21', '~1.21.4', '^1.20', '*', '>=1.21 <1.21.5', '<=1.21.4', ['1.20.1', '1.21.4'], '>=1.21.4+build', ' >=1.21   <1.22 '];

  for (const depends of fine) {
    assert.equal(wrongGame(depends, '1.21.4'), false, JSON.stringify(depends));
  }

  // 자리가 둘뿐인 버전(26.3)도 같은 규칙으로 본다.
  assert.equal(wrongGame('26.3.x', '26.3'), false);
  assert.equal(wrongGame('>=26.3', '26.3'), false);
  assert.equal(wrongGame('26.4', '26.3'), true);
});

test('스냅샷 표시(-)가 붙은 버전도 정식판 기준으로 맞게 본다', () => {
  // 정식판은 같은 번호의 스냅샷보다 새것이다 (1.21.4 > 1.21.4-rc.1 > 1.21.4-).
  for (const depends of ['>=1.21-', '>=1.21- <1.21.5', '>=1.21.4-', '>1.21.4-rc.1', '~1.21.4-', '>=1.21.2-alpha.24.33.a', ['1.20.1', '>=1.21.2- <1.21.5-']]) {
    assert.equal(wrongGame(depends, '1.21.4'), false, JSON.stringify(depends));
  }

  for (const depends of ['<1.21.4-', '<=1.21.4-rc.1', '>=1.20- <1.21-', '1.21.4-rc.1']) {
    assert.equal(wrongGame(depends, '1.21.4'), true, JSON.stringify(depends));
  }
});

test('모드 버전의 조건: 맞으면 true, 안 맞으면 false, 모르는 꼴이면 null', () => {
  for (const [condition, version, expected] of [
    ['*', '아무거나', true],
    ['<1.8.7', '1.8.6-beta.1+mc1.21.4', true],
    ['<1.8.7', '1.8.8+mc1.21.4', false],
    ['>=0.6.0 <0.6.6', '0.6.5', true],
    [['<1.0', '>=2.0'], '1.5.0', false],
    ['<=0.5.0-beta.3', '0.5.0-beta.12', false],
    ['아무 글', '1.0.0', null],
  ]) {
    assert.equal(versionMeets(condition, version), expected, `${JSON.stringify(condition)} ${version}`);
  }
});

test('모르는 꼴의 버전에는 아무 말도 하지 않는다', () => {
  const unknown = ['', '   ', undefined, null, 5, {}, [], '아무 글', '1.20.1,1.20.2', '>=1.20,<1.21', '1.20.1 || 1.20.2', '>= 1.22', '>=1.20.x', '1.20.1 아무 글', '${minecraft_version}', 'x', '1..20', ['1.20.1', '아무 글'], ['1.20.1', null]];

  for (const depends of unknown) {
    assert.equal(wrongGame(depends, '1.21.4'), false, JSON.stringify(depends));
  }
});

test('다른 버전용 표시: 버전 하나하나를 적어 둔 것만 그 버전을 보여 주고, 범위는 버전을 말하지 않는다', () => {
  assert.equal(gameLabel('1.20.1'), '1.20.1 용');
  assert.equal(gameLabel('=1.20.1'), '1.20.1 용');
  assert.equal(gameLabel('~1.20.1'), '1.20.1 용');
  assert.equal(gameLabel('~1.20.1-'), '1.20.1 용');
  assert.equal(gameLabel('1.20.x'), '1.20.x 용');
  assert.equal(gameLabel(['1.20.1', '1.20.4']), '1.20.1, 1.20.4 용');
  assert.equal(gameLabel(['1.20', '1.20.1', '1.20.2', '1.20.3']), null);
  assert.equal(gameLabel('>=1.20 <1.21'), null);
  assert.equal(gameLabel(['1.20.1', '>=1.20.4']), null);
  assert.equal(gameLabel('아무 글'), null);
  assert.equal(gameLabel(undefined), null);
});
