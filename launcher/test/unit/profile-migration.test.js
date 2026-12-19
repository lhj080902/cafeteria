'use strict';

const assert = require('node:assert/strict');
const crypto = require('node:crypto');
const fs = require('node:fs');
const fsp = require('node:fs/promises');
const path = require('node:path');
const { test } = require('node:test');
const { ProfileStore } = require('../../src/main/profiles');
const {
  assertMigrationFinished, hasUnfinishedMigration, migrateIfNeeded, migrationBlocksPlay, migrationNotices, rewriteFastPackPaths,
} = require('../../src/main/profile-migration');
const { tempDir } = require('./helpers');

const JAVA = 'C:\\Java 21\\bin\\javaw.exe';
const PROFILE_FILE = 'cafeteria-profile.json';
const FASTPACK = 'config/fastpack-lastpack.properties';
const SHARED_DIRS = ['assets', 'libraries', 'runtime', 'versions'];

/** 경로에 한글과 띄어쓰기가 든 임시 기본 게임 폴더(.cafeteria)와, 그 profiles/ 를 쓰는 저장소 (storeOptions 는 저장소에 더 줄 것). */
function setup(t, storeOptions = {}) {
  const base = tempDir(t, 'cafeteria 한글 폴더-');
  const gameRoot = path.join(base, '.cafeteria');
  const root = path.join(gameRoot, 'profiles');
  const logs = [];
  const sleeps = [];
  const log = { info: (line) => logs.push(line), warn: (line) => logs.push(line), error: (line) => logs.push(line) };
  const open = () => new ProfileStore({
    root,
    trash: async () => { throw new Error('옮기기는 아무것도 휴지통으로 보내지 않는다'); },
    ...storeOptions,
  }).load();
  const migrate = async ({ store, ...options } = {}) => migrateIfNeeded({
    store: store || await open(),
    gameRoot,
    legacyGameDir: '',
    legacyJavaPath: JAVA,
    isLegacyRunning: async () => false,
    // 다시 해 보기 전에 기다리는 시간은 적어 두기만 하고 실제로 기다리지 않는다.
    sleep: async (ms) => { sleeps.push(ms); },
    log,
    ...options,
  });
  return { base, gameRoot, root, logs, sleeps, open, migrate };
}

function write(file, content) {
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, content);
}

/** FastPackState.save 가 Windows 에서 쓰는 모양 (Properties.store(Writer): 주석 두 줄, CRLF, ':' 와 '\' 이스케이프). */
function fastPackRecord(packPath) {
  return [
    String.raw`#Cafeteria FastPack: \uB9C8\uC9C0\uB9C9\uC73C\uB85C \uC801\uC6A9\uD55C \uC11C\uBC84 \uB9AC\uC18C\uC2A4\uD329`,
    '#Mon Dec 07 12:00:00 KST 2026',
    String.raw`server=mc.example.com\:25565`,
    'count=1',
    'pack.0.id=3f2b8c1e-0d4a-4c6b-9a7e-5b1d2c3e4f60',
    `pack.0.path=${packPath.replace(/\\/g, '\\\\').replace(/:/g, '\\:')}`,
    '',
  ].join('\r\n');
}

/** 1.x 런처가 쓰던 게임 폴더: 같이 쓰는 폴더 넷과 게임 쪽 항목. */
function makeLegacy(dir, fastpack = fastPackRecord(path.join(dir, 'downloads', 'abc'))) {
  for (const shared of SHARED_DIRS) {
    write(path.join(dir, shared, 'keep.bin'), shared);
  }

  write(path.join(dir, 'mods', 'a.jar'), 'jar');
  write(path.join(dir, 'config', 'cafeteria.json'), '{"zoom":true}');
  write(path.join(dir, 'saves', 'w', 'level.dat'), Buffer.from([1, 2, 3]));
  write(path.join(dir, 'screenshots', 's.png'), 'png');
  write(path.join(dir, 'options.txt'), 'key_key.attack:key.mouse.left\r\n');
  write(path.join(dir, 'xaero', 'x.txt'), 'x');
  write(path.join(dir, FASTPACK), fastpack);
}

function sha1(content) {
  return crypto.createHash('sha1').update(content).digest('hex');
}

/** 폴더 아래 모든 파일의 sha1 ('a/b.txt' → sha1). skip 은 맨 위에서 건너뛸 이름. */
function snapshot(dir, skip = []) {
  const result = {};
  const walk = (current, prefix) => {
    for (const entry of fs.readdirSync(current, { withFileTypes: true })) {
      if (!prefix && skip.includes(entry.name)) {
        continue;
      }

      const relative = prefix ? `${prefix}/${entry.name}` : entry.name;
      const full = path.join(current, entry.name);

      if (entry.isDirectory()) {
        walk(full, relative);
      } else {
        result[relative] = sha1(fs.readFileSync(full));
      }
    }
  };
  walk(dir, '');
  return result;
}

function pick(files, keep) {
  return Object.fromEntries(Object.entries(files).filter(([relative]) => keep(relative)));
}

function omit(files, names) {
  return pick(files, (relative) => !names.includes(relative));
}

const isShared = (relative) => SHARED_DIRS.includes(relative.split('/')[0]);

function summary(profile) {
  const { id, name, minecraft, loader, javaPath, dir, external } = profile;
  return { id, name, minecraft, loader, javaPath, dir, external };
}

function readJson(file) {
  return JSON.parse(fs.readFileSync(file, 'utf8'));
}

/**
 * 다 옮긴 모습: 루트에는 같이 쓰는 것만, 게임 파일은 모두 같은 내용으로 profiles/1.21.4-fabric 에, 프로필은 그것 하나.
 * extraRoot 는 profiles/ 에 더 있어야 하는 이름, conflicts 는 프로필 폴더에서 따로 살펴볼(.conflict-…) 이름.
 */
async function assertMigrated(env, before, store, profileId, { extraRoot = [], conflicts = [] } = {}) {
  const final = path.join(env.root, '1.21.4-fabric');
  assert.deepEqual(fs.readdirSync(env.gameRoot).sort(), ['assets', 'libraries', 'profiles', 'runtime', 'versions']);
  assert.deepEqual(fs.readdirSync(env.root).sort(), ['1.21.4-fabric', 'profiles.json', ...extraRoot].sort());
  assert.deepEqual(snapshot(env.gameRoot, ['profiles']), pick(before, isShared));
  assert.deepEqual(omit(snapshot(final, [PROFILE_FILE, ...conflicts]), [FASTPACK]), omit(pick(before, (relative) => !isShared(relative)), [FASTPACK]));
  assert.equal(fs.readFileSync(path.join(final, FASTPACK), 'utf8'), fastPackRecord(path.join(final, 'downloads', 'abc')));

  const expected = [{ id: profileId, name: '1.21.4 Fabric', minecraft: '1.21.4', loader: 'fabric', javaPath: JAVA, dir: final, external: false }];
  assert.deepEqual(store.list().map(summary), expected);
  const again = await env.open();
  assert.deepEqual(again.list().map(summary), expected);
  assert.deepEqual(again.migration(), { state: 'done' });
  assert.deepEqual(readJson(path.join(env.root, 'profiles.json')).external, []);
}

/**
 * 옮기기를 시작하고 n 번째 rename 에서 런처가 꺼진 것처럼 멈춘다 (before: 이름을 바꾸기 전, after: 바꾼 직후).
 * 멈춘 옮기기는 끝나지 않는다. n 번째 rename 전에 끝나면 실패한다.
 */
async function crashAt(env, store, n, when) {
  let calls = 0;
  let reached;
  const stopped = new Promise((resolve) => { reached = resolve; });
  const rename = async (from, to) => {
    calls += 1;

    if (calls !== n) {
      return fsp.rename(from, to);
    }

    if (when === 'after') {
      await fsp.rename(from, to);
    }

    reached();
    return new Promise(() => {});
  };
  const migrating = env.migrate({ store, rename });
  await Promise.race([stopped, migrating.then((outcome) => assert.fail(`${n}번째 rename 전에 끝났다: ${outcome.result}`))]);
}

function failing(code) {
  return Object.assign(new Error('다른 프로그램이 잡고 있음'), { code });
}

/** rules 의 [조건(from, to), 오류 코드] 가운데 맞는 것이 있으면 매번 그 코드로 실패하는 rename (다시 해 봐도 풀리지 않는 잠금). */
function failingRename(...rules) {
  return async (from, to) => {
    const rule = rules.find(([matches]) => matches(from, to));

    if (rule) {
      throw failing(rule[1]);
    }

    return fsp.rename(from, to);
  };
}

/** 옮기던 폴더로 name 을 옮기는 rename 인가. */
const intoStaging = (name) => (from, to) => path.basename(to) === name && path.basename(path.dirname(to)).startsWith('.migrating-');

/** 되돌리며 옛 폴더로 name 을 옮기는 rename 인가. */
const backTo = (gameRoot, name) => (from, to) => to === path.join(gameRoot, name);

/**
 * 옮기기가 갈라진 채 끝나게 한다: config, mods 를 옮긴 뒤 options.txt 가 끝내 실패하고, 거꾸로 되돌리는 첫 항목 mods 도
 * 끝내 실패해서 거기서 멈춘다. config 와 mods 는 옮기던 폴더에, 나머지는 옛 폴더에 남는다.
 */
function splitMigration(env, store) {
  return env.migrate({ store, rename: failingRename([intoStaging('options.txt'), 'EBUSY'], [backTo(env.gameRoot, 'mods'), 'EPERM']) });
}

/** .conflict 이름의 시각을 2026-12-07 12:34:56 (이 PC 의 시간대)으로 고정하는 저장소 시계. */
const FIXED_CLOCK = { now: () => new Date(2026, 11, 7, 12, 34, 56).getTime() };

test('기본 위치면 같이 쓰는 다섯 개를 빼고 모두 profiles/1.21.4-fabric 으로 옮긴다', async (t) => {
  const env = setup(t);
  makeLegacy(env.gameRoot);
  const before = snapshot(env.gameRoot);
  const store = await env.open();

  const outcome = await env.migrate({ store });

  assert.equal(outcome.result, 'moved');
  assert.equal(outcome.profileId, store.list()[0].id);
  await assertMigrated(env, before, store, outcome.profileId);
  assert.equal(store.selected().id, outcome.profileId);
});

test('같이 쓰는 폴더는 이름의 대소문자가 달라도 옮기지 않는다', async (t) => {
  const env = setup(t);
  makeLegacy(env.gameRoot);
  fs.renameSync(path.join(env.gameRoot, 'libraries'), path.join(env.gameRoot, 'Libraries'));

  assert.equal((await env.migrate()).result, 'moved');
  assert.deepEqual(fs.readdirSync(env.gameRoot).sort(), ['Libraries', 'assets', 'profiles', 'runtime', 'versions']);
});

test('fastpack 기록의 경로가 새 downloads 로 바뀐다', async (t) => {
  const env = setup(t);
  makeLegacy(env.gameRoot);

  await env.migrate();

  const final = path.join(env.root, '1.21.4-fabric');
  const record = fs.readFileSync(path.join(final, FASTPACK), 'utf8');
  assert.equal(record, fastPackRecord(path.join(final, 'downloads', 'abc')));
  assert.notEqual(record, fastPackRecord(path.join(env.gameRoot, 'downloads', 'abc')));
});

test('깨진 기록 파일은 그대로 둔다', async (t) => {
  const dir = tempDir(t, 'cafeteria 한글 폴더-');
  const from = '/home/홍 길동/.cafeteria/downloads';
  const to = '/home/홍 길동/.cafeteria/profiles/1.21.4-fabric/downloads';
  const path0 = 'pack.0.path=/home/홍 길동/.cafeteria/downloads/abc\n';
  const broken = [
    Buffer.from(`count=1\n${path0}bad=\\uZZZZ\n`),
    Buffer.from(`count=1\n${path0}bad=\\u12`),
    Buffer.concat([Buffer.from(`count=1\n${path0}#`), Buffer.from([0xff, 0xfe]), Buffer.from('\n')]),
  ];

  for (const [index, bytes] of broken.entries()) {
    const file = path.join(dir, `${index}.properties`);
    fs.writeFileSync(file, bytes);
    assert.equal(await rewriteFastPackPaths(file, from, to), false, String(index));
    assert.deepEqual(fs.readFileSync(file), bytes, String(index));
  }

  assert.equal(await rewriteFastPackPaths(path.join(dir, 'none.properties'), from, to), false);

  // 옮기기는 깨진 기록 때문에 멈추지 않고, 기록은 내용 그대로 함께 옮겨진다.
  const env = setup(t);
  makeLegacy(env.gameRoot, broken[0]);
  assert.equal((await env.migrate()).result, 'moved');
  assert.deepEqual(fs.readFileSync(path.join(env.root, '1.21.4-fabric', FASTPACK)), broken[0]);
});

test('fastpack 기록: 옛 경로의 한글 폴더 이름이 UTF-8 그대로든 \\uXXXX 든 새 downloads 로 바꾼다', async (t) => {
  const file = path.join(tempDir(t, 'cafeteria 한글 폴더-'), 'fastpack-lastpack.properties');
  fs.writeFileSync(file, [
    '#Cafeteria FastPack',
    'count=2',
    String.raw`pack.0.path=C\:\\Users\\\uD64D \uAE38\uB3D9\\AppData\\Roaming\\.cafeteria\\downloads\\abc`,
    String.raw`pack.1.path=C\:\\Users\\홍 길동\\AppData\\Roaming\\.cafeteria\\downloads\\def`,
    String.raw`server=mc.example.com\:25565`,
    '',
  ].join('\r\n'));

  const changed = await rewriteFastPackPaths(
    file,
    String.raw`C:\Users\홍 길동\AppData\Roaming\.cafeteria\downloads`,
    String.raw`C:\Users\홍 길동\AppData\Roaming\.cafeteria\profiles\1.21.4-fabric\downloads`,
  );

  assert.equal(changed, true);
  assert.equal(fs.readFileSync(file, 'utf8'), [
    '#Cafeteria FastPack',
    'count=2',
    String.raw`pack.0.path=C\:\\Users\\홍 길동\\AppData\\Roaming\\.cafeteria\\profiles\\1.21.4-fabric\\downloads\\abc`,
    String.raw`pack.1.path=C\:\\Users\\홍 길동\\AppData\\Roaming\\.cafeteria\\profiles\\1.21.4-fabric\\downloads\\def`,
    String.raw`server=mc.example.com\:25565`,
    '',
  ].join('\r\n'));
});

test('fastpack 기록: Properties 형식(이어진 줄, 주석, 이스케이프, 구분자, BOM)을 Java 처럼 읽고 바꾼 줄만 다시 쓴다', async (t) => {
  const file = path.join(tempDir(t, 'cafeteria 한글 폴더-'), 'fastpack-lastpack.properties');
  const lines = (rows) => rows.map(([text, end = '\r\n']) => text + end).join('');
  fs.writeFileSync(file, lines([
    ['\uFEFFbom=kept'],
    [String.raw`#Cafeteria FastPack: \uB9C8\uC9C0\uB9C9`],
    [String.raw`! pack.9.path=C\:\\Games\\.cafeteria\\downloads\\x`],
    [String.raw`#\uZZZZ 주석 안의 잘못된 이스케이프는 읽지 않는다`],
    [String.raw`server=mc.example.com\:25565`],
    ['count=6'],
    [String.raw`pack.0.path=C\:\\Games\\.cafe` + '\\'],
    [String.raw`    teria\\downloads\\abc`],
    [String.raw`pack.1.path = C\:\\Games\\.cafeteria\\downloads\\d\=e\#f\!g\ h`],
    [String.raw`pack.2.path:C\:\\Games\\.cafeteria\\downloads2\\x`],
    [String.raw`pack.3.path=C\:\\Elsewhere\\x`],
    [String.raw`pack.\u0034.path=C\:\\Games\\.cafeteria\\downloads\\k`],
    [''],
    [String.raw`   pack.5.path=C\:\\Games\\.cafeteria\\downloads\\m`, '\n'],
  ]));

  const changed = await rewriteFastPackPaths(
    file,
    String.raw`C:\Games\.cafeteria\downloads`,
    String.raw`C:\Games\.cafeteria\profiles\1.21.4-fabric\downloads`,
  );

  assert.equal(changed, true);
  assert.equal(fs.readFileSync(file, 'utf8'), lines([
    ['\uFEFFbom=kept'],
    [String.raw`#Cafeteria FastPack: \uB9C8\uC9C0\uB9C9`],
    [String.raw`! pack.9.path=C\:\\Games\\.cafeteria\\downloads\\x`],
    [String.raw`#\uZZZZ 주석 안의 잘못된 이스케이프는 읽지 않는다`],
    [String.raw`server=mc.example.com\:25565`],
    ['count=6'],
    [String.raw`pack.0.path=C\:\\Games\\.cafeteria\\profiles\\1.21.4-fabric\\downloads\\abc`],
    [String.raw`pack.1.path=C\:\\Games\\.cafeteria\\profiles\\1.21.4-fabric\\downloads\\d\=e\#f\!g h`],
    [String.raw`pack.2.path:C\:\\Games\\.cafeteria\\downloads2\\x`],
    [String.raw`pack.3.path=C\:\\Elsewhere\\x`],
    [String.raw`pack.4.path=C\:\\Games\\.cafeteria\\profiles\\1.21.4-fabric\\downloads\\k`],
    [''],
    [String.raw`   pack.5.path=C\:\\Games\\.cafeteria\\profiles\\1.21.4-fabric\\downloads\\m`, '\n'],
  ]));
  assert.equal(await rewriteFastPackPaths(
    file,
    String.raw`C:\Games\.cafeteria\downloads`,
    String.raw`C:\Games\.cafeteria\profiles\1.21.4-fabric\downloads`,
  ), false);
});

test('fastpack 기록: Windows 에서는 경로의 대소문자가 달라도 바꾼다', {
  skip: process.platform !== 'win32' && 'Windows 에서만 경로의 대소문자를 가리지 않는다',
}, async (t) => {
  const file = path.join(tempDir(t, 'cafeteria 한글 폴더-'), 'fastpack-lastpack.properties');
  fs.writeFileSync(file, String.raw`pack.0.path=c\:\\users\\홍 길동\\appdata\\roaming\\.CAFETERIA\\Downloads\\abc` + '\r\n');

  assert.equal(await rewriteFastPackPaths(
    file,
    String.raw`C:\Users\홍 길동\AppData\Roaming\.cafeteria\downloads`,
    String.raw`C:\Users\홍 길동\AppData\Roaming\.cafeteria\profiles\1.21.4-fabric\downloads`,
  ), true);
  assert.equal(
    fs.readFileSync(file, 'utf8'),
    String.raw`pack.0.path=C\:\\Users\\홍 길동\\AppData\\Roaming\\.cafeteria\\profiles\\1.21.4-fabric\\downloads\\abc` + '\r\n',
  );
});

test('설정에 게임 폴더가 따로 있으면 옮기지 않고 external 로 등록한다', async (t) => {
  const env = setup(t);
  const custom = path.join(env.base, '다른 곳', 'mc');
  makeLegacy(custom);
  write(path.join(env.gameRoot, 'mods', 'old.jar'), 'old');
  const before = snapshot(custom);
  const store = await env.open();

  const outcome = await env.migrate({ store, legacyGameDir: custom });

  const expected = [{ id: outcome.profileId, name: '1.21.4 Fabric', minecraft: '1.21.4', loader: 'fabric', javaPath: JAVA, dir: custom, external: true }];
  assert.equal(outcome.result, 'external');
  assert.deepEqual(store.list().map(summary), expected);
  assert.deepEqual(omit(snapshot(custom), [PROFILE_FILE]), before);
  assert.ok(fs.existsSync(path.join(custom, PROFILE_FILE)));
  assert.deepEqual(snapshot(env.gameRoot, ['profiles']), { 'mods/old.jar': sha1('old') });
  assert.deepEqual(fs.readdirSync(env.root), ['profiles.json']);
  assert.deepEqual((await env.open()).list().map(summary), expected);
});

test('설정의 게임 폴더가 기본 위치와 같은 폴더면(끝의 구분자, Windows 의 대소문자) 기본 위치로 보고 옮긴다', async (t) => {
  const variants = [(dir) => `${dir}${path.sep}`];

  if (process.platform === 'win32') {
    variants.push((dir) => dir.toUpperCase());
  }

  for (const variant of variants) {
    const env = setup(t);
    makeLegacy(env.gameRoot);
    const before = snapshot(env.gameRoot);
    const store = await env.open();

    const outcome = await env.migrate({ store, legacyGameDir: variant(env.gameRoot) });

    assert.equal(outcome.result, 'moved', variant(env.gameRoot));
    await assertMigrated(env, before, store, outcome.profileId);
  }
});

test('게임이 켜져 있으면 미루고 다음에 옮긴다', async (t) => {
  const env = setup(t);
  makeLegacy(env.gameRoot);
  const before = snapshot(env.gameRoot);
  const first = await env.open();

  // 런처가 막 켜진 때라 런처가 띄운 게임은 없다. 옛 폴더의 표지 파일로만 판단한다.
  const deferred = await env.migrate({ store: first, isLegacyRunning: async (dir) => dir === env.gameRoot });

  const [old] = first.list();
  assert.deepEqual(deferred, { result: 'pending', profileId: old.id });
  assert.deepEqual(summary(old), { id: old.id, name: '1.21.4 Fabric', minecraft: '1.21.4', loader: 'fabric', javaPath: JAVA, dir: env.gameRoot, external: true });
  assert.equal(first.migration().state, 'pending');
  assert.deepEqual(omit(snapshot(env.gameRoot, ['profiles']), [PROFILE_FILE]), before);
  assert.deepEqual(fs.readdirSync(env.root), ['profiles.json']);

  const second = await env.open();
  assert.equal(second.get(old.id).dir, env.gameRoot);
  const resumed = await env.migrate({ store: second });

  assert.deepEqual(resumed, { result: 'resumed', profileId: old.id });
  await assertMigrated(env, before, second, old.id);
});

test('미룬 옮기기를 이어서 할 때 옛 게임 폴더(= 런처 데이터 폴더)의 optifine/ 은 제자리에 두고 1.21.4 프로필로 가져가지 않는다', async (t) => {
  const env = setup(t);
  makeLegacy(env.gameRoot);
  const first = await env.open();
  const deferred = await env.migrate({ store: first, isLegacyRunning: async (dir) => dir === env.gameRoot });
  const [old] = first.list();
  assert.deepEqual(deferred, { result: 'pending', profileId: old.id });

  // 미룬 사이 받은 옵티파인 파일을 골랐다: 런처 데이터 폴더(기본 위치에서는 옛 게임 폴더와 같은 곳)의 optifine/ 에 생긴다.
  const received = path.join(env.gameRoot, 'optifine', 'OptiFine_1.21.4_HD_U_J3.jar');
  write(received, '받아 둔 옵티파인');

  const second = await env.open();
  assert.deepEqual(await env.migrate({ store: second }), { result: 'resumed', profileId: old.id });

  const final = path.join(env.root, '1.21.4-fabric');
  assert.equal(second.get(old.id).dir, final);
  assert.deepEqual(fs.readdirSync(env.gameRoot).sort(), ['assets', 'libraries', 'optifine', 'profiles', 'runtime', 'versions']);
  assert.deepEqual(snapshot(path.join(env.gameRoot, 'optifine')), { 'OptiFine_1.21.4_HD_U_J3.jar': sha1('받아 둔 옵티파인') });
  const moved = snapshot(final);
  assert.ok(moved['mods/a.jar'], '게임 항목은 옮긴다');
  assert.deepEqual(Object.keys(moved).filter((relative) => relative.toLowerCase().startsWith('optifine')), []);
  assert.equal(Object.values(moved).includes(sha1('받아 둔 옵티파인')), false);
});

test('rename 이 세 번째 항목에서 실패하면 모두 되돌린다', async (t) => {
  const env = setup(t);
  makeLegacy(env.gameRoot);
  const before = snapshot(env.gameRoot);
  const store = await env.open();

  // 세 번째 항목(options.txt)의 잠금이 풀리지 않는다: 몇 번 다시 해 봐도 실패하면 되돌린다.
  const outcome = await env.migrate({ store, rename: failingRename([intoStaging('options.txt'), 'EBUSY']) });

  const [profile] = store.list();
  assert.deepEqual(outcome, { result: 'rolled-back', profileId: profile.id });
  assert.ok(env.sleeps.length >= 2 && env.sleeps.reduce((sum, ms) => sum + ms, 0) < 3000, String(env.sleeps));
  assert.deepEqual(omit(snapshot(env.gameRoot, ['profiles']), [PROFILE_FILE]), before);
  assert.deepEqual([profile.dir, profile.external], [env.gameRoot, true]);
  assert.deepEqual(store.migration(), { state: 'pending' });
  assert.deepEqual(fs.readdirSync(env.root), ['profiles.json']);
  assert.ok(env.logs.some((line) => line.includes('options.txt') && line.includes('EBUSY')), env.logs.join('\n'));

  const again = await env.open();
  assert.deepEqual([again.get(profile.id).dir, again.get(profile.id).external], [env.gameRoot, true]);
  assert.deepEqual(again.migration(), { state: 'pending' });

  // 다음 실행에서 다시 시도한다.
  assert.deepEqual(await env.migrate({ store: again }), { result: 'resumed', profileId: profile.id });
  await assertMigrated(env, before, again, profile.id);
});

test('되돌리기도 실패하면 incomplete 로 알리고, .migration.json 이 각 항목의 자리를 그대로 적고, 아무것도 지우지 않고, 다음 실행에서 이어서 옮긴다', async (t) => {
  const env = setup(t);
  makeLegacy(env.gameRoot);
  const before = snapshot(env.gameRoot);
  const store = await env.open();

  const outcome = await splitMigration(env, store);

  // 갈라진 채 남은 프로필로 게임을 켜면 안 된다: 결과와 저장소의 옮기기 상태 모두에 적는다.
  const [profile] = store.list();
  assert.deepEqual(outcome, { result: 'rolled-back', profileId: profile.id, incomplete: true });
  assert.deepEqual(store.migration(), { state: 'pending', incomplete: true });
  assert.deepEqual((await env.open()).migration(), { state: 'pending', incomplete: true });
  const journal = readJson(path.join(env.root, '.migration.json'));
  assert.deepEqual(journal.entries.filter((entry) => entry.moved).map((entry) => entry.name), ['config', 'mods']);

  for (const { name, moved } of journal.entries) {
    assert.equal(fs.existsSync(path.join(journal.staging, name)), moved, name);
    assert.equal(fs.existsSync(path.join(env.gameRoot, name)), !moved, name);
  }

  const everywhere = { ...omit(snapshot(env.gameRoot, ['profiles']), [PROFILE_FILE]), ...snapshot(journal.staging) };
  assert.deepEqual(everywhere, before);
  assert.deepEqual([profile.dir, profile.external], [env.gameRoot, true]);
  assert.ok(env.logs.some((line) => line.includes('mods') && line.includes('EPERM')), env.logs.join('\n'));

  // 다음 실행이 다시 실패해도 깔끔하게 모두 되돌리면 incomplete 를 지운다.
  const retry = await env.open();
  const retried = await env.migrate({ store: retry, rename: failingRename([intoStaging('options.txt'), 'EBUSY']) });
  assert.deepEqual(retried, { result: 'rolled-back', profileId: profile.id });
  assert.deepEqual(retry.migration(), { state: 'pending' });
  assert.deepEqual(omit(snapshot(env.gameRoot, ['profiles']), [PROFILE_FILE]), before);

  const again = await env.open();
  assert.deepEqual(await env.migrate({ store: again }), { result: 'resumed', profileId: profile.id });
  await assertMigrated(env, before, again, profile.id);
});

test('잠금 때문에 rename 이 한 번 실패해도 조금 기다렸다가 다시 해서 되돌리지 않고 옮긴다', async (t) => {
  for (const code of ['EPERM', 'EBUSY', 'EACCES']) {
    const env = setup(t);
    makeLegacy(env.gameRoot);
    const before = snapshot(env.gameRoot);
    const store = await env.open();
    let failed = false;

    const outcome = await env.migrate({
      store,
      rename: async (from, to) => {
        if (!failed && path.basename(to) === 'options.txt') {
          failed = true;
          throw failing(code);
        }

        return fsp.rename(from, to);
      },
    });

    assert.deepEqual(outcome, { result: 'moved', profileId: store.list()[0].id }, code);
    assert.equal(env.sleeps.length, 1, code);
    await assertMigrated(env, before, store, outcome.profileId);
  }
});

test('잠금 오류가 아니면 다시 해 보지 않고 바로 되돌린다', async (t) => {
  const env = setup(t);
  makeLegacy(env.gameRoot);
  const before = snapshot(env.gameRoot);
  let attempts = 0;

  const outcome = await env.migrate({
    rename: async (from, to) => {
      if (path.basename(to) === 'options.txt') {
        attempts += 1;
        throw failing('EXDEV');
      }

      return fsp.rename(from, to);
    },
  });

  assert.equal(outcome.result, 'rolled-back');
  assert.equal(outcome.incomplete, undefined);
  assert.equal(attempts, 1);
  assert.deepEqual(env.sleeps, []);
  assert.deepEqual(omit(snapshot(env.gameRoot, ['profiles']), [PROFILE_FILE]), before);
});

test('되돌리지 못한 항목을 게임이 옛 폴더에 다시 만들었으면 원래 것은 제 이름으로, 새로 생긴 것은 .conflict 이름으로 함께 옮긴다', async (t) => {
  const env = setup(t, FIXED_CLOCK);
  makeLegacy(env.gameRoot);
  const before = snapshot(env.gameRoot);
  const split = await splitMigration(env);
  assert.equal(split.incomplete, true);
  // 그래도 옛 폴더로 게임을 켰다: 런처가 mods 에 모드를 넣고 게임이 config 를 새로 썼다.
  write(path.join(env.gameRoot, 'config', 'cafeteria.json'), '{"새로":true}');
  write(path.join(env.gameRoot, 'mods', 'cafeteria.jar'), 'new jar');
  // 같은 이름의 .conflict 가 이미 있으면 -2 를 붙인다 (그것도 그대로 옮긴다).
  write(path.join(env.gameRoot, 'mods.conflict-20261207-123456', 'old.txt'), 'older');
  const store = await env.open();

  const outcome = await env.migrate({ store });

  const conflicts = ['config.conflict-20261207-123456', 'mods.conflict-20261207-123456-2'];
  assert.deepEqual(outcome, { result: 'resumed', profileId: split.profileId, conflicts });
  await assertMigrated(env, before, store, split.profileId, { conflicts: [...conflicts, 'mods.conflict-20261207-123456'] });
  const final = path.join(env.root, '1.21.4-fabric');
  assert.deepEqual(snapshot(path.join(final, conflicts[0])), { 'cafeteria.json': sha1('{"새로":true}') });
  assert.deepEqual(snapshot(path.join(final, conflicts[1])), { 'cafeteria.jar': sha1('new jar') });
  assert.deepEqual(snapshot(path.join(final, 'mods.conflict-20261207-123456')), { 'old.txt': sha1('older') });
  assert.ok(env.logs.some((line) => line.includes(conflicts[0])), env.logs.join('\n'));
  assert.ok(env.logs.some((line) => line.includes(conflicts[1])), env.logs.join('\n'));
});

test('.conflict 이름으로 옮겨 두다가 꺼져도 다음 실행에서 이어서 옮긴다', async (t) => {
  for (const when of ['before', 'after']) {
    const env = setup(t, FIXED_CLOCK);
    makeLegacy(env.gameRoot);
    const before = snapshot(env.gameRoot);
    const split = await splitMigration(env);
    write(path.join(env.gameRoot, 'config', 'cafeteria.json'), '{"새로":true}');

    // 옮겨 두기가 이번 실행의 첫 rename 이다. 기록은 옮겨 두기 전에 그 자리를 적는다.
    await crashAt(env, await env.open(), 1, when);
    const journal = readJson(path.join(env.root, '.migration.json'));
    assert.deepEqual(journal.entries[0], { name: 'config.conflict-20261207-123456', from: 'config', moved: false }, when);

    const store = await env.open();
    const outcome = await env.migrate({ store });

    assert.deepEqual(outcome, { result: 'resumed', profileId: split.profileId, conflicts: ['config.conflict-20261207-123456'] }, when);
    await assertMigrated(env, before, store, split.profileId, { conflicts: ['config.conflict-20261207-123456'] });
    assert.deepEqual(snapshot(path.join(env.root, '1.21.4-fabric', 'config.conflict-20261207-123456')), { 'cafeteria.json': sha1('{"새로":true}') });
  }
});

test('옮겨 둔 뒤 되돌리면 원래 것은 옛 폴더의 제자리로, 옮겨 둔 것은 .conflict 이름으로 돌아가고 기록이 그 자리를 적는다', async (t) => {
  const env = setup(t, FIXED_CLOCK);
  makeLegacy(env.gameRoot);
  await splitMigration(env);
  write(path.join(env.gameRoot, 'config', 'cafeteria.json'), '{"새로":true}');
  write(path.join(env.gameRoot, 'mods', 'cafeteria.jar'), 'new jar');
  const [configAside, modsAside] = ['config.conflict-20261207-123456', 'mods.conflict-20261207-123456'];

  // options.txt 가 끝내 실패하고, 되돌리기의 마지막 항목(맨 먼저 옮겨 둔 config 의 것)도 끝내 실패한다.
  const outcome = await env.migrate({
    rename: failingRename([intoStaging('options.txt'), 'EBUSY'], [backTo(env.gameRoot, configAside), 'EPERM']),
  });

  assert.equal(outcome.incomplete, true);
  const journal = readJson(path.join(env.root, '.migration.json'));
  assert.deepEqual(journal.entries.slice(0, 4), [
    { name: configAside, from: 'config', moved: true },
    { name: modsAside, moved: false },
    { name: 'config', moved: false },
    { name: 'mods', moved: false },
  ]);
  assert.equal(fs.readFileSync(path.join(env.gameRoot, 'config', 'cafeteria.json'), 'utf8'), '{"zoom":true}');
  assert.equal(fs.readFileSync(path.join(env.gameRoot, 'mods', 'a.jar'), 'utf8'), 'jar');
  assert.deepEqual(snapshot(path.join(env.gameRoot, modsAside)), { 'cafeteria.jar': sha1('new jar') });
  assert.deepEqual(snapshot(path.join(journal.staging, configAside)), { 'cafeteria.json': sha1('{"새로":true}') });
});

test('옮길 자리에 이미 무엇이 있으면 덮어쓰지 않고 되돌린다', async (t) => {
  const env = setup(t);
  makeLegacy(env.gameRoot);
  const before = snapshot(env.gameRoot);
  let staging = null;

  const outcome = await env.migrate({
    rename: async (from, to) => {
      if (!staging) {
        // 다른 프로그램이 옮기던 폴더에 같은 이름의 파일을 만들었다.
        staging = path.dirname(to);
        write(path.join(staging, 'options.txt'), '다른 프로그램');
      }

      return fsp.rename(from, to);
    },
  });

  assert.equal(outcome.result, 'rolled-back');
  assert.deepEqual(omit(snapshot(env.gameRoot, ['profiles']), [PROFILE_FILE]), before);
  assert.equal(fs.readFileSync(path.join(staging, 'options.txt'), 'utf8'), '다른 프로그램');
  assert.ok(env.logs.some((line) => line.includes('options.txt') && line.includes('EEXIST')), env.logs.join('\n'));
});

test('도중에 꺼진 뒤(.migration.json 에 일부만 moved) 다음 실행에서 나머지를 옮긴다', async (t) => {
  const env = setup(t);
  makeLegacy(env.gameRoot);
  const before = snapshot(env.gameRoot);
  const first = await env.open();
  await crashAt(env, first, 3, 'before');

  const journal = readJson(path.join(env.root, '.migration.json'));
  assert.deepEqual(journal.entries.filter((entry) => entry.moved).map((entry) => entry.name), ['config', 'mods']);
  const [old] = first.list();

  // 다음 실행의 저장소에는 옛 폴더를 쓰는 그 프로필 하나만 보인다 (반쯤 옮긴 폴더는 프로필로 나타나지 않는다).
  const second = await env.open();
  assert.deepEqual(second.list().map(summary), [summary(old)]);
  const outcome = await env.migrate({ store: second });

  assert.deepEqual(outcome, { result: 'resumed', profileId: old.id });
  await assertMigrated(env, before, second, old.id);
});

test('어느 rename 에서 꺼져도 다음 실행에서 빠짐없이 옮긴다', async (t) => {
  // 꺼지지 않으면 rename 이 몇 번 불리는지 먼저 센다.
  const dry = setup(t);
  makeLegacy(dry.gameRoot);
  let total = 0;
  await dry.migrate({ rename: async (from, to) => { total += 1; return fsp.rename(from, to); } });
  assert.ok(total > 0);

  for (const when of ['before', 'after']) {
    for (let n = 1; n <= total; n += 1) {
      await t.test(`${n}번째 rename ${when === 'before' ? '전' : '직후'}`, async (st) => {
        const env = setup(st);
        makeLegacy(env.gameRoot);
        const before = snapshot(env.gameRoot);
        const first = await env.open();
        await crashAt(env, first, n, when);
        const [old] = first.list();

        const second = await env.open();
        assert.deepEqual(await env.migrate({ store: second }), { result: 'resumed', profileId: old.id });
        await assertMigrated(env, before, second, old.id);
      });
    }
  }
});

test('프로필 정보 파일까지 옮긴 직후 꺼지고 다음 실행의 옮기기가 실패하면, 그 프로필 하나만 옛 폴더를 쓴다', async (t) => {
  const env = setup(t);
  makeLegacy(env.gameRoot);
  const before = snapshot(env.gameRoot);
  const first = await env.open();
  let reached;
  const stopped = new Promise((resolve) => { reached = resolve; });
  env.migrate({
    store: first,
    rename: async (from, to) => {
      await fsp.rename(from, to);

      if (path.basename(from) === PROFILE_FILE) {
        reached();
        return new Promise(() => {}); // 끝나지 않는다: 런처가 꺼진 것과 같다.
      }

      return undefined;
    },
  });
  await stopped;
  const [old] = first.list();

  const second = await env.open();
  let publishAttempts = 0;
  const outcome = await env.migrate({
    store: second,
    rename: async (from, to) => {
      if (path.basename(to) === '1.21.4-fabric') {
        publishAttempts += 1;
        throw failing('EPERM');
      }

      return fsp.rename(from, to);
    },
  });
  assert.ok(publishAttempts > 1, String(publishAttempts));

  const expected = [{ ...summary(old), dir: env.gameRoot, external: true }];
  assert.deepEqual(outcome, { result: 'rolled-back', profileId: old.id });
  assert.deepEqual(second.list().map(summary), expected);
  assert.deepEqual((await env.open()).list().map(summary), expected);
  assert.deepEqual(omit(snapshot(env.gameRoot, ['profiles']), [PROFILE_FILE]), before);
});

test('옮기기 기록이 profiles 밖이나 같이 쓰는 폴더를 가리키거나 깨졌으면 따르지 않고 .broken 으로 치운다', async (t) => {
  const bad = [
    (env) => ({ staging: path.join(env.base, 'bait') }),
    (env) => ({ staging: path.join(env.root, 'bait') }),
    () => ({ entries: [{ name: '..', moved: false }] }),
    () => ({ entries: [{ name: 'profiles', moved: false }] }),
    () => ({ entries: [{ name: 'x.conflict-1', from: '..', moved: true }] }),
    () => ({ profileId: null }),
    () => '{ 깨진',
  ];

  for (const [index, change] of bad.entries()) {
    const env = setup(t);
    makeLegacy(env.gameRoot);
    const before = snapshot(env.gameRoot);
    const baits = [path.join(env.base, 'bait'), path.join(env.root, 'bait')];
    baits.forEach((bait) => write(path.join(bait, 'config', 'x.txt'), 'bait'));
    const changed = change(env);
    const journal = typeof changed === 'string' ? changed : JSON.stringify({
      format: 1, from: env.gameRoot, staging: path.join(env.root, '.migrating-test'), profileId: 'test', entries: [], ...changed,
    });
    write(path.join(env.root, '.migration.json'), journal);
    const store = await env.open();

    const outcome = await env.migrate({ store });

    assert.equal(outcome.result, 'moved', String(index));
    baits.forEach((bait) => assert.deepEqual(snapshot(bait), { 'config/x.txt': sha1('bait') }, String(index)));
    assert.equal(fs.readFileSync(path.join(env.root, '.migration.json.broken'), 'utf8'), journal);
    assert.deepEqual(fs.readdirSync(env.root).sort(), ['.migration.json.broken', '1.21.4-fabric', 'bait', 'profiles.json']);
    assert.deepEqual(omit(snapshot(path.join(env.root, '1.21.4-fabric'), [PROFILE_FILE]), [FASTPACK]), omit(pick(before, (relative) => !isShared(relative)), [FASTPACK]));
  }
});

test('기록이 깨진 채 꺼졌어도 남은 옮기던 폴더에서 이어서 모두 옮긴다', async (t) => {
  // 두 항목을 옮긴 뒤(리뷰의 재현), 그리고 프로필 정보 파일까지 모두 옮긴 뒤 꺼지고 기록이 0 으로 채워졌다.
  for (const [n, when, staged] of [[3, 'before', 2], [7, 'after', 7]]) {
    const env = setup(t);
    makeLegacy(env.gameRoot);
    const before = snapshot(env.gameRoot);
    const first = await env.open();
    await crashAt(env, first, n, when);
    const journalFile = path.join(env.root, '.migration.json');
    const { staging } = readJson(journalFile);
    assert.equal(fs.readdirSync(staging).length, staged);
    fs.writeFileSync(journalFile, Buffer.alloc(fs.statSync(journalFile).size));
    const [old] = first.list();

    const store = await env.open();
    const outcome = await env.migrate({ store });

    assert.deepEqual(outcome, { result: 'resumed', profileId: old.id }, String(n));
    await assertMigrated(env, before, store, old.id, { extraRoot: ['.migration.json.broken'] });
  }
});

test('기록이 깨진 뒤 이어서 옮기다 실패하면 남은 옮기던 폴더의 항목까지 모두 옛 폴더로 되돌린다', async (t) => {
  const env = setup(t);
  makeLegacy(env.gameRoot);
  const before = snapshot(env.gameRoot);
  await crashAt(env, await env.open(), 3, 'before');
  fs.writeFileSync(path.join(env.root, '.migration.json'), '{ 깨진');

  const outcome = await env.migrate({ rename: failingRename([intoStaging('options.txt'), 'EBUSY']) });

  assert.equal(outcome.result, 'rolled-back');
  assert.equal(outcome.incomplete, undefined);
  assert.deepEqual(omit(snapshot(env.gameRoot, ['profiles']), [PROFILE_FILE]), before);
  assert.deepEqual(fs.readdirSync(env.root).sort(), ['.migration.json.broken', 'profiles.json']);
});

test('옮기기를 끝낸 뒤에 남은 .migrating 폴더는 이어서 옮길 것으로 보지 않는다', async (t) => {
  const env = setup(t);
  makeLegacy(env.gameRoot);
  await env.migrate();
  write(path.join(env.root, '.migrating-stray001', 'x.txt'), 'x');
  const before = snapshot(env.gameRoot);

  const outcome = await env.migrate();

  assert.deepEqual(outcome, { result: 'none', profileId: null });
  assert.deepEqual(snapshot(env.gameRoot), before);
});

test('기록 없이 옮기던 폴더가 둘 이상 남았으면 아무것도 옮기지 않고 incomplete 로 알린다', async (t) => {
  const env = setup(t);
  makeLegacy(env.gameRoot);
  write(path.join(env.root, '.migrating-aaaa0001', 'mods', 'x.jar'), 'x');
  write(path.join(env.root, '.migrating-bbbb0002', 'config', 'y.json'), 'y');
  const before = snapshot(env.gameRoot);
  const store = await env.open();
  let renames = 0;

  const outcome = await env.migrate({ store, rename: async (from, to) => { renames += 1; return fsp.rename(from, to); } });

  const [profile] = store.list();
  assert.deepEqual(outcome, { result: 'rolled-back', profileId: profile.id, incomplete: true });
  assert.equal(renames, 0);
  assert.deepEqual([profile.dir, profile.external], [env.gameRoot, true]);
  assert.deepEqual(store.migration(), { state: 'pending', incomplete: true });
  assert.deepEqual((await env.open()).migration(), { state: 'pending', incomplete: true });
  assert.deepEqual(omit(snapshot(env.gameRoot), [PROFILE_FILE, 'profiles/profiles.json']), before);
  assert.ok(env.logs.some((line) => line.includes('옮기던 폴더')), env.logs.join('\n'));
});

test('새로 설치(루트에 같이 쓰는 것만 있거나 아무것도 없음)면 빈 1.21.4 Fabric 하나를 만든다', async (t) => {
  for (const withShared of [true, false]) {
    const env = setup(t);

    if (withShared) {
      SHARED_DIRS.forEach((shared) => write(path.join(env.gameRoot, shared, 'keep.bin'), shared));
    }

    const store = await env.open();
    const outcome = await env.migrate({ store, legacyJavaPath: withShared ? JAVA : '' });

    const final = path.join(env.root, '1.21.4-fabric');
    const expected = [{ id: outcome.profileId, name: '1.21.4 Fabric', minecraft: '1.21.4', loader: 'fabric', javaPath: withShared ? JAVA : '', dir: final, external: false }];
    assert.equal(outcome.result, 'fresh');
    assert.deepEqual(store.list().map(summary), expected);
    assert.deepEqual(fs.readdirSync(final), [PROFILE_FILE]);
    assert.deepEqual(fs.readdirSync(env.root).sort(), ['1.21.4-fabric', 'profiles.json']);
    assert.deepEqual(fs.readdirSync(env.gameRoot).sort(), withShared ? [...SHARED_DIRS, 'profiles'].sort() : ['profiles']);
    assert.deepEqual((await env.open()).list().map(summary), expected);
  }
});

test('프로필이 이미 있으면 루트에 mods 가 있어도 옮기지 않는다', async (t) => {
  const env = setup(t);
  const store = await env.open();
  const existing = await store.create({ name: '내 프로필', minecraft: '26.3', loader: 'fabric' });
  write(path.join(env.gameRoot, 'mods', 'a.jar'), 'jar');

  const outcome = await env.migrate({ store });

  assert.deepEqual(outcome, { result: 'none', profileId: null });
  assert.deepEqual(store.list().map((profile) => profile.id), [existing.id]);
  assert.deepEqual(snapshot(env.gameRoot, ['profiles']), { 'mods/a.jar': sha1('jar') });
  assert.deepEqual(fs.readdirSync(env.root).sort(), ['26.3-fabric', 'profiles.json']);
});

test('hasUnfinishedMigration: 옮기기 기록이나 옮기던 폴더가 남아 있으면 true', async (t) => {
  const env = setup(t);
  assert.equal(await hasUnfinishedMigration(env.gameRoot), false, 'profiles 폴더가 없으면 끝나지 않은 것이 없다');

  fs.mkdirSync(env.root, { recursive: true });
  write(path.join(env.root, 'profiles.json'), '{}');
  fs.mkdirSync(path.join(env.root, '1.21.4-fabric'));
  assert.equal(await hasUnfinishedMigration(env.gameRoot), false);

  write(path.join(env.root, '.migration.json'), '{}');
  assert.equal(await hasUnfinishedMigration(env.gameRoot), true, '기록이 남아 있다');
  fs.rmSync(path.join(env.root, '.migration.json'));

  fs.mkdirSync(path.join(env.root, '.migrating-ab12cd34'));
  assert.equal(await hasUnfinishedMigration(env.gameRoot), true, '옮기던 폴더가 남아 있다');
});

test('hasUnfinishedMigration: 갈라진 채 남은 옮기기는 true, 이어서 끝내거나 모두 되돌리면 false', async (t) => {
  const env = setup(t);
  makeLegacy(env.gameRoot);

  const split = await splitMigration(env, await env.open());
  assert.equal(split.incomplete, true);
  assert.equal(await hasUnfinishedMigration(env.gameRoot), true);

  // 다음 실행이 다시 실패해도 깔끔하게 모두 되돌리면 남는 것이 없다 (옛 폴더로 게임을 켜도 된다).
  const retried = await env.migrate({ rename: failingRename([intoStaging('options.txt'), 'EBUSY']) });
  assert.equal(retried.result, 'rolled-back');
  assert.equal(retried.incomplete, undefined);
  assert.equal(await hasUnfinishedMigration(env.gameRoot), false);

  // 그다음 실행에서 끝까지 옮긴다.
  assert.equal((await env.migrate()).result, 'resumed');
  assert.equal(await hasUnfinishedMigration(env.gameRoot), false);
});

/** 옮기기가 끝나지 않았다는 플레이·지우기 거절 (assertMigrationFinished) 의 오류 코드와 문구. 끝났으면 null. */
async function refusal(store, gameRoot, action) {
  try {
    await assertMigrationFinished(store, gameRoot, action);
    return null;
  } catch (error) {
    return { code: error.code, message: error.message };
  }
}

const PLAY_REFUSED = {
  code: 'MIGRATION_UNFINISHED',
  message: '옛 게임 폴더를 프로필 폴더로 옮기는 일이 끝나지 않아 게임을 켜지 않았습니다. 게임과 탐색기를 닫고 런처를 다시 켜면 이어서 옮깁니다.',
};
const REMOVE_REFUSED = {
  code: 'MIGRATION_UNFINISHED',
  message: '옛 게임 폴더를 프로필 폴더로 옮기는 일이 끝나지 않아 프로필을 삭제하지 않았습니다. 게임과 탐색기를 닫고 런처를 다시 켜면 이어서 옮깁니다.',
};

test('migrationBlocksPlay: 갈라진 채 남았거나, 끝내지 않은 옮기기의 기록·옮기던 폴더가 남았으면 막고, 끝낸 뒤에 남은 기록은 보지 않는다', () => {
  assert.equal(migrationBlocksPlay({ state: 'pending', incomplete: true }, false), true, 'incomplete 면 남은 것이 없어도 막는다');
  assert.equal(migrationBlocksPlay({ state: 'pending' }, true), true, '미룬 옮기기의 기록이나 옮기던 폴더가 남았다');
  assert.equal(migrationBlocksPlay({ state: 'done' }, true), false, '끝낸 뒤 지우지 못한 기록만 남았다');
  assert.equal(migrationBlocksPlay(null, true), true, '상태가 없는데 옮기던 폴더가 남았다');
  assert.equal(migrationBlocksPlay({ state: 'pending' }, false), false, '게임이 켜져 있어 미뤘을 뿐이면 옛 폴더로 켜도 된다');
  assert.equal(migrationBlocksPlay(null, false), false);
  assert.equal(migrationBlocksPlay({ state: 'done' }, false), false);
});

test('assertMigrationFinished: 옮기기가 끝나지 않았으면 플레이와 프로필 지우기를 MIGRATION_UNFINISHED 로 거절한다 (갈라짐, 미룬 옮기기의 기록, 상태 없이 옮기던 폴더)', async (t) => {
  // 갈라진 채 남았다 (incomplete).
  const split = setup(t);
  makeLegacy(split.gameRoot);
  const splitStore = await split.open();
  assert.equal((await splitMigration(split, splitStore)).incomplete, true);
  assert.deepEqual(await refusal(splitStore, split.gameRoot, 'play'), PLAY_REFUSED);
  assert.deepEqual(await refusal(splitStore, split.gameRoot, 'remove'), REMOVE_REFUSED);

  // 옮기다 꺼져서 미룬 상태(pending)와 기록이 남았다. 다음 실행이 이어서 옮기기 전의 모습.
  const crashed = setup(t);
  makeLegacy(crashed.gameRoot);
  await crashAt(crashed, await crashed.open(), 3, 'after');
  const reopened = await crashed.open();
  assert.equal(reopened.migration().state, 'pending');
  assert.ok(fs.existsSync(path.join(crashed.root, '.migration.json')));
  assert.deepEqual(await refusal(reopened, crashed.gameRoot, 'play'), PLAY_REFUSED);
  assert.deepEqual(await refusal(reopened, crashed.gameRoot, 'remove'), REMOVE_REFUSED);

  // 상태가 없는데(목록이 새로 만들어짐) 옮기던 폴더가 남았다.
  const stray = setup(t);
  write(path.join(stray.root, '.migrating-ab12cd34', 'mods', 'a.jar'), 'jar');
  const strayStore = await stray.open();
  assert.equal(strayStore.migration(), null);
  assert.deepEqual(await refusal(strayStore, stray.gameRoot, 'play'), PLAY_REFUSED);
  assert.deepEqual(await refusal(strayStore, stray.gameRoot, 'remove'), REMOVE_REFUSED);
});

test('assertMigrationFinished: 끝낸 옮기기에 지우지 못한 기록이 남았거나 게임이 켜져 있어 미뤘을 뿐이면 플레이와 지우기를 막지 않는다', async (t) => {
  const done = setup(t);
  makeLegacy(done.gameRoot);
  const doneStore = await done.open();
  assert.equal((await done.migrate({ store: doneStore })).result, 'moved');
  write(path.join(done.root, '.migration.json'), '{}');
  assert.equal(await refusal(doneStore, done.gameRoot, 'play'), null);
  assert.equal(await refusal(doneStore, done.gameRoot, 'remove'), null);

  const deferred = setup(t);
  makeLegacy(deferred.gameRoot);
  const deferredStore = await deferred.open();
  assert.equal((await deferred.migrate({ store: deferredStore, isLegacyRunning: async () => true })).result, 'pending');
  assert.equal(await refusal(deferredStore, deferred.gameRoot, 'play'), null);
  assert.equal(await refusal(deferredStore, deferred.gameRoot, 'remove'), null);
});

/** 저장소의 adopt 를 부른 횟수를 센다 (설정의 게임 폴더를 몇 번 열어 보았는지). */
function countAdopts(store) {
  const counter = { calls: 0 };
  const adopt = store.adopt.bind(store);
  store.adopt = (fields) => {
    counter.calls += 1;
    return adopt(fields);
  };
  return counter;
}

const UNREACHABLE_NOTICE = '설정에 정해 둔 게임 폴더를 열 수 없어서 새 기본 프로필을 만들었습니다. 그 폴더의 파일은 건드리지 않았습니다. 폴더를 다시 연결하면 다음에 런처를 켤 때 프로필로 추가합니다.';
const ADOPTED_NOTICE = '예전 게임 폴더를 찾아서 프로필로 추가했습니다.';

/** 처음 켤 때 설정의 게임 폴더를 열 수 없어서 기본 위치에 새로 만든 첫 프로필. */
function fallbackProfile(env, id) {
  return { id, name: '1.21.4 Fabric', minecraft: '1.21.4', loader: 'fabric', javaPath: JAVA, dir: path.join(env.root, '1.21.4-fabric'), external: false };
}

/** 열 수 없는 설정의 게임 폴더로 처음 켠 뒤의 모습: 기본 위치에 새 프로필 하나, 게임을 켤 수 있고, 그 폴더는 옮기기 상태에만 적혀 있다. */
async function assertStartedWithoutFolder(env, store, outcome, custom) {
  const fallback = fallbackProfile(env, outcome.profileId);
  assert.deepEqual(outcome, { result: 'unreachable', profileId: fallback.id });
  assert.deepEqual(store.list().map(summary), [fallback]);
  assert.equal(store.selected().id, fallback.id);
  assert.deepEqual(fs.readdirSync(fallback.dir), [PROFILE_FILE]);
  assert.deepEqual(store.migration(), { state: 'done', unreachable: custom });
  assert.equal(await refusal(store, env.gameRoot, 'play'), null, '새 프로필로 게임을 켤 수 있다');
  assert.deepEqual(migrationNotices(outcome), [UNREACHABLE_NOTICE]);
  assert.ok(env.logs.every((line) => !line.includes(custom) && !line.includes(env.base)), env.logs.join('\n'));
  assert.deepEqual((await env.open()).list().map(summary), [fallback]);
  return fallback;
}

test('설정의 게임 폴더 자리에 파일이 있어 열 수 없으면(ENOTDIR) 그 폴더는 건드리지 않고 기본 위치에 새 1.21.4 Fabric 을 만들고, 폴더가 생긴 다음 실행에서 프로필로 더한다', async (t) => {
  const env = setup(t);
  const blocker = path.join(env.base, '외장 디스크');
  write(blocker, '폴더가 아니라 파일');
  const custom = path.join(blocker, 'mc');
  const first = await env.open();
  const firstAdopts = countAdopts(first);

  const outcome = await env.migrate({ store: first, legacyGameDir: custom });

  const fallback = await assertStartedWithoutFolder(env, first, outcome, custom);
  assert.equal(firstAdopts.calls, 1, '설정의 폴더는 한 번만 열어 본다');
  assert.equal(fs.readFileSync(blocker, 'utf8'), '폴더가 아니라 파일');
  assert.ok(env.logs.some((line) => line.includes('ENOTDIR')), env.logs.join('\n'));

  // 다음 실행: 아직 열 수 없으면 아무것도 하지 않고 기억은 그대로 둔다.
  const second = await env.open();
  const secondAdopts = countAdopts(second);
  assert.deepEqual(await env.migrate({ store: second, legacyGameDir: custom }), { result: 'none', profileId: null });
  assert.equal(secondAdopts.calls, 0);
  assert.deepEqual(second.list().map(summary), [fallback]);
  assert.deepEqual(second.migration(), { state: 'done', unreachable: custom });

  // 폴더가 생기면(디스크를 다시 연결함) 그다음 실행에서 external 프로필로 더하고 기억을 지운다. 고른 프로필은 그대로다.
  fs.rmSync(blocker);
  makeLegacy(custom);
  const before = snapshot(custom);
  const third = await env.open();
  const adopted = await env.migrate({ store: third, legacyGameDir: custom });

  const added = { id: adopted.profileId, name: '1.21.4 Fabric (예전 폴더)', minecraft: '1.21.4', loader: 'fabric', javaPath: JAVA, dir: custom, external: true };
  assert.deepEqual(adopted, { result: 'adopted', profileId: added.id });
  assert.deepEqual(third.list().map(summary), [fallback, added]);
  assert.equal(third.selected().id, fallback.id);
  assert.deepEqual(third.migration(), { state: 'done' });
  assert.deepEqual(omit(snapshot(custom), [PROFILE_FILE]), before, '그 폴더에는 프로필 정보 파일만 더해진다');
  assert.deepEqual(migrationNotices(adopted), [ADOPTED_NOTICE]);
  assert.ok(env.logs.every((line) => !line.includes(custom) && !line.includes(env.base)), env.logs.join('\n'));

  const fourth = await env.open();
  assert.deepEqual(fourth.list().map(summary), [fallback, added]);
  assert.deepEqual(await env.migrate({ store: fourth, legacyGameDir: custom }), { result: 'none', profileId: null }, '더한 뒤에는 다시 보지 않는다');
  assert.deepEqual(fourth.list().map(summary), [fallback, added]);
});

test('설정의 게임 폴더가 있는 드라이브가 연결돼 있지 않으면(ENOENT) 기본 위치에 새 프로필을 만들고, 계속 없으면 실행마다 한 번 보고 넘어간다', {
  skip: process.platform !== 'win32' && '드라이브 문자는 Windows 에만 있다',
}, async (t) => {
  const env = setup(t);
  const letter = [...'ZYXWVUTSRQPONMLKJIHG'].find((candidate) => !fs.existsSync(`${candidate}:\\`));
  assert.ok(letter, '이 PC 에 쓰지 않는 드라이브 문자가 없다');
  const custom = `${letter}:\\games\\mc`;
  const first = await env.open();
  const firstAdopts = countAdopts(first);

  const outcome = await env.migrate({ store: first, legacyGameDir: custom });

  const fallback = await assertStartedWithoutFolder(env, first, outcome, custom);
  assert.equal(firstAdopts.calls, 1);
  assert.ok(env.logs.some((line) => line.includes('ENOENT')), env.logs.join('\n'));

  for (let start = 0; start < 2; start += 1) {
    const next = await env.open();
    const adopts = countAdopts(next);
    assert.deepEqual(await env.migrate({ store: next, legacyGameDir: custom }), { result: 'none', profileId: null });
    assert.equal(adopts.calls, 0);
    assert.deepEqual(next.list().map(summary), [fallback]);
    assert.deepEqual(next.migration(), { state: 'done', unreachable: custom });
    assert.equal(await refusal(next, env.gameRoot, 'play'), null);
  }
});

test('다시 연결된 설정의 게임 폴더에서 게임이 켜져 있으면 프로필로 더하는 것을 다음 실행으로 미룬다 (옮기기와 같은 규칙)', async (t) => {
  const env = setup(t);
  const blocker = path.join(env.base, '외장 디스크');
  write(blocker, '파일');
  const custom = path.join(blocker, 'mc');
  const outcome = await env.migrate({ legacyGameDir: custom });
  assert.equal(outcome.result, 'unreachable');
  fs.rmSync(blocker);
  makeLegacy(custom);
  const checked = [];

  const running = await env.migrate({ legacyGameDir: custom, isLegacyRunning: async (dir) => { checked.push(dir); return true; } });

  assert.deepEqual(running, { result: 'none', profileId: null });
  assert.deepEqual(checked, [custom]);
  assert.equal(fs.existsSync(path.join(custom, PROFILE_FILE)), false);
  const store = await env.open();
  assert.deepEqual(store.migration(), { state: 'done', unreachable: custom });
  assert.equal(store.list().length, 1);
  assert.equal((await env.migrate({ store, legacyGameDir: custom })).result, 'adopted');
});

/** 처음 켤 때 열 수 없던 설정의 게임 폴더로 한 번 켜 둔 뒤 그 폴더를 만든다 (다시 연결함). 다음 실행이 그 폴더를 읽어 보게 된다. */
async function reconnectLater(env) {
  const blocker = path.join(env.base, '외장 디스크');
  write(blocker, '파일');
  const custom = path.join(blocker, 'mc');
  assert.equal((await env.migrate({ legacyGameDir: custom })).result, 'unreachable');
  fs.rmSync(blocker);
  makeLegacy(custom);
  return custom;
}

test('다시 연결된 설정의 게임 폴더를 읽어 보는데 3초 안에 답이 없으면(연결이 끊긴 네트워크 폴더) 읽을 수 없는 것으로 보고 그 폴더를 기억한 채 시작을 마치며, 늦게 온 답은 버린다', {
  timeout: 10000,
}, async (t) => {
  const env = setup(t);
  const custom = await reconnectLater(env);
  // 시작이 읽기를 기다리며 끝나지 않으면 이 검사가 10초에 실패하도록 이벤트 루프를 살려 둔다 (비면 뒤의 검사까지 취소된다).
  const alive = setInterval(() => {}, 1000);
  t.after(() => clearInterval(alive));
  const readdir = fsp.readdir;
  const asked = [];
  let answer = null;
  t.mock.method(fsp, 'readdir', (dir, ...rest) => {
    if (path.resolve(String(dir)) !== path.resolve(custom)) {
      return readdir(dir, ...rest);
    }

    asked.push(dir);
    return new Promise((resolve) => { answer = resolve; });
  });
  const store = await env.open();
  const adopts = countAdopts(store);
  const started = Date.now();

  const outcome = await env.migrate({ store, legacyGameDir: custom });

  const waited = Date.now() - started;
  assert.deepEqual(outcome, { result: 'none', profileId: null });
  assert.ok(waited >= 2900 && waited < 6000, `${waited} ms 기다렸다 (3초를 기다려야 한다)`);
  assert.equal(asked.length, 1);
  assert.equal(adopts.calls, 0);
  assert.deepEqual(store.migration(), { state: 'done', unreachable: custom });
  assert.deepEqual(migrationNotices(outcome), []);

  // 늦게 온 답(읽을 수 있음)은 버린다: 프로필을 더하지도 기억을 지우지도 않는다.
  answer([]);
  await new Promise((resolve) => { setImmediate(resolve); });
  assert.equal(adopts.calls, 0);
  assert.equal(store.list().length, 1);
  assert.deepEqual(store.migration(), { state: 'done', unreachable: custom });
  assert.deepEqual((await env.open()).migration(), { state: 'done', unreachable: custom });
  assert.equal(fs.existsSync(path.join(custom, PROFILE_FILE)), false);
  assert.ok(env.logs.every((line) => !line.includes(custom) && !line.includes(env.base)), env.logs.join('\n'));
});

const NOT_ADOPTED_NOTICE = "예전 게임 폴더를 프로필로 추가하지 못했습니다. 프로필이 20개이거나, 이름이 '1.21.4 Fabric (예전 폴더)' 인 프로필이 있거나, 폴더에 쓸 수 없습니다. 원인을 없애면 다음에 런처를 켤 때 다시 추가합니다.";

/**
 * 다시 연결된 설정의 게임 폴더를 읽을 수 있는데 프로필로 더하지 못하면: 처음 한 번만 경로 없이 알리고 알렸음을 옮기기 상태(메인만 읽는다)에 적어 두며,
 * 그 폴더는 계속 기억한다. 원인이 그대로인 다음 실행들은 알리지 않고 다시 해 보고, 원인을 없앤 다음 실행에서 프로필로 더한다.
 * cause: code(로그에 남는 오류 코드), block(env) 원인을 만든다, patch(store) 연 저장소마다 할 일(없어도 됨), unblock(env, store) 원인을 없앤다.
 */
async function assertNotAdoptedOnce(t, cause) {
  const env = setup(t);
  const custom = await reconnectLater(env);
  await cause.block(env);
  const open = async () => {
    const store = await env.open();
    cause.patch?.(store);
    return { store, adopts: countAdopts(store) };
  };
  const remembered = { state: 'done', unreachable: custom, notAdoptedShown: true };

  const first = await open();
  const outcome = await env.migrate({ store: first.store, legacyGameDir: custom });

  assert.deepEqual(outcome, { result: 'not-adopted', profileId: null });
  assert.equal(first.adopts.calls, 1);
  assert.deepEqual(migrationNotices(outcome), [NOT_ADOPTED_NOTICE]);
  assert.deepEqual(first.store.migration(), remembered);
  assert.deepEqual((await env.open()).migration(), remembered, '알렸음을 profiles.json 에 적어 둔다');
  assert.ok(env.logs.some((line) => line.includes(cause.code)), env.logs.join('\n'));
  assert.equal(fs.existsSync(path.join(custom, PROFILE_FILE)), false);
  assert.equal(await refusal(first.store, env.gameRoot, 'play'), null);

  for (let start = 0; start < 2; start += 1) {
    const next = await open();
    assert.deepEqual(await env.migrate({ store: next.store, legacyGameDir: custom }), { result: 'none', profileId: null }, '두 번째부터는 알리지 않는다');
    assert.equal(next.adopts.calls, 1, '실행마다 다시 해 본다');
    assert.deepEqual(next.store.migration(), remembered);
  }

  const fixed = await env.open();
  await cause.unblock(env, fixed);
  const adopted = await env.migrate({ store: fixed, legacyGameDir: custom });

  assert.equal(adopted.result, 'adopted');
  assert.deepEqual(migrationNotices(adopted), [ADOPTED_NOTICE]);
  assert.equal(fixed.get(adopted.profileId).dir, custom);
  assert.equal(fixed.get(adopted.profileId).name, '1.21.4 Fabric (예전 폴더)');
  assert.deepEqual(fixed.migration(), { state: 'done' });
  assert.ok(env.logs.every((line) => !line.includes(custom) && !line.includes(env.base)), env.logs.join('\n'));
}

test('다시 연결된 설정의 게임 폴더에 쓸 수 없어(EPERM) 프로필로 더하지 못하면 처음 한 번만 알리고, 그 뒤로는 알리지 않고 다시 해 보다가 쓸 수 있게 되면 더한다', async (t) => {
  let blocked = false;
  await assertNotAdoptedOnce(t, {
    code: 'EPERM',
    block: async () => { blocked = true; },
    // 읽기 전용 폴더·랜섬웨어 방지(제어된 폴더 액세스)처럼 프로필 정보 파일을 쓰지 못한다. 실제 오류처럼 메시지에 경로가 들어 있다.
    patch: (store) => {
      const writeProfileFile = store.writeProfileFile.bind(store);
      store.writeProfileFile = async (profile) => {
        if (blocked) {
          throw Object.assign(new Error(`EPERM: operation not permitted, open '${path.join(profile.dir, PROFILE_FILE)}'`), { code: 'EPERM' });
        }

        return writeProfileFile(profile);
      };
    },
    unblock: async () => { blocked = false; },
  });
});

test('다시 연결된 설정의 게임 폴더를 더할 이름(1.21.4 Fabric (예전 폴더))의 프로필이 이미 있으면(DUPLICATE_PROFILE_NAME) 처음 한 번만 알리고, 그 이름을 바꾸면 다음 실행에서 더한다', async (t) => {
  let taken = null;
  await assertNotAdoptedOnce(t, {
    code: 'DUPLICATE_PROFILE_NAME',
    block: async (env) => { taken = await (await env.open()).create({ name: '1.21.4 Fabric (예전 폴더)', minecraft: '1.21.4', loader: 'vanilla' }); },
    unblock: async (env, store) => { await store.update(taken.id, { name: '바닐라' }); },
  });
});

test('프로필이 20개라(TOO_MANY_PROFILES) 다시 연결된 설정의 게임 폴더를 더하지 못하면 처음 한 번만 알리고, 하나를 지우면 다음 실행에서 더한다', async (t) => {
  const made = [];
  await assertNotAdoptedOnce(t, {
    code: 'TOO_MANY_PROFILES',
    block: async (env) => {
      const store = await env.open();

      while (store.list().length < 20) {
        made.push(await store.create({ name: `프로필 ${made.length + 1}`, minecraft: '1.21.4', loader: 'fabric' }));
      }
    },
    unblock: async (env, store) => {
      store.trash = (dir) => fsp.rm(dir, { recursive: true, force: true });
      await store.remove(made[0].id);
    },
  });
});

test('migrationNotices: 옮기기 결과마다 알릴 것 (경로 없이)', () => {
  assert.deepEqual(migrationNotices({ result: 'none', profileId: null }), []);
  assert.deepEqual(migrationNotices({ result: 'moved', profileId: 'p' }), []);
  assert.deepEqual(migrationNotices({ result: 'external', profileId: 'p' }), []);
  assert.deepEqual(migrationNotices({ result: 'unreachable', profileId: 'p' }), [UNREACHABLE_NOTICE]);
  assert.deepEqual(migrationNotices({ result: 'adopted', profileId: 'p' }), [ADOPTED_NOTICE]);
  assert.deepEqual(migrationNotices({ result: 'not-adopted', profileId: null }), [NOT_ADOPTED_NOTICE]);
  assert.deepEqual(migrationNotices({ result: 'pending', profileId: 'p' }), ['게임이 켜져 있어서 옛 게임 폴더를 프로필 폴더로 옮기지 않았습니다. 게임을 끄고 런처를 다시 켜면 옮깁니다.']);
  assert.deepEqual(migrationNotices({ result: 'rolled-back', profileId: 'p' }), ['옛 게임 폴더를 프로필 폴더로 옮기지 못해 모두 되돌려 두었습니다. 다음에 런처를 켤 때 다시 옮겨 봅니다.']);
  assert.deepEqual(migrationNotices({ result: 'rolled-back', profileId: 'p', incomplete: true }), ['옛 게임 폴더를 프로필 폴더로 옮기다가 일부를 되돌리지 못했습니다. 데이터가 두 곳에 나뉘어 있어 게임을 켜지 못하게 막아 두었습니다. 게임과 탐색기를 닫고 런처를 다시 켜면 이어서 옮깁니다.']);
  assert.deepEqual(migrationNotices({ result: 'resumed', profileId: 'p', conflicts: ['mods.conflict-20261207-123456'] }), ['옛 게임 폴더를 옮기는 동안 게임이 다시 만든 항목은 덮어쓰지 않고 이름을 바꿔 프로필 폴더에 함께 옮겨 두었습니다. 필요한 내용이 있으면 직접 옮겨 주세요.\nmods.conflict-20261207-123456']);
});

test('옮기기를 끝내면 onMoved 를 새 폴더로 한 번 부르고, 미루거나 되돌리거나 옮길 것이 없으면 부르지 않는다', async (t) => {
  const env = setup(t);
  makeLegacy(env.gameRoot);
  const calls = [];
  const onMoved = async (dir) => { calls.push(dir); };

  assert.equal((await env.migrate({ onMoved, isLegacyRunning: async () => true })).result, 'pending');
  assert.equal((await env.migrate({ onMoved, rename: failingRename([intoStaging('options.txt'), 'EBUSY']) })).result, 'rolled-back');
  assert.deepEqual(calls, []);
  assert.equal((await env.migrate({ onMoved })).result, 'resumed');
  assert.deepEqual(calls, [path.join(env.root, '1.21.4-fabric')]);
  assert.equal((await env.migrate({ onMoved })).result, 'none');
  assert.equal(calls.length, 1);

  const moved = setup(t);
  makeLegacy(moved.gameRoot);
  const movedCalls = [];
  assert.equal((await moved.migrate({ onMoved: async (dir) => { movedCalls.push(dir); } })).result, 'moved');
  assert.deepEqual(movedCalls, [path.join(moved.root, '1.21.4-fabric')]);

  const fresh = setup(t);
  const freshCalls = [];
  assert.equal((await fresh.migrate({ onMoved: async (dir) => { freshCalls.push(dir); } })).result, 'fresh');
  assert.deepEqual(freshCalls, []);
});
