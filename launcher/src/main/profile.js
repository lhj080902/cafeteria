'use strict';

const crypto = require('node:crypto');
const fsp = require('node:fs/promises');
const path = require('node:path');
const { applyClientSettings, validateClientSettings, withoutPersonalValues } = require('./client-settings');
const { BUILTIN_MOD_IDS, DOWNLOAD_HOSTS } = require('./constants');
const { IN_USE_CODES, LauncherError } = require('./errors');
const { exists, writeFileAtomic } = require('./fs-util');
const http = require('./http');
const { describeTarget, stageForVersion, transferNotice } = require('./mod-transfer');
const { baseName, performanceOf, sha1OfFile } = require('./mods');
const { files: PERFORMANCE_FILES } = require('./performance-mods.json');
const { LIMITS, PROFILE_EXTENSION, RESERVED_MOD_IDS, forbiddenModIds, packProfile, parseProfile, readProfile, readJarModId } = require('./profile-file');
const { entryFor } = require('./versions');

/*
 * 모드 프로필: 켜 둔 모드 구성(원하면 게임 안 Cafeteria 설정도)을 파일 하나로 내보내고, 그렇게 받은 파일을 게임 폴더에 적용한다.
 * 파일의 형식과 받은 파일을 검사하는 규칙은 profile-file.js 에 있다.
 *
 * 프로필 파일은 모르는 사람이 만든 것일 수 있다. 적용할 때는 필요한 것을 전부 준비한 뒤에만 mods 폴더를 바꾸고,
 * 바꾸는 도중에 실패하면 그때까지 바꾼 것을 되돌린다.
 */

/** 프로필의 jar 를 쓸 수 없는 이유. 내보내기가 안내문에 넣는다 (적용할 때는 파일 이름만 알린다). */
const JAR_PROBLEMS = {
  unsafe: '안에 든 파일이나 폴더가 너무 많거나 깊어서 모드팩으로 나눌 수 없는 모드가 있습니다',
  forbiddenModId: 'Cafeteria, 게임, Fabric 로더와 모드 id 가 같아서 모드팩에 포함할 수 없는 모드가 있습니다',
  sameModId: '모드 id 가 같은 모드가 둘 이상 있습니다',
};

/** 적용하는 동안 mods 폴더 안에 만드는 임시 폴더의 이름 앞부분. jar 파일이 아니라서 런처도 게임도 모드로 읽지 않는다. */
const TEMPORARY_PREFIX = '.cafeteria-profile-tmp-';
/** 임시 폴더 안에서, 새 파일에 자리를 내준 예전 파일을 옮겨 두는 폴더. */
const REPLACED_DIRECTORY = 'replaced';
/** 진행률에서 모드를 준비하는 단계가 차지하는 몫. 나머지는 mods 폴더를 바꾸는 단계다. */
const PREPARE_SHARE = 0.9;

function lookupFailed(error) {
  return new LauncherError('PROFILE_LOOKUP_FAILED', 'Modrinth 에서 모드 정보를 확인하지 못했습니다. 인터넷 연결을 확인하고 다시 시도해 주세요.', {
    cause: error.code,
  });
}

function exportInvalid(reason) {
  return new LauncherError('PROFILE_EXPORT_INVALID', `지금 모드 구성으로는 모드팩을 만들 수 없습니다. ${reason}`);
}

/** 준비하지 못한 모드가 있어서 mods 폴더를 하나도 바꾸지 않았을 때. names: 그 모드들 */
function modsUnavailable(names) {
  return new LauncherError('PROFILE_MODS_UNAVAILABLE', `모드팩의 모드 일부를 준비하지 못해 아무것도 바꾸지 않았습니다:\n${names.join('\n')}`);
}

function sha1OfBuffer(data) {
  return crypto.createHash('sha1').update(data).digest('hex');
}

/** Windows 에서는 대소문자만 다른 이름도 같은 파일이다. */
function sameName(first, second) {
  return first.toLowerCase() === second.toLowerCase();
}

/**
 * identifyFiles 의 답에서 이 해시를 가진 파일을 찾는다. Modrinth 의 버전 하나에는 파일이 여럿 있을 수 있다.
 *
 * @returns {{version: object, file: object} | null}
 */
function findModrinthFile(identified, sha1) {
  const version = identified ? identified[sha1] : null;
  const files = version && Array.isArray(version.files) ? version.files : [];
  const file = files.find((candidate) => candidate && candidate.hashes && candidate.hashes.sha1 === sha1);

  return file ? { version, file } : null;
}

/** 프로필에 넣을 Cafeteria 설정 파일의 내용 (사람마다 다른 값은 뺀다). 파일이 없거나, 너무 크거나, 설정처럼 생기지 않았으면 null (프로필은 설정 없이 만든다). */
async function readSettingsToExport(gameDir, limits) {
  try {
    const text = await fsp.readFile(path.join(gameDir, 'config', 'cafeteria.json'), 'utf8');
    const data = Buffer.from(JSON.stringify(withoutPersonalValues(validateClientSettings(JSON.parse(text))), null, 2));
    // 받는 쪽이 읽지 않을 크기면 넣지 않는다.
    return data.length <= limits.settingsBytes ? data : null;
  } catch {
    return null;
  }
}

/**
 * 내보낼 jar 마다(파일째 넣는 것, 해시만 적는 사이트 모드 모두) 받는 쪽이 적용할 때 하는 검사를 똑같이 한다:
 * 열어도 안전한 한도(readJarModId), 쓰면 안 되는 모드 id 와 같은 모드 id 가 둘(rejectForbiddenMods).
 * 걸리는 jar 가 있으면 던진다. 받는 사람 누구도 적용하지 못할 프로필을 만들지 않으려는 것이다.
 *
 * @param {{fileName: string, file: string, data?: Buffer}[]} mods data 가 없는 모드(사이트 모드)는 file 을 읽어서 본다.
 *   크기가 limits.jarBytes 이하인 것은 부르는 쪽이 먼저 확인한다
 */
async function checkJarsToExport(mods, limits, cafeteria) {
  const items = [];

  for (const mod of mods) {
    const item = { mod };
    const data = mod.data || (await fsp.readFile(mod.file));

    try {
      item.modId = readJarModId(data, limits);
    } catch {
      reject(item, JAR_PROBLEMS.unsafe);
    }

    items.push(item);
  }

  rejectForbiddenMods(items, cafeteria);
  const [first] = items.filter((item) => item.unavailable);

  if (first) {
    // 한 번에 한 가지 이유를, 그 이유에 걸린 파일 모두와 함께 알린다.
    const fileNames = items.filter((item) => item.problem === first.problem).map((item) => item.mod.fileName);
    throw exportInvalid(`${first.problem}: ${fileNames.join(', ')}`);
  }
}

/**
 * 켜 둔 모드 구성을 프로필 파일로 내보낸다. 기본 모드와 성능 모드(받는 쪽에도 런처가 넣는다), Cafeteria 에 내장돼 따로 쓰면 안 되는 모드는 켜져 있어도 넣지 않는다.
 * Modrinth 에 있는 모드는 해시만 적고, 나머지는 jar 를 파일째 넣는다.
 *
 * @param {object} options
 * @param {import('./mods').ModManager} options.modManager
 * @param {string} options.gameDir Cafeteria 게임 폴더
 * @param {string} options.filePath 내보낼 파일
 * @param {string} [options.name] 프로필 이름
 * @param {boolean} [options.includeSettings] 게임 안 Cafeteria 설정도 넣을지
 * @param {string} options.appVersion 런처 버전
 * @param {string} options.minecraft 고른 프로필의 Minecraft 버전. 묶음에 적힌다
 * @param {boolean} [options.cafeteria] 고른 프로필에 Cafeteria 모드가 있는지 (기본 true). false 면 Cafeteria 에 내장된 기능과 겹치는 모드도 넣을 수 있다
 * @param {(hashes: string[]) => Promise<Record<string, object>>} options.identifyFiles sources/modrinth.js 의 identifyFiles
 * @param {typeof LIMITS} [options.limits]
 * @returns {Promise<{mods: number, embedded: string[], hasSettings: boolean}>} embedded: 파일째 넣은 모드의 파일 이름
 */
async function exportProfile({ modManager, gameDir, filePath, name, includeSettings, appVersion, identifyFiles, minecraft, cafeteria = true, limits = LIMITS }) {
  entryFor(minecraft);
  const tooLarge = () => new LauncherError('PROFILE_TOO_LARGE', '모드팩 파일이 너무 큽니다. 파일이 포함되는 모드를 줄여 주세요.');
  const targets = (await modManager.list()).filter((mod) => mod.enabled && !mod.builtin && !mod.superseded && !mod.performance);

  // 받는 쪽이 읽지 않을 만큼 많으면, 하나씩 해시를 구하고 읽어 넣기 전에 알린다.
  if (targets.length > limits.mods) {
    throw exportInvalid(`켜 둔 모드가 너무 많습니다 (최대 ${limits.mods}개).`);
  }

  const mods = [];

  for (const mod of targets) {
    const file = path.join(modManager.modsDir, mod.fileName);
    mods.push({ kind: 'modrinth', title: mod.name, version: mod.version || '', fileName: mod.fileName, sha1: await sha1OfFile(file), size: mod.size, file });
  }

  let identified;

  try {
    identified = await identifyFiles(mods.map((mod) => mod.sha1));
  } catch (error) {
    throw lookupFailed(error);
  }

  // Modrinth 에 없는 모드는 파일째 넣는다. 읽기 전에 크기부터 본다: 모드가 많은 폴더에서 다 읽고 나서야 넘친 것을 알면 늦다.
  const embedded = mods.filter((mod) => !findModrinthFile(identified, mod.sha1));
  const oversized = embedded.find((mod) => mod.size > limits.jarBytes);

  if (oversized) {
    throw new LauncherError('PROFILE_TOO_LARGE', `모드팩에 포함하기에는 너무 큰 모드 파일이 있습니다: ${oversized.fileName}`);
  }

  if (embedded.reduce((sum, mod) => sum + mod.size, 0) > limits.fileBytes) {
    throw tooLarge();
  }

  for (const mod of embedded) {
    const data = await fsp.readFile(mod.file);
    // 실제로 넣는 내용의 해시와 크기를 적는다. 해시를 구한 뒤에 파일이 바뀌었더라도 프로필 안에서는 서로 맞는다.
    Object.assign(mod, { kind: 'file', sha1: sha1OfBuffer(data), size: data.length, data });
  }

  const settings = includeSettings ? await readSettingsToExport(gameDir, limits) : null;
  const content = packProfile({ name, createdWith: appVersion, mods: mods.map(({ file, ...mod }) => mod), settings, minecraft });

  if (content.length > limits.fileBytes) {
    throw tooLarge();
  }

  try {
    // 받는 사람이 읽지 못할 프로필을 내보내지 않도록, 받는 쪽과 같은 규칙으로 한 번 읽어 본다.
    parseProfile(content, limits, { minecraft });
  } catch (error) {
    throw error.code === 'BAD_PROFILE' ? exportInvalid(error.message) : error;
  }

  // 받는 쪽은 사이트에서 받을 크기의 합이 한도를 넘으면 적용하지 않는다. 받는 쪽이 받을 양은 여기 적는 사이트 모드의 합을 넘지 않는다.
  // 파일째 넣는 모드는 세지 않는다 (그쪽은 위에서 fileBytes 로 봤다).
  if (mods.reduce((sum, mod) => sum + (mod.kind === 'modrinth' ? mod.size : 0), 0) > limits.downloadBytes) {
    throw exportInvalid('사이트에서 받을 모드의 크기 합이 너무 큽니다.');
  }

  // 읽기 규칙을 지킨 프로필이어도 받는 쪽은 jar 를 하나씩 열어 본다. 모드마다 크기가 한도 안인 것은 위에서 확인됐다.
  await checkJarsToExport(mods, limits, cafeteria);

  try {
    // 임시 이름으로 쓴 뒤 이름을 바꾸므로, 쓰다 실패한 반쪽 파일이 남지 않는다.
    await writeFileAtomic(filePath, content);
  } catch (error) {
    throw new LauncherError('PROFILE_EXPORT_FAILED', '모드팩 파일을 저장하지 못했습니다. 다른 위치를 선택해 주세요.', { cause: error.code });
  }

  return {
    mods: mods.length,
    embedded: mods.filter((mod) => mod.kind === 'file').map((mod) => mod.fileName),
    hasSettings: settings !== null,
  };
}

/**
 * 프로필 파일에 무엇이 들어 있는지 알려 준다 (적용하기 전에 사용자에게 보여 줄 요약). 아무것도 바꾸지 않는다.
 *
 * @param {object} options
 * @param {string} options.filePath
 * @param {import('./mods').ModManager} options.modManager
 * @param {string} options.minecraft 고른 프로필의 Minecraft 버전
 * @param {typeof LIMITS} [options.limits]
 * @returns {Promise<{name: string, createdWith: string, hasSettings: boolean, fingerprint: string, minecraft: string, crossVersion: boolean, mods: {title: string, version: string, fileName: string, kind: 'modrinth' | 'file', size: number, present: boolean}[]}>}
 *   fingerprint: 파일 내용의 sha256. applyProfile 에 넘기면 요약을 본 뒤에 파일이 바뀌지 않았는지 확인한다.
 *   minecraft: 묶음을 만든 프로필의 Minecraft 버전, crossVersion: 그 버전이 고른 프로필의 버전과 다른지.
 *   present: 같은 내용의 파일이 mods 폴더에 이미 있는지 (꺼져 있어도 있는 것이다)
 */
async function inspectProfile({ filePath, modManager, minecraft, limits = LIMITS }) {
  const profile = await readProfile(filePath, limits, { minecraft });
  const presentHashes = new Set();

  for (const fileName of await modManager.fileNames()) {
    presentHashes.add(await sha1OfFile(path.join(modManager.modsDir, fileName)));
  }

  return {
    name: profile.name,
    createdWith: profile.createdWith,
    hasSettings: profile.settings !== null,
    fingerprint: profile.fingerprint,
    minecraft: profile.minecraft,
    crossVersion: profile.minecraft !== minecraft,
    mods: profile.mods.map(({ title, version, fileName, kind, size, sha1 }) => ({ title, version, fileName, kind, size, present: presentHashes.has(sha1) })),
  };
}

/** mods 폴더에 지금 있는 모드 파일들 (켜진 것, 꺼진 것 모두). */
async function scanMods(modManager) {
  const index = await modManager.readIndex();
  const files = [];

  for (const fileName of await modManager.fileNames()) {
    const file = path.join(modManager.modsDir, fileName);

    files.push({
      fileName,
      enabled: baseName(fileName) === fileName,
      sha1: await sha1OfFile(file),
      modId: await modManager.modIdOf(file),
      performance: performanceOf(index.files[baseName(fileName)]),
    });
  }

  return files;
}

/**
 * mods 폴더에 없는 모드를 임시 폴더에 준비하고(item.staged) 그 jar 의 모드 id 를 읽는다(item.modId).
 * 준비하지 못한 모드에는 item.unavailable 을 표시하고 나머지를 계속 준비해서, 안 되는 것을 한 번에 알려 줄 수 있게 한다.
 * 준비한 jar 는 남이 만든 것이므로 modManager.readMetadata 에 넘기지 않고, 한도를 보는 readJarModId 로만 연다.
 * 사이트에서 받을 크기의 합이 limits.downloadBytes 를 넘으면 하나도 받지 않고 던진다.
 */
async function stageMissingMods({ profile, items, temporary, identifyFiles, download, limits, report }) {
  const missing = items.filter((item) => !item.present);
  const remote = missing.filter((item) => item.mod.kind === 'modrinth');
  let identified = {};

  if (remote.length > 0) {
    try {
      identified = await identifyFiles(remote.map((item) => item.mod.sha1));
    } catch (error) {
      throw lookupFailed(error);
    }
  }

  // 하나씩은 한도 안이어도 300개면 수십 GB 가 된다. 받기 전에 Modrinth 가 알려 준 크기를 더해 본다.
  // 모드 하나의 한도보다 크다는 파일은 아래에서 받지 않으므로 세지 않고, 크기를 알려 주지 않은 파일은 세지 못한다.
  const downloadBytes = remote.reduce((sum, item) => {
    const found = findModrinthFile(identified, item.mod.sha1);
    return sum + (found && found.file.size <= limits.jarBytes ? found.file.size : 0);
  }, 0);

  if (downloadBytes > limits.downloadBytes) {
    throw new LauncherError('PROFILE_TOO_LARGE', '모드팩이 받으려는 모드가 너무 큽니다. 적용하지 않았습니다.');
  }

  for (const [index, item] of missing.entries()) {
    const { mod } = item;
    const staged = path.join(temporary, mod.fileName);
    const progress = (part) => report(`${mod.title || mod.fileName} 준비하는 중...`, ((index + Math.min(part, 1)) / missing.length) * PREPARE_SHARE);
    progress(0);

    try {
      // 파일 시스템이 앞서 준비한 파일과 같은 이름으로 보는 이름이면, 쓰는 순간 그 파일을 덮어쓰게 된다.
      if (await exists(staged)) {
        throw new Error('앞서 준비한 파일과 자리가 겹친다');
      }

      let data;

      if (mod.kind === 'modrinth') {
        const found = findModrinthFile(identified, mod.sha1);

        if (!found) {
          throw new Error('Modrinth 에 그 파일이 없다');
        }

        // Modrinth 가 알려 준 크기가 한도를 넘으면 받지 않는다. 크기를 알려 주지 않았으면 받은 뒤에 본다.
        if (found.file.size > limits.jarBytes) {
          throw new Error('Modrinth 가 알려 준 크기가 너무 크다');
        }

        // 받을 주소는 Modrinth 가 알려 준 것만 쓴다. 허용된 호스트인지와 해시는 download 가 확인한다.
        await download(found.file.url, staged, {
          allowedHosts: DOWNLOAD_HOSTS,
          hashes: { sha1: mod.sha1, sha512: found.file.hashes.sha512 },
          onProgress: (received, total) => progress(total > 0 ? received / total : 0),
        });
        item.version = found.version;

        // 열어 보려면 통째로 읽어야 한다. 읽기 전에 실제 크기를 본다.
        if ((await fsp.stat(staged)).size > limits.jarBytes) {
          throw new Error('받은 파일이 너무 크다');
        }

        data = await fsp.readFile(staged);
      } else {
        data = profile.extractJar(mod);

        if (data.length !== mod.size || sha1OfBuffer(data) !== mod.sha1) {
          throw new Error('프로필에 든 파일이 목록에 적힌 것과 다르다');
        }

        await fsp.writeFile(staged, data);
      }

      // 열기에 안전하지 않은 jar 면 여기서 던진다.
      item.modId = readJarModId(data, limits);
      item.staged = staged;
    } catch {
      item.unavailable = true;
    }
  }
}

/** 파일째 든 모드의 모드 id. 꺼내지 못하거나 읽지 못하면 undefined (그 모드는 모드 id 로 찾지 않는다). */
function embeddedModId(profile, mod, limits) {
  try {
    return readJarModId(profile.extractJar(mod), limits);
  } catch {
    return undefined;
  }
}

/**
 * 다른 Minecraft 버전용 묶음의 모드를 받는 버전에 맞춰 임시 폴더에 준비한다 (mod-transfer.js 의 stageForVersion, 한도 limits).
 * 사이트 모드는 받는 버전의 Modrinth 파일로 받고(필요한 모드도 함께), 받는 쪽에 같은 모드가 있으면 받지 않고 그 파일을 쓴다
 * (꺼져 있으면 planPlacements 가 켠다). 파일째 든 모드는 다른 버전에서 쓸 수 있는지 알 수 없어 넣지 않고, 받는 쪽에 같은 모드
 * (같은 파일이나 같은 모드 id)가 있을 때만 그 파일을 쓴다.
 * 받는 버전에 맞는 파일이 없는 모드(noVersion)와 사이트에 없는 모드(failed)는 건너뛰고 알린다.
 * 받은 파일에 문제가 있는 모드(bad-file)가 하나라도 있으면 아무것도 바꾸지 않도록 던진다.
 *
 * @returns {Promise<{items: object[], noVersion: string[], failed: {title: string, reason: string}[], keepHashes: Set<string>}>}
 *   items: applyProfile 의 items 와 같은 모양 (받은 파일은 item.mod 가 받는 버전의 파일이고 item.record 에 출처 기록이 있다).
 *   keepHashes: 묶음에 없는 모드를 끌 때 끄지 않을 받는 쪽 파일 — 묶음의 모드와 같은 모드(넣지 못한 것 포함)와 받은 모드가 필요로 하는 모드
 */
async function stageOtherVersion({ profile, existing, modManager, temporary, minecraft, cafeteria, modrinth, download, limits, report }) {
  const site = profile.mods.filter((mod) => mod.kind === 'modrinth');
  const embedded = profile.mods.filter((mod) => mod.kind === 'file');
  const titleOf = (mod) => mod.title || mod.fileName;
  // Modrinth 가 알려 준 답을 모아 둔다 (넣지 못한 사이트 모드의 프로젝트를 알아야 한다).
  const known = {};
  const identifyFiles = async (hashes) => {
    const answer = await modrinth.identifyFiles(hashes);
    Object.assign(known, answer);
    return answer;
  };
  const target = await describeTarget(modManager, true, { identifyFiles });
  // 준비하면서 쓴 받는 쪽 파일: 있던 같은 모드와, 받은 모드가 필요로 해서 받지 않은 모드.
  const used = new Set();
  const present = {
    find: (query) => {
      const file = target.find(query);

      if (file) {
        used.add(file.sha1);
      }

      return file;
    },
  };

  const result = await stageForVersion({
    wanted: site.map((mod) => ({ key: mod.fileName, sha1: mod.sha1, title: titleOf(mod), enabled: true })),
    minecraft,
    present,
    temporary,
    cafeteria,
    modrinth: { ...modrinth, identifyFiles },
    download,
    limits,
    report: (message, fraction) => report(message, fraction * PREPARE_SHARE),
  });
  const broken = result.failed.filter((entry) => entry.reason === 'bad-file');

  if (broken.length > 0) {
    throw modsUnavailable(broken.map((entry) => entry.title));
  }

  const items = [];
  // 받는 쪽에 있는 같은 모드의 파일 found 를 묶음의 모드 mod 로 쓴다.
  const usePresent = (mod, found) => {
    // planPlacements 와 swapMods 는 existing 의 항목으로 파일을 가리킨다. mods 폴더를 읽은 뒤에 생긴 파일이면 아무것도 바꾸지 않는다.
    const file = existing.find((candidate) => candidate.fileName === found.fileName);

    if (!file) {
      items.push({ mod, present: null, unavailable: true });
    } else if (!items.some((item) => item.present === file)) {
      // 묶음의 모드 여럿이 받는 쪽의 같은 파일로 이어지면 그 파일을 한 번만 센다.
      items.push({ mod, present: file, modId: file.modId });
    }
  };

  for (const { key, existing: found } of result.present) {
    // existing 이 null 이면 이 묶음의 다른 모드가 받은 파일이 대신한다.
    if (!found) {
      continue;
    }

    usePresent(site.find((candidate) => candidate.fileName === key), found);
  }

  for (const staged of result.staged) {
    items.push({
      mod: { title: staged.title, fileName: staged.fileName, sha1: staged.sha1, kind: 'modrinth' },
      present: null,
      staged: staged.file,
      modId: staged.modId,
      record: staged.record,
    });
  }

  const keepHashes = new Set(used);
  // 받는 쪽에 query 와 같은 모드가 있으면 그 파일을 끄지 않을 것으로 적고 돌려준다.
  const keep = (query) => {
    const file = target.find(query);

    if (file) {
      keepHashes.add(file.sha1);
    }

    return file;
  };

  // 넣었든 못 넣었든 묶음의 모드와 같은 모드는 묶음에 있는 것으로 친다: 사이트 모드는 같은 파일이나 같은 Modrinth 프로젝트,
  // 파일째 든 모드는 같은 파일이나 같은 모드 id.
  for (const mod of site) {
    keep({ sha1: mod.sha1, projectId: known[mod.sha1] ? known[mod.sha1].project_id : undefined });
  }

  // 파일째 든 모드는 받는 쪽에 같은 모드가 있으면 사이트 모드처럼 그 파일을 쓰고(꺼져 있으면 planPlacements 가 켠다),
  // 없으면 사이트에 없는 모드로 알린다.
  const notOnSite = [];

  for (const mod of embedded) {
    const found = keep({ sha1: mod.sha1, modId: embeddedModId(profile, mod, limits) });

    if (found) {
      usePresent(mod, found);
    } else {
      notOnSite.push({ title: titleOf(mod), reason: 'not-on-site' });
    }
  }

  return {
    items,
    noVersion: result.noVersion,
    failed: [...result.failed, ...notOnSite],
    keepHashes,
  };
}

/** 프로필의 jar 를 쓸 수 없는 것으로 표시한다. 이유는 처음 걸린 것을 남긴다. */
function reject(item, problem) {
  item.unavailable = true;
  item.problem = item.problem || problem;
}

/** 게임에 넣으면 안 되는 구성을 찾아 unavailable 로 표시한다: 쓰면 안 되는 모드 id, 프로필 안에서 서로 같은 모드 id. */
function rejectForbiddenMods(items, cafeteria) {
  const forbidden = forbiddenModIds(cafeteria);
  const byModId = new Map();

  for (const item of items) {
    // 모드 id 가 없는 jar(Fabric 모드가 아닌 파일)는 서로 겹칠 일이 없다.
    if (item.unavailable || !item.modId) {
      continue;
    }

    if (forbidden.includes(item.modId)) {
      reject(item, JAR_PROBLEMS.forbiddenModId);
    }

    byModId.set(item.modId, [...(byModId.get(item.modId) || []), item]);
  }

  for (const group of byModId.values()) {
    // 같은 모드가 둘이면 게임이 켜지지 않는다. 어느 쪽을 쓸지 런처가 고르지 않는다.
    if (group.length > 1) {
      for (const item of group) {
        reject(item, JAR_PROBLEMS.sameModId);
      }
    }
  }
}

/**
 * 프로필의 jar 가 놓일 이름(item.target)과, 그 jar 에 자리를 내줘야 하는 기존 파일(item.displaced)을 정한다.
 * 내주면 안 되는 파일(기본 모드, 프로필이 그대로 쓰는 다른 파일)이나 mods 폴더 목록에 없는 무언가가 그 자리에 있으면
 * unavailable 로 표시한다. 아직 아무것도 옮기지 않는다.
 */
async function planPlacements(items, existing, modsDir) {
  const kept = new Set(items.map((item) => item.present).filter(Boolean));

  for (const item of items) {
    if (item.unavailable) {
      continue;
    }

    if (item.present) {
      // 이미 있는 파일은 이름을 그대로 두고, 꺼져 있으면 켠 이름으로 바꾼다. 그 이름을 쓰고 있는 다른 파일만 비킨다.
      item.target = baseName(item.present.fileName);
      item.displaced = item.present.enabled ? [] : existing.filter((file) => sameName(file.fileName, item.target));
    } else {
      // 새로 넣는 파일: 같은 모드의 다른 파일(예전 버전)과 이름이 같은 파일이 비킨다. 켜진 것, 꺼진 것 모두.
      item.target = item.mod.fileName;
      item.displaced = existing.filter((file) => sameName(baseName(file.fileName), item.target) || (item.modId && file.modId === item.modId));
    }

    const forbidden = item.displaced.some((file) => kept.has(file) || BUILTIN_MOD_IDS.includes(file.modId));
    // 폴더, 또는 Windows 의 짧은 이름(ABCDEF~1.JAR)으로 가리킨 다른 파일처럼 목록에서는 찾지 못했는데 그 자리에 있는 것.
    // 그대로 옮기면 그것을 덮어쓰고, 덮어쓴 것은 되돌릴 수 없다.
    const unknown = !existing.some((file) => sameName(file.fileName, item.target)) && (await exists(path.join(modsDir, item.target)));

    if (forbidden || unknown) {
      item.unavailable = true;
    }
  }
}

/**
 * mods 폴더에서 파일을 옮긴 일을 차례로 적어 둔다. 하나라도 실패하면 적어 둔 것을 거꾸로 되돌릴 수 있다.
 * 옮기는 것은 모두 rename 이고 지우는 일은 없다.
 */
function createJournal(rename) {
  const moves = [];

  return {
    async move(from, to) {
      // rename 은 그 자리에 있던 파일을 말없이 덮어쓰고, 덮어쓴 파일은 되돌릴 수 없다. 빈 자리로만 옮긴다.
      if (await exists(to)) {
        throw new LauncherError('PROFILE_TARGET_EXISTS', `mods 폴더에 같은 이름의 파일이나 폴더가 있어서 모드 파일을 바꾸지 못했습니다: ${path.basename(to)}`);
      }

      await rename(from, to);
      moves.push({ from, to });
    },

    async rollback() {
      while (moves.length > 0) {
        const { from, to } = moves[moves.length - 1];
        await rename(to, from);
        moves.pop();
      }
    },
  };
}

/**
 * 준비한 것으로 mods 폴더를 바꾼다. 옮기는 일은 모두 journal 을 거친다.
 *   a. 새 jar 를 넣는다 (자리를 내준 파일은 임시 폴더의 replaced 로).
 *   b. 이미 있는 프로필 모드 가운데 꺼져 있던 것을 켜고, 그 모드와 모드 id 가 같은 다른 켜진 파일을 끈다.
 *   c. disableOthers 면 프로필에 없는 모드를 끈다. keepHashes 에 든 파일은 프로필에 있는 것으로 친다.
 *
 * @returns {Promise<{installed: string[], replaced: {old: string, new: string}[], disabled: string[]}>}
 */
async function swapMods({ items, existing, modsDir, temporary, minecraft, disableOthers, keepHashes = new Set(), journal }) {
  const changes = { installed: [], replaced: [], disabled: [] };
  const profileHashes = new Set(items.map((item) => item.mod.sha1));
  // 원래 자리를 떠난 기존 파일 (치워 둔 것, 이름을 바꾼 것)
  const moved = new Set();
  const aside = (file) => path.join(temporary, REPLACED_DIRECTORY, file.fileName);

  async function displace(file, newName) {
    if (moved.has(file)) {
      return;
    }

    await journal.move(path.join(modsDir, file.fileName), aside(file));
    moved.add(file);
    changes.replaced.push({ old: file.fileName, new: newName });
  }

  /** 켜져 있던 파일을 끈 이름으로 옮긴다. from 은 그 파일이 지금 있는 곳. */
  async function disable(file, from = path.join(modsDir, file.fileName)) {
    const target = `${file.fileName}.disabled`;
    // 예전에 꺼 둔 같은 이름의 파일이 있으면 그 파일이 자리를 내준다 (런처에서 모드를 끌 때와 같다).
    const occupant = existing.find((other) => !moved.has(other) && sameName(other.fileName, target));

    if (occupant) {
      await displace(occupant, target);
    }

    await journal.move(from, path.join(modsDir, target));
    moved.add(file);
    changes.disabled.push(file.fileName);
  }

  for (const item of items.filter((candidate) => candidate.staged)) {
    for (const file of item.displaced) {
      await displace(file, item.target);
    }

    await journal.move(item.staged, path.join(modsDir, item.target));
    changes.installed.push(item.target);
  }

  // 이미 있는 프로필 모드와 겹치는 다른 켜진 파일: 모드 id 가 같은 파일(같은 모드의 다른 버전)과, 내용이 똑같은 두 번째 파일.
  // 한 모드에 켜진 파일이 둘이면 게임이 어느 쪽을 쓸지 알 수 없으므로 프로필이 쓰는 파일 하나만 남긴다.
  // 지우지 않고 끈다 (disableOthers 와 상관없이).
  const kept = new Set(items.map((item) => item.present).filter(Boolean));
  const presentModIds = new Set(items.filter((item) => item.present).map((item) => item.modId).filter(Boolean));
  const rivals = existing.filter(
    (file) => file.enabled && !moved.has(file) && !kept.has(file) && (profileHashes.has(file.sha1) || presentModIds.has(file.modId)),
  );
  // 끌 파일이 프로필 모드를 켤 이름을 쓰고 있으면 임시 폴더에 잠깐 두었다가, 그 모드를 켠 뒤에 끈 이름으로 돌려놓는다.
  const parked = new Map();

  for (const item of items.filter((candidate) => candidate.present && !candidate.present.enabled)) {
    for (const file of item.displaced) {
      if (rivals.includes(file)) {
        await journal.move(path.join(modsDir, file.fileName), aside(file));
        moved.add(file);
        parked.set(file, aside(file));
      } else {
        await displace(file, item.target);
      }
    }

    await journal.move(path.join(modsDir, item.present.fileName), path.join(modsDir, item.target));
    moved.add(item.present);
  }

  for (const file of rivals) {
    await disable(file, parked.get(file));
  }

  if (disableOthers) {
    // 프로필 모드와 모드 id 가 같은 다른 파일은 위에서 이미 자리를 내줬거나 꺼졌다. 남은 것은 프로필과 상관없는 모드다.
    // 성능 모드는 모드팩에 넣지 않으므로(exportProfile) 없다고 끄지 않는다. 사용자가 직접 넣은 같은 모드도 끄지 않는다:
    // 플레이할 때 런처의 것으로 바뀌는데, 꺼 두면 꺼진 채 바뀌어서 그것이 꼭 필요한 모드팩의 모드(Iris 등) 때문에 게임이 켜지지 않는다.
    const managed = (file) => BUILTIN_MOD_IDS.includes(file.modId) || file.performance || Object.hasOwn(PERFORMANCE_FILES[minecraft], file.modId);

    for (const file of existing) {
      if (file.enabled && !moved.has(file) && !profileHashes.has(file.sha1) && !keepHashes.has(file.sha1) && !managed(file)) {
        await disable(file);
      }
    }
  }

  return changes;
}

/** 새로 넣은 모드의 출처 기록. Modrinth 에서 받은 것은 런처로 설치했을 때(mod-installer.js)와 같은 모양이라 업데이트 확인이 그대로 읽는다. */
function recordOf({ mod, version }) {
  return version
    ? { source: 'modrinth', projectId: String(version.project_id), versionId: version.id, title: mod.title }
    : { source: 'local', title: mod.title };
}

/**
 * 프로필 파일을 게임 폴더에 적용한다.
 * 없는 모드를 mods 폴더 안의 임시 폴더에 전부 준비한 뒤에만 mods 폴더를 바꾼다. 하나라도 준비하지 못하면 아무것도 바꾸지 않고,
 * 바꾸는 도중에 실패하면 그때까지 바꾼 것을 되돌린다. 게임이 꺼져 있는지는 부르는 쪽에서 확인한다 (바꾸기 직전의 확인은 beforeSwap 으로).
 * 예전 실행이 남긴 임시 폴더는 건드리지 않는다 (되돌리지 못한 원래 파일이 들어 있을 수 있다).
 * 다른 Minecraft 버전용 묶음은 받는 버전에 맞춰 준비한다 (stageOtherVersion). 그때는 받는 버전에 맞는 파일이 없는 모드와
 * 사이트에 없는 모드(받는 쪽에 없는 파일째 든 모드 포함)를 건너뛰고 나머지를 적용한다.
 *
 * @param {object} options
 * @param {string} options.filePath
 * @param {string} [options.expectedFingerprint] inspectProfile 이 돌려준 fingerprint. 지금 파일과 다르면 적용하지 않는다
 * @param {import('./mods').ModManager} options.modManager
 * @param {string} options.gameDir Cafeteria 게임 폴더
 * @param {boolean} [options.disableOthers] 프로필에 없는 모드를 끌지 (기본 모드는 끄지 않는다)
 * @param {boolean} [options.applySettings] 프로필에 든 Cafeteria 설정도 적용할지
 * @param {string} options.minecraft 고른 프로필의 Minecraft 버전. 묶음의 버전과 다르면 이 버전에 맞춰 적용한다
 * @param {boolean} [options.cafeteria] 고른 프로필에 Cafeteria 모드가 있는지 (기본 true). false 면 Cafeteria 에 내장된 기능과 겹치는 모드(SUPERSEDED_MOD_IDS)도 받는다. 기본 모드와 게임·로더 id 는 언제나 막는다
 * @param {(hashes: string[]) => Promise<Record<string, object>>} options.identifyFiles sources/modrinth.js 의 identifyFiles
 * @param {Function} [options.latestVersionsForFiles] sources/modrinth.js 의 latestVersionsForFiles. 다른 버전용 묶음을 적용할 때 쓴다
 * @param {Function} [options.resolveFile] sources/modrinth.js 의 resolveFile. 다른 버전용 묶음을 적용할 때 쓴다
 * @param {Function} [options.describeVersion] sources/modrinth.js 의 describeVersion. 다른 버전용 묶음을 적용할 때 쓴다
 * @param {typeof http.download} [options.download]
 * @param {(progress: {message: string, fraction: number}) => void} [options.onProgress]
 * @param {(from: string, to: string) => Promise<void>} [options.rename] 파일을 옮기는 함수 (테스트가 옮기다 실패하는 경우를 만들 때 바꿔 넣는다)
 * @param {() => void | Promise<void>} [options.beforeSwap] 모드를 다 준비한 뒤 mods 폴더를 바꾸기 직전에 부른다.
 *   준비(내려받기)가 길 수 있어서, 그 사이에 게임이 켜지지 않았는지 부르는 쪽이 한 번 더 확인할 때 쓴다. 던지면 아무것도 바꾸지 않고 그 오류를 그대로 던진다
 * @param {typeof LIMITS} [options.limits]
 * @returns {Promise<{installed: string[], present: number, replaced: string[], disabled: string[], settingsApplied: boolean, noVersion?: string[], failed?: {title: string, reason: string}[], notice?: string[]}>}
 *   installed: 새로 넣은 파일 이름, present: 이미 있던 프로필 모드 수, replaced: "예전 파일 → 새 파일", disabled: 끈 파일의 끄기 전 이름.
 *   다른 버전용 묶음이면 더: noVersion·failed: 건너뛴 모드 (mod-transfer.js 의 stageForVersion 과 같은 모양), notice: 사용자에게 알릴 줄들 (transferNotice)
 */
async function applyProfile({
  filePath,
  expectedFingerprint,
  modManager,
  gameDir,
  disableOthers,
  applySettings,
  minecraft,
  cafeteria = true,
  identifyFiles,
  latestVersionsForFiles,
  resolveFile,
  describeVersion,
  download = http.download,
  onProgress = () => {},
  rename = fsp.rename,
  beforeSwap = () => {},
  limits = LIMITS,
}) {
  const report = (message, fraction) => onProgress({ message, fraction });
  const { modsDir } = modManager;

  // inspectProfile 이 본 것을 믿지 않고 처음부터 다시 검사한다.
  report('모드팩을 확인하는 중...', 0);
  const profile = await readProfile(filePath, limits, { minecraft });

  // 사용자가 요약을 보고 확인한 것과 다른 내용을 적용하지 않는다.
  if (expectedFingerprint != null && expectedFingerprint !== profile.fingerprint) {
    throw new LauncherError('PROFILE_CHANGED', '모드팩 파일이 선택한 뒤에 바뀌었습니다. 다시 선택해 주세요.');
  }

  const existing = await scanMods(modManager);
  const crossVersion = profile.minecraft !== minecraft;
  // 다른 버전용 묶음의 items 는 받는 버전의 파일을 준비하면서 만든다 (stageOtherVersion).
  let items = crossVersion ? [] : profile.mods.map((mod) => {
    const same = existing.filter((file) => file.sha1 === mod.sha1);
    const enabled = same.filter((file) => file.enabled);
    // 같은 내용의 파일이 여럿이면 켜져 있는 것을 쓰고, 켜진 것도 여럿이면 프로필에 적힌 이름의 파일을 쓴다.
    // 켜져 있는 나머지는 swapMods 가 끈다.
    const present = enabled.find((file) => sameName(file.fileName, mod.fileName)) || enabled[0] || same[0] || null;

    return { mod, present, modId: present ? present.modId : undefined };
  });

  const temporary = path.join(modsDir, TEMPORARY_PREFIX + crypto.randomBytes(8).toString('hex'));
  let keepTemporary = false;

  try {
    await fsp.mkdir(path.join(temporary, REPLACED_DIRECTORY), { recursive: true });
    let other = null;

    if (crossVersion) {
      const modrinth = { identifyFiles, latestVersionsForFiles, resolveFile, describeVersion };
      other = await stageOtherVersion({ profile, existing, modManager, temporary, minecraft, cafeteria, modrinth, download, limits, report });
      items = other.items;
    } else {
      await stageMissingMods({ profile, items, temporary, identifyFiles, download, limits, report });
    }

    rejectForbiddenMods(items, cafeteria);
    await planPlacements(items, existing, modsDir);
    const unavailable = items.filter((item) => item.unavailable);

    // 여기까지는 mods 폴더의 기존 파일을 하나도 바꾸지 않았다.
    if (unavailable.length > 0) {
      throw modsUnavailable(unavailable.map((item) => item.mod.fileName));
    }

    // 여기서 던지면 아래 finally 가 임시 폴더만 치우고 끝난다.
    await beforeSwap();

    report('모드 파일을 바꾸는 중...', PREPARE_SHARE);
    const journal = createJournal(rename);
    let changes;
    let settingsApplied = false;

    try {
      changes = await swapMods({ items, existing, modsDir, temporary, minecraft, disableOthers, keepHashes: other ? other.keepHashes : undefined, journal });

      // 설정은 맨 마지막에 쓴다. 쓰지 못하면 모드도 되돌린다.
      if (applySettings && profile.settings) {
        await applyClientSettings({ gameDir, settings: profile.settings, kind: 'bundle' });
        settingsApplied = true;
      }
    } catch (error) {
      try {
        await journal.rollback();
      } catch {
        // 옮겨 둔 원래 파일이 임시 폴더에 남아 있으므로 지우지 않고, 어디 있는지 알려 준다.
        keepTemporary = true;
        throw new LauncherError(
          'PROFILE_ROLLBACK_FAILED',
          `모드 파일을 바꾸다 멈췄고 되돌리지 못했습니다. mods 폴더의 ${path.basename(temporary)} 안에 원래 파일이 있습니다.`,
          { cause: error.code },
        );
      }

      throw IN_USE_CODES.includes(error.code)
        ? new LauncherError('FILE_IN_USE', '모드 파일을 바꿀 수 없습니다. 게임이 켜져 있으면 끄고 다시 시도해 주세요.')
        : error;
    }

    // 전부 바꾼 뒤에만 출처 기록을 고친다. 기록은 파일 이름으로 찾으므로, 그 이름을 쓰는 파일이 더는 없는 것만 지운다.
    const remaining = new Set((await modManager.fileNames()).map(baseName));

    for (const { old } of changes.replaced) {
      if (!remaining.has(baseName(old))) {
        await modManager.forget(old);
      }
    }

    for (const item of items.filter((candidate) => candidate.staged)) {
      await modManager.record(item.target, item.record || recordOf(item));
    }

    report('모드팩을 적용했습니다.', 1);

    const result = {
      installed: changes.installed,
      present: items.filter((item) => item.present).length,
      replaced: changes.replaced.map((change) => `${change.old} → ${change.new}`),
      disabled: changes.disabled,
      settingsApplied,
    };

    // 다른 버전용 묶음은 건너뛴 모드를 함께 알린다.
    return other ? { ...result, noVersion: other.noVersion, failed: other.failed, notice: transferNotice(other) } : result;
  } finally {
    // 자리를 내준 예전 파일은 이때 실제로 지워진다. 방금 옮긴 jar 를 백신이 잠깐 잡고 있을 수 있어서 몇 번 다시 해 본다 (maxRetries).
    // 그래도 지우지 못하면 적용 결과는 그대로 두고 넘어간다.
    if (!keepTemporary) {
      await fsp.rm(temporary, { recursive: true, force: true, maxRetries: 5 }).catch(() => {});
    }
  }
}

module.exports = { PROFILE_EXTENSION, LIMITS, RESERVED_MOD_IDS, TEMPORARY_PREFIX, createJournal, forbiddenModIds, exportProfile, inspectProfile, applyProfile };
