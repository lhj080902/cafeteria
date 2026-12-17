'use strict';

const fsp = require('node:fs/promises');
const path = require('node:path');
const AdmZip = require('adm-zip');

/** 목록에 보여 줄 모드 아이콘의 최대 크기. 이보다 큰 이미지는 무시한다. */
const MAX_ICON_BYTES = 256 * 1024;

/**
 * @typedef {object} Metadata jar 안의 fabric.mod.json 에서 읽은 것. 없는 항목은 undefined 다
 * @property {string} [id]
 * @property {string} [name]
 * @property {string} [version]
 * @property {string} [description]
 * @property {string} [icon] data URI
 * @property {unknown} [minecraft] 적어 둔 Minecraft 버전 (depends.minecraft 그대로. 글이나 배열이 아닐 수도 있다)
 * @property {true} [notFabric] fabric.mod.json 이 없는 파일 (Forge 모드, 모드가 아닌 jar, 깨진 파일). 이때 나머지는 모두 없다
 */

/**
 * 모드 jar 에서 읽은 정보를 담아 둔다. 런처 전체가 하나를 함께 써서, 목록·켜기/끄기·플레이마다 모든 jar 를 다시 열지 않는다.
 * 크기나 수정 시각이 바뀐 파일은 다시 읽는다 (둘 다 같은데 내용만 다른 파일은 알아채지 못한다).
 */
class ModMetadataCache {
  constructor() {
    /** 파일 경로 → { key, metadata(약속) } */
    this.entries = new Map();
    /** 지금까지 jar 를 읽은 횟수 */
    this.reads = 0;
  }

  /**
   * @param {string} file jar 파일의 경로
   * @param {import('node:fs').Stats} stat 그 파일의 크기와 수정 시각
   * @returns {Promise<Metadata>} 읽을 수 없는 파일은 빈 정보
   */
  read(file, stat) {
    const key = `${stat.size}|${stat.mtimeMs}`;
    const known = this.entries.get(file);

    if (known && known.key === key) {
      return known.metadata;
    }

    this.reads += 1;
    const entry = { key };
    entry.metadata = fsp.readFile(file).then(parseMetadata, () => {
      // 다른 프로그램이 잡고 있는 파일일 수 있으므로 담아 두지 않고 다음에 다시 읽는다.
      if (this.entries.get(file) === entry) {
        this.entries.delete(file);
      }

      return {};
    });
    this.entries.set(file, entry);
    return entry.metadata;
  }

  /**
   * 폴더의 목록을 다 읽은 뒤에 부른다. 그 폴더에 있던 파일 가운데 이제 없는 것의 정보를 버린다.
   *
   * @param {Set<string>} files 지금 있는 파일의 경로
   * @param {string} folder 그 파일들이 든 폴더. 다른 프로필 폴더의 정보는 그대로 둔다
   */
  keep(files, folder) {
    for (const file of this.entries.keys()) {
      if (path.dirname(file) === folder && !files.has(file)) {
        this.entries.delete(file);
      }
    }
  }
}

/** @returns {Metadata} Fabric 모드가 아니거나 fabric.mod.json 을 읽을 수 없으면 이름 없는 정보 (목록에는 파일 이름으로만 보인다) */
function parseMetadata(data) {
  let zip;
  let entry;

  try {
    zip = new AdmZip(data);
    entry = zip.getEntry('fabric.mod.json');
  } catch {
    entry = null;
  }

  if (!entry) {
    return { notFabric: true };
  }

  try {
    const json = JSON.parse(entry.getData().toString('utf8'));
    return {
      id: typeof json.id === 'string' ? json.id : undefined,
      name: typeof json.name === 'string' ? json.name : undefined,
      version: typeof json.version === 'string' ? json.version : undefined,
      description: typeof json.description === 'string' ? json.description : undefined,
      icon: readIcon(zip, json.icon),
      minecraft: json.depends ? json.depends.minecraft : undefined,
    };
  } catch {
    return {};
  }
}

/** fabric.mod.json 의 icon 항목이 가리키는 PNG 를 data URI 로 읽는다. 없거나 너무 크면 undefined. */
function readIcon(zip, iconPath) {
  if (typeof iconPath !== 'string' || !iconPath.toLowerCase().endsWith('.png')) {
    return undefined;
  }

  const entry = zip.getEntry(iconPath.replace(/^\.?\//, ''));

  if (!entry || entry.isDirectory || entry.header.size > MAX_ICON_BYTES) {
    return undefined;
  }

  return `data:image/png;base64,${entry.getData().toString('base64')}`;
}

/** fabric.mod.json 의 버전 조건 하나: 비교 기호(없으면 같음), 숫자, 끝자리 x(무엇이든), 스냅샷 표시(-rc.1). + 뒤는 비교에 쓰지 않는다. */
const CONDITION = /^(>=|<=|>|<|=|~|\^)?(\d+(?:\.\d+)*)((?:\.[xX*])+)?(-[-0-9A-Za-z.]*)?(?:\+.*)?$/;

/**
 * 모드가 적어 둔 Minecraft 버전(depends.minecraft)이 이 버전과 **확실히** 어긋나서 Fabric 이 게임을 켜 주지 않을지.
 * Fabric Loader 의 규칙(VersionPredicateParser)대로 본다: 배열은 그 가운데 하나만, 글 하나 안의 띄어 쓴 조건은 모두 맞아야 한다.
 * 모르는 꼴이 섞여 있으면 어긋난다고 하지 않는다.
 *
 * @param {unknown} depends
 * @param {string} minecraft 정식판 버전 (예: 1.21.4)
 */
function wrongGame(depends, minecraft) {
  const ranges = Array.isArray(depends) ? depends : [depends];
  const game = minecraft.split('.').map(Number);
  return ranges.length > 0 && ranges.every((range) => meets(range, game) === false);
}

/** 띄어 쓴 조건이 모두 맞는지. 모르는 꼴이면 null. */
function meets(range, game) {
  if (typeof range !== 'string') {
    return null;
  }

  let met = true;

  for (const text of range.split(' ')) {
    if (text === '' || text === '*') {
      continue;
    }

    const match = CONDITION.exec(text);

    // 끝자리 x 는 비교 기호나 스냅샷 표시와 함께 쓰지 못한다.
    if (!match || (match[3] && (match[4] || (match[1] && match[1] !== '=')))) {
      return null;
    }

    const version = match[2].split('.').map(Number);
    met &&= match[3] ? sameStart(game, version, version.length) : compares(match[1] || '=', game, version, Boolean(match[4]));
  }

  return met;
}

/** 비교 기호 하나. 게임은 정식판이므로, 숫자가 같고 조건에 스냅샷 표시가 있으면 게임이 더 새것이다. */
function compares(sign, game, version, snapshot) {
  const at = Array.from({ length: Math.max(game.length, version.length) }, (_, index) => index).find((index) => (game[index] || 0) !== (version[index] || 0));
  const order = at === undefined ? Number(snapshot) : (game[at] || 0) - (version[at] || 0);

  switch (sign) {
    case '>=':
      return order >= 0;
    case '<=':
      return order <= 0;
    case '>':
      return order > 0;
    case '<':
      return order < 0;
    case '~':
      return order >= 0 && sameStart(game, version, 2);
    case '^':
      return order >= 0 && sameStart(game, version, 1);
    default:
      return order === 0;
  }
}

/** 앞의 자리 count 개가 같은지. */
function sameStart(game, version, count) {
  return Array.from({ length: count }).every((_, index) => (game[index] || 0) === (version[index] || 0));
}

/**
 * 어느 버전용 모드인지 짧게 적은 글 (예: '1.20.1 용'). 버전을 하나하나 적어 둔 것만 말한다.
 *
 * @returns {string | null} 범위(>=1.20 <1.21)이거나 넷이 넘거나 모르는 꼴이면 null
 */
function gameLabel(depends) {
  const versions = (Array.isArray(depends) ? depends : [depends]).map((range) => /^[=~]?(\d+(?:\.\d+)*(?:\.x)?)-?$/.exec(range));
  return versions.length > 0 && versions.length <= 3 && versions.every(Boolean) ? `${versions.map((match) => match[1]).join(', ')} 용` : null;
}

module.exports = { ModMetadataCache, gameLabel, wrongGame };
