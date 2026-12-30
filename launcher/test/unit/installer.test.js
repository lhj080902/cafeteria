'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { afterEach, test } = require('node:test');
const { DEFAULT_MINECRAFT, SUPPORTED_MINECRAFT, VERSIONS } = require('../../src/main/constants');
const http = require('../../src/main/http');
const { fabricProfileUrl, versionId } = require('../../src/main/versions');
const installer = require('../../src/main/installer');
const { ModManager } = require('../../src/main/mods');
const { fakeFetch, live, makeJar, tempDir } = require('./helpers');

const FABRIC_API = VERSIONS[DEFAULT_MINECRAFT].fabricApi;
const FABRIC_PROFILE_URL = fabricProfileUrl(DEFAULT_MINECRAFT);
const VERSION_ID = versionId(DEFAULT_MINECRAFT, 'fabric');
const FABRIC_JSON = { id: VERSION_ID, inheritsFrom: '1.21.4', mainClass: 'net.fabricmc.loader.impl.launch.knot.KnotClient', libraries: [] };
const LAUNCH = { memoryGb: 4 };
/** 성능 모드 넣기는 따로 본다 (performance-mods.test.js). 여기서는 받지 않게 한다. */
const DEPS = { ensurePerformanceMods: async () => ({ added: [], failed: [], off: [], on: [] }) };

afterEach(() => http.setFetch((...args) => globalThis.fetch(...args)));

/** 공식 런처가 설치된 PC를 흉내 낸 폴더 구성. */
function setup(t, { profileFiles = ['launcher_profiles.json'], withFabricApi = true } = {}) {
  const root = tempDir(t);
  const minecraftDir = path.join(root, '.minecraft');
  const gameDir = path.join(root, '.cafeteria');
  const resourcesDir = path.join(root, 'resources');
  fs.mkdirSync(minecraftDir, { recursive: true });

  for (const name of profileFiles) {
    fs.writeFileSync(
      path.join(minecraftDir, name),
      JSON.stringify({ profiles: { vanilla: { name: '', type: 'latest-release', lastVersionId: 'latest-release' } }, settings: { keepLauncherOpen: true }, version: 3 }),
    );
  }

  makeJar(path.join(resourcesDir, 'mods', 'cafeteria-client-1.0.0+1.21.4.jar'), { id: 'cafeteria', name: 'Cafeteria Client', version: '1.0.0' });
  fs.writeFileSync(path.join(resourcesDir, 'profile-icon.png'), Buffer.from([0x89, 0x50, 0x4e, 0x47]));

  if (withFabricApi) {
    makeJar(path.join(gameDir, 'mods', 'fabric-api-already-here.jar'), { id: 'fabric-api', name: 'Fabric API' });
  }

  const fetch = fakeFetch({ [FABRIC_PROFILE_URL]: { json: FABRIC_JSON } });
  http.setFetch(fetch);
  const profile = { dir: gameDir, minecraft: DEFAULT_MINECRAFT, loader: 'fabric', javaPath: '' };
  const options = { minecraftDir, profile, resourcesDir, launchOptions: LAUNCH, modManager: new ModManager(gameDir), deps: DEPS };
  return { minecraftDir, gameDir, resourcesDir, fetch, options, profile };
}

function readProfiles(minecraftDir, name = 'launcher_profiles.json') {
  return JSON.parse(fs.readFileSync(path.join(minecraftDir, name), 'utf8'));
}

test('처음 설치: Fabric 버전 정보, 모드, 프로필이 모두 준비된다', async (t) => {
  const { minecraftDir, gameDir, resourcesDir, options, profile } = setup(t);
  assert.deepEqual(await installer.checkStatus({ minecraftDir, profile, resourcesDir }), { officialLauncherFound: true, installed: false, modInstalled: false, modDisabled: false });

  const messages = [];
  await installer.ensureInstalled({ ...options, onProgress: (progress) => messages.push(progress) });

  assert.deepEqual(JSON.parse(fs.readFileSync(installer.versionJsonPath(minecraftDir, VERSION_ID), 'utf8')), FABRIC_JSON);
  assert.deepEqual(fs.readdirSync(path.join(gameDir, 'mods')).sort(), ['cafeteria-client-1.0.0+1.21.4.jar', 'fabric-api-already-here.jar']);

  const json = readProfiles(minecraftDir);
  const written = json.profiles['cafeteria-client'];
  assert.equal(written.name, 'Cafeteria');
  assert.equal(written.type, 'custom');
  assert.equal(written.lastVersionId, VERSION_ID);
  assert.equal(written.gameDir, gameDir);
  assert.match(written.javaArgs, /^-Xmx4G /);
  assert.match(written.icon, /^data:image\/png;base64,/);
  assert.equal(written.created, written.lastUsed);
  assert.equal('resolution' in written, false);
  assert.equal('javaDir' in written, false);
  // 기존 프로필과 런처 설정은 그대로여야 한다
  assert.deepEqual(json.profiles.vanilla, { name: '', type: 'latest-release', lastVersionId: 'latest-release' });
  assert.deepEqual(json.settings, { keepLauncherOpen: true });
  assert.equal(json.version, 3);

  assert.deepEqual(await installer.checkStatus({ minecraftDir, profile, resourcesDir }), { officialLauncherFound: true, installed: true, modInstalled: true, modDisabled: false });
  assert.equal(messages.at(-1).fraction, 1);
  assert.ok(messages.every((progress, index) => index === 0 || progress.fraction >= messages[index - 1].fraction), '진행률은 줄어들지 않는다');
  // 모드 설치를 ensureMods 로 떼어 낸 뒤에도 화면에 알리는 문구와 구간은 그대로여야 한다
  assert.deepEqual(
    messages.map(({ message, fraction }) => [message, fraction]),
    [
      ['Fabric 로더 정보를 준비하는 중...', 0.05],
      ['Cafeteria 모드를 설치하는 중...', 0.25],
      ['Fabric API를 확인하는 중...', 0.4],
      ['공식 런처에 Cafeteria 항목을 등록하는 중...', 0.9],
      ['준비 완료', 1],
    ],
  );
});

test('Java 25 를 쓰는 버전은 객체 머리를 줄이는 옵션을 켜고, 직접 고른 Java 와 Java 21 이하에서는 켜지 않는다', async (t) => {
  assert.equal(installer.javaArgs(4, '-Da=b', { compactHeaders: true }), `${installer.javaArgs(4)} -XX:+UseCompactObjectHeaders -Da=b`, '사용자의 인수가 뒤에 와서 끌 수 있다');
  const uses = Object.fromEntries(SUPPORTED_MINECRAFT.map((minecraft) => [minecraft, installer.usesCompactHeaders({ minecraft, javaPath: '' })]));
  assert.deepEqual(uses, { '1.20.1': false, '1.21.4': false, 26.3: true, 26.4: true, '26.4.1': true });
  assert.equal(installer.usesCompactHeaders({ minecraft: '26.3', javaPath: 'D:\\jdk\\bin\\javaw.exe' }), false);

  const { minecraftDir, options } = setup(t);
  await installer.ensureInstalled(options);
  assert.doesNotMatch(readProfiles(minecraftDir).profiles['cafeteria-client'].javaArgs, /CompactObjectHeaders/);
});

test('성능 모드 넣기에 프로필의 버전과 복구 여부를 넘기고, 받는 동안의 진행과 결과를 알린다', async (t) => {
  const { options } = setup(t);
  const asked = [];
  const results = [];
  const progress = [];
  const done = { added: ['Sodium'], failed: [], off: [], on: [] };
  const deps = {
    ensurePerformanceMods: async ({ modManager, minecraft, repair, onProgress }) => {
      asked.push([modManager === options.modManager, minecraft, repair]);
      onProgress(0.5);
      return done;
    },
  };
  await installer.ensureInstalled({ ...options, repair: true, deps, onProgress: (update) => progress.push(update), onPerformanceMods: (result) => results.push(result) });
  assert.deepEqual(asked, [[true, '1.21.4', true]]);
  assert.deepEqual(results, [done]);
  assert.ok(progress.some((update) => update.message === '성능 모드를 내려받는 중...'));
  assert.deepEqual(progress.map((update) => update.fraction).filter((fraction) => fraction !== null && fraction !== undefined).every((fraction, index, all) => index === 0 || fraction >= all[index - 1]), true, JSON.stringify(progress));
});

test('다시 실행해도 안전하다: 만든 날짜는 유지하고 바뀐 설정만 반영한다', async (t) => {
  const { minecraftDir, fetch, options, profile } = setup(t);
  await installer.ensureInstalled(options);
  const first = readProfiles(minecraftDir).profiles['cafeteria-client'];

  await new Promise((resolve) => setTimeout(resolve, 5));
  await installer.ensureInstalled({
    ...options,
    profile: { ...profile, javaPath: 'C:\\Java\\bin\\javaw.exe' },
    launchOptions: { memoryGb: 8, jvmArgs: '-Dfoo=bar', resolution: { width: 1920, height: 1080 } },
  });
  const second = readProfiles(minecraftDir).profiles['cafeteria-client'];

  assert.equal(second.created, first.created);
  assert.notEqual(second.lastUsed, first.lastUsed);
  assert.match(second.javaArgs, /^-Xmx8G .* -Dfoo=bar$/);
  assert.equal(second.javaDir, 'C:\\Java\\bin\\javaw.exe');
  assert.deepEqual(second.resolution, { width: 1920, height: 1080 });
  assert.equal(fetch.calls.length, 1, 'Fabric 버전 정보는 한 번만 받는다');

  // 선택 항목을 끄면 프로필에서도 지워진다
  await installer.ensureInstalled(options);
  const third = readProfiles(minecraftDir).profiles['cafeteria-client'];
  assert.equal('resolution' in third, false);
  assert.equal('javaDir' in third, false);
});

test('프로필 파일을 처음 바꾸기 전에 원본을 한 번만 백업한다', async (t) => {
  const { minecraftDir, options } = setup(t);
  const original = fs.readFileSync(path.join(minecraftDir, 'launcher_profiles.json'), 'utf8');
  await installer.ensureInstalled(options);
  await installer.ensureInstalled(options);
  assert.equal(fs.readFileSync(path.join(minecraftDir, 'launcher_profiles.json.cafeteria-backup'), 'utf8'), original);
});

test('Microsoft Store 런처의 프로필 파일도 함께 갱신한다', async (t) => {
  const { minecraftDir, options } = setup(t, { profileFiles: ['launcher_profiles.json', 'launcher_profiles_microsoft_store.json'] });
  await installer.ensureInstalled(options);
  assert.ok(readProfiles(minecraftDir).profiles['cafeteria-client']);
  assert.ok(readProfiles(minecraftDir, 'launcher_profiles_microsoft_store.json').profiles['cafeteria-client']);
});

test('예전 버전의 Cafeteria 모드는 지우고 새 것만 남긴다', async (t) => {
  const { gameDir, options } = setup(t);
  makeJar(path.join(gameDir, 'mods', 'cafeteria-client-0.9.0+1.21.4.jar'), { id: 'cafeteria' });
  makeJar(path.join(gameDir, 'mods', 'cafeteria-client-0.8.0+1.21.4.jar.disabled'), { id: 'cafeteria' });
  makeJar(path.join(gameDir, 'mods', 'sodium.jar'), { id: 'sodium' });
  await installer.ensureInstalled(options);
  assert.deepEqual(fs.readdirSync(path.join(gameDir, 'mods')).sort(), ['cafeteria-client-1.0.0+1.21.4.jar', 'fabric-api-already-here.jar', 'sodium.jar']);
});

/** 프로필의 mods 폴더에 있는 Cafeteria 모드 파일 이름들. */
function cafeteriaFiles(gameDir) {
  return fs.readdirSync(path.join(gameDir, 'mods')).filter((name) => name.startsWith('cafeteria-client-')).sort();
}

test('꺼 둔 Cafeteria 는 새 버전도 꺼진 채 들어간다', async (t) => {
  const { gameDir, options } = setup(t);
  makeJar(path.join(gameDir, 'mods', 'cafeteria-client-0.9.0+1.21.4.jar.disabled'), { id: 'cafeteria' });
  await installer.ensureInstalled(options);
  assert.deepEqual(cafeteriaFiles(gameDir), ['cafeteria-client-1.0.0+1.21.4.jar.disabled']);

  // 같은 버전을 다시 넣어도 꺼진 채 그대로다.
  await installer.ensureInstalled(options);
  assert.deepEqual(cafeteriaFiles(gameDir), ['cafeteria-client-1.0.0+1.21.4.jar.disabled']);
});

test('Cafeteria 가 켜진 것이 하나라도 있으면 켠 채로 넣는다', async (t) => {
  const { gameDir, options } = setup(t);
  makeJar(path.join(gameDir, 'mods', 'cafeteria-client-0.9.0+1.21.4.jar'), { id: 'cafeteria' });
  makeJar(path.join(gameDir, 'mods', 'cafeteria-client-0.8.0+1.21.4.jar.disabled'), { id: 'cafeteria' });
  // 같은 버전이 꺼진 채로도 남아 있다.
  makeJar(path.join(gameDir, 'mods', 'cafeteria-client-1.0.0+1.21.4.jar.disabled'), { id: 'cafeteria' });
  await installer.ensureInstalled(options);
  assert.deepEqual(cafeteriaFiles(gameDir), ['cafeteria-client-1.0.0+1.21.4.jar']);
});

test('Cafeteria 가 아무것도 없으면 켠 채로 넣는다', async (t) => {
  const { gameDir, options } = setup(t);
  await installer.ensureInstalled(options);
  assert.deepEqual(cafeteriaFiles(gameDir), ['cafeteria-client-1.0.0+1.21.4.jar']);
});

test('꺼 둔 파일도 설치된 것으로 본다', async (t) => {
  const { minecraftDir, gameDir, resourcesDir, options, profile } = setup(t);
  const status = async () => {
    const { installed, modInstalled, modDisabled } = await installer.checkStatus({ minecraftDir, profile, resourcesDir });
    return { installed, modInstalled, modDisabled };
  };
  await installer.ensureInstalled(options);
  assert.deepEqual(await status(), { installed: true, modInstalled: true, modDisabled: false });

  const name = 'cafeteria-client-1.0.0+1.21.4.jar';
  await options.modManager.setEnabled(name, false);
  assert.deepEqual(await status(), { installed: true, modInstalled: true, modDisabled: true });

  // 꺼 둔 채 런처가 새 버전으로 바뀌었다: 새 파일은 다음 플레이에 들어가지만 홈이 "설치 필요"로 보이지 않는다.
  fs.renameSync(path.join(gameDir, 'mods', `${name}.disabled`), path.join(gameDir, 'mods', 'cafeteria-client-0.9.0+1.21.4.jar.disabled'));
  assert.deepEqual(await status(), { installed: true, modInstalled: true, modDisabled: true });

  // 켜진 옛 파일만 있으면 지금처럼 새 파일이 들어가야 설치된 것이다.
  await options.modManager.setEnabled('cafeteria-client-0.9.0+1.21.4.jar.disabled', true);
  assert.deepEqual(await status(), { installed: false, modInstalled: false, modDisabled: false });
});

test('mods 폴더를 읽을 수 없으면 설치 전으로 본다', async (t) => {
  const { minecraftDir, gameDir, resourcesDir, profile } = setup(t);
  // 폴더 자리에 파일이 있다. 읽을 권한이 없는 폴더도 같다. 여기서 실패하면 런처의 상태가 통째로 오지 않아 다른 프로필을 고를 수도 없다.
  fs.rmSync(path.join(gameDir, 'mods'), { recursive: true, force: true });
  fs.mkdirSync(gameDir, { recursive: true });
  fs.writeFileSync(path.join(gameDir, 'mods'), '');
  assert.deepEqual(await installer.checkStatus({ minecraftDir, profile, resourcesDir }), { officialLauncherFound: true, installed: false, modInstalled: false, modDisabled: false });
});

test('공식 런처가 없으면 아무것도 설치하지 않고 안내한다', async (t) => {
  const { minecraftDir, gameDir, options } = setup(t, { profileFiles: [] });
  await assert.rejects(installer.ensureInstalled(options), { code: 'NO_OFFICIAL_LAUNCHER' });
  assert.equal(fs.existsSync(path.join(minecraftDir, 'versions')), false);
  assert.deepEqual(fs.readdirSync(path.join(gameDir, 'mods')), ['fabric-api-already-here.jar']);
});

test('읽을 수 없는 프로필 파일은 덮어쓰지 않는다', async (t) => {
  const { minecraftDir, options } = setup(t);
  const file = path.join(minecraftDir, 'launcher_profiles.json');

  for (const broken of ['{ 깨진 json', '[]', 'null', '"text"']) {
    fs.writeFileSync(file, broken);
    await assert.rejects(installer.ensureInstalled(options), { code: 'BAD_PROFILES' });
    assert.equal(fs.readFileSync(file, 'utf8'), broken);
  }
});

test('profiles 항목이 없는 프로필 파일에는 새로 만들어 넣는다', async (t) => {
  const { minecraftDir, options } = setup(t);
  fs.writeFileSync(path.join(minecraftDir, 'launcher_profiles.json'), JSON.stringify({ settings: {} }));
  await installer.ensureInstalled(options);
  assert.deepEqual(Object.keys(readProfiles(minecraftDir).profiles), ['cafeteria-client']);
});

test('Fabric 서버가 엉뚱한 버전 정보를 주면 저장하지 않는다', async (t) => {
  const { minecraftDir, options } = setup(t);
  http.setFetch(fakeFetch({ [FABRIC_PROFILE_URL]: { json: { ...FABRIC_JSON, id: 'something-else' } } }));
  await assert.rejects(installer.ensureInstalled(options), { code: 'BAD_RESPONSE' });
  assert.equal(fs.existsSync(installer.versionJsonPath(minecraftDir, VERSION_ID)), false);
  assert.equal('cafeteria-client' in readProfiles(minecraftDir).profiles, false, '실패하면 프로필도 등록하지 않는다');
});

test('서버에 연결할 수 없으면 안내 오류', async (t) => {
  const { options } = setup(t);
  http.setFetch(async () => {
    throw new Error('getaddrinfo ENOTFOUND');
  });
  await assert.rejects(installer.ensureInstalled(options), { code: 'NETWORK' });
});

test('설치 복구는 Fabric 버전 정보를 새로 받아 덮어쓴다', async (t) => {
  const { minecraftDir, fetch, options } = setup(t);
  await installer.ensureInstalled(options);
  fs.writeFileSync(installer.versionJsonPath(minecraftDir, VERSION_ID), '{ 손상된 파일');
  await installer.ensureInstalled({ ...options, repair: true });
  assert.deepEqual(JSON.parse(fs.readFileSync(installer.versionJsonPath(minecraftDir, VERSION_ID), 'utf8')), FABRIC_JSON);
  assert.equal(fetch.calls.length, 2);
});

test('런처에 모드 파일이 빠져 있으면 안내 오류', async (t) => {
  const { resourcesDir, options } = setup(t);
  fs.rmSync(path.join(resourcesDir, 'mods'), { recursive: true });
  await assert.rejects(installer.ensureInstalled(options), { code: 'NO_BUNDLED_MOD' });
});

test('프로필 제거는 Cafeteria 프로필만 지우고 게임 폴더는 남긴다', async (t) => {
  const { minecraftDir, gameDir, options } = setup(t, { profileFiles: ['launcher_profiles.json', 'launcher_profiles_microsoft_store.json'] });
  await installer.ensureInstalled(options);

  assert.equal(await installer.removeProfile(minecraftDir), true);
  assert.deepEqual(Object.keys(readProfiles(minecraftDir).profiles), ['vanilla']);
  assert.deepEqual(Object.keys(readProfiles(minecraftDir, 'launcher_profiles_microsoft_store.json').profiles), ['vanilla']);
  assert.equal(fs.existsSync(path.join(gameDir, 'mods', 'cafeteria-client-1.0.0+1.21.4.jar')), true);
  assert.equal(await installer.removeProfile(minecraftDir), false, '이미 없으면 false');
});

test('Fabric API 가 꺼져 있거나 없으면 검증된 버전을 실제 서버에서 내려받는다', live, async (t) => {
  const { gameDir, options } = setup(t, { withFabricApi: false });
  makeJar(path.join(gameDir, 'mods', 'fabric-api-old.jar.disabled'), { id: 'fabric-api' });
  // 버전 정보도 실제 Fabric 서버에서 받는다
  http.setFetch((...args) => globalThis.fetch(...args));
  const fractions = [];
  await installer.ensureInstalled({ ...options, onProgress: (progress) => fractions.push(progress.fraction) });

  const file = path.join(gameDir, 'mods', FABRIC_API.fileName);
  assert.equal(fs.statSync(file).size, 2149128);
  const mods = await new ModManager(gameDir).list();
  assert.ok(mods.some((mod) => mod.modId === 'fabric-api' && mod.enabled && mod.builtin));
  assert.ok(fractions.some((fraction) => fraction > 0.4 && fraction < 0.85), '다운로드 진행률이 전달된다');
  const versionJson = JSON.parse(fs.readFileSync(installer.versionJsonPath(options.minecraftDir, VERSION_ID), 'utf8'));
  assert.equal(versionJson.id, VERSION_ID);
  assert.ok(versionJson.libraries.length > 0);
});

// Fabric API 는 고정된 해시로 검증하므로 가짜 응답으로는 받을 수 없다. 위 테스트처럼 실제 서버에서 받는다.
test('ensureMods 는 공식 런처가 없어도 Cafeteria 모드와 Fabric API, 성능 모드를 설치한다', live, async (t) => {
  const root = tempDir(t);
  // .minecraft 폴더와 launcher_profiles.json 은 만들지 않는다.
  const minecraftDir = path.join(root, '.minecraft');
  const gameDir = path.join(root, '.cafeteria');
  const resourcesDir = path.join(root, 'resources');
  const bundledModFileName = 'cafeteria-client-1.0.0+1.21.4.jar';
  makeJar(path.join(resourcesDir, 'mods', bundledModFileName), { id: 'cafeteria', name: 'Cafeteria Client', version: '1.0.0' });
  const modManager = new ModManager(gameDir);
  const profile = { dir: gameDir, minecraft: DEFAULT_MINECRAFT, loader: 'fabric', javaPath: '' };
  assert.equal((await installer.checkStatus({ minecraftDir, profile, resourcesDir })).modInstalled, false);

  const fractions = [];
  await installer.ensureMods({ gameDir, resourcesDir, modManager, minecraft: DEFAULT_MINECRAFT, onProgress: (progress) => fractions.push(progress.fraction) });

  const performance = Object.values(require('../../src/main/performance-mods.json').files[DEFAULT_MINECRAFT]).map((pin) => pin.fileName);
  assert.deepEqual(fs.readdirSync(path.join(gameDir, 'mods')).sort(), [bundledModFileName, FABRIC_API.fileName, ...performance].sort());
  assert.equal(fs.statSync(path.join(gameDir, 'mods', FABRIC_API.fileName)).size, 2149128);
  assert.ok((await modManager.list()).some((mod) => mod.modId === 'fabric-api' && mod.enabled && mod.builtin));
  assert.equal(fractions[fractions.length - 1], 1);
  assert.ok(fractions.every((fraction, index) => fraction >= 0 && fraction <= 1 && (index === 0 || fraction >= fractions[index - 1])), '진행률은 0~1 이고 줄어들지 않는다');
  assert.equal(fs.existsSync(minecraftDir), false);
  const status = await installer.checkStatus({ minecraftDir, profile, resourcesDir });
  assert.equal(status.modInstalled, true);
  assert.equal(status.officialLauncherFound, false);
  assert.equal(status.installed, false);
});

function withJar(root, name) {
  makeJar(path.join(root, 'mods', name), { id: 'cafeteria', name: 'Cafeteria Client', version: '2.0.0' });
}

test('findBundledMod 는 그 버전 jar 만 고른다', async (t) => {
  const resourcesDir = tempDir(t);
  withJar(resourcesDir, 'cafeteria-client-2.0.0+1.21.4.jar');
  withJar(resourcesDir, 'cafeteria-client-2.0.0+26.3.jar');
  withJar(resourcesDir, 'cafeteria-client-2.0.0+26.4.jar');
  withJar(resourcesDir, 'cafeteria-client-2.0.0+26.4.1.jar');
  assert.equal(path.basename(await installer.findBundledMod(resourcesDir, '26.4')), 'cafeteria-client-2.0.0+26.4.jar');
  assert.equal(path.basename(await installer.findBundledMod(resourcesDir, '26.4.1')), 'cafeteria-client-2.0.0+26.4.1.jar');
  assert.equal(path.basename(await installer.findBundledMod(resourcesDir, '26.3')), 'cafeteria-client-2.0.0+26.3.jar');
  assert.equal(path.basename(await installer.findBundledMod(resourcesDir, '1.21.4')), 'cafeteria-client-2.0.0+1.21.4.jar');
  await assert.rejects(installer.findBundledMod(resourcesDir, '1.20.1'), { code: 'NO_BUNDLED_MOD' });
  withJar(resourcesDir, 'cafeteria-client-2.0.0+1.20.1.jar');
  assert.equal(path.basename(await installer.findBundledMod(resourcesDir, '1.20.1')), 'cafeteria-client-2.0.0+1.20.1.jar');
});

test('Cafeteria 가 없는 버전이면 mods 의 cafeteria-client 파일을 지우고 Fabric API 만 넣는다', live, async (t) => {
  // 지금은 Cafeteria 가 없는 버전이 없어서, 1.20.1 의 표를 잠시 false 로 바꿔 그 갈래를 확인한다.
  VERSIONS['1.20.1'].cafeteria = false;
  t.after(() => { VERSIONS['1.20.1'].cafeteria = true; });
  const root = tempDir(t);
  const gameDir = path.join(root, '한글 폴더', '.cafeteria');
  const resourcesDir = path.join(root, 'resources');
  const api = VERSIONS['1.20.1'].fabricApi;
  withJar(resourcesDir, 'cafeteria-client-2.0.0+1.21.4.jar');
  makeJar(path.join(gameDir, 'mods', 'cafeteria-client-1.0.0+1.21.4.jar'), { id: 'cafeteria' });
  makeJar(path.join(gameDir, 'mods', 'cafeteria-client-1.0.0+1.21.4.jar.disabled'), { id: 'cafeteria' });
  makeJar(path.join(gameDir, 'mods', 'sodium.jar'), { id: 'sodium' });
  await installer.ensureMods({ gameDir, resourcesDir, modManager: new ModManager(gameDir, { cafeteria: false }), minecraft: '1.20.1', deps: DEPS });
  assert.deepEqual(fs.readdirSync(path.join(gameDir, 'mods')).sort(), ['sodium.jar', api.fileName].sort());
});

test('resources 에 다섯 jar 가 있으면 프로필에는 그 버전 jar 만 남는다', live, async (t) => {
  for (const [minecraft, other] of [['1.21.4', '26.3'], ['26.3', '1.21.4'], ['26.4', '26.4.1'], ['26.4.1', '26.4'], ['1.20.1', '1.21.4']]) {
    const root = tempDir(t);
    const gameDir = path.join(root, '한글 폴더', '.cafeteria');
    const resourcesDir = path.join(root, 'resources');
    withJar(resourcesDir, 'cafeteria-client-2.0.0+1.21.4.jar');
    withJar(resourcesDir, 'cafeteria-client-2.0.0+26.3.jar');
    withJar(resourcesDir, 'cafeteria-client-2.0.0+26.4.jar');
    withJar(resourcesDir, 'cafeteria-client-2.0.0+26.4.1.jar');
    withJar(resourcesDir, 'cafeteria-client-2.0.0+1.20.1.jar');
    makeJar(path.join(gameDir, 'mods', `cafeteria-client-2.0.0+${other}.jar`), { id: 'cafeteria' });
    makeJar(path.join(gameDir, 'mods', 'sodium.jar'), { id: 'sodium' });
    await installer.ensureMods({ gameDir, resourcesDir, modManager: new ModManager(gameDir), minecraft, deps: DEPS });
    const names = fs.readdirSync(path.join(gameDir, 'mods'));
    assert.ok(names.includes(`cafeteria-client-2.0.0+${minecraft}.jar`));
    assert.equal(names.some((name) => name.endsWith(`+${other}.jar`)), false, '다른 버전 jar 는 지워진다');
    assert.ok(names.includes('sodium.jar'));
  }
});

test('공식 런처 프로필의 lastVersionId 와 gameDir 이 프로필을 따른다', async (t) => {
  for (const [minecraft, loader, expected] of [['1.20.1', 'vanilla', '1.20.1'], ['26.3', 'fabric', 'fabric-loader-0.20.1-26.3']]) {
    const { minecraftDir, resourcesDir } = setup(t);
    const dir = path.join(tempDir(t), '한글 폴더', 'p');
    const id = versionId(minecraft, loader);
    http.setFetch(fakeFetch({ [fabricProfileUrl('26.3')]: { json: { id, inheritsFrom: '26.3', libraries: [] } } }));
    withJar(resourcesDir, 'cafeteria-client-2.0.0+26.3.jar');
    makeJar(path.join(dir, 'mods', 'fabric-api-x.jar'), { id: 'fabric-api' });
    const profile = { dir, minecraft, loader, javaPath: '' };
    await installer.ensureInstalled({ minecraftDir, profile, resourcesDir, launchOptions: LAUNCH, modManager: new ModManager(dir, { cafeteria: false }), deps: DEPS });
    const written = readProfiles(minecraftDir).profiles['cafeteria-client'];
    assert.equal(written.lastVersionId, expected);
    assert.equal(written.gameDir, dir);
  }
});

test('바닐라 프로필은 versions 에 Fabric 정보를 쓰지 않는다', async (t) => {
  const { minecraftDir, resourcesDir } = setup(t);
  const dir = path.join(tempDir(t), 'v');
  const fetch = fakeFetch({});
  http.setFetch(fetch);
  const profile = { dir, minecraft: '1.20.1', loader: 'vanilla', javaPath: '' };
  await installer.ensureInstalled({ minecraftDir, profile, resourcesDir, launchOptions: LAUNCH, modManager: new ModManager(dir, { cafeteria: false }), deps: DEPS });
  assert.equal(fs.existsSync(path.join(minecraftDir, 'versions')), false);
  assert.equal(fetch.calls.length, 0);
  assert.equal(fs.existsSync(path.join(dir, 'mods')), false);
});

test('prepareLoaderSwitch 는 로더에 따라 보관하거나 되살린다', async (t) => {
  const dir = tempDir(t);
  fs.writeFileSync(path.join(dir, 'options.txt'), 'key_key.jump:key.keyboard.k\nfov:0.5\n');
  await installer.prepareLoaderSwitch({ gameDir: dir, loader: 'vanilla' });
  assert.equal(fs.existsSync(path.join(dir, 'cafeteria-options-keep.txt')), true);
  await installer.prepareLoaderSwitch({ gameDir: dir, loader: 'fabric' });
  assert.equal(fs.existsSync(path.join(dir, 'cafeteria-options-keep.txt')), false);
});

test('프로필 Java 경로가 문자열이 아니면 공식 런처 프로필에 javaDir 를 넣지 않는다', async (t) => {
  const { minecraftDir, options, profile } = setup(t);
  await installer.ensureInstalled({ ...options, profile: { ...profile, javaPath: 42 } });
  assert.equal('javaDir' in readProfiles(minecraftDir).profiles['cafeteria-client'], false);
});

const OPTIFINE_ID = '1.21.4-OptiFine_HD_U_J3';
const OPTIFINE_LIBRARY = ['optifine', 'OptiFine', '1.21.4_HD_U_J3', 'OptiFine-1.21.4_HD_U_J3.jar'];
const LAUNCHWRAPPER_LIBRARY = ['optifine', 'launchwrapper-of', '2.3', 'launchwrapper-of-2.3.jar'];
/** 가짜 게임 파일 받기가 돌려주는 바닐라 버전 정보. time 과 releaseTime 을 다르게 두어 서로 바뀌지 않았는지도 본다. */
const PARENT_JSON = { id: '1.21.4', time: '2024-12-03T10:20:52+00:00', releaseTime: '2024-12-03T10:12:57+00:00' };

/**
 * 옵티파인 프로필의 공식 런처 방식 설치. 게임 파일 받기와 옵티파인 준비는 가짜다
 * (가짜 옵티파인 준비가 런처 데이터 폴더의 libraries 에 라이브러리 둘을 쓴다). 옵티파인 파일은 받아 둔 것으로 친다.
 */
function optiFineSetup(t) {
  const env = setup(t);
  const dataDir = path.join(tempDir(t), '한글 폴더', 'data');
  const dir = path.join(tempDir(t), '한글 폴더', '1.21.4-optifine');
  const layout = {
    librariesDir: path.join(dataDir, 'libraries'),
    clientJar: path.join(dataDir, 'versions', '1.21.4', '1.21.4.jar'),
    javaPath: path.join(dataDir, 'runtime', 'java-runtime-delta-21.0.7', 'bin', 'javaw.exe'),
  };
  const calls = [];
  const deps = {
    ensureGameFiles: async (options) => {
      calls.push(['files', options]);
      return { versionJson: PARENT_JSON, layout };
    },
    ensureOptiFine: async (options) => {
      calls.push(['optifine', options]);

      for (const [parts, content] of [[OPTIFINE_LIBRARY, 'patched optifine'], [LAUNCHWRAPPER_LIBRARY, 'launchwrapper']]) {
        const file = path.join(options.layout.librariesDir, ...parts);
        fs.mkdirSync(path.dirname(file), { recursive: true });
        fs.writeFileSync(file, content);
      }
    },
    optiFineReceived: async (directory, minecraft) => {
      calls.push(['received', directory, minecraft]);
      return true;
    },
  };
  const profile = { dir, minecraft: '1.21.4', loader: 'optifine', javaPath: '' };
  const options = { minecraftDir: env.minecraftDir, dataDir, profile, resourcesDir: env.resourcesDir, launchOptions: LAUNCH, modManager: new ModManager(dir, { cafeteria: false }), deps };
  return { ...env, dataDir, dir, layout, calls, deps, profile, options };
}

test('공식 런처 방식의 옵티파인: 런처 데이터 폴더에서 만든 라이브러리 둘을 공식 런처로 복사하고 버전 정보와 lastVersionId 를 쓴다', async (t) => {
  const { minecraftDir, dataDir, dir, layout, calls, fetch, options } = optiFineSetup(t);
  const messages = [];
  await installer.ensureInstalled({ ...options, onProgress: (progress) => messages.push(progress) });

  assert.deepEqual(calls.map(([name]) => name), ['files', 'optifine']);
  const [[, files], [, prepared]] = calls;
  assert.equal(files.dataDir, dataDir);
  assert.equal(files.seedDir, minecraftDir, '공식 런처 폴더에 있는 게임 파일은 복사해 온다');
  assert.equal(files.repair, false);
  assert.equal(files.pins.optifine.build, 'HD_U_J3');
  assert.equal(files.pins.minecraftVersion, '1.21.4');
  assert.equal(prepared.dataDir, dataDir);
  assert.equal(prepared.pins, files.pins);
  assert.equal(prepared.layout, layout);
  assert.equal(prepared.repair, false);

  assert.deepEqual(JSON.parse(fs.readFileSync(installer.versionJsonPath(minecraftDir, OPTIFINE_ID), 'utf8')), {
    id: OPTIFINE_ID,
    inheritsFrom: '1.21.4',
    time: '2024-12-03T10:20:52+00:00',
    releaseTime: '2024-12-03T10:12:57+00:00',
    type: 'release',
    mainClass: 'net.minecraft.launchwrapper.Launch',
    arguments: { game: ['--tweakClass', 'optifine.OptiFineTweaker'] },
    libraries: [{ name: 'optifine:OptiFine:1.21.4_HD_U_J3' }, { name: 'optifine:launchwrapper-of:2.3' }],
  });
  assert.equal(fs.readFileSync(path.join(minecraftDir, 'libraries', ...OPTIFINE_LIBRARY), 'utf8'), 'patched optifine');
  assert.equal(fs.readFileSync(path.join(minecraftDir, 'libraries', ...LAUNCHWRAPPER_LIBRARY), 'utf8'), 'launchwrapper');

  const written = readProfiles(minecraftDir).profiles['cafeteria-client'];
  assert.equal(written.lastVersionId, OPTIFINE_ID);
  assert.equal(written.gameDir, dir);
  assert.equal(fetch.calls.length, 0, 'Fabric 정보를 받지 않는다');
  assert.equal(fs.existsSync(path.join(dir, 'mods')), false, '모드를 넣지 않는다');
  assert.equal(messages.at(-1).fraction, 1);
  assert.ok(messages.every((progress, index) => index === 0 || progress.fraction >= messages[index - 1].fraction), '진행률은 줄어들지 않는다');
});

test('공식 런처 방식의 옵티파인 설치 복구는 게임 파일과 옵티파인 라이브러리를 모두 다시 확인한다 (repair 를 넘긴다)', async (t) => {
  const { calls, options } = optiFineSetup(t);
  await installer.ensureInstalled({ ...options, repair: true });
  assert.deepEqual(calls.map(([name, value]) => [name, value.repair]), [['files', true], ['optifine', true]]);
});

test('공식 런처의 libraries 에 다른 파일이 있으면 런처 데이터 폴더의 것으로 바꾸고 임시 파일을 남기지 않는다', async (t) => {
  const { minecraftDir, options } = optiFineSetup(t);
  const stale = path.join(minecraftDir, 'libraries', ...LAUNCHWRAPPER_LIBRARY);
  fs.mkdirSync(path.dirname(stale), { recursive: true });
  fs.writeFileSync(stale, '예전에 받은 다른 파일');

  await installer.ensureInstalled(options);
  assert.equal(fs.readFileSync(stale, 'utf8'), 'launchwrapper');
  assert.deepEqual(fs.readdirSync(path.dirname(stale)), ['launchwrapper-of-2.3.jar']);
  assert.deepEqual(fs.readdirSync(path.join(minecraftDir, 'libraries', ...OPTIFINE_LIBRARY.slice(0, -1))), ['OptiFine-1.21.4_HD_U_J3.jar']);
});

test('공식 런처 방식의 옵티파인 설치 복구에서 라이브러리를 복사하지 못하면 설치 복구를 누르라고 하지 않고 게임을 끄라고 한다', async (t) => {
  const { minecraftDir, options } = optiFineSetup(t);
  // 공식 런처의 libraries 에서 바꿀 파일 자리를 비울 수 없다 (켜져 있는 게임이 잡고 있을 때처럼 이름 바꾸기가 실패한다).
  const blocked = path.join(minecraftDir, 'libraries', ...LAUNCHWRAPPER_LIBRARY);
  fs.mkdirSync(path.join(blocked, '잡힌 파일'), { recursive: true });

  const repairError = await installer.ensureInstalled({ ...options, repair: true }).catch((caught) => caught);
  assert.equal(repairError.code, 'OPTIFINE_PATCH_FAILED');
  assert.equal(repairError.details.step, 'copy');
  assert.equal(repairError.message, '옵티파인을 설치하지 못했습니다. 켜져 있는 Minecraft 를 모두 끄고 다시 시도해 주세요.');

  // 플레이할 때의 실패는 예전처럼 설치 복구를 안내한다.
  const playError = await installer.ensureInstalled(options).catch((caught) => caught);
  assert.equal(playError.code, 'OPTIFINE_PATCH_FAILED');
  assert.equal(playError.message, '옵티파인을 설치하지 못했습니다. 잠시 뒤 다시 시도하고, 계속 실패하면 설치 복구를 눌러 주세요.');
});

test('옵티파인 프로필도 공식 런처가 없으면 게임 파일을 받지 않고 안내한다', async (t) => {
  const { calls, options } = optiFineSetup(t);
  fs.rmSync(path.join(options.minecraftDir, 'launcher_profiles.json'));
  await assert.rejects(installer.ensureInstalled(options), { code: 'NO_OFFICIAL_LAUNCHER' });
  assert.deepEqual(calls, []);
});

test('옵티파인 프로필은 받아 둔 옵티파인 파일이 맞고 공식 런처에 버전 정보가 있어야 설치된 것으로 본다', async (t) => {
  const { minecraftDir, resourcesDir, dataDir, calls, deps, profile, options } = optiFineSetup(t);
  assert.deepEqual(await installer.checkStatus({ minecraftDir, dataDir, profile, resourcesDir, deps }), { officialLauncherFound: true, installed: false, modInstalled: true, modDisabled: false });
  // 받아 둔 파일은 그 프로필의 버전 것 하나만 확인한다 (상태를 물을 때마다 7MB 쯤을 읽으므로).
  assert.deepEqual(calls.filter(([name]) => name === 'received'), [['received', dataDir, '1.21.4']]);

  await installer.ensureInstalled(options);
  assert.deepEqual(await installer.checkStatus({ minecraftDir, dataDir, profile, resourcesDir, deps }), { officialLauncherFound: true, installed: true, modInstalled: true, modDisabled: false });

  // 받아 둔 파일이 없어지면 (바로 실행도 modInstalled 를 본다) 설치 전으로 보인다.
  const missing = { ...deps, optiFineReceived: async () => false };
  assert.deepEqual(await installer.checkStatus({ minecraftDir, dataDir, profile, resourcesDir, deps: missing }), { officialLauncherFound: true, installed: false, modInstalled: false, modDisabled: false });

  // 공식 런처의 옵티파인 버전 정보가 없어져도 설치 전으로 보인다 (받아 둔 파일은 그대로).
  fs.rmSync(installer.versionJsonPath(minecraftDir, OPTIFINE_ID));
  assert.deepEqual(await installer.checkStatus({ minecraftDir, dataDir, profile, resourcesDir, deps }), { officialLauncherFound: true, installed: false, modInstalled: true, modDisabled: false });
});

test('prepareLoaderSwitch: 옵티파인은 바닐라처럼 켜기 전에 조작키를 보관하고, Fabric 으로 켜기 전에 되살린다', async (t) => {
  const dir = tempDir(t);
  fs.writeFileSync(path.join(dir, 'options.txt'), 'key_key.jump:key.keyboard.k\nfov:0.5\n');
  await installer.prepareLoaderSwitch({ gameDir: dir, loader: 'optifine' });
  assert.equal(fs.readFileSync(path.join(dir, 'cafeteria-options-keep.txt'), 'utf8'), 'key_key.jump:key.keyboard.k\n');

  // 옵티파인이 모르는 키를 지웠다고 치고 Fabric 으로 켠다.
  fs.writeFileSync(path.join(dir, 'options.txt'), 'fov:0.5\n');
  await installer.prepareLoaderSwitch({ gameDir: dir, loader: 'fabric' });
  assert.equal(fs.readFileSync(path.join(dir, 'options.txt'), 'utf8'), 'fov:0.5\nkey_key.jump:key.keyboard.k\n');
  assert.equal(fs.existsSync(path.join(dir, 'cafeteria-options-keep.txt')), false);
});

test('공식 런처에 옵티파인 버전 정보를 쓰지 못하면 OPTIFINE_PATCH_FAILED 이고 오류에 경로가 없다', async (t) => {
  const { minecraftDir, options } = optiFineSetup(t);
  // 버전 정보 파일 자리에 폴더가 있으면 임시 파일의 이름을 바꾸지 못한다.
  fs.mkdirSync(installer.versionJsonPath(minecraftDir, OPTIFINE_ID), { recursive: true });

  const error = await installer.ensureInstalled(options).catch((caught) => caught);
  assert.equal(error.code, 'OPTIFINE_PATCH_FAILED');
  assert.equal(error.details.step, 'versionJson');
  const shown = `${error.message} ${JSON.stringify(error.details)}`;
  assert.ok(!shown.includes(path.basename(path.dirname(minecraftDir))) && !shown.includes('.minecraft'), shown);
  assert.equal(readProfiles(minecraftDir).profiles['cafeteria-client'], undefined, '공식 런처 항목을 쓰지 않는다');
});

test('Cafeteria 가 없는 버전의 Fabric 프로필은 모드를 준비할 때 "Cafeteria 모드를 설치하는 중..." 이라고 하지 않는다', async (t) => {
  // 지금은 Cafeteria 가 없는 버전이 없어서, 1.20.1 의 표를 잠시 false 로 바꿔 그 갈래를 확인한다.
  VERSIONS['1.20.1'].cafeteria = false;
  t.after(() => { VERSIONS['1.20.1'].cafeteria = true; });

  for (const [minecraft, expected] of [['1.21.4', 'Cafeteria 모드를 설치하는 중...'], ['26.3', 'Cafeteria 모드를 설치하는 중...'], ['1.20.1', '모드를 준비하는 중...']]) {
    const { resourcesDir } = setup(t);
    withJar(resourcesDir, 'cafeteria-client-2.0.0+26.3.jar');
    withJar(resourcesDir, 'cafeteria-client-2.0.0+1.21.4.jar');
    const dir = path.join(tempDir(t), 'p');
    makeJar(path.join(dir, 'mods', 'fabric-api-x.jar'), { id: 'fabric-api' });
    const messages = [];

    await installer.ensureMods({ gameDir: dir, resourcesDir, modManager: new ModManager(dir), minecraft, onProgress: ({ message }) => messages.push(message), deps: DEPS });

    assert.equal(messages[0], expected, minecraft);

    if (minecraft === '1.20.1') {
      assert.ok(messages.every((message) => !message.includes('Cafeteria')), `${minecraft}: ${messages.join(', ')}`);
    }
  }
});

/** 1.x 런처가 공식 런처에 넣은 Cafeteria 프로필 (gameDir 이 옛 게임 폴더). */
function legacyEntry(gameDir) {
  return {
    name: 'Cafeteria',
    type: 'custom',
    created: '2026-01-01T00:00:00.000Z',
    lastUsed: '2026-01-02T00:00:00.000Z',
    icon: 'Furnace',
    lastVersionId: VERSION_ID,
    gameDir,
    javaArgs: '-Xmx4G',
  };
}

function writeEntry(minecraftDir, name, entry) {
  const json = readProfiles(minecraftDir, name);
  json.profiles['cafeteria-client'] = entry;
  fs.writeFileSync(path.join(minecraftDir, name), JSON.stringify(json, null, 2));
}

test('repointProfile: 공식 런처의 Cafeteria 프로필이 옛 게임 폴더를 가리키면 gameDir 만 새 폴더로 바꾸고, 프로필이 없거나 다른 폴더를 가리키면 그대로 둔다', async (t) => {
  const { minecraftDir } = setup(t, { profileFiles: ['launcher_profiles.json', 'launcher_profiles_microsoft_store.json'] });
  const oldDir = path.join(tempDir(t), '옛 폴더', '.cafeteria');
  const newDir = path.join(oldDir, 'profiles', '1.21.4-fabric');
  writeEntry(minecraftDir, 'launcher_profiles.json', legacyEntry(oldDir));
  const before = readProfiles(minecraftDir);
  const storeFile = path.join(minecraftDir, 'launcher_profiles_microsoft_store.json');
  const storeText = fs.readFileSync(storeFile, 'utf8');
  const logs = [];
  const log = { warn: (line) => logs.push(line) };

  assert.equal(await installer.repointProfile(minecraftDir, oldDir, newDir, log), true);

  const after = readProfiles(minecraftDir);
  assert.deepEqual(after, { ...before, profiles: { ...before.profiles, 'cafeteria-client': { ...legacyEntry(oldDir), gameDir: newDir } } });
  assert.equal(fs.readFileSync(storeFile, 'utf8'), storeText, 'Cafeteria 프로필이 없는 파일에는 새로 넣지 않는다');
  assert.deepEqual(logs, []);

  // 옛 폴더가 아닌 곳(사용자가 공식 런처에서 바꿈)을 가리키면 그대로 둔다.
  const elsewhere = legacyEntry(path.join(tempDir(t), '다른 폴더'));
  writeEntry(minecraftDir, 'launcher_profiles.json', elsewhere);
  const elsewhereText = fs.readFileSync(path.join(minecraftDir, 'launcher_profiles.json'), 'utf8');
  assert.equal(await installer.repointProfile(minecraftDir, oldDir, newDir, log), false);
  assert.equal(fs.readFileSync(path.join(minecraftDir, 'launcher_profiles.json'), 'utf8'), elsewhereText);

  // 공식 런처가 없으면 아무것도 하지 않는다.
  assert.equal(await installer.repointProfile(path.join(tempDir(t), '.minecraft'), oldDir, newDir, log), false);
  assert.deepEqual(logs, []);
});

test('repointProfile: 프로필 파일을 쓰거나 읽지 못하면 경로 없이 로그만 남기고 다음 파일로 넘어간다', async (t) => {
  const { minecraftDir } = setup(t, { profileFiles: ['launcher_profiles.json', 'launcher_profiles_microsoft_store.json'] });
  const oldDir = path.join(tempDir(t), '옛 폴더', '.cafeteria');
  const newDir = path.join(oldDir, 'profiles', '1.21.4-fabric');
  const mainFile = path.join(minecraftDir, 'launcher_profiles.json');
  const storeFile = path.join(minecraftDir, 'launcher_profiles_microsoft_store.json');
  writeEntry(minecraftDir, 'launcher_profiles.json', legacyEntry(oldDir));
  writeEntry(minecraftDir, 'launcher_profiles_microsoft_store.json', legacyEntry(oldDir));
  const mainText = fs.readFileSync(mainFile, 'utf8');
  // 임시 파일 자리에 폴더가 있으면 쓰지 못한다 (writeFileAtomic 이 쓰는 이름).
  fs.mkdirSync(`${mainFile}.${process.pid}.tmp`);
  const logs = [];
  const log = { warn: (line) => logs.push(line) };

  assert.equal(await installer.repointProfile(minecraftDir, oldDir, newDir, log), true);

  assert.equal(fs.readFileSync(mainFile, 'utf8'), mainText);
  assert.equal(readProfiles(minecraftDir, 'launcher_profiles_microsoft_store.json').profiles['cafeteria-client'].gameDir, newDir);
  assert.equal(logs.length, 1, logs.join('\n'));

  // 읽을 수 없는 파일(깨진 JSON)도 건드리지 않고 넘어간다.
  fs.rmSync(`${mainFile}.${process.pid}.tmp`, { recursive: true });
  fs.writeFileSync(mainFile, '{ 깨진');
  writeEntry(minecraftDir, 'launcher_profiles_microsoft_store.json', legacyEntry(oldDir));
  assert.equal(await installer.repointProfile(minecraftDir, oldDir, newDir, log), true);
  assert.equal(fs.readFileSync(mainFile, 'utf8'), '{ 깨진');
  assert.equal(logs.length, 2, logs.join('\n'));

  for (const line of logs) {
    assert.ok(![minecraftDir, oldDir, newDir].some((dir) => line.includes(dir)), line);
  }
});
