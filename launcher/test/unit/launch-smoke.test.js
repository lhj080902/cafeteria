'use strict';

// 실행 확인 스크립트(test/smoke/launch-smoke.js)의 로그 판단. 게임은 켜지 않는다. 로그 문구는 실제 CI 로그에서 옮겼다.
const assert = require('node:assert/strict');
const { test } = require('node:test');
const { evaluate } = require('../smoke/launch-smoke');
const { files: PERFORMANCE_FILES } = require('../../src/main/performance-mods.json');
const { pinsFor } = require('../../src/main/versions');

const START = '[01:26:02] [Render thread/INFO]: Setting user: CafeteriaCI';
const LOADED = '[01:26:14] [Render thread/INFO]: Created: 1024x512x4 minecraft:textures/atlas/blocks.png-atlas';
/** 리소스를 다 불러온 뒤에도 켜져 있다가 끈 게임 */
const STAYED = { exit: null, stopped: true };

const logs = (latest, more = {}) => ({ latest: latest.map((line) => `${line}\r\n`).join(''), stderr: '', crashes: [], ...more });
const cell = (minecraft, loader) => ({ minecraft, loader, optifine: pinsFor(minecraft, loader).optifine });
const failed = (checks) => checks.filter((check) => !check.ok).map((check) => check.name);
/** 그 버전에 런처가 넣는 성능 모드가 모드 목록에 나온 줄 */
const performance = (minecraft) => Object.keys(PERFORMANCE_FILES[minecraft]).map((id) => `- ${id} 1.0.0`);
const modList = (...mods) => [`[01:25:52] [main/INFO]: Loading ${mods.length} mods:`, ...mods.map((mod) => `\t${mod}`)];

test('바닐라: 게임 시작, 리소스를 다 불러온 줄, 첫 화면까지 켜져 있다가 끄면 통과하고 근거 줄을 돌려준다', () => {
  const checks = evaluate(logs([START, LOADED]), cell('1.21.4', 'vanilla'), STAYED);

  assert.deepEqual(failed(checks), []);
  assert.deepEqual(
    checks.map((check) => check.name),
    ['게임 시작 (Setting user: CafeteriaCI)', '리소스를 다 불러옴', '첫 화면까지 켜져 있음', '게임을 끔', '클래스·Java 버전 오류 없음'],
  );
  assert.equal(checks[0].line, START);
  assert.equal(checks[1].line, LOADED);
});

test('"Setting user" 줄이 없거나 다른 이름이면 게임 시작이 실패한다', () => {
  assert.deepEqual(failed(evaluate(logs([LOADED]), cell('1.20.1', 'vanilla'), STAYED)), ['게임 시작 (Setting user: CafeteriaCI)']);
  const other = '[01:26:02] [Render thread/INFO]: Setting user: CafeteriaCIX';
  assert.deepEqual(failed(evaluate(logs([other, LOADED]), cell('1.20.1', 'vanilla'), STAYED)), ['게임 시작 (Setting user: CafeteriaCI)']);
});

test('클래스·Java 버전 오류가 latest.log·표준 오류·크래시 리포트 어디에 있어도 실패한다', () => {
  const vanilla = cell('26.3', 'vanilla');
  const fatal = (more, latest = [START, LOADED]) => evaluate(logs(latest, more), vanilla, STAYED).at(-1);

  const inLog = fatal({}, [START, LOADED, 'Caused by: java.lang.ClassNotFoundException: net.fabricmc.api.ModInitializer']);
  assert.equal(inLog.ok, false);
  assert.match(inLog.line, /ClassNotFoundException/);
  assert.equal(fatal({ stderr: 'Error: Could not find or load main class net.minecraft.client.main.Main\r\n' }).ok, false);
  assert.equal(fatal({ stderr: 'java.lang.UnsupportedClassVersionError: net/minecraft/client/main/Main has been compiled by a more recent version\n' }).ok, false);
  assert.equal(fatal({ crashes: ['Description: Initializing game\r\njava.lang.NoClassDefFoundError: org/lwjgl/glfw/GLFW\r\n'] }).ok, false);
});

test('옵티파인 Reflector 가 일부러 찾아보는 클래스가 없다는 경고는 오류가 아니다', () => {
  const probe = '[01:08:17] [Render thread/WARN]: [OptiFine] (Reflector) java.lang.ClassNotFoundException: sun.misc.SharedSecrets';
  const optifine = '[01:08:17] [Render thread/INFO]: [OptiFine] OptiFine_1.21.4_HD_U_J3';

  assert.deepEqual(failed(evaluate(logs([START, probe, optifine, LOADED]), cell('1.21.4', 'optifine'), STAYED)), []);
});

test('옵티파인 칸은 그 버전의 옵티파인 줄이 있어야 한다', () => {
  const other = '[01:08:17] [Render thread/INFO]: [OptiFine] OptiFine_1.21.4_HD_U_J3';

  assert.deepEqual(failed(evaluate(logs([START, other, LOADED]), cell('1.20.1', 'optifine'), STAYED)), ['옵티파인이 올라옴']);
});

test('Fabric 인데 모드 목록이 없으면 목록과 fabric-api, 성능 모드, cafeteria 가 실패한다', () => {
  assert.deepEqual(failed(evaluate(logs([START, LOADED]), cell('1.20.1', 'fabric'), STAYED)), ['Fabric 로더의 모드 목록', '모드 목록에 fabric-api', ...Object.keys(PERFORMANCE_FILES['1.20.1']).map((id) => `모드 목록에 ${id} (성능 모드)`), '모드 목록에 cafeteria']);
});

test('Fabric 은 성능 모드가 하나라도 올라오지 않으면 실패한다', () => {
  const mods = ['- cafeteria 1.9.1+1.21.4', '- fabric-api 0.119.4+1.21.4', ...performance('1.21.4').filter((line) => !line.includes('lithium'))];
  assert.deepEqual(failed(evaluate(logs([...modList(...mods), START, LOADED]), cell('1.21.4', 'fabric'), STAYED)), ['모드 목록에 lithium (성능 모드)']);
});

test('1.21.4 Fabric 은 모드 목록에 cafeteria 가 있어야 하고, 안에 든 모드 줄은 fabric-api 로 치지 않는다', () => {
  const fabric = cell('1.21.4', 'fabric');
  const listed = (...mods) => failed(evaluate(logs([...modList(...performance('1.21.4'), ...mods), START, LOADED]), fabric, STAYED));

  assert.deepEqual(listed('- cafeteria 1.9.1+1.21.4', '- fabric-api 0.119.4+1.21.4', '   |-- fabric-api-base 0.4.54+b47eab6b04'), []);
  assert.deepEqual(listed('- fabric-api 0.119.4+1.21.4', '- minecraft 1.21.4'), ['모드 목록에 cafeteria']);
  assert.deepEqual(listed('- cafeteria 1.9.1+1.21.4', '   |-- fabric-api-base 0.4.54+b47eab6b04'), ['모드 목록에 fabric-api']);
  // 1.20.1 도 Cafeteria 모드가 있어서 모드 목록에 cafeteria 가 있어야 한다.
  const fabric1201 = cell('1.20.1', 'fabric');
  assert.deepEqual(failed(evaluate(logs([...modList(...performance('1.20.1'), '- fabric-api 0.92.13+1.20.1'), START, LOADED]), fabric1201, STAYED)), ['모드 목록에 cafeteria']);
  assert.deepEqual(failed(evaluate(logs([...modList(...performance('1.20.1'), '- cafeteria 2.2.1+1.20.1', '- fabric-api 0.92.13+1.20.1'), START, LOADED]), fabric1201, STAYED)), []);
  // 26.3 도 Cafeteria 모드가 있어서 모드 목록에 cafeteria 가 있어야 한다.
  const fabric263 = cell('26.3', 'fabric');
  assert.deepEqual(failed(evaluate(logs([...modList(...performance('26.3'), '- fabric-api 0.168.0+26.3'), START, LOADED]), fabric263, STAYED)), ['모드 목록에 cafeteria']);
  assert.deepEqual(failed(evaluate(logs([...modList(...performance('26.3'), '- cafeteria 2.1.0+26.3', '- fabric-api 0.168.0+26.3'), START, LOADED]), fabric263, STAYED)), []);
});

test('빈 로그는 게임 시작, 리소스, 첫 화면이 모두 실패한다', () => {
  assert.deepEqual(failed(evaluate(logs([]), cell('26.3', 'vanilla'), STAYED)), ['게임 시작 (Setting user: CafeteriaCI)', '리소스를 다 불러옴', '첫 화면까지 켜져 있음']);
});

test('리소스를 다 불러오고 첫 화면까지 가기 전에 게임이 스스로 꺼지면 종료 코드와 함께 실패한다', () => {
  const before = evaluate(logs([START]), cell('26.3', 'vanilla'), { exit: 1, stopped: true });
  assert.deepEqual(failed(before), ['리소스를 다 불러옴', '첫 화면까지 켜져 있음']);
  assert.equal(before.find((check) => check.name === '첫 화면까지 켜져 있음').line, '게임이 스스로 꺼졌습니다 (종료 코드 1)');

  // 리소스를 다 불러온 줄이 있어도 기다리는 동안 꺼졌으면 실패다.
  assert.deepEqual(failed(evaluate(logs([START, LOADED]), cell('1.21.4', 'vanilla'), { exit: -1, stopped: true })), ['첫 화면까지 켜져 있음']);
});

test('게임을 끄지 못하면 실패한다', () => {
  const checks = evaluate(logs([START, LOADED]), cell('1.21.4', 'vanilla'), { exit: null, stopped: false });

  assert.deepEqual(failed(checks), ['게임을 끔']);
  assert.equal(checks.find((check) => check.name === '게임을 끔').line, '게임 프로세스가 남아 있습니다');
});
