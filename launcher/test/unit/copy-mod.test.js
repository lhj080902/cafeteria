'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { test } = require('node:test');
const { copyMods, pickJar } = require('../../scripts/copy-mod');
const { tempDir } = require('./helpers');

test('pickJar 는 그 버전의 가장 새 jar 를 고른다', () => {
  const entries = [
    { name: 'cafeteria-client-2.0.9+26.3.jar', mtimeMs: 100 },
    { name: 'cafeteria-client-2.1.0+26.3.jar', mtimeMs: 300 },
    { name: 'cafeteria-client-2.1.0+26.3-sources.jar', mtimeMs: 400 },
    { name: 'cafeteria-client-2.1.0+1.21.4.jar', mtimeMs: 500 },
    { name: 'cafeteria-client-2.1.0+26.4.jar', mtimeMs: 600 },
    { name: 'cafeteria-client-2.1.0+26.4.1.jar', mtimeMs: 650 },
  ];
  assert.equal(pickJar(entries, '26.3'), 'cafeteria-client-2.1.0+26.3.jar');
  assert.equal(pickJar(entries, '1.21.4'), 'cafeteria-client-2.1.0+1.21.4.jar');
  assert.equal(pickJar(entries, '26.4'), 'cafeteria-client-2.1.0+26.4.jar');
  assert.equal(pickJar(entries, '26.4.1'), 'cafeteria-client-2.1.0+26.4.1.jar');
  assert.equal(pickJar([...entries, { name: 'cafeteria-client-2.1.0+1.20.1.jar', mtimeMs: 700 }], '1.20.1'), 'cafeteria-client-2.1.0+1.20.1.jar');
});

test('pickJar 는 없으면 null', () => {
  assert.equal(pickJar([{ name: 'cafeteria-client-2.1.0+1.21.4.jar', mtimeMs: 1 }], '26.3'), null);
  assert.equal(pickJar([], '26.3'), null);
});

function writeLibs(root, folder, names) {
  const libs = path.join(root, folder, 'build', 'libs');
  fs.mkdirSync(libs, { recursive: true });

  for (const name of names) {
    fs.writeFileSync(path.join(libs, name), name);
  }
}

test('copyMods 는 다섯 버전 jar 를 하나씩 넣고 예전 jar 를 지운다 (26.4 와 26.4.1 은 mod-26.4 가 함께 만든다)', (t) => {
  const root = path.join(tempDir(t), '한글 폴더');
  const resourcesDir = path.join(root, 'resources');
  writeLibs(root, 'mod', ['cafeteria-client-2.1.0+1.21.4.jar', 'cafeteria-client-2.1.0+1.21.4-sources.jar']);
  writeLibs(root, 'mod-26.3', ['cafeteria-client-2.1.0+26.3.jar']);
  writeLibs(root, 'mod-26.4', ['cafeteria-client-2.1.0+26.4.jar', 'cafeteria-client-2.1.0+26.4.1.jar']);
  writeLibs(root, 'mod-1.20.1', ['cafeteria-client-2.1.0+1.20.1.jar', 'cafeteria-client-2.1.0+1.20.1-sources.jar']);
  fs.mkdirSync(path.join(resourcesDir, 'mods'), { recursive: true });
  fs.writeFileSync(path.join(resourcesDir, 'mods', 'cafeteria-client-1.0.0+1.21.4.jar'), 'old');

  const copied = copyMods({ root, resourcesDir, version: '2.1.0' });
  assert.deepEqual(copied.sort(), [
    'cafeteria-client-2.1.0+1.20.1.jar',
    'cafeteria-client-2.1.0+1.21.4.jar',
    'cafeteria-client-2.1.0+26.3.jar',
    'cafeteria-client-2.1.0+26.4.1.jar',
    'cafeteria-client-2.1.0+26.4.jar',
  ]);
  assert.deepEqual(fs.readdirSync(path.join(resourcesDir, 'mods')).sort(), copied.sort());
});

test('한 버전 jar 가 없으면 실패하고 resources/mods 를 그대로 둔다', (t) => {
  const root = tempDir(t);
  const resourcesDir = path.join(root, 'resources');
  writeLibs(root, 'mod', ['cafeteria-client-2.1.0+1.21.4.jar']);
  writeLibs(root, 'mod-26.3', ['cafeteria-client-2.1.0+26.3.jar']);
  writeLibs(root, 'mod-1.20.1', ['cafeteria-client-2.1.0+1.20.1.jar']);
  fs.mkdirSync(path.join(resourcesDir, 'mods'), { recursive: true });
  fs.writeFileSync(path.join(resourcesDir, 'mods', 'cafeteria-client-1.0.0+1.21.4.jar'), 'old');

  assert.throws(
    () => copyMods({ root, resourcesDir, version: '2.1.0' }),
    { message: '모드 jar 를 찾을 수 없습니다: mod-26.4/build/libs — 먼저 mod-26.4 에서 "./gradlew build" 를 실행해 주세요.' },
  );
  assert.deepEqual(fs.readdirSync(path.join(resourcesDir, 'mods')), ['cafeteria-client-1.0.0+1.21.4.jar']);
});

test('26.4 만 빌드하고 26.4.1 을 빌드하지 않았으면 그 빌드 명령을 알려 주며 실패한다', (t) => {
  const root = tempDir(t);
  const resourcesDir = path.join(root, 'resources');
  writeLibs(root, 'mod', ['cafeteria-client-2.1.0+1.21.4.jar']);
  writeLibs(root, 'mod-26.3', ['cafeteria-client-2.1.0+26.3.jar']);
  writeLibs(root, 'mod-26.4', ['cafeteria-client-2.1.0+26.4.jar']);
  writeLibs(root, 'mod-1.20.1', ['cafeteria-client-2.1.0+1.20.1.jar']);
  fs.mkdirSync(path.join(resourcesDir, 'mods'), { recursive: true });
  fs.writeFileSync(path.join(resourcesDir, 'mods', 'cafeteria-client-1.0.0+1.21.4.jar'), 'old');

  assert.throws(
    () => copyMods({ root, resourcesDir, version: '2.1.0' }),
    { message: '모드 jar 를 찾을 수 없습니다: mod-26.4/build/libs — 먼저 mod-26.4 에서 "./gradlew build -Pminecraft_version=26.4.1" 를 실행해 주세요.' },
  );
  assert.deepEqual(fs.readdirSync(path.join(resourcesDir, 'mods')), ['cafeteria-client-1.0.0+1.21.4.jar']);
});

test('1.20.1 jar 가 없으면 실패하고 resources/mods 를 그대로 둔다', (t) => {
  const root = tempDir(t);
  const resourcesDir = path.join(root, 'resources');
  writeLibs(root, 'mod', ['cafeteria-client-2.1.0+1.21.4.jar']);
  writeLibs(root, 'mod-26.3', ['cafeteria-client-2.1.0+26.3.jar']);
  writeLibs(root, 'mod-26.4', ['cafeteria-client-2.1.0+26.4.jar', 'cafeteria-client-2.1.0+26.4.1.jar']);
  fs.mkdirSync(path.join(resourcesDir, 'mods'), { recursive: true });
  fs.writeFileSync(path.join(resourcesDir, 'mods', 'cafeteria-client-1.0.0+1.21.4.jar'), 'old');

  assert.throws(
    () => copyMods({ root, resourcesDir, version: '2.1.0' }),
    { message: '모드 jar 를 찾을 수 없습니다: mod-1.20.1/build/libs — 먼저 mod-1.20.1 에서 "./gradlew build" 를 실행해 주세요.' },
  );
  assert.deepEqual(fs.readdirSync(path.join(resourcesDir, 'mods')), ['cafeteria-client-1.0.0+1.21.4.jar']);
});

test('jar 의 버전이 런처 버전과 다르면 실패하고 resources/mods 를 그대로 둔다', (t) => {
  const root = tempDir(t);
  const resourcesDir = path.join(root, 'resources');
  writeLibs(root, 'mod', ['cafeteria-client-2.1.0+1.21.4.jar']);
  writeLibs(root, 'mod-26.3', ['cafeteria-client-2.1.0+26.3.jar']);
  writeLibs(root, 'mod-26.4', ['cafeteria-client-2.0.0+26.4.jar']);
  writeLibs(root, 'mod-1.20.1', ['cafeteria-client-2.1.0+1.20.1.jar']);
  fs.mkdirSync(path.join(resourcesDir, 'mods'), { recursive: true });
  fs.writeFileSync(path.join(resourcesDir, 'mods', 'cafeteria-client-1.0.0+1.21.4.jar'), 'old');

  assert.throws(
    () => copyMods({ root, resourcesDir, version: '2.1.0' }),
    { message: '모드 jar 의 버전이 런처 버전(2.1.0)과 다릅니다: mod-26.4/build/libs/cafeteria-client-2.0.0+26.4.jar — 먼저 mod-26.4 에서 "./gradlew build" 를 실행해 주세요.' },
  );
  assert.deepEqual(fs.readdirSync(path.join(resourcesDir, 'mods')), ['cafeteria-client-1.0.0+1.21.4.jar']);
});

test('version 을 주지 않으면 launcher/package.json 의 버전을 쓴다', (t) => {
  const root = tempDir(t);
  const resourcesDir = path.join(root, 'resources');
  const { version } = require('../../package.json');
  writeLibs(root, 'mod', [`cafeteria-client-${version}+1.21.4.jar`]);
  writeLibs(root, 'mod-26.3', [`cafeteria-client-${version}+26.3.jar`]);
  writeLibs(root, 'mod-26.4', [`cafeteria-client-${version}+26.4.jar`, `cafeteria-client-${version}+26.4.1.jar`]);
  writeLibs(root, 'mod-1.20.1', [`cafeteria-client-${version}+1.20.1.jar`]);
  assert.equal(copyMods({ root, resourcesDir }).length, 5);
});
