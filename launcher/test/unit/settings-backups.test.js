'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { writeFileAtomic } = require('../../src/main/fs-util');
const { tempDir } = require('./helpers');
const { BACKUP_DIR, createBackup, listBackups, pruneBackups, restoreBackup } = require('../../src/main/settings-backups');

const put = (dir, rel, content) => {
  const file = path.join(dir, rel);
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, content);
};
const read = (dir, rel) => fs.readFileSync(path.join(dir, rel), 'utf8');
const has = (dir, rel) => fs.existsSync(path.join(dir, rel));
const manifest = (dir, id) => JSON.parse(read(dir, `${BACKUP_DIR}/${id}/backup.json`));

test('있는 파일만 저장하고 없던 파일은 absent 로 적는다', async (t) => {
  const dir = tempDir(t);
  put(dir, 'options.txt', 'OPT');
  const id = await createBackup(dir, ['options.txt', 'config/cafeteria.json'], { kind: 'profile-import', from: '원본' });

  assert.match(id, /^\d{8}-\d{6}$/);
  assert.equal(read(dir, `${BACKUP_DIR}/${id}/files/options.txt`), 'OPT');
  assert.equal(has(dir, `${BACKUP_DIR}/${id}/files/config/cafeteria.json`), false);
  const data = manifest(dir, id);
  assert.equal(data.version, 1);
  assert.equal(data.kind, 'profile-import');
  assert.equal(data.from, '원본');
  assert.deepEqual(data.saved, ['options.txt']);
  assert.deepEqual(data.absent, ['config/cafeteria.json']);
  assert.ok(!Number.isNaN(Date.parse(data.createdAt)));
});

test('같은 초에 또 만들면 -2, -3 을 붙이고 이미 있는 백업을 덮어쓰지 않는다', async (t) => {
  const dir = tempDir(t);
  const RealDate = Date;
  const fixed = new RealDate(2026, 11, 11, 13, 31, 5);
  global.Date = class extends RealDate {
    constructor(...args) {
      super(...(args.length ? args : [fixed.getTime()]));
    }
  };
  t.after(() => { global.Date = RealDate; });

  const ids = [];
  for (const content of ['ONE', 'TWO', 'THREE']) {
    put(dir, 'options.txt', content);
    ids.push(await createBackup(dir, ['options.txt'], { kind: 'settings-file' }));
  }
  assert.deepEqual(ids, ['20261211-133105', '20261211-133105-2', '20261211-133105-3']);
  assert.equal(read(dir, `${BACKUP_DIR}/${ids[0]}/files/options.txt`), 'ONE');
  assert.equal(read(dir, `${BACKUP_DIR}/${ids[1]}/files/options.txt`), 'TWO');
  assert.equal(read(dir, `${BACKUP_DIR}/${ids[2]}/files/options.txt`), 'THREE');
});

test('여섯 번째를 만들면 가장 옛 것 하나만 지운다', async (t) => {
  const dir = tempDir(t);
  const ids = [];
  for (let i = 1; i <= 6; i += 1) {
    put(dir, 'options.txt', `v${i}`);
    ids.push(await createBackup(dir, ['options.txt'], { kind: 'profile-import', from: 'x' }));
  }
  const listed = (await listBackups(dir)).map((entry) => entry.id);
  assert.equal(listed.length, 5);
  assert.deepEqual(listed, ids.slice(1).reverse());
  assert.equal(has(dir, `${BACKUP_DIR}/${ids[0]}`), false);
  assert.equal(read(dir, `${BACKUP_DIR}/${ids[5]}/files/options.txt`), 'v6');
});

test('listBackups 는 새 것부터 id, createdAt, kind, from, files 를 준다', async (t) => {
  const dir = tempDir(t);
  assert.deepEqual(await listBackups(dir), []);
  put(dir, 'options.txt', 'a');
  const older = await createBackup(dir, ['options.txt'], { kind: 'other-client' });
  const newer = await createBackup(dir, ['options.txt', 'servers.dat'], { kind: 'profile-import', from: '친구' });
  const list = await listBackups(dir);
  assert.deepEqual(list.map((entry) => entry.id), [newer, older]);
  assert.equal(list[0].kind, 'profile-import');
  assert.equal(list[0].from, '친구');
  assert.deepEqual(list[0].files, ['options.txt', 'servers.dat']);
  assert.ok(list[0].createdAt >= list[1].createdAt);
});

test('되돌리기는 먼저 restore 백업을 만들고 파일을 되돌리고 absent 를 지운다', async (t) => {
  const dir = tempDir(t);
  put(dir, 'options.txt', 'ORIGINAL');
  const id = await createBackup(dir, ['options.txt', 'config/cafeteria.json'], { kind: 'profile-import', from: 'x' });
  put(dir, 'options.txt', 'CHANGED');
  put(dir, 'config/cafeteria.json', 'NEW');

  const result = await restoreBackup(dir, id);
  assert.deepEqual(result.files.sort(), ['config/cafeteria.json', 'options.txt']);
  assert.equal(read(dir, 'options.txt'), 'ORIGINAL');
  assert.equal(has(dir, 'config/cafeteria.json'), false);

  const list = await listBackups(dir);
  assert.equal(list.length, 2);
  assert.equal(list[0].kind, 'restore');
  assert.equal(read(dir, `${BACKUP_DIR}/${list[0].id}/files/options.txt`), 'CHANGED');
  assert.equal(read(dir, `${BACKUP_DIR}/${list[0].id}/files/config/cafeteria.json`), 'NEW');

  // restore 백업으로 다시 되돌릴 수 있다
  await restoreBackup(dir, list[0].id);
  assert.equal(read(dir, 'options.txt'), 'CHANGED');
  assert.equal(read(dir, 'config/cafeteria.json'), 'NEW');
});

test('백업이 다섯 개여서 가장 옛 것을 되돌려도 먼저 읽어 두므로 되돌려진다', async (t) => {
  const dir = tempDir(t);
  put(dir, 'options.txt', 'oldest');
  const first = await createBackup(dir, ['options.txt'], { kind: 'settings-file' });
  for (let i = 0; i < 4; i += 1) {
    put(dir, 'options.txt', `v${i}`);
    await createBackup(dir, ['options.txt'], { kind: 'settings-file' });
  }
  await restoreBackup(dir, first);
  assert.equal(read(dir, 'options.txt'), 'oldest');
  assert.equal((await listBackups(dir)).length, 5);
});

test('지금 파일을 읽지 못하면 아무것도 바꾸지 않는다', async (t) => {
  const dir = tempDir(t);
  put(dir, 'options.txt', 'ORIGINAL');
  put(dir, 'config/cafeteria.json', 'C1');
  const id = await createBackup(dir, ['options.txt', 'config/cafeteria.json'], { kind: 'profile-import', from: 'x' });
  put(dir, 'options.txt', 'CHANGED');
  put(dir, 'config/cafeteria.json', 'C2');
  // 두 번째 파일 자리에 폴더가 있어 쓰지 못한다
  fs.rmSync(path.join(dir, 'config/cafeteria.json'));
  fs.mkdirSync(path.join(dir, 'config/cafeteria.json'));

  await assert.rejects(restoreBackup(dir, id), (error) => error.code === 'BACKUP_RESTORE_FAILED' && !JSON.stringify(error).includes(dir));
  assert.equal(read(dir, 'options.txt'), 'CHANGED');
});

test('listBackups 가 준 id 가 아니면 거절한다', async (t) => {
  const dir = tempDir(t);
  put(dir, 'options.txt', 'a');
  await createBackup(dir, ['options.txt'], { kind: 'settings-file' });
  put(dir, 'secret.txt', 'S');
  for (const id of ['../..', '..', '../x', 'legacy', '20000101-000000', '', null, 5, `${BACKUP_DIR}`]) {
    await assert.rejects(restoreBackup(dir, id), { code: 'BACKUP_NOT_FOUND' }, String(id));
  }
});

test('이전 런처의 .bak 은 legacy 항목이 되고 되돌릴 수 있다 (.bak 은 남는다)', async (t) => {
  const dir = tempDir(t);
  put(dir, 'options.txt', 'NOW-OPT');
  put(dir, 'options.txt.bak', 'OLD-OPT');
  put(dir, 'config/cafeteria.json', 'NOW-CAF');
  put(dir, 'config/cafeteria.json.bak', 'OLD-CAF');

  const list = await listBackups(dir);
  assert.equal(list.length, 1);
  assert.equal(list[0].id, 'legacy');
  assert.equal(list[0].kind, 'legacy');
  assert.deepEqual(list[0].files.sort(), ['config/cafeteria.json', 'options.txt']);
  assert.ok(!Number.isNaN(Date.parse(list[0].createdAt)));

  await restoreBackup(dir, 'legacy');
  assert.equal(read(dir, 'options.txt'), 'OLD-OPT');
  assert.equal(read(dir, 'config/cafeteria.json'), 'OLD-CAF');
  assert.equal(read(dir, 'options.txt.bak'), 'OLD-OPT');

  const after = await listBackups(dir);
  const restore = after.find((entry) => entry.kind === 'restore');
  assert.ok(restore);
  await restoreBackup(dir, restore.id);
  assert.equal(read(dir, 'options.txt'), 'NOW-OPT');
  assert.equal(read(dir, 'config/cafeteria.json'), 'NOW-CAF');
});

test('.bak 이 하나뿐이면 그 파일만 legacy 에 들어간다', async (t) => {
  const dir = tempDir(t);
  put(dir, 'config/cafeteria.json.bak', 'x');
  assert.deepEqual((await listBackups(dir))[0].files, ['config/cafeteria.json']);
});

test('경로가 이상하거나 모르는 kind 는 거절한다', async (t) => {
  const dir = tempDir(t);
  await assert.rejects(createBackup(dir, ['../x'], { kind: 'profile-import' }), { code: 'BAD_REQUEST' });
  await assert.rejects(createBackup(dir, ['options.txt'], { kind: 'nope' }), { code: 'BAD_REQUEST' });
  assert.equal(has(dir, BACKUP_DIR), false);
});

test('백업을 만들지 못하면 빈 백업 폴더도 남기지 않는다', async (t) => {
  const dir = tempDir(t);
  fs.mkdirSync(path.join(dir, 'options.txt')); // 파일 자리에 폴더가 있어 읽지 못한다
  await assert.rejects(createBackup(dir, ['options.txt'], { kind: 'settings-file' }));
  assert.equal(has(dir, BACKUP_DIR), false);
});

/** 파일 두 개를 담은 백업 n 개를 오래된 것부터 만든다. 각 백업의 options.txt 는 `v<번호>`. */
async function fiveBackups(dir) {
  const ids = [];
  for (let i = 1; i <= 5; i += 1) {
    put(dir, 'options.txt', `v${i}`);
    put(dir, 'servers.dat', `s${i}`);
    ids.push(await createBackup(dir, ['options.txt', 'servers.dat'], { kind: 'profile-import', from: 'x' }));
  }
  return ids;
}

test('되돌리다 두 번째 쓰기에서 실패하면 첫 파일을 원래대로 돌리고, 되돌리려던 백업은 목록에 남고, 새 백업은 없다', async (t) => {
  const dir = tempDir(t);
  const ids = await fiveBackups(dir);
  put(dir, 'options.txt', 'NOW-OPT');
  put(dir, 'servers.dat', 'NOW-SRV');
  let calls = 0;
  const writeFile = async (file, content) => {
    calls += 1;
    if (calls === 2) throw Object.assign(new Error('boom'), { code: 'EPERM' });
    return writeFileAtomic(file, content);
  };

  await assert.rejects(restoreBackup(dir, ids[0], { writeFile }), (error) => error.code === 'BACKUP_RESTORE_FAILED' && error.details.cause === 'EPERM');
  assert.equal(calls, 2, '첫 파일은 썼고 두 번째에서 실패했다');
  assert.equal(read(dir, 'options.txt'), 'NOW-OPT', '이미 되돌린 파일을 원래대로 돌린다');
  assert.equal(read(dir, 'servers.dat'), 'NOW-SRV');
  assert.deepEqual((await listBackups(dir)).map((entry) => entry.id), [...ids].reverse(), '가장 옛 백업도 그대로 있고 restore 백업은 남지 않는다');

  // 다시 시도하면 되돌려진다
  await restoreBackup(dir, ids[0]);
  assert.equal(read(dir, 'options.txt'), 'v1');
  assert.equal(read(dir, 'servers.dat'), 's1');
});

test('백업이 다섯 개일 때 되돌리기가 성공하면 가장 옛 것 하나가 밀려난다', async (t) => {
  const dir = tempDir(t);
  const ids = await fiveBackups(dir);
  await restoreBackup(dir, ids[4]);
  const list = await listBackups(dir);
  assert.equal(list.length, 5);
  assert.equal(list[0].kind, 'restore');
  assert.deepEqual(list.slice(1).map((entry) => entry.id), [ids[4], ids[3], ids[2], ids[1]]);
});

test('legacy 항목은 servers.dat.bak 도 포함한다 (일부만 있어도 있는 것만)', async (t) => {
  const dir = tempDir(t);
  put(dir, 'servers.dat', 'NOW-SRV');
  put(dir, 'servers.dat.bak', 'OLD-SRV');
  assert.deepEqual((await listBackups(dir))[0].files, ['servers.dat']);
  put(dir, 'options.txt', 'NOW-OPT');
  put(dir, 'options.txt.bak', 'OLD-OPT');
  put(dir, 'config/cafeteria.json.bak', 'OLD-CAF');
  const [entry] = await listBackups(dir);
  assert.deepEqual([...entry.files].sort(), ['config/cafeteria.json', 'options.txt', 'servers.dat']);

  await restoreBackup(dir, 'legacy');
  assert.equal(read(dir, 'servers.dat'), 'OLD-SRV');
  assert.equal(read(dir, 'options.txt'), 'OLD-OPT');
  assert.equal(read(dir, 'config/cafeteria.json'), 'OLD-CAF');
  const restore = (await listBackups(dir)).find((item) => item.kind === 'restore');
  assert.deepEqual([...restore.files].sort(), ['config/cafeteria.json', 'options.txt', 'servers.dat']);
  await restoreBackup(dir, restore.id);
  assert.equal(read(dir, 'servers.dat'), 'NOW-SRV');
  assert.equal(has(dir, 'config/cafeteria.json'), false, '이전엔 없던 파일은 다시 없어진다');
});

test('createBackup 은 prune: false 면 오래된 백업을 지우지 않고, pruneBackups 가 지운다', async (t) => {
  const dir = tempDir(t);
  await fiveBackups(dir);
  const { pruneBackups } = require('../../src/main/settings-backups');
  await createBackup(dir, ['options.txt'], { kind: 'settings-file', prune: false });
  assert.equal((await listBackups(dir)).length, 6);
  await pruneBackups(dir);
  assert.equal((await listBackups(dir)).length, 5);
});

/** 시계가 뒤로 간 것처럼, id 는 지금보다 나중이지만 createdAt 은 옛날인 백업 다섯 개를 만든다 (made-up 값). */
function futureBackups(dir) {
  const ids = [];
  for (let i = 1; i <= 5; i += 1) {
    const id = `2099010${i}-120000`;
    put(dir, `${BACKUP_DIR}/${id}/files/options.txt`, `old${i}`);
    put(dir, `${BACKUP_DIR}/${id}/backup.json`, JSON.stringify({ version: 1, createdAt: `2001-01-0${i}T03:00:00.000Z`, kind: 'profile-import', from: 'x', saved: ['options.txt'], absent: [] }));
    ids.push(id);
  }
  return ids;
}

test('id 가 시계보다 나중인 백업이 다섯 개여도 새 백업은 지워지지 않고 createdAt 이 가장 옛것이 밀려난다', async (t) => {
  const dir = tempDir(t);
  const ids = futureBackups(dir);
  put(dir, 'options.txt', 'NOW');
  const id = await createBackup(dir, ['options.txt'], { kind: 'profile-import', from: 'x' });
  const list = (await listBackups(dir)).map((entry) => entry.id);
  assert.ok(list.includes(id), '방금 만든 백업은 남는다');
  assert.equal(list.length, 5);
  assert.equal(list.includes(ids[0]), false, 'createdAt 이 가장 옛것이 지워진다');
});

test('pruneBackups 의 keep 은 순서와 상관없이 그 백업을 남긴다', async (t) => {
  const dir = tempDir(t);
  const ids = futureBackups(dir);
  put(dir, 'options.txt', 'NOW');
  const id = await createBackup(dir, ['options.txt'], { kind: 'profile-import', prune: false });
  await pruneBackups(dir, { keep: id });
  const list = (await listBackups(dir)).map((entry) => entry.id);
  assert.ok(list.includes(id));
  assert.equal(list.length, 5);
  assert.equal(list.includes(ids[0]), false);
});

test('id 가 시계보다 나중인 백업이 다섯 개여도 되돌리기의 restore 백업은 남아 되돌리기를 취소할 수 있다', async (t) => {
  const dir = tempDir(t);
  const ids = futureBackups(dir);
  put(dir, 'options.txt', 'NOW');
  await restoreBackup(dir, ids[4]);
  assert.equal(read(dir, 'options.txt'), 'old5');
  const restore = (await listBackups(dir)).find((entry) => entry.kind === 'restore');
  assert.ok(restore, 'restore 백업이 남아 있다');
  await restoreBackup(dir, restore.id);
  assert.equal(read(dir, 'options.txt'), 'NOW');
});
