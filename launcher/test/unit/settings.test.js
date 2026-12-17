'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { test } = require('node:test');
const { SettingsStore } = require('../../src/main/settings');
const { tempDir } = require('./helpers');

/** 글자를 뒤집는 것으로 "암호화"를 흉내 내는 가짜 보안 저장소. */
const fakeVault = {
  isAvailable: () => true,
  encrypt: (text) => Buffer.from([...text].reverse().join('')),
  decrypt: (data) => [...data.toString()].reverse().join(''),
};

test('처음에는 기본값을 쓴다', async (t) => {
  const store = await new SettingsStore(path.join(tempDir(t), 'settings.json')).load();
  assert.deepEqual(store.publicView(), {
    memoryGb: 4,
    resolutionEnabled: false,
    resolutionWidth: 1280,
    resolutionHeight: 720,
    jvmArgs: '',
    closeOnLaunch: false,
    autoUpdate: true,
    modUpdateCheck: true,
    launcherPath: '',
    launchMode: 'direct',
    hasCurseforgeKey: false,
  });
  assert.deepEqual(store.profileOptions(), { memoryGb: 4, jvmArgs: '', resolution: null });
});

test('바꾼 설정은 파일에 저장되고 다시 읽힌다', async (t) => {
  const file = path.join(tempDir(t), 'settings.json');
  const store = await new SettingsStore(file).load();
  await store.update({ memoryGb: 8, closeOnLaunch: true, launcherPath: '  /opt/launcher  ' });
  const reloaded = await new SettingsStore(file).load();
  assert.equal(reloaded.get('memoryGb'), 8);
  assert.equal(reloaded.get('closeOnLaunch'), true);
  assert.equal(reloaded.get('launcherPath'), '/opt/launcher');
});

test('publicView 에 gameDir·javaPath 가 없다', async (t) => {
  const file = path.join(tempDir(t), 'settings.json');
  fs.writeFileSync(file, JSON.stringify({ gameDir: 'D:\\games\\mc', javaPath: 'C:\\Java\\bin\\javaw.exe', memoryGb: 6 }));
  const store = await new SettingsStore(file).load();

  // 게임 폴더와 Java 는 이제 프로필마다 따로 있다. 화면용 값, 기본값, 저장 결과 어디에도 넣지 않는다.
  for (const view of [store.publicView(), store.defaultsView(), await store.update({ memoryGb: 8 })]) {
    assert.equal('gameDir' in view, false);
    assert.equal('javaPath' in view, false);
  }

  assert.deepEqual(store.profileOptions(), { memoryGb: 8, jvmArgs: '', resolution: null });

  // 화면이 보내도 바꾸지 않는다.
  await store.update({ gameDir: 'E:\\other', javaPath: 'E:\\java.exe' });
  assert.equal(store.get('gameDir'), 'D:\\games\\mc');
  assert.equal(store.get('javaPath'), 'C:\\Java\\bin\\javaw.exe');
});

test('저장 파일의 gameDir·javaPath 는 get 으로 읽힌다', async (t) => {
  const file = path.join(tempDir(t), 'settings.json');
  fs.writeFileSync(file, JSON.stringify({ gameDir: '  D:\\games\\mc  ', javaPath: ' C:\\Java\\bin\\javaw.exe ' }));
  const store = await new SettingsStore(file).load();

  // 처음 켤 때 옮기기(profile-migration.js)가 예전 게임 폴더와 Java 를 읽는다.
  assert.equal(store.get('gameDir'), 'D:\\games\\mc');
  assert.equal(store.get('javaPath'), 'C:\\Java\\bin\\javaw.exe');

  // 다른 설정을 저장해도 파일에서 지워지지 않는다.
  await store.update({ memoryGb: 8 });
  const reloaded = await new SettingsStore(file).load();
  assert.equal(reloaded.get('gameDir'), 'D:\\games\\mc');
  assert.equal(reloaded.get('javaPath'), 'C:\\Java\\bin\\javaw.exe');
});

test('잘못된 값은 무시하거나 허용 범위로 보정한다', async (t) => {
  const store = await new SettingsStore(path.join(tempDir(t), 'settings.json')).load();
  await store.update({ memoryGb: 999, closeOnLaunch: 'yes', launcherPath: 42, unknown: 'x' });
  assert.equal(store.get('memoryGb'), 32);
  assert.equal(store.get('closeOnLaunch'), false);
  assert.equal(store.get('launcherPath'), '');
  assert.equal(store.get('unknown'), undefined);
  await store.update({ memoryGb: 0.4 });
  assert.equal(store.get('memoryGb'), 2);
  await store.update({ memoryGb: Number.NaN });
  assert.equal(store.get('memoryGb'), 2);
});

test('깨진 설정 파일이 있어도 기본값으로 시작한다', async (t) => {
  const file = path.join(tempDir(t), 'settings.json');
  fs.writeFileSync(file, '{ 깨진 파일');
  const store = await new SettingsStore(file).load();
  assert.equal(store.get('memoryGb'), 4);
});

test('CurseForge 키는 암호화해서 저장하고 화면용 값에는 넣지 않는다', async (t) => {
  const file = path.join(tempDir(t), 'settings.json');
  const store = await new SettingsStore(file, fakeVault).load();
  const view = await store.setCurseforgeKey('  secret-key-123  ');
  assert.equal(view.hasCurseforgeKey, true);
  assert.equal(JSON.stringify(view).includes('secret-key-123'), false);
  assert.equal(fs.readFileSync(file, 'utf8').includes('secret-key-123'), false);
  assert.equal(store.curseforgeKey(), 'secret-key-123');

  const reloaded = await new SettingsStore(file, fakeVault).load();
  assert.equal(reloaded.curseforgeKey(), 'secret-key-123');
});

test('보안 저장소를 쓸 수 없으면 그대로 저장하되 동작은 같다', async (t) => {
  const file = path.join(tempDir(t), 'settings.json');
  const store = await new SettingsStore(file, { ...fakeVault, isAvailable: () => false }).load();
  await store.setCurseforgeKey('plain-key');
  assert.equal((await new SettingsStore(file).load()).curseforgeKey(), 'plain-key');
});

test('복호화할 수 없는 키는 없는 것으로 취급한다', async (t) => {
  const file = path.join(tempDir(t), 'settings.json');
  await (await new SettingsStore(file, fakeVault).load()).setCurseforgeKey('secret');
  const brokenVault = {
    ...fakeVault,
    decrypt: () => {
      throw new Error('다른 PC 에서 암호화됨');
    },
  };
  const store = await new SettingsStore(file, brokenVault).load();
  assert.equal(store.curseforgeKey(), '');
  assert.equal(store.publicView().hasCurseforgeKey, false);
});

test('빈 키를 저장하면 키가 지워진다', async (t) => {
  const store = await new SettingsStore(path.join(tempDir(t), 'settings.json'), fakeVault).load();
  await store.setCurseforgeKey('secret');
  assert.equal((await store.setCurseforgeKey('   ')).hasCurseforgeKey, false);
});

test('창 크기·JVM 인수 설정은 보정된 뒤 프로필 옵션으로 넘어간다', async (t) => {
  const store = await new SettingsStore(path.join(tempDir(t), 'settings.json')).load();
  await store.update({
    resolutionEnabled: true,
    resolutionWidth: 99999,
    resolutionHeight: 10,
    jvmArgs: '  -XX:+AlwaysPreTouch\n\t-Dfoo=bar  ',
  });
  assert.deepEqual(store.profileOptions(), {
    memoryGb: 4,
    jvmArgs: '-XX:+AlwaysPreTouch -Dfoo=bar',
    resolution: { width: 7680, height: 360 },
  });

  await store.update({ resolutionEnabled: false, jvmArgs: 'x'.repeat(5000) });
  assert.equal(store.profileOptions().resolution, null);
  assert.equal(store.get('jvmArgs').length, 1000);
});

test('defaultsView 는 기본값에 키 유무만 얹고 키 값은 담지 않는다', async (t) => {
  const store = await new SettingsStore(path.join(tempDir(t), 'settings.json'), fakeVault).load();
  await store.update({ memoryGb: 12, closeOnLaunch: true, launcherPath: '/opt/launcher', jvmArgs: '-Dx=1' });
  await store.setCurseforgeKey('secret');

  const view = store.defaultsView();
  assert.equal(view.memoryGb, 4);
  assert.equal(view.closeOnLaunch, false);
  assert.equal(view.launcherPath, '');
  assert.equal(view.jvmArgs, '');
  assert.equal(view.hasCurseforgeKey, true);
  assert.equal('curseforgeKey' in view, false);
  assert.equal(JSON.stringify(view).includes('secret'), false);
  assert.equal(store.get('memoryGb'), 12, '저장된 값은 건드리지 않는다');
});

test('설정 창이 고치는 항목(app.js 의 SETTING_KEYS)은 모두 저장되고, 기본값 버튼으로 모두 되돌릴 수 있다', async (t) => {
  // 설정 창은 SETTING_KEYS 의 값만 초안으로 들고 저장할 때 보낸다. 메인이 받지 않는 항목이 있으면 고쳐도 저장되지 않고 말없이 버려진다.
  const source = fs.readFileSync(path.join(__dirname, '..', '..', 'src', 'renderer', 'app.js'), 'utf8');
  const keys = [...source.match(/const SETTING_KEYS = \[([^\]]*)\]/)[1].matchAll(/'([^']+)'/g)].map((match) => match[1]);
  const pick = (view) => Object.fromEntries(keys.map((key) => [key, view[key]]));
  // 기본값과 다른 값. 설정 창에 항목을 더하면 여기에도 더한다.
  const changed = {
    launchMode: 'official',
    memoryGb: 8,
    resolutionEnabled: true,
    resolutionWidth: 1920,
    resolutionHeight: 1080,
    jvmArgs: '-Dx=1',
    closeOnLaunch: true,
    launcherPath: '/opt/launcher',
    autoUpdate: false,
    modUpdateCheck: false,
  };
  assert.deepEqual([...keys].sort(), Object.keys(changed).sort(), '설정 창의 항목과 이 검사의 항목이 같아야 한다');

  const store = await new SettingsStore(path.join(tempDir(t), 'settings.json')).load();
  const defaults = store.defaultsView();
  await store.update(changed);
  assert.deepEqual(pick(store.publicView()), changed, '고친 값이 모두 저장된다');
  await store.update(pick(defaults));
  assert.deepEqual(pick(store.publicView()), pick(defaults), '기본값 버튼이 채운 값으로 모두 되돌아간다');
});

test('자동 업데이트는 기본으로 켜져 있고 끌 수 있다', async (t) => {
  const file = path.join(tempDir(t), 'settings.json');
  const store = await new SettingsStore(file).load();
  assert.equal(store.get('autoUpdate'), true);
  await store.update({ autoUpdate: false });
  assert.equal((await new SettingsStore(file).load()).get('autoUpdate'), false);
  await store.update({ autoUpdate: 'no' });
  assert.equal(store.get('autoUpdate'), false, '잘못된 값은 무시한다');
});

test('실행 방식은 direct 가 기본이고 direct, official 만 받는다', async (t) => {
  const store = await new SettingsStore(path.join(tempDir(t), 'settings.json')).load();
  assert.equal(store.get('launchMode'), 'direct');
  assert.equal((await store.update({ launchMode: 'official' })).launchMode, 'official');
  assert.equal((await store.update({ launchMode: 'offline' })).launchMode, 'official');
  assert.equal(store.defaultsView().launchMode, 'direct');
});

test('쓰기에 실패하면 메모리의 설정도 바뀌지 않는다', async (t) => {
  const file = path.join(tempDir(t), 'settings.json');
  const store = await new SettingsStore(file, fakeVault).load();
  await store.update({ memoryGb: 8 });
  const before = store.publicView();
  // 설정 파일 자리에 폴더를 만들어 이름 바꾸기를 실패시킨다.
  fs.rmSync(file);
  fs.mkdirSync(file);

  await assert.rejects(store.update({ memoryGb: 12, closeOnLaunch: true }));
  await assert.rejects(store.setCurseforgeKey('secret'));
  assert.deepEqual(store.publicView(), before);
  assert.equal(store.get('memoryGb'), 8);
  assert.equal(store.curseforgeKey(), '');
});

test('저장하지 못한 까닭을 PC 의 경로 없이 한국어로 알린다', async (t) => {
  const directory = tempDir(t);
  const file = path.join(directory, 'settings.json');
  const store = await new SettingsStore(file, fakeVault).load();
  fs.mkdirSync(file);

  for (const saving of [store.update({ memoryGb: 12 }), store.setCurseforgeKey('secret')]) {
    await assert.rejects(saving, (error) => {
      assert.equal(error.code, 'SETTINGS_SAVE_FAILED');
      assert.match(error.message, /^다른 프로그램이 설정 파일을 쓰고 있거나 디스크에 쓸 수 없습니다/);
      assert.ok(error.details.cause, '원인 코드는 남긴다');
      assert.doesNotMatch(`${error.message}${JSON.stringify(error.details)}`, /[\\/]|secret/);
      return true;
    });
  }
});

test('겹쳐 부른 update 와 setCurseforgeKey 가 서로의 변경을 덮어쓰지 않는다', async (t) => {
  const file = path.join(tempDir(t), 'settings.json');
  const store = await new SettingsStore(file, fakeVault).load();
  await Promise.all([store.update({ memoryGb: 6 }), store.setCurseforgeKey('k')]);
  assert.equal(store.get('memoryGb'), 6);
  assert.equal(store.curseforgeKey(), 'k');
  const reloaded = await new SettingsStore(file, fakeVault).load();
  assert.equal(reloaded.get('memoryGb'), 6);
  assert.equal(reloaded.curseforgeKey(), 'k');
});

test('실패한 저장이 뒤의 저장을 막지 않는다', async (t) => {
  const file = path.join(tempDir(t), 'settings.json');
  const store = await new SettingsStore(file).load();
  fs.mkdirSync(file);
  const failing = store.update({ memoryGb: 9 });
  await assert.rejects(failing);
  fs.rmdirSync(file);
  await store.update({ memoryGb: 5 });
  assert.equal(store.get('memoryGb'), 5);
});
