'use strict';

const fsp = require('node:fs/promises');
const path = require('node:path');
const { IN_USE_CODES } = require('./errors');

async function exists(file) {
  try {
    await fsp.access(file);
    return true;
  } catch {
    return false;
  }
}

/** 쓰는 도중 프로그램이 꺼져도 기존 파일이 깨지지 않도록 임시 파일에 쓴 뒤 이름을 바꾼다. */
async function writeFileAtomic(file, content) {
  await fsp.mkdir(path.dirname(file), { recursive: true });
  const temporary = `${file}.${process.pid}.tmp`;

  try {
    await fsp.writeFile(temporary, content);
    await renameOver(temporary, file);
  } catch (error) {
    // 다 쓰지 못했거나 이름을 바꾸지 못하면(대상 자리에 폴더가 있는 경우 등) 임시 파일이 남는다. 지우고 원래 오류를 알린다.
    await fsp.rm(temporary, { force: true }).catch(() => {});
    throw error;
  }
}

/** 이름을 바꿔 대상 파일을 갈아 끼운다. 누가(백신, 이 런처의 다른 요청) 대상을 읽는 동안에는 Windows 가 거절하므로, 0.2초쯤까지는 다시 해 본다. */
async function renameOver(from, to) {
  for (let wait = 1; ; wait += 1) {
    try {
      await fsp.rename(from, to);
      return;
    } catch (error) {
      if (wait > 20 || !IN_USE_CODES.includes(error.code)) {
        throw error;
      }

      // 기다리는 시간을 조금씩 늘린다. 같은 간격으로 하면 그 간격으로 읽는 쪽과 계속 겹친다.
      await new Promise((resolve) => setTimeout(resolve, wait));
    }
  }
}

async function readJson(file, fallback) {
  try {
    return JSON.parse(await fsp.readFile(file, 'utf8'));
  } catch {
    return fallback;
  }
}

module.exports = { exists, writeFileAtomic, readJson, renameOver };
