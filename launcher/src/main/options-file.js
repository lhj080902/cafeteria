'use strict';

const fsp = require('node:fs/promises');
const path = require('node:path');
const { exists, writeFileAtomic } = require('./fs-util');
const { toTargetFormat, upgradeTarget } = require('./options-upgrade');

/** 바닐라는 모르는 키(모드 조작키)를 options.txt 에서 지우므로, 바닐라로 실행하기 전에 key_ 줄을 따로 보관한다. */
const KEEP_FILE = 'cafeteria-options-keep.txt';
const BOM = '\uFEFF';

const isKeyLine = (key) => typeof key === 'string' && key.startsWith('key_');
const isOptionLine = (key) =>
  typeof key === 'string' &&
  !key.startsWith('key_') &&
  key !== 'version' &&
  key !== 'resourcePacks' &&
  key !== 'incompatibleResourcePacks';

function makeLine(raw) {
  const colon = raw.indexOf(':');
  if (colon < 0) return { key: null, value: raw, raw };
  return { key: raw.slice(0, colon), value: raw.slice(colon + 1), raw };
}

/** 줄 끝(CRLF/LF)과 BOM, 마지막 줄바꿈 유무를 기억해서 serializeOptions 가 원문 그대로 되돌릴 수 있게 한다. */
function parseOptions(text) {
  const bom = text.startsWith(BOM);
  const body = bom ? text.slice(1) : text;
  const firstBreak = body.indexOf('\n');
  const eol = firstBreak > 0 && body[firstBreak - 1] === '\r' ? '\r\n' : '\n';

  let finalNewline = false;
  let segments = [];
  if (body !== '') {
    segments = body.split('\n');
    if (segments[segments.length - 1] === '') {
      segments.pop();
      finalNewline = true;
    }
  }

  const lines = segments.map((s) => makeLine(s.endsWith('\r') ? s.slice(0, -1) : s));
  return { eol, lines, bom, finalNewline };
}

function serializeOptions(parsed) {
  const body = parsed.lines.map((l) => l.raw).join(parsed.eol) + (parsed.finalNewline ? parsed.eol : '');
  return (parsed.bom ? BOM : '') + body;
}

/** 같은 키가 여러 번 있으면 마지막 줄이 이긴다. */
function lastValues(parsed) {
  const map = new Map();
  for (const line of parsed.lines) {
    if (line.key !== null) map.set(line.key, line.value);
  }
  return map;
}

/**
 * sourceText 에서 pick 이 true 인 키를 targetText 로 합친다 (두 프로필의 Minecraft 버전이 달라도 된다).
 * 받는 쪽 줄 순서를 지키고, 받는 쪽에만 있는 줄은 남기며, 받는 쪽에 없는 고른 키는 끝에 더한다.
 * 합친 파일은 받는 게임의 형식이다 (options-upgrade.js): 가져오는 줄을 그 형식으로 바꾸고, 받는 쪽 파일이 옛 버전이면 받는 쪽 줄도
 * 그 게임이 읽을 때처럼 먼저 올린다 (이름이 바뀐 줄과 새로 생긴 줄은 끝에 더한다). version 은 받는 게임의 데이터 버전으로 적는다
 * (받는 쪽 version 줄이 없으면 맨 위에 더한다. 받는 쪽 파일이 받는 게임보다 새 버전이면 그 version 을 둔다).
 * 받는 버전에 없는 키의 줄은 가져오지 않고 받는 쪽 줄을 둔다.
 * @param {string | null} targetText 받는 쪽 options.txt (없으면 null: 받는 게임의 version 과 고른 줄로 만든다)
 * @param {string} sourceText 보내는 쪽 options.txt
 * @param {(key: string) => boolean} pick
 * @param {{ sourceMinecraft: string | null, targetMinecraft: string }} versions sourceMinecraft 는 모르면 null
 * @returns {{ text: string, skippedKeys: string[] }} skippedKeys 는 옮기지 않은 조작키의 이름 (key_ 를 뗀 것)
 */
function mergeOptionsAcross(targetText, sourceText, pick, { sourceMinecraft, targetMinecraft }) {
  const source = parseOptions(sourceText);
  const target = targetText === null ? null : parseOptions(targetText);
  const sourceValues = lastValues(source);
  const chosen = new Map([...sourceValues].filter(([key]) => key !== 'version' && pick(key)));
  const { lines: imported, skipped } = toTargetFormat(chosen, { sourceVersion: sourceValues.get('version'), sourceMinecraft, targetMinecraft });
  const targetValues = target ? lastValues(target) : new Map();
  const own = upgradeTarget(targetValues, targetMinecraft);

  const result = [];
  const seen = new Set();
  if (!targetValues.has('version')) result.push(makeLine(`version:${own.version}`));
  for (const line of target ? target.lines : []) {
    if (line.key === 'version') {
      result.push(line.value === own.version ? line : makeLine(`version:${own.version}`));
    } else if (line.key === null) {
      result.push(line);
    } else if (own.lines.has(line.key)) {
      if (imported.has(line.key)) result.push(makeLine(`${line.key}:${imported.get(line.key)}`));
      else if (own.lines.get(line.key) !== targetValues.get(line.key)) result.push(makeLine(`${line.key}:${own.lines.get(line.key)}`));
      else result.push(line);
      seen.add(line.key);
    }
    // 그 밖의 줄은 받는 쪽 줄을 올릴 때 이름이 바뀌거나 빠진 줄이다 (새 이름의 줄은 아래에서 끝에 더한다)
  }
  for (const [key, value] of [...own.lines, ...imported]) {
    if (!seen.has(key)) {
      result.push(makeLine(`${key}:${imported.has(key) ? imported.get(key) : value}`));
      seen.add(key);
    }
  }

  const merged = target
    ? { eol: target.eol, lines: result, bom: target.bom, finalNewline: target.finalNewline }
    : { eol: source.eol, lines: result, bom: false, finalNewline: true };
  return { text: serializeOptions(merged), skippedKeys: skipped.map((key) => key.slice('key_'.length)) };
}

/** 바닐라로 실행하기 전에 key_ 줄을 보관한다. 이미 보관본이 있으면(바닐라로 두 번 실행해 이미 지워졌을 수 있다) 덮어쓰지 않는다. 만들었으면 true. */
async function keepBeforeVanilla(profileDir) {
  const keep = path.join(profileDir, KEEP_FILE);
  const options = path.join(profileDir, 'options.txt');
  if ((await exists(keep)) || !(await exists(options))) return false;

  const parsed = parseOptions(await fsp.readFile(options, 'utf8'));
  const keyLines = parsed.lines.filter((l) => isKeyLine(l.key));
  if (keyLines.length === 0) return false;

  await writeFileAtomic(keep, serializeOptions({ eol: parsed.eol, lines: keyLines, bom: false, finalNewline: true }));
  return true;
}

/** Fabric 로 실행하기 전에 보관본에서 지금 options.txt 에 없는 키만 되살리고 보관본을 지운다. 되살린 줄 수를 돌려준다. */
async function restoreBeforeFabric(profileDir) {
  const keep = path.join(profileDir, KEEP_FILE);
  const options = path.join(profileDir, 'options.txt');
  if (!(await exists(keep))) return 0;

  const kept = parseOptions(await fsp.readFile(keep, 'utf8'));
  const current = (await exists(options)) ? parseOptions(await fsp.readFile(options, 'utf8')) : null;
  const have = new Set(current ? current.lines.map((l) => l.key).filter((k) => k !== null) : []);

  const missing = [];
  for (const line of kept.lines) {
    if (isKeyLine(line.key) && !have.has(line.key)) {
      missing.push(line);
      have.add(line.key);
    }
  }

  if (missing.length > 0) {
    const base = current || { eol: kept.eol, lines: [], bom: false, finalNewline: true };
    const lines = [...base.lines, ...missing];
    await writeFileAtomic(options, serializeOptions({ ...base, lines, finalNewline: true }));
  }

  await fsp.rm(keep, { force: true });
  return missing.length;
}

module.exports = { parseOptions, serializeOptions, mergeOptionsAcross, isKeyLine, isOptionLine, KEEP_FILE, keepBeforeVanilla, restoreBeforeFabric };
