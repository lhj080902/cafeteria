'use strict';

const assert = require('node:assert/strict');
const crypto = require('node:crypto');
const fs = require('node:fs');
const fsp = require('node:fs/promises');
const path = require('node:path');
const { test } = require('node:test');
const { ProfileStore } = require('../../src/main/profiles');
const { migrateIfNeeded, rewriteFastPackPaths } = require('../../src/main/profile-migration');
const { tempDir } = require('./helpers');

const JAVA = 'C:\\Java 21\\bin\\javaw.exe';
const PROFILE_FILE = 'cafeteria-profile.json';
const FASTPACK = 'config/fastpack-lastpack.properties';
const SHARED_DIRS = ['assets', 'libraries', 'runtime', 'versions'];

/** 경로에 한글과 띄어쓰기가 든 임시 기본 게임 폴더(.cafeteria)와, 그 profiles/ 를 쓰는 저장소. */
function setup(t) {
  const base = tempDir(t, 'cafeteria 한글 폴더-');
  const gameRoot = path.join(base, '.cafeteria');
  const root = path.join(gameRoot, 'profiles');
  const logs = [];
  const log = { info: (line) => logs.push(line), warn: (line) => logs.push(line), error: (line) => logs.push(line) };
  const open = () => new ProfileStore({
    root,
    trash: async () => { throw new Error('옮기기는 아무것도 휴지통으로 보내지 않는다'); },
  }).load();
  const migrate = async ({ store, ...options } = {}) => migrateIfNeeded({
    store: store || await open(),
    gameRoot,
    legacyGameDir: '',
    legacyJavaPath: JAVA,
    isLegacyRunning: async () => false,
    log,
    ...options,
  });
  return { base, gameRoot, root, logs, open, migrate };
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

/** 다 옮긴 모습: 루트에는 같이 쓰는 것만, 게임 파일은 모두 같은 내용으로 profiles/1.21.4-fabric 에, 프로필은 그것 하나. */
async function assertMigrated(env, before, store, profileId) {
  const final = path.join(env.root, '1.21.4-fabric');
  assert.deepEqual(fs.readdirSync(env.gameRoot).sort(), ['assets', 'libraries', 'profiles', 'runtime', 'versions']);
  assert.deepEqual(fs.readdirSync(env.root).sort(), ['1.21.4-fabric', 'profiles.json']);
  assert.deepEqual(snapshot(env.gameRoot, ['profiles']), pick(before, isShared));
  assert.deepEqual(omit(snapshot(final, [PROFILE_FILE]), [FASTPACK]), omit(pick(before, (relative) => !isShared(relative)), [FASTPACK]));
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

test('rename 이 세 번째 항목에서 실패하면 모두 되돌린다', async (t) => {
  const env = setup(t);
  makeLegacy(env.gameRoot);
  const before = snapshot(env.gameRoot);
  const store = await env.open();
  let calls = 0;

  const outcome = await env.migrate({
    store,
    rename: async (from, to) => {
      calls += 1;

      if (calls === 3) {
        throw failing('EBUSY');
      }

      return fsp.rename(from, to);
    },
  });

  const [profile] = store.list();
  assert.deepEqual(outcome, { result: 'rolled-back', profileId: profile.id });
  assert.deepEqual(omit(snapshot(env.gameRoot, ['profiles']), [PROFILE_FILE]), before);
  assert.deepEqual([profile.dir, profile.external], [env.gameRoot, true]);
  assert.equal(store.migration().state, 'pending');
  assert.deepEqual(fs.readdirSync(env.root), ['profiles.json']);
  assert.ok(env.logs.some((line) => line.includes('options.txt') && line.includes('EBUSY')), env.logs.join('\n'));

  const again = await env.open();
  assert.deepEqual([again.get(profile.id).dir, again.get(profile.id).external], [env.gameRoot, true]);
  assert.equal(again.migration().state, 'pending');

  // 다음 실행에서 다시 시도한다.
  assert.deepEqual(await env.migrate({ store: again }), { result: 'resumed', profileId: profile.id });
  await assertMigrated(env, before, again, profile.id);
});

test('되돌리기도 실패하면 .migration.json 이 각 항목의 자리를 그대로 적고, 아무것도 지우지 않고, 다음 실행에서 이어서 옮긴다', async (t) => {
  const env = setup(t);
  makeLegacy(env.gameRoot);
  const before = snapshot(env.gameRoot);
  const store = await env.open();
  let calls = 0;

  // 1 config, 2 mods 를 옮긴 뒤 3 options.txt 에서 실패 → 4 mods 되돌리기도 실패하면 거기서 멈춘다 (config 도 옮긴 자리에 남는다).
  const outcome = await env.migrate({
    store,
    rename: async (from, to) => {
      calls += 1;

      if (calls === 3 || calls === 4) {
        throw failing(calls === 3 ? 'EBUSY' : 'EPERM');
      }

      return fsp.rename(from, to);
    },
  });

  const [profile] = store.list();
  assert.deepEqual(outcome, { result: 'rolled-back', profileId: profile.id });
  const journal = readJson(path.join(env.root, '.migration.json'));
  assert.deepEqual(journal.entries.filter((entry) => entry.moved).map((entry) => entry.name), ['config', 'mods']);

  for (const { name, moved } of journal.entries) {
    assert.equal(fs.existsSync(path.join(journal.staging, name)), moved, name);
    assert.equal(fs.existsSync(path.join(env.gameRoot, name)), !moved, name);
  }

  const everywhere = { ...omit(snapshot(env.gameRoot, ['profiles']), [PROFILE_FILE]), ...snapshot(journal.staging) };
  assert.deepEqual(everywhere, before);
  assert.deepEqual([profile.dir, profile.external], [env.gameRoot, true]);
  assert.equal(store.migration().state, 'pending');
  assert.ok(env.logs.some((line) => line.includes('mods') && line.includes('EPERM')), env.logs.join('\n'));

  const again = await env.open();
  assert.deepEqual(await env.migrate({ store: again }), { result: 'resumed', profileId: profile.id });
  await assertMigrated(env, before, again, profile.id);
});

test('되돌리지 못한 항목을 게임이 옛 폴더에 다시 만들었으면 어느 쪽도 건드리지 않는다', async (t) => {
  const env = setup(t);
  makeLegacy(env.gameRoot);
  let calls = 0;
  await env.migrate({
    rename: async (from, to) => {
      calls += 1;

      if (calls === 3 || calls === 4) {
        throw failing('EPERM');
      }

      return fsp.rename(from, to);
    },
  });
  const { staging } = readJson(path.join(env.root, '.migration.json'));
  write(path.join(env.gameRoot, 'config', 'cafeteria.json'), '{"새로":true}');
  let renames = 0;

  const outcome = await env.migrate({ rename: async (from, to) => { renames += 1; return fsp.rename(from, to); } });

  assert.equal(outcome.result, 'rolled-back');
  assert.equal(renames, 0);
  assert.equal(fs.readFileSync(path.join(staging, 'config', 'cafeteria.json'), 'utf8'), '{"zoom":true}');
  assert.equal(fs.readFileSync(path.join(env.gameRoot, 'config', 'cafeteria.json'), 'utf8'), '{"새로":true}');
  assert.ok(fs.existsSync(path.join(env.gameRoot, 'saves', 'w', 'level.dat')));
  assert.ok(env.logs.some((line) => line.includes('config')), env.logs.join('\n'));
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
  const outcome = await env.migrate({
    store: second,
    rename: async (from, to) => {
      if (path.basename(to) === '1.21.4-fabric') {
        throw failing('EPERM');
      }

      return fsp.rename(from, to);
    },
  });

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
