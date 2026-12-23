'use strict';

const assert = require('node:assert/strict');
const { EventEmitter } = require('node:events');
const fs = require('node:fs');
const path = require('node:path');
const { test } = require('node:test');
const { setTimeout: sleep } = require('node:timers/promises');
const vm = require('node:vm');
const { UpdateManager, createAttemptStore } = require('../../src/main/updater');
const { tempDir } = require('./helpers');

/** electron-updater 의 autoUpdater 를 흉내 낸 것. 확인할 때마다 script 에 적은 순서대로 이벤트를 낸다 (updater.script 를 바꾸면 그 뒤의 확인부터 따른다). */
function fakeAutoUpdater(script = []) {
  const updater = new EventEmitter();
  updater.checks = 0;
  updater.installed = [];
  updater.script = script;
  updater.checkForUpdates = async () => {
    updater.checks += 1;
    updater.emit('checking-for-update');

    for (const [event, payload] of updater.script) {
      if (event === 'throw') {
        throw payload;
      }

      updater.emit(event, payload);
    }
  };
  updater.quitAndInstall = (...args) => updater.installed.push(args);
  return updater;
}

/** electron-updater 를 아직 붙이지 않은 관리자 (런처 창이 막 떴을 때). */
function unattached({ supported = true, canInstall = true } = {}) {
  const states = [];
  const updates = new UpdateManager({ supported, canInstall, unsupportedReason: '지원하지 않는 실행 방식입니다.', onChange: (state) => states.push(state) });
  return { updates, states };
}

/** electron-updater 를 붙인 관리자. null 이면 지원하지 않는 환경이라 붙일 것이 없다. */
function manager(autoUpdater, canInstall = true) {
  const { updates, states } = unattached({ supported: autoUpdater !== null, canInstall });

  if (autoUpdater) {
    updates.attach(autoUpdater);
  }

  return { updates, states };
}

test('electron-updater 를 붙이기 전의 확인은 기다렸다가, 붙인 뒤에 한 번만 나간다', async () => {
  const updater = fakeAutoUpdater([['error', new Error('연결 안 됨')]]);
  const { updates, states } = unattached();
  const checks = [updates.check(false), updates.check(true)];
  // 아직 받아 둔 것이 없으므로 설치를 묻거나 다시 판단해도 아무 일도 없다 (던지지 않는다).
  assert.equal(updates.install(), false);
  updates.reconsider();
  await sleep(5);
  assert.deepEqual(states, []);
  assert.deepEqual(updates.state, { status: 'idle', canInstall: true });

  updates.attach(updater);
  // 직접 누른 확인이 섞여 있었으면 실패를 알려 준다.
  assert.deepEqual((await Promise.all(checks)).map((state) => state.status), ['error', 'error']);
  assert.equal(updater.checks, 1);

  await updates.check(false);
  assert.equal(updater.checks, 2, '붙인 뒤의 확인은 바로 나간다');
  assert.equal(updates.state.status, 'idle');
});

test('붙이기만 하고 확인을 청하지 않았으면 확인하지 않는다', async () => {
  const updater = fakeAutoUpdater();
  const { updates } = unattached();
  updates.attach(updater);
  await sleep(5);
  assert.equal(updater.checks, 0);
  assert.equal(updater.autoDownload, true);
});

test('지원하지 않는 환경에서는 아무것도 하지 않고 이유를 알려 준다', async () => {
  const { updates, states } = manager(null);
  assert.deepEqual(updates.state, { status: 'unsupported', message: '지원하지 않는 실행 방식입니다.', canInstall: false });
  assert.deepEqual(await updates.check(true), updates.state);
  assert.equal(updates.install(), false);
  assert.deepEqual(states, []);
});

test('설치된 런처: 새 버전을 내려받고, 준비되면 재시작해서 설치할 수 있다', async () => {
  const updater = fakeAutoUpdater([
    ['update-available', { version: '1.2.0' }],
    ['download-progress', { percent: 42.4 }],
    ['download-progress', { percent: 100 }],
    ['update-downloaded', { version: '1.2.0' }],
  ]);
  const { updates, states } = manager(updater, true);
  assert.equal(updater.autoDownload, true);
  assert.equal(updater.autoInstallOnAppQuit, true);
  assert.equal(updates.install(), false, '받기 전에는 설치할 수 없다');

  await updates.check(false);
  assert.deepEqual(states.map((state) => [state.status, state.percent]), [
    ['checking', undefined],
    ['downloading', 0],
    ['downloading', 42],
    ['downloading', 100],
    ['ready', undefined],
  ]);
  assert.equal(updates.state.version, '1.2.0');
  assert.ok(states.every((state) => state.canInstall));

  assert.equal(updates.install(), true);
  assert.deepEqual(updater.installed, [[false, true]]);

  // 이미 받아 둔 업데이트가 있으면 다시 확인하지 않는다
  await updates.check(true);
  assert.equal(updater.checks, 1);
});

test('압축본으로 실행 중: 내려받지 않고 새 버전이 있다는 것만 알린다', async () => {
  const updater = fakeAutoUpdater([['update-available', { version: '1.2.0' }]]);
  const { updates } = manager(updater, false);
  assert.equal(updater.autoDownload, false);
  assert.equal(updater.autoInstallOnAppQuit, false);

  await updates.check(false);
  assert.equal(updates.state.status, 'available');
  assert.equal(updates.state.version, '1.2.0');
  assert.equal(updates.state.canInstall, false);
  assert.match(updates.state.message, /지원하지 않는 실행 방식/);
  assert.equal(updates.install(), false);
  assert.deepEqual(updater.installed, []);
});

test('최신 버전이면 그렇게 알려 준다', async () => {
  const { updates } = manager(fakeAutoUpdater([['update-not-available', { version: '1.1.0' }]]));
  await updates.check(true);
  assert.equal(updates.state.status, 'up-to-date');
});

test('자동 확인에서 난 오류는 조용히 넘기고, 직접 확인했을 때만 알려 준다', async () => {
  const error = new Error('net::ERR_INTERNET_DISCONNECTED\n    at 긴 스택...');
  const { updates } = manager(fakeAutoUpdater([['error', error]]));

  await updates.check(false);
  assert.deepEqual(updates.state, { status: 'idle', canInstall: true });

  await updates.check(true);
  assert.equal(updates.state.status, 'error');
  assert.equal(updates.state.message, '업데이트를 확인하지 못했습니다: net::ERR_INTERNET_DISCONNECTED');
});

test('이벤트 없이 실패해도 "확인 중"에 멈춰 있지 않는다', async () => {
  const { updates } = manager(fakeAutoUpdater([['throw', new Error('404 릴리스 없음')]]));
  await updates.check(false);
  assert.equal(updates.state.status, 'idle');
  await updates.check(true);
  assert.equal(updates.state.status, 'error');
  assert.match(updates.state.message, /404 릴리스 없음/);
});

test('오류가 난 뒤에는 다시 확인할 수 있다', async () => {
  const updater = fakeAutoUpdater([['error', new Error('일시적 오류')]]);
  const { updates } = manager(updater);
  await updates.check(true);
  await updates.check(true);
  assert.equal(updater.checks, 2);
});

/**
 * 스스로 설치하는 흐름을 검사할 관리자. world 의 값을 바꾸면 그 뒤로 autoInstall·isBusy·attempts·mayCheck 와 시계(clock, ms)가 그 값을 따른다.
 * 가짜 타이머는 걸린 것을 timers 에 쌓기만 하고, 테스트가 callback 을 직접 부른다. 지운 것은 cleared 에 쌓인다.
 * world.readError·writeError 에 오류를 넣으면 기록을 읽거나 쓸 때 그 오류를 던진다. log 로 넘어온 인수는 logs 에 쌓인다.
 * world.mayCheckError 에 오류를 넣으면 mayCheck 가 그 오류로 거절한다 (main.js 의 mayCheck 는 async 라서 던지지 않고 거절한다).
 * attached 가 false 면 electron-updater 를 붙이지 않고 돌려준다 (런처 창이 막 떴을 때). 테스트가 updates.attach(updater) 로 붙인다.
 */
function autoManager(overrides = {}, { attached = true } = {}) {
  const world = { canInstall: true, autoInstall: true, busy: false, attempted: null, readError: null, writeError: null, mayCheck: true, mayCheckError: null, clock: 0, ...overrides };
  const updater = fakeAutoUpdater();
  const states = [];
  const timers = [];
  const cleared = [];
  const logs = [];
  const updates = new UpdateManager({
    supported: true,
    canInstall: world.canInstall,
    unsupportedReason: '지원하지 않는 실행 방식입니다.',
    onChange: (state) => states.push(state),
    autoInstall: () => world.autoInstall,
    isBusy: () => world.busy,
    attempts: {
      read: () => {
        if (world.readError) {
          throw world.readError;
        }

        return world.attempted;
      },
      write: (version) => {
        if (world.writeError) {
          throw world.writeError;
        }

        world.attempted = version;
      },
    },
    timers: {
      set: (callback, ms) => {
        const timer = { callback, ms };
        timers.push(timer);
        return timer;
      },
      clear: (timer) => cleared.push(timer),
    },
    log: (...args) => logs.push(args),
    mayCheck: () => (world.mayCheckError ? Promise.reject(world.mayCheckError) : world.mayCheck),
    now: () => world.clock,
  });

  if (attached) {
    updates.attach(updater);
  }

  return { updater, updates, world, states, timers, cleared, logs };
}

/**
 * 스스로 설치할 수 있는 런처에서 "재시작해서 설치" 버튼으로 9.9.9 의 설치를 시작한 뒤에 화면이 받는 상태.
 * 버튼이 보이는 ready 이고(런처가 꺼지지 않으면 다시 누를 수 있다), 안내문은 곧 다시 시작한다는 것이다.
 */
const RESTARTING = {
  status: 'ready',
  version: '9.9.9',
  auto: 'failed',
  restarting: true,
  message: '새 버전 9.9.9 을 설치합니다. 런처가 곧 다시 시작됩니다.',
  canInstall: true,
};

test('한가하면 3초 뒤 스스로 설치한다', () => {
  // 예전 버전을 시도한 기록은 새 버전을 막지 않는다.
  const { updater, updates, world, timers } = autoManager({ attempted: '9.9.8' });
  // 설치가 끝나지 않고 같은 버전으로 다시 켜졌을 때를 위해, 시도했다는 기록이 설치보다 먼저 남아야 한다.
  const attemptedAtInstall = [];
  const quitAndInstall = updater.quitAndInstall;
  updater.quitAndInstall = (...args) => {
    attemptedAtInstall.push(world.attempted);
    quitAndInstall(...args);
  };

  updater.emit('update-downloaded', { version: '9.9.9' });
  assert.equal(updates.state.status, 'installing');
  assert.equal(updates.state.version, '9.9.9');
  assert.deepEqual(timers.map((timer) => timer.ms), [3000]);
  assert.deepEqual(updater.installed, [], '알린 뒤 3초가 지나기 전에는 설치하지 않는다');

  timers[0].callback();
  assert.deepEqual(updater.installed, [[false, true]]);
  assert.equal(world.attempted, '9.9.9');
  assert.deepEqual(attemptedAtInstall, ['9.9.9']);

  // 설치가 시작되지 않아 런처가 그대로 켜져 있어도, 같은 버전을 또 시도하지 않는다.
  updates.reconsider();
  assert.equal(updates.state.status, 'ready');
  assert.equal(updates.state.auto, 'failed');
  assert.equal(timers.length, 1);
});

test('타이머를 따로 주지 않으면 실제 타이머로 기다렸다가 설치한다', async () => {
  const updater = fakeAutoUpdater();
  const updates = new UpdateManager({
    supported: true,
    canInstall: true,
    unsupportedReason: '지원하지 않는 실행 방식입니다.',
    onChange: () => {},
    autoInstall: () => true,
    delayMs: 5,
  });
  updates.attach(updater);

  updater.emit('update-downloaded', { version: '9.9.9' });
  assert.equal(updates.state.status, 'installing');
  assert.deepEqual(updater.installed, []);

  // 먼저 건 5ms 타이머가 이 20ms 타이머보다 반드시 먼저 울린다.
  await sleep(20);
  assert.deepEqual(updater.installed, [[false, true]]);
});

test('바쁘면 기다렸다가 한가해지면 설치한다', () => {
  const { updater, updates, world, states, timers, cleared } = autoManager({ busy: true });

  updater.emit('update-downloaded', { version: '9.9.9' });
  assert.equal(updates.state.status, 'ready');
  assert.equal(updates.state.auto, 'waiting');
  assert.match(updates.state.message, /하던 일이 끝나면/);
  assert.equal(timers.length, 0);

  world.busy = false;
  updates.reconsider();
  assert.equal(updates.state.status, 'installing');
  assert.equal(timers.length, 1);

  // 기다리는 3초 사이에 다른 요청이 끝나서 다시 판단해도, 달라진 것이 없으면 타이머를 새로 걸지 않는다.
  const notified = states.length;
  updates.reconsider();
  assert.equal(timers.length, 1);
  assert.deepEqual(cleared, []);
  assert.equal(states.length, notified);
});

test('기다리는 3초 사이에 바빠지면 취소한다', () => {
  // (a) 타이머가 울렸을 때 바쁘면 설치하지 않고, 시도한 것으로도 적지 않는다
  {
    const { updater, updates, world, timers } = autoManager();
    updater.emit('update-downloaded', { version: '9.9.9' });
    world.busy = true;

    timers[0].callback();
    assert.deepEqual(updater.installed, []);
    assert.equal(updates.state.status, 'ready');
    assert.equal(updates.state.auto, 'waiting');
    assert.equal(world.attempted, null);
  }

  // (b) 타이머가 울리기 전에 다시 판단하면 타이머를 지운다
  {
    const { updater, updates, world, timers, cleared } = autoManager();
    updater.emit('update-downloaded', { version: '9.9.9' });
    world.busy = true;

    updates.reconsider();
    assert.deepEqual(cleared, [timers[0]]);
    assert.equal(updates.state.status, 'ready');
    assert.equal(updates.state.auto, 'waiting');
  }
});

test('같은 버전을 이미 시도했으면 스스로 설치하지 않는다', () => {
  const { updater, updates, timers } = autoManager({ attempted: '9.9.9' });

  updater.emit('update-downloaded', { version: '9.9.9' });
  assert.equal(updates.state.status, 'ready');
  assert.equal(updates.state.auto, 'failed');
  assert.match(updates.state.message, /재시작해서 설치/);
  assert.equal(timers.length, 0);

  assert.equal(updates.install(), true);
  assert.deepEqual(updater.installed, [[false, true]]);
});

test('자동 업데이트를 꺼 두면 스스로 설치하지 않는다', () => {
  const { updater, updates, timers } = autoManager({ autoInstall: false });

  updater.emit('update-downloaded', { version: '9.9.9' });
  assert.equal(updates.state.status, 'ready');
  assert.equal(updates.state.auto, 'off');
  assert.equal(updates.state.message, '새 버전 9.9.9 준비 완료. 런처를 다시 시작하면 설치됩니다.');
  assert.equal(timers.length, 0);
});

test('압축본은 스스로 설치하지 않는다', () => {
  const { updater, updates, timers } = autoManager({ canInstall: false });

  updater.emit('update-available', { version: '9.9.9' });
  assert.equal(updates.state.status, 'available');

  updates.reconsider();
  assert.equal(updates.state.status, 'available');
  assert.equal(timers.length, 0);

  // 받아 둔 것이 있다고 해도 스스로 설치하지 않는다.
  updater.emit('update-downloaded', { version: '9.9.9' });
  assert.equal(updates.state.status, 'ready');
  assert.equal(updates.state.auto, 'off');
  assert.equal(timers.length, 0);
});

test('installing 중에 버튼을 누르면 바로 설치한다', () => {
  const { updater, updates, timers, cleared } = autoManager();
  updater.emit('update-downloaded', { version: '9.9.9' });
  assert.equal(updates.state.status, 'installing');

  assert.equal(updates.install(), true);
  assert.deepEqual(cleared, [timers[0]]);
  assert.deepEqual(updater.installed, [[false, true]]);

  // 지워진 타이머가 뒤늦게 불려도 한 번 더 설치하지 않는다.
  timers[0].callback();
  assert.deepEqual(updater.installed, [[false, true]]);
});

test('설치를 기다리는 중에 자동 업데이트를 끄면 취소한다', () => {
  const { updater, updates, world, timers, cleared } = autoManager();
  updater.emit('update-downloaded', { version: '9.9.9' });
  assert.equal(updates.state.status, 'installing');

  world.autoInstall = false;
  updates.reconsider();
  assert.deepEqual(cleared, [timers[0]]);
  assert.equal(updates.state.status, 'ready');
  assert.equal(updates.state.auto, 'off');

  timers[0].callback();
  assert.deepEqual(updater.installed, []);
  assert.equal(world.attempted, null);
});

test('기다리는 중에 설정을 끄면 문구가 바뀐다', () => {
  const { updater, updates, world, states } = autoManager({ busy: true });
  updater.emit('update-downloaded', { version: '9.9.9' });
  assert.equal(updates.state.auto, 'waiting');

  world.autoInstall = false;
  updates.reconsider();
  assert.equal(updates.state.status, 'ready');
  assert.equal(updates.state.auto, 'off');
  assert.equal(updates.state.message, '새 버전 9.9.9 준비 완료. 런처를 다시 시작하면 설치됩니다.');
  assert.deepEqual(states.at(-1), updates.state, '바뀐 상태를 화면에 알린다');

  const notified = states.length;
  updates.reconsider();
  assert.equal(states.length, notified, '달라진 것이 없으면 알리지 않는다');
});

test('설치를 기다리는 중에는 새 버전을 다시 확인하지 않는다', async () => {
  const { updater, updates, timers } = autoManager();
  updater.emit('update-downloaded', { version: '9.9.9' });
  assert.equal(updates.state.status, 'installing');

  await updates.check(true);
  assert.equal(updater.checks, 0);
  assert.equal(updates.state.status, 'installing');
  assert.equal(timers.length, 1);
});

test('createAttemptStore 는 깨진 파일을 없는 것으로 본다', (t) => {
  const directory = tempDir(t);
  const file = path.join(directory, 'update-state.json');
  const store = createAttemptStore(file);
  assert.equal(store.read(), null, '파일이 없을 때');

  fs.writeFileSync(file, '{');
  assert.equal(store.read(), null, '파일이 깨졌을 때');

  fs.writeFileSync(file, '{"autoInstallAttempt":5}');
  assert.equal(store.read(), null, '버전이 글자가 아닐 때');

  store.write('9.9.9');
  assert.equal(store.read(), '9.9.9');
  assert.deepEqual(JSON.parse(fs.readFileSync(file, 'utf8')), { autoInstallAttempt: '9.9.9' });

  // 없는 것과 읽을 수 없는 것은 다르다. 읽거나 쓰지 못하면 던져서, 모르는 채로 스스로 설치하지 않게 한다.
  assert.throws(() => createAttemptStore(directory).read(), { code: 'EISDIR' }, '경로가 폴더일 때');
  assert.throws(
    () => createAttemptStore(path.join(file, 'update-state.json')).write('9.9.9'),
    (error) => ['ENOENT', 'ENOTDIR'].includes(error.code),
    '경로의 부모가 보통 파일일 때',
  );
});

test('기록을 쓰지 못하면 스스로 설치하지 않는다', () => {
  const { updater, updates, world, timers, logs } = autoManager();
  updater.emit('update-downloaded', { version: '9.9.9' });
  assert.equal(updates.state.status, 'installing');
  world.writeError = Object.assign(new Error("EACCES: permission denied, open 'C:\\Users\\someone\\update-state.json'"), { code: 'EACCES' });

  timers[0].callback();
  assert.deepEqual(updater.installed, [], '기록 없이 다시 시작하면 설치가 끝나지 않았을 때 켤 때마다 되풀이된다');
  assert.equal(updates.state.status, 'ready');
  assert.equal(updates.state.auto, 'failed');
  assert.deepEqual(logs.map(([, code]) => code), ['EACCES']);
  assert.doesNotMatch(logs[0].join(' '), /someone|permission denied/, '경로나 운영체제가 준 오류 글은 남기지 않는다');

  // 다시 판단해도 또 시도하지 않고, 같은 문제를 또 남기지도 않는다.
  updates.reconsider();
  assert.equal(updates.state.auto, 'failed');
  assert.equal(timers.length, 1);
  assert.equal(logs.length, 1);

  assert.equal(updates.install(), true, '버튼으로는 설치할 수 있다');
  assert.deepEqual(updater.installed, [[false, true]]);
});

test('기록을 읽지 못하면 스스로 설치하지 않는다', () => {
  const readError = Object.assign(new Error("EPERM: operation not permitted, open 'C:\\Users\\someone\\update-state.json'"), { code: 'EPERM' });
  const { updater, updates, states, timers, logs } = autoManager({ readError });

  updater.emit('update-downloaded', { version: '9.9.9' });
  assert.equal(updates.state.status, 'ready');
  assert.equal(updates.state.auto, 'failed');
  assert.deepEqual(states.map((state) => state.auto), ['failed'], '곧 스스로 설치한다고 알린 적이 없다');
  assert.equal(timers.length, 0);

  updates.reconsider();
  updates.reconsider();
  assert.equal(updates.state.auto, 'failed');
  assert.equal(timers.length, 0);
  assert.deepEqual(logs.map(([, code]) => code), ['EPERM']);
  assert.doesNotMatch(logs[0].join(' '), /someone|not permitted/, '경로나 운영체제가 준 오류 글은 남기지 않는다');

  assert.equal(updates.install(), true, '버튼으로는 설치할 수 있다');
  assert.deepEqual(updater.installed, [[false, true]]);
});

test('오류가 나면 기다리던 설치를 취소한다', async () => {
  const { updater, updates, world, timers, cleared } = autoManager();
  // 직접 누른 확인이어야 오류가 화면에 남는다.
  await updates.check(true);
  updater.emit('update-downloaded', { version: '9.9.9' });
  assert.equal(updates.state.status, 'installing');

  updater.emit('error', new Error('설치 파일을 찾을 수 없습니다'));
  assert.deepEqual(cleared, [timers[0]]);
  assert.deepEqual(updates.state, { status: 'error', message: '업데이트를 확인하지 못했습니다: 설치 파일을 찾을 수 없습니다', canInstall: true });

  timers[0].callback();
  assert.deepEqual(updater.installed, []);
  assert.equal(world.attempted, null);
});

test('버튼으로 설치를 시작한 뒤에는 런처가 꺼지지 않아도 스스로 한 번 더 설치하지 않는다', () => {
  // electron-updater 는 quitAndInstall 을 두 번 받으면 런처가 꺼질 때 설치 프로그램을 한 번 더 띄운다. 그래서 설치 호출은 한 번뿐이어야 한다.
  // (a) 곧 스스로 설치한다고 알린 뒤(3초를 세는 중)에 버튼을 눌렀다
  {
    const { updater, updates, world, states, timers, cleared } = autoManager();
    updater.emit('update-downloaded', { version: '9.9.9' });
    assert.equal(updates.install(), true);
    assert.deepEqual(cleared, [timers[0]]);
    // "설치 중"에 멈춰 있지 않게 버튼이 보이는 ready 로 가고, 곧 다시 시작한다고 알린다.
    assert.deepEqual(updates.state, RESTARTING);
    assert.deepEqual(states.at(-1), updates.state, '바뀐 상태를 화면에 알린다');

    // 설치 요청이 끝나서 다시 판단하게 돼도 타이머를 다시 걸지 않고, 알린 것도 그대로다. 몇 번을 다시 판단해도 같다.
    const notified = states.length;
    updates.reconsider();
    updates.reconsider();
    updates.reconsider();
    assert.deepEqual(updates.state, RESTARTING);
    assert.equal(states.length, notified);
    assert.equal(timers.length, 1);
    assert.deepEqual(updater.installed, [[false, true]]);
    // 버튼으로 한 설치는 스스로 한 시도가 아니다. 기록에는 적지 않는다.
    assert.equal(world.attempted, null);

    assert.equal(updates.install(), true, '버튼으로는 다시 설치할 수 있다');
  }

  // (b) 하던 일이 끝나기를 기다리는 중에 버튼을 눌렀고, 런처가 꺼지지 않은 채로 그 일이 끝났다
  {
    const { updater, updates, world, timers } = autoManager({ busy: true });
    updater.emit('update-downloaded', { version: '9.9.9' });
    assert.equal(updates.state.auto, 'waiting');
    assert.equal(updates.install(), true);
    assert.deepEqual(updates.state, RESTARTING);

    world.busy = false;
    updates.reconsider();
    assert.deepEqual(updates.state, RESTARTING);
    assert.equal(timers.length, 0);
    assert.deepEqual(updater.installed, [[false, true]]);
  }
});

test('버튼으로 설치를 시작하면 방금 누른 버튼을 누르라고 하지 않고 곧 다시 시작한다고 알린다', () => {
  const pressAgain = '새 버전 9.9.9 준비 완료. 자동 설치가 끝나지 않았습니다. "재시작해서 설치"를 눌러 주세요.';

  // (a) 스스로 설치하는 것이 끝나지 않아서 버튼을 누르라고 안내하던 중에 눌렀다
  {
    const { updater, updates, states, timers } = autoManager({ attempted: '9.9.9' });
    updater.emit('update-downloaded', { version: '9.9.9' });
    assert.equal(updates.state.message, pressAgain);

    assert.equal(updates.install(), true);
    assert.deepEqual(updates.state, RESTARTING);
    assert.deepEqual(states.at(-1), updates.state, '화면에 알린다');

    // 런처가 꺼지지 않은 채로 다시 판단하게 돼도 그대로다. 버튼은 status 가 ready 인 동안 보인다.
    updates.reconsider();
    assert.deepEqual(updates.state, RESTARTING);
    assert.equal(timers.length, 0);
    assert.deepEqual(updater.installed, [[false, true]]);
  }

  // (b) 자동 업데이트를 꺼 둔 런처에서 눌렀다
  {
    const { updater, updates } = autoManager({ autoInstall: false });
    updater.emit('update-downloaded', { version: '9.9.9' });
    assert.equal(updates.install(), true);
    assert.deepEqual(updates.state, { ...RESTARTING, auto: 'off' });

    updates.reconsider();
    assert.deepEqual(updates.state, { ...RESTARTING, auto: 'off' });
  }

  // (c) 누른 뒤에 자동 업데이트 설정이 바뀌어도 알린 것은 그대로다
  {
    const { updater, updates, world, states, timers } = autoManager({ busy: true });
    updater.emit('update-downloaded', { version: '9.9.9' });
    assert.equal(updates.install(), true);

    world.autoInstall = false;
    updates.reconsider();
    assert.deepEqual(updates.state, { ...RESTARTING, auto: 'off' });
    assert.deepEqual(states.at(-1), updates.state);

    world.autoInstall = true;
    world.busy = false;
    updates.reconsider();
    assert.deepEqual(updates.state, RESTARTING);
    assert.equal(timers.length, 0);
    assert.deepEqual(updater.installed, [[false, true]]);
  }

  // (d) 설치를 시작하지 못했다: electron-updater 는 받아 둔 설치 파일이 없으면 quitAndInstall 안에서 바로 error 를 낸다.
  //     곧 다시 시작한다는 말을 남겨 두지 않고, 나중에 같은 버전을 다시 받아도 그 말이 되살아나지 않는다.
  {
    const { updater, updates, timers } = autoManager({ attempted: '9.9.9' });
    updater.emit('update-downloaded', { version: '9.9.9' });
    updater.quitAndInstall = () => updater.emit('error', new Error("No update filepath provided, can't quit and install"));

    assert.equal(updates.install(), true);
    assert.deepEqual(updates.state, { status: 'idle', canInstall: true });

    updater.emit('update-downloaded', { version: '9.9.9' });
    assert.deepEqual(updates.state, { status: 'ready', version: '9.9.9', auto: 'failed', message: pressAgain, canInstall: true });
    assert.equal(timers.length, 0);
  }
});

test('기록이 사라져도 한 번 시도한 버전은 이번 실행에서 다시 시도하지 않는다', () => {
  const { updater, updates, world, timers } = autoManager();
  updater.emit('update-downloaded', { version: '9.9.9' });
  timers[0].callback();
  assert.deepEqual(updater.installed, [[false, true]]);

  // 설치가 시작되지 않아 런처가 그대로 켜져 있는데, 적어 둔 기록마저 읽히지 않는다.
  world.attempted = null;
  updates.reconsider();
  assert.equal(updates.state.status, 'ready');
  assert.equal(updates.state.auto, 'failed');
  assert.equal(timers.length, 1);
});

/* ── 켜 둔 동안의 확인: 한 시간마다, 그리고 한 시간 넘게 지난 뒤 런처 창으로 돌아왔을 때 ── */

const MINUTE = 60 * 1000;
const HOUR = 60 * MINUTE;
/** 새 버전이 없다는 답. */
const NOTHING_NEW = [['update-not-available', { version: '1.0.0' }]];
/** 새 버전 9.9.9 를 찾아서 다 받았다는 답. */
const FOUND = [
  ['update-available', { version: '9.9.9' }],
  ['update-downloaded', { version: '9.9.9' }],
];
/** 곧 스스로 설치하려고 건 3초 타이머. 켜 둔 동안의 확인에 쓰는 타이머와 같은 목록(timers)에 쌓인다. */
const installTimers = (timers) => timers.filter((timer) => timer.ms === 3000);

test('한 시간이 지나기 전에는 다시 확인하지 않는다', async () => {
  const { updater, updates, world } = autoManager();
  updater.script = NOTHING_NEW;
  updates.check(false);
  assert.equal(updater.checks, 1);

  world.clock = 59 * MINUTE;
  await updates.checkIfDue();
  assert.equal(updater.checks, 1, '59분 뒤에 런처 창으로 돌아와도 확인하지 않는다');

  world.clock = HOUR;
  await updates.checkIfDue();
  assert.equal(updater.checks, 2, '한 시간이 지나면 확인한다');
});

test('한 시간마다 한 번 확인하고 다음 타이머를 건다', async () => {
  // main.js 처럼: 런처 창이 뜨면 켤 때의 확인을 청하고 타이머를 건 뒤, 1초 뒤에 electron-updater 를 붙인다.
  const { updater, updates, world, timers } = autoManager({}, { attached: false });
  updater.script = NOTHING_NEW;
  const startup = updates.check(false);
  updates.startPeriodicChecks();
  assert.deepEqual(timers.map((timer) => timer.ms), [HOUR]);
  world.clock = 1000;
  updates.attach(updater);
  await startup;
  assert.equal(updater.checks, 1);

  // 켤 때의 확인은 붙인 때가 아니라 청한 때부터 센다. 그래서 첫 타이머가 울리면 바로 확인한다.
  world.clock = HOUR;
  await timers[0].callback();
  assert.equal(updater.checks, 2);
  assert.deepEqual(timers.map((timer) => timer.ms), [HOUR, HOUR], '다음 타이머를 하나 건다');

  world.clock = 2 * HOUR;
  await timers[1].callback();
  assert.equal(updater.checks, 3);
  assert.deepEqual(timers.map((timer) => timer.ms), [HOUR, HOUR, HOUR]);
  assert.equal(updates.state.status, 'up-to-date');
});

test('오래 잠들었다 깨어나도 한 번만 확인한다', async () => {
  // 잠든 사이에 울리지 못한 타이머와, 깨어나서 런처 창으로 돌아온 것(checkIfDue)이 함께 온다 (mayCheck 의 답을 함께 기다린다). 어느 쪽이 먼저 와도 같다.
  for (const order of ['타이머가 먼저', '런처 창이 먼저']) {
    const { updater, updates, world, timers } = autoManager();
    updater.script = NOTHING_NEW;
    updates.check(false);
    updates.startPeriodicChecks();

    world.clock = 8 * HOUR;

    if (order === '타이머가 먼저') {
      await Promise.all([timers[0].callback(), updates.checkIfDue()]);
    } else {
      await Promise.all([updates.checkIfDue(), timers[0].callback()]);
    }

    assert.equal(updater.checks, 2, `${order}: 밀린 확인을 몰아서 하지 않는다`);
    assert.deepEqual(timers.map((timer) => timer.ms), [HOUR, HOUR], `${order}: 다음 타이머는 하나이고, 방금 한 확인에서 한 시간 뒤에 울린다`);
  }
});

test('PC 의 시계를 되돌려도 한 시간보다 긴 타이머는 걸지 않는다', async () => {
  // setTimeout 은 약 24.8일보다 긴 시간을 받으면 바로 울린다. 남은 시간을 그대로 걸면 울리고 다시 거는 것을 끝없이 되풀이한다.
  const { updater, updates, world, timers } = autoManager({ clock: 40 * 24 * HOUR });
  updater.script = NOTHING_NEW;
  updates.check(false);
  // 확인한 뒤에 PC 의 시계를 40일 전으로 되돌렸다.
  world.clock = 0;
  updates.startPeriodicChecks();
  await timers[0].callback();
  assert.equal(timers.length, 2, '울린 뒤에 다음 타이머를 건다');
  assert.ok(
    timers.every((timer) => timer.ms > 0 && timer.ms <= HOUR),
    `타이머: ${timers.map((timer) => timer.ms).join(', ')}`,
  );
});

test('mayCheck 가 거짓이면 확인하지 않고, 참이 된 뒤 checkIfDue 에서 확인한다', async () => {
  const { updater, updates, world, timers } = autoManager();
  updater.script = NOTHING_NEW;
  updates.check(false);
  updates.startPeriodicChecks();

  // 한 시간이 됐을 때 게임이 켜져 있었다: 타이머가 울려도, 런처 창으로 돌아와도 확인하지 않는다. 타이머는 한 시간 뒤에 다시 본다.
  world.mayCheck = false;
  world.clock = HOUR;
  await timers[0].callback();
  await updates.checkIfDue();
  assert.equal(updater.checks, 1);
  assert.deepEqual(timers.map((timer) => timer.ms), [HOUR, HOUR]);

  // 게임을 끄고 런처 창으로 돌아왔다.
  world.mayCheck = true;
  world.clock = HOUR + 20 * MINUTE;
  await updates.checkIfDue();
  assert.equal(updater.checks, 2);

  // 걸려 있던 타이머가 울리면, 방금 한 확인에서 한 시간이 되는 때에 다시 울리게 건다.
  world.clock = 2 * HOUR;
  await timers[1].callback();
  assert.equal(updater.checks, 2);
  assert.equal(timers.at(-1).ms, 20 * MINUTE);

  world.clock = 2 * HOUR + 20 * MINUTE;
  await timers.at(-1).callback();
  assert.equal(updater.checks, 3);
  assert.equal(timers.at(-1).ms, HOUR);
});

test('mayCheck 가 Promise 로 거짓이라고 답하면 확인하지 않는다 (게임 실행 표지로만 아는 게임)', async () => {
  // main.js 의 mayCheck 는 모든 프로필 폴더의 게임 실행 표지를 읽고 답한다 (런처를 다시 켠 뒤에도 켜져 있는 게임).
  const { updater, updates, world, timers } = autoManager();
  updater.script = NOTHING_NEW;
  updates.check(false);
  updates.startPeriodicChecks();

  world.mayCheck = Promise.resolve(false);
  world.clock = HOUR;
  await timers[0].callback();
  await updates.checkIfDue();
  assert.equal(updater.checks, 1, '게임이 켜져 있으면 타이머가 울려도, 런처 창으로 돌아와도 확인하지 않는다');
  assert.deepEqual(timers.map((timer) => timer.ms), [HOUR, HOUR], '타이머는 한 시간 뒤에 다시 본다');

  world.mayCheck = Promise.resolve(true);
  await updates.checkIfDue();
  assert.equal(updater.checks, 2, '게임이 꺼졌다고 답하면 확인한다');
});

test('해도 되는지 묻다가 실패해도 한 시간마다의 확인은 멈추지 않고, 타이머가 오류를 밖으로 내보내지 않는다', async () => {
  // 지금의 mayCheck 는 실패하지 않는다. 나중에 실패하는 일이 생겨도 켜 둔 동안의 확인이 그 뒤로 끊기거나 처리되지 않은 거절이 남지 않게 한다.
  const { updater, updates, world, timers, logs } = autoManager();
  updater.script = NOTHING_NEW;
  updates.check(false);
  updates.startPeriodicChecks();

  // 한 시간이 됐을 때 게임 실행 표지를 읽다가 실패했다. 운영체제가 준 오류 글에는 PC 의 경로가 들어 있다.
  world.mayCheckError = Object.assign(new Error("EACCES: permission denied, open 'C:\\Users\\me\\Cafeteria\\config\\cafeteria.running'"), { code: 'EACCES' });
  world.clock = HOUR;
  const outcome = await timers[0].callback().then(
    () => '끝남',
    (error) => error,
  );
  assert.deepEqual(timers.map((timer) => timer.ms), [HOUR, HOUR], '실패해도 한 시간 뒤에 다시 보는 타이머를 건다');
  assert.equal(outcome, '끝남', '타이머가 부른 함수는 거절하지 않는다 (setTimeout 은 그 거절을 받아 줄 곳이 없다)');
  assert.equal(updater.checks, 1, '해도 되는지 모르면 확인하지 않는다');
  assert.deepEqual(
    logs,
    [['켜 둔 동안의 새 버전 확인을 하지 못했습니다.', 'EACCES', 'Error']],
    '짧은 안내문과 오류 코드·종류만 남기고, 경로가 든 오류 글은 남기지 않는다',
  );

  // 코드가 없는 오류(코드의 잘못 등)는 종류의 이름으로 알아본다.
  world.mayCheckError = new TypeError("Cannot read properties of null (reading 'mtimeMs')");
  world.clock = 2 * HOUR;
  await timers[1].callback();
  assert.equal(updater.checks, 1);
  assert.deepEqual(logs.slice(1), [['켜 둔 동안의 새 버전 확인을 하지 못했습니다.', undefined, 'TypeError']]);

  // 다음 타이머가 울릴 때는 다시 묻고 확인한다.
  world.mayCheckError = null;
  world.clock = 3 * HOUR;
  await timers[2].callback();
  assert.equal(updater.checks, 2);
  assert.deepEqual(timers.map((timer) => timer.ms), [HOUR, HOUR, HOUR, HOUR]);
});

test('런처 창으로 돌아왔을 때의 확인이 실패해도 main.js 가 거절을 받아서 짧은 안내문과 오류 코드·종류만 남긴다', async () => {
  // checkIfDue 는 mayCheck 가 실패하면 거절한다. 창의 focus 처리기가 그것을 받지 않으면 처리되지 않은 거절이 되므로 main.js 가 .catch 로 받는다.
  // 그 처리기를 main.js 에서 꺼내 가짜 updates·console 로 불러 본다.
  const source = fs.readFileSync(path.join(__dirname, '..', '..', 'src', 'main', 'main.js'), 'utf8').replace(/\r\n/g, '\n');
  const found = [...source.matchAll(/window\.on\('focus', ([\s\S]*?)\);\n/g)].map((match) => match[1]).filter((handler) => handler.includes('updates.checkIfDue()'));
  assert.equal(found.length, 1, "main.js 에서 런처 창으로 돌아왔을 때 updates.checkIfDue() 를 부르는 window.on('focus', ...) 를 하나 찾아야 한다");

  for (const [error, expected] of [
    [Object.assign(new Error("EACCES: permission denied, open 'C:\\Users\\me\\Cafeteria\\config\\cafeteria.running'"), { code: 'EACCES' }), ['EACCES', 'Error']],
    [new TypeError("Cannot read properties of null (reading 'mtimeMs')"), [undefined, 'TypeError']],
  ]) {
    const logged = [];
    const handler = new Function('updates', 'console', `return ${found[0]};`)({ checkIfDue: () => Promise.reject(error) }, { error: (...args) => logged.push(args) });
    await handler(); // 거절을 받지 않으면 여기서 실패한다
    assert.deepEqual(logged, [['[update]', '켜 둔 동안의 새 버전 확인을 하지 못했습니다.', ...expected]], '오류 글(경로가 들 수 있다)이나 오류 전체는 남기지 않는다');
  }
});

test('타이머와 런처 창으로 돌아온 것이 함께 mayCheck 의 답을 기다려도, 답을 들은 뒤에 한 번만 확인한다', async () => {
  const { updater, updates, world, timers } = autoManager();
  updater.script = NOTHING_NEW;
  updates.check(false);
  updates.startPeriodicChecks();

  // 게임 실행 표지를 읽는 동안 타이머가 울리고 런처 창으로도 돌아왔다.
  let answer;
  world.mayCheck = new Promise((resolve) => {
    answer = resolve;
  });
  world.clock = HOUR;
  const together = [timers[0].callback(), updates.checkIfDue()];
  await sleep(5);
  assert.equal(updater.checks, 1, '답을 듣기 전에는 확인하지 않는다');

  answer(true);
  await Promise.all(together);
  assert.equal(updater.checks, 2, '둘이 함께 와도 한 번만 확인한다');
  assert.deepEqual(timers.map((timer) => timer.ms), [HOUR, HOUR], '다음 타이머는 하나이고, 방금 한 확인에서 한 시간 뒤에 울린다');
});

test('PC 의 시계를 되돌려 마지막 확인이 한 시간보다 먼 앞날이 되면, 지금 확인할 때로 본다', async () => {
  const { updater, updates, world } = autoManager({ clock: 40 * 24 * HOUR });
  updater.script = NOTHING_NEW;
  updates.check(false);
  // 확인한 뒤에 PC 의 시계를 40일 전으로 되돌렸다. 남은 시간만 보면 40일 넘게 확인하지 않는다.
  world.clock = 0;
  await updates.checkIfDue();
  assert.equal(updater.checks, 2);

  // 방금 한 확인부터 다시 한 시간을 센다.
  world.clock = 59 * MINUTE;
  await updates.checkIfDue();
  assert.equal(updater.checks, 2);
});

test('나중에 찾은 새 버전은 스스로 설치하지 않는다', async () => {
  const ready = {
    status: 'ready',
    version: '9.9.9',
    auto: 'off',
    message: '새 버전 9.9.9 준비 완료. 런처를 다시 시작하면 설치됩니다.',
    canInstall: true,
  };

  for (const how of ['한 시간마다의 확인', '런처 창으로 돌아왔을 때의 확인']) {
    const { updater, updates, world, timers } = autoManager();
    updater.script = NOTHING_NEW;
    updates.check(false);
    updates.startPeriodicChecks();

    updater.script = FOUND;
    world.clock = HOUR;

    if (how === '한 시간마다의 확인') {
      await timers[0].callback();
    } else {
      await updates.checkIfDue();
    }

    assert.equal(updater.checks, 2, how);
    // [재시작해서 설치] 가 보이는 ready 이고, 곧 다시 시작한다고 알리지 않는다.
    assert.deepEqual(updates.state, ready, how);

    // 하던 일이 끝나거나 설정이 바뀌어 다시 판단해도 그대로다.
    world.busy = true;
    updates.reconsider();
    world.busy = false;
    updates.reconsider();
    assert.deepEqual(updates.state, ready, how);
    assert.deepEqual(installTimers(timers), [], `${how}: 곧 설치하려고 타이머를 걸지 않는다`);
    assert.deepEqual(updater.installed, [], how);
    assert.equal(world.attempted, null, `${how}: 스스로 설치를 시도한 적이 없다`);

    // 누르면 설치한다.
    assert.equal(updates.install(), true, how);
    assert.deepEqual(updater.installed, [[false, true]], how);
  }
});

test('켤 때 찾은 새 버전은 지금처럼 스스로 설치한다', async () => {
  // 붙이기 전에 청한 확인은 켤 때의 확인이다. 런처 창이 막 떠서 초점을 받은 것(checkIfDue)이 켤 때의 확인보다 먼저 와도 같다.
  const { updater, updates, world, timers } = autoManager({}, { attached: false });
  updater.script = FOUND;
  await updates.checkIfDue();
  const startup = updates.check(false);
  updates.startPeriodicChecks();
  world.clock = 1000;
  updates.attach(updater);
  await startup;

  assert.equal(updater.checks, 1);
  assert.equal(updates.state.status, 'installing');
  assert.equal(installTimers(timers).length, 1);
  installTimers(timers)[0].callback();
  assert.deepEqual(updater.installed, [[false, true]]);
  assert.equal(world.attempted, '9.9.9');
});

test('직접 누른 확인으로 찾은 새 버전은 지금처럼 스스로 설치한다', async () => {
  const { updater, updates, world, timers } = autoManager();
  updater.script = NOTHING_NEW;
  updates.check(false);
  updates.startPeriodicChecks();
  // 한 시간 뒤의 확인은 새 버전을 찾지 못했다.
  world.clock = HOUR;
  await timers[0].callback();
  assert.equal(updater.checks, 2);

  updater.script = FOUND;
  world.clock = HOUR + 10 * MINUTE;
  await updates.check(true);
  assert.equal(updater.checks, 3);
  assert.equal(updates.state.status, 'installing');
  assert.equal(installTimers(timers).length, 1);
  installTimers(timers)[0].callback();
  assert.deepEqual(updater.installed, [[false, true]]);
});

test('나중 확인의 실패는 조용하다', async () => {
  const { updater, updates, world, states, timers } = autoManager();
  // 직접 누른 확인이 실패한 것은 알린다. 그 뒤의 나중 확인까지 알리게 되지 않는다.
  updater.script = [['error', new Error('net::ERR_INTERNET_DISCONNECTED')]];
  await updates.check(true);
  assert.equal(updates.state.status, 'error');
  updates.startPeriodicChecks();

  // 오류 이벤트로 실패한 것도, 이벤트 없이 실패한 것도 안내문 없이 idle 로 돌아가고, 다음 확인은 그대로 한다.
  const failures = [['error', new Error('net::ERR_INTERNET_DISCONNECTED')], ['throw', new Error('404 릴리스 없음')]];

  for (const [index, failure] of failures.entries()) {
    updater.script = [failure];
    const before = states.length;
    world.clock = (index + 1) * HOUR;
    await timers.at(-1).callback();
    await sleep(5);
    assert.equal(updater.checks, index + 2, failure[0]);
    assert.deepEqual(
      states.slice(before),
      [
        { status: 'checking', canInstall: true },
        { status: 'idle', canInstall: true },
      ],
      failure[0],
    );
  }

  updater.script = NOTHING_NEW;
  world.clock = 3 * HOUR;
  await timers.at(-1).callback();
  assert.equal(updater.checks, 4);
  assert.equal(updates.state.status, 'up-to-date');
});

test('압축본에서 새 버전이 나왔다고 알린 동안에는 나중 확인을 하지 않는다 (인터넷이 끊겨도 그 알림이 남는다)', async () => {
  const { updater, updates, world, timers } = autoManager({ canInstall: false });
  updater.script = [['update-available', { version: '9.9.9' }]];
  await updates.check(false);
  updates.startPeriodicChecks();
  assert.equal(updates.state.status, 'available');

  // 그 뒤로 인터넷이 끊겼다. 나중 확인이 나가서 실패하면 idle 이 되어 [받으러 가기] 알림이 사라진다.
  updater.script = [['error', new Error('net::ERR_INTERNET_DISCONNECTED')]];
  world.clock = HOUR;
  await timers.at(-1).callback();
  world.clock = 2 * HOUR;
  await updates.checkIfDue();
  await sleep(5);
  assert.equal(updater.checks, 1);
  assert.equal(updates.state.status, 'available');
  assert.equal(updates.state.version, '9.9.9');

  // 직접 누른 확인은 지금처럼 나간다.
  await updates.check(true);
  assert.equal(updater.checks, 2);
});

test('런처 상태(state:get)의 답은 업데이트 상태를 마지막 await 뒤에 읽는다 (늦게 닿은 답이 받아 둔 새 버전을 숨기지 않게)', () => {
  // 화면은 'update' 알림과 state:get 의 답을 메인이 보낸 차례대로 그린다 (답의 update 는 renderState 가 그린다). 답을 만드는 동안
  // (프로필 보기를 기다리는 사이) 켜 둔 동안의 확인이 새 버전을 다 받으면 'ready' 알림이 답보다 먼저 간다. 그 앞에서 읽어 둔 'idle' 이
  // 답에 실려 뒤에 닿으면 [재시작해서 설치] 가 숨는다 (CI 50313403201). 같은 까닭으로 계정과 게임이 켜져 있는지도 맨 끝에 읽는다
  // (그 사이에 게임이 꺼졌다는 알림이 먼저 가면, 앞에서 읽어 둔 running: true 가 플레이 버튼을 '실행 중' 으로 되돌린다).
  // 맨 끝에 읽어도 답을 보내기 전에 'ready' 알림이 먼저 닿을 수 있어서(CI 50487714582) 업데이트 상태에는 번호를 붙인다 (아래 검사).
  const source = fs.readFileSync(path.join(__dirname, '..', '..', 'src', 'main', 'main.js'), 'utf8').replace(/\r\n/g, '\n');
  const start = source.indexOf('async function currentState()');
  const body = source.slice(start, source.indexOf('\n}\n', start));
  const lastAwait = body.lastIndexOf('await ');
  assert.ok(start >= 0 && lastAwait > 0, 'main.js 에서 currentState 를 찾지 못했다');

  for (const read of ['update: { ...updates.state, seq: updateSeq }', 'account: account.publicView()', 'game: { running: Boolean(game) }']) {
    assert.ok(body.includes(read), `currentState 에 ${read} 가 없다`);
    assert.ok(body.indexOf(read) > lastAwait, `${read} 를 마지막 await 앞에서 읽는다`);
  }
});

test('메인은 화면에 넘기는 업데이트 상태(알림, state:get, update:check)마다 그때의 번호(seq)를 붙인다', () => {
  const main = fs.readFileSync(path.join(__dirname, '..', '..', 'src', 'main', 'main.js'), 'utf8');
  assert.ok(main.includes("send('update', { ...state, seq: updateSeq })"), "'update' 알림에 번호를 붙이지 않는다");
  assert.ok(main.includes("handle('update:check', async () => ({ ...(await updates.check(true)), seq: updateSeq }))"), 'update:check 의 답에 번호를 붙이지 않는다');
});

/** app.js 의 renderUpdate 를 가짜 화면 요소로 돌린다. */
function updateBox() {
  const app = fs.readFileSync(path.join(__dirname, '..', '..', 'src', 'renderer', 'app.js'), 'utf8').replace(/\r\n/g, '\n');
  const start = app.indexOf('function renderUpdate(update) {');
  assert.ok(start >= 0, 'app.js 에서 renderUpdate 를 찾지 못했다');
  const elements = {};
  const $ = (selector) => (elements[selector] ??= { style: {} });
  const state = { info: null };
  const render = vm.runInNewContext(`(${app.slice(start, app.indexOf('\n}\n', start) + 2)})`, { state, $ });
  return { state, render, shown: () => ($('#update-box').hidden ? '' : $('#update-action').textContent) };
}

test('화면은 늦게 닿은 옛 업데이트 상태로 [재시작해서 설치] 를 숨기지 않는다', () => {
  // state:get 의 답이 그 뒤에 보낸 'update' 알림보다 늦게 닿는 경우 (CI 50487714582).
  const old = { status: 'idle', seq: 3 };
  const ready = { status: 'ready', version: '9.9.9', seq: 4 };

  const open = updateBox();
  open.state.info = { appVersion: '1.0.0', update: old };
  open.render(ready);
  open.render(old);
  assert.equal(open.shown(), '재시작해서 설치');
  open.render({ status: 'up-to-date', seq: 5 });
  assert.equal(open.shown(), '');

  // 창이 막 열려 첫 답을 기다리는 동안 온 알림도 잊지 않는다.
  const loading = updateBox();
  loading.render(ready);
  loading.state.info = { appVersion: '1.0.0', update: old };
  loading.render(old);
  assert.equal(loading.shown(), '재시작해서 설치');
});
