'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { tempDir } = require('./helpers');
const {
  parseOptions,
  serializeOptions,
  mergeOptionsAcross,
  isKeyLine,
  isOptionLine,
  KEEP_FILE,
  keepBeforeVanilla,
  restoreBeforeFabric,
} = require('../../src/main/options-file');

const lines = (...l) => l.join('\n') + '\n';
const keyOf = (parsed, key) => parsed.lines.filter((l) => l.key === key).map((l) => l.value);

test('CRLF 와 : 없는 줄, 값에 : 가 든 줄을 그대로 다시 쓴다', () => {
  const text = 'version:4189\r\nlastServer:mc.example.com:25565\r\nweird line\r\n\r\nkey_key.attack:key.mouse.left\r\n';
  const parsed = parseOptions(text);
  assert.equal(parsed.eol, '\r\n');
  assert.equal(parsed.lines[1].key, 'lastServer');
  assert.equal(parsed.lines[1].value, 'mc.example.com:25565');
  assert.equal(parsed.lines[2].key, null);
  assert.equal(serializeOptions(parsed), text);
});

test('마지막 줄 끝이 없거나 BOM 이 있어도 원문과 같게 다시 쓴다', () => {
  for (const text of ['a:1\nb:2', 'a:1\nb:2\n', '\uFEFFa:1\r\nb:2', '', '\n']) {
    assert.equal(serializeOptions(parseOptions(text)), text);
  }
  assert.equal(parseOptions('\uFEFFa:1\n').lines[0].key, 'a');
});

test('isKeyLine 과 isOptionLine', () => {
  assert.equal(isKeyLine('key_key.attack'), true);
  assert.equal(isKeyLine('fov'), false);
  assert.equal(isOptionLine('fov'), true);
  for (const k of ['key_x', 'version', 'resourcePacks', 'incompatibleResourcePacks']) {
    assert.equal(isOptionLine(k), false);
  }
});

// 1.20.1 → 1.21.4 (이름표가 같고 그 사이의 고침은 이 줄들을 건드리지 않는다)
const target = () => lines('version:4189', 'fov:0.5', 'resourcePacks:["a"]', 'key_key.attack:key.mouse.right', 'onlyHere:1');
const source = () => lines('version:3465', 'fov:1.0', 'resourcePacks:["b"]', 'key_key.attack:key.mouse.left', 'key_key.new:key.keyboard.k', 'gamma:2');
const OLD_TO_NEW = { sourceMinecraft: '1.20.1', targetMinecraft: '1.21.4' };
const merge = (targetText, sourceText, pick, versions = OLD_TO_NEW) => {
  const { text, skippedKeys } = mergeOptionsAcross(targetText, sourceText, pick, versions);
  return { merged: parseOptions(text), text, skippedKeys };
};

test('조작키만 합치면 key_ 줄만 원본 값이 되고 나머지는 받는 쪽 값이다', () => {
  const { merged } = merge(target(), source(), isKeyLine);
  assert.deepEqual(keyOf(merged, 'key_key.attack'), ['key.mouse.left']);
  assert.deepEqual(keyOf(merged, 'fov'), ['0.5']);
  assert.deepEqual(keyOf(merged, 'gamma'), []);
});

test('게임 설정만 합치면 resourcePacks 와 key_ 줄은 받는 쪽 값이다', () => {
  const { merged } = merge(target(), source(), isOptionLine);
  assert.deepEqual(keyOf(merged, 'fov'), ['1.0']);
  assert.deepEqual(keyOf(merged, 'resourcePacks'), ['["a"]']);
  assert.deepEqual(keyOf(merged, 'key_key.attack'), ['key.mouse.right']);
});

test('받는 쪽에만 있는 줄은 남는다', () => {
  const { merged } = merge(target(), source(), isOptionLine);
  assert.deepEqual(keyOf(merged, 'onlyHere'), ['1']);
  assert.deepEqual(merged.lines.map((l) => l.key).slice(0, 3), ['version', 'fov', 'resourcePacks']);
});

test('원본에만 있는 고른 줄은 끝에 더해진다', () => {
  assert.equal(merge(target(), source(), isOptionLine).merged.lines.at(-1).key, 'gamma');
  assert.equal(merge(target(), source(), isKeyLine).merged.lines.at(-1).key, 'key_key.new');
});

test('받는 쪽 version 이 받는 게임의 데이터 버전이면 그대로 둔다 (보내는 쪽이 옛 버전이든 새 버전이든)', () => {
  assert.deepEqual(keyOf(merge(target(), source(), isKeyLine).merged, 'version'), ['4189']);
  const newer = lines('version:5023', 'key_key.attack:key.mouse.left');
  assert.deepEqual(keyOf(merge(source(), newer, isKeyLine, { sourceMinecraft: '26.3', targetMinecraft: '1.20.1' }).merged, 'version'), ['3465']);
});

test('받는 쪽 파일이 없으면 고른 줄과 받는 게임의 version 으로 만든다', () => {
  const { text, skippedKeys } = merge(null, source(), isKeyLine);
  assert.equal(text, lines('version:4189', 'key_key.attack:key.mouse.left', 'key_key.new:key.keyboard.k'));
  assert.deepEqual(skippedKeys, []);
});

// ---- 다른 버전끼리 ----
// fixtures/options/<버전>.txt 는 그 버전의 게임이 읽고 그대로 다시 쓰는 작은 options.txt 다 (값은 지어낸 것).
// 아래 기대값은 합친 파일을 받는 버전의 실제 게임(Options 를 읽고 저장)으로 읽혀 확인했다: "Failed to load options" 가 없고,
// 받는 쪽 파일만 읽은 결과와 다른 줄은 가져온 줄뿐이며, 가져온 줄은 아래 값 그대로 읽힌다.

const fixture = (version) => fs.readFileSync(path.join(__dirname, 'fixtures', 'options', `${version}.txt`), 'utf8').replace(/\r\n/g, '\n');
const both = (key) => isKeyLine(key) || isOptionLine(key);
const across = (sourceVersion, targetVersion, pick, { sourceText = fixture(sourceVersion), targetText = fixture(targetVersion), sourceMinecraft = sourceVersion } = {}) =>
  mergeOptionsAcross(targetText, sourceText, pick, { sourceMinecraft, targetMinecraft: targetVersion });

/** 받는 쪽 고정 파일에서 changes 의 줄만 값을 바꾸고 added 를 끝에 더한 것. */
function withLines(text, changes, added = []) {
  const out = text
    .split('\n')
    .filter(Boolean)
    .map((line) => {
      const key = line.slice(0, line.indexOf(':'));
      return key in changes ? `${key}:${changes[key]}` : line;
    });
  return lines(...out, ...added);
}
/** { attack: 'mouse.right', inventory: 'keypad.period' } → { 'key_key.attack': 'key.mouse.right', 'key_key.inventory': 'key.keyboard.keypad.period' } */
const keys = (map) =>
  Object.fromEntries(Object.entries(map).map(([name, key]) => [`key_key.${name}`, key.startsWith('mouse.') ? `key.${key}` : `key.keyboard.${key}`]));

test('1.21.4 → 26.4 조작키만: 받는 쪽 그래픽 줄과 version 은 그대로, 키는 26.4 이름으로, 26.4 에 없는 키는 받는 쪽 줄을 둔다 (조사 T1)', () => {
  const { text, skippedKeys } = across('1.21.4', '26.4', isKeyLine);
  assert.equal(
    text,
    withLines(fixture('26.4'), keys({
      attack: 'mouse.right',
      use: 'mouse.left',
      pickItem: 'mouse.5',
      inventory: 'keypad.period', // 1.21.4 keypad.decimal 과 같은 키
      playerlist: 'application', // 1.21.4 menu
      chat: 'world.1', // 1.21.4 world.2
      swapOffhand: 'g',
      togglePerspective: 'f6',
      otherPlayers: 'o', // 1.21.4 socialInteractions (26.4 에서 이름이 바뀌었다)
    })),
  );
  assert.deepEqual(skippedKeys, ['key.drop']); // f25
});

test('1.21.4 → 26.4 게임 설정: graphicsMode 로 그래픽 분리 넷과 프리셋을 쓰고, 가져오지 않은 그래픽 API 는 그대로', () => {
  const { text, skippedKeys } = across('1.21.4', '26.4', isOptionLine);
  assert.equal(
    text,
    withLines(
      fixture('26.4'),
      { graphicsPreset: 'custom', cutoutLeaves: 'true', weatherRadius: '10', vignette: 'true', improvedTransparency: 'true', menuBackgroundBlurriness: '2', renderDistance: '8', soundCategory_master: '0.2' },
      ['graphicsMode:2'],
    ),
  );
  assert.deepEqual(skippedKeys, []);
});

test('26.3 → 26.4 조작키만: 그래픽 API 는 그대로, socialInteractions 는 otherPlayers 로 (조사 T2)', () => {
  const { text } = across('26.3', '26.4', isKeyLine);
  assert.equal(text, withLines(fixture('26.4'), keys({ use: 'mouse.right', chat: 't', otherPlayers: 'lang2' })));
});

test('26.3 → 26.4 게임 설정: 가져오는 그래픽 API 줄은 26.4 의 고침대로 default 가 된다', () => {
  const { text } = across('26.3', '26.4', isOptionLine);
  assert.equal(
    text,
    withLines(fixture('26.4'), {
      graphicsPreset: '"custom"',
      preferredGraphicsBackend: 'default',
      vignette: 'true',
      improvedTransparency: 'true',
      menuBackgroundBlurriness: '3',
      renderDistance: '10',
      soundCategory_master: '0.3',
    }),
  );
});

test('26.4 → 1.21.4 조작키와 게임 설정: 1.21.4 에 없는 키는 받는 쪽 줄을 두고 알린다, 그 뒤의 설정도 그대로 읽힌다 (조사 T3, P5)', () => {
  const { text, skippedKeys } = across('26.4', '1.21.4', both);
  assert.equal(
    text,
    withLines(
      fixture('1.21.4'),
      {
        menuBackgroundBlurriness: '1',
        renderDistance: '12',
        soundCategory_master: '0.4',
        ...keys({
          attack: 'mouse.left',
          use: 'mouse.5',
          pickItem: 'keypad.decimal', // 26.4 keypad.period
          inventory: 'e',
          playerlist: 'tab',
          chat: 'y',
          swapOffhand: 'menu', // 26.4 application
          togglePerspective: 'world.2', // 26.4 world.1
          socialInteractions: 'i', // 26.4 otherPlayers
        }),
      },
      ['graphicsPreset:"fast"', 'preferredGraphicsBackend:"vulkan"', 'cutoutLeaves:false', 'weatherRadius:5', 'vignette:false', 'improvedTransparency:false'],
    ),
  );
  assert.deepEqual(skippedKeys, ['key.drop']); // lang1
});

test('26.3 → 1.21.4 조작키만: 1.21.4 에 없는 키가 둘이면 둘 다 알린다', () => {
  const { text, skippedKeys } = across('26.3', '1.21.4', isKeyLine);
  assert.equal(
    text,
    withLines(fixture('1.21.4'), keys({ attack: 'mouse.left', use: 'mouse.right', pickItem: 'keypad.decimal', inventory: 'e', playerlist: 'tab', chat: 't', swapOffhand: 'menu', togglePerspective: 'world.2' })),
  );
  assert.deepEqual(skippedKeys, ['key.drop', 'key.socialInteractions']); // lang1, lang2
});

test('1.20.1 → 1.21.4 조작키만: 받는 쪽 메뉴 흐림은 그대로 (조사 T4)', () => {
  const { text, skippedKeys } = across('1.20.1', '1.21.4', isKeyLine);
  assert.equal(
    text,
    withLines(fixture('1.21.4'), keys({ attack: 'mouse.left', use: 'mouse.4', pickItem: 'mouse.middle', swapOffhand: 'f', togglePerspective: 'f5', socialInteractions: 'p' })),
  );
  assert.deepEqual(skippedKeys, []);
});

test('1.20.1 → 26.4 조작키만: 받는 쪽 메뉴 흐림과 그래픽 줄은 그대로 (조사 T4)', () => {
  const { text, skippedKeys } = across('1.20.1', '26.4', isKeyLine);
  assert.equal(
    text,
    withLines(fixture('26.4'), keys({ use: 'mouse.4', pickItem: 'mouse.middle', inventory: 'keypad.period', playerlist: 'application', chat: 'world.1', swapOffhand: 'f', togglePerspective: 'f5', otherPlayers: 'p' })),
  );
  assert.deepEqual(skippedKeys, ['key.drop']);
});

test('26.4 → 26.3 조작키만: otherPlayers 는 26.3 이름 socialInteractions 로', () => {
  const { text, skippedKeys } = across('26.4', '26.3', isKeyLine);
  assert.equal(text, withLines(fixture('26.3'), keys({ use: 'mouse.5', chat: 'y', socialInteractions: 'i' })));
  assert.deepEqual(skippedKeys, []);
});

test('26.4 → 26.4.1 새 프로필: 조작키와 게임 설정이 그대로 가고 version 만 26.4.1 의 것이다', () => {
  const { text, skippedKeys } = across('26.4', '26.4.1', both, { targetText: null });
  // 리소스팩 목록은 고르지 않은 줄이다.
  const picked = fixture('26.4').split('\n').filter((line) => line && both(line.slice(0, line.indexOf(':'))));
  assert.equal(text, lines('version:5141', ...picked));
  assert.deepEqual(skippedKeys, []);
});

test('받는 쪽 파일이 없으면 받는 게임의 version 을 적고 가져오는 줄을 그 형식으로 (옛 → 새는 받는 게임의 고침까지, 새 → 옛은 키 이름만)', () => {
  const newToOld = across('26.4', '1.21.4', isKeyLine, { targetText: null });
  assert.equal(
    newToOld.text,
    lines(
      'version:4189',
      'key_key.attack:key.mouse.left',
      'key_key.use:key.mouse.5',
      'key_key.pickItem:key.keyboard.keypad.decimal',
      'key_key.inventory:key.keyboard.e',
      'key_key.playerlist:key.keyboard.tab',
      'key_key.chat:key.keyboard.y',
      'key_key.swapOffhand:key.keyboard.menu',
      'key_key.togglePerspective:key.keyboard.world.2',
      'key_key.socialInteractions:key.keyboard.i',
    ),
  );
  assert.deepEqual(newToOld.skippedKeys, ['key.drop']);

  // 조작키만 가져오면 그래픽 줄을 만들지 않는다 (예전처럼 4189 를 적으면 26.4 가 처음 읽을 때 그래픽 프리셋을 custom 으로 바꿨다)
  const oldToNew = across('1.21.4', '26.4', isKeyLine, { targetText: null });
  assert.equal(
    oldToNew.text,
    lines(
      'version:5136',
      'key_key.attack:key.mouse.right',
      'key_key.use:key.mouse.left',
      'key_key.pickItem:key.mouse.5',
      'key_key.inventory:key.keyboard.keypad.period',
      'key_key.playerlist:key.keyboard.application',
      'key_key.chat:key.keyboard.world.1',
      'key_key.swapOffhand:key.keyboard.g',
      'key_key.togglePerspective:key.keyboard.f6',
      'key_key.otherPlayers:key.keyboard.o', // 26.4 의 5121 고침
    ),
  );
  assert.deepEqual(oldToNew.skippedKeys, ['key.drop']);
});

test('새 26.4 프로필에 옛 버전의 조작키를 가져온 뒤 26.3 의 게임 설정을 가져와도 26.4 의 version 이라 고른 값을 게임이 다시 고치지 않는다', () => {
  // 예전에는 첫 가져오기가 1.21.4(4189)나 1.20.1(3465)의 version 을 남겨서, 두 번째에 가져온 그래픽 분리 값을 26.4 가 처음 읽을 때
  // '멋짐' 값으로 바꾸고 그래픽 API 를 default 로 되돌렸다 (3465 면 메뉴 흐림 3 도 3943 고침으로 30 이 됐다).
  // 그래픽 API 줄은 26.3 → 26.4 를 바로 가져올 때와 같게 26.4 의 고침(5117)대로 default 다.
  const settings = lines(
    'graphicsPreset:"custom"',
    'preferredGraphicsBackend:default',
    'cutoutLeaves:false',
    'weatherRadius:5',
    'vignette:true',
    'improvedTransparency:true',
    'menuBackgroundBlurriness:3',
    'renderDistance:10',
    'soundCategory_master:0.3',
  );
  for (const first of ['1.21.4', '1.20.1']) {
    const keysOnly = across(first, '26.4', isKeyLine, { targetText: null });
    assert.equal(keysOnly.text.split('\n')[0], 'version:5136', first);
    assert.equal(across('26.3', '26.4', isOptionLine, { targetText: keysOnly.text }).text, keysOnly.text + settings, first);
  }
});

test('받는 쪽 version 이 받는 게임보다 옛 값이면 받는 쪽 줄을 그 게임이 읽을 때처럼 먼저 올리고 받는 게임의 version 을 적는다', () => {
  // 예전 런처가 새 26.4 프로필에 1.21.4 의 조작키를 가져와 남긴 것 같은 파일 (version 4189, graphicsMode 줄 없음)
  const stale = lines('version:4189', 'renderDistance:7', 'key_key.attack:key.mouse.right', 'key_key.socialInteractions:key.keyboard.o');
  const sourceText = lines('version:5023', 'key_key.attack:key.keyboard.lang2');
  const { text, skippedKeys } = across('26.3', '26.4', isKeyLine, { sourceText, targetText: stale });
  // 26.4 가 받는 쪽 파일만 읽을 때와 같다 (실제 게임으로 확인): graphicsMode 가 없어 그래픽 분리 넷은 '멋짐' 값, 프리셋은 custom,
  // 그래픽 API 는 default, socialInteractions 는 otherPlayers. 이름이 바뀐 줄과 새로 생긴 줄은 끝에 더한다.
  assert.equal(
    text,
    lines(
      'version:5136',
      'renderDistance:7',
      'key_key.attack:key.keyboard.lang2',
      'key_key.otherPlayers:key.keyboard.o',
      'cutoutLeaves:true',
      'weatherRadius:10',
      'vignette:true',
      'improvedTransparency:false',
      'graphicsPreset:custom',
      'preferredGraphicsBackend:default',
    ),
  );
  assert.deepEqual(skippedKeys, []);
});

test('받는 쪽 파일에 version 줄이 없으면 받는 게임의 형식으로 보고 받는 게임의 version 을 맨 위에 더한다', () => {
  // 게임은 version 줄이 없는 파일을 0 부터 모두 다시 고친다 (이름으로 적은 키 값에서 파일 전체를 읽지 못한다)
  const sourceText = lines('version:4189', 'key_key.attack:key.keyboard.keypad.decimal');
  const noVersion = lines('renderDistance:7', 'key_key.attack:key.mouse.right', 'key_key.otherPlayers:key.keyboard.o');
  assert.equal(
    across('1.21.4', '26.4', isKeyLine, { sourceText, targetText: noVersion }).text,
    lines('version:5136', 'renderDistance:7', 'key_key.attack:key.keyboard.keypad.period', 'key_key.otherPlayers:key.keyboard.o'),
  );
  // 읽지 못하는 version 줄(게임은 0 으로 읽는다)도 없는 것처럼 보고, 그 줄을 받는 게임의 version 으로 바꾼다
  const unreadable = lines('renderDistance:7', 'version:4189.0', 'key_key.attack:key.mouse.right');
  assert.equal(
    across('1.21.4', '26.4', isKeyLine, { sourceText, targetText: unreadable }).text,
    lines('renderDistance:7', 'version:5136', 'key_key.attack:key.keyboard.keypad.period'),
  );
});

test('받는 쪽 version 이 받는 게임보다 새 값이면 지금까지처럼 그 version 을 두고 가져오는 줄만 받는 게임의 형식으로 바꾼다', () => {
  const newer = withLines(fixture('1.21.4'), { version: '4300' });
  const { text, skippedKeys } = across('26.4', '1.21.4', isKeyLine, { targetText: newer });
  assert.equal(
    text,
    withLines(newer, keys({
      attack: 'mouse.left',
      use: 'mouse.5',
      pickItem: 'keypad.decimal',
      inventory: 'e',
      playerlist: 'tab',
      chat: 'y',
      swapOffhand: 'menu',
      togglePerspective: 'world.2',
      socialInteractions: 'i',
    })),
  );
  assert.deepEqual(skippedKeys, ['key.drop']);
});

test('보내는 쪽에 version 줄이 없으면 그 프로필의 게임이 쓴 형식으로 본다', () => {
  const sourceText = lines('key_key.attack:key.keyboard.f', 'key_key.drop:key.keyboard.lang1');
  const { text, skippedKeys } = across('26.3', '1.21.4', isKeyLine, { sourceText });
  assert.equal(text, withLines(fixture('1.21.4'), keys({ attack: 'f' })));
  assert.deepEqual(skippedKeys, ['key.drop']);
});

test('보내는 쪽 Minecraft 버전을 모르면 데이터 버전으로 이름표를 정한다 (26.3 이상은 SDL, 1.21.4 이하는 GLFW)', () => {
  assert.deepEqual(across('26.4', '1.21.4', both, { sourceMinecraft: null }), across('26.4', '1.21.4', both));
  assert.deepEqual(across('1.21.4', '26.4', isKeyLine, { sourceMinecraft: null }), across('1.21.4', '26.4', isKeyLine));
});

test('보내는 쪽 버전을 모르고 데이터 버전이 1.21.4 와 26.3 사이면 잇지 않고 받는 쪽 이름표에 있는 이름만 가져온다', () => {
  const sourceText = lines(
    'version:4440',
    'key_key.attack:key.mouse.middle',
    'key_key.inventory:key.keyboard.keypad.decimal',
    'key_key.playerlist:key.keyboard.menu',
    'key_key.drop:key.keyboard.f25',
    'key_key.chat:key.keyboard.65',
  );
  const toSdl = across(null, '26.4', isKeyLine, { sourceText, sourceMinecraft: null });
  assert.equal(toSdl.text, withLines(fixture('26.4'), keys({ attack: 'mouse.middle', inventory: 'keypad.decimal', playerlist: 'menu' })));
  assert.deepEqual(toSdl.skippedKeys, ['key.drop', 'key.chat']);
  const toGlfw = across(null, '1.21.4', isKeyLine, { sourceText, sourceMinecraft: null });
  assert.equal(toGlfw.text, withLines(fixture('1.21.4'), keys({ attack: 'mouse.middle' })));
  assert.deepEqual(toGlfw.skippedKeys, ['key.chat']);
});

test('보내는 쪽 버전을 모르고 version 줄이 없는 옛 파일(LWJGL 2 숫자 키)은 0 부터 받는 버전의 고침을 모두 쓴다', () => {
  const sourceText = lines(
    'fancyGraphics:false',
    'lang:en_US',
    'chatOpacity:1.0',
    'key_key.attack:-100',
    'key_key.forward:17',
    'key_key.inventory:83',
    'key_key.chat:20',
    'key_key.socialInteractions:25',
  );
  const toSdl = across(null, '26.4', both, { sourceText, sourceMinecraft: null });
  assert.equal(
    toSdl.text,
    withLines(
      fixture('26.4'),
      { graphicsPreset: 'custom', ...keys({ attack: 'mouse.left', inventory: 'keypad.period', chat: 't', otherPlayers: 'p' }) },
      ['graphicsMode:0', 'lang:en_us', 'chatOpacity:1.0', 'key_key.forward:key.keyboard.w', 'textBackgroundOpacity:0.5'],
    ),
  );
  assert.deepEqual(toSdl.skippedKeys, []);
  const toGlfw = across(null, '1.21.4', both, { sourceText, sourceMinecraft: null });
  assert.equal(
    toGlfw.text,
    withLines(fixture('1.21.4'), { graphicsMode: '0', ...keys({ attack: 'mouse.left', chat: 't', socialInteractions: 'p' }) }, [
      'lang:en_us',
      'chatOpacity:1.0',
      'key_key.forward:key.keyboard.w',
      'textBackgroundOpacity:0.5',
    ]),
  );
});

test('받는 쪽 파일이 없고 보내는 쪽이 키 값을 이름으로 쓰기 전(1446 전)의 파일이어도 받는 게임의 형식으로 바꿔 만든다', () => {
  const sourceText = lines('fancyGraphics:false', 'lang:en_US', 'chatOpacity:1.0', 'key_key.attack:-100', 'key_key.forward:17', 'key_key.inventory:83');
  assert.deepEqual(across(null, '26.4', both, { sourceText, targetText: null, sourceMinecraft: null }), {
    text: lines(
      'version:5136',
      'graphicsMode:0',
      'lang:en_us',
      'chatOpacity:1.0',
      'key_key.attack:key.mouse.left',
      'key_key.forward:key.keyboard.w',
      'key_key.inventory:key.keyboard.keypad.period',
      'textBackgroundOpacity:0.5',
      'cutoutLeaves:false',
      'weatherRadius:5',
      'vignette:false',
      'improvedTransparency:false',
      'graphicsPreset:custom',
    ),
    skippedKeys: [],
  });
  assert.deepEqual(across(null, '1.21.4', both, { sourceText, targetText: null, sourceMinecraft: null }), {
    text: lines(
      'version:4189',
      'graphicsMode:0',
      'lang:en_us',
      'chatOpacity:1.0',
      'key_key.attack:key.mouse.left',
      'key_key.forward:key.keyboard.w',
      'key_key.inventory:key.keyboard.keypad.decimal',
      'textBackgroundOpacity:0.5',
    ),
    skippedKeys: [],
  });
});

test('옛 → 새 메뉴 흐림: 가져오는 메뉴 흐림 줄만 받는 버전 형식으로 고친다', () => {
  // 1.20.5·1.20.6 의 메뉴 흐림은 0~1 의 실수였다 (3943 에서 0~10 의 정수로 바뀌었다)
  const sourceText = lines('version:3839', 'menuBackgroundBlurriness:0.35', 'renderDistance:9', 'key_key.attack:key.mouse.middle');
  const options = across(null, '1.21.4', isOptionLine, { sourceText, sourceMinecraft: null });
  assert.equal(options.text, withLines(fixture('1.21.4'), { menuBackgroundBlurriness: '4', renderDistance: '9' }));
  const keysOnly = across(null, '1.21.4', isKeyLine, { sourceText, sourceMinecraft: null });
  assert.equal(keysOnly.text, withLines(fixture('1.21.4'), keys({ attack: 'mouse.middle' })));
});

test('버전 표에 없는 Minecraft 버전이면 합치지 않는다', () => {
  assert.throws(() => mergeOptionsAcross(target(), source(), isKeyLine, { sourceMinecraft: '1.20.1', targetMinecraft: '1.19.2' }), /Minecraft 1\.19\.2/);
  assert.throws(() => mergeOptionsAcross(target(), source(), isKeyLine, { sourceMinecraft: '1.19.2', targetMinecraft: '1.21.4' }), /Minecraft 1\.19\.2/);
});

test('바닐라 실행 전 보관본을 만들고, 이미 있으면 덮어쓰지 않는다', async (t) => {
  const dir = path.join(tempDir(t), '한글 폴더');
  fs.mkdirSync(dir);
  const options = path.join(dir, 'options.txt');
  fs.writeFileSync(options, lines('fov:1', 'key_key.cafeteria.zoom:key.keyboard.c'));
  assert.equal(await keepBeforeVanilla(dir), true);
  const keep = path.join(dir, KEEP_FILE);
  assert.equal(fs.readFileSync(keep, 'utf8'), lines('key_key.cafeteria.zoom:key.keyboard.c'));

  fs.writeFileSync(options, lines('fov:1'));
  assert.equal(await keepBeforeVanilla(dir), false);
  assert.equal(fs.readFileSync(keep, 'utf8'), lines('key_key.cafeteria.zoom:key.keyboard.c'));
});

test('Fabric 실행 전 지금 파일에 없는 키만 되살리고 같은 키는 지금 값을 둔다', async (t) => {
  const dir = path.join(tempDir(t), '한글 폴더');
  fs.mkdirSync(dir);
  fs.writeFileSync(path.join(dir, KEEP_FILE), lines('key_key.cafeteria.zoom:key.keyboard.c', 'key_key.attack:key.mouse.left'));
  fs.writeFileSync(path.join(dir, 'options.txt'), lines('fov:1', 'key_key.attack:key.mouse.right'));
  assert.equal(await restoreBeforeFabric(dir), 1);
  assert.equal(
    fs.readFileSync(path.join(dir, 'options.txt'), 'utf8'),
    lines('fov:1', 'key_key.attack:key.mouse.right', 'key_key.cafeteria.zoom:key.keyboard.c'),
  );
  assert.equal(fs.existsSync(path.join(dir, KEEP_FILE)), false);
});

test('options.txt 가 없으면 보관본의 key_ 줄로 새로 만든다', async (t) => {
  const dir = tempDir(t);
  fs.writeFileSync(path.join(dir, KEEP_FILE), lines('key_a:1', 'key_b:2'));
  assert.equal(await restoreBeforeFabric(dir), 2);
  assert.equal(fs.readFileSync(path.join(dir, 'options.txt'), 'utf8'), lines('key_a:1', 'key_b:2'));
  assert.equal(fs.existsSync(path.join(dir, KEEP_FILE)), false);
});

test('되살릴 줄이 없어도 보관본은 지운다', async (t) => {
  const dir = tempDir(t);
  fs.writeFileSync(path.join(dir, KEEP_FILE), lines('key_a:1'));
  fs.writeFileSync(path.join(dir, 'options.txt'), lines('key_a:2'));
  assert.equal(await restoreBeforeFabric(dir), 0);
  assert.equal(fs.existsSync(path.join(dir, KEEP_FILE)), false);
});

test('보관본이 없으면 아무것도 하지 않는다', async (t) => {
  const dir = tempDir(t);
  fs.writeFileSync(path.join(dir, 'options.txt'), lines('fov:1'));
  assert.equal(await restoreBeforeFabric(dir), 0);
  assert.equal(fs.readFileSync(path.join(dir, 'options.txt'), 'utf8'), lines('fov:1'));
  assert.equal(await keepBeforeVanilla(path.join(dir, 'none')), false);
});
