'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { tempDir } = require('./helpers');
const { PARTS, DEFAULT_PARTS, availableParts, isFresh, importSettings } = require('../../src/main/profile-settings-import');

const profile = (id, dir, extra = {}) => ({ id, name: id, minecraft: '1.21.4', loader: 'fabric', dir, javaPath: '', createdAt: 0, lastPlayed: 0, ...extra });
const put = (dir, rel, content) => {
  const file = path.join(dir, rel);
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, content);
};
const read = (dir, rel) => fs.readFileSync(path.join(dir, rel));
const has = (dir, rel) => fs.existsSync(path.join(dir, rel));
const never = async () => false;
const ALL = { cafeteria: true, keys: true, options: true, servers: true };

function setup(t) {
  const root = tempDir(t, '한글 폴더 ');
  const src = path.join(root, '원본 프로필');
  const dst = path.join(root, 'dst');
  fs.mkdirSync(src);
  fs.mkdirSync(dst);
  return { src, dst, source: profile('a', src), target: profile('b', dst) };
}

const SRC_OPTIONS = 'version:4189\nkey_key.attack:key.mouse.right\nguiScale:3\nresourcePacks:["src"]\n';
const DST_OPTIONS = 'version:4300\nkey_key.attack:key.mouse.left\nguiScale:1\nresourcePacks:["dst"]\nonlyHere:1\n';

test('상수', () => {
  assert.deepEqual(PARTS, ['cafeteria', 'keys', 'options', 'servers']);
  assert.deepEqual(DEFAULT_PARTS, { cafeteria: true, keys: true, options: true, servers: false });
});

test('네 묶음을 모두 고르면 cafeteria.json·servers.dat 는 같은 내용, options.txt 는 합쳐진다', async (t) => {
  const { src, dst, source, target } = setup(t);
  const servers = Buffer.from([0, 255, 1, 128, 10, 13]);
  put(src, 'config/cafeteria.json', '{"a":1}');
  put(src, 'servers.dat', servers);
  put(src, 'options.txt', SRC_OPTIONS);
  put(dst, 'options.txt', DST_OPTIONS);

  const result = await importSettings({ source, target, parts: ALL, isTargetRunning: never });
  assert.deepEqual(result, { copied: ['cafeteria', 'keys', 'options', 'servers'] });
  assert.equal(read(dst, 'config/cafeteria.json').toString(), '{"a":1}');
  assert.deepEqual(read(dst, 'servers.dat'), servers);
  assert.equal(
    read(dst, 'options.txt').toString(),
    'version:4189\nkey_key.attack:key.mouse.right\nguiScale:3\nresourcePacks:["dst"]\nonlyHere:1\n',
  );
});

test('조작키만 고르면 받는 쪽 options.txt 의 key_ 줄만 바뀐다', async (t) => {
  const { src, dst, source, target } = setup(t);
  put(src, 'options.txt', SRC_OPTIONS);
  put(dst, 'options.txt', DST_OPTIONS);

  const result = await importSettings({ source, target, parts: { keys: true }, isTargetRunning: never });
  assert.deepEqual(result, { copied: ['keys'] });
  assert.equal(
    read(dst, 'options.txt').toString(),
    'version:4189\nkey_key.attack:key.mouse.right\nguiScale:1\nresourcePacks:["dst"]\nonlyHere:1\n',
  );
  assert.equal(has(dst, 'config/cafeteria.json'), false);
});

test('FastPack 기록과 서버 팩 순서 파일은 복사되지 않는다', async (t) => {
  const { src, dst, source, target } = setup(t);
  put(src, 'config/cafeteria.json', '{}');
  put(src, 'config/fastpack-lastpack.properties', 'x=1');
  put(src, 'config/cafeteria-server-pack-order.json', '[]');
  put(src, 'downloads/a.zip', 'z');
  await importSettings({ source, target, parts: { cafeteria: true }, isTargetRunning: never });
  assert.equal(has(dst, 'config/cafeteria.json'), true);
  assert.equal(has(dst, 'config/fastpack-lastpack.properties'), false);
  assert.equal(has(dst, 'config/cafeteria-server-pack-order.json'), false);
  assert.equal(has(dst, 'downloads'), false);
});

test('바꾸기 전 받는 쪽 파일이 .bak 으로 남는다 (없던 파일은 .bak 이 없다)', async (t) => {
  const { src, dst, source, target } = setup(t);
  put(src, 'config/cafeteria.json', 'new');
  put(src, 'options.txt', SRC_OPTIONS);
  put(dst, 'config/cafeteria.json', 'old');
  put(dst, 'options.txt', DST_OPTIONS);
  await importSettings({ source, target, parts: { cafeteria: true, keys: true }, isTargetRunning: never });
  assert.equal(read(dst, 'config/cafeteria.json.bak').toString(), 'old');
  assert.equal(read(dst, 'options.txt.bak').toString(), DST_OPTIONS);
  assert.equal(has(dst, 'servers.dat.bak'), false);
});

test('받는 쪽 게임이 켜져 있으면 GAME_RUNNING 이고 아무 파일도 바뀌지 않는다', async (t) => {
  const { src, dst, source, target } = setup(t);
  put(src, 'config/cafeteria.json', 'new');
  put(dst, 'config/cafeteria.json', 'old');
  await assert.rejects(
    importSettings({ source, target, parts: { cafeteria: true }, isTargetRunning: async () => true }),
    { code: 'GAME_RUNNING' },
  );
  assert.equal(read(dst, 'config/cafeteria.json').toString(), 'old');
  assert.equal(has(dst, 'config/cafeteria.json.bak'), false);
});

test('원본에 cafeteria.json 이 없는데 고르면 NO_SOURCE_PART, availableParts 는 false', async (t) => {
  const { src, dst, source, target } = setup(t);
  put(src, 'servers.dat', 'x');
  put(src, 'options.txt', 'key_a:1\n');
  put(dst, 'servers.dat', 'old');
  assert.deepEqual(await availableParts(src), { cafeteria: false, keys: true, options: false, servers: true });
  await assert.rejects(
    importSettings({ source, target, parts: { cafeteria: true, servers: true }, isTargetRunning: never }),
    { code: 'NO_SOURCE_PART' },
  );
  assert.equal(read(dst, 'servers.dat').toString(), 'old');
});

test('같은 프로필(같은 id, 같은 폴더)이면 BAD_REQUEST', async (t) => {
  const { src, source } = setup(t);
  put(src, 'config/cafeteria.json', '{}');
  const parts = { cafeteria: true };
  await assert.rejects(importSettings({ source, target: { ...source }, parts, isTargetRunning: never }), { code: 'BAD_REQUEST' });
  await assert.rejects(
    importSettings({ source, target: profile('z', path.join(src, '..', '원본 프로필')), parts, isTargetRunning: never }),
    { code: 'BAD_REQUEST' },
  );
});

test('고른 묶음이 없으면 BAD_REQUEST, 참이 아닌 값은 고르지 않은 것', async (t) => {
  const { source, target } = setup(t);
  await assert.rejects(importSettings({ source, target, parts: {}, isTargetRunning: never }), { code: 'BAD_REQUEST' });
  await assert.rejects(importSettings({ source, target, parts: { cafeteria: 1, keys: 'yes' }, isTargetRunning: never }), { code: 'BAD_REQUEST' });
});

test('unavailable 프로필은 PROFILE_UNAVAILABLE', async (t) => {
  const { source, target } = setup(t);
  const parts = { cafeteria: true };
  await assert.rejects(importSettings({ source: { ...source, unavailable: true }, target, parts, isTargetRunning: never }), { code: 'PROFILE_UNAVAILABLE' });
  await assert.rejects(importSettings({ source, target: { ...target, unavailable: true }, parts, isTargetRunning: never }), { code: 'PROFILE_UNAVAILABLE' });
});

test('쓰다 실패하면 이미 바꾼 파일을 .bak 으로 되돌리고, 새로 만든 파일은 지운다', async (t) => {
  const { src, dst, source, target } = setup(t);
  put(src, 'config/cafeteria.json', 'new');
  put(src, 'options.txt', SRC_OPTIONS);
  put(src, 'servers.dat', 'srv');
  put(dst, 'config/cafeteria.json', 'old');
  put(dst, 'options.txt', DST_OPTIONS);
  const { writeFileAtomic } = require('../../src/main/fs-util');
  let calls = 0;
  const writeFile = async (file, content) => {
    calls += 1;
    if (calls === 3) throw Object.assign(new Error(`boom ${file}`), { code: 'EPERM' });
    return writeFileAtomic(file, content);
  };
  await assert.rejects(
    importSettings({ source, target, parts: ALL, isTargetRunning: never, writeFile }),
    (error) => error.code === 'SETTINGS_IMPORT_FAILED' && error.details.cause === 'EPERM' && !error.message.includes('boom'),
  );
  assert.equal(read(dst, 'config/cafeteria.json').toString(), 'old');
  assert.equal(read(dst, 'options.txt').toString(), DST_OPTIONS);
  assert.equal(has(dst, 'servers.dat'), false);
});

test('파일 시스템 오류는 경로 없이 한국어로 알린다', async (t) => {
  const { src, dst, source, target } = setup(t);
  put(src, 'config/cafeteria.json', 'new');
  fs.mkdirSync(path.join(dst, 'config/cafeteria.json'), { recursive: true }); // 대상 자리에 폴더
  await assert.rejects(importSettings({ source, target, parts: { cafeteria: true }, isTargetRunning: never }), (error) => {
    assert.equal(error.code, 'SETTINGS_IMPORT_FAILED');
    assert.ok(!error.message.includes(dst) && !JSON.stringify(error.details).includes(dst));
    return /[가-힣]/.test(error.message);
  });
});

test('isFresh 는 새 프로필에서 true, options.txt 가 생기면 false', async (t) => {
  const { dst } = setup(t);
  assert.equal(await isFresh(dst), true);
  put(dst, 'options.txt', 'a:1\n');
  assert.equal(await isFresh(dst), false);
  fs.rmSync(path.join(dst, 'options.txt'));
  put(dst, 'config/cafeteria.json', '{}');
  assert.equal(await isFresh(dst), false);
});
