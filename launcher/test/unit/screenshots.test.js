'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const fsp = require('node:fs/promises');
const path = require('node:path');
const { test } = require('node:test');
const {
  SCREENSHOT_PAGE_SIZE, createThumbnails, deleteScreenshots, listFolders, profileScreenshotsDir, readPreview, listScreenshots, resolveScreenshot, screenshotsDir,
} = require('../../src/main/screenshots');
const { ProfileStore } = require('../../src/main/profiles');
const { tempDir } = require('./helpers');

/** 게임 폴더(gameDir, 없으면 새 임시 폴더)에 screenshots 폴더를 만들고 이름 → 고친 시각(초)대로 파일을 둔다. */
function shotsFolder(t, files, gameDir = tempDir(t)) {
  const directory = screenshotsDir(gameDir);
  fs.mkdirSync(directory, { recursive: true });

  for (const [name, seconds] of Object.entries(files)) {
    const file = path.join(directory, name);
    fs.writeFileSync(file, `picture ${name}`);
    fs.utimesSync(file, seconds, seconds);
  }

  return directory;
}

/** 스크린샷 창 홈의 폴더 칸에 쓰는 프로필 기록. */
function profile(id, name, minecraft, loader, dir, extra = {}) {
  return { id, name, minecraft, loader, javaPath: '', createdAt: 1, lastPlayedAt: null, folder: path.basename(dir), dir, external: false, ...extra };
}

test('listFolders 는 프로필 순서대로 장 수와 가장 최근 1장을 준다', async (t) => {
  const base = tempDir(t, 'cafeteria 한글 폴더-');
  const server = path.join(base, '26.3-fabric');
  const main = path.join(base, '1.21.4-fabric');
  shotsFolder(t, { 'old.png': 1000, 'new.png': 3000, '중간.jpg': 2000, 'notes.txt': 9000 }, server);
  shotsFolder(t, { 'only.png': 500 }, main);
  const asked = [];

  const folders = await listFolders(
    [profile('p-b', '26.3 서버용', '26.3', 'fabric', server), profile('p-a', '1.21.4 Fabric', '1.21.4', 'fabric', main)],
    async (file) => {
      asked.push(file);
      return `thumb:${path.basename(file)}`;
    },
  );

  assert.deepEqual(folders, [
    { profileId: 'p-b', name: '26.3 서버용', minecraft: '26.3', loader: 'fabric', total: 3, thumbnail: 'thumb:new.png', unavailable: false, unreadable: false },
    { profileId: 'p-a', name: '1.21.4 Fabric', minecraft: '1.21.4', loader: 'fabric', total: 1, thumbnail: 'thumb:only.png', unavailable: false, unreadable: false },
  ]);
  // 썸네일은 프로필마다 가장 최근 1장만 만든다.
  assert.deepEqual(asked, [path.join(screenshotsDir(server), 'new.png'), path.join(screenshotsDir(main), 'only.png')]);
});

test('스크린샷 폴더가 없는 프로필은 0장', async (t) => {
  const base = tempDir(t);
  const vanilla = path.join(base, '1.20.1-vanilla');
  fs.mkdirSync(vanilla);
  const missing = path.join(base, '없는 드라이브', 'mc');
  const noThumbnail = async () => assert.fail('썸네일을 만들 스크린샷이 없다');

  assert.deepEqual(await listFolders([profile('p-c', '1.20.1 바닐라', '1.20.1', 'vanilla', vanilla)], noThumbnail), [
    { profileId: 'p-c', name: '1.20.1 바닐라', minecraft: '1.20.1', loader: 'vanilla', total: 0, thumbnail: null, unavailable: false, unreadable: false },
  ]);

  // 폴더를 읽을 수 없는 프로필도 0장이고, 그 폴더는 보지 않는다.
  const unavailable = profile('p-u', '연결 끊긴 폴더', '', '', missing, { external: true, unavailable: true, unreadable: false });
  assert.deepEqual(await listFolders([unavailable], noThumbnail), [
    { profileId: 'p-u', name: '연결 끊긴 폴더', minecraft: '', loader: '', total: 0, thumbnail: null, unavailable: true, unreadable: false },
  ]);
  assert.equal(fs.existsSync(missing), false);

  // 그림으로 읽지 못해 썸네일이 null 이면 장 수만 준다.
  const broken = path.join(base, '1.21.4-fabric');
  shotsFolder(t, { 'broken.png': 1000 }, broken);
  assert.deepEqual(await listFolders([profile('p-d', '깨진 그림', '1.21.4', 'fabric', broken)], async () => null), [
    { profileId: 'p-d', name: '깨진 그림', minecraft: '1.21.4', loader: 'fabric', total: 1, thumbnail: null, unavailable: false, unreadable: false },
  ]);
});

test('스크린샷 폴더는 게임 폴더 안의 screenshots 다', () => {
  assert.equal(screenshotsDir(path.join('게임', '.cafeteria')), path.join('게임', '.cafeteria', 'screenshots'));
});

test('스크린샷 목록: 폴더가 없으면 빈 목록', async (t) => {
  assert.deepEqual(await listScreenshots(path.join(tempDir(t), 'screenshots')), { total: 0, items: [] });
});

test('스크린샷 목록: 그림 파일만 최신순으로 돌려준다', async (t) => {
  const directory = shotsFolder(t, {
    '2026-01-01_10.00.00.png': 1000,
    '2026-01-03_10.00.00.png': 3000,
    '직접 넣은 사진.JPG': 2000,
    'b.jpeg': 1500,
    'notes.txt': 9000,
    'a.png.bak': 9000,
  });
  fs.mkdirSync(path.join(directory, '폴더.png'));

  const { total, items } = await listScreenshots(directory);
  assert.equal(total, 4);
  assert.deepEqual(
    items.map((item) => item.name),
    ['2026-01-03_10.00.00.png', '직접 넣은 사진.JPG', 'b.jpeg', '2026-01-01_10.00.00.png'],
  );
  assert.deepEqual(items[0], {
    name: '2026-01-03_10.00.00.png',
    file: path.join(directory, '2026-01-03_10.00.00.png'),
    size: Buffer.byteLength('picture 2026-01-03_10.00.00.png'),
    modified: 3000 * 1000,
  });
});

test('스크린샷 목록: 같은 시각이면 이름의 역순', async (t) => {
  const directory = shotsFolder(t, { 'a.png': 1000, 'c.png': 1000, 'b.png': 1000 });
  assert.deepEqual((await listScreenshots(directory)).items.map((item) => item.name), ['c.png', 'b.png', 'a.png']);
});

test('스크린샷 목록: 한 번에 한 쪽씩 나눠서 준다', async (t) => {
  const files = {};

  for (let i = 0; i < SCREENSHOT_PAGE_SIZE + 5; i++) {
    files[`shot-${String(i).padStart(3, '0')}.png`] = 1000 + i;
  }

  const directory = shotsFolder(t, files);
  const first = await listScreenshots(directory, { offset: 0 });
  const second = await listScreenshots(directory, { offset: first.items.length });

  assert.equal(first.total, SCREENSHOT_PAGE_SIZE + 5);
  assert.equal(first.items.length, SCREENSHOT_PAGE_SIZE);
  assert.equal(first.items[0].name, `shot-${String(SCREENSHOT_PAGE_SIZE + 4).padStart(3, '0')}.png`);
  assert.equal(second.items.length, 5);
  assert.equal(second.items.at(-1).name, 'shot-000.png');
  // 화면이 보낸 이상한 offset·limit 는 0 과 한 쪽 크기 안으로 맞춘다.
  assert.equal((await listScreenshots(directory, { offset: -5 })).items[0].name, first.items[0].name);
  assert.equal((await listScreenshots(directory, { offset: '그냥 글자' })).items.length, SCREENSHOT_PAGE_SIZE);
  assert.equal((await listScreenshots(directory, { limit: 100000 })).items.length, SCREENSHOT_PAGE_SIZE);
  assert.equal((await listScreenshots(directory, { offset: 1000 })).items.length, 0);
});

test('스크린샷 목록: 오래된순으로도 준다 (이상한 정렬 값은 최신순)', async (t) => {
  const directory = shotsFolder(t, { 'a.png': 1000, 'b.png': 2000, 'c.png': 3000 });
  assert.deepEqual((await listScreenshots(directory, { order: 'oldest' })).items.map((item) => item.name), ['a.png', 'b.png', 'c.png']);
  assert.deepEqual((await listScreenshots(directory, { order: 'oldest', offset: 2 })).items.map((item) => item.name), ['c.png']);
  assert.deepEqual((await listScreenshots(directory, { order: '../../etc' })).items.map((item) => item.name), ['c.png', 'b.png', 'a.png']);
});

test('스크린샷 목록: 파일을 하나씩 기다리지 않고 함께 확인한다', async (t) => {
  const directory = shotsFolder(t, { 'a.png': 1000, 'b.png': 2000, 'c.png': 3000 });
  const { stat } = fsp;
  let now = 0;
  let most = 0;
  t.mock.method(fsp, 'stat', async (...args) => {
    now += 1;
    most = Math.max(most, now);
    const info = await stat(...args);
    now -= 1;
    return info;
  });

  assert.equal((await listScreenshots(directory)).total, 3);
  assert.equal(most, 3);
});

test('썸네일은 한 번 만들면 담아 두고, 파일의 크기나 고친 시각이 바뀌면 다시 만든다', async (t) => {
  const directory = shotsFolder(t, { 'a.png': 1000, 'b.png': 2000 });
  const file = path.join(directory, 'a.png');
  const made = [];
  const thumbnail = createThumbnails(async (target) => {
    made.push(path.basename(target));
    return `thumb:${made.length}`;
  });

  assert.equal(await thumbnail(file), 'thumb:1');
  assert.equal(await thumbnail(file), 'thumb:1');
  assert.equal(await thumbnail(path.join(directory, 'b.png')), 'thumb:2');
  assert.deepEqual(made, ['a.png', 'b.png']);

  fs.utimesSync(file, 3000, 3000);
  assert.equal(await thumbnail(file), 'thumb:3');
  fs.appendFileSync(file, '!');
  fs.utimesSync(file, 3000, 3000);
  assert.equal(await thumbnail(file), 'thumb:4');
});

test('썸네일은 200장까지 담아 두고, 넘으면 오래 보지 않은 것부터 버린다', async (t) => {
  const names = Array.from({ length: 201 }, (_, index) => `${index}.png`);
  const directory = shotsFolder(t, Object.fromEntries(names.map((name) => [name, 1000])));
  const made = [];
  const thumbnail = createThumbnails(async (file) => {
    made.push(path.basename(file));
    return 'thumb';
  });
  const show = (name) => thumbnail(path.join(directory, name));

  for (const name of names.slice(0, 200)) {
    await show(name);
  }

  await show('0.png');
  await show('200.png');
  made.length = 0;
  await show('0.png');
  await show('2.png');
  await show('1.png');
  assert.deepEqual(made, ['1.png']);
});

test('만들지 못한 썸네일은 담아 두지 않는다. 그사이 없어진 파일은 만들지 않는다', async (t) => {
  const directory = shotsFolder(t, { 'a.png': 1000 });
  // 게임이 아직 쓰는 중인 그림은 읽지 못한다.
  const answers = [null, 'thumb'];
  const thumbnail = createThumbnails(async () => answers.shift());

  assert.equal(await thumbnail(path.join(directory, 'a.png')), null);
  assert.equal(await thumbnail(path.join(directory, 'a.png')), 'thumb');
  assert.equal(await thumbnail(path.join(directory, '없음.png')), null);
});

/** console.error 를 모으면서 task 를 한다. */
async function withErrors(task) {
  const lines = [];
  const original = console.error;
  console.error = (...args) => lines.push(args.join(' '));

  try {
    return { result: await task(), lines };
  } finally {
    console.error = original;
  }
}

test('여러 장 지우기: 옮기지 못한 것만 failed 로 알리고 나머지는 이어서 옮긴다', async (t) => {
  const directory = shotsFolder(t, { 'a.png': 1000, 'b.png': 2000, 'c.png': 3000 });
  const trashed = [];
  const { result, lines } = await withErrors(() =>
    deleteScreenshots(directory, ['a.png', 'b.png', 'c.png'], async (file) => {
      if (file.endsWith('b.png')) {
        throw Object.assign(new Error(`Failed to move item to trash: ${file}`), { code: 'EBUSY' });
      }

      trashed.push(file);
    }),
  );

  assert.deepEqual(result, { deleted: ['a.png', 'c.png'], failed: ['b.png'] });
  assert.deepEqual(trashed, [path.join(path.resolve(directory), 'a.png'), path.join(path.resolve(directory), 'c.png')]);
  assert.equal(lines.length, 1);
  assert.match(lines[0], /EBUSY/);
  assert.equal(lines[0].includes(directory), false, '로그에 경로를 남기지 않는다');
});

test('여러 장 지우기: 그사이 없어진 스크린샷은 지운 것으로 친다', async (t) => {
  const directory = shotsFolder(t, { 'a.png': 1000 });
  const trashed = [];
  const result = await deleteScreenshots(directory, ['없음.png', 'a.png'], async (file) => trashed.push(path.basename(file)));
  assert.deepEqual(result, { deleted: ['없음.png', 'a.png'], failed: [] });
  assert.deepEqual(trashed, ['a.png']);
});

test('여러 장 지우기: 이름이 하나라도 잘못됐거나 200장을 넘으면 한 장도 옮기지 않는다', async (t) => {
  const directory = shotsFolder(t, { 'a.png': 1000, 'notes.txt': 1000 });
  const never = async () => assert.fail('한 장도 옮기지 않아야 한다');

  for (const names of [undefined, null, 'a.png', {}, [], ['a.png', '../a.png'], ['a.png', 'notes.txt'], ['a.png', 42], Array(201).fill('a.png')]) {
    await assert.rejects(deleteScreenshots(directory, names, never), { code: 'BAD_REQUEST' }, JSON.stringify(names));
  }
});

test('스크린샷 이름 검사: 폴더 안의 그림 파일 이름이면 그 경로를 돌려준다', (t) => {
  const directory = shotsFolder(t, { '2026-01-01_10.00.00.png': 1000, '사진 1.jpg': 1000 });

  assert.equal(resolveScreenshot(directory, '2026-01-01_10.00.00.png'), path.join(path.resolve(directory), '2026-01-01_10.00.00.png'));
  assert.equal(resolveScreenshot(directory, '사진 1.jpg'), path.join(path.resolve(directory), '사진 1.jpg'));
});

test('스크린샷 이름 검사: 파일 이름 하나가 아니거나 그림이 아니면 거절한다', (t) => {
  const directory = shotsFolder(t, { 'a.png': 1000 });
  // 폴더 밖의 진짜 파일. 이름 검사를 빠져나가면 이 파일을 가리키게 된다.
  fs.writeFileSync(path.join(path.dirname(directory), 'outside.png'), 'secret');

  const bad = [
    undefined,
    null,
    42,
    ['a.png'],
    { toString: () => 'a.png' },
    '',
    '.',
    '..',
    '../outside.png',
    '..\\outside.png',
    'sub/a.png',
    'sub\\a.png',
    path.join(path.dirname(directory), 'outside.png'),
    '/etc/passwd',
    'C:\\Windows\\win.ini',
    'C:a.png',
    'a.png:stream',
    'a.png\u0000.png',
    'a.png\n',
    'a.txt',
    'a.png.exe',
    'a.png ',
    'a.png.',
    'a',
    `${'가'.repeat(300)}.png`,
  ];

  for (const name of bad) {
    assert.throws(() => resolveScreenshot(directory, name), { code: 'BAD_REQUEST' }, JSON.stringify(String(name)));
  }
});

test('스크린샷 이름 검사: 없는 파일, 폴더, 링크는 찾을 수 없다고 한다', (t) => {
  const directory = shotsFolder(t, { 'a.png': 1000 });
  fs.mkdirSync(path.join(directory, '폴더.png'));
  const outside = path.join(path.dirname(directory), 'outside.png');
  fs.writeFileSync(outside, 'secret');
  let linked = false;

  try {
    fs.symlinkSync(outside, path.join(directory, 'link.png'), 'file');
    linked = true;
  } catch {
    // Windows 에서 개발자 모드가 아니면 심볼릭 링크를 만들 수 없다. 그때는 링크 검사만 건너뛴다.
  }

  for (const name of ['없는 파일.png', '폴더.png', ...(linked ? ['link.png'] : [])]) {
    assert.throws(() => resolveScreenshot(directory, name), { code: 'NO_SCREENSHOT' }, name);
  }
});

test('listFolders 는 폴더를 읽지 못하는 프로필 하나 때문에 전체가 실패하지 않는다', async (t) => {
  const base = tempDir(t, 'cafeteria 한글 폴더-');
  const good = path.join(base, '1.21.4-fabric');
  const broken = path.join(base, '26.3-fabric');
  shotsFolder(t, { 'a.png': 1000 }, good);
  // screenshots 가 폴더가 아니라 파일이면 읽을 때 ENOTDIR 이 난다.
  fs.mkdirSync(broken);
  fs.writeFileSync(screenshotsDir(broken), 'not a folder');
  const errors = [];
  const original = console.error;
  console.error = (...args) => errors.push(args.join(' '));

  let folders;

  try {
    folders = await listFolders(
      [profile('p-x', '깨진 폴더', '26.3', 'fabric', broken), profile('p-a', '1.21.4 Fabric', '1.21.4', 'fabric', good)],
      async (file) => `thumb:${path.basename(file)}`,
    );
  } finally {
    console.error = original;
  }

  assert.deepEqual(folders, [
    { profileId: 'p-x', name: '깨진 폴더', minecraft: '26.3', loader: 'fabric', total: 0, thumbnail: null, unavailable: false, unreadable: true },
    { profileId: 'p-a', name: '1.21.4 Fabric', minecraft: '1.21.4', loader: 'fabric', total: 1, thumbnail: 'thumb:a.png', unavailable: false, unreadable: false },
  ]);
  assert.equal(errors.some((line) => line.includes(base)), false, '로그에 경로를 남기지 않는다');
});

test('프로필 id 가 없거나 모르는 값이면 스크린샷 폴더를 정하지 못하고 NO_PROFILE', async (t) => {
  const store = await new ProfileStore({ root: path.join(tempDir(t), 'profiles'), trash: async (dir) => fs.rmSync(dir, { recursive: true }) }).load();
  const first = await store.create({ name: '1.21.4 Fabric', minecraft: '1.21.4', loader: 'fabric' });
  const second = await store.create({ name: '26.3 서버용', minecraft: '26.3', loader: 'fabric' });
  await store.select(second.id);

  assert.equal(profileScreenshotsDir(store, first.id), screenshotsDir(first.dir));

  // 고른 프로필이 있어도 id 를 보내지 않은 요청은 고른 프로필로 보내지 않는다.
  for (const id of [undefined, null, '', 'nope', 42]) {
    assert.throws(() => profileScreenshotsDir(store, id), { code: 'NO_PROFILE' }, String(id));
  }

  await store.remove(first.id);
  assert.throws(() => profileScreenshotsDir(store, first.id), { code: 'NO_PROFILE' });
});

test('크게 보기용으로 읽는 사이에 파일이 사라지면 경로 없는 SCREENSHOT_READ_FAILED', async (t) => {
  const base = tempDir(t, 'cafeteria 한글 폴더-');
  const directory = shotsFolder(t, { 'gone.png': 1000, 'ok.png': 1000, 'big.png': 1000 }, base);
  const resolved = resolveScreenshot(directory, 'gone.png');
  fs.rmSync(resolved);

  await assert.rejects(readPreview(resolved, 1024), (error) => {
    assert.equal(error.code, 'SCREENSHOT_READ_FAILED');
    assert.equal(JSON.stringify([error.message, error.details]).includes(base), false, '메시지와 details 에 경로가 없다');
    assert.equal(error.message.includes('ENOENT'), false);
    return true;
  });

  assert.match(await readPreview(resolveScreenshot(directory, 'ok.png'), 1024), /^data:image\/png;base64,/);
  await assert.rejects(readPreview(resolveScreenshot(directory, 'big.png'), 3), { code: 'SCREENSHOT_TOO_LARGE' });
});
