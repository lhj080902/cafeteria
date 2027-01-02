'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

// `state.info.account = await ...` 는 기다리기 전의 state.info 를 잡아 두고 거기에 적는다. 기다리는 사이에 refreshState 가 state.info 를
// 새것으로 바꾸면(창이 포커스를 받을 때, 프로필이 바뀔 때) 받은 값은 버려진 객체에 적히고 화면은 앞 값으로 남는다.
// 로그인 창이 닫히면 런처 창이 포커스를 받으므로 로그인이 늘 그랬다. 받은 값을 변수에 담은 뒤에 넣는다.
test('기다린 값을 state 의 안쪽에 바로 넣지 않는다', () => {
  const lines = fs.readFileSync(path.join(__dirname, '..', '..', 'src', 'renderer', 'app.js'), 'utf8').split(/\r?\n/);
  const found = lines.map((line, index) => `${index + 1}: ${line.trim()}`).filter((line) => /\bstate(?:\.\w+){2,} = await\b/.test(line));
  assert.deepEqual(found, []);
});

// 메인은 진행 상황을 알린 바로 다음에 실패할 수 있고, 알림과 플레이의 답은 보낸 차례대로 닿는다는 보장이 없다 (CI 53290034015).
// 답이 먼저 닿으면 "플레이를 준비하지 못했습니다." 가 "…등록하는 중..." 으로 덮인 채 남았다.
test('플레이가 끝난 뒤에 닿은 진행 상황은 결과 문구를 덮지 않는다', () => {
  const app = fs.readFileSync(path.join(__dirname, '..', '..', 'src', 'renderer', 'app.js'), 'utf8').replace(/\r\n/g, '\n');
  const start = app.indexOf('function showProgress(progress) {');
  assert.ok(start >= 0, 'app.js 에서 showProgress 를 찾지 못했다');
  const message = {};
  const state = { playing: true, installButtons: new Map() };
  const showProgress = vm.runInNewContext(`(${app.slice(start, app.indexOf('\n}\n', start) + 2)})`, { state, $: () => message, remainingText: () => '', setPlayProgress() {} });
  const late = { scope: 'play', message: '공식 런처에 Cafeteria 항목을 등록하는 중...', fraction: 0.9 };

  showProgress(late);
  assert.equal(message.textContent, late.message);
  state.playing = false;
  message.textContent = '플레이를 준비하지 못했습니다.';
  showProgress(late);
  assert.equal(message.textContent, '플레이를 준비하지 못했습니다.');
});
