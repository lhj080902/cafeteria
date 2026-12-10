'use strict';

const crypto = require('node:crypto');
const fsp = require('node:fs/promises');
const path = require('node:path');
const { SUPPORTED_MINECRAFT, LOADERS } = require('./constants');
const { LauncherError } = require('./errors');
const { writeFileAtomic } = require('./fs-util');
const { hasOptiFine, optiFineUnsupported } = require('./versions');

const PROFILE_FILE = 'cafeteria-profile.json';
const INDEX_FILE = 'profiles.json';
const MAX_PROFILES = 20;
const MAX_NAME_LENGTH = 32;
const FORMAT = 1;
const ID_ALPHABET = 'abcdefghijklmnopqrstuvwxyz0123456789';

function defaultRandomId() {
  const bytes = crypto.randomBytes(8);
  return `p-${Array.from(bytes, (byte) => ID_ALPHABET[byte % ID_ALPHABET.length]).join('')}`;
}

/** `<버전>-<로더>` 로 만들고, 이미 있으면 -2, -3 … 을 붙인다. */
function folderNameFor(minecraft, loader, taken) {
  const base = `${minecraft}-${loader}`;
  let name = base;

  for (let n = 2; taken.has(name); n += 1) {
    name = `${base}-${n}`;
  }

  return name;
}

/** 폴더 이름(`<버전>-<로더>[-n]`)에서 버전과 로더를 읽는다. 읽을 수 없으면 null. */
function parseFolderName(name) {
  const match = /^(.+?)-(fabric|vanilla|optifine)(?:-\d+)?$/.exec(name);
  // 옵티파인 정식판이 없는 버전(26.3, 26.4)의 옵티파인 폴더는 만들 수 없는 프로필이므로 되살리지 않는다.
  return match && SUPPORTED_MINECRAFT.includes(match[1]) && (match[2] !== 'optifine' || hasOptiFine(match[1]))
    ? { minecraft: match[1], loader: match[2] }
    : null;
}

function normalizeName(value) {
  const name = typeof value === 'string' ? value.trim() : '';

  // eslint-disable-next-line no-control-regex
  if (name.length < 1 || name.length > MAX_NAME_LENGTH || /[\u0000-\u001f\u007f-\u009f]/.test(name)) {
    throw new LauncherError('BAD_PROFILE_NAME', `프로필 이름은 1~${MAX_NAME_LENGTH}자로 적어 주세요 (제어 문자는 쓸 수 없습니다).`);
  }

  return name;
}

function checkMinecraft(value) {
  if (!SUPPORTED_MINECRAFT.includes(value)) {
    throw new LauncherError('BAD_VERSION', '지원하지 않는 Minecraft 버전입니다.', { minecraft: value });
  }

  return value;
}

function checkLoader(value) {
  if (!LOADERS.includes(value)) {
    throw new LauncherError('BAD_LOADER', '지원하지 않는 로더입니다.', { loader: value });
  }

  return value;
}

/** 옵티파인 프로필은 옵티파인 정식판이 있는 버전으로만 만들거나 바꿀 수 있다. */
function checkOptiFine(minecraft, loader) {
  if (loader === 'optifine' && !hasOptiFine(minecraft)) {
    throw optiFineUnsupported(minecraft);
  }
}

function noProfile() {
  return new LauncherError('NO_PROFILE', '그 프로필을 찾을 수 없습니다. 이미 지워졌을 수 있습니다.');
}

async function readJson(file) {
  try {
    return { value: JSON.parse(await fsp.readFile(file, 'utf8')) };
  } catch (error) {
    // 없는 파일(ENOENT)과 JSON 이 깨진 파일만 구분한다. 잠금(EBUSY, EACCES) 같은 읽기 오류는 깨진 것이 아니므로 그대로 던진다.
    if (error.code === 'ENOENT') {
      return { missing: true, value: null };
    }

    if (error instanceof SyntaxError) {
      return { missing: false, value: null };
    }

    throw error;
  }
}

/** 파일이 깨졌으면 <이름>.broken 으로 치워 둔다 (이미 있으면 덮어쓴다). 옮기지 못하면 오류를 그대로 던진다. */
async function setAside(file) {
  await fsp.rename(file, `${file}.broken`);
}

function isValidRecord(data) {
  return Boolean(data) && typeof data === 'object'
    && typeof data.id === 'string' && /^[A-Za-z0-9-]{1,32}$/.test(data.id)
    && typeof data.name === 'string' && data.name.trim().length > 0
    && SUPPORTED_MINECRAFT.includes(data.minecraft) && LOADERS.includes(data.loader);
}

/**
 * 프로필 저장소. 프로필마다 그 폴더 안의 cafeteria-profile.json 이 원본이고,
 * <root>/profiles.json 은 고른 프로필·순서·밖에 있는 폴더·옮기기 상태만 적는다.
 * 쓰기는 하나의 큐로 차례대로 한다.
 */
class ProfileStore {
  constructor({ root, trash, isProfileRunning = async () => false, now = Date.now, randomId = defaultRandomId }) {
    this.root = root;
    this.trash = trash;
    this.isProfileRunning = isProfileRunning;
    this.now = now;
    this.randomId = randomId;
    this.profiles = [];
    this.selectedId = null;
    this.migrationState = null;
    this.queue = Promise.resolve();
  }

  /** 앞 작업이 끝난 뒤에 차례로 실행한다. 실패한 작업이 뒤의 작업을 막지 않는다. */
  enqueue(task) {
    const result = this.queue.then(task);
    this.queue = result.catch(() => {});
    return result;
  }

  load() {
    return this.enqueue(async () => {
      const indexFile = path.join(this.root, INDEX_FILE);
      const index = await readJson(indexFile);
      const usable = index.value && typeof index.value === 'object' && !Array.isArray(index.value);
      let changed = !usable;

      if (!usable && !index.missing) {
        await setAside(indexFile);
      }

      const found = [];
      const ids = new Set();

      const add = async (dir, folder, external, knownId) => {
        const profile = await this.readProfileDir(dir, folder, external, ids, knownId);

        if (profile) {
          ids.add(profile.id);
          found.push(profile);
          changed ||= profile.repaired;
        }
      };

      const entries = await fsp.readdir(this.root, { withFileTypes: true }).catch(() => []);

      for (const entry of entries.sort((a, b) => (a.name < b.name ? -1 : 1))) {
        if (entry.isDirectory()) {
          await add(path.join(this.root, entry.name), entry.name, false);
        }
      }

      if (usable && Array.isArray(index.value.external)) {
        for (const item of index.value.external) {
          if (item && typeof item.dir === 'string' && path.isAbsolute(item.dir)) {
            await add(item.dir, null, true, typeof item.id === 'string' ? item.id : null);
          }
        }
      }

      const byCreated = (a, b) => a.createdAt - b.createdAt;
      const saved = usable && Array.isArray(index.value.order) ? index.value.order : [];
      const ordered = [];

      for (const id of saved) {
        const profile = found.find((candidate) => candidate.id === id);

        if (profile && !ordered.includes(profile)) {
          ordered.push(profile);
        }
      }

      ordered.push(...found.filter((profile) => !ordered.includes(profile)).sort(byCreated));
      this.profiles = ordered.map(({ repaired, ...profile }) => profile);

      const selected = usable ? index.value.selected : null;
      const recent = [...this.profiles].filter((p) => p.lastPlayedAt).sort((a, b) => b.lastPlayedAt - a.lastPlayedAt)[0];
      this.selectedId = this.profiles.some((p) => p.id === selected) ? selected : (recent || this.profiles[0] || {}).id || null;
      this.migrationState = usable && index.value.migration !== undefined ? index.value.migration : null;

      if (changed || this.selectedId !== selected || ordered.length !== saved.length) {
        if (this.profiles.length > 0) {
          await this.writeIndex();
        }
      }

      return this;
    });
  }

  /** 폴더 하나를 프로필로 읽는다. 깨졌으면 폴더 이름에서 되살리고, 그것도 안 되면 null. */
  async readProfileDir(dir, folder, external, takenIds, knownId = null) {
    const file = path.join(dir, PROFILE_FILE);
    const read = await readJson(file);
    let data = isValidRecord(read.value) ? read.value : null;
    let repaired = false;

    if (!data) {
      // external 폴더는 이름에서 알 수 없고, 파일이 아예 없으면 프로필 폴더가 아닐 수 있다.
      const parsed = folder ? parseFolderName(folder) : null;

      if (!parsed) {
        // 밖에 있는 폴더는 연결이 끊긴 드라이브나 잠금 때문에 잠시 못 읽을 수 있다. 목록에서 빼지 않고 못 쓰는 항목으로 남긴다.
        if (external) {
          const id = knownId && !takenIds.has(knownId) ? knownId : this.freshId(takenIds);
          return {
            id, name: path.basename(dir), minecraft: '', loader: '', javaPath: '', createdAt: 0, lastPlayedAt: null,
            folder: null, dir, external: true, unavailable: true, repaired: false,
          };
        }

        return null;
      }

      if (!read.missing) {
        await setAside(file);
      }

      data = { ...parsed, id: '', name: folder, javaPath: '', createdAt: this.now(), lastPlayedAt: null };
      repaired = true;
    }

    let id = data.id;

    if (!id || takenIds.has(id)) {
      id = this.freshId(takenIds);
      repaired = true;
    }

    const profile = {
      id,
      name: data.name.trim(),
      minecraft: data.minecraft,
      loader: data.loader,
      javaPath: typeof data.javaPath === 'string' ? data.javaPath : '',
      createdAt: Number.isFinite(data.createdAt) ? data.createdAt : 0,
      lastPlayedAt: Number.isFinite(data.lastPlayedAt) ? data.lastPlayedAt : null,
      folder: external ? null : folder,
      dir,
      external,
    };

    if (repaired) {
      await this.writeProfileFile(profile);
    }

    return { ...profile, repaired };
  }

  freshId(taken) {
    let id = this.randomId();

    while (taken.has(id) || this.profiles.some((p) => p.id === id)) {
      id = this.randomId();
    }

    return id;
  }

  writeProfileFile(profile) {
    const { id, name, minecraft, loader, javaPath, createdAt, lastPlayedAt } = profile;
    const data = { format: FORMAT, id, name, minecraft, loader, javaPath, createdAt, lastPlayedAt };
    return writeFileAtomic(path.join(profile.dir, PROFILE_FILE), JSON.stringify(data, null, 2));
  }

  writeIndex() {
    const index = {
      format: FORMAT,
      selected: this.selectedId,
      order: this.profiles.map((p) => p.id),
      external: this.profiles.filter((p) => p.external).map((p) => ({ id: p.id, dir: p.dir })),
      migration: this.migrationState,
    };
    return writeFileAtomic(path.join(this.root, INDEX_FILE), JSON.stringify(index, null, 2));
  }

  /** 상태를 바꾸고 목록 파일에 쓴다. 쓰기에 실패하면 메모리의 상태도 되돌린다. */
  async commitIndex(change) {
    const before = { profiles: this.profiles, selectedId: this.selectedId, migrationState: this.migrationState };

    try {
      change();
      await this.writeIndex();
    } catch (error) {
      Object.assign(this, before);
      throw error;
    }
  }

  list() {
    return this.profiles.map((p) => ({ ...p }));
  }

  get(id) {
    const profile = this.profiles.find((p) => p.id === id);
    return profile ? { ...profile } : null;
  }

  selected() {
    const profile = this.get(this.selectedId);

    if (!profile) {
      throw noProfile();
    }

    return profile;
  }

  isEmpty() {
    return this.profiles.length === 0;
  }

  migration() {
    return this.migrationState;
  }

  setMigration(state) {
    return this.enqueue(() => this.commitIndex(() => { this.migrationState = state; }));
  }

  create({ name, minecraft, loader }) {
    return this.enqueue(async () => {
      const fields = this.validate({ name, minecraft, loader });
      const taken = new Set(await fsp.readdir(this.root).catch(() => []));
      this.profiles.forEach((p) => p.folder && taken.add(p.folder));
      const folder = folderNameFor(fields.minecraft, fields.loader, taken);
      const dir = path.join(this.root, folder);
      return this.register({ ...fields, javaPath: '', dir, folder, external: false });
    });
  }

  adopt({ name, minecraft, loader, javaPath = '', dir, external }) {
    return this.enqueue(async () => {
      const fields = this.validate({ name, minecraft, loader });
      const folder = external ? null : path.basename(dir);
      return this.register({ ...fields, javaPath, dir, folder, external: Boolean(external) });
    });
  }

  /** 이름·버전·로더·개수를 검사한다. 통과하면 다듬은 값을 돌려준다. */
  validate({ name, minecraft, loader }, ignoreId = null) {
    const fields = { minecraft: checkMinecraft(minecraft), loader: checkLoader(loader), name: normalizeName(name) };
    checkOptiFine(fields.minecraft, fields.loader);
    this.checkDuplicate(fields.name, ignoreId);

    if (!ignoreId && this.profiles.length >= MAX_PROFILES) {
      throw new LauncherError('TOO_MANY_PROFILES', `프로필은 최대 ${MAX_PROFILES}개까지 만들 수 있습니다.`);
    }

    return fields;
  }

  checkDuplicate(name, ignoreId) {
    const lower = name.toLowerCase();

    if (this.profiles.some((p) => p.id !== ignoreId && p.name.toLowerCase() === lower)) {
      throw new LauncherError('DUPLICATE_PROFILE_NAME', '같은 이름의 프로필이 이미 있습니다.', { name });
    }
  }

  /**
   * 새 프로필을 파일과 목록에 올린다. 목록 쓰기에 실패하면 방금 쓴 프로필 정보 파일을 지우고, 폴더는 이번에 만든 것만 지운다
   * (mkdir 이 돌려주는 처음 만든 폴더). external 프로필의 폴더는 사용자의 게임 폴더이므로 이번에 만들었어도 지우지 않는다.
   */
  async register(fields) {
    const profile = {
      id: this.freshId(new Set()),
      createdAt: this.now(),
      lastPlayedAt: null,
      ...fields,
    };
    const file = path.join(profile.dir, PROFILE_FILE);
    const created = await fsp.mkdir(profile.dir, { recursive: true });
    await this.writeProfileFile(profile);

    try {
      await this.commitIndex(() => {
        this.profiles = [...this.profiles, profile];
        this.selectedId = this.selectedId || profile.id;
      });
    } catch (error) {
      await fsp.rm(created && !profile.external ? created : file, { recursive: true, force: true }).catch(() => {});
      throw error;
    }

    return { ...profile };
  }

  update(id, changes) {
    return this.enqueue(async () => {
      const current = this.profiles.find((p) => p.id === id);

      if (!current) {
        throw noProfile();
      }

      this.assertAvailable(current);

      const next = { ...current };

      if (changes.name !== undefined) {
        next.name = normalizeName(changes.name);
        this.checkDuplicate(next.name, id);
      }

      if (changes.loader !== undefined) {
        next.loader = checkLoader(changes.loader);
        checkOptiFine(next.minecraft, next.loader);
      }

      if (changes.javaPath !== undefined) {
        next.javaPath = String(changes.javaPath);
      }

      await this.writeProfileFile(next);
      this.profiles = this.profiles.map((p) => (p.id === id ? next : p));
      return { ...next };
    });
  }

  select(id) {
    return this.enqueue(async () => {
      if (!this.profiles.some((p) => p.id === id)) {
        throw noProfile();
      }

      await this.commitIndex(() => { this.selectedId = id; });
    });
  }

  touchPlayed(id) {
    return this.enqueue(async () => {
      const current = this.profiles.find((p) => p.id === id);

      if (!current) {
        throw noProfile();
      }

      this.assertAvailable(current);
      const next = { ...current, lastPlayedAt: this.now() };
      await this.writeProfileFile(next);
      this.profiles = this.profiles.map((p) => (p.id === id ? next : p));
    });
  }

  /** 그 프로필의 폴더가 어디인지만 바꾼다. 파일은 옮기지 않는다. */
  relocate(id, dir) {
    return this.enqueue(async () => {
      const current = this.profiles.find((p) => p.id === id);

      if (!current) {
        throw noProfile();
      }

      const direct = path.dirname(path.resolve(dir)) === path.resolve(this.root);
      const next = { ...current, dir, external: !direct, folder: direct ? path.basename(dir) : null };
      await this.commitIndex(() => { this.profiles = this.profiles.map((p) => (p.id === id ? next : p)); });
      return { ...next };
    });
  }

  remove(id) {
    return this.enqueue(async () => {
      const profile = this.profiles.find((p) => p.id === id);

      if (!profile) {
        throw noProfile();
      }

      if (this.profiles.length <= 1) {
        throw new LauncherError('LAST_PROFILE', '마지막 프로필은 지울 수 없습니다.');
      }

      if (await this.isProfileRunning({ ...profile })) {
        throw new LauncherError('GAME_RUNNING', '게임이 켜져 있는 동안에는 프로필을 지울 수 없습니다. 게임을 끄고 다시 시도해 주세요.');
      }

      // 사용자가 이미 폴더를 지웠으면 휴지통으로 보낼 것이 없다. 목록에서만 뺀다.
      if (!profile.external && await this.assertTrashable(profile)) {
        await this.trash(profile.dir);
      }

      await this.commitIndex(() => {
        this.profiles = this.profiles.filter((p) => p.id !== id);

        if (this.selectedId === id) {
          this.selectedId = this.profiles[0].id;
        }
      });
    });
  }

  assertAvailable(profile) {
    if (profile.unavailable) {
      throw new LauncherError('PROFILE_UNAVAILABLE', '이 프로필의 폴더를 읽을 수 없습니다. 폴더가 연결돼 있는지 확인해 주세요.');
    }
  }

  /** profiles/ 바로 아래의 진짜 폴더(링크 아님)만 휴지통으로 보낸다. 폴더가 이미 없으면 false. */
  async assertTrashable(profile) {
    const unsafe = () => new LauncherError('UNSAFE_PROFILE_DIR', '프로필 폴더가 프로필 보관 위치 바로 아래에 있지 않거나 링크라서 지우지 않았습니다.');

    if (path.dirname(path.resolve(profile.dir)) !== path.resolve(this.root)) {
      throw unsafe();
    }

    const stat = await fsp.lstat(profile.dir).catch((error) => {
      if (error.code === 'ENOENT') {
        return null;
      }

      throw error;
    });

    if (stat && (stat.isSymbolicLink() || !stat.isDirectory())) {
      throw unsafe();
    }

    return Boolean(stat);
  }
}

module.exports = { ProfileStore, folderNameFor, MAX_PROFILES, PROFILE_FILE };
