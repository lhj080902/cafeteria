'use strict';

const api = window.cafeteria;
const $ = (selector) => document.querySelector(selector);
/**
 * 이 화면이 페이지 창(스크린샷·패치노트·설정)이면 그 페이지 이름, 런처 창이면 null.
 * 페이지 창은 런처 창과 같은 index.html 을 ?page=<이름> 으로 띄워서 그 페이지 하나만 보여 준다 (메인의 page-windows.js).
 */
const PAGE_WINDOW = ['screenshots', 'patchnotes', 'settings'].find((name) => name === new URLSearchParams(location.search).get('page')) || null;
const compactNumber = new Intl.NumberFormat('ko-KR', { notation: 'compact', maximumFractionDigits: 1 });

const SOURCE_LABELS = { modrinth: 'Modrinth', curseforge: 'CurseForge', local: '직접 추가', builtin: '기본 설치', performance: '자동 설치' };

const state = {
  /** 메인 프로세스가 알려 준 현재 상태 (버전, 설치 여부, 설정) */
  info: null,
  /** 받은 런처 업데이트 상태 가운데 가장 새것 (seq 가 가장 큰 것). 아직 없으면 null */
  update: null,
  browse: { source: 'modrinth', query: '', page: 0, started: false, requestId: 0 },
  /** 설치 진행률을 표시할 버튼: 진행 범위 이름 → 버튼 */
  installButtons: new Map(),
  /**
   * 내 모드: list 는 마지막으로 받은 목록(아직 없으면 null), query·filter 는 검색칸의 글과 골라 보기('all' | 'on' | 'off' | 'update').
   * shown 은 그 목록의 비교할 값(modsFingerprint), requestId·shownId 는 마지막 요청과 지금 그려 둔 요청의 번호.
   * switched 는 방금 켜거나 끈 모드 (.disabled 를 뺀 파일 이름 → 켰는지). 그 모드의 줄을 그 상태로 다시 그릴 때 한 번 움직인다.
   */
  mods: { list: null, query: '', filter: 'all', shown: null, requestId: 0, shownId: 0, switched: new Map() },
  /** 마지막으로 확인한 모드 업데이트 (메인 프로세스가 알려 준 것) */
  modUpdates: { updates: [], checked: 0, unknown: [], notes: [], checkedAt: null },
  /** play() 가 도는 동안 true. 이때는 play() 가 플레이 버튼과 안내 문구를 직접 쓴다. */
  playing: false,
  /** 안내 문구(#play-message)를 마지막으로 어느 상황('direct', 'official', 'running')에 맞춰 썼는지 */
  playMessageFor: null,
  /** 아직 끝나지 않은 login() 호출 수. 0 이 되면 로그인 버튼을 되돌린다. 그동안은 플레이와 계정 전환을 막는다. */
  loginPending: 0,
  /** 설치 복구를 누른 버튼 (도는 동안만, 아니면 null). 'repair' 진행률을 여기에 쓴다. */
  repairButton: null,
  /**
   * 스크린샷 화면: 지금까지 받은 수, 마지막 요청 번호(늦게 온 옛 응답을 버린다).
   * cards 는 지금 쪽의 칸들 (이름·크기·시각 → 요소), picked 는 여러 장을 지우려고 고른 파일 이름들 (다른 쪽에서 고른 것도 든다).
   */
  screenshots: {
    profileId: null, profileName: '', folderRequestId: 0, page: 0, order: 'newest', requestId: 0, items: [], total: 0, pageCount: 1, viewing: -1, cards: new Map(), picked: new Set(),
  },
  /** 탭마다 떠날 때의 스크롤 자리 (view-* id → px) */
  scrolled: {},
  /** 페이지 창이면 그 페이지('screenshots' | 'patchnotes' | 'settings'), 런처 창이면 null */
  page: null,
  /** 페이지 창을 닫는 중이면 그 작업 (설정 창은 저장이 끝나야 닫힌다) */
  pageClosing: null,
  /**
   * 설정 페이지: saved 는 마지막으로 저장된 값(메인 프로세스가 들고 있는 값), draft 는 화면에서 고치는 초안.
   * curseforgeClear 는 "키 삭제"를 눌러 둔 것, saving 은 저장하는 중이면 그 작업.
   * reportedDirty 는 저장하지 않은 변경 사항이 있는지 메인에 마지막으로 알린 값이다 (바뀔 때만 알린다).
   * macroProfile 은 문구를 적은 매크로가 있다고 마지막으로 답을 받은 프로필의 id(없으면 null), macroRequestId 는 마지막으로 물은 번호다 (checkSettingsMacros).
   */
  settingsPage: { saved: null, draft: null, curseforgeClear: false, saving: null, reportedDirty: false, macroProfile: null, macroRequestId: 0, importFailed: false },
  /** 창을 닫는 중이면 그 작업 (설정 창은 저장한 뒤에 닫는다). closeApproved 는 닫기로 정해져서 beforeunload 가 다시 막지 않는다는 뜻이다. */
  closing: null,
  closeApproved: false,
  /** 버전별 패치노트 (최신이 맨 앞). 받지 못했으면 null */
  patchNotes: null,
  /**
   * 스킨 탭: account 는 이 탭이 따르는 계정의 id (followAccount. 로그인하지 않았으면 null), data 는 메인이 준 상태,
   * preview 는 큰 미리보기에 띄운 스킨('current' 또는 등록한 스킨의 id), variant·cape 는 고른 모델과 망토.
   * viewer 는 큰 미리보기, cardViewers 는 카드의 작은 미리보기, addViewer·addVariant 는 새 스킨 추가 창의 것.
   * loadFailed 는 처음 받기에 실패해서 보여 줄 상태가 없다는 뜻이다 (다시 시도 버튼을 보여 준다).
   */
  skins: {
    account: null,
    data: null,
    preview: null,
    variant: 'classic',
    cape: null,
    requestId: 0,
    applying: false,
    loadFailed: false,
    viewer: null,
    cardViewers: [],
    addViewer: null,
    addVariant: 'classic',
  },
  /** 런처 창이 마지막으로 그린 고른 프로필('id:로더', 프로필이 없으면 ''). 바뀌면 앞 프로필의 안내와 모드 목록을 버린다. 그리기 전이면 null. */
  shownProfile: null,
  /** 프로필 탭의 카드를 마지막으로 그린 값 (renderProfileCards). 같으면 다시 그리지 않아서 열린 [⋯] 메뉴와 키보드 포커스가 그대로 남는다. */
  shownCards: null,
  /** 열린 메뉴(#popup-menu, openMenu): anchor 는 그것을 연 버튼, top 은 열 때 그 버튼의 화면 위치 (버튼이 움직이면 닫는다). 닫혀 있으면 null. */
  menu: null,
  /** 목록을 펼친 프로필 선택 칸 (createProfilePicker 가 만든 것). 한 번에 하나만 펼친다. 닫혀 있으면 null. */
  picker: null,
  /**
   * 새 프로필·편집 창: editing 은 고치는 프로필의 id(새 프로필이면 null), loader 는 고른 로더, javaPath 는 고치는 프로필의 Java 경로,
   * autoName 은 이름을 손대지 않아서 버전·로더를 따라 바꾸는지, optiFineRequestId 는 옵티파인 상태를 마지막으로 물은 번호(늦게 온 옛 응답을 버린다).
   */
  profileDialog: { editing: null, loader: 'fabric', javaPath: '', autoName: true, optiFineRequestId: 0 },
  /** 클라이언트 설정 가져오기 창: 받는 프로필과 원본 후보 (메인의 profiles:settingsSources) */
  settingsImport: { target: null, sources: [] },
  settingsRestore: { profile: null, backups: [] },
};

/** 끌어다 놓은 프로필을 읽기 전에 보는 최대 크기. 메인 프로세스의 한도(profile-file.js 의 LIMITS.fileBytes)와 같게 둔다. */
const MAX_PROFILE_BYTES = 200 * 1024 * 1024;
/** 끌어다 놓은 파일 가운데 프로필로 가져올 것 */
const PROFILE_FILE_PATTERN = /\.cafeteria-profile$/i;

/** 플레이 버튼 옆 기본 안내 문구 */
const PLAY_MESSAGES = {
  direct: '플레이를 누르면 게임이 실행됩니다.',
  official: '플레이를 누르면 공식 런처가 열립니다.',
  running: '게임이 실행 중입니다.',
  blocked: '지금은 이 프로필로 플레이할 수 없습니다.',
};

/** { ok, data } 응답에서 data 를 꺼낸다. 실패 응답이면 안내문을 담은 오류를 던진다. */
async function unwrap(promise) {
  const response = await promise;

  if (!response.ok) {
    const error = new Error(response.error.message);
    error.code = response.error.code;
    throw error;
  }

  return response.data;
}

/** 요소를 만든다. 외부에서 온 글자는 항상 textContent 로 넣어서 HTML 로 해석되지 않게 한다. */
function el(tag, { className, text, attrs = {}, on = {} } = {}, children = []) {
  const node = document.createElement(tag);

  if (className) {
    node.className = className;
  }

  if (text !== undefined) {
    node.textContent = text;
  }

  for (const [name, value] of Object.entries(attrs)) {
    node.setAttribute(name, value);
  }

  for (const [name, listener] of Object.entries(on)) {
    node.addEventListener(name, listener);
  }

  node.append(...children.filter(Boolean));
  return node;
}

/* ── 움직임 ───────────────────────────────────── */

/** styles.css 의 움직임 길이(--motion-in, --motion-out)를 ms 로. 움직임을 끈 사람에게는 0 이다. */
function motionMs(name) {
  const value = getComputedStyle(document.documentElement).getPropertyValue(name).trim();
  return parseFloat(value) * (value.endsWith('ms') ? 1 : 1000) || 0;
}

/** 흐려지는 중인 요소와, 그 흐려짐을 바로 끝내는 함수. */
const fading = new Map();

/**
 * 요소에 className 을 붙여 흐려지게 하고(styles.css 가 투명도를 0 으로 옮긴다), 다 흐려지면 className 을 떼고 done 을 부른다.
 * 흐려지는 동안에는 누를 수도 키보드 포커스를 받을 수도 없다 (inert). 움직임을 끈 사람에게는 바로 끝난다.
 * transitionend 가 오지 않아도(나타나는 움직임이 아직 돌고 있었을 때 등) 흐려지는 시간(motion)이 지나면 끝낸다.
 */
function fadeOut(node, className, done, motion = '--motion-out') {
  const length = motionMs(motion);
  let timer = null;
  const ended = (event) => {
    if (event.target === node && event.propertyName === 'opacity') {
      finish();
    }
  };
  const finish = () => {
    clearTimeout(timer);
    node.removeEventListener('transitionend', ended);
    fading.delete(node);
    node.classList.remove(className);
    node.inert = false;
    done();
  };

  node.classList.add(className);
  node.inert = true;
  fading.set(node, finish);

  if (length === 0) {
    finish();
    return;
  }

  node.addEventListener('transitionend', ended);
  timer = setTimeout(finish, length + 50);
}

/** 흐려지는 중이면 바로 끝내고, 숨긴 것을 화면에 반영한다 (곧바로 다시 펼치면 나타나는 움직임이 처음부터 돈다). */
function finishFade(node) {
  fading.get(node)?.();
  node.getBoundingClientRect();
}

/**
 * 한 번만 도는 나타나는 움직임(styles.css 에서 className 에 붙인 animation)을 돌린다. 다 돌면 className 을 뗀다
 * (탭을 다시 열 때 또 돌지 않게. 탭을 떠나 멈춘 것도 뗀다). 움직임을 끈 사람에게는 붙이지 않는다
 * (길이가 0 인 움직임은 animationend 가 오지 않을 때가 있어서 className 이 남는다).
 */
function playOnce(node, className) {
  if (motionMs('--motion-in') === 0) {
    return;
  }

  const done = () => {
    node.classList.remove(className);
    node.removeEventListener('animationend', done);
    node.removeEventListener('animationcancel', done);
  };
  node.classList.add(className);
  node.addEventListener('animationend', done);
  node.addEventListener('animationcancel', done);
}

/**
 * 대화상자가 닫히며 흐려지는 것(styles.css 의 .dialog)이 끝난 뒤에 run 을 부른다. 흐려지는 동안 안의 그림이 먼저 없어지지 않게 한다.
 * 그사이 다시 열렸으면 부르지 않는다. 움직임을 끈 사람에게는 바로 부른다.
 */
function afterDialogClosed(dialog, run) {
  Promise.allSettled(dialog.getAnimations().map((animation) => animation.finished)).then(() => {
    if (!dialog.open) {
      run();
    }
  });
}

/* ── 알림 ─────────────────────────────────────── */

/** 알림은 많아야 이만큼 쌓아 둔다. 사라지는 중인 알림(.leaving)은 세지 않는다. */
const MAX_TOASTS = 3;

/** 알림이 떠 있는 시간(ms). 버튼이 달린 것은 누를 틈을, 오류와 경고는 읽을 틈을 더 준다 (글이 길면 더 오래, 많아야 15초). */
const TOAST_MS = 5000;
const TOAST_ACTION_MS = 9000;
const readingMs = (text) => Math.min(15_000, Math.max(8000, text.length * 80));

/** 알림이 떠 있는 시간을 이만큼씩 센다 (ms). */
const TOAST_TICK_MS = 250;

/** 알림을 흐려지게 한 뒤 지운다. 흐려지는 동안은 셀 때 빠지고 누를 수 없다. 눌러서 닫으면 바로, 시간이 지나서 사라지는 것(expired)은 서서히 흐려진다. */
function dismissToast(node, { expired = false } = {}) {
  if (node.isConnected && !node.classList.contains('leaving')) {
    node.classList.toggle('expired', expired);
    fadeOut(node, 'leaving', () => node.remove(), expired ? '--motion-fade' : '--motion-out');
  }
}

/**
 * lifetime(ms) 이 지나면 알림을 서서히 지운다. 마우스를 올렸거나 키보드로 그 안의 버튼에 가 있거나 창이 보이지 않는 동안에는(최소화 등)
 * 세지 않고, 그 뒤에 처음부터 다시 센다. 가만히 있는 마우스 밑에 나타나거나 밀려 내려온 것(:hover 는 참이다)과, 마우스로 누른 버튼에
 * 남은 포커스는 치지 않는다. 치면 아래 알림을 닫거나 [복사] 를 누른 뒤에 마우스를 치울 때까지 사라지지 않는다.
 */
function expireToast(node, lifetime) {
  let left = lifetime;
  let pointed = false;
  node.addEventListener('mousemove', () => {
    pointed = true;
  });
  node.addEventListener('mouseleave', () => {
    pointed = false;
  });
  const timer = setInterval(() => {
    if (!node.isConnected) {
      clearInterval(timer);
    } else if (document.hidden || pointed || node.matches(':has(:focus-visible)')) {
      left = lifetime;
    } else {
      left -= TOAST_TICK_MS;

      if (left <= 0) {
        clearInterval(timer);
        dismissToast(node, { expired: true });
      }
    }
  }, TOAST_TICK_MS);
}

/**
 * 알림을 맨 아래에 쌓고 lifetime(ms) 뒤에 지운다. 같은 글은 하나만 두고(버튼으로 다른 일을 하는 것은 빼고), MAX_TOASTS 를 넘으면
 * 오류와 경고가 아닌 것부터, 그다음은 오래된 것부터 지운다. 되돌리기 같은 버튼이 있는 것은 맨 나중이다.
 */
function showToast(node, lifetime) {
  const stack = $('#toasts');
  const textOf = (other) => other.querySelector('.toast-text').textContent;
  const shown = () => [...stack.children].filter((other) => !other.classList.contains('leaving'));

  for (const other of shown()) {
    if (textOf(other) === textOf(node) && !other.querySelector('.toast-action')) {
      dismissToast(other);
    }
  }

  const older = shown();

  if (older.length >= MAX_TOASTS) {
    const plain = older.filter((other) => !other.querySelector('.toast-action'));
    dismissToast(plain.find((other) => !other.matches('.error, .warn')) || plain[0] || older[0]);
  }

  stack.append(node);
  expireToast(node, lifetime);
}

/**
 * 알림을 띄운다. 몇 초 뒤에 저절로 사라진다. 오류는 더 오래 떠 있고 [복사] 로 글을 복사하거나 [닫기] 로 바로 닫을 수 있다.
 * action({ label, run })을 주면 버튼을 단다. 누르면 알림을 닫고 그 일을 한다.
 */
function toast(message, kind = 'info', { action } = {}) {
  const button = (label, run, className = '') => el('button', { className: `button ${className}`, text: label, attrs: { type: 'button' }, on: { click: run } });
  const buttons = [];

  if (action) {
    const press = () => {
      dismissToast(node);
      action.run();
    };
    buttons.push(button(action.label, press, 'toast-action'));
  }

  if (kind === 'error') {
    const copy = button('복사', () =>
      navigator.clipboard.writeText(message).then(
        () => {
          copy.textContent = '복사했습니다';
        },
        () => {
          copy.textContent = '복사하지 못했습니다';
        },
      ),
    );
    buttons.push(copy, button('닫기', () => dismissToast(node), 'toast-close'));
  }

  const node = el('div', { className: `toast ${kind}` }, [el('div', { className: 'toast-text', text: message })]);

  if (buttons.length > 0) {
    node.append(el('div', { className: 'toast-actions' }, buttons));
  }

  showToast(node, kind === 'error' ? readingMs(message) : action ? TOAST_ACTION_MS : TOAST_MS);
  return node;
}

/**
 * 놓치면 안 되는 안내 (경고 색). 오류만큼 떠 있고 누르면 바로 닫힌다. 줄마다 요소 하나, 글자는 textContent 로만 넣는다 (모드 이름은 남이 쓴 글자다).
 */
function notice(lines) {
  const text = el('div', { className: 'toast-text' }, lines.map((line) => el('div', { text: line })));
  const node = el('div', { className: 'toast warn', attrs: { title: '눌러서 닫기' } }, [text]);
  node.addEventListener('click', () => dismissToast(node));
  showToast(node, readingMs(lines.join('\n')));
  return node;
}

/** 알림이 떠 있는 동안 본문을 알림 더미만큼 더 내릴 수 있게 한다 (styles.css 의 --toasts-space). 맨 아래 줄의 버튼이 알림에 가려지지 않는다. */
function watchToasts() {
  const stack = $('#toasts');
  new ResizeObserver(() => {
    // 18px 는 알림 더미와 창 아래의 사이 (styles.css 의 .toasts)
    document.body.style.setProperty('--toasts-space', stack.childElementCount > 0 ? `${stack.offsetHeight + 18}px` : '0px');
  }).observe(stack);
}

/** 오류 알림 하나에 보여 줄 목록의 최대 길이 (줄 수, 한 줄 안에서는 쉼표로 이은 항목 수). */
const MAX_ERROR_ITEMS = 10;

/**
 * 오류 안내문이 화면을 넘치지 않게 줄인다. 프로필 오류의 안내문에는 파일 이름이 수백 개 들어 있을 수 있다.
 * 줄마다 하나씩 적힌 목록은 처음 10줄만, 한 줄에 쉼표로 이어 적힌 목록은 처음 10개만 남기고 나머지는 개수로 알린다.
 */
function clampErrorMessage(message) {
  const clamp = (items, separator) =>
    (items.length > MAX_ERROR_ITEMS ? [...items.slice(0, MAX_ERROR_ITEMS), `… 외 ${items.length - MAX_ERROR_ITEMS}개`] : items).join(separator);

  return clamp(
    message.split('\n').map((line) => clamp(line.split(', '), ', ')),
    '\n',
  );
}

function showError(error) {
  toast(clampErrorMessage(String(error.message)), 'error');
}

function formatSize(bytes) {
  return bytes >= 1024 * 1024 ? `${(bytes / 1024 / 1024).toFixed(1)} MB` : `${Math.max(1, Math.round(bytes / 1024))} KB`;
}

function setChip(node, text, kind) {
  node.textContent = text;
  node.classList.remove('ok', 'warn', 'error');

  if (kind) {
    node.classList.add(kind);
  }
}

/* ── 화면 전환 ─────────────────────────────────── */

function showView(name) {
  // 펼쳐 둔 메뉴와 프로필 목록은 닫는다 (떠나는 탭에 남지 않게).
  closePopups();
  // 탭은 스크롤 칸 하나를 함께 쓴다. 떠나는 탭의 자리를 적어 두고, 돌아오면 그 자리에서 이어 본다.
  const content = $('.content');
  state.scrolled[document.querySelector('.view.active').id] = content.scrollTop;

  for (const button of document.querySelectorAll('.nav-item')) {
    button.classList.toggle('active', button.dataset.view === name);
  }

  for (const view of document.querySelectorAll('.view')) {
    view.classList.toggle('active', view.id === `view-${name}`);
  }

  // 탭을 누른 뒤로는 선택 표시가 새 탭으로 옮겨 가고 본문이 나타난다 (styles.css 의 tab-moved. 켤 때의 첫 화면은 움직이지 않는다).
  document.body.classList.add('tab-moved');
  placeTabMarker();

  content.scrollTop = state.scrolled[`view-${name}`] || 0;

  // 프로필 탭의 카드에는 모드 수와 실행 중 표시가 있어서 열 때마다 새로 받는다.
  if (name === 'home' || name === 'profiles') {
    refreshState().catch(showError);
  } else if (name === 'mods') {
    refreshMods();
  } else if (name === 'browse') {
    if (state.browse.started) {
      refreshInstallButtons();
    } else {
      searchMods(true);
    }
  } else if (name === 'skins') {
    loadSkins();
  }
}

/** 사이드바의 선택 표시(styles.css 의 .sidebar::before)를 선택한 탭의 자리와 높이에 맞춘다. */
function placeTabMarker() {
  const tab = document.querySelector('.nav-item.active');
  const sidebar = $('.sidebar');
  sidebar.style.setProperty('--tab-top', `${tab.offsetTop}px`);
  sidebar.style.setProperty('--tab-height', `${tab.offsetHeight}px`);
}

/** 탭의 크기가 바뀌면(처음 그릴 때, 내 모드 탭의 업데이트 수 표시 등) 선택 표시를 다시 맞춘다. */
function watchTabMarker() {
  const observer = new ResizeObserver(placeTabMarker);

  for (const tab of document.querySelectorAll('.nav-item')) {
    observer.observe(tab);
  }
}

/* ── 상태 표시 (홈, 사이드바) ──────────────────── */

async function refreshState() {
  state.info = await unwrap(api.getState());
  renderState();
}

function renderState() {
  const { info } = state;
  // 버전과 로더는 고른 프로필을 따른다.
  $('#version-label').textContent = info.profile ? profileKind(info.profile) : '프로필 없음';
  $('#app-version-label').textContent = `런처 v${info.appVersion}`;
  $('#hero-subtitle').textContent = heroSubtitle(info);
  $('#browse-subtitle').textContent = info.minecraftVersion ? `Minecraft ${info.minecraftVersion} · Fabric 모드` : 'Fabric 모드';

  const direct = info.launch.mode === 'direct';
  const chip = $('#install-status');

  // 고른 프로필이 없거나 그 폴더를 찾을 수 없으면 설치 상태를 말할 수 없다. 머리글·안내처럼 그 사정을 보여 준다.
  if (!info.profile || info.profile.unavailable) {
    setChip(chip, info.profile ? '폴더 없음' : '프로필 없음', 'error');
  } else if (direct) {
    if (!info.account.loggedIn) {
      setChip(chip, '로그인 필요', 'warn');
    } else if (info.status.installed) {
      setChip(chip, '준비됨', 'ok');
    } else {
      setChip(chip, '설치 전', 'warn');
    }
  } else if (!info.status.officialLauncherFound) {
    setChip(chip, '공식 런처 필요', 'error');
  } else if (info.status.installed) {
    setChip(chip, '설치됨', 'ok');
  } else {
    setChip(chip, '설치 전', 'warn');
  }

  $('#launcher-missing').hidden = direct || info.status.officialLauncherFound;

  renderAccount();
  followAccount();

  // 프로필을 바꾸면 플레이 안내를 새로 써야 하므로 플레이 버튼보다 먼저 그린다.
  if (!PAGE_WINDOW) {
    renderProfiles();
  }

  renderPlayButton();
  renderUpdate(info.update);
}

/** 홈 머리글의 버전 줄. Fabric 은 로더 버전까지, 옵티파인은 판 이름까지 적는다 (바닐라는 로더 버전이 없다). */
function heroSubtitle({ profile, loaderVersion }) {
  if (!profile) {
    return '프로필 없음';
  }

  if (profile.unavailable) {
    return profileKind(profile);
  }

  const loader = profile.loader === 'fabric' ? 'Fabric Loader' : LOADER_NAMES[profile.loader];
  return `Minecraft ${profile.minecraft} · ${[loader, loaderVersion].filter(Boolean).join(' ')}`;
}

/* ── 런처 업데이트 ─────────────────────────────── */

function renderUpdate(update) {
  if (!update) {
    return;
  }

  // 이미 받은 것보다 앞선 상태(늦게 닿은 state:get 의 답)는 받은 것 가운데 가장 새것으로 바꾼다 (seq 는 main.js 의 updateSeq).
  if (state.update && update.seq < state.update.seq) {
    update = state.update;
  }

  // 첫 state:get 의 답을 기다리는 동안 온 알림은 적어만 두고, 그 답이 오면 그린다.
  state.update = update;

  if (!state.info) {
    return;
  }

  state.info.update = update;
  const version = `v${state.info.appVersion}`;
  const statusTexts = {
    idle: `현재 버전 ${version}`,
    checking: '새 버전이 있는지 확인하는 중...',
    'up-to-date': `최신 버전을 쓰고 있습니다 (${version}).`,
  };
  $('#update-status').textContent = statusTexts[update.status] || update.message || `현재 버전 ${version}`;

  // 사이드바 알림: 새 버전을 받고 있거나, 받아 뒀거나, 곧 설치하려고 다시 시작하거나, 직접 받아야 할 때만 보인다.
  const box = $('#update-box');
  const action = $('#update-action');
  const showProgress = update.status === 'downloading';
  box.hidden = !['downloading', 'ready', 'installing', 'available'].includes(update.status);
  $('#update-progress').hidden = !showProgress;
  // 런처가 스스로 다시 시작하는 중에는 누를 것이 없다.
  action.hidden = showProgress || update.status === 'installing';

  if (update.status === 'downloading') {
    $('#update-text').textContent = `새 버전 ${update.version} 받는 중 ${update.percent || 0}%`;
    $('#update-progress-fill').style.width = `${update.percent || 0}%`;
  } else if (update.status === 'ready') {
    if (update.restarting) {
      // 방금 버튼으로 설치를 시작했다. 런처가 꺼지기 전까지 보이는 문구다. 꺼지지 않으면 다시 누를 수 있게 버튼은 그대로 둔다.
      $('#update-text').textContent = `새 버전 ${update.version} 설치 중... 곧 다시 시작합니다`;
    } else {
      $('#update-text').textContent =
        update.auto === 'waiting' ? `새 버전 ${update.version} 준비 완료 (하던 일이 끝나면 자동으로 설치)` : `새 버전 ${update.version} 준비 완료`;
    }

    action.textContent = '재시작해서 설치';
  } else if (update.status === 'installing') {
    $('#update-text').textContent = `새 버전 ${update.version} 설치 중... 곧 다시 시작합니다`;
  } else if (update.status === 'available') {
    $('#update-text').textContent = `새 버전 ${update.version} 이 나왔습니다`;
    action.textContent = '받으러 가기';
  }
}

async function runUpdateAction() {
  const { update, releasesUrl } = state.info;

  try {
    if (update.status === 'ready') {
      // 런처가 꺼졌다가 다시 켜진다. 설정 창에 저장하지 않은 변경 사항이 있으면 메인 프로세스가 설치하지 않고 알린다.
      await unwrap(api.installUpdate());
    } else if (update.status === 'available') {
      await unwrap(api.openExternal(releasesUrl));
    }
  } catch (error) {
    showError(error);
  }
}

/* ── 설정 가져오기 ─────────────────────────────── */

/**
 * 설정 가져오기 항목이 보이면 이 PC 에서 가져올 설정을 찾는다 (PC 의 폴더를 훑는 일이라 설정 창을 열 때마다 하지 않는다).
 * 지나가는 동안 찾으면 목록이 길어지면서 가려던 자리가 밀리므로 스크롤이 멈춘 뒤에 본다. 한 번 찾으면 [다시 찾기] 를 누를 때까지 그 결과를 쓴다.
 */
function loadImportSourcesOnceShown() {
  const scroller = $('#settings-scroll');
  const watching = new AbortController();
  const look = () => {
    const view = scroller.getBoundingClientRect();
    const section = $('#settings-import').getBoundingClientRect();

    if (section.top < view.bottom && section.bottom > view.top) {
      watching.abort();
      loadImportSources();
    }
  };

  scroller.addEventListener('scrollend', look, { signal: watching.signal });
  window.addEventListener('resize', look, { signal: watching.signal });
  look();
}

async function loadImportSources() {
  const list = $('#import-sources');
  const notice = $('#import-notice');
  state.settingsPage.importFailed = false;
  notice.hidden = true;
  list.replaceChildren(el('div', { className: 'empty', text: 'PC에서 가져올 수 있는 설정을 찾는 중...' }));

  let result;

  try {
    result = await unwrap(api.findImportSources());
  } catch (error) {
    // 선택한 프로필의 폴더를 읽을 수 없다. 다른 프로필을 선택하면 다시 찾는다 (설정 창의 onProfilesChanged).
    state.settingsPage.importFailed = true;
    list.replaceChildren(el('div', { className: 'empty', text: error.message }));
    return;
  }

  list.replaceChildren();

  if (result.lunarSettingsDirectory) {
    notice.hidden = false;
    notice.textContent =
      '루나 클라이언트 자체 기능(루나의 줌·프리룩·HUD 위치 등)의 설정은 형식이 달라 자동으로 옮길 수 없습니다.\n' +
      '게임 안에서 오른쪽 Shift 를 눌러 Cafeteria 설정 메뉴에서 다시 맞춰 주세요. 아래 항목(게임 설정, 서버 목록, 미니맵 등)은 그대로 가져올 수 있습니다.';
  }

  if (result.sources.length === 0) {
    list.append(
      el('div', {
        className: 'empty',
        text:
          '가져올 수 있는 설정을 찾지 못했습니다.\n' +
          '루나 런처에서 프로필 설정(톱니바퀴) → Mods 탭의 폴더 아이콘을 누르면 실제 폴더가 열립니다.\n' +
          '그 위치를 확인한 뒤 "폴더 직접 선택"을 눌러 options.txt 나 config 폴더가 들어 있는 게임 폴더를 선택해 주세요.',
      }),
    );
    return;
  }

  for (const source of result.sources) {
    list.append(sourceCard(source));
  }
}

function sourceCard(source) {
  const checkboxes = new Map();
  const card = el('div', { className: 'source' }, [
    el('div', { className: 'source-title', text: source.label }),
    el('div', { className: 'source-path', text: source.directory }),
  ]);

  for (const item of source.items) {
    const checkbox = el('input', { attrs: { type: 'checkbox', 'data-item': item.id } });
    checkbox.checked = item.selected;
    checkboxes.set(item.id, checkbox);
    card.append(
      el('label', { className: 'import-item' }, [
        checkbox,
        el('div', { className: 'import-item-text' }, [el('strong', { text: item.label }), el('span', { text: item.description })]),
        el('div', { className: 'import-item-size', text: `파일 ${item.files}${item.countCapped ? '+' : ''}개 · ${formatSize(item.bytes)}` }),
      ]),
    );
  }

  const overwrite = el('input', { attrs: { type: 'checkbox' } });
  // 누를 때 고른 프로필의 폴더로 복사한다.
  const button = el('button', { className: 'button primary', text: '가져오기', attrs: { type: 'button' } });
  button.addEventListener('click', async () => {
    const itemIds = [...checkboxes].filter(([, checkbox]) => checkbox.checked).map(([id]) => id);

    if (itemIds.length === 0) {
      toast('가져올 항목을 하나 이상 선택해 주세요.', 'error');
      return;
    }

    setButtonBusy(button, true);
    button.textContent = '복사 중...';

    try {
      const result = await unwrap(api.runImport(source.directory, itemIds, overwrite.checked));
      const skipped = result.skipped > 0 ? `\n이미 있어서 건너뛴 파일 ${result.skipped}개 (덮어쓰려면 "이미 있는 파일 덮어쓰기"를 켜세요)` : '';
      const lines = [`파일 ${result.copied}개를 가져왔습니다.${skipped}`];

      if (result.optionsMerged) {
        lines.push('options.txt: 조작키와 게임 설정을 지금 설정에 합쳤습니다.');
      }

      if (result.skippedKeys?.length > 0) {
        lines.push(`이 버전에 없는 키라서 옮기지 않은 조작키: ${result.skippedKeys.join(', ')}`);
      }

      if (result.backedUp) {
        lines.push(UNDO_HINT);
      }

      toast(lines.join('\n'), 'success');
    } catch (error) {
      showError(error);
    } finally {
      setButtonBusy(button, false);
      button.textContent = '가져오기';
    }
  });

  card.append(el('div', { className: 'source-footer' }, [el('label', {}, [overwrite, el('span', { text: '이미 있는 파일 덮어쓰기' })]), button]));
  return card;
}

async function chooseImportFolder() {
  try {
    const source = await unwrap(api.chooseImportFolder());

    if (!source) {
      return;
    }

    if (source.items.length === 0) {
      toast('이 폴더에는 가져올 수 있는 설정이 없습니다.\noptions.txt 나 config 폴더가 들어 있는 게임 폴더를 선택해 주세요.', 'error');
      return;
    }

    const list = $('#import-sources');
    const empty = list.querySelector('.empty');

    if (empty) {
      empty.remove();
    }

    list.prepend(sourceCard(source));
  } catch (error) {
    showError(error);
  }
}

/** 홈의 큰 안내. actions({ label, run })는 그 문제를 고치러 가는 버튼들이다 (run 은 누른 버튼을 받는다). */
function setNotice(message, kind, actions = []) {
  const notice = $('#home-notice');
  notice.hidden = !message;
  notice.classList.toggle('error', kind === 'error');
  notice.replaceChildren(el('div', { className: 'notice-text', text: message || '' }));

  if (actions.length > 0) {
    const buttons = actions.map(({ label, run }) => el('button', { className: 'button', text: label, attrs: { type: 'button' }, on: { click: (event) => run(event.currentTarget) } }));
    notice.append(el('div', { className: 'notice-actions' }, buttons));
  }
}

function setPlayProgress(fraction) {
  $('#play-progress-fill').style.width = `${Math.round(Math.min(1, Math.max(0, fraction)) * 100)}%`;
}

/** 내려받기의 남은 시간. 아직 모르면 ''. */
function remainingText(seconds) {
  if (typeof seconds !== 'number') {
    return '';
  }

  return seconds < 60 ? '1분 안에 끝납니다' : `약 ${Math.round(seconds / 60)}분 남음`;
}

/** 플레이할 수 없는 프로필이면 그 까닭 (폴더를 찾을 수 없음, 정식판을 기다리는 옵티파인), 아니면 ''. 메인도 같은 까닭으로 거절한다. */
function playBlocked(profile) {
  return profile && (profile.unavailable || waitingForOptiFine(profile)) ? profileNote(profile) : '';
}

/**
 * 플레이 버튼과 기본 안내 문구를 그린다. 플레이를 준비하는 동안에는 play() 가 직접 쓰므로 건드리지 않는다.
 * 안내 문구는 상황(실행 방식, 게임 실행 여부, 플레이할 수 없는 프로필)이 바뀔 때만 다시 써서, 플레이 결과 안내가 덮이지 않게 한다.
 */
function renderPlayButton() {
  if (state.playing) {
    return;
  }

  const { running } = state.info.game;
  const blocked = running ? '' : playBlocked(state.info.profile);
  const button = $('#play-button');
  button.disabled = running || blocked !== '';
  button.title = blocked;
  button.textContent = running ? '실행 중' : '플레이';

  const context = running ? 'running' : blocked ? 'blocked' : state.info.launch.mode;

  if (state.playMessageFor !== context) {
    state.playMessageFor = context;
    $('#play-message').textContent = PLAY_MESSAGES[context];
  }
}

/**
 * 사이드바의 계정 줄. 바로 실행이 아니어도 계정이 있으면 보인다 (스킨 탭에서 로그인할 수 있고, 전환과 로그아웃은 여기서만 한다).
 * 만료된 계정은 이름을 남겨서 어느 계정에 다시 로그인해야 하는지 보인다.
 */
function renderAccount() {
  const { account, launch } = state.info;
  const name = $('#account-name');
  const change = $('#account-switch');
  const any = account.accounts.length > 0;
  $('#account-row').hidden = launch.mode !== 'direct' && !any;
  name.textContent = any ? account.name : '로그인하지 않음';
  name.title = account.name;
  $('#account-label').hidden = Boolean(account.expired);
  $('#account-note').hidden = !account.expired;
  $('#account-login').hidden = account.loggedIn;
  $('#account-actions').hidden = !any;
  // 쓸 수 있는 계정을 두고 로그인하는 중이면 계정을 추가하는 것이다. 로그인 버튼이 없으므로 여기에 보여 준다.
  change.textContent = state.loginPending > 0 && account.loggedIn ? '추가 중...' : '계정 전환';
  // 준비하던 게임은 누른 때의 계정으로 켜진다. 그동안 계정이 바뀌면 어느 계정으로 켜지는지 알 수 없다.
  change.disabled = state.playing || state.loginPending > 0;
  $('#account-logout').disabled = change.disabled;
}

/** [계정 전환]: 계정들(선택한 계정에 표시)과 계정 추가. */
function openAccountMenu() {
  const { accounts, id } = state.info.account;
  openMenu($('#account-switch'), [
    ...accounts.map((item) => ({
      action: 'select',
      text: item.expired ? `${item.name} (다시 로그인 필요)` : item.name,
      checked: item.id === id,
      run: () => selectAccount(item),
    })),
    null,
    { action: 'add', text: '계정 추가', run: login },
  ]);
}

async function selectAccount({ id, name }) {
  if (id === state.info.account.id) {
    return;
  }

  try {
    const account = await unwrap(api.selectAccount(id));
    state.info.account = account;
    renderState();
    toast(`${name} 계정으로 전환했습니다.`);
  } catch (error) {
    showError(error);
  }
}

/** Microsoft 로그인 창을 띄운다. 로그인했으면 true. 사용자가 창을 닫은 것은 오류로 보이지 않는다. */
async function login() {
  // 창을 닫은 뒤 토큰을 바꾸는 동안에도 기다리는 중임을 보여 준다. renderState() 는 이 버튼들의 문구와 disabled 를 건드리지 않는다.
  // 로그인 버튼은 사이드바의 계정 줄과 스킨 탭에 있다 (data-login, 원래 문구는 data-label).
  const buttons = document.querySelectorAll('[data-login]');
  state.loginPending += 1;
  renderAccount();

  for (const button of buttons) {
    button.disabled = true;
    button.textContent = '로그인 중...';
  }

  try {
    // 로그인 창이 닫히면 이 창이 포커스를 받아 state.info 가 새것으로 바뀐다. 답을 다 받은 뒤의 state.info 에 넣는다.
    const account = await unwrap(api.login());
    state.info.account = account;
    renderState();
    toast(`${account.name} 계정으로 로그인했습니다.`);
    return true;
  } catch (error) {
    if (error.code !== 'LOGIN_CANCELLED') {
      showError(error);
      // 로그인은 됐지만 파일에 적지 못한 것이면 메인은 런처를 끌 때까지 그 계정을 쓴다. 계정 줄도 메인을 따른다.
      refreshState().catch(() => {});
    }

    return false;
  } finally {
    // 플레이와 버튼에서 거의 동시에 시작했으면 마지막 것이 끝날 때 되돌린다.
    state.loginPending -= 1;

    if (state.loginPending === 0) {
      for (const button of buttons) {
        button.disabled = false;
        button.textContent = button.dataset.label;
      }

      renderAccount();
    }
  }
}

async function logout() {
  const { id, name } = state.info.account;

  try {
    const account = await unwrap(api.logout(id));
    state.info.account = account;
    renderState();

    if (account.accounts.length > 0) {
      const next = account.loggedIn ? `이제 ${account.name} 계정을 사용합니다.` : `${account.name} 계정은 다시 로그인해야 합니다.`;
      toast(`${name} 계정에서 로그아웃했습니다. ${next}`);
    }
  } catch (error) {
    showError(error);
  }
}

async function play() {
  // 로그인을 마치는 중에 켜면 앞 계정으로 켜지거나 로그인 창이 또 뜬다.
  if (state.loginPending > 0) {
    toast('로그인하는 중입니다. 잠시 뒤에 다시 눌러 주세요.');
    return;
  }

  const button = $('#play-button');
  const { profile } = state.info;
  // 오른쪽 Shift 메뉴는 Cafeteria 모드가 들어가는 프로필에만 있고, 그 모드를 꺼 두었으면 없다.
  const modMenuHint = profile && profile.cafeteria && !state.info.status.modDisabled ? '게임 안에서는 오른쪽 Shift 로 모드 설정을 엽니다.' : '';
  state.playing = true;
  button.disabled = true;
  renderAccount();
  setNotice(null);

  try {
    // 바로 실행은 로그인이 필요하다. 취소하거나 실패하면 플레이하지 않는다.
    // 폴더를 찾을 수 없는 프로필은 로그인을 묻지 않고 메인이 거절하는 까닭을 바로 보여 준다.
    if (state.info.launch.mode === 'direct' && !state.info.account.loggedIn && profile && !profile.unavailable && !(await login())) {
      return;
    }

    button.textContent = '준비 중...';
    setPlayProgress(0);
    $('#play-progress').hidden = false;
    const result = await unwrap(api.play());

    // Cafeteria 에 같은 기능이 들어 있는 모드는 런처가 플레이 전에 꺼 둔다. 사용자가 넣은 모드이므로 무엇을 껐는지 알려 준다.
    if (result.superseded.length > 0) {
      toast(`Cafeteria 에 같은 기능이 들어 있어서 따로 추가한 모드를 꺼 두었습니다: ${result.superseded.join(', ')}`);
    }

    if (result.mode === 'direct') {
      $('#play-message').textContent = '게임을 실행했습니다.';
      // 게임이 끝날 때까지 이 문구를 둔다.
      state.playMessageFor = 'running';
      setNotice(modMenuHint);
    } else if (!result.launched) {
      $('#play-message').textContent = '설치는 끝났습니다.';
      setNotice(
        '설치는 끝났지만 공식 Minecraft 런처를 자동으로 열지 못했습니다.\n공식 런처를 직접 실행해서 "Cafeteria" 항목을 선택하거나, 설정에서 런처 위치를 지정해 주세요.',
      );
    } else if (result.wasRunning) {
      $('#play-message').textContent = '공식 런처가 이미 실행 중이었습니다.';
      setNotice('공식 런처에 "Cafeteria" 항목이 보이지 않으면 공식 런처를 완전히 종료한 뒤 플레이를 다시 눌러 주세요.');
    } else {
      $('#play-message').textContent = '공식 Minecraft 런처를 열었습니다.';
      setNotice(['공식 런처에서 "Cafeteria" 항목이 선택돼 있는지 확인하고 플레이를 누르세요.', modMenuHint].filter(Boolean).join('\n'));
    }
  } catch (error) {
    $('#play-message').textContent = '플레이를 준비하지 못했습니다.';
    const edit = { label: '프로필 편집', run: () => openProfileDialog(state.info.profile) };
    setNotice(error.message, 'error', error.code === 'OPTIFINE_MISSING' ? [edit] : []);
  } finally {
    state.playing = false;
    renderPlayButton();
    renderAccount();
    $('#play-progress').hidden = true;
    refreshState().catch(showError);
  }
}

/* ── 프로필 (홈의 고르기, 프로필 탭, 창들) ─────── */

/** 프로필 로더의 화면 이름. */
const LOADER_NAMES = { fabric: 'Fabric', vanilla: '바닐라', optifine: '옵티파인', forge: 'Forge' };
/**
 * 모드 없이 켜지는 로더(Cafeteria 기능도 없다)의 문구: note 는 홈 머리글 아래 안내, mods 는 내 모드·모드 찾기에 목록 대신 보이는 안내,
 * warning 은 새 프로필·편집 창에서 그 로더를 고르면 보이는 경고.
 */
const MODLESS_LOADERS = {
  vanilla: {
    note: '바닐라: Cafeteria 와 모드 없이 실행됩니다',
    mods: '바닐라 프로필에서는 모드를 사용할 수 없습니다.',
    warning: '바닐라로 켜면 모드가 모두 꺼집니다. 모드가 추가한 블록·아이템이 든 싱글 월드를 바닐라로 열면 그것이 사라질 수 있습니다.',
  },
  optifine: {
    note: '옵티파인: Cafeteria 와 모드 없이 실행됩니다',
    mods: '옵티파인 프로필에서는 모드를 사용할 수 없습니다.',
    warning: '옵티파인으로 켜면 모드가 모두 꺼집니다. 모드가 추가한 블록·아이템이 든 싱글 월드를 옵티파인으로 열면 그것이 사라질 수 있습니다.',
  },
};
const OPTIFINE_HINT = 'optifine.net 에서 위 파일을 받은 뒤 선택해 주세요.';
/** 클라이언트 설정 가져오기의 다섯 가지와 기본값 (메인의 profile-settings-import.js 의 PARTS, DEFAULT_PARTS 와 같다). */
const IMPORT_PARTS = [
  { id: 'cafeteria', label: 'Cafeteria 설정', checked: true },
  { id: 'keys', label: '조작키', checked: true },
  { id: 'options', label: '게임 설정', checked: true },
  { id: 'servers', label: '서버 목록', checked: false },
  { id: 'mods', label: '모드', checked: true },
];
const lastPlayedDate = new Intl.DateTimeFormat('ko-KR', { dateStyle: 'medium', timeStyle: 'short' });

/** 프로필의 `버전 · 로더`. 폴더를 찾을 수 없는 프로필은 버전과 로더를 모르므로(빈 값) 그렇게 적는다. */
function profileKind(profile) {
  return profile.unavailable ? '폴더를 찾을 수 없음' : `${profile.minecraft} · ${LOADER_NAMES[profile.loader] || profile.loader}`;
}

/** 목적격 조사: 앞말의 끝 글자에 받침이 있으면 '을', 없으면 '를'. */
function objectParticle(word) {
  const code = word.charCodeAt(word.length - 1) - 0xac00;
  return code >= 0 && code < 11172 && code % 28 !== 0 ? '을' : '를';
}

/** 옵티파인 정식판이 없는 버전의 옵티파인 프로필 안내 (메인의 OPTIFINE_UNSUPPORTED 문구와 같다). */
function optiFineWaitingText(minecraft) {
  return `Minecraft ${minecraft} 용 옵티파인이 아직 나오지 않았습니다. 나오면 런처 업데이트 후 플레이할 수 있습니다.`;
}

/** 그 프로필이 정식판을 기다리는 옵티파인 프로필인가 (버전 표에 그 버전의 옵티파인이 없다). */
function waitingForOptiFine(profile) {
  const version = state.info.versions.find((item) => item.minecraft === profile.minecraft);
  return profile.loader === 'optifine' && !profile.unavailable && Boolean(version) && !version.optifine;
}

/** 홈 머리글 아래의 안내: Cafeteria 기능이 없는 프로필(바닐라, 옵티파인, 준비 중인 버전)과 플레이할 수 없는 프로필(폴더 없음, 정식판 대기). 없으면 ''. */
function profileNote(profile) {
  if (!profile) {
    return '';
  }

  if (profile.unavailable) {
    return '프로필 폴더를 찾을 수 없습니다. 드라이브가 연결돼 있는지 확인하거나 다른 프로필을 선택하세요.';
  }

  if (waitingForOptiFine(profile)) {
    return optiFineWaitingText(profile.minecraft);
  }

  if (MODLESS_LOADERS[profile.loader]) {
    return MODLESS_LOADERS[profile.loader].note;
  }

  return profile.cafeteria ? '' : '이 버전의 Cafeteria 기능은 준비 중입니다';
}

/** 모드를 쓰지 않는 프로필(바닐라·옵티파인)이면 내 모드·모드 찾기에 목록 대신 보일 안내, 아니면 ''. */
function noModsReason(profile) {
  const modless = profile && MODLESS_LOADERS[profile.loader];
  return modless ? modless.mods : '';
}

/** 고른 프로필을 따르는 런처 창의 화면: 홈의 안내, 프로필 선택 칸(홈, 내 모드, 모드 찾기), 프로필 탭의 카드, 내 모드·모드 찾기의 안내. */
function renderProfiles() {
  const { profile, profiles } = state.info;
  const shown = profile ? `${profile.id}:${profile.loader}` : '';

  if (state.shownProfile !== null && state.shownProfile !== shown) {
    profileSwitched();
  }

  state.shownProfile = shown;
  const note = profileNote(profile);
  $('#home-profile-note').hidden = !note;
  $('#home-profile-note-text').textContent = note;
  $('#home-show-profiles').hidden = !(profile && profile.unavailable);
  $('#home-cafeteria-off').hidden = !state.info.status.modDisabled;
  // 만들고 한 번도 켜지 않은 프로필: 다른 프로필의 설정을 가져올 수 있다고 알려 준다 (프로필이 둘 이상일 때).
  $('#home-fresh-profile').hidden = !(profile && profile.fresh && profiles.length > 1);
  // 프로필이 그것 하나뿐이면 처음 쓰는 사람이다: 다른 클라이언트에서 쓰던 설정을 가져올 수 있다고 알려 준다.
  $('#home-first-profile').hidden = !(profile && profile.fresh && profiles.length === 1);

  for (const picker of profilePickers) {
    picker.render();
  }

  renderProfileCards();
  renderModsProfile();
}

/**
 * 다른 프로필을 골랐거나 고른 프로필의 로더가 바뀌었다. 앞 프로필의 플레이 안내와 모드 목록·찾기 결과를 버리고,
 * 떠 있는 화면이면 새 프로필로 다시 받는다 (모드 찾기는 프로필의 버전으로 찾는다. 떠 있지 않으면 다음에 열 때).
 */
function profileSwitched() {
  // 모드팩 창을 연 채 설정 창에서 다른 프로필을 선택할 수 있다. 내보내기는 선택한 프로필의 것을 저장하고, 가져오기는 메인이 고른 파일을 이미 잊었다.
  // 내보내는 중인 창은 끝날 때까지 둔다 (누른 때의 프로필을 내보낸다).
  for (const dialog of [$('#profile-export-dialog'), $('#profile-import-dialog')]) {
    if (!dialog.classList.contains('busy')) {
      dialog.close();
    }
  }

  setNotice(null);
  state.playMessageFor = null;
  // 앞 프로필의 모드 목록을 묻던 요청은 늦게 와도 버린다 (번호가 shownId 보다 작다). 새로 묻는 요청은 이보다 큰 번호를 받는다.
  state.mods.requestId += 1;
  Object.assign(state.mods, { list: null, query: '', shown: null, shownId: state.mods.requestId, switched: new Map() });
  $('#mods-query').value = '';
  setModsFilter('all');
  $('#mods-list').replaceChildren();
  state.browse.requestId += 1;
  state.browse.started = false;
  $('#browse-results').replaceChildren();
  $('#browse-more').hidden = true;

  if ($('#view-mods').classList.contains('active')) {
    refreshMods();
  } else if ($('#view-browse').classList.contains('active')) {
    searchMods(true);
  }
}

/** 내 모드·모드 찾기의 안내. 모드를 쓰지 않는 프로필이면 목록과 검색칸 대신 안내와 [Fabric 으로 변경] 을 보인다. */
function renderModsProfile() {
  const reason = noModsReason(state.info.profile);

  for (const view of ['mods', 'browse']) {
    $(`#${view}-vanilla-text`).textContent = reason;
    $(`#${view}-vanilla-notice`).hidden = !reason;
  }

  $('#mods-list').hidden = Boolean(reason);
  renderModsTools();
  $('#browse-form').hidden = Boolean(reason);

  // 모드를 쓰는 프로필에서만 되는 머리글 버튼과 끌어다 놓기 안내도 숨긴다 (눌러도, 놓아도 메인이 거절한다). [⋯] 는 남는다 (모드 폴더 열기는 바닐라에서도 된다).
  for (const id of ['#mods-check-updates', '#mods-add', '#mods-drop-hint']) {
    $(id).hidden = Boolean(reason);
  }
}

/**
 * 내 모드 머리글의 [⋯] 메뉴: 모드 폴더 열기, 모드팩 내보내기, 모드팩 가져오기 (modpack 은 bindProfileEvents 가 돌려준 함수들).
 * 모드를 쓰지 않는 프로필(바닐라·옵티파인)에서는 모드 폴더 열기만 있다 (모드팩은 메인이 거절한다).
 */
function openModsMenu(anchor, modpack) {
  const items = [{ action: 'folder', text: '모드 폴더 열기', run: () => unwrap(api.openModsFolder()).catch(showError) }];

  if (!noModsReason(state.info.profile)) {
    items.push({ action: 'export', text: '모드팩 내보내기', run: modpack.openExport }, { action: 'import', text: '모드팩 가져오기', run: modpack.openImport });
  }

  openMenu(anchor, items);
}

/** 바닐라·옵티파인 프로필의 로더를 Fabric 으로 바꾼다 (내 모드·모드 찾기의 안내). 바뀐 프로필은 profiles-changed 알림으로 다시 그린다. */
async function switchToFabric(button) {
  const { profile } = state.info;
  const name = hasDefaultName(profile) ? defaultProfileName(profile.minecraft, 'fabric', profile.id) : profile.name;
  button.disabled = true;

  try {
    await unwrap(api.updateProfile(profile.id, { name, loader: 'fabric' }));
    toast(`‘${profile.name}’ 프로필의 로더를 Fabric 으로 바꿨습니다.${name === profile.name ? '' : ` 이름도 ‘${name}’ 로 바꿨습니다.`}`, 'success');
  } catch (error) {
    showError(error);
  } finally {
    button.disabled = false;
  }
}

/**
 * 프로필 선택 칸들. 런처 창(홈, 내 모드, 모드 찾기)은 bindProfileScreens 가 만들고 renderProfiles 가 다시 그린다.
 * 설정 창(설정 가져오기)은 bindPageWindowEvents 가 만들고 renderSettingsTargets 가 다시 그린다.
 */
const profilePickers = [];

/**
 * 프로필 선택 칸: host 안의 버튼(.profile-picker)을 누르면 목록(.profile-menu)이 펼쳐지고, 목록에서 누른 프로필이 선택된다 (chooseProfile).
 * 목록 아래에는 "프로필 관리"(프로필 탭으로)와 "새 프로필"이 있다 (프로필 탭이 없는 설정 창에는 없다).
 * opens 는 목록이 펼쳐지는 쪽이다 ('up' 은 버튼 위, 'down' 은 아래).
 * 바깥을 누르거나 Esc 를 누르거나 탭을 바꾸거나 창이 포커스를 잃으면 닫힌다 (bindPopupMenu, showView). Tab 으로 칸 밖으로 나가도 닫힌다.
 * 목록은 한 번에 하나만 펼친다. 펼쳤는지는 state.picker 로 본다 (닫히는 목록은 흐려지는 동안 아직 보인다).
 */
function createProfilePicker(host, { opens }) {
  const button = host.querySelector('.profile-picker');
  const menu = host.querySelector('.profile-menu');
  const picker = { host, button, render, setOpen };
  /** 목록을 마지막으로 만든 값. 그대로면 다시 만들지 않는다 (펼쳐 둔 동안 상태가 새로 와도 키보드 포커스가 그 항목에 남는다). */
  let listed = null;
  /** 내 모드·모드 찾기 머리글과 설정 창의 한 줄짜리 칸인지 (홈의 칸은 아니다). */
  const oneLine = Boolean(host.closest('.view-header, .settings-import-target'));
  host.dataset.opens = opens;
  host.querySelector('.profile-picker-arrow').textContent = opens === 'up' ? '▴' : '▾';

  function render() {
    const { profile, profiles } = state.info;
    const name = host.querySelector('.profile-picker-name');
    name.textContent = profile ? profile.name : '프로필 없음';
    // 긴 이름은 … 로 잘리므로 전체 이름은 마우스를 올리면 보인다.
    name.title = profile ? profile.name : '';
    // 한 줄짜리 칸은 이름이 `1.21.4 Fabric` 처럼 버전과 로더를 이미 말하면 `버전 · 로더` 를 뺀다 (프로필 카드와 같다). 홈의 칸과 펼친 목록은 늘 적는다.
    const kind = host.querySelector('.profile-picker-kind');
    kind.textContent = profile && !(oneLine && hasDefaultName(profile)) ? profileKind(profile) : '';
    kind.hidden = kind.textContent === '';
    const shown = JSON.stringify([profile && profile.id, profiles.map((item) => [item.id, item.name, profileKind(item)])]);

    if (shown === listed) {
      return;
    }

    listed = shown;
    // 펼쳐 둔 목록을 새로 만들면 키보드 포커스를 같은 프로필(이나 같은 칸)의 새 항목으로 옮긴다.
    const focused = menu.contains(document.activeElement) ? document.activeElement : null;
    const items = profiles.map((item) => {
      const chosen = Boolean(profile) && item.id === profile.id;
      const choice = el(
        'button',
        {
          className: 'profile-menu-item',
          attrs: { type: 'button', role: 'menuitemradio', 'aria-checked': String(chosen), 'data-profile-id': item.id },
          on: { click: () => chooseProfile(item.id) },
        },
        [el('span', { className: 'profile-menu-name', text: item.name }), el('span', { className: 'profile-menu-kind', text: profileKind(item) })],
      );
      // 폴더를 찾을 수 없는 프로필로는 플레이할 수 없으므로 선택하지 않는다.
      choice.disabled = item.unavailable && !chosen;
      return choice;
    });
    /** 목록을 닫고 프로필 탭으로 가는 칸. */
    const toProfiles = (action, text, then = () => {}) => {
      const press = () => {
        setOpen(false);
        showView('profiles');
        then();
      };
      return el('button', { className: 'profile-menu-item', text, attrs: { type: 'button', role: 'menuitem', 'data-action': action }, on: { click: press } });
    };

    menu.replaceChildren(el('div', { className: 'profile-menu-list', attrs: { role: 'group' } }, items));

    if (!PAGE_WINDOW) {
      menu.append(
        el('div', { className: 'profile-menu-separator', attrs: { role: 'separator' } }),
        toProfiles('manage', '프로필 관리'),
        toProfiles('new', '새 프로필', () => openProfileDialog(null)),
      );
    }

    if (focused) {
      const again = [...menu.querySelectorAll('.profile-menu-item:not(:disabled)')];
      (again.find((item) => item.dataset.profileId === focused.dataset.profileId && item.dataset.action === focused.dataset.action) || again[0])?.focus();
    }
  }

  /**
   * 목록을 펼치거나 닫는다. 다른 칸의 목록이 펼쳐져 있으면 그것을 닫는다. 방향키로 바로 고를 수 있게 펼치면 선택한 프로필로,
   * 그 안에서 닫으면 칸의 버튼으로 키보드 포커스를 옮긴다. 닫힌 목록은 흐려진 뒤 숨는다.
   */
  function setOpen(open) {
    if (open === (state.picker === picker)) {
      return;
    }

    button.setAttribute('aria-expanded', String(open));

    if (open) {
      state.picker?.setOpen(false);
      state.picker = picker;
      finishFade(menu);
      menu.hidden = false;
      // 설정 창의 칸은 본문과 함께 구른다. 창 아래쪽에서 펼치면 목록이 잘리므로 다 보이게 굴린다.
      menu.scrollIntoView({ block: 'nearest' });
      (menu.querySelector('[aria-checked="true"]') || menu.querySelector('.profile-menu-item'))?.focus();
      return;
    }

    state.picker = null;

    if (menu.contains(document.activeElement)) {
      button.focus();
    }

    fadeOut(menu, 'closing', () => {
      menu.hidden = true;
    });
  }

  button.addEventListener('click', () => setOpen(state.picker !== picker));
  // 키보드 포커스가 칸 밖으로 나가면 닫는다 (Tab). 바깥을 누른 것과 창이 포커스를 잃은 것은 bindPopupMenu 가 닫는다.
  host.addEventListener('focusout', (event) => {
    if (event.relatedTarget && !host.contains(event.relatedTarget)) {
      setOpen(false);
    }
  });
  // 위·아래 방향키로 옮겨 다닌다. Enter 는 버튼이라 그대로 눌린다.
  menu.addEventListener('keydown', (event) => moveMenuFocus(event, menu.querySelectorAll('.profile-menu-item:not(:disabled)')));
  return picker;
}

/** 메뉴([⋯] 메뉴, 프로필 선택 칸의 목록) 안에서 위·아래 방향키로 옮겨 다닌다. 끝에서 처음으로 돌고, items 에 없는 항목(막힌 항목)은 건너뛴다. */
function moveMenuFocus(event, items) {
  const step = { ArrowDown: 1, ArrowUp: -1 }[event.key];

  if (step) {
    event.preventDefault();
    const list = [...items];
    list[(list.indexOf(document.activeElement) + step + list.length) % list.length]?.focus();
  }
}

/** 열린 [⋯] 메뉴와 펼친 프로필 목록을 닫는다 (탭을 바꿀 때, 창이 포커스를 잃을 때). 키보드 포커스가 그 안에 있었으면 연 버튼으로 돌아간다. */
function closePopups() {
  closeMenu();
  state.picker?.setOpen(false);
}

/** 프로필을 고른다 (프로필 선택 칸의 목록, 프로필 탭의 카드). 메인이 돌려준 새 상태로 다시 그린다. */
async function chooseProfile(id) {
  state.picker?.setOpen(false);

  if (state.info.profile && state.info.profile.id === id) {
    return;
  }

  try {
    state.info = await unwrap(api.selectProfile(id));
    renderState();
  } catch (error) {
    showError(error);
  }
}

/** 카드의 [플레이]: 그 프로필을 고르고 홈으로 가서 시작한다. 이미 준비하고 있으면 홈에서 그 진행을 보여 준다. */
async function playProfile(id) {
  if (!state.playing) {
    await chooseProfile(id);

    // 고르지 못했으면 까닭이 알림으로 떠 있다.
    if (state.info.profile?.id !== id) {
      return;
    }
  }

  showView('home');

  if (!state.playing) {
    play();
  }
}

/** 메뉴(#popup-menu)와 그것을 연 버튼 사이의 틈, 창 가장자리에서 띄우는 거리 (px) */
const MENU_GAP = 4;
const MENU_MARGIN = 8;

/**
 * anchor(누른 버튼) 아래에 메뉴(#popup-menu)를 연다. 아래에 자리가 없으면 위에 연다. 메뉴는 한 번에 하나라서 다른 버튼에서 열면 그리로 옮겨 가고,
 * 같은 버튼을 다시 누르면 닫힌다. items 는 { action, text, run, danger?, disabled?, checked? } 이고 null 은 줄이다.
 * checked(참/거짓)가 있는 항목들은 하나를 선택하는 항목이고, 키보드 포커스는 선택한 항목에서 시작한다.
 * 항목을 누르거나 바깥을 누르거나 Esc 를 누르면 닫히고, 항목과 Esc 는 키보드 포커스를 anchor 로 돌려준다 (bindPopupMenu).
 */
function openMenu(anchor, items) {
  const menu = $('#popup-menu');
  const again = state.menu !== null && state.menu.anchor === anchor;

  if (state.menu) {
    closeMenu();
  }

  if (again) {
    return;
  }

  // 닫히며 흐려지던 메뉴(다른 버튼의 것이나 막 닫은 것)는 바로 숨기고, 펼쳐지는 움직임을 처음부터 한다.
  finishFade(menu);

  menu.replaceChildren(
    ...items.map((item) => {
      if (!item) {
        return el('div', { className: 'popup-menu-separator', attrs: { role: 'separator' } });
      }

      const button = el('button', {
        className: item.danger ? 'popup-menu-item danger' : 'popup-menu-item',
        text: item.text,
        attrs: { type: 'button', role: 'menuitem', 'data-action': item.action },
        on: {
          click: () => {
            closeMenu();
            anchor.focus();
            item.run();
          },
        },
      });

      if (item.checked !== undefined) {
        button.setAttribute('role', 'menuitemradio');
        button.setAttribute('aria-checked', String(item.checked));
      }

      button.disabled = Boolean(item.disabled);
      return button;
    }),
  );
  anchor.setAttribute('aria-expanded', 'true');
  menu.style.left = '0px';
  menu.style.top = '0px';
  menu.hidden = false;

  // 버튼의 오른쪽 끝에 맞춰 아래에 둔다. 아래가 모자라면 위에, 왼쪽이 모자라면 버튼의 왼쪽 끝에 맞춘다. 펼쳐지는 모서리는 버튼 쪽이다.
  // 위아래 모두 모자라면(긴 메뉴) 버튼을 덮더라도 창 안에 둔다.
  const box = anchor.getBoundingClientRect();
  const { offsetWidth: width, offsetHeight: height } = menu;
  const below = box.bottom + MENU_GAP + height <= window.innerHeight - MENU_MARGIN || box.top - MENU_GAP - height < MENU_MARGIN;
  const fromRight = box.right - width >= MENU_MARGIN;
  menu.style.left = `${fromRight ? box.right - width : Math.max(MENU_MARGIN, Math.min(box.left, window.innerWidth - MENU_MARGIN - width))}px`;
  const top = below ? box.bottom + MENU_GAP : box.top - MENU_GAP - height;
  menu.style.top = `${Math.max(MENU_MARGIN, Math.min(top, window.innerHeight - MENU_MARGIN - height))}px`;
  menu.style.transformOrigin = `${fromRight ? 'right' : 'left'} ${below ? 'top' : 'bottom'}`;
  state.menu = { anchor, top: box.top, card: anchor.closest('.profile-card')?.dataset.profileId };
  (menu.querySelector('[aria-checked="true"]') || menu.querySelector('.popup-menu-item:not(:disabled)'))?.focus();
}

/**
 * 열린 메뉴를 닫는다. 메뉴는 흐려진 뒤 숨는다. 키보드 포커스가 메뉴 안에 있었으면 메뉴를 연 버튼으로 돌려준다
 * (카드를 다시 그려 그 버튼이 없어졌으면 다시 그린 같은 카드의 [⋯] 로). 그 밖에는 키보드 포커스를 옮기지 않는다.
 */
function closeMenu() {
  if (!state.menu) {
    return;
  }

  const menu = $('#popup-menu');
  const { anchor, card } = state.menu;
  anchor.setAttribute('aria-expanded', 'false');
  state.menu = null;

  // 본문이 구르거나 창 크기가 바뀌어 닫을 때 그 버튼이 보이지 않게 됐어도 본문을 그쪽으로 되돌려 굴리지 않는다.
  if (menu.contains(document.activeElement)) {
    (anchor.isConnected ? anchor : document.querySelector(`#profiles-list .profile-card[data-profile-id="${CSS.escape(card || '')}"] .profile-more`))?.focus({
      preventScroll: true,
    });
  }

  fadeOut(menu, 'closing', () => {
    menu.hidden = true;
  });
}

/**
 * 프로필 탭의 카드 목록 (프로필 순서). 그릴 것이 그대로면 다시 그리지 않는다 (창에 포커스가 올 때마다 상태를 다시 받는다).
 * 고른 프로필만 바뀌었으면 카드는 그대로 두고 고른 표시만 옮긴다 (markSelectedCard).
 * 다시 그려서 열린 [⋯] 메뉴의 버튼이 없어졌으면 메뉴를 닫는다.
 */
function renderProfileCards() {
  const { profile, profiles, game, versions } = state.info;
  const list = $('#profiles-list');
  const shown = JSON.stringify([profiles, game.running, versions]);

  if (state.shownCards === shown) {
    markSelectedCard(profile && profile.id);
    return;
  }

  state.shownCards = shown;

  if (profiles.length === 0) {
    list.replaceChildren(el('div', { className: 'empty', text: '프로필을 불러오지 못했습니다. 런처를 다시 켜 주세요.' }));
  } else {
    list.replaceChildren(...profiles.map((item) => profileCard(item, Boolean(profile) && item.id === profile.id, profiles.length > 1)));
  }

  if (state.menu && !state.menu.anchor.isConnected) {
    closeMenu();
  }
}

/**
 * 고른 프로필의 카드로 고른 표시를 옮긴다: 테두리 색(.selected), `선택됨` 표시, 이름 버튼(고른 카드는 누를 수 없다).
 * 새 표시는 나타나고 옛 표시는 흐려진 뒤 없어진다.
 */
function markSelectedCard(id) {
  for (const card of document.querySelectorAll('#profiles-list .profile-card')) {
    const selected = card.dataset.profileId === id;

    if (selected === card.classList.contains('selected')) {
      continue;
    }

    card.classList.toggle('selected', selected);
    const { unavailable } = state.info.profiles.find((item) => item.id === card.dataset.profileId);
    card.querySelector('.profile-card-name').disabled = selected || unavailable;

    if (selected) {
      // 곧바로 다시 골라 흐려지던 표시가 남아 있으면 먼저 치운다.
      card.querySelectorAll('.profile-selected').forEach((old) => finishFade(old));
      const badge = el('span', { className: 'chip ok profile-selected', text: '선택됨' });
      card.querySelector('.profile-card-head').append(badge);
      playOnce(badge, 'appearing');
    } else {
      const badge = card.querySelector('.profile-selected');
      fadeOut(badge, 'leaving', () => badge.remove());
    }
  }
}

/**
 * 프로필 카드 하나: 이름, `버전 · 로더`(이름이 이미 그것을 말하면 뺀다), 모드 수, 마지막 플레이, 선택됨 표시, [플레이] 와 [⋯].
 * 이름은 카드 전체로 늘린 버튼이라서 카드의 빈 곳을 누르거나 이름에서 Enter 를 누르면 그 프로필이 선택된다 ([플레이] 와 [⋯] 는 그 위에 있다).
 * [⋯] 메뉴는 편집, 폴더 열기, 설정 가져오기, 이전 설정으로 되돌리기, (줄) 삭제다. 설정 가져오기와 삭제는 프로필이 둘 이상일 때만 있다.
 * 폴더를 찾을 수 없는 프로필은 선택·플레이와 메뉴의 다른 항목을 막는다 (목록에서 제거는 된다).
 */
function profileCard(profile, selected, several) {
  // 카드가 state.info 의 값을 더 보이게 되면 그 값을 renderProfileCards 의 shown 에도 넣는다 (shown 이 그대로면 카드를 다시 그리지 않는다).
  // 고른 프로필에 따라 바뀌는 것(.selected, 선택됨 표시, 이름 버튼)은 markSelectedCard 도 함께 고친다.
  const { unavailable } = profile;
  const blocked = playBlocked(profile);
  const play = el('button', { className: 'button primary profile-play', text: '플레이', attrs: { type: 'button' }, on: { click: () => playProfile(profile.id) } });
  play.disabled = blocked !== '' || state.info.game.running;
  play.title = blocked;
  // 전체 이름(title)은 잘리는 이름 글에 단다. 버튼은 카드 전체로 늘어나 있어서 버튼에 달면 카드의 빈 곳에서도 뜬다.
  const name = el('button', { className: 'profile-card-name', attrs: { type: 'button' }, on: { click: () => chooseProfile(profile.id) } }, [
    el('span', { text: profile.name, attrs: { title: profile.name } }),
  ]);
  name.disabled = selected || unavailable;
  const more = el('button', {
    className: 'button profile-more',
    text: '⋯',
    attrs: { type: 'button', title: '더 보기', 'aria-label': '더 보기', 'aria-haspopup': 'menu', 'aria-controls': 'popup-menu', 'aria-expanded': 'false' },
    on: {
      click: () =>
        openMenu(more, [
          { action: 'edit', text: '편집', run: () => openProfileDialog(profile), disabled: unavailable },
          { action: 'folder', text: '폴더 열기', run: () => unwrap(api.openProfileFolder(profile.id)).catch(showError), disabled: unavailable },
          ...(several ? [{ action: 'import', text: '설정 가져오기', run: () => openSettingsImport(profile, more, { keepLabel: true }), disabled: unavailable }] : []),
          { action: 'restore', text: '이전 설정으로 되돌리기', run: () => openSettingsRestore(profile), disabled: unavailable },
          ...(several ? [null, { action: 'remove', text: profile.external ? '목록에서 제거' : '삭제', run: () => removeProfile(profile, more), danger: true }] : []),
        ]),
    },
  });
  let meta = '드라이브가 연결돼 있는지 확인하세요.';

  if (!unavailable) {
    const mods = profile.loader === 'fabric' ? `모드 ${profile.mods}개` : '모드 없음';
    meta = `${mods} · ${profile.lastPlayedAt ? `마지막 플레이 ${lastPlayedDate.format(profile.lastPlayedAt)}` : '플레이 기록 없음'}`;
  }

  return el('div', { className: selected ? 'profile-card selected' : 'profile-card', attrs: { 'data-profile-id': profile.id } }, [
    el('div', { className: 'profile-card-head' }, [
      el('div', { className: 'profile-card-title' }, [
        name,
        hasDefaultName(profile) ? null : el('div', { className: 'profile-card-kind', text: profileKind(profile) }),
      ]),
      profile.running ? el('span', { className: 'chip warn', text: '실행 중' }) : null,
      waitingForOptiFine(profile) ? el('span', { className: 'chip warn', text: '옵티파인 출시 대기' }) : null,
      selected ? el('span', { className: 'chip ok profile-selected', text: '선택됨' }) : null,
    ]),
    el('div', { className: 'profile-card-meta', text: meta }),
    el('div', { className: 'profile-card-actions' }, [play, more]),
  ]);
}

/** 확인을 받고 프로필을 지운다. 프로필 보관 위치 밖의 폴더(external)는 목록에서만 빼고 폴더는 그대로 둔다. */
async function removeProfile(profile, button) {
  const question = profile.external
    ? `‘${profile.name}’ 프로필을 목록에서 제거할까요?\n폴더는 그대로 남습니다.`
    : `‘${profile.name}’ 프로필을 삭제할까요?\n월드, 스크린샷, 모드도 함께 휴지통으로 이동합니다.`;

  if (!window.confirm(question)) {
    return;
  }

  button.disabled = true;

  try {
    await unwrap(api.removeProfile(profile.id));
    toast(profile.external ? `‘${profile.name}’ 프로필을 목록에서 제거했습니다.` : `‘${profile.name}’ 프로필을 삭제했습니다.`, 'success');
  } catch (error) {
    button.disabled = false;
    showError(error);
  }
}

/** 프로필의 기본 이름: `<버전> <로더>`. 같은 이름(대소문자 무시)의 다른 프로필이 있으면 2, 3, ... 을 붙인다. self 는 이름을 바꿀 프로필의 id. */
function defaultProfileName(minecraft, loader, self = null) {
  const base = `${minecraft} ${LOADER_NAMES[loader]}`;
  const taken = new Set(state.info.profiles.filter((profile) => profile.id !== self).map((profile) => profile.name.toLowerCase()));
  let name = base;

  for (let number = 2; taken.has(name.toLowerCase()); number += 1) {
    name = `${base} ${number}`;
  }

  return name;
}

/** 런처가 지은 이름 그대로인 프로필인지. 그러면 로더를 바꿀 때 이름도 따라 바꾼다 (사람이 지은 이름은 그대로 둔다). */
function hasDefaultName({ name, minecraft, loader }) {
  const base = `${minecraft} ${LOADER_NAMES[loader]}`;
  return name.startsWith(base) && /^( \d+)?$/.test(name.slice(base.length));
}

/** 새 프로필·편집 창에서 고른 버전의 버전 표 항목 ({ minecraft, cafeteria, optifine }). */
function dialogVersion() {
  const minecraft = $('#profile-version').value;
  return state.info.versions.find((version) => version.minecraft === minecraft) || { minecraft, cafeteria: false, optifine: null };
}

function showProfileDialogError(message) {
  $('#profile-dialog-error').hidden = !message;
  $('#profile-dialog-error').textContent = message;
}

/** 새 프로필(profile 이 null)이나 프로필 편집 창을 연다. 편집에서는 버전을 보여 주기만 하고, Java 경로는 편집에서만 고른다. */
function openProfileDialog(profile) {
  const { versions } = state.info;
  const dialog = state.profileDialog;
  const select = $('#profile-version');
  dialog.editing = profile ? profile.id : null;
  dialog.loader = profile ? profile.loader : 'fabric';
  dialog.javaPath = profile ? profile.javaPath : '';
  dialog.autoName = !profile || hasDefaultName(profile);
  const everyCafeteria = versions.every((version) => version.cafeteria);
  select.replaceChildren(
    ...versions
      .filter((version) => !profile || version.minecraft === profile.minecraft)
      .map((version) => el('option', { text: everyCafeteria ? version.minecraft : `${version.minecraft} · Cafeteria ${version.cafeteria ? '있음' : '준비 중'}`, attrs: { value: version.minecraft } })),
  );
  // 새 프로필은 Cafeteria 가 있는 버전에서 시작한다. 모든 버전에 Cafeteria 가 있어도 처음 프로필과 같은 1.21.4 에서 시작한다 (표의 맨 앞은 가장 옛 버전인 1.20.1).
  select.value = profile ? profile.minecraft : (versions.find((version) => version.cafeteria && version.minecraft === '1.21.4') || versions.find((version) => version.cafeteria) || versions[0]).minecraft;
  select.disabled = Boolean(profile);
  $('#profile-dialog-title').textContent = profile ? '프로필 편집' : '새 프로필';
  $('#profile-save').textContent = profile ? '저장' : '만들기';
  $('#profile-name').value = profile ? profile.name : defaultProfileName(select.value, dialog.loader);
  $('#profile-optifine-message').textContent = OPTIFINE_HINT;
  showProfileDialogError('');
  renderProfileDialog();
  refreshOptiFineState();
  $('#profile-dialog').showModal();
}

/** 고른 버전·로더에 맞춰 창을 그린다: 로더 버튼, 옵티파인 안내와 상태 칸, 경고, 편집 때만 보이는 것. */
function renderProfileDialog() {
  const { editing, loader, javaPath } = state.profileDialog;
  const version = dialogVersion();

  for (const button of document.querySelectorAll('#profile-loader [data-loader]')) {
    const value = button.dataset.loader;
    button.classList.toggle('active', value === loader);
    // 포지는 준비 중이다. 옵티파인은 정식판이 없는 버전에서도 골라 프로필을 만들어 둘 수 있다.
    button.disabled = value === 'forge';
  }

  const waiting = loader === 'optifine' && !version.optifine;
  $('#profile-loader-note').hidden = !waiting;
  $('#profile-loader-note').textContent = waiting ? optiFineWaitingText(version.minecraft) : '';
  $('#profile-vanilla-warning').hidden = !MODLESS_LOADERS[loader];
  $('#profile-vanilla-warning').textContent = MODLESS_LOADERS[loader] ? MODLESS_LOADERS[loader].warning : '';
  $('#profile-optifine').hidden = loader !== 'optifine' || !version.optifine;
  $('#profile-optifine-file').textContent = version.optifine ? version.optifine.fileName : '';
  $('#profile-version-note').hidden = !editing;
  $('#profile-java-field').hidden = !editing;
  // 비어 있으면 자동: 바로 실행은 런처가 그 버전에 맞는 Java 를 받아서 쓰고, 공식 런처로 실행은 공식 런처의 Java 를 쓴다.
  $('#profile-java').textContent =
    javaPath || (state.info.launch.mode === 'direct' ? '자동 (런처가 이 버전에 맞는 Java 를 받아서 씁니다)' : '자동 (공식 런처에 들어 있는 Java 를 씁니다)');
  $('#profile-java-clear').disabled = !javaPath;
}

/** 버전이나 로더를 바꿨다. 이름을 손대지 않았으면 기본 이름을 따라 바꾸고, 옵티파인이면 받은 파일을 다시 확인한다. */
function profileDialogChanged() {
  if (state.profileDialog.autoName) {
    $('#profile-name').value = defaultProfileName($('#profile-version').value, state.profileDialog.loader, state.profileDialog.editing);
  }

  renderProfileDialog();
  refreshOptiFineState();
}

/** 옵티파인 상태 칸의 "확인됨"/"필요함". 상태 칸이 보일 때만 묻는다. */
async function refreshOptiFineState() {
  const dialog = state.profileDialog;
  const requestId = ++dialog.optiFineRequestId;
  const { minecraft } = dialogVersion();

  if ($('#profile-optifine').hidden) {
    return;
  }

  const chip = $('#profile-optifine-state');
  setChip(chip, '확인 중', null);

  try {
    const received = (await unwrap(api.optiFineStatus()))[minecraft] === true;

    if (requestId === dialog.optiFineRequestId) {
      setChip(chip, received ? '확인됨' : '필요함', received ? 'ok' : 'warn');
    }
  } catch (error) {
    if (requestId === dialog.optiFineRequestId) {
      setChip(chip, '확인하지 못함', 'error');
      showProfileDialogError(error.message);
    }
  }
}

/**
 * 창 안의 버튼이 메인에 일을 시키는 동안 창을 막는다. 알림은 창 뒤에 깔리므로 오류는 창 안에 적는다.
 * 끝나면 막아 둔 버튼(포지, 비울 것이 없는 Java)을 다시 그린다.
 */
async function profileDialogTask(task) {
  const dialog = $('#profile-dialog');
  showProfileDialogError('');
  setDialogBusy(dialog, true);

  try {
    await task();
  } catch (error) {
    showProfileDialogError(error.message);
  } finally {
    setDialogBusy(dialog, false);
    renderProfileDialog();
  }
}

/** 받은 옵티파인 파일을 고른다. 다른 버전의 파일이어도 받아 두고, 그때는 이 버전에 필요한 파일 이름을 알려 준다. */
function chooseOptiFineFile() {
  // 누를 때의 버전으로 알린다 (옵티파인 상태 칸은 정식판이 있는 버전에서만 보이므로 version.optifine 이 있다).
  const version = dialogVersion();
  const message = $('#profile-optifine-message');

  return profileDialogTask(async () => {
    let result;

    try {
      result = await unwrap(api.chooseOptiFineFile());
    } catch (error) {
      // "파일을 확인하는 중..." (showProgress) 이 남지 않게 안내로 되돌린다.
      message.textContent = OPTIFINE_HINT;
      throw error;
    }

    if (!result.canceled) {
      message.textContent =
        result.minecraft === version.minecraft
          ? `확인했습니다: ${result.fileName}`
          : `${result.minecraft} 용 파일(${result.fileName})을 받아 두었습니다. 이 프로필에는 ${version.optifine.fileName} 이 필요합니다.`;
    }

    refreshOptiFineState();
  });
}

/** Java 경로를 고르거나 비운다 (편집 창). 메인이 바로 저장하고 바뀐 프로필을 돌려준다. 고르기를 취소하면 null. */
function changeProfileJava(call) {
  return profileDialogTask(async () => {
    const profile = await unwrap(call(state.profileDialog.editing));

    if (profile) {
      state.profileDialog.javaPath = profile.javaPath;
    }
  });
}

/** 새 프로필을 만들거나 편집한 것(바뀐 이름·로더만)을 저장한다. 실패하면 창을 그대로 두고 창 안에 알린다. */
async function saveProfileDialog(event) {
  event.preventDefault();
  const dialog = $('#profile-dialog');
  const save = $('#profile-save');
  const { editing, loader } = state.profileDialog;
  const name = $('#profile-name').value;
  let message = '';
  save.textContent = editing ? '저장하는 중...' : '만드는 중...';

  await profileDialogTask(async () => {
    if (editing) {
      const before = state.info.profiles.find((profile) => profile.id === editing);
      const changes = {};

      if (!before || name.trim() !== before.name) {
        changes.name = name;
      }

      if (!before || loader !== before.loader) {
        changes.loader = loader;
      }

      if (Object.keys(changes).length > 0) {
        const saved = await unwrap(api.updateProfile(editing, changes));
        message = `‘${saved.name}’ 프로필을 저장했습니다.`;
      }
    } else {
      const created = await unwrap(api.createProfile({ name, minecraft: $('#profile-version').value, loader }));
      message = `‘${created.name}’ 프로필을 만들었습니다.`;
    }

    dialog.close();
  });

  save.textContent = editing ? '저장' : '만들기';

  if (message) {
    toast(message, 'success');
  }
}

/** 설정 가져오기의 되돌리기 안내 (확인의 셋째 줄과 같은 문장). */
const BACKUP_NOTE = '지금 설정은 백업됩니다. 프로필의 [⋯] → 이전 설정으로 되돌리기에서 되돌릴 수 있습니다.';
const UNDO_HINT = '되돌리려면 프로필의 [⋯] → 이전 설정으로 되돌리기를 누르세요.';

/**
 * 설정 가져오기 창을 연다. 받는 쪽(target)은 버튼(button)을 누른 카드의 프로필, 홈과 설정 창에서는 선택한 프로필이다.
 * 받는 쪽이 새 프로필일 때만 보내는 쪽을 가장 최근에 플레이한 다른 프로필로 미리 고른다. 이미 쓰던 프로필이면 직접 고르게 한다.
 * 프로필 목록을 받는 동안 button 을 막고 글을 '불러오는 중...' 으로 바꾼다. keepLabel 이면(카드의 [⋯]) 막기만 한다.
 */
async function openSettingsImport(target, button, { keepLabel = false } = {}) {
  const dialog = $('#settings-import-dialog');
  const label = button.textContent;
  let loaded;
  button.disabled = true;

  if (!keepLabel) {
    button.textContent = '불러오는 중...';
  }

  try {
    loaded = await unwrap(api.settingsSources(target.id));
  } catch (error) {
    showError(error);
    return;
  } finally {
    button.disabled = false;
    button.textContent = label;
  }

  if (loaded.sources.length === 0) {
    toast('설정을 가져올 수 있는 다른 프로필이 없습니다. 폴더를 찾을 수 없는 프로필에서는 가져올 수 없습니다.', 'error');
    return;
  }

  // 기다리는 동안 한 번 더 눌러서 이미 열렸으면 그대로 둔다.
  if (dialog.open) {
    return;
  }

  const recent = loaded.sources.reduce((best, source) => ((source.lastPlayedAt || 0) > (best.lastPlayedAt || 0) ? source : best));
  fillSettingsImport(target, loaded.sources, loaded.targetFresh ? recent.id : '');
  dialog.showModal();
}

/** 방향 줄(가져올 프로필 → 적용할 프로필)과 가져올 항목을 그린다. selectedId 가 빈 값이면 가져올 프로필을 고르지 않은 채로 둔다. */
function fillSettingsImport(target, sources, selectedId) {
  state.settingsImport = { target, sources };
  $('#settings-import-target').textContent = `${target.name} (${profileKind(target)})`;
  $('#settings-import-source').replaceChildren(
    el('option', { text: '프로필 선택', attrs: { value: '' } }),
    ...sources.map((source) => el('option', { text: `${source.name} (${profileKind(source)})`, attrs: { value: source.id } })),
  );
  $('#settings-import-source').value = selectedId;
  renderSettingsImportParts();
}

/** [방향 바꾸기]: 고른 보내는 프로필이 받는 쪽이 되고, 지금 받는 프로필이 보내는 쪽이 된다. 항목은 새 보내는 프로필로 다시 묻는다. */
async function swapSettingsImport() {
  const { target, sources } = state.settingsImport;
  const chosen = sources.find((item) => item.id === $('#settings-import-source').value);
  const swap = $('#settings-import-swap');
  const newTarget = chosen && state.info.profiles.find((profile) => profile.id === chosen.id);

  if (!newTarget) {
    return;
  }

  swap.disabled = true;

  try {
    const loaded = await unwrap(api.settingsSources(newTarget.id));
    fillSettingsImport(newTarget, loaded.sources, loaded.sources.some((item) => item.id === target.id) ? target.id : '');
  } catch (error) {
    $('#settings-import-dialog').close();
    showError(error);
  } finally {
    renderSettingsImportRun();
  }
}

/** 막힌 항목에 적는 까닭. */
function importPartReason(partId, source) {
  if (partId !== 'cafeteria' && waitingForOptiFine(source)) {
    return '옵티파인이 나온 뒤 한 번 이상 플레이한 프로필만 가져올 수 있습니다';
  }

  if (partId === 'cafeteria') {
    return source.cafeteria ? '한 번 이상 플레이한 프로필만 가져올 수 있습니다' : '가져올 프로필에는 Cafeteria 가 없습니다';
  }

  return partId === 'servers' ? '가져올 프로필에 서버를 추가하면 생깁니다' : '한 번 이상 플레이한 프로필만 가져올 수 있습니다';
}

/**
 * 고른 보내는 프로필에 맞춰 다섯 가지 확인란을 기본값으로 되돌린다. 없는 것은 막고 까닭을 적는다.
 * 보내는 프로필을 아직 고르지 않았으면 모두 막는다.
 * Cafeteria 설정은 받는 쪽에 Cafeteria 가 없어도(바닐라, 준비 중인 버전) 가져올 수 있다 (나중에 Cafeteria 가 생기면 그대로 쓰인다).
 */
function renderSettingsImportParts() {
  const { target, sources } = state.settingsImport;
  const source = sources.find((item) => item.id === $('#settings-import-source').value);

  for (const part of IMPORT_PARTS) {
    const box = $(`#import-part-${part.id}`);
    const note = $(`#import-part-${part.id}-note`);
    const have = Boolean(source) && source.parts[part.id] === true;
    const notes = !source
      ? []
      : part.id === 'mods'
        ? [
            !have && (source.loader !== 'fabric' || target.loader !== 'fabric' ? 'Fabric 프로필끼리만 옮길 수 있습니다' : '옮길 모드가 없습니다'),
            have && source.minecraft !== target.minecraft && `Minecraft ${target.minecraft}에 맞는 파일로 바꿔서 옮깁니다`,
          ].filter(Boolean)
        : [!have && importPartReason(part.id, source), part.id === 'cafeteria' && !target.cafeteria && '적용할 프로필에서는 지금 쓰이지 않습니다'].filter(Boolean);
    box.disabled = !have;
    box.checked = have && part.checked;
    note.hidden = notes.length === 0;
    note.textContent = notes.join('\n');
  }

  renderSettingsImportRun();
}

const chosenImportParts = () => IMPORT_PARTS.filter((part) => $(`#import-part-${part.id}`).checked);

function renderSettingsImportRun() {
  const picked = $('#settings-import-source').value !== '';
  $('#settings-import-run').disabled = !picked || chosenImportParts().length === 0;
  $('#settings-import-swap').disabled = !picked;
}

/** 확인을 받고 고른 설정을 가져온다. 바꾸기 전의 파일은 메인이 백업으로 남긴다 (프로필의 [이전 설정으로 되돌리기]). */
async function runSettingsImport(event) {
  event.preventDefault();
  const dialog = $('#settings-import-dialog');
  const { target, sources } = state.settingsImport;
  const source = sources.find((item) => item.id === $('#settings-import-source').value);
  const chosen = chosenImportParts();

  if (!source || chosen.length === 0) {
    return;
  }

  const withMods = chosen.some((part) => part.id === 'mods');
  const asked = [
    `‘${source.name}’의 설정을 ‘${target.name}’에 적용할까요?`,
    `바뀌는 설정: ${chosen.map((part) => part.label).join(', ')}`,
    chosen.some((part) => part.id !== 'mods') && BACKUP_NOTE, // 모드만 옮기면 설정 파일을 바꾸지 않아 백업도 없다
    withMods && '모드는 추가만 하고, 이미 있는 모드는 그대로 둡니다.',
  ].filter(Boolean);

  if (!window.confirm(asked.join('\n'))) {
    return;
  }

  const progress = $('#settings-import-progress');
  progress.textContent = '';
  progress.hidden = !withMods;
  setDialogBusy(dialog, true);

  try {
    const parts = Object.fromEntries(IMPORT_PARTS.map((part) => [part.id, chosen.includes(part)]));
    const result = await unwrap(api.importProfileSettings({ targetId: target.id, sourceId: source.id, parts }));
    dialog.close();
    toast(settingsImportMessage(result, target), 'success');

    if (result.mods && result.mods.notice.length > 0) {
      notice(result.mods.notice);
    }
  } catch (error) {
    // 알림은 창 뒤에 깔리므로 창을 닫고 보여 준다.
    dialog.close();
    showError(error);
  } finally {
    progress.hidden = true;
    setDialogBusy(dialog, false);
  }
}

/**
 * 가져오기를 마친 알림. 어느 프로필이 바뀌었는지 먼저 말하고, 맨 끝에 되돌리는 법을 적는다 (설정 파일을 바꾸지 않았으면 되돌릴 것이 없으므로 안내도 없다).
 * 줄 사이에 다른 안내 줄을 넣을 수 있게 줄의 배열로 만든다.
 */
function settingsImportMessage(result, target) {
  const labels = IMPORT_PARTS.filter((part) => result.copied.includes(part.id))
    .map((part) => (part.id === 'mods' && result.mods ? movedModsLabel(result.mods, target) : part.label))
    .join(', ');
  const lines = [`‘${target.name}’에 설정을 가져왔습니다: ${labels}`];

  if (result.skippedKeys?.length > 0) {
    lines.push(`이 버전에 없는 키라서 옮기지 않은 조작키: ${result.skippedKeys.join(', ')}`);
  }

  if (result.copied.some((id) => id !== 'mods')) {
    lines.push(UNDO_HINT);
  }

  return lines.join('\n');
}

/** 성공 알림의 `모드 N개 (...)`. N 은 사용자의 모드만 센다 (놓은 파일에서 자동으로 받은 필요한 모드를 뺀다). */
function movedModsLabel(mods, target) {
  const details = [
    mods.updated > 0 && `${mods.updated}개는 Minecraft ${target.minecraft}에 맞는 파일로 바꿈`,
    mods.dependencies > 0 && `필요한 모드 ${mods.dependencies}개 더 받음`,
    mods.present > 0 && `이미 있는 모드 ${mods.present}개는 그대로 둠`,
  ].filter(Boolean);
  return `모드 ${mods.moved.length - mods.dependencies}개${details.length > 0 ? ` (${details.join(', ')})` : ''}`;
}

const BACKUP_FILE_NAMES = { 'options.txt': '조작키·게임 설정', 'config/cafeteria.json': 'Cafeteria 설정', 'servers.dat': '서버 목록' };

/** 백업이 담은 파일들의 이름: 아는 파일은 이름으로, 그 밖은 `파일 N개` 로 묶는다. */
function backupFileNames(files) {
  const known = files.filter((file) => BACKUP_FILE_NAMES[file]).map((file) => BACKUP_FILE_NAMES[file]);
  const others = files.length - known.length;
  return [...known, others > 0 && `파일 ${others}개`].filter(Boolean).join(', ');
}

/** 백업 목록에 적는 종류 이름. */
function backupKindName(entry) {
  switch (entry.kind) {
    case 'profile-import':
      return `다른 프로필(${entry.from || '알 수 없음'})에서 가져오기 전`;
    case 'settings-file':
      return '설정 파일을 가져오기 전';
    case 'bundle':
      return '모드팩을 적용하기 전';
    case 'other-client':
      return '다른 클라이언트에서 가져오기 전';
    case 'restore':
      return '되돌리기 전';
    default:
      return '이전 런처가 남긴 백업';
  }
}

/** `YYYY-MM-DD HH:mm` (이 PC 의 시각). */
function backupTime(createdAt) {
  const date = new Date(createdAt);
  const two = (number) => String(number).padStart(2, '0');
  return `${date.getFullYear()}-${two(date.getMonth() + 1)}-${two(date.getDate())} ${two(date.getHours())}:${two(date.getMinutes())}`;
}

/** 설정 되돌리기 창을 연다: 그 프로필의 백업 목록에서 하나를 고른다. 화면은 백업을 id 로만 가리킨다. */
async function openSettingsRestore(profile) {
  const dialog = $('#settings-restore-dialog');
  let backups;

  try {
    backups = await unwrap(api.listSettingsBackups(profile.id));
  } catch (error) {
    showError(error);
    return;
  }

  if (dialog.open) {
    return;
  }

  state.settingsRestore = { profile, backups };
  $('#settings-restore-profile').textContent = `${profile.name} (${profileKind(profile)})`;
  $('#settings-restore-list').replaceChildren(
    ...backups.map((entry, index) => {
      const radio = el('input', { attrs: { type: 'radio', name: 'settings-restore', value: entry.id } });
      radio.checked = index === 0;
      return el('label', { className: 'dialog-check', attrs: { 'data-backup-id': entry.id } }, [
        radio,
        el('span', { className: 'dialog-check-text', text: `${backupTime(entry.createdAt)} · ${backupKindName(entry)} · ${backupFileNames(entry.files)}` }),
      ]);
    }),
  );
  $('#settings-restore-list').hidden = backups.length === 0;
  $('#settings-restore-empty').hidden = backups.length > 0;
  $('#settings-restore-run').disabled = backups.length === 0;
  dialog.showModal();
}

/** 고른 백업의 상태로 되돌린다. 메인이 지금 설정도 백업으로 남기므로 다시 되돌릴 수 있다. */
async function runSettingsRestore(event) {
  event.preventDefault();
  const dialog = $('#settings-restore-dialog');
  const { profile, backups } = state.settingsRestore;
  const picked = dialog.querySelector('input[name="settings-restore"]:checked');
  const entry = picked && backups.find((item) => item.id === picked.value);

  if (!entry) {
    return;
  }

  const question = [
    `‘${profile.name}’의 설정을 ${backupTime(entry.createdAt)} 상태로 되돌릴까요?`,
    `되돌릴 설정: ${backupFileNames(entry.files)}`,
    '지금 설정도 백업됩니다.',
  ].join('\n');

  if (!window.confirm(question)) {
    return;
  }

  setDialogBusy(dialog, true);

  try {
    const result = await unwrap(api.restoreSettingsBackup(profile.id, entry.id));
    dialog.close();
    toast(`‘${profile.name}’의 설정을 되돌렸습니다: ${backupFileNames(result.files)}`, 'success');
  } catch (error) {
    dialog.close();
    showError(error);
  } finally {
    setDialogBusy(dialog, false);
  }
}

/**
 * [⋯] 메뉴(#popup-menu, openMenu)와 프로필 선택 칸의 목록(createProfilePicker)을 닫는 때. 바깥을 누르면 닫히고, Esc 는 닫고 연 버튼으로
 * 키보드 포커스를 돌려준다. 창이 포커스를 잃으면 둘 다 닫는다 (closePopups). 런처 창과 설정 창이 창마다 한 번 부른다.
 */
function bindPopupMenu() {
  document.addEventListener('click', (event) => {
    if (state.menu && !$('#popup-menu').contains(event.target) && !state.menu.anchor.contains(event.target)) {
      closeMenu();
    }

    if (state.picker && !state.picker.host.contains(event.target)) {
      state.picker.setOpen(false);
    }
  });
  document.addEventListener('keydown', (event) => {
    if (event.key !== 'Escape') {
      return;
    }

    if (state.menu) {
      const { anchor } = state.menu;
      closeMenu();
      anchor.focus();
    }

    if (state.picker) {
      const { button } = state.picker;
      state.picker.setOpen(false);
      button.focus();
    }
  });
  // 위·아래 방향키는 프로필 선택 칸의 목록과 같다 (moveMenuFocus). Tab 은 메뉴를 닫고 메뉴를 연 버튼에서 이어 간다.
  $('#popup-menu').addEventListener('keydown', (event) => {
    moveMenuFocus(event, document.querySelectorAll('#popup-menu .popup-menu-item:not(:disabled)'));

    if (event.key === 'Tab' && state.menu) {
      const { anchor } = state.menu;
      closeMenu();
      anchor.focus();
    }
  });
  // 메뉴는 창에 붙어 있어서(position: fixed) 본문이 구르거나 창 크기가 바뀌면 버튼과 떨어진다. 버튼이 움직였거나 창 크기가 바뀌면 닫는다.
  // 1px 안쪽은 움직인 것으로 보지 않는다 (누른 버튼은 작아졌다가 제자리로 돌아오는 중에 메뉴를 연다).
  document.addEventListener(
    'scroll',
    () => {
      if (state.menu && Math.abs(state.menu.anchor.getBoundingClientRect().top - state.menu.top) > 1) {
        closeMenu();
      }
    },
    true,
  );
  window.addEventListener('resize', () => closeMenu());
  window.addEventListener('blur', () => closePopups());
}

/** 프로필 선택 칸(홈, 내 모드, 모드 찾기), 프로필 탭, 새 프로필·편집 창, 클라이언트 설정 가져오기 창, 내 모드·모드 찾기의 [Fabric 으로 변경]. */
function bindProfileScreens() {
  // 프로필 선택 칸: 홈은 플레이 버튼 왼쪽에서 위로, 내 모드와 모드 찾기는 제목 아래에서 아래로 펼쳐진다.
  profilePickers.push(
    createProfilePicker($('#profile-picker-wrap'), { opens: 'up' }),
    createProfilePicker($('#mods-profile-picker'), { opens: 'down' }),
    createProfilePicker($('#browse-profile-picker'), { opens: 'down' }),
  );
  $('#home-import-settings').addEventListener('click', (event) => openSettingsImport(state.info.profile, event.currentTarget));
  $('#home-first-import').addEventListener('click', () => openPage('settings', { section: 'settings-import' }));
  $('#home-show-profiles').addEventListener('click', () => showView('profiles'));
  $('#profile-new').addEventListener('click', () => openProfileDialog(null));

  for (const button of [$('#mods-switch-fabric'), $('#browse-switch-fabric')]) {
    button.addEventListener('click', () => switchToFabric(button));
  }

  // 새 프로필·편집 창. 일하는 동안에는 Esc 로도 닫히지 않는다 (setDialogBusy).
  const profileDialog = $('#profile-dialog');
  profileDialog.addEventListener('cancel', (event) => {
    if (profileDialog.classList.contains('busy')) {
      event.preventDefault();
    }
  });
  $('#profile-cancel').addEventListener('click', () => profileDialog.close());
  $('#profile-name').addEventListener('input', () => {
    state.profileDialog.autoName = false;
  });
  $('#profile-version').addEventListener('change', () => {
    profileDialogChanged();
  });

  for (const button of document.querySelectorAll('#profile-loader [data-loader]')) {
    button.addEventListener('click', () => {
      state.profileDialog.loader = button.dataset.loader;
      profileDialogChanged();
    });
  }

  $('#profile-form').addEventListener('submit', saveProfileDialog);
  $('#profile-optifine-open').addEventListener('click', () => unwrap(api.openOptiFineDownloads()).catch((error) => showProfileDialogError(error.message)));
  $('#profile-optifine-choose').addEventListener('click', chooseOptiFineFile);
  $('#profile-java-choose').addEventListener('click', () => changeProfileJava(api.chooseProfileJava));
  $('#profile-java-clear').addEventListener('click', () => changeProfileJava(api.clearProfileJava));

  bindSettingsImportDialog();

  // 설정 되돌리기 창
  const restoreDialog = $('#settings-restore-dialog');
  restoreDialog.addEventListener('cancel', (event) => {
    if (restoreDialog.classList.contains('busy')) {
      event.preventDefault();
    }
  });
  $('#settings-restore-cancel').addEventListener('click', () => restoreDialog.close());
  $('#settings-restore-form').addEventListener('submit', runSettingsRestore);
}

/** 클라이언트 설정 가져오기 창 (프로필 → 프로필). 런처 창(홈, 프로필 카드)과 설정 창([다른 프로필에서 가져오기])이 쓴다. */
function bindSettingsImportDialog() {
  const dialog = $('#settings-import-dialog');
  dialog.addEventListener('cancel', (event) => {
    if (dialog.classList.contains('busy')) {
      event.preventDefault();
    }
  });
  $('#settings-import-cancel').addEventListener('click', () => dialog.close());
  $('#settings-import-source').addEventListener('change', renderSettingsImportParts);
  $('#settings-import-swap').addEventListener('click', swapSettingsImport);

  for (const part of IMPORT_PARTS) {
    $(`#import-part-${part.id}`).addEventListener('change', renderSettingsImportRun);
  }

  $('#settings-import-form').addEventListener('submit', runSettingsImport);
}

/* ── 내 모드 ───────────────────────────────────── */

/** 목록이 그대로인지 비교할 값: 모드마다 파일 이름·크기·켜짐. */
function modsFingerprint(mods) {
  return mods.map((mod) => `${mod.fileName}|${mod.size}|${mod.enabled}`).join('\n');
}

/**
 * 모드 목록을 받아 그린다. quiet 면(런처로 돌아왔을 때) 밖에서 바뀐 것이 있을 때만 다시 그리고, 받지 못해도 알리지 않는다.
 */
async function refreshMods({ quiet = false } = {}) {
  // 모드를 쓰지 않는 프로필(바닐라·옵티파인)은 목록 대신 안내가 보인다 (renderModsProfile).
  if (state.info && noModsReason(state.info.profile)) {
    return;
  }

  const requestId = ++state.mods.requestId;
  let mods;

  try {
    mods = await unwrap(api.listMods());
  } catch (error) {
    // 그사이 다른 프로필을 골랐으면 떠난 프로필의 목록을 묻던 요청이 실패해도 알리지 않는다 (새 프로필 아래에 오류 알림이 남는다).
    if (!quiet && requestId >= state.mods.shownId) {
      showError(error);
    }

    return;
  }

  const shown = modsFingerprint(mods);

  // 늦게 온 옛 목록이 새 목록을 덮지 않게 한다.
  if (requestId < state.mods.shownId || (quiet && shown === state.mods.shown)) {
    return;
  }

  Object.assign(state.mods, { list: mods, shown, shownId: requestId });
  renderMods();
}

/** 받아 둔 목록에서 검색칸의 글(이름·설명·파일 이름)과 골라 보기에 맞는 모드. */
function visibleMods() {
  const { list, query, filter } = state.mods;
  const updates = new Set(state.modUpdates.updates.map((update) => update.fileName));
  const kinds = { all: () => true, on: (mod) => mod.enabled, off: (mod) => !mod.enabled, update: (mod) => updates.has(mod.fileName) };
  const typed = query.trim().toLowerCase();
  return (list || []).filter((mod) => kinds[filter](mod) && [mod.name, mod.description, mod.fileName].some((text) => text && text.toLowerCase().includes(typed)));
}

/** 보이는 모드 가운데 한꺼번에 켜거나(enabled) 끌 것. 기본 모드와, Cafeteria 에 같은 기능이 들어 있는 모드는 빼놓는다 (메인도 건너뛴다). */
function visibleToSwitch(enabled) {
  return visibleMods().filter((mod) => mod.enabled !== enabled && !mod.builtin && !mod.superseded);
}

/**
 * 찾기 줄: 모드를 쓰는 프로필에 모드가 하나라도 있을 때만 보인다. 한꺼번에 끄고 켜는 버튼은 바꿀 것이 없으면 막히고,
 * 검색하거나 걸러 보는 동안에는 몇 개가 바뀌는지 적는다 (`3개 모두 끄기`).
 */
function renderModsTools() {
  const { list, query, filter } = state.mods;
  $('#mods-tools').hidden = Boolean(noModsReason(state.info.profile)) || !list || list.length === 0;
  const narrowed = query.trim() !== '' || filter !== 'all';

  for (const [id, enabled, label] of [['#mods-disable-visible', false, '모두 끄기'], ['#mods-enable-visible', true, '모두 켜기']]) {
    const count = visibleToSwitch(enabled).length;
    $(id).disabled = count === 0;
    $(id).textContent = narrowed && count > 0 ? `${count}개 ${label}` : label;
  }
}

function setModsFilter(filter) {
  state.mods.filter = filter;

  for (const segment of document.querySelectorAll('#mods-filter .segment')) {
    segment.classList.toggle('active', segment.dataset.filter === filter);
    segment.setAttribute('aria-pressed', String(segment.dataset.filter === filter));
  }
}

/** 받아 둔 목록을 찾기 줄에 맞춰 그린다. */
function renderMods() {
  const list = $('#mods-list');
  list.replaceChildren();
  renderModsTools();

  if (state.mods.list.length === 0) {
    // Cafeteria 모드는 그 버전에 Cafeteria 가 있는 프로필에만 들어간다. Fabric API 와 성능 모드는 모든 Fabric 프로필에 들어간다.
    const builtin = state.info.profile && state.info.profile.cafeteria ? 'Cafeteria 모드와 성능 모드는' : 'Fabric API 와 성능 모드는';
    list.append(
      el('div', {
        className: 'empty',
        text: `추가한 모드가 없습니다.\n${builtin} 처음 플레이할 때 자동으로 설치됩니다.`,
      }),
    );
    return;
  }

  // 이 런처로 아직 플레이하지 않은 프로필 (예전부터 쓰던 프로필도 런처를 업데이트한 뒤 처음에는 그렇다)
  if (!state.mods.list.some((mod) => mod.performance)) {
    list.append(el('p', { className: 'muted mods-hint', text: '성능 모드(Sodium 등)는 플레이할 때 자동으로 설치됩니다. 이미 있는 같은 모드는 런처의 것으로 교체됩니다.' }));
  }

  const updates = new Map(state.modUpdates.updates.map((update) => [update.fileName, update]));
  const visible = visibleMods();

  if (visible.length === 0) {
    list.append(el('div', { className: 'empty', text: '조건에 맞는 모드가 없습니다' }));
  }

  for (const mod of visible) {
    const row = modRow(mod, updates.get(mod.fileName));
    const name = mod.fileName.replace(/\.disabled$/, '');
    list.append(row);

    // 방금 켜거나 끈 모드는 흐려지는 정도가 바뀐다 (그 상태로 다시 그릴 때 한 번).
    if (state.mods.switched.get(name) === mod.enabled) {
      state.mods.switched.delete(name);
      playOnce(row, 'switched');
    }
  }

  // 이미 그 상태가 된 모드는 그리지 않았어도(걸러 보는 동안 목록에서 빠졌어도) 지운다. 남겨 두면 나중에 보일 때 아무도 바꾸지 않은 줄이 움직인다.
  for (const mod of state.mods.list) {
    const name = mod.fileName.replace(/\.disabled$/, '');

    if (state.mods.switched.get(name) === mod.enabled) {
      state.mods.switched.delete(name);
    }
  }
}

/** 게임이 오류로 꺼졌을 때, 런처가 설치한 성능 모드가 까닭인지 가려 보게 한꺼번에 끈다. 켜 둔 다른 모드에 꼭 필요한 것은 끄면 게임이 켜지지 않으므로 남기고 알린다. */
async function turnOffPerformanceMods() {
  try {
    const mods = (await unwrap(api.listMods())).filter((mod) => mod.performance && mod.enabled);
    const needed = mods.filter((mod) => mod.performance.requiredBy);
    const others = mods.filter((mod) => !mod.performance.requiredBy);

    if (others.length > 0) {
      await setModsEnabled(others.map((mod) => mod.fileName), false, { undoable: true });
    }

    if (needed.length > 0) {
      toast(`끄지 않은 성능 모드: ${needed.map((mod) => `${mod.name} (‘${mod.performance.requiredBy}’ 모드에 필요)`).join(', ')}`);
    } else if (others.length === 0) {
      toast('켜져 있는 성능 모드가 없습니다.');
    }
  } catch (error) {
    showError(error);
  }
}

/** 모드 여러 개를 한꺼번에 켜거나 끈다. undoable 이면 알림에 [되돌리기] 를 단다. 되돌리기는 이번에 바뀐 것만 바꾼다. */
async function setModsEnabled(fileNames, enabled, { undoable = false } = {}) {
  const profileId = state.info.profile.id;
  const names = new Map((state.mods.list || []).map((mod) => [mod.fileName, mod.name]));
  $('#mods-disable-visible').disabled = true;
  $('#mods-enable-visible').disabled = true;

  try {
    const { changed, failed } = await unwrap(api.setModsEnabled(fileNames, enabled));

    if (changed.length > 0) {
      const undo = () => {
        // 모드 요청은 고른 프로필에 한다. 그사이 다른 프로필을 골랐으면 그 프로필의 같은 이름 모드가 바뀐다.
        if (state.info.profile && state.info.profile.id === profileId) {
          setModsEnabled(changed.map((change) => change.to), !enabled);
        } else {
          toast('프로필이 바뀌어서 되돌리지 않았습니다.', 'error');
        }
      };
      toast(`모드 ${changed.length}개를 ${enabled ? '켰습니다' : '껐습니다'}`, 'success', { action: undoable ? { label: '되돌리기', run: undo } : null });

      for (const change of changed) {
        state.mods.switched.set(change.to.replace(/\.disabled$/, ''), enabled);
      }
    }

    if (failed.length > 0) {
      const reason = '다른 프로그램이 쓰고 있거나 그사이 없어진 파일';
      toast(clampErrorMessage(`${enabled ? '켜지' : '끄지'} 못한 모드 (${reason}):\n${failed.map((fileName) => names.get(fileName) || fileName).join('\n')}`), 'error');
    }
  } catch (error) {
    showError(error);
  }

  // 목록을 다시 읽지 못해도(그 오류는 알린다) 두 버튼은 받아 둔 목록대로 다시 눌린다.
  await refreshMods();
  renderModsTools();
}

/** 홈의 안내에서 꺼 둔 Cafeteria 모드를 다시 켠다. */
async function enableCafeteria() {
  const button = $('#home-cafeteria-on');
  button.disabled = true;

  try {
    const mod = (await unwrap(api.listMods())).find((candidate) => candidate.cafeteria);

    if (mod) {
      await unwrap(api.setModEnabled(mod.fileName, true));
    }

    await refreshState();
  } catch (error) {
    showError(error);
  } finally {
    button.disabled = false;
  }
}

/* ── 모드 업데이트 ─────────────────────────────── */

/**
 * 업데이트 확인 결과의 첫 마디. "모두 최신 버전입니다" 는 모든 모드를 확인했을 때만 쓴다 (확인하지 못한 모드가 있으면 "확인한 모드는").
 * 하나도 확인하지 못했으면, 확인하다 실패한 모드(notes)가 있을 때는 "업데이트를 확인하지 못했습니다", 없을 때만 "확인할 수 있는 모드가 없습니다".
 */
function modUpdatesHeadline({ updates, checked, unknown, notes }) {
  if (updates.length > 0) {
    return `업데이트 ${updates.length}개`;
  }

  if (checked === 0) {
    return notes.length > 0 ? '업데이트를 확인하지 못했습니다' : '확인할 수 있는 모드가 없습니다';
  }

  return unknown.length + notes.length > 0 ? '확인한 모드는 모두 최신 버전입니다' : '모두 최신 버전입니다';
}

/**
 * 사이드바의 숫자 표시와 "내 모드" 위쪽의 업데이트 줄을 그린다. 줄은 한 줄이다: 첫 마디 뒤에 확인하지 못한 모드의 수를 ` · ` 로 잇고,
 * 이름과 까닭은 그 줄에 마우스를 올리면 보인다. 모두 확인했고 업데이트가 없으면 줄은 없다 (확인했을 때 알림만 뜬다).
 */
function renderModUpdates() {
  const { updates, checked, unknown, notes, checkedAt } = state.modUpdates;
  const badge = $('#mods-update-badge');
  badge.hidden = updates.length === 0;
  badge.textContent = String(updates.length);

  const parts = [];
  const titles = [];

  if (unknown.length > 0) {
    const part = `직접 추가한 모드 ${unknown.length}개는 확인할 수 없습니다`;

    // 확인할 것이 하나도 없었으면 첫 마디("확인할 수 있는 모드가 없습니다")와 같은 말이라 줄에는 붙이지 않는다 (이름은 그대로 title 로 보인다).
    if (checked > 0 || notes.length > 0) {
      parts.push(part);
    }

    titles.push(`${part}: ${unknown.join(', ')}`);
  }

  // 확인하다 실패했거나 CurseForge API 키가 있어야 확인할 수 있는 모드. 까닭(notes)은 모드마다 하나씩 온다.
  if (notes.length > 0) {
    parts.push(`모드 ${notes.length}개는 확인하지 못했습니다`);
    titles.push(...notes);
  }

  $('#mods-update-bar').hidden = checkedAt === null || (updates.length === 0 && titles.length === 0);
  $('#mods-update-summary').textContent = modUpdatesHeadline(state.modUpdates);
  $('#mods-update-note').textContent = parts.map((part) => ` · ${part}`).join('');
  // 꼬리가 없어도(확인할 수 있는 모드가 없을 때) 마우스를 올릴 곳이 있게 줄 전체에 단다.
  $('#mods-update-bar .update-bar-text').title = titles.join('\n');
  $('#mods-update-all').hidden = updates.length === 0;
}

async function checkModUpdates() {
  const button = $('#mods-check-updates');
  button.disabled = true;
  button.textContent = '확인 중...';

  try {
    state.modUpdates = await unwrap(api.checkModUpdates());
    renderModUpdates();
    const { updates, checked } = state.modUpdates;
    // 하나도 확인하지 못했으면(확인할 수 있는 모드가 없었거나 모두 실패했으면) 성공 알림이 아니다.
    toast(
      updates.length > 0 ? `업데이트할 모드가 ${updates.length}개 있습니다.` : `${modUpdatesHeadline(state.modUpdates)}.`,
      updates.length > 0 || checked === 0 ? 'info' : 'success',
    );
  } catch (error) {
    showError(error);
  } finally {
    button.disabled = false;
    button.textContent = '업데이트 확인';
    refreshMods();
  }
}

/** 모드를 넣거나 업데이트하다 생긴 경고들. 알림 하나에 모은다. 하나씩 띄우면 앞의 알림(업데이트하지 못한 모드의 목록 등)을 밀어낸다 (MAX_TOASTS). */
function showWarnings(warnings) {
  if (warnings.length > 0) {
    toast(clampErrorMessage(warnings.join('\n')), 'error');
  }
}

/** 성능 모드의 마지막 알림. 새 알림이 오면 치운다 ("꺼 두었습니다" 가 다시 켠 뒤에도 남지 않게). */
let performanceNotice = null;

/** 플레이나 설치 복구가 성능 모드를 넣거나, 사용자의 것을 바꾸거나, 끄고 켰거나, 받거나 바꾸지 못한 것을 알림 하나로 알린다 (performance-mods.js 의 결과). */
function showPerformanceMods({ added, replaced, kept, failed, off, on }) {
  const titles = (mods) => [...new Set(mods.map(({ title }) => title))].join(', ');
  // 런처의 것과 똑같은 파일이라 그대로 쓰는 것과, 정말 바꾼 것
  const same = replaced.filter(({ trashed }) => trashed === null);
  const swapped = replaced.filter(({ trashed }) => trashed !== null);
  const lines = [
    off.length > 0 && `성능 모드를 꺼 두었습니다: ${off.map(({ title, other }) => `${title} (‘${other}’ 모드와 함께 켤 수 없음)`).join(', ')}`,
    failed.length > 0 && `성능 모드를 받지 못했습니다: ${failed.join(', ')}. 다음에 플레이할 때 다시 받습니다.`,
    kept.length > 0 && `성능 모드를 교체하지 못했습니다: ${kept.join(', ')}. 다른 프로그램이 파일을 쓰고 있을 수 있습니다. 원래 파일을 그대로 쓰고, 다음에 플레이할 때 다시 시도합니다.`,
    added.length > 0 && `성능 모드를 설치했습니다: ${added.join(', ')}. ‘내 모드’에서 켜고 끌 수 있습니다.`,
    swapped.length > 0 &&
      `이미 있던 모드를 런처의 성능 모드로 교체했습니다: ${titles(swapped)}.${swapped.some(({ trashed }) => trashed) ? ' 원래 파일은 휴지통에 있습니다.' : ''}${swapped.some(({ trashed }) => !trashed) ? ' 휴지통으로 보내지 못한 파일은 꺼 두었습니다.' : ''}`,
    same.length > 0 && `런처의 성능 모드와 같은 파일이 이미 있어서 그대로 씁니다: ${titles(same)}`,
    on.length > 0 && `충돌하던 모드가 없어져서 성능 모드를 다시 켰습니다: ${on.join(', ')}`,
  ].filter(Boolean);

  if (performanceNotice) {
    dismissToast(performanceNotice);
  }

  performanceNotice =
    off.length > 0 || failed.length > 0 || kept.length > 0
      ? notice(lines)
      : toast(lines.join('\n'), 'info', { action: { label: '내 모드 보기', run: () => showView('mods') } });
}

function reportModUpdate(result) {
  showWarnings(result.warnings || []);

  if (result.installed && result.installed.length > 0) {
    toast(`함께 필요한 모드를 설치했습니다: ${result.installed.join(', ')}`, 'info');
  }
}

async function updateAllMods() {
  const button = $('#mods-update-all');
  button.disabled = true;

  try {
    const result = await unwrap(api.updateAllMods());

    if (result.updated.length > 0) {
      toast(`모드 ${result.updated.length}개를 업데이트했습니다:\n${result.updated.join('\n')}`, 'success');
    }

    if (result.failed.length > 0) {
      toast(`업데이트하지 못한 모드:\n${result.failed.join('\n')}`, 'error');
    }

    reportModUpdate(result);
  } catch (error) {
    showError(error);
  } finally {
    button.disabled = false;
    button.textContent = '모두 업데이트';
    refreshMods();
  }
}

/** 이 프로필에서 문제가 될 모드의 표시 (mods.js 의 problem). 넣거나 켜는 것은 막지 않는다. */
function problemChip(mod) {
  if (mod.problem === 'other-game') {
    return el('span', { className: 'chip warn', text: mod.gameLabel || '다른 버전용', attrs: { title: `이 프로필(${state.info.minecraftVersion})에서는 게임이 켜지지 않을 수 있습니다` } });
  }

  return el('span', { className: 'chip warn', text: 'Fabric 모드가 아님', attrs: { title: 'Fabric 이 읽지 않는 파일입니다' } });
}

/** 런처가 넣은 성능 모드의 표시. 런처가 꺼 두었으면(다른 모드와 함께 켤 수 없음, 함께 켜야 하는 모드가 꺼짐) 그 까닭도 적는다. */
function performanceChips({ does, clash, needs }) {
  const chips = [el('span', { className: 'chip ok', text: '성능 모드', attrs: { title: `${does}. 런처가 설치하고 업데이트합니다. 문제가 생기면 꺼 두세요.` } })];

  if (clash) {
    chips.unshift(el('span', { className: 'chip warn', text: '충돌로 꺼짐', attrs: { title: `지금의 ‘${clash}’ 모드와 함께 켤 수 없습니다. 그 모드를 끄거나 삭제하거나 맞는 버전으로 업데이트하면 다음에 플레이할 때 다시 켜집니다.` } }));
  } else if (needs) {
    chips.unshift(el('span', { className: 'chip warn', text: `${needs} 필요`, attrs: { title: `맞는 버전의 ${needs} 모드가 켜져 있어야 합니다. ${needs} 모드를 켜면 함께 켜집니다.` } }));
  }

  return chips;
}

/** 모드를 켜고 끄는 스위치. */
function modSwitch(mod) {
  // Cafeteria 에 같은 기능이 들어 있는 모드는 다시 켤 수 없다. 켜져 있는 동안에는(아직 플레이 전) 끌 수 있게 둔다.
  const locked = mod.superseded && !mod.enabled;
  const toggle = el('input', {
    attrs: { type: 'checkbox', 'aria-label': `${mod.name} 사용` },
    on: {
      change: async () => {
        toggle.disabled = true;

        try {
          await unwrap(api.setModEnabled(mod.fileName, toggle.checked));
          state.mods.switched.set(mod.fileName.replace(/\.disabled$/, ''), toggle.checked);
        } catch (error) {
          showError(error);
        }

        refreshMods();
      },
    },
  });
  toggle.checked = mod.enabled;
  toggle.disabled = locked;
  return el('label', { className: 'switch', attrs: { title: locked ? 'Cafeteria 에 같은 기능이 들어 있어서 켤 수 없습니다' : mod.enabled ? '끄기' : '켜기' } }, [toggle, el('span')]);
}

function modRow(mod, update) {
  const title = el('div', { className: 'row-title', text: mod.name });

  if (mod.version) {
    title.append(el('span', { className: 'muted', text: `  ${mod.version}` }));
  }

  if (update) {
    title.append(el('span', { className: 'chip small update', text: `새 버전 ${update.newVersion}`.trim() }));
  }

  const source = mod.builtin ? SOURCE_LABELS.builtin : SOURCE_LABELS[mod.source] || SOURCE_LABELS.local;
  const body = el('div', { className: 'row-body' }, [
    title,
    mod.description ? el('div', { className: 'row-description', text: mod.description }) : null,
    el('div', { className: 'row-meta', text: `${source} · ${mod.fileName} · ${formatSize(mod.size)}` }),
  ]);
  const actions = el('div', { className: 'row-actions' });

  if (mod.problem) {
    actions.append(problemChip(mod));
  }

  if (mod.builtin) {
    actions.append(el('span', { className: 'chip ok', text: '기본 모드' }));

    // Fabric API 는 다른 모드가 필요로 해서 잠가 둔다.
    if (mod.cafeteria) {
      actions.append(modSwitch(mod));
    }
  } else if (mod.performance) {
    actions.append(...performanceChips(mod.performance), modSwitch(mod));
  } else {
    if (mod.superseded) {
      actions.append(el('span', { className: 'chip warn', text: 'Cafeteria 에 포함됨' }));
    }

    if (update) {
      const updateButton = el('button', {
        className: 'button primary',
        text: '업데이트',
        attrs: { type: 'button', title: `${update.currentVersion || '현재 버전'} → ${update.newVersion}` },
        on: {
          click: async () => {
            updateButton.disabled = true;
            updateButton.textContent = '받는 중...';
            state.installButtons.set(`update:${mod.fileName}`, updateButton);

            try {
              const result = await unwrap(api.updateMod(mod.fileName));
              toast(`${result.name} ${result.version} 업데이트 완료`, 'success');
              reportModUpdate(result);
            } catch (error) {
              showError(error);
            } finally {
              state.installButtons.delete(`update:${mod.fileName}`);
            }

            refreshMods();
          },
        },
      });
      actions.append(updateButton);
    }

    actions.append(
      modSwitch(mod),
      el('button', {
        className: 'button danger',
        text: '삭제',
        attrs: { type: 'button' },
        on: {
          click: async () => {
            if (!window.confirm(`‘${mod.name}’ 모드를 삭제할까요?\n파일은 휴지통으로 이동합니다.`)) {
              return;
            }

            try {
              // 확인이 떠 있는 동안 설정 창에서 다른 프로필을 선택할 수 있다. 지금 선택한 프로필이 아니라 이 목록의 프로필에서 지운다.
              await unwrap(api.removeMod(state.info.profile.id, mod.fileName));
              toast(`${mod.name} 모드를 삭제했습니다`, 'success');
            } catch (error) {
              showError(error);
            }

            refreshMods();
          },
        },
      }),
    );
  }

  return el('div', { className: mod.enabled ? 'row' : 'row disabled' }, [iconNode(mod.icon, mod.name), body, actions]);
}

/** 넣지 않은 파일의 까닭 (mods.js 의 addLocalFiles). */
const REJECT_REASONS = {
  'not-jar': 'jar 파일이 아닙니다',
  cafeteria: '런처가 관리하는 모드입니다',
  'builtin-feature': 'Cafeteria 에 같은 기능이 들어 있습니다',
};

async function reportAdded(result) {
  if (result.added.length > 0) {
    toast(`모드 ${result.added.length}개를 추가했습니다.`, 'success');
  }

  if (result.replaced && result.replaced.length > 0) {
    toast(`같은 모드의 예전 파일을 새 파일로 바꿨습니다:\n${result.replaced.map((entry) => `${entry.old} → ${entry.new}`).join('\n')}`, 'info');
  }

  if (result.rejected.length > 0) {
    toast(`추가하지 않았습니다:\n${result.rejected.map(({ name, reason }) => `${name}: ${REJECT_REASONS[reason]}`).join('\n')}`, 'error');
  }

  await refreshMods();
  // 넣은 모드 가운데 문제가 될 것은 막지 않고 알려 준다.
  const added = (state.mods.list || []).filter((mod) => result.added.includes(mod.fileName));
  const otherGame = added.filter((mod) => mod.problem === 'other-game').map((mod) => `${mod.name} (${mod.gameLabel || '다른 버전용'})`);
  const notFabric = added.filter((mod) => mod.problem === 'not-fabric').map((mod) => mod.name);
  const lines = [
    ...(otherGame.length > 0 ? [`이 프로필(${state.info.minecraftVersion})에서는 게임이 켜지지 않을 수 있습니다:`, ...otherGame] : []),
    ...(notFabric.length > 0 ? ['Fabric 이 읽지 않는 파일이라 추가해도 쓰이지 않습니다:', ...notFabric] : []),
  ];

  if (lines.length > 0) {
    notice(lines);
  }
}

/** 모드를 넣는 요청의 결과를 알린다. 도중에 실패해도 그 앞의 파일은 들어갔을 수 있어서 목록을 다시 받는다. */
function addMods(request) {
  unwrap(request)
    .then(reportAdded)
    .catch((error) => {
      showError(error);
      refreshMods();
    });
}

/** 아이콘 이미지. 주소가 없거나 불러오지 못하면 이름 첫 글자를 대신 보여 준다. */
function iconNode(url, name) {
  const placeholder = () => el('div', { className: 'row-icon placeholder', text: (name || '?').trim().charAt(0).toUpperCase() });

  if (!url) {
    return placeholder();
  }

  const image = el('img', { className: 'row-icon', attrs: { src: url, alt: '', loading: 'lazy' } });
  image.addEventListener('error', () => image.replaceWith(placeholder()));
  return image;
}

/* ── 모드 찾기 ─────────────────────────────────── */

/** 찾은 목록 자리의 안내: 글과 그 아래 버튼 하나. */
function browseNote(text, label, id, run) {
  const button = el('button', { className: 'button primary', text: label, attrs: { type: 'button', id }, on: { click: run } });
  return el('div', { className: 'empty' }, [el('div', { text }), button]);
}

/** CurseForge 키가 없거나 틀렸다는 안내. 버튼은 설정 창의 키 입력 칸을 연다. */
function curseforgeKeyNote(text) {
  return browseNote(text, '설정으로 이동', 'browse-go-settings', () => openPage('settings', { section: 'settings-curseforge' }));
}

async function searchMods(reset) {
  // 모드를 쓰지 않는 프로필(바닐라·옵티파인)이면 찾지 않는다. 검색칸 대신 안내가 보인다 (renderModsProfile).
  if (state.info && noModsReason(state.info.profile)) {
    return;
  }

  const browse = state.browse;
  const results = $('#browse-results');
  const more = $('#browse-more');
  const requestId = ++browse.requestId;
  browse.started = true;
  more.hidden = true;

  if (reset) {
    browse.page = 0;
    results.replaceChildren();
  }

  if (browse.source === 'curseforge' && !state.info.settings.hasCurseforgeKey) {
    results.replaceChildren(curseforgeKeyNote('CurseForge를 쓰려면 API 키가 필요합니다.\n설정에서 본인 키를 입력하면 여기서 바로 검색하고 받을 수 있어요.'));
    return;
  }

  const loading = el('div', { className: 'empty', text: '불러오는 중...' });
  results.append(loading);

  try {
    const result = await unwrap(api.searchMods(browse.source, browse.query, browse.page));

    // 기다리는 동안 다른 검색을 시작했다면 이 결과는 버린다.
    if (requestId !== browse.requestId) {
      return;
    }

    loading.remove();

    if (reset && result.items.length === 0) {
      results.append(el('div', { className: 'empty', text: '검색 결과가 없습니다.' }));
      return;
    }

    for (const item of result.items) {
      results.append(browseRow(item));
    }

    more.hidden = result.items.length === 0 || (browse.page + 1) * result.pageSize >= result.total;
  } catch (error) {
    if (requestId !== browse.requestId) {
      return;
    }

    loading.remove();

    if (error.code === 'BAD_CURSEFORGE_KEY') {
      results.append(curseforgeKeyNote(error.message));
      return;
    }

    // 실패한 그 쪽을 다시 받는다. 첫 쪽이면 처음부터 찾는 것과 같고, 그다음 쪽이면 받아 둔 목록 아래에 잇는다.
    const failed = browseNote(error.message, '다시 시도', 'browse-retry', () => {
      failed.remove();
      searchMods(browse.page === 0);
    });
    results.append(failed);
  }
}

/** [설치] 버튼을 그 모드의 상태에 맞춘다. 런처가 늘 넣어 주는 모드(Fabric API)는 받을 것이 없다. */
function setInstallButton(button, { builtin, installed }) {
  button.disabled = builtin || installed;
  button.textContent = builtin ? '기본 설치됨' : installed ? '설치됨' : '설치';
}

/** 모드 찾기로 돌아왔을 때 찾아 둔 모드의 [설치] 를 다시 맞춘다: 그사이 내 모드에서 지웠거나 넣었을 수 있다. 받는 중인 버튼은 그대로 둔다. */
async function refreshInstallButtons() {
  const { requestId, source } = state.browse;

  try {
    const installed = new Set(await unwrap(api.installedProjects(source)));

    if (requestId !== state.browse.requestId) {
      return;
    }

    for (const button of document.querySelectorAll('#browse-results [data-project-id]')) {
      if (!state.installButtons.has(`install:${source}:${button.dataset.projectId}`)) {
        setInstallButton(button, { builtin: button.dataset.builtin === 'true', installed: installed.has(button.dataset.projectId) });
      }
    }
  } catch (error) {
    showError(error);
  }
}

function browseRow(item) {
  const title = el('div', { className: 'row-title', text: item.title });

  if (item.author) {
    title.append(el('span', { className: 'muted', text: `  ${item.author}` }));
  }

  const install = el('button', { className: 'button primary', attrs: { type: 'button', 'data-project-id': item.id, 'data-builtin': item.builtin } });
  setInstallButton(install, item);
  install.addEventListener('click', async () => {
    const scope = `install:${item.source}:${item.id}`;
    install.disabled = true;
    install.textContent = '받는 중...';
    state.installButtons.set(scope, install);

    try {
      const result = await unwrap(api.installMod(item.source, item.id));
      setInstallButton(install, { installed: true });
      const names = result.installed.join(', ');
      // 받는 동안 다른 프로필을 골랐으면 어느 프로필에 넣었는지 적는다 (메인은 요청을 받은 때 고른 프로필에 넣는다).
      const elsewhere = !state.info.profile || state.info.profile.id !== result.profile.id;
      toast(elsewhere ? `‘${result.profile.name}’에 ${names} 설치 완료` : `${names} 설치 완료`, 'success');

      showWarnings(result.warnings);
    } catch (error) {
      const installed = error.code === 'ALREADY_INSTALLED';
      setInstallButton(install, { installed });

      if (!installed) {
        showError(error);
      }
    } finally {
      state.installButtons.delete(scope);
    }
  });

  return el('div', { className: 'row' }, [
    iconNode(item.iconUrl, item.title),
    el('div', { className: 'row-body' }, [
      title,
      el('div', { className: 'row-description', text: item.description }),
      el('div', { className: 'row-meta', text: `다운로드 ${compactNumber.format(item.downloads)}회` }),
    ]),
    el('div', { className: 'row-actions' }, [
      el('button', {
        className: 'button',
        text: '자세히',
        attrs: { type: 'button' },
        on: { click: () => unwrap(api.openExternal(item.pageUrl)).catch(showError) },
      }),
      install,
    ]),
  ]);
}

/* ── 모드 묶음 ─────────────────────────────────── */

/** 일하는 중인 창마다, 막기 전 컨트롤들의 disabled 값 (일이 끝나면 그 값으로 되돌린다). */
const controlsBeforeBusy = new WeakMap();

/**
 * 창(<dialog>)이 일하는 동안 안의 버튼·입력·고르기 칸을 막고, Esc 로도 닫히지 않게 한다. 끝나면 컨트롤마다 막기 전의 상태로 되돌린다
 * (편집 창의 버전 칸처럼 원래 막혀 있던 것은 막힌 채로 둔다).
 * cancel 이벤트를 막는 것(bindProfileEvents)만으로는 Esc 를 연달아 누르면 닫힌다: 브라우저는 그 사이에 다른 조작이 없으면
 * 두 번째 cancel 을 막지 못하게 한다. 그래서 일하는 동안에는 closedby="none" 으로 닫는 길 자체를 없앤다.
 */
function setDialogBusy(dialog, busy) {
  dialog.classList.toggle('busy', busy);

  if (busy) {
    dialog.setAttribute('closedby', 'none');

    if (!controlsBeforeBusy.has(dialog)) {
      const controls = [...dialog.querySelectorAll('button, input, select')];
      controlsBeforeBusy.set(dialog, controls.map((control) => [control, control.disabled]));

      for (const control of controls) {
        control.disabled = true;
      }
    }
  } else {
    dialog.removeAttribute('closedby');

    for (const [control, disabled] of controlsBeforeBusy.get(dialog) || []) {
      control.disabled = disabled;
    }

    controlsBeforeBusy.delete(dialog);
  }
}

/** 가져오기 창의 모드 한 줄. 프로필에 적힌 이름·버전·파일 이름은 남이 쓴 글자라서 textContent 로만 넣는다 (el). */
function profileModRow(mod, crossVersion) {
  const title = el('div', { className: 'row-title', text: mod.title || mod.fileName });

  if (mod.version) {
    title.append(el('span', { className: 'muted', text: `  ${mod.version}` }));
  }

  let tag = el('span', { className: 'chip warn', text: '파일 포함' });

  if (crossVersion) {
    // 다른 버전의 파일끼리 해시를 견준 present 는 뜻이 없다. 사이트 모드는 받는 버전의 파일로 바꿔 받고, 파일째 든 모드는 넣지 않는다.
    tag = mod.kind === 'modrinth' ? el('span', { className: 'chip', text: '이 버전용으로 받음' }) : el('span', { className: 'chip warn', text: '다른 버전용 · 제외' });
  } else if (mod.present) {
    tag = el('span', { className: 'chip ok', text: '이미 있음' });
  } else if (mod.kind === 'modrinth') {
    tag = el('span', { className: 'chip', text: 'Modrinth 에서 받음' });
  }

  return el('div', { className: 'row' }, [
    el('div', { className: 'row-body' }, [title, el('div', { className: 'row-meta', text: `${mod.fileName} · ${formatSize(mod.size)}` })]),
    tag,
  ]);
}

/** 고른 프로필의 요약을 가져오기 창에 채운다. 체크는 열 때마다 기본값(켬)으로 되돌린다. */
function renderProfileSummary(profile) {
  $('#profile-import-name').textContent = profile.name;
  $('#profile-import-version').hidden = !profile.crossVersion;
  $('#profile-import-version').textContent = profile.crossVersion
    ? `Minecraft ${profile.minecraft}용 모드팩입니다. 이 프로필(${state.info.profile.minecraft})에 맞는 파일로 추가하고, 맞는 파일이 없는 모드는 제외합니다.`
    : '';
  $('#profile-import-mods').replaceChildren(
    ...(profile.mods.length > 0 ? profile.mods.map((mod) => profileModRow(mod, profile.crossVersion)) : [el('div', { className: 'empty', text: '이 모드팩에는 모드가 없습니다.' })]),
  );
  $('#profile-import-disable-others').checked = true;
  $('#profile-import-settings').checked = true;
  $('#profile-import-settings-row').hidden = !profile.hasSettings;

  // 파일째 들어 있고 아직 없는 모드: 적용하면 모드 사이트를 거치지 않은 파일이 새로 들어온다.
  // 버전이 다르면 파일째 든 모드는 넣지 않으므로 경고하지 않는다.
  const embedded = profile.crossVersion ? [] : profile.mods.filter((mod) => mod.kind === 'file' && !mod.present);
  $('#profile-import-warning').hidden = embedded.length === 0;
  $('#profile-import-warning-files').textContent = embedded.map((mod) => mod.fileName).join('\n');

  $('#profile-import-progress').hidden = true;
  $('#profile-import-progress-text').textContent = '';
  $('#profile-import-progress-fill').style.width = '0';
}

/**
 * 모드팩 내보내기·가져오기 창을 연결한다. 내 모드의 [⋯] 메뉴가 부르는 두 창을 여는 함수(openExport, openImport)와
 * 끌어다 놓은 모드팩 파일을 가져오기로 보내는 함수(drop)를 돌려준다.
 */
function bindProfileEvents() {
  const exportDialog = $('#profile-export-dialog');
  const importDialog = $('#profile-import-dialog');
  /** 가져오기 창에서 적용을 눌렀는지. 누르지 않고 창이 닫히면 메인 프로세스가 기억해 둔 프로필을 잊게 한다. */
  let applyRequested = false;
  /** 메인 프로세스가 기억해 둔 프로필(가져오기 창에 요약이 떠 있는 것)을 잊게 한다. */
  const forgetProfile = () => unwrap(api.cancelProfile()).catch(showError);

  for (const dialog of [exportDialog, importDialog]) {
    dialog.addEventListener('cancel', (event) => {
      if (dialog.classList.contains('busy')) {
        event.preventDefault();
      } else if (dialog === importDialog) {
        // Esc 로 닫는다. 닫혔다는 이벤트(close)는 조금 뒤에 오므로, 기다리지 않고 바로 알린다.
        forgetProfile();
      }
    });
  }

  // 내보내기
  /** 창을 열 때 물은 답: 고른 프로필의 Cafeteria 설정에 문구를 적은 매크로가 있는지. */
  let exportMacros = false;
  /** 매크로 안내는 매크로에 문구가 있고 "Cafeteria 설정 포함"을 켰을 때만 보인다. */
  const renderExportMacros = () => {
    $('#profile-export-macros').hidden = !(exportMacros && $('#profile-export-settings').checked);
  };
  /** 내보내기 창을 연다. 창이 뜰 때 매크로 안내가 이미 맞게 보이도록 먼저 묻는다 (묻지 못하면 안내 없이 연다). */
  const openExport = async () => {
    const { profile } = state.info;
    const found = profile ? await profileHasMacros(profile.id) : false;

    if (!exportDialog.open) {
      exportMacros = found;
      renderExportMacros();
      exportDialog.showModal();
    }
  };

  $('#profile-export-settings').addEventListener('change', renderExportMacros);
  $('#profile-export-cancel').addEventListener('click', () => exportDialog.close());
  $('#profile-export-form').addEventListener('submit', async (event) => {
    event.preventDefault();
    const submit = $('#profile-export-confirm');
    const name = $('#profile-export-name').value;
    const includeSettings = $('#profile-export-settings').checked;
    const { shownProfile } = state;
    // 내보내는 동안 창을 그대로 둬서 뒤의 화면(모드 켜기·끄기, 삭제)을 누를 수 없게 한다.
    setDialogBusy(exportDialog, true);
    submit.textContent = '내보내는 중...';

    try {
      const result = await unwrap(api.exportProfile(name, includeSettings));

      // 저장할 곳을 고르지 않았으면(null) 창을 그대로 둔다. 이름을 고치거나 취소할 수 있다.
      if (result) {
        exportDialog.close();
        const embedded = result.embedded.length > 0 ? `, 그중 파일이 포함된 모드 ${result.embedded.length}개` : '';
        // 설정을 넣으라고 했어도, 게임이 저장해 둔 설정이 없거나 읽을 수 없으면 프로필은 설정 없이 만들어진다. 들어간 줄 알지 않게 알린다.
        let settings = '';

        if (result.hasSettings) {
          settings = ', Cafeteria 설정 포함';
        } else if (includeSettings) {
          settings = ', Cafeteria 설정은 없거나 읽을 수 없어서 포함하지 못함';
        }

        toast(`모드팩을 저장했습니다. (모드 ${result.mods}개${embedded}${settings})`, 'success');
      } else if (state.shownProfile !== shownProfile) {
        exportDialog.close(); // 저장할 곳을 묻는 동안 설정 창에서 다른 프로필을 선택했다
      }
    } catch (error) {
      // 알림은 창 뒤에 깔리므로 창을 닫고 보여 준다.
      exportDialog.close();
      showError(error);
    } finally {
      setDialogBusy(exportDialog, false);
      submit.textContent = '내보내기';
    }
  });

  /** 가져올 모드팩 파일을 고르거나 읽는 중인지. */
  let choosing = false;
  // 가져오기. [⋯] 의 모드팩 가져오기(대화상자로 고르기)와 끌어다 놓기(아래에서 돌려주는 drop) 모두 여기로 온다.
  const startImport = async (choose) => {
    // 이미 고르는 중이거나 요약을 보고 있으면 겹쳐 시작하지 않는다.
    if (choosing || importDialog.open) {
      return;
    }

    choosing = true;

    try {
      const profile = await unwrap(choose());

      // 파일을 고르지 않았으면 null 이 온다.
      if (profile) {
        renderProfileSummary(profile);
        applyRequested = false;
        importDialog.showModal();
      }
    } catch (error) {
      showError(error);
    } finally {
      choosing = false;
    }
  };

  /** 끌어다 놓은 프로필 파일. 경로가 아니라 내용을 읽어서 보낸다 (메인 프로세스가 대화상자로 고른 파일과 같게 검사한다). */
  const dropProfile = (file) => {
    if (file.size > MAX_PROFILE_BYTES) {
      toast('모드팩 파일이 너무 큽니다.', 'error');
      return;
    }

    startImport(async () => api.chooseDroppedProfile(new Uint8Array(await file.arrayBuffer())));
  };
  $('#profile-import-cancel').addEventListener('click', () => {
    forgetProfile();
    importDialog.close();
  });
  // 취소 버튼과 Esc 는 위에서 바로 알린다. 그 밖의 길로 닫혀도 빠지지 않게, 적용하지 않고 닫혔으면 여기서도 알린다.
  importDialog.addEventListener('close', () => {
    if (!applyRequested) {
      forgetProfile();
    }
  });
  $('#profile-import-apply').addEventListener('click', async () => {
    const disableOthers = $('#profile-import-disable-others').checked;
    const applySettings = !$('#profile-import-settings-row').hidden && $('#profile-import-settings').checked;
    applyRequested = true;
    // 적용하는 동안 창을 그대로 둬서 뒤의 화면(모드 켜기·끄기, 삭제, 설치)을 누를 수 없게 한다.
    setDialogBusy(importDialog, true);
    $('#profile-import-progress').hidden = false;

    try {
      const result = await unwrap(api.applyProfile(disableOthers, applySettings));
      importDialog.close();
      // 프로필의 모드에 자리를 내준 내 파일(같은 모드의 다른 버전, 이름이 같은 파일). 끈 모드와 달리 지워지므로 따로 센다.
      const replaced = result.replaced.length > 0 ? `, 바꾼 모드 ${result.replaced.length}개` : '';
      const disabled = result.disabled.length > 0 ? `, 끈 모드 ${result.disabled.length}개` : '';
      const settings = result.settingsApplied ? ', Cafeteria 설정 적용' : '';
      toast(`모드팩을 적용했습니다. 새로 추가한 모드 ${result.installed.length}개, 이미 있던 모드 ${result.present}개${replaced}${disabled}${settings}`, 'success');

      // 버전이 다른 묶음에서 옮기지 못한 모드. 사용자가 누를 때까지 남는다.
      if (result.notice && result.notice.length > 0) {
        notice(result.notice);
      }
    } catch (error) {
      importDialog.close();
      showError(error);
      // 성공했을 때는 메인 프로세스가 목록을 다시 그리게 알려 준다. 실패했을 때도 mods 폴더가 그대로인지 보여 준다.
      refreshMods();
    } finally {
      setDialogBusy(importDialog, false);
    }
  });

  return { openExport, openImport: () => startImport(() => api.chooseProfile()), drop: dropProfile };
}

/* ── 스크린샷 ─────────────────────────────────── */

const screenshotDate = new Intl.DateTimeFormat('ko-KR', { dateStyle: 'medium', timeStyle: 'short' });

/**
 * 스크린샷 목록의 한 쪽을 불러온다. page 는 0 부터. 정렬은 state.screenshots.order (최신순·오래된순).
 * 아래에 쪽 번호가 나와서 오래된 스크린샷도 바로 찾아갈 수 있다.
 * 보던 쪽을 다시 읽을 때(지우기, 새로 고침)는 보이던 칸을 그대로 두고, 없어졌거나 새로 생긴 칸만 바꾼다.
 */
async function loadScreenshots(page = state.screenshots.page) {
  const grid = $('#screenshots-grid');
  const pages = $('#screenshots-pages');
  const profileId = state.screenshots.profileId;

  if (profileId === null) {
    return;
  }

  const requestId = ++state.screenshots.requestId;

  if (page !== state.screenshots.page || state.screenshots.items.length === 0) {
    grid.replaceChildren(el('div', { className: 'empty', text: '스크린샷을 불러오는 중...' }));
  }

  try {
    const target = Math.max(0, page);
    let result = await unwrap(api.listScreenshots(target * SHOT_PAGE_SIZE, state.screenshots.order, profileId));

    // 그 사이에 다른 쪽을 눌렀으면 이 응답은 버린다.
    if (requestId !== state.screenshots.requestId) {
      return;
    }

    const pageSize = result.pageSize || SHOT_PAGE_SIZE;
    const pageCount = Math.max(1, Math.ceil(result.total / pageSize));

    // 스크린샷이 지워져 쪽 수가 줄었으면 마지막 쪽으로 간다.
    if (target >= pageCount && result.total > 0) {
      return loadScreenshots(pageCount - 1);
    }

    state.screenshots.page = target;

    state.screenshots.items = result.items.map((item) => item.name);
    state.screenshots.total = result.total;
    state.screenshots.pageCount = pageCount;

    const { cards } = state.screenshots;
    state.screenshots.cards = new Map(
      result.items.map((item) => {
        const key = [item.name, item.size, item.modified].join('|');
        return [key, cards.get(key) || screenshotCard(item)];
      }),
    );

    if (result.total === 0) {
      grid.replaceChildren(el('div', { className: 'empty', text: '아직 스크린샷이 없습니다.\n게임에서 F2 를 누르면 여기에 나타납니다.' }));
    } else {
      grid.replaceChildren(...state.screenshots.cards.values());
    }

    renderScreenshotPages(pages, target, pageCount, result.total);
    renderPicked();
    fillThumbnails(requestId);
  } catch (error) {
    if (requestId === state.screenshots.requestId) {
      // 보던 프로필이 그 사이에 지워졌으면 홈으로 간다.
      if (error.code === 'NO_PROFILE') {
        showScreenshotsHome();
        return;
      }

      showError(error);
      grid.replaceChildren(el('div', { className: 'empty', text: '스크린샷을 불러오지 못했습니다.' }));
    }
  }
}

/** 썸네일은 한 번에 이만큼씩 청한다. */
const THUMBNAIL_REQUESTS = 4;

/** 썸네일이 아직 없는 칸을 앞에서부터 채운다. 그사이 목록을 다시 불렀으면(다른 쪽, 새로 고침) 남은 칸은 그쪽에 맡기고 그만둔다. */
function fillThumbnails(requestId) {
  const { profileId } = state.screenshots;
  const waiting = [...document.querySelectorAll('#screenshots-grid .shot-thumb.waiting')];

  const next = async () => {
    while (waiting.length > 0 && requestId === state.screenshots.requestId) {
      const box = waiting.shift();
      box.classList.remove('waiting');
      const result = await api.screenshotThumbnail(box.parentElement.dataset.name, profileId);

      if (result.ok && result.data) {
        box.replaceWith(el('img', { className: 'shot-thumb', attrs: { src: result.data, alt: '', draggable: 'false' } }));
      } else {
        box.textContent = '미리 보기 없음';
      }
    }
  };

  for (let i = 0; i < THUMBNAIL_REQUESTS; i += 1) {
    next();
  }
}

/**
 * 홈의 폴더 칸 하나: 가장 최근 스크린샷 썸네일(없으면 빈 폴더 그림), 이름, `버전 · 로더`, 장 수.
 * 폴더를 읽을 수 없는 프로필(폴더가 연결돼 있지 않음, 읽지 못함)의 칸은 들어가도 보여 줄 것이 없으므로 누를 수 없게 그리고 장 수 대신 그 까닭을 적는다.
 */
function screenshotFolderCard(folder) {
  const picture = folder.thumbnail
    ? el('img', { className: 'shot-thumb', attrs: { src: folder.thumbnail, alt: '', draggable: 'false' } })
    : el('div', { className: 'shot-thumb placeholder folder-empty', attrs: { 'aria-hidden': 'true' } });
  const kind = profileKind(folder);
  const children = [
    picture,
    el('span', { className: 'shot-name', text: folder.name }),
    el('span', { className: 'shot-meta', text: kind }),
  ];

  if (folder.unavailable || folder.unreadable) {
    return el(
      'div',
      { className: 'shot shot-folder disabled', attrs: { role: 'button', 'aria-disabled': 'true', 'data-profile-id': folder.profileId, title: folder.name } },
      [...children, el('span', { className: 'shot-meta shot-folder-count', text: '폴더를 읽을 수 없음' })],
    );
  }

  const open = () => enterScreenshotFolder(folder);

  return el(
    'div',
    {
      className: 'shot shot-folder',
      attrs: { role: 'button', tabindex: '0', 'data-profile-id': folder.profileId, title: folder.name },
      on: {
        click: open,
        keydown: (event) => {
          if (event.key === 'Enter' || event.key === ' ') {
            event.preventDefault();
            open();
          }
        },
      },
    },
    [...children, el('span', { className: 'shot-meta shot-folder-count', text: `${folder.total}장` })],
  );
}

/** 홈의 폴더 목록을 다시 읽는다. 보던 프로필이 목록에 없으면 홈으로 돌아온다. */
async function loadScreenshotFolders() {
  const grid = $('#screenshots-folders');
  const requestId = ++state.screenshots.folderRequestId;

  try {
    const folders = await unwrap(api.listScreenshotFolders());

    if (requestId !== state.screenshots.folderRequestId) {
      return;
    }

    const viewing = state.screenshots.profileId;

    if (viewing !== null) {
      const folder = folders.find((item) => item.profileId === viewing);

      if (folder) {
        // 이름이 바뀌었을 수 있다. 폴더 안 화면은 그대로 두고 경로 줄만 고친다.
        state.screenshots.profileName = folder.name;
        renderScreenshotsPath();
      } else {
        showScreenshotsHome();
      }

      return;
    }

    grid.replaceChildren(...folders.map(screenshotFolderCard));
  } catch (error) {
    if (requestId === state.screenshots.folderRequestId) {
      showError(error);
      grid.replaceChildren(el('div', { className: 'empty', text: '프로필 폴더를 불러오지 못했습니다.' }));
    }
  }
}

/** 경로 줄: 홈은 `~`, 폴더 안은 `~ / 이름`. 첫 칸 `~` 을 누르면 홈으로 간다. */
function renderScreenshotsPath() {
  const inside = state.screenshots.profileId !== null;
  const home = el('button', { className: 'shot-crumb', text: '~', attrs: { type: 'button', 'data-crumb': 'home', title: '홈으로 (Backspace)' }, on: { click: () => showScreenshotsHome() } });
  $('#screenshots-path').replaceChildren(...(inside ? [home, el('span', { className: 'shot-crumb-sep', text: '/' }), el('span', { className: 'shot-crumb-name', text: state.screenshots.profileName })] : [home]));
  $('#screenshots-back').disabled = !inside;
  $('#screenshots-folders').hidden = inside;
  $('#screenshots-grid').hidden = !inside;
  $('#screenshots-order').hidden = !inside;
  $('#screenshots-pages').hidden = true;
}

/** 홈(프로필 폴더들)으로 간다. 크게 보기가 열려 있으면 닫고, 폴더 안에서 오던 요청의 답은 버린다. */
function showScreenshotsHome() {
  const shots = state.screenshots;
  shots.profileId = null;
  shots.profileName = '';
  shots.page = 0;
  shots.items = [];
  shots.total = 0;
  shots.viewing = -1;
  shots.requestId += 1;
  shots.cards = new Map();
  shots.picked.clear();
  $('#screenshot-dialog').close();
  renderPicked();
  renderScreenshotsPath();
  loadScreenshotFolders();
}

/** 프로필 폴더 안으로 들어간다: 첫 쪽부터 그 프로필의 스크린샷. */
function enterScreenshotFolder(folder) {
  const shots = state.screenshots;
  shots.profileId = folder.profileId;
  shots.profileName = folder.name;
  shots.page = 0;
  renderScreenshotsPath();
  loadScreenshots(0);
}

/** 뒤로가기: 크게 보기가 열려 있으면 그것을 닫고, 아니면 폴더 안에서 홈으로. 한 일이 있으면 true. */
function screenshotsBack() {
  const dialog = $('#screenshot-dialog');

  if (dialog.open) {
    dialog.close();
    return true;
  }

  if (state.screenshots.profileId !== null) {
    showScreenshotsHome();
    return true;
  }

  return false;
}

/** 새로 고침: 홈이면 폴더 목록, 폴더 안이면 그 폴더의 스크린샷. */
function refreshScreenshots() {
  return state.screenshots.profileId === null ? loadScreenshotFolders() : loadScreenshots();
}

/** 한 쪽에 보이는 스크린샷 수 (메인의 SCREENSHOT_PAGE_SIZE 와 같다. 응답의 pageSize 가 우선한다). */
const SHOT_PAGE_SIZE = 24;

/** 쪽 번호를 다섯 개씩 묶어 보여 준다. */
const SHOT_PAGE_BLOCK = 5;

/**
 * 쪽 번호 줄: « ‹ 1 2 3 4 5 › » · 총 n장. 한 쪽뿐이면 숨긴다.
 * ‹ › 는 다섯 쪽 묶음을 넘기고(넘긴 묶음의 첫 쪽으로 간다), « » 는 맨 처음 쪽과 맨 끝 쪽으로 간다.
 */
function renderScreenshotPages(pages, current, pageCount, total) {
  pages.hidden = pageCount <= 1;

  if (pageCount <= 1) {
    pages.replaceChildren();
    return;
  }

  const button = (label, page, title, { active = false, disabled = false } = {}) => {
    const node = el('button', { className: `button page-button${active ? ' active' : ''}`, text: label, attrs: { title } });
    node.type = 'button';
    node.disabled = disabled || active;
    node.dataset.page = String(page);
    node.addEventListener('click', () => loadScreenshots(page));
    return node;
  };
  const block = Math.floor(current / SHOT_PAGE_BLOCK);
  const blockStart = block * SHOT_PAGE_BLOCK;
  const blockEnd = Math.min(pageCount, blockStart + SHOT_PAGE_BLOCK);
  const lastBlock = Math.floor((pageCount - 1) / SHOT_PAGE_BLOCK);
  const children = [
    button('«', 0, '맨 처음 쪽', { disabled: current === 0 }),
    button('‹', Math.max(0, blockStart - SHOT_PAGE_BLOCK), '앞 다섯 쪽', { disabled: block === 0 }),
  ];

  for (let page = blockStart; page < blockEnd; page++) {
    children.push(button(String(page + 1), page, `${page + 1}쪽`, { active: page === current }));
  }

  children.push(button('›', Math.min(pageCount - 1, blockStart + SHOT_PAGE_BLOCK), '다음 다섯 쪽', { disabled: block >= lastBlock }));
  children.push(button('»', pageCount - 1, '맨 끝 쪽', { disabled: current >= pageCount - 1 }));
  children.push(el('span', { className: 'muted page-total', text: `총 ${total}장` }));
  pages.replaceChildren(...children);
}

/**
 * 스크린샷 하나. 누르면 크게 보이고, 끌면 운영체제의 파일 끌기가 시작돼 창 밖에 놓을 수 있다. 썸네일은 나중에 채운다 (fillThumbnails).
 * 왼쪽 위 네모로 여러 장을 고른다. 고른 것이 있는 동안에는 칸을 눌러도 크게 보는 대신 고른다.
 * 파일 이름은 디스크에 있는 이름이라 textContent 로만 넣는다 (el).
 */
function screenshotCard(shot) {
  const open = () => {
    if (state.screenshots.picked.size > 0) {
      pickScreenshot(shot.name);
    } else {
      viewScreenshotAt(state.screenshots.items.indexOf(shot.name));
    }
  };

  // <button> 은 브라우저에 따라 끌기가 시작되지 않아서 div 에 버튼 역할을 준다.
  return el(
    'div',
    {
      className: 'shot',
      attrs: { role: 'button', tabindex: '0', draggable: 'true', title: `${shot.name}\n누르면 크게 보기, 끌어서 다른 곳에 놓기`, 'data-name': shot.name },
      on: {
        click: open,
        keydown: (event) => {
          // 고르는 네모에서 누른 것은 네모가 받는다.
          if ((event.key === 'Enter' || event.key === ' ') && !event.target.closest('.shot-pick')) {
            event.preventDefault();
            open();
          }
        },
        dragstart: (event) => startScreenshotDrag(event, shot.name),
      },
    },
    [
      el('div', { className: 'shot-thumb placeholder waiting' }),
      el('span', { className: 'shot-name', text: shot.name }),
      el('span', { className: 'shot-meta', text: `${screenshotDate.format(shot.modified)} · ${formatSize(shot.size)}` }),
      el('input', {
        className: 'shot-pick',
        attrs: { type: 'checkbox', title: '선택', 'aria-label': `${shot.name} 선택` },
        on: {
          click: (event) => event.stopPropagation(),
          change: () => pickScreenshot(shot.name),
        },
      }),
      el('button', {
        className: 'shot-delete',
        text: '×',
        attrs: { type: 'button', title: '삭제 (휴지통으로)', 'aria-label': '스크린샷 삭제' },
        on: {
          click: (event) => {
            event.stopPropagation();
            deleteScreenshot(shot.name);
          },
          keydown: (event) => event.stopPropagation(),
        },
      }),
    ],
  );
}

/** 한 번에 지울 수 있는 스크린샷 수 (메인의 screenshots.js 의 MAX_DELETE 와 같다). */
const MAX_PICKED = 200;

/** 스크린샷을 고르거나, 이미 고른 것이면 뺀다. */
function pickScreenshot(name) {
  const { picked } = state.screenshots;

  if (!picked.delete(name)) {
    if (picked.size >= MAX_PICKED) {
      toast(`한 번에 ${MAX_PICKED}장까지 선택할 수 있습니다.`);
    } else {
      picked.add(name);
    }
  }

  renderPicked();
}

/** 고르기를 그만둔다. */
function clearPicked() {
  state.screenshots.picked.clear();
  renderPicked();
}

/** 고른 칸을 표시한다. 고른 것이 있는 동안에는 머리 줄에 정렬·새로 고침 대신 장 수와 [삭제] 가 보인다. */
function renderPicked() {
  const { picked } = state.screenshots;
  $('#screenshots-actions').hidden = picked.size > 0;
  $('#screenshots-picked').hidden = picked.size === 0;
  $('#screenshots-picked-count').textContent = `${picked.size}장 선택`;
  $('#screenshots-grid').classList.toggle('picking', picked.size > 0);

  for (const card of document.querySelectorAll('#screenshots-grid .shot')) {
    const chosen = picked.has(card.dataset.name);
    card.classList.toggle('picked', chosen);
    card.querySelector('.shot-pick').checked = chosen;
  }
}

/** 고른 스크린샷을 한꺼번에 지운다 (휴지통으로). 한 번 묻고, 옮기지 못한 것만 고른 채로 남긴다. */
async function deletePicked() {
  const shots = state.screenshots;
  const { profileId } = shots;

  if (!window.confirm(`스크린샷 ${shots.picked.size}장을 삭제할까요?\n파일은 휴지통으로 이동합니다.`)) {
    return;
  }

  const button = $('#screenshots-picked-delete');
  button.disabled = true;

  try {
    const { deleted, failed } = await unwrap(api.deleteScreenshots([...shots.picked], profileId));

    // 그사이 이 폴더를 떠났으면 고른 것도 이미 잊었다.
    if (shots.profileId === profileId) {
      shots.picked = new Set(failed);
    }

    if (deleted.length > 0) {
      toast(`스크린샷 ${deleted.length}장을 휴지통으로 옮겼습니다.`);
    }

    if (failed.length > 0) {
      toast(`스크린샷 ${failed.length}장은 휴지통으로 옮기지 못했습니다. 선택한 채로 남겨 두었습니다.`, 'error');
    }

    await loadScreenshots();
  } catch (error) {
    if (error.code === 'NO_PROFILE') {
      showScreenshotsHome();
    } else {
      showError(error);
    }
  } finally {
    button.disabled = false;
  }
}

/**
 * 스크린샷을 지운다 (휴지통으로). 한 번 묻고, 지운 뒤에는 목록을 다시 불러온다.
 * 크게 보는 중이었으면 같은 자리의 다음 스크린샷을 보여 주고, 남은 것이 없으면 닫는다.
 */
async function deleteScreenshot(name) {
  if (!name || !window.confirm(`‘${name}’ 스크린샷을 삭제할까요?\n파일은 휴지통으로 이동합니다.`)) {
    return;
  }

  const dialog = $('#screenshot-dialog');
  const viewing = dialog.open ? state.screenshots.viewing : -1;

  try {
    await unwrap(api.deleteScreenshot(name, state.screenshots.profileId));
    state.screenshots.picked.delete(name);
    toast('스크린샷을 휴지통으로 옮겼습니다.');
    await loadScreenshots();

    if (viewing >= 0) {
      if (state.screenshots.items.length === 0) {
        dialog.close();
      } else {
        await viewScreenshotAt(Math.min(viewing, state.screenshots.items.length - 1));
      }
    }
  } catch (error) {
    if (error.code === 'NO_PROFILE') {
      showScreenshotsHome();
    } else {
      showError(error);
    }
  }
}

/** 브라우저의 끌기 대신 메인 프로세스가 실제 파일을 끌게 한다. */
function startScreenshotDrag(event, name) {
  event.preventDefault();
  api.startScreenshotDrag(name, state.screenshots.profileId);
}

/** 크게 보기의 확대 상태: 배율과 끌어서 옮긴 거리(화면 픽셀). */
const shotZoom = { scale: 1, x: 0, y: 0, panning: null };
const SHOT_ZOOM_MAX = 8;

function applyShotZoom() {
  const image = $('#screenshot-image');
  image.style.transform = `translate(${shotZoom.x}px, ${shotZoom.y}px) scale(${shotZoom.scale})`;
  // 확대한 동안에는 그림을 끌면 옮겨 보기(이동)이고, 원래 크기일 때만 창 밖으로 끌어 놓기다.
  image.draggable = shotZoom.scale === 1;
  image.classList.toggle('zoomed', shotZoom.scale > 1);
  $('#screenshot-zoom-level').textContent = `${Math.round(shotZoom.scale * 100)}%`;
}

/** 배율을 바꾼다. 원래 크기로 돌아오면 옮긴 거리도 지운다. */
function setShotZoom(scale) {
  shotZoom.scale = Math.min(SHOT_ZOOM_MAX, Math.max(1, Math.round(scale * 100) / 100));

  if (shotZoom.scale === 1) {
    shotZoom.x = 0;
    shotZoom.y = 0;
  }

  applyShotZoom();
}

/** 지금 쪽의 index 번째 스크린샷을 크게 보여 준다. */
async function viewScreenshotAt(index) {
  const name = state.screenshots.items[index];

  if (name === undefined) {
    return;
  }

  state.screenshots.viewing = index;
  await viewScreenshot(name);
}

/** 크게 보기에서 앞·뒤 스크린샷으로 넘긴다 (쪽 끝이면 옆 쪽을 불러와 이어서). */
async function stepScreenshot(step) {
  const shots = state.screenshots;
  const next = shots.viewing + step;

  if (next >= 0 && next < shots.items.length) {
    return viewScreenshotAt(next);
  }

  const page = shots.page + (step > 0 ? 1 : -1);

  if (page < 0 || page >= shots.pageCount) {
    return;
  }

  await loadScreenshots(page);
  return viewScreenshotAt(step > 0 ? 0 : shots.items.length - 1);
}

/** 몇 번째 스크린샷인지 (전체 기준)와 앞·뒤 버튼을 쓸 수 있는지. */
function updateShotPosition() {
  const shots = state.screenshots;
  const position = shots.page * SHOT_PAGE_SIZE + shots.viewing;
  $('#screenshot-position').textContent = shots.total > 0 ? `${position + 1} / ${shots.total}` : '';
  $('#screenshot-prev').disabled = position <= 0;
  $('#screenshot-next').disabled = position >= shots.total - 1;
}

async function viewScreenshot(name) {
  const dialog = $('#screenshot-dialog');

  try {
    const url = await unwrap(api.viewScreenshot(name, state.screenshots.profileId));
    $('#screenshot-image').src = url;
    $('#screenshot-image').dataset.name = name;
    $('#screenshot-name').textContent = name;
    $('#screenshot-copy').textContent = '복사';
    setShotZoom(1);
    updateShotPosition();

    if (!dialog.open) {
      dialog.showModal();
    }
  } catch (error) {
    // 보던 프로필이 지워졌으면 홈으로 간다.
    if (error.code === 'NO_PROFILE') {
      showScreenshotsHome();
    } else {
      showError(error);
    }
  }
}

/** 크게 보는 그림을 클립보드에 넣는다. 됐는지는 버튼의 글로 알린다 (알림은 창 뒤에 깔린다). */
async function copyScreenshot() {
  try {
    await unwrap(api.copyScreenshot($('#screenshot-image').dataset.name, state.screenshots.profileId));
    $('#screenshot-copy').textContent = '복사됨';
  } catch (error) {
    showError(error);
  }
}

function bindScreenshotEvents() {
  const dialog = $('#screenshot-dialog');
  const image = $('#screenshot-image');

  $('#screenshots-refresh').addEventListener('click', () => refreshScreenshots());
  $('#screenshots-back').addEventListener('click', () => screenshotsBack());
  // 뒤로가기: Backspace(입력칸 밖), Alt+←, 마우스 뒤로 버튼. 크게 보기가 열려 있으면 그것부터 닫는다.
  window.addEventListener('keydown', (event) => {
    const typing = event.target instanceof Element && event.target.closest('input:not([type="checkbox"]), textarea, select, [contenteditable]');
    const back = (event.key === 'Backspace' && !typing && !event.altKey && !event.ctrlKey && !event.metaKey) || (event.key === 'ArrowLeft' && event.altKey && !typing);

    if (back && !event.repeat) {
      event.preventDefault();
      screenshotsBack();
    }
  });
  window.addEventListener('mouseup', (event) => {
    if (event.button === 3) {
      event.preventDefault();
      screenshotsBack();
    }
  });
  $('#screenshots-order').addEventListener('change', (event) => {
    state.screenshots.order = event.target.value === 'oldest' ? 'oldest' : 'newest';
    loadScreenshots(0);
  });
  $('#screenshots-open-folder').addEventListener('click', () => unwrap(api.openScreenshotsFolder(state.screenshots.profileId)).catch(showError));
  $('#screenshots-picked-cancel').addEventListener('click', () => clearPicked());
  $('#screenshots-picked-delete').addEventListener('click', () => deletePicked());
  $('#screenshot-close').addEventListener('click', () => dialog.close());
  $('#screenshot-prev').addEventListener('click', () => stepScreenshot(-1));
  $('#screenshot-next').addEventListener('click', () => stepScreenshot(1));
  $('#screenshot-zoom-in').addEventListener('click', () => setShotZoom(shotZoom.scale * 1.25));
  $('#screenshot-zoom-out').addEventListener('click', () => setShotZoom(shotZoom.scale / 1.25));
  $('#screenshot-zoom-reset').addEventListener('click', () => setShotZoom(1));
  $('#screenshot-copy').addEventListener('click', () => copyScreenshot());
  $('#screenshot-delete').addEventListener('click', () => deleteScreenshot(image.dataset.name));
  image.addEventListener('dragstart', (event) => {
    if (shotZoom.scale > 1) {
      event.preventDefault();
      return;
    }

    startScreenshotDrag(event, image.dataset.name);
  });
  // 휠: 확대·축소. 두 번 누르기: 2배와 원래 크기를 오간다.
  $('#screenshot-stage').addEventListener('wheel', (event) => {
    event.preventDefault();
    setShotZoom(shotZoom.scale * (event.deltaY < 0 ? 1.15 : 1 / 1.15));
  }, { passive: false });
  image.addEventListener('dblclick', () => setShotZoom(shotZoom.scale > 1 ? 1 : 2));
  // 확대한 동안 그림을 끌면 옮겨 본다.
  image.addEventListener('mousedown', (event) => {
    if (shotZoom.scale > 1 && event.button === 0) {
      event.preventDefault();
      shotZoom.panning = { startX: event.clientX - shotZoom.x, startY: event.clientY - shotZoom.y };
    }
  });
  window.addEventListener('mousemove', (event) => {
    if (shotZoom.panning) {
      shotZoom.x = event.clientX - shotZoom.panning.startX;
      shotZoom.y = event.clientY - shotZoom.panning.startY;
      applyShotZoom();
    }
  });
  window.addEventListener('mouseup', () => {
    shotZoom.panning = null;
  });
  // 키보드: ← → 로 넘기기, + - 0 으로 확대, Ctrl+C 로 복사.
  dialog.addEventListener('keydown', (event) => {
    // Alt+← 는 뒤로가기 (위의 window 처리기): 앞 스크린샷으로 넘기지 않는다.
    if (event.altKey) {
      return;
    }

    if (event.ctrlKey && event.code === 'KeyC') {
      event.preventDefault();
      copyScreenshot();
      return;
    }

    const keys = { ArrowLeft: () => stepScreenshot(-1), ArrowRight: () => stepScreenshot(1), '+': () => setShotZoom(shotZoom.scale * 1.25), '=': () => setShotZoom(shotZoom.scale * 1.25), '-': () => setShotZoom(shotZoom.scale / 1.25), '0': () => setShotZoom(1), Delete: () => deleteScreenshot(image.dataset.name) };

    if (keys[event.key]) {
      event.preventDefault();
      keys[event.key]();
    }
  });
  // 그림 바깥(어두운 배경)을 누르면 닫는다.
  dialog.addEventListener('click', (event) => {
    if (event.target === dialog) {
      dialog.close();
    }
  });
  // 큰 그림은 몇 MB 다. 닫으면(다 흐려진 뒤) 놓아준다.
  dialog.addEventListener('close', () => afterDialogClosed(dialog, () => image.removeAttribute('src')));
}

/* ── 페이지 (스크린샷·패치노트·설정) ───────────── */

/**
 * 페이지를 연다. 다른 페이지가 열려 있으면 먼저 닫는다 (설정은 저장한 뒤에 닫고, 저장하지 못하면 열지 않는다).
 * section 을 주면 설정 페이지의 그 섹션이 보이게 스크롤한다. 열었으면 true.
 */
/* ── 페이지 창 (스크린샷·패치노트·설정) ───────── */

/** 런처 창에서: 페이지 창을 연다 (이미 열려 있으면 앞으로 가져온다). 설정 창은 section 의 섹션을 보여 준다. */
function openPage(name, { section } = {}) {
  return unwrap(api.openPage(name, section)).catch(showError);
}

/**
 * 페이지 창에서: 이 창을 닫는다 (X, Esc, 설정의 저장 버튼). 설정 창은 저장한 뒤에 닫고, 저장하지 못하면 닫지 않는다 (false).
 * 닫는 중에 다시 부르면 같은 작업을 돌려준다.
 */
function closePage() {
  if (!state.pageClosing) {
    state.pageClosing = (async () => {
      if (PAGE_WINDOW === 'settings' && !(await saveSettingsPage())) {
        return false;
      }

      state.closeApproved = true;
      api.close();
      return true;
    })().finally(() => {
      state.pageClosing = null;
    });
  }

  return state.pageClosing;
}

/**
 * 이 창을 닫는다 (제목 줄의 X, 그리고 X 를 거치지 않은 닫기). 런처 창은 그냥 닫는다 (열린 페이지 창은 메인 프로세스가 함께 닫는다).
 * 설정 창은 먼저 저장해 보고, 저장하지 못했으면 저장하지 않고 닫을지 묻는다. 닫기로 정하면 closeApproved 를 켜서
 * beforeunload 가 다시 막지 않게 한다.
 */
function closeLauncher() {
  if (!state.closing) {
    state.closing = (async () => {
      if (PAGE_WINDOW !== 'settings' || (await saveSettingsPage()) || window.confirm('설정을 저장하지 못했습니다.\n저장하지 않고 설정 창을 닫을까요?')) {
        state.closeApproved = true;
        api.close();
      }
    })().finally(() => {
      state.closing = null;
    });
  }

  return state.closing;
}

/** 런처 창에서: 설정 창이 설정을 저장했다. 플레이 방식·계정 줄을 다시 그리고, CurseForge 키가 바뀌었으면 그 화면을 새로 받는다. */
function settingsSaved({ settings, curseforge }) {
  if (!state.info) {
    return;
  }

  state.info.settings = settings;
  refreshState().catch(showError);

  if (curseforge) {
    curseforgeKeyChanged();
  }
}

/* ── 설정 페이지 ───────────────────────────────── */

/** 설정 페이지에서 고치는 항목 (settings.json 의 이름). CurseForge 키는 따로 다룬다. 게임 폴더와 Java 는 프로필마다 정한다 (프로필 탭). */
const SETTING_KEYS = [
  'launchMode',
  'memoryGb',
  'resolutionEnabled',
  'resolutionWidth',
  'resolutionHeight',
  'jvmArgs',
  'closeOnLaunch',
  'launcherPath',
  'autoUpdate',
  'modUpdateCheck',
];

const pickSettings = (view) => Object.fromEntries(SETTING_KEYS.map((name) => [name, view[name]]));

/** 설정 페이지를 열 때: 초안은 마지막으로 저장된 값의 복사본에서 시작한다. */
function startSettingsDraft() {
  const page = state.settingsPage;
  page.saved = pickSettings(state.info.settings);
  page.draft = { ...page.saved };
  page.curseforgeClear = false;
  $('#curseforge-key').value = '';
  renderSettingsDraft();
}

/** 초안을 설정 페이지의 컨트롤에 그린다. */
function renderSettingsDraft() {
  const { info } = state;
  const { draft } = state.settingsPage;
  // 바로 실행을 지원하지 않는 환경에서는 저장된 값과 상관없이 공식 런처로 실행한다.
  const mode = info.launch.directSupported ? draft.launchMode : 'official';

  for (const button of document.querySelectorAll('#setting-launch-mode [data-launch-mode]')) {
    button.classList.toggle('active', button.dataset.launchMode === mode);
    button.disabled = !info.launch.directSupported;
  }

  $('#setting-launch-mode-note').hidden = info.launch.directSupported;
  $('#setting-memory').value = String(draft.memoryGb);
  $('#setting-memory-total').textContent = `이 PC 는 ${info.totalMemoryGb}GB`;
  renderMemory();
  $('#setting-resolution-enabled').checked = draft.resolutionEnabled;
  $('#setting-resolution-width').value = String(draft.resolutionWidth);
  $('#setting-resolution-height').value = String(draft.resolutionHeight);
  $('#setting-resolution-width').disabled = !draft.resolutionEnabled;
  $('#setting-resolution-height').disabled = !draft.resolutionEnabled;
  $('#setting-jvm-args').value = draft.jvmArgs;
  $('#setting-close').checked = draft.closeOnLaunch;
  $('#setting-auto-update').checked = draft.autoUpdate;
  $('#setting-mod-update-check').checked = draft.modUpdateCheck;
  // 공식 Minecraft 런처 위치는 공식 런처로 실행할 때만 쓴다. 저장하기 전에도 초안의 실행 방식을 따른다.
  $('#setting-launcher-row').hidden = mode !== 'official';
  $('#setting-launcher-path').textContent = draft.launcherPath || '자동으로 찾기';
  renderSettingsTargets();
  renderSettingsLocks();
  renderCurseforgeState();
  renderSettingsDirty();
}

/** 초안의 메모리 값과, 이 PC 메모리의 절반을 넘기면 그 안내. 값을 막지는 않는다. */
function renderMemory() {
  const { memoryGb } = state.settingsPage.draft;
  $('#setting-memory-value').textContent = `${memoryGb} GB`;
  $('#setting-memory-warning').hidden = memoryGb <= state.info.totalMemoryGb / 2;
}

/**
 * 고른 프로필에 일하는 항목(로그 폴더, Cafeteria 설정 공유, 설치 복구) 옆에 그 프로필을 적고, 설정 가져오기의 프로필 선택 칸을 그린다.
 * 그 프로필에 무언가를 적용하는 항목(data-applies: Cafeteria 설정 공유의 가져오기, 설치 복구)은 "적용할 프로필",
 * 여는 것·내보내는 것만 하는 항목(로그 폴더)은 "프로필"이다.
 * 프로필 폴더 줄은 설명에 이름을 적는다.
 */
function renderSettingsTargets() {
  const { profile, profiles } = state.info;
  const name = profile ? profile.name : '없음';

  for (const node of document.querySelectorAll('#page-settings .setting-profile')) {
    node.textContent = `${node.hasAttribute('data-applies') ? '적용할 프로필' : '프로필'}: ${name}`;
  }

  $('#setting-profile-folder-text').textContent = profile ? `‘${profile.name}’의 모드, 월드, 스크린샷` : '선택한 프로필의 모드, 월드, 스크린샷';

  for (const picker of profilePickers) {
    picker.render();
  }

  // 프로필이 하나면 가져올 프로필이 없다 (프로필 카드의 메뉴와 같다).
  $('#settings-import-from-profile').hidden = profiles.length < 2;
}

/**
 * 설정 창에서 막아야 하는 버튼을 막고, Cafeteria 설정 공유를 막았으면 그 까닭을, 내보낼 수 있으면 매크로 안내를 적는다.
 * data-needs-saved 는 저장하지 않은 설정에 기대는 버튼, data-needs-cafeteria 는 고른 프로필에 Cafeteria 모드가 있어야 하는 버튼,
 * data-needs-profile-folder 는 고른 프로필의 폴더가 있어야 하는 버튼(프로필 폴더, 로그 폴더)이다.
 */
function renderSettingsLocks() {
  for (const button of document.querySelectorAll('#page-settings [data-needs-saved], #page-settings [data-needs-cafeteria], #page-settings [data-needs-profile-folder]')) {
    renderButtonLock(button);
  }

  const reason = noCafeteriaReason();
  $('#client-settings-blocked').hidden = !reason;
  $('#client-settings-blocked').textContent = reason;
  // 매크로 안내는 내보낼 수 있고, 지금 프로필에 문구를 적은 매크로가 있다는 답을 받았을 때만 보인다 (checkSettingsMacros).
  $('#client-settings-macros').hidden = Boolean(reason) || state.settingsPage.macroProfile !== state.info.profile.id;
}

/** 그 프로필의 Cafeteria 설정에 문구를 적은 매크로가 있는지. 묻지 못하면 false (안내만 빠지고 내보내기는 막지 않는다). */
function profileHasMacros(profileId) {
  return unwrap(api.hasMacros(profileId)).catch(() => false);
}

/**
 * 고른 프로필에 문구를 적은 매크로가 있는지 메인에 묻고 설정 창의 매크로 안내를 다시 그린다. 설정 창을 열 때, 프로필이 바뀔 때,
 * 창으로 돌아올 때(그사이 게임에서 매크로를 적거나 지웠을 수 있다) 묻는다. 늦게 온 옛 답은 버린다.
 */
async function checkSettingsMacros() {
  const page = state.settingsPage;
  const { profile } = state.info;
  const requestId = ++page.macroRequestId;
  // Cafeteria 설정을 내보낼 수 없는 프로필(바닐라, 폴더를 찾을 수 없음 등)이면 묻지 않는다. 안내 대신 그 까닭이 보인다.
  const found = !noCafeteriaReason() && (await profileHasMacros(profile.id));

  if (requestId === page.macroRequestId) {
    page.macroProfile = found ? profile.id : null;
    renderSettingsLocks();
  }
}

/** 고른 프로필의 폴더를 열 수 없으면 그 까닭(프로필을 준비하지 못함, 폴더를 찾을 수 없음), 열 수 있으면 ''. */
function noProfileFolderReason() {
  const { profile } = state.info;

  if (!profile) {
    return '프로필을 준비하지 못해서 폴더를 열 수 없습니다.';
  }

  return profile.unavailable ? profileNote(profile) : '';
}

/** 고른 프로필로 Cafeteria 설정을 파일로 주고받을 수 없으면 그 까닭(바닐라, 옵티파인, 준비 중인 버전, 폴더를 찾을 수 없음), 있으면 ''. */
function noCafeteriaReason() {
  const { profile } = state.info;

  if (!profile) {
    return '프로필을 준비하지 못해서 Cafeteria 설정을 주고받을 수 없습니다.';
  }

  if (profile.unavailable) {
    return `‘${profile.name}’ 프로필의 폴더를 찾을 수 없어서 Cafeteria 설정을 주고받을 수 없습니다.`;
  }

  return profile.cafeteria ? '' : `‘${profile.name}’ 프로필에는 Cafeteria 모드가 없어서 Cafeteria 설정을 주고받을 수 없습니다. Cafeteria 가 있는 프로필을 선택하면 쓸 수 있습니다.`;
}

/**
 * 누르는 즉시 메인이 저장된 설정으로 일하는 버튼(data-needs-saved 에 기대는 항목을 적어 둔다: 설치 복구)을 막아야 하는 까닭.
 * 그 항목을 바꾼 채 저장하지 않았으면 화면에 보이는 새 값이 아니라 예전 값으로 일하게 되므로 막는다. 막을 까닭이 없으면 ''.
 */
function unsavedReason(button) {
  const { saved, draft } = state.settingsPage;
  const needs = button.dataset.needsSaved.split(' ');
  // 메인의 launchMode() 처럼, 바로 실행을 지원하지 않으면 저장된 값과 상관없이 공식 런처로 실행한다.
  const mode = (value) => (state.info.launch.directSupported && value === 'direct' ? 'direct' : 'official');

  if (needs.includes('launchMode') && mode(draft.launchMode) !== mode(saved.launchMode)) {
    return '바꾼 실행 방식은 저장한 뒤에 쓸 수 있습니다';
  }

  return '';
}

/** 버튼을 막아야 하는 까닭 (프로필 폴더를 찾을 수 없음, Cafeteria 가 없는 프로필, 저장하지 않은 설정). 막을 까닭이 없으면 ''. */
function lockReason(button) {
  const folder = button.hasAttribute('data-needs-profile-folder') ? noProfileFolderReason() : '';
  const cafeteria = button.hasAttribute('data-needs-cafeteria') ? noCafeteriaReason() : '';
  return folder || cafeteria || (button.dataset.needsSaved ? unsavedReason(button) : '');
}

/** 버튼을 막거나 푼다. 자기 일을 하는 중(data-busy)이어도 막아 둔다. */
function renderButtonLock(button) {
  const reason = lockReason(button);
  button.disabled = button.hasAttribute('data-busy') || reason !== '';
  button.title = reason;
}

/** 버튼이 자기 일을 하는 동안 막고, 끝나면 푼다 (막을 까닭이 남아 있으면 끝나도 막아 둔다). */
function setButtonBusy(button, busy) {
  button.toggleAttribute('data-busy', busy);
  renderButtonLock(button);
}

// 설정 창이 초안을 만들기 전(메인에서 설정을 받는 중)에는 바뀐 것이 없다.
const settingsChanged = () => state.settingsPage.draft !== null && SETTING_KEYS.some((name) => state.settingsPage.draft[name] !== state.settingsPage.saved[name]);
const curseforgePending = () => $('#curseforge-key').value.trim() !== '' || state.settingsPage.curseforgeClear;
/** 설정 페이지에 저장하지 않은 변경 사항이 있거나 저장하는 중인지. 그동안은 런처를 닫거나 다시 시작할 때 먼저 저장해야 한다. */
const settingsPageUnsaved = () => state.page === 'settings' && (settingsChanged() || curseforgePending() || Boolean(state.settingsPage.saving));

/** 아래 줄의 "저장하지 않은 변경 사항"과 [변경 취소] 버튼. 저장하지 못한 변경 사항도 초안에 남아 있으므로 여기에 보인다. */
function renderSettingsDirty() {
  const dirty = settingsChanged() || curseforgePending();
  $('#settings-dirty').hidden = !dirty;
  $('#settings-revert').disabled = !dirty || Boolean(state.settingsPage.saving);
  reportSettingsDirty();
}

/** 저장하지 않은 변경 사항이 생기거나 없어지면 메인에 알린다. 있는 동안 메인은 업데이트를 설치하려고 스스로 다시 시작하지 않는다. */
function reportSettingsDirty() {
  const dirty = settingsPageUnsaved();

  if (dirty !== state.settingsPage.reportedDirty) {
    state.settingsPage.reportedDirty = dirty;
    api.setSettingsDirty(dirty);
  }
}

/** CurseForge 키 상태: 저장된 키가 있는지, 입력칸에 새 키를 썼는지, 지우기로 표시해 뒀는지 */
function renderCurseforgeState() {
  const hasKey = state.info.settings.hasCurseforgeKey;
  const typed = $('#curseforge-key').value.trim() !== '';
  const { curseforgeClear } = state.settingsPage;
  const chip = $('#curseforge-key-state');

  if (typed) {
    setChip(chip, '저장 전', 'warn');
  } else if (curseforgeClear) {
    setChip(chip, '저장하면 삭제됨', 'warn');
  } else {
    setChip(chip, hasKey ? '저장됨' : '미설정', hasKey ? 'ok' : null);
  }

  const clear = $('#curseforge-clear');
  clear.textContent = curseforgeClear ? '삭제 취소' : '키 삭제';
  clear.disabled = !hasKey && !typed && !curseforgeClear;
}

/** 경로를 고르게 하고 초안에만 넣는다. 저장은 저장 버튼이나 페이지를 닫을 때 한다. */
async function chooseSettingPath(choose, name) {
  try {
    const chosen = await unwrap(choose());

    if (chosen && state.page === 'settings') {
      state.settingsPage.draft[name] = chosen;
      renderSettingsDraft();
    }
  } catch (error) {
    showError(error);
  }
}

/** 설정 페이지의 섹션(없으면 맨 위)이 스크롤 칸 맨 위에 오게 한다. */
function scrollSettingsTo(sectionId, smooth) {
  const scroller = $('#settings-scroll');
  const section = sectionId ? document.getElementById(sectionId) : null;
  const top = section ? section.getBoundingClientRect().top - scroller.getBoundingClientRect().top + scroller.scrollTop : 0;
  // 움직임을 끈 사람에게는 부드럽게 구르지 않고 바로 간다.
  scroller.scrollTo({ top, behavior: smooth && motionMs('--motion-in') > 0 ? 'smooth' : 'auto' });
}

/** 초안을 저장한다. 저장했거나 바꾼 것이 없으면 true, 저장하지 못하면 알리고 false. 저장하는 동안 다시 부르면 같은 작업을 돌려준다. */
function saveSettingsPage() {
  const page = state.settingsPage;

  if (!page.saving) {
    const focused = document.activeElement;

    // 쓰던 칸에서 먼저 나가서, 칸을 떠날 때 초안에 넣는 값(해상도)도 이번 저장에 들어가게 한다 (Esc 로 닫을 때).
    if ($('#page-settings').contains(focused)) {
      focused.blur();
    }

    // 바꾼 것이 없으면 저장하지 않는다. 저장 중으로 잠그지도 않아서 메인에 "저장하지 않은 변경 사항"을 알리지 않는다
    // (깨끗한 페이지를 닫을 때마다 알림이 켜졌다 꺼지면, 업데이트를 곧 설치하려고 세던 3초를 메인이 취소하고 다시 센다).
    if (!settingsChanged() && !curseforgePending()) {
      return Promise.resolve(true);
    }

    page.saving = persistSettingsDraft().finally(() => {
      page.saving = null;
      lockSettingsPage(false);

      // 저장하지 못해 페이지가 그대로 있으면 쓰던 컨트롤로 초점을 되돌린다.
      if (state.page === 'settings' && document.activeElement === document.body) {
        focused.focus({ preventScroll: true });
      }
    });
    lockSettingsPage(true);
  }

  return page.saving;
}

/** 저장하는 동안 설정 컨트롤과 아래 줄 버튼을 잠근다. 그 사이에 고친 것은 저장한 값으로 초안을 다시 맞출 때 사라지기 때문이다. */
function lockSettingsPage(locked) {
  $('#page-settings .settings-body').inert = locked;
  $('#settings-defaults').disabled = locked;
  $('#settings-save').disabled = locked;
  renderSettingsDirty();
}

async function persistSettingsDraft() {
  const page = state.settingsPage;
  const changed = SETTING_KEYS.filter((name) => page.draft[name] !== page.saved[name]);
  const key = $('#curseforge-key').value.trim();
  const clearKey = page.curseforgeClear && !key;

  try {
    if (changed.length > 0) {
      // 바뀐 항목만 보낸다. 메인은 파일에 쓴 뒤에야 값을 바꾸므로, 저장하지 못하면 메인은 saved 그대로이고 초안은 화면에 남는다.
      const settings = await unwrap(api.updateSettings(Object.fromEntries(changed.map((name) => [name, page.draft[name]]))));
      state.info.settings = settings;
      page.saved = pickSettings(settings);
      page.draft = { ...page.saved };
    }

    if (key || clearKey) {
      const settings = await unwrap(api.setCurseforgeKey(key));
      state.info.settings = settings;
      $('#curseforge-key').value = '';
      page.curseforgeClear = false;
      toast(key ? 'CurseForge API 키를 저장했습니다.' : 'CurseForge API 키를 삭제했습니다.', 'success');
    }
  } catch (error) {
    toast(`설정을 저장하지 못했습니다.\n${clampErrorMessage(String(error.message))}`, 'error');
    renderSettingsDraft();
    return false;
  }

  // 런처 창은 메인 프로세스의 알림(settings-saved)을 받아 플레이 방식, 모드 목록, CurseForge 검색을 따라 바꾼다 (settingsSaved).
  renderSettingsDraft();
  refreshState().catch(showError);
  return true;
}

/** CurseForge 키가 바뀌었으면 CurseForge 검색을 다시 한다. 모드 찾기 화면이 떠 있으면 바로, 아니면 다음에 열 때. */
function curseforgeKeyChanged() {
  if (state.browse.source !== 'curseforge') {
    return;
  }

  if ($('#view-browse').classList.contains('active')) {
    searchMods(true);
  } else {
    state.browse.started = false;
  }
}

/* ── 패치노트 ──────────────────────────────────── */

async function loadPatchNotes() {
  try {
    state.patchNotes = await unwrap(api.getPatchNotes());
  } catch {
    state.patchNotes = null;
  }

  renderPatchNotes();
}

/** 홈 카드에는 가장 최근 버전 하나를, 패치노트 페이지에는 모든 버전을 최신순으로 보여 준다. */
function renderPatchNotes() {
  const notes = state.patchNotes;

  if (!notes || notes.length === 0) {
    const message = notes ? '아직 패치노트가 없습니다.' : '패치노트를 불러오지 못했습니다.';
    $('#home-patchnote-body').replaceChildren(el('div', { className: 'muted', text: message }));
    $('#patchnotes-list').replaceChildren(el('div', { className: 'empty', text: message }));
    return;
  }

  $('#home-patchnote-body').replaceChildren(patchNoteNode(notes[0]));
  $('#patchnotes-list').replaceChildren(...notes.map(patchNoteNode));
}

/** 패치노트 한 버전. 중요한 줄은 굵게 쓴다. 글자는 모두 textContent 로 넣는다 (el). */
function patchNoteNode(note) {
  return el('article', { className: 'patchnote' }, [
    el('div', { className: 'patchnote-head' }, [
      el('h3', { className: 'patchnote-title', text: `Cafeteria ${note.version}` }),
      el('span', { className: 'patchnote-date muted', text: formatPatchDate(note.date) }),
    ]),
    ...note.sections.map((section) =>
      el('section', { className: 'patchnote-section' }, [
        el('h4', { text: section.title }),
        el(
          'ul',
          {},
          section.items.map((item) => el('li', {}, [el(item.important ? 'strong' : 'span', { text: item.text })])),
        ),
      ]),
    ),
  ]);
}

/** '2026-12-04' → '2026년 12월 4일' */
function formatPatchDate(date) {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(String(date));
  return match ? `${match[1]}년 ${Number(match[2])}월 ${Number(match[3])}일` : String(date);
}

/* ── 스킨 ──────────────────────────────────────── */

/** 미리보기에서 스킨 1픽셀의 화면 크기(px). 큰 미리보기는 팔(4·3)과 몸(8)의 폭이 정수 px 이 되게 둔다. */
const SKIN_PREVIEW_SCALE = 7;
const SKIN_CARD_SCALE = 3.4;
const SKIN_ADD_SCALE = 4.8;

/**
 * 스킨 탭을 열 때: 계정의 지금 스킨과 등록한 스킨을 받는다. 로그인했으면 메인이 프로필을 새로 받는다.
 * 고르던 스킨·모델·망토가 있으면 그대로 두고, 없으면 계정의 지금 모습을 따라간다.
 */
async function loadSkins() {
  const before = state.skins.data;
  state.skins.loadFailed = false;

  if (!state.skins.data) {
    renderSkins();
  }

  try {
    if (await updateSkins(() => api.getSkins())) {
      if (skinPicked(before)) {
        keepSkinPreview();
      } else {
        resetSkinPreview();
      }

      renderSkins();

      // 공식 Minecraft 런처에 등록해 둔 스킨을 이번에 가져왔으면 알린다 (메인이 스킨 탭을 열 때마다 확인한다).
      if (state.skins.data.imported > 0) {
        toast(`공식 Minecraft 런처에 등록한 스킨 ${state.skins.data.imported}개를 가져왔습니다.`, 'success');
      }
    }
  } catch (error) {
    showError(error);

    // 보여 줄 상태가 하나도 없으면 "불러오는 중"에 멈춰 있지 않게, 받지 못했다고 알리고 다시 시도할 수 있게 한다.
    if (!state.skins.data) {
      state.skins.loadFailed = true;
      renderSkins();
    }
  }
}

/**
 * 쓰는 계정이 달라졌으면(로그인, 전환, 로그아웃, 만료) 고르던 것과 앞 계정의 상태를 버리고 스킨 탭을 새로 받는다
 * (떠 있을 때만. 아니면 다음에 열 때 받는다). 앞 계정 때 보낸 요청의 답도 버린다.
 */
function followAccount() {
  const { loggedIn, id } = state.info.account;
  const account = loggedIn ? id : null;

  if (account === state.skins.account) {
    return;
  }

  state.skins.account = account;
  state.skins.requestId += 1;
  state.skins.data = null;
  resetSkinPreview();

  if ($('#view-skins').classList.contains('active')) {
    loadSkins();
  }
}

/** 스킨 상태를 돌려주는 요청을 보내고 그 결과로 바꾼다. 그 사이에 더 나중 요청을 보냈으면 이 결과는 버린다(false). */
async function updateSkins(call) {
  const requestId = ++state.skins.requestId;
  const data = await unwrap(call());

  if (requestId !== state.skins.requestId) {
    return false;
  }

  state.skins.data = data;
  return true;
}

const activeCapeId = (data = state.skins.data) => {
  const cape = data ? data.capes.find((item) => item.active) : null;
  return cape ? cape.id : null;
};

/** 큰 미리보기를 계정의 지금 모습(스킨·모델·망토)으로 되돌린다. 지금 스킨이 등록한 스킨이면 그 카드를 고른 것으로 본다. */
function resetSkinPreview() {
  const current = state.skins.data ? state.skins.data.current : null;
  state.skins.preview = current ? current.libraryId || 'current' : null;
  state.skins.variant = current ? current.variant : 'classic';
  state.skins.cape = activeCapeId();
}

/** 등록·삭제 뒤: 미리 보던 스킨과 고른 망토가 아직 있으면 그대로 두고, 없어졌으면 계정의 지금 모습으로 돌아간다. */
function keepSkinPreview() {
  const { data, preview, cape } = state.skins;
  const previewExists = preview === 'current' ? Boolean(data.current) : data.library.some((entry) => entry.id === preview && entry.texture);

  if (!previewExists) {
    resetSkinPreview();
  } else if (cape && !data.capes.some((item) => item.id === cape)) {
    state.skins.cape = activeCapeId();
  }
}

function renderSkins() {
  const { data } = state.skins;
  const error = $('#skins-error');
  $('#skins-login-notice').hidden = !data || data.loggedIn;
  error.hidden = !(data && data.profileError);
  error.textContent = data && data.profileError ? `계정의 지금 스킨을 받아 오지 못했습니다.\n${data.profileError.message}` : '';
  renderSkinLibrary();
  renderSkinPanel();
}

/** 왼쪽 목록: 첫 칸은 "새 스킨 추가", 로그인했고 지금 스킨이 등록한 스킨에 없으면 "현재 스킨" 카드, 그다음 등록한 스킨(최신순). */
function renderSkinLibrary() {
  const { data } = state.skins;

  for (const viewer of state.skins.cardViewers) {
    viewer.destroy();
  }

  state.skins.cardViewers = [];
  const add = el('button', { className: 'skin-add-card', attrs: { type: 'button' }, on: { click: chooseSkinToAdd } }, [
    el('span', { className: 'skin-add-plus', text: '+', attrs: { 'aria-hidden': 'true' } }),
    el('span', { text: '새 스킨 추가' }),
    el('span', { className: 'muted skin-add-hint', text: 'PNG (64×64, 64×32)' }),
  ]);
  // 적용하는 동안에는 등록·삭제를 막는다 (그 결과가 적용 결과를 앞지르지 않게).
  add.disabled = state.skins.applying;
  const cards = [add];

  if (!data) {
    const placeholder = state.skins.loadFailed
      ? el('div', { className: 'empty skins-load-failed' }, [
          el('span', { text: '스킨을 불러오지 못했습니다.' }),
          el('button', { className: 'button', text: '다시 시도', attrs: { type: 'button' }, on: { click: () => loadSkins() } }),
        ])
      : el('div', { className: 'empty', text: '스킨을 불러오는 중...' });
    $('#skins-library').replaceChildren(...cards, placeholder);
    return;
  }

  if (data.loggedIn && data.current && !data.current.libraryId) {
    cards.push(skinCard({ id: 'current', name: '현재 스킨', variant: data.current.variant, texture: data.current.texture, current: true }, false));
  }

  for (const entry of data.library) {
    cards.push(skinCard(entry, true));
  }

  $('#skins-library').replaceChildren(...cards);
}

/** 스킨 카드: 작은 미리보기(돌릴 수 없음)와 이름, 사용·지우기. 그림을 읽지 못한 스킨은 미리 보거나 쓸 수 없고 지우기만 된다. */
function skinCard(entry, removable) {
  const { data, preview } = state.skins;
  const box = el('span', { className: 'skin-card-preview' });

  if (entry.texture) {
    const viewer = new SkinViewer(box, { scale: SKIN_CARD_SCALE });
    viewer.setSkin(entry.texture, entry.variant);
    state.skins.cardViewers.push(viewer);
  } else {
    box.textContent = '그림을 읽지 못했습니다';
  }

  const main = el(
    'button',
    {
      className: 'skin-card-main',
      attrs: { type: 'button', title: entry.texture ? '눌러서 미리 보기' : '그림을 읽지 못해 미리 볼 수 없습니다' },
      on: { click: () => previewSkinEntry(entry) },
    },
    [
      box,
      el('span', { className: 'skin-card-name-row' }, [
        el('span', { className: 'skin-card-name', text: entry.name }),
        entry.current ? el('span', { className: 'chip ok', text: '적용됨' }) : null,
      ]),
    ],
  );
  main.disabled = !entry.texture;

  const use = el('button', {
    className: 'button skin-use',
    text: '사용',
    attrs: { type: 'button' },
    on: { click: () => applySkinChoice({ skin: entry.id, variant: entry.variant, cape: activeCapeId() }) },
  });
  use.disabled = !data.loggedIn || entry.current || !entry.texture || state.skins.applying;

  if (!data.loggedIn) {
    use.title = '로그인하면 쓸 수 있습니다';
  } else if (entry.current) {
    use.title = '지금 쓰고 있는 스킨입니다';
  }

  const actions = [use];

  if (removable) {
    const remove = el('button', {
      className: 'button danger skin-delete',
      text: '삭제',
      attrs: { type: 'button', title: '등록한 스킨에서 삭제합니다 (계정에 적용된 스킨은 그대로)' },
      on: { click: () => removeSkinEntry(entry) },
    });
    remove.disabled = state.skins.applying;
    actions.push(remove);
  }

  return el('div', { className: preview === entry.id ? 'skin-card selected' : 'skin-card', attrs: { 'data-id': entry.id } }, [
    main,
    el('div', { className: 'skin-card-actions' }, actions),
  ]);
}

/** 카드를 누르면 큰 미리보기에 그 스킨과 모델을 띄운다 (망토는 고른 그대로). */
function previewSkinEntry(entry) {
  if (!entry.texture) {
    return;
  }

  state.skins.preview = entry.id;
  state.skins.variant = entry.variant;

  for (const card of document.querySelectorAll('#skins-library .skin-card')) {
    card.classList.toggle('selected', card.dataset.id === entry.id);
  }

  renderSkinPanel();
}

/** 큰 미리보기에 띄운 스킨의 이름과 텍스처. 띄운 것이 없으면 null. */
function previewedSkin() {
  const { data, preview } = state.skins;

  if (!data || !preview) {
    return null;
  }

  if (preview === 'current') {
    return data.current ? { name: '지금 쓰는 스킨', texture: data.current.texture } : null;
  }

  const entry = data.library.find((item) => item.id === preview);
  return entry ? { name: entry.name, texture: entry.texture } : null;
}

/** 미리 보는 스킨·모델·망토 가운데 계정의 지금 모습(data)과 다른 것이 있는지. */
function skinPicked(data) {
  const { preview, variant, cape } = state.skins;

  if (!data || !preview) {
    return false;
  }

  const { current } = data;
  return preview !== (current ? current.libraryId || 'current' : null) || variant !== (current ? current.variant : null) || cape !== activeCapeId(data);
}

/** 적용할 것이 있는지: 로그인했고, 계정의 지금 모습과 다른 것을 골랐으면 true. */
function skinChanged() {
  const { data } = state.skins;
  return Boolean(data && data.loggedIn) && skinPicked(data);
}

/** 오른쪽 칸: 큰 미리보기(끌어서 돌리기), 모델, 망토(로그인했을 때), 적용 */
function renderSkinPanel() {
  const { data, variant, cape, applying } = state.skins;
  const shown = previewedSkin();

  if (!state.skins.viewer) {
    state.skins.viewer = new SkinViewer($('#skins-preview'), { scale: SKIN_PREVIEW_SCALE, interactive: true });
  }

  const capeEntry = data && data.loggedIn && cape ? data.capes.find((item) => item.id === cape) : null;
  state.skins.viewer.setSkin(shown ? shown.texture : null, variant);
  state.skins.viewer.setCape(capeEntry ? capeEntry.texture : null);
  $('#skins-preview-name').textContent = shown ? shown.name : '';

  const empty = $('#skins-preview-empty');
  empty.hidden = Boolean(shown && shown.texture);

  if (!data) {
    empty.textContent = state.skins.loadFailed ? '스킨을 불러오지 못했습니다.' : '불러오는 중...';
  } else if (shown) {
    empty.textContent = '그림을 받지 못해 미리 볼 수 없습니다.';
  } else {
    empty.textContent = data.loggedIn
      ? '왼쪽에서 스킨을 누르면 여기에서 돌려 볼 수 있습니다.'
      : '왼쪽에서 스킨을 누르면 여기에서 돌려 볼 수 있습니다.\n로그인하면 지금 쓰는 스킨이 먼저 보입니다.';
  }

  for (const button of document.querySelectorAll('#skins-variant [data-variant]')) {
    const active = button.dataset.variant === variant;
    button.classList.toggle('active', active);
    button.setAttribute('aria-pressed', String(active));
    button.disabled = !shown;
  }

  const loggedIn = Boolean(data && data.loggedIn);
  $('#skins-capes-field').hidden = !loggedIn;

  if (loggedIn) {
    renderCapeOptions();
  }

  const apply = $('#skins-apply');
  apply.disabled = applying || !skinChanged();
  apply.textContent = applying ? '적용하는 중...' : '적용';
  apply.title = loggedIn ? '' : '로그인하면 적용할 수 있습니다';
}

/** 망토 고르기: "없음"과 계정의 망토. 그림을 받지 못한 망토도 이름으로 고를 수 있다. */
function renderCapeOptions() {
  const { data, cape } = state.skins;
  const option = (id, name, texture) => {
    const swatch = el('span', { className: id ? 'skin-cape-swatch' : 'skin-cape-swatch none' });

    if (texture && SkinViewer.PNG_DATA_URL.test(texture)) {
      swatch.style.backgroundImage = `url("${texture}")`;
    }

    const button = el(
      'button',
      {
        className: cape === id ? 'skin-cape active' : 'skin-cape',
        attrs: { type: 'button', title: name, 'aria-pressed': String(cape === id) },
        on: {
          click: () => {
            state.skins.cape = id;
            renderSkinPanel();
          },
        },
      },
      [swatch, el('span', { className: 'skin-cape-name', text: name })],
    );
    return button;
  };

  $('#skins-capes').replaceChildren(option(null, '없음', null), ...data.capes.map((item) => option(item.id, item.alias || '망토', item.texture)));
}

/** 적용 버튼: 미리 보는 스킨(계정의 지금 스킨이면 'current')을 고른 모델·망토로 계정에 적용한다. */
function applyPreviewedSkin() {
  const { data, preview, variant, cape } = state.skins;
  const currentId = data.current ? data.current.libraryId || 'current' : null;
  applySkinChoice({ skin: preview === currentId ? 'current' : preview, variant, cape });
}

async function applySkinChoice(options) {
  if (state.skins.applying) {
    return;
  }

  state.skins.applying = true;
  renderSkinPanel();

  // 적용이 끝날 때까지 사용·지우기·새 스킨 추가를 막는다. 끝나면 renderSkins 가 다시 그린다.
  for (const button of document.querySelectorAll('#skins-library .skin-use, #skins-library .skin-delete, #skins-library .skin-add-card')) {
    button.disabled = true;
  }

  try {
    // 그 사이에 스킨 탭을 다시 열어 새 상태를 받았으면 그 상태를 그대로 둔다. 적용은 됐으므로 알린다.
    if (await updateSkins(() => api.applySkin(options))) {
      resetSkinPreview();
    }

    toast('스킨을 적용했습니다. 게임 안과 다른 사람에게는 조금 늦게 바뀔 수 있습니다.', 'success');
  } catch (error) {
    showError(error);
  } finally {
    state.skins.applying = false;
    renderSkins();
  }
}

async function removeSkinEntry(entry) {
  if (state.skins.applying || !window.confirm(`‘${entry.name}’ 스킨을 삭제할까요?\n계정에 적용된 스킨은 바뀌지 않습니다.`)) {
    return;
  }

  try {
    if (await updateSkins(() => api.removeSkin(entry.id))) {
      keepSkinPreview();
      renderSkins();
    }
  } catch (error) {
    showError(error);
  }
}

/** 64×64 스킨에서 팔 바깥쪽 두 줄(오른팔 (54,20)~(55,31), 왼팔 (46,52)~(47,63))이 모두 투명하면 슬림으로 짐작한다. */
async function guessSkinVariant(texture) {
  try {
    const image = new Image();
    image.src = texture;
    await image.decode();

    if (image.naturalWidth !== 64 || image.naturalHeight !== 64) {
      return 'classic';
    }

    const canvas = document.createElement('canvas');
    canvas.width = 64;
    canvas.height = 64;
    const context = canvas.getContext('2d');
    context.drawImage(image, 0, 0);
    const { data } = context.getImageData(0, 0, 64, 64);
    const transparent = (left, top, right, bottom) => {
      for (let y = top; y <= bottom; y++) {
        for (let x = left; x <= right; x++) {
          if (data[(y * 64 + x) * 4 + 3] !== 0) {
            return false;
          }
        }
      }

      return true;
    };

    return transparent(54, 20, 55, 31) && transparent(46, 52, 47, 63) ? 'slim' : 'classic';
  } catch {
    return 'classic';
  }
}

function setSkinAddVariant(variant) {
  state.skins.addVariant = variant;

  for (const button of document.querySelectorAll('#skin-add-variant [data-variant]')) {
    button.classList.toggle('active', button.dataset.variant === variant);
    button.setAttribute('aria-pressed', String(button.dataset.variant === variant));
  }

  if (state.skins.addViewer) {
    state.skins.addViewer.setVariant(variant);
  }
}

/** 새 스킨 추가: 파일을 고르게 하고, 미리보기·이름·모델을 확인하는 창을 띄운다. 고른 파일은 메인이 보류해 둔다. */
async function chooseSkinToAdd() {
  if (state.skins.applying) {
    return;
  }

  let picked;

  try {
    picked = await unwrap(api.chooseSkinFile());
  } catch (error) {
    showError(error);
    return;
  }

  if (!picked) {
    return;
  }

  $('#skin-add-name').value = picked.name;
  setSkinAddVariant(await guessSkinVariant(picked.texture));

  // 창이 이미 떠 있는데 다시 골랐으면(빠른 두 번 누르기) 앞의 미리보기를 지우고 새 파일로 바꾼다.
  if (state.skins.addViewer) {
    state.skins.addViewer.destroy();
  }

  state.skins.addViewer = new SkinViewer($('#skin-add-preview'), { scale: SKIN_ADD_SCALE, interactive: true });
  state.skins.addViewer.setSkin(picked.texture, state.skins.addVariant);

  if (!$('#skin-add-dialog').open) {
    $('#skin-add-dialog').showModal();
  }
}

function bindSkinAddEvents() {
  const dialog = $('#skin-add-dialog');

  for (const button of document.querySelectorAll('#skin-add-variant [data-variant]')) {
    button.addEventListener('click', () => setSkinAddVariant(button.dataset.variant));
  }

  $('#skin-add-cancel').addEventListener('click', () => dialog.close());
  dialog.addEventListener('cancel', (event) => {
    if (dialog.classList.contains('busy')) {
      event.preventDefault();
    }
  });
  // 미리보기는 창이 다 흐려진 뒤에 치운다.
  dialog.addEventListener('close', () =>
    afterDialogClosed(dialog, () => {
      if (state.skins.addViewer) {
        state.skins.addViewer.destroy();
        state.skins.addViewer = null;
      }
    }),
  );
  $('#skin-add-form').addEventListener('submit', async (event) => {
    event.preventDefault();
    const confirm = $('#skin-add-confirm');
    const name = $('#skin-add-name').value;
    setDialogBusy(dialog, true);
    confirm.textContent = '추가하는 중...';

    try {
      if (await updateSkins(() => api.addSkin(name, state.skins.addVariant))) {
        keepSkinPreview();
        renderSkins();
      }

      dialog.close();
    } catch (error) {
      // 알림은 창 뒤에 깔리므로 창을 닫고 보여 준다.
      dialog.close();
      showError(error);
    } finally {
      setDialogBusy(dialog, false);
      confirm.textContent = '추가';
    }
  });
}

/* ── 이벤트 연결 ───────────────────────────────── */

function bindEvents() {
  $('#window-minimize').addEventListener('click', () => api.minimize());
  $('#window-close').addEventListener('click', () => closeLauncher());

  for (const button of document.querySelectorAll('.nav-item')) {
    button.addEventListener('click', () => showView(button.dataset.view));
  }

  // 알약: 스크린샷·패치노트·설정 창을 연다. 이미 열려 있으면 그 창을 앞으로 가져온다. 열린 창의 칸은 눌린 모습이다.
  for (const button of document.querySelectorAll('#footer-pill [data-page]')) {
    button.addEventListener('click', () => openPage(button.dataset.page));
  }

  api.onPageWindows((pages) => {
    for (const button of document.querySelectorAll('#footer-pill [data-page]')) {
      button.setAttribute('aria-pressed', String(pages.includes(button.dataset.page)));
    }
  });
  api.onSettingsSaved(settingsSaved);
  // 설정 창에서 설치 복구, 프로필 제거 등을 하고 돌아오면 설치 상태를 다시 받는다. 내 모드를 보고 있었으면 그사이 폴더에 넣거나 지운 모드도 목록에 맞춘다.
  window.addEventListener('focus', () => {
    refreshState().catch(() => {});

    if ($('#view-mods').classList.contains('active')) {
      refreshMods({ quiet: true });
    }
  });
  // 프로필이 바뀌면(만들기·이름·로더·Java·고르기·지우기·설정 가져오기·플레이) 홈, 프로필 탭, 내 모드·모드 찾기를 다시 그린다 (renderState).
  api.onProfilesChanged(() => refreshState().catch(showError));
  bindPopupMenu();
  bindProfileScreens();

  $('#home-patchnote-all').addEventListener('click', () => openPage('patchnotes'));
  $('#play-button').addEventListener('click', play);

  for (const button of document.querySelectorAll('[data-login]')) {
    button.addEventListener('click', login);
  }

  $('#account-switch').addEventListener('click', openAccountMenu);
  // 더블 클릭의 둘째 클릭은 받지 않는다. 그사이 선택된 다른 계정까지 로그아웃한다.
  $('#account-logout').addEventListener('click', (event) => {
    if (event.detail < 2) {
      logout();
    }
  });

  api.onGameState((game) => {
    if (!state.info) {
      return;
    }

    state.info.game = { running: game.running };
    renderState();

    if (!game.running && game.exitCode !== 0 && game.exitCode !== null) {
      // 로그 폴더 열기와 설치 복구는 고른 프로필에 일한다. 게임을 켠 뒤 다른 프로필을 골랐으면 버튼을 두지 않고 어느 프로필인지 적는다.
      const { profile, profiles } = state.info;
      const owner = profiles.find((candidate) => candidate.id === game.profileId);
      const selected = Boolean(profile) && profile.id === game.profileId;
      const actions = [
        { label: '로그 폴더 열기', run: () => unwrap(api.openLogsFolder()).catch(showError) },
        { label: '설치 복구', run: repairInstall },
      ];
      const modded = Boolean(owner) && owner.loader === 'fabric';
      const modsHint = modded ? '\n모드끼리 충돌했을 수 있습니다. ‘내 모드’에서 모드를 꺼 보세요.' : '';

      if (modded) {
        actions.push({ label: '성능 모드 끄기', run: turnOffPerformanceMods });
      }

      setNotice(
        `${selected || !owner ? '' : `‘${owner.name}’ 프로필의 `}게임이 오류로 종료됐습니다 (코드 ${game.exitCode}). 로그 폴더에서 latest.log 와 launcher-stderr.log 를 확인해 주세요.${modsHint}`,
        'error',
        selected ? actions : [],
      );
    }
  });

  api.onProgress(showProgress);
  api.onUpdateState(renderUpdate);
  api.onAccount((account) => {
    // 첫 상태를 받기 전이면 곧 올 그 상태에 들어 있다.
    if (state.info) {
      state.info.account = account;
      renderState();
    }
  });
  api.onPerformanceMods(showPerformanceMods);
  api.onModsUpdated(() => {
    if ($('#view-mods').classList.contains('active')) {
      refreshMods();
    }
  });
  $('#update-action').addEventListener('click', runUpdateAction);

  // 내 모드
  api.onModUpdates((updates) => {
    state.modUpdates = updates;
    renderModUpdates();

    if ($('#view-mods').classList.contains('active')) {
      refreshMods();
    }
  });
  $('#mods-check-updates').addEventListener('click', checkModUpdates);
  $('#mods-update-all').addEventListener('click', updateAllMods);
  $('#mods-add').addEventListener('click', () => addMods(api.addModFiles()));
  $('#mods-query').addEventListener('input', () => {
    state.mods.query = $('#mods-query').value;
    renderMods();
  });

  for (const segment of document.querySelectorAll('#mods-filter .segment')) {
    segment.addEventListener('click', () => {
      setModsFilter(segment.dataset.filter);
      renderMods();
    });
  }

  for (const [id, enabled] of [['#mods-disable-visible', false], ['#mods-enable-visible', true]]) {
    $(id).addEventListener('click', () => setModsEnabled(visibleToSwitch(enabled).map((mod) => mod.fileName), enabled, { undoable: true }));
  }

  $('#home-cafeteria-on').addEventListener('click', enableCafeteria);
  // Ctrl+F: 내 모드·모드 찾기의 검색칸으로. 한글 입력 상태에서도 되게 글자가 아니라 자판의 자리로 본다.
  document.addEventListener('keydown', (event) => {
    const field = document.querySelector('.view.active input[type="search"]');

    if (event.ctrlKey && event.code === 'KeyF' && field && field.offsetParent && !document.querySelector('dialog[open]')) {
      event.preventDefault();
      field.focus();
      field.select();
    }
  });
  const modpack = bindProfileEvents();
  $('#mods-menu').addEventListener('click', (event) => openModsMenu(event.currentTarget, modpack));

  const modsView = $('#view-mods');
  const overlay = $('#drop-overlay');
  let dragDepth = 0;
  const hasFiles = (event) => Array.from(event.dataTransfer.types).includes('Files');

  modsView.addEventListener('dragenter', (event) => {
    if (hasFiles(event)) {
      dragDepth += 1;
      overlay.hidden = false;
    }
  });
  modsView.addEventListener('dragleave', () => {
    dragDepth = Math.max(0, dragDepth - 1);
    overlay.hidden = dragDepth === 0;
  });
  modsView.addEventListener('drop', (event) => {
    dragDepth = 0;
    overlay.hidden = true;
    const files = Array.from(event.dataTransfer.files);
    // 프로필 파일은 모드로 넣지 않고 가져오기로 보낸다. 나머지(jar)는 모드로 추가한다.
    const profiles = files.filter((file) => PROFILE_FILE_PATTERN.test(file.name));
    const others = files.filter((file) => !PROFILE_FILE_PATTERN.test(file.name));

    if (others.length > 0) {
      addMods(api.addDroppedFiles(others));
    }

    if (profiles.length > 1) {
      toast('모드팩은 한 번에 하나만 가져올 수 있습니다.', 'error');
    } else if (profiles.length === 1) {
      modpack.drop(profiles[0]);
    }
  });

  // 모드 찾기
  for (const segment of document.querySelectorAll('.segment[data-source]')) {
    segment.addEventListener('click', () => {
      state.browse.source = segment.dataset.source;

      for (const other of document.querySelectorAll('.segment[data-source]')) {
        other.classList.toggle('active', other === segment);
      }

      searchMods(true);
    });
  }

  $('#browse-form').addEventListener('submit', (event) => {
    event.preventDefault();
    state.browse.query = $('#browse-query').value.trim();
    searchMods(true);
  });
  $('#browse-more').addEventListener('click', () => {
    state.browse.page += 1;
    searchMods(false);
  });

  // 스킨
  $('#skins-apply').addEventListener('click', applyPreviewedSkin);

  for (const button of document.querySelectorAll('#skins-variant [data-variant]')) {
    button.addEventListener('click', () => {
      state.skins.variant = button.dataset.variant;
      renderSkinPanel();
    });
  }

  bindSkinAddEvents();
  bindCommonEvents();
  watchToasts();
  watchTabMarker();
}

/** 고른 프로필의 설치를 복구하고, 누른 버튼에 진행률을 적는다 (설정 창의 관리, 홈의 게임 오류 안내). */
async function repairInstall(button) {
  const label = button.textContent;
  setButtonBusy(button, true);
  button.textContent = '복구 중...';
  state.repairButton = button;

  try {
    await unwrap(api.repair());
    toast('설치를 복구했습니다.', 'success');
  } catch (error) {
    showError(error);
  } finally {
    state.repairButton = null;
    setButtonBusy(button, false);
    button.textContent = label;
    refreshState().catch(showError);
  }
}

/** 설치·다운로드 진행 상황을 그 일을 시작한 버튼과 문구에 쓴다. 런처 창과 설정 창(설치 복구)이 받는다. */
function showProgress(progress) {
  if (progress.scope === 'play') {
    // 플레이의 답보다 늦게 닿은 것은 버린다. 알림과 답은 보낸 차례대로 닿는다는 보장이 없어서, 쓰면 결과 문구를 덮는다.
    if (state.playing) {
      $('#play-message').textContent = [progress.message, remainingText(progress.remainingSeconds)].filter(Boolean).join(' · ');
      setPlayProgress(progress.fraction);
    }
  } else if (progress.scope === 'repair') {
    if (state.repairButton) {
      state.repairButton.textContent = `복구 중... ${Math.round(progress.fraction * 100)}%`;
    }
  } else if (progress.scope === 'update-all') {
    $('#mods-update-all').textContent = progress.message;
  } else if (progress.scope === 'optifine') {
    $('#profile-optifine-message').textContent = progress.message;
  } else if (progress.scope === 'settings-import') {
    // 안내 문구에는 모드 이름이 들어 있을 수 있다. textContent 로만 넣는다.
    $('#settings-import-progress').textContent = progress.message;
  } else if (progress.scope === 'profile') {
    // 안내 문구에는 프로필에 적힌 모드 이름이 들어 있다. textContent 로만 넣는다.
    $('#profile-import-progress-text').textContent = progress.message;
    $('#profile-import-progress-fill').style.width = `${Math.round(Math.min(1, Math.max(0, progress.fraction)) * 100)}%`;
  } else if (state.installButtons.has(progress.scope)) {
    state.installButtons.get(progress.scope).textContent = `${Math.round(progress.fraction * 100)}%`;
  }
}

/** 런처 창과 페이지 창 모두: 파일 끌어 놓기 막기, 바깥 링크. */
function bindCommonEvents() {
  // 파일을 창에 떨어뜨렸을 때 브라우저가 그 파일을 열어 버리지 않게 한다.
  document.addEventListener('dragover', (event) => event.preventDefault());
  document.addEventListener('drop', (event) => event.preventDefault());

  document.addEventListener('click', (event) => {
    const link = event.target.closest('[data-external]');

    if (link) {
      event.preventDefault();
      unwrap(api.openExternal(link.dataset.external)).catch(showError);
    }
  });
}

/** 설정 창의 컨트롤. */
function bindSettingsEvents() {
  $('#setting-check-update').addEventListener('click', () => unwrap(api.checkForUpdates()).then(renderUpdate).catch(showError));

  // 설정 가져오기
  $('#import-rescan').addEventListener('click', loadImportSources);
  $('#import-choose').addEventListener('click', chooseImportFolder);

  // 설정: 컨트롤은 초안만 바꾼다. 저장은 저장 버튼, X, Esc, 창을 닫을 때 한 번에 한다.
  /** 초안의 한 항목을 바꾸고 "저장하지 않은 변경 사항" 표시를 고친다. */
  const setDraft = (name, value) => {
    state.settingsPage.draft[name] = value;
    renderSettingsDirty();
  };
  /** 초안의 경로 항목을 비워 자동으로 되돌린다. */
  const resetDraftPath = (name) => {
    state.settingsPage.draft[name] = '';
    renderSettingsDraft();
  };

  for (const button of document.querySelectorAll('#setting-launch-mode [data-launch-mode]')) {
    button.addEventListener('click', () => {
      state.settingsPage.draft.launchMode = button.dataset.launchMode;
      renderSettingsDraft();
    });
  }

  $('#setting-memory').addEventListener('input', (event) => {
    setDraft('memoryGb', Number(event.target.value));
    renderMemory();
  });
  $('#setting-resolution-enabled').addEventListener('change', (event) => {
    setDraft('resolutionEnabled', event.target.checked);
    $('#setting-resolution-width').disabled = !event.target.checked;
    $('#setting-resolution-height').disabled = !event.target.checked;
  });

  for (const [selector, name] of [['#setting-resolution-width', 'resolutionWidth'], ['#setting-resolution-height', 'resolutionHeight']]) {
    const input = $(selector);
    // 쓰는 동안에는 범위 안의 값만 초안에 넣는다 (1920 을 지우다 보이는 192 가 640 으로 맞춰져 들어가지 않게).
    input.addEventListener('input', () => {
      const value = Number(input.value);

      if (input.value.trim() !== '' && value >= Number(input.min) && value <= Number(input.max)) {
        setDraft(name, Math.round(value));
      }
    });
    // 칸을 떠나면 범위 밖 값은 범위 안으로 맞춰 넣고, 칸에는 초안의 값을 보여 준다. 숫자가 아니면 초안을 그대로 둔다.
    input.addEventListener('change', () => {
      const value = Number(input.value);

      if (input.value.trim() !== '' && Number.isFinite(value)) {
        setDraft(name, Math.min(Number(input.max), Math.max(Number(input.min), Math.round(value))));
      }

      input.value = String(state.settingsPage.draft[name]);
    });
  }

  $('#setting-jvm-args').addEventListener('input', (event) => setDraft('jvmArgs', event.target.value));
  $('#setting-close').addEventListener('change', (event) => setDraft('closeOnLaunch', event.target.checked));
  $('#setting-auto-update').addEventListener('change', (event) => setDraft('autoUpdate', event.target.checked));
  $('#setting-mod-update-check').addEventListener('change', (event) => setDraft('modUpdateCheck', event.target.checked));

  // 폴더: 누르는 즉시 연다 (초안과 상관없음). 프로필은 id 로만 가리키고, 열 폴더는 메인이 정한다.
  $('#setting-open-launcher-folder').addEventListener('click', () => unwrap(api.openLauncherFolder()).catch(showError));
  $('#setting-open-profile-folder').addEventListener('click', () => unwrap(api.openProfileFolder(state.info.profile.id)).catch(showError));
  $('#setting-open-logs').addEventListener('click', () => unwrap(api.openLogsFolder()).catch(showError));

  for (const button of document.querySelectorAll('.settings-toc [data-section]')) {
    button.addEventListener('click', () => scrollSettingsTo(button.dataset.section, true));
  }

  $('#settings-save').addEventListener('click', () => closePage());
  $('#settings-revert').addEventListener('click', () => {
    const page = state.settingsPage;
    page.draft = { ...page.saved };
    page.curseforgeClear = false;
    $('#curseforge-key').value = '';
    renderSettingsDraft();
  });
  // 기본값은 초안에만 채운다. CurseForge 키는 고치던 그대로 둔다 (입력칸에 쓴 키도).
  $('#settings-defaults').addEventListener('click', async () => {
    try {
      const defaults = await unwrap(api.getSettingsDefaults());
      const page = state.settingsPage;

      if (state.page === 'settings' && !page.saving) {
        page.draft = pickSettings(defaults);
        renderSettingsDraft();
      }
    } catch (error) {
      showError(error);
    }
  });

  // Cafeteria 설정 공유. 하나가 끝날 때까지 두 버튼을 모두 잠근다 (가져오기가 두 번 겹치면 두 번째가 bak 을 덮어쓴다).
  const clientSettingsButtons = [$('#client-settings-export'), $('#client-settings-import')];
  const shareClientSettings = async (call, successMessage) => {
    for (const button of clientSettingsButtons) {
      setButtonBusy(button, true);
    }

    try {
      const result = await unwrap(call());

      // 대화상자를 취소하면 null 이 온다. 그때는 아무것도 띄우지 않는다.
      if (result) {
        toast(successMessage(result), 'success');
      }
    } catch (error) {
      showError(error);
    } finally {
      for (const button of clientSettingsButtons) {
        setButtonBusy(button, false);
      }
    }
  };

  $('#client-settings-export').addEventListener('click', () =>
    shareClientSettings(api.exportClientSettings, (result) => `Cafeteria 설정을 내보냈습니다. (모듈 ${result.modules}개)`),
  );
  // 가져오기는 그 프로필의 설정 파일을 바꾸므로, 끝나면(가져왔든 실패했든) 매크로 안내를 다시 확인한다. 가져오는 도중의 확인
  // (물음 창이 닫히며 오는 focus)은 메인이 파일을 쓰기 전의 내용을 읽을 수 있다. shareClientSettings 는 거절하지 않는다.
  $('#client-settings-import').addEventListener('click', () =>
    shareClientSettings(api.importClientSettings, () => 'Cafeteria 설정을 가져왔습니다. 다음에 게임을 켜면 적용됩니다.').finally(() =>
      checkSettingsMacros(),
    ),
  );

  $('#setting-repair').addEventListener('click', (event) => repairInstall(event.currentTarget));

  $('#setting-remove-profile').addEventListener('click', async () => {
    if (!window.confirm('공식 런처의 Cafeteria 항목을 제거할까요?\n프로필 폴더(모드, 설정, 월드)는 삭제되지 않습니다.')) {
      return;
    }

    try {
      const removed = await unwrap(api.removeLauncherProfile());
      toast(removed ? '공식 런처의 Cafeteria 항목을 제거했습니다.' : '공식 런처에 Cafeteria 항목이 없습니다.', removed ? 'success' : 'info');
    } catch (error) {
      showError(error);
    }

    refreshState().catch(showError);
  });

  $('#setting-choose-launcher').addEventListener('click', () => chooseSettingPath(api.chooseLauncher, 'launcherPath'));
  $('#setting-reset-launcher').addEventListener('click', () => resetDraftPath('launcherPath'));

  // CurseForge 키: 입력칸에 쓴 키는 저장할 때 보낸다. "키 삭제"는 저장할 때 지우도록 표시만 하고, 다시 누르면 취소한다.
  $('#curseforge-key').addEventListener('input', () => {
    if ($('#curseforge-key').value.trim()) {
      state.settingsPage.curseforgeClear = false;
    }

    renderCurseforgeState();
    renderSettingsDirty();
  });
  $('#curseforge-clear').addEventListener('click', () => {
    const page = state.settingsPage;

    if (page.curseforgeClear) {
      page.curseforgeClear = false;
    } else {
      $('#curseforge-key').value = '';
      page.curseforgeClear = state.info.settings.hasCurseforgeKey;
    }

    renderCurseforgeState();
    renderSettingsDirty();
  });
}

/** 페이지 창: 머리 줄의 창 버튼, Esc, 그 페이지의 컨트롤. */
function bindPageWindowEvents() {
  for (const button of document.querySelectorAll('.page-minimize')) {
    button.addEventListener('click', () => api.minimize());
  }

  for (const button of document.querySelectorAll('.page-maximize')) {
    button.addEventListener('click', () => api.toggleMaximize());
  }

  for (const button of document.querySelectorAll('.page-close')) {
    button.addEventListener('click', () => closePage());
  }

  // Esc: 열린 창(<dialog>)이나 펼친 프로필 목록이 있으면 그것만 닫히게 두고, 스크린샷을 고르는 중이면 고르기만 그만두고, 아니면 이 창을 닫는다.
  // 그 처리기들이 먼저 닫아 버리기 전에 보려고 캡처 단계에서 받는다.
  window.addEventListener(
    'keydown',
    (event) => {
      if (event.key === 'Escape' && !document.querySelector('dialog[open]') && !state.picker) {
        event.preventDefault();

        if (state.screenshots.picked.size > 0) {
          clearPicked();
        } else {
          closePage();
        }
      }
    },
    true,
  );

  if (PAGE_WINDOW === 'settings') {
    // X 를 거치지 않고 창을 닫을 때(Alt+F4, 작업 표시줄, 런처 창을 닫음)도 저장하지 않은 설정을 잃지 않게 한다.
    // 닫기를 멈추고(Electron 은 묻지 않고 그대로 멈춘다) 먼저 저장해 본다. 닫기로 정한 뒤에는 막지 않는다.
    window.addEventListener('beforeunload', (event) => {
      if (!state.closeApproved && settingsPageUnsaved()) {
        event.preventDefault();
        event.returnValue = false;
        setTimeout(() => closeLauncher());
      }
    });
    api.onProgress(showProgress);
    api.onUpdateState(renderUpdate);
    // 설정 창이 열려 있는데 다른 섹션으로 가라는 요청이 오면(모드 찾기의 "설정으로 이동") 그 섹션을 보여 준다.
    api.onPageSection((section) => scrollSettingsTo(section, true));
    // 다른 프로필을 고르면(이 창의 선택 칸이나 런처 창에서. 이름·로더를 바꿔도) 프로필 줄과 선택 칸을 고치고, 폴더·Cafeteria 설정 공유 버튼을
    // 그 프로필에 맞춰 막거나 풀고, 매크로 안내를 그 프로필로 다시 확인한다. 초안이 생기기 전이면 초안을 만들 때 그린다.
    api.onProfilesChanged(() =>
      refreshState()
        .then(() => {
          if (state.settingsPage.draft !== null) {
            renderSettingsTargets();
            renderSettingsLocks();
            checkSettingsMacros();

            // 찾아 둔 다른 클라이언트의 설정은 그대로 쓴다 (다시 찾는 것은 PC 의 폴더를 훑는 일이다). 앞 프로필의 폴더를 읽을 수 없어서 못 찾았으면 다시 찾는다.
            if (state.settingsPage.importFailed) {
              loadImportSources();
            }
          }
        })
        .catch(showError),
    );
    // 창으로 돌아오면 매크로 안내를 다시 확인한다 (그사이 게임에서 매크로를 적거나 지웠을 수 있다).
    window.addEventListener('focus', () => {
      if (state.settingsPage.draft !== null) {
        checkSettingsMacros();
      }
    });
    // 설정 가져오기: 적용할 프로필 선택 칸과, 다른 프로필의 설정을 그 프로필로 가져오는 창
    profilePickers.push(createProfilePicker($('#settings-profile-picker'), { opens: 'down' }));
    bindPopupMenu();
    bindSettingsImportDialog();
    $('#settings-import-from-profile').addEventListener('click', (event) => openSettingsImport(state.info.profile, event.currentTarget));
    bindSettingsEvents();
  } else if (PAGE_WINDOW === 'screenshots') {
    bindScreenshotEvents();
    // 프로필이 바뀌면(만들기·이름·지우기) 홈 목록을 다시 읽고, 보던 프로필이 없어졌으면 홈으로 간다 (loadScreenshotFolders).
    api.onProfilesChanged(() => loadScreenshotFolders());
  }

  bindCommonEvents();
}

/** 페이지 창을 시작한다: 그 페이지 하나만 창 전체에 보이고, 내용을 받는다. */
async function startPageWindow() {
  state.page = PAGE_WINDOW;
  document.body.classList.add('page-window');
  const page = $(`#page-${PAGE_WINDOW}`);
  page.hidden = false;
  bindPageWindowEvents();
  page.focus({ preventScroll: true });

  if (PAGE_WINDOW === 'screenshots') {
    showScreenshotsHome();
  } else if (PAGE_WINDOW === 'patchnotes') {
    loadPatchNotes();
  } else {
    // 설정 창은 메인이 들고 있는 설정으로 초안을 만든다. 초안이 생기기 전에는 컨트롤을 잠가 둔다 (X 와 Esc 로 닫을 수는 있다).
    lockSettingsPage(true);

    try {
      await refreshState();
    } catch (error) {
      showError(error);
      return;
    }

    startSettingsDraft();
    lockSettingsPage(false);
    checkSettingsMacros();
    const section = new URLSearchParams(location.search).get('section');
    scrollSettingsTo(section && document.getElementById(section) ? section : null, false);
    loadImportSourcesOnceShown();
  }
}

if (PAGE_WINDOW) {
  startPageWindow();
} else {
  startLauncher();
}

/** 런처 창을 시작한다. */
function startLauncher() {
  bindEvents();
  refreshState().catch(showError);
  loadPatchNotes();
  // 런처를 켤 때 미리 확인해 둔 모드 업데이트가 있으면 표시한다.
  unwrap(api.getModUpdates())
    .then((updates) => {
      state.modUpdates = updates;
      renderModUpdates();
    })
    .catch(showError);
}
