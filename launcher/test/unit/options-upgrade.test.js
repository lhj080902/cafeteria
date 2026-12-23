'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { SUPPORTED_MINECRAFT } = require('../../src/main/constants');
const { GAMES, applyFixes, revertRenames } = require('../../src/main/options-upgrade');

const fixture = (name) =>
  fs
    .readFileSync(path.join(__dirname, 'fixtures', 'options-upgrade', name), 'utf8')
    .split(/\r?\n/)
    .filter((line) => line !== '' && !line.startsWith('#'));
const toMap = (lines) => new Map(lines.map((line) => [line.slice(0, line.indexOf(':')), line.slice(line.indexOf(':') + 1)]));
const sorted = (map) => [...map].map(([key, value]) => `${key}:${value}`).sort((a, b) => (a.split(':')[0] < b.split(':')[0] ? -1 : 1));

test('지원하는 Minecraft 버전마다 데이터 버전과 키 이름표가 있다', () => {
  assert.deepEqual(Object.keys(GAMES).sort(), [...SUPPORTED_MINECRAFT].sort());
  assert.deepEqual(
    Object.fromEntries(Object.entries(GAMES).map(([version, game]) => [version, [game.dataVersion, game.keys]])),
    { '1.20.1': [3465, 'glfw'], '1.21.4': [4189, 'glfw'], '26.3': [5023, 'sdl'], '26.4': [5136, 'sdl'], '26.4.1': [5141, 'sdl'] },
  );
});

test('받는 게임마다의 고침 목록은 그 게임의 DataFixers 에 OPTIONS 로 등록된 고침 그대로다', () => {
  // 각 게임 jar 의 DataFixers 에서 뽑은 차례 그대로. 1.20.1·1.21.4 의 2556 은 DataFixers 가 아니라 Options.load 가 하는 바꿈이다.
  const upTo3319 = (fancyGraphics) => [
    [505, 'OptionsForceVBOFix'],
    [816, 'OptionsLowerCaseLanguageFix'],
    [1344, 'OptionsKeyLwjgl3Fix'],
    [1446, 'OptionsKeyTranslationFix'],
    [1936, 'OptionsAddTextBackgroundFix'],
    [2556, fancyGraphics],
    [2558, 'OptionsRenameFieldFix key_key.swapHands → key_key.swapOffhand'],
    [3201, 'OptionsProgrammerArtFix'],
    [3214, 'OptionsAmbientOcclusionFix'],
    [3319, 'OptionsAccessibilityOnboardFix'],
  ];
  const split = [
    [4651, 'OptionsGraphicsModeSplitFix cutoutLeaves'],
    [4651, 'OptionsGraphicsModeSplitFix weatherRadius'],
    [4651, 'OptionsGraphicsModeSplitFix vignette'],
    [4651, 'OptionsGraphicsModeSplitFix improvedTransparency'],
    [4651, 'OptionsSetGraphicsPresetToCustomFix'],
    [4661, 'OptionsMusicToastFix'],
  ];
  const list = (version) => GAMES[version].fixes.map((fix) => [fix.version, fix.name]);
  const load = 'Options.load: fancyGraphics → graphicsMode';
  assert.deepEqual(list('1.20.1'), upTo3319(load));
  assert.deepEqual(list('1.21.4'), [...upTo3319(load), [3943, 'OptionsMenuBlurrinessFix']]);
  const fancy = 'OptionsFancyGraphicsToGraphicsModeFix';
  assert.deepEqual(list('26.3'), [...upTo3319(fancy), [3943, 'OptionsMenuBlurrinessFix'], ...split, [4892, 'OptionsForceDefaultGraphicsApiFix']]);
  assert.deepEqual(list('26.4'), [
    ...upTo3319(fancy),
    [3943, 'OptionsMenuBlurrinessFix'],
    ...split,
    [5117, 'OptionsForceDefaultGraphicsApiFix'],
    [5121, 'OptionsRenameFieldFix key_key.socialInteractions → key_key.otherPlayers'],
  ]);
  assert.deepEqual(list('26.4.1'), list('26.4'), '26.4.1 이 더한 고침은 청크 것 하나뿐이다');
});

test('모든 고침이 읽는 줄이 있는 옛 파일을 고친 값은 실제 게임의 DataFixers 와 같다', () => {
  // old.<버전>.txt 는 old.txt 를 그 게임의 DataFixers 로 0 에서 그 게임의 데이터 버전까지 고친 결과다 (게임이 문자열로 읽는 값, 키 순서).
  for (const version of SUPPORTED_MINECRAFT) {
    for (const wholeFile of [false, true]) {
      const { lines, skipped } = applyFixes(toMap(fixture('old.txt')), version, 0, GAMES[version].dataVersion, { wholeFile });
      assert.deepEqual(skipped, [], `${version} ${wholeFile}`);
      assert.deepEqual(sorted(lines), fixture(`old.${version}.txt`), `${version} ${wholeFile}`);
    }
  }
});

test('받는 쪽 파일 전체를 올릴 때(wholeFile)는 게임이 늘 쓰는 줄을 그 줄이 없어도 실제 게임처럼 쓴다', () => {
  // 실제 게임의 DataFixers 로 from 부터 그 게임의 데이터 버전까지 고친 결과. graphicsMode 가 없으면 그래픽 분리 넷은 '멋짐' 값이다.
  const fancy = ['cutoutLeaves:true', 'graphicsPreset:custom', 'improvedTransparency:false', 'vignette:true', 'weatherRadius:10'];
  const keyed = () => new Map([['renderDistance', '8'], ['key_key.socialInteractions', 'key.keyboard.p']]);
  const plain = () => new Map([['renderDistance', '8']]);
  const cases = [
    ['26.4', 4189, keyed(), [...fancy, 'key_key.otherPlayers:key.keyboard.p', 'preferredGraphicsBackend:default', 'renderDistance:8']],
    ['26.3', 4189, keyed(), [...fancy, 'key_key.socialInteractions:key.keyboard.p', 'preferredGraphicsBackend:default', 'renderDistance:8']],
    ['26.4', 5023, keyed(), ['key_key.otherPlayers:key.keyboard.p', 'preferredGraphicsBackend:default', 'renderDistance:8']],
    ['1.21.4', 3300, keyed(), ['key_key.socialInteractions:key.keyboard.p', 'onboardAccessibility:false', 'renderDistance:8']],
    ['1.20.1', 3105, keyed(), ['key_key.socialInteractions:key.keyboard.p', 'onboardAccessibility:false', 'renderDistance:8']],
    ['1.20.1', 0, plain(), ['onboardAccessibility:false', 'renderDistance:8', 'useVbo:true']],
    ['1.21.4', 0, plain(), ['onboardAccessibility:false', 'renderDistance:8', 'useVbo:true']],
    ['26.3', 0, plain(), [...fancy, 'onboardAccessibility:false', 'preferredGraphicsBackend:default', 'renderDistance:8', 'useVbo:true']],
    ['26.4', 0, plain(), [...fancy, 'onboardAccessibility:false', 'preferredGraphicsBackend:default', 'renderDistance:8', 'useVbo:true']],
    ['26.4.1', 5023, keyed(), ['key_key.otherPlayers:key.keyboard.p', 'preferredGraphicsBackend:default', 'renderDistance:8']],
    ['26.4.1', 5136, keyed(), ['key_key.socialInteractions:key.keyboard.p', 'renderDistance:8']],
  ];
  for (const [version, from, input, expected] of cases) {
    const { lines } = applyFixes(input, version, from, GAMES[version].dataVersion, { wholeFile: true });
    assert.deepEqual(sorted(lines), [...expected].sort((a, b) => (a.split(':')[0] < b.split(':')[0] ? -1 : 1)), `${version} ${from}`);
  }
});

test('LWJGL 2 의 숫자 키 값은 실제 게임의 고침(1344)과 같은 이름이 된다', () => {
  for (const line of fixture('lwjgl2.txt')) {
    const [code, name] = line.split(' ');
    const { lines } = applyFixes(new Map([['key_x', code]]), '1.21.4', 0, 1344);
    assert.equal(lines.get('key_x'), name, code);
  }
});

test('보내는 쪽 데이터 버전보다 크고 받는 쪽 데이터 버전 이하인 고침만 쓴다', () => {
  const input = () =>
    new Map([
      ['menuBackgroundBlurriness', '0.35'],
      ['preferredGraphicsBackend', '"vulkan"'],
      ['graphicsMode', '0'],
      ['key_key.socialInteractions', 'key.keyboard.p'],
    ]);
  // 실제 게임의 DataFixers 로 from 부터 그 게임의 데이터 버전까지 고친 결과
  const split = ['cutoutLeaves:false', 'graphicsPreset:custom', 'improvedTransparency:false', 'vignette:false', 'weatherRadius:5'];
  const cases = [
    ['1.21.4', 3942, ['graphicsMode:0', 'key_key.socialInteractions:key.keyboard.p', 'menuBackgroundBlurriness:4', 'preferredGraphicsBackend:"vulkan"']],
    ['1.21.4', 3943, ['graphicsMode:0', 'key_key.socialInteractions:key.keyboard.p', 'menuBackgroundBlurriness:0.35', 'preferredGraphicsBackend:"vulkan"']],
    ['26.3', 4891, ['graphicsMode:0', 'key_key.socialInteractions:key.keyboard.p', 'menuBackgroundBlurriness:0.35', 'preferredGraphicsBackend:default']],
    ['26.3', 4892, ['graphicsMode:0', 'key_key.socialInteractions:key.keyboard.p', 'menuBackgroundBlurriness:0.35', 'preferredGraphicsBackend:"vulkan"']],
    ['26.4', 4650, [...split, 'graphicsMode:0', 'key_key.otherPlayers:key.keyboard.p', 'menuBackgroundBlurriness:0.35', 'preferredGraphicsBackend:default']],
    ['26.4', 4651, ['graphicsMode:0', 'key_key.otherPlayers:key.keyboard.p', 'menuBackgroundBlurriness:0.35', 'preferredGraphicsBackend:default']],
    ['26.4', 5117, ['graphicsMode:0', 'key_key.otherPlayers:key.keyboard.p', 'menuBackgroundBlurriness:0.35', 'preferredGraphicsBackend:"vulkan"']],
    ['26.4', 5121, ['graphicsMode:0', 'key_key.socialInteractions:key.keyboard.p', 'menuBackgroundBlurriness:0.35', 'preferredGraphicsBackend:"vulkan"']],
  ];
  for (const [version, from, expected] of cases) {
    const { lines } = applyFixes(input(), version, from, GAMES[version].dataVersion);
    assert.deepEqual(sorted(lines), [...expected].sort((a, b) => (a.split(':')[0] < b.split(':')[0] ? -1 : 1)), `${version} ${from}`);
  }
});

test('가져오는 줄에만 쓸 때(기본)는 게임이 파일마다 늘 쓰는 값을 그 줄이 있을 때만 쓴다 (다른 줄을 만들지 않는다)', () => {
  // 게임은 useVbo, onboardAccessibility, preferredGraphicsBackend, 그래픽 분리 넷과 graphicsPreset 을 늘 쓰지만, 가져오지 않은 줄은 받는 쪽 값이어야 한다
  const keys = applyFixes(new Map([['key_key.socialInteractions', 'key.keyboard.p']]), '26.4', 4189, 5136);
  assert.deepEqual([...keys.lines], [['key_key.otherPlayers', 'key.keyboard.p']]);
  assert.deepEqual([...applyFixes(new Map(), '26.4', 0, 5136).lines], []);
  assert.deepEqual([...applyFixes(new Map([['renderDistance', '8']]), '26.3', 0, 5023).lines], [['renderDistance', '8']]);
});

test('fancyGraphics 는 받는 게임 모두에서 graphicsMode 가 된다 (26.x 는 DataFixers, 1.20.1·1.21.4 는 Options.load 와 같게)', () => {
  // 실제 게임으로 확인한 값: 26.x 는 DataFixers 가 graphicsMode 를 만들고 그것으로 그래픽 분리와 프리셋까지 쓴다 (게임이 늘 쓰는 줄은 빼고),
  // 1.20.1·1.21.4 는 graphicsMode 가 없는 파일을 읽을 때 fancyGraphics 로 graphicsMode 를 정한다.
  const expected = {
    true: { glfw: ['graphicsMode:1', 'renderDistance:8'], sdl: ['cutoutLeaves:true', 'graphicsMode:1', 'graphicsPreset:custom', 'improvedTransparency:false', 'renderDistance:8', 'vignette:true', 'weatherRadius:10'] },
    false: { glfw: ['graphicsMode:0', 'renderDistance:8'], sdl: ['cutoutLeaves:false', 'graphicsMode:0', 'graphicsPreset:custom', 'improvedTransparency:false', 'renderDistance:8', 'vignette:false', 'weatherRadius:5'] },
  };
  for (const version of SUPPORTED_MINECRAFT) {
    for (const value of ['true', 'false']) {
      const { lines } = applyFixes(new Map([['fancyGraphics', value], ['renderDistance', '8']]), version, 0, GAMES[version].dataVersion);
      assert.deepEqual(sorted(lines), expected[value][GAMES[version].keys], `${version} ${value}`);
    }
  }
});

test('1344 보다 옛 파일에서 숫자가 아닌 키 값은 그 줄만 빼고 알린다 (게임은 파일 전체를 읽지 못한다)', () => {
  const { lines, skipped } = applyFixes(new Map([['key_key.attack', 'key.mouse.left'], ['key_key.jump', '57'], ['fov', '0.5']]), '26.4', 0, 5136);
  assert.deepEqual(skipped, ['key_key.attack']);
  assert.deepEqual([...lines], [['key_key.jump', 'key.keyboard.space'], ['fov', '0.5']]);
});

test('메뉴 흐림 고침은 자바 float 로 계산하고, 읽지 못하는 값은 5', () => {
  // 실제 게임의 고침으로 확인한 값
  for (const [value, expected] of [['0.35', '4'], ['0.05', '1'], ['0.25', '3'], ['0.45', '5'], ['0.15', '2'], ['0.95', '10'], ['abc', '5']]) {
    const { lines } = applyFixes(new Map([['menuBackgroundBlurriness', value]]), '26.4', 3900, 5136);
    assert.equal(lines.get('menuBackgroundBlurriness'), expected, value);
  }
});

test('새 버전에서 옛 버전으로는 이름이 바뀐 키만 되돌리고, 다른 줄은 그대로 둔다', () => {
  const input = () => new Map([['key_key.otherPlayers', 'key.keyboard.i'], ['graphicsPreset', '"fast"'], ['key_key.swapOffhand', 'key.keyboard.f']]);
  assert.deepEqual([...revertRenames(input(), 5136, 5023)], [['key_key.socialInteractions', 'key.keyboard.i'], ['graphicsPreset', '"fast"'], ['key_key.swapOffhand', 'key.keyboard.f']]);
  assert.deepEqual([...revertRenames(input(), 5136, 5121)], [...input()], '5121 은 받는 쪽도 아는 이름');
  assert.deepEqual([...revertRenames(input(), 5136, 2557)].map(([key]) => key), ['key_key.socialInteractions', 'graphicsPreset', 'key_key.swapHands']);
});
