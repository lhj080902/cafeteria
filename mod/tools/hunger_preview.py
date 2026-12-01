"""Cafeteria 내장 리소스팩 "음식 배고픔 미리보기"를 만든다.

음식 아이템 이름 뒤에 그 음식이 채우는 배고픔만큼 바닐라 배고픔 아이콘(닭다리)을 붙인다 (빵: 닭다리 2개 반).
아이콘은 바닐라 텍스처(gui/sprites/hud/food_full.png, food_half.png)를 글꼴로 불러서 쓰므로 그림 파일은 넣지 않는다.

Minecraft 버전을 올리면 다시 돌린다:
    python tools/hunger_preview.py <Foods.java> <Items.java> <en_us.json> <ko_kr.json>
(Foods.java, Items.java 는 Loom 의 소스 jar, 언어 파일은 클라이언트 jar 와 에셋 폴더에서 꺼낸다.)
"""
import json
import os
import re
import sys

# 서버 리소스팩이 기본 글꼴의 사설 영역(U+E000~F8FF)을 칭호·아이콘에 많이 쓴다 (dose.kr 은 U+E2F0~). 겹치면 닉네임 옆 아이콘이
# 닭다리로 바뀌므로 거의 쓰이지 않는 보충 사설 영역 B 의 끝쪽을 쓴다.
FULL = '\U0010EF01'
HALF = '\U0010EF02'
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'resourcepacks', 'hunger_preview')


def main(foods_java, items_java, en_us, ko_kr):
    foods = {name: int(value) for name, value in re.findall(
        r'public static final FoodProperties (\w+) = new FoodProperties\.Builder\(\)\s*\.nutrition\((\d+)\)',
        open(foods_java, encoding='utf-8').read())}
    # 수프·스튜는 stew(배고픔) 도우미로 만든다.
    foods.update({name: int(value) for name, value in re.findall(
        r'public static final FoodProperties (\w+) = stew\((\d+)\)', open(foods_java, encoding='utf-8').read())})
    items = re.findall(r'registerItem\(\s*"(\w+)"[^;]*?food\(Foods\.(\w+)', open(items_java, encoding='utf-8').read(), re.S)
    assert len(items) >= 40, items

    def icons(nutrition):
        return ' \u00a7f' + FULL * (nutrition // 2) + HALF * (nutrition % 2)

    for lang, source in (('en_us', en_us), ('ko_kr', ko_kr)):
        names = json.load(open(source, encoding='utf-8'))
        result = {}

        for item, food in items:
            key = 'item.minecraft.' + item
            result[key] = names[key] + icons(foods[food])

        path = os.path.join(OUT, 'assets', 'minecraft', 'lang', lang + '.json')
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, 'w', encoding='utf-8', newline='\n') as out:
            json.dump(result, out, ensure_ascii=False, indent='\t', sort_keys=True)
            out.write('\n')

    font = {'providers': [
        {'type': 'bitmap', 'file': 'minecraft:gui/sprites/hud/food_full.png', 'ascent': 8, 'height': 9, 'chars': [FULL]},
        {'type': 'bitmap', 'file': 'minecraft:gui/sprites/hud/food_half.png', 'ascent': 8, 'height': 9, 'chars': [HALF]},
    ]}
    path = os.path.join(OUT, 'assets', 'minecraft', 'font', 'default.json')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8', newline='\n') as out:
        json.dump(font, out, ensure_ascii=True, indent='\t')
        out.write('\n')

    with open(os.path.join(OUT, 'pack.mcmeta'), 'w', encoding='utf-8', newline='\n') as out:
        json.dump({'pack': {'pack_format': 46, 'description': 'Cafeteria: food hunger preview'}}, out, indent='\t')
        out.write('\n')

    print(len(items), 'foods')


if __name__ == '__main__':
    main(*sys.argv[1:5])
