'use strict';

/*
 * 화면의 설정 페이지에 저장하지 않은 변경 사항이 있는지 (저장하는 중인 것도 포함).
 *
 * 설정 페이지는 고친 것을 초안에 모아 두었다가 저장 버튼, 페이지 닫기, 런처 닫기 때 한 번에 저장한다. 초안이 남아 있는 동안
 * 런처가 업데이트를 설치하려고 스스로 다시 시작하면 그 초안을 잃으므로, main.js 는 이것을 바쁜 까닭의 하나로 본다 (updater.js 의 isBusy).
 * 화면은 값이 바뀔 때만 알려 주고(settings:dirty), 화면이 새 문서를 읽기 시작하거나(다시 읽기) 화면 프로세스가 죽으면 지운다 (watch).
 */

/**
 * @param {() => void} onChange 값이 바뀔 때마다 부른다. main.js 는 여기서 받아 둔 업데이트를 다시 판단한다
 * @returns {{set: (value: unknown) => void, active: () => boolean, watch: (contents: import('electron').WebContents) => void}}
 */
function createUnsavedSettings(onChange) {
  let unsaved = false;

  /** 화면이 보낸 값을 받는다. 화면이 보낸 값은 믿지 않고 true 만 "있음"으로 본다. */
  function set(value) {
    const next = value === true;

    if (next !== unsaved) {
      unsaved = next;
      onChange();
    }
  }

  return {
    set,

    /** 저장하지 않은 변경 사항이 있는지. */
    active: () => unsaved,

    /**
     * 런처 창의 화면이 새 문서로 바뀌기 시작하거나 화면 프로세스가 죽으면 지운다. 새 문서의 설정 페이지는 깨끗하게 시작한다.
     * 읽기가 끝날 때(did-finish-load) 지우면 새 문서가 그 전에 보낸 "있음"까지 지워지고, 화면은 값이 바뀔 때만 보내므로 다시 알 길이 없다.
     * 같은 문서 안의 이동(#주소, pushState)이나 하위 프레임의 이동은 문서가 그대로라서 지우지 않는다.
     */
    watch(contents) {
      contents.on('did-start-navigation', (details) => {
        if (details.isMainFrame && !details.isSameDocument) {
          set(false);
        }
      });
      contents.on('render-process-gone', () => set(false));
    },
  };
}

module.exports = { createUnsavedSettings };
