'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { test } = require('node:test');
const { SUPPORTED_MINECRAFT } = require('../../src/main/constants');
const { ProfileStore } = require('../../src/main/profiles');
const { assertAvailable, profileHasCafeteria, profileOrThrow, profileView } = require('../../src/main/profile-view');
const { hasCafeteria } = require('../../src/main/versions');
const { tempDir } = require('./helpers');

/** 저장소의 기록 모양 (폴더는 실제로 만든다). */
function record(dir, fields = {}) {
  fs.mkdirSync(dir, { recursive: true });
  return {
    id: 'p-test',
    name: '테스트',
    minecraft: '1.21.4',
    loader: 'fabric',
    javaPath: '',
    createdAt: 1000,
    lastPlayedAt: null,
    folder: path.basename(dir),
    dir,
    external: false,
    ...fields,
  };
}

test('바닐라나 Cafeteria 가 없는 버전은 cafeteria false', async (t) => {
  const base = tempDir(t, 'cafeteria 한글 폴더-');

  const fabric = await profileView(record(path.join(base, '1.21.4-fabric')));
  assert.equal(fabric.cafeteria, true);
  // 화면에는 폴더 경로를 넘기지 않는다 (프로필은 id 로만 가리킨다).
  assert.equal('dir' in fabric, false);
  assert.equal('folder' in fabric, false);

  const vanilla = await profileView(record(path.join(base, '1.21.4-vanilla'), { loader: 'vanilla' }));
  assert.equal(vanilla.cafeteria, false);

  for (const minecraft of SUPPORTED_MINECRAFT.filter((version) => !hasCafeteria(version))) {
    assert.equal((await profileView(record(path.join(base, `${minecraft}-fabric`), { minecraft }))).cafeteria, false, minecraft);
  }

  // 폴더를 읽을 수 없는 프로필(버전·로더가 빈 값)도 던지지 않고 cafeteria false, unavailable true 로 보여 준다.
  const missing = path.join(base, '없는 드라이브', 'mc');
  const unavailable = await profileView({ ...record(path.join(base, 'tmp')), dir: missing, minecraft: '', loader: '', createdAt: 0, external: true, unavailable: true });
  assert.equal(unavailable.cafeteria, false);
  assert.equal(unavailable.unavailable, true);
  assert.equal(unavailable.fresh, false);
  assert.equal(unavailable.running, false);
  assert.equal(unavailable.mods, 0);
  assert.equal(fs.existsSync(missing), false, '읽을 수 없는 폴더를 만들지 않는다');
});

test('fresh 는 isFresh 결과', async (t) => {
  const base = tempDir(t, 'cafeteria 한글 폴더-');
  const profile = record(path.join(base, '26.3-fabric'), { minecraft: '26.3' });

  const view = await profileView(profile);
  assert.deepEqual(view, {
    id: 'p-test',
    name: '테스트',
    minecraft: '26.3',
    loader: 'fabric',
    javaPath: '',
    createdAt: 1000,
    lastPlayedAt: null,
    external: false,
    cafeteria: hasCafeteria('26.3'),
    unavailable: false,
    fresh: true,
    running: false,
    mods: 0,
  });

  fs.writeFileSync(path.join(profile.dir, 'options.txt'), 'key_key.attack:key.mouse.left\n');
  assert.equal((await profileView(profile)).fresh, false, 'options.txt 가 있으면 한 번 켠 프로필');

  fs.rmSync(path.join(profile.dir, 'options.txt'));
  fs.mkdirSync(path.join(profile.dir, 'config'));
  fs.writeFileSync(path.join(profile.dir, 'config', 'cafeteria.json'), '{}');
  assert.equal((await profileView(profile)).fresh, false, 'Cafeteria 설정이 있어도 한 번 켠 프로필');
});

test('running 은 런처가 그 프로필 폴더로 띄운 게임이 있거나 그 폴더의 표지가 새것일 때', async (t) => {
  const base = tempDir(t);
  const profile = record(path.join(base, '1.21.4-fabric'));

  assert.equal((await profileView(profile, { childDir: path.join(base, '26.3-fabric') })).running, false);
  assert.equal((await profileView(profile, { childDir: profile.dir })).running, true);

  fs.mkdirSync(path.join(profile.dir, 'config'));
  fs.writeFileSync(path.join(profile.dir, 'config', 'cafeteria.running'), '');
  assert.equal((await profileView(profile)).running, true);
});

test('mods 는 그 프로필의 mods 폴더에서 켜 둔 모드(.jar 파일) 수', async (t) => {
  const base = tempDir(t, 'cafeteria 한글 폴더-');
  const profile = record(path.join(base, '1.21.4-fabric'));
  assert.equal((await profileView(profile)).mods, 0, 'mods 폴더가 없으면 0');

  const modsDir = path.join(profile.dir, 'mods');
  fs.mkdirSync(path.join(modsDir, '폴더.jar'), { recursive: true });

  for (const name of ['sodium.jar', 'LITHIUM.JAR', 'extra.jar.disabled', 'notes.txt']) {
    fs.writeFileSync(path.join(modsDir, name), '');
  }

  // 꺼 둔 모드(.jar.disabled), jar 가 아닌 파일, 이름만 .jar 인 폴더는 세지 않는다 (mods.js 와 같은 규칙).
  assert.equal((await profileView(profile)).mods, 2);
});

test('지운 프로필 id 로 물으면 NO_PROFILE', async (t) => {
  const store = await new ProfileStore({ root: path.join(tempDir(t), 'profiles'), trash: async (dir) => fs.rmSync(dir, { recursive: true }) }).load();
  const first = await store.create({ name: '1.21.4 Fabric', minecraft: '1.21.4', loader: 'fabric' });
  const second = await store.create({ name: '26.3 서버용', minecraft: '26.3', loader: 'fabric' });

  assert.equal(profileOrThrow(store, second.id).dir, second.dir);
  await store.remove(second.id);

  for (const id of [second.id, undefined, null, 42, { id: first.id }, [first.id], '', '__proto__']) {
    assert.throws(() => profileOrThrow(store, id), { code: 'NO_PROFILE' }, String(id));
  }

  assert.equal(profileOrThrow(store, first.id).id, first.id);
});

test('폴더를 읽을 수 없는 프로필로는 일하지 않는다 (PROFILE_UNAVAILABLE)', (t) => {
  const profile = record(path.join(tempDir(t), '1.21.4-fabric'));
  assert.equal(assertAvailable(profile), profile);
  assert.throws(() => assertAvailable({ ...profile, minecraft: '', loader: '', unavailable: true }), { code: 'PROFILE_UNAVAILABLE' });
});

test('고른 프로필의 폴더(profiles 밖)를 읽을 수 없으면 다시 켜도 그 프로필이 골라져 있고, 화면용 보기는 폴더 없음, 일은 PROFILE_UNAVAILABLE', async (t) => {
  const base = tempDir(t, 'cafeteria 한글 폴더-');
  const make = () => new ProfileStore({ root: path.join(base, 'profiles'), trash: async () => {} });
  const store = await make().load();
  await store.create({ name: '1.21.4 Fabric', minecraft: '1.21.4', loader: 'fabric' });
  const outside = path.join(base, '뽑힌 드라이브', 'mc');
  const external = await store.adopt({ name: '옛 폴더', minecraft: '1.21.4', loader: 'fabric', javaPath: '', dir: outside, external: true });
  await store.select(external.id);
  fs.rmSync(path.dirname(outside), { recursive: true });

  // 런처를 다시 켠다. 다른 프로필로 바꿔 고르지 않는다: 홈의 머리글·안내·설치 상태와 카드가 이 프로필의 폴더를 찾을 수 없다고 알린다.
  const selected = (await make().load()).selected();
  assert.equal(selected.id, external.id);
  const view = await profileView(selected);
  assert.deepEqual(
    [view.unavailable, view.external, view.cafeteria, view.minecraft, view.loader, view.fresh, view.running, view.mods],
    [true, true, false, '', '', false, false, 0],
  );
  assert.equal('dir' in view, false, '화면에는 폴더 경로를 넘기지 않는다');
  // 플레이·설치 복구·로그 폴더는 고른 프로필을 assertAvailable 로 거른다.
  assert.throws(() => assertAvailable(selected), { code: 'PROFILE_UNAVAILABLE' });
  assert.equal(fs.existsSync(outside), false, '읽을 수 없는 폴더를 만들지 않는다');
});

test('1.20.1 Fabric 프로필에도 Cafeteria 가 있다: 독립 FastPack 은 대신하는 모드로 보이고, 바닐라·옵티파인에는 Cafeteria 가 없다', async (t) => {
  const { ModManager } = require('../../src/main/mods');
  const { makeJar } = require('./helpers');
  const dir = path.join(tempDir(t), 'p');
  const profile = record(dir, { minecraft: '1.20.1', loader: 'fabric' });
  assert.equal(profileHasCafeteria(profile), true);
  assert.equal(profileHasCafeteria({ ...profile, loader: 'vanilla' }), false);
  assert.equal(profileHasCafeteria({ ...profile, loader: 'optifine' }), false);

  makeJar(path.join(dir, 'mods', 'fastpack-1.0.0.jar'), { id: 'fastpack', name: 'FastPack' });
  const mods = await new ModManager(dir, { cafeteria: profileHasCafeteria(profile) }).list();
  assert.equal(mods.find((mod) => mod.modId === 'fastpack').superseded, true);
});
