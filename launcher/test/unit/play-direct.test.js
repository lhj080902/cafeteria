'use strict';

const assert = require('node:assert/strict');
const { test } = require('node:test');
const { LauncherError } = require('../../src/main/errors');
const { playDirect, repairDirect } = require('../../src/main/play-direct');

function setup(overrides = {}) {
  const calls = [];
  const child = { pid: 1234 };
  const layout = { javaPath: 'C:\\data\\runtime\\java-runtime-delta-21.0.7\\bin\\javaw.exe' };
  const session = { accessToken: 'ACCESS_TOKEN', name: 'Steve', uuid: 'u', xuid: 'x' };
  const deps = {
    ensureMods: async (options) => {
      calls.push(['mods', options]);
      options.onProgress({ message: '모드', fraction: 1 });
    },
    ensureGameFiles: async (options) => {
      calls.push(['files', options]);
      options.onProgress({ message: '파일', fraction: 0.5 });
      options.onProgress({ message: '파일', fraction: 1 });
      return { versionJson: { id: '1.21.4' }, layout };
    },
    launchLibraries: (versionJson) => {
      calls.push(['libraries', versionJson]);
      return ['LIBRARIES'];
    },
    buildArgs: (options) => {
      calls.push(['args', options]);
      return ['ARGS'];
    },
    prepareLoaderSwitch: async (options) => {
      calls.push(['switch', options]);
    },
    launchGame: async (options) => {
      calls.push(['launch', options]);
      return child;
    },
    ...overrides.deps,
  };
  const account = {
    session: async () => {
      calls.push(['session']);
      return session;
    },
    ...overrides.account,
  };
  const fractions = [];
  const base = {
    account,
    profile: { dir: 'C:\\game', minecraft: '1.21.4', loader: 'fabric', javaPath: '' },
    dataDir: 'C:\\data',
    seedDir: 'C:\\minecraft',
    resourcesDir: 'C:\\resources',
    modManager: { modsDir: 'C:\\game\\mods' },
    launcherVersion: '1.3.0',
    options: { memoryGb: 6, jvmArgs: '-Da=b', javaPath: '', resolution: { width: 1280, height: 720 } },
    onProgress: (progress) => fractions.push(progress.fraction),
    deps,
  };
  return { calls, child, layout, session, fractions, base };
}

test('세션 확인, 모드, 게임 파일, 실행 순서로 진행하고 실행한 프로세스를 돌려준다', async () => {
  const { calls, child, layout, session, fractions, base } = setup();
  assert.equal(await playDirect(base), child);
  assert.deepEqual(calls.map(([name]) => name), ['session', 'mods', 'files', 'libraries', 'args', 'switch', 'launch']);

  const call = (name) => calls.find(([key]) => key === name)[1];
  assert.equal(call('mods').gameDir, 'C:\\game');
  assert.equal(call('mods').minecraft, '1.21.4');
  assert.equal(call('mods').resourcesDir, 'C:\\resources');
  assert.equal(call('files').dataDir, 'C:\\data');
  assert.equal(call('files').seedDir, 'C:\\minecraft');
  assert.equal(call('files').repair, false);
  const { versionJson, layout: usedLayout, libraries, session: usedSession, gameDir, launcherVersion, memoryGb, jvmArgs, resolution } = call('args');
  assert.deepEqual({ versionJson, usedLayout, libraries, usedSession, gameDir, launcherVersion, memoryGb, jvmArgs, resolution }, {
    versionJson: { id: '1.21.4' }, usedLayout: layout, libraries: ['LIBRARIES'], usedSession: session, gameDir: 'C:\\game',
    launcherVersion: '1.3.0', memoryGb: 6, jvmArgs: '-Da=b', resolution: { width: 1280, height: 720 },
  });
  assert.deepEqual(call('launch'), { javaPath: layout.javaPath, args: ['ARGS'], gameDir: 'C:\\game' });

  assert.ok(fractions.every((fraction, index) => fraction >= 0 && fraction <= 1 && (index === 0 || fraction >= fractions[index - 1])), JSON.stringify(fractions));
  assert.equal(fractions[fractions.length - 1], 1);
});

test('로그인이 안 돼 있으면 아무것도 받지 않고 멈춘다', async () => {
  const failing = {
    session: async () => {
      throw new LauncherError('LOGIN_REQUIRED', 'Microsoft 계정으로 로그인해 주세요.');
    },
  };
  const { calls, base } = setup({ account: failing });
  await assert.rejects(playDirect(base), { code: 'LOGIN_REQUIRED' });
  assert.deepEqual(calls, []);
});

test('프로필 Java 경로가 있으면 그것으로 띄운다', async () => {
  const { calls, base } = setup();
  await playDirect({ ...base, profile: { ...base.profile, javaPath: 'D:\\jdk-21\\bin\\javaw.exe' }, options: { ...base.options, javaPath: 'E:\\other\\javaw.exe' } });
  assert.equal(calls.find(([name]) => name === 'launch')[1].javaPath, 'D:\\jdk-21\\bin\\javaw.exe');
});

test('프로필 Java 경로가 문자열이 아니거나 비면 내려받은 Java 를 쓴다', async () => {
  for (const javaPath of [42, '   ', null, undefined]) {
    const { calls, layout, base } = setup();
    await playDirect({ ...base, profile: { ...base.profile, javaPath } });
    assert.equal(calls.find(([name]) => name === 'launch')[1].javaPath, layout.javaPath);
  }
});

test('바닐라 프로필은 ensureMods 를 부르지 않고 pins.fabric 이 null 이다', async () => {
  const { calls, base } = setup();
  await playDirect({ ...base, profile: { ...base.profile, minecraft: '1.20.1', loader: 'vanilla' } });
  assert.deepEqual(calls.map(([name]) => name), ['session', 'files', 'libraries', 'args', 'switch', 'launch']);
  assert.equal(calls.find(([name]) => name === 'files')[1].pins.fabric, null);
  assert.equal(calls.find(([name]) => name === 'files')[1].pins.minecraftVersion, '1.20.1');
  assert.equal(calls.find(([name]) => name === 'args')[1].fabric, null);
});

test('gameDir 과 versionName 이 프로필을 따른다', async () => {
  const { calls, base } = setup();
  await playDirect({ ...base, profile: { ...base.profile, dir: 'C:\\p\\26.3-fabric', minecraft: '26.3' } });
  const args = calls.find(([name]) => name === 'args')[1];
  assert.equal(args.gameDir, 'C:\\p\\26.3-fabric');
  assert.equal(args.versionName, 'fabric-loader-0.20.1-26.3');
  assert.equal(calls.find(([name]) => name === 'launch')[1].gameDir, 'C:\\p\\26.3-fabric');
  assert.equal(calls.find(([name]) => name === 'files')[1].pins.minecraftVersion, '26.3');
});

test('바닐라 실행 전 보관본, Fabric 실행 전 되살리기가 불린다', async () => {
  for (const [loader, minecraft] of [['vanilla', '1.20.1'], ['fabric', '1.21.4']]) {
    const { calls, base } = setup();
    await playDirect({ ...base, profile: { ...base.profile, loader, minecraft } });
    assert.deepEqual(calls.find(([name]) => name === 'switch')[1], { gameDir: 'C:\\game', loader });
    assert.ok(calls.findIndex(([n]) => n === 'switch') < calls.findIndex(([n]) => n === 'launch'));
  }
});

test('경로에 한글 폴더 와 띄어쓰기가 들어가도 인수가 그대로 전달된다', async () => {
  const dir = 'C:\\Users\\홍 길동\\한글 폴더\\profiles\\1.21.4-fabric';
  const { calls, base } = setup();
  await playDirect({ ...base, profile: { ...base.profile, dir, javaPath: 'C:\\Program Files\\한글 폴더\\javaw.exe' } });
  assert.equal(calls.find(([name]) => name === 'args')[1].gameDir, dir);
  assert.deepEqual(calls.find(([name]) => name === 'launch')[1], { javaPath: 'C:\\Program Files\\한글 폴더\\javaw.exe', args: ['ARGS'], gameDir: dir });
});

test('설치 복구는 로그인과 실행 없이 모드와 게임 파일만 다시 확인한다', async () => {
  const { calls, fractions, base } = setup();
  const { account, launcherVersion, options, ...repairOptions } = base;
  await repairDirect(repairOptions);
  assert.deepEqual(calls.map(([name]) => name), ['mods', 'files']);
  assert.equal(calls[1][1].repair, true);
  assert.equal(calls[1][1].pins.fabric !== null, true);

  const vanilla = setup();
  const { account: a2, launcherVersion: l2, options: o2, ...vanillaOptions } = vanilla.base;
  await repairDirect({ ...vanillaOptions, profile: { ...vanillaOptions.profile, minecraft: '1.20.1', loader: 'vanilla' } });
  assert.deepEqual(vanilla.calls.map(([name]) => name), ['files']);
  assert.equal(fractions[fractions.length - 1], 1);
});
