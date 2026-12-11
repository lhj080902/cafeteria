'use strict';

const crypto = require('node:crypto');
const fsp = require('node:fs/promises');
const path = require('node:path');
const { BUILTIN_MOD_IDS, SUPERSEDED_MOD_IDS } = require('./constants');
const { exists } = require('./fs-util');
const { stageForVersion } = require('./mod-transfer');
const { baseName, sha1OfFile } = require('./mods');
const { RESERVED_MOD_IDS } = require('./profile-file');
const { TEMPORARY_PREFIX } = require('./profile');

/*
 * 다른 프로필의 모드를 이 프로필로 옮긴다.
 * prepareModsImport 가 받는 쪽 mods 폴더 안의 임시 폴더에 옮길 파일을 모으고(같은 버전은 복사, 다른 버전은 받는 버전의 Modrinth 파일),
 * applyModsImport 가 그것을 journal 을 거쳐 mods 폴더에 놓는다. 보내는 쪽 프로필과 받는 쪽의 기존 파일은 바꾸지 않는다.
 */

/** 옮길 수 있는 보내는 쪽 모드. 기본 모드, 로더 id, (받는 쪽에 Cafeteria 가 있으면) 대신하는 모드는 뺀다. */
async function listMovableMods(modManager, { targetHasCafeteria }) {
  const excluded = [...BUILTIN_MOD_IDS, ...RESERVED_MOD_IDS, ...(targetHasCafeteria ? SUPERSEDED_MOD_IDS : [])];
  const movable = (await modManager.list()).filter((mod) => !mod.builtin && !excluded.includes(mod.modId));
  const mods = [];

  for (const mod of movable) {
    mods.push({
      fileName: mod.fileName,
      enabled: mod.enabled,
      modId: mod.modId,
      name: mod.name,
      sha1: await sha1OfFile(path.join(modManager.modsDir, mod.fileName)),
    });
  }

  return mods;
}

/** 받는 쪽 파일들을 sha1·모드 id·Modrinth 프로젝트로 찾을 수 있게 한다. 꺼진 파일도 센다. */
async function describeTarget(targetManager, minecraftDiffers, modrinth) {
  const files = [];

  for (const mod of await targetManager.list()) {
    files.push({ ...mod, sha1: await sha1OfFile(path.join(targetManager.modsDir, mod.fileName)) });
  }

  const byProject = new Map();

  if (minecraftDiffers) {
    const identified = files.length > 0 ? await modrinth.identifyFiles(files.map((file) => file.sha1)) : {};

    for (const file of files) {
      const version = identified[file.sha1];

      if (version && version.project_id) {
        byProject.set(String(version.project_id), file);
      }
    }

    const index = await targetManager.readIndex();

    for (const [name, info] of Object.entries(index.files)) {
      const file = files.find((candidate) => baseName(candidate.fileName) === name);

      if (file && info && (info.source === 'modrinth' || info.origin === 'modrinth') && info.projectId && !byProject.has(String(info.projectId))) {
        byProject.set(String(info.projectId), file);
      }
    }
  }

  return {
    find: ({ sha1, projectId, modId }) =>
      files.find((file) => sha1 && file.sha1 === sha1) || (modId && files.find((file) => file.modId === modId)) || (projectId && byProject.get(String(projectId))) || null,
  };
}

/**
 * @returns {Promise<{temporary: string, files: {file: string, fileName: string, enabled: boolean, record: object, dependency: boolean, updated: boolean}[], present: number, noVersion: string[], failed: {title: string, reason: string}[]}>}
 */
async function prepareModsImport({ source, target, sourceManager, targetManager, targetHasCafeteria, modrinth, download, report }) {
  const temporary = path.join(targetManager.modsDir, TEMPORARY_PREFIX + crypto.randomBytes(8).toString('hex'));
  const plan = { temporary, files: [], present: 0, noVersion: [], failed: [] };

  try {
    await fsp.mkdir(temporary, { recursive: true });
    const sameVersion = source.minecraft === target.minecraft;
    const finder = await describeTarget(targetManager, !sameVersion, modrinth);
    const wanted = [];

    for (const mod of await listMovableMods(sourceManager, { targetHasCafeteria })) {
      if (finder.find({ sha1: mod.sha1, modId: mod.modId })) {
        plan.present += 1;
      } else {
        wanted.push(mod);
      }
    }

    if (sameVersion) {
      const index = await sourceManager.readIndex();

      for (const [position, mod] of wanted.entries()) {
        const file = path.join(temporary, `${position}.jar`);
        const name = baseName(mod.fileName);
        await fsp.copyFile(path.join(sourceManager.modsDir, mod.fileName), file);
        plan.files.push({ file, fileName: name, enabled: mod.enabled, record: index.files[name] || { source: 'local', title: mod.name }, dependency: false, updated: false });
      }
    } else {
      const result = await stageForVersion({
        wanted: wanted.map((mod) => ({ key: mod.fileName, sha1: mod.sha1, title: mod.name, enabled: mod.enabled })),
        minecraft: target.minecraft,
        present: finder,
        temporary,
        cafeteria: targetHasCafeteria,
        modrinth,
        download,
        limits: null,
        report,
      });

      plan.files = result.staged.map((staged) => ({
        file: staged.file,
        fileName: staged.fileName,
        enabled: staged.enabled,
        record: staged.record,
        dependency: staged.key === null,
        updated: staged.key !== null,
      }));
      plan.present += result.present.length;
      plan.noVersion = result.noVersion;
      plan.failed = result.failed;
    }

    return plan;
  } catch (error) {
    await discardModsImport(plan);
    throw error;
  }
}

/** 켜진 이름(x.jar)과 꺼진 이름(x.jar.disabled) 둘 다 비어 있는 이름을 고른다. 겹치면 `x (2).jar`, `x (3).jar` … */
async function freeName(modsDir, fileName) {
  const stem = fileName.replace(/\.jar$/i, '');

  for (let number = 1; ; number += 1) {
    const candidate = number === 1 ? fileName : `${stem} (${number}).jar`;

    if (!(await exists(path.join(modsDir, candidate))) && !(await exists(path.join(modsDir, `${candidate}.disabled`)))) {
      return candidate;
    }
  }
}

/**
 * 파일만 놓고 출처 기록은 쓰지 않는다 (기록은 recordModsImport 로, 모든 일이 성공한 뒤에).
 * 오류가 나면 그대로 던진다. 이미 놓은 파일은 부른 쪽이 journal.rollback 으로 되돌린다.
 */
async function applyModsImport(plan, { targetManager, journal }) {
  const moved = [];
  const placed = [];

  for (const item of plan.files) {
    const name = await freeName(targetManager.modsDir, item.fileName);
    await journal.move(item.file, path.join(targetManager.modsDir, name + (item.enabled ? '' : '.disabled')));
    const placedName = item.enabled ? name : `${name}.disabled`;
    moved.push(placedName);
    placed.push({ fileName: placedName, record: item.record });
  }

  return { moved, placed, updated: plan.files.filter((item) => item.updated).length, dependencies: plan.files.filter((item) => item.dependency).length };
}

/** applyModsImport 가 놓은 파일의 출처를 받는 쪽 cafeteria-mods.json 에 적는다. */
async function recordModsImport(placed, { targetManager }) {
  for (const { fileName, record } of placed) {
    await targetManager.record(fileName, record);
  }
}

/** 임시 폴더를 지운다. 지우지 못해도 던지지 않는다 (백신이 새 jar 를 잠깐 잡고 있을 수 있어 몇 번 다시 해 본다). */
async function discardModsImport(plan) {
  await fsp.rm(plan.temporary, { recursive: true, force: true, maxRetries: 5, retryDelay: 200 }).catch(() => {});
}

module.exports = { listMovableMods, prepareModsImport, applyModsImport, recordModsImport, discardModsImport };
