'use strict';

const fsp = require('node:fs/promises');
const path = require('node:path');
const AdmZip = require('adm-zip');

/** 목록에 보여 줄 모드 아이콘의 최대 크기. 이보다 큰 이미지는 무시한다. */
const MAX_ICON_BYTES = 256 * 1024;

/**
 * @typedef {object} Metadata jar 안의 fabric.mod.json 에서 읽은 것. 없는 항목은 undefined 이고, Fabric 모드가 아니면 모두 없다
 * @property {string} [id]
 * @property {string} [name]
 * @property {string} [version]
 * @property {string} [description]
 * @property {string} [icon] data URI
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

/** @returns {Metadata} 손상된 jar 이거나 Fabric 모드가 아니면 빈 정보 (목록에는 파일 이름으로만 보인다) */
function parseMetadata(data) {
  try {
    const zip = new AdmZip(data);
    const entry = zip.getEntry('fabric.mod.json');

    if (!entry) {
      return {};
    }

    const json = JSON.parse(entry.getData().toString('utf8'));
    return {
      id: typeof json.id === 'string' ? json.id : undefined,
      name: typeof json.name === 'string' ? json.name : undefined,
      version: typeof json.version === 'string' ? json.version : undefined,
      description: typeof json.description === 'string' ? json.description : undefined,
      icon: readIcon(zip, json.icon),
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

module.exports = { ModMetadataCache };
