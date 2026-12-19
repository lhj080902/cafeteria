'use strict';

const crypto = require('node:crypto');
const fsp = require('node:fs/promises');
const path = require('node:path');
const { setTimeout: delay } = require('node:timers/promises');
const { LauncherError } = require('./errors');
const { markerSaysRunning } = require('./game-running');
const { writeFileAtomic } = require('./fs-util');
const { folderNameFor, MAX_PROFILES, PROFILE_FILE } = require('./profiles');

/**
 * 프로필끼리 같이 쓰는 것 (데이터 폴더가 기본 게임 폴더와 같은 곳일 때). 옛 게임 폴더에서 옮기지 않는다.
 * optifine 은 받아 둔 옵티파인 파일이 있는 곳으로, 모든 옵티파인 프로필이 같이 쓴다.
 */
const SHARED_ENTRIES = ['libraries', 'assets', 'runtime', 'versions', 'profiles', 'optifine'];
/** 1.x 런처는 1.21.4 Fabric 만 띄웠다. 옛 게임 폴더는 이 프로필이 된다. */
const FIRST_PROFILE = { name: '1.21.4 Fabric', minecraft: '1.21.4', loader: 'fabric' };
/** 처음 켤 때 열 수 없던 설정의 게임 폴더를 나중에 더하는 프로필 (그때 만든 FIRST_PROFILE 과 이름이 겹치지 않게). */
const RECONNECTED_PROFILE = { ...FIRST_PROFILE, name: `${FIRST_PROFILE.name} (예전 폴더)` };
/**
 * 그 폴더를 다시 읽어 볼 때 답을 기다리는 시간. 연결이 끊긴 네트워크 폴더·드라이브는 OS 가 포기할 때까지 수십 초가 걸릴 수 있는데,
 * 시작할 때 창을 띄우기 전에 보므로 그동안 런처 창이 뜨지 않는다.
 */
const RECONNECT_WAIT_MS = 3000;
/** 옮기기 기록 (profiles/ 안). 첫 이름 바꾸기 전에 쓰고, 이름을 하나 바꿀 때마다 고친다. */
const JOURNAL_FILE = '.migration.json';
/**
 * 옮기는 동안 항목을 모아 두는 profiles/ 아래 폴더의 이름 앞부분. 프로필 정보 파일은 맨 끝에 옮기므로 그 전까지는 저장소가 이 폴더를
 * 프로필로 읽지 않는다 (도중에 꺼지거나 되돌리지 못해도 반쯤 옮긴 폴더가 프로필로 나타나지 않는다). 다 모이면 한 번에 최종 이름으로 바꾼다.
 * 프로필 정보 파일까지 옮긴 뒤 최종 이름으로 바꾸기 전에 멈추면 저장소가 이 폴더를 프로필로 읽는다. 그동안은 플레이와 프로필 지우기를
 * 막는다 (assertMigrationFinished).
 */
const STAGING_PREFIX = '.migrating-';
const FASTPACK_RECORD = path.join('config', 'fastpack-lastpack.properties');
/** 잠금 때문에 잠시 실패하는 이름 바꾸기(백신, 색인, 열린 로그 파일)는 조금씩 더 기다리며 다시 한다. 한 항목에 모두 1초. */
const RETRY_CODES = ['EPERM', 'EBUSY', 'EACCES'];
const RETRY_DELAYS = [100, 300, 600];
const FORMAT = 1;
const LOG = '[migration]';

/** 같은 폴더인가 (끝의 구분자는 무시하고, Windows 는 대소문자를 가리지 않는다). */
function samePath(a, b) {
  const left = path.resolve(a);
  const right = path.resolve(b);
  return process.platform === 'win32' ? left.toLowerCase() === right.toLowerCase() : left === right;
}

function errorCode(error) {
  return (error && (error.code || error.name)) || 'ERROR';
}

/** 그 자리에 무엇이든 있는가 (링크는 따라가지 않는다). 없다고 확인될 때만 false 이고, 볼 수 없으면 있다고 친다. */
async function present(file) {
  try {
    await fsp.lstat(file);
    return true;
  } catch (error) {
    return error.code !== 'ENOENT' && error.code !== 'ENOTDIR';
  }
}

function isShared(name) {
  // Windows 의 이름은 대소문자를 가리지 않는다. 같이 쓰는 폴더를 옮기는 일이 없게 늘 소문자로 견준다.
  return SHARED_ENTRIES.includes(name.toLowerCase());
}

/** 이름 순서. 단 프로필 정보 파일은 맨 끝에 옮긴다: 마지막 순간까지 옛 폴더가 그 프로필의 폴더로 읽히게. */
function moveOrder(a, b) {
  if ((a === PROFILE_FILE) !== (b === PROFILE_FILE)) {
    return a === PROFILE_FILE ? 1 : -1;
  }

  return a < b ? -1 : Number(a > b);
}

/** 옛 게임 폴더나 옮기던 폴더 안의 항목 이름 (같이 쓰는 것을 뺀 모든 파일과 폴더). 폴더가 없으면 빈 목록. */
async function entriesIn(dir) {
  let names;

  try {
    names = await fsp.readdir(dir);
  } catch (error) {
    if (error.code === 'ENOENT') {
      return [];
    }

    throw error;
  }

  return names.filter((name) => !isShared(name)).sort(moveOrder);
}

/**
 * 이름을 바꿔 옮긴다. rename 은 받는 자리의 파일을 말없이 덮어쓰므로, 받는 자리에 무엇이 있으면 옮기지 않고 실패한다.
 * 잠금 오류(RETRY_CODES)는 조금씩 더 기다리며 몇 번 다시 해 본다. 다른 오류는 바로 실패한다.
 */
async function moveEntry(ctx, from, to) {
  for (let attempt = 0; ; attempt += 1) {
    if (await present(to)) {
      throw Object.assign(new Error(`이미 있습니다: ${path.basename(to)}`), { code: 'EEXIST' });
    }

    try {
      await ctx.rename(from, to);
      return;
    } catch (error) {
      if (attempt === RETRY_DELAYS.length || !RETRY_CODES.includes(error.code)) {
        throw error;
      }

      await ctx.sleep(RETRY_DELAYS[attempt]);
    }
  }
}

function isEntryName(name) {
  return typeof name === 'string' && name !== '' && name !== '.' && name !== '..' && !/[\\/]/.test(name) && !isShared(name);
}

function isDirectChild(dir, root) {
  return typeof dir === 'string' && path.isAbsolute(dir) && samePath(path.dirname(dir), root);
}

function isValidJournal(data, root) {
  return Boolean(data) && typeof data === 'object' && data.format === FORMAT
    && isDirectChild(data.staging, root) && path.basename(data.staging).startsWith(STAGING_PREFIX)
    && (data.to === undefined || isDirectChild(data.to, root))
    && typeof data.profileId === 'string'
    && Array.isArray(data.entries)
    && data.entries.every((entry) => Boolean(entry) && isEntryName(entry.name) && typeof entry.moved === 'boolean'
      && (entry.from === undefined || isEntryName(entry.from)));
}

/**
 * 지난번 옮기기의 기록. 없으면 null. 깨졌거나 profiles/ 밖이나 같이 쓰는 폴더를 가리키면 따르지 않고
 * .migration.json.broken 으로 치워 둔다 (고쳐 쓴 기록이 아무 폴더나 옮기게 두지 않는다).
 */
async function readJournal({ store, journalFile, log }) {
  let data;

  try {
    data = JSON.parse(await fsp.readFile(journalFile, 'utf8'));
  } catch (error) {
    if (error.code === 'ENOENT') {
      return null;
    }

    if (!(error instanceof SyntaxError)) {
      throw error;
    }
  }

  if (isValidJournal(data, store.root)) {
    return data;
  }

  await fsp.rename(journalFile, `${journalFile}.broken`);
  log.warn(`${LOG} ${JOURNAL_FILE} 가 올바르지 않아 따르지 않고 ${JOURNAL_FILE}.broken 으로 치워 두었습니다`);
  return null;
}

/**
 * 기록을 임시 파일에 쓰고 디스크에 내린(fsync) 뒤 제자리로 바꾼다. 쓰는 중에 꺼져도 기록은 앞의 것이든 새것이든
 * 온전한 하나로 남는다 (내리지 않고 바꾸면 꺼진 뒤 기록이 비거나 0 으로 채워질 수 있다).
 */
async function writeJournal(file, plan) {
  const temporary = `${file}.${process.pid}.tmp`;

  try {
    const handle = await fsp.open(temporary, 'w');

    try {
      await handle.writeFile(JSON.stringify(plan, null, 2));
      await handle.sync();
    } finally {
      await handle.close();
    }

    await fsp.rename(temporary, file);
  } catch (error) {
    await fsp.rm(temporary, { force: true }).catch(() => {});
    throw error;
  }
}

/**
 * 2.0.0 으로 처음 켤 때 한 번: 옛 게임 폴더를 첫 프로필로 만든다. 런처를 막 켰을 때 부르므로 런처가 띄운 게임은 없고,
 * 게임이 켜져 있는지는 옛 폴더의 표지 파일로만 본다.
 *
 * - 프로필이 이미 있으면 none. 단 옮기기 기록이나 옮기던 폴더가 남았거나 옮기기를 미뤘으면 이어서 한다 (resumed).
 * - 설정에서 게임 폴더를 따로 정했으면 옮기지 않고 그 폴더를 external 프로필로 (external). 그 폴더를 열 수 없으면(드라이브가 연결돼 있지
 *   않음, 쓸 수 없음 등) 건드리지 않고 기본 위치에 빈 프로필을 만들고 그 폴더를 옮기기 상태에 적어 둔다 (unreachable). 다음 실행부터
 *   그 폴더를 읽을 수 있으면 external 프로필로 더한다 (adopted).
 * - 기본 위치에 옛 데이터가 없으면 빈 프로필 (fresh).
 * - 있으면 같이 쓰는 다섯 개를 뺀 모든 항목을 profiles/1.21.4-fabric 으로 옮긴다 (moved). 게임이 켜져 있으면 미루고 (pending),
 *   옮기다 실패하면 모두 되돌린다 (rolled-back). 미루거나 되돌리면 그 프로필은 옛 폴더를 그대로 쓰고, 다음 실행에서 다시 시도한다.
 * - 되돌리지도 못해 항목이 옛 폴더와 옮기던 폴더에 갈라져 남으면 결과와 저장소의 옮기기 상태에 incomplete: true 를 적는다.
 *   그 프로필로 게임을 켜면 안 된다 (빠진 항목을 게임이 옛 폴더에 새로 만든다).
 * - 옛 폴더와 옮기던 폴더 양쪽에 있는 항목은 옮기던 폴더의 것(먼저 옮긴 원래 데이터)을 그 이름으로 두고, 옛 폴더의 것은
 *   <이름>.conflict-<YYYYMMDD-HHmmss> 로 같이 옮긴다. 그 이름들을 결과의 conflicts 로 알린다 (없으면 conflicts 가 없다).
 *
 * @param {object} options
 * @param {import('./profiles').ProfileStore} options.store 읽어 둔 프로필 저장소 (root = <gameRoot>/profiles)
 * @param {string} options.gameRoot 기본 게임 폴더 (paths.defaultGameDir())
 * @param {string} options.legacyGameDir 설정의 gameDir (빈 문자열이면 기본 위치)
 * @param {string} options.legacyJavaPath 설정의 javaPath (첫 프로필로 옮긴다)
 * @param {(dir: string) => Promise<boolean>} [options.isLegacyRunning] 옛 폴더의 게임이 켜져 있는지
 * @param {(from: string, to: string) => Promise<void>} [options.rename] 항목을 옮길 때 쓰는 이름 바꾸기
 * @param {(ms: number) => Promise<void>} [options.sleep] 잠금 오류로 다시 해 보기 전에 기다리기
 * @param {(dir: string) => Promise<void>} [options.onMoved] 옛 폴더의 항목을 모두 옮기고 끝낸 뒤 새 폴더로 한 번 부른다 (오류를 내지 않아야 한다)
 * @returns {Promise<{ result: 'none'|'fresh'|'moved'|'external'|'unreachable'|'adopted'|'not-adopted'|'pending'|'resumed'|'rolled-back',
 *   profileId: string | null, incomplete?: true, conflicts?: string[] }>}
 */
async function migrateIfNeeded({
  store, gameRoot, legacyGameDir, legacyJavaPath,
  isLegacyRunning = (dir) => markerSaysRunning(dir), rename = fsp.rename, sleep = delay, log = console, onMoved = async () => {},
}) {
  const ctx = { store, gameRoot, isLegacyRunning, rename, sleep, log, onMoved, journalFile: path.join(store.root, JOURNAL_FILE) };
  const javaPath = legacyJavaPath || '';
  let journal = await readJournal(ctx);

  if (!journal) {
    // 기록이 깨졌거나 없어졌는데 옮기던 폴더가 남았으면 지난번 옮기기가 끝나지 않은 것이다. 그 폴더에서 이어 간다.
    const stagings = await leftoverStagings(store);

    if (stagings.length > 1) {
      // 어느 것을 이어야 할지 알 수 없다. 아무것도 옮기지 않고, 옛 폴더를 쓰는 프로필로 두되 게임은 켜지 못하게 한다.
      const profile = legacyProfile(store, gameRoot) || await adoptLegacy(store, gameRoot, javaPath);
      await store.setMigration({ state: 'pending', incomplete: true });
      log.error(`${LOG} 기록 없이 남은 옮기던 폴더가 ${stagings.length}개라 아무것도 옮기지 않았습니다`);
      return { result: 'rolled-back', profileId: profile.id, incomplete: true };
    }

    journal = stagings.length === 1 ? { format: FORMAT, staging: stagings[0], profileId: null, entries: [] } : null;
  }

  if (journal) {
    // 지난번에 옮기다 멈췄다 (런처가 꺼짐, 되돌리기 실패, 기록이 깨짐). 그 프로필이 목록에서 빠졌으면(profiles.json 이 깨짐) 다시 올린다.
    const profile = migratingProfile(store, gameRoot, journal) || await adoptLegacy(store, gameRoot, javaPath);
    return move(ctx, profile, journal, 'resumed');
  }

  if (!store.isEmpty()) {
    const migration = store.migration();

    if (migration?.unreachable) {
      return adoptReconnected(ctx, migration, javaPath);
    }

    const pending = migration?.state === 'pending' ? legacyProfile(store, gameRoot) : null;
    return pending ? move(ctx, pending, null, 'resumed') : { result: 'none', profileId: null };
  }

  const legacyDir = legacyGameDir ? path.resolve(legacyGameDir) : gameRoot;

  if (!samePath(legacyDir, gameRoot)) {
    // 사용자가 따로 정한 폴더는 남의 폴더 구조이므로 옮기지 않는다. cafeteria-profile.json 만 더해진다.
    let profile;

    try {
      profile = await store.adopt({ ...FIRST_PROFILE, javaPath, dir: legacyDir, external: true });
    } catch (error) {
      return startWithoutFolder(ctx, legacyDir, javaPath, error);
    }

    await store.setMigration({ state: 'done' });
    log.info(`${LOG} 설정에서 정한 게임 폴더를 옮기지 않고 그대로 프로필로 등록했습니다`);
    return { result: 'external', profileId: profile.id };
  }

  if ((await entriesIn(gameRoot)).length === 0) {
    const profile = await createFirstProfile(store, javaPath);
    await store.setMigration({ state: 'done' });
    log.info(`${LOG} 옮길 게임 데이터가 없어 빈 프로필 ${FIRST_PROFILE.name} 을 만들었습니다`);
    return { result: 'fresh', profileId: profile.id };
  }

  // 옛 폴더를 먼저 external 프로필로 올려 둔다. 미루거나 되돌리면 이 프로필이 옛 폴더를 그대로 쓴다.
  const profile = await adoptLegacy(store, gameRoot, javaPath);
  return move(ctx, profile, null, 'moved');
}

/** 기본 위치(profiles/1.21.4-fabric)에 빈 첫 프로필을 만든다. 옛 Java 경로가 있으면 그대로 가져온다. */
async function createFirstProfile(store, javaPath) {
  const profile = await store.create(FIRST_PROFILE);
  return javaPath ? store.update(profile.id, { javaPath }) : profile;
}

/**
 * 설정에서 정한 게임 폴더를 열 수 없다 (드라이브·네트워크 폴더가 연결돼 있지 않음, 그 자리에 파일이 있음, 쓸 수 없음 등). 그 폴더는
 * 건드리지 않고 기본 위치에 빈 첫 프로필을 만들어 런처를 쓸 수 있게 한다. 그 폴더는 옮기기 상태에 적어 두고 (profiles.json, 메인
 * 프로세스만 읽는다) 다음 실행부터 읽을 수 있게 되면 프로필로 더한다 (adoptReconnected).
 * 적어 두기를 먼저 한다: 프로필만 생기고 상태를 못 적은 채 꺼지면 다음 실행이 "프로필이 이미 있음" 으로 보고 그 폴더를 다시 보지 않는다.
 */
async function startWithoutFolder(ctx, dir, javaPath, error) {
  const { store, log } = ctx;
  log.warn(`${LOG} 설정에서 정한 게임 폴더를 열 수 없어(${errorCode(error)}) 그 폴더는 그대로 두고 기본 위치에 새 프로필을 만듭니다`);
  await store.setMigration({ state: 'done', unreachable: dir });
  const profile = await createFirstProfile(store, javaPath);
  return { result: 'unreachable', profileId: profile.id };
}

/**
 * 처음 켤 때 열 수 없던 설정의 게임 폴더(startWithoutFolder, migration.unreachable)를 이제 읽을 수 있으면 external 프로필로 더하고
 * 옮기기 상태에서 지운다. 아직 읽을 수 없거나(RECONNECT_WAIT_MS 안에 답이 없는 것 포함), 그 폴더의 게임이 켜져 있으면(옮기기와 같은 규칙)
 * 그대로 두고 다음 실행에서 다시 본다. 읽을 수 있는데 더하지 못하면(프로필이 가득 참, 같은 이름의 프로필, 폴더에 쓸 수 없음) 처음 한 번만
 * 알리고(not-adopted) 알렸음을 옮기기 상태에 적어 둔다 (notAdoptedShown). 그 뒤로는 알리지 않고 실행마다 다시 해 본다.
 * 한 번 실행에 한 번만 본다.
 */
async function adoptReconnected(ctx, migration, javaPath) {
  const { store, log } = ctx;
  const dir = migration.unreachable;

  if (!await readableSoon(dir) || await ctx.isLegacyRunning(dir)) {
    return { result: 'none', profileId: null };
  }

  let profile;

  try {
    profile = await store.adopt({ ...RECONNECTED_PROFILE, javaPath, dir, external: true });
  } catch (error) {
    log.warn(`${LOG} 다시 연결된 설정의 게임 폴더를 프로필로 더하지 못했습니다(${errorCode(error)}). 다음 실행에서 다시 해 봅니다`);

    if (migration.notAdoptedShown) {
      return { result: 'none', profileId: null };
    }

    await store.setMigration({ ...migration, notAdoptedShown: true });
    return { result: 'not-adopted', profileId: null };
  }

  await store.setMigration({ state: 'done' });
  log.info(`${LOG} 처음 켤 때 열 수 없던 설정의 게임 폴더를 프로필로 더했습니다`);
  return { result: 'adopted', profileId: profile.id };
}

/**
 * dir 을 RECONNECT_WAIT_MS 안에 읽을 수 있는지. 그 안에 답이 없으면 읽을 수 없는 것으로 본다. 기다리던 읽기는 나중에 끝나도 그 답을 버린다.
 */
async function readableSoon(dir) {
  let timer;
  const timeout = new Promise((resolve) => { timer = setTimeout(resolve, RECONNECT_WAIT_MS, false); });

  try {
    return await Promise.race([fsp.readdir(dir).then(() => true, () => false), timeout]);
  } finally {
    clearTimeout(timer);
  }
}

/**
 * 옮기기가 끝나지 않아 게임을 켜면 안 되는가 (플레이와 프로필 지우기를 막는다). 그대로 켜면 게임이 빠진 항목을 옛 폴더에 새로 만들어
 * 데이터가 두 곳으로 갈라진다.
 * - 항목이 갈라진 채 남았으면(incomplete) 막는다.
 * - 옮기기를 끝내지 않았는데(상태가 없거나 pending) 옮기기 기록이나 옮기던 폴더가 남았으면 막는다.
 * - 끝낸(done) 뒤에 남은 기록·옮기던 폴더는 보지 않는다: 옮기기도 그것을 이어서 옮길 것으로 보지 않는다 (지우지 못한 기록만 남은 것).
 *
 * @param {object | null} migration 저장소의 옮기기 상태 (store.migration())
 * @param {boolean} leftovers 옮기기 기록이나 옮기던 폴더가 남았는가 (hasUnfinishedMigration)
 */
function migrationBlocksPlay(migration, leftovers) {
  return migration?.incomplete === true || (migration?.state !== 'done' && leftovers);
}

/** assertMigrationFinished 가 거절한 일. */
const REFUSED = { play: '게임을 켜지 않았습니다', remove: '프로필을 삭제하지 않았습니다' };

/**
 * 옮기기가 끝나지 않았으면(migrationBlocksPlay) 플레이와 프로필 지우기를 MIGRATION_UNFINISHED 로 거절한다. 다음에 런처를 켤 때 이어서 옮긴다.
 * 지우기도 막는 까닭: 프로필 정보 파일까지 옮긴 옮기던 폴더(.migrating-*)는 저장소가 프로필로 읽어서, 지우면 옮긴 데이터가 휴지통으로 간다.
 *
 * @param {import('./profiles').ProfileStore} store
 * @param {string} gameRoot 기본 게임 폴더 (paths.defaultGameDir())
 * @param {'play'|'remove'} action
 */
async function assertMigrationFinished(store, gameRoot, action) {
  if (migrationBlocksPlay(store.migration(), await hasUnfinishedMigration(gameRoot))) {
    throw new LauncherError(
      'MIGRATION_UNFINISHED',
      `옛 게임 폴더를 프로필 폴더로 옮기는 일이 끝나지 않아 ${REFUSED[action]}. 게임과 탐색기를 닫고 런처를 다시 켜면 이어서 옮깁니다.`,
    );
  }
}

/** 옮기기 결과 가운데 사용자에게 알릴 것 (한국어). 경로는 넣지 않는다 (같이 옮긴 항목은 이름만). */
function migrationNotices({ result, incomplete, conflicts }) {
  const notices = [];

  if (incomplete) {
    notices.push('옛 게임 폴더를 프로필 폴더로 옮기다가 일부를 되돌리지 못했습니다. 데이터가 두 곳에 나뉘어 있어 게임을 켜지 못하게 막아 두었습니다. 게임과 탐색기를 닫고 런처를 다시 켜면 이어서 옮깁니다.');
  } else if (result === 'rolled-back') {
    notices.push('옛 게임 폴더를 프로필 폴더로 옮기지 못해 모두 되돌려 두었습니다. 다음에 런처를 켤 때 다시 옮겨 봅니다.');
  } else if (result === 'pending') {
    notices.push('게임이 켜져 있어서 옛 게임 폴더를 프로필 폴더로 옮기지 않았습니다. 게임을 끄고 런처를 다시 켜면 옮깁니다.');
  } else if (result === 'unreachable') {
    notices.push('설정에 정해 둔 게임 폴더를 열 수 없어서 새 기본 프로필을 만들었습니다. 그 폴더의 파일은 건드리지 않았습니다. 폴더를 다시 연결하면 다음에 런처를 켤 때 프로필로 추가합니다.');
  } else if (result === 'adopted') {
    notices.push('예전 게임 폴더를 찾아서 프로필로 추가했습니다.');
  } else if (result === 'not-adopted') {
    notices.push(`예전 게임 폴더를 프로필로 추가하지 못했습니다. 프로필이 ${MAX_PROFILES}개이거나, 이름이 '${RECONNECTED_PROFILE.name}' 인 프로필이 있거나, 폴더에 쓸 수 없습니다. 원인을 없애면 다음에 런처를 켤 때 다시 추가합니다.`);
  }

  if (conflicts && conflicts.length > 0) {
    notices.push(`옛 게임 폴더를 옮기는 동안 게임이 다시 만든 항목은 덮어쓰지 않고 이름을 바꿔 프로필 폴더에 함께 옮겨 두었습니다. 필요한 내용이 있으면 직접 옮겨 주세요.\n${conflicts.join('\n')}`);
  }

  return notices;
}

/**
 * 옮기기가 끝나지 않고 남았는지: profiles/.migration.json 이나 profiles/.migrating-* 폴더가 있으면 true.
 * 그동안 게임을 켜면 게임이 빠진 항목을 옛 폴더에 새로 만들어 데이터가 갈라지므로, 플레이를 막는 데 쓴다.
 * profiles 폴더를 읽을 수 없으면 끝났다고 칠 수 없어서 true.
 *
 * @param {string} gameRoot 기본 게임 폴더 (paths.defaultGameDir())
 * @returns {Promise<boolean>}
 */
async function hasUnfinishedMigration(gameRoot) {
  const root = path.join(gameRoot, 'profiles');

  if (await present(path.join(root, JOURNAL_FILE))) {
    return true;
  }

  let entries;

  try {
    entries = await fsp.readdir(root, { withFileTypes: true });
  } catch (error) {
    return error.code !== 'ENOENT' && error.code !== 'ENOTDIR';
  }

  return entries.some((entry) => entry.isDirectory() && entry.name.startsWith(STAGING_PREFIX));
}

/** 옛 폴더를 쓰는 external 프로필. */
function legacyProfile(store, gameRoot) {
  return store.list().find((profile) => profile.external && samePath(profile.dir, gameRoot)) || null;
}

/**
 * 옮기는 중인 프로필: 기록의 id, 옮기던 폴더에서 읽힌 프로필(프로필 정보 파일까지 옮긴 뒤), 옛 폴더를 쓰는 프로필 순.
 * 프로필 정보 파일을 옮긴 뒤에는 저장소가 옛 폴더 항목을 새 id 의 못 쓰는 항목으로 읽으므로 그것을 고르면 안 된다.
 */
function migratingProfile(store, gameRoot, plan) {
  return (plan.profileId && store.get(plan.profileId))
    || store.list().find((profile) => samePath(profile.dir, plan.staging))
    || legacyProfile(store, gameRoot);
}

/** 기록 없이 profiles/ 에 남은 옮기던 폴더들. 옮기기를 끝낸 뒤(done)에는 보지 않는다. */
async function leftoverStagings(store) {
  if (store.migration()?.state === 'done') {
    return [];
  }

  let entries;

  try {
    entries = await fsp.readdir(store.root, { withFileTypes: true });
  } catch (error) {
    if (error.code === 'ENOENT') {
      return [];
    }

    throw error;
  }

  return entries.filter((entry) => entry.isDirectory() && entry.name.startsWith(STAGING_PREFIX))
    .map((entry) => path.join(store.root, entry.name));
}

/**
 * 옛 폴더를 external 프로필로 올린다. 옮기기 상태(pending)를 먼저 적는다: 프로필만 생기고 상태를 못 적은 채 꺼지면
 * 다음 실행이 "프로필이 이미 있음" 으로 보고 다시는 옮기지 않는다.
 */
async function adoptLegacy(store, gameRoot, javaPath) {
  await store.setMigration({ state: 'pending' });
  return store.adopt({ ...FIRST_PROFILE, javaPath, dir: gameRoot, external: true });
}

/** 옛 폴더(gameRoot)의 항목을 profiles/ 의 새 폴더로 옮기고 그 프로필이 새 폴더를 쓰게 한다. journal 이 있으면 이어서 한다. */
async function move(ctx, profile, journal, doneResult) {
  const { store, gameRoot, log } = ctx;

  if (await ctx.isLegacyRunning(gameRoot)) {
    log.info(`${LOG} 게임이 켜져 있어 옛 게임 폴더 옮기기를 다음 실행으로 미룹니다`);
    return { result: 'pending', profileId: profile.id };
  }

  const plan = journal
    ? { ...journal, from: gameRoot, profileId: profile.id }
    : {
      format: FORMAT,
      from: gameRoot,
      staging: path.join(store.root, `${STAGING_PREFIX}${crypto.randomBytes(4).toString('hex')}`),
      profileId: profile.id,
      entries: [],
    };
  // 최종 이름으로 바꾼 뒤에 꺼졌으면 남은 것은 뒷정리뿐이다.
  const published = Boolean(plan.to) && !(await present(plan.staging)) && await present(plan.to);
  const status = published ? 'moved' : await moveEntries(ctx, plan);

  if (status !== 'moved') {
    // 옛 폴더를 그대로 쓴다. 꺼진 틈에 저장소가 옮기던 폴더에서 이 프로필을 읽었을 수 있으니 옛 폴더로 돌려 둔다.
    if (await present(path.join(gameRoot, PROFILE_FILE))) {
      await settle(store, profile.id, gameRoot, gameRoot);
    }

    // 항목이 갈라져 남았으면 저장소에도 적어서, 시작할 때뿐 아니라 언제든 그 프로필로 게임을 켜지 못하게 한다.
    const incomplete = status === 'incomplete';
    await store.setMigration(incomplete ? { state: 'pending', incomplete: true } : { state: 'pending' });
    return incomplete ? { result: 'rolled-back', profileId: profile.id, incomplete: true } : { result: 'rolled-back', profileId: profile.id };
  }

  await rewriteFastPackPaths(path.join(plan.to, FASTPACK_RECORD), path.join(gameRoot, 'downloads'), path.join(plan.to, 'downloads'));
  await settle(store, profile.id, plan.to, gameRoot);
  await store.setMigration({ state: 'done' });
  await fsp.rm(ctx.journalFile, { force: true })
    .catch((error) => log.warn(`${LOG} ${JOURNAL_FILE} 를 지우지 못했습니다(${errorCode(error)}). 다음 실행에서 뒷정리합니다`));
  log.info(`${LOG} 옛 게임 폴더의 항목 ${plan.entries.length}개를 profiles/${path.basename(plan.to)} 로 옮겼습니다`);
  await ctx.onMoved(plan.to);
  const conflicts = plan.entries.filter((entry) => entry.from).map((entry) => entry.name);
  return conflicts.length > 0 ? { result: doneResult, profileId: profile.id, conflicts } : { result: doneResult, profileId: profile.id };
}

/**
 * 남은 항목을 하나씩 옮기던 폴더로 옮기고, 다 모이면 그 폴더를 최종 이름(plan.to)으로 바꾼다.
 * 옛 폴더와 옮기던 폴더 양쪽에 있는 항목은 옛 폴더의 것을 <이름>.conflict-<시각> 으로 맨 먼저 옮겨 둔다 (그래야 되돌릴 때
 * 원래 것이 제자리로 돌아갈 수 있다). 이름을 하나 바꿀 때마다 기록을 고쳐서 기록이 늘 각 항목의 자리를 말한다.
 * @returns {Promise<'moved'|'rolled-back'|'incomplete'>} 실패하면 옮긴 것을 되돌린다. 되돌리지도 못해 갈라져 남으면 incomplete.
 */
async function moveEntries(ctx, plan) {
  const { entries, both } = await locateEntries(plan);
  const now = new Date(ctx.store.now());
  const asides = [];

  for (const name of both) {
    asides.push({ name: await conflictName(plan, name, now), from: name, moved: false });
  }

  plan.entries = [...asides, ...entries];
  let step = JOURNAL_FILE;

  try {
    await writeJournal(ctx.journalFile, plan);
    await fsp.mkdir(plan.staging, { recursive: true });

    for (const entry of plan.entries.filter((item) => !item.moved)) {
      step = entry.name;
      await moveEntry(ctx, path.join(plan.from, entry.from || entry.name), path.join(plan.staging, entry.name));
      entry.moved = true;
      await writeJournal(ctx.journalFile, plan);

      if (entry.from) {
        ctx.log.warn(`${LOG} 옛 폴더와 옮기던 폴더 양쪽에 있던 ${entry.from}: 원래 것은 그대로 두고 옛 폴더의 것은 ${entry.name} 으로 옮겼습니다`);
      }
    }

    step = path.basename(plan.staging);
    plan.to = await finalDir(ctx.store);
    await writeJournal(ctx.journalFile, plan);
    await moveEntry(ctx, plan.staging, plan.to);
    return 'moved';
  } catch (error) {
    return await rollBack(ctx, plan, step, error) ? 'rolled-back' : 'incomplete';
  }
}

/**
 * 항목마다 지금 어디 있는지 본다. 기록보다 실제 파일을 믿는다 (이름을 바꾼 뒤 기록을 고치기 전에 꺼졌을 수 있고, 기록이
 * 깨졌을 수도 있다). 옛 폴더와 옮기던 폴더에 있는 것을 모두 더하고, 어디에도 없는 항목은 뺀다. 옮기던 폴더에 있으면 옮긴 것이다.
 * 양쪽에 다 있는 항목은 both 에도 넣는다.
 */
async function locateEntries(plan) {
  const known = new Map(plan.entries.map((entry) => [entry.name, entry]));
  const names = new Set([...known.keys(), ...await entriesIn(plan.from), ...await entriesIn(plan.staging)]);
  const entries = [];
  const both = [];

  for (const name of [...names].sort(moveOrder)) {
    const inLegacy = await present(path.join(plan.from, name));
    const inStaging = await present(path.join(plan.staging, name));

    if (inStaging) {
      // 옛 폴더의 것을 옮겨 둔 항목이면 어디서 왔는지(from)를 남긴다 (결과의 conflicts).
      const from = known.get(name)?.from;
      entries.push(from ? { name, from, moved: true } : { name, moved: true });
    } else if (inLegacy) {
      entries.push({ name, moved: false });
    }

    if (inLegacy && inStaging) {
      both.push(name);
    }
  }

  return { entries, both };
}

/** 옛 폴더의 name 을 옮겨 둘 이름: <name>.conflict-<YYYYMMDD-HHmmss> (있으면 -2, -3 …). 옛 폴더와 옮기던 폴더 어디에도 없는 이름. */
async function conflictName(plan, name, now) {
  const base = `${name}.conflict-${timestamp(now)}`;
  let candidate = base;

  for (let n = 2; await present(path.join(plan.from, candidate)) || await present(path.join(plan.staging, candidate)); n += 1) {
    candidate = `${base}-${n}`;
  }

  return candidate;
}

/** 이 PC 시간대의 YYYYMMDD-HHmmss. */
function timestamp(date) {
  const two = (value) => String(value).padStart(2, '0');
  return `${date.getFullYear()}${two(date.getMonth() + 1)}${two(date.getDate())}-${two(date.getHours())}${two(date.getMinutes())}${two(date.getSeconds())}`;
}

/**
 * 옮긴 항목을 거꾸로, 옮기던 폴더의 이름 그대로 옛 폴더로 되돌린다 (옮겨 둔 옛 폴더의 것은 <이름>.conflict-… 로 남고, 원래 것이
 * 제자리로 간다). 되돌리기도 실패하면 거기서 멈추고 기록을 남긴다 (기록이 각 항목의 자리를 말한다). 다 되돌리면 빈 옮기던 폴더와
 * 기록을 지운다.
 * @returns {Promise<boolean>} 다 되돌렸으면 true.
 */
async function rollBack(ctx, plan, step, cause) {
  const reason = `${step}: ${errorCode(cause)}`;

  for (const entry of [...plan.entries].reverse().filter((item) => item.moved)) {
    try {
      await moveEntry(ctx, path.join(plan.staging, entry.name), path.join(plan.from, entry.name));
    } catch (error) {
      ctx.log.error(`${LOG} 옮기지 못해(${reason}) 되돌리다가 ${entry.name} 도 되돌리지 못했습니다(${errorCode(error)}). ${JOURNAL_FILE} 를 남겨 두고 다음 실행에서 이어서 처리합니다`);
      return false;
    }

    entry.moved = false;
    delete entry.from; // 이제 옛 폴더에 이 이름으로 있다.
    // 기록을 쓰지 못해도 되돌리기는 계속한다. 다음 실행은 기록보다 실제 자리를 본다.
    await writeJournal(ctx.journalFile, plan).catch(() => {});
  }

  // rmdir 는 빈 폴더만 지운다. 옮기던 폴더를 치우지 못하면 기록도 남겨서 다음 실행이 같은 폴더를 쓰게 한다.
  const cleared = await fsp.rmdir(plan.staging).then(() => true, (error) => error.code === 'ENOENT');

  if (cleared) {
    await fsp.rm(ctx.journalFile, { force: true }).catch(() => {});
  }

  ctx.log.warn(`${LOG} 옮기지 못해(${reason}) 모두 되돌렸습니다. 옛 폴더를 그대로 쓰고 다음 실행에서 다시 시도합니다`);
  return true;
}

/** 옮긴 폴더의 최종 경로: profiles/1.21.4-fabric (있으면 -2, -3 …). Windows 는 이름의 대소문자를 가리지 않으므로 소문자로 견준다. */
async function finalDir(store) {
  const taken = new Set((await fsp.readdir(store.root)).map((name) => name.toLowerCase()));
  store.list().forEach((profile) => profile.folder && taken.add(profile.folder.toLowerCase()));
  return path.join(store.root, folderNameFor(FIRST_PROFILE.minecraft, FIRST_PROFILE.loader, taken));
}

/**
 * 그 프로필이 dir 를 쓰게 하고, 옛 폴더를 가리키는 다른 external 항목은 목록에서 뺀다. 프로필 정보 파일을 옮긴 뒤
 * 목록을 고치기 전에 꺼지면, 다음 실행의 저장소는 옮긴 파일에서 그 프로필을 읽고 옛 폴더 항목은 새 id 의 빈 항목으로 남긴다.
 */
async function settle(store, id, dir, legacyDir) {
  if (!samePath(store.get(id).dir, dir)) {
    await store.relocate(id, dir);
  }

  for (const other of store.list()) {
    if (other.id !== id && other.external && samePath(other.dir, legacyDir)) {
      await store.remove(other.id);
    }
  }
}

// ── FastPack 기록 (java.util.Properties 형식) ──

const PROPERTY_SPACE = ' \t\f';
const UNESCAPES = { t: '\t', r: '\r', n: '\n', f: '\f' };
const ESCAPES = { '\\': '\\\\', '\t': '\\t', '\n': '\\n', '\r': '\\r', '\f': '\\f', '=': '\\=', ':': '\\:', '#': '\\#', '!': '\\!' };

/**
 * Properties.load 의 LineReader.readLine 을 그대로 옮긴 것. 다음 논리 줄(\ 로 이어진 줄은 합친 것)을 읽는다. 끝이면 null.
 * start~end 는 그 논리 줄이 원문에서 차지하는 범위다 (앞의 공백과 마지막 줄바꿈은 들어가지 않는다).
 */
function readLogicalLine(text, cursor) {
  let chars = '';
  let start = 0;
  let skipWhiteSpace = true;
  let appendedLineBegin = false;
  let precedingBackslash = false;

  while (cursor.at < text.length) {
    const c = text[cursor.at++];

    if (skipWhiteSpace) {
      if (PROPERTY_SPACE.includes(c) || (!appendedLineBegin && (c === '\r' || c === '\n'))) {
        continue;
      }

      skipWhiteSpace = false;
      appendedLineBegin = false;
    }

    if (chars.length === 0 && (c === '#' || c === '!')) {
      // 주석 줄은 첫 줄 끝 문자까지 버린다 (주석은 \ 로 이어지지 않는다).
      const lineEnd = text.slice(cursor.at).search(/[\r\n]/);
      cursor.at = lineEnd === -1 ? text.length : cursor.at + lineEnd + 1;
      skipWhiteSpace = true;
      continue;
    }

    if (c !== '\r' && c !== '\n') {
      if (chars.length === 0) {
        start = cursor.at - 1;
      }

      chars += c;
      precedingBackslash = c === '\\' ? !precedingBackslash : false;
      continue;
    }

    if (chars.length === 0) {
      skipWhiteSpace = true;
      continue;
    }

    if (!precedingBackslash || cursor.at >= text.length) {
      return { chars: precedingBackslash ? chars.slice(0, -1) : chars, start, end: cursor.at - 1 };
    }

    // 줄 끝의 \ 는 다음 줄을 앞 공백을 빼고 이어 붙인다. \r\n 이면 \n 도 건너뛴다.
    chars = chars.slice(0, -1);
    skipWhiteSpace = true;
    appendedLineBegin = true;
    precedingBackslash = false;

    if (c === '\r' && text[cursor.at] === '\n') {
      cursor.at += 1;
    }
  }

  return chars.length === 0 ? null : { chars: precedingBackslash ? chars.slice(0, -1) : chars, start, end: text.length };
}

/** Properties.load 의 loadConvert. 잘못된 \uXXXX 는 Java 처럼 오류다. */
function unescapeProperty(text) {
  let out = '';
  let i = 0;

  while (i < text.length) {
    const c = text[i++];

    if (c !== '\\') {
      out += c;
      continue;
    }

    const next = text[i++];

    if (next === 'u') {
      const hex = text.slice(i, i + 4);

      if (!/^[0-9a-fA-F]{4}$/.test(hex)) {
        throw new Error('Malformed \\uxxxx encoding.');
      }

      out += String.fromCharCode(Number.parseInt(hex, 16));
      i += 4;
    } else if (next !== undefined) {
      out += UNESCAPES[next] || next;
    }
  }

  return out;
}

/** Properties.load 가 논리 줄을 키와 값으로 나누는 방식 그대로. */
function splitProperty(chars) {
  let keyEnd = 0;
  let valueStart = chars.length;
  let hasSeparator = false;
  let escaped = false;

  for (; keyEnd < chars.length; keyEnd += 1) {
    const c = chars[keyEnd];

    if (!escaped && (c === '=' || c === ':' || PROPERTY_SPACE.includes(c))) {
      valueStart = keyEnd + 1;
      hasSeparator = c === '=' || c === ':';
      break;
    }

    escaped = c === '\\' ? !escaped : false;
  }

  while (valueStart < chars.length) {
    const c = chars[valueStart];

    if (!PROPERTY_SPACE.includes(c)) {
      if (hasSeparator || (c !== '=' && c !== ':')) {
        break;
      }

      hasSeparator = true;
    }

    valueStart += 1;
  }

  return { key: unescapeProperty(chars.slice(0, keyEnd)), value: unescapeProperty(chars.slice(valueStart)) };
}

/** Properties.store(Writer) 의 saveConvert (Writer 라서 한글 등은 이스케이프하지 않는다). */
function escapeProperty(text, escapeSpace) {
  let out = '';

  for (let i = 0; i < text.length; i += 1) {
    const c = text[i];
    out += c === ' ' ? (i === 0 || escapeSpace ? '\\ ' : ' ') : (ESCAPES[c] || c);
  }

  return out;
}

/** value 가 dir 이거나 그 아래 경로인가. 구분자는 / 와 \ 를 모두 보고, Windows 는 대소문자를 가리지 않는다. */
function isUnder(value, dir) {
  const fold = (text) => (process.platform === 'win32' ? text.toLowerCase() : text);
  const boundary = value[dir.length];
  return fold(value.slice(0, dir.length)) === fold(dir) && (boundary === undefined || boundary === '/' || boundary === '\\');
}

/**
 * FastPack 의 마지막 서버 팩 기록(config/fastpack-lastpack.properties)에서 fromDownloads 아래를 가리키는
 * pack.<n>.path 값의 앞부분을 toDownloads 로 바꾼다. 모드는 기록의 경로가 지금 게임 폴더의 downloads 밖이면 기록을 버린다.
 * java.util.Properties.load(UTF-8 Reader) 와 똑같이 읽고, 바꾼 줄만 Properties.store(Writer) 처럼 다시 쓴다.
 * 다른 줄(주석, server=, count= 등)은 바이트 그대로 둔다 (독립 FastPack 모드도 같은 파일을 읽는다).
 *
 * @returns {Promise<boolean>} 바꿨으면 true. 파일이 없거나 읽지 못하거나(UTF-8 이 아님, 잘못된 \uXXXX) 바꿀 것이 없으면
 *   false 이고 파일은 그대로다.
 */
async function rewriteFastPackPaths(file, fromDownloads, toDownloads) {
  let text;

  try {
    // BOM 이 있으면 지우지 않고 그대로 둔다 (Java 의 Reader 도 지우지 않는다).
    text = new TextDecoder('utf-8', { fatal: true, ignoreBOM: true }).decode(await fsp.readFile(file));
  } catch {
    return false;
  }

  let output = '';
  let copied = 0;
  let changed = 0;

  try {
    const cursor = { at: 0 };

    for (let line = readLogicalLine(text, cursor); line; line = readLogicalLine(text, cursor)) {
      const { key, value } = splitProperty(line.chars);

      if (/^pack\.\d+\.path$/.test(key) && isUnder(value, fromDownloads)) {
        const moved = toDownloads + value.slice(fromDownloads.length);
        output += `${text.slice(copied, line.start)}${escapeProperty(key, true)}=${escapeProperty(moved, false)}`;
        copied = line.end;
        changed += 1;
      }
    }
  } catch {
    // Properties.load 가 IllegalArgumentException 을 던질 기록이다. 모드도 읽지 못하므로 손대지 않는다.
    return false;
  }

  if (changed === 0) {
    return false;
  }

  try {
    await writeFileAtomic(file, output + text.slice(copied));
    return true;
  } catch {
    return false;
  }
}

module.exports = {
  SHARED_ENTRIES, migrateIfNeeded, hasUnfinishedMigration, migrationBlocksPlay, assertMigrationFinished, migrationNotices, rewriteFastPackPaths,
};
