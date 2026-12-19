#!/usr/bin/env python3
"""두 jar 의 항목 이름과 내용을 견준다 (공통 코드 옮기기가 jar 를 바꾸지 않았는지 보는 도구).

사용: python tools/compare_jars.py <옛 jar> <새 jar> [--allow <항목>]...

- .json 항목은 풀어서 값으로 견준다 (글자 차례나 들여쓰기가 달라도 값이 같으면 같다).
- 다른 항목이 없거나 모두 --allow 에 있으면 "같음: 항목 N개" 를 찍고 0, 아니면 다른 항목을 한 줄씩 찍고 1.
- --allow 는 내용이 다른 항목만 봐준다 (한쪽에만 있는 항목은 --allow 에 있어도 다른 것이다).
- 읽을 수 없는 jar 는 한 줄을 찍고 2.
"""
import argparse
import json
import sys
import zipfile


def read_entries(path):
    entries = {}
    with zipfile.ZipFile(path) as z:
        for info in z.infolist():
            if info.is_dir():
                continue
            entries[info.filename] = z.read(info)
    return entries


def same(name, a, b):
    if a == b:
        return True
    if name.endswith(".json"):
        try:
            # 형식을 구분하되(true 와 1 은 다르다) 키 차례는 무시하도록 정규화한 글로 견준다
            return (json.dumps(json.loads(a.decode("utf-8")), sort_keys=True)
                    == json.dumps(json.loads(b.decode("utf-8")), sort_keys=True))
        except ValueError:
            return False
    return False


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("old")
    parser.add_argument("new")
    parser.add_argument("--allow", action="append", default=[])
    args = parser.parse_args()

    # 깨진 jar 는 zipfile 이 망가진 자리에 따라 여러 예외로 알린다 (BadZipFile, OSError, zlib.error, 이름의 UnicodeDecodeError,
    # 모르는 압축 방식의 NotImplementedError, 암호화 표시의 RuntimeError, lzma.LZMAError 등). 이 try 에는 jar 읽기만 있어서 무엇이 나든 읽을 수 없는 jar 다.
    try:
        old = read_entries(args.old)
    except Exception:
        print("읽을 수 없는 jar: " + args.old)
        return 2
    try:
        new = read_entries(args.new)
    except Exception:
        print("읽을 수 없는 jar: " + args.new)
        return 2
    allowed = set(args.allow)
    lines = []
    for name in sorted(set(old) | set(new)):
        if name not in new:
            lines.append("옛 jar 에만: " + name)
        elif name not in old:
            lines.append("새 jar 에만: " + name)
        elif name not in allowed and not same(name, old[name], new[name]):
            lines.append("내용 다름: " + name)
    if lines:
        print("\n".join(lines))
        return 1
    print("같음: 항목 %d개" % len(set(old) | set(new)))
    return 0


if __name__ == "__main__":
    sys.exit(main())
