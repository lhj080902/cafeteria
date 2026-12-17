'use strict';

const fsp = require('node:fs/promises');
const path = require('node:path');
const { mergeReceivedSettings } = require('./client-settings');
const { IN_USE_CODES, LauncherError } = require('./errors');
const { exists, writeFileAtomic } = require('./fs-util');
const { assertGameNotRunning } = require('./game-running');
const { transferNotice } = require('./mod-transfer');
const { createBackup, discardBackup, pruneBackups } = require('./settings-backups');
const { parseOptions, mergeOptionsAcross, isKeyLine, isOptionLine } = require('./options-file');

const { applyModsImport, discardModsImport, listMovableMods, prepareModsImport, recordModsImport } = require('./profile-mods-import');
const { createJournal } = require('./profile');

const PARTS = ['cafeteria', 'keys', 'options', 'servers', 'mods'];
const DEFAULT_PARTS = { cafeteria: true, keys: true, options: true, servers: false, mods: true };

// 설정은 이 네 파일 말고는 읽지도 쓰지도 않는다 (FastPack 기록, 서버 팩 순서, downloads, 월드 등은 복사 대상이 아니다). 모드는 따로 mods 항목으로만 옮긴다.
const CAFETERIA_FILE = path.join('config', 'cafeteria.json');
const CAFETERIA_REL = 'config/cafeteria.json';
const OPTIONS_FILE = 'options.txt';
const SERVERS_FILE = 'servers.dat';

const sameDir = (a, b) => {
  const left = path.resolve(a);
  const right = path.resolve(b);
  return process.platform === 'win32' ? left.toLowerCase() === right.toLowerCase() : left === right;
};

async function readIfExists(file) {
  try {
    return await fsp.readFile(file);
  } catch (error) {
    if (error.code === 'ENOENT') return null;
    throw error;
  }
}

/** 원본에 그 파일이 있는지 (keys·options 는 options.txt 에 그 묶음의 줄이 하나라도 있는지). */
async function availableParts(profileDir) {
  const optionsBuffer = await readIfExists(path.join(profileDir, OPTIONS_FILE)).catch(() => null);
  const keys = optionsBuffer ? parseOptions(optionsBuffer.toString('utf8')).lines : [];
  return {
    cafeteria: await exists(path.join(profileDir, CAFETERIA_FILE)),
    keys: keys.some((l) => isKeyLine(l.key)),
    options: keys.some((l) => isOptionLine(l.key)),
    servers: await exists(path.join(profileDir, SERVERS_FILE)),
  };
}

/**
 * 원본의 cafeteria.json 을 받는 쪽에 쓸 내용으로 만든다. 전체 스위치는 받는 쪽 것을 둔다 (client-settings.js 의 mergeReceivedSettings).
 * 고칠 것이 없거나 원본이 JSON 이 아니면 원본 그대로다.
 */
function cafeteriaSettings(source, target) {
  let received;
  try {
    received = JSON.parse(source.toString('utf8'));
  } catch {
    return source;
  }
  if (!received || typeof received !== 'object' || Array.isArray(received)) return source;
  const merged = mergeReceivedSettings(received, target && target.toString('utf8'));
  return JSON.stringify(merged) === JSON.stringify(received) ? source : JSON.stringify(merged, null, 2);
}

/** 만들고 한 번도 켜지 않은 프로필인지. */
async function isFresh(profileDir) {
  return !(await exists(path.join(profileDir, OPTIONS_FILE))) && !(await exists(path.join(profileDir, CAFETERIA_FILE)));
}

/**
 * source 프로필의 고른 설정을 target 프로필로 복사한다. 읽고 계산하는 것을 모두 끝낸 뒤에야 쓰기 시작하고,
 * 바꾸기 전의 파일은 가져오기 한 번에 백업 하나로 남긴다 (settings-backups.js). 쓰다 실패하면 이번 호출에서 바꾼 파일을 되돌리고 그 백업은 지운다.
 *
 * @param {object} options
 * @param {object} options.source 원본 프로필
 * @param {object} options.target 받는 프로필
 * @param {object} options.parts { cafeteria, keys, options, servers, mods } 가운데 true 인 것만 가져온다
 * @param {() => Promise<boolean>} options.isTargetRunning 받는 쪽 게임이 켜져 있는지
 * @param {(file: string, content: Buffer | string) => Promise<void>} [options.writeFile] 테스트에서 실패를 끼워 넣는 자리
 * @param {object} [options.mods] mods 를 고를 때만: { sourceManager, targetManager, targetHasCafeteria, modrinth, download, onProgress, rename? }
 *   (rename 은 테스트에서 모드를 놓다 실패하게 하는 자리)
 * @returns {Promise<{copied: string[], skippedKeys?: string[], mods?: object}>} skippedKeys 는 받는 버전에 없는 키라서 옮기지 않은 조작키 (key_ 를 뗀 이름, 있을 때만)
 */
async function importSettings({ source, target, parts, isTargetRunning, writeFile = writeFileAtomic, mods }) {
  if (source.unavailable === true || target.unavailable === true) {
    throw new LauncherError('PROFILE_UNAVAILABLE', '이 프로필의 폴더를 읽을 수 없습니다. 폴더가 연결돼 있는지 확인해 주세요.');
  }
  if (source.id === target.id || sameDir(source.dir, target.dir)) {
    throw new LauncherError('BAD_REQUEST', '같은 프로필에서는 가져올 수 없습니다.');
  }

  const chosen = {};
  for (const part of PARTS) chosen[part] = parts?.[part] === true;
  const selected = PARTS.filter((part) => chosen[part] && part !== 'mods');
  if (selected.length === 0 && !chosen.mods) {
    throw new LauncherError('BAD_REQUEST', '가져올 설정을 하나 이상 골라 주세요.');
  }

  const writes = []; // { rel, file, content } rel 은 프로필 폴더 기준 상대 경로 ('/')
  let skippedKeys = []; // 받는 버전에 없는 키라서 옮기지 않은 조작키
  const add = (rel, content) => writes.push({ rel, file: path.join(target.dir, ...rel.split('/')), content });
  try {
    const have = await availableParts(source.dir);
    for (const part of selected) {
      if (!have[part]) {
        throw new LauncherError('NO_SOURCE_PART', '고른 설정이 원본 프로필에 없습니다. 그 프로필로 게임을 한 번 켜야 생깁니다.');
      }
    }

    if (chosen.mods) {
      if (source.loader !== 'fabric' || target.loader !== 'fabric') {
        throw new LauncherError('BAD_REQUEST', 'Fabric 프로필끼리만 모드를 옮길 수 있습니다.');
      }
      if ((await listMovableMods(mods.sourceManager, { targetHasCafeteria: mods.targetHasCafeteria })).length === 0) {
        throw new LauncherError('NO_SOURCE_PART', '옮길 모드가 없습니다.');
      }
    }

    if (chosen.cafeteria) {
      add(CAFETERIA_REL, cafeteriaSettings(await fsp.readFile(path.join(source.dir, CAFETERIA_FILE)), await readIfExists(path.join(target.dir, CAFETERIA_FILE))));
    }
    if (chosen.keys || chosen.options) {
      const sourceText = (await fsp.readFile(path.join(source.dir, OPTIONS_FILE))).toString('utf8');
      const targetBuffer = await readIfExists(path.join(target.dir, OPTIONS_FILE));
      const pick = (key) => (chosen.keys && isKeyLine(key)) || (chosen.options && isOptionLine(key));
      const merged = mergeOptionsAcross(targetBuffer && targetBuffer.toString('utf8'), sourceText, pick, {
        sourceMinecraft: source.minecraft,
        targetMinecraft: target.minecraft,
      });
      add(OPTIONS_FILE, merged.text);
      skippedKeys = merged.skippedKeys;
    }
    if (chosen.servers) {
      add(SERVERS_FILE, await fsp.readFile(path.join(source.dir, SERVERS_FILE)));
    }
  } catch (error) {
    throw wrap(error);
  }

  await assertGameNotRunning(isTargetRunning);

  let plan = null;
  let result = null;
  try {
    if (chosen.mods) {
      plan = await prepareModsImport({
        source,
        target,
        sourceManager: mods.sourceManager,
        targetManager: mods.targetManager,
        targetHasCafeteria: mods.targetHasCafeteria,
        modrinth: mods.modrinth,
        download: mods.download,
        report: (message, fraction) => mods.onProgress?.({ message, fraction }),
      });
      await assertGameNotRunning(isTargetRunning);
    }

    const done = []; // { file, before: Buffer | null } 이번 호출에서 이미 바꾼 파일과 그 전 내용
    let backupId = null;
    const journal = createJournal(mods?.rename || fsp.rename);
    let applied = null;
    let placing = false;
    try {
      if (writes.length > 0) {
        backupId = await createBackup(target.dir, writes.map((item) => item.rel), { kind: 'profile-import', from: source.name, prune: false });
      }
      for (const { file, content } of writes) {
        const before = await readIfExists(file);
        await writeFile(file, content);
        done.push({ file, before });
      }
      if (plan) {
        placing = true;
        applied = await applyModsImport(plan, { targetManager: mods.targetManager, journal });
      }
    } catch (error) {
      // 놓은 모드를 먼저 되돌린다 (임시 폴더로 돌아간다). 되돌리지 못해도 설정은 되돌린 뒤 그 사실을 알린다.
      const rolledBack = await journal.rollback().then(() => true, () => false);
      let restored = true;
      for (const { file, before } of done.reverse()) {
        try {
          if (before) await fsp.writeFile(file, before);
          else await fsp.rm(file, { force: true });
        } catch {
          restored = false; // 되돌리지 못해도 원래 오류를 알린다. 이때는 백업을 남겨 설정 되돌리기로 되돌릴 수 있게 한다.
        }
      }
      if (backupId && restored) await discardBackup(target.dir, backupId);
      if (!rolledBack) {
        throw new LauncherError(
          'PROFILE_ROLLBACK_FAILED',
          '모드 파일을 바꾸다 멈췄고 되돌리지 못했습니다. 새로 넣던 모드 파일 일부가 mods 폴더에 남아 있을 수 있습니다.',
          { cause: error.code },
        );
      }

      throw placing && IN_USE_CODES.includes(error.code) ? new LauncherError('FILE_IN_USE', '모드 파일을 바꿀 수 없습니다. 게임이 켜져 있으면 끄고 다시 시도해 주세요.') : wrap(error);
    }

    if (backupId) await pruneBackups(target.dir, { keep: backupId }); // 성공한 뒤에야 오래된 백업을 지운다
    result = { copied: PARTS.filter((part) => chosen[part]) };
    if (skippedKeys.length > 0) result.skippedKeys = skippedKeys;
    if (plan) {
      // 되돌릴 수 있는 구간이 끝난 뒤에야 출처 기록을 쓴다. 모든 것이 이미 적용됐으므로 기록을 쓰지 못해도 성공으로 알린다
      // (출처를 잃는 것뿐이고, 모드는 다음에 식별할 때 다시 찾는다).
      await recordModsImport(applied.placed, { targetManager: mods.targetManager }).catch(() => {});
      const { moved, updated, dependencies } = applied;
      result.mods = {
        moved,
        updated,
        dependencies,
        present: plan.present,
        noVersion: plan.noVersion,
        failed: plan.failed,
        notice: transferNotice({ noVersion: plan.noVersion, failed: plan.failed }),
      };
    }
  } catch (error) {
    throw wrap(error);
  } finally {
    if (plan) await discardModsImport(plan);
  }

  return result;
}

/** 파일 시스템 오류는 경로가 들어 있으므로 코드만 남기고 한국어 메시지로 바꾼다. */
function wrap(error) {
  if (error instanceof LauncherError) return error;
  return new LauncherError('SETTINGS_IMPORT_FAILED', '설정을 가져오지 못했습니다. 게임을 끈 뒤 다시 시도해 주세요.', { cause: error.code });
}

module.exports = { PARTS, DEFAULT_PARTS, availableParts, isFresh, importSettings };
