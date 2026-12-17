'use strict';

/**
 * 사용자에게 그대로 보여 줄 수 있는 오류. message 는 한국어 안내문이고 code 로 종류를 구분한다.
 * 그 밖의 오류(버그, 예상 못 한 실패)는 일반 Error 로 남겨 두고 화면에서는 원문과 함께 보여 준다.
 */
class LauncherError extends Error {
  constructor(code, message, details = {}) {
    super(message);
    this.name = 'LauncherError';
    this.code = code;
    this.details = details;
  }
}

/**
 * 파일을 읽고 쓰는 일을 한다. 파일 시스템 오류의 메시지에는 PC 의 경로가 들어 있으므로, 코드만 남기고 한국어 메시지로 바꾼다
 * (LauncherError 는 그대로 둔다).
 */
async function withoutPaths(code, message, task) {
  try {
    return await task();
  } catch (error) {
    if (error instanceof LauncherError) {
      throw error;
    }

    throw new LauncherError(code, message, { cause: error.code || error.name });
  }
}

/** 다른 프로그램(대개 켜져 있는 게임)이 파일을 잡고 있을 때 나는 오류 코드. */
const IN_USE_CODES = ['EBUSY', 'EPERM', 'EACCES'];

/** 예상 못 한 오류를 화면에 보일 글. 파일 시스템 오류(path 가 있다)의 메시지에는 PC 의 경로가 들어 있으므로 코드만 적는다. */
function unexpectedMessage(error) {
  return `예상하지 못한 오류가 발생했습니다: ${error.path ? error.code : error.message}`;
}

module.exports = { IN_USE_CODES, LauncherError, unexpectedMessage, withoutPaths };
