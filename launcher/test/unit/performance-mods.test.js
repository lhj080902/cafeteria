'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const fsp = require('node:fs/promises');
const path = require('node:path');
const { afterEach, test } = require('node:test');
const { DOWNLOAD_HOSTS, LOADER_VERSION, SUPPORTED_MINECRAFT, VERSIONS } = require('../../src/main/constants');
const http = require('../../src/main/http');
const { ModMetadataCache, versionMeets } = require('../../src/main/mod-metadata');
const { ModManager, sha1OfFile } = require('../../src/main/mods');
const { ensurePerformanceMods, followNeeds } = require('../../src/main/performance-mods');
const { mods: MODS, files: FILES } = require('../../src/main/performance-mods.json');
const { live, makeJar, tempDir } = require('./helpers');

const MINECRAFT = '1.21.4';
const PINS = FILES[MINECRAFT];
/** 그 버전에 넣는 성능 모드의 이름 (Indium 은 1.20.1 에만 있다) */
const titlesOf = (minecraft) => Object.keys(FILES[minecraft]).map((modId) => MODS[modId].title);
const TITLES = titlesOf(MINECRAFT);
const NOTHING = { added: [], replaced: [], kept: [], failed: [], off: [], on: [] };
/** 가짜로 받는 파일에 적는 버전과 breaks (적지 않은 모드는 1.0.0) */
const METADATA = {
  '1.20.1': { sodium: { version: '0.5.13+mc1.20.1' }, indium: { version: '1.0.36+mc1.20.1', depends: { minecraft: '1.20.1', sodium: '~0.5.11' } } },
  '1.21.4': { sodium: { version: '0.6.13+mc1.21.4', provides: ['indium'], breaks: { canvas: '*', iris: '<1.8.7' } } },
};

/** 고정 목록의 해시. putPinned 가 바꾼 것을 테스트마다 되돌린다. */
const SHA1 = Object.values(FILES).flatMap((files) => Object.values(files).map((pin) => [pin, pin.sha1]));

afterEach(() => {
  http.setFetch((...args) => globalThis.fetch(...args));
  SHA1.forEach(([pin, sha1]) => (pin.sha1 = sha1));
});

/** 빈 프로필과, 고정한 주소의 파일을 그 모드의 가짜 jar 로 만들어 주는 받기 함수. broken 에 넣은 모드 id 는 받다가 실패한다. */
function setup(t, minecraft = MINECRAFT) {
  const trashed = [];
  const manager = new ModManager(tempDir(t), {
    minecraft,
    trash: async (file) => {
      fs.rmSync(file);
      trashed.push(path.basename(file));
    },
  });
  const broken = new Set();
  const downloads = [];
  const asked = [];
  const listVersions = async (projectId) => {
    asked.push(Object.keys(MODS).find((modId) => MODS[modId].projectId === projectId));
    return [];
  };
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
    /** 다른 판을 찾으려고 Modrinth 에 물은 모드. 물음의 오류는 넘어가므로, 물었는지는 이것으로 본다. */
    asked,
    trashed,
    names: () => (fs.existsSync(manager.modsDir) ? fs.readdirSync(manager.modsDir).sort() : []),
    put: (fileName, metadata) => makeJar(path.join(manager.modsDir, fileName), metadata),
    ensure: (options) => ensurePerformanceMods({ modManager: manager, minecraft, download, listVersions, ...options }),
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
    assert.deepEqual((await ensure()).kept, ['Sodium']);
    assert.ok(names().includes(old), old);
    assert.equal(names().some((name) => name.endsWith('.new')), false);

    fs.rmSync(blocked, { recursive: true });
    assert.deepEqual(await ensure(), NOTHING);
    assert.deepEqual(names(), old.endsWith('.disabled') ? pinned('sodium') : pinned());
  }
});

/** 사용자가 넣은 것을 바꿨다는 결과 한 줄 */
const replaced = (title, fileName, wasTrashed = true) => ({ title, fileName, trashed: wasTrashed });

/** 고정한 것과 똑같은 파일을 직접 넣은 것처럼 둔다. 가짜 jar 라서 고정 목록의 해시를 그 파일의 것으로 바꿔 둔다 (테스트가 끝나면 되돌린다). */
async function putPinned({ manager, put }, modId, { minecraft = MINECRAFT, off = false } = {}) {
  const pin = FILES[minecraft][modId];
  const fileName = pin.fileName + (off ? '.disabled' : '');
  put(fileName, { id: modId, name: MODS[modId].title, version: pin.modVersion, ...METADATA[minecraft][modId] });
  pin.sha1 = await sha1OfFile(path.join(manager.modsDir, fileName));
  return fileName;
}

test('직접 넣은 같은 모드는 휴지통으로 보내고 런처의 것으로 바꾸며, 꺼 두었으면 바꾼 것도 끈다', async (t) => {
  for (const [fileName, inTrash, off] of [
    ['my-sodium.jar', 'my-sodium.jar.disabled', []],
    ['my-sodium.jar.disabled', 'my-sodium.jar.disabled', ['sodium']],
    // 고정한 것과 이름만 같은 파일. 출처 기록을 함께 쓰지 않게 이름을 바꾼 뒤에 보낸다.
    [PINS.sodium.fileName, PINS.sodium.fileName.replace('.jar', ' (1).jar.disabled'), []],
    [`${PINS.sodium.fileName}.disabled`, PINS.sodium.fileName.replace('.jar', ' (1).jar.disabled'), ['sodium']],
  ]) {
    const { manager, trashed, put, names, ensure, find } = setup(t);
    // 버전이 더 새것이거나 다른 버전용이어도 바꾼다.
    put(fileName, { id: 'sodium', name: '내 Sodium', version: '9', depends: { minecraft: '1.20.1' } });
    put('mine.jar', { id: 'mine', name: '내 모드' });
    await manager.record(fileName.replace('.disabled', ''), { source: 'modrinth', projectId: MODS.sodium.projectId });
    assert.deepEqual(await ensure(), { ...NOTHING, added: TITLES.filter((title) => title !== 'Sodium'), replaced: [replaced('Sodium', fileName)] });
    assert.deepEqual(trashed, [inTrash]);
    assert.deepEqual(names(), [...pinned(...off), 'mine.jar'].sort());
    const [sodium] = await find('sodium');
    assert.deepEqual([sodium.source, sodium.version, sodium.performance.clash], ['performance', METADATA[MINECRAFT].sodium.version, null]);
    assert.deepEqual(Object.keys((await manager.readIndex()).files).sort(), Object.values(PINS).map((pin) => pin.fileName).sort(), '옛 파일의 기록은 남지 않는다');
    assert.deepEqual(await ensure(), NOTHING, '다음부터는 바꿀 것이 없다');
  }
});

test('직접 넣은 것이 고정한 파일과 똑같으면 받지도 지우지도 않고 런처의 것이 된다', async (t) => {
  const env = setup(t);
  const { manager, broken, downloads, trashed, names, ensure, find } = env;
  await putPinned(env, 'sodium');
  await putPinned(env, 'lithium', { off: true });
  await manager.record(PINS.sodium.fileName, { source: 'modrinth', projectId: MODS.sodium.projectId });
  // 인터넷이 없어도 된다.
  Object.keys(PINS).forEach((modId) => broken.add(modId));
  assert.deepEqual((await ensure()).replaced, [replaced('Sodium', PINS.sodium.fileName, null), replaced('Lithium', `${PINS.lithium.fileName}.disabled`, null)]);
  assert.deepEqual([trashed, downloads.includes('sodium'), downloads.includes('lithium')], [[], false, false]);
  assert.deepEqual(names(), [PINS.sodium.fileName, `${PINS.lithium.fileName}.disabled`].sort());
  assert.deepEqual([(await find('sodium'))[0].source, (await find('lithium'))[0].performance.clash], ['performance', null]);
  await assert.rejects(manager.remove(PINS.sodium.fileName), { code: 'PERFORMANCE_MOD' });
  assert.deepEqual((await ensure()).replaced, []);
});

test('같은 모드가 여러 벌이면 모두 휴지통으로 보내고, 하나라도 켜져 있었으면 켠다', async (t) => {
  const old = { id: 'sodium', name: 'Sodium', version: '0.6.5+mc1.21.4' };

  for (const [pinnedOff, other, metadata] of [
    [false, 'my-sodium.jar.disabled', old],
    [true, 'my-sodium.jar', old],
    // 이름은 같고 내용이 다른 것과 함께 있으면 출처 기록이 하나라, 똑같은 쪽만 런처의 것으로 적을 수 없다.
    [false, `${PINS.sodium.fileName}.disabled`, old],
    [true, PINS.sodium.fileName, old],
    // 받다 만 파일처럼 무엇인지 읽을 수 없는 것
    [true, PINS.sodium.fileName, null],
  ]) {
    const env = setup(t);
    const { manager, trashed, put, names, ensure } = env;
    await putPinned(env, 'sodium', { off: pinnedOff });
    put(other, metadata);
    const result = await ensure();
    assert.deepEqual(result.replaced.map(({ title, trashed: wasTrashed }) => [title, wasTrashed]), [['Sodium', true], ['Sodium', true]], other);
    assert.equal(trashed.length, 2);
    assert.deepEqual(names(), pinned());
    assert.ok((await manager.list()).every((mod) => mod.performance));
    assert.deepEqual(await ensure(), NOTHING);
  }
});

test('바꿀 수 없으면 고정한 것과 똑같은 파일이 함께 있어도 어느 것도 건드리지 않는다', async (t) => {
  for (const pinnedOff of [false, true]) {
    const env = setup(t);
    const same = await putPinned(env, 'sodium', { off: pinnedOff });
    const other = `my-sodium.jar${pinnedOff ? '' : '.disabled'}`;
    env.put(other, { id: 'sodium', name: 'Sodium', version: '0.6.5+mc1.21.4' });
    env.put('iris.jar', { id: 'iris', name: 'Iris', version: '1.8.2+mc1.21.4', depends: { sodium: '0.6.x' } });
    assert.deepEqual([(await env.ensure()).replaced, env.trashed], [[], []]);
    assert.deepEqual(env.names().filter((name) => name.includes('sodium')), [other, same].sort());
    assert.deepEqual((await env.find('sodium')).map((mod) => mod.performance), [null, null]);
  }

  // 그 모드를 대신하는 다른 모드가 켜져 있으면 똑같은 파일이어도 런처의 것으로 적지 않는다. 적으면 런처의 것이라 휴지통도 거치지 않고 지운다.
  const env = setup(t);
  const same = await putPinned(env, 'lithium');
  env.put('fork.jar', { id: 'lithium-fork', name: 'Lithium 갈래', version: '1', provides: ['lithium'] });
  assert.deepEqual(await env.ensure(), { ...NOTHING, added: TITLES.filter((title) => title !== 'Lithium') });
  assert.deepEqual([env.names().includes(same), env.trashed], [true, []]);
});

test('런처의 것만 켜져 있으면, 바꿀 수 없는 것이 꺼진 채 함께 있어도 런처의 것을 치우지 않는다', async (t) => {
  const { manager, trashed, put, names, ensure } = setup(t);
  await ensure();
  put('my-sodium.jar.disabled', { id: 'sodium', name: 'Sodium', version: '0.6.5' });
  put('fork.jar.disabled', { id: 'lithium-fork', name: 'Lithium 갈래', version: '1', provides: ['lithium'] });
  put('iris.jar', { id: 'iris', name: 'Iris', version: '1.8.2+mc1.21.4', depends: { sodium: '0.6.x' } });
  assert.deepEqual(await ensure(), NOTHING);
  assert.deepEqual(names(), [...pinned(), 'my-sodium.jar.disabled', 'fork.jar.disabled', 'iris.jar'].sort());

  // 직접 넣은 것을 켜면 그것을 쓰고 런처의 것은 치운다. 둘 다 켜져 있으면 게임이 켜지지 않는다.
  await manager.setEnabled('my-sodium.jar.disabled', true);
  await manager.setEnabled('fork.jar.disabled', true);
  assert.deepEqual(await ensure(), NOTHING);
  assert.deepEqual(names(), [...pinned().filter((name) => ![PINS.sodium.fileName, PINS.lithium.fileName].includes(name)), 'my-sodium.jar', 'fork.jar', 'iris.jar'].sort());
  assert.deepEqual(trashed, []);

  // 켜 두었어도 다른 Minecraft 버전용이면 Fabric 은 런처의 것을 쓰고 있다.
  const otherGame = setup(t);
  await otherGame.ensure();
  otherGame.put('my-sodium.jar', { id: 'sodium', name: 'Sodium', version: '0.6.5', depends: { minecraft: '1.21.5' } });
  otherGame.put('iris.jar', { id: 'iris', name: 'Iris', version: '1.8.2+mc1.21.4', depends: { sodium: '0.6.x' } });
  assert.deepEqual(await otherGame.ensure(), NOTHING);
  assert.deepEqual(otherGame.names(), [...pinned(), 'my-sodium.jar', 'iris.jar'].sort());
});

test('직접 넣어 켜 둔 것이 다른 모드와 맞지 않는 판이면, 맞는 판을 찾아 넣어 둔 런처의 것을 치우지 않는다', async (t) => {
  const { manager, trashed, put, names, ensure } = setup(t);
  // 옛 Iris 에 맞춰 런처가 넣은 옛 Sodium. Fabric 은 같은 모드가 두 판 있으면 맞는 쪽을 쓰므로, 이것을 치우면 켜지던 게임이 켜지지 않는다.
  put('iris.jar', { id: 'iris', name: 'Iris', version: '1.8.2+mc1.21.4', depends: { sodium: '0.6.x' } });
  put('sodium-0.6.5.jar', { id: 'sodium', name: 'Sodium', version: '0.6.5+mc1.21.4' });
  await manager.record('sodium-0.6.5.jar', { source: 'performance', modId: 'sodium' });
  put('my-sodium.jar', { id: 'sodium', name: 'Sodium', version: '0.6.12+mc1.21.4', breaks: { iris: '<1.8.7' } });
  assert.deepEqual(await ensure(), { ...NOTHING, added: TITLES.filter((title) => title !== 'Sodium') });
  assert.deepEqual([trashed, names().filter((name) => /sodium/.test(name))], [[], ['my-sodium.jar', 'sodium-0.6.5.jar']]);

  // Iris 를 새 판으로 바꾸면 둘 다 치우고 고정한 판을 쓴다.
  put('iris.jar', { id: 'iris', name: 'Iris', version: '1.8.8+mc1.21.4', depends: { sodium: '0.6.x' } });
  assert.deepEqual(await ensure(), { ...NOTHING, replaced: [replaced('Sodium', 'my-sodium.jar')] });
  assert.deepEqual(names(), [...pinned(), 'iris.jar'].sort());
});

test('다른 모드를 두 판 켜 두었으면 하나만 맞아도 바꾼다 (Fabric 이 맞는 쪽을 쓴다)', async (t) => {
  const { asked, put, names, ensure } = setup(t);
  put('my-sodium.jar', { id: 'sodium', name: 'Sodium', version: '0.6.9' });
  put('iris-1.8.5.jar', { id: 'iris', name: 'Iris', version: '1.8.5+mc1.21.4', depends: { sodium: '0.6.5' } });
  put('iris-1.8.8.jar', { id: 'iris', name: 'Iris', version: '1.8.8+mc1.21.4', depends: { sodium: '0.6.x' } });
  assert.deepEqual((await ensure()).replaced, [replaced('Sodium', 'my-sodium.jar')]);
  assert.ok(names().includes(PINS.sodium.fileName));
  assert.deepEqual(await ensure(), NOTHING);
  assert.deepEqual(asked, [], '고정한 판이 맞으므로 다른 판을 찾지 않는다');

  // 다른 Minecraft 버전용인 쪽은 Fabric 이 쓰지 않으므로, 그쪽만 맞으면 바꾸지 않는다.
  const otherGame = setup(t);
  otherGame.put('my-sodium.jar', { id: 'sodium', name: 'Sodium', version: '0.6.5' });
  otherGame.put('iris-1.8.5.jar', { id: 'iris', name: 'Iris', version: '1.8.5+mc1.21.4', depends: { sodium: '0.6.x' } });
  otherGame.put('iris-1.8.8.jar', { id: 'iris', name: 'Iris', version: '1.8.8+mc1.21.5', depends: { sodium: '0.6.x', minecraft: '1.21.5' } });
  assert.deepEqual((await otherGame.ensure()).replaced, []);
});

test('다른 모드의 지우지 않은 옛 판이 함께 켜져 있어도, 새 판과 맞으면 성능 모드를 끄지 않는다', async (t) => {
  for (const own of [true, false]) {
    const { manager, put, ensure, find } = setup(t);
    const state = async () => (await find('sodium')).map((mod) => [mod.fileName, mod.enabled]);
    put('culling-1.2.3.jar', { id: 'moreculling', name: 'More Culling', version: '1.2.3', breaks: { sodium: '>=0.6.10' } });
    put('culling-1.2.10.jar', { id: 'moreculling', name: 'More Culling', version: '1.2.10' });

    if (own) {
      put('my-sodium.jar', { id: 'sodium', name: 'Sodium', version: '0.6.9' });
    }

    const { off, replaced: swapped } = await ensure();
    assert.deepEqual([off, swapped, await state()], [[], own ? [replaced('Sodium', 'my-sodium.jar')] : [], [[PINS.sodium.fileName, true]]]);

    // 새 판을 끄거나 새 판이 다른 Minecraft 버전용이면 옛 판이 쓰인다.
    await manager.setEnabled('culling-1.2.10.jar', false);
    assert.deepEqual((await ensure()).off, [{ title: 'Sodium', other: 'More Culling' }]);
    await manager.setEnabled('culling-1.2.10.jar.disabled', true);
    assert.deepEqual((await ensure()).on, ['Sodium']);
    put('culling-1.2.10.jar', { id: 'moreculling', name: 'More Culling', version: '1.2.10', depends: { minecraft: '1.21.5' } });
    assert.deepEqual((await ensure()).off, [{ title: 'Sodium', other: 'More Culling' }]);
  }
});

test('런처가 넣은 뒤에 같은 모드를 직접 넣어도 다음 플레이에 런처의 것으로 돌아온다', async (t) => {
  const { manager, downloads, trashed, put, names, ensure } = setup(t);
  await ensure();
  await manager.setEnabled(PINS.sodium.fileName, false);
  downloads.length = 0;

  // 폴더에 직접 복사한 경우. 켜 둔 것을 넣었으므로 켜진다. 런처의 것이 이미 있으니 다시 받지 않는다.
  put('my-sodium.jar', { id: 'sodium', name: 'Sodium', version: '9' });
  assert.deepEqual(await ensure(), { ...NOTHING, replaced: [replaced('Sodium', 'my-sodium.jar')] });
  assert.deepEqual([names(), downloads], [pinned(), []]);

  // 내 모드에 끌어다 놓은 경우. 런처의 것과 이름이 같은 파일이어도 내용이 다르면 바꾼다.
  const own = makeJar(path.join(tempDir(t), PINS.lithium.fileName), { id: 'lithium', name: 'Lithium', version: '9' });
  assert.deepEqual((await manager.addLocalFiles([own])).added, [PINS.lithium.fileName]);
  assert.deepEqual(await ensure(), { ...NOTHING, replaced: [replaced('Lithium', PINS.lithium.fileName)] });
  assert.deepEqual(names(), pinned());
  assert.deepEqual(trashed, ['my-sodium.jar.disabled', PINS.lithium.fileName.replace('.jar', ' (1).jar.disabled')]);

  // 런처의 것과 똑같은 파일이 꺼진 채 또 있으면 하나만 남긴다.
  downloads.length = 0;
  fs.copyFileSync(path.join(manager.modsDir, PINS.ferritecore.fileName), path.join(manager.modsDir, `${PINS.ferritecore.fileName}.disabled`));
  assert.deepEqual(await ensure(), NOTHING);
  assert.deepEqual([names(), downloads], [pinned(), []]);
  assert.ok((await manager.list()).every((mod) => mod.performance), '남은 것의 출처 기록은 그대로다');
});

test('런처의 것과 이름이 같은 켜진 것과 꺼진 것이 내용이 다르면, 어느 쪽이 사용자의 것인지 모르므로 둘 다 지우지 않는다', async (t) => {
  const own = { id: 'sodium', name: 'Sodium', version: '0.6.13+mc1.21.4', description: '직접 만든 것' };

  for (const repair of [false, true]) {
    for (const [fileName, ownOff] of [[PINS.sodium.fileName, true], [PINS.sodium.fileName, false], ['sodium-old.jar', true], ['sodium-old.jar', false]]) {
      const { manager, trashed, put, names, ensure } = setup(t);
      const [ours, theirs] = ownOff ? [fileName, `${fileName}.disabled`] : [`${fileName}.disabled`, fileName];
      put(ours, { id: 'sodium', name: 'Sodium', version: '0.6.13+mc1.21.4' });
      await manager.record(fileName, { source: 'performance', modId: 'sodium' });
      put(theirs, own);

      // 바꿀 수 없는 동안에는 건드리지 않는다. 함께 켤 수 있는 my-sodium 이 쓰인다.
      put('my-sodium.jar', { id: 'sodium', name: 'Sodium', version: '0.6.5' });
      put('iris.jar', { id: 'iris', name: 'Iris', version: '1.8.2+mc1.21.4', depends: { sodium: '0.6.x' } });
      const before = names();
      await ensure({ repair });
      assert.deepEqual([trashed, names().filter((name) => /sodium|iris/.test(name))], [[], before]);

      await manager.setEnabled('iris.jar', false);
      assert.equal((await ensure({ repair })).replaced.length, 3);
      assert.deepEqual([names(), trashed.length], [[...pinned(), 'iris.jar.disabled'].sort(), 3], `${theirs} ${repair}`);
      assert.deepEqual(await ensure(), NOTHING);
    }
  }
});

test('받는 동안 런처의 옛 파일과 같은 이름으로 직접 넣은 것도 지우지 않고 휴지통으로 보낸다', async (t) => {
  const { manager, trashed, put, names, ensure } = setup(t);
  put('sodium-old.jar.disabled', { id: 'sodium', name: 'Sodium', version: '0.6.12+mc1.21.4' });
  await manager.record('sodium-old.jar', { source: 'performance', modId: 'sodium' });
  const download = async (url, destination) => {
    const [modId] = Object.entries(PINS).find(([, pin]) => pin.url === url);
    makeJar(destination, { id: modId, name: MODS[modId].title, version: '1.0.0' });
    put('sodium-old.jar', { id: 'sodium', name: 'Sodium', version: '0.6.12+mc1.21.4', description: '직접 만든 것' });
  };
  await ensure({ download });
  assert.deepEqual([names(), trashed.length], [pinned(), 2]);
});

test('바꿀 것을 하나라도 받지 못하면 이미 있는 것은 모두 그대로 두고, 없던 것만 넣는다', async (t) => {
  const { broken, trashed, put, names, ensure } = setup(t);
  put('my-sodium.jar', { id: 'sodium', name: 'Sodium', version: '0.6.0' });
  put('my-lithium.jar', { id: 'lithium', name: 'Lithium', version: '0.1' });
  broken.add('lithium').add('ferritecore');
  assert.deepEqual(await ensure(), { ...NOTHING, failed: ['Lithium', 'FerriteCore'], added: ['ImmediatelyFast', 'Entity Culling'] });
  assert.deepEqual([trashed, names().filter((name) => /sodium|lithium|\.new$/.test(name))], [[], ['my-lithium.jar', 'my-sodium.jar']]);

  // 없던 것(FerriteCore)은 받지 못해도 다른 것을 바꾸는 데 상관없다.
  broken.delete('lithium');
  assert.deepEqual(await ensure(), { ...NOTHING, failed: ['FerriteCore'], replaced: [replaced('Sodium', 'my-sodium.jar'), replaced('Lithium', 'my-lithium.jar')] });
  broken.clear();
  assert.deepEqual(await ensure(), { ...NOTHING, added: ['FerriteCore'] });
  assert.deepEqual(names(), pinned());
});

test('바꾸다가 막히면 직접 넣은 것이 모두 켜고 꺼 둔 그대로 남는다', async (t) => {
  for (const [fileName, off] of [['my-sodium.jar', []], ['my-sodium.jar.disabled', ['sodium']], [PINS.sodium.fileName, []], [`${PINS.sodium.fileName}.disabled`, ['sodium']]]) {
    const { manager, trashed, put, names, ensure } = setup(t);
    put(fileName, { id: 'sodium', name: 'Sodium', version: '0.6.0' });
    put('my-lithium.jar', { id: 'lithium', name: 'Lithium', version: '0.1' });
    await manager.record(fileName.replace('.disabled', ''), { source: 'modrinth', projectId: MODS.sodium.projectId });
    const before = [names(), await manager.readIndex()];
    const others = pinned().filter((name) => ![PINS.sodium.fileName, PINS.lithium.fileName].includes(name));
    const untouched = async () => {
      const { files } = await manager.readIndex();
      others.forEach((name) => delete files[name]);
      assert.deepEqual([names().filter((name) => !others.includes(name)), { files }], before, fileName);
      assert.deepEqual(trashed, []);
    };

    // 다 받았는데 백신이 Lithium 의 새 파일을 치워 버린 경우. 먼저 바꾼 Sodium 도 되돌린다.
    const stolen = async (url, destination) => {
      const [modId] = Object.entries(PINS).find(([, pin]) => pin.url === url);

      if (modId !== 'lithium') {
        makeJar(destination, { id: modId, name: MODS[modId].title, version: '1.0.0' });
      }
    };
    assert.deepEqual(await ensure({ download: stolen }), { ...NOTHING, kept: ['Sodium', 'Lithium'], added: TITLES.filter((title) => !['Sodium', 'Lithium'].includes(title)) });
    await untouched();

    // 다른 프로그램이 직접 넣은 파일을 잡고 있어서 이름을 바꿀 수 없는 경우. 그 자리에 폴더를 두어 막는다.
    const blocked = path.join(manager.modsDir, 'my-lithium.jar.disabled');
    fs.mkdirSync(path.join(blocked, '안'), { recursive: true });
    assert.deepEqual(await ensure(), { ...NOTHING, kept: ['Sodium', 'Lithium'] });
    fs.rmSync(blocked, { recursive: true });
    await untouched();

    assert.deepEqual((await ensure()).replaced, [replaced('Sodium', fileName), replaced('Lithium', 'my-lithium.jar')]);
    assert.deepEqual(names(), pinned(...off));
  }
});

test('되돌리는 순간에 파일이 잡혀 있어도 조금 뒤에 다시 해 봐서, 직접 넣은 것이 꺼진 채 남지 않는다', async (t) => {
  const { manager, put, names, ensure } = setup(t);
  put('my-sodium.jar', { id: 'sodium', name: 'Sodium', version: '0.6.0' });
  put('my-lithium.jar', { id: 'lithium', name: 'Lithium', version: '0.1' });
  const { rename } = fsp;
  let until;
  t.mock.method(fsp, 'rename', async (from, to) => {
    const target = path.basename(to);

    // Lithium 은 끝내 끌 수 없고, 그래서 Sodium 을 되돌리려는데 백신이 0.8초쯤 그 파일을 잡고 있다.
    if (target === 'my-lithium.jar.disabled' || (target === 'my-sodium.jar' && Date.now() < (until ||= Date.now() + 800))) {
      throw Object.assign(new Error('rename'), { code: 'EPERM' });
    }

    return rename(from, to);
  });
  assert.deepEqual((await ensure()).kept, ['Sodium', 'Lithium']);
  assert.deepEqual(names().filter((name) => /sodium|lithium/.test(name)), ['my-lithium.jar', 'my-sodium.jar']);
  assert.deepEqual((await manager.list()).filter((mod) => mod.fileName.startsWith('my-')).map((mod) => mod.performance), [null, null]);
});

test('출처를 적을 수 없으면 직접 넣은 것을 그대로 쓴다', async (t) => {
  const { manager, trashed, put, names, ensure } = setup(t);
  put('my-sodium.jar', { id: 'sodium', name: 'Sodium', version: '0.6.0' });
  fs.mkdirSync(path.join(manager.indexFile, '안'), { recursive: true });
  const result = await ensure();
  assert.deepEqual([result.kept, result.replaced, trashed, names()], [['Sodium'], [], [], ['my-sodium.jar']]);
});

test('휴지통으로 보내지 못하면 직접 넣은 것을 꺼 둔 채 남기고 런처의 것을 쓰며, 다시 받거나 알리지 않는다', async (t) => {
  const { manager, downloads, trashed, put, names, ensure } = setup(t);
  const { trash } = manager;
  put('my-sodium.jar', { id: 'sodium', name: 'Sodium', version: '0.6.10' });
  put('old-sodium.jar.disabled', { id: 'sodium', name: 'Sodium', version: '0.6.5' });
  // 휴지통이 없는 드라이브
  manager.trash = async () => {
    throw new Error('휴지통 없음');
  };
  assert.deepEqual(await ensure(), { ...NOTHING, added: TITLES.filter((title) => title !== 'Sodium'), replaced: [replaced('Sodium', 'my-sodium.jar', false)] });
  assert.deepEqual(names(), [...pinned(), 'my-sodium.jar.disabled', 'old-sodium.jar.disabled'].sort());

  downloads.length = 0;
  assert.deepEqual(await ensure(), NOTHING);
  assert.deepEqual([names(), downloads], [[...pinned(), 'my-sodium.jar.disabled', 'old-sodium.jar.disabled'].sort(), []]);

  // 다시 켜면 둘 다 켜져 게임이 켜지지 않으므로 또 끈다.
  await manager.setEnabled('my-sodium.jar.disabled', true);
  assert.deepEqual((await ensure()).replaced, [replaced('Sodium', 'my-sodium.jar', false)]);
  assert.ok(names().includes('my-sodium.jar.disabled'));

  manager.trash = trash;
  assert.deepEqual((await ensure()).replaced, [replaced('Sodium', 'my-sodium.jar.disabled'), replaced('Sodium', 'old-sodium.jar.disabled')]);
  assert.deepEqual([names(), trashed], [pinned(), ['my-sodium.jar.disabled', 'old-sodium.jar.disabled']]);
});

test('받는 동안 함께 켤 수 없는 모드를 켜면 바꾸지 않는다', async (t) => {
  const { manager, trashed, put, names, ensure } = setup(t);
  put('my-sodium.jar', { id: 'sodium', name: 'Sodium', version: '0.6.5' });
  put('iris.jar.disabled', { id: 'iris', name: 'Iris', version: '1.8.2+mc1.21.4', depends: { sodium: '0.6.x' } });
  const download = async (url, destination) => {
    const [modId] = Object.entries(PINS).find(([, pin]) => pin.url === url);
    makeJar(destination, { id: modId, name: MODS[modId].title, version: '1.0.0' });

    if (modId === 'sodium') {
      await manager.setEnabled('iris.jar.disabled', true);
    }
  };
  assert.deepEqual(await ensure({ download }), { ...NOTHING, added: TITLES.filter((title) => title !== 'Sodium') });
  assert.deepEqual([trashed, names().filter((name) => /sodium|iris|\.new$/.test(name))], [[], ['iris.jar', 'my-sodium.jar']]);
});

/** 다른 프로그램이 읽기까지 막아서 무슨 모드인지 알 수 없게 된 파일. 돌려준 것의 restore() 를 부르면 다시 읽힌다. */
function lock(t, manager, fileName) {
  const { read } = manager.metadata;
  return t.mock.method(manager.metadata, 'read', function (file, stat) {
    return file.includes(fileName) ? Promise.resolve({ unreadable: true }) : read.call(this, file, stat);
  }).mock;
}

test('잠겨서 읽지 못한 모드가 있으면 이번에는 넣지도 바꾸지도 않는다', async (t) => {
  const env = setup(t);
  const { manager, downloads, trashed, put, names, ensure } = env;
  await putPinned(env, 'lithium');
  put('my-sodium.jar', { id: 'sodium', name: 'Sodium', version: '0.6.5' });
  put('iris.jar', { id: 'iris', name: 'Iris', version: '1.8.2+mc1.21.4', depends: { sodium: '0.6.x' } });
  const before = names();
  const locked = lock(t, manager, 'iris.jar');
  assert.deepEqual(await ensure(), NOTHING);
  assert.deepEqual([downloads, trashed, names()], [[], [], before]);
  locked.restore();

  // 잠긴 것이 꺼 둔 같은 모드일 수도 있다. 모르고 넣으면 사용자가 꺼 둔 것이 켜진 채 들어간다.
  await manager.setEnabled('iris.jar', false);
  await manager.setEnabled('my-sodium.jar', false);
  const lockedOff = lock(t, manager, 'my-sodium.jar');
  assert.deepEqual(await ensure(), NOTHING);
  lockedOff.restore();
  const { added, replaced: swapped } = await ensure();
  assert.deepEqual([added, swapped], [TITLES.filter((title) => !/Sodium|Lithium/.test(title)), [replaced('Lithium', PINS.lithium.fileName, null), replaced('Sodium', 'my-sodium.jar.disabled')]]);
  assert.deepEqual(names(), [...pinned('sodium'), 'iris.jar.disabled'].sort());

  // 런처의 것이 이미 있으면 그것도 치우지 않는다. 읽지 못한 모드와 맞는 쪽이 런처의 것일 수 있다 (Fabric 은 맞는 쪽을 쓴다).
  await manager.setEnabled(`${PINS.sodium.fileName}.disabled`, true);
  await manager.setEnabled('iris.jar.disabled', true);
  put('my-sodium.jar', { id: 'sodium', name: 'Sodium', version: '0.6.5' });
  const lockedAgain = lock(t, manager, 'iris.jar');
  assert.deepEqual(await ensure(), NOTHING);
  assert.deepEqual(names(), [...pinned(), 'iris.jar', 'my-sodium.jar'].sort());

  // 읽을 수 있게 되면 그 모드에 맞춰 정한다. 이 Iris 는 고정한 판과 함께 켤 수 없으므로 직접 넣은 것만 남는다.
  lockedAgain.restore();
  assert.deepEqual(await ensure(), NOTHING);
  assert.deepEqual(names(), [...pinned().filter((name) => !name.startsWith('sodium-')), 'iris.jar', 'my-sodium.jar'].sort());
});

test('받는 동안 잠긴 모드가 생기면 받은 것을 놓지 않는다', async (t) => {
  const { manager, put, names, ensure } = setup(t);
  put('sodium-old.jar', { id: 'sodium', name: 'Sodium', version: '0.6.12+mc1.21.4' });
  await manager.record('sodium-old.jar', { source: 'performance', modId: 'sodium' });
  let locked;
  const download = async (url, destination) => {
    // 탐색기가 mods 폴더로 복사하고 있는 jar
    if (!locked) {
      put('copying.jar', { id: 'vulkanmod', name: 'VulkanMod', version: '0.5.5' });
      locked = lock(t, manager, 'copying.jar');
    }

    makeJar(destination, { id: 'x' });
  };
  assert.deepEqual(await ensure({ download }), NOTHING);
  assert.deepEqual(names(), ['copying.jar', 'sodium-old.jar']);
});

test('받는 동안 직접 넣은 것도 바꿀 수 없으면 건드리지 않는다', async (t) => {
  for (const old of [null, 'sodium-old.jar']) {
    const { manager, trashed, put, names, ensure } = setup(t);

    if (old) {
      put(old, { id: 'sodium', name: 'Sodium', version: '0.6.9' });
      await manager.record(old, { source: 'performance', modId: 'sodium' });
    }

    const download = async (url, destination) => {
      const [modId] = Object.entries(PINS).find(([, pin]) => pin.url === url);
      makeJar(destination, { id: modId, name: MODS[modId].title, version: '1.0.0' });

      if (modId === 'sodium') {
        put('my-sodium.jar', { id: 'sodium', name: 'Sodium', version: '0.6.5' });
        put('iris.jar', { id: 'iris', name: 'Iris', version: '1.8.2+mc1.21.4', depends: { sodium: '0.6.x' } });
      }
    };
    assert.deepEqual(await ensure({ download }), { ...NOTHING, added: TITLES.filter((title) => title !== 'Sodium') });
    // 바꿀 수 없으므로 직접 넣은 것을 쓰고 런처의 것은 치운다.
    assert.deepEqual([trashed, names().filter((name) => /sodium|\.new$/.test(name))], [[], ['my-sodium.jar']]);
    assert.deepEqual(await ensure(), NOTHING);
  }
});

test('바꾸는 도중에 런처가 꺼져도 다음 플레이가 켜고 꺼 둔 그대로 마저 바꾼다', async (t) => {
  const own = { id: 'sodium', name: 'Sodium', version: '0.6.0' };
  const aside = PINS.sodium.fileName.replace('.jar', ' (1).jar');

  for (const [files, off] of [
    [{ [aside]: own }, []], // 이름이 같은 것을 비켜 둔 뒤
    [{ [PINS.sodium.fileName]: null, 'my-sodium.jar': own }, []], // 새 파일을 놓은 뒤
    [{ [PINS.sodium.fileName]: null, 'my-sodium.jar.disabled': own }, []], // 직접 넣은 것을 끈 뒤
    [{ [`${PINS.sodium.fileName}.disabled`]: null, 'my-sodium.jar.disabled': own }, ['sodium']], // 꺼 둔 것이었으면
  ]) {
    const { manager, trashed, put, names, ensure } = setup(t);
    await manager.record(PINS.sodium.fileName, { source: 'performance', modId: 'sodium' });
    Object.entries(files).forEach(([fileName, metadata]) => put(fileName, metadata || { id: 'sodium', name: 'Sodium', version: '0.6.13' }));
    assert.equal((await ensure()).replaced.length, 1);
    assert.deepEqual([names(), trashed.length], [pinned(...off), 1], JSON.stringify(files));
  }
});

test('고정한 판과 함께 켤 수 없는 모드가 켜져 있으면 직접 넣은 것을 바꾸지 않는다 (켜지던 게임이 켜지지 않게 된다)', async (t) => {
  for (const other of [
    { id: 'iris', version: '1.8.6+mc1.21.4', depends: { sodium: '0.6.x' } }, // 고정한 Sodium 이 이 판의 Iris 와 함께 켤 수 없다고 적었다
    { id: 'extra', version: '1', depends: { sodium: '=0.6.5' } }, // 다른 판이 있어야 한다
    { id: 'old', version: '1', breaks: { sodium: '>=0.6.13' } }, // 고정한 판과 함께 켤 수 없다고 적었다
  ]) {
    const { manager, asked, downloads, trashed, put, ensure, find } = setup(t);
    put('my-sodium.jar', { id: 'sodium', name: 'Sodium', version: '0.6.5+mc1.21.4' });
    put('my-lithium.jar', { id: 'lithium', name: 'Lithium', version: '0.15.0' });
    put('other.jar', { name: '다른 모드', ...other });
    assert.deepEqual(await ensure(), { ...NOTHING, added: TITLES.filter((title) => !['Sodium', 'Lithium'].includes(title)), replaced: [replaced('Lithium', 'my-lithium.jar')] }, other.id);
    assert.deepEqual((await find('sodium')).map((mod) => [mod.fileName, mod.enabled, mod.performance]), [['my-sodium.jar', true, null]]);
    assert.equal(downloads.includes('sodium'), false);
    assert.deepEqual(trashed, ['my-lithium.jar.disabled']);

    // 그 모드를 끄면 바꾼다.
    await manager.setEnabled('other.jar', false);
    assert.deepEqual(await ensure(), { ...NOTHING, replaced: [replaced('Sodium', 'my-sodium.jar')] });
    assert.deepEqual(asked, [], '바꾸지 않을 모드의 판은 묻지 않는다');
  }
});

test('1.20.1: 직접 넣은 Sodium 과 Indium 은 함께 바꾸고, 하나를 바꿀 수 없으면 둘 다 둔다', async (t) => {
  const own = (put) => {
    put('my-sodium.jar', { id: 'sodium', name: 'Sodium', version: '0.5.3' });
    put('my-indium.jar', { id: 'indium', name: 'Indium', version: '1.0.27+mc1.20.1', depends: { sodium: '~0.5.3' } });
  };
  const both = setup(t, '1.20.1');
  own(both.put);
  // 옛 Indium 이 옛 Sodium 을 필요로 해도, 함께 바뀔 것이므로 고정한 판을 쓴다.
  assert.deepEqual((await both.ensure()).replaced, [replaced('Sodium', 'my-sodium.jar'), replaced('Indium', 'my-indium.jar')]);
  assert.deepEqual(both.asked, []);
  const { sodium, indium } = FILES['1.20.1'];
  assert.deepEqual([...(await both.find('sodium')), ...(await both.find('indium'))].map((mod) => [mod.fileName, mod.enabled]), [[sodium.fileName, true], [indium.fileName, true]]);

  for (const other of [
    { id: 'iris', name: 'Iris', version: '1.6.11', depends: { sodium: '0.5.3' } },
    { id: 'fabric-api', name: 'Fabric API', version: '0.88.1+1.20.1' },
  ]) {
    const { asked, put, trashed, ensure, find } = setup(t, '1.20.1');
    own(put);
    put('other.jar', other);
    assert.deepEqual([(await ensure()).replaced, asked], [[], []]);
    assert.deepEqual([...(await find('sodium')), ...(await find('indium'))].map((mod) => [mod.fileName, mod.enabled]), [['my-sodium.jar', true], ['my-indium.jar', true]], other.id);
    assert.deepEqual(trashed, []);
  }

  // Indium 의 파일만 바꿀 수 없어도(다른 프로그램이 쓰는 중) 둘 다 그대로다.
  const locked = setup(t, '1.20.1');
  own(locked.put);
  const blocked = path.join(locked.manager.modsDir, 'my-indium.jar.disabled');
  fs.mkdirSync(path.join(blocked, '안'), { recursive: true });
  assert.deepEqual((await locked.ensure()).kept, ['Sodium', 'Indium']);
  assert.deepEqual([...(await locked.find('sodium')), ...(await locked.find('indium'))].map((mod) => [mod.fileName, mod.enabled]), [['my-sodium.jar', true], ['my-indium.jar', true]]);
  assert.deepEqual(locked.trashed, []);

  // Indium 이 들어 있는 다른 버전용 Sodium 이 꺼진 채 있어도, 그것까지 치우고 바꾼다.
  const mixed = setup(t, '1.20.1');
  own(mixed.put);
  mixed.put('new-sodium.jar.disabled', { id: 'sodium', name: 'Sodium', version: '0.6.13+mc1.21.4', provides: ['indium'] });
  assert.equal((await mixed.ensure()).replaced.length, 3);
  assert.deepEqual([...(await mixed.find('sodium')), ...(await mixed.find('indium'))].map((mod) => [mod.fileName, mod.enabled]), [[sodium.fileName, true], [indium.fileName, true]]);

  // Sodium 만 직접 넣었으면 Indium 은 런처가 넣는다.
  const alone = setup(t, '1.20.1');
  alone.put('my-sodium.jar', { id: 'sodium', name: 'Sodium', version: '0.5.8+mc1.20.1' });
  assert.deepEqual(await alone.ensure(), { ...NOTHING, added: titlesOf('1.20.1').filter((title) => title !== 'Sodium'), replaced: [replaced('Sodium', 'my-sodium.jar')] });
  assert.deepEqual((await alone.find('indium')).map((mod) => mod.enabled), [true]);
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

test('끈 까닭을 적지 못하면 끄지 않고, 끄지 못하면 까닭을 남기지 않는다', async (t) => {
  const { manager, put, ensure, find } = setup(t);
  await ensure();
  put('canvas.jar', { id: 'canvas', name: 'Canvas', version: '0.5' });
  const state = async () => (await find('sodium')).map(({ enabled, performance: { clash } }) => [enabled, clash]);

  // 까닭 없이 꺼지면 사용자가 끈 것으로 보여서, Canvas 를 지워도 다시 켜지지 않는다.
  const unwritable = t.mock.method(manager, 'changeIndex', async () => {
    throw new Error('적을 수 없음');
  });
  assert.deepEqual(await ensure(), NOTHING);
  assert.deepEqual(await state(), [[true, null]]);
  unwritable.mock.restore();

  // 끄는 이름의 자리에 폴더가 있어서 이름을 바꿀 수 없다.
  const blocked = path.join(manager.modsDir, `${PINS.sodium.fileName}.disabled`);
  fs.mkdirSync(path.join(blocked, '안'), { recursive: true });
  assert.deepEqual(await ensure(), NOTHING);
  assert.deepEqual([await state(), (await manager.readIndex()).files[PINS.sodium.fileName].clash], [[[true, null]], undefined]);
  fs.rmSync(blocked, { recursive: true });

  // 까닭을 적고 끄기 전에 런처가 꺼졌으면, 켜져 있는 동안에는 충돌로 꺼졌다고 하지 않는다.
  await manager.changeIndex((files) => (files[PINS.sodium.fileName].clash = 'Canvas'));
  assert.deepEqual(await state(), [[true, null]]);
  assert.deepEqual((await ensure()).off, [{ title: 'Sodium', other: 'Canvas' }]);
  assert.deepEqual(await state(), [[false, 'Canvas']]);
  await manager.remove('canvas.jar');
  assert.deepEqual((await ensure()).on, ['Sodium']);
});

test('충돌하던 모드가 잠겨서 읽히지 않는 동안에는 없어졌다고 보고 다시 켜지 않는다', async (t) => {
  const { manager, put, ensure, find } = setup(t);
  put('renderer.jar', { id: 'renderer', name: '렌더러', version: '1', breaks: { sodium: '*' } });
  assert.deepEqual((await ensure()).off, [{ title: 'Sodium', other: '렌더러' }]);
  const locked = lock(t, manager, 'renderer.jar');
  assert.deepEqual(await ensure(), NOTHING);
  assert.deepEqual((await find('sodium')).map(({ enabled, performance: { clash } }) => [enabled, clash]), [[false, '렌더러']]);
  locked.restore();
  await manager.remove('renderer.jar');
  assert.deepEqual(await ensure(), { ...NOTHING, on: ['Sodium'] });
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
  put('sodium-old.jar.disabled', { id: 'sodium', name: 'Sodium', version: '0.6.12+mc1.21.4', breaks: { canvas: '*' } });
  await manager.record('sodium-old.jar', { source: 'performance', modId: 'sodium', clash: 'Canvas' });
  await ensure();
  assert.ok(names().includes(`${PINS.sodium.fileName}.disabled`));
  await manager.remove('canvas.jar');
  assert.deepEqual((await ensure()).on, ['Sodium']);
});

test('충돌로 꺼 둔 것이 있는데 같은 모드를 꺼 둔 채 직접 넣어도, 충돌하던 모드가 없어지면 다시 켠다', async (t) => {
  const { asked, trashed, put, names, ensure } = setup(t);
  await ensure();
  put('clash.jar', { id: 'clash', name: '충돌', version: '1', breaks: { lithium: '*' } });
  assert.equal((await ensure()).off.length, 1);
  put('my-lithium.jar.disabled', { id: 'lithium', name: 'Lithium', version: '9' });
  assert.deepEqual(await ensure(), NOTHING);
  assert.deepEqual(trashed, []);
  put('clash.jar', { id: 'clash', name: '충돌', version: '2' });
  assert.deepEqual(await ensure(), { ...NOTHING, replaced: [replaced('Lithium', 'my-lithium.jar.disabled')], on: ['Lithium'] });
  assert.deepEqual(names(), [...pinned(), 'clash.jar'].sort());
  assert.deepEqual(asked, [], '다른 판을 필요로 하는 것이 아니면 플레이할 때마다 묻지 않는다');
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

  // Iris 는 Sodium 이 있어야 한다. Embeddium 은 Sodium 을 대신할 것을 jar 안에 갖고 있으므로 꺼도 되고, VulkanMod 는 없으므로 끄지 않는다.
  for (const [modId, off] of [['embeddium', ['sodium', 'indium']], ['vulkanmod', ['immediatelyfast']]]) {
    const { put, ensure, find } = setup(t, '1.20.1');
    put('renderer.jar', { id: modId, name: '다른 렌더러', version: '1' });
    await ensure();
    assert.deepEqual((await find('sodium')).map((mod) => mod.enabled), [false]);
    put('iris.jar', { id: 'iris', name: 'Iris', version: '1.7.6+mc1.20.1', depends: { sodium: ['0.5.x'] } });
    await ensure();

    for (const id of Object.keys(FILES['1.20.1'])) {
      assert.deepEqual((await find(id)).map((mod) => mod.enabled), [!off.includes(id)], `${modId} 와 Iris: ${id}`);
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

test('바꾸지 않은 Sodium 이 Indium 이 받는 판이 아니면 Indium 을 꺼 두고, 바꾸게 되면 켠다', async (t) => {
  const { manager, put, ensure, find } = setup(t, '1.20.1');
  put('my-sodium.jar', { id: 'sodium', name: 'Sodium', version: '0.5.8+mc1.20.1' });
  put('iris.jar', { id: 'iris', name: 'Iris', version: '1.7.0', depends: { sodium: '0.5.8' } });
  assert.deepEqual(await ensure(), { ...NOTHING, added: titlesOf('1.20.1').filter((title) => title !== 'Sodium') });
  assert.deepEqual((await find('indium')).map((mod) => mod.enabled), [false]);
  await manager.remove('iris.jar');
  assert.deepEqual(await ensure(), { ...NOTHING, replaced: [replaced('Sodium', 'my-sodium.jar')] });
  assert.deepEqual((await find('indium')).map((mod) => mod.enabled), [true]);
});

test('직접 넣은 Indium 이 지금의 Sodium 을 받지 않는 판이면, 쓰이고 있는 런처의 Indium 을 치우지 않는다', async (t) => {
  const { put, ensure, find } = setup(t, '1.20.1');
  // 진짜 조건: Iris 1.7.5 때문에 Sodium 0.5.11 을 바꿀 수 없고, Indium 1.0.32 는 0.5.9 와 0.5.10 만 받는다.
  put('my-sodium.jar', { id: 'sodium', name: 'Sodium', version: '0.5.11+mc1.20.1' });
  put('iris.jar', { id: 'iris', name: 'Iris', version: '1.7.5+mc1.20.1', depends: { sodium: ['0.5.10', '0.5.11'] } });
  await ensure();
  const state = async () => (await find('indium')).map((mod) => [mod.version, mod.enabled]).sort();
  assert.deepEqual(await state(), [['1.0.36+mc1.20.1', true]]);
  put('my-indium.jar', { id: 'indium', name: 'Indium', version: '1.0.32+mc1.20.1', depends: { sodium: ['0.5.9', '0.5.10'] } });
  assert.deepEqual(await ensure(), NOTHING);
  assert.deepEqual(await state(), [['1.0.32+mc1.20.1', true], ['1.0.36+mc1.20.1', true]]);

  // 받는 판이면 그것을 쓰고 런처의 것은 치운다.
  put('my-indium.jar', { id: 'indium', name: 'Indium', version: '1.0.34+mc1.20.1', depends: { sodium: '~0.5.10' } });
  assert.deepEqual(await ensure(), NOTHING);
  assert.deepEqual(await state(), [['1.0.34+mc1.20.1', true]]);
});

test('직접 넣은 Indium 을 쓸 수 있는지는 이번에 넣은 Sodium 의 판으로 본다', async (t) => {
  // 진짜 조건: Noxesium 0.1.9 는 Sodium 0.5.3 이 있어야 하고, Indium 1.0.27 은 그 판을, 1.0.36 은 0.5.11 부터 받는다.
  const { manager, put, ensure, find } = setupReleases(t, [sodiumRelease('0.5.3', 'release', 'sodium-fabric-mc1.20.1-0.5.3.jar')], '1.20.1');
  const { fileName, modVersion } = FILES['1.20.1'].indium;
  put(fileName, { id: 'indium', name: 'Indium', version: modVersion, depends: { sodium: '~0.5.11' } });
  await manager.record(fileName, { source: 'performance', modId: 'indium' });
  put('my-indium.jar', { id: 'indium', name: 'Indium', version: '1.0.27+mc1.20.1', depends: { sodium: '~0.5.3' } });
  put('noxesium.jar', { id: 'noxesium', name: 'Noxesium', version: '0.1.9', depends: { sodium: '0.5.3' } });
  await ensure();
  assert.deepEqual([...(await find('sodium')), ...(await find('indium'))].map((mod) => [mod.version, mod.enabled]), [['0.5.3', true], ['1.0.27+mc1.20.1', true]]);
});

test('Sodium 을 두 판 켜 두었으면 Indium 은 다른 모드와 맞아서 실제로 쓰이는 판을 따른다', async (t) => {
  const { manager, put, ensure, find } = setup(t, '1.20.1');
  // 진짜 조건: Iris 1.7.0 은 Sodium 0.5.8 만, Indium 1.0.36 은 0.5.11 부터 받는다. 0.5.11 이 켜져 있다고 Indium 까지 켜면 맞는 판이 없어서 게임이 켜지지 않는다.
  put('sodium-0.5.8.jar', { id: 'sodium', name: 'Sodium', version: '0.5.8+mc1.20.1' });
  put('sodium-0.5.11.jar', { id: 'sodium', name: 'Sodium', version: '0.5.11+mc1.20.1' });
  put('iris.jar', { id: 'iris', name: 'Iris', version: '1.7.0+mc1.20.1', depends: { sodium: '0.5.8' } });
  const indium = async () => (await find('indium')).map(({ enabled, performance: { needs } }) => [enabled, needs]);
  await ensure();
  assert.deepEqual(await indium(), [[false, 'Sodium']]);

  // Iris 가 없으면 새 판이 쓰인다.
  await manager.setEnabled('iris.jar', false);
  await followNeeds(manager);
  assert.deepEqual(await indium(), [[true, null]]);

  // 새 판이 다른 Minecraft 버전용이면 쓰이지 않는다.
  put('sodium-0.5.11.jar', { id: 'sodium', name: 'Sodium', version: '0.5.11+mc1.20.4', depends: { minecraft: '1.20.4' } });
  await followNeeds(manager);
  assert.deepEqual(await indium(), [[false, 'Sodium']]);
  put('sodium-0.5.11.jar', { id: 'sodium', name: 'Sodium', version: '0.5.11+mc1.20.1' });
  await followNeeds(manager);

  // 잠겨서 읽지 못한 모드가 있어 어느 판이 쓰일지 알 수 없으면 켜고 꺼 둔 대로 둔다.
  const locked = lock(t, manager, 'iris.jar');
  await manager.setEnabled('iris.jar.disabled', true);
  await followNeeds(manager);
  assert.deepEqual(await indium(), [[true, null]]);
  locked.restore();
  await followNeeds(manager);
  assert.deepEqual(await indium(), [[false, 'Sodium']]);
  lock(t, manager, 'iris.jar');
  await followNeeds(manager);
  assert.deepEqual(await indium(), [[false, 'Sodium']]);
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
  return { ...env, asked, fetched, ensure: (options) => env.ensure({ download, listVersions, ...options }) };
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

  // 그 모드가 잠겨서 읽히지 않는다고 고정한 판으로 돌아가면, 잠금이 풀린 뒤 켜지는 게임이 켜지지 않는다.
  const locked = lock(t, manager, 'extra.jar');
  assert.deepEqual(await ensure(), NOTHING);
  assert.deepEqual([asked.length, fetched.length], [1, 1]);
  locked.restore();

  put('extra.jar', { id: 'extra', name: 'Extra', version: '2', depends: { sodium: ['>=0.6.13'] } });
  assert.deepEqual(await ensure(), NOTHING);
  assert.deepEqual(names(), [...pinned(), 'extra.jar'].sort());
});

test('같은 모드를 두 판 켜 두었는데 고정한 판이 둘 다와 맞지 않으면, 둘 다 받는 판을 먼저 찾는다', async (t) => {
  const versions = ['0.5.14', '0.5.13', '0.5.12', '0.5.11', '0.5.8'].map((version) => sodiumRelease(`${version}+mc1.20.1`));

  for (const [conditions, expected] of [
    // 진짜 조건: Iris 1.7.5 는 0.5.10 과 0.5.11 만 받고, 1.6.7 은 아무것도 적지 않았다. 고정한 0.5.13 은 1.7.6 보다 옛 Iris 를 모두 거절한다.
    [[undefined, { sodium: ['0.5.10', '0.5.11'] }], '0.5.11+mc1.20.1'],
    // 둘 다 받는 판이 없으면 어느 한쪽이 받는 가장 새 판
    [[{ sodium: '0.5.8' }, { sodium: '0.5.11' }], '0.5.11+mc1.20.1'],
    // 그것이 고정한 판이면 더 새 판이 있어도 고정한 판
    [[{ sodium: '0.5.x' }, { sodium: '0.7.0' }], '0.5.13+mc1.20.1'],
  ]) {
    const { put, ensure, find, asked } = setupReleases(t, versions, '1.20.1');
    ['1.6.7', '1.7.5'].forEach((version, index) => put(`iris-${version}.jar`, { id: 'iris', name: 'Iris', version, depends: conditions[index] }));
    await ensure();
    assert.deepEqual((await find('sodium')).map((mod) => [mod.version, mod.enabled]), [[expected, true]]);
    assert.equal(asked.length, 1, '목록은 한 번만 묻는다');
  }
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

test('지우지 못한 런처의 예전 파일이 함께 있어도, 켜져 있던 것은 켜진 채 고정한 판 하나만 남는다', async (t) => {
  for (const [pinnedOff, oldOff] of [[true, false], [false, true], [false, false], [true, true]]) {
    const { manager, downloads, trashed, put, names, ensure } = setup(t);
    await ensure();
    downloads.length = 0;
    put('sodium-old.jar', { id: 'sodium', name: 'Sodium', version: '0.6.12+mc1.21.4' });
    await manager.record('sodium-old.jar', { source: 'performance', modId: 'sodium' });
    await Promise.all([pinnedOff && manager.setEnabled(PINS.sodium.fileName, false), oldOff && manager.setEnabled('sodium-old.jar', false)]);
    assert.deepEqual(await ensure(), NOTHING);
    assert.deepEqual([names(), downloads, trashed], [pinnedOff && oldOff ? pinned('sodium') : pinned(), [], []]);
  }
});

test('런처가 고정한 판을 올려도, 새 판이 켜 둔 다른 모드를 거절하면 예전 판을 그대로 둔다', async (t) => {
  const { manager, asked, put, names, ensure } = setup(t);
  put('sodium-old.jar', { id: 'sodium', name: 'Sodium', version: '0.6.12+mc1.21.4' });
  await manager.record('sodium-old.jar', { source: 'performance', modId: 'sodium' });
  // Iris 는 0.6 을 모두 받는다고 적었지만, 고정한 0.6.13 이 1.8.7 보다 옛 Iris 와는 함께 켤 수 없다고 적었다.
  put('iris.jar', { id: 'iris', name: 'Iris', version: '1.8.5+mc1.21.4', depends: { sodium: '0.6.x' } });
  await ensure();
  assert.deepEqual(names().filter((name) => name.startsWith('sodium')), ['sodium-old.jar']);

  put('iris.jar', { id: 'iris', name: 'Iris', version: '1.8.8+mc1.21.4', depends: { sodium: '0.6.x' } });
  await ensure();
  assert.deepEqual(names().filter((name) => name.startsWith('sodium')), [PINS.sodium.fileName]);
  assert.deepEqual(asked, []);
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

  // 다른 모드에 맞춰 넣은 판은 고정한 해시가 없으므로 Modrinth 에 물어 견준다. 더 새 판이 있어도 그 판을 다시 받고, 물을 수 없으면 그대로 둔다.
  const releases = ['0.6.15', '0.6.14'].map((version) => sodiumRelease(`${version}+mc1.21.4`));
  const fitted = setupReleases(t, releases.slice(1));
  fitted.put('extra.jar', { id: 'extra', name: 'Extra', version: '1', depends: { sodium: '>=0.6.14' } });
  await fitted.ensure();
  const file = path.join(fitted.manager.modsDir, 'sodium-fabric-0.6.14+mc1.21.4.jar');
  fs.writeFileSync(file, '깨진 파일');
  fitted.fetched.length = 0;
  await fitted.ensure({ repair: true, listVersions: async () => null });
  assert.equal(fs.readFileSync(file, 'utf8'), '깨진 파일');
  await fitted.ensure({ repair: true, listVersions: async () => releases });
  assert.deepEqual(fitted.fetched.filter((name) => name.startsWith('sodium')), ['sodium-fabric-0.6.14+mc1.21.4.jar']);
  assert.deepEqual((await fitted.find('sodium')).map((mod) => [mod.version, mod.performance.modId]), [['0.6.14+mc1.21.4', 'sodium']]);

  // 충돌로 꺼 둔 것도 다시 받는다. Embeddium 과의 충돌은 Sodium 의 jar 에 적혀 있지 않고 런처의 목록에만 있다.
  const clashing = setup(t, '1.20.1');
  clashing.put('embeddium.jar', { id: 'embeddium', name: 'Embeddium', version: '1' });
  await clashing.ensure();
  clashing.downloads.length = 0;
  assert.deepEqual(await clashing.ensure({ repair: true }), NOTHING);
  assert.deepEqual(clashing.downloads.sort(), Object.keys(FILES['1.20.1']).sort());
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
      // 직접 넣은 것을 바꿀 때 판이 서로 맞아야 하는 짝은 Sodium 과 Indium 뿐이라고 본다 (performance-mods.js 의 PAIR).
      assert.deepEqual(Object.keys(pin.breaks || {}).filter((id) => Object.hasOwn(MODS, id) && !(modId === 'sodium' && id === 'indium')), [], modId);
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

    // 성능 모드끼리의 breaks 는 플레이할 때 보지 않으므로 여기서 본다. 고정 목록에 옮겨 적은 것도 그 파일의 것과 같아야 한다.
    const metadata = await Promise.all(mods.map((mod) => manager.metadataOf(mod.fileName)));

    for (const { id, breaks } of metadata.filter((mod) => Object.hasOwn(FILES[minecraft], mod.id))) {
      assert.deepEqual(FILES[minecraft][id].breaks, breaks, id);
    }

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
