# Cafeteria FPS 시제품 (26.4.1 전용)

3D 리소스팩을 쓰는 서버(사람이 많고 무기·모자·가구가 3D 모델인 곳)에서 프레임을 올리는 시제품이다.
Cafeteria 모드와 따로 넣고 빼는 작은 모드(id `cafeteria-fps-test`)이고, 실제 PC 에서 효과를 확인하면 `shared-26/` 으로 옮긴다.

## 하는 일

1. **3D 아이템 모델을 빨리 그린다** (`ItemModelWriter`). 바닐라는 프레임마다 면을 하나씩 따라가며 꼭짓점을 쓴다. 여기서는 모델을 배열로 풀어 두고
   (`UnpackedModel`, `ModelCache`) 버퍼 자리를 한 번에 얻은 뒤 한꺼번에 쓴다. 면이 4,000개를 넘으면 여러 코어로 나눈다.
   쓰는 내용은 원래 방식과 바이트까지 같다. 모델을 처음 쓸 때 한 번은 원래 방식과 맞춰 보고(`verify`), 다르면 그 모델은 원래 방식으로 그린다.
2. **Cafeteria 히트박스를 장식에 그리지 않는다** (`HitboxFilter`): 디스플레이 엔티티, 클릭 상자(interaction), marker, 크기가 0 인 상자.

원래 방식으로 그리는 것: 마법 부여로 반짝이는 아이템, 발광 외곽선이 있는 아이템, 셰이더(Iris)를 켠 동안의 모든 모델.

## 게임 안 명령어

| 명령어 | 하는 일 |
| --- | --- |
| `/cafefps test` | 같은 자리에서 끔과 켬을 3초씩 번갈아 24초 재고 결과를 채팅에 보여 준다 (`[결과 복사]`) |
| `/cafefps on`, `/cafefps off` | 켜고 끄기 |
| `/cafefps` | 지금 켜져 있는지 |

`-Dcafeteria.vanillaItemModels=true` 로 켜면 3D 모델 부분이 꺼진 채로 시작한다.

## 빌드와 검사 (JDK 25)

```bash
./gradlew build                                        # build/libs/cafeteria-fps-test-<버전>+26.4.1.jar
./gradlew runProductionClientGameTest -PstrictMixins   # 배포용 jar 를 실제 게임에 올려 검사
./gradlew runProductionClientGameTest "-PextraMods=/경로/cafeteria.jar,/경로/sodium.jar"
```

검사(`FpsGameTest`)가 보는 것: 꼭짓점 바이트가 원래 방식과 같은지(한 스레드, 여러 스레드), 멈춘 화면과 인벤토리의 픽셀이 같은지, 움직이는 텍스처가 계속 움직이는지,
팩을 바꾼 뒤에도 맞는지, 히트박스를 그릴 대상, `/cafefps test`, (Iris 가 있으면) 셰이더를 켜고 껐을 때.

Sodium 은 `putBakedQuad` 를 자기 것으로 바꿔서 법선과 움직이는 텍스처를 다르게 다룬다. `SodiumBridge` 가 똑같이 맞춘다 (Sodium 0.9.4 로 확인).

## 확인하지 못한 것

실제 그래픽카드, Windows, Vulkan 에서는 돌려 보지 못했다 (소프트웨어 OpenGL 로만 돌렸다). 실제 FPS 가 얼마나 오르는지는 `/cafefps test` 로 재야 안다.
