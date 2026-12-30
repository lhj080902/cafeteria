'use strict';

/*
 * 실행 확인: 런처의 바로 실행(play-direct.js 의 playDirect)으로 게임을 실제로 띄워서 클래스패스·Java·라이브러리·로더가 맞는지 본다.
 * GitHub 의 Windows 러너에서만 돌린다 (.github/workflows/launcher.yml 의 launch-smoke 작업). 돌리면 게임이 켜진다.
 *
 *   node test/smoke/launch-smoke.js --minecraft <버전> --loader <fabric|vanilla|optifine> --data <게임 파일 폴더> --game <프로필 폴더>
 *                                   [--mesa <opengl32.dll·libgallium_wgl.dll 이 든 폴더>]
 *
 * - 게임 파일·Java 받기(ensureGameFiles), Fabric API·Cafeteria·성능 모드 넣기(ensureMods), 옵티파인 라이브러리 만들기(ensureOptiFine),
 *   실행 인수(launchLibraries, buildArgs, versionId)와 실행(launchGame)은 런처의 플레이와 같은 playDirect 로 한다. 로그인 대신 오프라인 세션을 쓴다.
 * - --mesa 를 주면 게임 파일(Java 포함)을 받은 다음, 켜기 전에 그 Java 의 javaw.exe 옆에 Mesa 의 소프트웨어 OpenGL 을 넣는다
 *   (그래픽 카드가 없는 러너에서도 게임 창을 띄우려고. Windows 는 실행 파일 옆의 opengl32.dll 을 시스템 것보다 먼저 쓴다).
 *   게임을 끈 뒤 지운다 (받아 둔 게임 파일 캐시에 남기지 않게).
 * - 프로필 폴더는 없거나 비어 있어야 한다: 지난 실행의 로그로 판단하지 않게, 쓰던 프로필 폴더를 건드리지 않게.
 *   새 프로필의 첫 화면은 접근성 안내 화면이므로, 한 번 켠 프로필처럼 options.txt 에 onboardAccessibility:false 만 써 두고
 *   첫 화면이 타이틀 화면이 되게 한다.
 * - 옵티파인 jar 는 공식 미러 페이지에서 받아 constants.js 의 sha1 과 맞춘 뒤, 사용자가 고른 파일처럼 importInstaller 로 넣는다.
 *   런처는 옵티파인을 받지 않는다. 받는 것은 이 검사뿐이고, CI 캐시·아티팩트에는 넣지 않는다 (launcher.yml).
 * - logs/latest.log 를 본다. 리소스를 다 불러온 줄이 나오고 10초가 지나거나, 그 줄 없이 180초가 지나거나, 게임이 스스로 꺼지면
 *   그만 보고, 켜져 있는 게임은 끈다 (판단 중에 오류가 나도 끈다). 통과 조건:
 *   - "Setting user: CafeteriaCI"
 *   - Fabric: Fabric 로더의 모드 목록("Loading N mods:")에 fabric-api, Cafeteria 가 있는 버전이면 cafeteria 도
 *   - 옵티파인: 옵티파인이 올라온 줄
 *   - 리소스를 다 불러옴: 블록 텍스처 아틀라스를 만든 줄 ("Created: ... minecraft:textures/atlas/blocks.png-atlas", 모든 버전이 같은 문구)
 *   - 첫 화면까지 켜져 있음: 그 줄이 나온 뒤 10초 동안 게임이 스스로 꺼지지 않음 (꺼지면 종료 코드를 남긴다)
 *   - 게임을 끔: 끝에 게임 프로세스가 남아 있지 않음
 *   - latest.log·표준 오류(logs/launcher-stderr.log)·크래시 리포트에 클래스를 못 찾거나 Java 버전이 안 맞는 오류가 없음
 *     (옵티파인의 Reflector 가 있는지 찾아본 클래스가 없다는 경고는 오류가 아니다)
 * - 실행 인수는 찍지 않는다 (가짜라도 토큰 자리가 들어 있다).
 */
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { setTimeout: delay } = require('node:timers/promises');
const { parseArgs } = require('node:util');
const { ensureGameFiles } = require('../../src/main/game-files');
const http = require('../../src/main/http');
const { ModManager } = require('../../src/main/mods');
const { importInstaller } = require('../../src/main/optifine');
const { files: PERFORMANCE_FILES } = require('../../src/main/performance-mods.json');
const { playDirect } = require('../../src/main/play-direct');
const { SettingsStore } = require('../../src/main/settings');
const { hasCafeteria, pinsFor } = require('../../src/main/versions');
const { version: launcherVersion } = require('../../package.json');

/** 로그인 대신 쓰는 오프라인 세션 */
const SESSION = { name: 'CafeteriaCI', uuid: '00000000000000000000000000000000', accessToken: '0', xuid: '0' };
/** 리소스를 다 불러온 줄을 기다리는 시간 */
const WATCH_MS = 180_000;
/** 리소스를 다 불러온 뒤 게임이 첫 화면을 띄우고 켜져 있는지 보는 시간 */
const SETTLE_MS = 10_000;
const POLL_MS = 1000;
/** 끈 게임이 꺼질 때까지 기다리는 시간 */
const KILL_WAIT_MS = 15_000;
/** javaw.exe 옆에 넣는 Mesa 파일 */
const MESA_FILES = ['opengl32.dll', 'libgallium_wgl.dll'];
const OPTIFINE_SITE = 'https://optifine.net/';
/** 옵티파인 미러에 보내는 이름. 런처는 옵티파인을 받지 않으므로 런처의 이름(USER_AGENT)을 쓰지 않는다. */
const OPTIFINE_HEADERS = { 'User-Agent': 'CafeteriaCI' };

/** 클래스패스에 빠진 라이브러리, 맞지 않는 Java 로 나는 오류 */
const FATAL = /NoClassDefFoundError|ClassNotFoundException|UnsupportedClassVersionError|Could not find or load main class/;
/** 옵티파인의 Reflector 가 JDK 내부 클래스·Forge 클래스가 있는지 찾아보다 없을 때 남기는 경고 (어느 Java 에서나 나온다) */
const OPTIFINE_PROBE = /\[OptiFine\] \(Reflector\) /;
/** 리소스를 다시 읽을 때 블록 텍스처 아틀라스를 GPU 에 올리고 남기는 줄 (TextureAtlas.upload). 그래픽이 있어야 나온다. */
const RESOURCES_LOADED = /Created: \d+x\d+x\d+ minecraft:textures\/atlas\/blocks\.png-atlas/;

const lines = (text) => text.split(/\r?\n/);
const findLine = (text, pattern) => lines(text).find((line) => pattern.test(line)) || null;
const ended = (child) => child.exitCode !== null || child.signalCode !== null;

function readText(file) {
  try {
    return fs.readFileSync(file, 'utf8');
  } catch {
    return '';
  }
}

/** 판단에 쓰는 기록: latest.log, 런처가 받아 두는 표준 오류, 크래시 리포트들 */
function readLogs(gameDir) {
  const crashDir = path.join(gameDir, 'crash-reports');
  const crashNames = fs.existsSync(crashDir) ? fs.readdirSync(crashDir) : [];

  return {
    latest: readText(path.join(gameDir, 'logs', 'latest.log')),
    stderr: readText(path.join(gameDir, 'logs', 'launcher-stderr.log')),
    crashes: crashNames.map((name) => readText(path.join(crashDir, name))),
  };
}

/** Fabric 로더의 모드 목록: "Loading N mods:" 줄과 그 아래 들여 쓴 "- <id> <버전>" 줄들. 없으면 null. */
function modList(text) {
  const all = lines(text);
  const index = all.findIndex((line) => /Loading \d+ mods?:/.test(line));

  if (index < 0) {
    return null;
  }

  const entries = [];

  // 목록은 시각으로 시작하는 다음 기록 줄이나 빈 줄에서 끝난다.
  for (const line of all.slice(index + 1)) {
    if (!/^\s+\S/.test(line)) {
      break;
    }

    entries.push(line.trim());
  }

  return { header: all[index], entries };
}

/**
 * 통과 조건마다 { name, ok, line } 를 돌려준다 (line 은 근거가 된 로그 줄, 또는 실패한 까닭).
 *
 * @param {{latest: string, stderr: string, crashes: string[]}} logs readLogs 의 결과
 * @param {{minecraft: string, loader: string, optifine: object | null}} cell optifine: pinsFor 의 optifine
 * @param {{exit: number | string | null, stopped: boolean}} run exit: 지켜보는 동안 게임이 스스로 꺼졌으면 그 종료 코드(또는 신호), 아니면 null.
 *   stopped: 끝에 게임 프로세스가 남아 있지 않은가
 */
function evaluate(logs, { minecraft, loader, optifine }, run) {
  const found = (name, line) => ({ name, ok: Boolean(line), line: line || null });
  const checks = [found('게임 시작 (Setting user: CafeteriaCI)', findLine(logs.latest, /Setting user: CafeteriaCI\b/))];

  if (loader === 'fabric') {
    const list = modList(logs.latest);
    const listed = (id) => (list ? list.entries.find((entry) => entry.startsWith(`- ${id} `)) : null);
    checks.push(found('Fabric 로더의 모드 목록', list && list.header));
    checks.push(found('모드 목록에 fabric-api', listed('fabric-api')));

    for (const id of Object.keys(PERFORMANCE_FILES[minecraft])) {
      checks.push(found(`모드 목록에 ${id} (성능 모드)`, listed(id)));
    }

    if (hasCafeteria(minecraft)) {
      checks.push(found('모드 목록에 cafeteria', listed('cafeteria')));
    }
  }

  if (optifine) {
    const version = new RegExp(`\\[OptiFine\\] OptiFine_${minecraft.replaceAll('.', '\\.')}_${optifine.build}\\b`);
    checks.push(found('옵티파인이 올라옴', findLine(logs.latest, version)));
  }

  const loaded = findLine(logs.latest, RESOURCES_LOADED);
  checks.push(found('리소스를 다 불러옴', loaded));
  checks.push({
    name: '첫 화면까지 켜져 있음',
    ok: Boolean(loaded) && run.exit === null,
    line: run.exit === null ? null : `게임이 스스로 꺼졌습니다 (종료 코드 ${run.exit})`,
  });
  checks.push({ name: '게임을 끔', ok: run.stopped, line: run.stopped ? null : '게임 프로세스가 남아 있습니다' });

  const fatal = [logs.latest, logs.stderr, ...logs.crashes].flatMap(lines).filter((line) => FATAL.test(line) && !OPTIFINE_PROBE.test(line));
  checks.push({ name: '클래스·Java 버전 오류 없음', ok: fatal.length === 0, line: fatal[0] || null });
  return checks;
}

/**
 * 옵티파인 jar 를 공식 미러 페이지(adloadx)에 있는 주소(downloadx)로 받아 constants.js 의 sha1 과 맞추고,
 * 사용자가 고른 파일처럼 importInstaller 로 런처 데이터 폴더에 넣는다. 받은 파일은 넣은 뒤 지운다.
 */
async function receiveOptiFine(dataDir, minecraft, optifine) {
  console.log(`  옵티파인 파일을 공식 미러에서 받는 중: ${optifine.fileName}`);
  const page = await http.sendBytes(`${OPTIFINE_SITE}adloadx?f=${encodeURIComponent(optifine.fileName)}`, { headers: OPTIFINE_HEADERS, maxBytes: 1024 * 1024 });
  const html = page.status === 200 && page.buffer ? page.buffer.toString('latin1') : '';
  const href = /href=['"](downloadx\?f=[^'"]+)['"]/.exec(html);

  if (!href) {
    throw new Error(`옵티파인 미러 페이지에서 받을 주소를 찾지 못했습니다 (HTTP ${page.status}).`);
  }

  const url = new URL(href[1].replaceAll('&amp;', '&'), OPTIFINE_SITE);

  if (url.searchParams.get('f') !== optifine.fileName) {
    throw new Error('옵티파인 미러 페이지의 주소가 다른 파일을 가리킵니다.');
  }

  const directory = fs.mkdtempSync(path.join(os.tmpdir(), 'cafeteria-optifine-'));

  try {
    const file = path.join(directory, optifine.fileName);
    await http.download(url.href, file, { allowedHosts: [new URL(OPTIFINE_SITE).hostname], hashes: { sha1: optifine.sha1 }, headers: OPTIFINE_HEADERS });
    const imported = await importInstaller({ dataDir, file });

    if (imported.minecraft !== minecraft) {
      throw new Error(`받은 옵티파인 파일이 다른 버전(${imported.minecraft})의 것입니다.`);
    }
  } finally {
    fs.rmSync(directory, { recursive: true, force: true });
  }
}

/** playDirect 의 진행 문구를 바뀔 때만 찍는다 (받은 양 숫자는 빼고 본다). */
function stagePrinter() {
  let last = '';

  return ({ message }) => {
    const stage = message.replace(/\s*[\d.]+ \/ [\d.]+MB$/, '');

    if (stage !== last) {
      last = stage;
      console.log(`  ${stage}`);
    }
  };
}

/**
 * 게임이 스스로 꺼지거나, 리소스를 다 불러온 줄이 나오고 SETTLE_MS 가 지나거나, 그 줄 없이 WATCH_MS 가 지날 때까지 latest.log 를 본다.
 * 게임은 끄지 않는다 (stop).
 *
 * @returns {Promise<{exit: number | string | null, reason: string}>} exit: 스스로 꺼졌으면 그 종료 코드(또는 신호), 아니면 null
 */
async function watch(child, gameDir) {
  const latest = path.join(gameDir, 'logs', 'latest.log');
  const deadline = Date.now() + WATCH_MS;
  let loadedAt = null;

  while (!ended(child)) {
    if (loadedAt === null && RESOURCES_LOADED.test(readText(latest))) {
      loadedAt = Date.now();
    }

    if (loadedAt === null ? Date.now() >= deadline : Date.now() - loadedAt >= SETTLE_MS) {
      break;
    }

    await delay(POLL_MS);
  }

  if (ended(child)) {
    const exit = child.exitCode ?? child.signalCode;
    return { exit, reason: `게임이 스스로 꺼졌습니다 (종료 코드 ${exit}).` };
  }

  return {
    exit: null,
    reason: loadedAt === null ? `${WATCH_MS / 1000}초 안에 리소스를 다 불러오지 못했습니다.` : `리소스를 다 불러오고 ${SETTLE_MS / 1000}초 동안 켜져 있었습니다.`,
  };
}

/** 게임이 켜져 있으면 끄고 KILL_WAIT_MS 까지 기다린다. 게임 프로세스가 남아 있지 않으면 true. */
async function stop(child) {
  if (!ended(child)) {
    const exited = new Promise((resolve) => child.once('exit', resolve));
    const timer = new AbortController();
    child.kill();
    await Promise.race([exited, delay(KILL_WAIT_MS, null, { signal: timer.signal }).catch(() => {})]);
    timer.abort();
  }

  return ended(child);
}

/** 실패했을 때 까닭을 볼 수 있게 latest.log 끝부분, 표준 오류 끝부분, 크래시 리포트 앞부분을 찍는다. latest.log 전체는 아티팩트로 올라간다. */
function printDetails(logs) {
  const show = (title, shown) => {
    if (shown.length > 0) {
      console.log(`--- ${title}`);
      console.log(shown.join('\n'));
    }
  };
  const nonEmpty = (text) => lines(text).filter((line) => line.trim());

  show('latest.log (끝 40줄)', nonEmpty(logs.latest).slice(-40));
  show('표준 오류 (끝 20줄)', nonEmpty(logs.stderr).slice(-20));
  logs.crashes.forEach((text, index) => show(`크래시 리포트 ${index + 1} (앞 30줄)`, nonEmpty(text).slice(0, 30)));
}

async function main() {
  const { values } = parseArgs({
    options: { minecraft: { type: 'string' }, loader: { type: 'string' }, data: { type: 'string' }, game: { type: 'string' }, mesa: { type: 'string' } },
  });
  const { minecraft, loader } = values;

  if (!minecraft || !loader || !values.data || !values.game) {
    throw new Error('사용법: node test/smoke/launch-smoke.js --minecraft <버전> --loader <fabric|vanilla|optifine> --data <게임 파일 폴더> --game <프로필 폴더> [--mesa <폴더>]');
  }

  const dataDir = path.resolve(values.data);
  const gameDir = path.resolve(values.game);
  const mesaDir = values.mesa ? path.resolve(values.mesa) : null;
  const pins = pinsFor(minecraft, loader);

  if (fs.existsSync(gameDir) && fs.readdirSync(gameDir).length > 0) {
    throw new Error('프로필 폴더가 비어 있지 않습니다. 없거나 빈 폴더를 주세요.');
  }

  fs.mkdirSync(gameDir, { recursive: true });
  fs.writeFileSync(path.join(gameDir, 'options.txt'), 'onboardAccessibility:false\n');
  console.log(`실행 확인: Minecraft ${minecraft} ${loader}`);

  if (pins.optifine) {
    await receiveOptiFine(dataDir, minecraft, pins.optifine);
  }

  let javaBin = null;
  let child = null;
  let watched = null;
  let stopped = true;

  try {
    child = await playDirect({
      account: { session: async () => SESSION },
      profile: { dir: gameDir, minecraft, loader, javaPath: '' },
      dataDir,
      seedDir: null,
      resourcesDir: path.join(__dirname, '..', '..', 'resources'),
      modManager: new ModManager(gameDir, { cafeteria: loader === 'fabric' && hasCafeteria(minecraft) }),
      launcherVersion,
      // 런처의 기본 설정 (메모리, 추가 JVM 인수, 창 크기)
      options: new SettingsStore(null).profileOptions(),
      onProgress: stagePrinter(),
      deps: {
        // 게임 파일(Java 포함)을 받은 다음, 켜기 전에 그 Java 의 javaw.exe 옆에 소프트웨어 OpenGL 을 넣는다.
        ensureGameFiles: async (params) => {
          const files = await ensureGameFiles(params);

          if (mesaDir) {
            javaBin = path.dirname(files.layout.javaPath);
            MESA_FILES.forEach((name) => fs.copyFileSync(path.join(mesaDir, name), path.join(javaBin, name)));
            console.log(`  소프트웨어 OpenGL 을 넣었습니다: ${path.relative(dataDir, javaBin)}`);
          }

          return files;
        },
      },
    });
    console.log(`  게임을 켰습니다. logs/latest.log 를 봅니다 (리소스를 다 불러오기까지 최대 ${WATCH_MS / 1000}초).`);
    watched = await watch(child, gameDir);
  } finally {
    if (child) {
      stopped = await stop(child);
    }

    // 게임이 남아 있으면 파일이 잠겨 있으므로 그대로 둔다 (그 칸은 '게임을 끔' 으로 실패한다).
    // 끈 직후에는 잠깐 잠겨 있을 수 있어서 몇 번 다시 해 본다 (maxRetries 는 recursive 일 때만 쓰인다).
    if (javaBin && stopped) {
      MESA_FILES.forEach((name) => fs.rmSync(path.join(javaBin, name), { force: true, recursive: true, maxRetries: 5, retryDelay: 200 }));
    }
  }

  const ending = watched.exit !== null ? '' : stopped ? ' 게임을 껐습니다.' : ` 게임을 끄지 못했습니다 (pid ${child.pid}).`;
  console.log(`  ${watched.reason}${ending}`);

  const logs = readLogs(gameDir);
  const checks = evaluate(logs, { minecraft, loader, optifine: pins.optifine }, { exit: watched.exit, stopped });

  for (const check of checks) {
    console.log(`  [${check.ok ? '통과' : '실패'}] ${check.name}${check.line ? ` | ${check.line.trim()}` : ''}`);
  }

  const passed = checks.every((check) => check.ok);

  if (!passed) {
    printDetails(logs);
  }

  console.log(passed ? '결과: 통과' : '결과: 실패');
  return passed;
}

if (require.main === module) {
  main().then(
    (passed) => {
      process.exitCode = passed ? 0 : 1;
    },
    (error) => {
      console.error(`실행 확인을 하지 못했습니다: ${error.code ? `[${error.code}] ` : ''}${error.message}`);

      if (error.details && Object.keys(error.details).length > 0) {
        console.error(`  ${JSON.stringify(error.details)}`);
      }

      process.exitCode = 1;
    },
  );
}

// 로그 판단은 단위 테스트(test/unit/launch-smoke.test.js)가 게임을 켜지 않고 확인한다.
module.exports = { evaluate };
