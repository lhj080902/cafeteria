'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { test } = require('node:test');
const {
  MAX_SETTINGS_BYTES,
  SETTINGS_EXTENSION,
  applyClientSettings,
  exportClientSettings,
  exportFlow,
  hasMacroText,
  importFlow,
  readClientSettingsFile,
  validateClientSettings,
} = require('../../src/main/client-settings');
const { createBackup, listBackups } = require('../../src/main/settings-backups');
const { tempDir } = require('./helpers');

const SAMPLE = { modules: { zoom: { enabled: true, settings: { zoom_factor: 6 } } } };
/** 게임 폴더에 원래 있던 설정 (글자 그대로 비교한다). */
const OLD = '{"modules":{"fullbright":{"enabled":false}}}';
/** 남에게 받은 설정. 모듈 수가 OLD 와 다르다. */
const INCOMING = { modules: { zoom: { enabled: true, settings: { zoom_factor: 6 } }, fps: { enabled: false, x: 4, y: 8 } } };

function settingsFile(gameDir) {
  return path.join(gameDir, 'config', 'cafeteria.json');
}

/** 게임이 저장해 둔 것처럼 config/cafeteria.json 을 만든다. */
function writeGameSettings(gameDir, content) {
  fs.mkdirSync(path.dirname(settingsFile(gameDir)), { recursive: true });
  fs.writeFileSync(settingsFile(gameDir), content);
}

/** 내보낸 파일 모양의 JSON 글자. */
function exported(overrides = {}) {
  return JSON.stringify({ format: 1, type: 'cafeteria-settings', createdWith: '1.5.0', settings: SAMPLE, ...overrides });
}

/** 대화상자 대신 넣는 가짜 함수. 정해 둔 답을 돌려주고, 불릴 때마다 받은 인수를 적어 둔다. */
function recorder(answer) {
  const calls = [];
  const fn = async (...args) => {
    calls.push(args);
    return answer;
  };

  fn.calls = calls;
  return fn;
}

/** 예전 설정(OLD)이 든 게임 폴더와, 가져올 설정 파일(INCOMING)을 만든다. */
function importWorld(t) {
  const directory = tempDir(t);
  const gameDir = path.join(directory, 'game');
  const filePath = path.join(directory, `받은 설정.${SETTINGS_EXTENSION}`);
  writeGameSettings(gameDir, OLD);
  fs.writeFileSync(filePath, exported({ settings: INCOMING }));
  return { gameDir, filePath };
}

/** 게임 폴더의 설정이 그대로이고 bak 도 생기지 않았는지 확인한다. */
function assertUntouched(gameDir) {
  assert.equal(fs.readFileSync(settingsFile(gameDir), 'utf8'), OLD);
  assert.equal(fs.existsSync(`${settingsFile(gameDir)}.bak`), false);
}

/** 파일을 다루다 난 실패를 감싼 오류인지 확인한다. 화면에 가는 안내문에는 경로가 없고, 원인 코드는 details 에 남는다. */
function fileFailure(code, message) {
  return (error) => {
    assert.equal(error.code, code);
    assert.equal(error.message, message);
    assert.match(error.details.cause, /^E[A-Z]+$/);
    return true;
  };
}

test('내보낸 파일을 다른 게임 폴더에 가져오면 같은 설정이 된다', async (t) => {
  const directory = tempDir(t);
  const gameA = path.join(directory, 'a');
  const gameB = path.join(directory, 'b');
  const filePath = path.join(directory, `내 설정.${SETTINGS_EXTENSION}`);
  writeGameSettings(gameA, '{"modules":{"zoom":{"enabled":true,"settings":{"zoom_factor":6}}}}');

  const result = await exportClientSettings({ gameDir: gameA, filePath, appVersion: '1.5.0' });
  assert.deepEqual(result, { modules: 1 });

  const file = JSON.parse(fs.readFileSync(filePath, 'utf8'));
  assert.equal(file.format, 1);
  assert.equal(file.type, 'cafeteria-settings');
  assert.equal(file.createdWith, '1.5.0');

  const settings = await readClientSettingsFile(filePath);
  await applyClientSettings({ gameDir: gameB, settings, kind: 'settings-file' });
  assert.deepEqual(JSON.parse(fs.readFileSync(settingsFile(gameB), 'utf8')).modules, SAMPLE.modules);
});

test('가져올 때 기존 설정을 .bak 이 아니라 백업 하나로 남긴다', async (t) => {
  const withOld = tempDir(t);
  const old = '{"modules":{"fullbright":{"enabled":false}}}';
  writeGameSettings(withOld, old);

  assert.deepEqual(await applyClientSettings({ gameDir: withOld, settings: SAMPLE, kind: 'bundle' }), { backedUp: true });
  assert.equal(fs.existsSync(`${settingsFile(withOld)}.bak`), false);
  const list = await listBackups(withOld);
  assert.equal(list.length, 1);
  assert.equal(list[0].kind, 'bundle');
  assert.deepEqual(list[0].files, ['config/cafeteria.json']);
  assert.equal(fs.readFileSync(path.join(withOld, '.cafeteria-backups', list[0].id, 'files', 'config', 'cafeteria.json'), 'utf8'), old);
  assert.deepEqual(JSON.parse(fs.readFileSync(settingsFile(withOld), 'utf8')), SAMPLE);

  const empty = tempDir(t);
  assert.deepEqual(await applyClientSettings({ gameDir: empty, settings: SAMPLE, kind: 'settings-file' }), { backedUp: false });
  assert.equal(fs.existsSync(`${settingsFile(empty)}.bak`), false);
  assert.deepEqual(JSON.parse(fs.readFileSync(settingsFile(empty), 'utf8')), { ...SAMPLE, hinted: false });
});

test('내보낸 설정에는 사람마다 다른 값(전체 스위치, 메뉴 키를 알렸는지)이 없다', async (t) => {
  const directory = tempDir(t);
  const gameDir = path.join(directory, 'game');
  const filePath = path.join(directory, `내 설정.${SETTINGS_EXTENSION}`);
  writeGameSettings(gameDir, JSON.stringify({ enabled: false, hinted: true, ...SAMPLE }));

  assert.deepEqual(await exportClientSettings({ gameDir, filePath, appVersion: '2.4.0' }), { modules: 1 });
  // 모듈마다 있는 enabled 는 그대로 나간다.
  assert.deepEqual(JSON.parse(fs.readFileSync(filePath, 'utf8')).settings, SAMPLE);
  assert.equal(JSON.parse(fs.readFileSync(settingsFile(gameDir), 'utf8')).enabled, false, '내 파일은 그대로다');
});

test('설정을 가져와도 사람마다 다른 값(전체 스위치, 메뉴 키를 알렸는지)은 내 것 그대로다', async (t) => {
  const old = { modules: { fullbright: { enabled: false } } };
  const cases = [
    { mine: { ...old, enabled: false }, received: SAMPLE, after: { ...SAMPLE, enabled: false } },
    { mine: { ...old, enabled: false }, received: { ...SAMPLE, enabled: true }, after: { ...SAMPLE, enabled: false } },
    { mine: { ...old, enabled: true }, received: { ...SAMPLE, enabled: false }, after: { ...SAMPLE, enabled: true } },
    // 값이 없으면 켜진 것이다. 받은 것이 꺼져 있어도 생기지 않는다.
    { mine: old, received: { ...SAMPLE, enabled: false }, after: SAMPLE },
    // 설정 파일이 없던 사람은 처음 쓰는 사람이다. 게임이 메뉴 키를 한 번 알리게 한다.
    { mine: null, received: { ...SAMPLE, enabled: false }, after: { ...SAMPLE, hinted: false } },
    { mine: null, received: { ...SAMPLE, hinted: true }, after: { ...SAMPLE, hinted: false } },
    { mine: { ...old, hinted: true }, received: { ...SAMPLE, hinted: false }, after: { ...SAMPLE, hinted: true } },
    // hinted 가 생기기 전의 내 파일에는 값이 없다. 쓰던 사람이므로 그대로 둔다 (모드는 없으면 알린 것으로 본다).
    { mine: old, received: { ...SAMPLE, hinted: false }, after: SAMPLE },
    // 모드가 맨 위에 더 적어 둔 값도 내 것이 남는다.
    { mine: { ...old, hints: { menu: true } }, received: { ...SAMPLE, hints: { menu: false } }, after: { ...SAMPLE, hints: { menu: true } } },
  ];

  for (const { mine, received, after } of cases) {
    const gameDir = tempDir(t);

    if (mine) {
      writeGameSettings(gameDir, JSON.stringify(mine));
    }

    await applyClientSettings({ gameDir, settings: received, kind: 'settings-file' });
    assert.deepEqual(JSON.parse(fs.readFileSync(settingsFile(gameDir), 'utf8')), after, JSON.stringify({ mine, received }));
  }
});

test('지금 설정 파일이 깨져 있어도 설정을 가져온다', async (t) => {
  const gameDir = tempDir(t);
  writeGameSettings(gameDir, '{ 깨진 파일');
  await applyClientSettings({ gameDir, settings: SAMPLE, kind: 'settings-file' });
  assert.deepEqual(JSON.parse(fs.readFileSync(settingsFile(gameDir), 'utf8')), { ...SAMPLE, hinted: false });
});

test('백업이 다섯 개일 때 가져오기가 성공하면 가장 옛 것이 밀려난다', async (t) => {
  const dir = tempDir(t);
  writeGameSettings(dir, OLD);
  const ids = [];
  for (let i = 1; i <= 5; i += 1) ids.push(await createBackup(dir, ['config/cafeteria.json'], { kind: 'settings-file' }));
  await applyClientSettings({ gameDir: dir, settings: SAMPLE, kind: 'settings-file' });
  const list = await listBackups(dir);
  assert.equal(list.length, 5);
  assert.ok(!list.some((entry) => entry.id === ids[0]));
});

test('설정이 없으면 내보내지 않는다', async (t) => {
  const directory = tempDir(t);
  const filePath = path.join(directory, `out.${SETTINGS_EXTENSION}`);

  await assert.rejects(exportClientSettings({ gameDir: path.join(directory, 'game'), filePath, appVersion: '1.5.0' }), { code: 'NO_CLIENT_SETTINGS' });
  assert.equal(fs.existsSync(filePath), false);
});

test('깨진 설정은 내보내지 않는다', async (t) => {
  for (const content of ['{ 깨진 파일', '{"modules":[]}', 'null']) {
    const directory = tempDir(t);
    const filePath = path.join(directory, `out.${SETTINGS_EXTENSION}`);
    writeGameSettings(directory, content);

    await assert.rejects(exportClientSettings({ gameDir: directory, filePath, appVersion: '1.5.0' }), { code: 'BAD_SETTINGS_FILE' }, content);
    assert.equal(fs.existsSync(filePath), false, content);
  }
});

test('잘못된 파일은 거절한다', async (t) => {
  const directory = tempDir(t);
  const filePath = path.join(directory, `in.${SETTINGS_EXTENSION}`);
  const valid = exported();
  const cases = {
    'JSON 이 아님': '{ 깨진 파일',
    'type 이 다름': exported({ type: 'cafeteria-profile' }),
    'format 이 2': exported({ format: 2 }),
    'settings 없음': exported({ settings: undefined }),
    'settings.modules 가 배열': exported({ settings: { modules: [] } }),
    'JSON 이 null': 'null',
    'JSON 이 배열': '[]',
    'JSON 이 글자': '"text"',
    'JSON 이 숫자': '42',
    // 내용은 올바르고 크기만 넘는다 (JSON 뒤의 공백은 허용된다).
    '1MB + 1바이트': valid.padEnd(MAX_SETTINGS_BYTES + 1, ' '),
  };

  for (const [name, content] of Object.entries(cases)) {
    fs.writeFileSync(filePath, content);
    await assert.rejects(readClientSettingsFile(filePath), { code: 'BAD_SETTINGS_FILE' }, name);
  }

  // 딱 1MB 까지는 받는다. 위의 마지막 경우가 크기 때문에 거절됐다는 것도 함께 확인한다.
  fs.writeFileSync(filePath, valid.padEnd(MAX_SETTINGS_BYTES, ' '));
  assert.equal(fs.statSync(filePath).size, MAX_SETTINGS_BYTES);
  assert.deepEqual(await readClientSettingsFile(filePath), SAMPLE);
});

test('파일을 읽지 못해도 같은 안내문으로 알리고 원인을 남긴다', async (t) => {
  await assert.rejects(
    readClientSettingsFile(path.join(tempDir(t), '없는 파일')),
    fileFailure('BAD_SETTINGS_FILE', '올바른 Cafeteria 설정 파일이 아닙니다.'),
  );
});

test('폴더는 설정 파일로 읽지 않는다', async (t) => {
  // 읽다가 실패한 것이 아니라 읽기 전에 거절한 것이므로 원인이 없다.
  await assert.rejects(readClientSettingsFile(tempDir(t)), { code: 'BAD_SETTINGS_FILE', details: {} });
});

test('저장된 설정을 읽지 못하면 SETTINGS_READ_FAILED 로 알린다', async (t) => {
  const directory = tempDir(t);
  const filePath = path.join(directory, `out.${SETTINGS_EXTENSION}`);
  // cafeteria.json 자리에 폴더가 있다.
  fs.mkdirSync(settingsFile(directory), { recursive: true });

  await assert.rejects(
    exportClientSettings({ gameDir: directory, filePath, appVersion: '1.5.0' }),
    fileFailure('SETTINGS_READ_FAILED', '저장된 Cafeteria 설정을 읽지 못했습니다.'),
  );
  assert.equal(fs.existsSync(filePath), false);
});

test('내보낼 곳에 쓰지 못하면 SETTINGS_EXPORT_FAILED 로 알린다', async (t) => {
  const directory = tempDir(t);
  // 내보낼 파일 자리에 폴더가 있다.
  const filePath = path.join(directory, '이미 있는 폴더');
  writeGameSettings(directory, JSON.stringify(SAMPLE));
  fs.mkdirSync(filePath);

  await assert.rejects(
    exportClientSettings({ gameDir: directory, filePath, appVersion: '1.5.0' }),
    fileFailure('SETTINGS_EXPORT_FAILED', '설정 파일을 저장하지 못했습니다. 다른 위치를 선택해 주세요.'),
  );
});

test('설정 파일을 쓰지 못하면 SETTINGS_WRITE_FAILED 로 알린다', async (t) => {
  const expected = fileFailure('SETTINGS_WRITE_FAILED', '설정 파일을 쓰지 못했습니다. 게임을 끈 뒤 다시 시도해 주세요.');

  // 백업 폴더 자리에 파일이 있어서 예전 설정을 남기지 못한다. 그러면 설정도 바꾸지 않는다.
  const blockedBackup = tempDir(t);
  writeGameSettings(blockedBackup, OLD);
  fs.writeFileSync(path.join(blockedBackup, '.cafeteria-backups'), '');
  await assert.rejects(applyClientSettings({ gameDir: blockedBackup, settings: SAMPLE, kind: 'settings-file' }), expected);
  assert.equal(fs.readFileSync(settingsFile(blockedBackup), 'utf8'), OLD);

  // config 자리에 파일이 있어서 설정 파일을 만들지 못한다.
  const blockedWrite = tempDir(t);
  fs.writeFileSync(path.join(blockedWrite, 'config'), '');
  await assert.rejects(applyClientSettings({ gameDir: blockedWrite, settings: SAMPLE, kind: 'settings-file' }), expected);
});

test('내보내기 흐름: 저장된 설정이 없으면 저장할 곳을 묻지 않는다', async (t) => {
  const chooseFile = recorder(path.join(tempDir(t), `out.${SETTINGS_EXTENSION}`));

  await assert.rejects(exportFlow({ gameDir: tempDir(t), appVersion: '1.5.0', chooseFile }), { code: 'NO_CLIENT_SETTINGS' });
  assert.equal(chooseFile.calls.length, 0);
});

test('내보내기 흐름: 고른 곳에 내보내고, 고르지 않으면 그만둔다', async (t) => {
  const directory = tempDir(t);
  const filePath = path.join(directory, `out.${SETTINGS_EXTENSION}`);
  writeGameSettings(directory, JSON.stringify(SAMPLE));

  assert.equal(await exportFlow({ gameDir: directory, appVersion: '1.5.0', chooseFile: recorder(null) }), null);
  assert.equal(await exportFlow({ gameDir: directory, appVersion: '1.5.0', chooseFile: recorder(undefined) }), null);

  assert.deepEqual(await exportFlow({ gameDir: directory, appVersion: '1.5.0', chooseFile: recorder(filePath) }), { modules: 1 });
  assert.deepEqual(JSON.parse(fs.readFileSync(filePath, 'utf8')), { format: 1, type: 'cafeteria-settings', createdWith: '1.5.0', settings: SAMPLE });
});

test('가져오기 흐름: 게임이 켜져 있으면 파일을 고르기도 전에 거절한다', async (t) => {
  const { gameDir, filePath } = importWorld(t);
  const chooseFile = recorder(filePath);
  const confirm = recorder(true);

  await assert.rejects(importFlow({ gameDir, chooseFile, confirm, isGameRunning: () => true }), { code: 'GAME_RUNNING' });
  assert.equal(chooseFile.calls.length, 0);
  assert.equal(confirm.calls.length, 0);
  assertUntouched(gameDir);
});

test('가져오기 흐름: 확인 창이 떠 있는 동안 게임이 켜지면 거절한다', async (t) => {
  const { gameDir, filePath } = importWorld(t);
  const confirm = recorder(true);
  // 처음에는 꺼져 있다가, 확인 창이 뜬 뒤로는 켜져 있다.
  const isGameRunning = () => confirm.calls.length > 0;

  await assert.rejects(importFlow({ gameDir, chooseFile: recorder(filePath), confirm, isGameRunning }), { code: 'GAME_RUNNING' });
  assert.equal(confirm.calls.length, 1);
  assertUntouched(gameDir);
});

test('가져오기 흐름: 취소하면 아무것도 바꾸지 않는다', async (t) => {
  const { gameDir, filePath } = importWorld(t);
  const isGameRunning = () => false;

  const unasked = recorder(true);
  assert.equal(await importFlow({ gameDir, chooseFile: recorder(null), confirm: unasked, isGameRunning }), null);
  assert.equal(unasked.calls.length, 0, '파일을 고르지 않았으면 확인 창을 띄우지 않는다');
  assertUntouched(gameDir);

  const declined = recorder(false);
  assert.equal(await importFlow({ gameDir, chooseFile: recorder(filePath), confirm: declined, isGameRunning }), null);
  assert.equal(declined.calls.length, 1);
  assertUntouched(gameDir);
});

test('가져오기 흐름: 확인하면 설정을 바꾸고 예전 설정을 백업으로 남긴다', async (t) => {
  const { gameDir, filePath } = importWorld(t);
  const confirm = recorder(true);

  const result = await importFlow({ gameDir, chooseFile: recorder(filePath), confirm, isGameRunning: async () => false });
  assert.deepEqual(result, { modules: 2, backedUp: true });
  assert.deepEqual(confirm.calls, [[{ modules: 2 }]], '확인 창은 가져올 모듈 수를 받는다');
  assert.deepEqual(JSON.parse(fs.readFileSync(settingsFile(gameDir), 'utf8')), INCOMING);
  assert.equal(fs.existsSync(`${settingsFile(gameDir)}.bak`), false);
  const [entry] = await listBackups(gameDir);
  assert.equal(entry.kind, 'settings-file');
  assert.equal(fs.readFileSync(path.join(gameDir, '.cafeteria-backups', entry.id, 'files', 'config', 'cafeteria.json'), 'utf8'), OLD);
});

/**
 * 게임이 저장하는 모양의 Cafeteria 설정: 매크로 모듈(MacroModule.toJson)과 다른 모듈 하나. macros 는 매크로마다의 항목이고,
 * 글만 주면 키를 붙인 매크로가 된다.
 */
function macroSettings(macros, { enabled = true } = {}) {
  return {
    enabled: true,
    hinted: true,
    modules: {
      zoom: { enabled: true, settings: { zoom_factor: 6 } },
      macro: { enabled, settings: {}, macros: macros.map((macro, index) => (typeof macro === 'string' ? { key: 71 + index, modifiers: 0, text: macro } : macro)) },
    },
  };
}

/** 게임 폴더마다 cafeteria.json 의 내용(글자 그대로)을 넣고 hasMacroText 의 답을 이름별로 모은다. 던지면 그 자리에서 실패한다. */
async function macroAnswers(t, cases) {
  const answers = {};

  for (const [name, content] of Object.entries(cases)) {
    const gameDir = tempDir(t);
    writeGameSettings(gameDir, typeof content === 'string' ? content : JSON.stringify(content));
    answers[name] = await hasMacroText(gameDir);
  }

  return answers;
}

test('매크로 글이 있으면 참', async (t) => {
  const answers = await macroAnswers(t, {
    '글 하나': macroSettings(['/login 1234']),
    '빈 매크로 뒤에 글': macroSettings(['', '   ', '안녕하세요']),
    '앞뒤에 빈칸이 있는 글': macroSettings([' /spawn ']),
    // 꺼 둔 매크로 모듈도 내보내는 설정에는 글이 그대로 들어간다.
    '매크로 모듈을 꺼 둠': macroSettings(['/home'], { enabled: false }),
    '마우스 버튼 매크로': macroSettings([{ key: 3, mouse: true, modifiers: 2, text: 'gg' }]),
    // 게임은 글자가 아닌 값도 글로 읽어 보낸다 (MacroModule.fromJson 의 getAsString).
    '숫자로 적힌 글': macroSettings([{ key: 71, modifiers: 0, text: 1234 }]),
  });

  assert.deepEqual(answers, {
    '글 하나': true,
    '빈 매크로 뒤에 글': true,
    '앞뒤에 빈칸이 있는 글': true,
    '매크로 모듈을 꺼 둠': true,
    '마우스 버튼 매크로': true,
    '숫자로 적힌 글': true,
  });
});

test('매크로가 비어 있거나 빈칸뿐이면 거짓', async (t) => {
  const answers = await macroAnswers(t, {
    '매크로 모듈 없음': SAMPLE,
    '매크로 목록 없음': { modules: { macro: { enabled: true, settings: {} } } },
    '매크로 0개': macroSettings([]),
    '글이 모두 빈칸': macroSettings(['', ' ', '\t\n', '\u3000']),
    '글이 없거나 null 이거나 객체': macroSettings([{ key: 71, modifiers: 0 }, { key: 72, modifiers: 0, text: null }, { key: 73, modifiers: 0, text: { a: 'b' } }]),
    '항목이 객체가 아님': macroSettings([null, 7, ['/login 1234']]),
  });

  assert.deepEqual(answers, {
    '매크로 모듈 없음': false,
    '매크로 목록 없음': false,
    '매크로 0개': false,
    '글이 모두 빈칸': false,
    '글이 없거나 null 이거나 객체': false,
    '항목이 객체가 아님': false,
  });
});

test('파일이 없거나 깨졌으면 거짓', async (t) => {
  // 게임 폴더도, config 폴더도 없다.
  assert.equal(await hasMacroText(path.join(tempDir(t), '없는 폴더')), false);
  assert.equal(await hasMacroText(tempDir(t)), false);

  // cafeteria.json 자리에 폴더가 있어 읽을 수 없다.
  const unreadable = tempDir(t);
  fs.mkdirSync(settingsFile(unreadable), { recursive: true });
  assert.equal(await hasMacroText(unreadable), false);

  const answers = await macroAnswers(t, {
    'JSON 이 아님': '{ 깨진 파일 "text": "/login 1234"',
    'JSON 이 null': 'null',
    'JSON 이 배열': '[{"modules":{"macro":{"macros":[{"text":"/login 1234"}]}}}]',
    'modules 가 배열': '{"modules":[{"macro":{"macros":[{"text":"/login 1234"}]}}]}',
    '매크로 모듈이 글자': '{"modules":{"macro":"/login 1234"}}',
    '매크로 목록이 배열이 아님': '{"modules":{"macro":{"macros":{"0":{"text":"/login 1234"}}}}}',
  });

  assert.deepEqual(answers, {
    'JSON 이 아님': false,
    'JSON 이 null': false,
    'JSON 이 배열': false,
    'modules 가 배열': false,
    '매크로 모듈이 글자': false,
    '매크로 목록이 배열이 아님': false,
  });
});

test('validateClientSettings 는 객체가 아닌 값을 거절한다', () => {
  for (const value of [null, [], 'x', { modules: [] }]) {
    assert.throws(() => validateClientSettings(value), { code: 'BAD_SETTINGS_FILE', message: '올바른 Cafeteria 설정 파일이 아닙니다.' }, JSON.stringify(value));
  }

  const value = { modules: {} };
  assert.equal(validateClientSettings(value), value);
});
