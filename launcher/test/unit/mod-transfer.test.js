'use strict';

const assert = require('node:assert/strict');
const { execFileSync } = require('node:child_process');
const crypto = require('node:crypto');
const fs = require('node:fs');
const fsp = require('node:fs/promises');
const path = require('node:path');
const { test, mock } = require('node:test');
const { DOWNLOAD_HOSTS } = require('../../src/main/constants');
const { LauncherError } = require('../../src/main/errors');
const { stageForVersion, transferNotice } = require('../../src/main/mod-transfer');
const { LIMITS } = require('../../src/main/profile-file');
const { makeJar, tempDir } = require('./helpers');

const MINECRAFT = '1.21.4';
const FABRIC_API = 'P7dR8mSH';

/**
 * 가짜 Modrinth. 프로젝트마다 정식판(release)·베타판(beta)을 정해 두고, 알려진 sha1(보내는 쪽 파일)을 프로젝트에 잇는다.
 * 판 정보: { fileName, modId, deps, size, jar, describe404 }
 */
function fakeSite(t) {
  const scratch = tempDir(t);
  const projects = {};
  const known = {};
  const versions = {};
  const site = { calls: { latest: [], resolve: [], download: [] }, downloadFailure: null };
  let counter = 0;

  function makeVersion(projectId, spec) {
    counter += 1;
    const jarPath = makeJar(path.join(scratch, `jar-${counter}.jar`), spec.noMetadata ? null : { schemaVersion: 1, id: spec.modId || projectId.toLowerCase() });
    const jar = spec.jar || fs.readFileSync(jarPath);
    const version = {
      id: `ver-${projectId}-${counter}`,
      project_id: projectId,
      fileName: spec.fileName || `${projectId.toLowerCase()}.jar`,
      deps: spec.deps || [],
      jar,
      size: spec.size === undefined ? jar.length : spec.size,
      describe404: Boolean(spec.describe404),
      noSha1: Boolean(spec.noSha1),
    };
    version.sha1 = crypto.createHash('sha1').update(jar).digest('hex');
    versions[version.id] = version;
    return version;
  }

  function describe(version, title) {
    const spec = versions[version.id];

    if (spec.describe404) {
      throw new LauncherError('HTTP', '서버가 요청을 거부했습니다 (HTTP 404).', { status: 404 });
    }

    return {
      projectId: spec.project_id,
      title,
      versionId: spec.id,
      version: '1.0',
      fileName: spec.fileName,
      url: `https://cdn.modrinth.com/${spec.id}`,
      size: spec.size,
      hashes: spec.noSha1 ? { sha512: `sha512-${spec.sha1}` } : { sha1: spec.sha1, sha512: `sha512-${spec.sha1}` },
      dependencies: spec.deps,
    };
  }

  site.project = (projectId, { title = projectId, release = null, beta = null } = {}) => {
    projects[projectId] = { title, release: release && makeVersion(projectId, release), beta: beta && makeVersion(projectId, beta) };
    return projects[projectId];
  };
  site.know = (sha1, projectId) => {
    known[sha1] = projectId;
  };
  site.modrinth = {
    identifyFiles: async (hashes) => Object.fromEntries(hashes.filter((hash) => known[hash]).map((hash) => [hash, { project_id: known[hash] }])),
    latestVersionsForFiles: async (hashes, options) => {
      site.calls.latest.push({ hashes, ...options });
      const found = {};

      for (const hash of hashes) {
        const project = projects[known[hash]];
        const version = project && (project.release || (options.releaseOnly ? null : project.beta));

        if (version) {
          found[hash] = { id: version.id, project_id: version.project_id };
        }
      }

      return found;
    },
    resolveFile: async (projectId, { minecraft }) => {
      assert.equal(minecraft, MINECRAFT);
      site.calls.resolve.push(projectId);
      const project = projects[projectId];
      const version = project && (project.release || project.beta);

      if (!version) {
        throw new LauncherError('NO_COMPATIBLE_FILE', '받을 파일이 없다');
      }

      return describe(version, project.title);
    },
    describeVersion: async (version, title) => describe(version, title),
  };
  site.download = async (url, destination, options) => {
    site.calls.download.push({ url, destination, options });

    if (site.downloadFailure) {
      throw site.downloadFailure(url);
    }

    if (site.downloadAsDirectory) {
      fs.mkdirSync(destination);
      return;
    }

    const version = versions[url.slice('https://cdn.modrinth.com/'.length)];
    fs.writeFileSync(destination, version.jar);
  };
  return site;
}

function setup(t, overrides = {}) {
  const site = fakeSite(t);
  const temporary = tempDir(t);
  const reports = [];
  const options = {
    wanted: [],
    minecraft: MINECRAFT,
    present: { find: () => null },
    temporary,
    cafeteria: true,
    modrinth: site.modrinth,
    download: site.download,
    limits: null,
    report: (message, fraction) => reports.push({ message, fraction }),
    ...overrides,
  };
  return { site, temporary, reports, options };
}

const sha = (n) => String(n).padStart(40, '0');
const want = (n, extra = {}) => ({ key: `key${n}`, sha1: sha(n), title: `모드${n}`, enabled: true, ...extra });

test('다른 버전의 정식판을 받아 임시 폴더에 둔다', async (t) => {
  const { site, temporary, options } = setup(t);
  const version = site.project('A', { title: '에이', release: { fileName: 'a-1.21.4.jar' } }).release;
  site.know(sha(1), 'A');
  options.wanted = [want(1)];

  const result = await stageForVersion(options);

  assert.equal(result.staged.length, 1);
  const [staged] = result.staged;
  assert.equal(staged.key, 'key1');
  assert.equal(staged.fileName, 'a-1.21.4.jar');
  assert.equal(staged.sha1, version.sha1);
  assert.equal(staged.modId, 'a');
  assert.equal(staged.enabled, true);
  assert.deepEqual(staged.record, { source: 'modrinth', projectId: 'A', versionId: version.id, title: '모드1' });
  assert.equal(staged.file, path.join(temporary, 'a-1.21.4.jar'));
  assert.ok(fs.existsSync(staged.file));
  assert.deepEqual(site.calls.download[0].options.allowedHosts, DOWNLOAD_HOSTS);
  assert.deepEqual(site.calls.download[0].options.hashes, { sha1: version.sha1, sha512: `sha512-${version.sha1}` });
  assert.deepEqual({ present: result.present, noVersion: result.noVersion, failed: result.failed }, { present: [], noVersion: [], failed: [] });
});

test('정식판이 없으면 베타를 받는다 (정식판이 있는 파일은 다시 묻지 않는다)', async (t) => {
  const { site, options } = setup(t);
  site.project('A', { release: { fileName: 'a.jar' } });
  site.project('B', { beta: { fileName: 'b-beta.jar' } });
  site.know(sha(1), 'A');
  site.know(sha(2), 'B');
  options.wanted = [want(1), want(2)];

  const result = await stageForVersion(options);

  assert.deepEqual(result.staged.map((staged) => staged.fileName).sort(), ['a.jar', 'b-beta.jar']);
  assert.deepEqual(
    site.calls.latest.map((call) => [call.releaseOnly, call.hashes, call.minecraft]),
    [
      [true, [sha(1), sha(2)], MINECRAFT],
      [false, [sha(2)], MINECRAFT],
    ],
  );
});

test('판이 없으면 noVersion, 모르는 파일은 failed(not-on-site)', async (t) => {
  const { site, options } = setup(t);
  site.project('A', {});
  site.know(sha(1), 'A');
  options.wanted = [want(1), want(2)];

  const result = await stageForVersion(options);

  assert.deepEqual(result.staged, []);
  assert.deepEqual(result.noVersion, ['모드1']);
  assert.deepEqual(result.failed, [{ title: '모드2', reason: 'not-on-site' }]);
  assert.equal(site.calls.download.length, 0);
});

test('받는 쪽에 같은 프로젝트가 있으면 받지 않고 present', async (t) => {
  const { site, options } = setup(t);
  site.project('A', { release: {} });
  site.know(sha(1), 'A');
  const existing = { fileName: 'already.jar' };
  const queries = [];
  options.present = {
    find: (query) => {
      queries.push(query);
      return query.projectId === 'A' ? existing : null;
    },
  };
  options.wanted = [want(1)];

  const result = await stageForVersion(options);

  assert.deepEqual(result.present, [{ key: 'key1', title: '모드1', existing }]);
  assert.deepEqual(result.staged, []);
  assert.equal(site.calls.download.length, 0);
  assert.ok(queries.some((query) => query.projectId === 'A'));
});

test('필수 의존 모드를 함께 받는다 (Fabric API 는 빼고)', async (t) => {
  const { site, options } = setup(t);
  site.project('A', { release: { deps: ['D', FABRIC_API] } });
  site.project('D', { title: '디', release: { fileName: 'd.jar' } });
  site.project(FABRIC_API, { release: {} });
  site.know(sha(1), 'A');
  options.wanted = [want(1)];

  const result = await stageForVersion(options);

  assert.deepEqual(result.staged.map((staged) => [staged.key, staged.title, staged.fileName]), [
    ['key1', '모드1', 'a.jar'],
    [null, '디', 'd.jar'],
  ]);
  assert.equal(result.staged[1].record.projectId, 'D');
  assert.deepEqual(site.calls.resolve, ['D']);
});

test('성능 모드는 받는 쪽 런처가 넣어 주므로 의존 모드로 받지 않는다', async (t) => {
  const { site, options } = setup(t);
  site.project('A', { release: { deps: ['AANobbMI'] } });
  site.project('AANobbMI', { release: { fileName: 'sodium.jar' } });
  site.know(sha(1), 'A');
  options.wanted = [want(1)];
  assert.deepEqual((await stageForVersion(options)).staged.map((staged) => staged.fileName), ['a.jar']);
});

test('의존 모드의 의존 모드도 받는다 (깊이 5 까지)', async (t) => {
  const { site, options } = setup(t);
  // 뿌리 A(깊이 0) → D1 → D2 → D3 → D4 → D5 → D6. D5 까지만 받는다.
  site.project('A', { release: { deps: ['D1'] } });
  for (let level = 1; level <= 6; level += 1) {
    site.project(`D${level}`, { release: { deps: level < 6 ? [`D${level + 1}`] : [] } });
  }
  site.know(sha(1), 'A');
  options.wanted = [want(1)];

  const result = await stageForVersion(options);

  assert.deepEqual(result.staged.map((staged) => staged.record.projectId), ['A', 'D1', 'D2', 'D3', 'D4', 'D5']);
  assert.deepEqual(site.calls.resolve, ['D1', 'D2', 'D3', 'D4', 'D5']);
});

test('의존 모드에 맞는 파일이 없으면 그 모드도 noVersion 이고 아무것도 받지 않는다', async (t) => {
  const { site, options } = setup(t);
  site.project('A', { release: { deps: ['D'] } });
  site.project('B', { release: {} });
  site.project('D', {});
  site.know(sha(1), 'A');
  site.know(sha(2), 'B');
  options.wanted = [want(1), want(2)];

  const result = await stageForVersion(options);

  assert.deepEqual(result.noVersion, ['모드1']);
  assert.deepEqual(result.staged.map((staged) => staged.key), ['key2']);
  assert.equal(site.calls.download.length, 1);
});

test('의존 모드의 판이 사이트에서 없어졌으면(404) 그 모드는 noVersion', async (t) => {
  const { site, options } = setup(t);
  site.project('A', { release: { deps: ['D'] } });
  site.project('D', { release: { describe404: true } });
  site.know(sha(1), 'A');
  options.wanted = [want(1)];

  const result = await stageForVersion(options);

  assert.deepEqual(result.noVersion, ['모드1']);
  assert.deepEqual(result.staged, []);
  assert.equal(site.calls.download.length, 0);
});

test('꺼 둔 모드와 그 의존 모드는 enabled false, 켜진 모드도 필요로 하면 true', async (t) => {
  const { site, options } = setup(t);
  site.project('A', { release: { deps: ['D1', 'SHARED'] } });
  site.project('B', { release: { deps: ['SHARED'] } });
  site.project('C', { release: { deps: ['SHARED'] } });
  site.project('D1', { release: {} });
  site.project('SHARED', { release: {} });
  site.know(sha(1), 'A');
  site.know(sha(2), 'B');
  site.know(sha(3), 'C');
  options.wanted = [want(1, { enabled: false }), want(2, { enabled: false }), want(3, { enabled: true })];

  const result = await stageForVersion(options);

  const enabled = Object.fromEntries(result.staged.map((staged) => [staged.record.projectId, staged.enabled]));
  assert.deepEqual(enabled, { A: false, B: false, C: true, D1: false, SHARED: true });
  assert.equal(result.staged.filter((staged) => staged.record.projectId === 'SHARED').length, 1, '같이 필요한 의존 모드는 한 번만 받는다');
});

test('같은 프로젝트로 이어지는 두 모드는 하나만 받는다', async (t) => {
  const { site, options } = setup(t);
  site.project('A', { release: {} });
  site.know(sha(1), 'A');
  site.know(sha(2), 'A');
  options.wanted = [want(1, { enabled: false }), want(2, { enabled: true })];

  const result = await stageForVersion(options);

  assert.equal(result.staged.length, 1);
  assert.equal(result.staged[0].key, 'key1');
  assert.equal(result.staged[0].enabled, true, '둘 중 하나라도 켜져 있으면 켠다');
  assert.deepEqual(result.present, [{ key: 'key2', title: '모드2', existing: null }]);
  assert.equal(site.calls.download.length, 1);
});

test('파일 이름이 올바르지 않거나 jar 를 열 수 없으면 그 모드만 failed(bad-file)', async (t) => {
  const { site, options } = setup(t);
  site.project('A', { release: { fileName: '../evil.jar' } });
  site.project('B', { release: { fileName: 'b.jar' } });
  site.project('C', { release: { fileName: 'c.jar' } });
  // 항목이 하나뿐인 jar(fabric.mod.json 이 없다)는 아래 한도 안이다.
  site.project('H', { release: { fileName: 'h.jar', noMetadata: true } });
  site.know(sha(1), 'A');
  site.know(sha(2), 'B');
  site.know(sha(3), 'C');
  site.know(sha(4), 'H');
  options.wanted = [want(1), want(2), want(3), want(4)];
  // 항목이 둘인 jar(fabric.mod.json, dummy.txt)를 열 수 없게 한도를 줄인다. 한도를 넘는 jar 는 받지 않는다.
  options.limits = { ...LIMITS, jarEntries: 1 };

  const result = await stageForVersion(options);

  assert.deepEqual(result.staged.map((staged) => staged.key), ['key4']);
  assert.deepEqual(result.failed.map((entry) => [entry.title, entry.reason]), [['모드1', 'bad-file'], ['모드2', 'bad-file'], ['모드3', 'bad-file']]);
  assert.deepEqual(fs.readdirSync(options.temporary), ['h.jar'], '받은 파일은 지운다');
  assert.equal(site.calls.download.length, 3, '이름이 잘못된 파일은 받지 않는다');
});

test('Modrinth 가 sha1 을 알려 주지 않은 파일은 받지 않고 failed(bad-file)', async (t) => {
  const { site, options } = setup(t);
  site.project('A', { release: { noSha1: true } });
  site.project('B', { release: { deps: ['D'] } });
  site.project('D', { release: { noSha1: true } });
  site.project('H', { release: {} });
  site.know(sha(1), 'A');
  site.know(sha(2), 'B');
  site.know(sha(3), 'H');
  options.wanted = [want(1), want(2), want(3)];

  const result = await stageForVersion(options);

  assert.deepEqual(result.failed.map((entry) => [entry.title, entry.reason]), [['모드1', 'bad-file'], ['모드2', 'bad-file']]);
  assert.deepEqual(result.staged.map((staged) => staged.key), ['key3']);
  assert.equal(site.calls.download.length, 1);
});

test('받은 파일을 읽지 못하면 bad-file 로 넘기지 않고 모드 이름을 붙여 던진다', async (t) => {
  const { site, options } = setup(t);
  site.project('A', { release: {} });
  site.know(sha(1), 'A');
  options.wanted = [want(1)];
  site.downloadAsDirectory = true;

  await assert.rejects(stageForVersion(options), (error) => error.code === 'EISDIR' && error.message === '‘모드1’: 모드 파일을 준비하지 못했습니다. 잠시 후 다시 시도해 주세요.' && error.details.cause === 'EISDIR');
});

test('mod-transfer 는 profile.js 를 불러오지 않는다 (profile.js 가 mod-transfer 를 쓰게 되어도 순환하지 않는다)', () => {
  const script = "require('./src/main/mod-transfer'); process.exit(Object.keys(require.cache).some((file) => /[\\\\/]profile\\.js$/.test(file)) ? 1 : 0);";
  execFileSync(process.execPath, ['-e', script], { cwd: path.join(__dirname, '..', '..') });
});

test('켜진 모드가 필요로 하는 다른 받을 모드는 꺼 두었어도 켠다 (그 모드의 의존 모드도)', async (t) => {
  const { site, options } = setup(t);
  site.project('A', { release: { deps: ['B'] } });
  site.project('B', { release: { deps: ['D'] } });
  site.project('D', { release: {} });
  site.project('Z', { release: { deps: ['Y'] } });
  site.project('Y', { release: {} });
  site.know(sha(1), 'A');
  site.know(sha(2), 'B');
  site.know(sha(3), 'Z');
  site.know(sha(4), 'Y');
  options.wanted = [want(1, { enabled: true }), want(2, { enabled: false }), want(3, { enabled: false }), want(4, { enabled: false })];

  const result = await stageForVersion(options);

  const enabled = Object.fromEntries(result.staged.map((staged) => [staged.record.projectId, staged.enabled]));
  assert.deepEqual(enabled, { A: true, B: true, D: true, Z: false, Y: false });
});

test('의존 모드가 bad-file 이면 그것을 필요로 하는 모드도 bad-file 이고 받은 파일은 지운다', async (t) => {
  const { site, options } = setup(t);
  site.project('A', { release: { deps: ['D'] } });
  site.project('B', { release: {} });
  site.project('D', { release: { fileName: 'bad name?.jar' } });
  site.know(sha(1), 'A');
  site.know(sha(2), 'B');
  options.wanted = [want(1), want(2)];

  const result = await stageForVersion(options);

  assert.deepEqual(result.failed, [{ title: '모드1', reason: 'bad-file' }]);
  assert.deepEqual(result.staged.map((staged) => staged.key), ['key2']);
  assert.deepEqual(fs.readdirSync(options.temporary), ['b.jar']);
});

test('받은 jar 의 모드 id 가 받지 않는 id 면 failed(bad-file)', async (t) => {
  for (const [modId, cafeteria, expectedFailed] of [
    ['fabric-api', false, true],
    ['fastpack', true, true],
    ['fastpack', false, false],
  ]) {
    const { site, options } = setup(t);
    site.project('A', { release: { modId } });
    site.know(sha(1), 'A');
    options.wanted = [want(1)];
    options.cafeteria = cafeteria;

    const result = await stageForVersion(options);

    assert.equal(result.failed.length, expectedFailed ? 1 : 0, `${modId} cafeteria=${cafeteria}`);
    assert.equal(result.staged.length, expectedFailed ? 0 : 1);
  }
});

test('받은 jar 의 모드 id 가 받는 쪽에 있으면 지우고 present', async (t) => {
  const { site, options } = setup(t);
  site.project('A', { release: { modId: 'same-id' } });
  site.know(sha(1), 'A');
  const existing = { fileName: 'there.jar' };
  options.present = { find: (query) => (query.modId === 'same-id' ? existing : null) };
  options.wanted = [want(1)];

  const result = await stageForVersion(options);

  assert.deepEqual(result.present, [{ key: 'key1', title: '모드1', existing }]);
  assert.deepEqual(result.staged, []);
  assert.deepEqual(fs.readdirSync(options.temporary), []);
});

test('네트워크 오류·429·해시 불일치는 코드를 그대로 두고 모드 이름을 붙여 던진다', async (t) => {
  const failures = [
    new LauncherError('NETWORK', '네트워크 오류', { cause: 'x' }),
    new LauncherError('HTTP', '서버가 요청을 거부했습니다 (HTTP 429).', { status: 429 }),
    new LauncherError('HASH_MISMATCH', '해시가 다릅니다', { expected: 'a' }),
  ];

  for (const failure of failures) {
    const { site, options } = setup(t);
    site.project('A', { release: {} });
    site.know(sha(1), 'A');
    options.wanted = [want(1)];
    site.downloadFailure = () => failure;

    await assert.rejects(stageForVersion(options), (error) => {
      assert.equal(error.code, failure.code);
      assert.deepEqual(error.details, failure.details);
      assert.ok(error.message.startsWith('‘모드1’: '), error.message);
      assert.ok(error.message.includes(failure.message));
      return true;
    });
  }
});

test('조회 중 404 가 아닌 HTTP 오류도 멈춘다 (의존 모드 조회의 5xx)', async (t) => {
  const { site, options } = setup(t);
  site.project('A', { release: { deps: ['D'] } });
  site.know(sha(1), 'A');
  options.wanted = [want(1)];
  options.modrinth = {
    ...site.modrinth,
    resolveFile: async () => {
      throw new LauncherError('HTTP', '서버 오류 (HTTP 503).', { status: 503 });
    },
  };

  await assert.rejects(stageForVersion(options), (error) => error.code === 'HTTP' && error.details.status === 503 && error.message.startsWith('‘모드1’: '));
  assert.equal(site.calls.download.length, 0);
});

test('크기 한도: 한 파일이 넘으면 failed(bad-file), 합이 넘으면 PROFILE_TOO_LARGE (limits 를 줄 때만)', async (t) => {
  // 한 파일이 넘는다: 받지 않는다.
  {
    const { site, options } = setup(t);
    site.project('A', { release: { size: 600 } });
    site.project('B', { release: { size: 100 } });
    site.know(sha(1), 'A');
    site.know(sha(2), 'B');
    options.wanted = [want(1), want(2)];
    options.limits = { ...LIMITS, jarBytes: 500 };

    const result = await stageForVersion(options);

    assert.deepEqual(result.failed, [{ title: '모드1', reason: 'bad-file' }]);
    assert.deepEqual(result.staged.map((staged) => staged.key), ['key2']);
    assert.equal(site.calls.download.length, 1);
  }

  // 알려 준 크기는 작은데 받은 파일이 크다: 지운다.
  {
    const { site, options } = setup(t);
    site.project('A', { release: { size: 10 } });
    site.know(sha(1), 'A');
    options.wanted = [want(1)];
    options.limits = { ...LIMITS, jarBytes: 50 };

    const result = await stageForVersion(options);

    assert.deepEqual(result.failed, [{ title: '모드1', reason: 'bad-file' }]);
    assert.deepEqual(fs.readdirSync(options.temporary), []);
  }

  // 합이 넘는다: 하나도 받기 전에 던진다.
  {
    const { site, options } = setup(t);
    site.project('A', { release: { size: 400 } });
    site.project('B', { release: { size: 400 } });
    site.know(sha(1), 'A');
    site.know(sha(2), 'B');
    options.wanted = [want(1), want(2)];
    options.limits = { ...LIMITS, jarBytes: 500, downloadBytes: 700 };

    await assert.rejects(stageForVersion(options), { code: 'PROFILE_TOO_LARGE' });
    assert.equal(site.calls.download.length, 0);
  }

  // limits 가 없으면 크기를 보지 않는다.
  {
    const { site, options } = setup(t);
    site.project('A', { release: { size: 10 ** 12 } });
    site.know(sha(1), 'A');
    options.wanted = [want(1)];

    const result = await stageForVersion(options);

    assert.equal(result.staged.length, 1);
  }
});

test('의존 모드가 다른 모드가 받는 것과 같은 프로젝트인데 그 모드의 판이 없으면(404) 필요로 하는 모드도 noVersion (이어서도)', async (t) => {
  const { site, options } = setup(t);
  site.project('A', { release: { deps: ['B'] } });
  site.project('B', { release: { describe404: true } });
  site.project('C', { release: { deps: ['A'] } });
  site.project('E', { release: {} });
  site.know(sha(1), 'A');
  site.know(sha(2), 'B');
  site.know(sha(3), 'C');
  site.know(sha(4), 'E');
  options.wanted = [want(1), want(2), want(3), want(4)];

  const result = await stageForVersion(options);

  assert.deepEqual(result.noVersion, ['모드1', '모드2', '모드3']);
  assert.deepEqual(result.staged.map((staged) => staged.key), ['key4']);
  assert.equal(site.calls.download.length, 1);
});

test('의존 모드가 다른 모드가 받는 것과 같은 프로젝트인데 그 모드가 받은 뒤 bad-file 이면 필요로 하는 모드도 failed (이어서도), 그 모드의 의존 모드는 지운다', async (t) => {
  const { site, options } = setup(t);
  site.project('A', { release: { deps: ['B', 'D'] } });
  site.project('B', { release: { modId: 'fabric-api' } });
  site.project('C', { release: { deps: ['A'] } });
  site.project('D', { release: {} });
  site.project('E', { release: {} });
  site.know(sha(1), 'A');
  site.know(sha(2), 'B');
  site.know(sha(3), 'C');
  site.know(sha(4), 'E');
  options.wanted = [want(1), want(2), want(3), want(4)];

  const result = await stageForVersion(options);

  assert.deepEqual(result.failed.map((entry) => [entry.title, entry.reason]), [['모드1', 'bad-file'], ['모드2', 'bad-file'], ['모드3', 'bad-file']]);
  assert.deepEqual(result.staged.map((staged) => staged.key), ['key4']);
  assert.deepEqual(fs.readdirSync(options.temporary), ['e.jar'], '실패한 모드와 그 의존 모드의 파일은 지운다');
});

test('진행 알림은 짧은 한국어 문구와 줄지 않는 0..1 값', async (t) => {
  const { site, reports, options } = setup(t);
  site.project('A', { release: {} });
  site.project('B', { release: {} });
  site.know(sha(1), 'A');
  site.know(sha(2), 'B');
  options.wanted = [want(1), want(2)];

  await stageForVersion(options);

  assert.ok(reports.some((entry) => entry.message === '‘모드1’ 받는 중 (1/2)'));
  assert.ok(reports.some((entry) => entry.message === '‘모드2’ 받는 중 (2/2)'));
  assert.ok(reports.every((entry) => entry.fraction >= 0 && entry.fraction <= 1));
  assert.deepEqual(
    reports.map((entry) => entry.fraction),
    [...reports.map((entry) => entry.fraction)].sort((a, b) => a - b),
  );
});

test('transferNotice: 사용자 문구와 까닭, 10 개 넘으면 외 N개', () => {
  assert.deepEqual(transferNotice({ noVersion: [], failed: [] }), []);
  assert.deepEqual(transferNotice({ noVersion: ['A', 'B'], failed: [] }), ['해당 버전에 맞는 모드가 없습니다. 나중에 다시 시도해주세요: A, B']);
  assert.deepEqual(transferNotice({ noVersion: [], failed: [{ title: 'C', reason: 'not-on-site' }, { title: 'D', reason: 'bad-file' }] }), [
    '옮기지 못한 모드: C (모드 사이트에 없음), D (파일에 문제가 있음)',
  ]);
  assert.deepEqual(transferNotice({ noVersion: ['A'], failed: [{ title: 'C', reason: 'bad-file' }] }), [
    '해당 버전에 맞는 모드가 없습니다. 나중에 다시 시도해주세요: A',
    '옮기지 못한 모드: C (파일에 문제가 있음)',
  ]);

  const names = 'ABCDEFGHIJKL'.split('');
  assert.deepEqual(transferNotice({ noVersion: names, failed: [] }), ['해당 버전에 맞는 모드가 없습니다. 나중에 다시 시도해주세요: A, B, C, D, E, F, G, H, I, J 외 2개']);
  assert.deepEqual(transferNotice({ noVersion: names.slice(0, 10), failed: [] }), ['해당 버전에 맞는 모드가 없습니다. 나중에 다시 시도해주세요: A, B, C, D, E, F, G, H, I, J']);
});

const LOCKED_PATH = 'C:\\Users\\someone\\mods\\.cafeteria-profile-tmp-1\\a.jar';
const lockedRemove = (only) => {
  const real = fsp.rm;
  return mock.method(fsp, 'rm', async (file, options) => {
    if (only && path.basename(file) !== only) return real(file, options);
    throw Object.assign(new Error(`EBUSY: resource busy or locked, unlink '${LOCKED_PATH}'`), { code: 'EBUSY' });
  });
};

test('필요 없어진 임시 파일을 못 지워도 멈추지 않고, 지울 때 다시 해 본다', async (t) => {
  const { site, options } = setup(t);
  site.project('A', { release: { deps: ['D'] } });
  site.project('B', { release: {} });
  site.project('D', { release: { modId: 'fastpack' } });
  site.know(sha(1), 'A');
  site.know(sha(2), 'B');
  options.wanted = [want(1), want(2)];
  const rm = lockedRemove('a.jar');
  t.after(() => rm.mock.restore());

  const result = await stageForVersion(options);

  assert.deepEqual(result.staged.map((staged) => staged.key), ['key2']);
  assert.ok(rm.mock.calls.length > 0);
  for (const call of rm.mock.calls) {
    assert.equal(call.arguments[1].maxRetries, 5);
    assert.equal(call.arguments[1].retryDelay, 200);
  }
});

test('받는 쪽에 있는 모드의 임시 파일을 못 지우면 모드 이름과 다시 시도 안내만 던지고 경로는 없다', async (t) => {
  const { site, options } = setup(t);
  site.project('A', { release: { modId: 'same-id' } });
  site.know(sha(1), 'A');
  options.present = { find: (query) => (query.modId === 'same-id' ? { fileName: 'there.jar' } : null) };
  options.wanted = [want(1)];
  const rm = lockedRemove();
  t.after(() => rm.mock.restore());

  await assert.rejects(stageForVersion(options), (error) => {
    assert.ok(error.message.startsWith('‘모드1’: '), error.message);
    assert.ok(error.message.includes('다시 시도'), error.message);
    assert.equal(error.message.includes('Users'), false);
    assert.equal(JSON.stringify(error.details || {}).includes('Users'), false);
    return true;
  });
  assert.equal(rm.mock.calls[0].arguments[1].maxRetries, 5);
});

test('멈추는 오류는 모드 이름 뒤에 다시 시도 안내가 한 번만 붙는다', async (t) => {
  const failures = [
    new LauncherError('NETWORK', '서버에 연결하지 못했습니다.', {}),
    new LauncherError('HTTP', '서버가 요청을 거부했습니다 (HTTP 429).', { status: 429 }),
    new LauncherError('HASH_MISMATCH', '받은 파일이 손상되었거나 원본과 다릅니다. 다시 시도해 주세요.', {}),
    new LauncherError('FILE_IN_USE', '파일을 바꿀 수 없습니다. 게임을 끄고 다시 시도해 주세요.', {}),
  ];

  for (const failure of failures) {
    const { site, options } = setup(t);
    site.project('A', { release: {} });
    site.know(sha(1), 'A');
    options.wanted = [want(1)];
    site.downloadFailure = () => failure;

    await assert.rejects(stageForVersion(options), (error) => {
      assert.equal(error.code, failure.code);
      assert.equal(error.message.split('다시 시도').length - 1, 1, error.message);
      assert.ok(error.message.endsWith('다시 시도해 주세요.'), error.message);
      assert.ok(error.message.startsWith('‘모드1’: '), error.message);
      return true;
    });
  }

  // 조회 중 5xx
  const { site, options } = setup(t);
  site.project('A', { release: { deps: ['D'] } });
  site.know(sha(1), 'A');
  options.wanted = [want(1)];
  options.modrinth = { ...site.modrinth, resolveFile: async () => { throw new LauncherError('HTTP', '서버 오류 (HTTP 503).', { status: 503 }); } };
  await assert.rejects(stageForVersion(options), (error) => error.message.startsWith('‘모드1’: ') && error.message.endsWith('잠시 후 다시 시도해 주세요.'));
});
