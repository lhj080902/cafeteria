'use strict';

const crypto = require('node:crypto');
const fsp = require('node:fs/promises');
const path = require('node:path');
const { TEXTURE_HOSTS } = require('./constants');
const { LauncherError } = require('./errors');
const { readJson, writeFileAtomic } = require('./fs-util');
const http = require('./http');

const PROFILE_URL = 'https://api.minecraftservices.com/minecraft/profile';
const MAX_SKIN_FILE_BYTES = 1024 * 1024;
const MAX_TEXTURE_BYTES = 256 * 1024;
const MAX_TEXTURE_DIMENSION = 1024;
const MAX_LIBRARY = 60;
const MAX_NAME_LENGTH = 32;
const DEFAULT_NAME = '스킨';
const PREVIOUS_NAME = '이전 스킨';
const MAX_CACHED_TEXTURES = 50;
const PNG_SIGNATURE = Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]);
const VARIANTS = ['classic', 'slim'];
const OFFICIAL_FILE = 'launcher_custom_skins.json';
const MAX_OFFICIAL_FILE_BYTES = 32 * 1024 * 1024;
const MAX_OFFICIAL_ENTRIES = 200;
const MAX_OFFICIAL_IMAGE_CHARS = 1.5 * 1024 * 1024;
const MAX_OFFICIAL_KEY_LENGTH = 200;
const DATA_URL_PREFIX = 'data:image/png;base64,';

function invalid(message) {
  return new LauncherError('SKIN_FILE_INVALID', message);
}

/** PNG 서명과 IHDR 만 읽어 크기를 돌려준다. PNG 가 아니면 SKIN_FILE_INVALID. */
function parsePng(buffer) {
  if (!Buffer.isBuffer(buffer) || buffer.length < 24 || !buffer.subarray(0, 8).equals(PNG_SIGNATURE) || buffer.readUInt32BE(8) !== 13 || buffer.toString('latin1', 12, 16) !== 'IHDR') {
    throw invalid('PNG 이미지 파일이 아닙니다.');
  }

  return { width: buffer.readUInt32BE(16), height: buffer.readUInt32BE(20) };
}

/** 스킨 파일 검사: 1 MB 이하, PNG, 64x64 또는 64x32. */
function checkSkinFile(buffer) {
  if (buffer.length > MAX_SKIN_FILE_BYTES) {
    throw invalid('스킨 파일은 1 MB 이하여야 합니다.');
  }

  const size = parsePng(buffer);

  if (size.width !== 64 || (size.height !== 64 && size.height !== 32)) {
    throw invalid('스킨 이미지는 64x64 또는 64x32 크기여야 합니다.');
  }

  return size;
}

const toDataUrl = (buffer) => `data:image/png;base64,${buffer.toString('base64')}`;

/** 이름 앞뒤 공백과 제어 문자를 지우고 32자로 자른다. 비면 기본 이름. */
function cleanName(name) {
  const text = String(name === undefined || name === null ? '' : name).replace(/[\u0000-\u001f\u007f-\u009f]/g, '').trim();
  return [...text].slice(0, MAX_NAME_LENGTH).join('').trim() || DEFAULT_NAME;
}

/** 이 PC 의 파일 읽기·쓰기 실패. 경로는 메시지에 넣지 않는다. */
function fsFailed(error) {
  return new LauncherError('SKIN_FS_FAILED', '스킨 파일을 읽거나 저장하지 못했습니다. 디스크 공간과 폴더 권한을 확인한 뒤 다시 시도해 주세요.', {
    cause: error && error.code ? error.code : 'unknown',
  });
}

/** 파일 작업의 실패를 fsFailed 로 바꾼다. */
async function guarded(promise) {
  try {
    return await promise;
  } catch (error) {
    throw error instanceof LauncherError ? error : fsFailed(error);
  }
}

function loginRequired() {
  return new LauncherError('NOT_LOGGED_IN', 'Microsoft 계정으로 로그인해 주세요.');
}

/**
 * Mojang 응답 상태를 오류로 옮긴다. 메시지와 details 에는 토큰을 넣지 않는다 (Mojang 이 돌려준 글에서도 지운다).
 * @param {boolean} fetchingProfile 프로필을 받는 요청(GET)이었는지. 그때의 404 는 계정에 Java Edition 프로필이 없다는 뜻이다
 * @returns {LauncherError | null} 성공(2xx)이면 null
 */
function statusError(status, body, token, fetchingProfile) {
  if (status >= 200 && status < 300) {
    return null;
  }

  if (status === 401) {
    return new LauncherError('SKIN_AUTH', '로그인이 만료되었습니다. 다시 로그인한 뒤 시도해 주세요.', { status });
  }

  // 로그인은 받아들였지만 이 요청을 허락하지 않았다. 다시 로그인해도 달라지지 않으므로 그렇게 안내하지 않는다.
  if (status === 403) {
    return new LauncherError('SKIN_FORBIDDEN', `Mojang 서버가 요청을 거절했습니다 (HTTP ${status}).`, { status });
  }

  if (status === 404 && fetchingProfile) {
    return new LauncherError('SKIN_NO_PROFILE', '이 계정에는 Minecraft: Java Edition 프로필이 없습니다.', { status });
  }

  if (status === 429) {
    return new LauncherError('SKIN_RATE_LIMITED', '요청이 너무 많습니다. 잠시 뒤에 다시 시도해 주세요.', { status });
  }

  if (status === 400) {
    let reason = body && (body.errorMessage || body.error_description || body.error);
    reason = typeof reason === 'string' ? reason.split(token).join('').trim().slice(0, 200) : '';
    return new LauncherError('SKIN_REJECTED', reason ? `Mojang 이 스킨을 받아들이지 않았습니다: ${reason}` : 'Mojang 이 스킨을 받아들이지 않았습니다.', { status });
  }

  return new LauncherError('SKIN_FAILED', `Mojang 서버가 요청을 처리하지 못했습니다 (HTTP ${status}).`, { status });
}

function parseJson(buffer) {
  try {
    return JSON.parse(buffer.toString('utf8'));
  } catch {
    return null;
  }
}

/** 스킨 올리기용 multipart/form-data 본문. FormData 지원에 기대지 않고 직접 만든다. */
function multipart(variant, file) {
  const boundary = `----CafeteriaSkin${crypto.randomBytes(12).toString('hex')}`;
  const body = Buffer.concat([
    Buffer.from(`--${boundary}\r\nContent-Disposition: form-data; name="variant"\r\n\r\n${variant}\r\n`),
    Buffer.from(`--${boundary}\r\nContent-Disposition: form-data; name="file"; filename="skin.png"\r\nContent-Type: image/png\r\n\r\n`),
    file,
    Buffer.from(`\r\n--${boundary}--\r\n`),
  ]);
  return { body, contentType: `multipart/form-data; boundary=${boundary}` };
}

/**
 * 스킨 라이브러리(userData/skins)와 Mojang 스킨 API.
 * 라이브러리 항목은 library.json 과 <id>.png 로 저장한다. 고른 파일의 경로는 여기 넘어오지 않고 내용만 넘어온다.
 * 접근 토큰은 요청 헤더에만 쓰고 오류·반환값에 넣지 않는다.
 */
class SkinService {
  /**
   * @param {{account: {publicView: () => {loggedIn: boolean, id: string | null}, session: () => Promise<{accessToken: string}>}, dir: string, now?: () => number, officialDir?: string | (() => string)}} options
   *   officialDir: 공식 Minecraft 런처 폴더(문자열 또는 문자열을 돌려주는 함수). 있으면 getSkins 때 그 안의 launcher_custom_skins.json 에서 스킨을 가져온다 (읽기만 한다). 없으면 가져오지 않는다.
   */
  constructor({ account, dir, now = Date.now, officialDir = null }) {
    this.account = account;
    this.dir = dir;
    this.now = now;
    this.officialDir = officialDir;
    /** 공식 런처에서 이미 처리한(가져왔거나 같은 그림이라 건너뛴) 스킨의 식별자. 지운 스킨을 다시 가져오지 않게 library.json 에 남긴다. */
    this.officialHandled = new Set();
    this.library = null;
    this.libraryPromise = null;
    /** 라이브러리와 프로필을 바꾸는 작업을 한 줄로 세운다 (더블 클릭, 겹친 요청 대비). */
    this.queue = Promise.resolve();
    this.pending = null;
    /** 마지막으로 받은 프로필: { current: {variant, url, isDefault} | null, capes: [{id, alias, active, url}] } */
    this.profile = null;
    this.profileError = null;
    /** 위 두 값의 주인(계정 id). 계정을 바꾸면 다시 받을 때까지 앞 계정의 것을 보여 주지 않는다. */
    this.profileOwner = null;
    /** 텍스처 주소 → { buffer, texture }. */
    this.textures = new Map();
    this.libraryTextures = new Map();
  }

  /** 바꾸는 작업을 앞 작업이 끝난 뒤에 하나씩 실행한다. */
  serialize(task) {
    const result = this.queue.then(task);
    this.queue = result.catch(() => {});
    return result;
  }

  loadLibrary() {
    this.libraryPromise = this.libraryPromise || this.readLibrary();
    return this.libraryPromise;
  }

  async readLibrary() {
    const stored = await readJson(path.join(this.dir, 'library.json'), null);
    const entries = stored && Array.isArray(stored.entries) ? stored.entries : [];
    this.officialHandled = new Set(
      stored && Array.isArray(stored.officialHandled) ? stored.officialHandled.filter((key) => typeof key === 'string' && key.length <= MAX_OFFICIAL_KEY_LENGTH) : [],
    );
    this.library = entries.filter(isValidEntry).map((entry) => ({
      id: entry.id,
      name: cleanName(entry.name),
      variant: entry.variant,
      addedAt: Number.isFinite(entry.addedAt) ? entry.addedAt : 0,
      appliedUrl: typeof entry.appliedUrl === 'string' ? entry.appliedUrl : '',
    }));
    return this.library;
  }

  async saveLibrary() {
    await guarded(writeFileAtomic(path.join(this.dir, 'library.json'), JSON.stringify({ entries: this.library, officialHandled: [...this.officialHandled] }, null, 2)));
  }

  /** 보류한 파일을 버린다. 파일 고르기 창을 열기 전에 불러서, 취소해도 앞서 고른 파일이 남지 않게 한다. */
  clearPending() {
    this.pending = null;
  }

  /** 고른 스킨 파일의 내용을 검사하고 보류해 둔다. 등록은 addSkin 이 한다. */
  async chooseFile(buffer, fileName) {
    // 고르다 실패하거나 취소해도 앞서 고른 파일이 남아 있지 않게 먼저 비운다.
    this.pending = null;
    const { width, height } = checkSkinFile(buffer);
    this.pending = { buffer, used: false };
    const name = cleanName(path.basename(String(fileName || ''), path.extname(String(fileName || ''))));
    return { name, texture: toDataUrl(buffer), width, height };
  }

  /** 고른 경로의 파일을 읽어 chooseFile 로 넘긴다. 너무 큰 파일은 읽기 전에 거절한다. 경로는 기억하지 않는다. */
  async chooseFilePath(filePath) {
    this.pending = null;
    const { size } = await guarded(fsp.stat(filePath));

    if (size > MAX_SKIN_FILE_BYTES) {
      throw invalid('스킨 파일은 1 MB 이하여야 합니다.');
    }

    return this.chooseFile(await guarded(fsp.readFile(filePath)), path.basename(filePath));
  }

  /** 보류한 파일을 라이브러리에 넣는다. 서버와 통신하지 않는다. */
  addSkin(name, variant) {
    // 부르는 순간 보류돼 있던 파일을 잡아 둔다. 줄 서는 사이에 새로 고른 파일과 섞이지 않게 한다.
    const picked = this.pending;
    return this.serialize(() => this.addSkinNow(name, variant, picked));
  }

  async addSkinNow(name, variant, picked) {
    // 이미 등록한 파일이면(더블 클릭) 두 번 넣지 않는다.
    if (!picked || picked.used) {
      throw new LauncherError('SKIN_NO_FILE', '먼저 스킨 파일을 선택해 주세요.');
    }

    if (!VARIANTS.includes(variant)) {
      throw invalid('스킨 모델은 클래식 또는 슬림이어야 합니다.');
    }

    const library = await this.loadLibrary();

    if (library.length >= MAX_LIBRARY) {
      throw new LauncherError('SKIN_LIBRARY_FULL', `스킨은 ${MAX_LIBRARY}개까지 등록할 수 있습니다. 쓰지 않는 스킨을 삭제해 주세요.`);
    }

    await this.insertEntry(cleanName(name), variant, picked.buffer, '');
    picked.used = true;

    // 그 사이 새로 고른 파일이 있으면 그대로 둔다.
    if (this.pending === picked) {
      this.pending = null;
    }

    return this.cachedState();
  }

  async insertEntry(name, variant, buffer, appliedUrl, addedAt = this.now()) {
    const library = await this.loadLibrary();
    const entry = { id: crypto.randomUUID(), name, variant, addedAt, appliedUrl };
    await guarded(writeFileAtomic(path.join(this.dir, `${entry.id}.png`), buffer));
    library.push(entry);

    try {
      await this.saveLibrary();
    } catch (error) {
      const index = library.indexOf(entry);

      if (index >= 0) {
        library.splice(index, 1);
      }

      await fsp.rm(path.join(this.dir, `${entry.id}.png`), { force: true }).catch(() => {});
      throw error;
    }

    this.libraryTextures.set(entry.id, toDataUrl(buffer));
    return entry;
  }

  removeSkin(id) {
    return this.serialize(() => this.removeSkinNow(id));
  }

  async removeSkinNow(id) {
    const library = await this.loadLibrary();
    const index = library.findIndex((entry) => entry.id === id);

    if (index >= 0) {
      const [removed] = library.splice(index, 1);
      await this.saveLibrary();
      this.libraryTextures.delete(removed.id);
      await fsp.rm(path.join(this.dir, `${removed.id}.png`), { force: true }).catch(() => {});
    }

    return this.cachedState();
  }

  /** 프로필을 새로 받아 상태를 돌려준다. 프로필·텍스처를 받지 못해도 던지지 않고 profileError 에 담는다. */
  getSkins() {
    return this.serialize(() => this.getSkinsNow());
  }

  async getSkinsNow() {
    const imported = await this.importOfficial();
    const { loggedIn, id } = this.account.publicView();
    let profile = null;
    let profileError = null;

    if (loggedIn) {
      try {
        profile = await this.callProfile('GET', PROFILE_URL, await this.token());
      } catch (error) {
        profileError = errorSummary(error);
      }
    }

    Object.assign(this, { profile, profileError, profileOwner: id });
    return { ...(await this.cachedState()), imported };
  }

  /**
   * 공식 런처의 launcher_custom_skins.json 에서 아직 처리하지 않은 스킨을 라이브러리로 가져온다. 공식 폴더는 읽기만 한다.
   * 어떤 문제도 던지지 않고 (경로·파일 내용도 남기지 않고) 그 항목이나 가져오기 전체를 건너뛴다.
   * @returns {Promise<number>} 이번에 더한 스킨 수
   */
  async importOfficial() {
    let added = 0;

    try {
      const directory = typeof this.officialDir === 'function' ? this.officialDir() : this.officialDir;

      if (typeof directory !== 'string' || !directory) {
        return 0;
      }

      const file = path.join(directory, OFFICIAL_FILE);
      const { size } = await fsp.stat(file);

      if (size > MAX_OFFICIAL_FILE_BYTES) {
        return 0;
      }

      const parsed = parseJson(await fsp.readFile(file));
      const skins = parsed && typeof parsed === 'object' ? parsed.customSkins : null;

      if (!skins || typeof skins !== 'object' || Array.isArray(skins)) {
        return 0;
      }

      const library = await this.loadLibrary();
      // 처리한 것은 빼고 최대 200개만 살핀다. 오래된 것부터 가져온다 (created 를 읽을 수 없으면 맨 뒤).
      const candidates = Object.entries(skins)
        .filter(([key, skin]) => key.length <= MAX_OFFICIAL_KEY_LENGTH && !this.officialHandled.has(key) && skin && typeof skin === 'object')
        .slice(0, MAX_OFFICIAL_ENTRIES)
        .map(([key, skin]) => ({ key, skin, created: Date.parse(skin.created) }))
        .sort((a, b) => (Number.isFinite(a.created) ? a.created : Infinity) - (Number.isFinite(b.created) ? b.created : Infinity) || 0);
      let dirty = false;

      for (const { key, skin, created } of candidates) {
        if (library.length >= MAX_LIBRARY) {
          break;
        }

        const image = skin.skinImage;
        let buffer;

        if (typeof image !== 'string' || image.length > MAX_OFFICIAL_IMAGE_CHARS || !image.startsWith(DATA_URL_PREFIX)) {
          continue;
        }

        try {
          buffer = Buffer.from(image.slice(DATA_URL_PREFIX.length), 'base64');
          checkSkinFile(buffer);
        } catch {
          continue;
        }

        this.officialHandled.add(key);

        if (await this.findSameImage(library, buffer)) {
          dirty = true;
          continue;
        }

        try {
          // 라이브러리 저장에 처리한 식별자도 함께 들어간다.
          await this.insertEntry(cleanName(skin.name), skin.slim === true ? 'slim' : 'classic', buffer, '', Number.isFinite(created) ? created : this.now());
          added += 1;
          dirty = false;
        } catch {
          this.officialHandled.delete(key);
          dirty = false;
          break;
        }
      }

      if (dirty) {
        try {
          await this.saveLibrary();
        } catch {
          // 저장하지 못하면 다음에 다시 처리한다.
        }
      }
    } catch {
      // 파일이 없거나 읽을 수 없으면 가져오지 않는다.
    }

    return added;
  }

  /**
   * 서버와 통신하지 않고, 마지막으로 받은 프로필로 상태를 만든다.
   * current·망토·라이브러리의 texture 는 'data:image/png;base64,...' 문자열이고, 받지 못했거나 읽을 수 없으면 null.
   */
  async cachedState() {
    const library = await this.loadLibrary();
    const { loggedIn, id } = this.account.publicView();
    const known = loggedIn && this.profileOwner === id;
    const profile = known ? this.profile : null;
    const currentUrl = profile && profile.current ? profile.current.url : null;
    const currentEntry = currentUrl ? library.find((entry) => entry.appliedUrl === currentUrl) : null;
    const items = [];

    for (const entry of [...library].sort((a, b) => b.addedAt - a.addedAt)) {
      items.push({
        id: entry.id,
        name: entry.name,
        variant: entry.variant,
        texture: await this.libraryTexture(entry.id),
        addedAt: entry.addedAt,
        current: Boolean(currentEntry) && currentEntry.id === entry.id,
      });
    }

    return {
      loggedIn,
      profileError: known ? this.profileError : null,
      current: profile && profile.current ? { variant: profile.current.variant, texture: this.textureOf(profile.current.url), libraryId: currentEntry ? currentEntry.id : null } : null,
      capes: profile ? profile.capes.map((cape) => ({ id: cape.id, alias: cape.alias, active: cape.active, texture: this.textureOf(cape.url) })) : [],
      library: items,
    };
  }

  async libraryTexture(id) {
    if (!this.libraryTextures.has(id)) {
      try {
        const buffer = await fsp.readFile(path.join(this.dir, `${id}.png`));
        parsePng(buffer);
        this.libraryTextures.set(id, toDataUrl(buffer));
      } catch {
        return null;
      }
    }

    return this.libraryTextures.get(id);
  }

  textureOf(url) {
    const cached = url ? this.textures.get(url) : null;
    return cached ? cached.texture : null;
  }

  /** 라이브러리에서 그림 파일의 내용이 buffer 와 바이트까지 같은 항목. 없으면 null. 읽을 수 없는 파일은 건너뛴다. */
  async findSameImage(library, buffer) {
    for (const entry of library) {
      const file = await fsp.readFile(path.join(this.dir, `${entry.id}.png`)).catch(() => null);

      if (file && file.equals(buffer)) {
        return entry;
      }
    }

    return null;
  }

  /**
   * 스킨을 적용한다. skin 이 'current' 면 지금 스킨의 모델만 바꾸고, 라이브러리 id 면 그 스킨을 올린다.
   * 지금 상태와 같은 부분은 서버를 부르지 않는다.
   */
  applySkin(options) {
    // 누른 때의 계정을 잡아 둔다. 앞 일을 기다리거나 적용하는 사이에 계정을 바꿔도 적용은 누른 때의 계정의 일이다.
    const { id } = this.account.publicView();
    const token = this.token();
    token.catch(() => {}); // 토큰을 받지 못한 것은 차례가 왔을 때 알린다
    return this.serialize(() => this.applySkinNow(options, id, token));
  }

  async applySkinNow({ skin, variant, cape }, id, pendingToken) {
    if (!VARIANTS.includes(variant)) {
      throw invalid('스킨 모델은 클래식 또는 슬림이어야 합니다.');
    }

    // cape 가 없으면(undefined) 망토는 그대로 두고, null 일 때만 벗긴다.
    if (cape !== undefined && cape !== null && typeof cape !== 'string') {
      throw new LauncherError('SKIN_REJECTED', '망토 값이 올바르지 않습니다.');
    }

    const token = await pendingToken;
    let profile = await this.callProfile('GET', PROFILE_URL, token);
    Object.assign(this, { profile, profileError: null, profileOwner: id });
    const library = await this.loadLibrary();
    const current = profile.current;
    const currentEntry = current ? library.find((entry) => entry.appliedUrl === current.url) : null;
    let upload = null;
    let backup = null;

    // 서버나 라이브러리를 바꾸기 전에 입력을 모두 확인한다.
    if (cape && !profile.capes.some((candidate) => candidate.id === cape)) {
      throw new LauncherError('SKIN_REJECTED', '이 계정에 없는 망토입니다.');
    }

    if (skin === 'current') {
      if (current && current.variant !== variant) {
        const cached = this.textures.get(current.url);

        if (!cached) {
          throw new LauncherError('SKIN_FAILED', '지금 스킨 이미지를 받지 못해 모델을 바꿀 수 없습니다. 잠시 뒤에 다시 시도해 주세요.');
        }

        upload = { buffer: cached.buffer, entry: currentEntry };
      }
    } else {
      const entry = library.find((candidate) => candidate.id === skin);

      if (!entry) {
        throw new LauncherError('SKIN_NOT_FOUND', '등록된 스킨을 찾을 수 없습니다.');
      }

      if (!(current && currentEntry === entry && current.variant === variant)) {
        const buffer = await fsp.readFile(path.join(this.dir, `${entry.id}.png`)).catch(() => {
          throw new LauncherError('SKIN_NOT_FOUND', '등록된 스킨 파일을 읽을 수 없습니다.');
        });
        upload = { buffer, entry };

        // 지금 스킨이 라이브러리에 없고 기본 스킨도 아니면, 덮어쓰기 전에 잃지 않도록 저장해 둔다. 저장할 수 없으면 덮어쓰지 않는다.
        if (current && !current.isDefault && !currentEntry) {
          const cached = this.textures.get(current.url);

          if (!cached) {
            throw new LauncherError('SKIN_FAILED', '지금 스킨 이미지를 받지 못해 보관할 수 없어서 바꾸지 않았습니다. 잠시 뒤에 다시 시도해 주세요.');
          }

          // 같은 그림이 이미 라이브러리에 있으면(등록만 하고 이 런처로 적용한 적이 없는 항목 등) 새로 보관하지 않고 그 항목을 쓴다.
          const same = await this.findSameImage(library, cached.buffer);

          if (!same && library.length >= MAX_LIBRARY) {
            throw new LauncherError('SKIN_LIBRARY_FULL', `지금 스킨을 보관할 자리가 없습니다. 등록한 스킨을 하나 삭제한 뒤 다시 시도해 주세요 (최대 ${MAX_LIBRARY}개).`);
          }

          backup = { variant: current.variant, buffer: cached.buffer, url: current.url, entry: same };
        }
      }
    }

    if (backup && backup.entry) {
      // 새로 보관한 항목처럼, 올리지 못하고 끝나면 이 항목이 지금 스킨으로 보이게 한다. 같은 그림을 다른 모델로 입고 있었을 수 있으니
      // 모델도 지금 입은 것으로 맞춘다 (나중에 이 항목을 고르면 입고 있던 그대로 돌아가게).
      backup.entry.variant = backup.variant;
      backup.entry.appliedUrl = backup.url;
      await this.saveLibrary();
    } else if (backup) {
      await this.insertEntry(PREVIOUS_NAME, backup.variant, backup.buffer, backup.url);
    }

    if (upload) {
      const { body, contentType } = multipart(variant, upload.buffer);
      profile = await this.callProfile('POST', `${PROFILE_URL}/skins`, token, { body, contentType });
      this.profile = profile;

      if (upload.entry) {
        const url = profile.current ? profile.current.url : '';

        // 주소는 그림으로 정해진다. 같은 그림의 다른 항목에서만 지운다: 나머지는 다른 계정이 입고 있는 스킨일 수 있다.
        for (const other of library) {
          if (other.appliedUrl === url) {
            other.appliedUrl = '';
          }
        }

        upload.entry.variant = variant;
        upload.entry.appliedUrl = url;
        await this.saveLibrary();
      }
    }

    const activeCape = profile.capes.find((candidate) => candidate.active);

    if (cape === null && activeCape) {
      profile = await this.callProfile('DELETE', `${PROFILE_URL}/capes/active`, token);
    } else if (cape && (!activeCape || activeCape.id !== cape)) {
      profile = await this.callProfile('PUT', `${PROFILE_URL}/capes/active`, token, { json: { capeId: cape } });
    }

    this.profile = profile;
    return this.cachedState();
  }

  async token() {
    if (!this.account.publicView().loggedIn) {
      throw loginRequired();
    }

    try {
      return (await this.account.session()).accessToken;
    } catch (error) {
      throw error && error.code === 'LOGIN_REQUIRED' ? loginRequired() : error;
    }
  }

  /** 프로필 API 를 부르고 응답으로 프로필 요약과 텍스처를 만든다. 오류는 던진다. 텍스처 하나를 못 받는 것은 오류가 아니다. */
  async callProfile(method, url, token, { body, json, contentType } = {}) {
    const headers = { Authorization: `Bearer ${token}`, Accept: 'application/json' };
    let payload = body;

    if (json !== undefined) {
      payload = Buffer.from(JSON.stringify(json));
      headers['Content-Type'] = 'application/json';
    } else if (contentType) {
      headers['Content-Type'] = contentType;
    }

    const response = await http.sendBytes(url, { method, headers, body: payload, maxBytes: 1024 * 1024 });
    const parsed = response.buffer ? parseJson(response.buffer) : null;
    const failure = statusError(response.status, parsed, token, method === 'GET');

    if (failure) {
      throw failure;
    }

    if (!parsed || typeof parsed !== 'object') {
      if (method !== 'GET') {
        // 바꾸기는 성공했는데 프로필을 돌려주지 않는 응답(204 등). 프로필을 다시 받는다.
        return this.callProfile('GET', PROFILE_URL, token);
      }

      throw new LauncherError('SKIN_FAILED', 'Mojang 서버의 응답을 해석하지 못했습니다.', { status: response.status });
    }

    return this.summarize(parsed);
  }

  async summarize(raw) {
    const skin = (Array.isArray(raw.skins) ? raw.skins : []).find((candidate) => candidate && candidate.state === 'ACTIVE' && typeof candidate.url === 'string');
    const capes = (Array.isArray(raw.capes) ? raw.capes : [])
      .filter((candidate) => candidate && typeof candidate.id === 'string' && typeof candidate.url === 'string')
      .map((candidate) => ({ id: candidate.id, alias: typeof candidate.alias === 'string' ? candidate.alias : '', active: candidate.state === 'ACTIVE', url: candidate.url }));
    const summary = {
      current: skin ? { variant: String(skin.variant).toLowerCase() === 'slim' ? 'slim' : 'classic', url: skin.url, isDefault: typeof skin.alias === 'string' } : null,
      capes,
    };

    await Promise.all([summary.current && this.loadTexture(summary.current.url), ...capes.map((cape) => this.loadTexture(cape.url))]);
    return summary;
  }

  /** 허용된 호스트의 PNG 만 받아 둔다. 못 받으면 그 텍스처만 비운다. */
  async loadTexture(url) {
    if (this.textures.has(url)) {
      return;
    }

    let parsed;

    try {
      parsed = new URL(url);
    } catch {
      return;
    }

    // Mojang 은 http:// 주소를 돌려주기도 한다. 항상 https 로 받는다.
    if ((parsed.protocol !== 'https:' && parsed.protocol !== 'http:') || !TEXTURE_HOSTS.includes(parsed.hostname)) {
      return;
    }

    parsed.protocol = 'https:';

    try {
      const response = await http.sendBytes(parsed.toString(), { maxBytes: MAX_TEXTURE_BYTES });

      if (response.status !== 200 || response.tooLarge || !response.buffer) {
        return;
      }

      // 리다이렉트된 최종 주소도 허용 호스트의 https 여야 한다.
      const final = new URL(response.url);

      if (final.protocol !== 'https:' || !TEXTURE_HOSTS.includes(final.hostname)) {
        return;
      }

      const { width, height } = parsePng(response.buffer);

      if (width > MAX_TEXTURE_DIMENSION || height > MAX_TEXTURE_DIMENSION) {
        return;
      }

      if (this.textures.size >= MAX_CACHED_TEXTURES) {
        this.textures.clear();
      }

      this.textures.set(url, { buffer: response.buffer, texture: toDataUrl(response.buffer) });
    } catch {
      // 이 텍스처만 건너뛴다.
    }
  }
}

function isValidEntry(entry) {
  return Boolean(entry) && typeof entry === 'object' && typeof entry.id === 'string' && /^[0-9a-f-]{36}$/i.test(entry.id) && VARIANTS.includes(entry.variant);
}

/** 화면에 보여 줄 오류 요약. 오류 종류와 안내문만 담는다. */
function errorSummary(error) {
  if (error instanceof LauncherError) {
    return { code: error.code, message: error.message };
  }

  return { code: 'UNEXPECTED', message: '스킨 정보를 불러오지 못했습니다.' };
}

module.exports = { SkinService, parsePng, MAX_LIBRARY };
