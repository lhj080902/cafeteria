'use strict';

const { LauncherError } = require('./errors');
const { assertGameNotRunning } = require('./game-running');
const { PROFILE_EXTENSION, applyProfile, exportProfile, inspectProfile } = require('./profile');

/*
 * 모드 프로필을 내보내고 가져오는 한 번의 흐름: 화면이 보낸 값을 검사하고, 고른 파일을 기억하고, 게임이 꺼져 있는지 확인한 뒤 profile.js 에 맡긴다.
 * 대화상자를 띄우는 일과 한 번에 하나만 돌리는 일(exclusive)은 부르는 쪽(main.js)이 넣어 준다.
 */

/** 파일 이름에 쓸 수 없는 글자 (Windows 기준). */
const UNUSABLE_IN_FILE_NAME = /[\\/:*?"<>|\u0000-\u001f]/g;
/** 저장 대화상자에 미리 넣어 둘 파일 이름의 최대 길이. 화면에서 받는 프로필 이름의 최대 길이와 같다. */
const MAX_FILE_NAME_LENGTH = 60;
/** 프로필 이름에 파일 이름으로 쓸 글자가 하나도 없을 때 쓰는 이름. */
const FALLBACK_FILE_NAME = 'Cafeteria-프로필';

/** 저장 대화상자에 미리 넣어 둘 파일 이름: 프로필 이름에서 파일 이름에 쓸 수 없는 글자를 뺀 것에 확장자를 붙인다. */
function suggestedFileName(name) {
  const base = name.replace(UNUSABLE_IN_FILE_NAME, '').trim().slice(0, MAX_FILE_NAME_LENGTH).trim();
  return `${base || FALLBACK_FILE_NAME}.${PROFILE_EXTENSION}`;
}

/**
 * 내보내기 한 번의 전체 흐름. 저장할 곳을 묻는 일은 부르는 쪽(대화상자)이 맡는다.
 *
 * @param {object} options
 * @param {unknown} options.name 화면이 보낸 프로필 이름
 * @param {unknown} options.includeSettings 화면이 보낸 "Cafeteria 설정도 넣기". true 일 때만 넣는다
 * @param {(suggestedName: string) => Promise<string | null | undefined>} options.chooseFile 내보낼 파일을 고르게 한다. 취소하면 null
 * @param {(task: () => Promise<any>) => Promise<any>} options.exclusive 다른 설치·모드 작업과 겹치지 않게 돌린다
 * @param {import('./mods').ModManager} options.modManager
 * @param {string} options.gameDir Cafeteria 게임 폴더
 * @param {string} options.appVersion 런처 버전
 * @param {(hashes: string[]) => Promise<Record<string, object>>} options.identifyFiles sources/modrinth.js 의 identifyFiles
 * @returns {Promise<{mods: number, embedded: string[], hasSettings: boolean} | null>} 취소하면 null
 */
async function exportFlow({ name, includeSettings, chooseFile, exclusive, modManager, gameDir, appVersion, identifyFiles }) {
  if (typeof name !== 'string') {
    throw new LauncherError('BAD_REQUEST', '프로필 이름이 올바르지 않습니다.');
  }

  const filePath = await chooseFile(suggestedFileName(name));

  if (!filePath) {
    return null;
  }

  return exclusive(() => exportProfile({ modManager, gameDir, filePath, name, includeSettings: includeSettings === true, appVersion, identifyFiles }));
}

/**
 * 가져오기 흐름을 만든다. 파일을 고르고(choose) 요약을 본 뒤 적용하거나(apply) 그만두는(cancel) 것까지가 한 번이다.
 *
 * 고른 파일의 경로와 그 내용의 지문은 여기서 기억하고 화면에는 넘기지 않는다. 화면은 "방금 고른 것을 적용"이라고만 할 수 있어서
 * 다른 파일을 적용하게 만들 수 없고, 요약을 본 뒤에 파일이 바뀌었으면 지문이 달라 적용되지 않는다.
 *
 * @param {object} options
 * @param {() => import('./mods').ModManager} options.modManager 지금 쓰는 게임 폴더의 모드 관리자 (게임 폴더는 설정에서 바뀔 수 있다)
 * @param {() => string} options.gameDir 지금 쓰는 게임 폴더
 * @param {(hashes: string[]) => Promise<Record<string, object>>} options.identifyFiles sources/modrinth.js 의 identifyFiles
 * @param {() => boolean | Promise<boolean>} options.isGameRunning 지금 게임이 켜져 있는지
 * @param {(task: () => Promise<any>) => Promise<any>} options.exclusive 다른 설치·모드 작업과 겹치지 않게 돌린다
 * @param {(progress: {message: string, fraction: number}) => void} [options.onProgress]
 */
function createProfileImport({ modManager, gameDir, identifyFiles, isGameRunning, exclusive, onProgress }) {
  /**
   * 사용자가 요약을 보고 있는 프로필. 없으면 null.
   * @type {{filePath: string, fingerprint: string} | null}
   */
  let pending = null;

  return {
    /** 요약을 보여 주고 적용이나 취소를 기다리는 프로필이 있는지. */
    isPending: () => pending !== null,

    /**
     * 프로필 파일을 고르게 하고 그 안에 든 것의 요약을 돌려준다. 아무것도 바꾸지 않는다.
     *
     * @param {() => Promise<string | null | undefined>} chooseFile 가져올 파일을 고르게 한다. 취소하면 null
     * @returns {Promise<object | null>} inspectProfile 의 요약에서 fingerprint 를 뺀 것. 취소하면 null
     */
    async choose(chooseFile) {
      // 새로 고르기 시작하면 앞서 고른 것은 잊는다. 이번에 고르지 않거나 읽지 못해도, 화면에 요약이 없는 예전 프로필이 남아 있으면 안 된다.
      pending = null;
      const filePath = await chooseFile();

      if (!filePath) {
        return null;
      }

      const { fingerprint, ...summary } = await inspectProfile({ filePath, modManager: modManager() });
      pending = { filePath, fingerprint };
      return summary;
    },

    /**
     * 방금 요약을 본 프로필을 게임 폴더에 적용한다. 성공하든 실패하든 고른 프로필은 잊는다 (다시 하려면 다시 고른다).
     *
     * @param {unknown} disableOthers 화면이 보낸 "프로필에 없는 내 모드는 끄기". true 일 때만 끈다
     * @param {unknown} applySettings 화면이 보낸 "Cafeteria 설정도 적용". true 일 때만 적용한다
     * @returns {Promise<object>} applyProfile 의 결과
     */
    async apply(disableOthers, applySettings) {
      if (!pending) {
        throw new LauncherError('NO_PROFILE', '적용할 프로필을 먼저 골라 주세요.');
      }

      const { filePath, fingerprint } = pending;

      try {
        return await exclusive(async () => {
          // applyProfile 은 게임이 켜져 있는지 보지 않는다. 다른 작업(플레이 준비)을 막아 둔 뒤에 확인해야, 확인과 적용 사이에 게임이 켜지지 않는다.
          await assertGameNotRunning(isGameRunning);

          return applyProfile({
            filePath,
            expectedFingerprint: fingerprint,
            modManager: modManager(),
            gameDir: gameDir(),
            disableOthers: disableOthers === true,
            applySettings: applySettings === true,
            identifyFiles,
            onProgress,
            // 모드를 내려받는 데 몇 분이 걸릴 수도 있다. 그 사이에 런처가 막을 수 없는 길(공식 런처)로 게임이 켜졌으면 모드 파일과 설정을 바꾸지 않는다.
            beforeSwap: () => assertGameNotRunning(isGameRunning),
          });
        });
      } finally {
        pending = null;
      }
    },

    /** 요약만 보고 적용하지 않기로 했을 때 부른다. */
    cancel() {
      pending = null;
    },
  };
}

module.exports = { exportFlow, createProfileImport };
