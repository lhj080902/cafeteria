'use strict';

const crypto = require('node:crypto');
const fs = require('node:fs');
const fsp = require('node:fs/promises');
const path = require('node:path');
const { BUILTIN_MOD_IDS, CAFETERIA_MOD_FILE_PREFIX, CAFETERIA_MOD_ID, SUPERSEDED_MOD_IDS } = require('./constants');
const { IN_USE_CODES, LauncherError, withoutPaths } = require('./errors');
const { exists, readJson, writeFileAtomic } = require('./fs-util');
const http = require('./http');
const { ModMetadataCache, gameLabel, namesOf, wrongGame } = require('./mod-metadata');
const { mods: PERFORMANCE_MODS } = require('./performance-mods.json');

const MODRINTH_API = 'https://api.modrinth.com/v2';

const ENABLED_SUFFIX = '.jar';
const DISABLED_SUFFIX = '.jar.disabled';
const FILE_NAME_PATTERN = /^[^\\/:*?"<>|\u0000-\u001f]+\.jar(\.disabled)?$/i;
/** 앞서 시작한 출처 기록 고치기가 끝나는 때 (changeIndex) */
let indexTurn = Promise.resolve();

/**
 * 게임 폴더의 mods 폴더를 관리한다.
 * - 켜진 모드는 "이름.jar", 꺼진 모드는 "이름.jar.disabled" 로 둔다 (Fabric 은 .jar 만 읽는다).
 * - 런처로 받은 모드의 출처(Modrinth/CurseForge 프로젝트 ID)는 cafeteria-mods.json 에 기록해서
 *   "이미 설치됨" 표시와 의존성 중복 설치 방지에 쓴다.
 */
class ModManager {
  /**
   * @param {string} gameDir 프로필의 게임 폴더
   * @param {object} [options]
   * @param {boolean} [options.cafeteria] false 면 Cafeteria 모드가 없는 프로필이라 겹치는 모드(SUPERSEDED_MOD_IDS) 규칙을 적용하지 않는다
   * @param {string} [options.minecraft] 이 프로필의 Minecraft 버전. 목록이 다른 버전용 모드를 알려 준다 (없으면 알려 주지 않는다)
   * @param {ModMetadataCache} [options.metadata] jar 에서 읽은 정보를 담아 두는 곳. 관리자끼리 함께 쓰면 jar 를 다시 열지 않는다
   * @param {(file: string) => Promise<void>} [options.trash] 파일을 휴지통으로 보내는 함수. 없으면 모드를 지울 수 없다 (바로 지우지 않는다)
   */
  constructor(gameDir, { cafeteria = true, minecraft, metadata = new ModMetadataCache(), trash } = {}) {
    this.cafeteria = cafeteria;
    this.minecraft = minecraft;
    this.metadata = metadata;
    this.trash = trash;
    this.gameDir = gameDir;
    this.modsDir = path.join(gameDir, 'mods');
    this.indexFile = path.join(gameDir, 'cafeteria-mods.json');
  }

  /** 화면에서 넘어온 파일 이름이 mods 폴더 안의 모드 파일을 가리키는지 확인하고 전체 경로를 돌려준다. */
  resolve(fileName) {
    if (typeof fileName !== 'string' || fileName !== path.basename(fileName) || !FILE_NAME_PATTERN.test(fileName)) {
      throw new LauncherError('BAD_FILE_NAME', '올바르지 않은 모드 파일 이름입니다.');
    }

    return path.join(this.modsDir, fileName);
  }

  async readIndex(options) {
    const index = await readJson(this.indexFile, {}, options);
    return index && typeof index.files === 'object' && index.files !== null ? index : { files: {} };
  }

  /** 다운로드한 파일의 출처를 기록한다. */
  async record(fileName, info) {
    await this.changeIndex((files) => {
      files[baseName(fileName)] = info;
    });
  }

  async forget(fileName) {
    await this.changeIndex((files) => {
      delete files[baseName(fileName)];
    });
  }

  /** 출처 기록을 고친다. 한 번에 하나씩, 그때의 기록을 읽어서 고친다 (먼저 읽어 둔 것을 쓰면 그사이 다른 요청이 적은 것이 지워진다). */
  async changeIndex(change) {
    const turn = indexTurn.then(async () => {
      // 읽지 못한 것을 비었다고 보고 쓰면 있던 기록이 모두 지워진다.
      const index = await this.readIndex({ throwIfLocked: true });
      const before = JSON.stringify(index);
      change(index.files);

      if (JSON.stringify(index) !== before) {
        await writeFileAtomic(this.indexFile, JSON.stringify(index, null, 2));
      }
    });
    indexTurn = turn.catch(() => {});
    await turn;
  }

  /** 지금 mods 폴더에 있는 파일 중 주어진 출처에서 받은 프로젝트 ID 목록. */
  async installedProjects(source) {
    const index = await this.readIndex();
    const present = new Set((await this.fileNames()).map(baseName));
    const projects = new Set();

    for (const [name, info] of Object.entries(index.files)) {
      // 직접 넣은 파일이라도 그 사이트의 모드로 확인된 것(origin)은 설치된 것으로 센다.
      if (present.has(name) && info && (info.source === source || info.origin === source) && info.projectId) {
        projects.add(String(info.projectId));
      }
    }

    return projects;
  }

  async fileNames() {
    let entries;

    try {
      entries = await fsp.readdir(this.modsDir, { withFileTypes: true });
    } catch (error) {
      if (error.code === 'ENOENT') {
        return [];
      }

      throw error;
    }

    return entries
      .filter((entry) => entry.isFile() && FILE_NAME_PATTERN.test(entry.name))
      .map((entry) => entry.name);
  }

  /**
   * 이 프로필의 Cafeteria 모드가 켜져 있는지. 파일 이름만 보고 정한다 (cafeteria-client-….jar 는 켜진 것, ….jar.disabled 는 꺼진 것).
   *
   * @returns {Promise<'on' | 'off' | 'missing'>} 켜진 파일이 하나라도 있으면 'on', 꺼진 것뿐이면 'off'. Cafeteria 모드가 들어가지 않는 프로필이면 'missing'
   */
  async cafeteriaState() {
    const names = this.cafeteria ? (await this.fileNames()).filter((name) => name.startsWith(CAFETERIA_MOD_FILE_PREFIX)) : [];

    if (names.length === 0) {
      return 'missing';
    }

    return names.some(isEnabledName) ? 'on' : 'off';
  }

  /** Cafeteria 모드가 켜진 채 게임이 켜지는지. 아직 넣지 않았으면 플레이할 때 켠 채로 들어간다. 겹치는 모드 규칙은 이것만 본다. */
  async cafeteriaActive() {
    return this.cafeteria && (await this.cafeteriaState()) !== 'off';
  }

  async list() {
    const index = await this.readIndex();
    const cafeteriaActive = await this.cafeteriaActive();
    const files = new Set();
    const mods = [];
    const metadatas = new Map();

    for (const fileName of await this.fileNames()) {
      const file = path.join(this.modsDir, fileName);
      const stat = await fsp.stat(file).catch(() => null);

      // 앞의 jar 를 읽는 사이에 다른 요청이 끄거나 지운 파일
      if (!stat) {
        continue;
      }

      files.add(file);
      const metadata = await this.readMetadata(file, stat);
      const info = index.files[baseName(fileName)] || {};
      const otherGame = Boolean(this.minecraft) && wrongGame(metadata.minecraft, this.minecraft);

      const mod = {
        fileName,
        enabled: isEnabledName(fileName),
        size: stat.size,
        modId: metadata.id,
        name: metadata.name || info.title || baseName(fileName),
        version: metadata.version,
        description: metadata.description,
        // jar 안에 아이콘이 없으면 Modrinth 에서 찾은 아이콘 주소를 쓴다.
        icon: metadata.icon || info.iconUrl || null,
        source: info.source || 'local',
        builtin: BUILTIN_MOD_IDS.includes(metadata.id),
        // 기본 모드 가운데 이것만 켜고 끌 수 있다
        cafeteria: metadata.id === CAFETERIA_MOD_ID,
        // 이 프로필에서 문제가 될 모드: 다른 버전용이면 게임이 켜지지 않고, Fabric 모드가 아니면 Fabric 이 읽지 않는다. 표시만 하고 막지 않는다
        problem: metadata.notFabric ? 'not-fabric' : otherGame ? 'other-game' : null,
        gameLabel: otherGame ? gameLabel(metadata.minecraft) : null,
        // Cafeteria 모드에 같은 기능이 들어 있어서 따로 켤 수 없는 모드 (Cafeteria 를 꺼 두었으면 겹치지 않는다)
        superseded: cafeteriaActive && SUPERSEDED_MOD_IDS.includes(metadata.id),
        performance: performanceOf(info, isEnabledName(fileName)),
      };
      mods.push(mod);
      metadatas.set(mod, metadata);
    }

    for (const mod of mods.filter(({ performance }) => performance)) {
      mod.performance.requiredBy = requiredBy(mod, metadatas);
    }

    this.metadata.keep(files, this.modsDir);
    // 기본 모드, 성능 모드, 나머지 차례. 그 안에서는 이름순으로
    const rank = (mod) => (mod.builtin ? 0 : mod.performance ? 1 : 2);
    return mods.sort((a, b) => rank(a) - rank(b) || a.name.localeCompare(b.name, 'ko'));
  }

  /** jar 안의 fabric.mod.json 에서 이름과 버전을 읽는다. 읽을 수 없는 파일은 빈 정보로 취급한다. */
  async readMetadata(file, stat) {
    return this.metadata.read(file, stat);
  }

  /**
   * 직접 넣은 모드 파일(출처를 모르는 파일)을 파일 해시로 Modrinth 에서 찾아, 이름·아이콘·프로젝트 정보를 기록한다.
   * 한 번 찾아본 파일은 다시 묻지 않는다. 연결에 실패하면 아무것도 기록하지 않아 다음에 다시 시도한다.
   *
   * @returns {Promise<boolean>} 새로 알아낸 모드가 있으면 true
   */
  async identifyLocalMods() {
    const index = await this.readIndex();
    const unknown = [];

    for (const fileName of await this.fileNames()) {
      const name = baseName(fileName);
      const info = index.files[name];

      if (!info || (info.source === 'local' && !info.lookedUp)) {
        unknown.push({ name, hash: await sha1OfFile(path.join(this.modsDir, fileName)) });
      }
    }

    if (unknown.length === 0) {
      return false;
    }

    let versions;
    let projects = [];

    try {
      versions = await http.postJson(`${MODRINTH_API}/version_files`, { hashes: unknown.map((file) => file.hash), algorithm: 'sha1' });
      const projectIds = [...new Set(Object.values(versions || {}).map((version) => version.project_id).filter(Boolean))];

      if (projectIds.length > 0) {
        projects = await http.getJson(`${MODRINTH_API}/projects?${new URLSearchParams({ ids: JSON.stringify(projectIds) })}`);
      }
    } catch {
      return false;
    }

    const projectById = new Map((Array.isArray(projects) ? projects : []).map((project) => [project.id, project]));
    let found = false;

    await this.changeIndex((files) => {
      for (const { name, hash } of unknown) {
        const version = versions && versions[hash];
        const project = version && projectById.get(version.project_id);
        const previous = files[name] || { source: 'local' };

        // 답을 기다리는 사이에 런처가 받은 파일로 바뀌었다.
        if (previous.source !== 'local') {
          continue;
        }

        if (project) {
          found = true;
          files[name] = {
            ...previous,
            lookedUp: true,
            origin: 'modrinth',
            projectId: project.id,
            versionId: version.id,
            title: project.title,
            iconUrl: typeof project.icon_url === 'string' && project.icon_url.startsWith('https://cdn.modrinth.com/') ? project.icon_url : undefined,
          };
        } else {
          files[name] = { ...previous, lookedUp: true };
        }
      }
    });
    return found;
  }

  /**
   * PC에 있는 jar 파일을 mods 폴더로 복사한다.
   * 같은 모드(fabric.mod.json 의 id 가 같은 것)의 다른 파일이 이미 있으면 새 파일로 교체한다. 예전 파일은 휴지통으로 간다.
   * 직접 만든 모드처럼 사이트에 없는 모드는 이렇게 새 jar 를 넣는 것이 곧 업데이트다.
   *
   * @returns {Promise<{added: string[], rejected: {name: string, reason: 'not-jar' | 'cafeteria' | 'builtin-feature'}[], replaced: {old: string, new: string}[]}>}
   */
  async addLocalFiles(filePaths) {
    await fsp.mkdir(this.modsDir, { recursive: true });
    const cafeteriaActive = await this.cafeteriaActive();
    const added = [];
    const rejected = [];
    const replaced = [];

    for (const source of filePaths) {
      const fileName = typeof source === 'string' ? path.basename(source) : '';
      const stat = fileName ? await fsp.stat(source).catch(() => null) : null;

      if (!stat || !stat.isFile() || !fileName.toLowerCase().endsWith(ENABLED_SUFFIX) || !FILE_NAME_PATTERN.test(fileName)) {
        rejected.push({ name: fileName || String(source), reason: 'not-jar' });
        continue;
      }

      const { id: modId } = await this.readMetadata(source, stat);

      // Cafeteria 모드는 런처에 들어 있는 것을 쓴다. 따로 넣으면 같은 모드가 두 벌이 되어 게임이 켜지지 않는다.
      // Cafeteria 모드에 같은 기능이 들어 있는 모드도 함께 켜면 겹치므로 받지 않는다.
      if (modId === CAFETERIA_MOD_ID || (cafeteriaActive && SUPERSEDED_MOD_IDS.includes(modId))) {
        rejected.push({ name: fileName, reason: modId === CAFETERIA_MOD_ID ? 'cafeteria' : 'builtin-feature' });
        continue;
      }

      const destination = path.join(this.modsDir, fileName);

      // 예전 파일부터 치운다. 치우지 못하면 여기서 멈추므로 같은 모드가 두 벌이 되지 않는다.
      for (const old of modId ? await this.filesOfMod(modId, fileName) : []) {
        await this.moveToTrash(old);
        replaced.push({ old, new: fileName });
      }

      if (path.resolve(source) !== path.resolve(destination)) {
        // 같은 모드가 꺼진 상태로 남아 있으면 치워서 한 벌만 남긴다.
        if (await exists(`${destination}.disabled`)) {
          await this.moveToTrash(`${fileName}.disabled`);
        }

        await changeModFile(() => fsp.copyFile(source, destination));
      }

      await this.record(fileName, { source: 'local' });
      added.push(fileName);
    }

    return { added, rejected, replaced };
  }

  /** mods 폴더에서 주어진 모드 id 를 가진 파일들 (except 로 준 파일은 뺀다). 꺼진 파일도 포함한다. */
  async filesOfMod(modId, except) {
    const found = [];

    for (const name of await this.fileNames()) {
      if (baseName(name) === baseName(except)) {
        continue;
      }

      if ((await this.modIdOf(path.join(this.modsDir, name))) === modId) {
        found.push(name);
      }
    }

    return found;
  }

  /**
   * 예전 모드 파일을, 이미 mods 폴더에 받아 둔 새 파일(newName)로 바꾼다 (모드 업데이트).
   * 예전 파일이 꺼져 있었으면 새 파일도 꺼 둔다.
   *
   * @returns {Promise<string>} 바꾼 뒤의 파일 이름
   */
  async replaceFile(oldFileName, newName, { enabled, ...info }) {
    this.resolve(newName);

    if (baseName(oldFileName) !== newName) {
      await changeModFile(() => fsp.rm(this.resolve(oldFileName), { force: true }));
      await this.forget(oldFileName);
    } else if (oldFileName !== newName) {
      // 이름이 같은 새 파일을 받았는데 예전 것이 꺼진 상태(.disabled)로 남아 있는 경우
      await changeModFile(() => fsp.rm(this.resolve(oldFileName), { force: true }));
    }

    await this.record(newName, info);
    return enabled ? newName : this.setEnabled(newName, false);
  }

  /**
   * 모드를 켜거나 끈다. 기본 모드 가운데 Cafeteria 는 켜고 끌 수 있고 Fabric API 는 바꿀 수 없다 (다른 모드가 필요로 한다).
   *
   * @param {string} fileName
   * @param {boolean} enabled
   * @param {{isGameRunning?: () => boolean | Promise<boolean>}} [options] isGameRunning: 이 프로필의 게임이 켜져 있는지. 켜져 있으면 Cafeteria 모드는 바꾸지 않는다
   * @returns {Promise<string>} 바꾼 뒤의 파일 이름
   */
  async setEnabled(fileName, enabled, { isGameRunning = () => false } = {}) {
    const current = this.resolve(fileName);
    await this.assertNotBuiltin(current, { allowCafeteria: true });

    if ((await this.modIdOf(current)) === CAFETERIA_MOD_ID && (await isGameRunning())) {
      throw new LauncherError('GAME_RUNNING', '게임이 켜져 있어서 Cafeteria 모드를 바꿀 수 없습니다. 게임을 끈 뒤에 다시 시도해 주세요.');
    }

    // 끄는 것은 막지 않는다. 이미 켜져 있는 것을 사용자가 직접 끌 수 있어야 한다.
    if (enabled && (await this.cafeteriaActive()) && (await this.isSuperseded(current))) {
      throw new LauncherError('SUPERSEDED_MOD', '이 모드의 기능은 Cafeteria 에 들어 있어서 따로 켤 수 없습니다. 게임 안에서 Cafeteria 의 것을 사용하세요.');
    }

    const renamed = await this.switchFile(fileName, enabled);

    if (renamed !== fileName) {
      await this.forgetTurnedOff(fileName);
    }

    return renamed;
  }

  /** 모드 파일을 켜진 이름이나 꺼진 이름으로 바꾼다. 그 자리에 이름이 같은 다른 파일이 있으면 휴지통으로 보낸다. 바꾼 뒤의 파일 이름을 돌려준다. */
  async switchFile(fileName, enabled) {
    const target = enabled ? baseName(fileName) : `${baseName(fileName)}.disabled`;

    if (target !== fileName) {
      for (const name of (await this.fileNames()).filter((other) => other !== fileName && other.toLowerCase() === target.toLowerCase())) {
        await this.trashFile(name);
      }

      await changeModFile(() => fsp.rename(this.resolve(fileName), path.join(this.modsDir, target)));
    }

    return target;
  }

  /**
   * 모드 여러 개를 한꺼번에 켜거나 끈다. 기본 모드와 겹치는 모드(SUPERSEDED_MOD_IDS)는 건너뛰고, 이미 그 상태인 것은 그대로 둔다.
   * 하나를 바꾸지 못해도(다른 프로그램이 잡고 있는 파일, 그사이 없어진 파일) 나머지는 계속한다.
   *
   * @returns {Promise<{changed: {from: string, to: string}[], failed: string[]}>} changed 는 바꾸기 전과 뒤의 파일 이름, failed 는 바꾸지 못한 파일의 이름
   */
  async setEnabledMany(fileNames, enabled) {
    const files = fileNames.map((fileName) => this.resolve(fileName));
    const cafeteriaActive = await this.cafeteriaActive();
    const changed = [];
    const failed = [];

    for (const [index, from] of fileNames.entries()) {
      try {
        const modId = await this.modIdOf(files[index]);

        if (BUILTIN_MOD_IDS.includes(modId) || (cafeteriaActive && SUPERSEDED_MOD_IDS.includes(modId))) {
          continue;
        }

        const to = await this.setEnabled(from, enabled);

        if (to !== from) {
          changed.push({ from, to });
        }
      } catch {
        failed.push(from);
      }
    }

    return { changed, failed };
  }

  /**
   * 켜져 있는 겹치는 모드(SUPERSEDED_MOD_IDS)를 꺼 둔다. 플레이 직전에 부른다. Cafeteria 를 꺼 둔 프로필이면 아무것도 끄지 않는다.
   * 파일 하나를 끄지 못해도(다른 프로그램이 잡고 있는 경우 등) 던지지 않고 그 파일만 건너뛴다.
   * 그때는 모드 쪽이 내장 기능을 잠가서 겹치지 않게 한다.
   *
   * @returns {Promise<string[]>} 꺼 둔 파일의 끄기 전 이름
   */
  async disableSuperseded() {
    const disabled = [];

    if (!(await this.cafeteriaActive())) {
      return disabled;
    }

    for (const fileName of await this.fileNames()) {
      if (!isEnabledName(fileName)) {
        continue;
      }

      try {
        if (await this.isSuperseded(path.join(this.modsDir, fileName))) {
          await this.setEnabled(fileName, false);
          disabled.push(fileName);
        }
      } catch {
        // 이 파일은 그대로 두고 다음 파일로 넘어간다.
      }
    }

    return disabled;
  }

  /** mods 폴더의 파일이 Cafeteria 모드에 같은 기능이 들어 있는 모드(SUPERSEDED_MOD_IDS)인지. Cafeteria 가 켜져 있는지는 부르는 쪽이 본다. */
  async isSuperseded(file) {
    return SUPERSEDED_MOD_IDS.includes(await this.modIdOf(file));
  }

  async modIdOf(file) {
    return (await this.readMetadata(file, await fsp.stat(file))).id;
  }

  /** mods 폴더의 파일 하나에서 읽은 정보. */
  async metadataOf(fileName) {
    const file = this.resolve(fileName);
    return this.readMetadata(file, await fsp.stat(file));
  }

  /** 런처가 꺼 두었다는 표시(clash, needs)를 지운다. 켜거나 끄면 그때부터는 사용자가 정한 것이다. */
  async forgetTurnedOff(fileName) {
    await this.changeIndex((files) => {
      const info = files[baseName(fileName)] || {};
      delete info.clash;
      delete info.needs;
    });
  }

  /**
   * 런처가 넣은 모드 파일을 휴지통을 거치지 않고 지운다. 켜진 것(이름.jar)과 꺼진 것(이름.jar.disabled)이 함께 있으면 출처 기록이 하나라서
   * 어느 쪽이 사용자가 넣은 것인지 알 수 없다. 그때는 휴지통으로 보내고, 기록은 남은 것의 것으로 둔다.
   */
  async discard(fileName) {
    const file = this.resolve(fileName);

    if ((await this.fileNames()).some((name) => name !== fileName && baseName(name) === baseName(fileName))) {
      await this.trash(file);
      return;
    }

    await changeModFile(() => fsp.rm(file, { force: true }));
    await this.forget(fileName);
  }

  /** 모드 파일을 휴지통으로 보낸다. */
  async remove(fileName) {
    await this.assertNotBuiltin(this.resolve(fileName));

    if (performanceOf((await this.readIndex()).files[baseName(fileName)])) {
      throw new LauncherError('PERFORMANCE_MOD', '성능 모드는 삭제할 수 없습니다. 쓰지 않으려면 꺼 두세요.');
    }

    await this.moveToTrash(fileName);
  }

  /** mods 폴더의 파일을 휴지통으로 보내고 출처 기록을 지운다. 보내지 못하면(휴지통이 없는 드라이브 등) 파일과 기록을 그대로 두고 던진다. */
  async moveToTrash(fileName) {
    await this.trashFile(fileName);
    await this.forget(fileName);
  }

  async trashFile(fileName) {
    await withoutPaths('MOD_TRASH_FAILED', `"${fileName}" 파일을 휴지통으로 보내지 못했습니다. 파일은 그대로 있습니다.`, () => this.trash(path.join(this.modsDir, fileName)));
  }

  /** 기본 모드면 던진다. allowCafeteria 면 Cafeteria 모드는 지나간다 (켜고 끄기만 그렇게 부른다). */
  async assertNotBuiltin(file, { allowCafeteria = false } = {}) {
    if (!(await exists(file))) {
      throw new LauncherError('MOD_NOT_FOUND', '모드 파일을 찾을 수 없습니다. 목록을 새로 고쳐 주세요.');
    }

    const modId = await this.modIdOf(file);

    if (BUILTIN_MOD_IDS.includes(modId) && !(allowCafeteria && modId === CAFETERIA_MOD_ID)) {
      throw new LauncherError('BUILTIN_MOD', '카페테리아 기본 모드는 끄거나 삭제할 수 없습니다.');
    }
  }
}

/** mods 폴더의 파일을 바꾸는 일을 한다. 다른 프로그램(대개 켜져 있는 게임)이 쓰고 있는 파일이면 그렇게 알리고, 오류에 PC 의 경로를 남기지 않는다. */
function changeModFile(task) {
  return withoutPaths('MOD_CHANGE_FAILED', '모드 파일을 바꾸지 못했습니다. 디스크에 빈 자리가 있는지 확인하고 다시 시도해 주세요.', async () => {
    try {
      return await task();
    } catch (error) {
      throw IN_USE_CODES.includes(error.code)
        ? new LauncherError('FILE_IN_USE', '다른 프로그램이 이 모드 파일을 쓰고 있습니다. 게임을 끈 뒤에 다시 시도해 주세요.', { cause: error.code })
        : error;
    }
  });
}

function sha1OfFile(file) {
  return new Promise((resolve, reject) => {
    const hash = crypto.createHash('sha1');
    fs.createReadStream(file)
      .on('data', (chunk) => hash.update(chunk))
      .on('error', reject)
      .on('end', () => resolve(hash.digest('hex')));
  });
}

/** "이름.jar.disabled" → "이름.jar" */
function baseName(fileName) {
  return isEnabledName(fileName) ? fileName : fileName.slice(0, -'.disabled'.length);
}

/**
 * 출처 기록이 런처가 넣은 성능 모드(performance-mods.js)의 것이면 그 정보. 사용자가 직접 넣은 같은 모드는 아니다.
 *
 * @returns {{modId: string, does: string, clash: string | null, needs: string | null} | null} does: 하는 일. 런처가 꺼 둔 것이면 그 까닭이
 *   clash: 함께 켤 수 없는 모드의 이름, needs: 있어야 하는데 켜져 있지 않은 성능 모드의 이름. 목록은 requiredBy(아래)도 준다.
 *   까닭을 적고 끄기 전에 런처가 꺼졌을 수 있으므로, 켜져 있는(enabled) 것의 까닭은 주지 않는다
 */
function performanceOf(info, enabled = false) {
  return info && info.source === 'performance' && Object.hasOwn(PERFORMANCE_MODS, info.modId)
    ? { modId: info.modId, does: PERFORMANCE_MODS[info.modId].does, clash: (!enabled && info.clash) || null, needs: (!enabled && info.needs) || null }
    : null;
}

/**
 * 켜 둔 다른 모드 가운데 이 성능 모드가 꼭 있어야 하는(depends) 것의 이름. 끄면 Fabric 이 게임을 켜 주지 않는다. 없으면 null.
 * 다른 성능 모드에만 필요하면(Sodium 이 Indium 에) 그 모드가 남에게 필요할 때만 친다.
 *
 * @param {object} mod list() 의 한 줄
 * @param {Map<object, import('./mod-metadata').Metadata>} metadatas list() 의 줄마다 jar 에서 읽은 정보
 */
function requiredBy(mod, metadatas) {
  const names = namesOf(metadatas.get(mod));
  // 본 모드를 빼고 되묻는다. 자기 자신이나 서로를 적은 모드가 있어도 끝난다.
  const others = new Map([...metadatas].filter(([other]) => other !== mod));

  for (const [other, { depends = {} }] of others) {
    if (other.enabled && names.some((id) => Object.hasOwn(depends, id))) {
      const name = other.performance ? requiredBy(other, others) : other.name;

      if (name) {
        return name;
      }
    }
  }

  return null;
}

/** 켜진 모드의 파일 이름인지 (꺼 둔 모드는 "이름.jar.disabled"). */
function isEnabledName(fileName) {
  return !fileName.toLowerCase().endsWith(DISABLED_SUFFIX);
}

module.exports = { ModManager, baseName, performanceOf, sha1OfFile };
