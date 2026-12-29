'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const { AccountManager } = require('../../src/main/account');
const { LauncherError } = require('../../src/main/errors');
const { tempDir } = require('./helpers');

const DAY = 86_400_000;

function fakeVault(available = true) {
  return {
    isAvailable: () => available,
    encrypt: (text) => Buffer.from(`enc:${text}`),
    decrypt: (data) => {
      const text = data.toString();

      if (!text.startsWith('enc:')) {
        throw new Error('풀 수 없는 값');
      }

      return text.slice(4);
    },
  };
}

/** 가짜 로그인 서버의 계정들. 로그인 코드가 그 글자이고, refresh 토큰은 쓸 때마다 S1 → S2 → S3 으로 바뀐다. */
const PEOPLE = {
  S: { name: 'Steve', uuid: 'uuid-1', xuid: 'xuid-1' },
  A: { name: 'Alex', uuid: 'uuid-2', xuid: 'xuid-2' },
  N: { name: 'Notch', uuid: 'uuid-3', xuid: 'xuid-3' },
};

/** 호출을 기록하는 가짜 로그인 모듈. */
function fakeAuth(clock, overrides = {}) {
  const calls = [];
  return {
    calls,
    redeemCode: async (code) => (calls.push(`redeem:${code}`), { accessToken: `MS-${code}1`, refreshToken: `${code}1` }),
    refreshTokens: async (refresh) => {
      calls.push(`refresh:${refresh}`);
      const next = `${refresh[0]}${Number(refresh.slice(1)) + 1}`;
      return { accessToken: `MS-${next}`, refreshToken: next };
    },
    minecraftLogin: async (ms) => (calls.push(`minecraft:${ms}`), { accessToken: `MC-${ms}`, expiresAt: clock.now + DAY, ...PEOPLE[ms[3]] }),
    ...overrides,
  };
}

function setup(t, { vault = fakeVault(), overrides } = {}) {
  const clock = { now: 1_000_000 };
  const file = path.join(tempDir(t), 'account.json');
  const auth = fakeAuth(clock, overrides);
  const create = () => new AccountManager({ file, vault, auth, now: () => clock.now }).load();
  return { clock, file, auth, create };
}

const stored = (file) => JSON.parse(fs.readFileSync(file, 'utf8'));
const encrypted = (token) => ({ encrypted: Buffer.from(`enc:${token}`).toString('base64') });
/** 저장 파일의 계정 하나. token 이 없으면 만료된 계정. */
const entry = (person, token) => ({ name: PEOPLE[person].name, uuid: PEOPLE[person].uuid, refreshToken: token ? encrypted(token) : null });
/** 목록에 보이는 차례: 만료된 계정은 이름 뒤에 *, 선택한 계정은 [ ]. */
const listed = (account) => {
  const { id, accounts } = account.publicView();
  return accounts.map((item) => `${item.name}${item.expired ? '*' : ''}`).map((name, index) => (accounts[index].id === id ? `[${name}]` : name)).join(' ');
};
const NOBODY = { loggedIn: false, id: null, name: '', accounts: [] };

function deferred() {
  let release;
  const promise = new Promise((resolve) => {
    release = resolve;
  });
  return { promise, release };
}

test('로그인하면 이름을 보여 주고 refresh 토큰을 암호화해서 저장한다', async (t) => {
  const { file, create } = setup(t);
  const account = await create();
  assert.deepEqual(account.publicView(), NOBODY);
  assert.deepEqual(await account.completeLogin('S'), { loggedIn: true, id: 'uuid-1', name: 'Steve', accounts: [{ id: 'uuid-1', name: 'Steve', expired: false }] });
  assert.deepEqual(stored(file), { selected: 'uuid-1', accounts: [entry('S', 'S1')] });
  assert.deepEqual(await account.session(), { accessToken: 'MC-MS-S1', name: 'Steve', uuid: 'uuid-1', xuid: 'xuid-1' });
});

test('런처를 다시 켜면 네트워크 없이 이름을 보여 주고, 세션을 요청할 때 갱신한다', async (t) => {
  const { file, auth, create } = setup(t);
  await (await create()).completeLogin('S');
  auth.calls.length = 0;

  const account = await create();
  assert.equal(listed(account), '[Steve]');
  assert.deepEqual(auth.calls, []);
  assert.equal((await account.session()).accessToken, 'MC-MS-S2');
  assert.deepEqual(auth.calls, ['refresh:S1', 'minecraft:MS-S2']);
  assert.deepEqual(stored(file).accounts, [entry('S', 'S2')]);
});

test('옛 파일(계정 하나)은 로그인된 채로 읽고, 다음에 쓸 때 새 모양이 된다', async (t) => {
  const { file, create } = setup(t);
  // 2.5.3 까지의 모양
  fs.writeFileSync(file, JSON.stringify({ name: 'Steve', uuid: 'uuid-1', refreshToken: encrypted('S7') }));
  const account = await create();
  assert.deepEqual(account.publicView(), { loggedIn: true, id: 'uuid-1', name: 'Steve', accounts: [{ id: 'uuid-1', name: 'Steve', expired: false }] });
  assert.equal((await account.session()).accessToken, 'MC-MS-S8');
  assert.deepEqual(stored(file), { selected: 'uuid-1', accounts: [entry('S', 'S8')] });
});

test('어느 앱의 로그인인지 계정마다 적어 두고, 갱신할 때 알려 준다', async (t) => {
  const { file, auth, create } = setup(t);
  const { redeemCode, refreshTokens } = auth;
  const asked = [];
  auth.redeemCode = async (login) => ({ ...(await redeemCode(login)), clientId: 'our-app' });
  auth.refreshTokens = async (refresh, clientId) => (asked.push([refresh, clientId]), refreshTokens(refresh));
  const ours = (token) => ({ ...entry('A', token), refreshToken: { ...encrypted(token), clientId: 'our-app' } });
  // Steve 는 우리 앱을 쓰기 전의 로그인이라 앱 ID 가 없다.
  fs.writeFileSync(file, JSON.stringify({ selected: 'uuid-1', accounts: [entry('S', 'S1')] }));
  await (await create()).completeLogin('A');
  assert.deepEqual(stored(file).accounts, [entry('S', 'S1'), ours('A1')]);

  const account = await create();
  await account.session();
  await account.select('uuid-1');
  await account.session();
  assert.deepEqual(asked, [['A1', 'our-app'], ['S1', undefined]]);
  assert.deepEqual(stored(file).accounts, [entry('S', 'S2'), ours('A2')], '갱신해도 그 앱의 로그인이다');
});

test('유효한 세션은 다시 요청하지 않고, 만료 5분 전부터 갱신한다', async (t) => {
  const { clock, auth, create } = setup(t);
  const account = await create();
  await account.completeLogin('S');
  auth.calls.length = 0;

  clock.now += DAY - 6 * 60_000;
  await account.session();
  assert.deepEqual(auth.calls, []);

  clock.now += 2 * 60_000;
  assert.equal((await account.session()).accessToken, 'MC-MS-S2');
  assert.deepEqual(auth.calls, ['refresh:S1', 'minecraft:MS-S2']);
});

test('동시에 여러 번 요청해도 갱신은 한 번만 나간다', async (t) => {
  const { auth, create } = setup(t);
  await (await create()).completeLogin('S');
  auth.calls.length = 0;

  const account = await create();
  const sessions = await Promise.all([account.session(), account.session(), account.session()]);
  assert.deepEqual(sessions.map((session) => session.accessToken), ['MC-MS-S2', 'MC-MS-S2', 'MC-MS-S2']);
  assert.deepEqual(auth.calls, ['refresh:S1', 'minecraft:MS-S2']);
});

test('계정을 더하면 그 계정이 선택되고 앞 계정도 남는다', async (t) => {
  const { file, create } = setup(t);
  const account = await create();
  await account.completeLogin('S');
  const view = await account.completeLogin('A');
  assert.deepEqual([view.loggedIn, view.id, view.name], [true, 'uuid-2', 'Alex']);
  assert.equal(listed(account), 'Steve [Alex]');
  assert.deepEqual(stored(file), { selected: 'uuid-2', accounts: [entry('S', 'S1'), entry('A', 'A1')] });
});

test('같은 계정으로 다시 로그인하면 늘어나지 않고 그 자리에서 바뀐다', async (t) => {
  const { file, auth, create } = setup(t);
  const account = await create();
  await account.completeLogin('S');
  await account.completeLogin('A');
  auth.redeemCode = async () => ({ accessToken: 'MS-S50', refreshToken: 'S50' });
  await account.completeLogin('S');
  assert.equal(listed(account), '[Steve] Alex');
  assert.deepEqual(stored(file), { selected: 'uuid-1', accounts: [entry('S', 'S50'), entry('A', 'A1')] });
  assert.equal((await account.session()).accessToken, 'MC-MS-S50');
});

test('우리 앱을 쓰기 전의 계정으로 다시 로그인하면 우리 앱의 로그인으로 바뀌고, 그 뒤로는 우리 앱으로 갱신한다', async (t) => {
  const { file, auth, create } = setup(t);
  const { redeemCode, refreshTokens } = auth;
  const asked = [];
  auth.redeemCode = async (login) => ({ ...(await redeemCode(login)), clientId: 'our-app' });
  auth.refreshTokens = async (refresh, clientId) => (asked.push([refresh, clientId]), refreshTokens(refresh));
  fs.writeFileSync(file, JSON.stringify({ selected: 'uuid-1', accounts: [entry('S', 'S7')] }));
  await (await create()).completeLogin('S');
  assert.deepEqual(stored(file).accounts, [{ ...entry('S', 'S1'), refreshToken: { ...encrypted('S1'), clientId: 'our-app' } }]);

  await (await create()).session();
  assert.deepEqual(asked, [['S1', 'our-app']]);
});

test('새로 하는 로그인이 실패하면 있던 계정과 파일이 그대로다', async (t) => {
  const { file, auth, create } = setup(t);
  const account = await create();
  await account.completeLogin('S');
  await account.completeLogin('A');
  const before = stored(file);
  const { redeemCode, minecraftLogin } = auth;

  for (const [step, code] of [['redeemCode', 'LOGIN_FAILED'], ['minecraftLogin', 'XBOX_CHILD'], ['minecraftLogin', 'NO_MINECRAFT'], ['minecraftLogin', 'NETWORK']]) {
    Object.assign(auth, { redeemCode, minecraftLogin });
    auth[step] = async () => {
      throw new LauncherError(code, '실패');
    };

    // 없던 계정(N)을 추가하다가, 그리고 있는 계정(S)에 다시 로그인하다가
    for (const login of ['N', 'S']) {
      await assert.rejects(account.completeLogin(login), { code });
      assert.equal(listed(account), 'Steve [Alex]');
      assert.deepEqual(stored(file), before);
    }
  }

  assert.equal((await account.session()).name, 'Alex');
});

test('계정을 바꾸면 그 계정의 세션을 주고, 오갈 때 유효한 세션을 다시 받지 않으며, 다시 켜도 선택이 남는다', async (t) => {
  const { file, auth, create } = setup(t);
  const account = await create();
  await account.completeLogin('S');
  await account.completeLogin('A');
  auth.calls.length = 0;

  assert.equal((await account.select('uuid-1')).name, 'Steve');
  assert.deepEqual(await account.session(), { accessToken: 'MC-MS-S1', name: 'Steve', uuid: 'uuid-1', xuid: 'xuid-1' });
  assert.equal((await account.select('uuid-2')).name, 'Alex');
  assert.equal((await account.session()).name, 'Alex');
  assert.equal((await account.select('uuid-1')).name, 'Steve');
  assert.deepEqual(auth.calls, []);

  assert.equal(stored(file).selected, 'uuid-1');
  const restarted = await create();
  assert.equal(listed(restarted), '[Steve] Alex');
  assert.equal((await restarted.session()).accessToken, 'MC-MS-S2');
  assert.deepEqual(stored(file).accounts, [entry('S', 'S2'), entry('A', 'A1')], '다른 계정의 로그인은 그대로다');
});

test('목록에 없는 id 는 고를 수 없다', async (t) => {
  const { create } = setup(t);
  const account = await create();
  await account.completeLogin('S');

  for (const id of ['uuid-2', '', undefined, null, '__proto__', { uuid: 'uuid-1' }]) {
    await assert.rejects(account.select(id), { code: 'NO_ACCOUNT' });
    await account.logout(id);
  }

  assert.equal(listed(account), '[Steve]');
});

test('선택한 계정에서 로그아웃하면 쓸 수 있는 다른 계정이 선택된다', async (t) => {
  const { file, create } = setup(t);
  // 첫 계정은 로그인이 만료됐다
  fs.writeFileSync(file, JSON.stringify({ selected: 'uuid-3', accounts: [entry('S'), entry('A', 'A1'), entry('N', 'N1')] }));
  const account = await create();
  assert.equal(listed(account), 'Steve* Alex [Notch]');

  await account.logout('uuid-3');
  assert.equal(listed(account), 'Steve* [Alex]');
  assert.deepEqual(stored(file), { selected: 'uuid-2', accounts: [entry('S'), entry('A', 'A1')] });

  const view = await account.logout('uuid-2');
  assert.equal(listed(account), '[Steve*]', '쓸 수 있는 계정이 없으면 남은 첫 계정');
  assert.equal(view.loggedIn, false);
  await account.logout('uuid-1');
  assert.deepEqual(account.publicView(), NOBODY);
  assert.equal(fs.existsSync(file), false, '남은 계정이 없으면 파일도 없다');
});

test('선택하지 않은 계정에서 로그아웃하면 선택은 그대로다', async (t) => {
  const { file, create } = setup(t);
  const account = await create();
  await account.completeLogin('S');
  await account.completeLogin('A');
  await account.logout('uuid-1');
  assert.equal(listed(account), '[Alex]');
  assert.deepEqual(stored(file), { selected: 'uuid-2', accounts: [entry('A', 'A1')] });
});

test('만료된 계정은 토큰을 지우고 이름을 남긴다. 다른 계정으로 저절로 바뀌지 않는다', async (t) => {
  const overrides = {
    refreshTokens: async () => {
      throw new LauncherError('LOGIN_EXPIRED', '로그인이 만료됐습니다. 다시 로그인해 주세요.');
    },
  };
  const { file, create } = setup(t, { overrides });
  const first = await create();
  await first.completeLogin('A');
  await first.completeLogin('S');

  const account = await create();
  await assert.rejects(account.session(), { code: 'LOGIN_EXPIRED' });
  assert.deepEqual(account.publicView(), {
    loggedIn: false,
    id: 'uuid-1',
    name: 'Steve',
    expired: true,
    accounts: [{ id: 'uuid-2', name: 'Alex', expired: false }, { id: 'uuid-1', name: 'Steve', expired: true }],
  });
  assert.deepEqual(stored(file), { selected: 'uuid-1', accounts: [entry('A', 'A1'), entry('S')] });
  await assert.rejects(account.session(), { code: 'LOGIN_REQUIRED' });

  // 런처를 다시 켜도 이름이 남아 있고, 다시 로그인하면 풀린다.
  const restarted = await create();
  assert.equal(listed(restarted), 'Alex [Steve*]');
  const view = await restarted.completeLogin('S');
  assert.deepEqual([view.loggedIn, 'expired' in view], [true, false]);
  assert.equal(listed(restarted), 'Alex [Steve]');
});

test('연결 실패나 서버 오류에는 계정을 지우지 않는다', async (t) => {
  for (const code of ['NETWORK', 'LOGIN_FAILED', 'XBOX_CHILD']) {
    const overrides = {
      refreshTokens: async () => {
        throw new LauncherError(code, '실패');
      },
    };
    const { file, create } = setup(t, { overrides });
    await (await create()).completeLogin('S');

    const account = await create();
    await assert.rejects(account.session(), { code });
    assert.equal(listed(account), '[Steve]');
    assert.deepEqual(stored(file).accounts, [entry('S', 'S1')]);
  }
});

test('옛 앱이 Minecraft 서버에서 막히면 토큰은 두고 다시 로그인하라고 알린다', async (t) => {
  const refused = (step, status) => async () => {
    throw new LauncherError('LOGIN_FAILED', '잠시 후 다시 시도해 주세요.', { step, status });
  };
  const { file, auth, create } = setup(t);
  const ours = { ...entry('A', 'A1'), refreshToken: { ...encrypted('A1'), clientId: 'our-app' } };
  fs.writeFileSync(file, JSON.stringify({ selected: 'uuid-1', accounts: [entry('S', 'S1'), ours] }));
  const account = await create();

  auth.minecraftLogin = refused('Minecraft', 403);
  await assert.rejects(account.session(), (error) => error.code === 'LOGIN_FAILED' && error.message.includes('계정 추가') && error.details.status === 403);
  assert.equal(listed(account), '[Steve] Alex', '잠깐의 거절일 수도 있어서 로그인은 지우지 않는다');
  assert.deepEqual(stored(file).accounts, [entry('S', 'S1'), ours]);

  // 다른 단계나 다른 상태, 그리고 우리 앱의 로그인은 다시 로그인해도 풀리지 않는다.
  for (const [id, step, status] of [['uuid-1', 'Minecraft', 503], ['uuid-1', '프로필', 403], ['uuid-2', 'Minecraft', 403]]) {
    auth.minecraftLogin = refused(step, status);
    await account.select(id);
    await assert.rejects(account.session(), { code: 'LOGIN_FAILED', message: '잠시 후 다시 시도해 주세요.' });
  }
});

test('로그인하지 않았으면 LOGIN_REQUIRED', async (t) => {
  const { create } = setup(t);
  await assert.rejects((await create()).session(), { code: 'LOGIN_REQUIRED' });
});

test('로그아웃하면 파일과 메모리의 토큰을 모두 지운다', async (t) => {
  const { file, create } = setup(t);
  const account = await create();
  await account.completeLogin('S');
  assert.deepEqual(await account.logout('uuid-1'), NOBODY);
  assert.equal(fs.existsSync(file), false);
  await assert.rejects(account.session(), { code: 'LOGIN_REQUIRED' });
});

test('암호화를 쓸 수 없으면 디스크에 저장하지 않고 실행 중에만 유지한다', async (t) => {
  const { file, create } = setup(t, { vault: fakeVault(false) });
  const account = await create();
  await account.completeLogin('S');
  await account.completeLogin('A');
  await account.select('uuid-1');
  assert.equal(listed(account), '[Steve] Alex');
  assert.equal((await account.session()).accessToken, 'MC-MS-S1');
  assert.equal(fs.existsSync(file), false);
  assert.deepEqual((await create()).publicView(), NOBODY);
});

test('깨진 파일은 로그인하지 않은 것으로 보고, 모양이 틀린 계정만 뺀다', async (t) => {
  const { file, create } = setup(t);
  fs.writeFileSync(file, '{ 깨진 JSON');
  assert.deepEqual((await create()).publicView(), NOBODY);

  for (const broken of [null, 7, [], { accounts: 'x' }, { name: 'Steve' }, { accounts: [null, 7, { name: 'Steve' }, { uuid: 'uuid-1' }, { name: 'Steve', uuid: '' }] }]) {
    fs.writeFileSync(file, JSON.stringify(broken));
    assert.deepEqual((await create()).publicView(), NOBODY, JSON.stringify(broken));
  }

  // 같은 계정이 두 번 적혀 있으면 하나만, 선택한 계정이 목록에 없으면 첫 계정
  fs.writeFileSync(file, JSON.stringify({ selected: 'uuid-9', accounts: [entry('A', 'A1'), null, entry('A', 'A2'), entry('S', 'S1')] }));
  assert.equal(listed(await create()), '[Alex] Steve');
});

test('저장한 토큰을 풀 수 없으면 이름을 남기고 다시 로그인하게 한다. 풀지 못한 값은 버리지 않는다', async (t) => {
  const { file, create } = setup(t);
  const foreign = { encrypted: Buffer.from('다른 PC 의 값').toString('base64') };
  fs.writeFileSync(file, JSON.stringify({ name: 'Steve', uuid: 'uuid-1', refreshToken: foreign }));
  const account = await create();
  assert.equal(listed(account), '[Steve*]');
  await assert.rejects(account.session(), { code: 'LOGIN_REQUIRED' });

  // 보안 저장소가 잠깐 막힌 것일 수 있으므로 다른 계정을 더해 파일을 다시 써도 그 값은 그대로 둔다.
  await account.completeLogin('A');
  assert.deepEqual(stored(file).accounts, [{ name: 'Steve', uuid: 'uuid-1', refreshToken: foreign }, entry('A', 'A1')]);

  // 암호화하지 않은 값은 쓰지 않는다.
  fs.writeFileSync(file, JSON.stringify({ name: 'Steve', uuid: 'uuid-1', refreshToken: { plain: 'S1' } }));
  assert.equal(listed(await create()), '[Steve*]');
});

test('화면에 넘기는 값과 저장 파일에 토큰이 평문으로 들어가지 않는다', async (t) => {
  const { file, create } = setup(t);
  const account = await create();
  await account.completeLogin('S');
  await account.completeLogin('A');
  const view = JSON.stringify(account.publicView());
  const text = fs.readFileSync(file, 'utf8');

  for (const secret of ['S1', 'A1', 'MS-S1', 'MC-MS-S1', 'MC-MS-A1']) {
    assert.ok(!text.includes(secret), secret);
    assert.ok(!view.includes(secret), secret);
  }

  assert.ok(!view.includes(encrypted('S1').encrypted), '암호화한 토큰도 화면에 넘기지 않는다');
});

/** 갱신을 붙잡아 두는 계정: Steve(S1, 선택됨)와 Alex(A1)가 있고, refresh:S1 은 gate 를 풀 때까지 기다린다. */
async function heldRefresh(t, { expire = false } = {}) {
  const gate = deferred();
  const context = setup(t);
  const { refreshTokens } = context.auth;
  context.auth.refreshTokens = async (refresh) => {
    if (refresh === 'S1') {
      await gate.promise;

      if (expire) {
        throw new LauncherError('LOGIN_EXPIRED', '로그인이 만료됐습니다. 다시 로그인해 주세요.');
      }
    }

    return refreshTokens(refresh);
  };
  fs.writeFileSync(context.file, JSON.stringify({ selected: 'uuid-1', accounts: [entry('S', 'S1'), entry('A', 'A1')] }));
  return { ...context, gate, account: await context.create() };
}

test('갱신하는 동안 로그아웃한 계정은 되살아나지 않는다', async (t) => {
  for (const expire of [false, true]) {
    const { file, gate, account } = await heldRefresh(t, { expire });
    const rejected = assert.rejects(account.session(), (error) => error instanceof LauncherError && error.code === 'LOGIN_REQUIRED');
    await account.logout('uuid-1');
    gate.release();
    await rejected;
    assert.equal(listed(account), '[Alex]');
    assert.deepEqual(stored(file), { selected: 'uuid-2', accounts: [entry('A', 'A1')] });
  }
});

test('갱신하는 동안 같은 계정으로 다시 로그인하면 새 로그인이 남는다', async (t) => {
  for (const expire of [false, true]) {
    const { file, auth, gate, account } = await heldRefresh(t, { expire });
    const rejected = assert.rejects(account.session(), { code: 'LOGIN_REQUIRED' });
    auth.redeemCode = async () => ({ accessToken: 'MS-S50', refreshToken: 'S50' });
    await account.completeLogin('S');
    gate.release();
    await rejected;
    assert.equal(listed(account), '[Steve] Alex');
    assert.deepEqual(stored(file), { selected: 'uuid-1', accounts: [entry('S', 'S50'), entry('A', 'A1')] });
    assert.equal((await account.session()).accessToken, 'MC-MS-S50');
  }
});

test('갱신하는 동안 계정을 바꿔도 두 계정의 새 토큰과 마지막 선택이 파일에 남고, 시작한 계정의 세션을 준다', async (t) => {
  const { file, gate, account } = await heldRefresh(t);
  const steve = account.session();
  await account.select('uuid-2');
  assert.equal((await account.session()).accessToken, 'MC-MS-A2');
  gate.release();
  assert.equal((await steve).name, 'Steve');
  assert.equal(listed(account), 'Steve [Alex]');
  assert.deepEqual(stored(file), { selected: 'uuid-2', accounts: [entry('S', 'S2'), entry('A', 'A2')] });
});

test('갱신하는 동안 계정을 바꿨는데 앞 계정이 만료됐으면 그 계정만 만료로 남는다', async (t) => {
  const { file, gate, account } = await heldRefresh(t, { expire: true });
  const steve = assert.rejects(account.session(), { code: 'LOGIN_EXPIRED' });
  await account.select('uuid-2');
  gate.release();
  await steve;
  assert.equal(listed(account), 'Steve* [Alex]');
  assert.deepEqual(stored(file), { selected: 'uuid-2', accounts: [entry('S'), entry('A', 'A1')] });
});

test('쓰기가 겹쳐도 마지막 목록이 남는다', async (t) => {
  const { file, create } = setup(t);
  const account = await create();
  await account.completeLogin('S');
  await account.completeLogin('A');
  await account.completeLogin('N');
  await Promise.all([account.select('uuid-1'), account.select('uuid-2'), account.select('uuid-3'), account.logout('uuid-2'), account.select('uuid-1'), account.logout('uuid-3')]);
  assert.equal(listed(account), '[Steve]');
  assert.deepEqual(stored(file), { selected: 'uuid-1', accounts: [entry('S', 'S1')] });
  assert.deepEqual(fs.readdirSync(path.dirname(file)), ['account.json'], '임시 파일이 남지 않는다');
});

test('한 번 쓰지 못해도 다음 쓰기는 된다', async (t) => {
  const { file, create } = setup(t);
  const account = await create();
  fs.mkdirSync(file); // 파일 자리에 폴더가 있으면 이름을 바꾸지 못한다
  await assert.rejects(account.completeLogin('S'));
  fs.rmdirSync(file);
  await account.completeLogin('A');
  assert.deepEqual(stored(file), { selected: 'uuid-2', accounts: [entry('S', 'S1'), entry('A', 'A1')] });
});

test('전환이나 로그아웃을 파일에 쓰지 못하면 앞 상태 그대로고, 다시 하면 된다', async (t) => {
  const { file, create } = setup(t);
  const account = await create();
  await account.completeLogin('S');
  await account.completeLogin('A');
  /** 다른 프로그램이 파일을 잡고 있는 것처럼, 파일 자리에 폴더를 두고 한다. 바꾸지도 지우지도 못한다. */
  const whileLocked = async (action) => {
    const content = fs.readFileSync(file);
    fs.rmSync(file);
    fs.mkdirSync(file);
    await assert.rejects(action());
    fs.rmdirSync(file);
    fs.writeFileSync(file, content);
  };
  await whileLocked(() => account.select('uuid-1'));
  assert.equal(listed(account), 'Steve [Alex]');
  await whileLocked(() => account.logout('uuid-2'));
  assert.equal(listed(account), 'Steve [Alex]', '목록에서만 빠지면 토큰이 파일에 남은 채 로그아웃한 것으로 보인다');
  await account.logout('uuid-2');
  assert.deepEqual(stored(file), { selected: 'uuid-1', accounts: [entry('S', 'S1')] });
  // 마지막 계정이면 파일을 지운다. 지우지 못해도 마찬가지다.
  await whileLocked(() => account.logout('uuid-1'));
  assert.equal(listed(account), '[Steve]');
  await account.logout('uuid-1');
  assert.equal(fs.existsSync(file), false);
});

test('쓰지 못한 전환은 그 뒤에 한 전환과 로그아웃을 되돌리지 않는다', async (t) => {
  const { file, create } = setup(t);
  const account = await create();

  for (const code of ['S', 'A', 'N']) {
    await account.completeLogin(code);
  }

  /** 첫째 일은 쓰지 못하고, 겹쳐서 부른 둘째 일은 쓴다. */
  const firstFails = async (first, second) => {
    fs.rmSync(file);
    fs.mkdirSync(file);
    const [failed, next] = [first(), second()];
    await assert.rejects(failed);
    fs.rmdirSync(file); // 둘째는 아직 임시 파일을 쓰는 중이다
    await next;
  };
  await firstFails(
    () => account.select('uuid-1'),
    () => account.select('uuid-2'),
  );
  assert.equal(listed(account), 'Steve [Alex] Notch');
  assert.equal(stored(file).selected, 'uuid-2');
  await firstFails(
    () => account.select('uuid-1'),
    () => account.logout('uuid-3'),
  );
  assert.equal(listed(account), 'Steve [Alex]');
  assert.deepEqual(stored(file), { selected: 'uuid-2', accounts: [entry('S', 'S1'), entry('A', 'A1')] });
});
