'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { tempDir } = require('./helpers');
const {
  parseOptions,
  serializeOptions,
  mergeOptions,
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

const target = () => parseOptions(lines('version:4189', 'fov:0.5', 'resourcePacks:["a"]', 'key_key.attack:key.mouse.right', 'onlyHere:1'));
const source = () => parseOptions(lines('version:3465', 'fov:1.0', 'resourcePacks:["b"]', 'key_key.attack:key.mouse.left', 'key_key.new:key.keyboard.k', 'gamma:2'));

test('조작키만 합치면 key_ 줄만 원본 값이 되고 나머지는 받는 쪽 값이다', () => {
  const merged = mergeOptions(target(), source(), isKeyLine);
  assert.deepEqual(keyOf(merged, 'key_key.attack'), ['key.mouse.left']);
  assert.deepEqual(keyOf(merged, 'fov'), ['0.5']);
  assert.deepEqual(keyOf(merged, 'gamma'), []);
});

test('게임 설정만 합치면 resourcePacks 와 key_ 줄은 받는 쪽 값이다', () => {
  const merged = mergeOptions(target(), source(), isOptionLine);
  assert.deepEqual(keyOf(merged, 'fov'), ['1.0']);
  assert.deepEqual(keyOf(merged, 'resourcePacks'), ['["a"]']);
  assert.deepEqual(keyOf(merged, 'key_key.attack'), ['key.mouse.right']);
});

test('받는 쪽에만 있는 줄은 남는다', () => {
  const merged = mergeOptions(target(), source(), isOptionLine);
  assert.deepEqual(keyOf(merged, 'onlyHere'), ['1']);
  assert.deepEqual(merged.lines.map((l) => l.key).slice(0, 3), ['version', 'fov', 'resourcePacks']);
});

test('원본에만 있는 고른 줄은 끝에 더해진다', () => {
  const merged = mergeOptions(target(), source(), isOptionLine);
  assert.equal(merged.lines.at(-1).key, 'gamma');
  const keys = mergeOptions(target(), source(), isKeyLine);
  assert.equal(keys.lines.at(-1).key, 'key_key.new');
});

test('version 은 둘 중 작은 값', () => {
  assert.deepEqual(keyOf(mergeOptions(target(), source(), isKeyLine), 'version'), ['3465']);
  const newer = parseOptions(lines('version:5000', 'a:1'));
  assert.deepEqual(keyOf(mergeOptions(source(), newer, () => false), 'version'), ['3465']);
});

test('받는 쪽 파일이 없으면 고른 줄과 원본 version 만으로 만든다', () => {
  const merged = mergeOptions(null, source(), isKeyLine);
  assert.equal(serializeOptions(merged), lines('version:3465', 'key_key.attack:key.mouse.left', 'key_key.new:key.keyboard.k'));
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
