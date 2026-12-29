'use strict';

const fsp = require('node:fs/promises');
const path = require('node:path');
const { DOWNLOAD_HOSTS, FABRIC_API_PROJECT } = require('./constants');
const { LauncherError } = require('./errors');
const { exists } = require('./fs-util');
const { baseName, sha1OfFile } = require('./mods');
const { PERFORMANCE_PROJECTS } = require('./performance-mods');
const { LIMITS, forbiddenModIds, readJarModId } = require('./profile-file');

/*
 * 다른 Minecraft 버전의 프로필로 모드를 옮길 때, 받는 버전에 맞는 모드 파일을 Modrinth 에서 찾아 임시 폴더에 준비한다.
 * 프로필끼리 가져오기(한도 없음)와 다른 버전의 모드 묶음 적용(한도 있음)이 같이 쓴다.
 * 이 단계는 temporary 안에만 쓰고 temporary 자체는 지우지 않는다. 던진 오류가 나면 부른 쪽이 그 폴더를 치운다.
 */

/** mod-installer.js 와 같은 규칙: 의존 모드는 깊이 5 까지, 파일 이름은 이 식에 맞아야 한다. */
const MAX_DEPENDENCY_DEPTH = 5;
const SAFE_FILE_NAME = /^[^\\/:*?"<>|\u0000-\u001f]+\.jar$/i;
/** 런처가 플레이할 때 넣어 주는 Fabric API 와 성능 모드는 의존 모드로 받지 않는다. */
const SKIPPED_PROJECTS = new Set([FABRIC_API_PROJECT.modrinthProjectId, 'fabric-api', ...PERFORMANCE_PROJECTS]);
/** 진행률에서 모드를 찾는 단계가 차지하는 몫. 나머지는 받는 단계다. */
const LOOKUP_SHARE = 0.2;
const NOTICE_NAMES = 10;
/** 가져오기 전체를 멈추는 오류의 끝에 붙는 안내 (다시 하면 될 수 있는 것들이다). */
const RETRY = '잠시 후 다시 시도해 주세요.';
const REASONS = { 'not-on-site': '모드 사이트에 없음', 'bad-file': '파일에 문제가 있음' };

/** 받는 버전에 그 모드의 파일이 없거나(NO_COMPATIBLE_FILE) 사이트에서 그 판이 없어진(HTTP 404) 경우. */
function isMissing(error) {
  return error.code === 'NO_COMPATIBLE_FILE' || (error.code === 'HTTP' && error.details && error.details.status === 404);
}

/**
 * 어느 모드에서 난 오류인지 보이게 메시지 앞에 이름을 붙인다. 우리가 만든 오류(LauncherError)는 코드·details 를 그대로 두고,
 * 그 밖의 오류(파일 시스템 등)는 메시지에 PC 의 경로가 들어 있을 수 있으므로 메시지를 옮기지 않는다.
 */
function withTitle(title, error) {
  const retry = (message) => (/다시 (시도|해)/.test(message) ? message : `${message} ${RETRY}`);

  if (error instanceof LauncherError) {
    return new LauncherError(error.code || 'TRANSFER_FAILED', `‘${title}’: ${retry(error.message)}`, error.details || { cause: error.code });
  }

  return new LauncherError(error.code || 'TRANSFER_FAILED', `‘${title}’: ${retry('모드 파일을 준비하지 못했습니다.')}`, { cause: error.code });
}

/**
 * 받는 쪽 파일들을 sha1·모드 id·Modrinth 프로젝트로 찾을 수 있게 한다 (stageForVersion 의 present). 꺼진 파일도 센다.
 * 찾는 것에 맞는 파일이 여럿이면 켜진 것을 고른다: 꺼진 것을 골라 켜면, 켜져 있던 같은 모드는 겹친다고 꺼진다.
 */
async function describeTarget(targetManager, minecraftDiffers, modrinth) {
  const files = [];

  for (const mod of await targetManager.list()) {
    files.push({ ...mod, sha1: await sha1OfFile(path.join(targetManager.modsDir, mod.fileName)), projects: new Set() });
  }

  if (minecraftDiffers) {
    const identified = files.length > 0 ? await modrinth.identifyFiles(files.map((file) => file.sha1)) : {};

    for (const file of files) {
      const version = identified[file.sha1];

      if (version && version.project_id) {
        file.projects.add(String(version.project_id));
      }
    }

    const index = await targetManager.readIndex();

    for (const [name, info] of Object.entries(index.files)) {
      const file = files.find((candidate) => baseName(candidate.fileName) === name);

      if (file && info && (info.source === 'modrinth' || info.origin === 'modrinth') && info.projectId) {
        file.projects.add(String(info.projectId));
      }
    }
  }

  return {
    find: ({ sha1, projectId, modId }) => {
      const matches = [
        ...files.filter((file) => sha1 && file.sha1 === sha1),
        ...files.filter((file) => modId && file.modId === modId),
        ...files.filter((file) => projectId && file.projects.has(String(projectId))),
      ];

      return matches.find((file) => file.enabled) || matches[0] || null;
    },
  };
}

/** 파일 이름이 안전하지 않거나 알려 준 크기가 한 파일의 한도를 넘으면 받지 않는다. */
function unusable(info, limits) {
  // 사이트가 sha1 을 알려 주지 않으면 받은 파일을 확인할 수 없다 (http.download 는 빈 해시를 건너뛴다).
  return !(info.hashes && info.hashes.sha1) || !SAFE_FILE_NAME.test(String(info.fileName)) || Boolean(limits && info.size > limits.jarBytes);
}

/**
 * @param {object} options
 * @param {{key: string, sha1: string, title: string, enabled: boolean}[]} options.wanted 보내는 쪽의 모드 (파일 해시로 가리킨다)
 * @param {string} options.minecraft 받는 쪽 Minecraft 버전
 * @param {{find: (query: {sha1?: string, projectId?: string, modId?: string}) => object | null}} options.present 받는 쪽에 같은 모드가 있으면 그 파일
 * @param {string} options.temporary 받은 파일을 두는 폴더 (부른 쪽이 만들고 치운다)
 * @param {boolean} options.cafeteria 받는 쪽에 Cafeteria 모드가 있는지 (있으면 fastpack 도 받지 않는다)
 * @param {{identifyFiles: Function, latestVersionsForFiles: Function, resolveFile: Function, describeVersion: Function}} options.modrinth
 * @param {Function} options.download http.download 와 같은 함수
 * @param {typeof LIMITS | null} options.limits null 이면 크기 한도를 보지 않는다 (jar 를 여는 한도는 언제나 LIMITS)
 * @param {(message: string, fraction: number) => void} options.report
 * @returns {Promise<{staged: object[], present: {key: string, title: string, existing: object | null}[], noVersion: string[], failed: {title: string, reason: 'not-on-site' | 'bad-file'}[]}>}
 *   staged 의 key 가 null 이면 다른 모드가 필요로 해서 받은 의존 모드다. present 의 existing 이 null 이면 이 묶음의 다른 모드가 대신한다.
 */
async function stageForVersion({ wanted, minecraft, present, temporary, cafeteria, modrinth, download, limits, report }) {
  const forbidden = forbiddenModIds(cafeteria);
  const jarLimits = limits || LIMITS;
  const fates = new Map();
  let reported = 0;
  const say = (message, fraction) => {
    reported = Math.max(reported, fraction);
    report(message, reported);
  };

  say('받을 모드를 찾는 중', 0);

  // ① 파일이 Modrinth 의 어느 모드인지, 받는 버전에 그 모드의 판이 있는지. 정식판이 없던 것만 베타·알파까지 다시 묻는다.
  const hashes = [...new Set(wanted.map((mod) => mod.sha1))];
  const identified = await modrinth.identifyFiles(hashes);
  const known = hashes.filter((hash) => identified[hash]);
  const latest = { ...(await modrinth.latestVersionsForFiles(known, { minecraft, releaseOnly: true })) };
  const withoutRelease = known.filter((hash) => !latest[hash]);

  if (withoutRelease.length > 0) {
    Object.assign(latest, await modrinth.latestVersionsForFiles(withoutRelease, { minecraft, releaseOnly: false }));
  }

  // ② 같은 프로젝트로 이어지는 모드는 한 묶음(group)으로 모은다. 첫 모드가 대표이고 나머지는 그 결과를 따른다.
  const groups = new Map();

  for (const mod of wanted) {
    if (!identified[mod.sha1]) {
      fates.set(mod, { failed: 'not-on-site' });
    } else if (!latest[mod.sha1]) {
      fates.set(mod, { noVersion: true });
    } else {
      const projectId = String(latest[mod.sha1].project_id);
      const existing = present.find({ sha1: mod.sha1, projectId });

      if (existing) {
        fates.set(mod, { present: existing });
      } else if (groups.has(projectId)) {
        groups.get(projectId).members.push(mod);
      } else {
        groups.set(projectId, { projectId, leader: mod, members: [mod], version: latest[mod.sha1], needs: [], requires: new Set() });
      }
    }
  }

  // ③ 받을 파일과 필수 의존 모드를 정한다. 아직 아무것도 받지 않는다.
  const dependencies = new Map();
  const resolved = new Map();
  const resolveDependency = async (projectId, title) => {
    if (!resolved.has(projectId)) {
      try {
        resolved.set(projectId, await modrinth.resolveFile(projectId, { minecraft }));
      } catch (error) {
        if (!isMissing(error)) {
          throw withTitle(title, error);
        }

        resolved.set(projectId, null);
      }
    }

    return resolved.get(projectId);
  };

  for (const group of groups.values()) {
    const title = group.leader.title;

    try {
      group.info = await modrinth.describeVersion(group.version, title);
    } catch (error) {
      if (!isMissing(error)) {
        throw withTitle(title, error);
      }

      group.noVersion = true;
      continue;
    }

    const needed = new Map();
    const covered = (other) => (other === group ? null : group.requires.add(other));
    let missing = false;
    const walk = async (info, depth) => {
      if (depth >= MAX_DEPENDENCY_DEPTH) {
        return;
      }

      for (const dependency of info.dependencies) {
        const id = String(dependency);

        // 다른 모드가 받는 같은 프로젝트면 그 모드의 결과를 따른다 (그 모드를 못 놓으면 이 모드도 못 놓는다).
        if (groups.has(id)) {
          covered(groups.get(id));
          continue;
        }

        if (missing || SKIPPED_PROJECTS.has(id) || needed.has(id) || present.find({ projectId: id })) {
          continue;
        }

        const found = await resolveDependency(id, title);

        if (!found) {
          missing = true;
          return;
        }

        const key = String(found.projectId);

        if (groups.has(key)) {
          covered(groups.get(key));
          continue;
        }

        if (SKIPPED_PROJECTS.has(key) || needed.has(key)) {
          continue;
        }

        needed.set(key, found);
        await walk(found, depth + 1);
      }
    };

    await walk(group.info, 0);

    if (missing) {
      group.noVersion = true;
    } else {
      group.needs = [...needed.keys()];

      for (const [key, info] of needed) {
        if (!dependencies.has(key)) {
          dependencies.set(key, { projectId: key, info, title: info.title });
        }
      }
    }
  }

  // ④ 받기 전에 걸러 낸다: 받을 수 없는 파일 이름이나 한도를 넘는 크기. 의존 모드가 그러면 그것이 필요한 모드도 못 받는다.
  const dependencyBad = (group) => group.needs.some((key) => dependencies.get(key).bad);

  for (const dependency of dependencies.values()) {
    dependency.bad = unusable(dependency.info, limits);
  }

  for (const group of groups.values()) {
    group.bad = Boolean(group.info) && (unusable(group.info, limits) || dependencyBad(group));
  }

  // 필요로 하는 모드를 못 받는 모드는 받지 않는다 (이어서도). 못 받은 까닭이 없던 쪽(noVersion)이 먼저다.
  const settle = () => {
    for (let changed = true; changed; ) {
      changed = false;

      for (const group of groups.values()) {
        for (const other of group.requires) {
          if (other.noVersion && !group.noVersion) {
            group.noVersion = changed = true;
          } else if (other.bad && !group.bad) {
            group.bad = changed = true;
          }
        }
      }
    }
  };
  settle();

  const live = [...groups.values()].filter((group) => !group.noVersion && !group.bad);
  const needsOf = (groupsToCheck) => new Set(groupsToCheck.flatMap((group) => group.needs));
  const items = [...live.map((group) => ({ group, info: group.info, title: group.leader.title })), ...[...needsOf(live)].map((key) => dependencies.get(key))];

  if (limits && items.reduce((sum, item) => sum + (item.info.size || 0), 0) > limits.downloadBytes) {
    throw new LauncherError('PROFILE_TOO_LARGE', '받으려는 모드가 너무 큽니다. 아무것도 바꾸지 않았습니다.');
  }

  // ⑤ 받는다. 받은 jar 는 남이 만든 것이므로 한도를 보는 readJarModId 로만 연다.
  say('받을 모드를 찾았습니다', LOOKUP_SHARE);

  for (const [index, item] of items.entries()) {
    say(`‘${item.title}’ 받는 중 (${index + 1}/${items.length})`, LOOKUP_SHARE + ((1 - LOOKUP_SHARE) * index) / items.length);
    const { info } = item;
    const file = path.join(temporary, info.fileName);

    try {
      // 파일 시스템이 앞서 받은 파일과 같은 이름으로 보는 이름이면 받는 순간 그 파일을 덮어쓰게 된다.
      if (await exists(file)) {
        item.bad = true;
        continue;
      }

      await download(info.url, file, { allowedHosts: DOWNLOAD_HOSTS, hashes: { sha1: info.hashes.sha1, sha512: info.hashes.sha512 } });
      item.file = file;

      if (limits && (await fsp.stat(file)).size > limits.jarBytes) {
        item.bad = true;
      } else {
        const data = await fsp.readFile(file);

        try {
          item.modId = readJarModId(data, jarLimits);
        } catch {
          item.bad = true;
        }
      }

      if (!item.bad && item.modId && forbidden.includes(item.modId)) {
        item.bad = true;
      }

      if (!item.bad) {
        item.existing = present.find({ sha1: info.hashes.sha1, projectId: info.projectId, modId: item.modId });
      }

      if (item.bad || item.existing) {
        await fsp.rm(file, { force: true, maxRetries: 5, retryDelay: 200 });
        item.file = null;
      }
    } catch (error) {
      throw withTitle(item.title, error);
    }
  }

  // ⑥ 결과를 모은다. 못 받은 의존 모드가 있으면 그것이 필요한 모드도 못 받은 것이고, 아무도 필요로 하지 않는 의존 모드는 지운다.
  for (const group of groups.values()) {
    const item = items.find((candidate) => candidate.group === group);
    group.bad = group.bad || Boolean(item && item.bad) || dependencyBad(group);
  }

  settle();
  const survivors = [];

  for (const group of groups.values()) {
    const { members } = group;
    const item = items.find((candidate) => candidate.group === group);

    if (group.noVersion) {
      members.forEach((mod) => fates.set(mod, { noVersion: true }));
    } else if (group.bad) {
      members.forEach((mod) => fates.set(mod, { failed: 'bad-file' }));
    } else if (item.existing) {
      members.forEach((mod) => fates.set(mod, { present: item.existing }));
    } else {
      survivors.push(group);
    }
  }

  const removable = items.filter((item) => item.file && !(item.group ? survivors.includes(item.group) : needsOf(survivors).has(item.projectId)));

  for (const item of removable) {
    // 임시 폴더째 부른 쪽이 지우므로 여기서 못 지워도 멈추지 않는다 (백신이 새 jar 를 잡고 있을 수 있다).
    await fsp.rm(item.file, { force: true, maxRetries: 5, retryDelay: 200 }).catch(() => {});
  }

  // 켜 둔 모드가 필요로 하는 모드는 꺼 두었어도 켠다 (필요로 하는 모드가 꺼져 있으면 게임이 켜지지 않는다). 그 모드의 의존 모드도 같다.
  const enabledGroups = new Set(survivors.filter((group) => group.members.some((mod) => mod.enabled)));

  for (const group of enabledGroups) {
    for (const other of group.requires) {
      if (survivors.includes(other)) {
        enabledGroups.add(other);
      }
    }
  }

  const staged = survivors.map((group) => {
    const item = items.find((candidate) => candidate.group === group);
    group.members.slice(1).forEach((mod) => fates.set(mod, { present: null }));
    return stagedEntry(item, group.leader.key, group.leader.title, enabledGroups.has(group), group.projectId);
  });

  for (const dependency of dependencies.values()) {
    const users = survivors.filter((group) => group.needs.includes(dependency.projectId));

    if (users.length > 0 && dependency.file) {
      staged.push(stagedEntry(dependency, null, dependency.title, users.some((group) => enabledGroups.has(group)), dependency.projectId));
    }
  }

  const result = { staged, present: [], noVersion: [], failed: [] };

  for (const mod of wanted) {
    const fate = fates.get(mod);

    if (!fate) {
      continue;
    }

    if (fate.noVersion) {
      result.noVersion.push(mod.title);
    } else if (fate.failed) {
      result.failed.push({ title: mod.title, reason: fate.failed });
    } else {
      result.present.push({ key: mod.key, title: mod.title, existing: fate.present });
    }
  }

  say('받기를 마쳤습니다', 1);
  return result;
}

function stagedEntry(item, key, title, enabled, projectId) {
  const { info } = item;
  return {
    key,
    title,
    fileName: info.fileName,
    file: item.file,
    sha1: info.hashes.sha1,
    enabled,
    modId: item.modId,
    record: { source: 'modrinth', projectId, versionId: info.versionId, title },
  };
}

function names(list) {
  return list.length > NOTICE_NAMES ? `${list.slice(0, NOTICE_NAMES).join(', ')} 외 ${list.length - NOTICE_NAMES}개` : list.join(', ');
}

/** 옮기지 못한 모드를 사용자에게 알리는 줄들. 알릴 것이 없으면 빈 배열. */
function transferNotice({ noVersion, failed }) {
  const lines = [];

  if (noVersion.length > 0) {
    lines.push(`해당 버전에 맞는 모드가 없습니다. 나중에 다시 시도해주세요: ${names(noVersion)}`);
  }

  if (failed.length > 0) {
    lines.push(`옮기지 못한 모드: ${names(failed.map((entry) => `${entry.title} (${REASONS[entry.reason]})`))}`);
  }

  return lines;
}

module.exports = { describeTarget, stageForVersion, transferNotice };
