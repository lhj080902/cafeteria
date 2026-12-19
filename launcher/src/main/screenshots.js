'use strict';

const fs = require('node:fs');
const fsp = require('node:fs/promises');
const path = require('node:path');
const { LauncherError } = require('./errors');
const { assertAvailable, profileOrThrow } = require('./profile-view');

/*
 * "스크린샷" 화면이 쓰는 프로필 폴더의 screenshots 폴더 다루기: 홈의 폴더 목록, 목록(최신순, 나눠서), 파일 이름 검사, 만든 썸네일 담아 두기, 여러 장 지우기.
 * 화면은 스크린샷을 파일 이름으로만 가리킨다. 경로는 받지 않고, 받은 이름은 resolveScreenshot 으로 검사한 뒤에만 읽거나 끌어 준다.
 * 썸네일 만들기, 클립보드에 넣기, 끌어 주기(Electron 의 nativeImage, clipboard, startDrag)는 main.js 가 맡는다.
 */

/** 스크린샷으로 보여 줄 파일의 확장자 (게임은 png 로 저장한다. 직접 넣은 jpg 도 보여 준다). */
const SCREENSHOT_EXTENSIONS = ['.png', '.jpg', '.jpeg'];
/** 한 번에 보내는 스크린샷 수. 썸네일을 만드는 데 시간이 걸리므로 나눠서 보낸다. */
const SCREENSHOT_PAGE_SIZE = 24;
/** 담아 두는 썸네일의 수. */
const MAX_THUMBNAILS = 200;
/** 한 번에 지울 수 있는 스크린샷 수. */
const MAX_DELETE = 200;
/** 파일 이름의 최대 길이 (Windows 의 한 경로 조각 한도). */
const MAX_NAME_LENGTH = 255;

function screenshotsDir(gameDir) {
  return path.join(gameDir, 'screenshots');
}

function isScreenshotName(name) {
  return SCREENSHOT_EXTENSIONS.includes(path.extname(name).toLowerCase());
}

function notFound() {
  return new LauncherError('NO_SCREENSHOT', '스크린샷을 찾을 수 없습니다. 목록을 새로 고쳐 주세요.');
}

/** 화면이 보낸 이름이 screenshots 폴더 바로 안의 그림 파일 이름인지 보고 그 경로를 돌려준다. 파일이 있는지는 보지 않는다 (resolveScreenshot). */
function screenshotPath(directory, name) {
  if (
    typeof name !== 'string' ||
    name.length === 0 ||
    name.length > MAX_NAME_LENGTH ||
    /[\\/:\u0000-\u001f]/.test(name) ||
    name === '.' ||
    name === '..' ||
    !isScreenshotName(name)
  ) {
    throw new LauncherError('BAD_REQUEST', '스크린샷 이름이 올바르지 않습니다.');
  }

  const root = path.resolve(directory);
  const file = path.resolve(root, name);

  // 위에서 구분자와 콜론을 막았지만, 폴더 밖으로 풀리는 이름이 없는지 한 번 더 본다.
  if (path.dirname(file) !== root || path.basename(file) !== name) {
    throw new LauncherError('BAD_REQUEST', '스크린샷 이름이 올바르지 않습니다.');
  }

  return file;
}

/**
 * 화면이 보낸 스크린샷 이름을 검사하고 그 파일의 경로를 돌려준다.
 * 이름은 폴더 구분자와 콜론(드라이브 문자, NTFS 스트림)이 없는 파일 이름 하나여야 하고(png, jpg), 가리키는 곳이 screenshots 폴더 바로 안의 보통 파일이어야 한다
 * (바로 가기·심볼릭 링크처럼 다른 곳을 가리키는 것은 받지 않는다).
 *
 * 끌어 주기(startDrag)는 끌기가 시작된 바로 그때 불러야 해서, 기다리지 않고 바로 답한다 (동기).
 *
 * @param {string} directory screenshots 폴더
 * @param {unknown} name 화면이 보낸 파일 이름
 * @returns {string} 파일 경로
 */
function resolveScreenshot(directory, name) {
  const file = screenshotPath(directory, name);
  let info;

  try {
    info = fs.lstatSync(file);
  } catch {
    throw notFound();
  }

  if (!info.isFile()) {
    throw notFound();
  }

  return file;
}

/**
 * screenshots 폴더의 스크린샷을 최신순(order 가 'oldest' 면 오래된순, 고친 시각 기준)으로 offset 부터 limit 개 돌려준다.
 * 폴더가 없으면 빈 목록.
 *
 * @param {string} directory screenshots 폴더
 * @param {{offset?: number, limit?: number, order?: string}} [options] order 는 'newest'(기본) 또는 'oldest'. 그 밖의 값은 최신순.
 * @returns {Promise<{total: number, items: {name: string, file: string, size: number, modified: number}[]}>}
 *   file 은 메인 프로세스가 썸네일을 만들 때 쓴다 (화면에는 넘기지 않는다)
 */
async function listScreenshots(directory, { offset = 0, limit = SCREENSHOT_PAGE_SIZE, order = 'newest' } = {}) {
  let entries;

  try {
    entries = await fsp.readdir(directory, { withFileTypes: true });
  } catch (error) {
    if (error.code === 'ENOENT') {
      return { total: 0, items: [] };
    }

    throw new LauncherError('SCREENSHOTS_UNREADABLE', '스크린샷 폴더를 읽지 못했습니다.', { cause: error.code });
  }

  const found = [];
  const pictures = entries.filter((entry) => entry.isFile() && isScreenshotName(entry.name));

  await Promise.all(
    pictures.map(async ({ name }) => {
      const file = path.join(directory, name);

      try {
        const info = await fsp.stat(file);
        found.push({ name, file, size: info.size, modified: info.mtimeMs });
      } catch {
        // 목록을 읽는 사이에 지워진 파일은 빼고 보여 준다.
      }
    }),
  );

  // 같은 시각이면 이름의 역순 (게임이 붙이는 이름은 찍은 시각 순이다).
  found.sort((a, b) => b.modified - a.modified || (a.name < b.name ? 1 : a.name > b.name ? -1 : 0));

  if (order === 'oldest') {
    found.reverse();
  }

  const start = Math.max(0, Math.floor(Number(offset) || 0));
  const count = Math.max(1, Math.min(SCREENSHOT_PAGE_SIZE, Math.floor(Number(limit) || SCREENSHOT_PAGE_SIZE)));

  return { total: found.length, items: found.slice(start, start + count) };
}

/**
 * 썸네일을 만들고 담아 둔다. 같은 파일(경로·크기·고친 시각)이면 만들어 둔 것을 주고, MAX_THUMBNAILS 를 넘으면 오래 보지 않은 것부터 버린다.
 * 만들지 못한 것(null)은 담아 두지 않는다 (게임이 아직 쓰는 중일 수 있다).
 *
 * @param {(file: string) => Promise<string | null>} make 썸네일(data: 주소)을 만든다
 * @returns {(file: string) => Promise<string | null>} 없어진 파일이면 null
 */
function createThumbnails(make) {
  /** 오래 보지 않은 것이 앞에 온다 (Map 은 넣은 순서를 지킨다). */
  const kept = new Map();

  return async (file) => {
    const info = await fsp.stat(file).catch(() => null);

    if (!info) {
      return null;
    }

    const key = [file, info.size, info.mtimeMs].join('|');
    const thumbnail = kept.get(key) || (await make(file));
    kept.delete(key);

    if (thumbnail) {
      kept.set(key, thumbnail);

      if (kept.size > MAX_THUMBNAILS) {
        kept.delete(kept.keys().next().value);
      }
    }

    return thumbnail;
  };
}

/**
 * 여러 장을 휴지통으로 옮긴다. 이름이 하나라도 올바르지 않거나 MAX_DELETE 를 넘으면 한 장도 옮기지 않고 거절한다.
 * 옮기지 못한 것은 failed 로 알리고 나머지를 이어서 옮긴다. 그사이 없어진 것은 할 일이 없으므로 지운 것으로 친다.
 *
 * @param {string} directory screenshots 폴더
 * @param {unknown} names 화면이 보낸 파일 이름들
 * @param {(file: string) => Promise<void>} trash 파일 하나를 휴지통으로 옮긴다
 * @returns {Promise<{deleted: string[], failed: string[]}>}
 */
async function deleteScreenshots(directory, names, trash) {
  if (!Array.isArray(names) || names.length === 0 || names.length > MAX_DELETE) {
    throw new LauncherError('BAD_REQUEST', '삭제할 스크린샷 목록이 올바르지 않습니다.');
  }

  names.forEach((name) => screenshotPath(directory, name));
  const deleted = [];
  const failed = [];

  for (const name of names) {
    try {
      await trash(resolveScreenshot(directory, name));
      deleted.push(name);
    } catch (error) {
      if (error.code === 'NO_SCREENSHOT') {
        deleted.push(name);
      } else {
        failed.push(name);
        console.error('[screenshots:deleteMany]', error.code || error.name);
      }
    }
  }

  return { deleted, failed };
}

/**
 * 스크린샷 창 홈의 폴더 목록: 프로필마다 스크린샷 장 수와 가장 최근 1장의 썸네일. 프로필 순서 그대로.
 * 폴더를 읽을 수 없는 프로필(unavailable)은 그 폴더를 보지 않고 0장으로 둔다.
 * 폴더를 열었는데 읽지 못한 프로필은 0장에 unreadable: true (요청 전체가 실패하지 않는다).
 *
 * @param {object[]} profiles 프로필 저장소의 기록 (store.list())
 * @param {(file: string) => Promise<string | null>} thumbnail 스크린샷 파일로 썸네일(data: 주소)을 만든다. 그림으로 읽지 못하면 null
 * @returns {Promise<{profileId: string, name: string, minecraft: string, loader: string, total: number, thumbnail: string | null,
 *   unavailable: boolean, unreadable: boolean}[]>}
 */
async function listFolders(profiles, thumbnail) {
  const folders = [];

  for (const profile of profiles) {
    const unavailable = profile.unavailable === true;
    let { total, items } = { total: 0, items: [] };
    let unreadable = false;

    if (!unavailable) {
      try {
        ({ total, items } = await listScreenshots(screenshotsDir(profile.dir), { limit: 1 }));
      } catch (error) {
        // 한 프로필의 폴더를 읽지 못해도(권한, screenshots 가 파일) 나머지 칸은 보여 준다. 그 칸은 빈 폴더처럼 보인다. 경로는 남기지 않는다.
        unreadable = true;
        console.error('[screenshots:folders]', error.code || error.name);
      }
    }

    folders.push({
      profileId: profile.id,
      name: profile.name,
      minecraft: profile.minecraft,
      loader: profile.loader,
      total,
      thumbnail: items.length > 0 ? await thumbnail(items[0].file) : null,
      unavailable,
      unreadable,
    });
  }

  return folders;
}

const IMAGE_TYPES = { '.png': 'image/png', '.jpg': 'image/jpeg', '.jpeg': 'image/jpeg' };

/**
 * 스크린샷 파일을 크게 보기용 data: 주소로 읽는다. 읽는 사이에 지워지거나 읽을 수 없게 돼도
 * 파일 시스템 오류의 메시지(PC 경로가 든다) 대신 코드만 남긴 SCREENSHOT_READ_FAILED 를 던진다.
 */
async function readPreview(file, maxBytes) {
  let data;

  try {
    const info = await fsp.stat(file);

    if (info.size > maxBytes) {
      throw new LauncherError('SCREENSHOT_TOO_LARGE', '파일이 너무 커서 크게 보여 줄 수 없습니다. 스크린샷 폴더에서 열어 주세요.');
    }

    data = await fsp.readFile(file);
  } catch (error) {
    if (error instanceof LauncherError) {
      throw error;
    }

    throw new LauncherError('SCREENSHOT_READ_FAILED', '스크린샷을 읽지 못했습니다.', { cause: error.code || error.name });
  }

  return `data:${IMAGE_TYPES[path.extname(file).toLowerCase()]};base64,${data.toString('base64')}`;
}

/**
 * 스크린샷 요청이 가리키는 screenshots 폴더. 없는 id 나 id 가 아닌 값(보내지 않은 것 포함)은 NO_PROFILE,
 * 폴더를 읽을 수 없는 프로필이면 PROFILE_UNAVAILABLE.
 *
 * @param {import('./profiles').ProfileStore} store
 */
function profileScreenshotsDir(store, profileId) {
  return screenshotsDir(assertAvailable(profileOrThrow(store, profileId)).dir);
}

module.exports = {
  readPreview, profileScreenshotsDir, SCREENSHOT_EXTENSIONS, SCREENSHOT_PAGE_SIZE, screenshotsDir, resolveScreenshot, listScreenshots, listFolders, createThumbnails, deleteScreenshots,
};
