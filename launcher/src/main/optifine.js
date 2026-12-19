'use strict';

const childProcess = require('node:child_process');
const crypto = require('node:crypto');
const fsp = require('node:fs/promises');
const path = require('node:path');
const { promisify } = require('node:util');
const AdmZip = require('adm-zip');
const { OPTIFINE, SUPPORTED_MINECRAFT, VERSIONS } = require('./constants');
const { LauncherError } = require('./errors');
const { writeFileAtomic } = require('./fs-util');
const { optiFineUnsupported } = require('./versions');

/*
 * 옵티파인 로더. 런처는 옵티파인을 받지 않는다 (재배포 금지). 사용자가 optifine.net 에서 받은 jar 를 고르면 크기·sha1 을 버전 표와 맞춰 보고
 * 런처 데이터 폴더의 optifine/ 에 복사해 둔다. 실행하기 전에는 그 jar 의 Patcher 로 바닐라 클라이언트에 덧댄 라이브러리를 만들고
 * (내용 지문이 표와 같을 때만 쓴다), jar 안의 launchwrapper-of 를 꺼낸다 (sha1 확인). Patcher 는 sha1 을 확인한 jar 로만 돌린다.
 * 오류의 문구와 details 에는 경로를 넣지 않는다: 파일 시스템·실행 오류의 문구에는 경로가 들어 있어서 코드만 남긴다.
 */

/** 고른 파일이 이보다 크면 읽지 않고 거절한다 (표의 파일은 7MB 쯤). */
const MAX_INSTALLER_BYTES = 20 * 1024 * 1024;
/** Patcher 를 기다리는 시간. 보통 10초 안에 끝난다. */
const PATCH_TIMEOUT_MS = 3 * 60 * 1000;
/** Patcher 는 항목마다 한 줄씩 찍는다 (수백 KB). 넉넉히 받아 두고 쓰지 않는다. */
const PATCH_OUTPUT_BYTES = 16 * 1024 * 1024;
const CHECKING_MESSAGE = '옵티파인을 확인하는 중...';
const PATCHING_MESSAGE = '옵티파인을 설치하는 중... (처음 한 번은 조금 걸립니다)';
const PATCH_FAILED_MESSAGE = '옵티파인을 설치하지 못했습니다. 잠시 뒤 다시 시도하고, 계속 실패하면 설치 복구를 눌러 주세요.';
/** 설치 복구 도중의 실패. 켜져 있는 게임이 라이브러리 파일을 잡고 있으면 바꾸지 못하므로, 설치 복구를 다시 누르라는 대신 게임을 끄라고 한다. */
const REPAIR_FAILED_MESSAGE = '옵티파인을 설치하지 못했습니다. 켜져 있는 Minecraft 를 모두 끄고 다시 시도해 주세요.';

/** 버전 → 그 버전의 옵티파인 정식판. 정식판이 있는 버전만 화면 순서로 담는다. */
const TABLE = Object.fromEntries(
  SUPPORTED_MINECRAFT.filter((minecraft) => VERSIONS[minecraft].optifine).map((minecraft) => [minecraft, VERSIONS[minecraft].optifine]),
);

const execFile = promisify(childProcess.execFile);

/** Patcher 를 창 없이 돌린다. exit 0 이 아니거나 시간 한도를 넘기면 실패한다 (오류의 문구에는 실행한 명령이 들어 있다). */
async function runPatcher(javaPath, args) {
  await execFile(javaPath, args, { windowsHide: true, timeout: PATCH_TIMEOUT_MS, maxBuffer: PATCH_OUTPUT_BYTES });
}

/** 테스트에서 바꿔 끼우는 것: 버전 표, launchwrapper 고정값, Patcher 실행. */
const DEFAULT_DEPS = { table: TABLE, launchwrapper: OPTIFINE.launchwrapper, runPatcher };

const sha1Of = (data) => crypto.createHash('sha1').update(data).digest('hex');

/** 원래 오류에서 로그에 남길 코드. */
const causeOf = (error) => error.code || error.signal || error.name;

/**
 * jar 의 내용 지문. 디렉터리가 아닌 항목마다 '이름\tCRC32(소문자 16진 8자리)\t크기' 줄을 만들고, 이름 순으로 정렬해 '\n' 으로 이은 것의 sha1.
 * Patcher 의 결과는 만들 때마다 zip 안의 시각이 달라 파일의 sha1 이 바뀌지만 이 값은 같다.
 *
 * @param {string} jarPath
 * @returns {Promise<string>}
 */
async function contentDigest(jarPath) {
  const zip = new AdmZip(await fsp.readFile(jarPath));
  const lines = zip.getEntries()
    .filter((entry) => !entry.isDirectory)
    .map((entry) => `${entry.entryName}\t${entry.header.crc.toString(16).padStart(8, '0')}\t${entry.header.size}`)
    .sort();
  return sha1Of(Buffer.from(lines.join('\n'), 'utf8'));
}

/** 표에서 그 버전의 항목. 정식판이 없는 버전이면 OPTIFINE_UNSUPPORTED. */
function tableEntry(table, minecraft) {
  if (!Object.hasOwn(table, minecraft)) {
    throw optiFineUnsupported(minecraft);
  }

  return table[minecraft];
}

function receivedFile(dataDir, fileName) {
  return path.join(dataDir, 'optifine', fileName);
}

/**
 * 그 버전의 받은 옵티파인 jar 를 두는 곳: <dataDir>/optifine/<파일 이름>. 정식판이 없는 버전이면 OPTIFINE_UNSUPPORTED.
 *
 * @param {string} dataDir 런처 데이터 폴더 (paths.dataDir())
 * @param {string} minecraft
 */
function installerPath(dataDir, minecraft) {
  return receivedFile(dataDir, tableEntry(TABLE, minecraft).fileName);
}

/** 파일의 크기·sha1 이 같으면 그 내용을, 아니면(없음, 다름, 읽을 수 없음) null 을 돌려준다. */
async function readVerified(file, { size, sha1 }) {
  try {
    const stat = await fsp.stat(file);

    if (!stat.isFile() || stat.size !== size) {
      return null;
    }

    const data = await fsp.readFile(file);
    return data.length === size && sha1Of(data) === sha1 ? data : null;
  } catch {
    return null;
  }
}

function missing(fileName) {
  return new LauncherError('OPTIFINE_MISSING', `옵티파인 파일이 필요합니다. 프로필 편집에서 받은 파일을 선택해 주세요: ${fileName}`);
}

/**
 * 그 버전의 받아 둔 파일이 크기·sha1 까지 표와 맞는지. 그 파일 하나만 읽는다 (홈 화면 상태를 물을 때마다 부른다).
 * 정식판이 없는 버전이면 false.
 *
 * @param {string} dataDir
 * @param {string} minecraft
 * @param {{table?: object}} [deps]
 * @returns {Promise<boolean>}
 */
async function isReceived(dataDir, minecraft, deps = {}) {
  const { table } = { ...DEFAULT_DEPS, ...deps };

  if (!Object.hasOwn(table, minecraft)) {
    return false;
  }

  const entry = table[minecraft];
  return (await readVerified(receivedFile(dataDir, entry.fileName), entry)) !== null;
}

/**
 * 옵티파인 정식판이 있는 버전마다 받아 둔 파일의 크기·sha1 이 표와 맞는지.
 *
 * @param {string} dataDir
 * @param {{table?: object}} [deps]
 * @returns {Promise<Record<string, boolean>>} 예: { '1.20.1': false, '1.21.4': true }
 */
async function status(dataDir, deps = {}) {
  const { table } = { ...DEFAULT_DEPS, ...deps };
  const result = {};

  for (const minecraft of Object.keys(table)) {
    result[minecraft] = await isReceived(dataDir, minecraft, { table });
  }

  return result;
}

/**
 * 그 버전의 받아 둔 파일이 크기·sha1 까지 맞는지 확인한다. 아니면 OPTIFINE_MISSING (문구에 필요한 파일 이름), 정식판이 없는 버전이면 OPTIFINE_UNSUPPORTED.
 * 플레이·설치 복구가 받기를 시작하기 전에 부른다.
 */
async function assertReceived(dataDir, minecraft, deps = {}) {
  const { table } = { ...DEFAULT_DEPS, ...deps };
  const entry = tableEntry(table, minecraft);

  if (!(await isReceived(dataDir, minecraft, { table }))) {
    throw missing(entry.fileName);
  }
}

/**
 * 사용자가 고른 옵티파인 jar 를 확인해서 받아 둔다. 크기·sha1 이 표의 어느 판과 맞으면 (이름은 보지 않는다) <dataDir>/optifine/<표의 파일 이름> 으로
 * 확인한 내용 그대로 복사한다 (임시 파일에 쓴 뒤 이름 바꾸기). 표에 없으면 OPTIFINE_UNKNOWN_FILE (문구에 지원하는 파일 이름들).
 *
 * @param {{dataDir: string, file: string, deps?: {table?: object}}} options file: 메인 프로세스의 파일 대화상자로 고른 경로
 * @returns {Promise<{minecraft: string, fileName: string}>}
 */
async function importInstaller({ dataDir, file, deps = {} }) {
  const { table } = { ...DEFAULT_DEPS, ...deps };
  const entries = Object.entries(table);
  const unknown = () => new LauncherError(
    'OPTIFINE_UNKNOWN_FILE',
    `지원하는 옵티파인 파일이 아닙니다. optifine.net 에서 다음 파일 가운데 하나를 받아 선택해 주세요: ${entries.map(([, entry]) => entry.fileName).join(', ')}`,
  );

  try {
    const stat = await fsp.stat(file);

    // 너무 크거나 크기가 표의 어느 파일과도 다르면 읽지 않는다.
    if (!stat.isFile() || stat.size > MAX_INSTALLER_BYTES || !entries.some(([, entry]) => entry.size === stat.size)) {
      throw unknown();
    }

    const data = await fsp.readFile(file);
    const sha1 = sha1Of(data);
    const match = entries.find(([, entry]) => entry.size === data.length && entry.sha1 === sha1);

    if (!match) {
      throw unknown();
    }

    const [minecraft, entry] = match;
    await writeFileAtomic(receivedFile(dataDir, entry.fileName), data);
    return { minecraft, fileName: entry.fileName };
  } catch (error) {
    if (error instanceof LauncherError) {
      throw error;
    }

    throw new LauncherError('OPTIFINE_IMPORT_FAILED', '옵티파인 파일을 읽거나 복사하지 못했습니다. 파일을 다시 선택해 주세요.', { cause: causeOf(error) });
  }
}

/** 한 단계의 실패를 경로 없는 OPTIFINE_PATCH_FAILED 로 바꾼다. 원래 오류에서는 코드만 남긴다. repair 면 설치 복구 도중의 안내를 쓴다. */
async function failAs(step, task, repair = false) {
  try {
    return await task();
  } catch (error) {
    throw new LauncherError('OPTIFINE_PATCH_FAILED', repair ? REPAIR_FAILED_MESSAGE : PATCH_FAILED_MESSAGE, { step, cause: causeOf(error) });
  }
}

/** write(임시 파일) 로 target 옆에 임시 파일을 만들고 verify(임시 파일) 가 참일 때만 target 자리로 옮긴다. 실패하면 임시 파일을 지운다. */
async function replaceVerified(target, write, verify) {
  const temporary = `${target}.${process.pid}.tmp`;
  await fsp.mkdir(path.dirname(target), { recursive: true });

  try {
    await write(temporary);

    if (!(await verify(temporary))) {
      throw Object.assign(new Error('만든 파일이 확인한 값과 다릅니다'), { code: 'VERIFY_FAILED' });
    }

    await fsp.rename(temporary, target);
  } finally {
    await fsp.rm(temporary, { force: true }).catch(() => {});
  }
}

/**
 * file 의 임시 파일(<이름>.<pid>.tmp, replaceVerified 가 만드는 것) 가운데 남은 것을 지운다. 지우지 못하면 그대로 둔다.
 * Patcher 도중 런처가 꺼지면 finally 가 돌지 못해 7MB 쯤이 남는다. 런처는 하나만 켜지고(requestSingleInstanceLock)
 * 플레이·설치 복구는 한 번에 하나만 돌므로(main.js 의 exclusive) 지금 남아 있는 것은 모두 지난번 것이다.
 * 결과 jar 가 맞아 Patcher 를 돌리지 않을 때도 지운다 (설치 복구 도중 꺼지면 원래 결과는 그대로 맞고 임시 파일만 남는다).
 */
async function removeLeftovers(file) {
  const directory = path.dirname(file);
  const prefix = `${path.basename(file)}.`;

  for (const name of await fsp.readdir(directory).catch(() => [])) {
    if (name.startsWith(prefix) && /^\d+\.tmp$/.test(name.slice(prefix.length))) {
      await fsp.rm(path.join(directory, name), { force: true }).catch(() => {});
    }
  }
}

/** 옵티파인 jar(확인한 내용) 안의 launchwrapper-of 를 꺼내 제자리에 둔다. 제자리의 것이 이미 크기·sha1 이 맞으면 그대로 둔다. */
async function placeLaunchwrapper(installerData, file, expected) {
  if (await readVerified(file, expected)) {
    return;
  }

  const entry = new AdmZip(installerData).getEntry(expected.entry);
  const data = entry ? entry.getData() : null;

  if (!data || data.length !== expected.size || sha1Of(data) !== expected.sha1) {
    throw Object.assign(new Error('옵티파인 jar 의 launchwrapper 가 표와 다릅니다'), { code: 'LAUNCHWRAPPER_MISMATCH' });
  }

  await replaceVerified(file, (temporary) => fsp.writeFile(temporary, data), async (temporary) => Boolean(await readVerified(temporary, expected)));
}

/**
 * 옵티파인 라이브러리 둘을 런처 데이터 폴더의 libraries 에 준비한다. 바로 실행·공식 런처 방식 모두 게임 파일을 준비한 뒤(실행 직전)에 부른다.
 *  1. 받아 둔 옵티파인 jar 의 크기·sha1 확인 (아니면 OPTIFINE_MISSING, 문구에 필요한 파일 이름)
 *  2. launchwrapper-of 를 그 jar 에서 꺼낸다 (sha1 확인)
 *  3. 결과 jar 가 없거나 내용 지문이 다르면(설치 복구면 언제나) layout.javaPath 로 Patcher 를 돌려 임시 파일에 만들고,
 *     지문이 표와 같을 때만 제자리로 옮긴다. 지난번에 쓰다 만 임시 파일은 먼저 지운다.
 * 2·3 의 실패는 OPTIFINE_PATCH_FAILED.
 *
 * @param {object} options
 * @param {string} options.dataDir 런처 데이터 폴더
 * @param {object} options.pins pinsFor(버전, 'optifine') 의 결과
 * @param {{librariesDir: string, clientJar: string, javaPath: string}} options.layout ensureGameFiles 가 돌려준 위치
 * @param {boolean} [options.repair] true 면 결과 jar 의 지문이 맞아도 다시 만든다 (설치 복구)
 * @param {(progress: {message: string, fraction: number}) => void} [options.onProgress] fraction 은 0~1
 * @param {{launchwrapper?: object, runPatcher?: (javaPath: string, args: string[]) => Promise<void>}} [options.deps]
 */
async function ensureOptiFine({ dataDir, pins, layout, repair = false, onProgress = () => {}, deps = {} }) {
  const { launchwrapper, runPatcher: patcher } = { ...DEFAULT_DEPS, ...deps };
  const { optifine } = pins;
  onProgress({ message: CHECKING_MESSAGE, fraction: 0 });

  const installer = receivedFile(dataDir, optifine.fileName);
  const installerData = await readVerified(installer, optifine);

  if (!installerData) {
    throw missing(optifine.fileName);
  }

  const [library, wrapper] = optifine.libraries.map((item) => path.join(layout.librariesDir, ...item.path.split('/')));
  await failAs('launchwrapper', () => placeLaunchwrapper(installerData, wrapper, launchwrapper), repair);
  await removeLeftovers(library);

  // 지문은 zip 의 머리말(이름·CRC·크기)만 보므로 압축된 내용이 깨진 결과는 알아보지 못한다. 그래서 설치 복구면 늘 다시 만든다.
  // 새 결과도 지문을 통과해야만 원래 결과를 바꾼다.
  if (repair || (await contentDigest(library).catch(() => null)) !== optifine.libraryDigest) {
    onProgress({ message: PATCHING_MESSAGE, fraction: 0.1 });
    await failAs('patch', () => replaceVerified(
      library,
      (temporary) => patcher(layout.javaPath, ['-cp', installer, 'optifine.Patcher', layout.clientJar, installer, temporary]),
      async (temporary) => (await contentDigest(temporary)) === optifine.libraryDigest,
    ), repair);
  }

  onProgress({ message: CHECKING_MESSAGE, fraction: 1 });
}

/**
 * 공식 런처 방식: 런처 데이터 폴더에서 확인한 옵티파인 라이브러리 둘(ensureOptiFine 다음에 부른다)을 공식 런처의 libraries 로 복사한다.
 * 이미 같은 파일이 있으면 그대로 두고, 아니면 임시 파일에 복사해 원본과 크기·sha1 이 같을 때만 제자리로 옮긴다. 실패는 OPTIFINE_PATCH_FAILED.
 *
 * @param {{pins: object, from: string, to: string, repair?: boolean}} options from: 런처 데이터 폴더의 libraries, to: 공식 런처의 libraries,
 *   repair: 설치 복구 도중인가 (실패 안내가 다르다)
 */
async function copyLibraries({ pins, from, to, repair = false }) {
  for (const library of pins.optifine.libraries) {
    const parts = library.path.split('/');
    const source = path.join(from, ...parts);
    const target = path.join(to, ...parts);

    await failAs('copy', async () => {
      const data = await fsp.readFile(source);
      const expected = { size: data.length, sha1: sha1Of(data) };

      if (!(await readVerified(target, expected))) {
        await replaceVerified(target, (temporary) => fsp.copyFile(source, temporary), async (temporary) => Boolean(await readVerified(temporary, expected)));
      }
    }, repair);
  }
}

module.exports = { contentDigest, installerPath, isReceived, status, assertReceived, importInstaller, ensureOptiFine, copyLibraries };
