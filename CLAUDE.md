# Cafeteria (카페테리아)

Minecraft **1.21.4 (Fabric)** 용 PvP 클라이언트 모드와 Windows 런처. 사용자는 한국어로 대화하며, 코드 주석·화면 문구·커밋 메시지도 한국어로 쓴다.

현재 상태, 남은 일, 지금까지의 결정은 **`docs/HANDOFF.md`** 에 정리돼 있다. 작업을 이어받을 때 먼저 읽을 것.
사용자용 설명(기능, 사용법, 검증 현황)은 `README.md`.

## 구성

| 폴더 | 내용 |
| --- | --- |
| `mod/` | Cafeteria Client – Fabric 모드 — Minecraft 1.21.4 (Java 21, Loom 1.13.x, Mojang 공식 매핑, Mixin + MixinExtras) |
| `mod-26.3/` | 같은 모드의 26.3 판 (Java 25, Loom 1.19.7, 리맵 없음). `mod/` 를 복사해 26.3 에 맞게 고친 별도 빌드다. 공통 코드는 아직 나누지 않았다 (`docs/HANDOFF.md`) |
| `mod-26.4/` | 같은 모드의 26.4 판 (Java 25, Loom 1.19.7, 리맵 없음). `mod-26.3/` 을 복사해 26.4 에 맞게 고친 별도 빌드다 (`docs/HANDOFF.md`) |
| `mod-1.20.1/` | 같은 모드의 1.20.1 판 (Java 17 대상(`release 17`)이고 Gradle 은 JDK 21, Loom 1.13.x, Mojang 공식 매핑, Fabric API `0.92.13+1.20.1`). `mod/` 를 복사해 1.20.1 에 맞게 고친 별도 빌드다 (복사 기준 `mod/` 의 `f28ce3a`, 순수 복사 커밋 `70adac6`). **겉날개 스왑은 없다** (사용자 결정). 1.20.1 용 Fabric API 에는 클라이언트 게임 테스트 API 가 없어서 4.1.1 을 `src/gametest` 로 옮겨 두었다 (`docs/HANDOFF.md`) |
| `launcher/` | Cafeteria 런처 – Electron. Microsoft 로그인, **프로필**(Minecraft 1.20.1 · 1.21.4 · 26.3 · 26.4 × 로더 Fabric · 바닐라 · 옵티파인. 프로필마다 폴더가 따로 있어 모드·설정·월드·스크린샷·FastPack 팩이 나뉨. 다른 프로필의 설정 가져오기), 스킨 탭(스킨 등록·적용, 공식 런처에 등록한 스킨 가져오기), 게임 파일 받기와 게임 바로 실행(Windows x64, 공식 Minecraft 런처 불필요), 모드 관리. 스크린샷(프로필 폴더를 탐색)·패치노트·설정은 따로 뜨는 창. 설정에서 공식 런처에 `cafeteria-client` 항목을 등록하고 여는 예전 방식도 고를 수 있음. Cafeteria 모드는 1.21.4, 26.3, 26.4, 1.20.1 에 있다 (26.3 은 2.1.0, 26.4 는 2.2.0, 1.20.1 은 2.3.0 부터) |
| `branding/`, `tools/` | 아이콘과 아이콘 생성 스크립트 |
| `docs/` | 인수인계 문서, README 용 스크린샷 |

## 명령어

모드 1.21.4 (`mod/` 에서, Java 21 필요. Windows 는 `gradlew.bat`):

```bash
./gradlew build                        # build/libs/cafeteria-client-<버전>+1.21.4.jar
./gradlew runClientGameTest            # 실제 게임을 띄워서 모듈 동작 검사 (개발 환경)
./gradlew runProductionClientGameTest  # 배포용 jar 를 정식 MC + Fabric Loader 에 올려 같은 검사
```

모드 26.3 (`mod-26.3/` 에서, **Java 25** 필요. 명령은 같고 jar 이름만 `cafeteria-client-<버전>+26.3.jar`):

```bash
./gradlew build --priority low
./gradlew runClientGameTest            # 게임 테스트는 이 PC 에서 돌리지 말고 CI 로 (아래)
./gradlew runProductionClientGameTest
./gradlew test                         # 게임 없이 도는 단위 테스트 (KeyCodesTest)
```

모드 26.4 (`mod-26.4/` 에서, **Java 25** 필요. 명령은 26.3 과 같고 jar 이름만 `cafeteria-client-<버전>+26.4.jar`. 단위 테스트는 `KeyCodesTest` 와 `MathUtilTest`):

```bash
./gradlew build --priority low
./gradlew runClientGameTest            # 게임 테스트는 이 PC 에서 돌리지 말고 CI 로
./gradlew runProductionClientGameTest
./gradlew test
```

모드 1.20.1 (`mod-1.20.1/` 에서, 빌드는 **JDK 21** 로 한다. 만든 jar 는 Java 17 용이고 `fabric.mod.json` 은 `"minecraft": "1.20.1"`, `"java": ">=17"`. 명령은 1.21.4 와 같고 jar 이름만 `cafeteria-client-<버전>+1.20.1.jar`):

```bash
./gradlew build --priority low
./gradlew runClientGameTest            # 게임 테스트는 이 PC 에서 돌리지 말고 CI 로
./gradlew runProductionClientGameTest
```

- 화면이 없는 Linux 에서는 `xvfb-run -a -s "-screen 0 1280x720x24" env LIBGL_ALWAYS_SOFTWARE=1 ./gradlew ...` 로 감싼다.
- 다른 모드와 함께 검사: `-PextraMods=/경로/a.jar,/경로/b.jar` (`runProductionClientGameTest` 전용).
- Gradle 이 결과를 캐시하므로 다시 돌릴 때는 `--rerun` 을 붙인다.
- 게임 테스트가 중간에 실패하면 실행 폴더에 그때의 설정이 남아서 다음 실행이 엉뚱한 곳에서 실패할 수 있다. 다시 돌리기 전에 `mod/build/run/<실행 폴더>/config/cafeteria.json` 을 지운다.
- 스크린샷: `mod/build/run/{clientGameTest,productionClientGameTest}/screenshots/`
- GitHub Actions(`.github/workflows/gametest.yml`)가 `mod/` 가 바뀐 push 마다 두 게임 테스트를 돌린다. 먼저 Gradle 캐시를 채우는 작업(`dependencies`) 하나가 돌고(빈 캐시로 여섯이 한꺼번에 시작하면 Maven Central 이 429 로 막는다), 그 뒤에 게임 작업이 여섯 개 돈다: 개발 환경, 배포용 jar, 배포용 jar 를 Xaero's Minimap·World Map 과 함께, Sodium 과 함께, 모드 id 가 `fastpack` 인 빈 모드와 함께(FastPack 잠김 확인. 빈 모드는 `mod/tools/stub_mod.py` 가 만든다), 그리고 서버 리소스팩 작업(`serverpack`). 개발 PC 에서 게임 창을 띄울 수 없을 때(사용자가 게임 중일 때)는 작업 브랜치를 push 해서 확인한다: `gh run watch <번호>`, 스크린샷과 로그는 `gh run download <번호>`. 같은 브랜치에 `mod/` 나 이 워크플로 파일을 바꾼 push 를 다시 올리면 돌고 있던 실행은 취소된다.
- `.github/workflows/gametest-1.20.1.yml` 은 `mod-1.20.1/` 이 바뀐 push 마다 1.20.1 모드의 같은 게임 테스트를 돌린다. 구성은 같다 (캐시 채우기 작업 하나 + 게임 작업 여섯: 개발 환경, 배포용 jar, Xaero's Minimap 26.6.0·World Map 1.47.0 과 함께, Sodium 0.5.13 과 함께, 빈 FastPack 모드와 함께, 서버 리소스팩). 캐시 채우기 작업은 배포용 jar 가 1.20.1·Java 17 용인지(`depends.minecraft`, 클래스 파일 주 버전 61 이하)도 본다. 믹스인 엄격 검사는 다른 모드를 올리지 않는 작업(개발 환경, 배포용 jar, 빈 FastPack 모드)만 켠다. **Sodium 작업은 LWJGL 검사를 끄고(`-Dsodium.checks.issue2561=false`) 돈다**: 러너의 게임이 JDK 21 이라 Loom 이 LWJGL 을 3.3.2 로 바꾸는데 Sodium 0.5.13 은 3.3.1 만 받는다 (사용자는 런처가 바닐라 1.20.1 의 라이브러리 목록대로 받는 LWJGL 3.3.1 을 Java 17 로 쓰므로 그 검사가 통과한다. 이 조합은 CI 가 돌린 적이 없다). 개발 PC 에서 돌리지 않는 것은 다른 판과 같다. 같은 브랜치에 `mod-1.20.1/` 이나 이 워크플로 파일을 바꾼 push 를 다시 올리면 돌던 실행이 취소되므로 반복 실험은 `tmp/` 브랜치에서 한다.
- `.github/workflows/gametest-26.3.yml` 은 `mod-26.3/` 가 바뀐 push 마다 26.3 모드의 같은 게임 테스트를 돌린다. 같은 구성(캐시 채우기 작업 하나 + 게임 작업 여섯)이고, 다른 모드를 함께 올리지 않는 작업(개발 환경, 배포용 jar, 빈 FastPack 모드)은 믹스인 엄격 검사(`-PstrictMixins`)를 켠다.
- `.github/workflows/gametest-26.4.yml` 은 `mod-26.4/` 가 바뀐 push 마다 26.4 모드의 같은 게임 테스트를 돌린다. 구성(캐시 채우기 작업 하나 + 게임 작업 여섯)과 엄격 검사를 켜는 작업은 26.3 과 같고, 함께 올리는 모드만 26.4 판이다 (Xaero's Minimap·World Map, Sodium).
- 서버 리소스팩 작업(`serverpack`)은 러너에 팩 서버(`mod/tools/pack_server.py`)를 띄우고 배포용 jar 로 게임을 일곱 번 켜서, 전용 서버에 드나들며 FastPack 을 검사한다 (`ServerResourcePackTest`). 이 검사는 `-PtestJvmArgs="-Dcafeteria.test.packUrl=... -Dcafeteria.test.packSha1=..."` 를 줄 때만 돌고, 평소의 게임 테스트에서는 건너뛴다. 인수의 뜻은 그 테스트 파일의 머리 주석에, 일곱 번의 순서는 `gametest.yml` 에 있다. 전용 서버가 켜지려면 실행 폴더에 `eula.txt` 가 있어야 해서 `mod/build.gradle` 이 `runProductionClientGameTest` 를 시작할 때 써 넣는다.
- 리소스팩 읽기 검사(`PackLoadingTest`)는 따로 있는 진입점이고 모든 게임 작업에서 돈다. 팩은 검사가 만들고, TTF 글꼴만 러너의 `fonts-dejavu-core` 를 쓴다 (워크플로가 설치한다. 없으면 실패한다). `-Dcafeteria.vanillaPackLoading=true` 는 빠른 길을 끄는 스위치다 (비교와 문제 가르기용).
- Gradle 이 게임을 켜기도 전에 Maven Central 의 429 로 실패하고 다시 돌려도 같은 모듈에서 막히면, 저장된 Gradle 캐시에 그 모듈의 기록이 빠진 것이다 (빌드마다 다시 묻는다). 그 캐시를 지우고(`gh cache delete`) 전체를 다시 돌린다.
- 게임 테스트 작업은 게임이 꺼질 때마다 게임 실행 표지 파일(`config/cafeteria.running`)이 지워졌는지도 확인한다.

런처 (`launcher/` 에서, Node.js 22 이상):

```bash
npm install
npm start               # 모드 jar 를 복사한 뒤 런처 실행 (먼저 mod, mod-26.3, mod-26.4, mod-1.20.1 을 모두 빌드해 둘 것)
npm test                # 단위 테스트. Modrinth·Mojang·Fabric 실제 서버 검사 포함 (CAFETERIA_OFFLINE=1 이면 건너뜀)
node test/e2e/run.js    # 런처를 띄워 전체 흐름 검사 (Playwright 필요, Linux 에서만 확인됨)
npm run build:win       # dist/ 에 Setup.exe, zip, latest.yml, .blockmap
```

- GitHub Actions(`.github/workflows/launcher.yml`)가 `launcher/` 가 바뀐 push 마다 단위 테스트와 E2E 를 돌린다 (Linux, xvfb. 네 모드를 먼저 빌드해서 런처에 넣는다: JDK 25 로 `mod-26.3`, 같은 JDK 25 로 `mod-26.4`, 그다음 JDK 21 로 `mod`, 같은 JDK 21 로 `mod-1.20.1`, 그다음 `node scripts/copy-mod.js`. 이 순서다. `mod-26.4`·`mod-1.20.1` 의 Gradle 캐시 열쇠는 각 게임 테스트 워크플로의 캐시 채우기 작업과 같게 그 폴더의 Gradle 파일로 만든다). E2E 스크린샷은 `launcher-e2e` 아티팩트로 올라간다. 런처 창을 띄울 수 없는 PC 에서는 이것으로 확인한다.
- `npm start` 와 `npm run build:win` 은 네 jar(`+1.21.4`, `+26.3`, `+26.4`, `+1.20.1`)가 모두 있어야 한다. 하나라도 없거나 jar 의 버전이 런처 버전(`launcher/package.json`)과 다르면(빌드를 다시 하지 않은 옛 jar) `scripts/copy-mod.js` 가 `resources/mods` 를 건드리지 않고 실패한다. 런처는 프로필의 Minecraft 버전과 같은 `+<버전>` jar 만 그 프로필에 넣는다.
- 같은 워크플로의 **`launch-smoke`** 작업은 Windows 러너에서 게임을 런처의 메인 모듈로 실제로 띄워 본다 (`launcher/test/smoke/launch-smoke.js`, 로그인 없이 오프라인 이름으로). 칸은 열 개다: 1.20.1 · 1.21.4 · 26.3 · 26.4 × Fabric · 바닐라, 그리고 1.20.1 · 1.21.4 × 옵티파인. 소프트웨어 GL(Mesa)로 띄우고, 데이터·게임 폴더 경로에 띄어쓰기와 `é` 를 넣어 실행 인수의 경로 처리도 함께 본다 (한글 경로는 영어 Windows 러너의 코드 페이지로 인수를 바꿀 수 없어 확인하지 못한다). 받은 게임 파일은 버전마다 한 벌만 캐시하고(Fabric 칸이 저장), 캐시 키는 받는 파일을 정하는 값(`versionJson`, `javaRuntime`, `fabricLibraries`)만의 해시다. Fabric API 는 저장하지 않는 프로필 폴더로 받으므로 키에 넣지 않는다 (Fabric API 만 올려도 약 1.7 GB 캐시가 새로 생기지 않게). 옵티파인 칸은 그 안에서 optifine.net 에서 받고 sha1 을 확인하며, 저장소·캐시·아티팩트에는 넣지 않는다. Fabric 칸은 네 모드를 모두 빌드한 뒤 `copy-mod.js` 를 돌리고, 모드 목록에 `cafeteria` 가 있어야 통과한다 (네 버전 모두 Cafeteria 가 있다. 1.20.1 칸도 2.3.0 부터 `cafeteria` 를 본다). 캐시 키는 그대로 `versionJson`·`javaRuntime`·`fabricLibraries` 의 해시만이다.
- 단위 테스트와 E2E 는 Modrinth·Fabric 실제 서버에 묻는다 (단위 테스트는 Mojang 에도). 네트워크나 그쪽 서버 문제로 가끔 실패할 수 있다. 그럴 때는 코드를 고치지 말고 다시 돌린다. E2E 의 맨 마지막 단계(창 닫기 버튼)는 창이 닫히는 것과 클릭이 엇갈려 한 번 실패한 뒤 고쳤다. 이제 그 단계의 실패는 다시 돌릴 일이 아니라 버튼을 누를 수 없거나 런처가 꺼지지 않은 것이다 (`docs/HANDOFF.md` 3번).
- 설치한 Windows 런처에만 있는 길(자동 업데이트, 바로 실행의 로그인)은 E2E 가 `electron -r test/e2e/installed.js .` 로 켜서 본다. `main.js` 에게만 Windows 로 보이게 하고 electron-updater, 로그인 서버, 보안 저장소를 가짜로 바꾸는 장치다.
- E2E 의 `CAFETERIA_E2E_REAL_MOD` 구간(그 환경 변수에 실제 모드 jar 의 경로를 주면, 이름을 바꿔 넣은 모드도 이름·아이콘이 나오는지 더 검사한다)은 CI 에서 돌지 않는다.

## 지켜야 할 것

- **전달 전에 실제로 돌려서 확인한다.** 사용자는 "오류 점검 후 작동까지 확인하고 전달"을 원한다. 모드를 고쳤으면 게임 테스트를, 런처를 고쳤으면 단위 테스트(화면이 바뀌면 E2E 도)를 돌린다. 확인하지 못한 것(특히 Windows 실제 동작)은 못 했다고 분명히 말한다.
- **새 기능에는 게임 테스트를 같이 넣는다.** `mod/src/gametest/.../CafeteriaClientGameTest.java` 는 스크린샷 픽셀까지 재서 검사한다. 배포 환경에서는 클래스·필드 이름이 난독화돼 있으니 리플렉션은 이름이 아니라 형식으로 찾는다.
- **모드 고침은 네 트리에 함께 한다.** `mod/`, `mod-26.3/`, `mod-26.4/`, `mod-1.20.1/` 는 공통 코드를 나누기 전까지 따로 있는 복사본이다. 한쪽을 고치면 다른 쪽에도 같은 고침을 옮기고(26.3·26.4·1.20.1 의 이름·API 에 맞게), 게임 테스트도 모두에 둔다. **겉날개 스왑만은 1.20.1 에 옮기지 않는다** (사용자 결정. 철퇴용 기능인데 철퇴는 1.21 부터 있다). 복사한 기준은 `mod-26.3/` 이 커밋 `0c3d8ae`(`mod/` 의 `b89198b`), `mod-26.4/` 가 `mod-26.3/` 의 `3a5261d`, `mod-1.20.1/` 이 `mod/` 의 `f28ce3a`(순수 복사 커밋 `70adac6`) 다. 그 뒤 `mod/` 에서 바뀐 것은 `git diff b89198b <커밋> -- mod`, `mod-26.3/` 에서 바뀐 것은 `git diff 3a5261d <커밋> -- mod-26.3`, 1.20.1 로 옮길 것은 `git diff f28ce3a <커밋> -- mod` 로 본다 (`docs/HANDOFF.md`). **2.4.0 에서 네 트리를 모두 맞췄으므로, 그 뒤의 고침은 `git diff v2.4.0 <커밋> -- mod` 만 옮기면 된다.** 파일마다 세 갈래로 합치면 빠르다: `git merge-file <대상 트리의 파일> <옮기기 전의 mod 파일> <지금 mod 파일>`.
- **26.x 모드(26.3, 26.4)의 조용히 틀리기 쉬운 것**: `cafeteria.json` 에 적는 키 값은 **GLFW 코드**다. 26.x 는 SDL 번호를 쓰므로 읽고 쓸 때 `util/KeyCodes` 가 바꾼다 (1.21.4 에서 만든 설정을 그대로 가져와도 같은 키가 된다). 마우스 버튼은 숫자 리터럴이 아니라 `InputConstants.MOUSE_BUTTON_*` 로 쓴다 (26.x 는 왼쪽 1, 가운데 2, 오른쪽 3). 글자 색은 알파를 넣은 8자리(`0xAARRGGBB`)로 쓴다 (26.x 의 `text()` 는 알파가 0 이면 아무것도 그리지 않는다. RGB 만 주는 값은 `ARGB.opaque(...)`). 화면에서 겹치는 것은 깊이(z)가 아니라 **그린 차례대로** 쌓인다. F3 과 함께 누르는 디버그 키들(`Options.debugKeys`)도 진짜 `KeyMapping` 이지만 F3 없이는 일하지 않으므로, 키 겹침을 볼 때 뺀다 (`KeyState.isDebugCombo`. 바닐라 조작 설정은 겹침으로 본다).
- **26.4 모드만의 조용히 틀리기 쉬운 것**: `Mth.clamp` 가 없어졌다. `Math.clamp` 로 바꾸지 않는다 (최솟값이 최댓값보다 크면 예외를 던진다. 화면보다 큰 HUD 요소나 화면보다 짧은 목록의 스크롤에서 난다). 26.3 의 `Mth.clamp` 와 같은 결과를 내는 `util/MathUtil.clamp` 를 쓴다 (`MathUtilTest` 가 결과를 고정한다). `GuiGraphicsExtractor.partialTicks()` 는 위치 보간 값이 아니라 지난 프레임 뒤에 지난 틱 수다 (화면의 `extractRenderState` 가 26.3 에서 받던 float 와 같은 값). 엔티티 위치 보간(체력바)에는 `graphics.deltaTracker().getGameTimeDeltaPartialTick(...)` 을 쓴다. `require = 0` 믹스인은 대상이 옮겨 가도 오류 없이 꺼진다 (탭 목록의 칸 폭 상수가 `extractRenderState` 에서 `extractContents` 로 옮겨 갔다). 믹스인을 바꾼 뒤에는 믹스인 엄격 검사가 있는 CI 작업으로 확인한다 (`-PstrictMixins`. 클래스가 올라올 때 주입이 0 이면 게임이 시작하다 실패한다). 위젯은 `visible` 필드 대신 `setVisible()`·`isVisible()`, `isHoveredOrFocused()` 대신 `isHighlighted()` 다. **`KeyboardHandler` 는 Enter·Space·Tab·방향키를 화면에 넘기기 전에 마지막 입력을 키보드로 바꾼다**: `keyPressed` 안에서 `getLastInputType()` 을 물으면 늘 키보드이므로 초점이 옮겨질 때 적어 둔다 (`ColorPickerScreen.focusedByKey`). `AbstractWidget.isMouseOver` 는 마지막 입력이 키보드면 거짓이다. 게임에서는 `MouseHandler` 가 먼저 마우스로 바꾸지만, 화면에 클릭이나 휠을 직접 넘기는 게임 테스트는 스스로 바꿔야 한다 (`useMouse`).
- **1.20.1 모드(`mod-1.20.1/`)의 조용히 틀리기 쉬운 것**:
  - API: `ResourceLocation` 은 생성자(`new ResourceLocation(ns, path)`). GUI 스프라이트(`blitSprite`) 대신 `textures/gui/icons.png`·`widgets.png` 의 좌표. 아이템 데이터 구성요소 대신 NBT (`BlockEntityTag`, `Items`, `HideFlags` 등). 명령어의 아이템 문법은 `item{...}` (`item[...]` 은 1.20.5 부터). `GameRenderer.getFov` 는 `double`. `DeltaTracker` 가 없다 (부분 틱은 인수나 `Minecraft.getFrameTime()`). `Screen.renderBackground(GuiGraphics)` 와 `mouseScrolled(x, y, delta)` 는 인수가 하나 적다 (1.20.1 의 `Screen.render` 는 배경을 그리지 않아서 각 화면이 `renderBackground` 를 먼저 부른다). 정점은 `vertex(...).color(...).endVertex()`. 위젯에 `getRight`·`getBottom` 이 없다. blit 은 블렌딩을 켜지 않으므로 반투명 그림은 직접 켠다.
  - **모아 그리기**: 1.20.1 의 `GuiGraphics` 는 `drawManaged` 밖에서 네모와 글자 하나마다 그리기 호출을 낸다. HUD 요소는 `HudElement.render` 가 `drawManaged` 로 묶는다. 그 안에서도 그림(`blit`)은 모이지 않고 바로 그려지므로, 바탕 위에 그림을 그리기 전에 `graphics.flush()` 를 부른다 (`PotionHud`).
  - **HUD 는 세 자리**: 1.20.1 의 Fabric API 에는 HUD 층 API 가 없어서 `GuiMixin` 이 `Gui.render` 안의 1.21.4 와 같은 세 자리에서 `hud/HudLayers` 를 부른다 (체력바는 맨 처음, 핫바 빠른 변경의 줄 표시는 핫바 바로 뒤, Cafeteria HUD 는 채팅 바로 뒤). Tab 목록은 HUD 를 덮어야 해서 `PlayerTabOverlay.render` 를 감싸 깊이를 당겨 그린다. 그 믹스인은 `require = 0` 이라 다른 모드와 겹치면 붙지 않을 수 있으므로, 바닐라 HUD 를 다 그린 뒤에 불리는 **`HudRenderCallback` 이 안 그려진 층만 대신 그린다** (한 프레임에 층마다 한 번만. `testHudFallback`). HUD 를 바꿀 때는 두 길을 함께 본다.
  - **서버 리소스팩이 하나뿐이다**: 1.20.1 의 `DownloadedPackSource`(`client.resources`, 폴더 `server-resource-packs`)는 팩 하나를 다루고 팩 id 가 없다. FastPack 은 그 구조에 맞춰 다시 지었다 (`DownloadedPackSourceMixin`, `HttpUtil.downloadTo` 를 감싸는 나눠 받기). 마지막 서버 팩 기록 파일의 키와 형식은 그대로고 값만 다르다 (경로는 `server-resource-packs` 아래, id 는 파일 이름의 `nameUUIDFromBytes`, `count` 는 1 이 아니면 되살리지 않는다).
  - **메뉴 배경**: 1.20.1 바닐라에는 메뉴 흐림이 없어서(1.20.5 부터) "배경 흐림"(`menu_blur`)은 "1.20.1 에서는 쓸 수 없음"으로 보이고 값은 `cafeteria.json` 에 그대로 남는다. 월드 밖 화면은 바닐라의 흙 배경 그대로다.
  - **게임 테스트 API 를 옮겨 둔 것**: `fabric-client-gametest-api-v1` 4.1.1 을 1.20.1 로 옮겨 `mod-1.20.1/src/gametest/java/net/fabricmc/fabric/**` 에 두었다 (74개 파일, 공개 API 형식은 4.1.1 과 같다. 믹스인 22개는 테스트 모드의 믹스인 설정에 있다). 1.20.1 의 `Main` 은 `run()` 의 예외를 삼켜 종료 코드 0 으로 끝나므로 옮긴 쪽은 충돌 보고서를 남기고 0 이 아닌 코드로 끝낸다. 검사는 1.21.4 와 같은 동작을 재되 위치·문턱값은 1.20.1 화면에서 다시 쟀고, 느슨하게 한 것은 주석에 이유가 있다.
  - **설정 저장**: 1.20.1 은 `Modules.ALL` 에 있는 모듈만 저장하므로 1.21.4 에서 가져온 `cafeteria.json` 의 `elytra_swap` 항목은 한 번 저장하면 지워진다 (읽기는 오류 없이 된다. 1.20.1 의 설정을 1.21.4 로 가져오면 겉날개 스왑 설정이 기본값이 된다). 번역 파일(`ko_kr.json`, `en_us.json`)은 `mod/` 와 바이트까지 같게 둔다 (`menu_blur` 의 "쓸 수 없음" 문구 키만 예외).
- **믹스인**: 핵심 기능(줌, 프리룩, 히트박스, 키 입력)은 필수, 부가 기능(채팅, 채팅 검색, 메뉴 배경, 스크린샷, 손 숨기기, 포션 아이콘, 안개 제거, 컨테이너 미리보기, 핫바 빠른 변경의 핫바 그리기 애니메이션, 조작 설정 화면의 키 겹침 표시 예외(`KeyBindsListKeyEntryMixin`), Cafeteria 화면의 평평한 버튼(`PanelWidgetMixin`. 붙지 않으면 바닐라의 돌 무늬 버튼), 매크로 화면의 명령어 제안 자리(`CommandSuggestionsMixin`. 붙지 않으면 높이 72), FastPack 의 서버 리소스팩 유지·나눠 받기·완료 처리·서버 팩 순서, 리소스팩 빨리 읽기(`FilePackResourcesMixin`, `FontSetMixin`, `FontManagerMixin`, `SpriteLoaderMixin`, `ReloadableResourceManagerMixin`))은 `require = 0` 으로 둬서 다른 모드와 겹쳐도 게임이 꺼지지 않게 한다. `@Redirect`·`@ModifyConstant` 대신 MixinExtras(`@WrapOperation`, `@ModifyExpressionValue` 등)를 쓴다. 체력바와 멘션 알림은 믹스인 없이 Fabric API 의 이벤트로 만들었다 (26.3 의 체력바는 화면 흔들림 행렬을 얻으려고 `GameRendererInvoker` 접근자를 쓴다). **1.20.1 의 멘션 알림만은 믹스인이다**: `ChatListenerMixin`(`require = 0`, `ChatComponent.addMessage(Component)`). Fabric API 0.92 의 `ClientReceiveMessageEvents.GAME` 은 바닐라 `ChatListener` 의 "일치하는 이름 숨기기" 분기 안에서만 불려서 그 분기가 켜졌을 때만 불리므로 서버가 보낸 줄에 믿고 쓸 수 없다. 그 믹스인이 어긋나면 서버 줄의 멘션 알림만 조용히 멈추므로 `testMention` 과 엄격 검사가 지킨다.
- **전체 스위치** (`MasterSwitch`, 2.4.0): `Module.isEnabled()` 는 "저장된 값 그리고 전체 스위치"다. 기능이 일할지는 언제나 이것으로 묻는다. 저장된 값 자체가 필요한 곳(카드, 세부 화면, 배치 화면, 키 겹침)만 `isSwitchedOn()` 을 쓴다. 값은 `cafeteria.json` 맨 위의 `enabled` 이고 `modules` 안의 값은 바꾸지 않는다. 일부러 이 스위치를 보지 않는 것: 메뉴 키, 실행 표지(`RunningMarker`), 리소스팩 빨리 읽기, 무한 채팅의 한도(보면 다음 채팅 한 줄에 기록이 100줄로 잘린다). 꺼지는 순간에 치울 것이 있는 모듈은 틱에서 바뀐 것을 알아채거나(`FastPackModule`) `MasterSwitch.set` 에서 치운다(채팅 검색).
- **`cafeteria.json` 맨 위의 값** (`enabled`, `hinted`(메뉴 키를 알렸는지))은 사람마다의 값이다. 런처는 내보내는 파일에 넣지 않고(`withoutPersonalValues`), 받을 때는 받는 쪽 값을 지킨다(`mergeReceivedSettings`). 이런 값을 더하면 런처의 `withoutPersonalValues` 에도 그 이름을 넣는다. [설정 되돌리기]만은 그때의 값으로 되돌린다.
- **Cafeteria 화면을 만들 때**: 세부·매크로·색·확인 화면은 `PanelScreen` 틀을 쓴다 (제목 줄과 아래 버튼 줄은 고정, 본문만 줄 단위로 구른다). GUI 폭 320, 높이 180 에서도 아래 버튼이 보여야 한다. `PanelStyled` 인 화면의 버튼은 `PanelWidgetMixin` 이 평평하게 그린다. 지우거나 되돌릴 수 없는 일의 버튼은 `ConfirmButton`(3초 안에 한 번 더)으로 한다. 누르고 있어서 되풀이된 Enter·Space 는 `KeyboardHandlerMixin` 이 Cafeteria 화면에 넘기지 않는다 (`KeyState.heldPress`: `PanelStyled` 인 화면과 배치 화면). 넘기면 버튼을 누른 Enter 가 바뀐 화면의 버튼까지 누르거나 그대로 키로 정해진다. 메뉴 키로 닫히는지는 `KeyState.closesMenu` 로 묻는다: 글자칸에 초점이 있으면 닫지 않으므로(오른쪽 Shift+ㅂ = ㅃ), 빈 곳이나 글자칸이 아닌 것을 누르면 초점을 풀어야 한다. `isPauseScreen()` 은 부모 화면을 따른다 (Esc 메뉴에서 열었으면 월드가 멈춘 채). 끌고 있는지는 `Screen.isDragging()` 으로 본다 (`MouseHandler.isLeftPressed()` 는 화면이 열려 있는 동안 바뀌지 않는다).
- **멈칫거림을 없앤 곳** (2.4.0): HUD 요소는 바탕 → 그림 → 글자 차례로 모아 그린다 (번갈아 그리면 줄 수만큼 그리기 호출이 는다. `testHudDrawCalls`). 채팅 크기를 끄는 동안에는 줄바꿈을 미루고, 채팅 검색은 입력이 0.15초 멈춘 뒤에 찾고, `ConfigManager.save()` 는 지난번에 쓴 것과 같으면 파일을 쓰지 않는다. 게임 테스트도 이만큼 기다려야 한다.
- **게임 테스트의 그림 검사**: 흰 글자는 `FCFCFC` 로 찍힌다. 새 월드는 해 뜰 때라 150틱쯤 밝아지므로 두 그림을 견주려면 낮으로 바꾸고 기다린다. 26.x 는 그 뒤에도 하늘이 천천히 바뀐다 (채널 차이 8 까지 같은 것으로 본다). 화면을 여닫거나 게임 상태를 읽는 일은 테스트 스레드가 아니라 `runOnClient`·`computeOnClient` 안에서 한다.
- **FastPack 내장 기능**: 독립 FastPack 모드(Fabric 모드 id `fastpack`)가 함께 올라오면 내장 기능은 잠기고 아무것도 하지 않는다. 모듈 밖의 코드(믹스인 포함)는 모듈의 켜짐 값을 직접 보지 말고 `FastPack.active()`, `rejoin()`, `restart()`, `parallel()`, `serverOrder()` 를 묻는다. 바닐라 클래스에 더하는 필드와 메서드 이름은 `cafeteria$` 로 시작한다 (독립 모드가 같은 클래스에 같은 일을 하는 것들을 더한다). 마지막 서버 팩 기록(`config/fastpack-lastpack.properties`)은 독립 모드와 같은 파일·같은 형식이므로 형식을 바꾸지 않는다. FastPack 이 리소스를 다시 읽을 때는 바닐라의 호출 도중(팩 물음의 콜백, 월드 열기 등)에 시작하지 않는다. 그 자리에서는 상태만 정리하고 다시 읽기는 틱 끝의 `FastPack.reloadIfDeferred()` 에 맡긴다 (`docs/HANDOFF.md` 5번 "리소스를 다시 읽는 곳"). 로그에는 팩 주소의 호스트만 남긴다 (`FastPack.host`, `safeText`).
- **리소스팩 빨리 읽기** (`pack/` 패키지, 2.3.1): 모듈이 아니라 늘 켜져 있고 FastPack 의 켜짐·잠김과 상관없다. 바닐라가 느린 세 곳만 바꾸며 **결과는 바닐라와 같아야 한다**: 폴더 목록을 물을 때마다 zip 전체를 훑는 것(`ZipEntryIndex`), 글자마다 글꼴 공급자를 처음부터 물어보는 것(`GlyphSelection`), 큰 팩을 내린 뒤에도 아틀라스가 그 크기로 남는 것(`SpriteLoaderMixin`, 1.21.4 와 1.20.1 만. 26.x 는 바닐라가 고쳤다). 모르는 `GlyphProvider` 가 섞여 있으면 그 글꼴은 바닐라대로 한다. 로그 한 줄 `[리소스팩] 리소스를 다 읽었습니다 (…)` 의 `전체 훑기` 가 0 이 아니면 빠른 길이 듣지 않은 것이다.
- **FastPack 의 미리 불러오기 한도**: 적용에 걸린 시간을 `config/cafeteria-fastpack-seconds` 에 적고, 20초를 넘거나 모르면 게임을 켤 때 미리 불러오지 않는다 (`FastPackState.PRELOAD_LIMIT_SECONDS`). 기록 파일(`fastpack-lastpack.properties`)은 독립 모드와 함께 쓰는 형식이라 시간을 거기에 넣지 않는다. 기록과 시간은 바닐라의 `onReloadSuccess` 가 아니라 **그 팩의 다시 읽기가 끝났을 때** 적는다 (앞의 다시 읽기가 도는 중에 온 팩은 바닐라가 앞의 것이 끝날 때 성공 처리한다).
- **게임 실행 표지 파일**: 모드가 `config/cafeteria.running` 을 5초마다 갱신하고(`RunningMarker.java`), 런처는 20초 안에 갱신된 것이면 게임이 켜져 있다고 본다(`game-running.js`). 두 숫자는 함께 바꾼다. 런처에서 게임이 꺼져 있어야 하는 일(Cafeteria 설정 가져오기, 모드 묶음 적용, 프로필 설정 가져오기 등)을 더할 때는 `game-running.js` 로 확인한다. 표지 파일은 프로필마다 그 프로필 폴더의 `config/` 에 생기므로, "게임이 켜져 있나"는 런처가 띄운 게임과 **모든 프로필 폴더**의 표지를 본다 (프로필 하나만 다루는 일, 예를 들어 지우기는 그 프로필 폴더의 표지와 런처가 띄운 게임의 프로필만 본다). 바닐라·옵티파인과 Cafeteria 가 없는 버전은 모드가 없어 표지를 쓰지 않으므로, 그 게임은 런처가 띄운 것만 알 수 있다.
- **모듈의 키**: 키가 있는 모듈은 `Module.keyMapping()` 을 재정의한다. 그 모듈의 세부 설정 화면 맨 위에 키 버튼이 생긴다 (바닐라 조작 설정과 같은 값을 바꾸고 바로 `options.txt` 에 저장). 게임 테스트 `testModuleKeyButton` 이 키가 있는 모듈 목록을 확인하므로 새 키를 더하면 거기에도 넣는다.
- **HUD 배치 화면에 HUD 가 아닌 것을 올릴 때**는 `hud/ChatSearchHud` 처럼 자리 표시 요소를 `Modules.HUD` 밖에 두고 `HudEditScreen.enabledElements()` 에 더한다 (`Modules.HUD` 에 넣으면 설정의 HUD 탭 카드와 설정 파일 항목이 생긴다). 크기·Delete·우클릭은 `HudElement` 의 `resizable()`, `removable()`, `settingsModule()` 로 정한다. 배치 화면에서 HUD 만 두고 재는 게임 테스트는 채팅 검색을 끄고 잰다.
- **배치 화면에서 요소를 바꾸는 조작**을 더하면 되돌리기에도 적는다: 바꾸기 전에 `EditHistory.capture`, 바꾼 뒤에 `push`. 켜져 있는지는 `isSwitchedOn()` 으로 보고(전체 스위치를 꺼도 배치는 바꿀 수 있다), `isHidden()` 인 요소(스코어보드·보스바의 "숨기기")는 어둡게 그린다.
- **배치 화면의 [+ 추가]·[설정]·[완료] 버튼과 걸친 요소**: 버튼들 밖으로 잡을 곳(`GRAB_SIZE`, 6x6)이 남는 요소는 버튼 아래에 그리고 버튼이 먼저 눌린다. 남지 않는 요소는 버튼 위에 그리고 먼저 잡힌다 (`HudEditScreen.aboveButtons`). 이 규칙을 바꿀 때는 그리는 차례(`render`), 누르는 차례(`elementAt`), 마우스 올림 표시(`reachable`)를 함께 바꾼다.
- **설정 id 를 바꾸면 저장된 값이 버려진다** (`config/cafeteria.json` 은 id 로 읽는다). 기본값을 모든 사용자에게 새로 적용하려는 경우가 아니면 id 를 바꾸지 않는다.
- **HUD 의 기본 자리를 바꿀 때**는 예전 기본 자리를 생성자에 함께 넘긴다 (`ArmorHud` 의 `super("armor", true, anchorX, anchorY, 0.995, 0.36)`). 설정 파일에는 옮기지 않은 요소의 자리도 적혀 있어서, 예전 기본 자리와 똑같으면 옮긴 적이 없는 것으로 보고 새 자리로 읽는다.
- **번역 키**는 `ko_kr.json` 과 `en_us.json` 에 항상 같이 넣는다. 모듈은 `cafeteria.module.<id>`(+`.desc`), 설정은 `cafeteria.setting.<id>`(+`.desc`. 설정마다 설명이 있어야 한다: `testSettingDescriptions`), 선택지는 `cafeteria.mode.<값>`.
- **런처 보안 규칙**: 화면(renderer)은 `preload.js` 에 노출한 함수만 쓴다. 다운로드는 `constants.js` 의 `DOWNLOAD_HOSTS` 에 있는 곳에서만, 해시 검증 후에 받는다. CurseForge API 키 값은 화면으로 넘기지 않는다. 사용자에게 비밀 값을 채팅에 붙여 넣으라고 하지 않는다.
- **로그인·게임 실행 보안 규칙**: 토큰(`access_token`, `refresh_token`, Xbox 토큰)은 메인 프로세스 밖으로 나가지 않는다 (화면, 로그, 오류 `details` 모두). 실행 인수 전체는 기록하지 않는다 (`--accessToken` 이 들어 있다). 게임 파일은 `constants.js` 에 고정한 해시에서 이어지는 sha1 로 검증한 것만 쓴다.
- **모드 묶음·설정 공유 보안 규칙** (`.cafeteria-profile` 파일은 화면에서는 "모드 묶음"이라 부른다. 코드·파일 형식의 이름은 그대로): 받은 `.cafeteria-profile` 과 `.cafeteria-settings` 파일은 믿지 않는다. 내려받을 주소는 파일에서 읽지 않고, sha1 을 Modrinth API 에 물어 받은 주소를 `DOWNLOAD_HOSTS` 와 해시 검증을 거쳐서만 쓴다. 크기·개수 한도(`profile-file.js` 의 `LIMITS`)와 받지 않는 모드 id(기본 모드, `SUPERSEDED_MOD_IDS`, 로더가 쓰는 id) 검사를 건너뛰는 길을 만들지 않는다. 고른 파일의 경로와 지문은 메인 프로세스만 기억하고 화면에서 받지 않는다. 내보내는 파일에는 토큰, CurseForge 키, 계정 정보, 런처 설정을 넣지 않는다. 묶음 적용과 Cafeteria 설정 가져오기는 게임이 켜져 있으면 거절하고(`game-running.js`), 묶음 적용이 도중에 실패하면 바꾼 것을 되돌린다. 묶음의 Minecraft 버전이 다르면 Modrinth 의 받는 버전 파일로 넣고, 파일째 든 다른 버전 jar 는 넣지 않는다.
- **프로필 보안 규칙**: 화면은 프로필을 `id` 로만 가리키고, 프로필 폴더의 이름과 경로는 메인이 만든다 (화면에서 받지 않는다). 프로필 이름·버전·로더 값은 메인이 검사한다 (버전은 `constants.js` 의 버전 표에 있는 것만). 지우기는 `profiles/` 바로 아래의 폴더만 휴지통으로 보내고 (경로를 풀어서 다시 확인, 링크·정션은 따라가지 않는다), `profiles/` 밖의 프로필(`external`)은 목록에서만 뺀다. 처음 켤 때 옛 폴더를 옮기는 일(`profile-migration.js`)은 데이터 폴더 안에서만 이름을 바꾸고, 하나라도 실패하면 되돌리며, 내용을 바꾸는 파일은 FastPack 기록(`config/fastpack-lastpack.properties` 의 경로 값) 하나뿐이다. 예외로, 다 옮긴 뒤 공식 런처의 `cafeteria-client` 항목이 옛 폴더를 가리키면 그 항목의 `gameDir` 만 새 폴더로 고친다 (`installer.repointProfile`. 항목이 없으면 새로 넣지 않고, 쓰지 못하면 경로 없이 로그만 남긴다). 프로필끼리 설정을 가져올 때는 모드는 고른 경우에만 옮기고(받는 쪽 파일은 바꾸거나 지우지 않는다, 다른 버전은 Modrinth 의 받는 버전 파일만 넣는다), FastPack 기록·서버 팩 순서·`downloads/`·월드·스크린샷·리소스팩은 복사하지 않고, 받는 쪽 게임이 켜져 있으면 거절하며, 바꾸기 전 상태를 백업으로 남긴다(`settings-backups.js`: 그 프로필 폴더의 `.cafeteria-backups/<id>/`, 프로필마다 가장 새 5개, 가져오기 한 번에 하나, 이미 있는 백업은 덮어쓰지 않는다. 프로필 카드의 [설정 되돌리기]로 되돌리며, 되돌리기 전에 지금 설정도 백업하고 받는 쪽 게임이 켜져 있으면 거절한다. 화면은 프로필도 백업도 id 로만 가리키고, 메인은 `listBackups` 가 준 id 만 받는다. 이전 런처의 `.bak` 은 지우지 않고 `legacy` 항목으로 되돌릴 수 있다). 설정 가져오기 창은 `보내는 프로필 → 받는 프로필` 을 보여 주고 받는 쪽이 이미 쓰던 프로필이면 보내는 쪽을 미리 고르지 않는다. 새 프로필은 기본값으로 시작하고, 런처가 스스로 다른 프로필의 설정을 바꾸는 일은 없다.
- **옵티파인 보안 규칙**: 옵티파인은 재배포가 금지라 런처가 받지 않고, 저장소·CI 아티팩트·런처 설치 파일·캐시에도 넣지 않는다. 사용자가 optifine.net 에서 받아 고른 파일의 크기와 sha1 이 `constants.js` 의 버전 표(`optifine`)와 같을 때만 쓰고, Patcher 는 그렇게 확인한 jar 로만 돌린다. Patcher 가 만든 라이브러리는 내용 지문(`libraryDigest`)으로, `launchwrapper-of` 는 sha1 로 만들 때와 실행 직전에 확인한다. 화면은 파일 경로를 보내지도 받지도 않고, 오류와 `details` 에 경로를 넣지 않는다.
- **스킨 보안 규칙**: 스킨·망토 텍스처는 `constants.js` 의 `TEXTURE_HOSTS` 에 있는 곳에서만, https 로, 크기 한도와 PNG 검사를 거쳐 받는다. 화면에는 data: 주소로만 넘기고 프로필 폴더에는 쓰지 않는다. 액세스 토큰을 쓰는 Mojang 호출은 메인 프로세스에서만 한다. 오류 메시지와 `details` 에 토큰이나 PC 의 경로를 넣지 않는다. 고른 스킨 파일의 경로는 메인 프로세스만 기억하고, 화면은 경로를 보내지 않는다.
- **페이지 창**: 스크린샷·패치노트·설정은 따로 뜨는 창이다 (`page-windows.js`, 같은 `index.html` 을 `?page=<이름>` 으로 띄운다). 메인은 페이지 창이 보낸 요청 가운데 `PAGE_CHANNELS` 에 있는 것만 받고(런처 창은 전부), 알림도 `PAGE_EVENTS` 에 있는 것만 보낸다. 페이지 창이 쓰는 요청이나 알림을 더하면 그 목록도 고친다 (`page-windows.test.js` 가 목록의 이름이 `main.js` 에 있는지 본다). 대화상자와 창 버튼은 요청을 보낸 창(`senderWindow()`)에 붙인다. E2E 는 `openPage` 가 새 창을 받아 그 창에서 검사한다.
- **설정 창은 초안이다**: 값은 저장할 때까지 메인에 가지 않는다. 메인의 저장된 값(실행 방식 등)으로 바로 일하는 버튼을 설정 창에 더하면 `data-needs-saved` 를 달아 초안이 저장값과 다를 때 막는다. 설정 창에 저장하지 않은 변경 사항이 있는 동안 자동 업데이트는 기다리고, 플레이와 업데이트 설치는 거절하고 설정 창을 보여 준다 (`unsaved-settings.js`). 저장하면 `settings-saved` 알림으로 다른 창이 따라 바뀐다.
- **Cafeteria 에 내장한 기능과 겹치는 모드**는 `constants.js` 의 `SUPERSEDED_MOD_IDS` 에 모드 id 를 넣는다 (지금은 `fastpack`). 런처가 플레이할 때 그 모드를 꺼 두고, 켜기·추가·프로필에 넣기를 거절한다. **Cafeteria 를 켜 둔 프로필에서만** 그렇다 (`ModManager.cafeteriaActive()`).
- **런처의 Cafeteria 모드 켜고 끄기**: 파일 이름으로 정한다 (`cafeteria-client-….jar` / `.disabled`, `ModManager.cafeteriaState()`). 꺼 둔 프로필에는 새 버전도 꺼진 채로 넣는다 (`installer.js`). 게임이 켜져 있으면 거절한다.
- **런처가 사용자의 파일을 없앨 때**는 휴지통으로 보낸다 (`ModManager` 의 `trash`, 스크린샷). 휴지통으로 보내지 못하면 파일을 그대로 두고 알린다. 사이트에서 받은 모드 업데이트와 모드 묶음이 바꾼 파일만 예전처럼 바로 바꾼다. 같은 모드의 새 파일을 넣을 때는 예전 파일을 **먼저** 보낸다 (나중에 보내다 실패하면 같은 모드가 두 벌 남는다). `mods` 폴더를 읽을 수 없으면 런처의 상태(`checkStatus`)와 설정 가져오기 목록은 그래도 주고, 모드를 넣는 일(`installBundledMod`)은 실패하게 둔다 (읽지 못한 채 넣으면 꺼 둔 Cafeteria 가 켜진다).
- **런처의 파일 오류**: 화면에 PC 경로가 나가지 않게 `errors.js` 의 `withoutPaths(코드, 글, 할 일)` 로 감싼다. 잠긴 파일은 `IN_USE_CODES`(EBUSY, EPERM, EACCES)로 본다.
- **런처의 모드 목록**: jar 에서 읽은 정보는 모든 프로필이 `ModMetadataCache` 하나를 함께 쓴다 (경로·크기·바뀐 때가 같으면 다시 읽지 않는다). "다른 버전용" 표시(`wrongGame`)는 Fabric Loader 의 `VersionPredicateParser` 와 같은 규칙이고, 모르는 꼴이면 아무 말도 하지 않는다 (멀쩡한 모드에 경고가 붙는 것이 가장 나쁘다).
- **런처 알림**: 보통 5초(버튼이 달린 것은 9초), 오류는 닫을 때까지 남고, 한 번에 셋까지다 (`app.js` 의 `toast`, `MAX_TOASTS`). 넘치면 저절로 사라지는 것, 오래된 것 차례로 지우고 [되돌리기] 같은 버튼이 있는 것은 맨 나중이다. 한 가지 일에서 나온 경고 여럿은 알림 하나로 모은다 (`showWarnings`). 플레이를 막는 까닭은 `playBlocked()` 한 곳에서 정하고 홈과 프로필 카드가 함께 쓴다. 메인도 따로 거절한다.
- **런처의 시작 속도**: electron-updater 는 창이 뜬 1초 뒤에 읽는다 (`UpdateManager.attach`). `main.js` 맨 위나 `whenReady` 에서 `require` 하지 않는다 (시작이 0.3~1.5초 늦어진다). 로그인은 창이 뜬 뒤 미리 갱신하고, 그동안은 처리 중인 요청으로 센다 (refresh 토큰이 바뀌는 사이에 런처가 스스로 다시 시작하지 않게). 가져올 설정 찾기(`import:find`)와 썸네일(`screenshots:thumbnail`)은 화면에 보일 때만 청한다.
- **그림 복사**: Electron 45 의 `clipboard` 에는 `writeImage` 가 없다. `clipboard.write([new ClipboardItem({ 'image/png': Blob })])` 를 쓴다.
- **Minecraft·Fabric 로더·Java 버전을 올릴 때**는 `constants.js` 의 버전 표(`VERSIONS`)에서 그 버전의 항목을 고친다: `versionJson`, `javaRuntime`, `fabricLibraries`(Fabric 라이브러리의 이름과 sha1 포함), `fabricApi`. 버전 하나를 올릴 때 다른 버전의 항목은 건드리지 않는다. 새 Minecraft 버전을 더할 때는 `SUPPORTED_MINECRAFT` 에도 넣는다. 그리고 `constants.test.js` 가 실제 서버(Mojang, Fabric 메타, Fabric Maven)와 맞는지 확인한다. 새 Minecraft 버전은 `launcher/src/main/options-upgrade.js` 의 `GAMES` 에도(데이터 버전, 키 이름 계열, 그 게임의 options DataFixer 목록) 더하고, 그 버전의 키 이름이 다르면 `launcher/src/main/key-names.js` 의 키 이름 표도 고친다 (`options-upgrade.test.js` 가 `GAMES` 가 `SUPPORTED_MINECRAFT` 와 같은 버전을 갖는지 확인한다).
- **옵티파인 새 판을 더할 때**는 버전 표의 그 버전 `optifine` 항목(`build`, `fileName`, `size`, `sha1`, `libraryDigest`)을 고친다. 값은 optifine.net 에서 파일을 받아 진짜 Patcher(`java -cp <옵티파인 jar> optifine.Patcher <바닐라 client.jar> <옵티파인 jar> <결과 jar>`)를 한 번 돌려 얻는다. sha1 과 크기는 받은 jar 에서, `libraryDigest`(결과 jar 의 항목 이름·CRC32·크기로 만든 내용 지문)는 결과 jar 에서 얻고 (결과 jar 자체의 sha1 은 실행할 때마다 다르다), `optifine.js` 의 `contentDigest` 로 계산한다. 26.3 과 26.4 는 정식판이 나오기 전까지 `null`. 정식판이 없는 버전도 옵티파인 프로필은 만들 수 있고(프로필 카드에 "정식판 대기 중"), 플레이·설치 복구 등 옵티파인 파일이 필요한 일은 `OPTIFINE_UNSUPPORTED` 로 거절한다. 그 판을 더한 런처 업데이트부터 같은 프로필로 플레이할 수 있다 (옮기기·변환 없음). 새 판은 런처 업데이트로 더한다.
- **버전을 올릴 때 고칠 곳**: `mod/gradle.properties`, `mod-26.3/gradle.properties`, `mod-26.4/gradle.properties`, `mod-1.20.1/gradle.properties`(모두 `mod_version`. 넷은 같은 번호를 쓰고, 런처만 바뀐 릴리스에도 올린다), `launcher/package.json` 과 `package-lock.json`(맨 위 두 군데), `launcher/src/main/constants.js`(`USER_AGENT`), `launcher/test/unit/http.test.js`, (Minecraft 판을 바꿀 때만) 버전 표의 그 버전 항목과 `constants.test.js`, `launcher/src/main/patch-notes.json`(맨 위에 새 버전 항목을 더한다. 첫 항목의 버전이 `package.json` 과 다르면 `patch-notes.test.js` 가 실패한다), `README.md` 의 파일 이름.
- **electron-builder 버전은 고정**돼 있다. `scripts/build-win.js` 가 내부 모듈을 건드려 Wine 없이 설치 파일을 만들기 때문이다. 올리려면 빌드 스크립트를 함께 확인한다.
- **Loom**: `mod/` 는 1.13.x 를 쓴다. 더 새 Loom 은 Java 25 를 요구한다. `mod-26.3/` 와 `mod-26.4/` 는 Java 25 로 Loom 1.19.7 을 쓴다. `mod-1.20.1/` 은 Loom 1.13.6 에 JDK 21 로 빌드하고 `release 17` 로 컴파일한다.

## 새 버전 내기

1. 패치노트(`patch-notes.json`)를 먼저 쓰고, 위 "버전을 올릴 때 고칠 곳"을 모두 고친다.
2. `mod/` 와 `mod-1.20.1/` (JDK 21), `mod-26.3/` 과 `mod-26.4/` (JDK 25)에서 각각 `./gradlew build`, 게임 테스트(CI) 통과 확인.
3. `launcher/` 에서 `npm test`, `npm run build:win`.
4. GitHub 저장소 `lhj080902/cafeteria` 에 `v<버전>` 태그로 릴리스를 만들고 `launcher/dist/` 의 세 파일을 **이름 그대로** 올린다:
   `Cafeteria-Setup-<버전>.exe`, `Cafeteria-Setup-<버전>.exe.blockmap`, `latest.yml`

```bash
gh release create v1.2.3 --repo lhj080902/cafeteria --title "Cafeteria 1.2.3" --notes "..." launcher/dist/Cafeteria-Setup-1.2.3.exe launcher/dist/Cafeteria-Setup-1.2.3.exe.blockmap launcher/dist/latest.yml
```

설치된 런처는 이 릴리스의 `latest.yml` 을 보고 자동으로 업데이트한다. 세 파일 중 하나라도 빠지거나 이름이 다르면 업데이트가 되지 않는다.
