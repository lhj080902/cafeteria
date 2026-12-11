'use strict';

const crypto = require('node:crypto');
const fsp = require('node:fs/promises');
const path = require('node:path');
const AdmZip = require('adm-zip');
const { validateClientSettings } = require('./client-settings');
const { BUILTIN_MOD_IDS, CAFETERIA_MOD_FILE_PREFIX, SUPERSEDED_MOD_IDS } = require('./constants');
const { LauncherError } = require('./errors');
const { entryFor } = require('./versions');

/*
 * 모드 프로필 파일의 형식: 만들기(packProfile)와 읽기(readProfile, parseProfile), 그리고 프로필로 들어온 jar 를 안전하게 열어 보기(readJarModId).
 * 무엇을 내보내고 어떻게 적용할지는 profile.js 가 정한다.
 *
 * 프로필 파일은 zip 이다.
 *   profile.json           목록 (형식 번호, 이름, Minecraft 버전, 모드마다 종류·이름·해시·크기)
 *   mods/<파일 이름>        Modrinth 에 없어서 파일째 넣은 모드
 *   config/cafeteria.json  게임 안 Cafeteria 설정 (넣었을 때만)
 * Modrinth 에 있는 모드는 해시만 적고, 받는 쪽이 그 해시의 파일을 Modrinth 에서 받는다. 받을 주소는 파일에 적지 않는다.
 *
 * 프로필 파일은 모르는 사람이 만든 것일 수 있으므로, 읽는 쪽은 파일의 모든 값을 의심한다.
 */

/** 프로필 파일의 확장자. */
const PROFILE_EXTENSION = 'cafeteria-profile';

/** 프로필에서 읽는 것들의 최대 크기와 개수. zip 은 통째로 메모리에 올려 읽으므로 크게 잡지 않는다. */
const LIMITS = {
  fileBytes: 200 * 1024 * 1024,
  manifestBytes: 1024 * 1024,
  mods: 300,
  jarBytes: 100 * 1024 * 1024,
  settingsBytes: 1024 * 1024,
  // 프로필로 들어온 jar 를 열어 볼 때 (readJarModId): 항목 수, 항목 이름의 길이, 폴더 깊이, 서로 다른 폴더 수, fabric.mod.json 의 크기
  jarEntries: 65535,
  jarNameLength: 1024,
  jarDepth: 32,
  jarFolders: 20000,
  jarMetadataBytes: 1024 * 1024,
  // 프로필 하나를 적용하면서 사이트에서 받는 모드 파일 크기의 합
  downloadBytes: 2 * 1024 * 1024 * 1024,
};

const FILE_FORMAT = 1;
const FILE_TYPE = 'cafeteria-profile';
const MANIFEST_ENTRY = 'profile.json';
const SETTINGS_ENTRY = 'config/cafeteria.json';
const MODS_ENTRY_PREFIX = 'mods/';
const KINDS = ['modrinth', 'file'];

const DEFAULT_NAME = 'Cafeteria 모드 묶음';
const MAX_NAME_LENGTH = 60;
const MAX_TEXT_LENGTH = 200;
const SHA1_PATTERN = /^[0-9a-f]{40}$/i;
/** 묶음에 적힌 Minecraft 버전의 모양. 런처가 지원하는 버전인지는 보지 않는다 (다른 버전용 묶음도 읽는다). */
const MINECRAFT_PATTERN = /^[0-9A-Za-z._-]{1,32}$/;
const JAR_NAME_PATTERN = /^[^\\/:*?"<>|\u0000-\u001f]+\.jar$/i;
/** 파일 이름의 최대 길이. 이보다 긴 이름은 파일로 만들 수 없고, 안내문에 그대로 들어가므로 한없이 길게 두지 않는다. */
const MAX_FILE_NAME_LENGTH = 255;
/** zip 항목을 압축하지 않고 넣었다는 표시 (adm-zip 의 entry.header.method). */
const ZIP_STORED = 0;
/** 프로필 zip 의 항목 이름에 들어갈 수 있는 폴더 깊이. 프로필이 쓰는 항목은 한 단계다 (mods/<파일 이름>, config/cafeteria.json). */
const MAX_ENTRY_DEPTH = 8;

const NOT_A_PROFILE = '올바른 Cafeteria 모드 묶음 파일이 아닙니다.';
const BAD_MOD_LIST = '모드 묶음의 모드 목록이 올바르지 않습니다.';

function badProfile(reason, details) {
  return new LauncherError('BAD_PROFILE', reason, details);
}

/** 열면 메모리를 한없이 쓰게 만들 수 있는 zip 을 만났을 때 던진다 (손상된 zip, zip 이 아닌 파일과 구분한다). */
class UnsafeZipError extends Error {}

function isPlainObject(value) {
  return Boolean(value) && typeof value === 'object' && !Array.isArray(value);
}

/** 화면에 보여 줄 글자 값. 글자가 아니면 없는 것으로 보고, 너무 길면 자른다. */
function text(value, maxLength = MAX_TEXT_LENGTH) {
  return typeof value === 'string' ? value.slice(0, maxLength) : '';
}

/** 프로필 이름: 앞뒤 공백을 뗀 1~60자. 비어 있으면 기본 이름을 쓴다. */
function profileName(value) {
  const name = typeof value === 'string' ? value.trim().slice(0, MAX_NAME_LENGTH).trim() : '';
  return name || DEFAULT_NAME;
}

/** 규칙에 맞지 않아 거절하는 값을 안내문에 넣을 때 쓴다. 받은 값을 그대로 넣지 않는다: 글자가 아니면 빼고, 길면 자르고, 줄바꿈 같은 제어 문자를 지운다. */
function shown(value, maxLength) {
  return text(value, maxLength).replace(/[\u0000-\u001f]/g, '');
}

/** mods 폴더 바로 아래에 둘 수 있는 jar 파일 이름인지. 경로가 섞인 이름과, 런처가 관리하는 Cafeteria 모드의 이름은 받지 않는다. */
function isAllowedFileName(fileName) {
  if (typeof fileName !== 'string' || fileName.length > MAX_FILE_NAME_LENGTH || fileName !== path.basename(fileName) || !JAR_NAME_PATTERN.test(fileName)) {
    return false;
  }

  // Windows 에서는 대소문자만 다른 이름도 같은 파일이다.
  return !fileName.toLowerCase().startsWith(CAFETERIA_MOD_FILE_PREFIX);
}

/**
 * 프로필 파일의 내용(zip)을 만든다.
 *
 * @param {object} options
 * @param {string} [options.name] 프로필 이름
 * @param {string} options.createdWith 런처 버전 (어느 버전에서 만든 파일인지 적어 둔다)
 * @param {{kind: 'modrinth' | 'file', title: string, version: string, fileName: string, sha1: string, size: number, data?: Buffer}[]} options.mods
 *   data 가 있는 모드는 그 내용을 mods/<fileName> 으로 넣는다
 * @param {Buffer | null} options.settings config/cafeteria.json 의 내용. 넣지 않으면 null
 * @param {string} options.minecraft 묶음이 쓰는 Minecraft 버전 (고른 프로필의 버전)
 * @returns {Buffer}
 */
function packProfile({ name, createdWith, mods, settings, minecraft }) {
  entryFor(minecraft);
  const zip = new AdmZip();

  const list = mods.map(({ data, ...mod }) => {
    if (data) {
      zip.addFile(MODS_ENTRY_PREFIX + mod.fileName, data);
    }

    return mod;
  });

  if (settings) {
    zip.addFile(SETTINGS_ENTRY, settings);
  }

  const manifest = { format: FILE_FORMAT, type: FILE_TYPE, name: profileName(name), createdWith, minecraft, hasSettings: Boolean(settings), mods: list };
  zip.addFile(MANIFEST_ENTRY, Buffer.from(JSON.stringify(manifest, null, 2)));
  return zip.toBuffer();
}

/**
 * 남이 만든 zip 을 연다. 한도를 넘는 zip 이면 UnsafeZipError 를 던진다 (항목 수는 여기서, 이름은 항목을 처음 찾을 때).
 *
 * adm-zip 은 항목을 처음 찾을 때 모든 항목의 머리를 읽으면서 항목 하나에 9KB 쯤을 쓰고, 이름에 든 폴더마다(a/b/c 면 a/ 와 a/b/)
 * 항목을 하나씩 더 만든다. 항목이 아주 많거나 폴더가 아주 깊은 zip 은 64KB 짜리로도 메모리를 1GB 넘게 쓰게 하므로,
 * 개수는 읽기 전에, 이름은 adm-zip 이 읽는 도중에(이름을 글자로 바꿀 때 부르는 decode) 막는다.
 *
 * @param {Buffer} buffer
 * @param {object} bounds
 * @param {number} bounds.entries zip 끝에 적힌 항목 수의 한도
 * @param {number} bounds.depth 항목 이름에 든 폴더 깊이의 한도
 * @param {number} [bounds.nameLength] 항목 이름 길이의 한도
 * @param {number} [bounds.folders] 서로 다른 폴더 수의 한도
 */
function openZip(buffer, { entries, depth, nameLength = Infinity, folders = Infinity }) {
  const seenFolders = new Set();

  // adm-zip 이 zip 항목의 이름을 읽고 쓸 때 부르는 함수들. 글자로 바꾸는 방법은 기본값과 같다 (UTF-8).
  const decoder = {
    efs: true,
    encode: (name) => Buffer.from(name, 'utf8'),
    decode: (data) => {
      const name = data.toString('utf8');
      const parts = name.split('/');

      if (name.length > nameLength || parts.length - 1 > depth) {
        throw new UnsafeZipError('이름이 너무 길거나 폴더가 너무 깊은 zip 항목');
      }

      const parent = name.slice(0, name.lastIndexOf('/') + 1);

      // 처음 보는 폴더면 그 위의 폴더들까지 센다. 같은 폴더의 다른 항목은 다시 세지 않는다.
      if (parent && !seenFolders.has(parent)) {
        let folder = '';

        for (const part of parts.slice(0, -1)) {
          folder += `${part}/`;
          seenFolders.add(folder);
        }

        if (seenFolders.size > folders) {
          throw new UnsafeZipError('폴더가 너무 많은 zip');
        }
      }

      return name;
    },
  };

  const zip = new AdmZip(buffer, { decoder });

  // 아직 항목을 읽기 전이라 zip 끝에 적힌 개수가 나오고, adm-zip 은 그 개수만큼만 읽는다.
  if (zip.getEntryCount() > entries) {
    throw new UnsafeZipError('항목이 너무 많은 zip');
  }

  return zip;
}

/** zip 에서 정확히 이 이름을 가진 항목을 찾는다. 없으면 null. */
function findEntry(zip, name) {
  const entry = zip.getEntry(name);

  // getEntry 는 찾는 이름을 정리해서(a/../b → b) 찾는다. 돌려준 항목의 이름이 찾던 이름과 같을 때만 쓴다.
  return entry && entry.entryName === name ? entry : null;
}

/**
 * 압축하지 않은 항목인데 머리에 적힌 "풀린 크기"가 zip 에 든 크기와 다른지.
 * adm-zip 은 이런 항목을 꺼낼 때 적힌 크기와 상관없이 zip 에 든 바이트를 그대로 돌려준다.
 */
function liesAboutSize({ header }) {
  return header.method === ZIP_STORED && header.compressedSize !== header.size;
}

/**
 * zip 항목의 내용을 꺼낸다. 머리에 적힌 "풀린 크기"(entry.header.size)보다 큰 내용은 돌려주지 않는다.
 * 부르는 쪽이 그 크기를 먼저 확인하므로, 크기를 속인 항목이 확인한 것보다 많은 메모리를 쓰게 두면 안 된다.
 */
function extractEntry(entry) {
  if (liesAboutSize(entry)) {
    throw new UnsafeZipError('적힌 크기와 들어 있는 크기가 다른 zip 항목');
  }

  // 압축한 항목은 adm-zip 이 적힌 크기까지만 풀고, 더 나오면 던진다 (adm-zip 의 methods/inflater.js, maxOutputLength).
  return entry.getData();
}

/** zip 의 JSON 항목을 읽는다. 항목이 없거나, 머리에 적힌 크기가 maxBytes 보다 크거나, JSON 이 아니면 던진다. */
function readJsonEntry(zip, name, maxBytes) {
  const entry = findEntry(zip, name);

  if (!entry || entry.header.size > maxBytes) {
    throw new Error(`zip 에 ${name} 이 없거나 너무 크다`);
  }

  return JSON.parse(extractEntry(entry).toString('utf8'));
}

/**
 * profile.json 의 모드 목록을 검사해서 쓸 값만 골라 낸다. 목록에 그 밖의 값(받을 주소, zip 안의 경로 등)이 있어도 읽지 않는다.
 *
 * @returns {{kind: 'modrinth' | 'file', title: string, version: string, fileName: string, sha1: string, size: number}[]}
 */
function readMods(zip, list, limits) {
  // 해시와 파일 이름(소문자) → 그것을 먼저 쓴 모드의 파일 이름
  const hashes = new Map();
  const names = new Map();

  const mods = list.map((raw) => {
    if (!isPlainObject(raw) || !KINDS.includes(raw.kind) || typeof raw.sha1 !== 'string' || !SHA1_PATTERN.test(raw.sha1)) {
      throw badProfile(BAD_MOD_LIST);
    }

    if (!isAllowedFileName(raw.fileName)) {
      const name = shown(raw.fileName, MAX_FILE_NAME_LENGTH);
      throw badProfile(name ? `모드 묶음에 쓸 수 없는 모드 파일 이름이 있습니다: ${name}` : '모드 묶음에 쓸 수 없는 모드 파일 이름이 있습니다.');
    }

    if (!Number.isInteger(raw.size) || raw.size <= 0) {
      throw badProfile(`모드 묶음에 크기가 올바르지 않은 모드가 있습니다: ${raw.fileName}`);
    }

    if (raw.size > limits.jarBytes) {
      throw badProfile(`모드 묶음에 너무 큰 모드가 있습니다: ${raw.fileName}`);
    }

    const mod = { kind: raw.kind, title: shown(raw.title), version: text(raw.version), fileName: raw.fileName, sha1: raw.sha1.toLowerCase(), size: raw.size };
    const twin = hashes.get(mod.sha1) || names.get(mod.fileName.toLowerCase());

    if (twin) {
      throw badProfile(`모드 묶음에 같은 모드가 두 번 들어 있습니다: ${twin}, ${mod.fileName}`);
    }

    hashes.set(mod.sha1, mod.fileName);
    names.set(mod.fileName.toLowerCase(), mod.fileName);

    if (mod.kind === 'file') {
      // 파일째 넣은 모드는 항상 mods/<파일 이름> 에 있다. 내용은 적용할 때 꺼내고, 여기서는 머리에 적힌 크기만 본다.
      const entry = findEntry(zip, MODS_ENTRY_PREFIX + mod.fileName);

      if (!entry || entry.header.size !== mod.size) {
        throw badProfile(`모드 묶음에 모드 파일이 들어 있지 않거나 적힌 크기와 다릅니다: ${mod.fileName}`);
      }
    }

    return mod;
  });

  // 프로필 파일의 크기 한도는 압축된 크기만 막는다. 압축이 잘 되는 내용이면 30MB 짜리 프로필이 30GB 로 풀리므로 풀린 크기의 합도 본다.
  // 내보낼 때 같은 합을 지키므로 런처가 만든 프로필은 걸리지 않는다.
  const embeddedBytes = mods.reduce((sum, mod) => sum + (mod.kind === 'file' ? mod.size : 0), 0);

  if (embeddedBytes > limits.fileBytes) {
    throw badProfile('모드 묶음에 파일째 들어 있는 모드가 모두 합쳐 너무 큽니다.');
  }

  return mods;
}

/**
 * 프로필 파일의 내용을 검사한다. 요약을 보여 줄 때, 적용할 때, 내보내기 직전에 모두 이것으로 읽어서 같은 규칙이 적용되게 한다.
 * 규칙을 하나라도 어기면 BAD_PROFILE 로 거절한다.
 * zip 에서 읽는 항목은 profile.json, 파일째 넣은 모드의 mods/<파일 이름>, config/cafeteria.json 뿐이고 나머지는 풀지 않는다.
 *
 * @param {Buffer} buffer 프로필 파일의 내용
 * @param {typeof LIMITS} limits
 * @param {object} options
 * @param {string} options.minecraft 고른 프로필의 Minecraft 버전. 런처가 지원하는 버전이어야 한다 (파일의 버전과는 달라도 된다)
 * @returns {{fingerprint: string, name: string, createdWith: string, minecraft: string, settings: object | null, mods: object[], extractJar: (mod: object) => Buffer}}
 *   fingerprint: 파일 내용의 sha256, minecraft: 묶음을 만든 프로필의 Minecraft 버전, settings: 프로필에 든 Cafeteria 설정 (없으면 null),
 *   extractJar: 파일째 든 모드(kind 가 file)의 내용을 꺼낸다. 목록에 적힌 크기보다 크게 풀리는 항목이면 던진다.
 *   내용이 목록의 해시와 같은지는 부르는 쪽이 확인한다
 */
function parseProfile(buffer, limits, { minecraft } = {}) {
  entryFor(minecraft);
  let zip;
  let manifest;

  try {
    // 런처가 만든 프로필에는 profile.json, 설정, 파일째 넣은 모드만 들어 있다.
    zip = openZip(buffer, { entries: limits.mods + 2, depth: MAX_ENTRY_DEPTH, nameLength: limits.jarNameLength });
    manifest = readJsonEntry(zip, MANIFEST_ENTRY, limits.manifestBytes);
  } catch {
    throw badProfile(NOT_A_PROFILE);
  }

  if (!isPlainObject(manifest) || manifest.type !== FILE_TYPE) {
    throw badProfile(NOT_A_PROFILE);
  }

  if (manifest.format !== FILE_FORMAT) {
    throw badProfile('이 런처로는 읽을 수 없는 형식의 모드 묶음입니다. 런처를 최신 버전으로 업데이트한 뒤 다시 시도해 주세요.');
  }

  // 고른 프로필과 다른 버전용 묶음도 읽는다 (적용할 때 받는 버전의 파일로 바꿔 넣는다). 적힌 값은 화면에 나가므로 모양만 본다.
  if (typeof manifest.minecraft !== 'string' || !MINECRAFT_PATTERN.test(manifest.minecraft)) {
    throw badProfile('모드 묶음의 Minecraft 버전이 올바르지 않습니다.');
  }

  if (!Array.isArray(manifest.mods)) {
    throw badProfile(BAD_MOD_LIST);
  }

  if (manifest.mods.length > limits.mods) {
    throw badProfile(`모드 묶음에 모드가 너무 많습니다 (최대 ${limits.mods}개).`);
  }

  const mods = readMods(zip, manifest.mods, limits);
  let settings = null;

  if (manifest.hasSettings === true) {
    try {
      settings = validateClientSettings(readJsonEntry(zip, SETTINGS_ENTRY, limits.settingsBytes));
    } catch {
      throw badProfile('모드 묶음에 들어 있는 Cafeteria 설정이 올바르지 않습니다.');
    }
  }

  return {
    fingerprint: crypto.createHash('sha256').update(buffer).digest('hex'),
    name: profileName(manifest.name),
    createdWith: text(manifest.createdWith),
    minecraft: manifest.minecraft,
    settings,
    mods,
    extractJar: (mod) => extractEntry(findEntry(zip, MODS_ENTRY_PREFIX + mod.fileName)),
  };
}

/**
 * 프로필 파일을 읽어 검사한다 (parseProfile).
 *
 * @param {string} filePath
 * @param {typeof LIMITS} limits
 * @param {{minecraft: string}} options parseProfile 과 같다
 */
async function readProfile(filePath, limits, { minecraft } = {}) {
  entryFor(minecraft);
  let buffer;

  try {
    const info = await fsp.stat(filePath);

    // 폴더나 장치처럼 보통 파일이 아닌 것은 stat 의 크기를 믿을 수 없으므로 읽지 않는다.
    if (!info.isFile()) {
      throw badProfile(NOT_A_PROFILE);
    }

    // 통째로 메모리에 올리기 전에 크기부터 본다.
    if (info.size > limits.fileBytes) {
      throw badProfile('모드 묶음 파일이 너무 큽니다.');
    }

    buffer = await fsp.readFile(filePath);

    // 크기를 본 뒤에 파일이 커졌을 수 있다.
    if (buffer.length > limits.fileBytes) {
      throw badProfile('모드 묶음 파일이 너무 큽니다.');
    }
  } catch (error) {
    throw error instanceof LauncherError ? error : badProfile('모드 묶음 파일을 읽지 못했습니다.', { cause: error.code });
  }

  // 한 번 읽은 그 내용으로 지문도 구하고 zip 도 연다. 파일을 다시 읽으면 그 사이에 바뀔 수 있다.
  return parseProfile(buffer, limits, { minecraft });
}

/**
 * 프로필로 들어온 jar(파일째 든 것, 사이트에서 받은 것)의 모드 id 를 읽는다. mods.js 의 readMetadata 와 같은 값을 돌려주지만
 * 한도부터 본다: readMetadata 는 jar 를 그대로 adm-zip 에 넘기므로, 작게 꾸민 jar 하나로 런처가 멈추거나 죽는다 (openZip 의 설명).
 *
 * 한도 안인데 읽지 못하는 jar(같은 이름의 항목이 둘, 틀린 CRC, JSON 이 아닌 fabric.mod.json 등)는 거절하지 않고, 런처의 모드 목록과 똑같이
 * 모드 id 가 없는 것으로 본다. 그런 jar 가운데에는 게임(Java)이 읽어 내는 것도 있어서 쓰면 안 되는 모드 id 검사를 빠져나갈 수 있다. 알고 둔 한계다:
 * 그 검사는 손으로 고친 프로필과 실수를 막는 것이지 일부러 꾸민 jar 를 막는 것이 아니다. 프로필에 든 jar 는 어차피 실행되는 코드이고,
 * 런처와 Java 가 zip 을 다르게 읽는 틈을 전부 막을 수는 없으며, 같은 이름의 항목이 둘인 jar 는 멀쩡한 모드에도 있다.
 *
 * @param {Buffer} data jar 의 내용
 * @param {typeof LIMITS} limits
 * @returns {string | undefined} fabric.mod.json 의 id. Fabric 모드가 아니거나 읽을 수 없는 파일이면 undefined
 * @throws {UnsafeZipError} 한도를 넘는 jar. 이런 jar 는 mods 폴더에 넣지 않는다 (넣으면 모드 목록이 그것을 한도 없이 연다)
 */
function readJarModId(data, limits) {
  try {
    const zip = openZip(data, { entries: limits.jarEntries, depth: limits.jarDepth, nameLength: limits.jarNameLength, folders: limits.jarFolders });

    // 모드 목록은 fabric.mod.json 말고도 그것이 가리키는 아이콘을 꺼낸다. 어느 항목이든 크기를 속였으면 받지 않는다.
    if (zip.getEntries().some(liesAboutSize)) {
      throw new UnsafeZipError('적힌 크기와 들어 있는 크기가 다른 항목이 있는 jar');
    }

    // readMetadata 와 같은 방법으로 찾는다. 같은 항목을 보고 있어야 여기서 본 크기가 의미가 있다.
    const entry = zip.getEntry('fabric.mod.json');

    if (!entry) {
      return undefined;
    }

    if (entry.header.size > limits.jarMetadataBytes) {
      throw new UnsafeZipError('fabric.mod.json 이 너무 큰 jar');
    }

    const { id } = JSON.parse(extractEntry(entry).toString('utf8'));
    return typeof id === 'string' ? id : undefined;
  } catch (error) {
    if (error instanceof UnsafeZipError) {
      throw error;
    }

    // zip 이 아니거나 읽지 못하는 jar. readMetadata 도 이런 파일을 모드 id 가 없는 것으로 본다.
    return undefined;
  }
}

/** 게임과 로더 자신이 쓰는 모드 id. 이 id 를 가진 jar 는 프로필로 들여오지 않는다. */
const RESERVED_MOD_IDS = ['minecraft', 'java', 'fabricloader'];
/**
 * 모드 묶음의 jar 가 가지면 안 되는 모드 id: 런처가 관리하는 모드, Cafeteria 에 내장된 기능과 겹치는 모드, 게임과 로더.
 * Cafeteria 모드가 없는 프로필(cafeteria 가 false)에서는 내장 기능과 겹치는 모드를 쓸 수 있으므로 그 목록만 뺀다. 나머지는 언제나 막는다.
 */
function forbiddenModIds(cafeteria) {
  return [...BUILTIN_MOD_IDS, ...(cafeteria ? SUPERSEDED_MOD_IDS : []), ...RESERVED_MOD_IDS];
}

module.exports = { PROFILE_EXTENSION, LIMITS, RESERVED_MOD_IDS, forbiddenModIds, packProfile, parseProfile, readProfile, readJarModId };
