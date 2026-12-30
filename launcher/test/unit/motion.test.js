'use strict';

// 런처의 움직임 규칙 (docs/superpowers/specs/2026-12-18-launcher-tidy-design.md 의 "애니메이션").
// transform·opacity·색만 움직이고 자리·크기는 움직이지 않는다 (지금 있는 진행 막대의 폭만 예외).
// 길이는 두 변수(--motion-in, --motion-out)로만 적고(움직이지 않는 0 은 된다), 두 변수는 200ms 이하이며, 움직임을 끈 사람(prefers-reduced-motion: reduce)에게는 둘 다 0ms 다.
// 하나만 예외다: 시간이 지난 알림이 서서히 흐려지는 것(--motion-fade, 1초 이하). 누른 것에 대한 대답이 아니라서 기다리게 하지 않는다.

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { test } = require('node:test');

const STYLES = path.join(__dirname, '..', '..', 'src', 'renderer', 'styles.css');
const REDUCED = '@media (prefers-reduced-motion: reduce)';

// 자리·크기 속성. all(속성을 적지 않은 transition 도 all 이다)은 이것들까지 움직인다.
const LAYOUT = /^(?:width|height|(?:min|max)-(?:width|height)|top|left|right|bottom|inset(?:-[a-z-]+)?|margin(?:-[a-z-]+)?|padding(?:-[a-z-]+)?|all)$/;
const ALLOWED = [{ selector: '.progress-fill', property: 'width' }];
const MOTION_VARIABLES = ['var(--motion-in)', 'var(--motion-out)'];
const LONGEST_MS = 200;
const SLOW_FADE = { selector: '.toast.leaving.expired', time: 'var(--motion-fade)' };
const LONGEST_FADE_MS = 1000;

const TIME = /^(?:\d+\.?\d*|\.\d+)(?:ms|s)$/;
const EASING = /^(?:ease|ease-in|ease-out|ease-in-out|linear|step-start|step-end|(?:cubic-bezier|steps|linear)\(.*\))$/;

/** 주석을 뺀 CSS 의 블록마다 { at: 바깥 블록의 머리들, selector, declarations: [{ property, value }] }. @keyframes 의 단계(from 등)도 블록 하나다. */
function parseCss(source) {
  const text = source.replace(/\/\*[\s\S]*?\*\//g, '');
  const blocks = [];
  const open = [];
  let buffer = '';

  const declare = () => {
    const piece = buffer.trim();
    const colon = piece.indexOf(':');
    buffer = '';

    if (open.length > 0 && colon > 0) {
      open[open.length - 1].declarations.push({ property: piece.slice(0, colon).trim(), value: piece.slice(colon + 1).trim() });
    }
  };

  for (let i = 0; i < text.length; i += 1) {
    const c = text[i];

    if (c === '"' || c === '\'') {
      const end = text.indexOf(c, i + 1);

      // 없으면 indexOf 가 -1 이라 처음부터 다시 읽게 되어 끝나지 않는다.
      if (end === -1) {
        throw new Error(`닫는 따옴표(${c})가 없습니다: ${text.slice(i, i + 40)}`);
      }

      buffer += text.slice(i, end + 1);
      i = end;
    } else if (c === '{') {
      open.push({ prelude: buffer.trim().replace(/\s+/g, ' '), declarations: [] });
      buffer = '';
    } else if (c === ';') {
      declare();
    } else if (c === '}') {
      declare();
      const block = open.pop();
      blocks.push({ at: open.map((outer) => outer.prelude), selector: block.prelude, declarations: block.declarations });
    } else {
      buffer += c;
    }
  }

  return blocks;
}

/** 괄호 밖의 구분자로 나눈다 (cubic-bezier(…) 와 var(…) 는 한 덩어리). */
function splitOutside(value, separator) {
  const parts = [''];
  let depth = 0;

  for (const c of value) {
    depth += c === '(' ? 1 : c === ')' ? -1 : 0;

    if (depth === 0 && separator.test(c)) {
      parts.push('');
    } else {
      parts[parts.length - 1] += c;
    }
  }

  return parts.map((part) => part.trim()).filter(Boolean);
}

const isTime = (token) => TIME.test(token) || token.startsWith('var(');
const milliseconds = (time) => parseFloat(time) * (time.endsWith('ms') ? 1 : 1000);

/** transition·animation 의 값 하나에서 { 움직이는 속성들, 길이들 }. */
function motionOf(property, value) {
  const items = splitOutside(value, /,/).map((item) => splitOutside(item, /\s/));

  if (property === 'transition-property') {
    return { properties: items.flat(), times: [] };
  }

  if (property === 'transition-duration' || property === 'animation-duration') {
    return { properties: [], times: items.flat() };
  }

  const times = items.flatMap((tokens) => tokens.filter(isTime));

  if (property === 'animation') {
    return { properties: [], times };
  }

  // transition: 속성을 적지 않으면 all 이다. none 은 아무것도 움직이지 않는다.
  const properties = items
    .map((tokens) => tokens.find((token) => !isTime(token) && !EASING.test(token) && token !== 'allow-discrete' && token !== 'normal') || 'all')
    .filter((name) => name !== 'none');
  return { properties, times };
}

/** styles.css 에서 규칙을 어긴 곳을 '선택자: 까닭' 으로 모은다. */
function motionProblems(source) {
  const problems = [];

  for (const block of parseCss(source)) {
    const keyframes = block.at.find((at) => at.startsWith('@keyframes'));
    const where = keyframes ? `${keyframes} ${block.selector}` : block.selector;

    for (const { property, value } of block.declarations) {
      if (keyframes) {
        if (LAYOUT.test(property)) problems.push(`${where}: 자리·크기 속성 ${property}`);
        continue;
      }

      if (!/^(?:transition(?:-property|-duration)?|animation(?:-duration)?)$/.test(property)) {
        continue;
      }

      const { properties, times } = motionOf(property, value);

      for (const name of properties) {
        const allowed = ALLOWED.some((rule) => rule.selector === block.selector && rule.property === name);

        if (LAYOUT.test(name) && !allowed) problems.push(`${where}: 자리·크기 속성 ${name}`);
      }

      // 길이는 두 변수로만 적는다. 숫자로 적은 길이는 움직이지 않는 0 만 된다.
      for (const time of times) {
        const slowFade = block.selector === SLOW_FADE.selector && time === SLOW_FADE.time;

        if (time.startsWith('var(') ? !MOTION_VARIABLES.includes(time) && !slowFade : milliseconds(time) !== 0) {
          problems.push(`${where}: 길이 ${time}`);
        }
      }
    }
  }

  return problems;
}

/** :root 의 움직임 변수들. at 이 없는 :root 와 움직임을 끈 사람의 :root 를 따로 준다. */
function motionVariables(source) {
  const variables = (at) =>
    Object.fromEntries(
      parseCss(source)
        .filter((block) => block.selector === ':root' && block.at.join() === at)
        .flatMap((block) => block.declarations)
        .filter(({ property }) => property.startsWith('--motion-'))
        .map(({ property, value }) => [property, value]),
    );

  return { normal: variables(''), reduced: variables(REDUCED) };
}

test('검사는 자리·크기를 움직이는 것과, 두 변수가 아닌 길이(움직이지 않는 0 은 된다)를 찾는다', () => {
  const source = `
    /* .commented { transition: width 1s; } */
    .a { transition: opacity var(--motion-in) ease-out, height 0.1s; }
    .b { transition-property: margin-left, transform; transition-duration: 0.25s; }
    .c { animation: grow 300ms ease-out; content: "a;b{c}"; }
    @keyframes grow { from { top: 4px; opacity: 0; } to { transform: scale(1); } }
    .progress-fill { transition: width 0.15s ease-out; }
    .d { transition: 0.1s; }
    .e { transition: transform var(--other) ease; }
    .f { transition: opacity 120ms cubic-bezier(0.2, 0, 0, 1), display var(--motion-out) allow-discrete; }
    .g:hover { transition: none; animation: none; }
    @media (prefers-reduced-motion: reduce) { .h { animation: none; } .i { transition: padding 0.1s; } }
    .j { animation-duration: 0.2s; }
    .k { transition: transform 150ms ease-out; }
    .m { transition: opacity 0s; animation-duration: 0ms; }
    .n { transition: opacity var(--motion-fade); }
    .toast.leaving.expired { transition-duration: var(--motion-fade); }
  `;

  // 200ms 이하여도 숫자로 적은 길이는 규칙 밖이다 (값은 두 변수에만 둔다). 0 은 움직이지 않으므로 된다 (.m).
  assert.deepEqual(motionProblems(source), [
    '.a: 자리·크기 속성 height',
    '.a: 길이 0.1s',
    '.b: 자리·크기 속성 margin-left',
    '.b: 길이 0.25s',
    '.c: 길이 300ms',
    '@keyframes grow from: 자리·크기 속성 top',
    '.progress-fill: 길이 0.15s',
    '.d: 자리·크기 속성 all',
    '.d: 길이 0.1s',
    '.e: 길이 var(--other)',
    '.f: 길이 120ms',
    '.i: 자리·크기 속성 padding',
    '.i: 길이 0.1s',
    '.j: 길이 0.2s',
    '.k: 길이 150ms',
    '.n: 길이 var(--motion-fade)',
  ]);
  assert.deepEqual(motionVariables(':root { --motion-in: 160ms; --bg: #000; } @media (prefers-reduced-motion: reduce) { :root { --motion-in: 0ms; } }'), {
    normal: { '--motion-in': '160ms' },
    reduced: { '--motion-in': '0ms' },
  });
});

test('닫는 따옴표가 없는 CSS 는 멈추지 않고 오류를 낸다', () => {
  assert.throws(() => motionProblems('.a { content: "a; transition: width 1s; }'), /닫는 따옴표/);
  assert.throws(() => motionProblems(".a { content: 'a; }"), /닫는 따옴표/);
});

test('styles.css 는 자리·크기를 움직이지 않고, 움직임 길이는 두 변수로만 적는다', () => {
  const problems = motionProblems(fs.readFileSync(STYLES, 'utf8'));
  assert.deepEqual(problems, [], `움직임 규칙을 어긴 곳이 ${problems.length}곳 있습니다:\n${problems.join('\n')}`);
});

test('움직임 길이는 :root 의 --motion-in·--motion-out 이고, 움직임을 끈 사람에게는 (--motion-fade 까지) 0ms 다', () => {
  const { normal, reduced } = motionVariables(fs.readFileSync(STYLES, 'utf8'));

  for (const [name, longest] of [['--motion-in', LONGEST_MS], ['--motion-out', LONGEST_MS], ['--motion-fade', LONGEST_FADE_MS]]) {
    assert.match(normal[name] || '', TIME, `:root 에 ${name} 가 없습니다`);
    const length = milliseconds(normal[name]);
    assert.ok(length > 0 && length <= longest, `${name}: ${normal[name]}`);
    assert.match(reduced[name] || '', /^0m?s$/, `움직임을 끈 사람의 ${name} 가 0ms 가 아닙니다`);
  }
});
