'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { test } = require('node:test');
const importer = require('../../src/main/importer');
const { tempDir } = require('./helpers');
const { listBackups } = require('../../src/main/settings-backups');

/** 받는 프로필은 1.21.4 이고 게임은 꺼져 있다. */
const run = (options) => importer.importItems({ targetMinecraft: '1.21.4', isGameRunning: async () => false, ...options });


function write(root, relative, content = 'x') {
  const file = path.join(root, relative);
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, content);
}

function listFiles(root) {
  const files = [];
  const walk = (directory) => {
    for (const entry of fs.readdirSync(directory, { withFileTypes: true })) {
      const full = path.join(directory, entry.name);

      if (entry.isDirectory()) {
        walk(full);
      } else {
        files.push(path.relative(root, full).split(path.sep).join('/'));
      }
    }
  };

  if (fs.existsSync(root)) {
    walk(root);
  }

  return files.sort();
}

/** 공식 런처와 루나 클라이언트를 쓰던 PC를 흉내 낸 홈 폴더. */
function setup(t) {
  const home = tempDir(t);
  const minecraft = path.join(home, '.minecraft');
  write(minecraft, 'options.txt', 'mouseSensitivity:0.3\n');
  write(minecraft, 'servers.dat', 'servers');
  write(minecraft, 'config/xaero/minimap/client.cfg', 'current_profile = default');
  write(minecraft, 'config/xaero/minimap/profiles/default.cfg', 'size = 2');
  write(minecraft, 'config/xaerohud.txt', 'hud');
  write(minecraft, 'config/sodium-options.json', '{}');
  write(minecraft, 'config/cafeteria.json', '{"다른 PC의":"Cafeteria 설정"}');
  write(minecraft, 'xaero/minimap/Multiplayer_play.example.com/dim%0/mw$default_1.txt', 'waypoint:home');
  write(minecraft, 'xaero/world-map/Multiplayer_play.example.com/null/region.zip', 'map');
  write(minecraft, 'resourcepacks/pvp-pack.zip', 'pack');
  write(minecraft, 'saves/My World/level.dat', 'level');
  write(minecraft, 'mods/old-mod.jar', 'jar');
  write(minecraft, 'screenshots/1.png', 'png');

  const lunar = path.join(home, '.lunarclient');
  write(lunar, 'settings/game/default/mods.json', '{}');
  // 루나가 따로 쓰는 게임 폴더 (예전 Xaero 버전의 폴더 구조)
  write(lunar, 'profiles/lunar/1.21/config/xaerominimap.txt', 'old minimap config');
  write(lunar, 'profiles/lunar/1.21/XaeroWaypoints/Multiplayer_old/waypoints.txt', 'old waypoint');
  // 훑지 않아야 하는 곳
  write(lunar, 'jre/options.txt', 'not a game dir');
  write(lunar, 'offline/multiver/cache/options.txt', 'not a game dir');

  const gameDir = path.join(home, '.cafeteria');
  return { home, minecraft, lunar, gameDir, options: { gameDir, home, platform: 'linux', env: {} } };
}

test('기본 마인크래프트 폴더와 루나 폴더에서 가져올 수 있는 설정을 찾는다', async (t) => {
  const { minecraft, lunar, options } = setup(t);
  const result = await importer.findSources(options);

  assert.deepEqual(result.sources.map((source) => path.normalize(source.directory)), [path.normalize(minecraft), path.join(lunar, 'profiles', 'lunar', '1.21')]);
  assert.equal(result.sources[0].label, '기본 마인크래프트 폴더 (.minecraft)');
  assert.equal(result.sources[1].label, `루나 클라이언트 폴더 (${path.join('profiles', 'lunar', '1.21')})`);
  assert.equal(result.lunarDirectory, lunar);
  assert.equal(result.lunarSettingsDirectory, path.join(lunar, 'settings'));

  const items = Object.fromEntries(result.sources[0].items.map((item) => [item.id, item]));
  assert.deepEqual(Object.keys(items), ['options', 'servers', 'xaero-config', 'xaero-data', 'mod-config', 'resourcepacks', 'saves']);
  assert.deepEqual(items['xaero-config'].paths, [path.join('config', 'xaero'), path.join('config', 'xaerohud.txt')]);
  assert.equal(items['xaero-config'].files, 3);
  assert.deepEqual(items['xaero-data'].paths, ['xaero']);
  assert.equal(items['xaero-data'].files, 2);
  assert.deepEqual(items['mod-config'].paths, [path.join('config', 'sodium-options.json')], 'xaero 와 cafeteria.json 은 "다른 모드 설정"에 넣지 않는다');
  assert.equal(items.options.bytes, 'mouseSensitivity:0.3\n'.length);
  assert.deepEqual(
    result.sources[0].items.filter((item) => item.selected).map((item) => item.id),
    ['options', 'servers', 'xaero-config', 'xaero-data', 'resourcepacks'],
    '용량이 크거나 조건이 붙는 항목은 기본으로 고르지 않는다',
  );

  // 예전 폴더 구조도 Xaero 항목으로 잡힌다
  assert.deepEqual(result.sources[1].items.map((item) => [item.id, item.paths]), [
    ['xaero-config', [path.join('config', 'xaerominimap.txt')]],
    ['xaero-data', ['XaeroWaypoints']],
  ]);
});

test('루나가 없고 .minecraft 도 없으면 빈 결과', async (t) => {
  const home = tempDir(t);
  const result = await importer.findSources({ gameDir: path.join(home, '.cafeteria'), home, platform: 'linux', env: {} });
  assert.deepEqual(result, { sources: [], lunarDirectory: null, lunarSettingsDirectory: null });
});

test('Cafeteria 게임 폴더 자신은 가져올 곳으로 나오지 않는다', async (t) => {
  const { minecraft, home } = setup(t);
  const result = await importer.findSources({ gameDir: minecraft, home, platform: 'linux', env: {} });
  assert.equal(result.sources.some((source) => source.directory === minecraft), false);
});

test('고른 항목만 복사하고 원본은 그대로 둔다', async (t) => {
  const { minecraft, gameDir } = setup(t);
  const before = listFiles(minecraft);
  const result = await run({ sourceDirectory: minecraft, itemIds: ['options', 'xaero-config', 'xaero-data'], gameDir });

  assert.deepEqual(listFiles(gameDir).filter((file) => !file.startsWith('.cafeteria-backups/')), [
    'config/xaero/minimap/client.cfg',
    'config/xaero/minimap/profiles/default.cfg',
    'config/xaerohud.txt',
    'options.txt',
    'xaero/minimap/Multiplayer_play.example.com/dim%0/mw$default_1.txt',
    'xaero/world-map/Multiplayer_play.example.com/null/region.zip',
  ]);
  assert.equal(fs.readFileSync(path.join(gameDir, 'options.txt'), 'utf8'), 'version:4189\nmouseSensitivity:0.3\n');
  assert.deepEqual(result, {
    copied: 6,
    skipped: 0,
    optionsMerged: false,
    backedUp: true,
    items: [
      { id: 'options', label: '게임 설정', copied: 1, skipped: 0 },
      { id: 'xaero-config', label: 'Xaero 미니맵·월드맵 설정', copied: 3, skipped: 0 },
      { id: 'xaero-data', label: 'Xaero 웨이포인트·지도 데이터', copied: 2, skipped: 0 },
    ],
  });
  assert.deepEqual(listFiles(minecraft), before);
});

test('이미 있는 파일은 기본으로 건너뛰고, 덮어쓰기를 켜면 바꾼다 (options.txt 는 어느 쪽이든 합친다)', async (t) => {
  const { minecraft, gameDir } = setup(t);
  write(gameDir, 'options.txt', 'version:4189\nmouseSensitivity:0.9\nonlyHere:1\n');
  write(gameDir, 'config/xaero/minimap/client.cfg', 'Cafeteria 에서 바꾼 미니맵');

  const kept = await run({ sourceDirectory: minecraft, itemIds: ['options', 'xaero-config'], gameDir });
  assert.deepEqual([kept.copied, kept.skipped], [3, 1]);
  assert.equal(fs.readFileSync(path.join(gameDir, 'config/xaero/minimap/client.cfg'), 'utf8'), 'Cafeteria 에서 바꾼 미니맵');
  assert.equal(fs.readFileSync(path.join(gameDir, 'options.txt'), 'utf8'), 'version:4189\nmouseSensitivity:0.3\nonlyHere:1\n');

  write(gameDir, 'options.txt', 'version:4189\nmouseSensitivity:0.9\nonlyHere:1\n');
  const replaced = await run({ sourceDirectory: minecraft, itemIds: ['options', 'xaero-config'], gameDir, overwrite: true });
  assert.deepEqual([replaced.copied, replaced.skipped], [4, 0]);
  assert.equal(replaced.optionsMerged, true);
  assert.equal(fs.readFileSync(path.join(gameDir, 'options.txt'), 'utf8'), 'version:4189\nmouseSensitivity:0.3\nonlyHere:1\n');
  assert.equal(fs.readFileSync(path.join(gameDir, 'config/xaero/minimap/client.cfg'), 'utf8'), 'current_profile = default');
});

test('받는 쪽 options.txt 가 없으면 받는 게임의 형식으로 바꿔 쓰고, 그 게임이 읽지 못하는 키는 빼고 알린다 (26.x 파일 → 1.21.4)', async (t) => {
  const { minecraft, gameDir } = setup(t);
  write(minecraft, 'options.txt', 'version:5023\nfov:0.5\nkey_key.attack:key.mouse.left\nkey_key.drop:key.keyboard.lang1\n');

  const result = await run({ sourceDirectory: minecraft, itemIds: ['options'], gameDir });
  const text = fs.readFileSync(path.join(gameDir, 'options.txt'), 'utf8');
  assert.match(text, /^version:4189$/m);
  assert.match(text, /^fov:0\.5$/m);
  assert.match(text, /^key_key\.attack:key\.mouse\.left$/m);
  assert.doesNotMatch(text, /lang1/);
  assert.deepEqual(result.skippedKeys, ['key.drop']);
  assert.equal(result.optionsMerged, false);
});

test('받는 쪽 options.txt 가 없으면 리소스팩 줄도 함께 옮기고 원본의 version 은 옮기지 않는다', async (t) => {
  const { minecraft, gameDir } = setup(t);
  write(minecraft, 'options.txt', 'version:3465\nresourcePacks:["vanilla","file/pvp-pack.zip"]\nincompatibleResourcePacks:[]\nfov:0.5\n');

  await run({ sourceDirectory: minecraft, itemIds: ['options'], gameDir });
  const text = fs.readFileSync(path.join(gameDir, 'options.txt'), 'utf8');
  assert.match(text, /^resourcePacks:\["vanilla","file\/pvp-pack\.zip"\]$/m);
  assert.match(text, /^incompatibleResourcePacks:\[\]$/m);
  assert.match(text, /^fov:0\.5$/m);
  assert.equal(text.match(/^version:/gm).length, 1);
  assert.match(text, /^version:4189$/m);
});

test('받는 쪽 options.txt 가 있으면 받는 쪽 version 과 받는 쪽에만 있는 줄을 지킨다', async (t) => {
  const { minecraft, gameDir } = setup(t);
  write(minecraft, 'options.txt', 'version:3465\nfov:0.5\nkey_key.jump:key.keyboard.k\nresourcePacks:["a"]\n');
  write(gameDir, 'options.txt', 'version:4189\nfov:0.1\nonlyHere:1\nresourcePacks:["mine"]\n');

  const result = await run({ sourceDirectory: minecraft, itemIds: ['options'], gameDir });
  assert.equal(result.optionsMerged, true);
  const text = fs.readFileSync(path.join(gameDir, 'options.txt'), 'utf8');
  assert.match(text, /^version:4189$/m);
  assert.match(text, /^fov:0\.5$/m);
  assert.match(text, /^onlyHere:1$/m);
  assert.match(text, /^resourcePacks:\["mine"\]$/m);
  assert.match(text, /^key_key\.jump:key\.keyboard\.k$/m);
});

test('합친 options.txt 와 덮어쓴 파일이 백업 하나(other-client)에 들어간다', async (t) => {
  const { minecraft, gameDir } = setup(t);
  write(gameDir, 'options.txt', 'version:4189\nonlyHere:1\n');
  write(gameDir, 'config/xaerohud.txt', 'old hud');

  const result = await run({ sourceDirectory: minecraft, itemIds: ['options', 'xaero-config'], gameDir, overwrite: true });
  assert.equal(result.backedUp, true);
  const list = await listBackups(gameDir);
  assert.equal(list.length, 1);
  assert.equal(list[0].kind, 'other-client');
  assert.deepEqual([...list[0].files].sort(), ['config/xaerohud.txt', 'options.txt']);
  assert.equal(fs.readFileSync(path.join(gameDir, '.cafeteria-backups', list[0].id, 'files', 'options.txt'), 'utf8'), 'version:4189\nonlyHere:1\n');
  assert.equal(fs.readFileSync(path.join(gameDir, '.cafeteria-backups', list[0].id, 'files', 'config', 'xaerohud.txt'), 'utf8'), 'old hud');
});

test('쓰다 실패하면 바꾼 것을 모두 되돌리고 있던 백업은 남긴다', async (t) => {
  const { minecraft, gameDir } = setup(t);
  write(gameDir, 'options.txt', 'version:4189\nonlyHere:1\n');
  write(gameDir, 'config/xaerohud.txt', 'old hud');
  const { createBackup } = require('../../src/main/settings-backups');
  for (let i = 0; i < 5; i += 1) await createBackup(gameDir, ['options.txt'], { kind: 'settings-file' });
  const before = (await listBackups(gameDir)).map((b) => b.id);
  const filesBefore = listFiles(gameDir).filter((f) => !f.startsWith('.cafeteria-backups/'));

  let calls = 0;
  const copyFile = async (from, to) => {
    calls += 1;
    if (calls === 2) throw Object.assign(new Error('C:\\secret\\path'), { code: 'EIO' });
    return fs.promises.copyFile(from, to);
  };
  await assert.rejects(
    run({ sourceDirectory: minecraft, itemIds: ['options', 'xaero-config'], gameDir, overwrite: true, copyFile }),
    (error) => error.code === 'SETTINGS_IMPORT_FAILED' && !JSON.stringify(error).includes('secret'),
  );

  assert.deepEqual(listFiles(gameDir).filter((f) => !f.startsWith('.cafeteria-backups/')), filesBefore);
  assert.equal(fs.readFileSync(path.join(gameDir, 'options.txt'), 'utf8'), 'version:4189\nonlyHere:1\n');
  assert.equal(fs.readFileSync(path.join(gameDir, 'config/xaerohud.txt'), 'utf8'), 'old hud');
  assert.deepEqual((await listBackups(gameDir)).map((b) => b.id), before);
});

test('받는 프로필의 게임이 켜져 있으면 아무것도 쓰지 않고 거절한다', async (t) => {
  const { minecraft, gameDir } = setup(t);
  write(gameDir, 'options.txt', 'version:4189\nonlyHere:1\n');
  const files = listFiles(gameDir);

  await assert.rejects(
    run({ sourceDirectory: minecraft, itemIds: ['options', 'xaero-config'], gameDir, overwrite: true, isGameRunning: async () => true }),
    { code: 'GAME_RUNNING', message: '게임이 실행 중입니다. 게임을 끈 뒤 다시 시도해 주세요.' },
  );
  assert.deepEqual(listFiles(gameDir), files);
  assert.equal(fs.readFileSync(path.join(gameDir, 'options.txt'), 'utf8'), 'version:4189\nonlyHere:1\n');
});

test('"다른 모드 설정"은 다른 PC의 Cafeteria 설정을 덮어쓰지 않는다', async (t) => {
  const { minecraft, gameDir } = setup(t);
  await run({ sourceDirectory: minecraft, itemIds: ['mod-config'], gameDir, overwrite: true });
  assert.deepEqual(listFiles(gameDir), ['config/sodium-options.json']);
});

test('"다른 모드 설정"은 Cafeteria 모드가 게임 폴더마다 따로 두는 파일을 가져오지 않는다', async (t) => {
  // 켜져 있다는 표지, FastPack 이 팩을 불러오는 중이라는 표지, 마지막으로 받은 서버 팩의 기록과 그 팩을 적용하는 데 걸린 시간, 서버 팩 순서.
  const stateFiles = ['cafeteria.running', 'cafeteria-fastpack-loading', 'fastpack-lastpack.properties', 'cafeteria-fastpack-seconds', 'cafeteria-server-pack-order.json'];
  const listed = {};
  const copied = {};
  const overwritten = {};

  // 이름 하나씩 따로 본다: 어느 것이 새는지 알 수 있다.
  for (const name of stateFiles) {
    const { minecraft, gameDir, options } = setup(t);
    write(minecraft, `config/${name}`, '다른 게임 폴더의 것');
    write(gameDir, `config/${name}`, '내 것');

    const { sources } = await importer.findSources(options);
    const modConfig = sources[0].items.find((item) => item.id === 'mod-config');
    listed[name] = modConfig.paths.includes(path.join('config', name));
    assert.deepEqual(modConfig.paths.filter((relative) => relative !== path.join('config', name)), [path.join('config', 'sodium-options.json')], name);

    // 덮어쓰기를 켜도 내 것은 그대로이고, 다른 모드의 설정은 그대로 가져온다.
    const result = await run({ sourceDirectory: minecraft, itemIds: ['mod-config'], gameDir, overwrite: true });
    copied[name] = result.copied;
    overwritten[name] = fs.readFileSync(path.join(gameDir, 'config', name), 'utf8') !== '내 것';
    assert.ok(listFiles(gameDir).includes('config/sodium-options.json'), name);
  }

  const none = Object.fromEntries(stateFiles.map((name) => [name, false]));
  assert.deepEqual(listed, none, '가져올 수 있는 것으로 보여 주지 않는다');
  assert.deepEqual(overwritten, none, '내 게임 폴더의 것을 바꾸지 않는다');
  assert.deepEqual(copied, Object.fromEntries(stateFiles.map((name) => [name, 1])), '다른 모드의 설정 하나만 복사한다');

  // 받는 쪽에 아직 없을 때도 만들지 않는다. Windows 에서는 대소문자만 다른 이름도 같은 파일이다.
  const { minecraft, gameDir } = setup(t);
  fs.rmSync(path.join(minecraft, 'config', 'cafeteria.json'));

  for (const name of ['Cafeteria.JSON', 'CAFETERIA.RUNNING', 'Cafeteria-FastPack-Loading', 'FastPack-LastPack.properties', 'Cafeteria-Server-Pack-Order.json']) {
    write(minecraft, `config/${name}`, '다른 게임 폴더의 것');
  }

  await run({ sourceDirectory: minecraft, itemIds: ['mod-config'], gameDir });
  assert.deepEqual(listFiles(gameDir), ['config/sodium-options.json']);
});

test('모드 파일과 스크린샷처럼 목록에 없는 것은 가져오지 않는다', async (t) => {
  const { minecraft, gameDir } = setup(t);
  await run({ sourceDirectory: minecraft, itemIds: importer.ITEMS.map((item) => item.id), gameDir });
  const files = listFiles(gameDir);
  assert.equal(files.some((file) => file.startsWith('mods/') || file.startsWith('screenshots/')), false);
  assert.ok(files.includes('saves/My World/level.dat'));
  assert.ok(files.includes('resourcepacks/pvp-pack.zip'));
});

test('심볼릭 링크는 따라가지 않는다', { skip: process.platform === 'win32' }, async (t) => {
  const { minecraft, gameDir, home } = setup(t);
  write(home, 'secret/private.txt', '게임 폴더 밖의 파일');
  fs.symlinkSync(path.join(home, 'secret'), path.join(minecraft, 'config', 'xaero-link'));
  fs.symlinkSync(path.join(home, 'secret', 'private.txt'), path.join(minecraft, 'resourcepacks', 'link.txt'));

  await run({ sourceDirectory: minecraft, itemIds: ['xaero-config', 'resourcepacks'], gameDir });
  assert.equal(listFiles(gameDir).some((file) => file.includes('link') || file.includes('private')), false);
});

test('잘못된 요청은 안내 오류', async (t) => {
  const { minecraft, gameDir, home } = setup(t);
  await assert.rejects(run({ sourceDirectory: path.join(home, 'nope'), itemIds: ['options'], gameDir }), { code: 'BAD_SOURCE' });
  await assert.rejects(run({ sourceDirectory: path.join(minecraft, 'options.txt'), itemIds: ['options'], gameDir }), { code: 'BAD_SOURCE' });
  await assert.rejects(run({ sourceDirectory: null, itemIds: ['options'], gameDir }), { code: 'BAD_SOURCE' });
  await assert.rejects(run({ sourceDirectory: minecraft, itemIds: ['options'], gameDir: minecraft }), { code: 'BAD_SOURCE' });
  await assert.rejects(run({ sourceDirectory: minecraft, itemIds: ['options'], gameDir: path.join(minecraft, 'inside') }), { code: 'BAD_SOURCE' });
  await assert.rejects(run({ sourceDirectory: minecraft, itemIds: [], gameDir }), { code: 'BAD_REQUEST' });
  await assert.rejects(run({ sourceDirectory: minecraft, itemIds: ['../../etc', 'unknown'], gameDir }), { code: 'BAD_REQUEST' });
  assert.deepEqual(listFiles(gameDir), []);
});

test('직접 고른 폴더에 가져올 것이 없으면 항목이 비어 있다', async (t) => {
  const directory = tempDir(t);
  write(directory, 'readme.txt', 'x');
  assert.deepEqual(await importer.describeSource(directory, '직접 고른 폴더'), { directory, label: '직접 고른 폴더', items: [] });
});
