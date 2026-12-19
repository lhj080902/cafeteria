'use strict';

const { withoutPaths } = require('./errors');
const { readJson, writeFileAtomic } = require('./fs-util');

const MIN_MEMORY_GB = 2;
const MAX_MEMORY_GB = 32;

const RESOLUTION_LIMITS = Object.freeze({ width: [640, 7680], height: [360, 4320] });
const MAX_JVM_ARGS_LENGTH = 1000;

const DEFAULTS = Object.freeze({
  memoryGb: 4,
  /** 게임 창 크기를 직접 정할지 여부. 꺼져 있으면 마인크래프트 기본 크기로 열린다. */
  resolutionEnabled: false,
  resolutionWidth: 1280,
  resolutionHeight: 720,
  /** 기본 JVM 옵션 뒤에 덧붙일 인수. */
  jvmArgs: '',
  /** 1.x 의 Java 실행 파일 설정. 이제 프로필마다 정하고, 처음 켤 때 옮기기(profile-migration.js)가 첫 프로필로 옮길 때만 읽는다. */
  javaPath: '',
  closeOnLaunch: false,
  /** 런처를 켤 때와 켜 둔 동안(한 시간마다) 새 버전이 있는지 확인하고 자동으로 내려받을지 여부. */
  autoUpdate: true,
  /** 런처를 켤 때 설치된 모드의 새 버전이 있는지 확인할지 여부. 확인만 하고, 바꾸는 것은 사용자가 누를 때 한다. */
  modUpdateCheck: true,
  /** 공식 런처 실행 파일 경로. 비어 있으면 자동으로 찾는다. */
  launcherPath: '',
  /** 1.x 의 게임 폴더 설정 (비어 있으면 기본 위치). 이제 프로필마다 폴더가 있고, 처음 켤 때 옮기기가 옛 폴더를 찾을 때만 읽는다. */
  gameDir: '',
  /** 게임을 여는 방식. 'direct' 는 런처가 직접 실행하고, 'official' 은 공식 런처에 맡긴다. */
  launchMode: 'direct',
  /** CurseForge API 키. { encrypted: base64 } 또는 { plain: string } 형태로 저장한다. */
  curseforgeKey: null,
});

/**
 * 런처 설정 저장소 (userData/settings.json).
 * CurseForge API 키는 가능하면 OS 보안 저장소(Windows DPAPI 등)로 암호화해서 저장하고,
 * 화면(renderer)에는 키 값 자체를 절대 넘기지 않는다.
 */
class SettingsStore {
  /**
   * @param {string} file
   * @param {{isAvailable: () => boolean, encrypt: (text: string) => Buffer, decrypt: (data: Buffer) => string} | null} vault
   */
  constructor(file, vault = null) {
    this.file = file;
    this.vault = vault;
    this.values = { ...DEFAULTS };
    /** 바꾸는 작업을 한 줄로 세운다. 겹쳐 불러도 서로의 변경을 덮어쓰지 않는다. */
    this.queue = Promise.resolve();
  }

  async load() {
    const stored = await readJson(this.file, {});
    this.values = { ...DEFAULTS, ...sanitize(stored) };

    if (isStoredKey(stored.curseforgeKey)) {
      this.values.curseforgeKey = stored.curseforgeKey;
    }

    return this;
  }

  /** 화면에 넘겨도 되는 값만 담은 사본. 옛 게임 폴더·Java 설정은 넣지 않는다 (프로필마다 정한다). */
  publicView() {
    const { curseforgeKey, gameDir, javaPath, ...rest } = this.values;
    return { ...rest, hasCurseforgeKey: Boolean(this.curseforgeKey()) };
  }

  get(name) {
    return this.values[name];
  }

  async update(partial) {
    // 쓰기에 실패하면 메모리 값도 바뀌지 않도록, 다음 값을 파일에 쓴 뒤에 반영한다.
    // 옛 게임 폴더·Java 설정은 화면에서 바꾸지 않는다. 파일에 있던 값은 그대로 남는다.
    const { gameDir, javaPath, ...changes } = sanitize(partial);
    await this.commit(() => ({ ...this.values, ...changes }));
    return this.publicView();
  }

  /** 기본값의 화면용 사본. CurseForge 키는 값 없이 있는지만 알린다. */
  defaultsView() {
    const { curseforgeKey, gameDir, javaPath, ...rest } = DEFAULTS;
    return { ...rest, hasCurseforgeKey: Boolean(this.curseforgeKey()) };
  }

  /** 게임 실행 옵션. 바로 실행에서는 실행 인수를 만들 때 쓰고, 공식 런처로 실행에서는 공식 런처 프로필에 넣는다. Java 는 프로필의 것을 쓴다. */
  profileOptions() {
    const { memoryGb, jvmArgs, resolutionEnabled, resolutionWidth, resolutionHeight } = this.values;
    return {
      memoryGb,
      jvmArgs,
      resolution: resolutionEnabled ? { width: resolutionWidth, height: resolutionHeight } : null,
    };
  }

  async setCurseforgeKey(key) {
    const trimmed = typeof key === 'string' ? key.trim() : '';

    let stored;

    if (!trimmed) {
      stored = null;
    } else if (this.vault && this.vault.isAvailable()) {
      stored = { encrypted: this.vault.encrypt(trimmed).toString('base64') };
    } else {
      stored = { plain: trimmed };
    }

    await this.commit(() => ({ ...this.values, curseforgeKey: stored }));
    return this.publicView();
  }

  /** 저장된 CurseForge API 키. 없거나 복호화할 수 없으면 빈 문자열. */
  curseforgeKey() {
    const stored = this.values.curseforgeKey;

    if (!stored) {
      return '';
    }

    if (typeof stored.plain === 'string') {
      return stored.plain;
    }

    if (typeof stored.encrypted === 'string' && this.vault && this.vault.isAvailable()) {
      try {
        return this.vault.decrypt(Buffer.from(stored.encrypted, 'base64'));
      } catch {
        // 다른 PC·계정에서 암호화된 값이면 풀 수 없다. 키가 없는 것으로 취급해 다시 입력받는다.
        return '';
      }
    }

    return '';
  }

  /** 다음 값을 파일에 쓰고, 성공한 뒤에만 this.values 로 삼는다. */
  commit(build) {
    const result = this.queue.then(async () => {
      // 앞 작업이 끝난 뒤의 최신 값으로 다음 값을 만든다.
      const next = build();
      await withoutPaths('SETTINGS_SAVE_FAILED', '다른 프로그램이 설정 파일을 쓰고 있거나 디스크에 쓸 수 없습니다. 잠시 뒤에 다시 시도해 주세요.', () =>
        writeFileAtomic(this.file, JSON.stringify(next, null, 2)),
      );
      this.values = next;
    });
    // 실패한 작업이 뒤의 작업을 막지 않게 한다.
    this.queue = result.catch(() => {});
    return result;
  }
}

function isStoredKey(value) {
  return Boolean(value) && typeof value === 'object' && (typeof value.encrypted === 'string' || typeof value.plain === 'string');
}

/** 형식이 맞는 항목만 골라낸다. 알 수 없는 항목과 잘못된 값은 버린다. */
function sanitize(input) {
  const result = {};

  if (!input || typeof input !== 'object') {
    return result;
  }

  if (Number.isFinite(input.memoryGb)) {
    result.memoryGb = Math.min(MAX_MEMORY_GB, Math.max(MIN_MEMORY_GB, Math.round(input.memoryGb)));
  }

  for (const name of ['closeOnLaunch', 'resolutionEnabled', 'autoUpdate', 'modUpdateCheck']) {
    if (typeof input[name] === 'boolean') {
      result[name] = input[name];
    }
  }

  for (const [name, [min, max]] of [['resolutionWidth', RESOLUTION_LIMITS.width], ['resolutionHeight', RESOLUTION_LIMITS.height]]) {
    if (Number.isFinite(input[name])) {
      result[name] = Math.min(max, Math.max(min, Math.round(input[name])));
    }
  }

  if (typeof input.jvmArgs === 'string') {
    // 프로필 파일에 한 줄로 들어가는 값이라 줄바꿈과 탭은 공백으로 바꾼다.
    result.jvmArgs = input.jvmArgs.replace(/\s+/g, ' ').trim().slice(0, MAX_JVM_ARGS_LENGTH);
  }

  if (input.launchMode === 'direct' || input.launchMode === 'official') {
    result.launchMode = input.launchMode;
  }

  for (const name of ['launcherPath', 'gameDir', 'javaPath']) {
    if (typeof input[name] === 'string') {
      result[name] = input[name].trim();
    }
  }

  return result;
}

module.exports = { SettingsStore, DEFAULTS, MIN_MEMORY_GB, MAX_MEMORY_GB, RESOLUTION_LIMITS };
