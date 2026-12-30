'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { afterEach, test } = require('node:test');
const { DOWNLOAD_HOSTS, LOADER_VERSION, SUPPORTED_MINECRAFT, VERSIONS } = require('../../src/main/constants');
const http = require('../../src/main/http');
const { ModMetadataCache, versionMeets } = require('../../src/main/mod-metadata');
const { ModManager } = require('../../src/main/mods');
const { ensurePerformanceMods, followNeeds } = require('../../src/main/performance-mods');
const { mods: MODS, files: FILES } = require('../../src/main/performance-mods.json');
const { live, makeJar, tempDir } = require('./helpers');

const MINECRAFT = '1.21.4';
const PINS = FILES[MINECRAFT];
/** 그 버전에 넣는 성능 모드의 이름 (Indium 은 1.20.1 에만 있다) */
const titlesOf = (minecraft) => Object.keys(FILES[minecraft]).map((modId) => MODS[modId].title);
const TITLES = titlesOf(MINECRAFT);
const NOTHING = { added: [], failed: [], off: [], on: [] };
/** 가짜로 받는 파일에 적는 버전과 breaks (적지 않은 모드는 1.0.0) */
const METADATA = {
  '1.20.1': { sodium: { version: '0.5.13+mc1.20.1' }, indium: { version: '1.0.36+mc1.20.1', depends: { minecraft: '1.20.1', sodium: '~0.5.11' } } },
  '1.21.4': { sodium: { version: '0.6.13+mc1.21.4', provides: ['indium'], breaks: { canvas: '*', iris: '<1.8.7' } } },
};

afterEach(() => http.setFetch((...args) => globalThis.fetch(...args)));

/** 빈 프로필과, 고정한 주소의 파일을 그 모드의 가짜 jar 로 만들어 주는 받기 함수. broken 에 넣은 모드 id 는 받다가 실패한다. */
function setup(t, minecraft = MINECRAFT) {
  const manager = new ModManager(tempDir(t), { trash: async (file) => fs.rmSync(file) });
  const broken = new Set();
  const downloads = [];
  const download = async (url, destination, { allowedHosts, hashes, onProgress }) => {
    const [modId, pin] = Object.entries(FILES[minecraft]).find(([, candidate]) => candidate.url === url);
    downloads.push(modId);
    assert.deepEqual([allowedHosts, hashes], [DOWNLOAD_HOSTS, { sha1: pin.sha1, sha512: pin.sha512 }]);
    onProgress(pin.size / 2, pin.size);

    if (broken.has(modId)) {
      throw new Error('받지 못함');
    }

    makeJar(destination, { id: modId, name: MODS[modId].title, version: '1.0.0', ...METADATA[minecraft][modId] });
    onProgress(pin.size, pin.size);
  };

  return {
    manager,
    broken,
    downloads,
    names: () => (fs.existsSync(manager.modsDir) ? fs.readdirSync(manager.modsDir).sort() : []),
    put: (fileName, metadata) => makeJar(path.join(manager.modsDir, fileName), metadata),
    ensure: (options) => ensurePerformanceMods({ modManager: manager, minecraft, download, ...options }),
    find: async (modId) => (await manager.list()).filter((mod) => mod.modId === modId),
  };
}

const pinned = (...off) => Object.entries(PINS).map(([modId, pin]) => pin.fileName + (off.includes(modId) ? '.disabled' : '')).sort();

test('처음에는 모두 받아 켜고, 다음부터는 받지 않는다', async (t) => {
  const { manager, downloads, names, ensure } = setup(t);
  const ratios = [];
  assert.deepEqual(await ensure({ onProgress: (ratio) => ratios.push(ratio) }), { ...NOTHING, added: TITLES });
  assert.deepEqual(names(), pinned());
  assert.ok(ratios.every((ratio, index) => ratio <= 1 && (index === 0 || ratio >= ratios[index - 1])), JSON.stringify(ratios));
  assert.equal(ratios.at(-1), 1);

  const sodium = (await manager.list()).find((mod) => mod.modId === 'sodium');
  assert.deepEqual([sodium.source, sodium.enabled, sodium.performance], ['performance', true, { modId: 'sodium', does: MODS.sodium.does, clash: null, needs: null, requiredBy: null }]);
  assert.ok((await manager.installedProjects('modrinth')).has(MODS.sodium.projectId), '모드 찾기에서 설치된 것으로 보인다');

  downloads.length = 0;
  assert.deepEqual(await ensure({ onProgress: () => assert.fail('받을 것이 없으면 진행을 알리지 않는다') }), NOTHING);
  assert.deepEqual(downloads, []);
});

test('목록에서는 기본 모드 다음, 추가한 모드 앞에 온다', async (t) => {
  const { manager, put, ensure } = setup(t);
  put('a.jar', { id: 'a', name: 'AAA' });
  put('fabric-api.jar', { id: 'fabric-api', name: 'Fabric API' });
  await ensure();
  assert.deepEqual((await manager.list()).map((mod) => mod.name), ['Fabric API', ...[...TITLES].sort((a, b) => a.localeCompare(b, 'ko')), 'AAA']);
});

test('켜고 끌 수 있고 삭제할 수 없으며, 꺼 두면 꺼진 채 남는다', async (t) => {
  const { manager, downloads, names, ensure } = setup(t);
  await ensure();
  await assert.rejects(manager.remove(PINS.sodium.fileName), { code: 'PERFORMANCE_MOD' });
  const { changed } = await manager.setEnabledMany([PINS.sodium.fileName, PINS.lithium.fileName], false);
  assert.equal(changed.length, 2, '한꺼번에 끄기에도 든다');
  await assert.rejects(manager.remove(`${PINS.sodium.fileName}.disabled`), { code: 'PERFORMANCE_MOD' });

  downloads.length = 0;
  assert.deepEqual(await ensure(), NOTHING);
  assert.deepEqual(names(), pinned('sodium', 'lithium'));
  assert.deepEqual(downloads, []);
});

test('고정한 판이 바뀌면 예전 파일을 지우고 새 파일로 바꾸되, 켜고 꺼 둔 것은 그대로다', async (t) => {
  const { manager, put, names, ensure } = setup(t);
  await ensure();

  // 예전 런처가 넣은 것처럼 이름이 다른 파일로 바꿔 둔다: Sodium 은 켜진 채, Lithium 은 꺼진 채.
  for (const [modId, old] of [['sodium', 'sodium-old.jar'], ['lithium', 'lithium-old.jar.disabled']]) {
    fs.renameSync(path.join(manager.modsDir, PINS[modId].fileName), path.join(manager.modsDir, old));
    await manager.record(old, { source: 'performance', modId });
    await manager.forget(PINS[modId].fileName);
  }

  put('mine.jar', { id: 'mine', name: '내 모드' });
  assert.deepEqual(await ensure(), NOTHING, '새 판으로 바꾼 것은 설치했다고 알리지 않는다');
  assert.deepEqual(names(), [...pinned('lithium'), 'mine.jar'].sort());
  assert.deepEqual(Object.keys((await manager.readIndex()).files).sort(), Object.values(PINS).map((pin) => pin.fileName).sort());
});

test('새 판을 받지 못하면 예전 판을 그대로 쓰고, 나머지는 넣는다', async (t) => {
  const { manager, broken, put, names, ensure } = setup(t);
  put('sodium-old.jar', { id: 'sodium', name: 'Sodium' });
  await manager.record('sodium-old.jar', { source: 'performance', modId: 'sodium' });
  broken.add('sodium').add('lithium');
  assert.deepEqual(await ensure(), { ...NOTHING, failed: ['Sodium', 'Lithium'], added: TITLES.filter((title) => !['Sodium', 'Lithium'].includes(title)) });
  assert.ok(names().includes('sodium-old.jar'));
  assert.equal(names().includes(PINS.lithium.fileName), false);

  broken.clear();
  assert.deepEqual(await ensure(), { ...NOTHING, added: ['Lithium'] });
  assert.deepEqual(names(), pinned());
});

test('새 판의 파일을 놓지 못하면 예전 판이 켜고 꺼 둔 그대로 남는다', async (t) => {
  for (const old of ['sodium-old.jar', 'sodium-old.jar.disabled']) {
    const { manager, put, names, ensure } = setup(t);
    put(old, { id: 'sodium', name: 'Sodium' });
    await manager.record(old, { source: 'performance', modId: 'sodium' });
    // 백신이나 켜져 있는 게임이 파일을 잡고 있을 때처럼 이름을 바꿀 수 없게, 그 자리에 폴더를 둔다.
    const blocked = path.join(manager.modsDir, old.replace('sodium-old.jar', PINS.sodium.fileName));
    fs.mkdirSync(path.join(blocked, '안'), { recursive: true });
    assert.deepEqual((await ensure()).failed, ['Sodium']);
    assert.ok(names().includes(old), old);
    assert.equal(names().some((name) => name.endsWith('.new')), false);

    fs.rmSync(blocked, { recursive: true });
    assert.deepEqual(await ensure(), NOTHING);
    assert.deepEqual(names(), old.endsWith('.disabled') ? pinned('sodium') : pinned());
  }
});

test('직접 넣은 같은 모드가 있으면 꺼 두었어도 그것을 쓰고, 그것은 삭제할 수 있다', async (t) => {
  for (const fileName of ['my-sodium.jar', 'my-sodium.jar.disabled']) {
    const { manager, put, names, ensure } = setup(t);
    put(fileName, { id: 'sodium', name: 'Sodium', version: '9' });
    await manager.record('my-sodium.jar', { source: 'modrinth', projectId: MODS.sodium.projectId });
    assert.deepEqual(await ensure(), { ...NOTHING, added: TITLES.filter((title) => title !== 'Sodium') });
    assert.equal(names().includes(PINS.sodium.fileName), false);
    assert.equal((await manager.list()).find((mod) => mod.modId === 'sodium').performance, null);

    // 삭제하면 다음 플레이에 런처의 것이 들어온다.
    await manager.remove(fileName);
    assert.deepEqual(await ensure(), { ...NOTHING, added: ['Sodium'] });
    assert.deepEqual(names(), pinned());
  }
});

test('런처가 넣은 뒤에 같은 모드를 직접 넣으면 런처의 것은 빠진다', async (t) => {
  const { manager, put, names, ensure, find } = setup(t);
  await ensure();

  // 폴더에 직접 복사한 경우
  put('my-sodium.jar', { id: 'sodium', name: 'Sodium', version: '9' });
  assert.deepEqual(await ensure(), NOTHING);
  assert.equal(names().includes(PINS.sodium.fileName), false);
  assert.ok(names().includes('my-sodium.jar'));

  // 내 모드에 끌어다 놓은 경우. 런처의 것과 이름이 같은 파일이어도 이제 사용자의 것이다.
  const own = makeJar(path.join(tempDir(t), PINS.lithium.fileName), { id: 'lithium', name: 'Lithium', version: '9' });
  assert.deepEqual((await manager.addLocalFiles([own])).added, [PINS.lithium.fileName]);
  assert.deepEqual((await find('lithium')).map((mod) => mod.performance), [null]);
  assert.deepEqual(await ensure(), NOTHING);
  await manager.remove(PINS.lithium.fileName);
});

test('함께 켤 수 없는 모드가 켜져 있으면 성능 모드를 끄고, 그 모드가 없어지면 다시 켠다', async (t) => {
  const { manager, put, names, ensure, find } = setup(t);
  put('canvas.jar', { id: 'canvas', name: 'Canvas', version: '0.5' });
  put('other.jar', { id: 'other', name: '다른 모드', version: '1', breaks: { lithium: '>=1.0.0', ferritecore: '<1.0.0', immediatelyfast: '모르는 꼴' } });
  assert.deepEqual(await ensure(), { ...NOTHING, added: TITLES, off: [{ title: 'Sodium', other: 'Canvas' }, { title: 'Lithium', other: '다른 모드' }].sort((a, b) => a.title.localeCompare(b.title)) });
  assert.deepEqual(names(), [...pinned('sodium', 'lithium'), 'other.jar', 'canvas.jar'].sort());
  assert.equal((await find('sodium'))[0].performance.clash, 'Canvas');
  assert.deepEqual(await ensure(), NOTHING, '이미 꺼 둔 것은 다시 알리지 않는다');

  // Sodium 은 사용자가 켰다가 다시 끈 것이 되고(직접 정한 것), Lithium 은 런처가 끈 그대로다.
  await manager.setEnabled(`${PINS.sodium.fileName}.disabled`, true);
  await manager.setEnabled(PINS.sodium.fileName, false);
  await manager.remove('canvas.jar');
  await manager.setEnabled('other.jar', false);
  assert.deepEqual(await ensure(), { ...NOTHING, on: ['Lithium'] });
  assert.deepEqual(names(), [...pinned('sodium'), 'other.jar.disabled'].sort());
  assert.equal((await find('lithium'))[0].performance.clash, null);
});

test('버전 조건에 맞을 때만, 대신한다고 적은 이름(provides)까지 보고 함께 켤 수 없다고 본다', async (t) => {
  const { manager, put, ensure } = setup(t);
  put('iris.jar', { id: 'iris', name: 'Iris', version: '1.8.8+mc1.21.4' });
  assert.deepEqual((await ensure()).off, []);
  put('iris.jar', { id: 'iris', name: 'Iris', version: '1.8.6-beta.1+mc1.21.4' });
  assert.deepEqual((await ensure()).off, [{ title: 'Sodium', other: 'Iris' }]);

  await manager.remove('iris.jar');
  assert.deepEqual((await ensure()).on, ['Sodium']);
  put('no-indium.jar', { id: 'no-indium', name: 'No Indium', version: '1', breaks: { indium: '*' } });
  assert.deepEqual((await ensure()).off, [{ title: 'Sodium', other: 'No Indium' }]);
});

test('새 판으로 바뀌어도 런처가 꺼 둔 까닭은 남아서, 그 모드가 없어지면 다시 켠다', async (t) => {
  const { manager, put, names, ensure } = setup(t);
  put('canvas.jar', { id: 'canvas', name: 'Canvas', version: '0.5' });
  put('sodium-old.jar.disabled', { id: 'sodium', name: 'Sodium' });
  await manager.record('sodium-old.jar', { source: 'performance', modId: 'sodium', clash: 'Canvas' });
  await ensure();
  assert.ok(names().includes(`${PINS.sodium.fileName}.disabled`));
  await manager.remove('canvas.jar');
  assert.deepEqual((await ensure()).on, ['Sodium']);
});

test('받는 도중에 런처가 꺼져도, 다 받은 파일이 사용자의 모드로 남지 않는다', async (t) => {
  const { manager, names, ensure } = setup(t);
  const written = new Set();
  // 파일은 다 받았지만 끝났다는 답이 오기 전에 런처가 꺼진 것과 같다.
  ensure({
    // 아래의 받기는 끊으라는 신호를 듣지 않는다. 길게 두면 끝나지 않은 타이머가 테스트를 그만큼 붙잡는다.
    stallMs: 0,
    download: async (url, destination) => {
      const [modId] = Object.entries(PINS).find(([, candidate]) => candidate.url === url);
      written.add(makeJar(destination, { id: modId, name: MODS[modId].title }));
      await new Promise(() => {});
    },
  });

  while (written.size < TITLES.length) {
    await new Promise((resolve) => setImmediate(resolve));
  }

  assert.deepEqual(await manager.list(), [], '이름을 바꾸기 전까지는 모드로 보이지 않고 Fabric 도 읽지 않는다');
  assert.deepEqual(await ensure(), { ...NOTHING, added: TITLES });
  assert.deepEqual(names(), pinned());
  assert.ok((await manager.list()).every((mod) => mod.performance));
});

test('한동안 아무것도 오지 않으면 그만 받고 플레이를 계속한다. 느려도 오고 있으면 기다린다', async (t) => {
  const { names, ensure } = setup(t);
  const wait = (ms) => new Promise((resolve) => setTimeout(resolve, ms));
  const stuck = (url, destination, { signal }) => new Promise((resolve, reject) => signal.addEventListener('abort', () => reject(new Error('끊음'))));
  assert.deepEqual(await ensure({ stallMs: 30, download: stuck }), { ...NOTHING, failed: TITLES });
  assert.deepEqual(names(), []);

  const slow = async (url, destination, { signal, onProgress }) => {
    const [modId] = Object.entries(PINS).find(([, candidate]) => candidate.url === url);

    for (let part = 1; part <= 8; part += 1) {
      await wait(50);
      signal.throwIfAborted();
      onProgress(part);
    }

    makeJar(destination, { id: modId, name: MODS[modId].title });
  };
  assert.deepEqual(await ensure({ stallMs: 300, download: slow }), { ...NOTHING, added: TITLES });
});

test('함께 켤 수 없다고 적어 두지 않았어도 아는 모드(VulkanMod, Embeddium)와는 함께 켜지 않는다', async (t) => {
  for (const [minecraft, modId, off] of [
    ['1.20.1', 'embeddium', ['sodium', 'indium']],
    ['1.20.1', 'vulkanmod', ['sodium', 'immediatelyfast', 'indium']],
    ['1.21.4', 'vulkanmod', ['sodium', 'immediatelyfast']],
  ]) {
    const { put, ensure, find } = setup(t, minecraft);
    put('renderer.jar', { id: modId, name: '다른 렌더러', version: '1' });
    const result = await ensure();
    assert.deepEqual(result.off.map(({ other }) => other), off.filter((id) => id !== 'indium').map(() => '다른 렌더러'));

    for (const id of Object.keys(FILES[minecraft])) {
      assert.deepEqual((await find(id)).map((mod) => mod.enabled), [!off.includes(id)], `${minecraft} ${modId}: ${id}`);
    }
  }
});

test('Indium 은 1.20.1 에만 넣고, Sodium 을 따라 꺼지고 켜진다', async (t) => {
  assert.deepEqual(SUPPORTED_MINECRAFT.filter((minecraft) => FILES[minecraft].indium), ['1.20.1']);
  const { manager, ensure, find } = setup(t, '1.20.1');
  assert.deepEqual(await ensure(), { ...NOTHING, added: titlesOf('1.20.1') });
  const indium = async () => (await find('indium')).map(({ enabled, performance: { needs } }) => [enabled, needs]);
  const sodium = FILES['1.20.1'].sodium.fileName;
  assert.deepEqual(await indium(), [[true, null]]);

  // Sodium 없이 켜 두면 Fabric 이 게임을 켜 주지 않는다. 내 모드에서 바꾸면 바로 따라간다 (main.js 가 부른다).
  await manager.setEnabled(sodium, false);
  await followNeeds(manager);
  assert.deepEqual(await indium(), [[false, 'Sodium']]);
  assert.deepEqual(await ensure(), NOTHING, '따라 꺼진 것은 알리지 않는다');
  assert.deepEqual(await indium(), [[false, 'Sodium']]);
  await manager.setEnabled(`${sodium}.disabled`, true);
  await followNeeds(manager);
  assert.deepEqual(await indium(), [[true, null]]);

  // 사용자가 직접 끈 것은 Sodium 을 껐다 켜도 꺼진 채 둔다.
  await manager.setEnabled(FILES['1.20.1'].indium.fileName, false);
  await manager.setEnabled(sodium, false);
  await followNeeds(manager);
  await manager.setEnabled(`${sodium}.disabled`, true);
  await followNeeds(manager);
  assert.deepEqual(await ensure(), NOTHING);
  assert.deepEqual(await indium(), [[false, null]]);
});

test('직접 넣은 Sodium 이 Indium 이 받는 판이 아니면 Indium 을 꺼 두고, 받는 판이 되면 켠다', async (t) => {
  const { put, ensure, find } = setup(t, '1.20.1');
  put('my-sodium.jar', { id: 'sodium', name: 'Sodium', version: '0.5.8+mc1.20.1' });
  assert.deepEqual(await ensure(), { ...NOTHING, added: titlesOf('1.20.1').filter((title) => title !== 'Sodium') });
  assert.deepEqual((await find('indium')).map((mod) => mod.enabled), [false]);
  put('my-sodium.jar', { id: 'sodium', name: 'Sodium', version: '0.5.12+mc1.20.1' });
  assert.deepEqual(await ensure(), NOTHING);
  assert.deepEqual((await find('indium')).map((mod) => mod.enabled), [true]);
});

test('사용자의 Fabric API 가 Indium 이 받는 것보다 옛 판이면 Indium 을 꺼 두고, 새 판이 되면 켠다', async (t) => {
  const { put, ensure, find } = setup(t, '1.20.1');
  put('fabric-api.jar', { id: 'fabric-api', name: 'Fabric API', version: '0.88.1+1.20.1' });
  assert.deepEqual((await ensure()).off, [{ title: 'Indium', other: 'Fabric API' }]);
  assert.deepEqual((await find('indium')).map((mod) => mod.enabled), [false]);
  put('fabric-api.jar', { id: 'fabric-api', name: 'Fabric API', version: '0.89.0+1.20.1' });
  assert.deepEqual(await ensure(), { ...NOTHING, on: ['Indium'] });
});

test('Sodium 이 다시 켜져서 따라 켜진 Indium 도 함께 켤 수 없는 모드가 있으면 바로 끈다', async (t) => {
  const { manager, put, ensure, find } = setup(t, '1.20.1');
  put('embeddium.jar', { id: 'embeddium', name: 'Embeddium', version: '1' });
  assert.deepEqual((await ensure()).off, [{ title: 'Sodium', other: 'Embeddium' }]);
  await manager.remove('embeddium.jar');
  put('no-indium.jar', { id: 'no-indium', name: 'No Indium', version: '1', breaks: { indium: '*' } });
  assert.deepEqual(await ensure(), { ...NOTHING, on: ['Sodium'], off: [{ title: 'Indium', other: 'No Indium' }] });
  assert.deepEqual((await find('indium')).map((mod) => mod.enabled), [false]);
});

test('목록은 켜 둔 다른 모드에 꼭 필요한 성능 모드가 무엇인지 알려 준다', async (t) => {
  const { manager, put, ensure } = setup(t, '1.20.1');
  await ensure();
  const required = async () => Object.fromEntries((await manager.list()).flatMap(({ performance }) => (performance && performance.requiredBy ? [[performance.modId, performance.requiredBy]] : [])));
  assert.deepEqual(await required(), {}, 'Indium 이 Sodium 을 필요로 하는 것은 치지 않는다');
  put('iris.jar.disabled', { id: 'iris', name: 'Iris', version: '1.7.6', depends: { sodium: ['0.5.x'], minecraft: '1.20.1' } });
  assert.deepEqual(await required(), {}, '꺼 둔 모드는 보지 않는다');
  await manager.setEnabled('iris.jar.disabled', true);
  assert.deepEqual(await required(), { sodium: 'Iris' });
  await manager.remove('iris.jar');
  put('glass.jar', { id: 'glass', name: '유리', version: '1', depends: { indium: '*' } });
  assert.deepEqual(await required(), { sodium: '유리', indium: '유리' }, 'Indium 이 필요하면 Sodium 도 필요하다');

  // Sodium 0.6 부터는 Sodium 이 Indium 을 대신한다.
  const newer = setup(t);
  await newer.ensure();
  newer.put('glass.jar', { id: 'glass', name: '유리', version: '1', depends: { indium: '*' } });
  assert.deepEqual((await newer.manager.list()).filter(({ performance }) => performance && performance.requiredBy).map((mod) => mod.modId), ['sodium']);
});

test('자기 자신이나 서로를 필요로 한다고 적은 성능 모드가 있어도 목록을 준다', async (t) => {
  const { manager, put, ensure } = setup(t, '1.20.1');
  await ensure();
  const { sodium, indium } = FILES['1.20.1'];
  const required = async () => (await manager.list()).map(({ performance }) => performance && performance.requiredBy).filter(Boolean);
  put(sodium.fileName, { id: 'sodium', name: 'Sodium', version: sodium.modVersion, depends: { sodium: '*' } });
  assert.deepEqual(await required(), []);
  put(sodium.fileName, { id: 'sodium', name: 'Sodium 과 Indium', version: sodium.modVersion, depends: { indium: '*' } });
  put(indium.fileName, { id: 'indium', name: 'Indium 과 Sodium', version: indium.modVersion, depends: { sodium: '*' } });
  assert.deepEqual(await required(), []);
});

test('성능 모드를 대신한다고 적은 모드(provides)를 직접 넣었으면 그것을 쓴다', async (t) => {
  const { put, ensure, find } = setup(t);
  put('fork.jar', { id: 'sodium-fork', name: 'Sodium 갈래', version: '1', provides: ['sodium'] });
  assert.deepEqual(await ensure(), { ...NOTHING, added: TITLES.filter((title) => title !== 'Sodium') });
  assert.deepEqual(await find('sodium'), []);
});

/** Modrinth 의 버전 목록에 있는 Sodium 의 한 판. */
function sodiumRelease(modVersion, type = 'release', filename = `sodium-fabric-${modVersion}.jar`) {
  return { id: `v-${modVersion}`, version_type: type, files: [{ filename, url: `https://cdn.modrinth.com/${filename}`, size: 100, hashes: { sha1: 'a', sha512: 'b' } }] };
}

/** 고정하지 않은 판도 받을 수 있는 환경. asked 는 버전 목록을 물은 것, fetched 는 받은 파일이다. */
function setupReleases(t, versions, minecraft = MINECRAFT) {
  const env = setup(t, minecraft);
  const asked = [];
  const fetched = [];
  const download = async (url, destination) => {
    const fileName = path.basename(destination, '.new');
    const [modId, pin] = Object.entries(FILES[minecraft]).find(([, candidate]) => candidate.url === url) || [
      'sodium',
      { modVersion: versions.find(({ files }) => files[0].filename === fileName).id.slice(2) },
    ];
    fetched.push(fileName);
    makeJar(destination, { id: modId, name: MODS[modId].title, ...METADATA[minecraft][modId], version: pin.modVersion });
  };
  const listVersions = async (projectId, { minecraft: game }) => {
    asked.push([projectId, game]);
    return versions;
  };
  return { ...env, asked, fetched, ensure: () => env.ensure({ download, listVersions }) };
}

test('켜 둔 다른 모드가 다른 판을 필요로 하면 그 판을 쓰고, 고정한 판도 받게 되면 고정한 판으로 돌아온다', async (t) => {
  const versions = [sodiumRelease('0.6.14+mc1.21.4', 'beta'), ...['0.6.15', '0.6.14', '0.6.13'].map((version) => sodiumRelease(`${version}+mc1.21.4`))];
  const { manager, put, names, ensure, find, asked, fetched } = setupReleases(t, versions);
  assert.deepEqual(await ensure(), { ...NOTHING, added: TITLES });
  fetched.length = 0;

  // Sodium Extra 처럼 판 하나만 받는 모드. 꺼져 있으면 보지 않는다.
  put('extra.jar.disabled', { id: 'extra', name: 'Extra', version: '1', depends: { sodium: '=0.6.14+mc1.21.4', minecraft: '1.21.4' } });
  assert.deepEqual(await ensure(), NOTHING);
  assert.deepEqual([asked, fetched], [[], []], '고정한 판이면 되는 동안에는 묻지 않는다');

  await manager.setEnabled('extra.jar.disabled', true);
  assert.deepEqual(await ensure(), NOTHING, '판만 바뀐 것은 알리지 않는다');
  assert.deepEqual(asked, [[MODS.sodium.projectId, MINECRAFT]]);
  assert.deepEqual(fetched, ['sodium-fabric-0.6.14+mc1.21.4.jar']);
  assert.equal(names().includes(PINS.sodium.fileName), false);
  assert.deepEqual((await find('sodium')).map((mod) => [mod.version, mod.enabled, mod.performance.modId]), [['0.6.14+mc1.21.4', true, 'sodium']]);

  assert.deepEqual(await ensure(), NOTHING);
  assert.deepEqual([asked.length, fetched.length], [1, 1], '맞는 판이 이미 있으면 다시 묻지도 받지도 않는다');

  put('extra.jar', { id: 'extra', name: 'Extra', version: '2', depends: { sodium: ['>=0.6.13'] } });
  assert.deepEqual(await ensure(), NOTHING);
  assert.deepEqual(names(), [...pinned(), 'extra.jar'].sort());
});

test('1.20.1: 켜져 있는 Indium 이 받지 않는 판이어도, 다른 모드가 필요로 하는 Sodium 으로 바꾸고 Indium 은 꺼 둔다', async (t) => {
  // 진짜 이름과 조건: Iris 1.7.0 과 Nvidium 0.2.6 은 0.5.8, Iris 1.6.11 은 0.5.3 만 받는다. 0.5.3 까지는 파일 이름의 차례가 다르다.
  const versions = [sodiumRelease('0.5.13+mc1.20.1'), sodiumRelease('0.5.8+mc1.20.1'), sodiumRelease('0.5.3', 'release', 'sodium-fabric-mc1.20.1-0.5.3.jar')];

  for (const [condition, expected] of [['0.5.8', '0.5.8+mc1.20.1'], [['=0.5.7', '=0.5.8'], '0.5.8+mc1.20.1'], ['0.5.3', '0.5.3']]) {
    const { manager, put, ensure, find } = setupReleases(t, versions, '1.20.1');
    const state = async (id) => (await find(id)).map(({ version, enabled }) => [version, enabled]);
    await ensure();
    put('shaders.jar', { id: 'shaders', name: '셰이더', version: '1', depends: { sodium: condition } });
    assert.deepEqual(await ensure(), NOTHING);
    assert.deepEqual([await state('sodium'), await state('indium')], [[[expected, true]], [['1.0.36+mc1.20.1', false]]]);

    await manager.remove('shaders.jar');
    await ensure();
    assert.deepEqual([await state('sodium'), await state('indium')], [[['0.5.13+mc1.20.1', true]], [['1.0.36+mc1.20.1', true]]]);
  }
});

test('런처가 고정한 판을 올려도, 켜 둔 다른 모드가 예전 판만 받으면 예전 판을 그대로 둔다', async (t) => {
  const { manager, put, names, ensure, asked } = setupReleases(t, []);
  put('sodium-old.jar', { id: 'sodium', name: 'Sodium', version: '0.6.12+mc1.21.4' });
  await manager.record('sodium-old.jar', { source: 'performance', modId: 'sodium' });
  put('extra.jar', { id: 'extra', name: 'Extra', version: '1', depends: { sodium: '0.6.12+mc1.21.4' } });
  await ensure();
  assert.ok(names().includes('sodium-old.jar'));
  assert.equal(names().includes(PINS.sodium.fileName), false);
  assert.deepEqual(asked, []);

  await manager.remove('extra.jar');
  await ensure();
  assert.deepEqual(names(), pinned());
});

test('필요한 판을 찾지 못하거나 물을 수 없으면 고정한 판을 넣는다', async (t) => {
  const outside = { ...sodiumRelease('0.7.0'), files: [{ ...sodiumRelease('0.7.0').files[0], filename: '../sodium-0.7.0.jar' }] };

  for (const versions of [[], [sodiumRelease('0.6.15+mc1.21.4')], null, [{ id: 'x' }], [outside]]) {
    const { put, names, ensure } = setupReleases(t, versions);
    put('extra.jar', { id: 'extra', name: 'Extra', version: '1', depends: { sodium: '=0.7.0' } });
    assert.deepEqual(await ensure(), { ...NOTHING, added: TITLES });
    assert.deepEqual(names(), [...pinned(), 'extra.jar'].sort());
  }
});

test('함께 켤 수 없다고 적었어도 그 성능 모드를 필요로 하면 끄지 않는다 (꺼도 게임이 켜지지 않는다)', async (t) => {
  const { put, ensure } = setup(t);
  put('iris.jar', { id: 'iris', name: 'Iris', version: '1.8.6+mc1.21.4', depends: { sodium: ['0.6.x'] } });
  assert.deepEqual((await ensure()).off, []);
});

test('설치 복구는 내용이 다른 파일을 다시 받고, 꺼 둔 것은 꺼진 채 둔다', async (t) => {
  const { manager, downloads, names, ensure } = setup(t);
  await ensure();
  await manager.setEnabled(PINS.sodium.fileName, false);
  downloads.length = 0;
  // 가짜 jar 라서 모두 고정한 해시와 다르다.
  assert.deepEqual(await ensure({ repair: true }), NOTHING);
  assert.deepEqual(downloads.sort(), Object.keys(PINS).sort());
  assert.deepEqual(names(), pinned('sodium'));
});

test('버전마다 넣기로 한 모드가 모두 있고, 주소는 받을 수 있는 곳의 그 프로젝트 것이다', () => {
  assert.deepEqual(Object.keys(FILES), SUPPORTED_MINECRAFT);

  for (const [minecraft, files] of Object.entries(FILES)) {
    assert.deepEqual(Object.keys(files), Object.keys(MODS).filter((modId) => !MODS[modId].minecraft || MODS[modId].minecraft.includes(minecraft)));

    for (const [modId, pin] of Object.entries(files)) {
      const url = new URL(pin.url);
      assert.ok(url.protocol === 'https:' && DOWNLOAD_HOSTS.includes(url.hostname), pin.url);
      assert.ok(url.pathname.startsWith(`/data/${MODS[modId].projectId}/versions/${pin.versionId}/`), pin.url);
      assert.equal(decodeURIComponent(url.pathname.split('/').at(-1)), pin.fileName);
      assert.match(pin.fileName, /^[\w.+-]+\.jar$/);
      assert.ok(/^[0-9a-f]{40}$/.test(pin.sha1) && /^[0-9a-f]{128}$/.test(pin.sha512) && pin.size > 0);
    }
  }
});

for (const minecraft of SUPPORTED_MINECRAFT) {
  test(`고정한 ${minecraft} 용 성능 모드는 실제 서버에서 받으면 그 버전용이고, 서로·Fabric API 와 함께 켤 수 있다`, live, async (t) => {
    const manager = new ModManager(tempDir(t), { minecraft, metadata: new ModMetadataCache() });
    const api = VERSIONS[minecraft].fabricApi;
    await http.download(api.url, path.join(manager.modsDir, api.fileName), { allowedHosts: DOWNLOAD_HOSTS, hashes: { sha1: api.sha1 } });
    assert.deepEqual(await ensurePerformanceMods({ modManager: manager, minecraft }), { ...NOTHING, added: titlesOf(minecraft) });
    const mods = await manager.list();

    for (const [modId, pin] of Object.entries(FILES[minecraft])) {
      const mod = mods.find((candidate) => candidate.fileName === pin.fileName);
      assert.deepEqual([mod.modId, mod.version, mod.problem, mod.enabled, mod.size], [modId, pin.modVersion, null, true, pin.size]);
    }

    // 성능 모드끼리의 breaks 는 플레이할 때 보지 않으므로 여기서 본다.
    const metadata = await Promise.all(mods.map((mod) => manager.metadataOf(mod.fileName)));

    for (const { id, breaks = {} } of metadata) {
      for (const other of metadata) {
        for (const name of [other.id, ...(other.provides || [])].filter((candidate) => Object.hasOwn(breaks, candidate))) {
          assert.equal(versionMeets(breaks[name], other.version), false, `${id} breaks ${name} ${JSON.stringify(breaks[name])}`);
        }
      }
    }

    const AdmZip = require('adm-zip');

    for (const pin of Object.values(FILES[minecraft])) {
      const { depends } = JSON.parse(new AdmZip(path.join(manager.modsDir, pin.fileName)).readAsText('fabric.mod.json'));
      assert.equal(versionMeets(depends.fabricloader || '*', LOADER_VERSION), true, `${pin.fileName}: ${depends.fabricloader}`);
    }
  });
}
