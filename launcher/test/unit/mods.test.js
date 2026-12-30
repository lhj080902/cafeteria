'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const fsp = require('node:fs/promises');
const path = require('node:path');
const { test } = require('node:test');
const { ModMetadataCache } = require('../../src/main/mod-metadata');
const { ModManager } = require('../../src/main/mods');
const { makeJar, tempDir } = require('./helpers');

/** 게임 폴더 하나. 휴지통으로 보낸 파일은 bin 폴더로 옮긴다. */
function setup(t) {
  const gameDir = tempDir(t);
  const bin = tempDir(t);
  const trash = async (file) => fs.renameSync(file, path.join(bin, path.basename(file)));
  const manager = new ModManager(gameDir, { trash });
  return { gameDir, manager, modsDir: manager.modsDir, bin };
}

/** 휴지통으로 보내지 못하는 PC (휴지통이 없는 드라이브, 다른 프로그램이 잡고 있는 파일). 오류에는 PC 의 경로가 들어 있다. */
function setupWithoutBin(t) {
  const gameDir = tempDir(t);
  const trash = async (file) => {
    throw Object.assign(new Error(`EBUSY: resource busy or locked, unlink '${file}'`), { code: 'EBUSY' });
  };
  const manager = new ModManager(gameDir, { trash });
  return { gameDir, manager, modsDir: manager.modsDir };
}

/** 휴지통으로 보내지 못했다는 오류인지. 안내문과 details 에 PC 의 경로가 없어야 한다. */
function trashFailed(gameDir) {
  return (error) => {
    assert.equal(error.code, 'MOD_TRASH_FAILED');
    assert.match(error.message, /휴지통으로 보내지 못했습니다/);
    assert.ok(!`${error.message}${JSON.stringify(error.details)}`.includes(gameDir), 'PC 경로가 없어야 한다');
    assert.deepEqual(error.details, { cause: 'EBUSY' });
    return true;
  };
}

/** 파일 함수 하나가 다른 프로그램이 잡고 있는 파일을 만난 것처럼 실패하게 한다. 오류에는 PC 의 경로가 들어 있다. */
function failFs(t, name, code) {
  return t.mock.method(fsp, name, async (file) => {
    throw Object.assign(new Error(`${code}: resource busy or locked, ${name} '${file}'`), { code, path: file });
  });
}

/** 그 코드의 LauncherError 이고, 안내문과 details 에 PC 의 경로가 없는지. */
function failsWithoutPath(code, message, cause) {
  return (error) => {
    assert.equal(error.code, code);
    assert.match(error.message, message);
    assert.deepEqual(error.details, { cause });
    assert.doesNotMatch(error.message, /[\\/]/, 'PC 경로가 없어야 한다');
    return true;
  };
}

test('mods 폴더가 없으면 빈 목록', async (t) => {
  const { manager } = setup(t);
  assert.deepEqual(await manager.list(), []);
});

test('jar 안의 fabric.mod.json 에서 이름과 버전을 읽고, 기본 모드를 맨 위에 둔다', async (t) => {
  const { manager, modsDir } = setup(t);
  makeJar(path.join(modsDir, 'sodium.jar'), { id: 'sodium', name: 'Sodium', version: '0.6.13', description: '렌더링 최적화' });
  makeJar(path.join(modsDir, 'cafeteria-client-1.0.0.jar'), { id: 'cafeteria', name: 'Cafeteria Client', version: '1.0.0' });
  makeJar(path.join(modsDir, 'off.jar.disabled'), { id: 'off', name: 'Alpha Off', version: '1' });
  makeJar(path.join(modsDir, 'not-fabric.jar'), null);
  fs.writeFileSync(path.join(modsDir, 'broken.jar'), 'zip 이 아님');
  fs.writeFileSync(path.join(modsDir, 'readme.txt'), '모드가 아닌 파일');

  const mods = await manager.list();
  assert.deepEqual(
    mods.map((mod) => [mod.name, mod.enabled, mod.builtin]),
    [
      ['Cafeteria Client', true, true],
      ['Alpha Off', false, false],
      ['broken.jar', true, false],
      ['not-fabric.jar', true, false],
      ['Sodium', true, false],
    ],
  );
  const sodium = mods.find((mod) => mod.modId === 'sodium');
  assert.equal(sodium.version, '0.6.13');
  assert.equal(sodium.description, '렌더링 최적화');
  assert.equal(sodium.source, 'local');
});

test('모드를 끄면 .jar.disabled 로, 켜면 .jar 로 이름이 바뀐다', async (t) => {
  const { manager, modsDir } = setup(t);
  makeJar(path.join(modsDir, 'sodium.jar'), { id: 'sodium', name: 'Sodium' });

  assert.equal(await manager.setEnabled('sodium.jar', false), 'sodium.jar.disabled');
  assert.deepEqual(fs.readdirSync(modsDir), ['sodium.jar.disabled']);
  assert.equal(await manager.setEnabled('sodium.jar.disabled', true), 'sodium.jar');
  assert.deepEqual(fs.readdirSync(modsDir), ['sodium.jar']);
  // 이미 같은 상태면 그대로 둔다
  assert.equal(await manager.setEnabled('sodium.jar', true), 'sodium.jar');
});

test('켜거나 끌 이름을 다른 파일이 쓰고 있으면 그 파일은 지우지 않고 휴지통으로 보낸다', async (t) => {
  for (const [from, twin, enabled] of [['a.jar', 'a.jar.disabled', false], ['a.jar.disabled', 'a.jar', true], ['a.jar', 'A.jar.disabled', false]]) {
    const { manager, modsDir, bin } = setup(t);
    makeJar(path.join(modsDir, from), { id: 'a', version: '2' });
    makeJar(path.join(modsDir, twin), { id: 'a', version: '1' });
    await manager.record('a.jar', { source: 'modrinth', projectId: 'AAA' });
    await manager.setEnabled(from, enabled);
    assert.deepEqual([(await manager.list()).map((mod) => [mod.version, mod.enabled]), fs.readdirSync(bin)], [[['2', enabled]], [twin]]);
    assert.deepEqual([...(await manager.installedProjects('modrinth'))], ['AAA'], '출처 기록은 남은 것의 것이다');
  }

  // 보내지 못하면 둘 다 그대로 둔다.
  const { gameDir, manager, modsDir } = setupWithoutBin(t);
  makeJar(path.join(modsDir, 'a.jar'), { id: 'a' });
  makeJar(path.join(modsDir, 'a.jar.disabled'), { id: 'a' });
  await assert.rejects(manager.setEnabled('a.jar', false), trashFailed(gameDir));
  assert.deepEqual(fs.readdirSync(modsDir), ['a.jar', 'a.jar.disabled']);
});

test('모드를 삭제하면 파일은 휴지통으로 가고 출처 기록이 함께 지워진다', async (t) => {
  const { manager, modsDir, bin } = setup(t);
  makeJar(path.join(modsDir, 'sodium.jar'), { id: 'sodium', name: 'Sodium' });
  await manager.record('sodium.jar', { source: 'modrinth', projectId: 'AANobbMI' });
  assert.deepEqual([...(await manager.installedProjects('modrinth'))], ['AANobbMI']);

  await manager.remove('sodium.jar');
  assert.deepEqual(fs.readdirSync(modsDir), []);
  assert.deepEqual(fs.readdirSync(bin), ['sodium.jar']);
  assert.deepEqual([...(await manager.installedProjects('modrinth'))], []);
});

test('휴지통으로 보내지 못하면 모드 파일과 출처 기록이 그대로 있다', async (t) => {
  const { gameDir, manager, modsDir } = setupWithoutBin(t);
  makeJar(path.join(modsDir, 'sodium.jar'), { id: 'sodium', name: 'Sodium' });
  await manager.record('sodium.jar', { source: 'modrinth', projectId: 'AANobbMI' });

  await assert.rejects(manager.remove('sodium.jar'), trashFailed(gameDir));
  assert.deepEqual(fs.readdirSync(modsDir), ['sodium.jar']);
  assert.deepEqual([...(await manager.installedProjects('modrinth'))], ['AANobbMI']);
});

test('목록을 읽는 사이에 없어진 파일은 건너뛴다', async (t) => {
  const gameDir = tempDir(t);
  const modsDir = path.join(gameDir, 'mods');
  makeJar(path.join(modsDir, 'a.jar'), { id: 'a' });
  makeJar(path.join(modsDir, 'b.jar'), { id: 'b' });
  makeJar(path.join(modsDir, 'c.jar'), { id: 'c' });
  // a 를 읽는 동안 다른 요청이 b 를 끈다.
  const metadata = new ModMetadataCache();
  const read = metadata.read.bind(metadata);
  metadata.read = async (file, stat) => {
    fs.rmSync(path.join(modsDir, 'b.jar'), { force: true });
    return read(file, stat);
  };

  assert.deepEqual((await new ModManager(gameDir, { metadata }).list()).map((mod) => mod.fileName), ['a.jar', 'c.jar']);
});

test('꺼 둔 모드도 설치된 프로젝트로 센다. 파일이 없어진 기록은 세지 않는다', async (t) => {
  const { manager, modsDir } = setup(t);
  makeJar(path.join(modsDir, 'a.jar.disabled'), { id: 'a' });
  await manager.record('a.jar', { source: 'modrinth', projectId: 'AAA' });
  await manager.record('gone.jar', { source: 'modrinth', projectId: 'GONE' });
  await manager.record('cf.jar', { source: 'curseforge', projectId: '123' });
  assert.deepEqual([...(await manager.installedProjects('modrinth'))], ['AAA']);
});

test('Fabric API 는 끄거나 지울 수 없다', async (t) => {
  const { manager, modsDir } = setup(t);
  makeJar(path.join(modsDir, 'fabric-api.jar'), { id: 'fabric-api' });

  await assert.rejects(manager.setEnabled('fabric-api.jar', false), { code: 'BUILTIN_MOD' });
  await assert.rejects(manager.remove('fabric-api.jar'), { code: 'BUILTIN_MOD' });
  assert.deepEqual(fs.readdirSync(modsDir), ['fabric-api.jar']);
});

test('Cafeteria 모드는 끄고 켤 수 있지만 지울 수 없다', async (t) => {
  const { manager, modsDir } = setup(t);
  const name = 'cafeteria-client-2.4.0+1.21.4.jar';
  makeJar(path.join(modsDir, name), { id: 'cafeteria', name: 'Cafeteria Client' });

  assert.equal(await manager.setEnabled(name, false), `${name}.disabled`);
  assert.deepEqual(fs.readdirSync(modsDir), [`${name}.disabled`]);
  assert.equal(await manager.cafeteriaState(), 'off');
  await assert.rejects(manager.remove(`${name}.disabled`), { code: 'BUILTIN_MOD' });

  assert.equal(await manager.setEnabled(`${name}.disabled`, true), name);
  assert.equal(await manager.cafeteriaState(), 'on');
  await assert.rejects(manager.remove(name), { code: 'BUILTIN_MOD' });
  assert.deepEqual(fs.readdirSync(modsDir), [name]);
});

test('Cafeteria 가 켜져 있는지는 파일 이름으로 정한다. 켜진 것이 하나라도 있으면 켜진 것이다', async (t) => {
  const { manager, gameDir, modsDir } = setup(t);
  const state = async () => [await manager.cafeteriaState(), await manager.cafeteriaActive()];

  // 아직 설치하지 않았으면 플레이할 때 켠 채로 들어간다.
  assert.deepEqual(await state(), ['missing', true]);

  makeJar(path.join(modsDir, 'cafeteria-client-2.3.0+1.21.4.jar.disabled'), { id: 'cafeteria' });
  assert.deepEqual(await state(), ['off', false]);

  makeJar(path.join(modsDir, 'cafeteria-client-2.3.1+1.21.4.jar'), { id: 'cafeteria' });
  assert.deepEqual(await state(), ['on', true]);

  // Cafeteria 모드가 들어가지 않는 프로필은 남은 파일이 있어도 없는 것이다.
  const other = new ModManager(gameDir, { cafeteria: false });
  assert.deepEqual([await other.cafeteriaState(), await other.cafeteriaActive()], ['missing', false]);
});

test('Cafeteria 를 꺼 두면 FastPack 을 켜고 넣을 수 있고, 켜면 다시 겹치는 모드가 된다', async (t) => {
  const { manager, modsDir } = setup(t);
  const name = 'cafeteria-client-2.4.0+1.21.4.jar';
  makeJar(path.join(modsDir, `${name}.disabled`), { id: 'cafeteria' });
  const superseded = async () => (await manager.list()).find((mod) => mod.modId === 'fastpack').superseded;

  const added = await manager.addLocalFiles([makeJar(path.join(tempDir(t), 'fastpack.jar'), { id: 'fastpack', name: 'FastPack' })]);
  assert.deepEqual(added.added, ['fastpack.jar']);
  assert.equal(await superseded(), false);
  assert.equal(await manager.setEnabled('fastpack.jar', false), 'fastpack.jar.disabled');
  assert.equal(await manager.setEnabled('fastpack.jar.disabled', true), 'fastpack.jar');
  assert.deepEqual(await manager.disableSuperseded(), []);

  await manager.setEnabled(`${name}.disabled`, true);
  assert.equal(await superseded(), true);
  assert.deepEqual(await manager.disableSuperseded(), ['fastpack.jar']);
  await assert.rejects(manager.setEnabled('fastpack.jar.disabled', true), { code: 'SUPERSEDED_MOD' });
});

test('게임이 켜져 있으면 Cafeteria 모드만 바꾸지 못한다', async (t) => {
  const { manager, modsDir } = setup(t);
  const name = 'cafeteria-client-2.4.0+1.21.4.jar';
  makeJar(path.join(modsDir, name), { id: 'cafeteria' });
  makeJar(path.join(modsDir, 'sodium.jar'), { id: 'sodium' });
  const isGameRunning = async () => true;

  await assert.rejects(manager.setEnabled(name, false, { isGameRunning }), {
    code: 'GAME_RUNNING',
    message: '게임이 켜져 있어서 Cafeteria 모드를 바꿀 수 없습니다. 게임을 끈 뒤에 다시 시도해 주세요.',
  });
  assert.equal(await manager.setEnabled('sodium.jar', false, { isGameRunning }), 'sodium.jar.disabled');
  assert.deepEqual(fs.readdirSync(modsDir).sort(), [name, 'sodium.jar.disabled']);

  assert.equal(await manager.setEnabled(name, false, { isGameRunning: async () => false }), `${name}.disabled`);
});

test('mods 폴더 밖을 가리키는 이름은 거부한다', async (t) => {
  const { manager, gameDir } = setup(t);
  fs.writeFileSync(path.join(gameDir, 'outside.jar'), 'x');

  for (const name of ['../outside.jar', '..\\outside.jar', 'sub/mod.jar', '/etc/passwd', 'mod.txt', '', null, 'a.jar/../../outside.jar']) {
    await assert.rejects(manager.remove(name), { code: 'BAD_FILE_NAME' }, `거부해야 하는 이름: ${name}`);
    await assert.rejects(manager.setEnabled(name, false), { code: 'BAD_FILE_NAME' });
  }

  assert.equal(fs.existsSync(path.join(gameDir, 'outside.jar')), true);
});

test('없는 모드를 지우려 하면 안내 오류', async (t) => {
  const { manager } = setup(t);
  await assert.rejects(manager.remove('nothing.jar'), { code: 'MOD_NOT_FOUND' });
});

test('PC의 jar 파일을 mods 폴더로 복사하고, jar 가 아닌 것은 거부한다', async (t) => {
  const { manager, modsDir, bin } = setup(t);
  const downloads = tempDir(t);
  const jar = makeJar(path.join(downloads, 'my-mod.jar'), { id: 'my-mod', name: 'My Mod' });
  const text = path.join(downloads, 'notes.txt');
  fs.writeFileSync(text, 'x');
  // 같은 모드가 꺼진 상태로 이미 있었던 경우
  makeJar(path.join(modsDir, 'my-mod.jar.disabled'), { id: 'my-mod' });

  const result = await manager.addLocalFiles([jar, text, path.join(downloads, 'missing.jar'), downloads]);
  assert.deepEqual(result.added, ['my-mod.jar']);
  assert.deepEqual(result.rejected, [
    { name: 'notes.txt', reason: 'not-jar' },
    { name: 'missing.jar', reason: 'not-jar' },
    { name: path.basename(downloads), reason: 'not-jar' },
  ]);
  assert.deepEqual(fs.readdirSync(modsDir), ['my-mod.jar']);
  assert.deepEqual(fs.readdirSync(bin), ['my-mod.jar.disabled']);
  assert.equal(fs.existsSync(jar), true, '원본은 그대로 둔다');
});

test('jar 안의 아이콘을 목록용 이미지로 읽는다. 너무 크거나 PNG 가 아니면 쓰지 않는다', async (t) => {
  const AdmZip = require('adm-zip');
  const { manager, modsDir } = setup(t);
  fs.mkdirSync(modsDir, { recursive: true });
  const write = (name, iconPath, iconData) => {
    const zip = new AdmZip();
    zip.addFile('fabric.mod.json', Buffer.from(JSON.stringify({ id: name, name, icon: iconPath })));

    if (iconData) {
      zip.addFile(iconPath.replace(/^\.\//, ''), iconData);
    }

    zip.writeZip(path.join(modsDir, `${name}.jar`));
  };
  write('a-small', 'assets/a/icon.png', Buffer.from('png-bytes'));
  write('b-dot-slash', './icon.png', Buffer.from('png-bytes'));
  write('c-huge', 'icon.png', Buffer.alloc(300 * 1024));
  write('d-missing', 'assets/nope.png', null);
  write('e-not-png', 'icon.svg', Buffer.from('<svg/>'));

  const icons = Object.fromEntries((await manager.list()).map((mod) => [mod.name, mod.icon]));
  const expected = `data:image/png;base64,${Buffer.from('png-bytes').toString('base64')}`;
  assert.deepEqual(icons, { 'a-small': expected, 'b-dot-slash': expected, 'c-huge': null, 'd-missing': null, 'e-not-png': null });
});

test('직접 넣은 모드를 Modrinth 에서 찾아 이름과 아이콘을 채운다', async (t) => {
  const crypto = require('node:crypto');
  const http = require('../../src/main/http');
  const { fakeFetch } = require('./helpers');
  t.after(() => http.setFetch((...args) => globalThis.fetch(...args)));
  const { manager, modsDir } = setup(t);
  const sha1 = (name) => crypto.createHash('sha1').update(fs.readFileSync(path.join(modsDir, name))).digest('hex');

  // 이름이 적혀 있지 않은 모드 파일 두 개 (내용이 달라야 해시가 다르다)
  makeJar(path.join(modsDir, 'known.jar'), { id: 'known' });
  makeJar(path.join(modsDir, 'unknown.jar.disabled'), { id: 'homemade', name: '직접 만든 모드' });
  makeJar(path.join(modsDir, 'weird-icon.jar'), { id: 'weird' });
  makeJar(path.join(modsDir, 'from-launcher.jar'), { id: 'sodium' });
  await manager.record('from-launcher.jar', { source: 'modrinth', projectId: 'AANobbMI' });

  const fetch = fakeFetch({
    'https://api.modrinth.com/v2/version_files': (url, options) => {
      const { hashes, algorithm } = JSON.parse(options.body);
      assert.equal(algorithm, 'sha1');
      assert.deepEqual([...hashes].sort(), [sha1('known.jar'), sha1('unknown.jar.disabled'), sha1('weird-icon.jar')].sort(), '출처를 아는 파일은 묻지 않는다');
      return {
        json: {
          [sha1('known.jar')]: { id: 'ver1', project_id: 'PROJ1' },
          [sha1('weird-icon.jar')]: { id: 'ver2', project_id: 'PROJ2' },
        },
      };
    },
    'https://api.modrinth.com/v2/projects*': {
      json: [
        { id: 'PROJ1', title: '알려진 모드', icon_url: 'https://cdn.modrinth.com/data/PROJ1/icon.webp' },
        { id: 'PROJ2', title: '이상한 아이콘', icon_url: 'https://evil.example.com/icon.png' },
      ],
    },
  });
  http.setFetch(fetch);

  assert.equal(await manager.identifyLocalMods(), true);
  const mods = Object.fromEntries((await manager.list()).map((mod) => [mod.fileName, mod]));
  assert.equal(mods['known.jar'].name, '알려진 모드');
  assert.equal(mods['known.jar'].icon, 'https://cdn.modrinth.com/data/PROJ1/icon.webp');
  assert.equal(mods['known.jar'].source, 'local', '직접 넣은 파일이라는 표시는 유지한다');
  assert.equal(mods['weird-icon.jar'].name, '이상한 아이콘');
  assert.equal(mods['weird-icon.jar'].icon, null, 'Modrinth 가 아닌 주소의 아이콘은 쓰지 않는다');
  assert.equal(mods['unknown.jar.disabled'].name, '직접 만든 모드');
  assert.deepEqual([...(await manager.installedProjects('modrinth'))].sort(), ['AANobbMI', 'PROJ1', 'PROJ2']);

  // 한 번 찾아본 파일은 다시 묻지 않는다
  const callsBefore = fetch.calls.length;
  assert.equal(await manager.identifyLocalMods(), false);
  assert.equal(fetch.calls.length, callsBefore);
});

test('Modrinth 의 답을 기다리는 사이에 적힌 출처를 지우지 않는다', async (t) => {
  const http = require('../../src/main/http');
  t.after(() => http.setFetch((...args) => globalThis.fetch(...args)));
  const { manager, modsDir } = setup(t);
  makeJar(path.join(modsDir, 'mine.jar'), null);
  makeJar(path.join(modsDir, 'later.jar'), null);

  // 답을 기다리는 동안 다른 요청(플레이)이 성능 모드를 넣고, 찾던 파일 하나를 사이트에서 받은 것으로 바꿨다.
  http.setFetch(async () => {
    const other = new ModManager(path.dirname(modsDir));
    await other.record('sodium.jar', { source: 'performance', modId: 'sodium' });
    await other.record('later.jar', { source: 'modrinth', projectId: 'P' });
    return Response.json({});
  });
  assert.equal(await manager.identifyLocalMods(), false);
  assert.deepEqual((await manager.readIndex()).files, {
    'mine.jar': { source: 'local', lookedUp: true },
    'sodium.jar': { source: 'performance', modId: 'sodium' },
    'later.jar': { source: 'modrinth', projectId: 'P' },
  });
});

test('출처를 한꺼번에 여러 개 적어도 하나도 잃지 않는다', async (t) => {
  const { manager, modsDir } = setup(t);
  const names = Array.from({ length: 20 }, (_, i) => `mod-${i}.jar`);
  await Promise.all(names.map((name) => new ModManager(path.dirname(modsDir)).record(name, { source: 'local' })));
  assert.deepEqual(Object.keys((await manager.readIndex()).files).sort(), [...names].sort());
});

test('출처 기록을 다른 프로그램이 잡고 있어서 읽지 못하면 비었다고 보고 덮어쓰지 않는다', async (t) => {
  const { manager } = setup(t);
  await manager.record('a.jar', { source: 'modrinth', projectId: 'AAA' });
  const { readFile } = fsp;
  let failures;
  t.mock.method(fsp, 'readFile', async (...args) => {
    if (failures > 0) {
      failures -= 1;
      throw Object.assign(new Error('EBUSY'), { code: 'EBUSY' });
    }

    return readFile(...args);
  });

  // 잠깐이면 기다렸다 읽는다.
  failures = 3;
  await manager.record('b.jar', { source: 'local' });
  assert.deepEqual(Object.keys((await manager.readIndex()).files), ['a.jar', 'b.jar']);
  failures = 3;
  assert.deepEqual(Object.keys((await manager.readIndex()).files), ['a.jar', 'b.jar']);

  failures = 1000;
  await assert.rejects(manager.record('c.jar', { source: 'local' }), { code: 'EBUSY' });
  assert.deepEqual((await manager.readIndex()).files, {}, '목록은 기록 없이라도 보여 준다');
  failures = 0;
  assert.deepEqual(Object.keys((await manager.readIndex()).files), ['a.jar', 'b.jar']);

  // 깨진 기록은 다시 읽어도 같으므로 새로 쓴다.
  fs.writeFileSync(manager.indexFile, '{ 깨진');
  await manager.record('c.jar', { source: 'local' });
  assert.deepEqual(Object.keys((await manager.readIndex()).files), ['c.jar']);
});

test('Modrinth 에 연결하지 못하면 기록하지 않고 다음에 다시 찾는다', async (t) => {
  const http = require('../../src/main/http');
  const { fakeFetch } = require('./helpers');
  t.after(() => http.setFetch((...args) => globalThis.fetch(...args)));
  const { manager, modsDir } = setup(t);
  makeJar(path.join(modsDir, 'mod.jar'), null);

  http.setFetch(async () => {
    throw new Error('offline');
  });
  assert.equal(await manager.identifyLocalMods(), false);
  assert.deepEqual((await manager.readIndex()).files, {});

  const fetch = fakeFetch({ 'https://api.modrinth.com/v2/version_files': { json: {} } });
  http.setFetch(fetch);
  assert.equal(await manager.identifyLocalMods(), false);
  assert.equal(fetch.calls.length, 1, '다시 연결되면 물어본다');
  assert.deepEqual((await manager.readIndex()).files, { 'mod.jar': { source: 'local', lookedUp: true } });
});

test('같은 모드의 새 파일을 넣으면 예전 파일(켜진 것, 꺼진 것)을 새 파일로 바꾼다', async (t) => {
  const { manager, bin } = setup(t);
  const inbox = tempDir(t);
  makeJar(path.join(manager.modsDir, 'homemade-0.3.0.jar'), { id: 'homemade', name: 'Homemade', version: '0.3.0' });
  makeJar(path.join(manager.modsDir, 'homemade-0.2.0.jar.disabled'), { id: 'homemade', name: 'Homemade', version: '0.2.0' });
  makeJar(path.join(manager.modsDir, 'other-1.0.jar'), { id: 'other', name: '다른 모드', version: '1.0' });
  await manager.record('homemade-0.3.0.jar', { source: 'local' });

  const result = await manager.addLocalFiles([makeJar(path.join(inbox, 'homemade-0.3.1.jar'), { id: 'homemade', name: 'Homemade', version: '0.3.1' })]);

  assert.deepEqual(result.added, ['homemade-0.3.1.jar']);
  assert.deepEqual(result.rejected, []);
  assert.deepEqual(
    result.replaced.sort((a, b) => a.old.localeCompare(b.old)),
    [
      { old: 'homemade-0.2.0.jar.disabled', new: 'homemade-0.3.1.jar' },
      { old: 'homemade-0.3.0.jar', new: 'homemade-0.3.1.jar' },
    ],
  );
  assert.deepEqual((await manager.fileNames()).sort(), ['homemade-0.3.1.jar', 'other-1.0.jar']);
  assert.deepEqual(fs.readdirSync(bin).sort(), ['homemade-0.2.0.jar.disabled', 'homemade-0.3.0.jar'], '예전 파일은 휴지통으로 간다');
  assert.equal((await manager.readIndex()).files['homemade-0.3.0.jar'], undefined);
  assert.deepEqual((await manager.list()).map((mod) => `${mod.name} ${mod.version}`).sort(), ['Homemade 0.3.1', '다른 모드 1.0']);
});

test('예전 파일을 휴지통으로 보내지 못하면 새 파일도 넣지 않는다 (같은 모드가 두 벌이 되지 않게)', async (t) => {
  const { gameDir, manager, modsDir } = setupWithoutBin(t);
  const inbox = tempDir(t);
  makeJar(path.join(modsDir, 'homemade-0.3.0.jar'), { id: 'homemade', version: '0.3.0' });
  await assert.rejects(manager.addLocalFiles([makeJar(path.join(inbox, 'homemade-0.3.1.jar'), { id: 'homemade', version: '0.3.1' })]), trashFailed(gameDir));
  assert.deepEqual(fs.readdirSync(modsDir), ['homemade-0.3.0.jar']);

  // 같은 이름의 파일이 꺼진 채 있을 때도 같다.
  makeJar(path.join(modsDir, 'same.jar.disabled'), { id: 'same' });
  await assert.rejects(manager.addLocalFiles([makeJar(path.join(inbox, 'same.jar'), { id: 'same' })]), trashFailed(gameDir));
  assert.deepEqual(fs.readdirSync(modsDir).sort(), ['homemade-0.3.0.jar', 'same.jar.disabled']);
});

test('같은 이름의 파일을 다시 넣으면 덮어쓰고, Cafeteria 모드는 따로 넣을 수 없다', async (t) => {
  const manager = new ModManager(tempDir(t));
  const inbox = tempDir(t);
  makeJar(path.join(manager.modsDir, 'mymod.jar'), { id: 'mymod', name: '내 모드', version: '1.0' });
  makeJar(path.join(manager.modsDir, 'cafeteria-client-1.2.0.jar'), { id: 'cafeteria', name: 'Cafeteria Client', version: '1.2.0' });

  const result = await manager.addLocalFiles([
    makeJar(path.join(inbox, 'mymod.jar'), { id: 'mymod', name: '내 모드', version: '2.0' }),
    makeJar(path.join(inbox, 'my-cafeteria-build.jar'), { id: 'cafeteria', name: 'Cafeteria Client', version: '9.9.9' }),
  ]);

  assert.deepEqual(result.added, ['mymod.jar']);
  assert.deepEqual(result.rejected, [{ name: 'my-cafeteria-build.jar', reason: 'cafeteria' }]);
  assert.deepEqual(result.replaced, []);
  assert.deepEqual((await manager.fileNames()).sort(), ['cafeteria-client-1.2.0.jar', 'mymod.jar']);
  assert.equal((await manager.list()).find((mod) => mod.modId === 'mymod').version, '2.0');
});

test('겹치는 모드를 목록에 표시한다', async (t) => {
  const { manager, modsDir } = setup(t);
  makeJar(path.join(modsDir, 'fastpack-1.0.0.jar'), { id: 'fastpack', name: 'FastPack' });
  makeJar(path.join(modsDir, 'sodium.jar'), { id: 'sodium', name: 'Sodium' });
  makeJar(path.join(modsDir, 'cafeteria-client-1.5.0.jar'), { id: 'cafeteria', name: 'Cafeteria Client' });
  makeJar(path.join(modsDir, 'not-fabric.jar'), null);

  const superseded = Object.fromEntries((await manager.list()).map((mod) => [mod.fileName, mod.superseded]));
  assert.deepEqual(superseded, {
    'fastpack-1.0.0.jar': true,
    'sodium.jar': false,
    'cafeteria-client-1.5.0.jar': false,
    'not-fabric.jar': false,
  });
});

test('겹치는 모드는 켤 수 없다', async (t) => {
  const { manager, modsDir } = setup(t);
  makeJar(path.join(modsDir, 'fastpack-off.jar.disabled'), { id: 'fastpack', name: 'FastPack' });
  makeJar(path.join(modsDir, 'fastpack-on.jar'), { id: 'fastpack', name: 'FastPack' });

  await assert.rejects(manager.setEnabled('fastpack-off.jar.disabled', true), { code: 'SUPERSEDED_MOD' });
  assert.deepEqual(fs.readdirSync(modsDir).sort(), ['fastpack-off.jar.disabled', 'fastpack-on.jar']);

  // 끄기와 지우기는 막지 않는다
  assert.equal(await manager.setEnabled('fastpack-on.jar', false), 'fastpack-on.jar.disabled');
  await manager.remove('fastpack-off.jar.disabled');
  assert.deepEqual(fs.readdirSync(modsDir), ['fastpack-on.jar.disabled']);
});

test('겹치는 모드는 추가하지 않는다', async (t) => {
  const { manager, modsDir } = setup(t);
  const inbox = tempDir(t);
  const jar = makeJar(path.join(inbox, 'fastpack-1.0.0.jar'), { id: 'fastpack', name: 'FastPack' });

  const result = await manager.addLocalFiles([jar]);
  assert.deepEqual(result.added, []);
  assert.deepEqual(result.rejected, [{ name: 'fastpack-1.0.0.jar', reason: 'builtin-feature' }]);
  assert.deepEqual(fs.readdirSync(modsDir), []);
});

test('disableSuperseded 는 켜진 것만 끈다', async (t) => {
  const { manager, modsDir } = setup(t);
  makeJar(path.join(modsDir, 'fastpack-on.jar'), { id: 'fastpack', name: 'FastPack' });
  makeJar(path.join(modsDir, 'fastpack-off.jar.disabled'), { id: 'fastpack', name: 'FastPack' });
  makeJar(path.join(modsDir, 'sodium.jar'), { id: 'sodium', name: 'Sodium' });

  assert.deepEqual(await manager.disableSuperseded(), ['fastpack-on.jar']);
  assert.deepEqual(fs.readdirSync(modsDir).sort(), ['fastpack-off.jar.disabled', 'fastpack-on.jar.disabled', 'sodium.jar']);
  assert.deepEqual(await manager.disableSuperseded(), []);
});

test('disableSuperseded 는 이름을 바꾸지 못한 파일만 건너뛴다', async (t) => {
  const fsp = require('node:fs/promises');
  const { manager, modsDir } = setup(t);
  makeJar(path.join(modsDir, 'fastpack-locked.jar'), { id: 'fastpack', name: 'FastPack' });
  makeJar(path.join(modsDir, 'fastpack-other.jar'), { id: 'fastpack', name: 'FastPack' });
  const rename = fsp.rename;
  // 다른 프로그램이 jar 를 잡고 있을 때 Windows 가 내는 오류를 흉내 낸다.
  t.mock.method(fsp, 'rename', async (from, to) => {
    if (path.basename(from) === 'fastpack-locked.jar') {
      throw Object.assign(new Error('EBUSY: resource busy or locked'), { code: 'EBUSY' });
    }

    return rename(from, to);
  });

  assert.deepEqual(await manager.disableSuperseded(), ['fastpack-other.jar']);
  assert.deepEqual(fs.readdirSync(modsDir).sort(), ['fastpack-locked.jar', 'fastpack-other.jar.disabled']);
});

test('cafeteria: false 면 fastpack 을 추가·켜기 할 수 있고 disableSuperseded 가 아무것도 끄지 않는다', async (t) => {
  const dir = tempDir(t);
  const manager = new ModManager(path.join(dir, 'g'), { cafeteria: false });
  const source = makeJar(path.join(dir, 'fastpack-a.jar'), { id: 'fastpack', name: 'FastPack' });
  const added = await manager.addLocalFiles([source]);
  assert.deepEqual(added.rejected || [], []);
  assert.equal((await manager.list()).find((mod) => mod.modId === 'fastpack').superseded, false);
  await manager.setEnabled('fastpack-a.jar', false);
  assert.equal(await manager.setEnabled('fastpack-a.jar.disabled', true), 'fastpack-a.jar');
  assert.deepEqual(await manager.disableSuperseded(), []);
  assert.ok(fs.existsSync(path.join(dir, 'g', 'mods', 'fastpack-a.jar')));
});

test('따로 설치한 잠수크래프트 연동 모드는 플레이 전에 꺼지고, 다시 켜거나 추가할 수 없다', async (t) => {
  const { manager, modsDir } = setup(t);
  makeJar(path.join(modsDir, 'cafeteria-client-2.7.0+1.21.4.jar'), { id: 'cafeteria' });
  makeJar(path.join(modsDir, 'jamsucraft-1.21.4.jar'), { id: 'jamsucraft', name: 'Jamsucraft' });
  assert.deepEqual(await manager.disableSuperseded(), ['jamsucraft-1.21.4.jar']);
  await assert.rejects(manager.setEnabled('jamsucraft-1.21.4.jar.disabled', true), { code: 'SUPERSEDED_MOD' });
  const added = await manager.addLocalFiles([makeJar(path.join(tempDir(t), 'jamsucraft-b.jar'), { id: 'jamsucraft' })]);
  assert.deepEqual(added.rejected, [{ name: 'jamsucraft-b.jar', reason: 'builtin-feature' }]);
});

test('따로 넣은 FPS 시험판은 같은 기능이 Cafeteria 에 들어간 뒤로 플레이 전에 꺼진다', async (t) => {
  const { manager, modsDir } = setup(t);
  makeJar(path.join(modsDir, 'cafeteria-client-2.8.0+26.4.1.jar'), { id: 'cafeteria' });
  makeJar(path.join(modsDir, 'cafeteria-fps-test-0.1.0+26.4.1.jar'), { id: 'cafeteria-fps-test', name: 'Cafeteria FPS' });
  assert.deepEqual(await manager.disableSuperseded(), ['cafeteria-fps-test-0.1.0+26.4.1.jar']);
  assert.ok(fs.existsSync(path.join(modsDir, 'cafeteria-client-2.8.0+26.4.1.jar')), 'Cafeteria 모드 자체는 그대로 켜져 있다');
});

test('cafeteria: true 면 지금처럼 거절한다', async (t) => {
  const dir = tempDir(t);
  for (const manager of [new ModManager(path.join(dir, 'g')), new ModManager(path.join(dir, 'g'), { cafeteria: true })]) {
    const source = makeJar(path.join(dir, 'fastpack-b.jar'), { id: 'fastpack', name: 'FastPack' });
    const added = await manager.addLocalFiles([source]);
    assert.deepEqual(added.rejected, [{ name: 'fastpack-b.jar', reason: 'builtin-feature' }]);
  }
});

test('목록이 문제가 될 모드를 알려 준다: 확실히 다른 버전용, Fabric 모드가 아닌 파일', async (t) => {
  const gameDir = tempDir(t);
  const modsDir = path.join(gameDir, 'mods');
  makeJar(path.join(modsDir, 'old.jar'), { id: 'old', depends: { minecraft: '~1.20.1' } });
  makeJar(path.join(modsDir, 'old-range.jar.disabled'), { id: 'old-range', depends: { minecraft: '>=1.20 <1.21' } });
  makeJar(path.join(modsDir, 'fine.jar'), { id: 'fine', depends: { minecraft: ['1.20.1', '1.21.4'] } });
  makeJar(path.join(modsDir, 'silent.jar'), { id: 'silent' });
  makeJar(path.join(modsDir, 'odd-depends.jar'), { id: 'odd', depends: '아무 글' });
  makeJar(path.join(modsDir, 'forge.jar'), null);
  fs.writeFileSync(path.join(modsDir, 'broken.jar'), 'zip 이 아님');
  // fabric.mod.json 은 있지만 읽을 수 없는 꼴이면 Fabric 모드가 아니라고 하지 않는다.
  const AdmZip = require('adm-zip');
  const unreadable = new AdmZip();
  unreadable.addFile('fabric.mod.json', Buffer.from('{ 주석이 든 JSON'));
  unreadable.writeZip(path.join(modsDir, 'unreadable.jar'));

  const problems = async (options) => Object.fromEntries((await new ModManager(gameDir, options).list()).map((mod) => [mod.fileName, [mod.problem, mod.gameLabel]]));
  assert.deepEqual(await problems({ minecraft: '1.21.4' }), {
    'old.jar': ['other-game', '1.20.1 용'],
    'old-range.jar.disabled': ['other-game', null],
    'fine.jar': [null, null],
    'silent.jar': [null, null],
    'odd-depends.jar': [null, null],
    'forge.jar': ['not-fabric', null],
    'broken.jar': ['not-fabric', null],
    'unreadable.jar': [null, null],
  });
  // 같은 파일도 그 버전의 프로필에서는 문제가 아니다.
  assert.deepEqual((await problems({ minecraft: '1.20.1' }))['old.jar'], [null, null]);
});

test('목록이 Cafeteria 모드를 따로 표시한다 (스위치는 있고 삭제는 없다)', async (t) => {
  const gameDir = tempDir(t);
  const modsDir = path.join(gameDir, 'mods');
  makeJar(path.join(modsDir, 'cafeteria-client-2.4.0+1.21.4.jar'), { id: 'cafeteria', name: 'Cafeteria Client' });
  makeJar(path.join(modsDir, 'fabric-api.jar'), { id: 'fabric-api', name: 'Fabric API' });
  makeJar(path.join(modsDir, 'sodium.jar'), { id: 'sodium', name: 'Sodium' });

  const shown = async (options) => (await new ModManager(gameDir, options).list()).map((mod) => [mod.modId, mod.builtin, mod.cafeteria]);
  assert.deepEqual(await shown(), [['cafeteria', true, true], ['fabric-api', true, false], ['sodium', false, false]]);
});

test('여러 모드를 한꺼번에 끄고 켠다: 기본 모드와 겹치는 모드는 건너뛰고, 잠긴 하나는 실패로 알리고 나머지를 바꾼다', async (t) => {
  const { manager, modsDir } = setup(t);
  makeJar(path.join(modsDir, 'cafeteria-client-2.4.0+1.21.4.jar'), { id: 'cafeteria' });
  makeJar(path.join(modsDir, 'fabric-api.jar'), { id: 'fabric-api' });
  makeJar(path.join(modsDir, 'fastpack.jar'), { id: 'fastpack' });
  makeJar(path.join(modsDir, 'a.jar'), { id: 'a' });
  makeJar(path.join(modsDir, 'locked.jar'), { id: 'locked' });
  makeJar(path.join(modsDir, 'z.jar'), { id: 'z' });
  makeJar(path.join(modsDir, 'other.jar'), { id: 'other' });
  const rename = fsp.rename;
  const locked = t.mock.method(fsp, 'rename', async (from, to) => {
    if (path.basename(from) === 'locked.jar') {
      throw Object.assign(new Error(`EBUSY: resource busy or locked, rename '${from}'`), { code: 'EBUSY' });
    }

    return rename(from, to);
  });

  const off = await manager.setEnabledMany(['cafeteria-client-2.4.0+1.21.4.jar', 'fabric-api.jar', 'fastpack.jar', 'a.jar', 'locked.jar', 'gone.jar', 'z.jar'], false);
  assert.deepEqual(off, {
    changed: [
      { from: 'a.jar', to: 'a.jar.disabled' },
      { from: 'z.jar', to: 'z.jar.disabled' },
    ],
    failed: ['locked.jar', 'gone.jar'],
  });
  assert.deepEqual(fs.readdirSync(modsDir).sort(), [
    'a.jar.disabled',
    'cafeteria-client-2.4.0+1.21.4.jar',
    'fabric-api.jar',
    'fastpack.jar',
    'locked.jar',
    'other.jar',
    'z.jar.disabled',
  ]);

  // 되돌리기는 바뀐 것만 다시 켠다.
  locked.mock.restore();
  assert.deepEqual(await manager.setEnabledMany(off.changed.map((change) => change.to), true), {
    changed: [
      { from: 'a.jar.disabled', to: 'a.jar' },
      { from: 'z.jar.disabled', to: 'z.jar' },
    ],
    failed: [],
  });
});

test('여러 모드를 한꺼번에 바꿀 때: 이미 그 상태인 것은 바뀐 것으로 치지 않고, 올바르지 않은 이름이 섞이면 아무것도 바꾸지 않는다', async (t) => {
  const { manager, modsDir } = setup(t);
  makeJar(path.join(modsDir, 'a.jar'), { id: 'a' });
  makeJar(path.join(modsDir, 'off.jar.disabled'), { id: 'off' });
  // Cafeteria 를 꺼 두었으면 FastPack 은 겹치지 않는 보통 모드다.
  makeJar(path.join(modsDir, 'cafeteria-client-2.4.0+1.21.4.jar.disabled'), { id: 'cafeteria' });
  makeJar(path.join(modsDir, 'fastpack.jar'), { id: 'fastpack' });

  for (const bad of ['../evil.jar', 'C:\\evil.jar', 'settings.json', null]) {
    await assert.rejects(manager.setEnabledMany(['a.jar', bad], false), (error) => error.code === 'BAD_FILE_NAME');
  }

  assert.ok(fs.existsSync(path.join(modsDir, 'a.jar')));
  assert.deepEqual(await manager.setEnabledMany(['a.jar', 'off.jar.disabled', 'fastpack.jar'], false), {
    changed: [
      { from: 'a.jar', to: 'a.jar.disabled' },
      { from: 'fastpack.jar', to: 'fastpack.jar.disabled' },
    ],
    failed: [],
  });
});

test('다른 프로그램이 쓰고 있는 모드 파일은 그렇게 알리고 PC 의 경로를 말하지 않는다', async (t) => {
  const { manager, modsDir } = setup(t);
  const outside = path.join(tempDir(t), 'a.jar');
  const inUse = failsWithoutPath('FILE_IN_USE', /^다른 프로그램이 이 모드 파일을 쓰고 있습니다\. 게임을 끈 뒤에 다시 시도해 주세요\.$/, 'EBUSY');
  makeJar(path.join(modsDir, 'a.jar'), { id: 'a' });
  makeJar(outside, { id: 'a' });

  // 끄기 (이름 바꾸기)
  let locked = failFs(t, 'rename', 'EBUSY');
  await assert.rejects(manager.setEnabled('a.jar', false), inUse);
  locked.mock.restore();
  // 같은 이름의 파일 넣기 (덮어쓰기)
  locked = failFs(t, 'copyFile', 'EBUSY');
  await assert.rejects(manager.addLocalFiles([outside]), inUse);
  locked.mock.restore();
  // 새 버전으로 바꾸기 (예전 파일 치우기)
  makeJar(path.join(modsDir, 'a-2.jar'), { id: 'a' });
  locked = failFs(t, 'rm', 'EBUSY');
  await assert.rejects(manager.replaceFile('a.jar', 'a-2.jar', { source: 'local', enabled: true }), inUse);
  locked.mock.restore();
  assert.ok(fs.existsSync(path.join(modsDir, 'a.jar')), '실패하면 파일은 그대로다');
});

test('그 밖의 까닭으로 모드 파일을 바꾸지 못해도 PC 의 경로를 말하지 않는다', async (t) => {
  const { manager, modsDir } = setup(t);
  const outside = path.join(tempDir(t), 'b.jar');
  makeJar(outside, { id: 'b' });
  fs.mkdirSync(modsDir);
  failFs(t, 'copyFile', 'ENOSPC');
  await assert.rejects(manager.addLocalFiles([outside]), failsWithoutPath('MOD_CHANGE_FAILED', /^모드 파일을 바꾸지 못했습니다/, 'ENOSPC'));
});
