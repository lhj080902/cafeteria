'use strict';

/*
 * 스크린샷·패치노트·설정 창. 런처 창 왼쪽 아래 알약 칸을 누르면 따로 뜨는 창이다 (페이지마다 하나).
 *
 * 창은 런처 창과 같은 화면(index.html?page=<이름>)을 그 페이지만 보이게 띄운다. 메인 프로세스는 페이지 창이 보낸 요청 가운데
 * 아래 목록에 있는 것만 받고(런처 창은 모든 요청을 받는다), 알림도 그 창이 쓰는 것만 보낸다.
 * 요청을 새로 더하거나 페이지가 쓰는 기능을 바꾸면 이 목록을 함께 고친다.
 */

const PAGES = ['screenshots', 'patchnotes', 'settings'];

/** 페이지 창마다 받는 요청 (preload.js 의 invoke·send 채널). */
const PAGE_CHANNELS = {
  screenshots: [
    'screenshots:folders',
    'screenshots:list',
    'screenshots:thumbnail',
    'screenshots:view',
    'screenshots:copy',
    'screenshots:delete',
    'screenshots:deleteMany',
    'screenshots:openFolder',
    'screenshots:drag',
  ],
  patchnotes: ['app:patchNotes'],
  settings: [
    'state:get',
    'settings:update',
    'settings:defaults',
    'settings:dirty',
    'settings:setCurseforgeKey',
    'settings:chooseLauncher',
    'import:find',
    'import:chooseFolder',
    'import:run',
    'profiles:select',
    'profiles:settingsSources',
    'profiles:importSettings',
    'clientSettings:export',
    'clientSettings:import',
    'clientSettings:hasMacros',
    'update:check',
    'game:openLogs',
    'launcher:openFolder',
    'profiles:openFolder',
    'game:repair',
    'game:removeProfile',
    'app:openExternal',
  ],
};

/** 모든 페이지 창이 자기 창에 쓰는 요청 (머리 줄의 최소화·최대화·닫기). */
const WINDOW_CHANNELS = ['window:minimize', 'window:maximize', 'window:close'];

/** 페이지 창마다 보내는 알림. 런처 창은 모든 알림을 받는다. */
const PAGE_EVENTS = {
  screenshots: ['profiles-changed'],
  patchnotes: [],
  settings: ['update', 'progress', 'profiles-changed'],
};

/** 설정 창에서 처음에 보여 줄 수 있는 섹션 id (index.html 의 settings-*). */
const SETTINGS_SECTION = /^settings-[a-z]{1,20}$/;

/** 페이지 이름이면 그대로, 아니면 null. */
function pageName(value) {
  return PAGES.includes(value) ? value : null;
}

/** 설정 창의 섹션 id 이면 그대로, 아니면 null. 설정 창이 아니면 언제나 null. */
function sectionName(page, value) {
  return page === 'settings' && typeof value === 'string' && SETTINGS_SECTION.test(value) ? value : null;
}

/**
 * 열린 페이지 창을 관리한다. 페이지마다 창은 하나다.
 * @param {{create: (page: string, section: string | null) => import('electron').BrowserWindow, onChange?: (pages: string[]) => void}} options
 *   create 는 새 창을 만든다. onChange 는 열린 페이지 목록(PAGES 순서)이 바뀔 때마다 부른다
 */
function createPageWindows({ create, onChange = () => {} }) {
  /** 페이지 이름 → 창 */
  const windows = new Map();
  const live = (win) => Boolean(win) && !win.isDestroyed();
  const openPages = () => PAGES.filter((page) => live(windows.get(page)));

  /** 화면이 페이지 창의 것이면 그 페이지 이름, 아니면 null. */
  function pageOf(contents) {
    for (const [page, win] of windows) {
      if (live(win) && win.webContents === contents) {
        return page;
      }
    }

    return null;
  }

  return {
    /**
     * 페이지 창을 연다. 이미 열려 있으면 앞으로 가져오고, 설정 창이면 고른 섹션을 알린다.
     * 페이지 이름이 아니면 아무것도 하지 않고 null 을 돌려준다.
     */
    open(name, section = null) {
      const page = pageName(name);

      if (!page) {
        return null;
      }

      const shown = sectionName(page, section);
      const existing = windows.get(page);

      if (live(existing)) {
        if (existing.isMinimized()) {
          existing.restore();
        }

        existing.show();
        existing.focus();

        if (shown) {
          existing.webContents.send('page-section', shown);
        }

        return existing;
      }

      const win = create(page, shown);
      windows.set(page, win);
      win.on('closed', () => {
        if (windows.get(page) === win) {
          windows.delete(page);
          onChange(openPages());
        }
      });
      onChange(openPages());
      return win;
    },

    pageOf,

    /** 페이지 창의 화면이 이 요청을 보낼 수 있는지. 페이지 창이 아니면 false. */
    allows(contents, channel) {
      const page = pageOf(contents);
      return page !== null && (PAGE_CHANNELS[page].includes(channel) || WINDOW_CHANNELS.includes(channel));
    },

    /** 이 알림을 받는 페이지 창들. */
    recipients(channel) {
      return PAGES.filter((page) => live(windows.get(page)) && PAGE_EVENTS[page].includes(channel)).map((page) => windows.get(page));
    },

    /** 열린 창 (없으면 null). */
    get(name) {
      const win = windows.get(name);
      return live(win) ? win : null;
    },

    openPages,

    /** 열린 페이지 창을 모두 닫는다. 설정 창은 저장하지 않은 변경 사항이 있으면 먼저 저장하고 스스로 닫힌다. */
    closeAll() {
      for (const win of windows.values()) {
        if (live(win)) {
          win.close();
        }
      }
    },
  };
}

module.exports = { PAGES, PAGE_CHANNELS, WINDOW_CHANNELS, PAGE_EVENTS, pageName, sectionName, createPageWindows };
