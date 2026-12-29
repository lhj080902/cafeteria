'use strict';

const crypto = require('node:crypto');
const { MSA, OLD_MSA } = require('./constants');
const { LauncherError } = require('./errors');
const { sendJson } = require('./http');

const XBOX_URL = 'https://user.auth.xboxlive.com/user/authenticate';
const XSTS_URL = 'https://xsts.auth.xboxlive.com/xsts/authorize';
const MINECRAFT_URL = 'https://api.minecraftservices.com/authentication/login_with_xbox';
const PROFILE_URL = 'https://api.minecraftservices.com/minecraft/profile';

/** XSTS 가 돌려주는 XErr 값별 오류. */
const XBOX_ERRORS = {
  2148916233: ['XBOX_NO_PROFILE', 'Xbox 프로필이 없는 계정입니다.'],
  2148916235: ['XBOX_REGION', 'Xbox Live 를 쓸 수 없는 국가의 계정입니다.'],
  2148916236: ['XBOX_ADULT_VERIFY', '성인 인증이 필요한 계정입니다.'],
  2148916237: ['XBOX_ADULT_VERIFY', '성인 인증이 필요한 계정입니다.'],
  2148916238: [
    'XBOX_CHILD',
    '보호자의 Microsoft 가족 그룹에 없는 미성년자 계정입니다. 보호자가 account.microsoft.com/family 에서 이 계정을 추가한 뒤 다시 로그인하거나, 설정의 "게임 실행 방식"을 "공식 런처로 실행"으로 바꿔 주세요.',
  ],
};

/** 갱신을 거절한 이유 가운데 다시 로그인하면 풀리는 것. */
const EXPIRED_ERRORS = ['invalid_grant', 'interaction_required', 'consent_required'];
/** 앱을 거절한 것. 우리 앱이면 다시 로그인해도 같지만, 옛 앱(OLD_MSA)이면 다시 로그인할 때 우리 앱으로 바뀌므로 풀린다. */
const APP_ERRORS = ['invalid_client', 'unauthorized_client'];

/**
 * 로그인 하나를 시작한다. url 은 사용자가 Microsoft 계정으로 로그인하는 페이지, verifier 는 돌아온 코드를 토큰으로 바꿀 때 내는 검증값이다.
 * 주소에는 검증값의 해시만 넣는다. 그래서 중간에 코드를 가로채도 토큰으로 바꿀 수 없다 (PKCE).
 */
function startLogin() {
  const verifier = crypto.randomBytes(32).toString('base64url');
  const url = new URL(MSA.authorizeUrl);
  url.searchParams.set('client_id', MSA.clientId);
  url.searchParams.set('response_type', 'code');
  url.searchParams.set('redirect_uri', MSA.redirectUri);
  url.searchParams.set('scope', MSA.scope);
  url.searchParams.set('prompt', 'select_account');
  url.searchParams.set('code_challenge', crypto.createHash('sha256').update(verifier).digest('base64url'));
  url.searchParams.set('code_challenge_method', 'S256');
  return { url: url.toString(), verifier };
}

/** 로그인이 끝나 돌아온 주소에서 코드나 오류를 꺼낸다. 돌아올 주소가 아니면 null. */
function parseRedirect(address) {
  let url;

  try {
    url = new URL(address);
  } catch {
    return null;
  }

  if (url.origin + url.pathname !== MSA.redirectUri) {
    return null;
  }

  const code = url.searchParams.get('code');

  if (code) {
    return { code };
  }

  return { error: url.searchParams.get('error') || 'no_code' };
}

/**
 * 로그인 페이지가 코드 없이 돌아온 까닭(parseRedirect 의 error)에 맞는 오류. 사용자가 허용하지 않은 것(access_denied)만 취소이고,
 * 나머지는 Microsoft 쪽의 실패다. 알리지 않으면 로그인 창이 까닭 없이 사라진 것으로 보인다.
 */
function redirectError(reason) {
  if (reason === 'access_denied') {
    return new LauncherError('LOGIN_CANCELLED', '로그인을 취소했습니다.');
  }

  // 주소에 적힌 글이므로 오류 코드의 꼴일 때만 보여 준다.
  const cause = /^[a-z_]{1,40}$/.test(reason) ? reason : 'unknown';
  return new LauncherError('LOGIN_FAILED', `로그인하지 못했습니다 (Microsoft 단계, ${cause}). 잠시 후 다시 시도해 주세요.`, { step: 'Microsoft', cause });
}

function loginFailed(step, status) {
  return new LauncherError('LOGIN_FAILED', `로그인하지 못했습니다 (${step} 단계, HTTP ${status}). 잠시 후 다시 시도해 주세요.`, { step, status });
}

function isOk(response) {
  return response.status >= 200 && response.status < 300;
}

/** 응답이 2xx 이고 본문이 객체일 때만 본문을 돌려주고, 아니면 LOGIN_FAILED 를 던진다. */
function requireBody(step, response) {
  if (!isOk(response) || !response.body || typeof response.body !== 'object') {
    throw loginFailed(step, response.status);
  }

  return response.body;
}

/** app 은 그 로그인을 맡은 앱 (MSA 또는 OLD_MSA). expired 는 다시 로그인하라고 할 거절. */
async function requestTokens(app, grant, expired = []) {
  const response = await sendJson(app.tokenUrl, {
    method: 'POST',
    form: { client_id: app.clientId, redirect_uri: app.redirectUri, ...grant },
  });

  if (!isOk(response) && expired.includes(response.body?.error)) {
    throw new LauncherError('LOGIN_EXPIRED', '로그인이 만료됐습니다. 다시 로그인해 주세요.', { step: 'Microsoft', status: response.status });
  }

  const body = requireBody('Microsoft', response);

  if (typeof body.access_token !== 'string' || typeof body.refresh_token !== 'string') {
    throw loginFailed('Microsoft', response.status);
  }

  return { accessToken: body.access_token, refreshToken: body.refresh_token };
}

/** 로그인 후 받은 코드를 Microsoft 토큰으로 바꾼다. clientId 는 이 로그인을 맡은 앱이고, 갱신할 때 refreshTokens 에 준다. */
async function redeemCode({ code, verifier }) {
  const tokens = await requestTokens(MSA, { grant_type: 'authorization_code', code, code_verifier: verifier, scope: MSA.scope });
  return { ...tokens, clientId: MSA.clientId };
}

/** 저장해 둔 refresh 토큰으로 새 Microsoft 토큰을 받는다. refresh 토큰은 받은 앱으로만 갱신된다. clientId 가 우리 앱이 아니면 옛 앱의 로그인이다. */
function refreshTokens(refreshToken, clientId) {
  const grant = { grant_type: 'refresh_token', refresh_token: refreshToken };

  if (clientId === MSA.clientId) {
    return requestTokens(MSA, { ...grant, scope: MSA.scope }, EXPIRED_ERRORS);
  }

  return requestTokens(OLD_MSA, grant, [...EXPIRED_ERRORS, ...APP_ERRORS]);
}

/** Minecraft 토큰(JWT)에 들어 있는 xuid. 읽지 못하면 빈 문자열. */
function readXuid(token) {
  try {
    const payload = JSON.parse(Buffer.from(token.split('.')[1], 'base64url').toString('utf8'));
    return typeof payload.xuid === 'string' ? payload.xuid : '';
  } catch {
    return '';
  }
}

/** Microsoft 토큰으로 Xbox Live, XSTS 를 거쳐 Minecraft 세션과 프로필을 얻는다. */
async function minecraftLogin(msAccessToken, now = Date.now()) {
  const xboxResponse = await sendJson(XBOX_URL, {
    method: 'POST',
    json: {
      Properties: { AuthMethod: 'RPS', SiteName: 'user.auth.xboxlive.com', RpsTicket: `d=${msAccessToken}` },
      RelyingParty: 'http://auth.xboxlive.com',
      TokenType: 'JWT',
    },
  });
  const xbox = requireBody('Xbox Live', xboxResponse);
  const uhs = xbox.DisplayClaims?.xui?.[0]?.uhs;

  if (typeof xbox.Token !== 'string' || typeof uhs !== 'string') {
    throw loginFailed('Xbox Live', xboxResponse.status);
  }

  const xstsResponse = await sendJson(XSTS_URL, {
    method: 'POST',
    json: {
      Properties: { SandboxId: 'RETAIL', UserTokens: [xbox.Token] },
      RelyingParty: 'rp://api.minecraftservices.com/',
      TokenType: 'JWT',
    },
  });

  if (!isOk(xstsResponse)) {
    const known = XBOX_ERRORS[xstsResponse.body?.XErr];

    if (known) {
      throw new LauncherError(known[0], known[1], { step: 'Xbox 보안 토큰', status: xstsResponse.status });
    }
  }

  const xsts = requireBody('Xbox 보안 토큰', xstsResponse);

  if (typeof xsts.Token !== 'string') {
    throw loginFailed('Xbox 보안 토큰', xstsResponse.status);
  }

  const minecraftResponse = await sendJson(MINECRAFT_URL, {
    method: 'POST',
    json: { identityToken: `XBL3.0 x=${uhs};${xsts.Token}` },
  });
  const minecraft = requireBody('Minecraft', minecraftResponse);

  if (typeof minecraft.access_token !== 'string' || !Number.isFinite(minecraft.expires_in)) {
    throw loginFailed('Minecraft', minecraftResponse.status);
  }

  const profileResponse = await sendJson(PROFILE_URL, { headers: { Authorization: `Bearer ${minecraft.access_token}` } });

  if (profileResponse.status === 404) {
    throw new LauncherError('NO_MINECRAFT', '이 계정에는 Minecraft: Java Edition 이 없습니다.', { step: '프로필', status: 404 });
  }

  const profile = requireBody('프로필', profileResponse);

  if (typeof profile.id !== 'string' || typeof profile.name !== 'string') {
    throw loginFailed('프로필', profileResponse.status);
  }

  return {
    accessToken: minecraft.access_token,
    expiresAt: now + minecraft.expires_in * 1000,
    name: profile.name,
    uuid: profile.id,
    xuid: readXuid(minecraft.access_token),
  };
}

module.exports = { startLogin, parseRedirect, redirectError, redeemCode, refreshTokens, minecraftLogin };
