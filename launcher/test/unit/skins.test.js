'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { test } = require('node:test');
const { LauncherError } = require('../../src/main/errors');
const http = require('../../src/main/http');
const { SkinService, parsePng } = require('../../src/main/skins');
const { tempDir, fakeFetch } = require('./helpers');

const TOKEN = 'TOKEN-abc123-secret';
const PROFILE_URL = 'https://api.minecraftservices.com/minecraft/profile';
const SKINS_URL = `${PROFILE_URL}/skins`;
const CAPE_URL = `${PROFILE_URL}/capes/active`;

/** 서명과 IHDR 만 있는 최소한의 PNG. extra 만큼 뒤에 덧붙여 크기를 키울 수 있다. */
function png(width = 64, height = 64, extra = 0) {
  const header = Buffer.alloc(8 + 4 + 4 + 13 + 4);
  Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]).copy(header, 0);
  header.writeUInt32BE(13, 8);
  header.write('IHDR', 12, 'latin1');
  header.writeUInt32BE(width, 16);
  header.writeUInt32BE(height, 20);
  return Buffer.concat([header, Buffer.alloc(extra)]);
}

const dataUrl = (buffer) => `data:image/png;base64,${buffer.toString('base64')}`;

function fakeAccount({ loggedIn = true } = {}) {
  return {
    publicView: () => ({ loggedIn, name: 'Tester' }),
    session: async () => {
      if (!loggedIn) {
        throw new LauncherError('LOGIN_REQUIRED', '로그인해 주세요.');
      }

      return { accessToken: TOKEN, name: 'Tester', uuid: 'u', xuid: 'x' };
    },
  };
}

function profile({ skinUrl = 'http://textures.minecraft.net/texture/skinA', variant = 'CLASSIC', alias, capes = [] } = {}) {
  return {
    id: 'u',
    name: 'Tester',
    skins: [{ id: 's1', state: 'ACTIVE', url: skinUrl, variant, ...(alias ? { alias } : {}) }],
    capes,
  };
}

const SKIN_A = png(64, 64);
const CAPE_PNG = png(64, 32);

function textureRoutes(extra = {}) {
  return {
    'https://textures.minecraft.net/texture/skinA': { body: SKIN_A },
    'https://textures.minecraft.net/texture/skinB': { body: png(64, 64, 10) },
    'https://textures.minecraft.net/texture/capeX': { body: CAPE_PNG },
    ...extra,
  };
}

function make(t, routes, { account, ...accountOptions } = {}) {
  const fetch = fakeFetch(routes);
  http.setFetch(fetch);
  t.after(() => http.setFetch((...args) => globalThis.fetch(...args)));
  const dir = tempDir(t);
  const service = new SkinService({ account: account || fakeAccount(accountOptions), dir, now: (() => { let n = 1000; return () => (n += 1); })() });
  return { service, fetch, dir };
}

/**
 * 계정 둘(a, b)과, 계정마다 프로필이 따로인 가짜 Mojang. account.id 를 바꾸면 계정을 바꾼 것이다.
 * 올린 그림의 텍스처는 진짜 Mojang 처럼 다시 만든 파일이라 올린 파일과 내용이 다르다.
 */
function makeTwoAccounts(t) {
  const account = {
    id: 'a',
    publicView: () => ({ loggedIn: true, id: account.id, name: account.id }),
    session: async () => ({ accessToken: `TOKEN-${account.id}` }),
  };
  const cape = { id: 'c1', state: 'ACTIVE', url: 'http://textures.minecraft.net/texture/cape', alias: 'Migrator' };
  const worn = {
    'Bearer TOKEN-a': { skinUrl: 'http://textures.minecraft.net/texture/steve', alias: 'Steve', capes: [cape] },
    'Bearer TOKEN-b': { skinUrl: 'http://textures.minecraft.net/texture/alex', alias: 'Alex' },
  };
  const routes = {
    'https://textures.minecraft.net/texture/*': { body: png(64, 64, 500) },
    [PROFILE_URL]: (url, { headers }) => ({ json: profile(worn[headers.Authorization]) }),
    [SKINS_URL]: (url, { headers, body }) => {
      // 텍스처 주소는 그림으로 정해진다 (이 테스트의 그림은 크기가 모두 다르다).
      const size = body.lastIndexOf('\r\n--') - body.lastIndexOf('\r\n\r\n');
      worn[headers.Authorization] = { ...worn[headers.Authorization], alias: undefined, skinUrl: `http://textures.minecraft.net/texture/upload${size}` };
      return { json: profile(worn[headers.Authorization]) };
    },
    [CAPE_URL]: (url, { headers }) => {
      worn[headers.Authorization] = { ...worn[headers.Authorization], capes: [] };
      return { json: profile(worn[headers.Authorization]) };
    },
  };
  return { ...make(t, routes, { account }), account, routes };
}

async function addLibrarySkin(service, name = '내 스킨', variant = 'classic', buffer = SKIN_A) {
  await service.chooseFile(buffer, 'x.png');
  return service.addSkin(name, variant);
}

test('parsePng 는 크기를 읽고 PNG 가 아니면 거절한다', () => {
  assert.deepEqual(parsePng(png(64, 32)), { width: 64, height: 32 });
  assert.throws(() => parsePng(Buffer.from('not a png at all, definitely not')), { code: 'SKIN_FILE_INVALID' });
  assert.throws(() => parsePng(Buffer.alloc(5)), { code: 'SKIN_FILE_INVALID' });
  const broken = png();
  broken.write('XXXX', 12, 'latin1');
  assert.throws(() => parsePng(broken), { code: 'SKIN_FILE_INVALID' });
});

test('스킨 파일은 64x64 와 64x32 만, 1 MB 이하만 받는다', async (t) => {
  const { service } = make(t, {});
  assert.deepEqual((await service.chooseFile(png(64, 32), 'a.png')).width, 64);
  await service.chooseFile(png(64, 64), 'a.png');
  await assert.rejects(service.chooseFile(png(128, 128), 'a.png'), { code: 'SKIN_FILE_INVALID' });
  await assert.rejects(service.chooseFile(png(64, 64, 1024 * 1024), 'a.png'), { code: 'SKIN_FILE_INVALID' });
  await assert.rejects(service.chooseFile(Buffer.from('plain text'), 'a.png'), { code: 'SKIN_FILE_INVALID' });
});

test('chooseFile 은 파일 이름에서 확장자를 뗀 이름과 미리보기 data 주소를 돌려준다', async (t) => {
  const { service } = make(t, {});
  const result = await service.chooseFile(SKIN_A, 'My Skin.png');
  assert.deepEqual(result, { name: 'My Skin', texture: dataUrl(SKIN_A), width: 64, height: 64 });
});

test('chooseFilePath 는 파일을 읽어 보류하고 큰 파일은 읽기 전에 거절한다', async (t) => {
  const { service } = make(t, {});
  const folder = tempDir(t);
  fs.writeFileSync(path.join(folder, 'steve.png'), SKIN_A);
  fs.writeFileSync(path.join(folder, 'big.png'), png(64, 64, 2 * 1024 * 1024));
  assert.equal((await service.chooseFilePath(path.join(folder, 'steve.png'))).name, 'steve');
  assert.equal((await service.addSkin('a', 'classic')).library.length, 1);
  await assert.rejects(service.chooseFilePath(path.join(folder, 'big.png')), { code: 'SKIN_FILE_INVALID' });
});

test('라이브러리: 추가하면 최신이 앞에 오고 다시 읽어도 남는다', async (t) => {
  const { service, dir } = make(t, {});
  await addLibrarySkin(service, '첫째');
  const state = await addLibrarySkin(service, '둘째', 'slim');
  assert.deepEqual(state.library.map((entry) => entry.name), ['둘째', '첫째']);
  assert.equal(state.library[0].variant, 'slim');
  assert.equal(state.library[0].texture, dataUrl(SKIN_A));
  assert.equal(state.loggedIn, true);

  const reloaded = new SkinService({ account: fakeAccount(), dir });
  assert.deepEqual((await reloaded.cachedState()).library.map((entry) => entry.name), ['둘째', '첫째']);
});

test('라이브러리: 이름을 다듬고 보류한 파일이 없거나 모델이 틀리면 거절한다', async (t) => {
  const { service } = make(t, {});
  await assert.rejects(service.addSkin('a', 'classic'), { code: 'SKIN_NO_FILE' });
  const state = await addLibrarySkin(service, '  \u0000앞뒤\u0007공백  ');
  assert.equal(state.library[0].name, '앞뒤공백');
  assert.equal((await addLibrarySkin(service, '가'.repeat(50))).library[0].name.length, 32);
  assert.equal((await addLibrarySkin(service, '   ')).library[0].name, '스킨');
  await service.chooseFile(SKIN_A, 'a.png');
  await assert.rejects(service.addSkin('x', 'wide'), { code: 'SKIN_FILE_INVALID' });
  // 보류한 파일은 한 번 쓰면 비워진다
  await service.chooseFile(SKIN_A, 'a.png');
  await service.addSkin('x', 'classic');
  await assert.rejects(service.addSkin('y', 'classic'), { code: 'SKIN_NO_FILE' });
});

test('라이브러리: 60개를 넘으면 거절하고 지우면 파일도 사라진다', async (t) => {
  const { service, dir } = make(t, {});
  let state;

  for (let i = 0; i < 60; i += 1) {
    state = await addLibrarySkin(service, `s${i}`);
  }

  assert.equal(state.library.length, 60);
  await service.chooseFile(SKIN_A, 'a.png');
  await assert.rejects(service.addSkin('넘침', 'classic'), { code: 'SKIN_LIBRARY_FULL' });

  const target = state.library[0].id;
  assert.ok(fs.existsSync(path.join(dir, `${target}.png`)));
  state = await service.removeSkin(target);
  assert.equal(state.library.length, 59);
  assert.equal(fs.existsSync(path.join(dir, `${target}.png`)), false);
  assert.equal((await service.removeSkin('없는-id')).library.length, 59);
});

test('library.json 이 망가져 있으면 빈 라이브러리로 시작하고 계속 쓸 수 있다', async (t) => {
  const { service, dir } = make(t, {});
  fs.writeFileSync(path.join(dir, 'library.json'), '{ 깨진');
  assert.deepEqual((await service.cachedState()).library, []);
  assert.equal((await addLibrarySkin(service, '새로')).library.length, 1);

  fs.writeFileSync(path.join(dir, 'library.json'), JSON.stringify({ entries: [{ id: '../evil', name: 'x', variant: 'classic' }, 5] }));
  const fresh = new SkinService({ account: fakeAccount(), dir });
  assert.deepEqual((await fresh.cachedState()).library, [], '이상한 항목은 버린다');
});

test('프로필을 Bearer 토큰으로 받고 현재 스킨·망토 텍스처를 https 로 받는다', async (t) => {
  const { service, fetch } = make(
    t,
    textureRoutes({
      [PROFILE_URL]: {
        json: profile({
          capes: [
            { id: 'c1', state: 'ACTIVE', url: 'http://textures.minecraft.net/texture/capeX', alias: 'Migrator' },
            { id: 'c2', state: 'INACTIVE', url: 'http://textures.minecraft.net/texture/capeX', alias: 'Other' },
          ],
        }),
      },
    }),
  );
  const state = await service.getSkins();
  assert.equal(fetch.calls[0].url, PROFILE_URL);
  assert.equal(fetch.calls[0].headers.Authorization, `Bearer ${TOKEN}`);
  assert.ok(fetch.calls.slice(1).every((call) => call.url.startsWith('https://textures.minecraft.net/')));
  assert.equal(state.profileError, null);
  assert.deepEqual(state.current, { variant: 'classic', texture: dataUrl(SKIN_A), libraryId: null });
  assert.deepEqual(
    state.capes.map(({ id, alias, active }) => ({ id, alias, active })),
    [
      { id: 'c1', alias: 'Migrator', active: true },
      { id: 'c2', alias: 'Other', active: false },
    ],
  );
  assert.equal(state.capes[0].texture, dataUrl(CAPE_PNG));
});

test('허용되지 않은 호스트·큰 텍스처·PNG 가 아닌 텍스처는 그것만 빼고 계속한다', async (t) => {
  const { service, fetch } = make(
    t,
    textureRoutes({
      [PROFILE_URL]: {
        json: profile({
          skinUrl: 'https://evil.example.com/skin',
          capes: [
            { id: 'c1', state: 'ACTIVE', url: 'https://textures.minecraft.net/texture/big', alias: 'Big' },
            { id: 'c2', state: 'INACTIVE', url: 'https://textures.minecraft.net/texture/text', alias: 'Text' },
            { id: 'c3', state: 'INACTIVE', url: 'https://textures.minecraft.net/texture/capeX', alias: 'Ok' },
          ],
        }),
      },
      'https://textures.minecraft.net/texture/big': { body: png(64, 32, 300 * 1024) },
      'https://textures.minecraft.net/texture/text': { body: 'hello' },
    }),
  );
  const state = await service.getSkins();
  assert.equal(state.profileError, null);
  assert.equal(fetch.calls.some((call) => call.url.includes('evil.example.com')), false);
  assert.equal(state.current.texture, null);
  assert.deepEqual(state.capes.map((cape) => cape.texture === null), [true, true, false]);
});

test('프로필을 못 받아도 getSkins 는 던지지 않고 profileError 와 라이브러리를 돌려준다', async (t) => {
  const { service } = make(t, { [PROFILE_URL]: { status: 401, json: { error: 'x' } } });
  await addLibrarySkin(service, '유지');
  const state = await service.getSkins();
  assert.equal(state.profileError.code, 'SKIN_AUTH');
  assert.equal(state.current, null);
  assert.equal(state.library.length, 1);
});

test('로그인하지 않았으면 네트워크 없이 loggedIn false 로 돌려준다', async (t) => {
  const { service, fetch } = make(t, {}, { loggedIn: false });
  await addLibrarySkin(service, '내 것');
  const state = await service.getSkins();
  assert.equal(state.loggedIn, false);
  assert.equal(state.current, null);
  assert.deepEqual(state.capes, []);
  assert.equal(state.library.length, 1);
  assert.equal(fetch.calls.length, 0);
  await assert.rejects(service.applySkin({ skin: 'current', variant: 'classic', cape: null }), { code: 'NOT_LOGGED_IN' });
});

test('라이브러리 스킨 적용: multipart 로 올리고 성공하면 현재 스킨으로 표시한다', async (t) => {
  const uploaded = png(64, 64, 10);
  let uploadedBody;
  const { service, fetch } = make(
    t,
    textureRoutes({
      [PROFILE_URL]: { json: profile({ alias: 'Steve' }) },
      [SKINS_URL]: (url, options) => {
        uploadedBody = options.body;
        return { json: profile({ skinUrl: 'http://textures.minecraft.net/texture/skinB', variant: 'SLIM' }) };
      },
    }),
  );
  const { library } = await addLibrarySkin(service, '새 스킨', 'classic', uploaded);
  const state = await service.applySkin({ skin: library[0].id, variant: 'slim', cape: null });

  const post = fetch.calls.find((call) => call.method === 'POST');
  assert.equal(post.url, SKINS_URL);
  assert.equal(post.headers.Authorization, `Bearer ${TOKEN}`);
  assert.match(post.headers['Content-Type'], /^multipart\/form-data; boundary=.+/);
  const boundary = post.headers['Content-Type'].split('boundary=')[1];
  const text = uploadedBody.toString('latin1');
  assert.ok(text.includes(`--${boundary}\r\n`) && text.includes(`--${boundary}--`));
  assert.match(text, /name="variant"\r\n\r\nslim\r\n/);
  assert.match(text, /name="file"; filename="[^"]+"\r\nContent-Type: image\/png\r\n\r\n/);
  assert.ok(uploadedBody.includes(uploaded));

  assert.equal(state.current.variant, 'slim');
  assert.equal(state.current.libraryId, library[0].id);
  assert.equal(state.library[0].current, true);
  assert.equal(state.library[0].variant, 'slim');
  assert.equal(state.library.length, 1, '기본 스킨(alias)은 이전 스킨으로 저장하지 않는다');
  assert.equal(fetch.calls.some((call) => call.method === 'PUT' || call.method === 'DELETE'), false, '망토는 그대로라 호출하지 않는다');
});

test('현재 스킨이 라이브러리에 없고 기본 스킨도 아니면 이전 스킨으로 먼저 저장한다', async (t) => {
  const { service } = make(
    t,
    textureRoutes({
      [PROFILE_URL]: { json: profile() },
      [SKINS_URL]: { json: profile({ skinUrl: 'http://textures.minecraft.net/texture/skinB' }) },
    }),
  );
  const { library } = await addLibrarySkin(service, '다른 것', 'classic', png(64, 64, 10));
  const state = await service.applySkin({ skin: library[0].id, variant: 'classic', cape: null });
  assert.deepEqual(state.library.map((entry) => entry.name).sort(), ['다른 것', '이전 스킨']);
  const previous = state.library.find((entry) => entry.name === '이전 스킨');
  assert.equal(previous.texture, dataUrl(SKIN_A));
  assert.equal(previous.current, false);
  assert.equal(state.library.find((entry) => entry.name === '다른 것').current, true);
});

test('지금 스킨이 이미 라이브러리 항목이면 이전 스킨을 또 만들지 않는다', async (t) => {
  const current = { url: 'http://textures.minecraft.net/texture/skinA', alias: 'Steve' };
  const { service } = make(
    t,
    textureRoutes({
      [PROFILE_URL]: () => ({ json: profile({ skinUrl: current.url, alias: current.alias }) }),
      [SKINS_URL]: () => {
        current.url = 'http://textures.minecraft.net/texture/skinB';
        current.alias = undefined;
        return { json: profile({ skinUrl: current.url }) };
      },
    }),
  );
  const first = (await addLibrarySkin(service, 'A', 'classic', png(64, 64, 10))).library[0].id;
  await service.applySkin({ skin: first, variant: 'classic', cape: null });
  const second = (await addLibrarySkin(service, 'B', 'classic', png(64, 64, 20))).library[0].id;
  // 지금 스킨(skinB)은 A 항목이 올린 것이라 라이브러리에 있다
  const state = await service.applySkin({ skin: second, variant: 'classic', cape: null });
  assert.equal(state.library.some((entry) => entry.name === '이전 스킨'), false);
});

test('지금 스킨과 같은 그림이 라이브러리에 있으면 이전 스킨을 또 만들지 않는다 (런처 밖에서 예전 스킨으로 되돌린 뒤)', async (t) => {
  const current = { url: 'http://textures.minecraft.net/texture/skinA' };
  const { service, fetch } = make(
    t,
    textureRoutes({
      [PROFILE_URL]: () => ({ json: profile({ skinUrl: current.url }) }),
      [SKINS_URL]: () => {
        current.url = 'http://textures.minecraft.net/texture/skinB';
        return { json: profile({ skinUrl: current.url }) };
      },
    }),
  );
  const other = (await addLibrarySkin(service, '다른 것', 'classic', png(64, 64, 10))).library[0].id;
  // 처음 적용: 라이브러리에 없는 지금 스킨(skinA)을 이전 스킨으로 보관한다.
  let state = await service.applySkin({ skin: other, variant: 'classic', cape: null });
  assert.equal(state.library.filter((entry) => entry.name === '이전 스킨').length, 1);

  // 런처 밖에서 skinA 로 되돌렸다. 보관해 둔 항목에 그 주소가 적혀 있다.
  current.url = 'http://textures.minecraft.net/texture/skinA';
  state = await service.applySkin({ skin: other, variant: 'classic', cape: null });
  assert.equal(fetch.calls.filter((call) => call.method === 'POST').length, 2);
  assert.equal(state.library.filter((entry) => entry.name === '이전 스킨').length, 1, '같은 그림을 두 번 보관하지 않는다');
  assert.equal(state.library.length, 2);
});

test('같은 그림의 항목을 보관 대신 쓴다: 라이브러리가 가득 차도 바꾸고, 올리지 못하면 그 항목이 지금 스킨으로 보인다', async (t) => {
  const upload = { status: 200 };
  const { service, fetch } = make(
    t,
    textureRoutes({
      [PROFILE_URL]: { json: profile() },
      [SKINS_URL]: () => (upload.status === 200 ? { json: profile({ skinUrl: 'http://textures.minecraft.net/texture/skinB' }) } : { status: upload.status, json: {} }),
    }),
  );
  // 지금 스킨(skinA)과 같은 그림을 등록해 둔다. 주소 기록은 없다.
  let state = await addLibrarySkin(service, '지금 것', 'classic', SKIN_A);
  const same = state.library[0].id;

  for (let i = 1; i < 60; i += 1) {
    state = await addLibrarySkin(service, `s${i}`, 'classic', png(64, 64, 10));
  }

  const target = state.library.find((entry) => entry.name === 's1').id;
  upload.status = 500;
  await assert.rejects(service.applySkin({ skin: target, variant: 'classic', cape: null }), { code: 'SKIN_FAILED' });
  state = await service.cachedState();
  assert.equal(state.library.length, 60, '가득 차 있어도 SKIN_LIBRARY_FULL 로 막지 않고, 새로 보관하지도 않는다');
  assert.equal(state.library.find((entry) => entry.id === same).current, true, '올리지 못했으니 계정의 스킨은 그대로 같은 그림의 항목이다');

  upload.status = 200;
  state = await service.applySkin({ skin: target, variant: 'classic', cape: null });
  assert.equal(fetch.calls.filter((call) => call.method === 'POST').length, 2);
  assert.equal(state.library.length, 60);
  assert.equal(state.library.some((entry) => entry.name === '이전 스킨'), false);
  assert.equal(state.library.find((entry) => entry.id === target).current, true);
});

test('같은 그림의 항목을 보관 대신 쓰면 그 항목의 모델을 지금 입은 모델로 바꿔 저장한다 (같은 그림을 다른 모델로 입고 있을 때)', async (t) => {
  // 올리기가 성공해도, 실패해서 보관만 하고 끝나도 같아야 한다.
  for (const status of [200, 500]) {
    const { service, dir } = make(
      t,
      textureRoutes({
        // 계정은 skinA 를 슬림으로 입고 있다.
        [PROFILE_URL]: { json: profile({ variant: 'SLIM' }) },
        [SKINS_URL]: status === 200 ? { json: profile({ skinUrl: 'http://textures.minecraft.net/texture/skinB' }) } : { status, json: {} },
      }),
    );
    // 같은 그림을 클래식으로 등록해 두었다. 주소 기록은 없다.
    const same = (await addLibrarySkin(service, '지금 것', 'classic', SKIN_A)).library[0].id;
    const target = (await addLibrarySkin(service, '다른 것', 'classic', png(64, 64, 10))).library[0].id;
    const applying = service.applySkin({ skin: target, variant: 'classic', cape: null });

    if (status === 200) {
      await applying;
    } else {
      await assert.rejects(applying, { code: 'SKIN_FAILED' });
    }

    const { library } = await new SkinService({ account: fakeAccount(), dir }).cachedState();
    assert.equal(library.length, 2, `${status}: 새로 보관하지 않는다`);
    assert.equal(library.find((entry) => entry.id === same).variant, 'slim', `${status}: 그 항목을 다시 고르면 입고 있던 모델로 돌아간다`);
  }
});

test("'current' + 모델만 바뀌면 지금 텍스처를 그 모델로 다시 올린다", async (t) => {
  let uploadedBody;
  const { service, fetch } = make(
    t,
    textureRoutes({
      [PROFILE_URL]: { json: profile() },
      [SKINS_URL]: (url, options) => {
        uploadedBody = options.body;
        return { json: profile({ variant: 'SLIM' }) };
      },
    }),
  );
  const state = await service.applySkin({ skin: 'current', variant: 'slim', cape: null });
  assert.ok(uploadedBody.includes(SKIN_A));
  assert.match(uploadedBody.toString('latin1'), /name="variant"\r\n\r\nslim\r\n/);
  assert.equal(state.current.variant, 'slim');
  assert.equal(fetch.calls.filter((call) => call.method === 'POST').length, 1);
});

test("'current' 이고 모델도 그대로면 아무것도 올리지 않는다", async (t) => {
  const { service, fetch } = make(t, textureRoutes({ [PROFILE_URL]: { json: profile() } }));
  const state = await service.applySkin({ skin: 'current', variant: 'classic', cape: null });
  assert.equal(state.current.variant, 'classic');
  assert.equal(fetch.calls.some((call) => call.method !== 'GET'), false);
});

test('망토: 바뀐 것만 PUT 으로 켜고 DELETE 로 끈다', async (t) => {
  const capes = [
    { id: 'c1', state: 'ACTIVE', url: 'https://textures.minecraft.net/texture/capeX', alias: 'One' },
    { id: 'c2', state: 'INACTIVE', url: 'https://textures.minecraft.net/texture/capeX', alias: 'Two' },
  ];
  const swapped = capes.map((cape) => ({ ...cape, state: cape.id === 'c2' ? 'ACTIVE' : 'INACTIVE' }));
  const off = capes.map((cape) => ({ ...cape, state: 'INACTIVE' }));
  let putBody;
  const { service, fetch } = make(
    t,
    textureRoutes({
      [PROFILE_URL]: { json: profile({ capes }) },
      [CAPE_URL]: (url, options) => {
        if (options.method === 'PUT') {
          putBody = JSON.parse(options.body);
          return { json: profile({ capes: swapped }) };
        }

        return { json: profile({ capes: off }) };
      },
    }),
  );

  let state = await service.applySkin({ skin: 'current', variant: 'classic', cape: 'c1' });
  assert.equal(fetch.calls.some((call) => call.method !== 'GET'), false, '그대로면 호출 없음');

  state = await service.applySkin({ skin: 'current', variant: 'classic', cape: 'c2' });
  assert.deepEqual(putBody, { capeId: 'c2' });
  assert.equal(state.capes.find((cape) => cape.id === 'c2').active, true);

  state = await service.applySkin({ skin: 'current', variant: 'classic', cape: null });
  assert.equal(fetch.calls.filter((call) => call.method === 'DELETE').length, 1);
  assert.equal(state.capes.some((cape) => cape.active), false);
  await assert.rejects(service.applySkin({ skin: 'current', variant: 'classic', cape: 'nope' }), { code: 'SKIN_REJECTED' });
});

test('오류 번호를 코드로 옮기고 어떤 오류에도 토큰이 들어가지 않는다', async (t) => {
  const cases = [
    [401, 'SKIN_AUTH', { error: 'Unauthorized' }],
    [403, 'SKIN_FORBIDDEN', { error: 'Forbidden' }],
    // 프로필을 받을 때가 아닌 404 는 보통의 실패다 (Java Edition 프로필이 없다는 안내는 프로필을 받을 때만).
    [404, 'SKIN_FAILED', {}],
    [429, 'SKIN_RATE_LIMITED', {}],
    [400, 'SKIN_REJECTED', { errorMessage: `Invalid skin ${TOKEN}` }],
    [500, 'SKIN_FAILED', {}],
  ];

  for (const [status, code, body] of cases) {
    const { service } = make(t, textureRoutes({ [PROFILE_URL]: { json: profile() }, [SKINS_URL]: { status, json: body } }));
    const { library } = await addLibrarySkin(service, 'x', 'classic', png(64, 64, 10));

    try {
      await service.applySkin({ skin: library[0].id, variant: 'classic', cape: null });
      assert.fail('던져야 한다');
    } catch (error) {
      assert.equal(error.code, code);
      assert.equal(`${error.message}${JSON.stringify(error.details)}${error.stack}`.includes(TOKEN), false, `${code} 에 토큰`);
    }
  }

  const { service } = make(t, { [PROFILE_URL]: { status: 429, json: {} } });
  assert.equal((await service.getSkins()).profileError.code, 'SKIN_RATE_LIMITED');
});

test('403 은 다시 로그인하라고 하지 않고 거절됐다고 알린다. 프로필을 받을 때의 404 는 Java Edition 프로필이 없다는 뜻이다', async (t) => {
  {
    const { service } = make(t, { [PROFILE_URL]: { status: 403, json: {} } });
    const { profileError } = await service.getSkins();
    assert.equal(profileError.code, 'SKIN_FORBIDDEN');
    assert.match(profileError.message, /HTTP 403/);
    assert.doesNotMatch(profileError.message, /로그인/, '다시 로그인해도 달라지지 않으므로 그렇게 안내하지 않는다');
  }

  {
    const { service } = make(t, { [PROFILE_URL]: { status: 404, json: {} } });
    const { profileError } = await service.getSkins();
    assert.equal(profileError.code, 'SKIN_NO_PROFILE');
    assert.match(profileError.message, /이 계정에는 Minecraft: Java Edition 프로필이 없습니다/);
  }
});

test('네트워크 오류에도 토큰이 들어가지 않는다', async (t) => {
  const { service } = make(t, { [PROFILE_URL]: () => { throw new Error('연결 끊김'); } });
  const state = await service.getSkins();
  assert.equal(state.profileError.code, 'NETWORK');
  assert.equal(JSON.stringify(state).includes(TOKEN), false);
});

test('지금 스킨을 보관할 수 없으면 덮어쓰지 않는다: 라이브러리가 가득 찼을 때', async (t) => {
  const { service, fetch } = make(t, textureRoutes({ [PROFILE_URL]: { json: profile() }, [SKINS_URL]: { json: profile() } }));
  let state;

  for (let i = 0; i < 60; i += 1) {
    state = await addLibrarySkin(service, `s${i}`, 'classic', png(64, 64, 10));
  }

  await assert.rejects(service.applySkin({ skin: state.library[0].id, variant: 'classic', cape: null }), { code: 'SKIN_LIBRARY_FULL' });
  assert.equal(fetch.calls.some((call) => call.method === 'POST'), false);
  assert.equal((await service.cachedState()).library.length, 60);
});

test('지금 스킨을 보관할 수 없으면 덮어쓰지 않는다: 현재 텍스처를 못 받았을 때', async (t) => {
  const { service, fetch } = make(
    t,
    textureRoutes({
      [PROFILE_URL]: { json: profile() },
      'https://textures.minecraft.net/texture/skinA': { status: 500, body: 'x' },
      [SKINS_URL]: { json: profile() },
    }),
  );
  const { library } = await addLibrarySkin(service, '다른 것', 'classic', png(64, 64, 10));
  await assert.rejects(service.applySkin({ skin: library[0].id, variant: 'classic', cape: null }), { code: 'SKIN_FAILED' });
  assert.equal(fetch.calls.some((call) => call.method === 'POST'), false);
  assert.equal((await service.cachedState()).library.length, 1);
});

test('바꾸기 응답이 본문 없이 성공(204)하면 프로필을 다시 받는다', async (t) => {
  const capes = [{ id: 'c1', state: 'INACTIVE', url: 'https://textures.minecraft.net/texture/capeX', alias: 'One' }];
  let gets = 0;
  const { service, fetch } = make(
    t,
    textureRoutes({
      [PROFILE_URL]: () => {
        gets += 1;
        return { json: profile({ capes: gets > 1 ? [{ ...capes[0], state: 'ACTIVE' }] : capes }) };
      },
      [CAPE_URL]: { status: 204, body: '' },
    }),
  );
  const state = await service.applySkin({ skin: 'current', variant: 'classic', cape: 'c1' });
  assert.equal(fetch.calls.filter((call) => call.method === 'PUT').length, 1);
  assert.equal(gets, 2);
  assert.equal(state.capes[0].active, true);
});

test('텍스처가 허용되지 않은 호스트로 리다이렉트되면 버린다', async (t) => {
  const { service } = make(
    t,
    textureRoutes({
      [PROFILE_URL]: { json: profile() },
      'https://textures.minecraft.net/texture/skinA': { body: SKIN_A, finalUrl: 'https://evil.example.com/skin' },
    }),
  );
  assert.equal((await service.getSkins()).current.texture, null);
});

test('겹쳐 부른 적용은 한 줄로 처리되어 이전 스킨 보관과 POST 가 한 번씩이다', async (t) => {
  const state = { url: 'http://textures.minecraft.net/texture/skinA' };
  let active = 0;
  let overlapped = false;
  const { service, fetch } = make(
    t,
    textureRoutes({
      [PROFILE_URL]: () => ({ json: profile({ skinUrl: state.url }) }),
      [SKINS_URL]: () => {
        active += 1;
        overlapped = overlapped || active > 1;
        state.url = 'http://textures.minecraft.net/texture/skinB';
        active -= 1;
        return { json: profile({ skinUrl: state.url }) };
      },
    }),
  );
  const { library } = await addLibrarySkin(service, '새 것', 'classic', png(64, 64, 10));
  const options = { skin: library[0].id, variant: 'classic', cape: null };
  const results = await Promise.all([service.applySkin(options), service.applySkin(options)]);
  assert.equal(fetch.calls.filter((call) => call.method === 'POST').length, 1, '두 번째는 이미 적용돼 있어 올리지 않는다');
  assert.equal(results[1].library.filter((entry) => entry.name === '이전 스킨').length, 1);
  assert.equal(overlapped, false);
});

test('적용하는 중에 계정을 바꿔도 시작한 계정에 적용한다', async (t) => {
  const { service, fetch, account } = makeTwoAccounts(t);
  const { library } = await addLibrarySkin(service, '새 것', 'classic', png(64, 64, 10));
  const { session } = account;
  let refreshed;
  // 로그인을 갱신하는 동안 계정을 바꾼다 (진짜 session 도 부른 때 선택한 계정의 것을 준다).
  account.session = async () => {
    const result = await session();
    await new Promise((resolve) => {
      refreshed = resolve;
    });
    return result;
  };
  const applying = service.applySkin({ skin: library[0].id, variant: 'classic', cape: null });

  while (!refreshed) {
    await new Promise(setImmediate);
  }

  account.id = 'b';
  account.session = session;
  refreshed();
  const state = await applying;
  const asked = fetch.calls.filter((call) => call.url.startsWith(PROFILE_URL));
  assert.deepEqual(asked.map((call) => `${call.method} ${call.headers.Authorization}`), ['GET Bearer TOKEN-a', 'POST Bearer TOKEN-a', 'DELETE Bearer TOKEN-a']);
  assert.equal(state.current, null, '지금 계정(b)의 스킨으로 보이지 않는다');
  account.id = 'a';
  assert.equal((await service.cachedState()).current.libraryId, library[0].id);
});

/** 스킨 탭을 열어 새로 받는 중인데 응답이 늦다. 그사이에 누른 적용은 차례를 기다린다. 돌려주는 함수를 부르면 응답이 온다. */
async function openSlowly(service, routes) {
  const answer = routes[PROFILE_URL];
  let respond;
  routes[PROFILE_URL] = async (...request) => {
    routes[PROFILE_URL] = answer;
    await new Promise((resolve) => {
      respond = resolve;
    });
    return answer(...request);
  };
  const opening = service.getSkins();

  while (!respond) {
    await new Promise(setImmediate);
  }

  return () => {
    respond();
    return opening;
  };
}

test('적용이 차례를 기다리는 동안 계정을 바꿔도 누른 때의 계정에 적용한다', async (t) => {
  const { service, fetch, account, routes } = makeTwoAccounts(t);
  const { library } = await addLibrarySkin(service, '새 것', 'classic', png(64, 64, 10));
  const opened = await openSlowly(service, routes);
  const applying = service.applySkin({ skin: library[0].id, variant: 'classic', cape: null });
  account.id = 'b';
  await opened();
  fetch.calls.length = 0;
  await applying;
  assert.deepEqual(
    fetch.calls.filter((call) => call.url.startsWith(PROFILE_URL)).map((call) => `${call.method} ${call.headers.Authorization}`),
    ['GET Bearer TOKEN-a', 'POST Bearer TOKEN-a', 'DELETE Bearer TOKEN-a'],
  );
});

test('차례를 기다리는 동안 로그인 갱신이 실패하면 차례가 왔을 때 그 오류를 낸다', async (t) => {
  const { service, account, routes } = makeTwoAccounts(t);
  const opened = await openSlowly(service, routes);
  account.session = async () => {
    throw new LauncherError('LOGIN_REQUIRED', '만료됨');
  };
  const applying = service.applySkin({ skin: 'current', variant: 'slim' });
  await new Promise(setImmediate); // 받아 줄 곳이 없는 거절이면 여기서 테스트가 실패한다
  await opened();
  await assert.rejects(applying, { code: 'NOT_LOGGED_IN' });
});

test('계정을 바꾸면 앞 계정의 프로필을 보여 주지 않는다', async (t) => {
  const { service, account, routes } = makeTwoAccounts(t);
  let state = await service.getSkins();
  assert.deepEqual([state.current.variant, state.capes.length], ['classic', 1]);
  account.id = 'b';
  state = await service.cachedState();
  assert.deepEqual([state.loggedIn, state.current, state.capes, state.profileError], [true, null, [], null]);
  account.id = 'a';
  assert.equal((await service.cachedState()).capes.length, 1);

  // 앞 계정의 오류도 마찬가지다.
  routes[PROFILE_URL] = { status: 401, json: {} };
  assert.equal((await service.getSkins()).profileError.code, 'SKIN_AUTH');
  account.id = 'b';
  assert.equal((await service.cachedState()).profileError, null);
});

test('다른 계정에서 다른 스킨을 적용해도 앞 계정의 적용 기록이 남는다', async (t) => {
  const { service, account } = makeTwoAccounts(t);
  const add = async (name, extra) => (await addLibrarySkin(service, name, 'classic', png(64, 64, extra))).library[0].id;
  const [first, second, third] = [await add('가', 10), await add('나', 20), await add('다', 30)];
  await service.applySkin({ skin: first, variant: 'classic' });
  account.id = 'b';
  await service.applySkin({ skin: second, variant: 'classic' });
  account.id = 'a';
  assert.equal((await service.getSkins()).current.libraryId, first);
  // 그래서 이어서 바꿔도 지금 스킨을 "이전 스킨" 으로 또 보관하지 않는다.
  const state = await service.applySkin({ skin: third, variant: 'classic' });
  assert.deepEqual([state.current.libraryId, state.library.length], [third, 3]);
  account.id = 'b';
  assert.equal((await service.getSkins()).current.libraryId, second);
});

test('같은 그림을 두 모델로 등록했으면 나중에 적용한 것이 지금 스킨이다', async (t) => {
  const { service } = makeTwoAccounts(t);
  const classic = (await addLibrarySkin(service, '클래식', 'classic', png(64, 64, 10))).library[0].id;
  const slim = (await addLibrarySkin(service, '슬림', 'slim', png(64, 64, 10))).library[0].id;
  await service.applySkin({ skin: classic, variant: 'classic' });
  assert.equal((await service.applySkin({ skin: slim, variant: 'slim' })).current.libraryId, slim);
});

test('동시에 추가해도 라이브러리가 깨지지 않는다', async (t) => {
  const { service } = make(t, {});
  await service.chooseFile(SKIN_A, 'a.png');
  const results = await Promise.allSettled([service.addSkin('a', 'classic'), service.addSkin('b', 'classic')]);
  assert.equal(results[0].status, 'fulfilled');
  assert.equal(results[1].status, 'rejected', '보류한 파일은 한 번만 쓸 수 있다');
  assert.equal((await service.cachedState()).library.length, 1);
});

test('입력은 서버를 바꾸기 전에 모두 확인한다: 없는 망토면 스킨도 이전 스킨도 바뀌지 않는다', async (t) => {
  const { service, fetch } = make(t, textureRoutes({ [PROFILE_URL]: { json: profile() }, [SKINS_URL]: { json: profile() } }));
  const { library } = await addLibrarySkin(service, '다른 것', 'classic', png(64, 64, 10));
  await assert.rejects(service.applySkin({ skin: library[0].id, variant: 'classic', cape: 'nope' }), { code: 'SKIN_REJECTED' });
  assert.equal(fetch.calls.some((call) => call.method !== 'GET'), false);
  assert.equal((await service.cachedState()).library.length, 1);
});

test('cape 를 생략하면 망토를 그대로 두고 null 일 때만 벗긴다', async (t) => {
  const capes = [{ id: 'c1', state: 'ACTIVE', url: 'https://textures.minecraft.net/texture/capeX', alias: 'One' }];
  const { service, fetch } = make(t, textureRoutes({ [PROFILE_URL]: { json: profile({ capes }) }, [CAPE_URL]: { json: profile() } }));
  await service.applySkin({ skin: 'current', variant: 'classic' });
  assert.equal(fetch.calls.some((call) => call.method === 'DELETE'), false);
  await service.applySkin({ skin: 'current', variant: 'classic', cape: null });
  assert.equal(fetch.calls.filter((call) => call.method === 'DELETE').length, 1);
});

test('고르기에 실패하거나 취소하면 앞서 고른 파일은 비워진다', async (t) => {
  const { service } = make(t, {});
  await service.chooseFile(SKIN_A, 'a.png');
  await assert.rejects(service.chooseFile(Buffer.from('nope'), 'b.png'), { code: 'SKIN_FILE_INVALID' });
  await assert.rejects(service.addSkin('x', 'classic'), { code: 'SKIN_NO_FILE' });

  await service.chooseFile(SKIN_A, 'a.png');
  await assert.rejects(service.chooseFilePath(path.join(tempDir(t), 'missing.png')), { code: 'SKIN_FS_FAILED' });
  await assert.rejects(service.addSkin('x', 'classic'), { code: 'SKIN_NO_FILE' });
});

test('파일 저장 실패는 경로 없는 안내문의 SKIN_FS_FAILED 로 바뀐다', async (t) => {
  const { service, dir } = make(t, {});
  fs.mkdirSync(path.join(dir, 'library.json'), { recursive: true });
  await service.chooseFile(SKIN_A, 'a.png');

  try {
    await service.addSkin('x', 'classic');
    assert.fail('던져야 한다');
  } catch (error) {
    assert.equal(error.code, 'SKIN_FS_FAILED');
    assert.equal(error.message.includes(dir), false);
  }

  assert.equal((await service.cachedState()).library.length, 0, '실패하면 되돌린다');
});

test('clearPending 은 취소한 뒤에도 앞서 고른 파일이 등록되지 않게 한다', async (t) => {
  const { service } = make(t, {});
  await service.chooseFile(SKIN_A, 'a.png');
  service.clearPending();
  await assert.rejects(service.addSkin('x', 'classic'), { code: 'SKIN_NO_FILE' });
});

test('등록하는 동안 새로 고른 파일은 지워지지 않는다', async (t) => {
  const { service } = make(t, {});
  await service.chooseFile(SKIN_A, 'a.png');
  const adding = service.addSkin('첫째', 'classic');
  await service.chooseFile(png(64, 32), 'b.png');
  await adding;
  assert.equal((await service.addSkin('둘째', 'classic')).library.length, 2);
});

/** 공식 런처 폴더에 launcher_custom_skins.json 을 만들고 그 폴더를 쓰는 서비스를 돌려준다. */
function makeOfficial(t, customSkins, { raw, now } = {}) {
  const official = tempDir(t);
  const file = path.join(official, 'launcher_custom_skins.json');

  if (raw !== undefined) {
    fs.writeFileSync(file, raw);
  } else if (customSkins !== undefined) {
    fs.writeFileSync(file, JSON.stringify({ customSkins, version: 1 }));
  }

  const dir = tempDir(t);
  const options = { account: fakeAccount({ loggedIn: false }), dir, officialDir: official, ...(now ? { now } : {}) };
  return { service: new SkinService(options), official, dir, file, options };
}

const officialSkin = (buffer, extra = {}) => ({ id: 'x', name: '공식', skinImage: dataUrl(buffer), slim: false, created: '2024-01-02T00:00:00.000Z', updated: '2024-01-02T00:00:00.000Z', modelImage: 'data:image/png;base64,AAAA', textureId: 't', ...extra });

test('공식 런처 스킨 가져오기: 이름·모델·시간을 옮기고 로그인하지 않아도 되며 imported 를 돌려준다', async (t) => {
  const slimPng = png(64, 64, 10);
  const { service, dir } = makeOfficial(t, {
    a: officialSkin(SKIN_A, { name: '첫째', created: '2024-01-02T00:00:00.000Z' }),
    b: officialSkin(slimPng, { name: '', slim: true, created: '2023-05-01T00:00:00.000Z', capeId: 'c' }),
  });
  const state = await service.getSkins();
  assert.equal(state.imported, 2);
  assert.equal(state.loggedIn, false);
  assert.deepEqual(state.library.map((entry) => [entry.name, entry.variant, entry.addedAt]), [
    ['첫째', 'classic', Date.parse('2024-01-02T00:00:00.000Z')],
    ['스킨', 'slim', Date.parse('2023-05-01T00:00:00.000Z')],
  ]);
  assert.equal(state.library[1].texture, dataUrl(slimPng));

  // 두 번째 호출은 더 가져오지 않고, 다시 읽어도 남는다.
  assert.equal((await service.getSkins()).imported, 0);
  const reloaded = await new SkinService({ account: fakeAccount(), dir }).cachedState();
  assert.equal(reloaded.library.length, 2);
});

test('공식 런처 스킨 가져오기: 오래된 것부터 가져온다 (같은 시각 now 순서와 created 없는 항목은 맨 뒤)', async (t) => {
  const ticks = (() => { let n = Date.parse('2030-01-01T00:00:00Z'); return () => (n += 1); })();
  const { service } = makeOfficial(
    t,
    {
      none: officialSkin(png(64, 64, 3), { name: '없음', created: undefined }),
      late: officialSkin(png(64, 64, 2), { name: '나중', created: '2024-06-01T00:00:00.000Z' }),
      early: officialSkin(png(64, 64, 1), { name: '먼저', created: '2020-06-01T00:00:00.000Z' }),
    },
    { now: ticks },
  );
  const state = await service.getSkins();
  assert.deepEqual(state.library.map((entry) => entry.name), ['없음', '나중', '먼저'], 'created 없는 항목은 now() 라서 가장 최신으로 보인다');
});

test('공식 런처 스킨 가져오기: 라이브러리에 같은 그림이 있으면 건너뛰고, 건너뛴 것도 다시 처리하지 않는다', async (t) => {
  const { service, dir, options } = makeOfficial(t, { a: officialSkin(SKIN_A, { name: '같은 그림' }) });
  await addLibrarySkin(service, '내 것', 'classic', SKIN_A);
  assert.equal((await service.getSkins()).imported, 0);
  assert.equal((await service.cachedState()).library.length, 1);

  // 내 것을 지워도 건너뛴 공식 스킨은 다시 들어오지 않는다.
  const { library } = await service.cachedState();
  await service.removeSkin(library[0].id);
  assert.equal((await new SkinService(options).getSkins()).library.length, 0);
  assert.ok(JSON.parse(fs.readFileSync(path.join(dir, 'library.json'), 'utf8')).officialHandled.includes('a'));
});

test('공식 런처 스킨 가져오기: Cafeteria 에서 지운 스킨은 다시 가져오지 않는다 (다시 시작해도)', async (t) => {
  const { service, options } = makeOfficial(t, { a: officialSkin(SKIN_A), b: officialSkin(png(64, 64, 4), { created: '2025-01-01T00:00:00.000Z' }) });
  let state = await service.getSkins();
  assert.equal(state.library.length, 2);
  state = await service.removeSkin(state.library[0].id);
  assert.equal(state.library.length, 1);
  assert.equal((await service.getSkins()).imported, 0);
  state = await new SkinService(options).getSkins();
  assert.equal(state.imported, 0);
  assert.equal(state.library.length, 1);
});

test('공식 런처 스킨 가져오기: library.json 에 officialHandled 가 없는 예전 파일도 읽는다', async (t) => {
  const { service, dir } = makeOfficial(t, { a: officialSkin(SKIN_A) });
  fs.writeFileSync(path.join(dir, 'library.json'), JSON.stringify({ entries: [] }));
  assert.equal((await service.getSkins()).imported, 1);
});

test('공식 런처 스킨 가져오기: 라이브러리가 가득 차면 멈추고 못 가져온 것은 자리가 나면 들어온다', async (t) => {
  const skins = {};

  for (let i = 0; i < 3; i += 1) {
    skins[`k${i}`] = officialSkin(png(64, 64, 100 + i), { name: `공식${i}`, created: `2024-01-0${i + 1}T00:00:00.000Z` });
  }

  const { service } = makeOfficial(t, skins);

  for (let i = 0; i < 58; i += 1) {
    await addLibrarySkin(service, `s${i}`, 'classic', png(64, 64, 10 + i));
  }

  let state = await service.getSkins();
  assert.equal(state.imported, 2, '60개에서 멈춘다 (SKIN_LIBRARY_FULL 을 던지지 않는다)');
  assert.equal(state.library.length, 60);
  assert.equal(state.library.some((entry) => entry.name === '공식2'), false, '가장 최근 것이 남는다');
  assert.equal((await service.getSkins()).imported, 0);

  await service.removeSkin(state.library.find((entry) => entry.name === 's0').id);
  state = await service.getSkins();
  assert.equal(state.imported, 1);
  assert.equal(state.library.length, 60);
  assert.ok(state.library.some((entry) => entry.name === '공식2'));
});

test('공식 런처 스킨 가져오기: 잘못된 항목은 조용히 건너뛰고 기록하지 않는다', async (t) => {
  const { service, dir } = makeOfficial(t, {
    notPng: officialSkin(Buffer.from('not a png at all, definitely not')),
    wrongSize: officialSkin(png(128, 128)),
    big: { ...officialSkin(SKIN_A), skinImage: `data:image/png;base64,${'A'.repeat(1.5 * 1024 * 1024)}` },
    noImage: { name: 'x' },
    notData: { ...officialSkin(SKIN_A), skinImage: 'http://example.com/a.png' },
    nullEntry: null,
    ok: officialSkin(SKIN_A, { name: '정상' }),
  });
  const state = await service.getSkins();
  assert.equal(state.imported, 1);
  assert.deepEqual(state.library.map((entry) => entry.name), ['정상']);
  assert.deepEqual(JSON.parse(fs.readFileSync(path.join(dir, 'library.json'), 'utf8')).officialHandled, ['ok']);
});

test('공식 런처 스킨 가져오기: 파일이 없거나 깨졌거나 너무 크면 imported 0 으로 정상 상태를 돌려준다', async (t) => {
  const cases = [
    [{}, undefined],
    [{ raw: '{ 깨진' }],
    [{ raw: 'null' }],
    [{ raw: JSON.stringify({ customSkins: [1, 2] }) }],
    [{ raw: JSON.stringify({ customSkins: 5 }) }],
    [{ raw: JSON.stringify({ customSkins: { a: officialSkin(SKIN_A) }, pad: 'x'.repeat(32 * 1024 * 1024) }) }],
  ];

  for (const [options] of cases) {
    const { service } = makeOfficial(t, undefined, options);
    const state = await service.getSkins();
    assert.equal(state.imported, 0);
    assert.deepEqual(state.library, []);
    assert.equal(state.loggedIn, false);
  }

  // 공식 폴더 자리에 폴더가 있어도 (읽기 실패) 던지지 않는다.
  const { service, official } = makeOfficial(t, undefined, {});
  fs.mkdirSync(path.join(official, 'launcher_custom_skins.json'));
  assert.equal((await service.getSkins()).imported, 0);
});

test('공식 런처 스킨 가져오기: 로그인한 상태에서도 프로필을 받고, 프로필 오류와 상관없이 가져온다', async (t) => {
  const { service } = make(t, { [PROFILE_URL]: { status: 401, json: { error: 'x' } } });
  const official = tempDir(t);
  fs.writeFileSync(path.join(official, 'launcher_custom_skins.json'), JSON.stringify({ customSkins: { a: officialSkin(SKIN_A) } }));
  service.officialDir = () => official;
  const state = await service.getSkins();
  assert.equal(state.profileError.code, 'SKIN_AUTH');
  assert.equal(state.imported, 1);
  assert.equal(state.library.length, 1);
});

test('공식 런처 스킨 가져오기: officialDir 이 없으면 가져오지 않는다', async (t) => {
  const { service } = make(t, {}, { loggedIn: false });
  const state = await service.getSkins();
  assert.equal(state.imported, 0);
  assert.deepEqual(state.library, []);

  const { options, official } = makeOfficial(t, { a: officialSkin(SKIN_A) });
  const none = new SkinService({ ...options, officialDir: undefined });
  assert.equal((await none.getSkins()).imported, 0);
  assert.equal((await new SkinService({ ...options, officialDir: () => undefined }).getSkins()).imported, 0);
  assert.ok(fs.existsSync(official));
});

test('공식 런처 스킨 가져오기: 한 번에 살피는 항목은 200개까지고, 공식 폴더에는 아무것도 쓰지 않는다', async (t) => {
  const skins = {};

  for (let i = 0; i < 210; i += 1) {
    skins[`k${i}`] = { name: `n${i}`, skinImage: 'bad', created: '2024-01-01T00:00:00.000Z' };
  }

  // 201번째 항목은 정상이지만 이번 호출에서는 살피지 않는다.
  skins.k200 = officialSkin(SKIN_A);
  const { service, official, file } = makeOfficial(t, skins);
  const before = fs.readFileSync(file);
  const beforeStat = fs.statSync(file);
  const state = await service.getSkins();
  assert.equal(state.imported, 0);
  assert.deepEqual(fs.readdirSync(official), ['launcher_custom_skins.json']);
  assert.ok(fs.readFileSync(file).equals(before));
  assert.equal(fs.statSync(file).mtimeMs, beforeStat.mtimeMs);

  // 정상 항목만 있는 파일에서 가져온 뒤에도 공식 폴더는 그대로다.
  const good = makeOfficial(t, { a: officialSkin(SKIN_A) });
  const goodBefore = fs.readFileSync(good.file);
  assert.equal((await good.service.getSkins()).imported, 1);
  assert.deepEqual(fs.readdirSync(good.official), ['launcher_custom_skins.json']);
  assert.ok(fs.readFileSync(good.file).equals(goodBefore));
});

test('공식 런처 스킨 가져오기: 저장에 실패하면 가져오지 않고 오류 없이 돌려주며 경로를 남기지 않는다', async (t) => {
  const { service, dir } = makeOfficial(t, { a: officialSkin(SKIN_A) });
  fs.mkdirSync(path.join(dir, 'library.json'), { recursive: true });
  const state = await service.getSkins();
  assert.equal(state.imported, 0);
  assert.equal(state.library.length, 0);
  assert.equal(JSON.stringify(state).includes(dir), false);
  assert.equal(service.officialHandled.has('a'), false, '저장하지 못했으니 처리한 것으로 치지 않는다');
});
