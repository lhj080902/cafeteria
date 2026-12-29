'use strict';

const assert = require('node:assert/strict');
const crypto = require('node:crypto');
const fs = require('node:fs');
const fsp = require('node:fs/promises');
const path = require('node:path');
const { test } = require('node:test');
const { ModManager } = require('../../src/main/mods');
const { applyModsImport, discardModsImport, hasMovableMods, listMovableMods, prepareModsImport, recordModsImport } = require('../../src/main/profile-mods-import');
const { TEMPORARY_PREFIX, createJournal } = require('../../src/main/profile');
const { makeJar, tempDir } = require('./helpers');

function profile(t, minecraft) {
  const gameDir = tempDir(t);
  fs.mkdirSync(path.join(gameDir, 'mods'));
  return { minecraft, gameDir, manager: new ModManager(gameDir) };
}

/** 모드 jar 를 놓는다. 이름 끝이 .disabled 면 꺼진 것. id 와 extra 가 내용을 정하므로 sha1 이 다르다. */
function put(side, fileName, id, extra = {}) {
  const file = path.join(side.manager.modsDir, fileName);
  makeJar(file, id === null ? null : { schemaVersion: 1, id, version: '1.0', ...extra });
  return file;
}

const sha1 = (file) => crypto.createHash('sha1').update(fs.readFileSync(file)).digest('hex');
const names = (side) => fs.readdirSync(side.manager.modsDir).filter((name) => !name.startsWith(TEMPORARY_PREFIX)).sort();
const baseOptions = (source, target, extra = {}) => ({
  source,
  target,
  sourceManager: source.manager,
  targetManager: target.manager,
  targetHasCafeteria: true,
  modrinth: null,
  download: null,
  report: () => {},
  ...extra,
});

async function place(plan, target, journal = createJournal(fsp.rename)) {
  const result = await applyModsImport(plan, { targetManager: target.manager, journal });
  await recordModsImport(result.placed, { targetManager: target.manager });
  const { placed, ...counts } = result;
  return counts;
}

test('같은 버전: 켜진 모드·꺼진 모드를 그대로 복사하고 출처 기록을 옮긴다', async (t) => {
  const source = profile(t, '1.21.4');
  const target = profile(t, '1.21.4');
  put(source, 'a.jar', 'a');
  put(source, 'b.jar.disabled', 'b');
  await source.manager.record('a.jar', { source: 'modrinth', projectId: 'A', versionId: 'v1', title: '에이' });
  const before = names(source);
  const indexBefore = await source.manager.readIndex();

  const plan = await prepareModsImport(baseOptions(source, target));
  assert.deepEqual(plan.files.map((file) => [file.fileName, file.enabled, file.dependency, file.updated]), [
    ['a.jar', true, false, false],
    ['b.jar', false, false, false],
  ]);
  assert.equal(plan.present, 0);
  assert.equal(path.dirname(plan.temporary), target.manager.modsDir);
  assert.match(path.basename(plan.temporary), new RegExp(`^${TEMPORARY_PREFIX}[0-9a-f]{16}$`));

  const result = await place(plan, target);
  await discardModsImport(plan);

  assert.deepEqual(result, { moved: ['a.jar', 'b.jar.disabled'], updated: 0, dependencies: 0 });
  assert.deepEqual(names(target), ['a.jar', 'b.jar.disabled']);
  assert.equal(sha1(path.join(target.manager.modsDir, 'a.jar')), sha1(path.join(source.manager.modsDir, 'a.jar')));
  const index = await target.manager.readIndex();
  assert.deepEqual(index.files['a.jar'], { source: 'modrinth', projectId: 'A', versionId: 'v1', title: '에이' });
  assert.deepEqual(index.files['b.jar'], { source: 'local', title: 'b.jar' });
  assert.deepEqual(names(source), before);
  assert.deepEqual(await source.manager.readIndex(), indexBefore);
  assert.equal(fs.existsSync(plan.temporary), false);
});

test('기본 모드·대신하는 모드·로더 id 는 옮기지 않는다', async (t) => {
  const source = profile(t, '1.21.4');
  put(source, 'cafeteria.jar', 'cafeteria');
  put(source, 'api.jar', 'fabric-api');
  put(source, 'fp.jar', 'fastpack');
  put(source, 'loader.jar', 'fabricloader');
  put(source, 'ok.jar', 'ok');

  assert.deepEqual((await listMovableMods(source.manager, { targetHasCafeteria: true })).map((mod) => mod.fileName), ['ok.jar']);
  assert.deepEqual((await listMovableMods(source.manager, { targetHasCafeteria: false })).map((mod) => mod.fileName).sort(), ['fp.jar', 'ok.jar']);
  const [mod] = await listMovableMods(source.manager, { targetHasCafeteria: true });
  assert.deepEqual(mod, { fileName: 'ok.jar', enabled: true, modId: 'ok', name: 'ok.jar', sha1: sha1(path.join(source.manager.modsDir, 'ok.jar')) });
});

test('런처가 넣은 성능 모드는 옮기지 않고, 직접 넣은 같은 모드는 옮긴다', async (t) => {
  const source = profile(t, '1.21.4');
  put(source, 'sodium.jar', 'sodium');
  await source.manager.record('sodium.jar', { source: 'performance', modId: 'sodium' });
  assert.equal(await hasMovableMods(source.manager, { targetHasCafeteria: true }), false);
  put(source, 'lithium.jar', 'lithium');
  assert.deepEqual((await listMovableMods(source.manager, { targetHasCafeteria: true })).map((mod) => mod.fileName), ['lithium.jar']);
});

test('옮길 모드가 있는지는 jar 를 해시하지 않고 본다', async (t) => {
  const source = profile(t, '1.21.4');
  put(source, 'fabric-api.jar', 'fabric-api');
  put(source, 'fastpack.jar', 'fastpack');
  const read = t.mock.method(fs, 'createReadStream');

  assert.equal(await hasMovableMods(source.manager, { targetHasCafeteria: true }), false, '기본 모드와 대신하는 모드뿐이다');
  assert.equal(await hasMovableMods(source.manager, { targetHasCafeteria: false }), true, '받는 쪽에 Cafeteria 가 없으면 FastPack 도 옮긴다');
  put(source, 'mine.jar.disabled', 'mine');
  assert.equal(await hasMovableMods(source.manager, { targetHasCafeteria: true }), true, '꺼 둔 모드도 옮긴다');
  assert.equal(read.mock.callCount(), 0);
});

test('받는 쪽에 같은 모드(sha1·모드 id)가 있으면 건너뛰고 present 로 센다', async (t) => {
  const source = profile(t, '1.21.4');
  const target = profile(t, '1.21.4');
  put(source, 'same.jar', 'same');
  fs.copyFileSync(path.join(source.manager.modsDir, 'same.jar'), path.join(target.manager.modsDir, 'renamed.jar'));
  put(source, 'other-version.jar', 'idmod', { version: '2.0' });
  put(target, 'idmod.jar', 'idmod');
  put(source, 'new.jar', 'new');

  const plan = await prepareModsImport(baseOptions(source, target));
  assert.deepEqual(plan.files.map((file) => file.fileName), ['new.jar']);
  assert.equal(plan.present, 2);
  await discardModsImport(plan);
});

test('꺼져 있는 같은 모드는 건너뛴다', async (t) => {
  const source = profile(t, '1.21.4');
  const target = profile(t, '1.21.4');
  put(source, 'a.jar', 'a');
  fs.copyFileSync(path.join(source.manager.modsDir, 'a.jar'), path.join(target.manager.modsDir, 'a.jar.disabled'));

  const plan = await prepareModsImport(baseOptions(source, target));
  assert.deepEqual(plan.files, []);
  assert.equal(plan.present, 1);
  await place(plan, target);
  await discardModsImport(plan);
  assert.deepEqual(names(target), ['a.jar.disabled']);
});

test('모드 id 를 읽지 못하는 jar 도 옮긴다', async (t) => {
  const source = profile(t, '1.21.4');
  const target = profile(t, '1.21.4');
  put(source, 'plain.jar', null);

  const plan = await prepareModsImport(baseOptions(source, target));
  assert.deepEqual(plan.files.map((file) => file.fileName), ['plain.jar']);
  await place(plan, target);
  await discardModsImport(plan);
  assert.deepEqual(names(target), ['plain.jar']);
});

/** 가짜 Modrinth: 보내는 쪽 파일 sha1 → 프로젝트, 프로젝트 → 받는 버전 jar. */
function fakeSite(t, { known, projects }) {
  const scratch = tempDir(t);
  const versions = {};
  const calls = { identify: [], download: [] };
  const projectInfo = {};

  for (const [projectId, spec] of Object.entries(projects)) {
    const jar = fs.readFileSync(makeJar(path.join(scratch, `${projectId}.jar`), { schemaVersion: 1, id: spec.modId, version: 'new' }));
    const hash = crypto.createHash('sha1').update(jar).digest('hex');
    versions[projectId] = { id: `ver-${projectId}`, project_id: projectId };
    projectInfo[projectId] = { jar, hash, spec };
  }

  const info = (projectId, title) => {
    const { jar, hash, spec } = projectInfo[projectId];
    return {
      projectId,
      title,
      versionId: `ver-${projectId}`,
      version: 'new',
      fileName: spec.fileName,
      url: `https://cdn.modrinth.com/${projectId}`,
      size: jar.length,
      hashes: { sha1: hash, sha512: `sha512-${hash}` },
      dependencies: spec.deps || [],
    };
  };

  return {
    calls,
    modrinth: {
      identifyFiles: async (hashes) => {
        calls.identify.push(hashes);
        return Object.fromEntries(hashes.filter((hash) => known[hash]).map((hash) => [hash, { project_id: known[hash] }]));
      },
      latestVersionsForFiles: async (hashes) => Object.fromEntries(hashes.filter((hash) => known[hash] && versions[known[hash]]).map((hash) => [hash, versions[known[hash]]])),
      resolveFile: async (projectId) => info(projectId, projectId),
      describeVersion: async (version, title) => info(version.project_id, title),
    },
    download: async (url, destination) => {
      calls.download.push(url);
      fs.writeFileSync(destination, projectInfo[url.slice('https://cdn.modrinth.com/'.length)].jar);
    },
  };
}

test('다른 버전: stageForVersion 의 결과를 놓고 Modrinth 기록을 남긴다, 의존 모드 수를 센다', async (t) => {
  const source = profile(t, '1.20.1');
  const target = profile(t, '1.21.4');
  const a = put(source, 'a-old.jar', 'a');
  put(source, 'c.jar.disabled', 'c');
  const site = fakeSite(t, {
    known: { [sha1(a)]: 'A' },
    projects: { A: { modId: 'a', fileName: 'a-new.jar', deps: ['D'] }, D: { modId: 'd', fileName: 'd-new.jar' } },
  });

  const plan = await prepareModsImport(baseOptions(source, target, { modrinth: site.modrinth, download: site.download }));
  assert.deepEqual(plan.files.map((file) => [file.fileName, file.updated, file.dependency, file.enabled]), [
    ['a-new.jar', true, false, true],
    ['d-new.jar', false, true, true],
  ]);
  assert.equal(plan.failed.length, 1);
  assert.deepEqual(plan.failed, [{ title: 'c.jar', reason: 'not-on-site' }]);

  const result = await place(plan, target);
  await discardModsImport(plan);
  assert.deepEqual(result, { moved: ['a-new.jar', 'd-new.jar'], updated: 1, dependencies: 1 });
  const index = await target.manager.readIndex();
  assert.deepEqual(index.files['a-new.jar'], { source: 'modrinth', projectId: 'A', versionId: 'ver-A', title: 'a-old.jar' });
  assert.equal(index.files['d-new.jar'].projectId, 'D');
  assert.deepEqual(names(source), ['a-old.jar', 'c.jar.disabled']);
});

test('다른 버전: 받는 쪽 파일의 프로젝트가 같으면 받지 않는다', async (t) => {
  const source = profile(t, '1.20.1');
  const target = profile(t, '1.21.4');
  const a = put(source, 'a-old.jar', 'a');
  const mine = put(target, 'my-a.jar', 'a-renamed-id', { version: '9' });
  const site = fakeSite(t, {
    known: { [sha1(a)]: 'A', [sha1(mine)]: 'A' },
    projects: { A: { modId: 'a', fileName: 'a-new.jar' } },
  });

  const plan = await prepareModsImport(baseOptions(source, target, { modrinth: site.modrinth, download: site.download }));
  assert.deepEqual(plan.files, []);
  assert.equal(plan.present, 1);
  assert.deepEqual(site.calls.download, []);
  await discardModsImport(plan);
});

test('이름이 겹치면 새 이름으로 놓고 원래 파일은 그대로', async (t) => {
  const source = profile(t, '1.21.4');
  const target = profile(t, '1.21.4');
  put(source, 'x.jar', 'x-source');
  put(source, 'y.jar', 'y-source');
  const mine = put(target, 'x.jar', 'x-target');
  put(target, 'y.jar.disabled', 'y-target');
  put(target, 'y (2).jar', 'y2-target');
  const before = fs.readFileSync(mine);

  const plan = await prepareModsImport(baseOptions(source, target));
  const result = await place(plan, target);
  await discardModsImport(plan);

  assert.deepEqual(result.moved, ['x (2).jar', 'y (3).jar']);
  assert.deepEqual(names(target), ['x (2).jar', 'x.jar', 'y (2).jar', 'y (3).jar', 'y.jar.disabled']);
  assert.deepEqual(fs.readFileSync(mine), before);
  assert.deepEqual((await target.manager.readIndex()).files['x (2).jar'], { source: 'local', title: 'x.jar' });
});

// 설정 창의 가져오기는 런처 창을 막지 않는다. 옮길 파일을 모으는 동안 런처 창의 모드 찾기에서 같은 모드를 설치할 수 있다.
test('파일을 모으는 동안 같은 모드가 들어왔으면 두 벌로 만들지 않고 이미 있던 것으로 센다', async (t) => {
  const source = profile(t, '1.21.4');
  const target = profile(t, '1.21.4');
  put(source, 'sodium.jar', 'sodium');
  put(source, 'plain.jar', null);
  makeJar(path.join(target.manager.modsDir, 'my-plain.jar'), {}); // 모드 id 가 없는 파일끼리는 같은 모드로 보지 않는다

  const plan = await prepareModsImport(baseOptions(source, target));
  assert.equal(plan.present, 0);
  put(target, 'sodium-from-browse.jar', 'sodium', { version: '2.0' });
  const result = await place(plan, target);
  await discardModsImport(plan);

  assert.deepEqual(names(target), ['my-plain.jar', 'plain.jar', 'sodium-from-browse.jar']);
  assert.deepEqual(result, { moved: ['plain.jar'], updated: 0, dependencies: 0 });
  assert.equal(plan.present, 1);
});

test('다른 버전: 받는 동안 들어온 모드와 의존 모드도 놓지 않고, 놓은 것만 센다', async (t) => {
  const source = profile(t, '1.20.1');
  const target = profile(t, '1.21.4');
  const a = put(source, 'a-old.jar', 'a');
  const b = put(source, 'b-old.jar', 'b');
  const site = fakeSite(t, {
    known: { [sha1(a)]: 'A', [sha1(b)]: 'B' },
    projects: { A: { modId: 'a', fileName: 'a-new.jar', deps: ['D'] }, B: { modId: 'b', fileName: 'b-new.jar' }, D: { modId: 'd', fileName: 'd-new.jar' } },
  });

  const plan = await prepareModsImport(baseOptions(source, target, { modrinth: site.modrinth, download: site.download }));
  assert.equal(plan.files.length, 3);
  put(target, 'b-from-browse.jar', 'b');
  put(target, 'd-from-browse.jar', 'd');
  const result = await place(plan, target);
  await discardModsImport(plan);

  assert.deepEqual(names(target), ['a-new.jar', 'b-from-browse.jar', 'd-from-browse.jar']);
  assert.deepEqual(result, { moved: ['a-new.jar'], updated: 1, dependencies: 0 });
  assert.equal(plan.present, 1, '의존 모드는 고른 모드가 아니라서 세지 않는다');
});

test('두 번 가져오면 두 번째는 아무것도 더하지 않는다', async (t) => {
  const source = profile(t, '1.21.4');
  const target = profile(t, '1.21.4');
  put(source, 'a.jar', 'a');
  put(source, 'b.jar.disabled', 'b');

  const first = await prepareModsImport(baseOptions(source, target));
  await place(first, target);
  await discardModsImport(first);
  const afterFirst = names(target);

  put(source, 'c.jar', 'c');
  const second = await prepareModsImport(baseOptions(source, target));
  assert.deepEqual(second.files.map((file) => file.fileName), ['c.jar']);
  assert.equal(second.present, 2);
  await discardModsImport(second);

  fs.rmSync(path.join(source.manager.modsDir, 'c.jar'));
  const third = await prepareModsImport(baseOptions(source, target));
  assert.deepEqual(third.files, []);
  await discardModsImport(third);
  assert.deepEqual(names(target), afterFirst);
});

test('놓다가 실패하면 journal.rollback 으로 놓은 파일이 없어진다', async (t) => {
  const source = profile(t, '1.21.4');
  const target = profile(t, '1.21.4');
  put(source, 'a.jar', 'a');
  put(source, 'b.jar', 'b');
  const plan = await prepareModsImport(baseOptions(source, target));

  let calls = 0;
  const journal = createJournal(async (from, to) => {
    calls += 1;

    if (calls === 2) {
      throw Object.assign(new Error('EBUSY'), { code: 'EBUSY' });
    }

    return fsp.rename(from, to);
  });

  const indexBefore = await target.manager.readIndex();
  await assert.rejects(() => applyModsImport(plan, { targetManager: target.manager, journal }), { code: 'EBUSY' });
  assert.deepEqual(names(target), ['a.jar']);
  await journal.rollback();
  assert.deepEqual(names(target), []);
  assert.deepEqual(await target.manager.readIndex(), indexBefore);
  assert.equal(fs.existsSync(target.manager.indexFile), false);
  await discardModsImport(plan);
});

test('recordModsImport 는 놓은 이름(겹쳐서 바뀐 이름 포함)으로 출처를 적는다', async (t) => {
  const source = profile(t, '1.21.4');
  const target = profile(t, '1.21.4');
  put(source, 'x.jar', 'x-source');
  put(source, 'z.jar.disabled', 'z');
  put(target, 'x.jar', 'x-target');
  await source.manager.record('x.jar', { source: 'modrinth', projectId: 'X', versionId: 'v', title: '엑스' });

  const plan = await prepareModsImport(baseOptions(source, target));
  const result = await applyModsImport(plan, { targetManager: target.manager, journal: createJournal(fsp.rename) });
  await discardModsImport(plan);
  assert.deepEqual(result.placed.map((entry) => entry.fileName), ['x (2).jar', 'z.jar.disabled']);
  assert.deepEqual((await target.manager.readIndex()).files, {});

  await recordModsImport(result.placed, { targetManager: target.manager });
  const { files } = await target.manager.readIndex();
  assert.deepEqual(files['x (2).jar'], { source: 'modrinth', projectId: 'X', versionId: 'v', title: '엑스' });
  assert.deepEqual(files['z.jar'], { source: 'local', title: 'z.jar' });
});

test('discardModsImport 는 임시 폴더를 지운다', async (t) => {
  const source = profile(t, '1.21.4');
  const target = profile(t, '1.21.4');
  put(source, 'a.jar', 'a');
  const plan = await prepareModsImport(baseOptions(source, target));
  assert.equal(fs.existsSync(plan.temporary), true);
  await discardModsImport(plan);
  assert.equal(fs.existsSync(plan.temporary), false);
  await discardModsImport(plan);
});
