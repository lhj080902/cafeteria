'use strict';

const assert = require('node:assert/strict');
const { test } = require('node:test');
const { loadPatchNotes, validatePatchNotes } = require('../../src/main/patch-notes');

test('패치노트의 모든 항목이 형식에 맞는다', () => {
  const notes = loadPatchNotes();
  assert.ok(notes.length >= 1);

  for (const note of notes) {
    assert.match(note.version, /^\d+\.\d+\.\d+$/);
    assert.match(note.date, /^\d{4}-\d{2}-\d{2}$/);
    assert.ok(Array.isArray(note.sections) && note.sections.length > 0);

    for (const section of note.sections) {
      assert.ok(typeof section.title === 'string' && section.title.trim());
      assert.ok(Array.isArray(section.items) && section.items.length > 0);

      for (const item of section.items) {
        assert.ok(typeof item.text === 'string' && item.text.trim());
        assert.ok(item.important === undefined || item.important === true);
      }
    }
  }
});

test('패치노트는 버전 내림차순이고 맨 위가 지금 버전이다', () => {
  const notes = loadPatchNotes();
  const key = (version) => version.split('.').map(Number);

  for (let i = 1; i < notes.length; i += 1) {
    const [a, b] = [key(notes[i - 1].version), key(notes[i].version)];
    const newer = a[0] - b[0] || a[1] - b[1] || a[2] - b[2];
    assert.ok(newer > 0, `${notes[i - 1].version} 다음에 ${notes[i].version}`);
  }

  assert.equal(notes[0].version, require('../../package.json').version);
});

test('형식이 틀린 패치노트는 거절한다', () => {
  const good = { version: '1.0.0', date: '2026-01-01', sections: [{ title: 'a', items: [{ text: 'b' }] }] };
  assert.doesNotThrow(() => validatePatchNotes([good]));
  assert.throws(() => validatePatchNotes([{ ...good, version: '1.0' }]));
  assert.throws(() => validatePatchNotes([{ ...good, date: '2026/01/01' }]));
  assert.throws(() => validatePatchNotes([{ ...good, sections: [{ title: ' ', items: [{ text: 'b' }] }] }]));
  assert.throws(() => validatePatchNotes([{ ...good, sections: [{ title: 'a', items: [{ text: 'b', important: false }] }] }]));
  assert.throws(() => validatePatchNotes([good, { ...good, version: '1.0.1' }]));
});
