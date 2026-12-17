'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const crypto = require('node:crypto');
const fs = require('node:fs');
const fsp = require('node:fs/promises');
const path = require('node:path');
const { makeJar, tempDir } = require('./helpers');
const { ModManager } = require('../../src/main/mods');
const { TEMPORARY_PREFIX } = require('../../src/main/profile');
const { createBackup, listBackups } = require('../../src/main/settings-backups');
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
  assert.deepEqual(PARTS, ['cafeteria', 'keys', 'options', 'servers', 'mods']);
  assert.deepEqual(DEFAULT_PARTS, { cafeteria: true, keys: true, options: true, servers: false, mods: true });
});

test('네 묶음을 모두 고르면 Cafeteria 설정·servers.dat 는 같은 내용, options.txt 는 합쳐진다', async (t) => {
  const { src, dst, source, target } = setup(t);
  const servers = Buffer.from([0, 255, 1, 128, 10, 13]);
  put(src, 'config/cafeteria.json', '{"a":1}');
  put(src, 'servers.dat', servers);
  put(src, 'options.txt', SRC_OPTIONS);
  put(dst, 'options.txt', DST_OPTIONS);

  const result = await importSettings({ source, target, parts: ALL, isTargetRunning: never });
  assert.deepEqual(result, { copied: ['cafeteria', 'keys', 'options', 'servers'] });
  assert.deepEqual(JSON.parse(read(dst, 'config/cafeteria.json').toString()), { a: 1, hinted: false });
  assert.deepEqual(read(dst, 'servers.dat'), servers);
  assert.equal(
    read(dst, 'options.txt').toString(),
    'version:4300\nkey_key.attack:key.mouse.right\nguiScale:3\nresourcePacks:["dst"]\nonlyHere:1\n',
  );
});

test('다른 프로필의 Cafeteria 설정을 가져와도 받는 쪽 전체 스위치는 그대로다', async (t) => {
  const modules = { zoom: { enabled: true } };
  const cases = [
    { from: { enabled: false, modules }, mine: { enabled: true, modules: {} }, after: { enabled: true, modules } },
    { from: { enabled: false, hinted: true, modules }, mine: null, after: { modules, hinted: false } },
    { from: { modules }, mine: { enabled: false, modules: {} }, after: { enabled: false, modules } },
  ];

  for (const { from, mine, after } of cases) {
    const { src, dst, source, target } = setup(t);
    put(src, 'config/cafeteria.json', JSON.stringify(from));
    if (mine) put(dst, 'config/cafeteria.json', JSON.stringify(mine));
    await importSettings({ source, target, parts: { cafeteria: true }, isTargetRunning: never });
    assert.deepEqual(JSON.parse(read(dst, 'config/cafeteria.json').toString()), after, JSON.stringify({ from, mine }));
  }
});

test('조작키만 고르면 받는 쪽 options.txt 의 key_ 줄만 바뀐다', async (t) => {
  const { src, dst, source, target } = setup(t);
  put(src, 'options.txt', SRC_OPTIONS);
  put(dst, 'options.txt', DST_OPTIONS);

  const result = await importSettings({ source, target, parts: { keys: true }, isTargetRunning: never });
  assert.deepEqual(result, { copied: ['keys'] });
  assert.equal(
    read(dst, 'options.txt').toString(),
    'version:4300\nkey_key.attack:key.mouse.right\nguiScale:1\nresourcePacks:["dst"]\nonlyHere:1\n',
  );
  assert.equal(has(dst, 'config/cafeteria.json'), false);
});

test('다른 버전끼리는 두 프로필의 Minecraft 버전으로 합치고, 받는 버전에 없는 키는 받는 쪽 줄을 두고 skippedKeys 로 알린다', async (t) => {
  const { src, dst, source, target } = setup(t);
  source.minecraft = '26.4';
  put(src, 'options.txt', 'version:5136\nkey_key.inventory:key.keyboard.keypad.period\nkey_key.drop:key.keyboard.lang1\nkey_key.otherPlayers:key.keyboard.i\n');
  put(dst, 'options.txt', 'version:4189\ngraphicsMode:2\nkey_key.inventory:key.keyboard.e\nkey_key.drop:key.keyboard.q\nkey_key.socialInteractions:key.keyboard.p\n');

  const result = await importSettings({ source, target, parts: { keys: true }, isTargetRunning: never });
  assert.deepEqual(result, { copied: ['keys'], skippedKeys: ['key.drop'] });
  assert.equal(
    read(dst, 'options.txt').toString(),
    'version:4189\ngraphicsMode:2\nkey_key.inventory:key.keyboard.keypad.decimal\nkey_key.drop:key.keyboard.q\nkey_key.socialInteractions:key.keyboard.i\n',
  );
});

test('FastPack 기록과 서버 팩 순서 파일은 복사되지 않는다', async (t) => {
  const { src, dst, source, target } = setup(t);
  put(src, 'config/cafeteria.json', '{}');
  put(src, 'config/fastpack-lastpack.properties', 'x=1');
  put(src, 'config/cafeteria-fastpack-seconds', '8.4');
  put(src, 'config/cafeteria-server-pack-order.json', '[]');
  put(src, 'downloads/a.zip', 'z');
  await importSettings({ source, target, parts: { cafeteria: true }, isTargetRunning: never });
  assert.equal(has(dst, 'config/cafeteria.json'), true);
  assert.equal(has(dst, 'config/fastpack-lastpack.properties'), false);
  assert.equal(has(dst, 'config/cafeteria-fastpack-seconds'), false);
  assert.equal(has(dst, 'config/cafeteria-server-pack-order.json'), false);
  assert.equal(has(dst, 'downloads'), false);
});

test('바꾸기 전 받는 쪽 파일이 백업 하나로 남는다 (.bak 은 생기지 않고, 없던 파일은 absent)', async (t) => {
  const { src, dst, source, target } = setup(t);
  put(src, 'config/cafeteria.json', 'new');
  put(src, 'options.txt', SRC_OPTIONS);
  put(dst, 'config/cafeteria.json', 'old');
  put(dst, 'options.txt', DST_OPTIONS);
  await importSettings({ source, target, parts: { cafeteria: true, keys: true, servers: false }, isTargetRunning: never });
  assert.equal(has(dst, 'config/cafeteria.json.bak'), false);
  assert.equal(has(dst, 'options.txt.bak'), false);
  const list = await listBackups(dst);
  assert.equal(list.length, 1);
  assert.equal(list[0].kind, 'profile-import');
  assert.equal(list[0].from, source.name);
  assert.deepEqual(list[0].files.sort(), ['config/cafeteria.json', 'options.txt']);
  assert.equal(read(dst, `.cafeteria-backups/${list[0].id}/files/config/cafeteria.json`).toString(), 'old');
  assert.equal(read(dst, `.cafeteria-backups/${list[0].id}/files/options.txt`).toString(), DST_OPTIONS);
});

test('없던 파일을 만든 가져오기는 되돌리면 그 파일이 다시 없어진다', async (t) => {
  const { src, dst, source, target } = setup(t);
  put(src, 'servers.dat', 'srv');
  await importSettings({ source, target, parts: { servers: true }, isTargetRunning: never });
  assert.equal(has(dst, 'servers.dat'), true);
  const [entry] = await listBackups(dst);
  await require('../../src/main/settings-backups').restoreBackup(dst, entry.id);
  assert.equal(has(dst, 'servers.dat'), false);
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
  assert.deepEqual(await listBackups(dst), [], '거절됐으면 백업도 만들지 않는다');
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

test('쓰다 실패하면 이미 바꾼 파일을 원래대로 되돌리고, 새로 만든 파일은 지운다', async (t) => {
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
  assert.equal(has(dst, 'config/cafeteria.json.bak'), false);
  assert.deepEqual(await listBackups(dst), [], '아무것도 바뀌지 않았으므로 이번 백업은 남기지 않는다');
});

test('백업이 다섯 개일 때 가져오기가 실패하면 다섯 개가 모두 그대로 남는다', async (t) => {
  const { src, dst, source, target } = setup(t);
  put(src, 'config/cafeteria.json', 'new');
  put(src, 'servers.dat', 'srv');
  put(dst, 'config/cafeteria.json', 'old');
  const ids = [];
  for (let i = 1; i <= 5; i += 1) ids.push(await createBackup(dst, ['config/cafeteria.json'], { kind: 'settings-file' }));
  const { writeFileAtomic } = require('../../src/main/fs-util');
  let calls = 0;
  const writeFile = async (file, content) => {
    calls += 1;
    if (calls === 2) throw Object.assign(new Error('boom'), { code: 'EPERM' });
    return writeFileAtomic(file, content);
  };
  await assert.rejects(importSettings({ source, target, parts: { cafeteria: true, servers: true }, isTargetRunning: never, writeFile }), { code: 'SETTINGS_IMPORT_FAILED' });
  assert.deepEqual((await listBackups(dst)).map((entry) => entry.id), [...ids].reverse());
  assert.equal(read(dst, 'config/cafeteria.json').toString(), 'old');

  // 성공하면 그때 가장 옛 것이 밀려난다
  await importSettings({ source, target, parts: { cafeteria: true }, isTargetRunning: never });
  const list = await listBackups(dst);
  assert.equal(list.length, 5);
  assert.equal(list[0].kind, 'profile-import');
  assert.ok(!list.some((entry) => entry.id === ids[0]));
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

// ---- 모드 항목 ----

const sha1Of = (file) => crypto.createHash('sha1').update(fs.readFileSync(file)).digest('hex');
const modsOf = (dir) => fs.readdirSync(path.join(dir, 'mods')).filter((name) => !name.startsWith(TEMPORARY_PREFIX)).sort();
const tempLeft = (dir) => fs.readdirSync(path.join(dir, 'mods')).filter((name) => name.startsWith(TEMPORARY_PREFIX));

function modsSetup(t, sourceVersion = '1.21.4', targetVersion = '1.21.4') {
  const { src, dst, source, target } = setup(t);
  source.minecraft = sourceVersion;
  target.minecraft = targetVersion;
  fs.mkdirSync(path.join(src, 'mods'));
  fs.mkdirSync(path.join(dst, 'mods'));
  const put = (name, id) => makeJar(path.join(src, 'mods', name), { schemaVersion: 1, id, version: '1.0' });
  const mods = { sourceManager: new ModManager(src), targetManager: new ModManager(dst), targetHasCafeteria: false, modrinth: null, download: null, onProgress: () => {} };
  return { src, dst, source, target, mods, put };
}

/** 가짜 Modrinth: 프로젝트 A 하나. 받는 버전에 a-new.jar 가 있다. */
function fakeSite(t, knownSha1, { noLatest = [] } = {}) {
  const scratch = tempDir(t);
  const jar = fs.readFileSync(makeJar(path.join(scratch, 'a.jar'), { schemaVersion: 1, id: 'a', version: 'new' }));
  const hash = crypto.createHash('sha1').update(jar).digest('hex');
  const info = (title) => ({ projectId: 'A', title, versionId: 'ver-A', version: 'new', fileName: 'a-new.jar', url: 'https://cdn.modrinth.com/A', size: jar.length, hashes: { sha1: hash, sha512: `sha512-${hash}` }, dependencies: [] });
  const calls = { download: 0 };
  return {
    calls,
    modrinth: {
      identifyFiles: async (hashes) => Object.fromEntries(hashes.filter((h) => h === knownSha1 || noLatest.includes(h)).map((h) => [h, { project_id: h === knownSha1 ? 'A' : 'N' }])),
      latestVersionsForFiles: async (hashes) => Object.fromEntries(hashes.filter((h) => h === knownSha1).map((h) => [h, { id: 'ver-A', project_id: 'A' }])),
      resolveFile: async () => info('A'),
      describeVersion: async (version, title) => info(title),
    },
    download: async (url, destination) => {
      calls.download += 1;
      fs.writeFileSync(destination, jar);
    },
  };
}

test('모드만 고르면 같은 버전 모드가 복사되고 copied 에 mods', async (t) => {
  const { src, dst, source, target, mods, put } = modsSetup(t);
  put('a.jar', 'a');
  const result = await importSettings({ source, target, parts: { mods: true }, isTargetRunning: never, mods });
  assert.deepEqual(result.copied, ['mods']);
  assert.deepEqual(result.mods, { moved: ['a.jar'], updated: 0, dependencies: 0, present: 0, noVersion: [], failed: [], notice: [] });
  assert.deepEqual(modsOf(dst), ['a.jar']);
  assert.equal(sha1Of(path.join(dst, 'mods', 'a.jar')), sha1Of(path.join(src, 'mods', 'a.jar')));
  assert.deepEqual(tempLeft(dst), []);
});

test('모드를 가져올 때 보내는 쪽 jar 는 한 번만 해시한다', async (t) => {
  const { source, target, mods, put } = modsSetup(t);
  const jar = put('a.jar', 'a');
  const read = t.mock.method(fs, 'createReadStream');
  await importSettings({ source, target, parts: { mods: true }, isTargetRunning: never, mods });
  assert.equal(read.mock.calls.filter((call) => call.arguments[0] === jar).length, 1);
});

test('설정과 모드를 함께: 다른 버전 모드를 받고 notice 에 사용자 문구', async (t) => {
  const { src, dst, source, target, mods, put } = modsSetup(t, '1.20.1', '1.21.4');
  put('a-old.jar', 'a');
  put('x.jar', 'x');
  put('y.jar', 'y');
  put('z.jar', 'z');
  put('w.jar', 'w');
  put('n.jar', 'n');
  const site = fakeSite(t, sha1Of(path.join(src, 'mods', 'a-old.jar')), { noLatest: [sha1Of(path.join(src, 'mods', 'n.jar'))] });
  fs.writeFileSync(path.join(src, 'servers.dat'), 'S');
  const result = await importSettings({ source, target, parts: { servers: true, mods: true }, isTargetRunning: never, mods: { ...mods, modrinth: site.modrinth, download: site.download } });
  assert.deepEqual(result.copied, ['servers', 'mods']);
  assert.deepEqual(result.mods.moved, ['a-new.jar']);
  assert.equal(result.mods.updated, 1);
  assert.equal(result.mods.failed.length, 4);
  assert.deepEqual(result.mods.noVersion, ['n.jar']);
  assert.equal(result.mods.notice[0], '해당 버전에 맞는 모드가 없습니다. 나중에 다시 시도해주세요: n.jar');
  assert.equal(read(dst, 'servers.dat').toString(), 'S');
  assert.deepEqual(modsOf(dst), ['a-new.jar']);
  assert.equal((await mods.targetManager.readIndex()).files['a-new.jar'].projectId, 'A');
});

test('Fabric 이 아닌 프로필이면 모드를 거절한다', async (t) => {
  const { source, target, mods, put } = modsSetup(t);
  put('a.jar', 'a');
  target.loader = 'vanilla';
  await assert.rejects(importSettings({ source, target, parts: { mods: true }, isTargetRunning: never, mods }), { code: 'BAD_REQUEST', message: 'Fabric 프로필끼리만 모드를 옮길 수 있습니다.' });
  target.loader = 'fabric';
  source.loader = 'optifine';
  await assert.rejects(importSettings({ source, target, parts: { mods: true }, isTargetRunning: never, mods }), { code: 'BAD_REQUEST' });
});

test('옮길 모드가 없으면 NO_SOURCE_PART', async (t) => {
  const { source, target, mods } = modsSetup(t);
  await assert.rejects(importSettings({ source, target, parts: { mods: true }, isTargetRunning: never, mods }), { code: 'NO_SOURCE_PART', message: '옮길 모드가 없습니다.' });
});

test('준비 전 게임이 켜져 있으면 거절하고 아무것도 받지 않는다', async (t) => {
  const { src, dst, source, target, mods, put } = modsSetup(t, '1.20.1', '1.21.4');
  put('a-old.jar', 'a');
  const site = fakeSite(t, sha1Of(path.join(src, 'mods', 'a-old.jar')));
  await assert.rejects(
    importSettings({ source, target, parts: { mods: true }, isTargetRunning: async () => true, mods: { ...mods, modrinth: site.modrinth, download: site.download } }),
    { code: 'GAME_RUNNING' },
  );
  assert.equal(site.calls.download, 0);
  assert.deepEqual(tempLeft(dst), []);
});

test('준비 뒤 게임이 켜졌으면 아무것도 바꾸지 않는다', async (t) => {
  const { src, dst, source, target, mods, put } = modsSetup(t);
  put('a.jar', 'a');
  fs.writeFileSync(path.join(src, 'servers.dat'), 'S');
  fs.writeFileSync(path.join(dst, 'servers.dat'), 'OLD');
  let calls = 0;
  await assert.rejects(
    importSettings({ source, target, parts: { servers: true, mods: true }, isTargetRunning: async () => ++calls === 2, mods }),
    { code: 'GAME_RUNNING' },
  );
  assert.equal(read(dst, 'servers.dat').toString(), 'OLD');
  assert.deepEqual(modsOf(dst), []);
  assert.deepEqual(tempLeft(dst), []);
});

test('모드를 놓다 실패하면 설정도 되돌린다', async (t) => {
  const { src, dst, source, target, mods, put } = modsSetup(t);
  put('a.jar', 'a');
  put('b.jar', 'b');
  fs.writeFileSync(path.join(src, 'servers.dat'), 'S');
  fs.writeFileSync(path.join(dst, 'servers.dat'), 'OLD');
  let calls = 0;
  const rename = async (from, to) => {
    if (++calls === 2) throw Object.assign(new Error('boom C:\\secret'), { code: 'EIO' });
    return fsp.rename(from, to);
  };
  await assert.rejects(
    importSettings({ source, target, parts: { servers: true, mods: true }, isTargetRunning: never, mods: { ...mods, rename } }),
    (error) => error.code === 'SETTINGS_IMPORT_FAILED' && !error.message.includes('secret'),
  );
  assert.equal(read(dst, 'servers.dat').toString(), 'OLD');
  assert.deepEqual(modsOf(dst), []);
  assert.deepEqual(tempLeft(dst), []);
});

test('놓다가 파일이 잠겨 있으면 FILE_IN_USE', async (t) => {
  const { src, dst, source, target, mods, put } = modsSetup(t);
  put('a.jar', 'a');
  fs.writeFileSync(path.join(src, 'servers.dat'), 'S');
  fs.writeFileSync(path.join(dst, 'servers.dat'), 'OLD');
  const rename = async () => {
    throw Object.assign(new Error('busy'), { code: 'EBUSY' });
  };
  await assert.rejects(
    importSettings({ source, target, parts: { servers: true, mods: true }, isTargetRunning: never, mods: { ...mods, rename } }),
    { code: 'FILE_IN_USE', message: '모드 파일을 바꿀 수 없습니다. 게임이 켜져 있으면 끄고 다시 시도해 주세요.' },
  );
  assert.equal(read(dst, 'servers.dat').toString(), 'OLD');
  assert.deepEqual(modsOf(dst), []);
});

test('모드 준비 중 네트워크 오류면 설정도 쓰지 않는다', async (t) => {
  const { src, dst, source, target, mods, put } = modsSetup(t, '1.20.1', '1.21.4');
  put('a-old.jar', 'a');
  fs.writeFileSync(path.join(src, 'servers.dat'), 'S');
  const site = fakeSite(t, sha1Of(path.join(src, 'mods', 'a-old.jar')));
  const download = async () => {
    throw Object.assign(new Error('offline'), { code: 'NETWORK' });
  };
  await assert.rejects(
    importSettings({ source, target, parts: { servers: true, mods: true }, isTargetRunning: never, mods: { ...mods, modrinth: site.modrinth, download } }),
    { code: 'NETWORK' },
  );
  assert.equal(has(dst, 'servers.dat'), false);
  assert.deepEqual(modsOf(dst), []);
  assert.deepEqual(tempLeft(dst), []);
});

test('기록은 모드를 다 놓은 뒤에 쓴다', async (t) => {
  const { src, dst, source, target, mods, put } = modsSetup(t, '1.20.1', '1.21.4');
  put('a-old.jar', 'a');
  const site = fakeSite(t, sha1Of(path.join(src, 'mods', 'a-old.jar')));
  const withSite = { ...mods, modrinth: site.modrinth, download: site.download };
  const failing = async () => {
    throw Object.assign(new Error('busy'), { code: 'EBUSY' });
  };
  await assert.rejects(importSettings({ source, target, parts: { mods: true }, isTargetRunning: never, mods: { ...withSite, rename: failing } }));
  assert.equal(fs.existsSync(mods.targetManager.indexFile), false);
  await importSettings({ source, target, parts: { mods: true }, isTargetRunning: never, mods: withSite });
  assert.equal((await mods.targetManager.readIndex()).files['a-new.jar'].source, 'modrinth');
});

test('설정 파일을 쓰다 EPERM 이면 모드를 골랐어도 SETTINGS_IMPORT_FAILED 이고 되돌린다', async (t) => {
  const { src, dst, source, target, mods, put } = modsSetup(t);
  put('a.jar', 'a');
  fs.writeFileSync(path.join(src, 'servers.dat'), 'S');
  fs.writeFileSync(path.join(dst, 'servers.dat'), 'OLD');
  const writeFile = async () => {
    throw Object.assign(new Error('denied'), { code: 'EPERM' });
  };
  await assert.rejects(importSettings({ source, target, parts: { servers: true, mods: true }, isTargetRunning: never, writeFile, mods }), { code: 'SETTINGS_IMPORT_FAILED' });
  assert.equal(read(dst, 'servers.dat').toString(), 'OLD');
  assert.deepEqual(modsOf(dst), []);
  assert.deepEqual(tempLeft(dst), []);
});

test('출처 기록을 쓰지 못해도 모든 것이 적용됐으니 성공으로 알리고 되돌리지 않는다', async (t) => {
  const { src, dst, source, target, mods, put } = modsSetup(t, '1.20.1', '1.21.4');
  put('a-old.jar', 'a');
  const site = fakeSite(t, sha1Of(path.join(src, 'mods', 'a-old.jar')));
  fs.writeFileSync(path.join(src, 'servers.dat'), 'S');
  fs.writeFileSync(path.join(dst, 'servers.dat'), 'OLD');
  mods.targetManager.record = async () => {
    throw Object.assign(new Error('EPERM: C:\\secret\\cafeteria-mods.json'), { code: 'EPERM' });
  };

  const result = await importSettings({ source, target, parts: { servers: true, mods: true }, isTargetRunning: never, mods: { ...mods, modrinth: site.modrinth, download: site.download } });

  assert.deepEqual(result.copied, ['servers', 'mods']);
  assert.deepEqual(result.mods.moved, ['a-new.jar']);
  assert.deepEqual(modsOf(dst), ['a-new.jar']);
  assert.equal(read(dst, 'servers.dat').toString(), 'S');
  const [entry] = await listBackups(dst);
  assert.equal(read(dst, `.cafeteria-backups/${entry.id}/files/servers.dat`).toString(), 'OLD');
});

test('모드를 놓다 실패했는데 되돌리기도 실패하면 PROFILE_ROLLBACK_FAILED 이고 설정은 되돌린다', async (t) => {
  const { src, dst, source, target, mods, put } = modsSetup(t);
  put('a.jar', 'a');
  put('b.jar', 'b');
  fs.writeFileSync(path.join(src, 'servers.dat'), 'S');
  fs.writeFileSync(path.join(dst, 'servers.dat'), 'OLD');
  let calls = 0;
  const rename = async (from, to) => {
    if (++calls === 1) return fsp.rename(from, to);
    throw Object.assign(new Error('boom C:\\secret\\x.jar'), { code: 'EIO' });
  };

  await assert.rejects(
    importSettings({ source, target, parts: { servers: true, mods: true }, isTargetRunning: never, mods: { ...mods, rename } }),
    (error) => error.code === 'PROFILE_ROLLBACK_FAILED' && !error.message.includes('secret') && error.details.cause === 'EIO' && JSON.stringify(error.details).indexOf('secret') < 0,
  );
  assert.equal(read(dst, 'servers.dat').toString(), 'OLD');
});

test('id 가 시계보다 나중인 백업이 다섯 개여도 가져오기가 만든 백업(바꾸기 전 options.txt)은 남는다', async (t) => {
  const { src, dst, source, target } = setup(t);
  put(src, 'options.txt', 'version:4300\nfov:0.1\n');
  put(dst, 'options.txt', 'version:4300\nfov:0.9\n');
  for (let i = 1; i <= 5; i += 1) {
    const id = `2099010${i}-120000`;
    put(dst, `.cafeteria-backups/${id}/files/options.txt`, `version:4300\nfov:0.${i}\n`);
    put(dst, `.cafeteria-backups/${id}/backup.json`, JSON.stringify({ version: 1, createdAt: `2001-01-0${i}T03:00:00.000Z`, kind: 'profile-import', from: 'x', saved: ['options.txt'], absent: [] }));
  }

  await importSettings({ source, target, parts: { options: true }, isTargetRunning: never });
  const list = await listBackups(dst);
  assert.equal(list.length, 5);
  assert.ok(list.some((item) => read(dst, `.cafeteria-backups/${item.id}/files/options.txt`).toString().includes('fov:0.9')), '가져오기 전 설정이 백업에 남아 있다');
});
