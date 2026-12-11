'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { KEY_NAMES, parseKey, translateKey } = require('../../src/main/key-names');

/** 고정 파일: 실제 게임 jar 를 불러 뽑은 InputConstants 이름표. 줄마다 "종류 이름 코드". */
function realTable(family) {
  return fs
    .readFileSync(path.join(__dirname, 'fixtures', 'key-names', `${family}.txt`), 'utf8')
    .split(/\r?\n/)
    .filter((line) => line !== '' && !line.startsWith('#'))
    .map((line) => line.split(' '));
}
const TYPE = { KEYSYM: 'keyboard', KEYBOARD: 'keyboard', MOUSE: 'mouse' };

test('두 이름표는 실제 게임의 표와 같다 (1.20.1·1.21.4 는 GLFW, 26.3·26.4 는 SDL)', () => {
  for (const family of ['glfw', 'sdl']) {
    const real = realTable(family);
    assert.equal(KEY_NAMES[family].size, real.length, family);
    for (const [type, name, code] of real) {
      assert.deepEqual(KEY_NAMES[family].get(name), { type: TYPE[type], code: Number(code) }, `${family} ${name}`);
    }
  }
});

// 실제 게임의 InputConstants.getKey 로 읽어 본 결과 (1.21.4 와 26.4. 1.20.1 은 1.21.4 와, 26.3 은 26.4 와 같았다).
// null 은 게임이 예외를 던지는 이름이다 (1.20.1·1.21.4 는 options.txt 를 읽다 멈추고, 26.x 는 그 키를 비운다).
const PARSED = [
  ['key.keyboard.keypad.period', null, ['keyboard', 99]],
  ['key.keyboard.keypad.decimal', ['keyboard', 330], ['keyboard', 220]],
  ['key.keyboard.application', null, ['keyboard', 101]],
  ['key.keyboard.menu', ['keyboard', 348], ['keyboard', 118]],
  ['key.keyboard.world.1', ['keyboard', 161], ['keyboard', 100]],
  ['key.keyboard.world.2', ['keyboard', 162], ['keyboard', 50]],
  ['key.keyboard.lang1', null, ['keyboard', 144]],
  ['key.keyboard.f25', ['keyboard', 314], null],
  ['key.keyboard.0', ['keyboard', 48], ['keyboard', 39]],
  ['key.keyboard.65', ['keyboard', 65], ['keyboard', 65]],
  ['key.keyboard.+65', ['keyboard', 65], ['keyboard', 65]],
  ['key.keyboard.-5', ['keyboard', -5], ['keyboard', -5]],
  ['key.keyboard.99999', ['keyboard', 99999], ['keyboard', 99999]],
  ['key.keyboard.2147483648', null, null],
  ['key.keyboard.unknown', ['keyboard', -1], ['keyboard', 0]],
  ['key.keyboard', null, null],
  ['key.keyboard.', null, null],
  ['key.keyboardx.5', null, null],
  ['key.mouse.1', ['mouse', 0], ['mouse', 1]],
  ['key.mouse.2', ['mouse', 1], ['mouse', 2]],
  ['key.mouse.3', ['mouse', 2], ['mouse', 3]],
  ['key.mouse.9', ['mouse', 8], ['mouse', 9]],
  ['key.mouse.x', null, null],
  ['scancode.100', ['scancode', 100], null],
  ['scancode.x', null, null],
  ['key.unknown', null, null],
  ['foo', null, null],
  ['KEY.KEYBOARD.A', null, null],
  ['key.keyboard.a:SHIFT', null, null],
];

test('키 이름을 실제 게임과 같게 읽는다', () => {
  const asKey = (expected) => (expected === null ? null : { type: expected[0], code: expected[1] });
  for (const [name, glfw, sdl] of PARSED) {
    assert.deepEqual(parseKey('glfw', name), asKey(glfw), `glfw ${name}`);
    assert.deepEqual(parseKey('sdl', name), asKey(sdl), `sdl ${name}`);
  }
});

test('GLFW → SDL: 같은 이름끼리 잇고, 실제 키가 다른 세 이름은 실제 키로, SDL 에 없는 f25 는 없음', () => {
  const special = {
    'key.keyboard.keypad.decimal': 'key.keyboard.keypad.period', // 숫자패드 점 (SDL 의 keypad.decimal 은 다른 키)
    'key.keyboard.menu': 'key.keyboard.application', // 메뉴 키 (SDL 의 menu 는 다른 키)
    'key.keyboard.world.2': 'key.keyboard.world.1', // ISO 키보드의 \| 키 (Windows)
    'key.keyboard.f25': null,
  };
  for (const name of KEY_NAMES.glfw.keys()) {
    assert.equal(translateKey(name, 'glfw', 'sdl'), name in special ? special[name] : name, name);
  }
});

test('SDL → GLFW: 같은 이름끼리 잇고, 실제 키가 같은 세 쌍은 거꾸로, GLFW 에 없는 키는 없음', () => {
  const special = {
    'key.keyboard.keypad.period': 'key.keyboard.keypad.decimal',
    'key.keyboard.application': 'key.keyboard.menu',
    'key.keyboard.world.1': 'key.keyboard.world.2',
  };
  let missing = 0;
  for (const name of KEY_NAMES.sdl.keys()) {
    const expected = name in special ? special[name] : KEY_NAMES.glfw.has(name) ? name : null;
    if (expected === null) missing += 1;
    assert.equal(translateKey(name, 'sdl', 'glfw'), expected, name);
  }
  assert.equal(missing, 125);
  assert.equal(translateKey('key.keyboard.lang1', 'sdl', 'glfw'), null);
});

test('숫자로 적은 이름과 이름만 같은 마우스 버튼은 실제 키로 잇는다', () => {
  assert.equal(translateKey('key.keyboard.65', 'glfw', 'sdl'), 'key.keyboard.a'); // GLFW 65 는 A
  assert.equal(translateKey('key.keyboard.+65', 'glfw', 'sdl'), 'key.keyboard.a');
  assert.equal(translateKey('key.keyboard.65', 'sdl', 'glfw'), 'key.keyboard.f8'); // SDL 65 는 F8
  assert.equal(translateKey('key.keyboard.-1', 'glfw', 'sdl'), 'key.keyboard.unknown');
  assert.equal(translateKey('key.mouse.2', 'glfw', 'sdl'), 'key.mouse.right'); // 1.21.4 의 2번은 오른쪽
  assert.equal(translateKey('key.mouse.2', 'sdl', 'glfw'), 'key.mouse.middle'); // 26.x 의 2번은 가운데
  assert.equal(translateKey('key.mouse.3', 'glfw', 'sdl'), 'key.mouse.middle');
  assert.equal(translateKey('key.mouse.3', 'sdl', 'glfw'), 'key.mouse.right');
  assert.equal(translateKey('key.mouse.4', 'glfw', 'sdl'), 'key.mouse.4');
  // 이름표에 없는 코드와 26.x 에 없는 scancode 는 이을 키가 없다
  assert.equal(translateKey('key.keyboard.99999', 'glfw', 'sdl'), null);
  assert.equal(translateKey('key.mouse.9', 'glfw', 'sdl'), null);
  assert.equal(translateKey('scancode.100', 'glfw', 'sdl'), null);
  // 보내는 게임도 읽지 못하는 값
  assert.equal(translateKey('key.keyboard.lang1', 'glfw', 'sdl'), null);
  assert.equal(translateKey('key.keyboard.f25', 'sdl', 'glfw'), null);
});

test('같은 이름표끼리는 보내는 게임이 읽는 값이면 그대로 둔다', () => {
  for (const family of ['glfw', 'sdl']) {
    for (const value of ['key.keyboard.a', 'key.keyboard.65', 'key.keyboard.99999', 'key.keyboard.unknown', 'key.mouse.2', 'key.mouse.9']) {
      assert.equal(translateKey(value, family, family), value, `${family} ${value}`);
    }
  }
  assert.equal(translateKey('scancode.100', 'glfw', 'glfw'), 'scancode.100');
  assert.equal(translateKey('key.keyboard.lang1', 'sdl', 'sdl'), 'key.keyboard.lang1');
  assert.equal(translateKey('scancode.100', 'sdl', 'sdl'), null);
  assert.equal(translateKey('key.keyboard.lang1', 'glfw', 'glfw'), null);
  assert.equal(translateKey('key.keyboard.f25', 'sdl', 'sdl'), null);
  assert.equal(translateKey('key.keyboard.a:SHIFT', 'glfw', 'glfw'), null);
});

test('보내는 쪽 이름표를 모르면 잇지 않고 받는 쪽 이름표에 있는 이름만 그대로 둔다', () => {
  assert.equal(translateKey('key.keyboard.keypad.decimal', null, 'sdl'), 'key.keyboard.keypad.decimal');
  assert.equal(translateKey('key.keyboard.menu', null, 'glfw'), 'key.keyboard.menu');
  assert.equal(translateKey('key.mouse.left', null, 'sdl'), 'key.mouse.left');
  assert.equal(translateKey('key.keyboard.f25', null, 'glfw'), 'key.keyboard.f25');
  assert.equal(translateKey('key.keyboard.f25', null, 'sdl'), null);
  assert.equal(translateKey('key.keyboard.lang1', null, 'glfw'), null);
  assert.equal(translateKey('key.keyboard.65', null, 'glfw'), null);
  assert.equal(translateKey('key.mouse.2', null, 'sdl'), null);
});
