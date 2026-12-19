"""테스트용 빈 모드 jar 를 만든다.

fabric.mod.json 하나만 들어 있어서 아무 일도 하지 않는다. "이 id 의 모드가 설치돼 있다"는 상황만 필요한 검사에 쓴다
(예: id 가 fastpack 인 모드가 함께 있으면 내장 FastPack 이 잠기는지).

사용법:
    python3 shared/tools/stub_mod.py <모드 id> <출력 jar>
"""
import json
import sys
import zipfile


def build_stub(mod_id: str, path: str) -> None:
    metadata = {
        "schemaVersion": 1,
        "id": mod_id,
        "version": "0.0.0",
        "name": f"{mod_id} (테스트용 빈 모드)",
        "environment": "client",
    }

    with zipfile.ZipFile(path, "w", zipfile.ZIP_DEFLATED) as jar:
        jar.writestr("fabric.mod.json", json.dumps(metadata, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)

    build_stub(sys.argv[1], sys.argv[2])
