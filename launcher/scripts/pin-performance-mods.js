'use strict';

/*
 * 성능 모드의 고정 목록(src/main/performance-mods.json)의 files 를 Modrinth 의 가장 새 정식판으로 다시 쓴다.
 *
 *   node scripts/pin-performance-mods.js
 *
 * 돌린 뒤에는 단위 테스트(performance-mods.test.js)와, 고정한 파일을 그대로 함께 올리는 게임 테스트(CI 의 performance 작업)로 확인한다.
 * 어떤 모드를 넣을지(mods)는 사람이 정한다. 이 도구는 버전과 해시, 그 판의 breaks 만 바꾼다.
 */
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { DOWNLOAD_HOSTS, SUPPORTED_MINECRAFT } = require('../src/main/constants');
const http = require('../src/main/http');
const { parseMetadata } = require('../src/main/mod-metadata');
const modrinth = require('../src/main/sources/modrinth');

const FILE = path.join(__dirname, '..', 'src', 'main', 'performance-mods.json');

/** 받은 파일의 fabric.mod.json 에 적힌 버전 (Modrinth 의 버전 이름과 꼴이 다르다)과 함께 켤 수 없는 모드(breaks). 받기 전에 다른 모드와 견줄 때 쓴다. */
async function declaredBy({ url, fileName, hashes }) {
  const directory = fs.mkdtempSync(path.join(os.tmpdir(), 'cafeteria-pin-'));

  try {
    const file = path.join(directory, fileName);
    await http.download(url, file, { allowedHosts: DOWNLOAD_HOSTS, hashes });
    const { version, breaks } = parseMetadata(fs.readFileSync(file));
    return { modVersion: version, breaks };
  } finally {
    fs.rmSync(directory, { recursive: true, force: true });
  }
}

async function pin(projectId, title, minecraft) {
  const version = (await modrinth.listVersions(projectId, { minecraft })).find((candidate) => candidate.version_type === 'release');

  if (!version) {
    throw new Error(`${title}: Minecraft ${minecraft} Fabric 용 정식판이 없습니다.`);
  }

  const file = await modrinth.describeVersion(version, title);
  const { versionId, fileName, url, size, hashes } = file;
  const { modVersion, breaks } = await declaredBy(file);
  return { version: version.version_number, modVersion, versionId, publishedAt: version.date_published, fileName, url, size, sha1: hashes.sha1, sha512: hashes.sha512, breaks };
}

async function main() {
  const { mods } = JSON.parse(fs.readFileSync(FILE, 'utf8'));
  const files = {};

  for (const minecraft of SUPPORTED_MINECRAFT) {
    files[minecraft] = {};

    for (const [modId, { projectId, title, minecraft: only }] of Object.entries(mods)) {
      if (only && !only.includes(minecraft)) {
        continue;
      }

      files[minecraft][modId] = await pin(projectId, title, minecraft);
      console.log(`${minecraft} ${title} ${files[minecraft][modId].version}`);
    }
  }

  fs.writeFileSync(FILE, `${JSON.stringify({ mods, files }, null, 2)}\n`);
}

main().catch((error) => {
  console.error(error.message);
  process.exitCode = 1;
});
