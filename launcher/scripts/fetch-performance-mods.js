'use strict';

/*
 * 런처가 플레이할 때 넣는 성능 모드를 그대로(같은 주소, 같은 해시) 폴더에 받고, 받은 파일의 경로를 쉼표로 이어 찍는다.
 * CI 의 게임 테스트가 그 파일들을 우리 모드와 함께 올린다 (gradlew 의 -PextraMods).
 *
 *   node scripts/fetch-performance-mods.js <Minecraft 버전> <폴더>
 */
const path = require('node:path');
const { DOWNLOAD_HOSTS } = require('../src/main/constants');
const http = require('../src/main/http');
const { files } = require('../src/main/performance-mods.json');

async function main() {
  const [minecraft, directory] = process.argv.slice(2);

  if (!directory || !files[minecraft]) {
    throw new Error('사용법: node scripts/fetch-performance-mods.js <Minecraft 버전> <폴더>');
  }

  const paths = await Promise.all(
    Object.values(files[minecraft]).map(async ({ url, fileName, sha1, sha512 }) => {
      const file = path.resolve(directory, fileName);
      await http.download(url, file, { allowedHosts: DOWNLOAD_HOSTS, hashes: { sha1, sha512 } });
      return file;
    }),
  );
  console.log(paths.join(','));
}

main().catch((error) => {
  console.error(error.message);
  process.exitCode = 1;
});
