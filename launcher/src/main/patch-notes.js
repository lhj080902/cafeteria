'use strict';

const notes = require('./patch-notes.json');

const VERSION_PATTERN = /^\d+\.\d+\.\d+$/;
const DATE_PATTERN = /^\d{4}-\d{2}-\d{2}$/;

function isText(value) {
  return typeof value === 'string' && value.trim().length > 0;
}

function versionParts(version) {
  return version.split('.').map(Number);
}

/** 패치노트 형식을 검사한다. 틀린 곳이 있으면 어디인지 적어 던진다. 최신 버전이 앞에 있어야 한다. */
function validatePatchNotes(list) {
  if (!Array.isArray(list)) {
    throw new Error('패치노트는 배열이어야 합니다.');
  }

  list.forEach((note, index) => {
    const where = `패치노트 ${index + 1}번째`;

    if (!note || !VERSION_PATTERN.test(note.version)) {
      throw new Error(`${where}: 버전 형식이 x.y.z 가 아닙니다.`);
    }

    if (!DATE_PATTERN.test(note.date)) {
      throw new Error(`${where}: 날짜 형식이 YYYY-MM-DD 가 아닙니다.`);
    }

    if (!Array.isArray(note.sections) || note.sections.length === 0) {
      throw new Error(`${where}: 섹션이 없습니다.`);
    }

    for (const section of note.sections) {
      if (!section || !isText(section.title) || !Array.isArray(section.items) || section.items.length === 0) {
        throw new Error(`${where}: 섹션 제목이나 항목이 비어 있습니다.`);
      }

      for (const item of section.items) {
        if (!item || !isText(item.text) || (item.important !== undefined && item.important !== true)) {
          throw new Error(`${where}: 항목 글자가 비었거나 important 값이 true 가 아닙니다.`);
        }
      }
    }

    if (index > 0) {
      const [a, b] = [versionParts(list[index - 1].version), versionParts(note.version)];
      const newer = a[0] - b[0] || a[1] - b[1] || a[2] - b[2];

      if (newer <= 0) {
        throw new Error(`${where}: 버전이 내림차순이 아닙니다.`);
      }
    }
  });

  return list;
}

/** 번들한 패치노트 (최신이 [0]). */
function loadPatchNotes() {
  return validatePatchNotes(notes);
}

module.exports = { loadPatchNotes, validatePatchNotes };
