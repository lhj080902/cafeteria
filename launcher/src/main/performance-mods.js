'use strict';

const fsp = require('node:fs/promises');
const path = require('node:path');
const { DOWNLOAD_HOSTS } = require('./constants');
const http = require('./http');
const { namesOf, versionMeets } = require('./mod-metadata');
const { baseName, sha1OfFile } = require('./mods');
const { mods: MODS, files: FILES } = require('./performance-mods.json');
const modrinth = require('./sources/modrinth');

const SAFE_FILE_NAME = /^[\w.+-]+\.jar$/;
/** 이만큼 한 바이트도 오지 않으면 그만 받는다. 성능 모드를 받느라 플레이가 멈춰 있지 않게 한다. */
const STALL_MS = 20_000;
/** 서로 맞는 판끼리만 켜지는 성능 모드 (Sodium 0.5.13 은 옛 Indium 과, Indium 1.0.36 은 옛 Sodium 과 켜지지 않는다). */
const PAIR = ['sodium', 'indium'];

/*
 * 성능 모드: 런처가 Fabric 프로필에 플레이할 때 넣어 주는, 다른 사람들이 만든 모드 (performance-mods.json).
 *
 * - 파일은 버전마다 고정한다. 게임 테스트(CI 의 performance 작업)가 그 파일들을 우리 모드와 함께 올려 확인한 것만 사용자가 받는다.
 *   새 판은 scripts/pin-performance-mods.js 로 고정값을 바꿔 런처 업데이트로 준다. 파일은 저장소와 설치 파일에 넣지 않고 Modrinth 에서 받는다.
 * - 내 모드에서 켜고 끌 수는 있고 삭제할 수는 없다. 꺼 둔 것은 새 판도 꺼진 채 들어간다.
 * - 켜 둔 다른 모드가 다른 판을 필요로 하면(depends. 예: Sodium Extra 는 Sodium 의 정해진 판 하나만 받는다) 고정한 판 대신 그 판을 쓴다.
 *   그 모드가 고정한 판도 받게 되면 고정한 판으로 돌아온다.
 * - 사용자가 직접 넣은 같은 모드(id 가 같은 것)는 이쪽 것으로 바꾼다. 그 파일은 휴지통으로 보내고, 꺼 두었으면 바꾼 것도 끈다. 고정한 것과 똑같은 파일이면
 *   받지도 지우지도 않고 출처만 고쳐 적는다. 고정한 판을 켜 둔 다른 모드와 함께 켤 수 없으면(옛 Iris 처럼. 바꾸면 켜지던 게임이 켜지지 않는다) 바꾸지 않는다.
 *   그 모드를 대신한다고 적은 다른 모드(provides)가 있으면 그것을 쓰고 이쪽 것은 넣지 않는다.
 * - 켜 둔 다른 모드와 함께 켤 수 없으면(fabric.mod.json 의 breaks. 그대로 두면 Fabric 이 게임을 켜 주지 않는다) 성능 모드 쪽을 끄고,
 *   그 모드가 없어지면 다시 켠다. 사용자가 직접 끈 것은 다시 켜지 않는다. 서로 적어 두지 않았지만 함께 켜면 게임이 켜지지 않는 모드는 목록의 clashes 에
 *   breaks 와 같은 꼴로 적는다 (Indium 의 fabric-api: 0.89.0 보다 옛 판에는 Indium 이 필요로 하는 렌더러 API 3.2 가 없다).
 * - Indium 은 1.20.1 에만 넣는다 (목록의 minecraft). Sodium 0.5 가 켜져 있으면 Fabric API 의 렌더러가 꺼져서, 그것으로 그리는 모드가 제대로 보이지 않는다
 *   (CI 에서 봤다: Continuity 는 유리가 이어지지 않고, AE2 는 모델을 만들지 못한다). Indium 이 그 렌더러를 준다. Sodium 0.6 부터는 Sodium 에 들어 있다.
 *   Indium 은 Sodium 이 켜져 있을 때만 켤 수 있어서 Sodium 을 따라 켜고 끈다 (followNeeds).
 * - 받지 못해도 플레이는 막지 않는다. 다음에 플레이할 때 다시 받는다.
 */

/**
 * @typedef {object} PerformanceResult
 * @property {string[]} added 이 프로필에 처음 넣은 모드의 이름 (새 판으로 바꾼 것은 세지 않는다)
 * @property {{title: string, fileName: string, trashed: boolean}[]} replaced 사용자가 넣은 것을 런처의 것으로 바꾼 모드. fileName 은 바꾸기 전의 파일이고, trashed 면 휴지통으로 보냈다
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
 * @param {number} [options.stallMs] 받는 것이 모두 이만큼 멈춰 있으면 그만 받는다
 * @returns {Promise<PerformanceResult>}
 */
async function ensurePerformanceMods({
  modManager,
  minecraft,
  repair = false,
  onProgress = () => {},
  download = http.download,
  listVersions = modrinth.listVersions,
  stallMs = STALL_MS,
}) {
  const result = { added: [], replaced: [], failed: [], off: [], on: [] };
  const missing = [];
  const pins = FILES[minecraft];
  await adoptPinned(modManager, pins, result);
  const present = await listWithMetadata(modManager);
  const replaceable = replaceableIds(present, pins);

  for (const [modId, pinned] of Object.entries(pins)) {
    const ours = present.filter((mod) => mod.performance && mod.performance.modId === modId);
    const own = present.some((mod) => !mod.performance && namesOf(mod.metadata).includes(modId));

    if (own && !replaceable.has(modId)) {
      await discard(modManager, ours);
      continue;
    }

    // 성능 모드끼리는 보지 않는다. Indium 이 받지 않는 판의 Sodium 을 다른 모드가 필요로 하면 Sodium 을 바꾸고 Indium 을 꺼 둔다 (followNeeds).
    const needs = present.filter((mod) => mod.enabled && !mod.performance && !replaceable.has(mod.metadata.id)).flatMap(({ metadata: { depends } }) => (depends && Object.hasOwn(depends, modId) ? [depends[modId]] : []));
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
    const intact = !own && same.length > 0 && !(repair && (await sha1OfFile(path.join(modManager.modsDir, same[0].fileName))) !== pin.sha1);

    if (intact) {
      await discard(modManager, ours.filter((mod) => mod !== same[0]));
    } else {
      // 다 받아 출처를 적을 때까지는 Fabric 과 목록이 읽지 않는 이름으로 둔다. 그 전에 런처가 꺼지면 사용자가 넣은 모드로 남기 때문이다.
      missing.push({ modId, pin, own, exists: own || ours.length > 0, title: MODS[modId].title, received: 0, file: path.join(modManager.modsDir, `${pin.fileName}.new`) });
    }
  }

  const total = missing.reduce((sum, item) => sum + item.pin.size, 0);
  const stalled = new AbortController();
  const timer = setTimeout(() => stalled.abort(), stallMs);

  await Promise.all(
    missing.map(async (item) => {
      try {
        await download(item.pin.url, item.file, {
          allowedHosts: DOWNLOAD_HOSTS,
          hashes: { sha1: item.pin.sha1, sha512: item.pin.sha512 },
          signal: stalled.signal,
          onProgress: (received) => {
            timer.refresh();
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
  clearTimeout(timer);

  // 사용자가 넣은 것은 모두 받았을 때만 바꾼다. 일부만 바꾸면 남은 것과 판이 맞지 않아 게임이 켜지지 않을 수 있다 (PAIR). 이미 있는 것은 두고 없던 것만 넣는다.
  const partial = missing.some(({ own }) => own) && missing.some(({ downloaded }) => !downloaded);

  // 출처 기록은 파일 하나를 읽고 고쳐 쓰므로 하나씩 넣는다.
  for (const item of missing.filter(({ downloaded }) => downloaded)) {
    try {
      if (partial && item.exists) {
        await fsp.rm(item.file, { force: true });
      } else {
        await place(modManager, item, result);
      }
    } catch {
      result.failed.push(item.title);
      await fsp.rm(item.file, { force: true }).catch(() => {});
    }
  }

  await settleClashes(modManager, result);
  await followNeeds(modManager);
  // 다시 켜진 Sodium 을 따라 켜진 Indium 도 함께 켤 수 없는 모드가 있는지 본다.
  await settleClashes(modManager, result);
  return result;
}

/** 사용자가 넣은 파일이 고정한 것과 똑같으면(이름과 해시) 받지도 지우지도 않고 런처의 것으로 적는다. */
async function adoptPinned(modManager, pins, result) {
  for (const { modId, fileName, performance } of await modManager.list()) {
    const pin = !performance && Object.hasOwn(pins, modId) ? pins[modId] : null;

    try {
      if (pin && baseName(fileName) === pin.fileName && (await sha1OfFile(path.join(modManager.modsDir, fileName))) === pin.sha1) {
        await modManager.record(pin.fileName, sourceOf(modId, pin));
        result.replaced.push({ title: MODS[modId].title, fileName, trashed: false });
      }
    } catch {
      // 읽거나 적지 못했으면 사용자의 것으로 남는다. 다음에 플레이할 때 다시 본다.
    }
  }
}

/** 사용자가 넣은 것이 있을 때 고정한 판으로 바꿔도 되는 성능 모드의 id. 그 모드를 대신하는 다른 모드(provides)가 있거나, 켜 둔 다른 모드와 함께 켤 수 없으면 뺀다. */
function replaceableIds(present, pins) {
  const others = present.filter((mod) => mod.enabled && !mod.performance && !Object.hasOwn(pins, mod.metadata.id));
  const ids = Object.entries(pins)
    .filter(([modId, pin]) => usableWith(others, modId, pin) && !present.some(({ performance, metadata }) => !performance && metadata.id !== modId && namesOf(metadata).includes(modId)))
    .map(([modId]) => modId);
  const together = PAIR.every((modId) => !Object.hasOwn(pins, modId) || ids.includes(modId));
  return new Set(together ? ids : ids.filter((modId) => !PAIR.includes(modId)));
}

/** 고정한 판을 켜 둔 다른 모드들과 함께 켤 수 있는지. 받기 전이라 jar 대신 고정 목록에 옮겨 적은 breaks 를 본다. */
function usableWith(others, modId, { modVersion, breaks: broken }) {
  const pinned = { id: modId, version: modVersion, breaks: { ...broken, ...MODS[modId].clashes } };
  return others.every(
    ({ metadata }) => !breaks(pinned, metadata) && !breaks(metadata, pinned) && !(metadata.depends && Object.hasOwn(metadata.depends, modId) && versionMeets(metadata.depends[modId], modVersion) === false),
  );
}

/** 목록과 함께 모드마다의 fabric.mod.json 정보(metadata)를 준다. 읽지 못한 파일은 빈 정보다. */
async function listWithMetadata(modManager) {
  const mods = await modManager.list();
  return Promise.all(mods.map(async (mod) => ({ ...mod, metadata: await modManager.metadataOf(mod.fileName).catch(() => ({})) })));
}

/**
 * 고정한 판으로는 안 될 때, 켜 둔 다른 모드들이 받는 가장 새 정식판을 Modrinth 에서 찾는다.
 * 목록에는 fabric.mod.json 의 버전이 없어서 파일 이름(sodium-fabric-0.9.4+mc26.3.jar, 옛 판은 sodium-fabric-mc1.20.1-0.5.3.jar)에서 읽는다. 없거나 묻지 못하면 null.
 */
async function findFitting(modId, minecraft, fits, listVersions) {
  const { projectId, title } = MODS[modId];

  try {
    for (const version of await listVersions(projectId, { minecraft })) {
      const { versionId, fileName, url, size, hashes } = await modrinth.describeVersion({ ...version, dependencies: [] }, title);
      const [, modVersion] = /(?:mc[\d.]+-)?(\d+\.\d.*)\.jar$/.exec(fileName) || [];

      if (version.version_type === 'release' && SAFE_FILE_NAME.test(fileName) && modVersion && size && hashes.sha1 && hashes.sha512 && fits(modVersion)) {
        return { modVersion, versionId, fileName, url, size, ...hashes };
      }
    }
  } catch {
    // 묻지 못하면 고정한 판을 쓴다. 필요한 판이 아니면 Fabric 이 까닭을 보여 준다.
  }

  return null;
}

/** 런처가 넣은 성능 모드의 출처 기록 */
function sourceOf(modId, { versionId }) {
  return { source: 'performance', modId, origin: 'modrinth', projectId: MODS[modId].projectId, versionId, title: MODS[modId].title };
}

/**
 * 받아 둔 파일을 목록에 올리고 예전 판을 치운다. 예전 판이 꺼져 있었으면 새 판도 끈다. 새 파일을 놓지 못하면 런처가 넣은 예전 판은 그대로 남는다.
 * 사용자가 넣은 것은 먼저 휴지통으로 보낸다. 보내지 못하면 여기서 멈추므로 같은 모드가 두 벌이 되지 않는다.
 */
async function place(modManager, { modId, pin, title, file }, result) {
  // 받는 동안 내 모드에서 켜거나 껐을 수 있으므로 지금 목록을 본다.
  const old = (await modManager.list()).filter((mod) => (mod.performance ? mod.performance.modId : mod.modId) === modId);
  const own = old.filter((mod) => !mod.performance);
  const ours = old.filter((mod) => mod.performance);
  const known = Boolean((await modManager.readIndex()).files[pin.fileName]);
  const off = old.length > 0 && !old.some((mod) => mod.enabled);
  const { clash, needs } = (off && own.length === 0 && ours.map((mod) => mod.performance).find((info) => info.clash || info.needs)) || {};
  const fileName = off ? `${pin.fileName}.disabled` : pin.fileName;

  for (const mod of own) {
    await modManager.moveToTrash(mod.fileName);
    result.replaced.push({ title, fileName: mod.fileName, trashed: true });
  }

  await modManager.record(pin.fileName, { ...sourceOf(modId, pin), ...(clash ? { clash } : {}), ...(needs ? { needs } : {}) });
  await fsp.rename(file, path.join(modManager.modsDir, fileName));
  await discard(modManager, ours.filter((mod) => mod.fileName !== fileName));

  if (old.length === 0 && !known) {
    result.added.push(title);
  }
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
    const { title, clashes } = MODS[mod.performance.modId];
    const known = { breaks: { ...mod.metadata.breaks, ...clashes } };
    // 켜 둔 다른 모드가 꼭 필요로 하면 꺼도 게임이 켜지지 않는다. 켜 둬야 Fabric 이 진짜 까닭(함께 켤 수 없는 판)을 보여 준다.
    const other = mod.performance.requiredBy ? undefined : others.find(({ metadata }) => breaks(known, metadata) || breaks(metadata, mod.metadata));

    try {
      if (mod.enabled && other) {
        await turnOff(modManager, mod, { clash: other.name });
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

/**
 * 다른 성능 모드가 있어야 켜지는 성능 모드(Indium 은 Sodium)를 그것에 맞춰 끄고 켠다. 없는데 켜 두면 Fabric 이 게임을 켜 주지 않는다.
 * 플레이할 때와 내 모드에서 켜고 끈 뒤에 부른다.
 */
async function followNeeds(modManager) {
  const mods = await listWithMetadata(modManager);

  for (const mod of mods.filter(({ performance }) => performance)) {
    const lacking = Object.entries(mod.metadata.depends || {}).find(
      ([id, condition]) =>
        Object.hasOwn(MODS, id) && !mods.some(({ enabled, metadata }) => enabled && namesOf(metadata).includes(id) && versionMeets(condition, metadata.version) !== false),
    );

    try {
      if (mod.enabled && lacking) {
        await turnOff(modManager, mod, { needs: MODS[lacking[0]].title });
      } else if (!mod.enabled && mod.performance.needs && !lacking) {
        await modManager.setEnabled(mod.fileName, true);
      }
    } catch {
      // 바꾸지 못한 파일은 그대로 둔다. 없는 모드는 Fabric 이 알려 준다.
    }
  }
}

/** 런처가 성능 모드를 끄고 까닭(clash 나 needs)을 적는다. 그 까닭이 없어지면 다시 켠다. */
async function turnOff(modManager, mod, reason) {
  await modManager.setEnabled(mod.fileName, false);
  await modManager.changeIndex((files) => Object.assign(files[baseName(mod.fileName)], reason));
}

/** 모드 a 가 모드 b 와 함께 켤 수 없다고 적어 두었는지 (fabric.mod.json 의 breaks). 모르는 꼴의 버전 조건이면 아니라고 본다. */
function breaks(a, b) {
  return namesOf(b).some((id) => a.breaks && Object.hasOwn(a.breaks, id) && versionMeets(a.breaks[id], b.version) === true);
}

/** 플레이할 때 런처가 넣어 주는 모드의 Modrinth 프로젝트. 다른 모드가 필요로 해도 따로 받지 않는다. */
const PERFORMANCE_PROJECTS = new Set(Object.values(MODS).map((mod) => mod.projectId));

module.exports = { PERFORMANCE_PROJECTS, ensurePerformanceMods, followNeeds };
