'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const fsp = require('node:fs/promises');
const path = require('node:path');
const { test } = require('node:test');
const { ProfileStore, folderNameFor } = require('../../src/main/profiles');
const { tempDir } = require('./helpers');

function setup(t, options = {}) {
  const base = tempDir(t, 'cafeteria 한글 폴더-');
  const root = path.join(base, 'profiles');
  const trashed = [];
  const make = (extra = {}) => new ProfileStore({
    root,
    trash: async (dir) => { trashed.push(dir); },
    ...options,
    ...extra,
  });
  return { base, root, trashed, make };
}

async function loaded(t, options) {
  const env = setup(t, options);
  env.store = await env.make().load();
  return env;
}

function writeProfile(dir, fields) {
  fs.mkdirSync(dir, { recursive: true });
  fs.writeFileSync(path.join(dir, 'cafeteria-profile.json'), JSON.stringify({
    format: 1, id: 'p-x', name: 'x', minecraft: '1.21.4', loader: 'fabric', javaPath: '', createdAt: 1, lastPlayedAt: null, ...fields,
  }));
}

async function code(promise) {
  try {
    await promise;
  } catch (error) {
    return error.code || 'NO_CODE';
  }
  return null;
}

test('만든 프로필은 폴더와 cafeteria-profile.json 만 생기고 다시 읽어도 같다', async (t) => {
  const { store, root, make } = await loaded(t);
  assert.equal(store.isEmpty(), true);
  const profile = await store.create({ name: '내 프로필', minecraft: '26.3', loader: 'fabric' });

  assert.equal(profile.folder, '26.3-fabric');
  assert.equal(profile.dir, path.join(root, '26.3-fabric'));
  assert.equal(profile.external, false);
  assert.match(profile.id, /^p-[a-z0-9]{8}$/i);
  assert.deepEqual(fs.readdirSync(profile.dir), ['cafeteria-profile.json']);

  const again = await make().load();
  assert.deepEqual(again.list(), store.list());
  assert.equal(again.selected().id, profile.id);
});

test('이름 규칙', async (t) => {
  const { store } = await loaded(t);

  for (const name of ['', '   ', 'a'.repeat(33), '\u0007']) {
    assert.equal(await code(store.create({ name, minecraft: '26.3', loader: 'fabric' })), 'BAD_PROFILE_NAME', JSON.stringify(name));
  }

  const profile = await store.create({ name: ' 26.3 ', minecraft: '26.3', loader: 'fabric' });
  assert.equal(profile.name, '26.3');
  assert.equal(await code(store.create({ name: 'a'.repeat(32), minecraft: '26.3', loader: 'fabric' })), null);
  assert.equal(await code(store.create({ name: 'ABC', minecraft: '26.3', loader: 'fabric' })), null);
  assert.equal(await code(store.create({ name: 'abc', minecraft: '26.3', loader: 'fabric' })), 'DUPLICATE_PROFILE_NAME');
  assert.equal(await code(store.update(profile.id, { name: 'Abc' })), 'DUPLICATE_PROFILE_NAME');
  assert.equal((await store.update(profile.id, { name: '26.3' })).name, '26.3');
});

test('폴더 이름', async (t) => {
  const { store } = await loaded(t);
  const a = await store.create({ name: 'a', minecraft: '26.3', loader: 'fabric' });
  const b = await store.create({ name: 'b', minecraft: '26.3', loader: 'fabric' });
  const c = await store.create({ name: 'c', minecraft: '26.3', loader: 'fabric' });

  assert.deepEqual([a.folder, b.folder, c.folder], ['26.3-fabric', '26.3-fabric-2', '26.3-fabric-3']);
  const changed = await store.update(a.id, { loader: 'vanilla' });
  assert.equal(changed.loader, 'vanilla');
  assert.equal(changed.folder, '26.3-fabric');
  assert.equal(folderNameFor('1.20.1', 'vanilla', new Set(['1.20.1-vanilla'])), '1.20.1-vanilla-2');
});

test('지원하지 않는 버전·로더는 BAD_VERSION / BAD_LOADER', async (t) => {
  const { store } = await loaded(t);
  assert.equal(await code(store.create({ name: 'a', minecraft: '1.8.9', loader: 'fabric' })), 'BAD_VERSION');
  assert.equal(await code(store.create({ name: 'a', minecraft: '26.3', loader: 'forge' })), 'BAD_LOADER');
  assert.equal(await code(store.create({ name: 'a', minecraft: '26.3', loader: 'quilt' })), 'BAD_LOADER');
  const profile = await store.create({ name: 'a', minecraft: '26.3', loader: 'fabric' });
  assert.equal(await code(store.update(profile.id, { loader: 'forge' })), 'BAD_LOADER');
  assert.equal(await code(store.update('p-none', { loader: 'vanilla' })), 'NO_PROFILE');
});

test('21번째는 TOO_MANY_PROFILES', async (t) => {
  const { store } = await loaded(t);

  for (let i = 1; i <= 20; i += 1) {
    await store.create({ name: `프로필 ${i}`, minecraft: '1.21.4', loader: 'fabric' });
  }

  assert.equal(await code(store.create({ name: '하나 더', minecraft: '1.21.4', loader: 'fabric' })), 'TOO_MANY_PROFILES');
  assert.equal(store.list().length, 20);
});

test('마지막 하나는 LAST_PROFILE, 켜져 있으면 GAME_RUNNING', async (t) => {
  let running = false;
  const { store, trashed } = await loaded(t, { isProfileRunning: async () => running });
  const a = await store.create({ name: 'a', minecraft: '26.3', loader: 'fabric' });
  assert.equal(await code(store.remove(a.id)), 'LAST_PROFILE');

  const b = await store.create({ name: 'b', minecraft: '26.3', loader: 'vanilla' });
  running = true;
  assert.equal(await code(store.remove(b.id)), 'GAME_RUNNING');
  assert.equal(store.list().length, 2);
  assert.deepEqual(trashed, []);
  assert.equal(await code(store.remove('p-none')), 'NO_PROFILE');
});

test('고른 프로필을 지우면 첫 프로필이 골라진다, 지우면 trash 가 그 폴더 경로로 한 번 불린다', async (t) => {
  const { store, trashed, make } = await loaded(t);
  const a = await store.create({ name: 'a', minecraft: '26.3', loader: 'fabric' });
  const b = await store.create({ name: 'b', minecraft: '26.3', loader: 'vanilla' });
  await store.select(b.id);
  assert.equal(store.selected().id, b.id);

  await store.remove(b.id);
  assert.deepEqual(trashed, [b.dir]);
  assert.equal(store.get(b.id), null);
  assert.equal(store.selected().id, a.id);
  assert.equal((await make().load()).selected().id, a.id);
});

test('external 프로필은 목록에서만 빠지고 폴더와 파일은 남는다', async (t) => {
  const { store, base, trashed, make } = await loaded(t);
  await store.create({ name: 'a', minecraft: '26.3', loader: 'fabric' });
  const outside = path.join(base, '다른 곳', 'mc');
  const ext = await store.adopt({ name: '옛 폴더', minecraft: '1.21.4', loader: 'fabric', javaPath: '', dir: outside, external: true });

  assert.equal(ext.external, true);
  assert.equal(ext.folder, null);
  assert.equal((await make().load()).get(ext.id).dir, outside);

  await store.remove(ext.id);
  assert.deepEqual(trashed, []);
  assert.equal(store.get(ext.id), null);
  assert.ok(fs.existsSync(path.join(outside, 'cafeteria-profile.json')));
  assert.equal((await make().load()).get(ext.id), null);
});

test('relocate 는 파일을 옮기지 않고 external 표시만 바꾼다', async (t) => {
  const { store, base, root, make } = await loaded(t);
  const a = await store.create({ name: 'a', minecraft: '26.3', loader: 'fabric' });
  const outside = path.join(base, 'old');
  fs.renameSync(a.dir, outside);

  const moved = await store.relocate(a.id, outside);
  assert.equal(moved.external, true);
  assert.equal(moved.folder, null);
  assert.equal((await make().load()).get(a.id).dir, outside);

  fs.renameSync(outside, path.join(root, '26.3-fabric'));
  const back = await store.relocate(a.id, path.join(root, '26.3-fabric'));
  assert.equal(back.external, false);
  assert.equal(back.folder, '26.3-fabric');
});

test('profiles.json 이 깨졌으면 다시 만들고 profiles.json.broken 을 남긴다', async (t) => {
  const { root, make } = setup(t);
  writeProfile(path.join(root, '1.21.4-fabric'), { id: 'p-late', name: '늦게', createdAt: 200, lastPlayedAt: null });
  writeProfile(path.join(root, '26.3-fabric'), { id: 'p-first', name: '먼저', minecraft: '26.3', createdAt: 100, lastPlayedAt: 500 });
  writeProfile(path.join(root, '1.20.1-vanilla'), { id: 'p-mid', name: '중간', minecraft: '1.20.1', loader: 'vanilla', createdAt: 150, lastPlayedAt: 900 });
  fs.writeFileSync(path.join(root, 'profiles.json'), '{ 깨진');

  const store = await make().load();
  assert.deepEqual(store.list().map((p) => p.id), ['p-first', 'p-mid', 'p-late']);
  assert.equal(store.selected().id, 'p-mid');
  assert.equal(fs.readFileSync(path.join(root, 'profiles.json.broken'), 'utf8'), '{ 깨진');
  assert.equal((await make().load()).selected().id, 'p-mid');
});

test('profiles.json 이 없어도 폴더에서 프로필을 읽는다', async (t) => {
  const { root, make } = setup(t);
  writeProfile(path.join(root, '26.3-fabric'), { id: 'p-copy', name: '복사', minecraft: '26.3' });

  const store = await make().load();
  assert.equal(store.list().length, 1);
  assert.equal(store.get('p-copy').folder, '26.3-fabric');
  assert.equal(store.selected().id, 'p-copy');
  assert.ok(!fs.existsSync(path.join(root, 'profiles.json.broken')));
});

test('cafeteria-profile.json 이 깨진 1.20.1-vanilla-2 폴더는 버전·로더를 폴더 이름에서 되살린다', async (t) => {
  const { root, make } = setup(t);
  const dir = path.join(root, '1.20.1-vanilla-2');
  fs.mkdirSync(dir, { recursive: true });
  fs.writeFileSync(path.join(dir, 'cafeteria-profile.json'), 'not json');
  fs.mkdirSync(path.join(root, 'abc'));

  const store = await make().load();
  assert.equal(store.list().length, 1);
  const [profile] = store.list();
  assert.equal(profile.name, '1.20.1-vanilla-2');
  assert.equal(profile.minecraft, '1.20.1');
  assert.equal(profile.loader, 'vanilla');
  assert.equal(fs.readFileSync(path.join(dir, 'cafeteria-profile.json.broken'), 'utf8'), 'not json');
  assert.equal(JSON.parse(fs.readFileSync(path.join(dir, 'cafeteria-profile.json'), 'utf8')).id, profile.id);
  assert.equal(store.list().some((p) => p.folder === 'abc'), false);
});

test('같은 id 가 두 폴더에 있으면 하나는 새 id 를 받는다', async (t) => {
  const { root, make } = setup(t);
  writeProfile(path.join(root, '26.3-fabric'), { id: 'p-same', name: 'a', minecraft: '26.3' });
  writeProfile(path.join(root, '26.3-fabric-2'), { id: 'p-same', name: 'b', minecraft: '26.3' });

  const store = await make().load();
  const ids = store.list().map((p) => p.id);
  assert.equal(new Set(ids).size, 2);
  assert.ok(ids.includes('p-same'));
  const reread = await make().load();
  assert.deepEqual(reread.list().map((p) => p.id).sort(), ids.slice().sort());
});

test('profiles/ 바로 아래가 아닌 경로는 trash 하지 않는다', async (t) => {
  const { store, base, trashed } = await loaded(t);
  await store.create({ name: 'a', minecraft: '26.3', loader: 'fabric' });
  const stray = await store.adopt({ name: 'stray', minecraft: '26.3', loader: 'vanilla', javaPath: '', dir: path.join(base, 'elsewhere'), external: false });

  assert.ok(await code(store.remove(stray.id)));
  assert.deepEqual(trashed, []);
  assert.ok(store.get(stray.id));
});

test('링크로 바뀐 프로필 폴더는 trash 하지 않는다', async (t) => {
  const { store, base, trashed } = await loaded(t);
  await store.create({ name: 'a', minecraft: '26.3', loader: 'fabric' });
  const victim = await store.create({ name: 'b', minecraft: '26.3', loader: 'vanilla' });
  const target = path.join(base, '진짜 폴더');
  fs.mkdirSync(target);
  fs.rmSync(victim.dir, { recursive: true });

  try {
    fs.symlinkSync(target, victim.dir, 'junction');
  } catch (error) {
    t.skip(`이 환경에서는 링크를 만들 수 없다: ${error.code}`);
    return;
  }

  assert.ok(await code(store.remove(victim.id)));
  assert.deepEqual(trashed, []);
  assert.ok(fs.existsSync(target));
});

test('고르기, 마지막 플레이 시각, 옮기기 상태가 다시 읽어도 남는다', async (t) => {
  let clock = 1000;
  const { store, make } = await loaded(t, { now: () => clock });
  const a = await store.create({ name: 'a', minecraft: '26.3', loader: 'fabric' });
  const b = await store.create({ name: 'b', minecraft: '26.3', loader: 'vanilla' });
  assert.equal(store.isEmpty(), false);
  assert.equal(a.createdAt, 1000);

  clock = 2000;
  await store.select(b.id);
  await store.touchPlayed(a.id);
  await store.update(a.id, { javaPath: 'C:\\Java 17\\bin\\javaw.exe' });
  await store.setMigration({ state: 'done' });
  assert.equal(await code(store.select('p-none')), 'NO_PROFILE');

  const again = await make({ now: () => clock }).load();
  assert.equal(again.selected().id, b.id);
  assert.equal(again.get(a.id).lastPlayedAt, 2000);
  assert.equal(again.get(a.id).javaPath, 'C:\\Java 17\\bin\\javaw.exe');
  assert.deepEqual(again.migration(), { state: 'done' });
  assert.deepEqual(again.list().map((p) => p.id), [a.id, b.id]);
});

test('사용자가 이미 폴더를 지운 프로필은 trash 없이 목록에서만 빠진다', async (t) => {
  const { store, trashed, make } = await loaded(t);
  await store.create({ name: 'a', minecraft: '26.3', loader: 'fabric' });
  const ghost = await store.create({ name: 'b', minecraft: '26.3', loader: 'vanilla' });
  fs.rmSync(ghost.dir, { recursive: true });

  await store.remove(ghost.id);
  assert.deepEqual(trashed, []);
  assert.equal(store.get(ghost.id), null);
  assert.equal((await make().load()).get(ghost.id), null);
});

test('폴더를 읽을 수 없는 external 프로필은 목록과 profiles.json 에 남는다', async (t) => {
  const { store, base, root, make } = await loaded(t);
  await store.create({ name: 'a', minecraft: '26.3', loader: 'fabric' });
  const outside = path.join(base, '뽑힌 드라이브', 'mc');
  const ext = await store.adopt({ name: '옛 폴더', minecraft: '1.21.4', loader: 'fabric', javaPath: '', dir: outside, external: true });
  fs.rmSync(path.dirname(outside), { recursive: true });

  const again = await make().load();
  const kept = again.get(ext.id);
  assert.equal(kept.unavailable, true);
  assert.equal(kept.external, true);
  assert.equal(kept.name, 'mc');
  const index = JSON.parse(fs.readFileSync(path.join(root, 'profiles.json'), 'utf8'));
  assert.deepEqual(index.external, [{ id: ext.id, dir: outside }]);
  assert.equal(await code(again.update(ext.id, { name: 'x' })), 'PROFILE_UNAVAILABLE');

  await again.remove(ext.id);
  assert.equal(again.get(ext.id), null);
});

test('ENOENT·JSON 오류가 아닌 읽기 오류는 깨진 것으로 보지 않고 그대로 던진다', async (t) => {
  const { store, root, make } = await loaded(t);
  const a = await store.create({ name: 'a', minecraft: '26.3', loader: 'fabric' });

  // 파일 자리에 폴더를 두면 읽을 때 EISDIR 이 난다 (잠금 같은 I/O 오류의 대역).
  fs.rmSync(path.join(root, 'profiles.json'));
  fs.mkdirSync(path.join(root, 'profiles.json'));
  assert.ok(await code(make().load()));
  assert.ok(!fs.existsSync(path.join(root, 'profiles.json.broken')));
  fs.rmdirSync(path.join(root, 'profiles.json'));

  const file = path.join(a.dir, 'cafeteria-profile.json');
  fs.rmSync(file);
  fs.mkdirSync(file);
  assert.ok(await code(make().load()));
  assert.ok(!fs.existsSync(`${file}.broken`));
});

test('옵티파인 정식판이 없는 26.3 으로는 옵티파인 프로필을 만들거나 바꿀 수 없다', async (t) => {
  const { store, root } = await loaded(t);
  assert.equal(await code(store.create({ name: 'a', minecraft: '26.3', loader: 'optifine' })), 'OPTIFINE_UNSUPPORTED');
  assert.equal(store.list().length, 0);
  assert.equal(fs.existsSync(path.join(root, '26.3-optifine')), false);

  const fabric = await store.create({ name: 'b', minecraft: '26.3', loader: 'fabric' });
  assert.equal(await code(store.update(fabric.id, { loader: 'optifine' })), 'OPTIFINE_UNSUPPORTED');
  assert.equal(store.get(fabric.id).loader, 'fabric');

  // 정식판이 있는 1.20.1·1.21.4 는 된다.
  const optifine = await store.create({ name: 'c', minecraft: '1.21.4', loader: 'optifine' });
  assert.equal(optifine.folder, '1.21.4-optifine');
  const vanilla = await store.create({ name: 'd', minecraft: '1.20.1', loader: 'vanilla' });
  assert.equal((await store.update(vanilla.id, { loader: 'optifine' })).loader, 'optifine');
});

test('cafeteria-profile.json 이 깨진 26.3-optifine 폴더는 (26.3 에는 옵티파인이 없어) 되살리지 않고 그대로 둔다', async (t) => {
  const { root, make } = setup(t);
  const dir = path.join(root, '26.3-optifine');
  fs.mkdirSync(dir, { recursive: true });
  fs.writeFileSync(path.join(dir, 'cafeteria-profile.json'), 'not json');

  const store = await make().load();
  assert.deepEqual(store.list(), []);
  assert.deepEqual(fs.readdirSync(dir), ['cafeteria-profile.json']);
  assert.equal(fs.readFileSync(path.join(dir, 'cafeteria-profile.json'), 'utf8'), 'not json');
});

test('cafeteria-profile.json 이 깨진 1.21.4-optifine 폴더는 옵티파인 프로필로 되살린다', async (t) => {
  const { root, make } = setup(t);
  const dir = path.join(root, '1.21.4-optifine');
  fs.mkdirSync(dir, { recursive: true });
  fs.writeFileSync(path.join(dir, 'cafeteria-profile.json'), 'not json');

  const store = await make().load();
  assert.deepEqual(store.list().map((profile) => [profile.name, profile.minecraft, profile.loader]), [['1.21.4-optifine', '1.21.4', 'optifine']]);
});

/** 폴더가 있는지 묻는 검사(fsp.access)가 잠깐 없다고 답하게 한다 (네트워크 폴더가 잠깐 응답하지 않음). 돌려준 함수로 되돌린다. */
function accessFailsBriefly(t) {
  const access = fsp.access;
  const restore = () => { fsp.access = access; };
  fsp.access = async () => { throw Object.assign(new Error('잠깐 응답 없음'), { code: 'ENOENT' }); };
  t.after(restore);
  return restore;
}

test('목록 쓰기에 실패하면 external 프로필의 폴더는 지우지 않고 방금 쓴 프로필 정보 파일만 지운다 (폴더가 있는지 잠깐 못 봐도)', async (t) => {
  const { store, root, base } = await loaded(t);
  const custom = path.join(base, '내 게임 폴더');
  fs.mkdirSync(path.join(custom, 'saves', 'w'), { recursive: true });
  fs.writeFileSync(path.join(custom, 'saves', 'w', 'level.dat'), 'world');
  // 목록 자리에 폴더가 있으면 목록을 쓰지 못한다.
  fs.mkdirSync(path.join(root, 'profiles.json'), { recursive: true });
  const restore = accessFailsBriefly(t);

  const failed = await code(store.adopt({ name: '내 폴더', minecraft: '1.21.4', loader: 'fabric', dir: custom, external: true }));

  restore();
  assert.ok(failed);
  assert.deepEqual(fs.readdirSync(custom), ['saves']);
  assert.equal(fs.readFileSync(path.join(custom, 'saves', 'w', 'level.dat'), 'utf8'), 'world');
  assert.equal(store.isEmpty(), true);
});

test('목록 쓰기에 실패하면 이번에 만든 폴더만 지운다: 새 프로필 폴더는 지우고, 원래 있던 폴더는 프로필 정보 파일만 지운다', async (t) => {
  const { store, root } = await loaded(t);
  fs.mkdirSync(path.join(root, 'profiles.json'), { recursive: true });

  assert.ok(await code(store.create({ name: '새 프로필', minecraft: '26.3', loader: 'fabric' })));
  assert.deepEqual(fs.readdirSync(root), ['profiles.json'], '이번에 만든 26.3-fabric 폴더는 남지 않는다');

  const kept = path.join(root, 'kept');
  fs.mkdirSync(path.join(kept, 'mods'), { recursive: true });
  fs.writeFileSync(path.join(kept, 'mods', 'a.jar'), 'jar');
  const restore = accessFailsBriefly(t);
  const failed = await code(store.adopt({ name: '있던 폴더', minecraft: '1.21.4', loader: 'fabric', dir: kept, external: false }));
  restore();

  assert.ok(failed);
  assert.deepEqual(fs.readdirSync(kept), ['mods']);
  assert.equal(fs.readFileSync(path.join(kept, 'mods', 'a.jar'), 'utf8'), 'jar');
  assert.equal(store.isEmpty(), true);
});
