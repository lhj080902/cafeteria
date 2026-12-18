#!/usr/bin/env python3
"""두 jar 의 항목 이름과 내용을 견준다 (공통 코드 옮기기가 jar 를 바꾸지 않았는지 보는 도구).

사용: python tools/compare_jars.py <옛 jar> <새 jar> [--allow <항목>]...

- .json 항목은 풀어서 값으로 견준다 (글자 차례나 들여쓰기가 달라도 값이 같으면 같다).
- 다른 항목이 없거나 모두 --allow 에 있으면 "같음: 항목 N개" 를 찍고 0, 아니면 다른 항목을 한 줄씩 찍고 1.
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
            return json.loads(a.decode("utf-8")) == json.loads(b.decode("utf-8"))
        except ValueError:
            return False
    return False


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("old")
    parser.add_argument("new")
    parser.add_argument("--allow", action="append", default=[])
    args = parser.parse_args()

    old = read_entries(args.old)
    new = read_entries(args.new)
    allowed = set(args.allow)
    lines = []
    for name in sorted(set(old) | set(new)):
        if name in allowed:
            continue
        if name not in new:
            lines.append("옛 jar 에만: " + name)
        elif name not in old:
            lines.append("새 jar 에만: " + name)
        elif not same(name, old[name], new[name]):
            lines.append("내용 다름: " + name)
    if lines:
        print("\n".join(lines))
        return 1
    print("같음: 항목 %d개" % len(set(old) | set(new)))
    return 0


if __name__ == "__main__":
    sys.exit(main())
