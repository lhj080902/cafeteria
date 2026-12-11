'use strict';

// 다른 Minecraft 버전의 options.txt 에서 가져오는 줄을 받는 버전의 형식으로 바꾼다.
// 게임은 options.txt 를 읽을 때 파일의 version(데이터 버전)부터 자기 데이터 버전까지 DataFixers 의 OPTIONS 고침을
// 파일 전체에 쓴다. 런처는 받는 쪽 version 을 그대로 두므로, 그 고침을 가져오는 줄에만 직접 쓴다.
// 고침 목록은 받는 게임마다 그 게임 jar 의 DataFixers 에 OPTIONS 로 등록된 것을 그대로 옮겼다 (차례, 데이터 버전, 하는 일).
// 새 Minecraft 버전을 더할 때는 GAMES 에 그 버전을 넣고 그 게임 jar 에서 목록을 다시 뽑는다.

const { translateKey, javaInt } = require('./key-names');

/** OptionsKeyLwjgl3Fix(1344)의 표: LWJGL 2 키 번호 → 이름 ('key.' 뒤). 없는 번호는 unknown. */
const LWJGL2_KEYS = {
  1: 'escape', 2: '1', 3: '2', 4: '3', 5: '4', 6: '5', 7: '6', 8: '7',
  9: '8', 10: '9', 11: '0', 12: 'minus', 13: 'equal', 14: 'backspace', 15: 'tab', 16: 'q',
  17: 'w', 18: 'e', 19: 'r', 20: 't', 21: 'y', 22: 'u', 23: 'i', 24: 'o',
  25: 'p', 26: 'left.bracket', 27: 'right.bracket', 28: 'enter', 29: 'left.control', 30: 'a', 31: 's', 32: 'd',
  33: 'f', 34: 'g', 35: 'h', 36: 'j', 37: 'k', 38: 'l', 39: 'semicolon', 40: 'apostrophe',
  41: 'grave.accent', 42: 'left.shift', 43: 'backslash', 44: 'z', 45: 'x', 46: 'c', 47: 'v', 48: 'b',
  49: 'n', 50: 'm', 51: 'comma', 52: 'period', 53: 'slash', 54: 'right.shift', 55: 'keypad.multiply', 56: 'left.alt',
  57: 'space', 58: 'caps.lock', 59: 'f1', 60: 'f2', 61: 'f3', 62: 'f4', 63: 'f5', 64: 'f6',
  65: 'f7', 66: 'f8', 67: 'f9', 68: 'f10', 69: 'num.lock', 70: 'scroll.lock', 71: 'keypad.7', 72: 'keypad.8',
  73: 'keypad.9', 74: 'keypad.subtract', 75: 'keypad.4', 76: 'keypad.5', 77: 'keypad.6', 78: 'keypad.add', 79: 'keypad.1', 80: 'keypad.2',
  81: 'keypad.3', 82: 'keypad.0', 83: 'keypad.decimal', 87: 'f11', 88: 'f12', 100: 'f13', 101: 'f14', 102: 'f15',
  103: 'f16', 104: 'f17', 105: 'f18', 113: 'f19', 141: 'keypad.equal', 156: 'keypad.enter', 157: 'right.control', 181: 'keypad.divide',
  183: 'print.screen', 184: 'right.alt', 197: 'pause', 199: 'home', 200: 'up', 201: 'page.up', 203: 'left', 205: 'right',
  207: 'end', 208: 'down', 209: 'page.down', 210: 'insert', 211: 'delete', 219: 'left.win', 220: 'right.win',
};

/** 키 값이 key.keyboard.* 같은 이름이 된 데이터 버전 (OptionsKeyTranslationFix). 그 전 파일의 키 값은 번호 등이다. */
const KEY_NAMES_FROM = 1446;

const isKey = (key) => key.startsWith('key_');

/** 자바의 Double.parseDouble·Float.parseFloat 가 읽는 10진 표기 (앞뒤의 제어 문자·공백, 끝의 f·F·d·D, NaN, Infinity). 읽지 못하면 null. */
function javaDouble(text) {
  const trimmed = text.replace(/^[\x00-\x20]+|[\x00-\x20]+$/g, ''); // eslint-disable-line no-control-regex
  if (!/^[+-]?(NaN|Infinity|([0-9]+\.?[0-9]*|\.[0-9]+)([eE][+-]?[0-9]+)?[fFdD]?)$/.test(trimmed)) return null;
  return Number(trimmed.replace(/[fFdD]$/, ''));
}

/** from 줄을 to 로 이름만 바꾼 새 Map (from 자리에 둔다. to 가 이미 있으면 to 자리에 from 의 값을 둔다). */
function renamed(lines, from, to, fix = (value) => value) {
  if (!lines.has(from)) return lines;
  const value = fix(lines.get(from));
  const out = new Map();
  for (const [key, old] of lines) {
    if (key === from) {
      if (!lines.has(to)) out.set(to, value);
    } else {
      out.set(key, key === to ? value : old);
    }
  }
  return out;
}

// 게임은 아래 고침의 몇몇(useVbo, onboardAccessibility, preferredGraphicsBackend, 그래픽 분리 넷과 graphicsPreset)을
// 파일에 그 줄이 없어도 늘 쓴다. 가져오는 줄에만 쓰는 런처는 그 줄(그래픽 분리는 graphicsMode 줄)을 가져올 때만 쓴다.
// 그래야 가져오지 않은 받는 쪽 줄이 바뀌지 않는다.
const update = (key, change) => (lines) => {
  if (lines.has(key)) lines.set(key, change(lines.get(key)));
  return lines;
};

const forceVbo = { version: 505, name: 'OptionsForceVBOFix', apply: update('useVbo', () => 'true') };
const lowerCaseLanguage = { version: 816, name: 'OptionsLowerCaseLanguageFix', apply: update('lang', (value) => value.toLowerCase()) };
const keyLwjgl3 = {
  version: 1344,
  name: 'OptionsKeyLwjgl3Fix',
  apply(lines, skipped) {
    const out = new Map();
    for (const [key, value] of lines) {
      if (!isKey(key)) {
        out.set(key, value);
        continue;
      }
      const code = javaInt(value);
      if (code === null) {
        skipped.push(key); // 게임은 숫자가 아닌 키 값에서 파일 전체를 읽지 못한다. 그 줄만 빼고 알린다.
      } else if (code < 0) {
        const button = code + 100;
        out.set(key, `key.mouse.${['left', 'right', 'middle'][button] ?? button + 1}`);
      } else {
        out.set(key, `key.${LWJGL2_KEYS[code] ?? 'unknown'}`);
      }
    }
    return out;
  },
};
const keyTranslation = {
  version: KEY_NAMES_FROM,
  name: 'OptionsKeyTranslationFix',
  apply(lines) {
    for (const [key, value] of lines) {
      if (isKey(key) && !value.startsWith('key.mouse') && !value.startsWith('scancode.')) lines.set(key, `key.keyboard.${value.slice('key.'.length)}`);
    }
    return lines;
  },
};
const addTextBackground = {
  version: 1936,
  name: 'OptionsAddTextBackgroundFix',
  apply(lines) {
    if (lines.has('chatOpacity')) {
      const opacity = javaDouble(lines.get('chatOpacity'));
      lines.set('textBackgroundOpacity', String(opacity === null ? 0.5 : (0.9 * opacity + 0.1) / 2));
    }
    return lines;
  },
};
const fancyToMode = (value) => (value === 'true' ? '1' : '0');
// 1.20.1·1.21.4 의 DataFixers 에는 없고, Options.load 가 graphicsMode 가 없는 파일에서 fancyGraphics 로 graphicsMode 를 정한다.
const loadFancyGraphics = {
  version: 2556,
  name: 'Options.load: fancyGraphics → graphicsMode',
  apply: (lines) => (lines.has('graphicsMode') ? lines : renamed(lines, 'fancyGraphics', 'graphicsMode', fancyToMode)),
};
const fancyGraphics = { version: 2556, name: 'OptionsFancyGraphicsToGraphicsModeFix', apply: (lines) => renamed(lines, 'fancyGraphics', 'graphicsMode', fancyToMode) };
const renameField = (version, from, to) => ({ version, name: `OptionsRenameFieldFix ${from} → ${to}`, rename: [from, to], apply: (lines) => renamed(lines, from, to) });
const programmerArt = {
  version: 3201,
  name: 'OptionsProgrammerArtFix',
  apply(lines) {
    for (const key of ['resourcePacks', 'incompatibleResourcePacks']) {
      if (lines.has(key)) lines.set(key, lines.get(key).replaceAll('"programer_art"', '"programmer_art"'));
    }
    return lines;
  },
};
const ambientOcclusion = {
  version: 3214,
  name: 'OptionsAmbientOcclusionFix',
  apply: update('ao', (value) => (value === '0' ? 'false' : value === '1' || value === '2' ? 'true' : value)),
};
const accessibilityOnboard = { version: 3319, name: 'OptionsAccessibilityOnboardFix', apply: update('onboardAccessibility', () => 'false') };
const menuBlurriness = { version: 3943, name: 'OptionsMenuBlurrinessFix', apply: update('menuBackgroundBlurriness', blurriness) };
/** 0~1 의 실수를 0~10 의 정수로: 자바의 Math.round(Float.parseFloat(v) * 10F), 읽지 못하면 5. */
function blurriness(value) {
  const number = javaDouble(value);
  if (number === null) return '5';
  const scaled = Math.fround(Math.fround(number) * 10);
  return String(Number.isNaN(scaled) ? 0 : Math.min(2147483647, Math.max(-2147483648, Math.round(scaled))));
}
const graphicsSplit = (key, fast, fancy, fabulous) => ({
  version: 4651,
  name: `OptionsGraphicsModeSplitFix ${key}`,
  apply(lines) {
    if (lines.has('graphicsMode')) {
      const mode = lines.get('graphicsMode');
      lines.set(key, mode === '0' ? fast : mode === '2' ? fabulous : fancy);
    }
    return lines;
  },
});
const graphicsPresetToCustom = {
  version: 4651,
  name: 'OptionsSetGraphicsPresetToCustomFix',
  apply(lines) {
    if (lines.has('graphicsMode')) lines.set('graphicsPreset', 'custom');
    return lines;
  },
};
const musicToast = {
  version: 4661,
  name: 'OptionsMusicToastFix',
  apply: (lines) => renamed(lines, 'showNowPlayingToast', 'musicToast', (value) => (value === 'false' ? 'never' : 'pause_and_toast')),
};
const forceDefaultGraphicsApi = (version) => ({ version, name: 'OptionsForceDefaultGraphicsApiFix', apply: update('preferredGraphicsBackend', () => 'default') });

const upTo3319 = (fancy) => [
  forceVbo,
  lowerCaseLanguage,
  keyLwjgl3,
  keyTranslation,
  addTextBackground,
  fancy,
  renameField(2558, 'key_key.swapHands', 'key_key.swapOffhand'),
  programmerArt,
  ambientOcclusion,
  accessibilityOnboard,
];
const upTo4661 = () => [
  ...upTo3319(fancyGraphics),
  menuBlurriness,
  graphicsSplit('cutoutLeaves', 'false', 'true', 'true'),
  graphicsSplit('weatherRadius', '5', '10', '10'),
  graphicsSplit('vignette', 'false', 'true', 'true'),
  graphicsSplit('improvedTransparency', 'false', 'false', 'true'),
  graphicsPresetToCustom,
  musicToast,
];

/** Minecraft 버전마다: 데이터 버전, 키 이름표(key-names.js), 받는 쪽으로서 쓰는 고침 목록. */
const GAMES = {
  '1.20.1': { dataVersion: 3465, keys: 'glfw', fixes: upTo3319(loadFancyGraphics) },
  '1.21.4': { dataVersion: 4189, keys: 'glfw', fixes: [...upTo3319(loadFancyGraphics), menuBlurriness] },
  '26.3': { dataVersion: 5023, keys: 'sdl', fixes: [...upTo4661(), forceDefaultGraphicsApi(4892)] },
  '26.4': {
    dataVersion: 5136,
    keys: 'sdl',
    fixes: [...upTo4661(), forceDefaultGraphicsApi(5117), renameField(5121, 'key_key.socialInteractions', 'key_key.otherPlayers')],
  },
};
const games = Object.values(GAMES);
const NEWEST = games.reduce((a, b) => (b.dataVersion > a.dataVersion ? b : a));
/** 보내는 쪽 이름표를 모를 때: 이 데이터 버전 이상은 SDL, 이하는 GLFW 로 본다 (그 사이는 모른다). */
const SDL_FROM = Math.min(...games.filter((game) => game.keys === 'sdl').map((game) => game.dataVersion));
const GLFW_UNTIL = Math.max(...games.filter((game) => game.keys === 'glfw').map((game) => game.dataVersion));

function gameOf(minecraft) {
  if (!Object.hasOwn(GAMES, minecraft)) throw new Error(`options.txt 를 합칠 수 없는 Minecraft ${minecraft}`);
  return GAMES[minecraft];
}

/**
 * minecraft 게임의 고침 가운데 데이터 버전이 from 보다 크고 to 이하인 것을 lines 에 쓴다.
 * @returns {{ lines: Map<string, string>, skipped: string[] }} skipped 는 게임이 읽지 못해 뺀 키 줄
 */
function applyFixes(lines, minecraft, from, to) {
  let out = new Map(lines);
  const skipped = [];
  for (const fix of gameOf(minecraft).fixes) {
    if (fix.version > from && fix.version <= to) out = fix.apply(out, skipped);
  }
  return { lines: out, skipped };
}

/** 데이터 버전 from 의 줄을 to 로 낮춘다: 그 사이에 이름만 바뀐 키(OptionsRenameFieldFix)를 새것부터 거꾸로 바꾼다. 다른 고침은 되돌리지 않는다. */
function revertRenames(lines, from, to) {
  let out = new Map(lines);
  for (const fix of [...NEWEST.fixes].reverse()) {
    if (fix.rename && fix.version > to && fix.version <= from) out = renamed(out, fix.rename[1], fix.rename[0]);
  }
  return out;
}

/**
 * 보내는 쪽 options.txt 에서 고른 줄을 받는 쪽 파일의 형식으로 바꾼다.
 * 받는 쪽 파일이 있으면 그 파일의 version(받는 게임보다 새 값이면 받는 게임의 데이터 버전) 형식으로, 없으면 보내는 쪽 형식으로 두고
 * (보내는 쪽 version 을 적으므로 받는 게임이 처음 읽을 때 고친다) 새 → 옛이면 이름만 바뀐 키를 되돌린다.
 * 키 값은 받는 게임의 이름표로 같은 실제 키의 이름으로 바꾸고, 받는 게임에 없는 키 줄은 빼서 skipped 로 알린다.
 * @param {Map<string, string>} lines 고른 줄 (version 줄은 빼고)
 * @param {object} options
 * @param {string | undefined} options.sourceVersion 보내는 쪽 version 줄의 값
 * @param {string | null} options.sourceMinecraft 보내는 쪽 Minecraft 버전 (모르면 null)
 * @param {string | undefined} options.targetVersion 받는 쪽 version 줄의 값
 * @param {string} options.targetMinecraft
 * @param {boolean} options.targetHasFile 받는 쪽에 options.txt 가 있는지
 * @returns {{ lines: Map<string, string>, skipped: string[] }} skipped 는 옮기지 않은 key_ 줄의 키
 */
function toTargetFormat(lines, { sourceVersion, sourceMinecraft, targetVersion, targetMinecraft, targetHasFile }) {
  const target = gameOf(targetMinecraft);
  // 보내는 쪽 version 줄이 없으면(게임은 늘 적는다) 그 프로필의 게임이 쓴 형식으로 본다. 그것도 모르면 가장 옛 형식(0)이다.
  const sourceData = javaInt(sourceVersion) ?? (sourceMinecraft === null ? 0 : gameOf(sourceMinecraft).dataVersion);
  const format = targetHasFile ? Math.min(javaInt(targetVersion) ?? target.dataVersion, target.dataVersion) : Math.min(sourceData, target.dataVersion);

  let out = new Map(lines);
  let skipped = [];
  if (sourceData < format) ({ lines: out, skipped } = applyFixes(lines, targetMinecraft, sourceData, format));
  else if (sourceData > format) out = revertRenames(lines, sourceData, format);

  // 그보다 옛 형식의 키 값은 이름이 아니라 번호 등이라 잇지 않는다 (받는 쪽 파일이 없을 때 생긴다. 받는 게임이 처음 읽을 때 고친다).
  if (format >= KEY_NAMES_FROM) {
    const from = sourceMinecraft !== null ? gameOf(sourceMinecraft).keys : sourceData >= SDL_FROM ? 'sdl' : sourceData <= GLFW_UNTIL ? 'glfw' : null;
    for (const [key, value] of out) {
      if (!isKey(key)) continue;
      const name = translateKey(value, from, target.keys);
      if (name === null) {
        out.delete(key);
        skipped.push(key);
      } else {
        out.set(key, name);
      }
    }
  }
  return { lines: out, skipped };
}

module.exports = { GAMES, applyFixes, revertRenames, toTargetFormat };
