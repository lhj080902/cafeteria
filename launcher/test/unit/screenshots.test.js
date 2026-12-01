'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { test } = require('node:test');
const { SCREENSHOT_PAGE_SIZE, listScreenshots, resolveScreenshot, screenshotsDir } = require('../../src/main/screenshots');
const { tempDir } = require('./helpers');

/** 게임 폴더에 screenshots 폴더를 만들고 이름 → 고친 시각(초)대로 파일을 둔다. */
function shotsFolder(t, files) {
  const directory = screenshotsDir(tempDir(t));
  fs.mkdirSync(directory, { recursive: true });

  for (const [name, seconds] of Object.entries(files)) {
    const file = path.join(directory, name);
    fs.writeFileSync(file, `picture ${name}`);
    fs.utimesSync(file, seconds, seconds);
  }

  return directory;
}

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
