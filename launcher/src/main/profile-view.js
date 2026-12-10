'use strict';

const fsp = require('node:fs/promises');
const path = require('node:path');
const { LauncherError } = require('./errors');
const { profileRunning } = require('./game-running');
const { isFresh } = require('./profile-settings-import');
const { hasCafeteria } = require('./versions');

/*
 * 프로필 저장소(profiles.js)의 기록을 화면에 넘길 모양으로 바꾸고, 화면이 보낸 프로필 id 를 저장소에서 찾는다.
 * 화면은 프로필을 id 로만 가리킨다. 폴더 경로(dir, folder)는 화면에 넘기지 않고 화면에서 받지도 않는다.
 */

/** 그 프로필에 Cafeteria 모드가 들어가는지: Cafeteria 가 있는 버전의 Fabric 프로필. 폴더를 읽을 수 없는 프로필은 false. */
function profileHasCafeteria(profile) {
  return profile.unavailable !== true && profile.loader === 'fabric' && hasCafeteria(profile.minecraft);
}

/** 그 프로필의 mods 폴더에서 켜 둔 모드(.jar 파일) 수. 폴더가 없거나 읽지 못하면 0. 꺼 둔 모드(.jar.disabled)는 세지 않는다 (mods.js 와 같은 규칙). */
async function enabledModCount(dir) {
  const entries = await fsp.readdir(path.join(dir, 'mods'), { withFileTypes: true }).catch(() => []);
  return entries.filter((entry) => entry.isFile() && entry.name.toLowerCase().endsWith('.jar')).length;
}

/**
 * 화면에 넘기는 프로필 하나. 폴더를 읽을 수 없는 프로필(unavailable)은 폴더를 보지 않는다 (버전·로더가 빈 값이라 던지지도 않는다).
 *
 * @param {object} profile 프로필 저장소의 기록
 * @param {{childDir?: string | null}} [options] childDir: 런처가 직접 띄운 게임의 프로필 폴더 (없으면 null)
 * @returns {Promise<{id: string, name: string, minecraft: string, loader: string, javaPath: string, createdAt: number,
 *   lastPlayedAt: number | null, external: boolean, cafeteria: boolean, unavailable: boolean, fresh: boolean, running: boolean, mods: number}>}
 *   fresh: 만들고 한 번도 켜지 않은 프로필(options.txt 도 Cafeteria 설정도 없음), running: 그 프로필의 게임이 켜져 있음,
 *   mods: 켜 둔 모드 수 (프로필 탭의 카드에 보인다)
 */
async function profileView(profile, { childDir = null } = {}) {
  const unavailable = profile.unavailable === true;
  const view = {
    id: profile.id,
    name: profile.name,
    minecraft: profile.minecraft,
    loader: profile.loader,
    javaPath: profile.javaPath,
    createdAt: profile.createdAt,
    lastPlayedAt: profile.lastPlayedAt,
    external: profile.external,
    cafeteria: profileHasCafeteria(profile),
    unavailable,
  };

  if (unavailable) {
    return { ...view, fresh: false, running: false, mods: 0 };
  }

  return {
    ...view,
    fresh: await isFresh(profile.dir),
    running: await profileRunning({ dir: profile.dir, childDir }),
    mods: await enabledModCount(profile.dir),
  };
}

/**
 * 화면이 보낸 프로필 id 로 저장소의 기록을 찾는다. 없으면(지워졌거나 id 가 아닌 값) NO_PROFILE.
 *
 * @param {import('./profiles').ProfileStore} store
 * @param {unknown} id
 */
function profileOrThrow(store, id) {
  const profile = typeof id === 'string' ? store.get(id) : null;

  if (!profile) {
    throw new LauncherError('NO_PROFILE', '그 프로필을 찾을 수 없습니다. 이미 지워졌을 수 있습니다.');
  }

  return profile;
}

/** 폴더를 읽을 수 없는 프로필(연결이 끊긴 드라이브 등)로는 게임을 켜거나 그 폴더의 파일을 다루지 않는다. */
function assertAvailable(profile) {
  if (profile.unavailable === true) {
    throw new LauncherError('PROFILE_UNAVAILABLE', '이 프로필의 폴더를 읽을 수 없습니다. 폴더가 연결돼 있는지 확인해 주세요.');
  }

  return profile;
}

module.exports = { profileHasCafeteria, profileView, profileOrThrow, assertAvailable };
