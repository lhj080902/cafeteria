'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');

// `state.info.account = await ...` 는 기다리기 전의 state.info 를 잡아 두고 거기에 적는다. 기다리는 사이에 refreshState 가 state.info 를
// 새것으로 바꾸면(창이 포커스를 받을 때, 프로필이 바뀔 때) 받은 값은 버려진 객체에 적히고 화면은 앞 값으로 남는다.
// 로그인 창이 닫히면 런처 창이 포커스를 받으므로 로그인이 늘 그랬다. 받은 값을 변수에 담은 뒤에 넣는다.
test('기다린 값을 state 의 안쪽에 바로 넣지 않는다', () => {
  const lines = fs.readFileSync(path.join(__dirname, '..', '..', 'src', 'renderer', 'app.js'), 'utf8').split(/\r?\n/);
  const found = lines.map((line, index) => `${index + 1}: ${line.trim()}`).filter((line) => /\bstate(?:\.\w+){2,} = await\b/.test(line));
  assert.deepEqual(found, []);
});
