'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { EventEmitter } = require('node:events');
const { test } = require('node:test');
const { PAGES, PAGE_CHANNELS, WINDOW_CHANNELS, PAGE_EVENTS, sectionName, createPageWindows } = require('../../src/main/page-windows');

/** Electron BrowserWindow 의 흉내: 창 상태와 보낸 알림을 적어 둔다. */
function fakeWindow() {
  const win = new EventEmitter();
  win.destroyed = false;
  win.minimized = false;
  win.calls = [];
  win.sent = [];
  win.webContents = { send: (channel, payload) => win.sent.push([channel, payload]) };
  win.isDestroyed = () => win.destroyed;
  win.isMinimized = () => win.minimized;
  win.restore = () => win.calls.push('restore');
  win.show = () => win.calls.push('show');
  win.focus = () => win.calls.push('focus');
  win.close = () => {
    win.calls.push('close');
    win.destroyed = true;
    win.emit('closed');
  };
  return win;
}

function manager() {
  const created = [];
  const changes = [];
  const pages = createPageWindows({
    create: (page, section) => {
      const win = fakeWindow();
      created.push({ page, section, win });
      return win;
    },
    onChange: (open) => changes.push(open),
  });
  return { pages, created, changes };
}

test('페이지마다 창은 하나다: 다시 열면 새로 만들지 않고 앞으로 가져온다', () => {
  const { pages, created, changes } = manager();
  const settings = pages.open('settings');
  assert.equal(created.length, 1);
  assert.deepEqual(changes, [['settings']]);

  settings.minimized = true;
  assert.equal(pages.open('settings'), settings);
  assert.equal(created.length, 1, '두 번째 창을 만들지 않는다');
  assert.deepEqual(settings.calls, ['restore', 'show', 'focus']);

  // 다른 페이지는 따로 뜬다. 목록은 언제나 PAGES 순서다.
  pages.open('screenshots');
  assert.equal(created.length, 2);
  assert.deepEqual(pages.openPages(), ['screenshots', 'settings']);
  assert.deepEqual(changes.at(-1), ['screenshots', 'settings']);
});

test('닫힌 창은 목록에서 빠지고, 다시 열면 새 창을 만든다', () => {
  const { pages, created, changes } = manager();
  const first = pages.open('patchnotes');
  first.close();
  assert.deepEqual(pages.openPages(), []);
  assert.deepEqual(changes.at(-1), []);
  assert.equal(pages.get('patchnotes'), null);

  const second = pages.open('patchnotes');
  assert.notEqual(second, first);
  assert.equal(created.length, 2);
  assert.equal(pages.get('patchnotes'), second);
});

test('페이지 이름이 아니면 창을 열지 않는다', () => {
  const { pages, created } = manager();

  for (const name of ['home', 'mods', '', null, undefined, 'settings ', '__proto__', 'constructor', ['settings']]) {
    assert.equal(pages.open(name), null, String(name));
  }

  assert.equal(created.length, 0);
});

test('설정 창만 처음 보여 줄 섹션을 받고, 섹션 id 모양이 아니면 버린다', () => {
  assert.equal(sectionName('settings', 'settings-curseforge'), 'settings-curseforge');
  assert.equal(sectionName('screenshots', 'settings-curseforge'), null);

  for (const value of ['curseforge', 'settings-', 'settings-Curseforge', 'settings-a b', '#settings-game', 'settings-game"><img', 1, null]) {
    assert.equal(sectionName('settings', value), null, String(value));
  }

  const { pages, created } = manager();
  pages.open('settings', 'settings-update');
  assert.equal(created[0].section, 'settings-update');
  pages.open('screenshots', 'settings-update');
  assert.equal(created[1].section, null);

  // 이미 열린 설정 창에는 섹션을 알림으로 보낸다. 섹션이 없거나 잘못된 것이면 보내지 않는다.
  const settings = created[0].win;
  pages.open('settings', 'settings-curseforge');
  pages.open('settings');
  pages.open('settings', 'bad section');
  assert.deepEqual(settings.sent, [['page-section', 'settings-curseforge']]);
});

test('페이지 창은 자기 목록의 요청과 창 버튼만 보낼 수 있다', () => {
  const { pages } = manager();
  const settings = pages.open('settings');
  const screenshots = pages.open('screenshots');
  const patchnotes = pages.open('patchnotes');

  assert.equal(pages.pageOf(settings.webContents), 'settings');
  assert.equal(pages.allows(settings.webContents, 'settings:update'), true);
  assert.equal(pages.allows(settings.webContents, 'window:close'), true);
  assert.equal(pages.allows(screenshots.webContents, 'screenshots:drag'), true);
  assert.equal(pages.allows(screenshots.webContents, 'screenshots:folders'), true, '스크린샷 창의 홈은 프로필 폴더 목록을 받는다');

  for (const channel of ['screenshots:thumbnail', 'screenshots:copy', 'screenshots:deleteMany']) {
    assert.equal(pages.allows(screenshots.webContents, channel), true, channel);
    assert.equal(pages.allows(settings.webContents, channel), false, channel);
  }

  assert.equal(pages.allows(patchnotes.webContents, 'app:patchNotes'), true);

  // 설정 창의 설정 가져오기: 적용할 프로필을 선택하고 다른 프로필의 설정을 가져온다.
  for (const channel of ['profiles:select', 'profiles:settingsSources', 'profiles:importSettings']) {
    assert.deepEqual([settings, screenshots, patchnotes].map((win) => pages.allows(win.webContents, channel)), [true, false, false], channel);
  }

  // 로그인, 플레이, 모드, 스킨, 모드 묶음, 프로필을 만들고 바꾸고 지우는 것, 설정 되돌리기, 다른 창 열기는 어느 페이지 창도 보낼 수 없다.
  const launcherOnly = [
    'account:login', 'account:select', 'account:logout', 'game:play', 'mods:addPaths', 'browse:install', 'skins:apply', 'profile:apply', 'update:install',
    'page:open', 'profiles:create', 'profiles:update', 'profiles:chooseJava', 'profiles:remove', 'profiles:restoreBackup',
  ];

  for (const channel of launcherOnly) {
    for (const win of [settings, screenshots, patchnotes]) {
      assert.equal(pages.allows(win.webContents, channel), false, channel);
    }
  }

  assert.equal(pages.allows(patchnotes.webContents, 'settings:update'), false, '다른 페이지의 요청은 보낼 수 없다');
  assert.equal(pages.allows(screenshots.webContents, 'state:get'), false);

  // 닫힌 창이나 모르는 화면은 아무것도 보낼 수 없다.
  const closedContents = settings.webContents;
  settings.close();
  assert.equal(pages.pageOf(closedContents), null);
  assert.equal(pages.allows(closedContents, 'settings:update'), false);
  assert.equal(pages.allows({}, 'window:close'), false);
});

test('알림은 그 알림을 쓰는 페이지 창에만 간다', () => {
  const { pages } = manager();
  const settings = pages.open('settings');
  const screenshots = pages.open('screenshots');
  pages.open('patchnotes');

  assert.deepEqual(pages.recipients('update'), [settings]);
  assert.deepEqual(pages.recipients('progress'), [settings]);
  // 스크린샷 폴더는 프로필마다 정해져서 설정을 저장해도 스크린샷 창은 할 일이 없다.
  assert.deepEqual(pages.recipients('settings-saved'), []);
  // 프로필이 바뀌면 스크린샷 창은 홈 목록을, 설정 창은 Cafeteria 설정 공유 버튼(고른 프로필에 Cafeteria 가 있는지)을 다시 그린다.
  assert.deepEqual(pages.recipients('profiles-changed'), [screenshots, settings]);
  assert.deepEqual(pages.recipients('game'), []);
  assert.deepEqual(pages.recipients('mod-updates'), []);
});

test('closeAll 은 열린 창을 모두 닫는다', () => {
  const { pages } = manager();
  const wins = PAGES.map((page) => pages.open(page));
  pages.closeAll();
  assert.ok(wins.every((win) => win.calls.includes('close')));
  assert.deepEqual(pages.openPages(), []);
});

test('목록의 요청은 모두 main.js 에 처리기가 있다', () => {
  // 처리기 이름을 바꾸고 목록을 고치지 않으면 그 페이지 창의 기능이 조용히 막힌다.
  const source = fs.readFileSync(path.join(__dirname, '..', '..', 'src', 'main', 'main.js'), 'utf8');
  const registered = new Set([...source.matchAll(/(?:handle|ipcMain\.on)\('([^']+)'/g)].map((match) => match[1]));
  const listed = [...Object.values(PAGE_CHANNELS).flat(), ...WINDOW_CHANNELS];

  for (const channel of listed) {
    assert.ok(registered.has(channel), `${channel} 처리기가 main.js 에 없다`);
  }

  // 게임 폴더와 Java 경로는 프로필마다 정한다. 설정 창에서 고르던 요청과 게임 폴더 열기(프로필 탭의 폴더 열기가 맡는다)는 처리기와 함께 없앴다.
  for (const channel of ['settings:chooseGameDir', 'settings:chooseJava', 'game:openFolder']) {
    assert.equal(listed.includes(channel), false, `${channel} 은 목록에 없어야 한다`);
    assert.equal(registered.has(channel), false, `${channel} 처리기는 없어야 한다`);
  }

  // 알림 이름도 main.js 가 보내는 것이어야 한다.
  for (const channel of Object.values(PAGE_EVENTS).flat()) {
    assert.match(source, new RegExp(`send\\('${channel}'`), `${channel} 알림을 보내는 곳이 main.js 에 없다`);
  }
});

test('설정 창은 폴더(런처 폴더, 프로필 폴더)를 열고 매크로가 있는지 물을 수 있다. 다른 페이지 창은 보낼 수 없다', () => {
  const channels = ['launcher:openFolder', 'profiles:openFolder', 'clientSettings:hasMacros'];
  const { pages } = manager();
  const settings = pages.open('settings');
  const others = [pages.open('screenshots'), pages.open('patchnotes')];

  for (const channel of channels) {
    assert.equal(pages.allows(settings.webContents, channel), true, channel);

    for (const win of others) {
      assert.equal(pages.allows(win.webContents, channel), false, `${pages.pageOf(win.webContents)}: ${channel}`);
    }
  }

  // 화면은 preload.js 가 내놓은 것만 부를 수 있다.
  const preload = fs.readFileSync(path.join(__dirname, '..', '..', 'src', 'main', 'preload.js'), 'utf8');
  const exposed = new Set([...preload.matchAll(/invoke\('([^']+)'/g)].map((match) => match[1]));

  for (const channel of channels) {
    assert.ok(exposed.has(channel), `${channel} 을 preload.js 가 내놓지 않는다`);
  }
});

test('옵티파인 요청(상태, 받는 곳 열기, 받은 파일 고르기)은 런처 창만 보낼 수 있고 main.js 와 preload.js 에 있다', () => {
  const channels = ['optifine:status', 'optifine:openDownloads', 'optifine:chooseFile'];
  const { pages } = manager();
  const wins = PAGES.map((page) => pages.open(page));

  for (const channel of channels) {
    assert.equal(Object.values(PAGE_CHANNELS).flat().includes(channel), false, `${channel} 은 페이지 창 목록에 없어야 한다`);

    for (const win of wins) {
      assert.equal(pages.allows(win.webContents, channel), false, channel);
    }
  }

  const source = (name) => fs.readFileSync(path.join(__dirname, '..', '..', 'src', 'main', name), 'utf8');
  const registered = new Set([...source('main.js').matchAll(/handle\('([^']+)'/g)].map((match) => match[1]));
  const exposed = new Set([...source('preload.js').matchAll(/invoke\('([^']+)'/g)].map((match) => match[1]));

  for (const channel of channels) {
    assert.ok(registered.has(channel), `${channel} 처리기가 main.js 에 없다`);
    assert.ok(exposed.has(channel), `${channel} 을 preload.js 가 내놓지 않는다`);
  }
});
