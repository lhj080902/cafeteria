'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { afterEach, test } = require('node:test');
const { DEFAULT_MINECRAFT, VERSIONS } = require('../../src/main/constants');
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
  const options = { minecraftDir, profile, resourcesDir, launchOptions: LAUNCH, modManager: new ModManager(gameDir) };
  return { minecraftDir, gameDir, resourcesDir, fetch, options, profile };
}

function readProfiles(minecraftDir, name = 'launcher_profiles.json') {
  return JSON.parse(fs.readFileSync(path.join(minecraftDir, name), 'utf8'));
}

test('처음 설치: Fabric 버전 정보, 모드, 프로필이 모두 준비된다', async (t) => {
  const { minecraftDir, gameDir, resourcesDir, options, profile } = setup(t);
  assert.deepEqual(await installer.checkStatus({ minecraftDir, profile, resourcesDir }), { officialLauncherFound: true, installed: false, modInstalled: false });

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

  assert.deepEqual(await installer.checkStatus({ minecraftDir, profile, resourcesDir }), { officialLauncherFound: true, installed: true, modInstalled: true });
  assert.equal(messages.at(-1).fraction, 1);
  assert.ok(messages.every((progress, index) => index === 0 || progress.fraction >= messages[index - 1].fraction), '진행률은 줄어들지 않는다');
  // 모드 설치를 ensureMods 로 떼어 낸 뒤에도 화면에 알리는 문구와 구간은 그대로여야 한다
  assert.deepEqual(
    messages.map(({ message, fraction }) => [message, fraction]),
    [
      ['Fabric 로더 정보를 준비하는 중...', 0.05],
      ['Cafeteria 모드를 설치하는 중...', 0.25],
      ['Fabric API를 확인하는 중...', 0.4],
      ['공식 런처에 Cafeteria 프로필을 등록하는 중...', 0.9],
      ['준비 완료', 1],
    ],
  );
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
test('ensureMods 는 공식 런처가 없어도 Cafeteria 모드와 Fabric API 를 설치한다', live, async (t) => {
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

  assert.deepEqual(fs.readdirSync(path.join(gameDir, 'mods')).sort(), [bundledModFileName, FABRIC_API.fileName].sort());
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
  assert.equal(path.basename(await installer.findBundledMod(resourcesDir, '26.3')), 'cafeteria-client-2.0.0+26.3.jar');
  assert.equal(path.basename(await installer.findBundledMod(resourcesDir, '1.21.4')), 'cafeteria-client-2.0.0+1.21.4.jar');
  await assert.rejects(installer.findBundledMod(resourcesDir, '1.20.1'), { code: 'NO_BUNDLED_MOD' });
});

test('Cafeteria 가 없는 버전이면 mods 의 cafeteria-client 파일을 지우고 Fabric API 만 넣는다', live, async (t) => {
  const root = tempDir(t);
  const gameDir = path.join(root, '한글 폴더', '.cafeteria');
  const resourcesDir = path.join(root, 'resources');
  const api = VERSIONS['26.3'].fabricApi;
  withJar(resourcesDir, 'cafeteria-client-2.0.0+26.3.jar');
  makeJar(path.join(gameDir, 'mods', 'cafeteria-client-1.0.0+1.21.4.jar'), { id: 'cafeteria' });
  makeJar(path.join(gameDir, 'mods', 'cafeteria-client-1.0.0+1.21.4.jar.disabled'), { id: 'cafeteria' });
  makeJar(path.join(gameDir, 'mods', 'sodium.jar'), { id: 'sodium' });
  await installer.ensureMods({ gameDir, resourcesDir, modManager: new ModManager(gameDir, { cafeteria: false }), minecraft: '26.3' });
  assert.deepEqual(fs.readdirSync(path.join(gameDir, 'mods')).sort(), ['sodium.jar', api.fileName].sort());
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
    await installer.ensureInstalled({ minecraftDir, profile, resourcesDir, launchOptions: LAUNCH, modManager: new ModManager(dir, { cafeteria: false }) });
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
  await installer.ensureInstalled({ minecraftDir, profile, resourcesDir, launchOptions: LAUNCH, modManager: new ModManager(dir, { cafeteria: false }) });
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
