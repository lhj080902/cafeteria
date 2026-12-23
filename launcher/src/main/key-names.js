'use strict';

// options.txt 의 조작키 값(key_<이름>:<키 이름>)으로 쓰는 키 이름표.
// 1.20.1·1.21.4 는 GLFW 번호로 된 이름표를, 26.3·26.4·26.4.1 은 SDL 번호로 된 이름표를 쓴다. 같은 이름이 다른 키일 수 있다.
// 아래 네 표는 실제 게임 jar 의 InputConstants 를 불러 종류(Type)마다 적힌 이름과 번호를 그대로 옮긴 것이다
// (1.20.1 과 1.21.4 의 표는 같고, 26.3 과 26.4 의 표도 같다. 26.4.1 의 InputConstants 는 26.4 와 같은 클래스다. test/unit/fixtures/key-names 가 고정한다).
// 새 Minecraft 버전을 더할 때는 그 버전의 이름표가 이 둘 가운데 어느 것과 같은지 다시 뽑아 확인한다.

const GLFW_KEYBOARD = {
  unknown: -1, space: 32, apostrophe: 39, comma: 44, minus: 45, period: 46, slash: 47, 0: 48,
  1: 49, 2: 50, 3: 51, 4: 52, 5: 53, 6: 54, 7: 55, 8: 56,
  9: 57, semicolon: 59, equal: 61, a: 65, b: 66, c: 67, d: 68, e: 69,
  f: 70, g: 71, h: 72, i: 73, j: 74, k: 75, l: 76, m: 77,
  n: 78, o: 79, p: 80, q: 81, r: 82, s: 83, t: 84, u: 85,
  v: 86, w: 87, x: 88, y: 89, z: 90, 'left.bracket': 91, backslash: 92, 'right.bracket': 93,
  'grave.accent': 96, 'world.1': 161, 'world.2': 162, escape: 256, enter: 257, tab: 258, backspace: 259, insert: 260,
  delete: 261, right: 262, left: 263, down: 264, up: 265, 'page.up': 266, 'page.down': 267, home: 268,
  end: 269, 'caps.lock': 280, 'scroll.lock': 281, 'num.lock': 282, 'print.screen': 283, pause: 284, f1: 290, f2: 291,
  f3: 292, f4: 293, f5: 294, f6: 295, f7: 296, f8: 297, f9: 298, f10: 299,
  f11: 300, f12: 301, f13: 302, f14: 303, f15: 304, f16: 305, f17: 306, f18: 307,
  f19: 308, f20: 309, f21: 310, f22: 311, f23: 312, f24: 313, f25: 314, 'keypad.0': 320,
  'keypad.1': 321, 'keypad.2': 322, 'keypad.3': 323, 'keypad.4': 324, 'keypad.5': 325, 'keypad.6': 326, 'keypad.7': 327, 'keypad.8': 328,
  'keypad.9': 329, 'keypad.decimal': 330, 'keypad.divide': 331, 'keypad.multiply': 332, 'keypad.subtract': 333, 'keypad.add': 334, 'keypad.enter': 335, 'keypad.equal': 336,
  'left.shift': 340, 'left.control': 341, 'left.alt': 342, 'left.win': 343, 'right.shift': 344, 'right.control': 345, 'right.alt': 346, 'right.win': 347,
  menu: 348,
};
const GLFW_MOUSE = { left: 0, right: 1, middle: 2, 4: 3, 5: 4, 6: 5, 7: 6, 8: 7 };

const SDL_KEYBOARD = {
  unknown: 0, a: 4, b: 5, c: 6, d: 7, e: 8, f: 9, g: 10,
  h: 11, i: 12, j: 13, k: 14, l: 15, m: 16, n: 17, o: 18,
  p: 19, q: 20, r: 21, s: 22, t: 23, u: 24, v: 25, w: 26,
  x: 27, y: 28, z: 29, 1: 30, 2: 31, 3: 32, 4: 33, 5: 34,
  6: 35, 7: 36, 8: 37, 9: 38, 0: 39, enter: 40, escape: 41, backspace: 42,
  tab: 43, space: 44, minus: 45, equal: 46, 'left.bracket': 47, 'right.bracket': 48, backslash: 49, 'world.2': 50,
  semicolon: 51, apostrophe: 52, 'grave.accent': 53, comma: 54, period: 55, slash: 56, 'caps.lock': 57, f1: 58,
  f2: 59, f3: 60, f4: 61, f5: 62, f6: 63, f7: 64, f8: 65, f9: 66,
  f10: 67, f11: 68, f12: 69, 'print.screen': 70, 'scroll.lock': 71, pause: 72, insert: 73, home: 74,
  'page.up': 75, delete: 76, end: 77, 'page.down': 78, right: 79, left: 80, down: 81, up: 82,
  'num.lock': 83, 'keypad.divide': 84, 'keypad.multiply': 85, 'keypad.subtract': 86, 'keypad.add': 87, 'keypad.enter': 88, 'keypad.1': 89, 'keypad.2': 90,
  'keypad.3': 91, 'keypad.4': 92, 'keypad.5': 93, 'keypad.6': 94, 'keypad.7': 95, 'keypad.8': 96, 'keypad.9': 97, 'keypad.0': 98,
  'keypad.period': 99, 'world.1': 100, application: 101, power: 102, 'keypad.equal': 103, f13: 104, f14: 105, f15: 106,
  f16: 107, f17: 108, f18: 109, f19: 110, f20: 111, f21: 112, f22: 113, f23: 114,
  f24: 115, execute: 116, help: 117, menu: 118, select: 119, stop: 120, again: 121, undo: 122,
  cut: 123, copy: 124, paste: 125, find: 126, mute: 127, 'volume.up': 128, 'volume.down': 129, 'keypad.comma': 133,
  'keypad.equals.as400': 134, international1: 135, international2: 136, international3: 137, international4: 138, international5: 139, international6: 140, international7: 141,
  international8: 142, international9: 143, lang1: 144, lang2: 145, lang3: 146, lang4: 147, lang5: 148, lang6: 149,
  lang7: 150, lang8: 151, lang9: 152, 'alternate.erase': 153, 'sys.req': 154, cancel: 155, clear: 156, prior: 157,
  enter2: 158, separator: 159, out: 160, oper: 161, 'clear.again': 162, crsel: 163, exsel: 164, 'keypad.00': 176,
  'keypad.000': 177, 'thousands.separator': 178, 'decimal.separator': 179, 'currency.unit': 180, 'currency.subunit': 181, 'keypad.left.parenthesis': 182, 'keypad.right.parenthesis': 183, 'keypad.left.brace': 184,
  'keypad.right.brace': 185, 'keypad.tab': 186, 'keypad.backspace': 187, 'keypad.a': 188, 'keypad.b': 189, 'keypad.c': 190, 'keypad.d': 191, 'keypad.e': 192,
  'keypad.f': 193, 'keypad.xor': 194, 'keypad.power': 195, 'keypad.percent': 196, 'keypad.less': 197, 'keypad.greater': 198, 'keypad.ampersand': 199, 'keypad.double.ampersand': 200,
  'keypad.vertical.bar': 201, 'keypad.double.vertical.bar': 202, 'keypad.colon': 203, 'keypad.hash': 204, 'keypad.space': 205, 'keypad.at': 206, 'keypad.exclamation': 207, 'keypad.memory.store': 208,
  'keypad.memory.recall': 209, 'keypad.memory.clear': 210, 'keypad.memory.add': 211, 'keypad.memory.subtract': 212, 'keypad.memory.multiply': 213, 'keypad.memory.divide': 214, 'keypad.plus.minus': 215, 'keypad.clear': 216,
  'keypad.clear.entry': 217, 'keypad.binary': 218, 'keypad.octal': 219, 'keypad.decimal': 220, 'keypad.hexadecimal': 221, 'left.control': 224, 'left.shift': 225, 'left.alt': 226,
  'left.win': 227, 'right.control': 228, 'right.shift': 229, 'right.alt': 230, 'right.win': 231, mode: 257, sleep: 258, wake: 259,
  'channel.up': 260, 'channel.down': 261, 'media.play': 262, 'media.pause': 263, 'media.record': 264, 'media.fast.forward': 265, 'media.rewind': 266, 'media.next.track': 267,
  'media.previous.track': 268, 'media.stop': 269, 'media.eject': 270, 'media.play.pause': 271, 'media.select': 272, 'ac.new': 273, 'ac.open': 274, 'ac.close': 275,
  'ac.exit': 276, 'ac.save': 277, 'ac.print': 278, 'ac.properties': 279, 'ac.search': 280, 'ac.home': 281, 'ac.back': 282, 'ac.forward': 283,
  'ac.stop': 284, 'ac.refresh': 285, 'ac.bookmarks': 286, 'soft.left': 287, 'soft.right': 288, call: 289, 'end.call': 290,
};
const SDL_MOUSE = { left: 1, middle: 2, right: 3, 4: 4, 5: 5, 6: 6, 7: 7, 8: 8 };

// 이름표에 없는 이름을 읽는 법 (InputConstants.getKey): 앞머리가 맞는 첫 종류에서 '<앞머리>.' 뒤를 자바 int 로 읽는다.
// GLFW 의 마우스는 적힌 수에서 1 을 뺀 번호다 (key.mouse.1 이 왼쪽 0). SDL 은 적힌 수 그대로다 (왼쪽 1).
const FAMILIES = {
  glfw: { keyboard: GLFW_KEYBOARD, mouse: GLFW_MOUSE, prefixes: [['keyboard', 'key.keyboard'], ['scancode', 'scancode'], ['mouse', 'key.mouse']], mouseShift: -1 },
  sdl: { keyboard: SDL_KEYBOARD, mouse: SDL_MOUSE, prefixes: [['keyboard', 'key.keyboard'], ['mouse', 'key.mouse']], mouseShift: 0 },
};

/** 이름표마다 이름 → { type, code }. */
const KEY_NAMES = {};
/** 이름표·종류마다 번호 → 이름. */
const CODE_NAMES = {};
for (const [family, { keyboard, mouse }] of Object.entries(FAMILIES)) {
  KEY_NAMES[family] = new Map();
  CODE_NAMES[family] = { keyboard: new Map(), mouse: new Map() };
  for (const [type, table, prefix] of [['keyboard', keyboard, 'key.keyboard'], ['mouse', mouse, 'key.mouse']]) {
    for (const [name, code] of Object.entries(table)) {
      KEY_NAMES[family].set(`${prefix}.${name}`, { type, code });
      CODE_NAMES[family][type].set(code, `${prefix}.${name}`);
    }
  }
}

// 이름은 같은데 실제 키가 다른 것: 이름이 아니라 실제 키로 잇는다. 여기 없는 이름은 같은 이름끼리 잇는다.
// - GLFW keypad.decimal(330) 은 숫자패드의 점 키로, SDL 에서는 keypad.period(99) 다.
// - GLFW menu(348) 는 메뉴(애플리케이션) 키로, SDL 에서는 application(101) 이다.
// - ISO 키보드의 왼쪽 Shift 옆 \| 키는 Windows 의 GLFW 에서 world.2(162), SDL 에서는 world.1(100) 이다
//   (Linux 의 GLFW 는 같은 키를 world.1 로 적으므로 GLFW world.1 도 같은 이름인 SDL world.1 로 간다).
// SDL 의 keypad.decimal(220)·menu(118)·world.2(50) 는 보통 키보드에는 없는 다른 키라서, 26.x 파일에 있으면 대개
// 1.21.4 의 파일을 그대로 옮겨 온 값이다. 그래서 GLFW 로는 같은 이름끼리 잇는다.
// 모드의 util/KeyCodes 는 world.2 를 같은 이름끼리 잇는다 (알려진 한계로 적혀 있다). 런처는 실제 키로 잇는다.
const PHYSICAL = {
  glfw: { 'key.keyboard.keypad.decimal': 'key.keyboard.keypad.period', 'key.keyboard.menu': 'key.keyboard.application', 'key.keyboard.world.2': 'key.keyboard.world.1' },
  sdl: { 'key.keyboard.keypad.period': 'key.keyboard.keypad.decimal', 'key.keyboard.application': 'key.keyboard.menu', 'key.keyboard.world.1': 'key.keyboard.world.2' },
};

/** 자바의 Integer.parseInt 처럼 읽는다 (부호 하나와 0~9, int 범위). 읽지 못하면 null. */
function javaInt(text) {
  if (typeof text !== 'string' || !/^[+-]?[0-9]+$/.test(text)) return null;
  const number = Number(text);
  if (number < -2147483648 || number > 2147483647) return null;
  return number === 0 ? 0 : number; // -0 을 0 으로
}

/** 그 이름표의 게임이 이 이름을 어느 키로 읽는지. 게임이 읽지 못하는(예외를 던지는) 이름이면 null. */
function parseKey(family, name) {
  const known = KEY_NAMES[family].get(name);
  if (known) return known;
  const { prefixes, mouseShift } = FAMILIES[family];
  for (const [type, prefix] of prefixes) {
    if (!name.startsWith(prefix)) continue;
    const number = javaInt(name.slice(prefix.length + 1));
    if (number === null) return null;
    return { type, code: type === 'mouse' ? number + mouseShift : number };
  }
  return null;
}

/**
 * from 이름표의 키 값을 to 이름표의 게임이 같은 실제 키로 읽는 이름으로 바꾼다. to 에 그 키가 없으면 null.
 * 같은 이름표끼리는 보내는 게임이 읽는 값이면 그대로 둔다. from 이 null(보내는 쪽 이름표를 모름)이면
 * 잇지 않고 to 이름표에 있는 이름만 그대로 둔다.
 */
function translateKey(value, from, to) {
  if (from === null) return KEY_NAMES[to].has(value) ? value : null;
  const key = parseKey(from, value);
  if (key === null) return null;
  if (from === to) return value;
  const name = CODE_NAMES[from][key.type]?.get(key.code); // 26.x 에는 scancode 종류가 없다
  if (name === undefined) return null;
  const joined = PHYSICAL[from][name] ?? name;
  return KEY_NAMES[to].has(joined) ? joined : null;
}

module.exports = { KEY_NAMES, parseKey, translateKey, javaInt };
