'use strict';

const fsp = require('node:fs/promises');
const path = require('node:path');
const { exists, writeFileAtomic } = require('./fs-util');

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
 * source 에서 pick 이 true 인 키를 target 으로 합친다. 받는 쪽 줄 순서를 지키고,
 * 받는 쪽에만 있는 줄은 남기며, 받는 쪽에 없는 고른 키는 끝에 더한다. version 은 둘 중 작은 숫자.
 */
function mergeOptions(target, source, pick) {
  const sourceValues = lastValues(source);
  const chosen = (key) => key !== 'version' && sourceValues.has(key) && pick(key);
  const result = [];
  const seen = new Set();

  if (target) {
    for (const line of target.lines) {
      if (line.key === 'version' && sourceValues.has('version')) {
        const a = Number(line.value);
        const b = Number(sourceValues.get('version'));
        result.push(Number.isFinite(b) && Number.isFinite(a) && b < a ? makeLine(`version:${sourceValues.get('version')}`) : line);
      } else if (line.key !== null && chosen(line.key)) {
        result.push(makeLine(`${line.key}:${sourceValues.get(line.key)}`));
      } else {
        result.push(line);
      }
      if (line.key !== null) seen.add(line.key);
    }
  }

  for (const line of source.lines) {
    if (line.key === null || seen.has(line.key)) continue;
    if (line.key === 'version') {
      if (!target) {
        result.push(makeLine(`version:${sourceValues.get('version')}`));
        seen.add('version');
      }
    } else if (chosen(line.key)) {
      result.push(makeLine(`${line.key}:${sourceValues.get(line.key)}`));
      seen.add(line.key);
    }
  }

  return target
    ? { eol: target.eol, lines: result, bom: target.bom, finalNewline: target.finalNewline }
    : { eol: source.eol, lines: result, bom: false, finalNewline: true };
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

module.exports = { parseOptions, serializeOptions, mergeOptions, isKeyLine, isOptionLine, KEEP_FILE, keepBeforeVanilla, restoreBeforeFabric };
