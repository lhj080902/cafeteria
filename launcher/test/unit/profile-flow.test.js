'use strict';

const assert = require('node:assert/strict');
const crypto = require('node:crypto');
const fs = require('node:fs');
const path = require('node:path');
const { test } = require('node:test');
const { LauncherError } = require('../../src/main/errors');
const { ModManager } = require('../../src/main/mods');
const { PROFILE_EXTENSION, exportProfile: exportProfileFor } = require('../../src/main/profile');
const flowApi = require('../../src/main/profile-flow');
const { makeJar, tempDir } = require('./helpers');

/** 고른 프로필의 버전과 Cafeteria 모드 여부를 넘겨야 한다. 따로 말하지 않은 테스트는 1.21.4 프로필이다. */
const exportProfile = (options) => exportProfileFor({ minecraft: '1.21.4', ...options });
const exportFlow = (options) => flowApi.exportFlow({ minecraft: '1.21.4', cafeteria: true, ...options });
const createProfileImport = (options) => flowApi.createProfileImport({ minecraft: () => '1.21.4', cafeteria: () => true, ...options });

const SETTINGS = { modules: { zoom: { enabled: true, settings: { zoom_factor: 6 } } } };

/** 대화상자 대신 넣는 가짜 함수. 정해 둔 답을 돌려주고, 불릴 때마다 받은 인수를 적어 둔다. */
function recorder(answer) {
  const calls = [];
  const fn = async (...args) => {
    calls.push(args);
    return answer;
  };

  fn.calls = calls;
  return fn;
}

/** main.js 의 exclusive 처럼 한 번에 하나만 돌린다. */
function exclusiveLock() {
  let running = false;

  const exclusive = async (task) => {
    if (running) {
      throw new LauncherError('BUSY', '이미 준비하고 있습니다. 잠시만 기다려 주세요.');
    }

    running = true;

    try {
      return await task();
    } finally {
      running = false;
    }
  };

  exclusive.running = () => running;
  return exclusive;
}

/** 다른 작업이 돌고 있어서 아무것도 시작하지 못하는 exclusive. */
async function busy() {
  throw new LauncherError('BUSY', '이미 준비하고 있습니다. 잠시만 기다려 주세요.');
}

/** 어떤 파일도 모르는 Modrinth. 내보내는 모드가 전부 파일째 들어간다. */
const unknownToModrinth = async () => ({});

/** 보내는 쪽 게임 폴더: 켜 둔 모드 하나(이름이 jarName 인 jar)와 저장된 Cafeteria 설정. */
function senderWorld(t, { jarName = 'alpha-1.0.jar', id = 'alpha', title = 'Alpha' } = {}) {
  const gameDir = tempDir(t);
  const manager = new ModManager(gameDir);
  const jar = makeJar(path.join(manager.modsDir, jarName), { id, name: title, version: '1.0' });
  fs.mkdirSync(path.join(gameDir, 'config'), { recursive: true });
  fs.writeFileSync(path.join(gameDir, 'config', 'cafeteria.json'), JSON.stringify(SETTINGS));

  return { gameDir, manager, jar, jarName };
}

/** sender 의 구성을 (설정까지 넣어) 프로필 파일로 내보내 둔다. */
async function exportedProfile(t, sender, name = '내 PvP 세팅') {
  const filePath = path.join(tempDir(t), `받은 프로필.${PROFILE_EXTENSION}`);
  await exportProfile({ modManager: sender.manager, gameDir: sender.gameDir, filePath, name, includeSettings: true, appVersion: '1.5.0', identifyFiles: unknownToModrinth });
  return filePath;
}

/** 받는 쪽 게임 폴더: 프로필에 없는 모드 하나(delta)가 켜져 있다. */
function receiverWorld(t) {
  const gameDir = tempDir(t);
  const manager = new ModManager(gameDir);
  makeJar(path.join(manager.modsDir, 'delta-1.0.jar'), { id: 'delta', name: 'Delta', version: '1.0' });

  return { gameDir, manager, modsDir: manager.modsDir };
}

/** 받는 쪽 게임 폴더에 대고 가져오기 흐름을 만든다. 진행 상황은 progress 에 쌓인다. */
function importInto(receiver, overrides = {}) {
  const progress = [];
  const flow = createProfileImport({
    modManager: () => receiver.manager,
    gameDir: () => receiver.gameDir,
    identifyFiles: unknownToModrinth,
    isGameRunning: async () => false,
    exclusive: exclusiveLock(),
    onProgress: (step) => progress.push(step),
    ...overrides,
  });

  return { flow, progress };
}

const modFiles = (receiver) => fs.readdirSync(receiver.modsDir).sort();
const settingsOf = (world) => path.join(world.gameDir, 'config', 'cafeteria.json');
const NO_PROFILE = { code: 'NO_PROFILE', message: '적용할 모드 묶음을 먼저 골라 주세요.' };

test('내보내기 흐름: 이름이 글자가 아니면 저장할 곳을 묻지 않고 거절한다', async (t) => {
  const sender = senderWorld(t);

  for (const name of [undefined, null, 42, ['이름'], { toString: () => '이름' }]) {
    const chooseFile = recorder(path.join(tempDir(t), `out.${PROFILE_EXTENSION}`));

    await assert.rejects(
      exportFlow({ name, includeSettings: true, chooseFile, exclusive: exclusiveLock(), modManager: sender.manager, gameDir: sender.gameDir, appVersion: '1.5.0', identifyFiles: unknownToModrinth }),
      { code: 'BAD_REQUEST' },
      String(name),
    );
    assert.equal(chooseFile.calls.length, 0, String(name));
  }
});

test('내보내기 흐름: 저장 대화상자에 프로필 이름으로 만든 파일 이름을 미리 넣는다', async (t) => {
  const sender = senderWorld(t);
  const cases = [
    ['내 모드 구성', '내 모드 구성.cafeteria-profile'],
    // 파일 이름에 쓸 수 없는 글자는 뺀다.
    ['a/b\\c:d*e?f"g<h>i|j', 'abcdefghij.cafeteria-profile'],
    ['..\\..\\밖으로', '....밖으로.cafeteria-profile'],
    ['줄\n바꿈\t탭', '줄바꿈탭.cafeteria-profile'],
    ['  앞뒤 공백  ', '앞뒤 공백.cafeteria-profile'],
    // 남는 글자가 없으면 정해 둔 이름을 쓴다.
    ['', 'Cafeteria-모드묶음.cafeteria-profile'],
    ['   ', 'Cafeteria-모드묶음.cafeteria-profile'],
    ['???', 'Cafeteria-모드묶음.cafeteria-profile'],
    // 화면의 입력 칸은 60자까지지만, 그보다 긴 이름이 와도 60자에서 끊는다.
    ['가'.repeat(200), `${'가'.repeat(60)}.cafeteria-profile`],
  ];

  for (const [name, expected] of cases) {
    const chooseFile = recorder(null);
    await exportFlow({ name, includeSettings: false, chooseFile, exclusive: exclusiveLock(), modManager: sender.manager, gameDir: sender.gameDir, appVersion: '1.5.0', identifyFiles: unknownToModrinth });
    assert.deepEqual(chooseFile.calls, [[expected]], JSON.stringify(name));
  }
});

test('내보내기 흐름: 저장할 곳을 고르지 않으면 내보내지 않는다', async (t) => {
  const sender = senderWorld(t);
  const exclusive = recorder('불리면 안 된다');

  for (const answer of [null, undefined, '']) {
    const result = await exportFlow({ name: '내 모드 구성', includeSettings: true, chooseFile: recorder(answer), exclusive, modManager: sender.manager, gameDir: sender.gameDir, appVersion: '1.5.0', identifyFiles: unknownToModrinth });
    assert.equal(result, null);
  }

  assert.equal(exclusive.calls.length, 0);
});

test('내보내기 흐름: 고른 곳에 프로필을 만든다', async (t) => {
  const sender = senderWorld(t);
  const filePath = path.join(tempDir(t), `out.${PROFILE_EXTENSION}`);
  const receiver = receiverWorld(t);

  const result = await exportFlow({ name: '내 PvP 세팅', includeSettings: true, chooseFile: recorder(filePath), exclusive: exclusiveLock(), modManager: sender.manager, gameDir: sender.gameDir, appVersion: '1.5.0', identifyFiles: unknownToModrinth });
  assert.deepEqual(result, { mods: 1, embedded: ['alpha-1.0.jar'], hasSettings: true });

  // 만든 파일을 가져오기 흐름으로 읽어 본다: 이름과 설정이 들어 있다.
  const summary = await importInto(receiver).flow.choose(recorder(filePath));
  assert.equal(summary.name, '내 PvP 세팅');
  assert.equal(summary.hasSettings, true);
});

test('내보내기 흐름: 설정은 true 를 받았을 때만 넣는다', async (t) => {
  const sender = senderWorld(t);

  for (const includeSettings of ['true', 1, {}, undefined, false]) {
    const filePath = path.join(tempDir(t), `out.${PROFILE_EXTENSION}`);
    const result = await exportFlow({ name: '내 모드 구성', includeSettings, chooseFile: recorder(filePath), exclusive: exclusiveLock(), modManager: sender.manager, gameDir: sender.gameDir, appVersion: '1.5.0', identifyFiles: unknownToModrinth });
    assert.equal(result.hasSettings, false, JSON.stringify(includeSettings));
  }
});

test('내보내기 흐름: 다른 작업이 돌고 있으면 파일을 만들지 않는다', async (t) => {
  const sender = senderWorld(t);
  const filePath = path.join(tempDir(t), `out.${PROFILE_EXTENSION}`);

  await assert.rejects(
    exportFlow({ name: '내 모드 구성', includeSettings: true, chooseFile: recorder(filePath), exclusive: busy, modManager: sender.manager, gameDir: sender.gameDir, appVersion: '1.5.0', identifyFiles: unknownToModrinth }),
    { code: 'BUSY' },
  );
  assert.equal(fs.existsSync(filePath), false);
});

test('가져오기 흐름: 파일을 고르지 않으면 기억하는 프로필이 없다', async (t) => {
  const receiver = receiverWorld(t);
  const { flow } = importInto(receiver);

  assert.equal(await flow.choose(recorder(null)), null);
  assert.equal(flow.isPending(), false);
  await assert.rejects(flow.apply(true, true), NO_PROFILE);
  assert.deepEqual(modFiles(receiver), ['delta-1.0.jar']);
});

test('가져오기 흐름: 고른 프로필의 요약을 돌려주되 경로와 지문은 넘기지 않는다', async (t) => {
  const sender = senderWorld(t);
  const filePath = await exportedProfile(t, sender);
  const receiver = receiverWorld(t);
  const { flow } = importInto(receiver);

  assert.equal(flow.isPending(), false);
  const summary = await flow.choose(recorder(filePath));

  // 통째로 비교한다: 적힌 것 말고 다른 값(fingerprint, 파일 경로)이 딸려 가면 실패한다.
  assert.deepEqual(summary, {
    name: '내 PvP 세팅',
    createdWith: '1.5.0',
    hasSettings: true,
    minecraft: '1.21.4',
    crossVersion: false,
    mods: [{ title: 'Alpha', version: '1.0', fileName: 'alpha-1.0.jar', kind: 'file', size: fs.statSync(sender.jar).size, present: false }],
  });
  assert.equal(JSON.stringify(summary).includes(path.basename(filePath)), false);
  assert.equal(flow.isPending(), true);
  // 요약만 봤을 뿐이다.
  assert.deepEqual(modFiles(receiver), ['delta-1.0.jar']);
});

test('가져오기 흐름: 읽지 못하는 파일은 기억하지 않는다', async (t) => {
  const receiver = receiverWorld(t);
  const { flow } = importInto(receiver);
  const filePath = path.join(tempDir(t), `엉뚱한 파일.${PROFILE_EXTENSION}`);
  fs.writeFileSync(filePath, 'zip 이 아니다');

  await assert.rejects(flow.choose(recorder(filePath)), { code: 'BAD_PROFILE' });
  assert.equal(flow.isPending(), false);
  await assert.rejects(flow.apply(true, true), NO_PROFILE);
});

test('가져오기 흐름: 적용하면 고른 프로필이 게임 폴더에 들어가고, 적용한 프로필은 잊는다', async (t) => {
  const sender = senderWorld(t);
  const filePath = await exportedProfile(t, sender);
  const receiver = receiverWorld(t);
  const { flow, progress } = importInto(receiver);

  await flow.choose(recorder(filePath));
  const result = await flow.apply(true, true);

  assert.deepEqual(result, { installed: ['alpha-1.0.jar'], present: 0, replaced: [], disabled: ['delta-1.0.jar'], settingsApplied: true });
  assert.deepEqual(modFiles(receiver), ['alpha-1.0.jar', 'delta-1.0.jar.disabled']);
  assert.deepEqual(fs.readFileSync(path.join(receiver.modsDir, 'alpha-1.0.jar')), fs.readFileSync(sender.jar));
  assert.deepEqual(JSON.parse(fs.readFileSync(settingsOf(receiver), 'utf8')).modules, SETTINGS.modules);
  assert.deepEqual(progress.at(-1), { message: '모드 묶음을 적용했습니다.', fraction: 1 });

  assert.equal(flow.isPending(), false);
  await assert.rejects(flow.apply(true, true), NO_PROFILE);
});

test('가져오기 흐름: 체크 값은 true 를 받았을 때만 켠다', async (t) => {
  const sender = senderWorld(t);
  const filePath = await exportedProfile(t, sender);

  for (const [disableOthers, applySettings] of [['true', 1], [{}, 'yes'], [undefined, undefined], [false, false]]) {
    const receiver = receiverWorld(t);
    const { flow } = importInto(receiver);

    await flow.choose(recorder(filePath));
    const result = await flow.apply(disableOthers, applySettings);

    assert.deepEqual(result.disabled, [], JSON.stringify(disableOthers));
    assert.equal(result.settingsApplied, false, JSON.stringify(applySettings));
    assert.deepEqual(modFiles(receiver), ['alpha-1.0.jar', 'delta-1.0.jar']);
    assert.equal(fs.existsSync(settingsOf(receiver)), false);
  }
});

test('가져오기 흐름: 게임이 켜져 있으면 적용하지 않고, 고른 프로필도 잊는다', async (t) => {
  const sender = senderWorld(t);
  const filePath = await exportedProfile(t, sender);
  const receiver = receiverWorld(t);
  // 요약을 볼 때는 꺼져 있다가 적용을 누르기 전에 켜졌다.
  let running = false;
  const { flow } = importInto(receiver, { isGameRunning: async () => running });

  await flow.choose(recorder(filePath));
  running = true;

  await assert.rejects(flow.apply(true, true), { code: 'GAME_RUNNING', message: '게임이 실행 중입니다. 게임을 끈 뒤 다시 시도해 주세요.' });
  assert.deepEqual(modFiles(receiver), ['delta-1.0.jar']);
  assert.equal(fs.existsSync(settingsOf(receiver)), false);
  assert.equal(flow.isPending(), false);
});

test('가져오기 흐름: 게임이 켜져 있는지는 다른 작업을 막아 둔 채로 확인한다', async (t) => {
  const sender = senderWorld(t);
  const filePath = await exportedProfile(t, sender);
  const receiver = receiverWorld(t);
  const exclusive = exclusiveLock();
  const lockedWhenChecked = [];
  const { flow } = importInto(receiver, {
    exclusive,
    isGameRunning: async () => {
      lockedWhenChecked.push(exclusive.running());
      return false;
    },
  });

  await flow.choose(recorder(filePath));
  await flow.apply(false, false);

  // 확인한 뒤 적용을 시작하기 전에 플레이가 끼어들 틈이 없어야 한다. 시작할 때와 모드 파일을 바꾸기 직전, 두 번 확인한다.
  assert.deepEqual(lockedWhenChecked, [true, true]);
});

test('가져오기 흐름: 모드를 준비하는 사이에 게임이 켜지면 아무것도 바꾸지 않는다', async (t) => {
  const sender = senderWorld(t);
  const filePath = await exportedProfile(t, sender);
  const receiver = receiverWorld(t);
  // 적용을 시작할 때는 꺼져 있다가, 프로필의 모드를 준비하는 사이에 (런처가 막을 수 없는 공식 런처에서) 켜졌다.
  const seenWhenChecked = [];
  const { flow } = importInto(receiver, {
    isGameRunning: async () => {
      seenWhenChecked.push(modFiles(receiver));
      return seenWhenChecked.length > 1;
    },
  });

  await flow.choose(recorder(filePath));

  await assert.rejects(flow.apply(true, true), { code: 'GAME_RUNNING', message: '게임이 실행 중입니다. 게임을 끈 뒤 다시 시도해 주세요.' });
  // 두 번째 확인은 준비를 마친 뒤(mods 폴더 안에 임시 폴더가 있다), 모드 파일을 바꾸기 전이다.
  assert.equal(seenWhenChecked.length, 2);
  assert.deepEqual(seenWhenChecked[0], ['delta-1.0.jar']);
  assert.deepEqual(seenWhenChecked[1].filter((name) => !name.startsWith('.cafeteria-profile-tmp-')), ['delta-1.0.jar']);
  assert.equal(seenWhenChecked[1].length, 2);
  // 임시 폴더까지 치우고 그대로 둔다.
  assert.deepEqual(modFiles(receiver), ['delta-1.0.jar']);
  assert.equal(fs.existsSync(settingsOf(receiver)), false);
  assert.equal(flow.isPending(), false);
});

test('가져오기 흐름: 다른 작업이 돌고 있으면 적용하지 않는다', async (t) => {
  const sender = senderWorld(t);
  const filePath = await exportedProfile(t, sender);
  const receiver = receiverWorld(t);
  const { flow } = importInto(receiver, { exclusive: busy });

  await flow.choose(recorder(filePath));

  await assert.rejects(flow.apply(true, true), { code: 'BUSY' });
  assert.deepEqual(modFiles(receiver), ['delta-1.0.jar']);
  assert.equal(flow.isPending(), false);
});

test('가져오기 흐름: 요약을 본 뒤에 파일이 바뀌면 적용하지 않는다', async (t) => {
  const sender = senderWorld(t);
  const filePath = await exportedProfile(t, sender);
  const receiver = receiverWorld(t);
  const { flow } = importInto(receiver);

  const summary = await flow.choose(recorder(filePath));
  assert.deepEqual(summary.mods.map((mod) => mod.fileName), ['alpha-1.0.jar']);

  // 같은 자리에 다른 프로필(다른 모드가 든 올바른 프로필)을 바꿔 놓는다.
  const other = senderWorld(t, { jarName: 'omega-9.9.jar', id: 'omega', title: 'Omega' });
  fs.copyFileSync(await exportedProfile(t, other), filePath);

  await assert.rejects(flow.apply(true, true), { code: 'PROFILE_CHANGED' });
  assert.deepEqual(modFiles(receiver), ['delta-1.0.jar']);
  assert.equal(flow.isPending(), false);
});

test('가져오기 흐름: 적용하지 않고 그만두면 고른 프로필을 잊는다', async (t) => {
  const sender = senderWorld(t);
  const filePath = await exportedProfile(t, sender);
  const receiver = receiverWorld(t);
  const { flow } = importInto(receiver);

  await flow.choose(recorder(filePath));
  flow.cancel();

  assert.equal(flow.isPending(), false);
  await assert.rejects(flow.apply(true, true), NO_PROFILE);
  assert.deepEqual(modFiles(receiver), ['delta-1.0.jar']);
});

test('가져오기 흐름: 다시 고르기 시작하면 앞서 고른 프로필은 잊는다', async (t) => {
  const filePath = await exportedProfile(t, senderWorld(t));
  const broken = path.join(tempDir(t), `엉뚱한 파일.${PROFILE_EXTENSION}`);
  fs.writeFileSync(broken, 'zip 이 아니다');

  // 두 번째로 고르다가 그만뒀거나(null), 고른 파일을 읽지 못했다. 화면에는 앞서 고른 프로필의 요약이 더는 없다.
  const secondTries = [
    ['파일을 고르지 않음', (flow) => flow.choose(recorder(null)).then((summary) => assert.equal(summary, null))],
    ['읽지 못하는 파일', (flow) => assert.rejects(flow.choose(recorder(broken)), { code: 'BAD_PROFILE' })],
  ];

  for (const [name, secondTry] of secondTries) {
    const receiver = receiverWorld(t);
    const { flow } = importInto(receiver);

    await flow.choose(recorder(filePath));
    assert.equal(flow.isPending(), true, name);
    await secondTry(flow);

    assert.equal(flow.isPending(), false, name);
    await assert.rejects(flow.apply(true, true), NO_PROFILE, name);
    assert.deepEqual(modFiles(receiver), ['delta-1.0.jar'], name);
  }

  // 파일을 고르는 대화상자가 떠 있는 동안에도 이미 잊은 상태다.
  const receiver = receiverWorld(t);
  const { flow } = importInto(receiver);
  await flow.choose(recorder(filePath));
  let pendingWhileChoosing;
  await flow.choose(async () => {
    pendingWhileChoosing = flow.isPending();
    return null;
  });
  assert.equal(pendingWhileChoosing, false);
});

test('가져오기 흐름: 다시 고르면 마지막에 요약을 본 프로필을 적용한다', async (t) => {
  const first = await exportedProfile(t, senderWorld(t));
  const second = await exportedProfile(t, senderWorld(t, { jarName: 'omega-9.9.jar', id: 'omega', title: 'Omega' }), '두 번째');
  const receiver = receiverWorld(t);
  const { flow } = importInto(receiver);

  await flow.choose(recorder(first));
  const summary = await flow.choose(recorder(second));
  assert.equal(summary.name, '두 번째');

  const result = await flow.apply(false, false);
  assert.deepEqual(result.installed, ['omega-9.9.jar']);
  assert.deepEqual(modFiles(receiver), ['delta-1.0.jar', 'omega-9.9.jar']);
});

/** 끌어다 놓은 프로필을 써 둘 임시 폴더를 테스트 폴더 안에 두고 가져오기 흐름을 만든다. 남은 임시 폴더는 leftovers() 로 본다. */
function dropInto(t, receiver, overrides = {}) {
  const temporaryRoot = tempDir(t);
  const { flow } = importInto(receiver, { temporaryRoot, ...overrides });
  return { flow, leftovers: () => fs.readdirSync(temporaryRoot) };
}

test('끌어다 놓은 프로필: 내용만 받아서 고른 파일과 같은 요약을 돌려주고, 경로는 넘기지 않는다', async (t) => {
  const sender = senderWorld(t);
  const filePath = await exportedProfile(t, sender);
  const receiver = receiverWorld(t);
  const { flow, leftovers } = dropInto(t, receiver);

  const picked = await importInto(receiverWorld(t)).flow.choose(recorder(filePath));
  const dropped = await flow.chooseData(fs.readFileSync(filePath));

  assert.deepEqual(dropped, picked);
  assert.equal(JSON.stringify(dropped).includes('dropped'), false);
  assert.equal(flow.isPending(), true);
  assert.equal(leftovers().length, 1, '요약을 보는 동안에는 임시 파일을 남겨 둔다');
  assert.deepEqual(modFiles(receiver), ['delta-1.0.jar']);
});

test('끌어다 놓은 프로필: 적용하면 게임 폴더에 들어가고 임시 파일은 지운다', async (t) => {
  const sender = senderWorld(t);
  const filePath = await exportedProfile(t, sender);
  const receiver = receiverWorld(t);
  const { flow, leftovers } = dropInto(t, receiver);

  // 화면에서는 File.arrayBuffer() 로 읽은 Uint8Array 가 온다.
  await flow.chooseData(new Uint8Array(fs.readFileSync(filePath)));
  const result = await flow.apply(true, true);

  assert.deepEqual(result, { installed: ['alpha-1.0.jar'], present: 0, replaced: [], disabled: ['delta-1.0.jar'], settingsApplied: true });
  assert.deepEqual(modFiles(receiver), ['alpha-1.0.jar', 'delta-1.0.jar.disabled']);
  assert.deepEqual(JSON.parse(fs.readFileSync(settingsOf(receiver), 'utf8')).modules, SETTINGS.modules);
  assert.equal(flow.isPending(), false);
  assert.deepEqual(leftovers(), []);
  await assert.rejects(flow.apply(true, true), NO_PROFILE);
});

test('끌어다 놓은 프로필: 그만두거나 다시 고르면 임시 파일을 지운다', async (t) => {
  const filePath = await exportedProfile(t, senderWorld(t));
  const data = fs.readFileSync(filePath);

  const cancelled = dropInto(t, receiverWorld(t));
  await cancelled.flow.chooseData(data);
  await cancelled.flow.cancel();
  assert.equal(cancelled.flow.isPending(), false);
  assert.deepEqual(cancelled.leftovers(), []);

  // 대화상자로 다시 골랐다: 끌어다 놓은 것의 임시 파일은 지우고, 고른 파일은 건드리지 않는다.
  const replaced = dropInto(t, receiverWorld(t));
  await replaced.flow.chooseData(data);
  await replaced.flow.choose(recorder(filePath));
  assert.deepEqual(replaced.leftovers(), []);
  assert.equal(fs.existsSync(filePath), true);
  assert.equal(replaced.flow.isPending(), true);
});

test('끌어다 놓은 프로필: 게임이 켜져 있으면 적용하지 않고 임시 파일도 지운다', async (t) => {
  const filePath = await exportedProfile(t, senderWorld(t));
  const receiver = receiverWorld(t);
  const { flow, leftovers } = dropInto(t, receiver, { isGameRunning: async () => true });

  await flow.chooseData(fs.readFileSync(filePath));
  await assert.rejects(flow.apply(true, true), { code: 'GAME_RUNNING' });
  assert.deepEqual(modFiles(receiver), ['delta-1.0.jar']);
  assert.equal(flow.isPending(), false);
  assert.deepEqual(leftovers(), []);
});

test('끌어다 놓은 프로필: 프로필이 아니면 기억하지 않고 임시 파일도 남기지 않는다', async (t) => {
  const receiver = receiverWorld(t);
  const { flow, leftovers } = dropInto(t, receiver);

  await assert.rejects(flow.chooseData(Buffer.from('zip 이 아니다')), { code: 'BAD_PROFILE' });
  assert.equal(flow.isPending(), false);
  assert.deepEqual(leftovers(), []);
  await assert.rejects(flow.apply(true, true), NO_PROFILE);
});

test('끌어다 놓은 프로필: 내용이 아닌 값(경로 글자 등)은 받지 않는다', async (t) => {
  const filePath = await exportedProfile(t, senderWorld(t));
  const { flow, leftovers } = dropInto(t, receiverWorld(t));

  for (const data of [filePath, undefined, null, 42, [1, 2, 3], { byteLength: 3 }, new ArrayBuffer(8)]) {
    await assert.rejects(flow.chooseData(data), { code: 'BAD_REQUEST' }, String(data));
    assert.equal(flow.isPending(), false);
  }

  assert.deepEqual(leftovers(), []);
});

test('끌어다 놓은 프로필: 고른 파일과 같은 크기 한도를 디스크에 쓰기 전에 본다', async (t) => {
  const filePath = await exportedProfile(t, senderWorld(t));
  const data = fs.readFileSync(filePath);
  const { LIMITS } = require('../../src/main/profile');
  const limits = { ...LIMITS, fileBytes: data.length - 1 };
  const { flow, leftovers } = dropInto(t, receiverWorld(t), { limits });

  await assert.rejects(flow.chooseData(data), { code: 'BAD_PROFILE', message: '모드 묶음 파일이 너무 큽니다.' });
  assert.equal(flow.isPending(), false);
  assert.deepEqual(leftovers(), []);

  // 같은 한도로 대화상자에서 고른 파일도 거절된다.
  await assert.rejects(flow.choose(recorder(filePath)), { code: 'BAD_PROFILE', message: '모드 묶음 파일이 너무 큽니다.' });
});

test('가져오기 흐름: 고른 프로필의 버전과 다른 모드 묶음도 요약을 보여 주고, 고른 프로필의 버전에 맞춰 적용한다', async (t) => {
  // 26.3 묶음: Alpha(사이트 모드), Beta(파일째), 설정.
  const sender = senderWorld(t);
  makeJar(path.join(sender.manager.modsDir, 'beta-1.0.jar'), { id: 'beta', name: 'Beta', version: '1.0' });
  const alpha = crypto.createHash('sha1').update(fs.readFileSync(sender.jar)).digest('hex');
  const identifyFiles = async (hashes) => Object.fromEntries(hashes.filter((hash) => hash === alpha).map((hash) => [hash, { id: 'VA', project_id: 'PA', files: [{ hashes: { sha1: hash } }] }]));
  const filePath = path.join(tempDir(t), `받은 프로필.${PROFILE_EXTENSION}`);
  await exportProfile({ modManager: sender.manager, gameDir: sender.gameDir, filePath, name: '26.3 묶음', includeSettings: true, appVersion: '1.5.0', identifyFiles, minecraft: '26.3' });

  // Alpha 는 1.21.4 판이 있지만, 그 판이 필요로 하는 Library 는 1.21.4 판이 없다. 그래서 Alpha 는 맞는 파일이 없는 모드가 되고 아무것도 받지 않는다.
  const calls = [];
  const receiver = receiverWorld(t);
  const { flow } = importInto(receiver, {
    identifyFiles,
    latestVersionsForFiles: async (hashes, options) => {
      calls.push(['latestVersionsForFiles', hashes, options]);
      return Object.fromEntries(hashes.map((hash) => [hash, { id: 'VA-1.21.4', project_id: 'PA' }]));
    },
    describeVersion: async (version, title) => {
      calls.push(['describeVersion', version.id, title]);
      return { projectId: 'PA', title, versionId: version.id, fileName: 'alpha-2.0.jar', url: 'https://cdn.modrinth.com/alpha-2.0.jar', size: 1, hashes: { sha1: 'a'.repeat(40) }, dependencies: ['PL'] };
    },
    resolveFile: async (projectId, options) => {
      calls.push(['resolveFile', projectId, options]);
      throw new LauncherError('NO_COMPATIBLE_FILE', '맞는 파일이 없다');
    },
  });

  const summary = await flow.choose(recorder(filePath));
  assert.equal(summary.minecraft, '26.3');
  assert.equal(summary.crossVersion, true);
  assert.deepEqual(summary.mods.map((mod) => [mod.title, mod.kind]), [['Alpha', 'modrinth'], ['Beta', 'file']]);
  assert.equal(flow.isPending(), true);

  const result = await flow.apply(false, true);

  assert.deepEqual(result, {
    installed: [],
    present: 0,
    replaced: [],
    disabled: [],
    settingsApplied: true,
    noVersion: ['Alpha'],
    failed: [{ title: 'Beta', reason: 'not-on-site' }],
    notice: ['해당 버전에 맞는 모드가 없습니다. 나중에 다시 시도해주세요: Alpha', '옮기지 못한 모드: Beta (모드 사이트에 없음)'],
  });
  // 넘겨 준 Modrinth 함수들로, 고른 프로필의 버전(1.21.4)에 맞는 파일을 물었다.
  assert.deepEqual(calls, [
    ['latestVersionsForFiles', [alpha], { minecraft: '1.21.4', releaseOnly: true }],
    ['describeVersion', 'VA-1.21.4', 'Alpha'],
    ['resolveFile', 'PL', { minecraft: '1.21.4' }],
  ]);
  assert.deepEqual(modFiles(receiver), ['delta-1.0.jar']);
  assert.deepEqual(JSON.parse(fs.readFileSync(settingsOf(receiver), 'utf8')).modules, SETTINGS.modules);
  assert.equal(flow.isPending(), false);
});

test('가져오기 흐름: Cafeteria 를 꺼 둔 프로필에는 FastPack 이 든 묶음도 적용한다', async (t) => {
  const gameDir = tempDir(t);
  const sender = { gameDir, manager: new ModManager(gameDir, { cafeteria: false }) };
  makeJar(path.join(sender.manager.modsDir, 'fastpack-1.0.jar'), { id: 'fastpack', name: 'FastPack', version: '1.0' });
  const filePath = path.join(tempDir(t), `받은 프로필.${PROFILE_EXTENSION}`);
  await exportProfile({ modManager: sender.manager, gameDir, filePath, name: 'FastPack', includeSettings: false, appVersion: '1.5.0', identifyFiles: unknownToModrinth, cafeteria: false });

  // 켜져 있는지는 폴더를 읽어야 알 수 있어서 답이 늦게 온다.
  const receiver = receiverWorld(t);
  const on = importInto(receiver, { cafeteria: async () => true }).flow;
  await on.choose(recorder(filePath));
  await assert.rejects(on.apply(false, false), { code: 'PROFILE_MODS_UNAVAILABLE' });
  assert.deepEqual(modFiles(receiver), ['delta-1.0.jar']);

  const off = importInto(receiver, { cafeteria: async () => false }).flow;
  await off.choose(recorder(filePath));
  assert.deepEqual((await off.apply(false, false)).installed, ['fastpack-1.0.jar']);
});

test('내보내기 흐름: 넘겨 준 Minecraft 버전으로 묶음을 만든다', async (t) => {
  const sender = senderWorld(t);
  const filePath = path.join(tempDir(t), `내 묶음.${PROFILE_EXTENSION}`);
  await exportFlow({ name: '내 묶음', includeSettings: false, chooseFile: recorder(filePath), exclusive: exclusiveLock(), modManager: sender.manager, gameDir: sender.gameDir, appVersion: '1.5.0', identifyFiles: unknownToModrinth, minecraft: '1.20.1', cafeteria: false });
  const manifest = JSON.parse(new (require('adm-zip'))(filePath).readAsText('profile.json'));
  assert.equal(manifest.minecraft, '1.20.1');
});
