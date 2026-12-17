'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { test } = require('node:test');
const { ModMetadataCache } = require('../../src/main/mod-metadata');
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

test('읽지 못한 파일은 빈 정보로 답하되 담아 두지 않아서 다음에 다시 읽는다', async (t) => {
  const metadata = new ModMetadataCache();
  const file = path.join(tempDir(t), 'a.jar');
  // 다른 프로그램이 잡고 있어서 열리지 않는 파일처럼, 있다고 들은 파일이 열리지 않는다.
  const stat = { size: 100, mtimeMs: 1000 };
  assert.deepEqual(await metadata.read(file, stat), {});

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
