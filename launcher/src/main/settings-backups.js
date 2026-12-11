'use strict';

const fsp = require('node:fs/promises');
const path = require('node:path');
const { LauncherError } = require('./errors');
const { writeFileAtomic } = require('./fs-util');

/*
 * 설정을 바꾸기 전 상태를 프로필 폴더의 .cafeteria-backups/<id>/ 에 남기고, 그 상태로 되돌린다.
 * 화면은 백업을 id 로만 가리키며, 이 모듈은 listBackups 가 준 id 만 받는다.
 */

const BACKUP_DIR = '.cafeteria-backups';
const KEEP = 5;
const KINDS = ['profile-import', 'settings-file', 'bundle', 'other-client', 'restore', 'legacy'];
/** 이전 런처(2.2.0)가 설정 파일 옆에 남긴 .bak 이 있을 수 있는 설정 파일. */
const LEGACY_FILES = ['options.txt', 'config/cafeteria.json', 'servers.dat'];
const LEGACY_ID = 'legacy';
const ID_PATTERN = /^(\d{8}-\d{6})(?:-(\d+))?$/;

const abs = (profileDir, rel) => path.join(profileDir, ...rel.split('/'));

function checkRelPath(rel) {
  if (typeof rel !== 'string' || rel === '' || rel.includes('\\') || path.posix.isAbsolute(rel) || rel.split('/').some((part) => part === '' || part === '.' || part === '..')) {
    throw new LauncherError('BAD_REQUEST', '백업할 수 없는 파일입니다.');
  }
}

const pad = (n, width = 2) => String(n).padStart(width, '0');

function stamp(date) {
  return `${date.getFullYear()}${pad(date.getMonth() + 1)}${pad(date.getDate())}-${pad(date.getHours())}${pad(date.getMinutes())}${pad(date.getSeconds())}`;
}

async function readIfExists(file) {
  try {
    return await fsp.readFile(file);
  } catch (error) {
    if (error.code === 'ENOENT') return null;
    throw error;
  }
}

/** 새 백업 폴더를 만든다. 이미 있는 id 는 건드리지 않고 -2, -3 을 붙인다. */
async function makeBackupDir(root, now) {
  await fsp.mkdir(root, { recursive: true });
  const base = stamp(now);
  for (let n = 1; ; n += 1) {
    const id = n === 1 ? base : `${base}-${n}`;
    try {
      await fsp.mkdir(path.join(root, id));
      return id;
    } catch (error) {
      if (error.code !== 'EEXIST') throw error;
    }
  }
}

/** 오래된 것부터 정렬할 열쇠: 시각 문자열, 같은 초면 뒤에 붙은 번호. */
function orderKey(id) {
  const match = ID_PATTERN.exec(id);
  return { time: match[1], n: match[2] ? Number(match[2]) : 1 };
}

const byNewest = (a, b) => {
  const left = orderKey(a.id);
  const right = orderKey(b.id);
  return right.time.localeCompare(left.time) || right.n - left.n;
};

/** listBackups 와 같은 순서: 만든 시각(UTC), 같으면 id. */
const byCreatedNewest = (a, b) => b.createdAt.localeCompare(a.createdAt) || byNewest(a, b);

async function readManifest(root, id) {
  try {
    const data = JSON.parse(await fsp.readFile(path.join(root, id, 'backup.json'), 'utf8'));
    if (data?.version !== 1 || !Array.isArray(data.saved) || !Array.isArray(data.absent)) return null;
    const rels = [...data.saved, ...data.absent];
    if (!rels.every((rel) => typeof rel === 'string')) return null;
    rels.forEach(checkRelPath);
    return data;
  } catch {
    return null;
  }
}

async function listNormal(profileDir) {
  const root = path.join(profileDir, BACKUP_DIR);
  let names;
  try {
    names = await fsp.readdir(root);
  } catch {
    return [];
  }
  const found = [];
  for (const id of names.filter((name) => ID_PATTERN.test(name))) {
    const data = await readManifest(root, id);
    if (!data) continue;
    found.push({
      id,
      createdAt: typeof data.createdAt === 'string' ? data.createdAt : '',
      kind: KINDS.includes(data.kind) && data.kind !== 'legacy' ? data.kind : 'restore',
      from: typeof data.from === 'string' ? data.from : null,
      files: [...data.saved, ...data.absent],
      saved: data.saved,
      absent: data.absent,
    });
  }
  return found.sort(byNewest);
}

async function legacyEntry(profileDir) {
  const files = [];
  let latest = 0;
  for (const rel of LEGACY_FILES) {
    try {
      const info = await fsp.stat(`${abs(profileDir, rel)}.bak`);
      if (!info.isFile()) continue;
      files.push(rel);
      latest = Math.max(latest, info.mtimeMs);
    } catch {
      // 없으면 건너뛴다.
    }
  }
  if (files.length === 0) return null;
  return { id: LEGACY_ID, createdAt: new Date(latest).toISOString(), kind: 'legacy', from: null, files, saved: files, absent: [] };
}

/**
 * 바꾸기 전의 파일을 백업으로 남긴다. relPaths 중 있는 파일은 복사하고, 없던 파일은 없었다고만 적는다.
 * 기본으로는 만든 뒤 프로필마다 가장 새 5개만 남긴다.
 *
 * @param {string} profileDir
 * @param {string[]} relPaths 프로필 폴더 기준 상대 경로 ('/' 로 쓴다)
 * @param {{ kind: string, from?: string | null, prune?: boolean }} info prune 를 false 로 하면 오래된 백업을 지우지 않는다 (pruneBackups 로 따로)
 * @returns {Promise<string>} 백업 id
 */
async function createBackup(profileDir, relPaths, { kind, from = null, prune = true }) {
  if (!KINDS.includes(kind)) throw new LauncherError('BAD_REQUEST', '알 수 없는 백업 종류입니다.');
  const unique = [...new Set(relPaths)];
  unique.forEach(checkRelPath);

  const root = path.join(profileDir, BACKUP_DIR);
  const id = await makeBackupDir(root, new Date());
  const dir = path.join(root, id);
  try {
    const saved = [];
    const absent = [];
    for (const rel of unique) {
      const content = await readIfExists(abs(profileDir, rel));
      if (content === null) {
        absent.push(rel);
      } else {
        await writeFileAtomic(path.join(dir, 'files', ...rel.split('/')), content);
        saved.push(rel);
      }
    }
    const manifest = { version: 1, createdAt: new Date().toISOString(), kind, from: typeof from === 'string' ? from : null, saved, absent };
    await writeFileAtomic(path.join(dir, 'backup.json'), JSON.stringify(manifest, null, 2));
  } catch (error) {
    await fsp.rm(dir, { recursive: true, force: true }).catch(() => {});
    await fsp.rmdir(root).catch(() => {}); // 다른 백업이 없으면 빈 폴더도 남기지 않는다
    throw error;
  }

  if (prune) await pruneBackups(profileDir, { keep: id });
  return id;
}

/**
 * 가장 새 5개만 남기고 오래된 백업을 지운다. keep 으로 준 id 는 항상 남긴다. 지우지 못해도 알리지 않는다.
 * 설정을 바꾸는 일은 백업을 { prune: false } 로 만들고 일이 성공한 뒤에 부른다 (실패한 일 때문에 쓸 수 있는 백업이 사라지지 않게).
 */
async function pruneBackups(profileDir, { keep = null } = {}) {
  const root = path.join(profileDir, BACKUP_DIR);
  const all = (await listNormal(profileDir)).sort(byCreatedNewest);
  // 방금 만든 백업(keep)은 id(지역 시각)가 시계 때문에 오래돼 보여도 지우지 않는다. 목록(listBackups)과 같은 순서로 센다.
  const others = all.filter((item) => item.id !== keep);
  const room = all.length === others.length ? KEEP : KEEP - 1;
  for (const old of others.slice(room)) {
    await fsp.rm(path.join(root, old.id), { recursive: true, force: true }).catch(() => {});
  }
}

/**
 * 이 프로필의 백업 목록. 새 것부터이고, 이전 런처의 .bak 이 있으면 id `legacy` 항목이 더해진다.
 *
 * @returns {Promise<Array<{ id: string, createdAt: string, kind: string, from: string | null, files: string[] }>>}
 */
async function listBackups(profileDir) {
  const all = await listNormalAndLegacy(profileDir);
  all.sort((a, b) => b.createdAt.localeCompare(a.createdAt) || (ID_PATTERN.test(a.id) && ID_PATTERN.test(b.id) ? byNewest(a, b) : 0));
  return all.map(({ id, createdAt, kind, from, files }) => ({ id, createdAt, kind, from, files }));
}

/**
 * 백업의 상태로 되돌린다. 먼저 지금 파일을 kind `restore` 백업으로 남기고, 도중에 실패하면 바꾼 것을 원래대로 돌린다.
 *
 * @param {string} profileDir
 * @param {string} id listBackups 가 준 id 만 받는다
 * @param {{ writeFile?: (file: string, content: Buffer) => Promise<void> }} [options] writeFile: 테스트에서 쓰다 실패하게 하는 자리
 * @returns {Promise<{ files: string[] }>}
 */
async function restoreBackup(profileDir, id, { writeFile = writeFileAtomic } = {}) {
  const entry = typeof id === 'string' ? (await listNormalAndLegacy(profileDir)).find((item) => item.id === id) : undefined;
  if (!entry) throw new LauncherError('BACKUP_NOT_FOUND', '되돌릴 백업을 찾을 수 없습니다. 목록을 다시 열어 주세요.');

  // 새 백업을 만들면 오래된 것이 지워질 수 있으므로, 되돌릴 내용은 먼저 읽어 둔다.
  const writes = [];
  const removes = [];
  try {
    for (const rel of entry.saved) {
      const source = entry.id === LEGACY_ID ? `${abs(profileDir, rel)}.bak` : path.join(profileDir, BACKUP_DIR, entry.id, 'files', ...rel.split('/'));
      writes.push({ rel, content: await fsp.readFile(source) });
    }
  } catch (error) {
    throw new LauncherError('BACKUP_RESTORE_FAILED', '설정을 되돌리지 못했습니다. 백업 파일을 읽을 수 없습니다.', { cause: error.code });
  }
  removes.push(...entry.absent);

  const touched = [...writes.map((item) => item.rel), ...removes];
  const before = new Map();
  let restoreId;
  try {
    for (const rel of touched) before.set(rel, await readIfExists(abs(profileDir, rel)));
    restoreId = await createBackup(profileDir, touched, { kind: 'restore', prune: false });
  } catch (error) {
    throw new LauncherError('BACKUP_RESTORE_FAILED', '설정을 되돌리지 못했습니다. 지금 설정을 남겨 두지 못했습니다.', { cause: error.code });
  }

  const done = [];
  try {
    for (const { rel, content } of writes) {
      await writeFile(abs(profileDir, rel), content);
      done.push(rel);
    }
    for (const rel of removes) {
      await fsp.rm(abs(profileDir, rel), { force: true });
      done.push(rel);
    }
  } catch (error) {
    let rolledBack = true;
    for (const rel of done.reverse()) {
      const original = before.get(rel);
      try {
        if (original === null) await fsp.rm(abs(profileDir, rel), { force: true });
        else await writeFileAtomic(abs(profileDir, rel), original);
      } catch {
        rolledBack = false; // 되돌리지 못해도 원래 오류를 알린다. 지금 설정은 restore 백업에 남아 있다.
      }
    }
    if (rolledBack) await discardBackup(profileDir, restoreId); // 아무것도 바뀌지 않았으므로 이번 백업은 남기지 않는다
    throw new LauncherError('BACKUP_RESTORE_FAILED', '설정을 되돌리지 못했습니다. 게임을 끈 뒤 다시 시도해 주세요.', { cause: error.code });
  }

  await pruneBackups(profileDir, { keep: restoreId });
  return { files: touched };
}

/** 방금 만든 백업을 지운다 (가져오기가 실패해 아무것도 바뀌지 않았을 때). 화면에는 노출하지 않는다. */
async function discardBackup(profileDir, id) {
  if (!ID_PATTERN.test(id)) return;
  const root = path.join(profileDir, BACKUP_DIR);
  await fsp.rm(path.join(root, id), { recursive: true, force: true }).catch(() => {});
  await fsp.rmdir(root).catch(() => {}); // 비었으면 폴더도 치운다 (남아 있으면 그대로 둔다)
}

async function listNormalAndLegacy(profileDir) {
  const entries = await listNormal(profileDir);
  const legacy = await legacyEntry(profileDir);
  return legacy ? [...entries, legacy] : entries;
}

module.exports = { BACKUP_DIR, KEEP, createBackup, discardBackup, listBackups, pruneBackups, restoreBackup };
