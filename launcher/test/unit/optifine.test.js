'use strict';

const assert = require('node:assert/strict');
const crypto = require('node:crypto');
const fs = require('node:fs');
const path = require('node:path');
const { test } = require('node:test');
const AdmZip = require('adm-zip');
const optiFine = require('../../src/main/optifine');
const { pinsFor } = require('../../src/main/versions');
const { tempDir } = require('./helpers');

/*
 * 옵티파인 파일은 재배포할 수 없어서 저장소와 테스트에 넣지 않는다. 테스트는 작은 zip 을 만들어 쓰고,
 * 버전 표는 그 zip 에 맞춘 시험용 표를 deps 로 넘긴다. Patcher 도 결과 zip 을 쓰는 가짜로 바꿔 끼운다.
 */

const sha1 = (data) => crypto.createHash('sha1').update(data).digest('hex');

/** 이름·내용 쌍으로 zip 을 만들고 그 바이트를 돌려준다. 이름이 '/' 로 끝나면 디렉터리 항목. 모든 항목의 시각을 time 으로 둔다. */
function writeZip(file, entries, time = new Date(2024, 0, 2, 3, 4, 6)) {
  const zip = new AdmZip();

  for (const [name, content] of entries) {
    zip.addFile(name, Buffer.from(content)).header.time = time;
  }

  fs.mkdirSync(path.dirname(file), { recursive: true });
  zip.writeZip(file);
  return fs.readFileSync(file);
}

const LAUNCHWRAPPER = Buffer.from('fake launchwrapper bytes');
/** 가짜 Patcher 가 쓰는 결과 jar 와 그 내용 지문. CRC 는 zlib.crc32 로 따로 확인한 값이다 (123456789 → cbf43926, The quick… → 414fa339). */
const RESULT_ENTRIES = [['notch/', ''], ['optifine/Config.class', 'The quick brown fox jumps over the lazy dog'], ['notch/a.class', '123456789']];
const RESULT_DIGEST = sha1('notch/a.class\tcbf43926\t9\noptifine/Config.class\t414fa339\t43');

/** 받은 옵티파인 jar 두 개(시험용)와 그에 맞춘 표. */
function fixture(t) {
  const root = tempDir(t);
  const dataDir = path.join(root, '한글 폴더', 'data');
  const downloads = path.join(root, '한글 폴더', 'Downloads');
  const j3 = path.join(downloads, 'OptiFine_1.21.4_HD_U_J3.jar');
  const j3Data = writeZip(j3, [['optifine/Patcher.class', 'patcher J3'], ['launchwrapper-of.txt', '2.3'], ['launchwrapper-of-2.3.jar', LAUNCHWRAPPER]]);
  const i6 = path.join(downloads, 'OptiFine_1.20.1_HD_U_I6.jar');
  const i6Data = writeZip(i6, [['optifine/Patcher.class', 'patcher I6'], ['launchwrapper-of.txt', '2.3'], ['launchwrapper-of-2.3.jar', LAUNCHWRAPPER]]);
  const table = {
    '1.20.1': { build: 'HD_U_I6', fileName: 'OptiFine_1.20.1_HD_U_I6.jar', size: i6Data.length, sha1: sha1(i6Data), libraryDigest: RESULT_DIGEST },
    '1.21.4': { build: 'HD_U_J3', fileName: 'OptiFine_1.21.4_HD_U_J3.jar', size: j3Data.length, sha1: sha1(j3Data), libraryDigest: RESULT_DIGEST },
  };
  return { root, dataDir, downloads, j3, j3Data, i6, table };
}

/** ensureOptiFine 용: 1.21.4 옵티파인 jar 를 받아 둔 데이터 폴더, 시험용 표를 넣은 pins, 결과 zip 을 쓰는 가짜 Patcher. */
function ensureFixture(t) {
  const env = fixture(t);
  const installer = path.join(env.dataDir, 'optifine', 'OptiFine_1.21.4_HD_U_J3.jar');
  fs.mkdirSync(path.dirname(installer), { recursive: true });
  fs.copyFileSync(env.j3, installer);

  const real = pinsFor('1.21.4', 'optifine');
  const pins = { ...real, optifine: { ...real.optifine, ...env.table['1.21.4'] } };
  const layout = {
    librariesDir: path.join(env.dataDir, 'libraries'),
    clientJar: path.join(env.dataDir, 'versions', '1.21.4', '1.21.4.jar'),
    javaPath: path.join(env.dataDir, 'runtime', 'java-runtime-delta-21.0.7', 'bin', 'javaw.exe'),
  };
  const library = path.join(layout.librariesDir, 'optifine', 'OptiFine', '1.21.4_HD_U_J3', 'OptiFine-1.21.4_HD_U_J3.jar');
  const wrapper = path.join(layout.librariesDir, 'optifine', 'launchwrapper-of', '2.3', 'launchwrapper-of-2.3.jar');
  const patches = [];
  const deps = {
    launchwrapper: { version: '2.3', entry: 'launchwrapper-of-2.3.jar', size: LAUNCHWRAPPER.length, sha1: sha1(LAUNCHWRAPPER) },
    runPatcher: async (javaPath, args) => {
      patches.push({ javaPath, args, written: writeZip(args[args.length - 1], RESULT_ENTRIES) });
    },
  };
  return { ...env, installer, pins, layout, library, wrapper, patches, deps };
}

/** 오류의 문구와 details 를 화면에 보이는 그대로 이은 것. */
const shown = (error) => `${error.message} ${JSON.stringify(error.details)}`;

test('내용 지문: 디렉터리가 아닌 항목의 이름·CRC·크기 줄을 이름 순으로 이은 것의 sha1 이고, 시각만 다른 zip 은 같은 값이다', async (t) => {
  const root = tempDir(t);
  // 정렬을 확인하려고 이름 순서와 다르게 넣는다. "hello world" 의 CRC(0d4a1185)는 0 으로 시작해서 8자리 맞춤도 확인한다.
  const entries = [['b/second.txt', '123456789'], ['b/', ''], ['a.txt', 'hello world']];
  const first = path.join(root, '한글 폴더', 'first.jar');
  const second = path.join(root, '한글 폴더', 'second.jar');
  const firstData = writeZip(first, entries, new Date(2001, 1, 3, 4, 5, 6));
  const secondData = writeZip(second, entries, new Date(2024, 10, 12, 13, 14, 16));
  assert.notEqual(sha1(firstData), sha1(secondData), '시각이 달라서 파일 자체는 다르다');

  const expected = sha1('a.txt\t0d4a1185\t11\nb/second.txt\tcbf43926\t9');
  assert.equal(await optiFine.contentDigest(first), expected);
  assert.equal(await optiFine.contentDigest(second), expected);

  // 크기는 같고 내용(CRC)만 다르면 다른 값이다.
  const changed = path.join(root, 'changed.jar');
  writeZip(changed, [['b/second.txt', '123456789'], ['b/', ''], ['a.txt', 'hello worle']]);
  assert.notEqual(await optiFine.contentDigest(changed), expected);
});

test('받은 파일은 런처 데이터 폴더의 optifine/<파일 이름> 에 둔다', () => {
  const dataDir = path.join('C:', 'Users', '홍 길동', 'AppData', 'Roaming', '.cafeteria');
  assert.equal(optiFine.installerPath(dataDir, '1.21.4'), path.join(dataDir, 'optifine', 'OptiFine_1.21.4_HD_U_J3.jar'));
  assert.equal(optiFine.installerPath(dataDir, '1.20.1'), path.join(dataDir, 'optifine', 'OptiFine_1.20.1_HD_U_I6.jar'));
  assert.throws(() => optiFine.installerPath(dataDir, '26.3'), { code: 'OPTIFINE_UNSUPPORTED' });
});

test('표에 있는 파일을 고르면 이름이 달라도 sha1 로 알아보고 optifine/<표의 파일 이름> 으로 복사한다', async (t) => {
  const { dataDir, downloads, j3Data, table } = fixture(t);
  // 브라우저가 이름을 바꿔 저장한 경우
  const renamed = path.join(downloads, 'OptiFine_1.21.4_HD_U_J3 (1).jar');
  fs.writeFileSync(renamed, j3Data);

  assert.deepEqual(await optiFine.importInstaller({ dataDir, file: renamed, deps: { table } }), { minecraft: '1.21.4', fileName: 'OptiFine_1.21.4_HD_U_J3.jar' });
  assert.deepEqual(fs.readdirSync(path.join(dataDir, 'optifine')), ['OptiFine_1.21.4_HD_U_J3.jar'], '임시 파일이 남지 않는다');
  assert.deepEqual(fs.readFileSync(path.join(dataDir, 'optifine', 'OptiFine_1.21.4_HD_U_J3.jar')), j3Data);
});

test('표에 없는 파일은 OPTIFINE_UNKNOWN_FILE: 문구에 지원하는 파일 이름이 있고 문구와 details 에 경로가 없다', async (t) => {
  const { root, dataDir, downloads, j3Data, table } = fixture(t);
  const preview = path.join(downloads, 'preview_OptiFine_1.21.4_HD_U_J4_pre1.jar');
  writeZip(preview, [['optifine/Patcher.class', 'preview']]);
  // 크기는 같고 내용만 다른 파일도 표에 없는 파일이다.
  const tampered = path.join(downloads, 'OptiFine_1.21.4_HD_U_J3 변조.jar');
  const bytes = Buffer.from(j3Data);
  bytes[10] ^= 0xff;
  fs.writeFileSync(tampered, bytes);

  for (const file of [preview, tampered, downloads]) {
    const error = await optiFine.importInstaller({ dataDir, file, deps: { table } }).catch((caught) => caught);
    assert.equal(error.code, 'OPTIFINE_UNKNOWN_FILE', file);
    assert.ok(error.message.includes('OptiFine_1.20.1_HD_U_I6.jar') && error.message.includes('OptiFine_1.21.4_HD_U_J3.jar'), error.message);
    assert.ok(!shown(error).includes('한글 폴더') && !shown(error).includes(path.basename(root)), shown(error));
  }

  assert.equal(fs.existsSync(path.join(dataDir, 'optifine')), false);
});

test('고른 파일을 읽지 못하면(이미 지워짐 등) OPTIFINE_IMPORT_FAILED 이고 오류에 경로가 없다', async (t) => {
  const { root, dataDir, downloads, table } = fixture(t);
  const error = await optiFine.importInstaller({ dataDir, file: path.join(downloads, '지워진 파일.jar'), deps: { table } }).catch((caught) => caught);
  assert.equal(error.code, 'OPTIFINE_IMPORT_FAILED');
  assert.equal(error.details.cause, 'ENOENT');
  assert.ok(!shown(error).includes('한글 폴더') && !shown(error).includes(path.basename(root)), shown(error));
});

test('20MB 를 넘는 파일은 표와 맞아도 읽지 않고 거절한다', async (t) => {
  const { dataDir, downloads, table } = fixture(t);
  const big = path.join(downloads, 'big.jar');
  const data = Buffer.alloc(20 * 1024 * 1024 + 1, 1);
  fs.writeFileSync(big, data);
  const bigTable = { ...table, '1.21.4': { ...table['1.21.4'], size: data.length, sha1: sha1(data) } };

  await assert.rejects(optiFine.importInstaller({ dataDir, file: big, deps: { table: bigTable } }), { code: 'OPTIFINE_UNKNOWN_FILE' });
  assert.equal(fs.existsSync(path.join(dataDir, 'optifine')), false);
});

test('status: 버전마다 받아 둔 파일의 크기·sha1 이 표와 맞는지 (정식판이 없는 26.3 은 없다)', async (t) => {
  const { dataDir, j3, i6, table } = fixture(t);
  assert.deepEqual(await optiFine.status(dataDir), { '1.20.1': false, '1.21.4': false });
  assert.deepEqual(await optiFine.status(dataDir, { table }), { '1.20.1': false, '1.21.4': false });

  await optiFine.importInstaller({ dataDir, file: j3, deps: { table } });
  assert.deepEqual(await optiFine.status(dataDir, { table }), { '1.20.1': false, '1.21.4': true });
  await optiFine.importInstaller({ dataDir, file: i6, deps: { table } });
  assert.deepEqual(await optiFine.status(dataDir, { table }), { '1.20.1': true, '1.21.4': true });

  // 받아 둔 파일이 바뀌면(같은 크기의 다른 내용) 확인되지 않은 것으로 본다.
  const stored = path.join(dataDir, 'optifine', 'OptiFine_1.20.1_HD_U_I6.jar');
  const bytes = fs.readFileSync(stored);
  bytes[10] ^= 0xff;
  fs.writeFileSync(stored, bytes);
  assert.deepEqual(await optiFine.status(dataDir, { table }), { '1.20.1': false, '1.21.4': true });
});

test('assertReceived: 받아 둔 파일이 없으면 OPTIFINE_MISSING (문구에 필요한 파일 이름), 26.3 은 OPTIFINE_UNSUPPORTED', async (t) => {
  const { dataDir, j3, table } = fixture(t);
  await assert.rejects(optiFine.assertReceived(dataDir, '1.21.4', { table }), {
    code: 'OPTIFINE_MISSING',
    message: '옵티파인 파일이 필요합니다. 프로필 편집에서 받은 파일을 골라 주세요: OptiFine_1.21.4_HD_U_J3.jar',
  });

  await optiFine.importInstaller({ dataDir, file: j3, deps: { table } });
  await optiFine.assertReceived(dataDir, '1.21.4', { table });
  await assert.rejects(optiFine.assertReceived(dataDir, '1.20.1', { table }), { code: 'OPTIFINE_MISSING' });
  await assert.rejects(optiFine.assertReceived(dataDir, '26.3'), {
    code: 'OPTIFINE_UNSUPPORTED',
    message: '26.3 용 옵티파인 정식판이 아직 없습니다. 정식판이 나오면 런처 업데이트 뒤에 이 프로필로 플레이할 수 있습니다.',
  });
  // 정식판이 없는 버전은 파일도 받지 않는다.
  assert.equal(fs.existsSync(path.join(dataDir, 'optifine', 'OptiFine_26.3_HD_U_A1.jar')), false);
  // 나중에 표에 그 버전이 들어오면 같은 프로필이 정식판 프로필처럼 받은 파일을 요구한다 (옮기기·변환 없음).
  const withRelease = { ...table, '26.3': { ...table['1.21.4'], fileName: 'OptiFine_26.3_HD_U_A1.jar' } };
  await assert.rejects(optiFine.assertReceived(dataDir, '26.3', { table: withRelease }), {
    code: 'OPTIFINE_MISSING',
    message: '옵티파인 파일이 필요합니다. 프로필 편집에서 받은 파일을 골라 주세요: OptiFine_26.3_HD_U_A1.jar',
  });
});

test('ensureOptiFine: 받아 둔 파일이 없거나 sha1 이 다르면 OPTIFINE_MISSING 이고 Patcher 를 돌리지 않는다', async (t) => {
  const { dataDir, installer, j3Data, pins, layout, patches, deps } = ensureFixture(t);
  fs.rmSync(installer);
  const error = await optiFine.ensureOptiFine({ dataDir, pins, layout, deps }).catch((caught) => caught);
  assert.equal(error.code, 'OPTIFINE_MISSING');
  assert.ok(error.message.includes('OptiFine_1.21.4_HD_U_J3.jar'), error.message);
  assert.ok(!shown(error).includes('한글 폴더'), shown(error));

  // 같은 크기의 다른 내용: 확인하지 않은 jar 로는 아무것도 실행하지 않는다.
  const bytes = Buffer.from(j3Data);
  bytes[10] ^= 0xff;
  fs.writeFileSync(installer, bytes);
  await assert.rejects(optiFine.ensureOptiFine({ dataDir, pins, layout, deps }), { code: 'OPTIFINE_MISSING' });
  assert.deepEqual(patches, []);
  assert.equal(fs.existsSync(layout.librariesDir), false);
});

test('ensureOptiFine: launchwrapper 를 옵티파인 jar 에서 꺼내고, Patcher 결과의 지문이 표와 같으면 제자리로 옮긴다', async (t) => {
  const { dataDir, installer, pins, layout, library, wrapper, patches, deps } = ensureFixture(t);
  const fractions = [];
  await optiFine.ensureOptiFine({ dataDir, pins, layout, deps, onProgress: (progress) => fractions.push(progress.fraction) });

  assert.deepEqual(fs.readFileSync(wrapper), LAUNCHWRAPPER);
  assert.equal(patches.length, 1);
  const [{ javaPath, args, written }] = patches;
  assert.equal(javaPath, layout.javaPath);
  assert.deepEqual(args.slice(0, 5), ['-cp', installer, 'optifine.Patcher', layout.clientJar, installer]);
  assert.equal(args.length, 6);
  assert.equal(path.dirname(args[5]), path.dirname(library), '결과는 같은 폴더의 임시 파일에 만든다');
  assert.notEqual(args[5], library);
  assert.deepEqual(fs.readFileSync(library), written);
  assert.deepEqual(fs.readdirSync(path.dirname(library)), ['OptiFine-1.21.4_HD_U_J3.jar'], '임시 파일이 남지 않는다');
  assert.deepEqual(fs.readdirSync(path.dirname(wrapper)), ['launchwrapper-of-2.3.jar']);
  assert.ok(fractions.every((fraction, index) => fraction >= 0 && fraction <= 1 && (index === 0 || fraction >= fractions[index - 1])), JSON.stringify(fractions));
  assert.equal(fractions[fractions.length - 1], 1);
});

test('ensureOptiFine: Patcher 결과의 지문이 표와 다르면 OPTIFINE_PATCH_FAILED 이고 제자리에 아무것도 없다', async (t) => {
  const { dataDir, pins, layout, library, deps } = ensureFixture(t);
  deps.runPatcher = async (javaPath, args) => {
    writeZip(args[args.length - 1], [['notch/a.class', 'hello world']]);
  };

  const error = await optiFine.ensureOptiFine({ dataDir, pins, layout, deps }).catch((caught) => caught);
  assert.equal(error.code, 'OPTIFINE_PATCH_FAILED');
  assert.equal(error.message, '옵티파인을 설치하지 못했습니다. 잠시 뒤 다시 시도하고, 계속 실패하면 설치 복구를 눌러 주세요.');
  assert.equal(fs.existsSync(library), false);
  assert.deepEqual(fs.readdirSync(path.dirname(library)), [], '임시 파일도 지운다');
});

test('ensureOptiFine: Patcher 가 실패하면 OPTIFINE_PATCH_FAILED, 쓰다 만 임시 파일을 지우고 오류에 경로가 없다', async (t) => {
  const { dataDir, pins, layout, library, deps } = ensureFixture(t);
  deps.runPatcher = async (javaPath, args) => {
    fs.mkdirSync(path.dirname(args[5]), { recursive: true });
    fs.writeFileSync(args[5], 'PK 쓰다 만 파일');
    // child_process 의 오류 문구에는 실행한 명령(경로)이 그대로 들어 있다.
    throw Object.assign(new Error(`Command failed: ${javaPath} ${args.join(' ')}`), { code: 1 });
  };

  const error = await optiFine.ensureOptiFine({ dataDir, pins, layout, deps }).catch((caught) => caught);
  assert.equal(error.code, 'OPTIFINE_PATCH_FAILED');
  assert.ok(!shown(error).includes('한글 폴더'), shown(error));
  assert.equal(fs.existsSync(library), false);
  assert.deepEqual(fs.readdirSync(path.dirname(library)), []);
});

test('ensureOptiFine: 맞는 결과가 이미 있으면 Patcher 를 부르지 않고, 결과나 launchwrapper 가 바뀌어 있으면 다시 만든다', async (t) => {
  const { dataDir, pins, layout, library, wrapper, patches, deps } = ensureFixture(t);
  await optiFine.ensureOptiFine({ dataDir, pins, layout, deps });
  await optiFine.ensureOptiFine({ dataDir, pins, layout, deps });
  assert.equal(patches.length, 1);

  // launchwrapper 는 실행할 때마다 sha1 로 확인한다. 바뀌어 있으면 옵티파인 jar 에서 다시 꺼낸다 (결과 jar 는 그대로).
  fs.writeFileSync(wrapper, '다른 launchwrapper');
  await optiFine.ensureOptiFine({ dataDir, pins, layout, deps });
  assert.deepEqual(fs.readFileSync(wrapper), LAUNCHWRAPPER);
  assert.equal(patches.length, 1);

  // 결과 jar 는 내용 지문으로 확인한다. 손상됐으면 Patcher 로 다시 만든다.
  fs.writeFileSync(library, '손상된 파일');
  await optiFine.ensureOptiFine({ dataDir, pins, layout, deps });
  assert.equal(patches.length, 2);
  assert.deepEqual(fs.readFileSync(library), patches[1].written);
});

test('ensureOptiFine: 꺼낸 launchwrapper 의 sha1 이 표와 다르면 실패하고 Patcher 를 돌리지 않는다', async (t) => {
  const { dataDir, pins, layout, wrapper, patches, deps } = ensureFixture(t);
  const wrong = { ...deps, launchwrapper: { ...deps.launchwrapper, sha1: '0'.repeat(40) } };

  const error = await optiFine.ensureOptiFine({ dataDir, pins, layout, deps: wrong }).catch((caught) => caught);
  assert.equal(error.code, 'OPTIFINE_PATCH_FAILED');
  assert.equal(fs.existsSync(wrapper), false);
  assert.deepEqual(patches, []);
});

test('isReceived: 그 버전의 받아 둔 파일 하나만 크기·sha1 로 확인한다 (정식판이 없는 버전은 false)', async (t) => {
  const { dataDir, j3, table } = fixture(t);
  assert.equal(await optiFine.isReceived(dataDir, '1.21.4', { table }), false);

  await optiFine.importInstaller({ dataDir, file: j3, deps: { table } });
  assert.equal(await optiFine.isReceived(dataDir, '1.21.4', { table }), true);
  assert.equal(await optiFine.isReceived(dataDir, '1.20.1', { table }), false);
  assert.equal(await optiFine.isReceived(dataDir, '26.3', { table }), false);
  assert.equal(await optiFine.isReceived(dataDir, '26.3'), false);

  // 받아 둔 파일이 바뀌면(같은 크기의 다른 내용) 확인되지 않은 것으로 본다.
  const stored = path.join(dataDir, 'optifine', 'OptiFine_1.21.4_HD_U_J3.jar');
  const bytes = fs.readFileSync(stored);
  bytes[10] ^= 0xff;
  fs.writeFileSync(stored, bytes);
  assert.equal(await optiFine.isReceived(dataDir, '1.21.4', { table }), false);
});

test('ensureOptiFine: 지난번 Patcher 도중 꺼져 남은 <라이브러리>.<pid>.tmp 는 지우고, 다른 파일은 건드리지 않는다', async (t) => {
  const { dataDir, pins, layout, library, patches, deps } = ensureFixture(t);
  const leftover = `${library}.4242.tmp`;
  const unrelated = `${library}.bak`;
  fs.mkdirSync(path.dirname(library), { recursive: true });
  fs.writeFileSync(leftover, 'PK 쓰다 만 결과');
  fs.writeFileSync(unrelated, '사용자가 둔 파일');

  await optiFine.ensureOptiFine({ dataDir, pins, layout, deps });
  assert.equal(patches.length, 1);
  assert.deepEqual(fs.readdirSync(path.dirname(library)).sort(), ['OptiFine-1.21.4_HD_U_J3.jar', 'OptiFine-1.21.4_HD_U_J3.jar.bak']);

  // 설치 복구 도중 꺼진 경우: 결과 jar 는 맞고 임시 파일만 남았다. Patcher 를 다시 돌리지 않아도 지운다.
  fs.writeFileSync(leftover, 'PK 쓰다 만 결과');
  await optiFine.ensureOptiFine({ dataDir, pins, layout, deps });
  assert.equal(patches.length, 1);
  assert.deepEqual(fs.readdirSync(path.dirname(library)).sort(), ['OptiFine-1.21.4_HD_U_J3.jar', 'OptiFine-1.21.4_HD_U_J3.jar.bak']);
});

test('ensureOptiFine: 설치 복구(repair)면 지문이 맞는 결과가 있어도 Patcher 를 다시 돌리고, 새 결과가 지문을 통과해야만 바꾼다', async (t) => {
  const { dataDir, pins, layout, library, patches, deps } = ensureFixture(t);
  await optiFine.ensureOptiFine({ dataDir, pins, layout, deps });
  const before = fs.readFileSync(library);

  // 지문은 zip 의 머리말(이름·CRC·크기)만 본다. 압축된 내용이 깨져도 지문은 맞을 수 있으므로 복구 때는 늘 다시 만든다.
  // 이번 결과는 zip 안의 시각만 달라서 지문은 같고 파일은 다르다.
  let rebuilt = null;
  deps.runPatcher = async (javaPath, args) => {
    patches.push({ javaPath, args });
    rebuilt = writeZip(args[args.length - 1], RESULT_ENTRIES, new Date(2025, 5, 6, 7, 8, 10));
  };
  await optiFine.ensureOptiFine({ dataDir, pins, layout, deps, repair: true });
  assert.equal(patches.length, 2);
  assert.notDeepEqual(rebuilt, before);
  assert.deepEqual(fs.readFileSync(library), rebuilt);

  // 복구 때 새 결과가 지문을 통과하지 못하면 원래 결과를 그대로 둔다.
  deps.runPatcher = async (javaPath, args) => {
    writeZip(args[args.length - 1], [['notch/a.class', 'hello world']]);
  };
  // 설치 복구를 하다 실패했으니 설치 복구를 누르라고 하지 않는다. 켜져 있는 게임이 라이브러리 파일을 잡고 있으면 바꾸지 못하므로 게임을 끄라고 한다.
  await assert.rejects(optiFine.ensureOptiFine({ dataDir, pins, layout, deps, repair: true }), {
    code: 'OPTIFINE_PATCH_FAILED',
    message: '옵티파인을 설치하지 못했습니다. 켜져 있는 Minecraft 를 모두 끄고 다시 시도해 주세요.',
  });
  assert.deepEqual(fs.readFileSync(library), rebuilt);
  assert.deepEqual(fs.readdirSync(path.dirname(library)), ['OptiFine-1.21.4_HD_U_J3.jar']);
});
