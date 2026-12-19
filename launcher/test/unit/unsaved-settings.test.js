'use strict';

const assert = require('node:assert/strict');
const { EventEmitter } = require('node:events');
const fs = require('node:fs');
const path = require('node:path');
const { test } = require('node:test');
const { createUnsavedSettings } = require('../../src/main/unsaved-settings');
const { UpdateManager } = require('../../src/main/updater');

test('true 만 저장하지 않은 변경 사항으로 보고, 값이 바뀔 때만 알린다', () => {
  let changes = 0;
  const unsaved = createUnsavedSettings(() => {
    changes += 1;
  });
  assert.equal(unsaved.active(), false);

  // 화면이 보낸 값은 믿지 않는다. true 가 아니면 모두 "없음"이다.
  for (const value of ['true', 1, {}, [true], null, undefined]) {
    unsaved.set(value);
    assert.equal(unsaved.active(), false);
  }

  assert.equal(changes, 0);
  unsaved.set(true);
  unsaved.set(true);
  assert.equal(unsaved.active(), true);
  assert.equal(changes, 1);
  unsaved.set('yes');
  assert.equal(unsaved.active(), false);
  assert.equal(changes, 2);
});

test('화면이 새 문서로 바뀌기 시작할 때 지우고, 새 문서가 읽기를 마칠 때는 지우지 않는다', () => {
  const contents = new EventEmitter();
  const unsaved = createUnsavedSettings(() => {});
  unsaved.watch(contents);
  // Electron 의 did-start-navigation 처럼: details 와 (예전 방식의) 낱낱의 값들.
  const navigate = (changes) => {
    const details = { url: 'file:///launcher/index.html', isSameDocument: false, isMainFrame: true, frame: null, ...changes };
    contents.emit('did-start-navigation', details, details.url, details.isSameDocument, details.isMainFrame, 1, 1);
  };

  unsaved.set(true);
  navigate({});
  assert.equal(unsaved.active(), false, '다시 읽기 시작: 예전 문서의 초안은 없어진다');

  // 새 문서가 읽기를 마치기 전에 보낸 "있음"은 읽기가 끝나도 남아야 한다. 화면은 값이 바뀔 때만 보내므로 다시 보내지 않는다.
  unsaved.set(true);
  contents.emit('did-finish-load');
  assert.equal(unsaved.active(), true);

  // 같은 문서 안의 이동(#주소, pushState)과 하위 프레임의 이동은 문서를 바꾸지 않는다.
  navigate({ isSameDocument: true });
  navigate({ isMainFrame: false });
  assert.equal(unsaved.active(), true);

  contents.emit('render-process-gone', {}, { reason: 'crashed', exitCode: 1 });
  assert.equal(unsaved.active(), false, '화면 프로세스가 죽으면 지운다');
});

test('설정 페이지에 저장하지 않은 변경 사항이 있는 동안은 스스로 설치하지 않고, 없어지면 기다리던 설치를 이어 간다', () => {
  const updater = new EventEmitter();
  updater.installed = [];
  updater.quitAndInstall = (...args) => updater.installed.push(args);
  const timers = [];
  let updates = null;
  // main.js 처럼 잇는다: 바쁜 이유에 넣고, 값이 바뀌면 받아 둔 업데이트를 다시 판단한다.
  const unsaved = createUnsavedSettings(() => updates.reconsider());
  updates = new UpdateManager({
    supported: true,
    canInstall: true,
    unsupportedReason: '지원하지 않는 실행 방식입니다.',
    onChange: () => {},
    autoInstall: () => true,
    isBusy: () => unsaved.active(),
    timers: {
      set: (callback, ms) => {
        const timer = { callback, ms, cleared: false };
        timers.push(timer);
        return timer;
      },
      clear: (timer) => {
        timer.cleared = true;
      },
    },
  });
  updates.attach(updater);

  unsaved.set(true);
  updater.emit('update-downloaded', { version: '9.9.9' });
  assert.equal(updates.state.status, 'ready');
  assert.equal(updates.state.auto, 'waiting');
  assert.equal(timers.length, 0, '저장하지 않은 설정이 있으면 다시 시작하지 않는다');

  unsaved.set(false);
  assert.equal(updates.state.status, 'installing', '저장하거나 되돌리면 기다리던 설치를 이어 간다');
  assert.equal(timers.length, 1);

  // 곧 다시 시작한다고 알린 사이에 설정을 고치기 시작하면 그때 바로 취소한다.
  unsaved.set(true);
  assert.equal(timers[0].cleared, true);
  assert.equal(updates.state.status, 'ready');
  assert.deepEqual(updater.installed, []);

  unsaved.set(false);
  assert.equal(timers.length, 2);
  timers[1].callback();
  assert.deepEqual(updater.installed, [[false, true]]);
});

test('설정 창에 저장하지 않은 변경 사항이 있어 플레이와 업데이트 설치를 거절할 때 같은 말을 한다', () => {
  // 두 곳(main.js 의 play 와 update:install)이 따로 거절한다. 설정 창에는 [저장] 과 [변경 취소] 가 있으므로 둘 다 말한다.
  const source = fs.readFileSync(path.join(__dirname, '..', '..', 'src', 'main', 'main.js'), 'utf8');
  const messages = [...source.matchAll(/new LauncherError\('SETTINGS_UNSAVED', '([^']*)'\)/g)].map((match) => match[1]);
  assert.equal(messages.length, 2, 'main.js 에서 SETTINGS_UNSAVED 로 거절하는 곳 둘(플레이, 업데이트 설치)을 찾아야 한다');
  assert.deepEqual(messages, Array(2).fill('설정 창에 저장하지 않은 변경 사항이 있습니다. 저장하거나 변경을 취소한 뒤에 다시 눌러 주세요.'));
});
