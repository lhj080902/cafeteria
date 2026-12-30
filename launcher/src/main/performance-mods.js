'use strict';

const fsp = require('node:fs/promises');
const path = require('node:path');
const { setTimeout: sleep } = require('node:timers/promises');
const { DOWNLOAD_HOSTS } = require('./constants');
const { renameOver } = require('./fs-util');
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
 * - 이미 있는 것은 모두 바꾸거나 모두 그대로 둔다 (swap). 하나라도 받지 못했거나 파일이 잠겨 있으면 아무것도 바꾸지 않고 다음에 플레이할 때 다시 한다.
 *   일부만 바꾸면 서로 판이 맞지 않아 게임이 켜지지 않을 수 있다. 없던 것은 저마다 따로 넣는다.
 * - 켜 둔 다른 모드와 함께 켤 수 없으면(fabric.mod.json 의 breaks. 그대로 두면 Fabric 이 게임을 켜 주지 않는다) 성능 모드 쪽을 끄고,
 *   그 모드가 없어지면 다시 켠다. 사용자가 직접 끈 것은 다시 켜지 않는다. 서로 적어 두지 않았지만 함께 켜면 게임이 켜지지 않는 모드는 목록의 clashes 에
 *   breaks 와 같은 꼴로 적는다 (Indium 의 fabric-api: 0.89.0 보다 옛 판에는 Indium 이 필요로 하는 렌더러 API 3.2 가 없다).
 *   다른 모드가 꼭 필요로 하는 것은 끄지 않지만, 충돌하는 모드가 대신할 것을 jar 안에 갖고 있으면(목록의 carriedBy. Embeddium 이 Sodium 을) 끈다.
 * - Indium 은 1.20.1 에만 넣는다 (목록의 minecraft). Sodium 0.5 가 켜져 있으면 Fabric API 의 렌더러가 꺼져서, 그것으로 그리는 모드가 제대로 보이지 않는다
 *   (CI 에서 봤다: Continuity 는 유리가 이어지지 않고, AE2 는 모델을 만들지 못한다). Indium 이 그 렌더러를 준다. Sodium 0.6 부터는 Sodium 에 들어 있다.
 *   Indium 은 Sodium 이 켜져 있을 때만 켤 수 있어서 Sodium 을 따라 켜고 끈다 (followNeeds).
 * - 받지 못해도 플레이는 막지 않는다. 다음에 플레이할 때 다시 받는다.
 */

/**
 * @typedef {object} PerformanceResult
 * @property {string[]} added 이 프로필에 처음 넣은 모드의 이름 (새 판으로 바꾼 것은 세지 않는다)
 * @property {{title: string, fileName: string, trashed: boolean|null}[]} replaced 사용자가 넣은 것을 런처의 것으로 바꾼 모드. fileName 은 바꾸기 전의 파일이다.
 *   trashed 는 휴지통으로 보냈으면 true, 보내지 못해서 꺼 두었으면 false, 똑같은 파일이라 그대로 쓰면 null
 * @property {string[]} kept 파일을 바꿀 수 없어서(다른 프로그램이 쓰는 중) 이미 있던 것을 그대로 둔 모드의 이름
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
  const result = { added: [], replaced: [], kept: [], failed: [], off: [], on: [] };
  const work = [];
  const pins = FILES[minecraft];
  const replaceable = replaceableIds(await listWithMetadata(modManager), pins);
  await adoptPinned(modManager, pins, replaceable, result);
  const present = await listWithMetadata(modManager);
  const others = othersOf(present, replaceable);

  for (const [modId, pinned] of isUnsure(present) ? [] : Object.entries(pins)) {
    const ours = present.filter((mod) => mod.performance && mod.performance.modId === modId);
    const rivals = rivalsOf(present, modId, pins);

    if (rivals.length > 0 && !replaceable.has(modId)) {
      continue;
    }

    // 성능 모드끼리는 보지 않는다. Indium 이 받지 않는 판의 Sodium 을 다른 모드가 필요로 하면 Sodium 을 바꾸고 Indium 을 꺼 둔다 (followNeeds).
    const fits = ({ modVersion }) => !misfit(others, (mod) => accepts(mod, modId, modVersion));
    const pinFits = fits(pinned);
    let pin = pinned;

    if (!usableWith(others, pinnedInfo(modId, pinned))) {
      // 다른 모드가 고정한 판을 받지 않으면 받는 판을 쓴다. 고정한 판이 다른 모드를 거절하면(런처가 판을 올린 뒤의 옛 Iris 처럼) 거절하지 않는 지금 것을 둔다.
      const kept = ours.find((mod) => (pinFits ? usableWith(others, withClashes(modId, mod.metadata)) : fits({ modVersion: mod.metadata.version })));
      const find = (...wants) => findRelease(modId, minecraft, listVersions, wants);
      // 켜 둔 것이 두 판이어도 둘 다 받는지
      const fitsAll = ({ modVersion }) => others.every((mod) => accepts(mod, modId, modVersion));

      if (kept) {
        // 설치 복구는 그 판의 해시를 물어 견준다. 묻지 못하면 그대로 둔다.
        pin = repair && (await find(({ fileName }) => fileName === baseName(kept.fileName)));
      } else if (!fitsAll(pinned)) {
        pin = (await (pinFits ? find(fitsAll) : find(fitsAll, fits))) || pinned;
      }

      if (!pin) {
        await discard(modManager, ours.filter((mod) => mod !== kept));
        continue;
      }
    }

    const same = currentOf(ours, pin);
    const intact = same && !(repair && (await sha1OfFile(path.join(modManager.modsDir, same.fileName))) !== pin.sha1);

    // 온전한 이쪽 것 하나만 있으면 할 일이 없다.
    if (!intact || rivals.length + ours.length > 1) {
      // 다 받아 출처를 적을 때까지는 Fabric 과 목록이 읽지 않는 이름으로 둔다. 그 전에 런처가 꺼지면 사용자가 넣은 모드로 남기 때문이다.
      work.push({ modId, pin, title: MODS[modId].title, exists: rivals.length + ours.length > 0, received: 0, file: intact ? null : path.join(modManager.modsDir, `${pin.fileName}.new`) });
    }
  }

  const missing = work.filter(({ file }) => file);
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
      } catch {
        item.failed = true;
        result.failed.push(item.title);
      }
    }),
  );
  clearTimeout(timer);

  // 받는 동안 내 모드에서 다른 모드를 켰거나 같은 모드를 넣었을 수 있으므로, 바꿔도 되는지 다시 본다.
  const now = await listWithMetadata(modManager);
  const allowed = replaceableIds(now, pins);
  const ready = ({ modId, failed }) => !failed && !isUnsure(now) && (allowed.has(modId) || rivalsOf(now, modId, pins).length === 0);
  const existing = work.filter(({ exists }) => exists);

  for (const items of [existing.every(ready) ? existing : [], ...work.filter((item) => !item.exists && ready(item)).map((item) => [item])]) {
    try {
      await swap(modManager, items, result);
    } catch {
      (items === existing ? result.kept : result.failed).push(...items.map(({ title }) => title));
    }
  }

  for (const { file } of missing) {
    await fsp.rm(file, { force: true }).catch(() => {});
  }

  await yieldToOwn(modManager, pins);
  await settleClashes(modManager, result);
  await followNeeds(modManager);
  // 다시 켜진 Sodium 을 따라 켜진 Indium 도 함께 켤 수 없는 모드가 있는지 본다.
  await settleClashes(modManager, result);
  return result;
}

/** 사용자가 넣은 파일이 고정한 것과 똑같으면(이름과 해시) 받지도 지우지도 않고 런처의 것으로 적는다. 같은 모드가 또 있으면 그것까지 치워야 하므로 바꾸는 쪽(swap)에 맡긴다. */
async function adoptPinned(modManager, pins, replaceable, result) {
  const mods = await modManager.list();

  for (const modId of replaceable) {
    const pin = pins[modId];
    const [mod, ...others] = mods.filter((candidate) => isCopy(candidate, modId, pin));

    try {
      if (mod && others.length === 0 && !mod.performance && baseName(mod.fileName) === pin.fileName && (await sha1OfFile(path.join(modManager.modsDir, mod.fileName))) === pin.sha1) {
        await modManager.record(pin.fileName, sourceOf(modId, pin));
        result.replaced.push({ title: MODS[modId].title, fileName: mod.fileName, trashed: null });
      }
    } catch {
      // 읽거나 적지 못했으면 사용자의 것으로 남는다. 다음에 플레이할 때 다시 본다.
    }
  }
}

/**
 * 바꿀 수 없어서 사용자의 것을 쓰는 모드는 이쪽 것을 치운다. 사용자의 것이 꺼져 있거나 쓸 수 없는 판이면 Fabric 은 이쪽 것을 쓰고 있다.
 * 치우면 켜지던 게임이 켜지지 않으므로 둔다. 쓸 수 있는지는 함께 켜는 Sodium 의 판에도 달려 있어서 다 넣고 바꾼 뒤에 본다.
 */
async function yieldToOwn(modManager, pins) {
  const present = await listWithMetadata(modManager);
  const replaceable = replaceableIds(present, pins);
  const others = othersOf(present, replaceable);

  for (const modId of isUnsure(present) ? [] : Object.keys(pins).filter((id) => !replaceable.has(id))) {
    if (rivalsOf(present, modId, pins).some((mod) => mod.enabled && (mod.modId !== modId || (isUsable(others, mod) && !lackingOf(present, mod))))) {
      await discard(modManager, present.filter((mod) => mod.performance && mod.performance.modId === modId));
    }
  }
}

/** 사용자가 넣은 것이 있을 때 고정한 판으로 바꿔도 되는 성능 모드의 id. 그 모드를 대신하는 다른 모드(provides)가 있거나, 켜 둔 다른 모드와 함께 켤 수 없으면 뺀다. */
function replaceableIds(present, pins) {
  if (isUnsure(present)) {
    return new Set();
  }

  const others = othersOf(present, new Set(Object.keys(pins)));
  const ids = Object.keys(pins).filter((modId) => usableWith(others, pinnedInfo(modId, pins[modId])) && rivalsOf(present, modId, pins).every((mod) => mod.modId === modId));
  const together = PAIR.every((modId) => !Object.hasOwn(pins, modId) || ids.includes(modId));
  return new Set(together ? ids : ids.filter((modId) => !PAIR.includes(modId)));
}

/** 고정한 판의 정보. 받기 전이라 jar 대신 고정 목록에 옮겨 적은 breaks 를 본다. */
function pinnedInfo(modId, { modVersion, breaks }) {
  return withClashes(modId, { id: modId, version: modVersion, breaks });
}

/** 성능 모드의 정보에, 서로 적어 두지 않은 충돌(목록의 clashes)을 breaks 로 더한 것 */
function withClashes(modId, metadata) {
  return { ...metadata, breaks: { ...metadata.breaks, ...MODS[modId].clashes } };
}

/** 사용자가 넣은 그 모드와, 그 모드를 대신한다고 적은(provides) 다른 모드. 다른 성능 모드가 대신하는 것(Sodium 0.6 의 Indium)은 그 모드와 함께 바뀌므로 치지 않는다. */
function rivalsOf(present, modId, pins) {
  return present.filter((mod) => !mod.performance && namesOf(mod.metadata).includes(modId) && (mod.modId === modId || !Object.hasOwn(pins, mod.modId)));
}

/** 사용자가 켜 둔 모드들. 런처의 것으로 바뀔 모드(ids)는 뺀다. */
function othersOf(present, ids) {
  return present.filter((mod) => mod.enabled && !mod.performance && !ids.has(mod.modId));
}

/**
 * 잠겨서 읽지 못한 모드가 있는지. 무슨 모드인지 모르면 무엇과 함께 켤 수 있는지, 사용자가 꺼 둔 같은 모드는 아닌지도 모르므로,
 * 그때는 넣지도 바꾸지도 다시 켜지도 않고 다음 플레이에 맡긴다.
 */
function isUnsure(mods) {
  return mods.some(({ metadata }) => metadata.unreadable);
}

/** 그 정보(fabric.mod.json 의 id, version, breaks)의 모드를 다른 모드들과 함께 켤 수 있는지 */
function usableWith(others, metadata) {
  return !misfit(others, (other) => accepts(other, metadata.id, metadata.version) && !breaks(metadata, other.metadata) && !breaks(other.metadata, metadata));
}

/** 켜 둔 그 파일을 Fabric 이 쓸 수 있는지. 다른 Minecraft 버전용은 같은 모드의 다른 판이 있으면 쓰이지 않는다. */
function isUsable(others, mod) {
  return mod.problem !== 'other-game' && usableWith(others, mod.metadata);
}

/** 그 모드가 필요로 하는 성능 모드의 판(depends)에 맞는지. 적지 않았거나 모르는 꼴의 조건이면 맞는다고 본다. */
function accepts({ metadata: { depends } }, modId, version) {
  return !(depends && Object.hasOwn(depends, modId)) || versionMeets(depends[modId], version) !== false;
}

/** 맞지 않는 모드. 같은 모드를 두 판 켜 두었으면 Fabric 이 맞는 쪽을 골라 쓰므로, 하나라도 맞으면 그 모드는 맞는 것이다. */
function misfit(mods, fits) {
  return mods.find((mod) => !fits(mod) && !mods.some((twin) => twin.modId && twin.modId === mod.modId && twin.problem !== 'other-game' && fits(twin)));
}

/** 켜 둔 것 가운데 그 id 의 모드로 쓰이는 것. 두 판을 켜 두었으면 Fabric 은 다른 모드들과 맞는 판을 쓰므로 맞지 않는 판은 뺀다. */
function inUse(mods, id) {
  const copies = mods.filter(({ enabled, metadata }) => enabled && namesOf(metadata).includes(id));
  const usable = copies.filter((mod) => isUsable(othersOf(mods, new Set([id])), mod));
  return usable.length > 0 ? usable : copies;
}

/** 그 모드가 필요로 하는데(depends) 맞는 판이 쓰이고 있지 않은 성능 모드의 id */
function lackingOf(mods, { metadata: { depends = {} } }) {
  return Object.keys(depends).find((id) => Object.hasOwn(MODS, id) && !inUse(mods, id).some(({ metadata }) => versionMeets(depends[id], metadata.version) !== false));
}

/** 목록과 함께 모드마다의 fabric.mod.json 정보(metadata)를 준다. 그사이 없어진 파일은 읽지 못한 것으로 친다. */
async function listWithMetadata(modManager) {
  const mods = await modManager.list();
  return Promise.all(
    mods.map(async (mod) => {
      const metadata = await modManager.metadataOf(mod.fileName).catch(() => ({ unreadable: true }));
      return { ...mod, modId: metadata.id, metadata, performance: (await isAmbiguous(modManager, mods, mod)) ? null : mod.performance };
    }),
  );
}

/**
 * 런처의 것으로 적혀 있지만, 이름이 같은 다른 파일(켜진 것과 꺼진 것)이 있어서 출처 기록 하나가 어느 쪽의 것인지 모르는지.
 * 하나는 사용자가 넣은 것이므로 둘 다 사용자의 것으로 친다. 그래야 치울 때 지우지 않고 휴지통으로 보낸다. 내용이 같으면 상관없다.
 */
async function isAmbiguous(modManager, mods, mod) {
  const twin = mod.performance && mods.find((other) => other !== mod && baseName(other.fileName) === baseName(mod.fileName));

  if (!twin) {
    return false;
  }

  const [hash, twinHash] = await Promise.all([mod, twin].map(({ fileName }) => sha1OfFile(path.join(modManager.modsDir, fileName)).catch(() => null)));
  return !hash || hash !== twinHash;
}

/**
 * 고정한 판으로는 안 될 때 쓰는 다른 정식판을 Modrinth 에서 찾는다. 조건(wants)을 앞에서부터 보고, 그 조건에 맞는 것 가운데 가장 새것을 준다.
 * 목록에는 fabric.mod.json 의 버전이 없어서 파일 이름(sodium-fabric-0.9.4+mc26.3.jar, 옛 판은 sodium-fabric-mc1.20.1-0.5.3.jar)에서 읽는다. 없거나 묻지 못하면 null.
 */
async function findRelease(modId, minecraft, listVersions, wants) {
  const { projectId, title } = MODS[modId];
  const releases = [];

  try {
    for (const version of await listVersions(projectId, { minecraft })) {
      const { versionId, fileName, url, size, hashes } = await modrinth.describeVersion({ ...version, dependencies: [] }, title);
      const [, modVersion] = /(?:mc[\d.]+-)?(\d+\.\d.*)\.jar$/.exec(fileName) || [];

      if (version.version_type === 'release' && SAFE_FILE_NAME.test(fileName) && modVersion && size && hashes.sha1 && hashes.sha512) {
        releases.push({ modVersion, versionId, fileName, url, size, ...hashes });
      }
    }
  } catch {
    // 묻지 못하면 고정한 판을 쓴다. 필요한 판이 아니면 Fabric 이 까닭을 보여 준다.
  }

  return wants.map((matches) => releases.find(matches)).find(Boolean) || null;
}

/** 런처가 넣은 성능 모드의 출처 기록 */
function sourceOf(modId, { versionId }) {
  return { source: 'performance', modId, origin: 'modrinth', projectId: MODS[modId].projectId, versionId, title: MODS[modId].title };
}

/** 켜진 것(이름.jar)과 꺼진 것(이름.jar.disabled)은 출처 기록 하나를 함께 쓴다. Windows 는 파일 이름의 대소문자를 가리지 않는다. */
function sameName(a, b) {
  return baseName(a).toLowerCase() === baseName(b).toLowerCase();
}

/** 그 성능 모드의 파일인지. 사용자가 넣은 것은 모드 id 로 본다. 받다 만 파일처럼 id 를 읽을 수 없어도 고정한 파일의 이름이면 그 모드로 친다. */
function isCopy(mod, modId, pin) {
  return mod.performance ? mod.performance.modId === modId : mod.modId === modId || sameName(mod.fileName, pin.fileName);
}

/** 런처가 넣은 것 가운데 그 판의 파일. 켜진 것과 꺼진 것이 함께 있으면 켜진 쪽이다. */
function currentOf(ours, pin) {
  const [enabled, disabled] = [pin.fileName, `${pin.fileName}.disabled`].map((name) => ours.find((mod) => mod.fileName === name));
  return enabled || disabled;
}

/**
 * 새 파일을 놓고 예전 것(사용자가 넣은 것과 런처의 옛 판)을 치운다. 예전 것이 모두 꺼져 있었으면 새것도 끈다. file 이 없는 것은 이미 있는 런처의 파일을 쓴다.
 *
 * 모두 바꾸거나 모두 그대로 둔다. 먼저 이름만 바꿔 가며 새것을 놓고 예전 것을 끄다가, 하나라도 막히면(백신이나 게임이 잡고 있는 파일 등) 거꾸로 되돌리고 던진다.
 * 되돌릴 수 없는 일(휴지통으로 보내기, 지우기)은 다 바꾼 뒤에 한다. 도중에 런처가 꺼져도 켜진 것은 켜진 채 남아 있어서 다음 플레이가 마저 한다.
 */
async function swap(modManager, items, result) {
  const done = [];
  const undo = [];
  const rename = async (from, to) => {
    const [source, target] = [from, to].map((name) => path.join(modManager.modsDir, name));
    await renameOver(source, target);
    undo.unshift(() => renameOver(target, source));
    return to;
  };

  try {
    for (const { modId, pin, title, file } of items) {
      // 받는 동안 내 모드에서 켜거나 껐을 수 있으므로 지금 목록을 본다.
      const copies = (await listWithMetadata(modManager)).filter((mod) => isCopy(mod, modId, pin));
      const current = file ? null : currentOf(copies.filter((mod) => mod.performance), pin);
      const old = copies.filter((mod) => mod !== current).map((mod) => ({ ...mod, now: mod.fileName }));
      const off = copies.length > 0 && !copies.some((mod) => mod.enabled);
      const { clash, needs } = (off && copies.map((mod) => mod.performance).find((info) => info && (info.clash || info.needs))) || {};
      const fileName = off ? `${pin.fileName}.disabled` : pin.fileName;
      const before = (await modManager.readIndex()).files[pin.fileName];

      // 새 파일의 자리에 있는 것과, 출처 기록을 함께 쓰게 될 사용자의 파일은 이름을 바꿔 비켜 둔다.
      for (const mod of old.filter((candidate) => (candidate.performance ? candidate.fileName === fileName : sameName(candidate.fileName, pin.fileName)))) {
        mod.now = await rename(mod.now, await vacantName(modManager, mod.now));
      }

      await modManager.record(pin.fileName, { ...sourceOf(modId, pin), ...(clash ? { clash } : {}), ...(needs ? { needs } : {}) });
      undo.unshift(() => modManager.changeIndex((files) => (before ? Object.assign(files, { [pin.fileName]: before }) : delete files[pin.fileName])));

      if (!current || current.fileName !== fileName) {
        await rename(current ? current.fileName : path.basename(file), fileName);
      }

      for (const mod of old.filter((candidate) => candidate.enabled)) {
        mod.now = await rename(mod.now, await vacantName(modManager, `${mod.now}.disabled`));
      }

      done.push({ title, old, isNew: copies.length === 0 && !before });
    }
  } catch (error) {
    for (const step of undo) {
      // 되돌리지 못하면 사용자의 모드가 꺼진 채 남는다. 잠깐 잡혀 있는 것일 수 있으므로 조금 뒤에 한 번 더 해 본다.
      await step().catch(() => sleep(1000).then(step)).catch(() => {});
    }

    throw error;
  }

  for (const { title, old, isNew } of done) {
    for (const mod of old.filter((candidate) => !candidate.performance)) {
      // 보내지 못하면(휴지통이 없는 드라이브 등) 꺼진 채 남는다. 다음 플레이에 다시 보내 보고, 그때는 바뀐 것이 없으므로 알리지 않는다.
      const trashed = await modManager.moveToTrash(mod.now).then(() => true, () => false);

      if (trashed || mod.enabled) {
        result.replaced.push({ title, fileName: mod.fileName, trashed });
      }
    }

    await discard(modManager, old.filter((mod) => mod.performance).map((mod) => ({ fileName: mod.now })));

    if (isNew) {
      result.added.push(title);
    }
  }
}

/** mods 폴더에 아직 없는 파일 이름. 이미 있으면 번호를 붙인다: "이름.jar" → "이름 (1).jar" */
async function vacantName(modManager, wanted) {
  const taken = new Set((await modManager.fileNames()).map((name) => name.toLowerCase()));
  const [, stem, suffix] = /^(.*?)(\.jar(?:\.disabled)?)$/i.exec(wanted);
  let name = wanted;

  for (let number = 1; taken.has(name.toLowerCase()); number += 1) {
    name = `${stem} (${number})${suffix}`;
  }

  return name;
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
    const { title, carriedBy = [] } = MODS[mod.performance.modId];
    const known = withClashes(mod.performance.modId, mod.metadata);
    const clashing = misfit(others, ({ metadata }) => !breaks(known, metadata) && !breaks(metadata, mod.metadata));
    // 켜 둔 다른 모드가 꼭 필요로 하면 꺼도 게임이 켜지지 않는다. 켜 둬야 Fabric 이 진짜 까닭(함께 켤 수 없는 판)을 보여 준다.
    const other = mod.performance.requiredBy && !(clashing && carriedBy.includes(clashing.modId)) ? undefined : clashing;

    try {
      if (mod.enabled && other) {
        await turnOff(modManager, mod, { clash: other.name });
        result.off.push({ title, other: other.name });
      } else if (!mod.enabled && mod.performance.clash && !other && !isUnsure(mods)) {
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
    const lacking = lackingOf(mods, mod);

    try {
      if (mod.enabled && lacking) {
        await turnOff(modManager, mod, { needs: MODS[lacking].title });
      } else if (!mod.enabled && mod.performance.needs && !lacking && !isUnsure(mods)) {
        await modManager.setEnabled(mod.fileName, true);
      }
    } catch {
      // 바꾸지 못한 파일은 그대로 둔다. 없는 모드는 Fabric 이 알려 준다.
    }
  }
}

/**
 * 런처가 성능 모드를 끄고 까닭(clash 나 needs)을 적는다. 그 까닭이 없어지면 다시 켠다.
 * 까닭부터 적는다. 끈 뒤에 적다가 막히면 사용자가 끈 것으로 보여서 다시 켜지지 않는다.
 */
async function turnOff(modManager, mod, reason) {
  await modManager.changeIndex((files) => Object.assign(files[baseName(mod.fileName)], reason));

  try {
    await modManager.switchFile(mod.fileName, false);
  } catch (error) {
    await modManager.forgetTurnedOff(mod.fileName);
    throw error;
  }
}

/** 모드 a 가 모드 b 와 함께 켤 수 없다고 적어 두었는지 (fabric.mod.json 의 breaks). 모르는 꼴의 버전 조건이면 아니라고 본다. */
function breaks(a, b) {
  return namesOf(b).some((id) => a.breaks && Object.hasOwn(a.breaks, id) && versionMeets(a.breaks[id], b.version) === true);
}

/** 플레이할 때 런처가 넣어 주는 모드의 Modrinth 프로젝트. 다른 모드가 필요로 해도 따로 받지 않는다. */
const PERFORMANCE_PROJECTS = new Set(Object.values(MODS).map((mod) => mod.projectId));

module.exports = { PERFORMANCE_PROJECTS, ensurePerformanceMods, followNeeds };
