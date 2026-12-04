'use strict';

/*
 * 화면의 설정 페이지에 저장하지 않은 변경 사항이 있는지 (저장하는 중인 것도 포함).
 *
 * 설정 페이지는 고친 것을 초안에 모아 두었다가 저장 버튼, 페이지 닫기, 런처 닫기 때 한 번에 저장한다. 초안이 남아 있는 동안
 * 런처가 업데이트를 설치하려고 스스로 다시 시작하면 그 초안을 잃으므로, main.js 는 이것을 바쁜 까닭의 하나로 본다 (updater.js 의 isBusy).
 * 화면은 값이 바뀔 때만 알려 주고(settings:dirty), 화면을 다시 읽거나 화면 프로세스가 죽으면 main.js 가 지운다.
 */

/**
 * @param {() => void} onChange 값이 바뀔 때마다 부른다. main.js 는 여기서 받아 둔 업데이트를 다시 판단한다
 * @returns {{set: (value: unknown) => void, active: () => boolean}}
 */
function createUnsavedSettings(onChange) {
  let unsaved = false;

  return {
    /** 화면이 보낸 값을 받는다. 화면이 보낸 값은 믿지 않고 true 만 "있음"으로 본다. */
    set(value) {
      const next = value === true;

      if (next !== unsaved) {
        unsaved = next;
        onChange();
      }
    },

    /** 저장하지 않은 변경 사항이 있는지. */
    active: () => unsaved,
  };
}

module.exports = { createUnsavedSettings };
