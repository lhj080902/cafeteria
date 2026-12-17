'use strict';

const assert = require('node:assert/strict');
const fsp = require('node:fs/promises');
const path = require('node:path');
const { test } = require('node:test');
const { unexpectedMessage } = require('../../src/main/errors');
const { tempDir } = require('./helpers');

test('예상 못 한 파일 오류의 글에는 코드만 적고 PC 의 경로를 적지 않는다', async (t) => {
  const missing = path.join(tempDir(t), '없는 폴더', '없는 파일');
  const error = await fsp.rename(missing, `${missing}.2`).catch((failure) => failure);
  assert.ok(error.message.includes(missing), '원래 글에는 경로가 들어 있다');
  assert.equal(unexpectedMessage(error), '예상하지 못한 오류가 발생했습니다: ENOENT');
  assert.equal(unexpectedMessage(new TypeError('x is not a function')), '예상하지 못한 오류가 발생했습니다: x is not a function');
});
