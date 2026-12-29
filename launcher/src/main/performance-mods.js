'use strict';

const path = require('node:path');
const { DOWNLOAD_HOSTS } = require('./constants');
const http = require('./http');
const { versionMeets } = require('./mod-metadata');
const { baseName, sha1OfFile } = require('./mods');
const { mods: MODS, files: FILES } = require('./performance-mods.json');
const modrinth = require('./sources/modrinth');

const SAFE_FILE_NAME = /^[\w.+-]+\.jar$/;

/*
 * 성능 모드: 런처가 Fabric 프로필에 플레이할 때 넣어 주는, 다른 사람들이 만든 모드 (performance-mods.json).
 *
 * - 파일은 버전마다 고정한다. 게임 테스트(CI 의 performance 작업)가 그 파일들을 우리 모드와 함께 올려 확인한 것만 사용자가 받는다.
 *   새 판은 scripts/pin-performance-mods.js 로 고정값을 바꿔 런처 업데이트로 준다. 파일은 저장소와 설치 파일에 넣지 않고 Modrinth 에서 받는다.
 * - 내 모드에서 켜고 끌 수는 있고 삭제할 수는 없다. 꺼 둔 것은 새 판도 꺼진 채 들어간다.
 * - 켜 둔 다른 모드가 다른 판을 필요로 하면(depends. 예: Sodium Extra 는 Sodium 의 정해진 판 하나만 받는다) 고정한 판 대신 그 판을 쓴다.
 *   그 모드가 고정한 판도 받게 되면 고정한 판으로 돌아온다.
 * - 사용자가 직접 넣은 같은 모드가 있으면(꺼 두었어도) 그것을 쓰고 이쪽 것은 넣지 않는다.
 * - 켜 둔 다른 모드와 함께 켤 수 없으면(fabric.mod.json 의 breaks. 그대로 두면 Fabric 이 게임을 켜 주지 않는다) 성능 모드 쪽을 끄고,
 *   그 모드가 없어지면 다시 켠다. 사용자가 직접 끈 것은 다시 켜지 않는다.
 * - 받지 못해도 플레이는 막지 않는다. 다음에 플레이할 때 다시 받는다.
 */

/**
 * @typedef {object} PerformanceResult
 * @property {string[]} added 이 프로필에 처음 넣은 모드의 이름 (새 판으로 바꾼 것은 세지 않는다)
 * @property {string[]} failed 받거나 넣지 못한 모드의 이름
 * @property {{title: string, other: string}[]} off other 모드와 함께 켤 수 없어서 끈 모드
 * @property {string[]} on 함께 켤 수 없던 모드가 없어져서 다시 켠 모드
 */

/**
 * @param {object} options
 * @param {import('./mods').ModManager} options.modManager Fabric 프로필의 모드 관리자
 * @param {string} options.minecraft
 * @param {boolean} [options.repair] true 면 이미 있는 파일도 해시를 확인해서 다르면 다시 받는다
 * @param {(ratio: number) => void} [options.onProgress] 받는 동안의 진행률 (받을 것이 없으면 부르지 않는다)
 * @param {typeof http.download} [options.download]
 * @param {typeof modrinth.listVersions} [options.listVersions]
 * @returns {Promise<PerformanceResult>}
 */
async function ensurePerformanceMods({ modManager, minecraft, repair = false, onProgress = () => {}, download = http.download, listVersions = modrinth.listVersions }) {
  const result = { added: [], failed: [], off: [], on: [] };
  const missing = [];
  const present = await listWithMetadata(modManager);

  for (const [modId, pinned] of Object.entries(FILES[minecraft])) {
    const ours = present.filter((mod) => mod.performance && mod.performance.modId === modId);

    if (present.some((mod) => !mod.performance && mod.modId === modId)) {
      await discard(modManager, ours);
      continue;
    }

    const needs = present.filter((mod) => mod.enabled).flatMap(({ metadata: { depends } }) => (depends && Object.hasOwn(depends, modId) ? [depends[modId]] : []));
    const fits = (version) => needs.every((condition) => versionMeets(condition, version) !== false);
    let pin = pinned;

    if (!fits(pinned.modVersion)) {
      const kept = ours.find((mod) => fits(mod.metadata.version));

      if (kept) {
        await discard(modManager, ours.filter((mod) => mod !== kept));
        continue;
      }

      pin = (await findFitting(modId, minecraft, fits, listVersions)) || pinned;
    }

    // 켜진 것과 꺼진 것이 함께 남아 있으면 켜진 쪽을 쓴다.
    const same = ours.filter((mod) => baseName(mod.fileName) === pin.fileName).sort((a, b) => Number(b.enabled) - Number(a.enabled));
    const intact = same.length > 0 && !(repair && (await sha1OfFile(path.join(modManager.modsDir, same[0].fileName))) !== pin.sha1);

    if (intact) {
      await discard(modManager, ours.filter((mod) => mod !== same[0]));
    } else {
      missing.push({ modId, pin, title: MODS[modId].title, received: 0 });
    }
  }

  const total = missing.reduce((sum, item) => sum + item.pin.size, 0);

  await Promise.all(
    missing.map(async (item) => {
      try {
        await download(item.pin.url, path.join(modManager.modsDir, item.pin.fileName), {
          allowedHosts: DOWNLOAD_HOSTS,
          hashes: { sha1: item.pin.sha1, sha512: item.pin.sha512 },
          onProgress: (received) => {
            item.received = received;
            onProgress(Math.min(1, missing.reduce((sum, { received: bytes }) => sum + bytes, 0) / total));
          },
        });
        item.downloaded = true;
      } catch {
        result.failed.push(item.title);
      }
    }),
  );

  // 출처 기록은 파일 하나를 읽고 고쳐 쓰므로 하나씩 넣는다.
  for (const item of missing.filter(({ downloaded }) => downloaded)) {
    try {
      if (await place(modManager, item)) {
        result.added.push(item.title);
      }
    } catch {
      result.failed.push(item.title);
    }
  }

  await settleClashes(modManager, result);
  return result;
}

/** 목록과 함께 모드마다의 fabric.mod.json 정보(metadata)를 준다. 읽지 못한 파일은 빈 정보다. */
async function listWithMetadata(modManager) {
  const mods = await modManager.list();
  return Promise.all(mods.map(async (mod) => ({ ...mod, metadata: await modManager.metadataOf(mod.fileName).catch(() => ({})) })));
}

/**
 * 고정한 판으로는 안 될 때, 켜 둔 다른 모드들이 받는 가장 새 정식판을 Modrinth 에서 찾는다.
 * 목록에는 fabric.mod.json 의 버전이 없어서 파일 이름(sodium-fabric-0.9.4+mc26.3.jar)에서 읽는다. 없거나 묻지 못하면 null.
 */
async function findFitting(modId, minecraft, fits, listVersions) {
  const { projectId, title } = MODS[modId];

  try {
    for (const version of await listVersions(projectId, { minecraft })) {
      const { versionId, fileName, url, size, hashes } = await modrinth.describeVersion({ ...version, dependencies: [] }, title);
      const [modVersion] = /\d+\.\d.*(?=\.jar$)/.exec(fileName) || [];

      if (version.version_type === 'release' && SAFE_FILE_NAME.test(fileName) && modVersion && size && hashes.sha1 && hashes.sha512 && fits(modVersion)) {
        return { modVersion, versionId, fileName, url, size, ...hashes };
      }
    }
  } catch {
    // 묻지 못하면 고정한 판을 쓴다. 필요한 판이 아니면 Fabric 이 까닭을 보여 준다.
  }

  return null;
}

/**
 * 받아 둔 파일을 목록에 올리고 예전 판을 치운다. 예전 판이 꺼져 있었으면 새 판도 끈다.
 *
 * @returns {Promise<boolean>} 이 프로필에 처음 넣은 것이면 true
 */
async function place(modManager, { modId, pin, title }) {
  // 받는 동안 내 모드에서 켜거나 껐을 수 있으므로 지금 목록을 본다.
  const old = (await modManager.list()).filter((mod) => mod.performance && mod.performance.modId === modId && mod.fileName !== pin.fileName);
  const known = Boolean((await modManager.readIndex()).files[pin.fileName]);
  const off = old.length > 0 && !old.some((mod) => mod.enabled);
  const clash = old.map((mod) => mod.performance.clash).find(Boolean);

  await discard(modManager, old);

  if (off) {
    await modManager.setEnabled(pin.fileName, false);
  }

  await modManager.record(pin.fileName, {
    source: 'performance',
    modId,
    origin: 'modrinth',
    projectId: MODS[modId].projectId,
    versionId: pin.versionId,
    title,
    ...(off && clash ? { clash } : {}),
  });
  return old.length === 0 && !known;
}

/** 런처가 넣은 파일이라 휴지통을 거치지 않고 지운다. 지우지 못한 파일(켜져 있는 게임이 쓰는 파일)은 다음에 플레이할 때 다시 지운다. */
async function discard(modManager, mods) {
  for (const mod of mods) {
    await modManager.discard(mod.fileName).catch(() => {});
  }
}

/** 켜 둔 다른 모드와 함께 켤 수 없는 성능 모드를 끄고, 그래서 꺼 두었던 것은 그 모드가 없어졌으면 다시 켠다. */
async function settleClashes(modManager, result) {
  const mods = await listWithMetadata(modManager);
  const others = mods.filter((mod) => mod.enabled && !mod.performance);

  for (const mod of mods.filter(({ performance }) => performance)) {
    // 켜 둔 다른 모드가 꼭 필요로 하면 꺼도 게임이 켜지지 않는다. 켜 둬야 Fabric 이 진짜 까닭(함께 켤 수 없는 판)을 보여 준다.
    const required = others.some(({ metadata: { depends } }) => namesOf(mod.metadata).some((id) => depends && Object.hasOwn(depends, id)));
    const other = required ? undefined : others.find(({ metadata }) => breaks(mod.metadata, metadata) || breaks(metadata, mod.metadata));
    const { title } = MODS[mod.performance.modId];

    try {
      if (mod.enabled && other) {
        await modManager.setEnabled(mod.fileName, false);
        await modManager.record(mod.fileName, { ...(await modManager.readIndex()).files[baseName(mod.fileName)], clash: other.name });
        result.off.push({ title, other: other.name });
      } else if (!mod.enabled && mod.performance.clash && !other) {
        await modManager.setEnabled(mod.fileName, true);
        result.on.push(title);
      }
    } catch {
      // 바꾸지 못한 파일은 그대로 둔다. 함께 켤 수 없는 모드가 있으면 Fabric 이 까닭을 보여 준다.
    }
  }
}

/** 모드 a 가 모드 b 와 함께 켤 수 없다고 적어 두었는지 (fabric.mod.json 의 breaks). 모르는 꼴의 버전 조건이면 아니라고 본다. */
function breaks(a, b) {
  return namesOf(b).some((id) => a.breaks && Object.hasOwn(a.breaks, id) && versionMeets(a.breaks[id], b.version) === true);
}

/** 다른 모드가 이 모드를 부르는 이름: id 와, 대신한다고 적은 id (provides). */
function namesOf({ id, provides = [] }) {
  return id ? [id, ...provides] : [];
}

/** 플레이할 때 런처가 넣어 주는 모드의 Modrinth 프로젝트. 다른 모드가 필요로 해도 따로 받지 않는다. */
const PERFORMANCE_PROJECTS = new Set(Object.values(MODS).map((mod) => mod.projectId));

module.exports = { PERFORMANCE_PROJECTS, ensurePerformanceMods };
