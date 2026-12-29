'use strict';

const assert = require('node:assert/strict');
const crypto = require('node:crypto');
const { afterEach, test } = require('node:test');
const { MSA } = require('../../src/main/constants');
const http = require('../../src/main/http');
const auth = require('../../src/main/ms-auth');
const { fakeFetch } = require('./helpers');

afterEach(() => http.setFetch((...args) => globalThis.fetch(...args)));

const TOKEN_URL = 'https://login.microsoftonline.com/consumers/oauth2/v2.0/token';
/** 옛 앱(마인크래프트 공식 런처의 공개 ID)의 토큰 주소. */
const OLD_TOKEN_URL = 'https://login.live.com/oauth20_token.srf';
const XBOX_URL = 'https://user.auth.xboxlive.com/user/authenticate';
const XSTS_URL = 'https://xsts.auth.xboxlive.com/xsts/authorize';
const MINECRAFT_URL = 'https://api.minecraftservices.com/authentication/login_with_xbox';
const PROFILE_URL = 'https://api.minecraftservices.com/minecraft/profile';
/** 진짜처럼 생긴 Minecraft 토큰 (JWT). payload 에 xuid 가 들어 있다. */
const MC_TOKEN = `h.${Buffer.from(JSON.stringify({ xuid: '2535400000000000' })).toString('base64url')}.s`;

function routes(overrides = {}) {
  return {
    [TOKEN_URL]: { json: { access_token: 'MS_ACCESS', refresh_token: 'MS_REFRESH' } },
    [XBOX_URL]: { json: { Token: 'XBL_TOKEN', DisplayClaims: { xui: [{ uhs: 'UHS' }] } } },
    [XSTS_URL]: { json: { Token: 'XSTS_TOKEN', DisplayClaims: { xui: [{ uhs: 'UHS' }] } } },
    [MINECRAFT_URL]: { json: { access_token: MC_TOKEN, expires_in: 86400 } },
    [PROFILE_URL]: { json: { id: '0123456789abcdef0123456789abcdef', name: 'Steve' } },
    ...overrides,
  };
}

test('로그인 주소에 우리 앱 ID, 돌아올 주소, 범위, 계정 선택이 들어간다', () => {
  const url = new URL(auth.startLogin().url);
  assert.equal(url.origin + url.pathname, 'https://login.microsoftonline.com/consumers/oauth2/v2.0/authorize');
  assert.equal(url.searchParams.get('client_id'), MSA.clientId);
  assert.equal(url.searchParams.get('response_type'), 'code');
  assert.equal(url.searchParams.get('redirect_uri'), 'https://login.microsoftonline.com/consumers/oauth2/nativeclient');
  assert.equal(url.searchParams.get('scope'), 'XboxLive.signin offline_access');
  assert.equal(url.searchParams.get('prompt'), 'select_account');
});

test('로그인마다 검증값을 새로 만들고, 주소에는 그 해시만 넣는다 (PKCE)', () => {
  const { url, verifier } = auth.startLogin();
  const { searchParams } = new URL(url);
  assert.match(verifier, /^[\w-]{43}$/);
  assert.equal(searchParams.get('code_challenge_method'), 'S256');
  assert.equal(searchParams.get('code_challenge'), crypto.createHash('sha256').update(verifier).digest('base64url'));
  assert.ok(!url.includes(verifier));
  assert.notEqual(auth.startLogin().verifier, verifier);
});

test('돌아온 주소에서 코드나 오류를 꺼낸다', () => {
  assert.deepEqual(auth.parseRedirect('https://login.microsoftonline.com/consumers/oauth2/nativeclient?code=M.C123_BAY&lc=1042'), { code: 'M.C123_BAY' });
  assert.deepEqual(auth.parseRedirect('https://login.microsoftonline.com/consumers/oauth2/nativeclient?error=access_denied&error_description=x'), { error: 'access_denied' });
  assert.deepEqual(auth.parseRedirect('https://login.microsoftonline.com/consumers/oauth2/nativeclient'), { error: 'no_code' });
  assert.equal(auth.parseRedirect('https://login.microsoftonline.com/consumers/oauth2/v2.0/authorize?client_id=1'), null);
  assert.equal(auth.parseRedirect('https://login.live.com/oauth20_authorize.srf?client_id=1'), null);
  assert.equal(auth.parseRedirect('https://evil.example.com/consumers/oauth2/nativeclient?code=1'), null);
  assert.equal(auth.parseRedirect('https://login.microsoftonline.com.evil.example.com/consumers/oauth2/nativeclient?code=1'), null);
  assert.equal(auth.parseRedirect('https://login.microsoftonline.com/consumers/oauth2/nativeclient2?code=1'), null);
  assert.equal(auth.parseRedirect('https://login.microsoftonline.com/consumers/oauth2/nativeclient/x?code=1'), null);
  assert.equal(auth.parseRedirect('not a url'), null);
});

test('로그인 페이지가 코드 없이 돌아오면, 사용자가 허용하지 않은 것만 취소이고 나머지는 까닭을 알린다', () => {
  assert.equal(auth.redirectError('access_denied').code, 'LOGIN_CANCELLED');

  for (const reason of ['server_error', 'temporarily_unavailable', 'unauthorized_client', 'no_code']) {
    const error = auth.redirectError(reason);
    assert.equal(error.code, 'LOGIN_FAILED');
    assert.ok(error.message.includes(reason), error.message);
    assert.deepEqual(error.details, { step: 'Microsoft', cause: reason });
  }

  // 주소에 적힌 글이라 오류 코드의 꼴이 아니면 보여 주지도 기록하지도 않는다.
  for (const text of ['<b>x</b>', 'https://evil.example.com', '비밀번호를 보내 주세요', 'a'.repeat(200)]) {
    const error = auth.redirectError(text);
    assert.equal(error.code, 'LOGIN_FAILED');
    assert.ok(!JSON.stringify([error.message, error.details]).includes(text), text);
  }
});

test('코드를 Microsoft 토큰으로 바꾸고, 어느 앱의 로그인인지 알려 준다', async () => {
  const fetch = fakeFetch(routes());
  http.setFetch(fetch);
  assert.deepEqual(await auth.redeemCode({ code: 'CODE', verifier: 'VERIFIER' }), { accessToken: 'MS_ACCESS', refreshToken: 'MS_REFRESH', clientId: MSA.clientId });
  const body = new URLSearchParams(fetch.calls[0].body);
  assert.equal(fetch.calls[0].method, 'POST');
  assert.deepEqual(Object.fromEntries(body), {
    client_id: MSA.clientId,
    code: 'CODE',
    code_verifier: 'VERIFIER',
    grant_type: 'authorization_code',
    redirect_uri: 'https://login.microsoftonline.com/consumers/oauth2/nativeclient',
    scope: 'XboxLive.signin offline_access',
  });
});

test('우리 앱의 로그인은 우리 앱으로 갱신한다', async () => {
  const fetch = fakeFetch(routes());
  http.setFetch(fetch);
  assert.deepEqual(await auth.refreshTokens('OLD_REFRESH', MSA.clientId), { accessToken: 'MS_ACCESS', refreshToken: 'MS_REFRESH' });
  const body = new URLSearchParams(fetch.calls[0].body);
  assert.equal(body.get('grant_type'), 'refresh_token');
  assert.equal(body.get('refresh_token'), 'OLD_REFRESH');
  assert.equal(body.get('client_id'), MSA.clientId);
  assert.equal(body.get('scope'), 'XboxLive.signin offline_access');
});

test('우리 앱을 쓰기 전의 로그인(앱 ID 가 적혀 있지 않다)은 옛 앱으로 갱신한다', async () => {
  const fetch = fakeFetch({ [OLD_TOKEN_URL]: { json: { access_token: 'MS_ACCESS', refresh_token: 'MS_REFRESH' } } });
  http.setFetch(fetch);
  assert.deepEqual(await auth.refreshTokens('OLD_REFRESH', undefined), { accessToken: 'MS_ACCESS', refreshToken: 'MS_REFRESH' });
  assert.deepEqual(Object.fromEntries(new URLSearchParams(fetch.calls[0].body)), {
    client_id: '00000000402b5328',
    grant_type: 'refresh_token',
    redirect_uri: 'https://login.live.com/oauth20_desktop.srf',
    refresh_token: 'OLD_REFRESH',
  });
});

test('Microsoft 토큰으로 Xbox, XSTS 를 거쳐 Minecraft 세션을 얻는다', async () => {
  const fetch = fakeFetch(routes());
  http.setFetch(fetch);
  assert.deepEqual(await auth.minecraftLogin('MS_ACCESS', 1_000_000), {
    accessToken: MC_TOKEN,
    expiresAt: 1_000_000 + 86400 * 1000,
    name: 'Steve',
    uuid: '0123456789abcdef0123456789abcdef',
    xuid: '2535400000000000',
  });
  assert.deepEqual(fetch.calls.map((call) => call.url), [XBOX_URL, XSTS_URL, MINECRAFT_URL, PROFILE_URL]);
  const xbox = JSON.parse(fetch.calls[0].body);
  assert.equal(xbox.Properties.RpsTicket, 'd=MS_ACCESS');
  assert.equal(xbox.RelyingParty, 'http://auth.xboxlive.com');
  const xsts = JSON.parse(fetch.calls[1].body);
  assert.deepEqual(xsts.Properties, { SandboxId: 'RETAIL', UserTokens: ['XBL_TOKEN'] });
  assert.equal(xsts.RelyingParty, 'rp://api.minecraftservices.com/');
  assert.deepEqual(JSON.parse(fetch.calls[2].body), { identityToken: 'XBL3.0 x=UHS;XSTS_TOKEN' });
  assert.equal(fetch.calls[3].headers.Authorization, `Bearer ${MC_TOKEN}`);
});

test('JWT 가 아닌 Minecraft 토큰이면 xuid 는 빈 문자열이다', async () => {
  http.setFetch(fakeFetch(routes({ [MINECRAFT_URL]: { json: { access_token: 'opaque', expires_in: 60 } } })));
  assert.equal((await auth.minecraftLogin('MS_ACCESS')).xuid, '');
});

/** 그 주소가 갱신을 거절한 이유(error)마다 나온 오류 코드. */
async function refusals(url, clientId, reasons) {
  const codes = {};

  for (const [error, status = 400] of reasons) {
    http.setFetch(fakeFetch({ [url]: { status, json: { error } } }));
    codes[error] = (await auth.refreshTokens('R', clientId).catch((caught) => caught)).code;
  }

  return codes;
}

test('다시 로그인해야 풀리는 거절은 LOGIN_EXPIRED, 다른 거절은 LOGIN_FAILED', async () => {
  // unauthorized_client: 우리 앱에 문제가 있는 것이라 다시 로그인해도 풀리지 않는다.
  const reasons = [['invalid_grant'], ['interaction_required'], ['consent_required'], ['unauthorized_client'], ['invalid_request'], ['slow_down', 429], ['temporarily_unavailable', 503]];
  assert.deepEqual(await refusals(TOKEN_URL, MSA.clientId, reasons), {
    invalid_grant: 'LOGIN_EXPIRED',
    interaction_required: 'LOGIN_EXPIRED',
    consent_required: 'LOGIN_EXPIRED',
    unauthorized_client: 'LOGIN_FAILED',
    invalid_request: 'LOGIN_FAILED',
    slow_down: 'LOGIN_FAILED',
    temporarily_unavailable: 'LOGIN_FAILED',
  });
  http.setFetch(fakeFetch(routes({ [TOKEN_URL]: { status: 400, json: { error: 'invalid_grant' } } })));
  await assert.rejects(auth.redeemCode({ code: 'C', verifier: 'V' }), { code: 'LOGIN_FAILED' });
});

test('옛 앱이 막혀도 LOGIN_EXPIRED: 다시 로그인하면 우리 앱의 로그인이 된다', async () => {
  const reasons = [['invalid_grant'], ['invalid_client'], ['unauthorized_client'], ['invalid_request'], ['slow_down', 429], ['server_error', 500]];
  assert.deepEqual(await refusals(OLD_TOKEN_URL, undefined, reasons), {
    invalid_grant: 'LOGIN_EXPIRED',
    invalid_client: 'LOGIN_EXPIRED',
    unauthorized_client: 'LOGIN_EXPIRED',
    invalid_request: 'LOGIN_FAILED',
    slow_down: 'LOGIN_FAILED',
    server_error: 'LOGIN_FAILED',
  });
});

test('Xbox 계정 문제는 원인별로 안내한다', async () => {
  const cases = { 2148916233: 'XBOX_NO_PROFILE', 2148916235: 'XBOX_REGION', 2148916236: 'XBOX_ADULT_VERIFY', 2148916237: 'XBOX_ADULT_VERIFY', 2148916238: 'XBOX_CHILD' };

  for (const [xerr, code] of Object.entries(cases)) {
    http.setFetch(fakeFetch(routes({ [XSTS_URL]: { status: 401, json: { XErr: Number(xerr) } } })));
    await assert.rejects(auth.minecraftLogin('MS_ACCESS'), { code });
  }

  // 가족 그룹에 없는 미성년자 계정은 우리 앱에서만 막힌다. 푸는 방법을 함께 알려 준다.
  await assert.rejects(auth.minecraftLogin('MS_ACCESS'), (error) => error.message.includes('account.microsoft.com/family') && error.message.includes('공식 런처로 실행'));
});

test('게임이 없는 계정, 서버 오류, 연결 실패를 구분한다', async () => {
  http.setFetch(fakeFetch(routes({ [PROFILE_URL]: { status: 404, json: { error: 'NOT_FOUND' } } })));
  await assert.rejects(auth.minecraftLogin('MS_ACCESS'), { code: 'NO_MINECRAFT' });

  http.setFetch(fakeFetch(routes({ [MINECRAFT_URL]: { status: 429, json: {} } })));
  await assert.rejects(auth.minecraftLogin('MS_ACCESS'), (error) => error.code === 'LOGIN_FAILED' && error.message.includes('429') && error.message.includes('Minecraft'));

  http.setFetch(fakeFetch(routes({ [XBOX_URL]: { json: { Token: 'XBL_TOKEN' } } })));
  await assert.rejects(auth.minecraftLogin('MS_ACCESS'), { code: 'LOGIN_FAILED' });

  http.setFetch(async () => {
    throw new Error('offline');
  });
  await assert.rejects(auth.minecraftLogin('MS_ACCESS'), { code: 'NETWORK' });
});

test('오류 안내에 토큰이나 서버 응답 본문이 들어가지 않는다', async () => {
  http.setFetch(fakeFetch(routes({ [MINECRAFT_URL]: { status: 403, json: { secret: 'SERVER_BODY' } } })));
  const error = await auth.minecraftLogin('MS_ACCESS').catch((caught) => caught);
  const text = JSON.stringify({ message: error.message, details: error.details });

  for (const secret of ['MS_ACCESS', 'XBL_TOKEN', 'XSTS_TOKEN', 'UHS', 'SERVER_BODY']) {
    assert.ok(!text.includes(secret), secret);
  }
});

test('Microsoft 토큰을 받지 못한 오류에도 코드, 검증값, refresh 토큰, 응답 본문이 들어가지 않는다', async () => {
  const tries = [
    () => auth.redeemCode({ code: 'SECRET_CODE', verifier: 'SECRET_VERIFIER' }),
    () => auth.refreshTokens('SECRET_REFRESH', MSA.clientId),
    () => auth.refreshTokens('SECRET_REFRESH', undefined),
  ];
  const answers = [
    { status: 400, json: { error: 'invalid_grant', error_description: 'SECRET_BODY' } },
    { status: 503, json: { error: 'SECRET_BODY' } },
    { json: { access_token: 'SECRET_ACCESS' } },
  ];

  for (const answer of answers) {
    http.setFetch(fakeFetch({ [TOKEN_URL]: answer, [OLD_TOKEN_URL]: answer }));

    for (const attempt of tries) {
      const error = await attempt().catch((caught) => caught);
      assert.match(error.code, /^LOGIN_(FAILED|EXPIRED)$/);
      assert.ok(!JSON.stringify([error.message, error.details]).includes('SECRET'), error.message);
    }
  }
});
