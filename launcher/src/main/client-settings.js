'use strict';

const fsp = require('node:fs/promises');
const path = require('node:path');
const { LauncherError } = require('./errors');
const { exists, writeFileAtomic } = require('./fs-util');
const { assertGameNotRunning } = require('./game-running');
const { createBackup, discardBackup, pruneBackups } = require('./settings-backups');

/*
 * 게임 안 Cafeteria 설정(모드가 <게임 폴더>/config/cafeteria.json 에 저장하는 모듈 설정과 HUD 위치)을
 * 파일 하나로 내보내고, 그렇게 받은 파일을 게임 폴더에 다시 넣는다.
 */

/** 내보낸 설정 파일의 확장자. */
const SETTINGS_EXTENSION = 'cafeteria-settings';
/** 가져올 수 있는 설정 파일의 최대 크기. 실제 설정은 수 KB 라서 이보다 크면 다른 파일로 본다. */
const MAX_SETTINGS_BYTES = 1024 * 1024;

const FILE_FORMAT = 1;
const FILE_TYPE = 'cafeteria-settings';

function settingsPath(gameDir) {
  return path.join(gameDir, 'config', 'cafeteria.json');
}

function badSettingsFile(details) {
  return new LauncherError('BAD_SETTINGS_FILE', '올바른 Cafeteria 설정 파일이 아닙니다.', details);
}

function noClientSettings() {
  return new LauncherError('NO_CLIENT_SETTINGS', '저장된 Cafeteria 설정이 없습니다. 게임을 한 번 실행한 뒤 다시 시도해 주세요.');
}

function isPlainObject(value) {
  return Boolean(value) && typeof value === 'object' && !Array.isArray(value);
}

function parseJson(text) {
  try {
    return JSON.parse(text);
  } catch {
    throw badSettingsFile();
  }
}

/**
 * Cafeteria 설정(cafeteria.json 의 내용)처럼 생겼는지 확인한다. 모듈 하나하나의 값은 게임이 읽을 때 걸러 낸다.
 *
 * @param {unknown} value
 * @returns {object} 받은 값 그대로
 */
function validateClientSettings(value) {
  if (!isPlainObject(value) || !isPlainObject(value.modules)) {
    throw badSettingsFile();
  }

  return value;
}

/**
 * 사람마다 다른 맨 위의 값을 뺀 설정: enabled(전체 스위치. 게임 안에서 Cafeteria 를 통째로 끄고 켠다)와 hinted(메뉴 키를 이미 알렸는지).
 * 남에게 주는 파일에 넣지 않고, 받은 것에 있어도 쓰지 않는다 (받은 사람의 Cafeteria 가 꺼지지 않게). 모듈마다 있는 enabled 는 그대로 둔다.
 *
 * @param {object} settings
 * @returns {object} 새 객체
 */
function withoutPersonalValues({ enabled, hinted, ...settings }) {
  return settings;
}

/**
 * 다른 곳(받은 파일, 모드 묶음, 다른 프로필)의 설정을 이 게임 폴더에 쓸 내용으로 만든다. 모듈 설정은 받은 것을 쓰고,
 * 전체 스위치처럼 맨 위에 있는 나머지 값은 지금 파일에 있는 것을 그대로 둔다. 지금 파일이 없으면 hinted 를 false 로 적어서
 * 게임이 메뉴 키를 한 번 알리게 한다 (모드는 설정 파일에 hinted 가 없으면 쓰던 사람으로 본다).
 *
 * @param {object} received 받은 설정
 * @param {string | null} currentText 지금 cafeteria.json 의 내용. 파일이 없으면 null
 * @returns {object} 새 객체
 */
function mergeReceivedSettings(received, currentText) {
  let current = null;

  try {
    current = JSON.parse(currentText);
  } catch {
    // 지금 파일이 깨져 있으면 남길 값이 없다.
  }

  const { modules, ...own } = isPlainObject(current) ? current : { hinted: false };
  return { ...withoutPersonalValues(received), ...own };
}

/**
 * 게임 폴더의 Cafeteria 설정을 파일로 내보낸다.
 *
 * @param {object} options
 * @param {string} options.gameDir Cafeteria 게임 폴더 (고른 프로필의 폴더)
 * @param {string} options.filePath 내보낼 파일
 * @param {string} options.appVersion 런처 버전 (어느 버전에서 만든 파일인지 적어 둔다)
 * @returns {Promise<{modules: number}>} 내보낸 모듈 수
 */
async function exportClientSettings({ gameDir, filePath, appVersion }) {
  let text;

  try {
    text = await fsp.readFile(settingsPath(gameDir), 'utf8');
  } catch (error) {
    throw error.code === 'ENOENT'
      ? noClientSettings()
      : new LauncherError('SETTINGS_READ_FAILED', '저장된 Cafeteria 설정을 읽지 못했습니다.', { cause: error.code });
  }

  const settings = validateClientSettings(parseJson(text));
  const content = JSON.stringify({ format: FILE_FORMAT, type: FILE_TYPE, createdWith: appVersion, settings: withoutPersonalValues(settings) }, null, 2);

  try {
    await writeFileAtomic(filePath, content);
  } catch (error) {
    throw new LauncherError('SETTINGS_EXPORT_FAILED', '설정 파일을 저장하지 못했습니다. 다른 위치를 선택해 주세요.', { cause: error.code });
  }

  return { modules: Object.keys(settings.modules).length };
}

/**
 * 그 게임 폴더의 Cafeteria 설정에 문구를 적은 매크로가 있는지. 설정을 내보내는 곳(설정 창, 모드팩 내보내기)이 매크로 안내를 보일지 정한다.
 * 게임(MacroModule)처럼 글자·숫자·참거짓 값을 글로 읽고, 빈칸뿐인 글은 없는 것으로 본다.
 * 파일이 없거나 읽지 못하거나 모양이 다르면 false 이고, 던지지 않는다.
 *
 * @param {string} gameDir 프로필 폴더
 * @returns {Promise<boolean>}
 */
async function hasMacroText(gameDir) {
  let macros;

  try {
    macros = JSON.parse(await fsp.readFile(settingsPath(gameDir), 'utf8'))?.modules?.macro?.macros;
  } catch {
    return false;
  }

  return (
    Array.isArray(macros) &&
    macros.some((macro) => isPlainObject(macro) && ['string', 'number', 'boolean'].includes(typeof macro.text) && String(macro.text).trim() !== '')
  );
}

/**
 * 내보낸 설정 파일을 읽어 그 안의 Cafeteria 설정을 돌려준다. 남에게 받은 파일이므로 크기와 형식을 먼저 확인한다.
 *
 * @param {string} filePath
 * @returns {Promise<object>}
 */
async function readClientSettingsFile(filePath) {
  let text;

  try {
    const info = await fsp.stat(filePath);

    // 폴더나 장치처럼 보통 파일이 아닌 것은 stat 의 크기를 믿을 수 없으므로 읽지 않는다.
    if (!info.isFile() || info.size > MAX_SETTINGS_BYTES) {
      throw badSettingsFile();
    }

    text = await fsp.readFile(filePath, 'utf8');
  } catch (error) {
    // 읽지 못한 것도 같은 안내문으로 알리되, 원인(ENOENT, EACCES 등)은 로그에 남게 한다.
    throw error instanceof LauncherError ? error : badSettingsFile({ cause: error.code });
  }

  const file = parseJson(text);

  if (!isPlainObject(file) || file.format !== FILE_FORMAT || file.type !== FILE_TYPE) {
    throw badSettingsFile();
  }

  return validateClientSettings(file.settings);
}

/**
 * 받은 Cafeteria 설정을 게임 폴더에 쓴다. 전체 스위치는 지금 것을 그대로 둔다 (mergeReceivedSettings). 바꾸기 전의 설정은 백업으로 남긴다 (settings-backups.js).
 * 게임이 켜져 있으면 게임이 끌 때 자기 설정으로 다시 덮어쓰므로, 부르는 쪽에서 게임이 꺼져 있는지 확인한다.
 *
 * @param {object} options
 * @param {string} options.gameDir Cafeteria 게임 폴더 (고른 프로필의 폴더)
 * @param {object} options.settings validateClientSettings 를 통과한 설정
 * @param {string} options.kind 백업 종류: 설정 파일 가져오기는 'settings-file', 모드 묶음의 설정 적용은 'bundle'
 * @returns {Promise<{backedUp: boolean}>} 바꾸기 전에 설정 파일이 있어서 그 내용을 백업했는지
 */
async function applyClientSettings({ gameDir, settings, kind }) {
  const file = settingsPath(gameDir);
  const backedUp = await exists(file);

  let backupId = null;

  try {
    const content = JSON.stringify(mergeReceivedSettings(settings, backedUp ? await fsp.readFile(file, 'utf8') : null), null, 2);
    backupId = await createBackup(gameDir, ['config/cafeteria.json'], { kind, prune: false });

    // config 폴더가 없으면 writeFileAtomic 이 만든다.
    await writeFileAtomic(file, content);
  } catch (error) {
    if (backupId) await discardBackup(gameDir, backupId); // 아무것도 바뀌지 않았으므로 이번 백업은 남기지 않는다
    throw new LauncherError('SETTINGS_WRITE_FAILED', '설정 파일을 쓰지 못했습니다. 게임을 끈 뒤 다시 시도해 주세요.', { cause: error.code });
  }

  await pruneBackups(gameDir, { keep: backupId }); // 성공한 뒤에야 오래된 백업을 지운다
  return { backedUp };
}

/**
 * 내보내기 한 번의 전체 흐름. 저장할 곳을 묻는 일은 부르는 쪽(대화상자)이 맡는다.
 *
 * @param {object} options
 * @param {string} options.gameDir Cafeteria 게임 폴더 (고른 프로필의 폴더)
 * @param {string} options.appVersion 런처 버전
 * @param {() => Promise<string | null | undefined>} options.chooseFile 내보낼 파일을 고르게 한다. 취소하면 null
 * @returns {Promise<{modules: number} | null>} 취소하면 null
 */
async function exportFlow({ gameDir, appVersion, chooseFile }) {
  // 내보낼 것이 없으면 저장할 곳을 고르게 하기 전에 알려 준다.
  if (!(await exists(settingsPath(gameDir)))) {
    throw noClientSettings();
  }

  const filePath = await chooseFile();
  return filePath ? exportClientSettings({ gameDir, filePath, appVersion }) : null;
}

/**
 * 가져오기 한 번의 전체 흐름. 파일을 고르고 확인을 받는 일은 부르는 쪽(대화상자)이 맡는다.
 *
 * @param {object} options
 * @param {string} options.gameDir Cafeteria 게임 폴더 (고른 프로필의 폴더)
 * @param {() => Promise<string | null | undefined>} options.chooseFile 가져올 파일을 고르게 한다. 취소하면 null
 * @param {(info: {modules: number}) => Promise<boolean>} options.confirm 덮어써도 되는지 묻는다
 * @param {() => boolean | Promise<boolean>} options.isGameRunning 지금 게임이 켜져 있는지
 * @returns {Promise<{modules: number, backedUp: boolean} | null>} 취소하면 null
 */
async function importFlow({ gameDir, chooseFile, confirm, isGameRunning }) {
  await assertGameNotRunning(isGameRunning);
  const filePath = await chooseFile();

  if (!filePath) {
    return null;
  }

  const settings = await readClientSettingsFile(filePath);
  const modules = Object.keys(settings.modules).length;

  if (!(await confirm({ modules }))) {
    return null;
  }

  // 파일을 고르고 확인하는 동안 게임이 켜졌을 수 있다.
  await assertGameNotRunning(isGameRunning);
  const { backedUp } = await applyClientSettings({ gameDir, settings, kind: 'settings-file' });
  return { modules, backedUp };
}

module.exports = {
  SETTINGS_EXTENSION,
  MAX_SETTINGS_BYTES,
  validateClientSettings,
  withoutPersonalValues,
  mergeReceivedSettings,
  exportClientSettings,
  hasMacroText,
  readClientSettingsFile,
  applyClientSettings,
  exportFlow,
  importFlow,
};
