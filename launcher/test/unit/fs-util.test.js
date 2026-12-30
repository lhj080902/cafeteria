'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const fsp = require('node:fs/promises');
const path = require('node:path');
const { test } = require('node:test');
const { writeFileAtomic } = require('../../src/main/fs-util');
const { tempDir } = require('./helpers');

test('writeFileAtomic 은 실패해도 임시 파일을 남기지 않는다', async (t) => {
  const directory = tempDir(t);
  const file = path.join(directory, 'data.json');

  await writeFileAtomic(file, '{"a":1}');
  assert.equal(fs.readFileSync(file, 'utf8'), '{"a":1}');
  assert.deepEqual(fs.readdirSync(directory), ['data.json']);

  // 대상 자리에 폴더가 있어서, 임시 파일을 다 쓴 뒤 이름을 바꾸지 못한다.
  const blocked = path.join(directory, 'blocked');
  fs.mkdirSync(blocked);

  await assert.rejects(writeFileAtomic(blocked, '쓰지 못할 내용'), (error) => /^E[A-Z]+$/.test(error.code));
  assert.deepEqual(fs.readdirSync(directory).filter((name) => name.endsWith('.tmp')), []);
  assert.deepEqual(fs.readdirSync(directory).sort(), ['blocked', 'data.json']);
  assert.deepEqual(fs.readdirSync(blocked), []);
});

test('writeFileAtomic 은 다른 프로그램이 대상 파일을 잠깐 읽고 있으면 기다렸다 바꾼다', async (t) => {
  const directory = tempDir(t);
  const file = path.join(directory, 'data.json');
  await writeFileAtomic(file, '예전');

  const { rename } = fsp;
  let failures;
  const renames = t.mock.method(fsp, 'rename', async (from, to) => {
    if (failures.length > 0) {
      throw Object.assign(new Error('rename'), { code: failures.shift() });
    }

    return rename(from, to);
  });

  failures = ['EPERM', 'EACCES', 'EBUSY'];
  await writeFileAtomic(file, '새것');
  assert.equal(fs.readFileSync(file, 'utf8'), '새것');

  // 자리가 없는 것 같은 다른 오류는 기다려도 소용없으므로 바로 알린다.
  renames.mock.resetCalls();
  failures = ['ENOSPC'];
  await assert.rejects(writeFileAtomic(file, '못 씀'), { code: 'ENOSPC' });
  assert.equal(renames.mock.callCount(), 1);

  // 계속 잡고 있으면 끝없이 기다리지 않는다.
  failures = Array(1000).fill('EPERM');
  await assert.rejects(writeFileAtomic(file, '못 씀'), { code: 'EPERM' });
  assert.equal(fs.readFileSync(file, 'utf8'), '새것');
  assert.deepEqual(fs.readdirSync(directory), ['data.json']);
});
