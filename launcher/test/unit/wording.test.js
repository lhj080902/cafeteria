'use strict';

// 쓰지 않기로 한 말이 화면 글에 다시 들어오면 실패한다 (docs/superpowers/specs/2026-12-18-launcher-tidy-design.md 의 "규칙" 1).
// index.html 은 주석을 뺀 글과 속성을, renderer·main 의 .js 는 주석과 log.·console. 줄을 뺀 문자열을 본다.

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { test } = require('node:test');

const SRC = path.join(__dirname, '..', '..', 'src');

const OLD_WORDS = [
  /모드 묶음|묶음 이름/,
  /고르|골라|고른|고름/,
  /지우기|지울까요|지웠습니다|지워짐|지우지 (못|않)/,
  /목록에서 (빼|뺄|뺐)/,
  /보이는 모드/,
  /(보내는|보낼|받는) 프로필|대상 프로필/,
  /(?<!붙여)넣/,
  /사용 중|정식판 대기/,
];

const LOG_LINE = /\b(?:log|console)\./;
const REGEX_KEYWORDS = new Set(['return', 'typeof', 'case', 'do', 'else', 'in', 'of', 'new', 'delete', 'void', 'throw', 'instanceof', 'yield', 'await']);

/** JS 소스의 문자열과 템플릿의 글 부분을 { line, text } 로 꺼낸다. 주석과 정규식은 건너뛴다. */
function jsStrings(source) {
  const found = [];
  const braces = []; // 열려 있는 `${` 마다 그 안에서 연 중괄호 수
  let line = 1;
  let last = ''; // 공백·주석이 아닌 마지막 글자. `/` 가 정규식인지 나눗셈인지 가른다.
  let i = 0;

  const skip = (end) => {
    for (; i < end; i += 1) {
      if (source[i] === '\n') line += 1;
    }
  };

  // 여는 ` 나 `${` 의 } 바로 뒤에서 다음 `${` 나 닫는 ` 까지 읽는다.
  const readTemplate = () => {
    const start = line;
    let text = '';

    while (i < source.length) {
      const c = source[i];

      if (c === '`' || (c === '$' && source[i + 1] === '{')) {
        found.push({ line: start, text });

        if (c === '`') {
          i += 1;
          last = '`';
        } else {
          i += 2;
          braces.push(0);
          last = '{';
        }

        return;
      }

      const length = c === '\\' ? 2 : 1;
      text += source.slice(i, i + length);
      skip(i + length);
    }
  };

  while (i < source.length) {
    const c = source[i];
    const next = source[i + 1];

    if (/\s/.test(c)) {
      skip(i + 1);
    } else if (c === '/' && next === '/') {
      const end = source.indexOf('\n', i);
      skip(end < 0 ? source.length : end);
    } else if (c === '/' && next === '*') {
      const end = source.indexOf('*/', i + 2);
      skip(end < 0 ? source.length : end + 2);
    } else if (c === '\'' || c === '"') {
      const start = line;
      let end = i + 1;

      while (end < source.length && source[end] !== c && source[end] !== '\n') {
        end += source[end] === '\\' ? 2 : 1;
      }

      found.push({ line: start, text: source.slice(i + 1, end) });
      skip(end + 1);
      last = c;
    } else if (c === '`') {
      i += 1;
      readTemplate();
    } else if (c === '/' && regexCanStart(source, i, last)) {
      let end = i + 1;
      let inClass = false;

      while (end < source.length && source[end] !== '\n' && (source[end] !== '/' || inClass)) {
        if (source[end] === '[') inClass = true;
        if (source[end] === ']') inClass = false;
        end += source[end] === '\\' ? 2 : 1;
      }

      i = end + 1;
      while (/[a-z]/i.test(source[i] || '')) i += 1;
      last = '/';
    } else if (c === '}' && braces.length && braces[braces.length - 1] === 0) {
      braces.pop();
      i += 1;
      readTemplate();
    } else {
      if (c === '{' && braces.length) braces[braces.length - 1] += 1;
      if (c === '}' && braces.length) braces[braces.length - 1] -= 1;
      last = c;
      i += 1;
    }
  }

  return found;
}

function regexCanStart(source, i, last) {
  if (last === '' || '(,=:[!&|?{};+-*%<>~^'.includes(last)) return true;
  const word = /([A-Za-z_$][\w$]*)\s*$/.exec(source.slice(Math.max(0, i - 20), i));
  return Boolean(word) && REGEX_KEYWORDS.has(word[1]);
}

/** 화면 글에서 옛말이 든 곳을 `파일:줄: 글` 로 모은다. */
function oldWordsIn(file, source) {
  const hits = [];
  const check = (line, text) => {
    if (OLD_WORDS.some((word) => word.test(text))) hits.push(`${file}:${line}: ${text.trim()}`);
  };

  if (file.endsWith('.html')) {
    // 주석은 줄바꿈만 남겨서 줄 번호를 지킨다.
    const text = source.replace(/<!--[\s\S]*?-->/g, (comment) => comment.replace(/[^\n]/g, ''));
    text.split('\n').forEach((part, index) => check(index + 1, part));
    return hits;
  }

  const lines = source.split('\n');

  for (const { line, text } of jsStrings(source)) {
    text.split('\n').forEach((part, offset) => {
      if (!LOG_LINE.test(lines[line + offset - 1])) check(line + offset, part);
    });
  }

  return hits;
}

function sourceFiles(directory) {
  return fs.readdirSync(directory, { withFileTypes: true }).flatMap((entry) => {
    const file = path.join(directory, entry.name);
    if (entry.isDirectory()) return sourceFiles(file);
    return /\.(js|html)$/.test(entry.name) ? [file] : [];
  });
}

test('검사는 문자열의 옛말만 찾고 주석과 log·console 줄은 건너뛴다', () => {
  const source = [
    '// 지우기 /* 고르기 */',
    "const a = '모드 묶음', b = x / 2; /* 넣기",
    '   지우기 */ const c = `‘${name}’ 프로필을 지울까요?${`안쪽 ${1}`}끝 보이는 모드`;',
    "const d = /'고르기'/.test(e) ? '붙여넣기' : \"대상 프로필\";",
    "log.info('지우기'); console.error('지우지 못했습니다');",
    "dialog.show('목록에서 빼기');",
    'const f = `첫 줄',
    '고른 프로필`;',
  ].join('\n');

  assert.deepEqual(oldWordsIn('sample.js', source), [
    'sample.js:2: 모드 묶음',
    'sample.js:3: ’ 프로필을 지울까요?',
    'sample.js:3: 끝 보이는 모드',
    'sample.js:4: 대상 프로필',
    'sample.js:6: 목록에서 빼기',
    'sample.js:8: 고른 프로필',
  ]);

  assert.deepEqual(oldWordsIn('sample.html', '<!-- 고르기\n지우기 --><p title="사용 중">x</p>\n<b>붙여넣기</b>\n<b>넣기</b>'), [
    'sample.html:2: <p title="사용 중">x</p>',
    'sample.html:4: <b>넣기</b>',
  ]);
});

test('화면 글에 쓰지 않기로 한 말이 없다', () => {
  const hits = ['renderer', 'main'].flatMap((folder) => sourceFiles(path.join(SRC, folder))).flatMap((file) => {
    const name = path.relative(SRC, file).split(path.sep).join('/');
    return oldWordsIn(name, fs.readFileSync(file, 'utf8'));
  });

  assert.equal(hits.length, 0, `쓰지 않기로 한 말이 ${hits.length}곳에 있습니다:\n${hits.join('\n')}`);
});
