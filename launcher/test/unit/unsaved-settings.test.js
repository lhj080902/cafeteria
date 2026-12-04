'use strict';

const assert = require('node:assert/strict');
const { EventEmitter } = require('node:events');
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

test('설정 페이지에 저장하지 않은 변경 사항이 있는 동안은 스스로 설치하지 않고, 없어지면 기다리던 설치를 이어 간다', () => {
  const updater = new EventEmitter();
  updater.installed = [];
  updater.quitAndInstall = (...args) => updater.installed.push(args);
  const timers = [];
  let updates = null;
  // main.js 처럼 잇는다: 바쁜 이유에 넣고, 값이 바뀌면 받아 둔 업데이트를 다시 판단한다.
  const unsaved = createUnsavedSettings(() => updates.reconsider());
  updates = new UpdateManager({
    autoUpdater: updater,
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
