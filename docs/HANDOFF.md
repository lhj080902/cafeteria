# Cafeteria 인수인계 (2026-12-28 기준)

Claude Code 클라우드 세션에서 만든 작업을 로컬(Claude Code CLI)로 넘기기 위한 문서다.
코드 규칙과 명령어는 저장소 루트의 `CLAUDE.md`, 사용자용 설명은 `README.md` 에 있다. 여기에는 **지금 상태, 남은 일, 왜 이렇게 만들었는지**만 적는다.

## 1. 지금 상태

### 지금 하던 작업 (2026-12-28, 클라우드 세션에서 CLI 로 넘김)

**브랜치 `feature/2.8.0`** 에 2.8.0 이 있다. `main` 에는 합치지 않았고 릴리스도 하지 않았다 (최신 릴리스는 2.7.1). 코드·문서·패치노트·버전 번호(2.8.0)는 모두 이 브랜치에 커밋돼 있고, 커밋하지 않고 남긴 것은 없다.

들어 있는 것 (자세한 것은 5번 "2.8.0 의 모드"):
- "3D 모델 빨리 그리기" (`item_models`, 26.3 · 26.4 · 26.4.1, **기본 꺼짐**, 설정 → 기타)
- 히트박스의 "장식 제외" (`hitbox_skip_decorations`, 다섯 버전 모두, 기본 켜짐)
- 런처가 시험판 모드(`cafeteria-fps-test`)를 겹치는 모드로 보고 꺼 둠

이어서 할 일:
1. **CI 확인.** 코드의 마지막 커밋은 `db87c1f` 다 (그 뒤는 문서만 바꿔서 CI 가 새로 돌지 않는다). `gh run list --branch feature/2.8.0` 로 본다. 이 글을 쓸 때 1.21.4(`52228113184`)와 26.3(`52228112913`)은 통과했고, 26.4(`52228112905`), 1.20.1(`52228112918`), 런처(`52228112936`)는 도는 중이었다.
2. **런처 실행의 "실행 확인 1.20.1 fabric (Windows)" 가 실패해 있다.** 우리 코드를 컴파일하기 전에 Gradle 이 `org.jetbrains.kotlin:kotlin-metadata-jvm:2.4.10` (Loom 1.19.7 이 쓴다)을 세 저장소 모두에서 찾지 못해 멈췄다. 그 실행이 끝난 뒤 `gh run rerun 52228112936 --failed` 로 다시 돌린다. 되풀이되면 Gradle 캐시를 의심한다 (`CLAUDE.md` 의 429 항목과 비슷하게).
3. **사용자의 인게임 확인을 기다린다.** 서버(도스온라인)가 닫혀 로비에서만 쟀다. 사용자는 시험판 jar 를 갖고 있다: 사람이 많은 곳에서 `/cafefps test`, 이상하면 `/cafefps off`. 봐 달라고 한 것: 싸우는 동안 무기·모자·가구가 깜빡이거나 안 보이거나 색이 이상하지 않은지.
4. 인게임에서 문제가 없으면 **기본값을 켜짐으로 바꿀지 사용자에게 묻는다** (릴리스하기 전에 정해야 한다. 까닭은 아래 2.8.0 항목).
5. **합치기와 릴리스는 사용자가 하자고 한 뒤에** `CLAUDE.md` 의 "새 버전 내기"대로 한다. 클라우드 세션은 릴리스를 만들 권한이 없었다 (`gh release create` 가 403). 로컬 CLI 는 사용자의 `gh` 로그인으로 한다.

사용자가 정한 것 (이번 작업):
- 하기로 한 것은 3D 모델 빨리 그리기와 히트박스 정리 둘. **멀리 있는 3D 장식 줄이기는 하지 않는다** ("3번은 사실 할필요는 없을것같아").
- 켜고 끄는 기능으로 넣는다 ("on/off 기능으로 해서 런처 자체 모드에 추가해야할듯", "혹시 모르잖아 어떤 버그가 터질지"). 기본을 꺼 둔 것은 이 말을 듣고 Claude 가 정한 것이고 사용자에게 그렇게 알렸다.

도움이 되는 것:
- 시험판의 소스는 `62e6ef1` 의 `experiments/fps-26.4.1/` 에만 있다 (`git show 62e6ef1:experiments/fps-26.4.1/README.md`). `/cafefps` 명령어는 시험판에만 있고 정식판에는 없다. 이 브랜치를 한 커밋으로 뭉쳐(squash) 합치면 잃으므로 그냥 합친다.
- `ItemModelTest` 만 돌리려면 그 판의 `src/gametest/resources/fabric.mod.json` 에서 다른 진입점을 잠시 빼고 `runProductionClientGameTest` 를 돌린다 (소프트웨어 GL 로 1~2분). 되돌리는 것을 잊지 않는다.
- 런처 2.7.1 은 `mods` 폴더에 손으로 넣은 다른 번호의 `cafeteria-client-….jar` 를 플레이할 때 지운다. 정식판을 실제 PC 에서 시험하려면 런처째로 빌드해서 설치해야 한다.

### 버전마다의 기록

- 저장소: https://github.com/lhj080902/cafeteria (`main`, 공개)
- **사용자가 실제 Windows 에서 확인한 것 (2026-12-11)**: FastPack(실제 서버), 런처 자동 업데이트, 따로 뜨는 창(스크린샷·패치노트·설정), 멘션 알림 소리, 옛 `.cafeteria` 를 프로필로 옮기기, 스킨·망토 바꾸기가 잘 작동한다고 사용자가 알려 줬다 (발언: "fastpack이랑, 자동업데이트, 따로뜨는 창, 멘션 알림소리, 프로필 옮기는거, 스킨, 망토바꾸기 다 잘 작동되는데"). 항목별 세부는 따로 확인받지 않았다 (3번 표). 26.3·26.4 의 실제 확인은 사용자가 나중에 한다 (4번 19).
- **사용자가 모든 기능을 테스트해 보고 별 문제가 없어 보인다고 알려 줬다 (2026-12-23, 그때 최신은 2.5.3)** (발언: "모든 기능을 테스트해본 결과 별 문제가 없는것으로 보임"). 항목마다 따로 확인받은 것은 아니어서 3번 표와 4번의 "확인하지 못한 것"은 그대로 둔다.
- **다음에 할 일 (2026-12-24)**: 사용자가 미뤄 둔 것 가운데 콤보 HUD(4번 37)와 `fix/flaky-tests` 의 고침은 2.6.2 에 넣었다. 남은 차례: ① 내가 맞은 거리 표시 (4번 39) → ② 문의와 개발자 메시지함 (4번 25. 맨 나중. 설계와 계획은 써 두었고 저장소에는 올리지 않았다). **1.8.9 판과 1.12.2 판(4번 17)은 만들지 않게 될 수도 있다** (사용자 2026-12-24: "아마 우리가 말했떤 버전들은 제작 폐기될수도 있을것같음"). 사용자가 하자고 하기 전에는 시작하지 않는다.
- **2.8.0 은 `feature/2.8.0` 에 준비돼 있고 아직 릴리스하지 않았다** (2026-12-28). 모드: **"3D 모델 빨리 그리기" 기능**(26.3 · 26.4 · 26.4.1, **기본 꺼짐**), 히트박스의 "장식 제외" 설정(다섯 버전 모두, 기본 켜짐). 런처: 시험판 모드(id `cafeteria-fps-test`)를 겹치는 모드로 다룬다. 사용자가 3D 리소스팩 서버(도스온라인)에서 사람이 많으면 160 FPS 가 50~110 으로 떨어진다고 해서 시작했다. 26.4.1 시험판을 먼저 따로 내어 실제 PC(사용자의 것이 아닌 GTX 1660, Vulkan)에서 98 → 143 FPS 를 확인한 뒤 옮겼다. **그것은 서버의 로비에서만 잰 것이다** (서버가 닫혀 있었다). 사용자가 인게임을 아직 못 봤고 버그가 걱정된다고 해서 켜고 끄는 기능으로 만들고 기본을 꺼 두었다. 인게임에서 확인되면 릴리스하기 전에 기본을 켬으로 바꿀지 사용자에게 묻는다 (`ItemModelsModule` 의 생성자, `ItemModelTest`, 패치노트, README). 꺼짐으로 릴리스한 뒤에는 사람마다 꺼짐이 저장되므로 기본값만 바꿔서는 켜지지 않는다. 5번 "2.8.0 의 모드".
- **2.7.1 은 2026-12-25 에 릴리스했다** (`fix/2.7.1` 을 `main` 에 합치고 태그 `v2.7.1`). 모드(다섯 버전 모두): **화면 밖에 있는 체력바와 글자, 카메라 바로 앞(0.5칸 안)의 체력바를 그리지 않는다.** 사람이 많은 서버에서 보라색 가로줄이 한 프레임씩 깜빡이고, 가끔 체력바가 화면 전체를 덮으며 번쩍이던 것의 원인이었다 (5번 "1.5.0 의 체력바"). 런처는 번호와 패치노트만 바뀌었다. 자동 테스트로만 확인했다 (3번). 잠수크래프트의 단위 테스트 `ApiTest.goneTokenIsDeleted` 도 고쳤다: 토큰 파일이 지워진 바로 뒤에 들어가는 알림을 기다리지 않고 견줘서, 태그 `v2.7.0` 의 26.4 실행(`51621672762`)이 그것으로 떨어졌다 (모드의 코드는 문제가 없었다).
- **2.7.0 은 2026-12-25 에 릴리스했다** (`feature/2.7.0` 을 `main` 에 합치고 태그 `v2.7.0`). 모드(다섯 버전 모두): **잠수크래프트 연동 모드 1.0.1 을 내장했다** (5번 "2.7.0 의 모드"), Esc 메뉴의 [서버 목록](S) 을 [Cafeteria](C) 바로 아래로. 런처: 독립 잠수크래프트 모드(id `jamsucraft`)를 겹치는 모드로 다룬다.
- **2.6.3 은 2026-12-24 에 릴리스했다** (`feature/2.6.3` 을 `main` 에 합치고 태그 `v2.6.3`). 모드(다섯 버전 모두): **콤보가 이어지는 시간도 콤보 HUD 의 "유지 시간" 을 따라간다** (2.6.2 에서는 띄워 두는 시간만 정했고 세는 시간은 3초로 고정이었다. 사용자에게 물은 답: "당연히 글엏게 해야지"). 런처는 번호와 패치노트만 바뀌었다. 자세한 것은 5번 "2.6.2 의 모드"의 유지 시간. 자동 테스트로만 확인했다 (3번).
- **2.6.2 는 2026-12-24 에 릴리스했다** (`feature/2.6.2` 를 `main` 에 합치고 태그 `v2.6.2`). 모드(다섯 버전 모두): 콤보와 리치 HUD 의 **유지 시간**(0.5~10초, 오른쪽 끝은 무기한. 4번 37), Esc 메뉴의 **[서버 목록] 도 [Cafeteria] 옆의 작은 버튼**(글자 "S")으로 (사용자 결정: "esc 메뉴에서 서버 목록도 그렇게 옮기는걸로 하자"), 배치 화면의 작은 고침 둘(4번 36 의 (나)·(라)). 런처: [재시작해서 설치] 가 가끔 사라지던 것(`updateSeq`). 자세한 것은 5번 "2.6.2 의 모드"와 "2.6.2 의 런처". 자동 테스트로만 확인했다 (3번).
- **2.6.1 은 2026-12-24 에 릴리스했다** (`feature/2.6.1` 을 `main` 에 합치고 태그 `v2.6.1`). 모드(26.3 · 26.4 · 26.4.1): Sodium 과 함께 쓸 때 **비디오 설정을 누르면 게임이 꺼지던 것**을 고쳤다 (사용자 제보: "26.4 버전 이후로 계속 비디오설정 들어가면 튕기던데"). 서버 리소스팩이 설정 이름 하나를 그림 글자로 바꿔 둔 것을 Sodium 의 설정 검색이 견디지 못한 것이다 (5번 "2.6.1 의 모드"). 모드(다섯 버전 모두): **"포화도 바로 반영"(`saturation_estimate`)을 지웠다** (사용자 요청: "배고픔 관련 모드가 있는데 그거 작동 안하는걸로 알거든? 더미파일일텐데 그거 지워줘"). 런처의 코드는 바꾸지 않았고 번호만 올렸다. 실제 PC 에서는 확인하지 못했다 (4번 38 의 (마)).
- **2.6.0 은 2026-12-24 에 릴리스했다** (`feature/2.6.0` 을 `main` 에 합치고 태그 `v2.6.0`). 모드: **26.4.1 판** (`mod-26.4/` 가 26.4 와 26.4.1 의 jar 를 하나씩 만든다. 코드는 26.4 와 같다). 다른 판의 모드 코드는 바꾸지 않았고 `mod_version` 만 올렸다. 런처: 26.4.1 프로필(Fabric·바닐라. 설치 파일에 jar 다섯), **계정 전환**(Microsoft 계정 여럿), 설정 창의 설정 가져오기에서 **적용할 프로필 선택**과 [다른 프로필에서 가져오기]. 자세한 것은 5번 "2.6.0 의 26.4.1", "2.6.0 의 런처: 계정 전환", "2.6.0 의 런처: 설정 창의 프로필 선택". 자동 테스트로만 확인했고, 실제 계정 둘과 실제 PC 의 26.4.1 은 확인하지 못했다 (3번, 4번 38).
- **2.5.3 은 2026-12-19 에 릴리스했다** (`main` 에서 딴 `feature/2.5.3` 을 `main` 에 합치고 태그 `v2.5.3`. 사용자가 이것 하나만 먼저 내 달라고 했다). 모드(네 트리 모두): Esc 메뉴의 [Cafeteria] 가 바닐라 버튼 묶음 아래 한 줄이라서 맨 아래의 [연결 끊기]·[저장하고 나가기] 를 누르려다 잘못 눌렀다. 이제 [게임으로 돌아가기] 오른쪽의 20x20 정사각형(글자 "C", 마우스를 올리면 "Cafeteria")이다 (`gui/PauseButtons`, `testPauseButtons`). [서버 목록] 은 묶음 아래 줄의 왼쪽 칸 그대로 뒀다 (2.6.2 에서 [Cafeteria] 옆으로 옮겼다). 같은 날 만든 `fix/flaky-tests` 브랜치(흔들리던 검사 둘의 고침, 4번 36 의 (나)·(라))는 이 릴리스에 넣지 않았다 (2.6.2 에 넣었다). 네 트리의 게임 테스트와 런처 검사는 GitHub Actions 에서 통과했다 (26.4 의 Sodium 작업은 게임 에셋 내려받기가 네트워크로 실패해서 그 작업만 한 번 다시 돌렸다). **확인하지 못한 것**: 실제 PC 의 게임에서 본 버튼 모양, 2.5.2 에서 2.5.3 으로의 자동 업데이트.
- **2.5.2 는 2026-12-19 에 릴리스했다** (`feature/2.5.1` 을 `main` 에 합치고 태그 `v2.5.2`). 모드(네 트리 모두): Ixeris 모드와 함께 쓰면 한/영 키를 눌러도 입력칸의 한/A 표시가 가끔 바뀌지 않던 것을 고쳤다 (5번 "Ixeris 와 윈도우 입력기"). 자동 테스트로만 확인했고, 실제 PC 에서는 사용자가 문제가 없어진 것 같다고 알려 줬다 (2026-12-24, 3번).
- **2.5.1 은 2026-12-19 에 릴리스했다** (`feature/2.5.1` 을 `main` 에 합치고(`60f7a06`, 게임 테스트 고침 `aa6b800`·`4fa5917`) 태그 `v2.5.1`). 모드(네 트리 모두): 인게임 화면 정리(4번 34. HUD 배치 화면의 앞뒤 차례(우클릭 메뉴, PageUp·PageDown)와 조작법 판, [+ 추가] 를 뺀 같은 폭의 버튼 셋, 한 줄에 설정 하나인 세부 설정 화면, 기능 목록의 스위치와 칸 폭, 짧은 움직임). 자동 테스트로만 확인했다 (3번). 남긴 작은 빈틈은 4번 36.
- **2.5.0 은 2026-12-19 에 릴리스했다** (`release/2.5.0` 을 `main` 에 합치고(`aa4984c`) 태그 `v2.5.0`). 모드(네 트리 모두): 공통 코드 합치기(네 판의 같은 코드를 `shared/`·`shared-1x/`·`shared-26/` 한 벌로. 동작은 그대로이고 아주 작은 차이 세 가지는 5번 "공통 코드 합치기"), 갑옷 HUD 의 바닐라 내구도 막대(쿨다운 중인 아이템의 어두운 덮개도 함께)와 왼손 줄. 런처: 말과 배치 정리(모드팩, 프로필 카드의 [⋯], 내 모드·모드 찾기의 프로필 칸, 설정의 폴더 칸, [변경 취소]), 켜 둔 동안 한 시간마다 새 버전 확인, 짧은 움직임, 낱말 가운데 줄바꿈 막기. 자세한 것은 5번 "2.5.0 의 모드: 갑옷 HUD"와 "2.5.0 의 런처".
- **2.4.0 은 2026-12-18 에 릴리스했다** (`feature/2.4.0` 을 `main` 에 합치고(`7174fa1`) 태그 `v2.4.0`). 모드(네 트리 모두): 전체 스위치(Cafeteria 를 한 번에 켜고 끄기), 설정 화면들의 공통 틀과 편의성, 배치 화면의 되돌리기와 [+ 추가], Esc 메뉴의 버튼, 스코어보드·보스바 숨기기, HUD 모아 그리기. 런처: Cafeteria 모드를 프로필마다 끄기, 내 모드의 찾기와 한꺼번에 켜고 끄기, 지우기는 휴지통으로, 프로필 카드의 [플레이], 알림 모양, 시작 속도. 갑옷 HUD 의 기본 자리가 바뀌어서, 옮긴 적이 없는 사람은 업데이트하면 자리가 달라진다. 자세한 것은 5번 "2.4.0 의 모드"와 "2.4.0 의 런처", 남은 일은 4번 30과 31.
- **2.3.1 은 2026-12-17 에 릴리스했다** (`feature/2.3.1` 을 `main` 에 합치고(`4610b0e`) 태그 `v2.3.1`). 모드(네 트리 모두): 서버 리소스팩 적용에 1분 넘게 걸리던 원인을 고쳤다 (느린 PC 의 5~10분도 같은 원인인지는 확인하지 못했다. 4번 27). 원인은 FastPack 이 아니라 바닐라가 팩의 목록과 글꼴을 읽는 방법이었고, FastPack 은 그 다시 읽기를 필요 없이 더 하게 만들고 있었다. 런처: 알림이 홈의 [플레이] 를 덮어 누를 수 없던 것 고침. 자세한 것은 5번 "2.3.1 의 모드: 리소스팩 빨리 읽기".
- **2.3.0 은 2026-12-11 에 릴리스했다** (`feature/2.3.0` 을 `main` 에 합치고(`f49c399`) 태그 `v2.3.0`). 모드: **1.20.1 판 Cafeteria**(`mod-1.20.1/`, 겉날개 스왑 없음. 1.20.1 의 FastPack 은 서버 팩 하나이고, 마지막 검토에서 받는 도중에 나간 서버의 팩이 나중에 다 받아져도 기록하거나 남기지 않게 고쳤다). 런처: 1.20.1 Fabric 프로필에 `+1.20.1` jar 를 넣음(설치 파일에 jar 넷. 이미 있던 1.20.1 Fabric 프로필도 다음 플레이부터), 1.20.1 프로필의 독립 FastPack 도 꺼짐. `mod/`·`mod-26.3/`·`mod-26.4/` 의 코드는 바꾸지 않았고 `mod_version` 만 2.3.0 으로 올렸다. 자세한 것은 5번 "2.3.0 의 모드: 1.20.1 판", 남은 일은 4번 23.
- **2.2.1 은 2026-12-11 에 릴리스했다** (`feature/2.3.0` 을 `main` 에 합치고(`9d943f6`) 태그 `v2.2.1`). 런처: 프로필끼리 설정 가져오기에 모드 옮기기(버전이 다르면 Modrinth 에서 받는 버전에 맞는 파일만), 버전이 다른 모드 묶음 적용, 설정 백업과 프로필 카드의 [설정 되돌리기](`settings-backups.js`), 가져오기 창의 `보내는 → 받는` 표시와 [방향 바꾸기], 다른 버전끼리 `options.txt` 합치기(`options-upgrade.js`, `key-names.js`), 다른 클라이언트 가져오기의 `options.txt` 합치기, 정식판이 없는 버전(26.3·26.4)의 옵티파인 프로필. 모드: 26.4 표지판의 꽉 찬 줄 고침(`mod-26.4/`). `mod/` 와 `mod-26.3/` 의 코드는 바꾸지 않았고 `mod_version` 만 2.2.1 로 올렸다. **1.20.1 의 Cafeteria 모드는 아직 없다** (2.3.0). 자세한 것은 5번 "2.2.1 의 런처: 모드 옮기기", "2.2.1 의 런처: 다른 버전끼리 설정 합치기"와 4번 20.
- **2.2.0 은 2026-12-11 에 릴리스했다** (`feature/mod-26.4` 를 `main` 에 합치고(`b9544d7`) 태그 `v2.2.0`). 모드: **26.4 판 Cafeteria 모드(`mod-26.4/`)** — `mod-26.3/`(`3a5261d`)을 복사해 26.4 에 맞게 고쳤고 26.3 의 기능을 모두 갖는다. 런처: 26.4 프로필(Fabric·바닐라)에 `+26.4` jar 를 넣고, 설치 파일에는 jar 가 셋(`+1.21.4`, `+26.3`, `+26.4`) 들어간다 (`scripts/copy-mod.js`). 26.4 용 옵티파인 정식판은 없어서 26.4 프로필은 옵티파인을 고를 수 없다. **1.20.1 의 Cafeteria 모드는 아직 없다.** `mod/` 와 `mod-26.3/` 의 코드는 바꾸지 않았고 `gradle.properties` 의 `mod_version` 만 2.2.0 으로 올렸다. 자세한 것은 5번 "2.2.0 의 모드: 26.4 판"과 4번 17번.
- **2.1.0 은 2026-12-10 에 릴리스했다** (`feature/mod-26.3` 을 `main` 에 합치고(`2761c42`) 태그 `v2.1.0`). 모드: **26.3 판 Cafeteria 모드(`mod-26.3/`)** — 2.0.0 까지의 `mod/` 기능을 모두 옮겼다 (핫바 빠른 변경, 겉날개 스왑 포함). 런처: 26.3 프로필(Fabric)에 `+26.3` jar 를 넣고, 설치 파일에는 jar 가 둘(`+1.21.4`, `+26.3`) 들어간다 (`scripts/copy-mod.js`). **1.20.1 의 Cafeteria 모드는 아직 없다.** 자세한 것은 5번 "2.1.0 의 모드: 26.3 판"과 4번 19번.
- **2.0.0 은 2026-12-10 에 릴리스했다** (`feature/2.0.0` 을 `main` 에 합치고(`14a1be1`) 태그 `v2.0.0`). 런처: **프로필**(Minecraft 1.20.1 · 1.21.4 · 26.3 × 로더 Fabric · 바닐라 · 옵티파인, 프로필마다 폴더가 따로), 예전 `.cafeteria` 를 `1.21.4 Fabric` 프로필로 옮기기, 프로필끼리 클라이언트 설정 가져오기, 스크린샷 창의 프로필 폴더 탐색, 옵티파인, "모드 프로필"을 "모드 묶음"으로 바꾼 화면 문구, Windows CI 실행 확인(`launch-smoke`). 모드: 핫바 빠른 변경(`hotbar_cycle`), 겉날개 스왑(`elytra_swap`). **26.3·1.20.1 의 Cafeteria 모드는 2.0.0 에 없다** (26.3 은 2.1.0). 자세한 것은 5번 "2.0.0 의 런처: 프로필"과 4번 "2.0.0 실제 확인".
  - **2.0.0 을 내린 뒤 1.x 로 되돌릴 수 없다.** 처음 켤 때 옮기기를 마치면 데이터는 `profiles/1.21.4-fabric/` 에 있어서, 1.x 런처는 거의 빈 `%APPDATA%\.cafeteria` 를 본다 (설정에 게임 폴더를 따로 정해 둔 사람은 옮기지 않으므로 상관없다). 1.9.1 을 손으로 다시 설치하면 빈 게임이 보이고, 그 1.x 가 루트 폴더에 새로 만든 파일은 다시 2.0.x 로 올려도 어느 프로필에도 들지 않고 남는다. electron-updater 는 낮은 버전으로 내려가지 않는다. 그래서 2.0.0 에 문제가 생기면 **복구는 언제나 프로필을 계속 읽는 2.0.1 을 앞으로 내는 것**이고, 1.x 빌드를 더 높은 번호로 다시 내지 않는다.
- **1.9.1 은 2026-12-05 에 릴리스했다** (`feature/1.9.1` 을 `main` 에 빨리 감기로 합치고 태그 `v1.9.1`). 모드: 모듈 세부 설정 화면의 키 버튼, 오른쪽 Shift 배치 화면에서 채팅 검색칸 옮기기, 배치 화면 버튼과 걸친 HUD 요소의 규칙. 런처: 스크린샷·패치노트·설정을 따로 뜨는 창으로, 공식 런처에 등록한 스킨 가져오기, 저장하지 않은 설정 창이 있으면 플레이 미루기. 자동 테스트(GitHub Actions)로만 확인했다. 아래 "1.9.1 의 ..." 항목과 3번 표 참고.
- **1.9.0 은 2026-12-05 에 릴리스했다** (`feature/1.9.0` 을 `main` 에 빨리 감기로 합치고 태그 `v1.9.0`). 자동 테스트(GitHub Actions)로만 확인했고, 실제 계정의 스킨 적용, Windows 에서의 새 화면과 한글 입력, 1.8.12 → 1.9.0 자동 업데이트는 확인하지 못했다. 내용은 모드의 채팅 검색(`chat_search`)과 런처 화면 개편(스킨 탭, 패치노트, 설정 페이지, 아래쪽 세 칸 버튼). 아래 "1.9.0 의 ..." 항목과 3번 표 참고.
- 릴리스된 최신 버전: **2.7.1** (모드와 런처가 같은 번호를 쓴다)
- 릴리스: [v2.7.1](https://github.com/lhj080902/cafeteria/releases/tag/v2.7.1) – `Cafeteria-Setup-2.7.1.exe`, `.blockmap`, `latest.yml` 세 파일. 이전: [v2.7.0](https://github.com/lhj080902/cafeteria/releases/tag/v2.7.0), [v2.6.3](https://github.com/lhj080902/cafeteria/releases/tag/v2.6.3), [v2.6.2](https://github.com/lhj080902/cafeteria/releases/tag/v2.6.2), [v2.6.1](https://github.com/lhj080902/cafeteria/releases/tag/v2.6.1), [v2.6.0](https://github.com/lhj080902/cafeteria/releases/tag/v2.6.0), [v2.5.3](https://github.com/lhj080902/cafeteria/releases/tag/v2.5.3), [v2.5.2](https://github.com/lhj080902/cafeteria/releases/tag/v2.5.2), [v2.5.1](https://github.com/lhj080902/cafeteria/releases/tag/v2.5.1), [v2.5.0](https://github.com/lhj080902/cafeteria/releases/tag/v2.5.0), [v2.4.0](https://github.com/lhj080902/cafeteria/releases/tag/v2.4.0), [v2.3.1](https://github.com/lhj080902/cafeteria/releases/tag/v2.3.1), [v2.3.0](https://github.com/lhj080902/cafeteria/releases/tag/v2.3.0), [v2.2.1](https://github.com/lhj080902/cafeteria/releases/tag/v2.2.1), [v2.2.0](https://github.com/lhj080902/cafeteria/releases/tag/v2.2.0), [v2.1.0](https://github.com/lhj080902/cafeteria/releases/tag/v2.1.0), [v2.0.0](https://github.com/lhj080902/cafeteria/releases/tag/v2.0.0), [v1.9.1](https://github.com/lhj080902/cafeteria/releases/tag/v1.9.1), [v1.9.0](https://github.com/lhj080902/cafeteria/releases/tag/v1.9.0), [v1.8.12](https://github.com/lhj080902/cafeteria/releases/tag/v1.8.12), [v1.8.11](https://github.com/lhj080902/cafeteria/releases/tag/v1.8.11), [v1.8.10](https://github.com/lhj080902/cafeteria/releases/tag/v1.8.10), [v1.8.9](https://github.com/lhj080902/cafeteria/releases/tag/v1.8.9), [v1.8.8](https://github.com/lhj080902/cafeteria/releases/tag/v1.8.8), [v1.8.7](https://github.com/lhj080902/cafeteria/releases/tag/v1.8.7), [v1.8.6](https://github.com/lhj080902/cafeteria/releases/tag/v1.8.6), [v1.8.5](https://github.com/lhj080902/cafeteria/releases/tag/v1.8.5), [v1.8.4](https://github.com/lhj080902/cafeteria/releases/tag/v1.8.4), [v1.8.3](https://github.com/lhj080902/cafeteria/releases/tag/v1.8.3), [v1.8.2](https://github.com/lhj080902/cafeteria/releases/tag/v1.8.2), [v1.8.1](https://github.com/lhj080902/cafeteria/releases/tag/v1.8.1), [v1.8.0](https://github.com/lhj080902/cafeteria/releases/tag/v1.8.0), [v1.7.1](https://github.com/lhj080902/cafeteria/releases/tag/v1.7.1), [v1.7.0](https://github.com/lhj080902/cafeteria/releases/tag/v1.7.0), [v1.6.1](https://github.com/lhj080902/cafeteria/releases/tag/v1.6.1), [v1.6.0](https://github.com/lhj080902/cafeteria/releases/tag/v1.6.0), [v1.5.0](https://github.com/lhj080902/cafeteria/releases/tag/v1.5.0), [v1.4.0](https://github.com/lhj080902/cafeteria/releases/tag/v1.4.0) – `Cafeteria-Setup-1.4.0.exe`, `.blockmap`, `latest.yml` 세 파일이 올라가 있다. 릴리스에서 받은 `latest.yml` 이 빌드 결과와 같고, 그 해시·크기가 설치 파일과 일치하며, 올라간 세 파일의 sha256 이 빌드 결과와 같은 것을 확인했다. ([v1.3.0](https://github.com/lhj080902/cafeteria/releases/tag/v1.3.0) 도 같은 확인을 했다)
- **1.3.0 은 2026-11-24 에 릴리스했다.** 런처 안 Microsoft 로그인과 게임 바로 실행을 넣었고, 모드 코드는 바뀌지 않았다(번호만 맞춤). 같은 날 실제 Windows PC 에서 로그인, 게임 실행, 1.2.2 설치본의 자동 업데이트를 확인했다(3번 표). 태그 `v1.3.0` 은 `main` 의 `6021fde` 이고, 설치 파일은 그 바로 앞 커밋 `9d5f98f` 에서 빌드했다. 두 커밋의 차이는 게임 테스트 소스(`src/gametest`) 한 줄뿐이고 배포용 jar 와 런처에는 들어가지 않는다.
- **1.4.0 은 2026-11-25 에 릴리스했다.** 모드에 두 가지가 들어갔다. HUD 편집 개선(꼭짓점을 끌어 1% 단위로 크기 조절, 타이틀·스코어보드·보스바 위치·크기, 채팅 배율)과 안개 제거(`no_fog`: 거리 안개, 물속, 용암 속). 런처 코드는 바뀌지 않았다(번호만 맞춤). 게임 테스트는 GitHub Actions 에서 통과했고, HUD 편집 쪽은 Windows 개발 PC 에서도 통과했다. **안개 제거는 Windows 에서 돌린 적이 없다** (3번 표). 사용자가 실제로 플레이하며 새 기능을 써 본 적은 아직 없다. 사용자가 안개 제거까지 넣어 1.4.0 으로 한 번에 릴리스하기로 정했다. 태그 `v1.4.0` 은 `main` 의 `04ad109` 이고, 설치 파일도 그 커밋에서 빌드했다 (GitHub Actions 네 작업이 그 커밋에서 통과한 뒤에 올렸다). **설치해 둔 1.3.0 이 1.4.0 으로 자동 업데이트되는 것은 확인하지 못했다.**
- **1.8.5 은 2026-12-02 에 릴리스했다.** 스크린샷 지우기(위 표). 휴지통으로 옮기는 것은 E2E 에서 하지 않는다(CI 리눅스에 휴지통이 없을 수 있음, 취소 경로만 확인).
- **1.8.6 은 2026-12-02 에 릴리스했다.** 한글 채팅 쌍자음을 글자의 대소문자가 아니라 실제 Shift 상태로 정한다(Caps Lock 이 켜져 있으면 Shift 없이 ㄲ·ㅃ 가 들어가던 문제). 글자 HUD(FPS·CPS·핑·리치·콤보)도 좌표처럼 지금 글자 폭에 맞춰 양옆 여백을 줄였다.
- **1.8.8 은 2026-12-01 에 릴리스했다.** 포화도 바로 반영(`SaturationModule`, `saturation_estimate`, 켜짐. **2.6.1 에서 지웠다**): 사용자가 AppleSkin 의 포화도가 갱신되지 않는다고 함. 바닐라 서버는 배고픔 칸이 바뀌거나 포화도가 0 이 될 때만 `ClientboundSetHealthPacket` 을 보낸다. 이동 소모도는 서버(`ServerPlayer.checkMovementStatistics`)에서만 쌓이므로 모듈이 틱마다 위치 차이로 같은 규칙을 계산하고, 점프는 `LivingEntityMixin`, 공격은 `PlayerMixin`(`causeFoodExhaustion`), 체력 패킷의 회복(체력 1 당 6)·피해(0.1)는 `ClientPacketListenerMixin` 이 넣는다. 소모도 4 마다 내 `FoodData` 의 포화도를 직접 1 줄여서 AppleSkin 같은 다른 모드도 그 값을 그린다. 실제 서버에서 얼마나 맞는지는 확인하지 못했다. 서버 목록 버튼은 연결 끊기 대신 Mod Menu 의 "모드" 버튼(글자 `modmenu.title`)을 반으로 나눈 오른쪽으로 옮겼다(사용자 요청, 기본 REPLACE 방식에서 그 버튼은 폭 204). Mod Menu 가 없으면 왼쪽 위.
- **1.8.7 은 2026-12-02 에 릴리스했다.** 매크로 키로 마우스 가운데·엄지 버튼(GLFW 2~7)을 쓸 수 있다. 저장 형식은 `"mouse": true` 를 더한 것뿐이라 예전 설정도 그대로 읽힌다. 게임 중 서버 목록(`ServerListModule`, `server_list`): Esc 메뉴에 버튼, 고르면 나와서 바로 접속(`JoinMultiplayerScreenMixin` 이 `join` 을 가로챔). 실제 접속은 게임 테스트에서 하지 않는다(테스트 월드에서 나가게 되므로), 버튼·화면·믹스인 적용만 확인. 음식 배고픔 미리보기 내장 리소스팩(`resourcepacks/hunger_preview`, `ALWAYS_ENABLED` 라 끌 수 없고 순서만 바꿈). 언어 파일과 글꼴은 `mod/tools/hunger_preview.py` 가 바닐라 Foods/Items 소스와 언어 파일로 만든다(MC 버전을 올리면 다시 돌릴 것). 아이콘은 바닐라 `hud/food_full`·`food_half` 텍스처를 글꼴(U+E2F1, U+E2F2)로 불러 쓴다. **1.8.9 에서 이 팩은 뺐다** (서버 팩의 칭호 아이콘 글자와 겹쳐 닉네임 옆에 닭다리가 나왔고, 사용자가 필요 없다고 함).
- **1.8.4 은 2026-12-02 에 릴리스했다.** 스크린샷 탭 보기 개선(위 표).
- **1.8.3 은 2026-12-02 에 릴리스했다.** 포만도 표시를 내 실제 포화도만 따르게 되돌렸다(위 표).
- **1.8.2 은 2026-12-02 에 릴리스했다.** SoupVisuals 기능 깜빡임 수정(위 표). 함께 켜서 확인하지는 못했다(SoupVisuals 바이트코드의 ModuleSwitcher 를 보고 원인을 찾았다).
- **1.8.1 은 2026-12-02 에 릴리스했다.** 사용자가 오래된 스크린샷을 찾기 쉽게 정렬(최신순·오래된순)과 쪽 넘김을 요청했다. `screenshots:list` 는 `{offset, order}` 를 받는다(order 는 newest·oldest 만, 그 밖은 최신순).
- **1.8.0 은 2026-12-02 에 릴리스했다.** 모드와 런처 둘 다 바뀌었다(위 표). 런처의 스크린샷 끌어 놓기와 윈도우 입력기 끄기는 실제 Windows 에서 확인하지 못했다.
- **1.7.1 은 2026-12-01 에 릴리스했다.** 사용자가 포화도가 노란 네모로 나온다고 해서 AppleSkin 과 같은 모양(배고픔 아이콘 모양의 금색 테두리)으로 바꾸고, 늘어날 포화도 미리보기와 음식 툴팁을 더했다.
- **1.7.0 은 2026-12-01 에 릴리스했다.** 새 모듈 7개(포만도 표시, 탭 핑 숫자, 채팅 애니메이션, 한글 채팅, 매크로, 백그라운드 절약, 비 입자 줄이기)와 설정 화면 개선(사용 버튼, 사용자 지정 색상), 채팅 시간 줄바꿈 들여쓰기, 좌표 HUD 폭, 프리룩 보강, SoupVisuals 호환. 게임 테스트는 GitHub Actions 여섯 작업에서 통과. **SoupVisuals 를 실제로 함께 켜서 확인하지는 못했다** (저장소가 공개라 그 jar 를 CI 에 넣지 않았다. 바이트코드를 보고 겹치는 곳을 찾았다). 프리룩 문제(카메라는 멈추고 머리만 돎)는 SoupVisuals 의 마우스 회전 처리(`changeLookDirection` 을 직접 부름)가 원인으로 보고 `EntityMixin` 으로 막았다.
- **1.6.1 은 2026-12-01 에 릴리스했다.** 사용자가 1.6.0 을 써 보고 배치 화면 아래쪽 버튼이 핫바를 가린다고 해서, 버튼을 위쪽 안내문 아래로 옮겼다 (끄는 동안 숨김, 버튼 자리의 HUD 요소가 먼저 잡힘).
- **1.6.0 은 2026-12-01 에 릴리스했다.** 작업 브랜치 `feature/chat-healthbar` 를 `main` 에 앞으로 감기로 합쳤다. 모드: 메뉴 순서 바꾸기(배치 화면 먼저, [설정]으로 탭이 있는 모듈 목록), 전체 위치 초기화를 설정 안으로 옮기고 확인 창, 배치 화면의 선택 위치 초기화와 R 키, 서버를 나갔다 들어와도 무한 채팅 유지(구분선 한 줄), 체력바 높이 조정 범위 -3~+2. 런처 코드는 바뀌지 않았다. 게임 테스트는 GitHub Actions 여섯 작업에서 통과했고 Windows 실제 플레이는 확인하지 못했다. 1.5.0 런처가 1.6.0 을 스스로 설치하는지(버튼 없이)가 이 릴리스에서 처음 확인할 수 있는 것이다. 메뉴의 디자인 자체(바닐라 버튼 대신 Cafeteria 고유 모양)는 사용자가 다음에 하자고 했다.
- **1.5.0 은 2026-11-30 에 릴리스했다.** 작업 브랜치 `feature/1.5.0`(`main` 의 `2443773` 에서 갈라졌다)을 `main` 에 그대로 앞으로 감기(fast-forward)로 합쳤다. 설치 파일은 Windows 개발 PC 에서 이 문서 커밋 바로 앞의 코드로 빌드했고, 모드 코드의 마지막 커밋 `eae437b` 에서 GitHub Actions 게임 테스트 여섯 작업이 통과했다 (실행 `46426915146`). 빌드 직전 Windows 에서 `npm test` 298개 중 295 통과, 3 건너뜀. 독립 FastPack jar 를 지우는 것은 사용자가 1.5.0 을 설치한 뒤에 하기로 했다.
  - 모드에 들어간 것: 인벤토리 HUD, 컨테이너 미리보기, 체력바, FastPack 내장(서버 리소스팩 유지, 나눠 받기, 서버 팩 순서 변경), 멘션 알림, 게임 실행 표지 파일.
  - 런처에 들어간 것: 내려받은 업데이트를 스스로 설치, Cafeteria 설정 공유, 모드 프로필 내보내기·가져오기, 내장 기능과 겹치는 모드 끄기, 표지 파일로 게임 실행 판단, 런처 CI(`.github/workflows/launcher.yml`).
  - **확인은 자동 테스트로만 했다.** 모드는 GitHub Actions(Linux, xvfb, 소프트웨어 렌더링)의 게임 테스트로, 런처는 단위 테스트와 Linux 에서의 화면 흐름 검사(E2E)로 확인했다. 작업하는 동안 개발 PC 에서는 게임 창과 런처 창을 띄우지 않기로 했기 때문에, **릴리스할 때는 1.5.0 을 사람이 실제 Windows 게임에서 켜 본 적이 없었다** (3번 표). 그 뒤 사용자가 FastPack(실제 서버), 멘션 알림 소리, 스스로 설치하는 업데이트가 잘 작동한다고 알려 줬다 (2026-12-11, 위).
  - 남은 순서였던 브랜치 전체 검토와 고침을 마치고 2026-11-30 에 `main` 에 합쳐 릴리스했다.
- 대상: Windows. 런처는 Minecraft 1.20.1 · 1.21.4 · 26.3 · 26.4 · 26.4.1 을 띄울 수 있고 **Cafeteria 모드는 1.21.4 (Fabric Loader 0.20.1, Fabric API 0.119.4+1.21.4), 26.3 (Fabric Loader 0.20.1, Fabric API 0.168.0+26.3), 26.4 (Fabric Loader 0.20.1, Fabric API 0.169.3+26.4), 26.4.1 (Fabric Loader 0.20.1, Fabric API 0.170.1+26.4.1), 1.20.1 (Fabric Loader 0.20.1, Fabric API 0.92.13+1.20.1) 에 있다** (26.3 은 2.1.0, 26.4 는 2.2.0, 1.20.1 은 2.3.0, 26.4.1 은 2.6.0 부터). (모드 버전은 `mod/gradle.properties`, `mod-26.3/gradle.properties`, `mod-26.4/gradle.properties`, `mod-1.20.1/gradle.properties` — 같은 번호, 런처가 아는 버전의 고정값은 `launcher/src/main/constants.js` 의 버전 표 `VERSIONS` 에서 맞춘다)

### 사용자가 처음에 정한 것

- 루나 클라이언트처럼 PvP 기능만 기본으로 넣고, 나머지는 사용자가 모드를 직접 추가한다.
- 런처 이름은 **카페테리아(Cafeteria)**. Minecraft **1.21.4 하나만**, Fabric, Windows.
- 로그인과 게임 실행은 처음에는 **공식 Minecraft 런처에 맡기기로** 했다 (런처는 Fabric 프로필과 모드를 설치하고 공식 런처를 열었다). **2026-11-24 에 바뀌었다**: 사용자가 런처 하나로 로그인하고 바로 게임에 들어가게 해 달라고 요청해서 1.3.0 에서 Microsoft 로그인과 바로 실행을 넣었다. 공식 런처 방식은 설정의 "게임 실행 방식"에서 고를 수 있게 남겼다. 풀어낸 방법은 4번 참고.
- CurseForge API 키는 런처에 넣지 않고 사용자가 설정에 직접 입력한다.
- 결과물은 설치 파일(Setup.exe)로 받는다.

## 2. 들어 있는 기능

### 모드 (네 빌드 폴더와 `shared/`·`shared-1x/`·`shared-26/`)

| 묶음 | 모듈 id (기본 상태) |
| --- | --- |
| 기능 | `freelook`(켜짐), `zoom`(켜짐), `hitbox`(켜짐), `fullbright`(꺼짐), `low_fire`(꺼짐), `no_fog`(꺼짐), `no_tutorial`(켜짐), `menu_background`(켜짐), `chat_time`(켜짐), `infinite_chat`(켜짐), `mention`(꺼짐), `screenshot`(켜짐), `container_preview`(켜짐), `health_bar`(꺼짐), `keep_sprint`(켜짐), `rain`(켜짐), `tab_ping`(켜짐), `chat_animation`(켜짐), `korean_chat`(켜짐), `macro`(켜짐), `background_saver`(켜짐), `server_list`(켜짐), `chat_search`(켜짐), `fastpack`(켜짐) |
| HUD | `fps`, `cps`, `ping`, `keystrokes`, `armor`, `potions`(켜짐) / `coordinates`, `combo`, `reach`, `inventory`(꺼짐) |

`cafeteria.json` 의 맨 위에는 `modules` 말고 두 값이 더 있다 (2.4.0): `enabled`(전체 스위치, 없으면 켜짐)와 `hinted`(처음 쓰는 사람에게 메뉴 키를 알렸는지). 스코어보드와 보스바에는 설정 `hidden`(숨기기, 꺼짐)이 생겼다.

기본 키: 모드 설정 = 오른쪽 Shift, 프리룩 = 왼쪽 Alt, 줌 = C, 풀브라이트 = G, 채팅 검색 = Y, 매크로 편집 = 오른쪽 Ctrl, 히트박스 켜기/끄기 = 정하지 않음. 컨테이너 미리보기의 Shift 는 키 설정에 없는 고정 키다. 모드 설정 키(오른쪽 Shift)를 뺀 여섯 키는 그 모듈의 세부 설정 화면 맨 위 키 버튼으로도 바꾼다 (1.9.1, 5번 "1.9.1 의 키 버튼").

1.5.0 에서 더한 모듈:

| 모듈 id | 설정 id (기본값) | 코드 |
| --- | --- | --- |
| `inventory` (HUD) | `background`(켜짐) | `hud/InventoryHud.java`. 믹스인 없음. 핫바를 뺀 27칸(인벤토리 9~35번 칸)을 9×3 으로 그리고, 모두 비어 있으면 숨는다 |
| `container_preview` | 없음 | `module/ContainerPreviewModule.java`, `gui/ContainerPreviewTooltip.java`. `ItemStackMixin` 이 툴팁에 그림 자료를 넣고, 툴팁이 실제로 우리 격자를 보여 줄 때만 `ShulkerBoxBlockMixin` 이 같은 내용의 바닐라 글자 줄을 숨긴다. 그리는 쪽은 Fabric `TooltipComponentCallback` 으로 잇는다 |
| `health_bar` | `health_bar_target`(`players` / `living`), `health_bar_name`·`health_bar_number`·`health_bar_armor`(켜짐), `health_bar_scale`(1.0, 0.5~3.0), `health_bar_offset`(0, -3.0~2.0), `health_bar_distance`(32, 8~64), `background`(켜짐) | `module/HealthBarModule.java`, `render/HealthBarRenderer.java`. 믹스인 없음 (Fabric `WorldRenderEvents.END` 와 HUD 레이어) |
| `keep_sprint` | 없음 | `module/KeepSprintModule.java`, `mixin/LocalPlayerMixin.java` (`respawn` 의 `KeyMapping.resetToggleKeys` 를 감싸 달리기 토글이 켜져 있었으면 다시 켬) |
| `rain` | `rain_particle_amount`(25%), `rain_streak_amount`(50%, 빗줄기·눈 칸을 위치 해시로 고름, `mixin/WeatherColumnAccessor.java`), `rain_hide_streaks`(꺼짐) | `module/RainModule.java`, `mixin/WeatherEffectRendererMixin.java` |
| `tab_ping` | 없음 | `module/TabPingModule.java`, `mixin/PlayerTabOverlayMixin.java` (신호 막대 대신 숫자, 칸 폭의 상수 13 에 13 을 더함) |
| `chat_animation` | 없음 | `module/ChatAnimationModule.java`. `ChatComponentMixin` 이 새 줄 시각을 적고 `render` 를 감싸 아래로 내려 그림 (150ms). 게임 테스트는 채팅 픽셀 검사를 위해 이 모듈을 끄고 돈다 |
| `chat_copy` | 없음 (켜짐) | `module/ChatCopyModule.java`, `mixin/ChatScreenMixin.java`(채팅창 `mouseClicked` 머리에서 Ctrl+좌클릭을 받음), `util/ChatLineLookup.java`. `ChatComponentMixin` 이 줄(`GuiMessage.Line`)을 만들 때 그 줄의 메시지를 약한 참조 표에 적고(`NEW` 에 `@ModifyExpressionValue`), 바닐라가 클릭을 처리할 때와 같은 계산(`screenToChatX/Y`, `getMessageLineIndexAt`)으로 누른 줄을 찾는다. 그래서 긴 메시지는 어느 줄을 눌러도 메시지 전체가 복사되고, 다른 모드가 채팅 목록을 줄여도 엉뚱한 메시지를 고르지 않는다(못 찾으면 복사하지 않고 바닐라 클릭으로 넘김). 채팅 시간(`ChatTimeModule.split`), 색 코드, 개인 영역 글자(서버 아이콘), 폭 없는 글자(U+200B 등)와 이모지 변형 표시는 뺀다. 복사하면 핫바 위에 "채팅을 복사했습니다" |
| `korean_chat` | 없음 (한/영 상태는 저장하지 않고 영문에서 시작). 1.8.0 부터 한/영 키(오른쪽 Alt·한/영 스캔코드)는 `KeyboardHandlerMixin` 이 게임 어디서든 받고, 켜져 있는 동안 `util/ImeControl.java` 가 imm32 `ImmAssociateContextEx` 로 게임 창의 윈도우 입력기를 끈다(Windows 만, 실패하면 아무것도 안 함). Ctrl+Space 는 뺐다 | `module/KoreanChatModule.java`, `util/HangulComposer.java`(두벌식 조합, 순수 계산), `mixin/EditBoxMixin.java`(모든 입력창), `mixin/TextFieldHelperMixin.java`(표지판·책 제목, 1.8.11), `mixin/BookEditScreenMixin.java`(책 본문은 charTyped 를 거치지 않아 직접 조합을 부름), 입력칸 오른쪽 끝의 한/A 표시도 `EditBoxMixin`. 전환: 오른쪽 Alt, 한/영 키 스캔코드, Ctrl+Space 1.8.12: 조합 글자는 `setHighlightPos` 로 선택해 두고 `insertText` 한 번으로 바꾼다 (지우기·넣기를 따로 하면 변경 알림이 두 번 가서, 키마다 첫 알림만 받는 Xaero 웨이포인트 이름칸에 지운 직후의 이름이 저장됐다). 입력칸을 직접 만든 모드 화면(EditBox 가 아닌 곳에 초점, 바닐라·`gui` 패키지 화면 제외)에서는 `KoreanChatModule.usesWindowsIme` 가 참이 되어 윈도우 입력기를 되돌리고, 맡길 때 입력기의 한/영(`ImmSetConversionStatus`)을 우리 상태로 맞추며, 맡긴 동안 입력기 쪽에서 바뀌면 따라간다. 입력기 쪽은 Windows 에서만 동작해서 CI 는 판단만 검사한다 |
| `macro` | 설정 없음. `macros` 배열(`key` = GLFW 키 번호, `modifiers` = Ctrl·Shift·Alt 비트, `text`)을 모듈 JSON 에 따로 저장. 편집 화면 키 `key.cafeteria.macro`(기본 오른쪽 Ctrl) | `module/MacroModule.java`, `gui/MacroScreen.java`. `KeyboardHandlerMixin` 이 열린 화면이 없을 때 눌린 키를 넘긴다. 최대 20개, 256자 |
| `background_saver` | `background_fps`(15, 1~60), `background_minimized_fps`(1, 1~30) | `module/BackgroundSaverModule.java`, `mixin/FramerateLimitTrackerMixin.java`. 게임 테스트 환경(xvfb)은 창 포커스가 없어서 다른 검사 동안 끈다 |
| `fastpack` | `fastpack_rejoin`(켜짐), `fastpack_restart`(켜짐), `fastpack_reapply_on_done`(꺼짐), `fastpack_parallel`(켜짐), `fastpack_chat`(켜짐), `fastpack_server_order`(꺼짐) | `module/FastPackModule.java`, `fastpack/` 의 여섯 파일(1.20.1 은 `ServerJoinKeeper` 까지 일곱), `compat/PackDownload.java`, `compat/Packs.java`. 믹스인 `DownloadedPackSourceMixin`, `ConnectScreenMixin`, `HttpUtilMixin`, `OptionsMixin`, `PackMixin`, `PackRepositoryMixin`, 그리고 `MinecraftMixin` 의 `doWorldLoad` |
| `chat_search` | 설정 없음. 검색칸 위치(`x`, `y` 비율)만 모듈 JSON 에 저장하고, 모듈 설정의 "위치 초기화" 버튼(`chat_search_reset_position`), 배치 화면의 R, "전체 위치 초기화"가 지운다 (1.9.1 부터 배치 화면에서도 옮긴다). 키 `key.cafeteria.chat_search`(기본 Y) | `module/ChatSearchModule.java`, `gui/ChatSearchBar.java`, `util/ChatSearchView.java`, 믹스인 `ChatScreenAccessor`, `MinecraftInvoker`, `ScreenInvoker`, 그리고 `ChatComponentMixin`·`ChatScreenMixin` 의 걸이. 이번 게임에서 받은 채팅의 기록(메모리, 메시지 최대 10만 개)을 모듈이 켜져 있는 동안 쌓고, 채팅창이 열려 있으면 검색칸이 위에 붙는다. 자세한 것은 5번 "1.9.0 의 채팅 검색" |
| `mention` | `mention_volume`(30, 5~100), `mention_system`(켜짐) | `module/MentionModule.java`. 믹스인 없음 (Fabric `ClientReceiveMessageEvents`, `ClientSendMessageEvents`) |

코드 길잡이 (경로는 패키지 `io.github.lhj080902.cafeteria` 안의 것이다. 파일은 대부분 `shared/src/main/java/` 아래에 있고, 믹스인 대부분과 `compat/` 은 판마다나 짝마다 있다. 한 파일이 어느 폴더에 있는지는 `git ls-files '*/src/main/java/io/github/lhj080902/cafeteria/<경로>'`, 폴더의 역할은 5번 "공통 코드 합치기"):

| 파일 | 역할 |
| --- | --- |
| `CafeteriaClient.java` | 진입점. 키 등록, 틱 처리, 게임 실행 표지 시작과 끝. Fabric API 에 등록하는 것(HUD 레이어, 체력바가 쓸 그 프레임의 행렬, 클라이언트 명령어, 컨테이너 미리보기의 툴팁, 채팅 이벤트(멘션 알림))은 판마다의 `compat/Hooks.java` 가 한다 |
| `Modules.java` | 모든 모듈의 정적 목록. 새 모듈은 여기에 추가 |
| `MasterSwitch.java` | 전체 스위치 (2.4.0, 5번 "2.4.0 의 모드"). `Module.isEnabled()` 가 이것을 함께 본다 |
| `RunningMarker.java` | 게임 실행 표지 파일(`config/cafeteria.running`)을 만들고 5초마다 갱신, 꺼질 때 삭제 (5번 "1.5.0 의 게임 실행 표지 파일") |
| `KeyState.java` | 키 입력을 직접 센다. 바닐라는 키 하나에 키 설정 하나만 연결해서, 다른 모드와 키가 겹치면 한쪽이 눌림을 못 받는다 (Xaero 월드맵도 오른쪽 Shift 를 쓴다) |
| `module/`, `module/setting/` | 모듈과 설정 종류(Boolean, Number, Mode, Color). 1.5.0 에서 모듈에 세 가지가 생겼다: 잠김(`lockedReason`. 잠긴 모듈은 카드가 흐려지고 스위치와 설정 화면이 열리지 않으며 저장된 켜짐·꺼짐 값은 그대로 둔다), 설정 화면의 버튼(`ModuleAction`), 설정 화면의 상태 줄(`status`) |
| `hud/` | HUD 요소. 위치는 화면 여유 공간에 대한 비율로 저장 |
| `gui/` | 사용자 지정 색상(`ColorPickerScreen`, 색 설정 버튼이 연다), 매크로 편집(`MacroScreen`), HUD 배치 화면(`HudEditScreen`, 오른쪽 Shift 로 가장 먼저 열림), 모듈 목록(`CafeteriaScreen`, 배치 화면의 [설정]. 탭과 확인 창을 거치는 전체 위치 초기화), 세부 설정 화면, 컨테이너 미리보기 툴팁. 2.4.0 부터 세부·매크로·색 화면은 공통 틀 `PanelScreen` 을 쓰고 확인 화면도 같은 바탕과 버튼을 입힌다 (`ConfirmButton` = 한 번 더 눌러야 되는 버튼, `ScrollBar`, `PanelStyled` = 버튼을 평평하게 그리는 화면이라는 표시). `EditHistory` 는 배치 화면의 되돌리기, `PauseButtons` 는 Esc 메뉴의 [서버 목록]·[Cafeteria]. 화면은 `compat/BaseScreen` 을 잇는다 (확인 화면 `PanelConfirmScreen` 만 바닐라 `ConfirmScreen` 을 이어서 판마다 있다) |
| `render/HealthBarRenderer.java` | 체력바. 대상 고르기(틱마다)와 그리기(HUD 단계, 프레임마다). 머리 위 지점을 화면 좌표로 옮기는 것은 `compat/WorldToScreen.java` |
| `fastpack/` | 내장 FastPack: `FastPack`(동작해도 되는지와 알림), `FastPackServer`(지금 들어가는 서버의 주소), `FastPackState`(마지막 서버 팩 기록과 미리 불러오기 표지), `PackKeeper`(남겨 둔 팩을 다루는 믹스인 쪽 메서드. 1.20.1 은 서버에 들어가고 나가는 것·거절·복구를 믹스인이 알리는 `ServerJoinKeeper` 가 더 있다), `ParallelDownload`(나눠 받기), `ServerPackOrder`(서버 팩 순서). 나눠 받기를 바닐라가 서버 팩을 받는 곳에 잇는 것은 `compat/PackDownload.java`, 서버 팩 폴더와 팩의 자리 고정을 읽는 것은 `compat/Packs.java` |
| `itemmodel/` | 3D 아이템 모델 빨리 그리기(2.8.0, 26.x 만. `shared-26/`): `ItemModelWriter`(자리 얻기와 쓰기), `UnpackedModel`·`ModelCache`(풀어 둔 모델), `QuadNormals`·`SodiumBridge`(Sodium 과 맞추기). `module/ItemModelsModule` 이 켜져 있을 때만 일한다 |
| `pack/` | 리소스팩 빨리 읽기(2.3.1): `PackLoading`(스위치, 걸린 시간과 횟수, 로그 한 줄), `ZipEntryIndex`(zip 항목 색인), `GlyphSelection`(글꼴 공급자 고르기. 판마다 다른 글자 정보는 `compat/Glyphs.java`). FastPack 모듈과 따로 늘 켜져 있다 |
| `mixin/` | 바닐라에 끼워 넣는 부분. 무엇을 왜 건드리는지 각 파일 주석에 적혀 있다 |
| `util/ScreenshotClipboard.java` | 스크린샷을 클립보드에 그림으로 넣기 |
| `module/ChatSearchModule.java` | 채팅 검색: 기록 쌓기, 검색어에 맞는 줄 고르기, 검색칸 붙이기와 위치 저장, 키 처리. 1.x 와 26.x 의 채팅 API 가 달라 `shared-1x/` 와 `shared-26/` 에 한 벌씩 있다 |
| `gui/ChatSearchBar.java`, `util/ChatSearchView.java` | 검색칸 위젯(왼쪽 끌기 손잡이 포함, 배치 화면 예시 `drawPreview`)과, 믹스인이 모듈에 묻는 보기 인터페이스 |
| `hud/ChatSearchHud.java` | 배치 화면에서 채팅 검색칸을 옮기는 자리 표시 (`Modules.CHAT_SEARCH_BAR`). `Modules.HUD`·`ALL` 과 설정 파일에는 없고 자리·켜짐은 채팅 검색 모듈의 것을 쓴다 (1.9.1) |
| `Module.keyMapping()`, `gui/ModuleSettingsScreen.java` | 모듈의 키. 재정의한 모듈은 세부 설정 화면 맨 위에 키 버튼이 나온다 (1.9.1) |
| `mixin/ChatScreenAccessor.java`, `mixin/ScreenInvoker.java` | 채팅 화면의 필드·메서드를 모듈에서 부르기 위한 접근자 (`cafeteria$` 접두). 네 판이 함께 쓴다 (`shared/`) |
| `mixin/MinecraftInvoker.java` | 채팅 검색 키가 바닐라 채팅 키와 같은 방법(`Minecraft.openChatScreen`)으로 채팅을 열기 위한 접근자 (`cafeteria$` 접두). 1.x 만 쓴다 (`shared-1x/`. 26.x 는 `Gui.openChatScreen` 을 바로 부른다) |

테스트용 도구 (`shared/tools/`): `pack_server.py` 는 테스트용 리소스팩을 만들어 HTTP 로 내보내고(`--pack-format` 은 팩 형식 번호. 기본 46 은 1.21.4 의 번호이고 26.x 검사도 쓴다. 1.20.1 은 15), `stub_mod.py` 는 `fabric.mod.json` 만 든 빈 모드 jar 를 만든다 (FastPack 잠김 검사에 쓴다).

### 런처 (`launcher/`)

홈(계정, 플레이와 그 옆의 프로필 선택 칸(2.0.0), 선택한 프로필의 안내와 다른 프로필에서 설정 가져오기 버튼, 가장 최근 패치노트), 프로필(2.0.0: 프로필 카드, 새 프로필·편집 창. 2.5.0 부터 카드를 누르면 선택되고 버튼은 [플레이] 와 [⋯](편집·폴더 열기·설정 가져오기·이전 설정으로 되돌리기·삭제)), 내 모드(선택한 프로필의 `mods/`. 추가·켜기/끄기·삭제·업데이트, 모드팩 내보내기·가져오기, 모드팩 끌어다 놓기. 2.5.0 부터 머리글은 [모드 추가]·[업데이트 확인]·[⋯] 와 프로필 선택 칸), 모드 찾기(Modrinth, CurseForge. 2.5.0 부터 프로필 선택 칸), 스킨(1.9.0), 그리고 아래쪽 세 칸 버튼으로 여는 창 셋(1.9.1 부터 따로 뜨는 창. 1.9.0 은 내용 영역을 덮는 페이지): 스크린샷(2.0.0 부터 프로필 폴더 목록 → 그 프로필의 사진. 썸네일, 크게 보기, 창 밖으로 끌어 놓기, 폴더 열기), 패치노트(1.9.0), 설정(설정 가져오기·루나·기본 마인크래프트, 게임 실행 방식, Cafeteria 설정 공유 포함. 1.9.0 부터 저장·되돌리기(2.5.0 부터 [변경 취소])·기본값. 2.0.0 부터 게임 폴더·Java 경로는 프로필마다. 2.5.0 부터 런처·프로필·로그 폴더 열기). 런처 자동 업데이트(1.5.0 부터 스스로 설치. 2.5.0 부터 켜 둔 동안에도 한 시간마다 확인).

| 파일 (`src/main/`) | 역할 |
| --- | --- |
| `main.js`, `preload.js` | Electron 메인 프로세스와 화면에 노출하는 함수 |
| `installer.js` | Fabric 버전 정보·기본 모드 설치, 공식 런처 프로필 등록 |
| `official-launcher.js` | 공식 런처 찾아서 실행 |
| `ms-auth.js` | Microsoft, Xbox, XSTS, Minecraft 로그인 요청과 오류 변환 (`LauncherError`) |
| `account.js` | `AccountManager`: 계정 목록과 선택한 계정 (2.6.0 부터 여럿). refresh 토큰을 계정마다 암호화해 `userData/account.json` 에 저장, 접근 토큰은 메모리에만 두고 필요하면 갱신, 계정 전환과 로그아웃 |
| `login-window.js` | Microsoft 로그인 창 (preload 없음, 디스크에 남지 않는 세션을 열 때마다 새로 만듦) |
| `version-meta.js` | Mojang `rules` 평가(Windows x64 고정), 라이브러리 경로, 실행에 쓸 라이브러리 목록 |
| `game-files.js` | 게임 파일 준비: 고정 해시에서 이어지는 sha1 검증 다운로드, 공식 런처 폴더에서 해시가 맞는 파일 복사, 복구 때 전체 재검증 |
| `game-launch.js` | 실행 인수 조립(클래스패스, JVM·게임 인수, 치환)과 게임 프로세스 시작 |
| `play-direct.js` | 바로 실행 흐름: 모드 설치, 게임 파일 준비, 실행 |
| `mods.js` | mods 폴더 관리, 출처 기록(`cafeteria-mods.json`), 같은 모드 교체, 내장 기능과 겹치는 모드(`SUPERSEDED_MOD_IDS`) 막기와 끄기, Cafeteria 모드 켜고 끄기, 여러 모드 한꺼번에 켜고 끄기 (2.4.0) |
| `mod-metadata.js` | jar 에서 읽은 모드 정보와 그 캐시(`ModMetadataCache`, 모든 프로필이 함께 쓴다), 다른 Minecraft 버전용인지(`wrongGame`) (2.4.0) |
| `errors.js` | `LauncherError`, 파일 오류를 경로 없이 바꾸는 `withoutPaths`, 잠긴 파일의 오류 코드 `IN_USE_CODES` (2.4.0) |
| `mod-installer.js`, `mod-updater.js` | 모드 설치(필수 의존성 포함), 새 버전 확인·교체 |
| `sources/modrinth.js`, `sources/curseforge.js` | 모드 사이트 API |
| `importer.js` | 다른 클라이언트의 설정 가져오기 |
| `updater.js` | 런처 자동 업데이트 상태 처리 (electron-updater). 1.5.0 부터 한가할 때 스스로 다시 시작해 설치하는 판단과 시도 기록(`update-state.json`), 2.5.0 부터 켜 둔 동안의 확인(`startPeriodicChecks`, `checkIfDue`)도 여기 있다 |
| `in-flight.js` | 화면이 보낸 요청 가운데 처리 중인 것의 수. "런처가 한가한지"를 판단하는 데 쓴다 |
| `profiles.js` | 프로필 저장소 (2.0.0): 프로필마다 폴더 안 `cafeteria-profile.json`(원본)과 목록 `profiles/profiles.json`(고른 것, 순서, `profiles/` 밖의 프로필 `external`, 옮기기 상태). 만들기·이름 검사·폴더 이름·최대 20개·마지막 하나 보호·지우기, 목록이나 정보 파일이 깨졌을 때 다시 만들기(`.broken` 으로 남김) |
| `profile-migration.js` | 처음 켤 때 옛 `.cafeteria` 를 `profiles/1.21.4-fabric/` 로 옮기기 (할 일 목록 `profiles/.migration.json`, 항목별 `fs.rename`, 실패하면 되돌림, 게임이 켜져 있으면 미룸, FastPack 기록의 경로 값만 고침) |
| `profile-settings-import.js`, `options-file.js` | 프로필 → 프로필 클라이언트 설정 가져오기(`cafeteria.json`, 조작키, 게임 설정, 서버 목록), `options.txt` 읽기·합치기, 바닐라·옵티파인 실행 전 조작키 보관(`cafeteria-options-keep.txt`)과 Fabric 실행 전 되살리기 |
| `profile-view.js` | 프로필을 화면에 넘길 모양으로 바꾸기와 화면이 보낸 프로필 id 찾기 (경로는 화면에 넘기지 않는다) |
| `versions.js`, `optifine.js` | 버전 표(`constants.js` 의 `VERSIONS`)에서 값 꺼내기, 옵티파인: 사용자가 고른 파일 확인(크기·sha1), Patcher 로 라이브러리 만들기와 내용 지문 확인, 설치 |
| `game-running.js` | 게임이 켜져 있는지: 런처가 직접 띄운 프로세스(어느 프로필인지 같이 기억), 아니면 **모든 프로필 폴더**의 표지 파일 `config/cafeteria.running` (프로필 하나만 다루는 일은 그 프로필 폴더의 표지만) |
| `client-settings.js` | 게임 안 Cafeteria 설정(`config/cafeteria.json`) 내보내기·가져오기 (`.cafeteria-settings` 파일) |
| `profile-file.js` | 모드 프로필 파일(`.cafeteria-profile`, zip)의 형식: 만들기, 읽기와 검사, 프로필로 들어온 jar 를 한도를 두고 열어 보기 |
| `profile.js` | 프로필에 무엇을 넣을지(내보내기), 요약, 게임 폴더에 적용(임시 폴더에 준비한 뒤 바꾸고, 실패하면 되돌리기) |
| `profile-flow.js` | 프로필 내보내기·가져오기 한 번의 흐름: 화면이 보낸 값 검사, 고른 파일 기억(끌어다 놓은 것은 내용을 임시 파일로 써서), 게임이 꺼져 있는지 확인 |
| `screenshots.js` | "스크린샷" 화면: 프로필 폴더 목록(홈, `screenshots:folders`)과 프로필 폴더 `screenshots` 의 목록(최신순, 24장씩), 화면이 보낸 프로필 id 와 파일 이름 검사. 썸네일·끌기(`nativeImage`, `startDrag`)는 `main.js` |
| `skins.js` | 스킨 서비스 (1.9.0): Mojang Minecraft Services 의 프로필·스킨·망토 조회와 적용, 스킨 보관함(userData `skins/`, 최대 60개), 텍스처 받기(`TEXTURE_HOSTS` = textures.minecraft.net, https, 크기 한도, PNG 검사)를 화면에 data: 주소로 넘기기, 바꾸기 전 현재 직접 올린 스킨을 "이전 스킨"으로 자동 보관(같은 그림이 이미 보관함에 있으면 새로 넣지 않고 그 항목을 지금 모델로 맞춰 쓴다), 바꾸는 일은 차례대로(직렬) 처리. 1.9.1 부터 스킨 탭을 열 때 공식 런처에 등록한 스킨을 가져온다(`importOfficial`, 5번). 오류 코드: 401 `SKIN_AUTH`, 403 `SKIN_FORBIDDEN`(다시 로그인 안내 없음), 프로필 404 `SKIN_NO_PROFILE`(Java Edition 프로필 없음), 429 `SKIN_RATE_LIMITED`, 400 `SKIN_REJECTED` |
| `unsaved-settings.js` | 저장하지 않은 설정 (1.9.0): 화면이 `settings:dirty`(preload `setSettingsDirty`, `true` 만 인정, 1.9.1 부터 설정 창에서 온 것만)로 알려 주면 자동 업데이트가 바쁜 것으로 보고 기다리고, 없어지면 다시 판단한다. 그동안 플레이와 업데이트 설치는 거절한다 (1.9.1). 창을 다시 읽거나 화면 프로세스가 죽거나 설정 창이 닫히면 지운다 |
| `page-windows.js` | 스크린샷·패치노트·설정 창 (1.9.1): 페이지마다 창 하나, 페이지 창이 보낼 수 있는 요청(`PAGE_CHANNELS`, `WINDOW_CHANNELS`)과 받을 알림(`PAGE_EVENTS`) 목록 (5번 "1.9.1 의 런처: 따로 뜨는 창") |
| `patch-notes.json`, `patch-notes.js` | 패치노트 (1.9.0): 새 버전이 맨 앞. 단위 테스트가 첫 항목의 버전이 `package.json` 과 같은지 본다. `patch-notes.js` 가 읽고 검사해 화면에 넘김 |
| `renderer/skin-viewer.js` | 스킨 미리보기 (CSS 3D, 끌어서 회전). WebGL·skinview3d 는 쓰지 않음 |
| `settings.js`, `http.js`, `paths.js`, `constants.js`, `fs-util.js` | 설정 저장(1.9.0 부터 임시 파일에 써서 이름을 바꾸고 차례대로 쓴다. `settings:defaults` 가 기본값을 주고 `settings:reset` 은 없어졌다), 다운로드(호스트 허용 목록·해시 검증. 1.9.0 에서 `http.sendBytes` 추가), 경로, 버전 상수, 파일 도우미(임시 파일에 쓴 뒤 이름 바꾸기 등) |

표의 `profile-file.js`, `profile.js`, `profile-flow.js` 가 다루는 `.cafeteria-profile` 은 화면에서 **"모드팩"**이라 부른다 (처음 이름은 "모드 프로필". 2.0.0 에서 새 "프로필"과 이름이 겹쳐 "모드 묶음"으로, 2.5.0 에서 "모드팩"으로 바꿨다. 파일 확장자·형식·코드의 이름은 그대로라 예전 파일도 읽힌다). 이 문서의 옛 항목에 나오는 "모드 프로필"·"모드 묶음"도 이것이다. 이 문서에서 "프로필"이라 하면 2.0.0 의 프로필이다.

테스트: 단위 테스트는 `launcher/test/unit/`(1.5.0 때 313개, 1.9.0 에서 `skins.test.js`·`patch-notes.test.js` 등이 늘었다. 2.5.0 에서 화면 글에 옛 말이 들어오면 실패하는 `wording.test.js` 와 `styles.css` 의 움직임 규칙을 보는 `motion.test.js` 가 생겼다), 화면 흐름 검사(E2E)는 `launcher/test/e2e/run.js` 하나다 (앞 단계가 만든 상태를 뒤 단계가 이어 쓰는 긴 스크립트다).

## 3. 검증한 것과 못 한 것

1.2.2 까지의 검증은 모두 **Linux 컨테이너**에서 했다. 1.3.0 작업 중에 Windows 에서 단위 테스트와 짧은 부팅 검사를 처음 돌렸다 (아래 표).

1.4.0 부터 모드 게임 테스트는 **GitHub Actions** 가 돌린다 (`.github/workflows/gametest.yml`). `mod/` 가 바뀐 push 마다 개발 환경, 배포용 jar, 배포용 jar + Xaero's Minimap·World Map, 배포용 jar + Sodium 0.6.13 네 가지를 따로 실행하고, 스크린샷과 로그를 실행 결과에 붙인다 (`gh run download <번호>`). 함께 돌리는 모드는 Modrinth 에서 받아 고정한 sha512 로 확인하고, 실행이 끝나면 로그의 모드 목록에서 그 모드가 실제로 올라갔는지 확인한다. 개발 PC 에서는 게임 테스트가 게임 창을 띄워서 사용자가 게임을 하는 동안 돌릴 수 없기 때문에 넣었다. Linux 에서 도는 것이라 Windows 전용 동작은 확인되지 않는다.

1.5.0 에서 `gametest.yml` 의 작업이 둘 늘어 여섯이 됐다.

- `productionClientGameTest-fastpack-stub`: 모드 id 가 `fastpack` 인 빈 모드(`shared/tools/stub_mod.py` 가 만든다)와 함께 전체 게임 테스트를 돌려, 내장 FastPack 이 잠긴 상태를 본다.
- `productionClientGameTest-serverpack`: `ServerResourcePackTest` 를 위한 작업이다. 같은 러너에 리소스팩을 내보내는 웹 서버(`shared/tools/pack_server.py`)를 켜고, 리소스팩을 요구하는 전용 서버에 접속 → 나가기 → 재접속을 되풀이하며 **리소스를 다시 읽은 횟수**를 단정한다. 게임을 일곱 번 켜고(2.3.1 부터. 그전에는 다섯 번), 실행 폴더(받아 둔 팩, 설정, 마지막 서버 팩 기록)는 실행 사이에 그대로 이어진다.
  1. 처음: 같은 서버에 드나들기. 이어서 팩을 거절한 경우(월드에 들어와 있다가 필수 팩을 거절해 접속이 끊기는 경우 포함), 서버가 팩을 바꾼 경우, 깨진 팩을 보낸 경우.
  2. "게임을 다시 켜도 유지"를 끈 채로 켜기: 미리 불러오지 않는다. 2-2, 2-3 은 스위치가 켜져 있어도 지난번 적용에 걸린 시간을 모르거나 20초가 넘는 경우다 (2.3.1): 미리 불러오지 않고 기록은 그대로 둔다.
  3. 게임을 다시 켠 상황: 미리 불러온 팩, 다른 서버(같은 팩 0번, id 만 다른 같은 파일 0번(1.20.1 에는 없다), 다른 팩 1번, 들어가지 못함 0번, 팩을 보내지 않음 1번, 남겨 둔 팩을 내리는 중에 새 팩이 옴 2번), 싱글 월드. 실행 1 과 같은 거절·바뀐 팩·깨진 팩 검사, 그리고 서버 팩을 남겨 둔 채 리소스팩이 든 싱글 월드 열기.
  4. 잠김(빈 `fastpack` 모드와 함께): 바닐라 동작을 하고 기록 파일은 건드리지 않는다.
  5. 서버 팩 순서: 서버 팩을 내 팩 아래로 옮기고, 그 자리가 기억된다.
- 팩을 나눠 받았는지는 팩 서버가 받은 Range 요청으로 확인한다.
- 여섯 작업 모두 게임이 꺼질 때마다(서버 리소스팩 작업은 켤 때마다) 실행 표지 파일 `config/cafeteria.running` 이 지워졌는지 확인한다.
- 전용 서버를 띄우려면 실행 폴더의 `eula.txt` 에 Minecraft EULA 동의(`eula=true`)가 적혀 있어야 한다. `mod/build.gradle` 의 `fabricApi.configureTests { eula = true }` 는 개발 환경 실행 폴더에만 그 파일을 만들기 때문에, `runProductionClientGameTest` 작업이 시작할 때(`doFirst`) 배포 환경 실행 폴더(`build/run/productionClientGameTest/eula.txt`)에도 같은 내용을 쓴다. **Minecraft EULA 동의를 적는 곳이 개발 환경 설정에 이어 한 군데 더 생겼다.** 미리 넣어 두지 않고 작업이 시작된 뒤에 쓰는 것은, 이 작업이 처음 돌 때 Gradle 이 실행 폴더에 있던 파일을 지우기 때문이다.

런처는 1.5.0 부터 `.github/workflows/launcher.yml` 이 `launcher/` 가 바뀐 push 마다 돌린다. 순서는 모드 빌드 → `npm ci` → 모드 jar 복사(`node scripts/copy-mod.js`) → `npm test` → Playwright 설치(`npm install --no-save playwright@1.65.1`) → `xvfb-run -a node test/e2e/run.js` 이고, E2E 스크린샷은 실행 결과에 `launcher-e2e` 로 붙는다.

- 러너에 한글 글꼴(`fonts-noto-cjk`)을 설치한다 (없으면 스크린샷의 글자가 네모로 나온다). 또 사용자 네임스페이스 제한을 푼다 (Ubuntu 24.04 부터 그대로는 Chromium 샌드박스가 뜨지 못한다).
- 운영체제의 대화상자(파일 고르기, 저장할 곳 고르기, 확인)는 누를 수 없어서 E2E 가 메인 프로세스의 `dialog` 함수를 바꿔치기해 정해 둔 답을 돌려준다. 실제 대화상자가 뜨는지, 확장자 필터와 기본 폴더가 맞는지는 확인되지 않는다. Windows 전용 동작도 확인되지 않는다.
- **E2E 가 Modrinth 실제 서버에 기대는 검사가 늘었다.** 모드 검색·설치·업데이트에 더해 프로필 내보내기(해시 조회), 프로필 가져오기(모드 내려받기), 긴 오류 검사(없는 해시 12개 조회)가 Modrinth 에 접속한다. Modrinth 가 느리거나 막히면 실패하므로, 그럴 때는 코드를 고치기 전에 다시 돌린다.
- **E2E 의 맨 마지막 단계(창 닫기 버튼)**: 테스트는 `#window-close` 를 누르고 런처가 꺼지기를 기다린다 (`test/e2e/run.js` 의 맨 끝). 고치기 전에 한 번 실패했다 (2026-11-30, 실행 `46369483005` 의 첫 시도. 아무것도 바꾸지 않고 다시 돌린 두 번째 시도는 통과). 창이 닫히는 것이 Playwright 가 그 클릭을 마무리하는 것보다 빨라서 클릭이 `Target page, context or browser has been closed` 오류로 끝난 것이고, 런처의 동작은 맞았다. 그 뒤 이 단계를 고쳤다 (`e9a3bb3`): 클릭과 앱의 `close` 이벤트를 함께 기다리고(클릭 10초, `close` 15초 한도), 클릭의 오류는 그 오류 하나만 넘긴다. 고친 뒤의 실행 두 번(`46400039458`, `46402193631`)은 첫 시도에 통과했다. 얼마나 자주 나던 실패인지는 알 수 없어서 이것으로 고쳐졌다고 증명되지는 않는다. 이제 이 단계의 실패는 다시 돌릴 일이 아니라 버튼을 누를 수 없거나 런처가 꺼지지 않은 것이다. 한계: 그 클릭 도중에 런처가 다른 이유로 꺼져도 이 단계는 통과한다.
- E2E 의 `CAFETERIA_E2E_REAL_MOD` 구간(실제 모드 jar 를 이름을 바꿔 넣어 보는 검사)은 그 환경 변수를 줄 때만 돈다. CI 는 주지 않으므로 **그 구간은 CI 에서 돌지 않는다.**
- 두 워크플로 모두 같은 브랜치에서 다시 시작되면 돌고 있던 실행을 취소한다 (`cancel-in-progress`). 실행 중에 `mod/` 나 `launcher/` 를 건드린 push 를 올리면 앞 실행의 결과를 잃는다.

| 대상 | 결과 |
| --- | --- |
| 모드 게임 테스트 (개발 환경, 배포용 jar) | 1.4.0 까지 통과 (1.4.0 은 아래 줄) |
| 모드 + Xaero's Minimap 26.5.0 + World Map 1.46.0 + FastPack 0.3.1 | 1.3.0 까지 통과. 1.4.0 은 Xaero's 두 모드와는 통과 (2026-11-24, GitHub Actions, 커밋 `7bd72c7`). **FastPack 까지 넣은 1.4.0 실행은 끝까지 확인하지 못했다**: Windows 개발 PC 에서 세 모드와 함께 돌렸을 때 넓은 타이틀 검사에서 멈췄고(미니맵이 있으면 HUD 기본 위치가 내려와 타이틀 왼쪽 끝을 가리는 테스트 쪽 문제. 고쳤다), 그 뒤 검사는 FastPack 과 함께 돌지 않았다. FastPack 은 공개된 파일이 아니라 GitHub Actions 에 넣지 않았다 |
| **모드 1.4.0 게임 테스트** (`testHudResizeHandles`, `testTitlePlacement`, `testScoreboardPlacement`, `testBossbarPlacement`, `testChatScale`, `testConfig` 추가분) | 통과 (2026-11-24, GitHub Actions(Linux, xvfb, 소프트웨어 렌더링), 커밋 `55197bd`). 개발 환경과 배포용 jar 둘 다 스크린샷 86장을 찍고 끝까지 돌았다. 첫 실행에서는 기존 포션 아이콘 검사가 배포용 jar 쪽에서 실패했다: 속도 효과의 입자가 카메라 앞에 떠서 재는 자리를 덮은 우연한 실패였고, 검사하는 동안 입자 설정을 "최소"로 두게 고쳤다. 수정 전 코드에서 새 검사가 실패하는 것(검사가 실제로 문제를 잡는지)은 따로 확인하지 않았다. 같은 날 Windows 개발 PC 에서도 개발 환경과 배포용 jar 가 통과했다 (아래 줄) |
| 런처 단위 테스트 106개 (Modrinth 실제 서버 포함) | 1.2.2 까지 통과 |
| 런처 단위 테스트 170개 (Mojang·Fabric·Modrinth 실제 서버 포함, Windows) | 167 통과, 3 건너뜀, 실패 0 (2026-11-25, 1.4.0 을 빌드한 `main` 의 `04ad109`) |
| 런처 Windows 부팅 (Electron 45.4.1, 소스 실행, 임시 폴더) | 콘솔 오류 없이 켜짐. 홈(계정 줄, 상태 칩, 플레이 안내)과 설정(게임 실행 방식) 화면이 그려지고, 실행 방식을 바꾸면 홈이 바뀜. 짧은 자동 검사였고 전체 수동 검사는 아님 |
| **모드 1.4.0 안개 제거 게임 테스트** (`testNoFog`) | 통과 (2026-11-25, GitHub Actions, 커밋 `ed5cff8`). 네 작업 모두 스크린샷 94장을 찍고 끝까지 돌았다. 켰을 때 통로 끝 벽의 색이 용암·물속에서 공기 중과 똑같이 나왔다 (바닐라 [44, 79, 11], Sodium [74, 133, 19]). 기능을 넣기 전 코드에서 실패하는 것은 용암 속 색 검사와 물속 무늬 검사에서 확인했다. 거리·하늘·실명·어둠 값 검사와 스위치를 끈 검사는 실패하는 모습을 따로 보지 못했다. **Windows 와 실제 그래픽 카드에서는 돌리지 못했다** (사용자가 PC 를 쓰는 동안 게임 창을 띄우지 않기로 했다) |
| 모드 게임 테스트를 Windows 에서 실행 (Windows 11, JDK 21, 실제 그래픽 카드) | 통과 (2026-11-24, 안개 제거가 들어가기 전의 1.4.0). `runClientGameTest` 와 `runProductionClientGameTest` 가 스크린샷 86장씩 찍고 끝까지 돌았다. 이 PC 에서 게임 테스트를 돌린 것은 이때가 처음이다. 게임 창이 뜨고 실패하면 충돌 창이 남아서, 사용자가 PC 를 쓰는 동안에는 돌리지 않는다 (GitHub Actions 를 쓴다) |
| 런처 화면 테스트(E2E): 소스 실행, 패키징된 Linux 실행 파일 | 1.2.0 에서 통과. 1.3.0 과 1.4.0 에서는 다시 돌리지 않았다. 1.5.0 은 소스 실행으로 GitHub Actions 에서 통과했다 (아래 1.5.0 줄). 패키징된 실행 파일로는 1.2.0 이후 돌리지 않았다 |
| 설치 파일: 내용물, NSIS 무결성(CRC), `latest.yml` 해시 | 통과 |
| **Windows 에서 설치·실행, 공식 런처 자동 실행** | 일부만 확인 (2026-11-24). 패키징된 실행 파일(`win-unpacked`)이 켜져서 런처 버전 1.3.0 과 로그인된 계정을 보여 줬고, 설치 파일은 자동 업데이트 경로로 1.2.2 위에 설치됐다. **아무것도 없는 PC 에 설치 파일로 새로 설치하는 것, 설치본에서 플레이, 공식 런처 자동 실행은 미검증** |
| **Microsoft 로그인 창** (1.3.0). 실제 Microsoft, Xbox, Minecraft 서버로 로그인해서 이름이 표시되는지 | 통과 (2026-11-24, 실제 Windows PC, `npm start`). 로그인 창이 열리고 로그인 뒤 스스로 닫혔다 |
| **게임 바로 실행** (1.3.0). 런처에서 게임 파일(약 630MB)을 받고 게임 창이 뜨는지, 오른쪽 Shift 로 모드 설정, 정품 서버 접속 | 통과 (2026-11-24, 같은 PC). 공식 런처로 1.21.4 를 하던 PC 라 대부분 복사됐고, 게임이 켜져서 사용자가 실제로 플레이하고 "전체적으로 잘 작동한다"고 확인했다. 오른쪽 Shift 와 정품 서버를 항목별로 따로 확인받지는 않았다. **공식 런처가 없는 PC 에서 전부 내려받는 경우는 미검증** |
| **로그인 유지와 로그아웃** (1.3.0). 런처를 껐다 켜도 로그인이 유지되고 플레이가 바로 되는지, 로그아웃하면 `account.json` 이 지워지는지 | 로그인 유지는 통과 (2026-11-24). 소스 실행으로 로그인한 뒤 패키징된 실행 파일로 다시 켜자 로그인 없이 계정이 표시됐고, 업데이트된 설치본이 켜질 때 `account.json` 이 새로 저장됐다. **껐다 켠 뒤의 플레이와 로그아웃은 미검증** |
| **공식 런처 방식으로 바꿔서 기존 동작** (1.3.0) | 미검증 (기존 단위 테스트는 통과) |
| **런처 자동 업데이트가 실제로 내려받아지는지** | 통과 (2026-11-24, 1.2.2 → 1.3.0). 릴리스를 올린 뒤 1.2.2 설치본이 새 버전을 찾아 바뀐 부분만(119MB 중 약 1.1MB) 받았고, 화면의 다시 시작 버튼을 누르자 설치 프로그램이 돌아 1.3.0 으로 바뀐 뒤 다시 켜졌다 (실행 파일 버전 `1.3.0.0`, 제어판 등록 이름 `Cafeteria 1.3.0` 으로 확인). 릴리스 직후 1분쯤 사이의 확인 두 번은 1.2.2 를 최신으로 판단했고, 조금 뒤 다시 켜자 찾았다. 같은 시각에 GitHub 는 이미 1.3.0 을 최신으로 답하고 있었으므로 GitHub 쪽 반영 지연으로 보이지만 원인을 확정하지는 못했다. 런처를 그냥 껐을 때 조용히 설치되는 경로는 이때 해 보지 않았다. 1.3.0 에서는 업데이트 코드를 바꾸지 않았다. 그 뒤 버전들의 자동 업데이트도 사용자가 잘 된다고 확인했다 (2026-12-11) |
| **스크린샷 복사 (Windows)** | 일부만 확인 (2026-11-24). Windows 게임 테스트에서 복사한 그림을 게임 안에서 클립보드로 다시 읽는 검사가 통과했다. 다른 프로그램에 붙여 넣어 보지는 않았고, PowerShell 예비 경로가 쓰였는지도 확인하지 않았다 |
| **CurseForge 실제 서버** | 미검증. API 키가 없어 가짜 응답으로만 검사 |
| **루나 클라이언트의 실제 폴더 구조** | 미검증. 가짜 폴더로만 검사 |
| **Sodium·Iris 등 성능 모드와의 호환** | 일부만 확인. 2026-11-24 실제 실행 때 Sodium, Lithium, ImmediatelyFast 등 다른 모드 20여 개가 함께 든 폴더에서 게임이 켜지고 플레이됐다. Cafeteria 기능을 하나씩 대조해 보지는 않았고 Iris 는 꺼져 있었다. 2026-11-25 부터 GitHub Actions 가 배포용 jar 를 Sodium 0.6.13 과 함께 전체 게임 테스트로 돌린다 (통과). **Iris 와 셰이더 팩은 확인하지 못했다** (안개 제거가 셰이더 팩의 안개에 듣는지 모른다) |
| **Windows·macOS 에서 `npm run build:win`** | Windows 는 통과 (2026-11-24, Windows 11 에서 1.3.0 을 빌드해 설치 파일, zip, `latest.yml`, `.blockmap` 이 만들어졌고 이것을 릴리스에 올렸다. 2026-11-25 에 1.4.0 도 같은 PC 에서 빌드해 올렸다). macOS 는 미검증 |
| **E2E 테스트를 Windows 에서 실행** | 미검증. 가짜 공식 런처가 셸 스크립트라서 그대로는 안 될 가능성이 높다. Linux 에서는 1.5.0 부터 GitHub Actions 가 돌린다 |
| **모드 1.5.0 게임 테스트** (`testInventoryHud`, `testContainerPreview`, `testHealthBar`, `testFastPack`, `testFastPackState`, `testServerPackOrder`, `testFastPackLocked`, `testMention`, `testRunningMarker`, `testConfig` 추가분) | 통과 (2026-11-30, GitHub Actions(Linux, xvfb, 소프트웨어 렌더링), 모드 코드의 마지막 커밋 `32f5a73`, 실행 `46363950431`, 여섯 작업 모두). 배포용 jar 작업은 번호 붙은 스크린샷 113장을 찍고 끝까지 돌았다. 버전을 1.5.0 으로 올린 뒤의 `f7290ae` 에서도 여섯 작업 모두 통과했다 (실행 `46369487504`). 멘션 알림과 서버 팩 순서의 새 단정은 고치기 전 코드에서 실패하는 모습을 실행으로 보지 못했다 (게임을 로컬에서 띄울 수 없어 코드를 읽고 판단했다). 브랜치 전체 검토 뒤 모드를 고친 `21b0b7b` 에서 단정이 늘었다: 컨테이너 미리보기(셜커 상자가 든 꾸러미는 글자 줄을 그대로 두고, 미리보기가 나오는 셜커 상자는 글자 줄이 없다), FastPack 의 로그 글(호스트만 남기는지), 틱마다 미뤄 둔 다시 읽기를 한 번 묻는지. 그 커밋의 실행은 `46419568730` 이다: 여섯 작업 모두 통과. **Windows 와 실제 그래픽 카드에서 게임 테스트를 돌린 적은 없다.** 실제 게임에서는 사용자가 FastPack 과 멘션 알림 소리를 써 보고 잘 된다고 확인했다 (2026-12-11). 다른 1.5.0 기능은 확인받지 않았다 |
| **모드 1.5.0 서버 리소스팩 작업** (`ServerResourcePackTest`, 게임 다섯 번) | 통과 (같은 실행). `21b0b7b` 에서 실행 1 과 3 에 "월드에 들어와 있다가 꼭 받아야 하는 팩을 거절해 접속이 끊기는 경우"(플레이 단계에서 서버가 팩을 보내고 "연결 끊기"를 누른다. 끊긴 화면이 나오고, 리소스를 정확히 한 번 다시 읽고, 기록이 없어야 한다)를, 실행 3 에 "서버 팩을 남겨 둔 채 리소스팩(`resources.zip`)이 든 싱글 월드 열기"(한 번만 다시 읽고, 월드 팩은 올라가고 서버 팩은 내려가며 기록이 없어야 한다)를 더했다. 게임은 여전히 다섯 번 켠다. 그 실행(`46419568730`): 여섯 작업 모두 통과. 테스트 서버는 같은 JVM 의 전용 서버(실행 3 에서는 "다른 서버"를 위해 포트 하나를 더 쓴다)와 로컬 웹 서버 셋이다: 12MB 팩, 내용이 바뀐 1MB 팩, 깨진 1MB 팩. **사용자가 실제 Windows 와 실제 서버에서 FastPack 이 잘 작동한다고 확인했다 (2026-12-11).** 어떤 서버였는지(리다이렉트하는 파일 호스팅, 팩이 여러 개인 서버, 프록시 서버)와 서버 팩 순서까지 써 봤는지는 따로 확인받지 않았다. **그 밖에 미검증**: 서버 이동(transfer)과 Realms 접속, 진짜 독립 FastPack 모드 jar 와 함께 켠 경우(모드 id 만 같은 빈 모드로 잠김만 확인), 미리 불러온 팩 때문에 게임이 실제로 죽고 다음에 살아나는 흐름(표지 파일의 규칙만 검사). 서버 팩 순서는 사람이 리소스팩 화면을 손으로(서버 팩 항목의 마우스 화살표로) 조작했다는 확인을 받지 않았고, 팩을 여러 개 보내는 실제 서버, 스위치를 켠 채 게임을 다시 켜는 실행, 팩 목록을 바꾸는 다른 모드와 함께인 실행도 없다 |
| **모드 1.9.0 게임 테스트** (`testChatSearch` 와 `testConfig` 추가분) | 통과 (2026-12-04, GitHub Actions(Linux, xvfb, 소프트웨어 렌더링), 여섯 작업 모두, 실행 `47360076300`, `dcb134c`. 그 실행의 fastpack-stub 작업은 Maven Central 의 요청 과다(429)로 빌드 전에 한 번 실패해 다시 돌렸다). **Windows 와 실제 그래픽 카드에서는 돌린 적이 없다. Windows 의 키보드·한글 입력기로 검색칸에 입력하는 것은 확인하지 못했다** (한글 입력기는 윈도우 입력기를 거치므로 CI 로 볼 수 없다) |
| **런처 1.9.0 단위 테스트와 E2E** (스킨, 패치노트, 설정 페이지, 아래쪽 세 칸 버튼) | 통과 (2026-12-05, GitHub Actions(Linux), 단위 테스트와 E2E 둘 다, 실행 `47375514886`, `490a4f7`. 그 실행은 실제 Mojang 서버에서 받는 단위 테스트 하나가 연결 오류로 한 번 실패해 다시 돌렸다. Windows 개발 PC 의 `npm test`: 363개 중 360 통과, 3 건너뜀). 스킨은 가짜 Mojang 응답으로만 검사했다. E2E 는 새 구조에 맞게 고쳤다 (스킨 탭, 패치노트 페이지, 설정 페이지의 저장·되돌리기·기본값, 아래쪽 세 칸 버튼, X·Esc 로 닫기) |
| **모드 1.9.1 게임 테스트** (`testModuleKeyButton`, `testChatSearchInHudEditor` 추가분) | 통과 (2026-12-05, GitHub Actions(Linux, xvfb, 소프트웨어 렌더링), 여섯 작업 모두, 실행 `47397972273`, `7b781a2`. 버전만 바꾼 `695a1cf` 에서도 통과, 실행 `47404254809`. 이 실행은 개발 환경 작업이 Maven Central 의 요청 거절(429)로 빌드 전에 멈춰서 그 작업만 다시 돌렸다). 새 검사가 고치기 전 코드에서 실패하는 것을 실행으로 봤다: 배치 화면의 검색칸은 구현 전 `f822bff`(실행 `47386695511`), 키 버튼은 실행 `47388458161`(다섯 작업 실패, 서버 리소스팩 작업은 취소), 버튼에 걸친 검색칸은 `5cac02c`(실행 `47395434212`). 버튼과 걸친 요소를 모두 버튼 아래로 보낸 `b22a668` 은 기존 검사에서 실패했다(실행 `47395442073`, 5번). 창 높이를 바꿔(GUI 높이 300) 재는 게임 테스트는 이것이 처음이다. **Windows 와 실제 그래픽 카드에서는 돌린 적이 없다. 실제 키보드·마우스 옆 버튼으로 키를 바꿔 보지 못했다** |
| **런처 1.9.1 단위 테스트와 E2E** (따로 뜨는 창, 공식 런처 스킨 가져오기, 저장하지 않은 설정 창이 있을 때 플레이 거절) | 통과 (2026-12-05, GitHub Actions(Linux), 단위 테스트와 E2E 둘 다, 실행 `47405620100`, `28d8a23`. 앞선 `695a1cf` 의 실행 `47404254772` 은 E2E 가 페이지 창의 닫기 버튼을 `.page-close` 로 찾다가 세 개가 잡혀(페이지 창에도 세 페이지의 마크업이 다 들어 있다) Playwright 의 strict 검사에 걸렸고, 보이는 페이지의 버튼으로 좁혀 고쳤다. Windows 개발 PC 의 `npm test`: 383개 중 380 통과, 3 건너뜀). E2E 는 페이지 창마다 새 창을 받아 그 창에서 검사하도록 고쳤다 (5번 "1.9.1 의 런처: 따로 뜨는 창") |
| **모드 2.0.0 게임 테스트** (핫바 빠른 변경 `testHotbarCycle*`·`testFreelookHotbarCycleKeyConflict`, 겉날개 스왑 `testElytraSwap*`) | 통과 (2026-12-10, GitHub Actions(Linux, xvfb, 소프트웨어 렌더링), 여섯 작업 모두, 실행 `48514092619`, `940ea44`. 그 전 최종 고치기의 머리 `faf7423` 에서도 여섯 작업 통과(실행 `48501719267`), 두 기능을 합친 `37a0510` 에서도 여섯 작업 통과(실행 `48492573523`)). 두 번째 고치기에서 더한 `testElytraSwapWaitsForHotbarCycle` 은 미루기를 뺀 버릴 커밋 `0eb18bf` 에서 다섯 작업 모두 휠과 같은 틱(0틱째)에 바꿔 입어 실패했다(실행 `48512131817`. 서버 리소스팩 작업은 통과). 최종 고치기에서 더한 검사가 고치기 전 코드에서 실패하는 것을 실행으로 봤다: 자리 잡기의 150 ms 조건을 뺀 버릴 커밋 `a837a58` 에서 `testHotbarCycleTransientPrefix` 6) 이 다섯 작업 모두 실패(실행 `48498407367`), `testHudAboveChat` 의 흔들림(잰 뒤 FPS 자릿수가 바뀜)은 FPS 상자를 줄이는 버릴 커밋 `8abdd10` 에서 다섯 작업 모두 실패(실행 `48494282238`)하고, 고친 `acfcf06` 에 `testHotbarCycleTransientPrefix` 6) 을 더한 `12bc3ce`(그 버릴 커밋을 아직 되돌리지 않은 채, 즉 FPS 상자를 줄인 채)에서 통과(실행 `48495950275`. 이 실행의 서버 리소스팩 작업은 테스트 도구의 네트워크 동기화 검사가 전용 서버를 멈춰서 그 작업만 한 번 다시 돌렸다). **Windows 와 실제 그래픽 카드, 부정행위 방지·플러그인이 있는 실제 서버에서는 돌린 적이 없다** |
| **런처 2.0.0 단위 테스트, E2E, 실행 확인** (프로필, 옛 폴더 옮기기, 설정 가져오기, 옵티파인, 스크린샷 폴더 탐색, Windows `launch-smoke` 8칸) | 통과 (2026-12-10, GitHub Actions, 단위 테스트와 E2E(Linux), `launch-smoke` 8칸(Windows: 1.20.1·1.21.4·26.3 × Fabric·바닐라, 1.20.1·1.21.4 옵티파인), 실행 `48514092428`, `940ea44`. 앞선 `faf7423` 에서도 통과, 실행 `48501719486`). 읽을 수 없는 스크린샷 폴더 칸의 E2E 검사는 고치기 전 `87366b4` 에서 실패하는 것을 봤다(실행 `48501228524`. 같은 실행의 `launch-smoke` 8칸은 통과). 두 번째 고치기에서 더한 다시 연결된 옛 폴더의 단위 테스트(3초 한도, 더하지 못하면 한 번만 알림의 세 원인)는 고치기 전 코드에서 실패하는 것을 개발 PC 에서 봤다 (답하지 않는 읽기에서는 시작이 끝나지 않아 10초에 시간 초과, 세 원인 모두 알림 없이 `none`). Windows 개발 PC 의 `npm test`: 611개 중 608 통과, 3 건너뜀. **옛 `.cafeteria` 를 프로필로 옮기기와 자동 업데이트는 사용자가 실제 PC 에서 잘 된다고 확인했다 (2026-12-11). 그 밖의 것은 4번 16** |
| **모드 2.1.0 게임 테스트** (26.3 판 `mod-26.3/`: 2.0.0 까지의 게임 테스트를 모두 옮긴 것과 키 코드 단위 테스트 `KeyCodesTest`) | 통과 (2026-12-10, GitHub Actions(Linux, xvfb, 소프트웨어 렌더링), 여섯 작업 모두(개발 환경·배포용 jar·빈 FastPack 모드 작업은 믹스인 엄격 검사), 실행 `48565630863`, `4a16e58`. `main` 에 합친 `2761c42` 에서도 여섯 작업 통과(실행 `48568453327`), 같은 커밋에서 1.21.4 모드도 여섯 작업 통과(실행 `48568453290`). 이 두 실행은 캐시 채우기 작업이 Maven Central 의 요청 과다(429)로 한 번 실패해 다시 돌렸다). **Windows 와 실제 그래픽 카드, 실제 한국어 키보드에서는 돌린 적이 없다 (4번 19)** |
| **런처 2.1.0 단위 테스트, E2E, 실행 확인** (26.3 프로필에 `+26.3` jar 넣기, 설치 파일에 jar 둘, `copy-mod.js` 의 jar 버전 확인) | 통과 (2026-12-10, GitHub Actions, 단위 테스트와 E2E(Linux), `launch-smoke` 8칸(Windows. 26.3 Fabric 칸은 모드 목록에 `cafeteria` 가 있어야 통과), 실행 `48565630854`, `4a16e58`. `main` 에 합친 `2761c42` 에서도 통과, 실행 `48568453660`). Windows 개발 PC 의 `npm test`: 619개 중 616 통과, 3 건너뜀. **실제 Windows PC 에서 사람이 써 보지 못했다 (4번 19)** |
| **모드 2.2.0 게임 테스트** (26.4 판 `mod-26.4/`: 26.3 의 게임 테스트를 26.4 로 옮긴 것과 단위 테스트 `KeyCodesTest`·`MathUtilTest`, 표지판 줄의 한/영 표시와 꽉 찬 줄 검사) | 통과 (2026-12-11, GitHub Actions(Linux, xvfb, 소프트웨어 렌더링), 캐시 채우기와 여섯 작업 모두(개발 환경·배포용 jar·빈 FastPack 모드 작업은 믹스인 엄격 검사). 릴리스한 `main` 의 `b9544d7` 에서 26.4 모드 실행 `48606108381`, 1.21.4 모드(`mod_version` 만 바뀜) `48606108404`, 26.3 모드 `48606108687`(세 번째 시도. 앞의 두 번은 캐시 채우기에서 Maven Central 429). 브랜치에서는 `f6867aa` 의 26.4 실행 `48602259699`, 그 앞 `6190ded` 의 26.4·1.21.4·26.3 실행 `48588937517`·`48588937561`·`48588937296`. 표지판 검사 둘은 고침을 뺀 임시 브랜치에서 실패하는 것도 확인했다(`48602272950`, `48602269581`). **Windows 와 실제 그래픽 카드, 실제 한국어 키보드에서는 돌린 적이 없다. 움직이는 엔티티 위 체력바의 위치 보간은 게임 테스트가 잡지 못한다 (5번)** |
| **런처 2.2.0 단위 테스트, E2E, 실행 확인** (26.4 프로필에 `+26.4` jar 넣기, 설치 파일에 jar 셋, `copy-mod.js` 의 jar 셋과 버전 확인, 프로필 만들기의 버전 목록에 26.4) | 통과 (2026-12-11, GitHub Actions, 단위 테스트와 E2E(Linux), `launch-smoke` 10칸(Windows. 26.3·26.4 Fabric 칸은 모드 목록에 `cafeteria` 가 있어야 통과). 릴리스한 `main` 의 `b9544d7` 에서 실행 `48606108412`, 브랜치에서는 `f6867aa` 의 `48602261193`, `6190ded` 의 `48588937402`). Windows 개발 PC 의 `npm test`(`b9544d7`): 623개 중 620 통과, 3 건너뜀. 설치 파일은 `b9544d7` 에서 빌드했고, 릴리스에 올린 세 파일의 sha256 이 빌드 결과와 같고 `latest.yml` 의 해시·크기가 설치 파일과 맞는 것을 확인했다. **실제 Windows PC 에서 사람이 써 보지 못했다 (4번 19)** |
| **모드 2.2.1 게임 테스트** (26.4 표지판의 꽉 찬 줄: 받침 있는 글자를 넓게 재는 글꼴을 줄에 끼우고 같은 길이로 바꾸는 키가 거절된 뒤 다음 키가 글자를 덮어쓰지 않는지, `testKoreanSignAndBook`) | 통과 (2026-12-11, GitHub Actions(Linux, xvfb, 소프트웨어 렌더링), 캐시 채우기와 여섯 작업 모두(개발 환경·배포용 jar·빈 FastPack 모드 작업은 믹스인 엄격 검사). 릴리스한 `main` 의 `9d943f6` 에서 26.4 모드 실행 `48767181219`, 1.21.4 모드(`mod_version` 만 바뀜) `48767181346`(두 번째 시도. 첫 번째는 캐시 채우기에서 Maven Central 429), 26.3 모드(`mod_version` 만 바뀜) `48767181265`. 브랜치 `feature/2.3.0` 의 `7c8a4f2` 에서 26.4·1.21.4·26.3 실행 `48716712860`·`48716712755`·`48716712785`, 고침을 넣은 `ff4e7bf` 의 26.4 실행 `48671916333`. 고치기 전 코드에서 실패하는 것도 봤다(`48671843575`). **실제 한국어 키보드와 실제 리소스팩 글꼴로는 확인하지 못했다** |
| **런처 2.2.1 단위 테스트, E2E, 실행 확인** (모드 옮기기, 다른 버전 모드 묶음, 설정 백업·[설정 되돌리기], 다른 버전끼리 `options.txt` 합치기, 다른 클라이언트 가져오기의 `options.txt` 합치기, 가져오기 창의 방향 표시, 정식판 대기 옵티파인 프로필) | 통과 (2026-12-11, GitHub Actions, 단위 테스트와 E2E(Linux), `launch-smoke` 10칸(Windows). 릴리스한 `main` 의 `9d943f6` 에서 실행 `48767181206`, 브랜치에서는 `11651b5` 의 `48765006716`, `d9d214d` 의 `48759127233`). Windows 개발 PC 의 `npm test`(`6210919`, `main` 의 `9d943f6` 와 같은 트리): 765개 중 762 통과, 3 건너뜀. 설치 파일은 `6210919` 에서 빌드했고, 릴리스에 올린 세 파일의 sha256 이 빌드 결과와 같고 `latest.yml` 의 해시·크기가 설치 파일과 맞는 것을 확인했다. **실제 Windows PC 에서 사람이 써 보지 못했다 (모드 옮기기, [설정 되돌리기], 2.2.0 → 2.2.1 자동 업데이트)** |
| **모드 2.3.0 게임 테스트** (1.20.1 판 `mod-1.20.1/`: 1.21.4 의 게임 테스트를 1.20.1 로 옮긴 것(겉날개 스왑 검사는 없음), 옮겨 둔 클라이언트 게임 테스트 API 4.1.1 의 증명, 1.20.1 에서 더한 검사 `testHudFallback`·`testTabListOverHud`·`testHealthBarUnderHotbar`·`testConfig` 의 겉날개 스왑 항목 부분·서버 리소스팩 작업의 늦게 온 서버 팩) | 통과 (2026-12-11, GitHub Actions(Linux, xvfb, 소프트웨어 렌더링), 캐시 채우기와 여섯 작업 모두(개발 환경·배포용 jar·빈 FastPack 모드 작업은 믹스인 엄격 검사). 릴리스한 `main` 의 `f49c399` 는 버전을 올린 `feature/2.3.0` 의 `42b4661` 과 같은 트리이고, `42b4661` 에서 1.20.1 `48790235432`, 1.21.4 `48790235332`, 26.3 `48790235427`, 26.4 `48790235517` 이 모두 통과했다 (1.20.1 은 캐시 채우기가 Maven Central 429 로 실패해 그 작업만 다시 돌려 통과). 마지막 모드 코드 변경 `c146f06`(늦게 온 서버 팩 고침)에서 실행 `48784083722`(개발 환경 작업은 게임 에셋 받기가 네트워크 문제로 실패해 그 작업만 다시 돌려 통과). 그 앞의 모드 코드 변경 `3ec9879` 에서 `48759845741`, 런처 변경 `ba8fd2e` 에서도 통과 `48768364886`). 고치기 전 코드에서 실패하는 것을 실행으로 봤다: 서버 리소스팩 작업 `48736607360`(같은 서버 1번째 나가기에서 기대 0번 실제 1번), 멘션 알림 `48741124270`, 채팅 검색 손잡이 끌기 `48752093720`, Tab 목록이 HUD 를 덮는지 `48719640455`, 체력바가 핫바 뒤에 비치는지 `48725342687`, 서버 목록의 뒤로 가기 버튼 `48753628461`, 일부러 깨뜨린 설정 읽기 `48757408145`, 늦게 온 서버 팩 `48783152157`(버릴 브랜치의 `38eb9e8`: 다른 서버에서 다 받아진 경우와 메뉴에서 다 받아진 경우 모두 다 받아진 뒤 마지막 서버 팩 기록이 생김). 서버 리소스팩 작업은 바꾼 검사(`mutation`)로도 `48740923582`, `48740973883` 에서 기대한 곳에서 실패했다. **Windows 와 실제 그래픽 카드, Java 17 + LWJGL 3.3.1 에서 Sodium 과 함께 돌리는 것은 확인하지 못했다 (4번 22). 사용자가 실제 1.20.1 게임에서 써 보지 못했다** |
| **런처 2.3.0 단위 테스트, E2E, 실행 확인** (1.20.1 프로필에 `+1.20.1` jar 넣기, 설치 파일에 jar 넷, `copy-mod.js` 의 jar 넷과 버전 확인, 1.20.1 Fabric 칸이 `cafeteria` 를 본다) | 통과 (2026-12-11, GitHub Actions, 단위 테스트와 E2E(Linux), `launch-smoke` 10칸(Windows. 1.20.1·1.21.4·26.3·26.4 Fabric 칸은 모드 목록에 `cafeteria` 가 있어야 통과. 1.20.1 칸은 Java 17 런타임(`java-runtime-gamma`)에서 `cafeteria 2.2.1+1.20.1`(브랜치의 실행) 이 올라온 것을 로그로 봤다). 릴리스한 `main` 의 `f49c399` 와 같은 트리인 `42b4661` 에서 실행 `48790235367`, 브랜치의 `8963164` 에서 `48771563075`. 앞선 `ba8fd2e` 의 실행 `48768364771` 은 E2E 가 `resources/mods` 에서 처음 찾은 jar(리눅스에서는 1.20.1 판)를 1.21.4 용으로 가정해 실패했고 고쳤다). Windows 개발 PC 의 `npm test`(`42b4661`, `main` 의 `f49c399` 와 같은 트리): 767개 중 764 통과, 3 건너뜀. 설치 파일은 `42b4661` 에서 빌드했고, 릴리스에 올린 세 파일의 sha256 이 빌드 결과와 같고 `latest.yml` 의 해시·크기가 설치 파일과 맞는 것을 확인했다. **실제 Windows PC 에서 사람이 써 보지 못했다** |
| **모드 2.3.1 게임 테스트** (네 트리: `PackLoadingTest`(목록·글꼴·아틀라스가 바닐라와 같은지, 전체 훑기 0번), `ServerResourcePackTest` 의 다른 서버 단계와 미리 불러오기 한도) | 통과 (2026-12-17, GitHub Actions(Linux, xvfb, 소프트웨어 렌더링), 캐시 채우기와 여섯 작업 모두. 릴리스한 커밋에서 1.21.4 `50017115349`, 1.20.1 `50017115352`, 26.3 `50017115444`, 26.4 `50017115275`. 1.21.4 는 Maven Central 의 429 로 한 번 다시 돌렸다). 검사가 지키는지도 봤다: 믹스인을 하나씩 뺀 여섯 판과 옛 동작으로 되돌린 판이 저마다 자기 문구로 실패했다 (`50004067248`, `50003552521`, 1.20.1 은 `50008211470`). 전체 리뷰에서 고친 넷의 검사도 고치기 전 코드에서 실패하는 것을 봤다 (`50014982737`, `50016933062`, 1.20.1 은 `50016923715`). **실제 Windows 와 실제 서버의 팩으로는 확인하지 못했다** |
| **모드 2.3.1 걸린 시간** (만든 팩: 파일 3만 개, 네임스페이스 100개, 오버레이 7개, 글꼴 공급자 1,500개) | 같은 러너에서 빠른 길과 바닐라대로를 번갈아 두 번씩 쟀다 (`tmp/` 브랜치, 실행 `50008588278`). 팩을 켜고 다시 읽기가 끝날 때까지: 1.21.4 는 3.4·2.8초 대 82.0·90.5초, 1.20.1 은 2.8·1.8초 대 7.7·6.9초, 26.3 은 4.9·3.4초 대 90.5·89.5초, 26.4 는 4.1·2.7초 대 62.6·59.7초 (실행 `50012561436`). 러너의 값이라 사용자 PC 의 값은 아니다 |
| **런처 2.3.1 단위 테스트, E2E, 실행 확인** (홈에서 알림이 [플레이]·프로필 고르기를 덮지 않는지: 창 크기 둘) | 통과 (2026-12-17, GitHub Actions, 릴리스한 커밋에서 `50017115366`. 실제 Mojang 서버에 묻는 단위 테스트 하나가 연결 끊김으로 실패해서 한 번 다시 돌렸다). 옛 모양으로 되돌린 판은 알림이 `#play-button` 과 겹친다고 실패하는 것을 봤다 (`50003843080`) |
| **모드 2.4.0 게임 테스트** (네 트리: 전체 스위치(화면 그림, 키, 저장 파일), 카드와 탭, 공통 틀의 스크롤·메뉴 키·일시정지, 설명과 [R], 슬라이더의 방향키·휠, 키 겹침, 매크로와 색 화면, 배치 화면의 되돌리기·[+ 추가]·손잡이·이름, Esc 메뉴의 버튼, 첫 안내, 갑옷 자리, HUD 의 그리기 횟수, 누르고 있는 Enter) | 통과 (2026-12-18, GitHub Actions(Linux, xvfb, 소프트웨어 렌더링), 캐시 채우기와 여섯 작업 모두. 릴리스한 코드인 `a0ea4c3` 에서 1.21.4 `50098085176`, 1.20.1 `50098085097`, 26.3 `50098085125`, 26.4 `50098085064`. 그 뒤로 `main` 의 `7174fa1` 까지는 README 그림만 바뀌었다). 새 검사는 기능이 없는 코드에서 먼저 실패하는 것을 봤다 (`tmp/` 브랜치). 전체 리뷰에서 고친 것의 검사도 그렇다 (`50093816961`, `50093861443`, `50093907814`, `50093953088`). Mod Menu 와 함께는 한 번 돌려 Esc 메뉴의 자리만 봤다 (`50047378586`, 1.21.4). **실제 Windows 게임에서 사람이 써 보지 못했다 (4번 31)** |
| **모드 2.4.0 의 HUD 그리는 시간** (1.21.4, 같은 종류의 러너, 소프트웨어 렌더링) | 기본으로 켜진 HUD 한 프레임이 207~272us 에서 122~166us 로 줄었다 (고치기 전 `50048211986`, 고친 뒤 `50052914728`). 러너의 값이라 사용자 PC 의 값은 아니다 |
| **런처 2.4.0 단위 테스트, E2E, 실행 확인** (Cafeteria 끄고 켜기, 내 모드의 찾기·거르기·되돌리기, 다른 버전용 표시, 휴지통(가짜), 카드의 [플레이], 남은 시간, 알림의 한도와 [복사], 스크린샷 여러 장 지우기, 읽을 수 없는 `mods` 폴더, 설치본의 업데이트와 로그인 순서(가짜)) | 통과 (2026-12-18, GitHub Actions, 단위 테스트와 E2E(Linux), `launch-smoke` 10칸(Windows), 실행 `50098085112`, `a0ea4c3`). Windows 개발 PC 의 `npm test`: 820개 중 817 통과, 3 건너뜀, 실패 0. 설치 파일은 `685e75d`(합친 `main` 과 같은 내용)에서 빌드했고, 안의 소스와 모드 jar 넷이 빌드한 것과 같은지, 릴리스에 올린 세 파일을 다시 받아 빌드 결과와 같은지, `latest.yml` 의 해시·크기가 맞는지 확인했다. **실제 Windows 설치본에서 사람이 써 보지 못했다 (4번 31)** |
| **모드 2.5.0 게임 테스트** (네 트리. 새 검사: 갑옷 HUD 의 내구도 막대(닳은 것에만, HUD 크기 50%·200%)와 왼손 줄(`checkArmorGauges`), 여섯 줄일 때의 기본 자리(`testArmorDefaultPlace`), 닳은 것이 둘일 때의 그리기 횟수(1.x 의 `testHudDrawCalls`)) | 통과 (2026-12-19, GitHub Actions(Linux, xvfb, 소프트웨어 렌더링), 캐시 채우기와 여섯 작업 모두. 릴리스할 코드인 `2163c9e` 에서 1.21.4 `50457403021`, 1.20.1 `50457402919`, 26.3 `50457403026`, 26.4 `50457403104`. 모드 코드는 `aa2cc74` 와 같고(`mod_version` 만 다르다) 거기서도 네 워크플로가 모두 통과했다: `50454819117`, `50454819037`, `50454819017`, `50454819027`). 갑옷 HUD 의 검사를 먼저 넣고(`6e98861`) 구현했다(`ce5e245`). **실제 Windows 게임에서 사람이 써 보지 못했다** (실제 그래픽 카드에서 갑옷 HUD 를 보는 것 포함) |
| **런처 2.5.0 단위 테스트, E2E, 실행 확인** (옛 말 검사(`wording.test.js`), 프로필 카드의 [⋯] 메뉴, 내 모드·모드 찾기의 프로필 선택 칸, 설정 창의 폴더 칸·[변경 취소]·공식 런처 위치 줄, 매크로 안내, 켜 둔 동안의 새 버전 확인(단위 테스트는 가짜 시계, E2E 는 창으로 돌아올 때의 확인을 가짜 업데이트로), 움직임과 움직임 끄기(`motion.test.js`, E2E), 낱말 가운데 줄바꿈(E2E 의 `brokenWords`)) | 통과 (2026-12-19, GitHub Actions, 단위 테스트와 E2E(Linux), `launch-smoke` 10칸(Windows), 실행 `50457402903`, `2163c9e`). Windows 개발 PC 의 `npm test`: 847개 중 844 통과, 3 건너뜀, 실패 0 (`2163c9e`). 설치 파일은 `2163c9e`(합친 `main` 의 `aa4984c` 와 코드가 같다)에서 빌드했고, 설치 파일을 만든 `win-unpacked` 의 소스와 모드 jar 넷이 빌드한 것과 같은지, 릴리스에 올린 세 파일을 다시 받아 빌드 결과와 같은지, `latest.yml` 의 해시·크기가 맞는지 확인했다. **실제 Windows 설치본에서 사람이 써 보지 못했다**: 새 화면과 움직임(Windows 의 애니메이션 효과를 끈 경우 포함), 설치본이 켜 둔 동안 한 시간마다 확인하는 것, 2.4.0 → 2.5.0 자동 업데이트 |
| **모드 2.5.1·2.5.2 게임 테스트** (네 트리. 2.5.1 의 새 검사: 앞뒤 차례(`testHudLayerOrder`, `testHudLayerMenu`), 세부 설정 화면의 Tab·휠·슬라이더(`testDetailFocusScroll`, `testSettingWheelAndArrows`), 버튼 막대 위의 메뉴 줄) | 통과 (2026-12-19, GitHub Actions. 2.5.1 은 `3a55f8d` 와 `main` 의 `4fa5917` 에서 네 트리 모두. 2.5.2 는 `c6b2e28` 에서 네 트리 모두. 네트워크(에셋 받기)로 한 번, 26.3 Sodium 작업의 `testScreenshotCopy` 로 한 번 떨어진 작업은 다시 돌려 통과. 앞 스크린샷의 안내가 채팅을 비운 뒤에 늦게 오면 그 검사가 떨어질 수 있다) |
| **런처 2.5.1·2.5.2 단위 테스트, E2E, 실행 확인** | 통과 (2026-12-19, GitHub Actions. Windows 에서 `npm test` 847개 실패 0. 올린 세 파일이 로컬 빌드와 같고 `latest.yml` 의 크기·sha512 가 설치 파일과 같은 것을 확인) |
| **모드 2.6.0 게임 테스트** (다른 판의 코드는 2.5.3 과 같고 `mod_version` 만 다르다. 새로 도는 것은 26.4.1: `gametest-26.4.yml` 이 게임 작업 여섯을 26.4 와 26.4.1 로 한 번씩 돌린다) | 통과 (2026-12-24, GitHub Actions(Linux, xvfb, 소프트웨어 렌더링), 모든 작업. `b672de8` 에서 1.21.4 `51357390370`, 1.20.1 `51357390339`, 26.3 `51357390534`, 26.4·26.4.1 `51357390323`. 그 뒤 `mod-26.4/` 는 Gradle 파일의 주석만 바뀌었고 `fe9786d` 에서 26.4·26.4.1 `51366187310`. 이때 26.4.1 의 Sodium 작업이 `testScreenshotCopy` 로 한 번 떨어져서 그 작업만 다시 돌려 통과했다: 앞 스크린샷의 안내가 채팅을 비운 뒤에 들어온 것이고, 고침은 `fix/flaky-tests` 의 `b4e6c20` 에 있다). **26.4.1 을 실제 PC 에서 사람이 써 보지 못했다** (4번 38) |
| **런처 2.6.0 단위 테스트, E2E, 실행 확인** (계정 전환: 추가·전환·로그아웃·만료·쓰지 못했을 때, 설치본의 로그인 순서(가짜 로그인 서버), 스킨 탭이 계정을 따라가는 것. 설정 창의 프로필 선택 칸과 [다른 프로필에서 가져오기], 그때 런처 창에 떠 있던 모드팩 창과 모드 삭제, 폴더를 읽을 수 없는 프로필. 26.4.1 의 버전 표, `options.txt` 변환, jar 다섯) | 통과 (2026-12-24, GitHub Actions, 단위 테스트와 E2E(Linux), `launch-smoke` 12칸(Windows. 26.4.1 의 Fabric·바닐라 포함), 실행 `51366187216`, `fe9786d`). Windows 개발 PC 의 `npm test`: 877개 중 874 통과, 3 건너뜀, 실패 0. 설치 파일은 같은 코드에서 빌드했고, 안의 소스와 모드 jar 다섯이 빌드한 것과 같은지 확인했다. **실제 Microsoft 계정 둘, 실제 Windows 에서 본 설정 창, 2.5.3 에서 2.6.0 으로의 자동 업데이트는 확인하지 못했다** (4번 38) |
| **모드 2.6.1 게임 테스트** (Sodium 의 비디오 설정: `testSodiumVideoSettings`, 26.3 · 26.4 · 26.4.1 의 Sodium 작업만. "포화도 바로 반영" 을 지운 뒤의 네 판 전체) | 통과 (2026-12-24, GitHub Actions, 모든 작업, `5dfe320`: 1.21.4 `51384604169`, 1.20.1 `51384604000`, 26.3 `51384604378`, 26.4·26.4.1 `51384604116`). **고치기 전에는 떨어지는 것도 봤다**: 같은 검사를 고침 없이 돌리면 26.4 에서 제보의 로그와 같은 자리(`BigramSearchIndex.addLeadingBigram`)의 `StringIndexOutOfBoundsException` 으로 (`51378364202`), 빈 이름을 먼저 만나게 하면 세 버전 모두 `IllegalStateException` 으로 실패했다 (`51375731949`, `51375731975`). 스크린샷 `sodium-video-settings` 에서 화면이 열린 것도 봤다. **실제 PC 에서 실제 서버의 리소스팩으로는 확인하지 못했다** (4번 38 의 (마)) |
| **런처 2.6.1 단위 테스트, E2E, 실행 확인** (런처의 코드는 2.6.0 과 같고 번호와 패치노트만 다르다. 실행 확인은 Sodium 이 없는 게임에 `Error loading class` 경고가 남지 않는 것을 본다) | 통과 (2026-12-24, GitHub Actions, 단위 테스트와 E2E(Linux), `launch-smoke` 12칸(Windows), 실행 `51384604531`, `5dfe320`. 단위 테스트 하나가 러너에서 Mojang 서버에 연결하지 못해(`NETWORK`) 한 번 떨어져 그 작업만 다시 돌렸다). 그 전의 `65c91d3` 에서는 실행 확인의 26.3 · 26.4 · 26.4.1 Fabric 칸이 그 경고로 떨어졌고(`51378363839`), `util/MixinPlugin` 을 더한 뒤 통과했다. Windows 개발 PC 의 `npm test`: 877개 중 874 통과, 3 건너뜀, 실패 0. 설치 파일은 같은 코드에서 빌드했고, 안의 소스와 모드 jar 다섯이 빌드한 것과 같은지 확인했다 |
| **모드 2.6.2 게임 테스트** (콤보와 리치의 유지 시간: `testCombat` 의 `checkCombatHold`, `testHoldSliders`, `testCombatClearedAfterLeaving`, 1.20.1 의 `testCombatClearedOnServerSwitch`. Esc 메뉴의 두 버튼: `testPauseButtons`, `testServerList`. 배치 화면: `testHudLayerMenu`, `testChatSearchInHudEditor`, `testHudHelp`) | 통과 (2026-12-24, GitHub Actions, 모든 작업, `0df12e1`: 1.21.4 `51402648378`, 26.3 `51402648365`, 26.4·26.4.1 `51402648412`. 1.20.1 은 게임 테스트만 두 군데 고친 `514e616` 의 `51413949315`: `0df12e1` 의 실행 `51402648441` 은 Xaero 작업이 월드를 나가다 멈췄고(5번 "2.6.2 의 모드"의 검사 항목), `e2727c7` 의 실행 `51410766987` 은 Sodium 작업에서 테스트 도구가 패킷 신호를 놓쳤다(5번의 1.20.1 "게임 테스트와 바꾼 검사")). **기능이 없으면 떨어지는 것도 봤다** (임시 브랜치): 콤보의 유지 시간과 Esc 메뉴의 버튼이 없는 판 `51396853916`, 리치의 유지 시간이 없는 판 `51400139778`, 월드에서 나가도 콤보가 남게 한 판 `51397035014`, 리치가 남게 한 판 `51400146802`, 서버를 옮겨도 지우지 않는 1.20.1 판 `51402696469`. 스크린샷 `pause-buttons-…`, `combat-hold`, `settings-combo-forever`, `settings-reach-forever` 도 눈으로 봤다. **실제 PC 의 게임과 실제 서버의 싸움에서는 확인하지 못했다** |
| **런처 2.6.2 단위 테스트, E2E, 실행 확인** (늦게 닿은 옛 업데이트 상태가 [재시작해서 설치] 를 숨기지 않는 것: `updater.test.js`) | 통과 (2026-12-24, GitHub Actions, 단위 테스트와 E2E(Linux), `launch-smoke` 12칸(Windows), 실행 `51402648397`, `0df12e1`). Windows 개발 PC 의 `npm test`: 879개 중 876 통과, 3 건너뜀, 실패 0. 설치 파일은 같은 코드에서 빌드했고, 안의 소스와 모드 jar 다섯이 빌드한 것과 같은지 확인했다 |
| **모드 2.6.3 게임 테스트** (콤보가 유지 시간 동안 이어지는 것: `testCombat` 의 `checkCombatHold`) | 통과 (2026-12-24, GitHub Actions, 모든 작업, `2fc41a7`: 1.21.4 `51421005426`, 1.20.1 `51421005499`, 26.3 `51421005186`, 26.4·26.4.1 `51421005390`). **고치기 전에는 떨어지는 것도 봤다**: 새 검사를 2.6.2 의 코드에서 돌리면 0.5초·5초·무기한의 콤보가 모두 다르다고 나온다 (임시 브랜치의 실행 `51420426743`). **실제 PC 와 실제 서버의 싸움에서는 확인하지 못했다** |
| **런처 2.6.3 단위 테스트, E2E, 실행 확인** (런처의 코드는 2.6.2 와 같고 번호와 패치노트만 다르다) | 통과 (2026-12-24, GitHub Actions, 단위 테스트와 E2E(Linux), `launch-smoke` 12칸(Windows), 실행 `51421005580`, `2fc41a7`. 단위 테스트 하나가 러너에서 Mojang 서버에 연결하지 못해(`NETWORK`) 한 번 떨어져 그 작업만 다시 돌렸다). Windows 개발 PC 의 `npm test`: 879개 중 876 통과, 3 건너뜀, 실패 0. 설치 파일은 같은 코드에서 빌드했고, 안의 소스와 모드 jar 다섯이 빌드한 것과 같은지 확인했다 |
| **모드 2.7.0 게임 테스트** (잠수크래프트 연동: `testJamsucraft`, `testJamsucraftInGame`, 전용 서버에 드나드는 `testPlaying`. Esc 메뉴의 두 버튼: `testPauseButtons`) | 통과 (2026-12-25, GitHub Actions, 모든 작업, `bde8a90`: 1.21.4 `51617644446`, 1.20.1 `51617644364`, 26.3 `51617644390`, 26.4·26.4.1 `51617644353`) |
| **런처 2.7.0 단위 테스트, E2E, 실행 확인** (`jamsucraft` 를 겹치는 모드로) | 통과 (2026-12-25, GitHub Actions, 실행 `51615182998`, `44f9048`. 그 뒤로 런처는 바뀌지 않았고 모드의 작은 고침만 더해졌다) |
| **모드 2.7.1 게임 테스트** (화면 밖의 체력바: `checkHealthBarVisibility` 의 고개를 5도 든 자리와 이름 줄만 화면 밖으로 나간 자리, `checkHealthBarPlayer` 의 화면 위쪽 밖. 카메라 바로 앞: 기준점을 0.3칸 앞에 둔 자리) | 통과 (2026-12-25, GitHub Actions, 모든 작업, `8062aae`: 1.21.4 `51637596068`, 1.20.1 `51637595853`, 26.3 `51637595821`, 26.4·26.4.1 `51637596116`). **고치기 전에는 떨어지는 것도 봤다** (26.4.1, 임시 브랜치): 화면 밖 검사는 2.7.0 의 코드에서(실행 `51635734628`. 화면 위로 654~1898픽셀 떨어진 곳에 폭 4086픽셀짜리 체력바), 카메라 바로 앞 검사는 화면 밖만 고친 코드에서(실행 `51637345775`. 폭 427픽셀인 화면에 폭 896픽셀짜리 체력바) |
| **런처 2.7.1 단위 테스트, E2E, 실행 확인** (런처의 코드는 2.7.0 과 같고 번호와 패치노트만 다르다) | 통과 (2026-12-25, GitHub Actions, 단위 테스트와 E2E(Linux), `launch-smoke` 12칸(Windows), 실행 `51637595892`, `8062aae`). Windows 개발 PC 의 `npm test`: 880개 중 877 통과, 3 건너뜀, 실패 0. 설치 파일은 같은 코드에서 빌드했고, 안의 소스와 모드 jar 다섯이 빌드한 것과 같은지 확인했다 |
| **가로줄이 깜빡이던 서버에서 체력바를 켜고 확인** (2.7.1) | **사용자가 해결된 것 같다고 알려 줬다 (2026-12-25, 발언: "해결된듯").** |
| **모드 2.8.0 게임 테스트** (`ItemModelTest`: 꼭짓점 바이트, 스위치, 같은 화면, 인벤토리, 움직이는 텍스처, 팩 바꾸기. 히트박스 대상: `testHitbox`) | `db87c1f` 로 GitHub Actions 에서 도는 중 (2026-12-28). 1.21.4 와 26.3 은 통과, 나머지는 1번 "지금 하던 작업"의 명령으로 본다. 클라우드 컨테이너에서는 `ItemModelTest` 만 26.4.1(Sodium·Lithium·Iris, 셰이더 켜고 끄기 포함)과 26.3(혼자, 엄격 검사)으로 돌려 통과했다 |
| **3D 모델 빨리 그리기를 실제 PC 에서** (2.8.0. 시험판 `cafeteria-fps-test` 0.1.0 으로) | **서버 로비에서만 확인** (2026-12-28, 사용자의 것이 아닌 PC, GTX 1660, Vulkan, Sodium·Iris): 98 → 143 FPS. **사람이 많은 인게임, 사용자의 PC(RTX 3060), 정식판의 스위치는 확인하지 못함** |
| 내장한 잠수크래프트를 진짜 사이트와 연결하는 것 | **확인하지 못함** (가짜 사이트로만 봤다) |
| **Ixeris 와 한국어 입력기가 함께 있는 실제 Windows PC 의 한/영 전환 (2.5.2)** | **사용자가 문제가 없어진 것 같다고 알려 줬다 (2026-12-24, 발언: "ㅇㅇ 없어진것같음").** 자동 테스트 환경에는 그 조합이 없다 (Ixeris 가 없으면 예전과 같은 길로 돈다) |
| **따로 뜨는 창을 실제 Windows 에서** (1.9.1) | **사용자가 실제 Windows 에서 잘 작동한다고 확인했다 (2026-12-11).** 항목별(작업 표시줄에 따로 보이는지, 머리 줄 끌기·최대화, 창 가장자리로 크기 바꾸기, 여러 모니터·125~150% 배율, 설정 창을 열어 둔 채 업데이트 설치)로 따로 확인받지는 않았다 |
| **공식 런처에 등록한 스킨 가져오기를 실제 파일로** (1.9.1) | **미검증.** 테스트가 만든 파일로만 확인했다 |
| **실제 계정으로 스킨·망토 바꾸기** (1.9.0) | **사용자가 실제 계정으로 스킨과 망토를 바꿔 보고 잘 작동한다고 확인했다 (2026-12-11).** 모델(클래식·슬림), "이전 스킨" 자동 보관을 항목별로 따로 확인받지는 않았다 (자동 테스트는 가짜 응답 단위 테스트) |
| **새 런처 화면을 실제 Windows 에서** (1.9.0) | **미검증.** 사이드바 아래쪽 배치, 둥근 세 칸 버튼, 페이지 열고 닫기(X·Esc), 설정 페이지의 저장 흐름, 스킨 3D 미리보기를 Windows 에서 사람이 써 본 적이 없다 |
| **런처 1.5.0 단위 테스트 298개** (Mojang·Fabric·Modrinth 실제 서버 포함) | Windows 개발 PC: 295 통과, 3 건너뜀(Windows 에서 돌지 않는 검사), 실패 0 (2026-11-30, 런처의 마지막 커밋 `d569bf7`). GitHub Actions(Linux): 298 통과 (2026-11-30, `e9a3bb3` 의 실행 `46400039458` 과 `d569bf7` 의 실행 `46402193631`, 둘 다 첫 시도) |
| **런처 1.5.0 E2E** (GitHub Actions, 소스 실행) | 통과 (2026-11-30, 런처의 마지막 커밋 `d569bf7`, 실행 `46402193631`, 첫 시도, 스크린샷 23장. 그 앞의 `e9a3bb3`, 실행 `46400039458` 도 첫 시도에 통과). 그 전 `f7290ae`(실행 `46369483005`)의 첫 시도는 맨 마지막 단계에서 실패했다 (이 표 위의 "E2E 의 맨 마지막 단계" 항목. 그 뒤 고쳤다). 1.5.0 에서 더한 검사: 가장 작은 창(920×600)에서 "내 모드"의 버튼 줄, 프로필 내보내기·가져오기(취소 버튼과 Esc 포함, 설정 없이 내보낼 때의 알림, 예전 버전이 바뀔 때의 "바꾼 모드" 알림), 긴 오류 알림, 내장 기능과 겹치는 모드, 자동 업데이트 설명 문구, 설정 공유, 게임이 켜져 있을 때 Cafeteria 설정 가져오기 거절. E2E 에는 없고 단위 테스트에만 있는 것: 게임이 켜져 있을 때의 프로필 적용(모드를 준비하는 사이에 켜진 경우 포함), 내보낸 프로필에서 겹치는 모드가 빠지는 것, 메인 프로세스가 겹치는 모드 켜기를 거절하는 것, 깨진 프로필 파일 |
| **내려받은 업데이트를 스스로 설치** (1.5.0): 한가할 때 스스로 다시 시작, 런처를 끌 때 조용히 설치 | **사용자가 실제 Windows 에서 자동 업데이트가 잘 된다고 확인했다 (2026-12-11).** 두 길(한가할 때 스스로 다시 시작, 끌 때 조용히 설치) 가운데 어느 쪽으로 설치됐는지는 따로 확인받지 않았다. 판단 로직(기다림, 취소, 버전마다 한 번, 시도 기록)은 가짜 업데이터 단위 테스트가 확인한다 |
| **모드 프로필, Cafeteria 설정 공유를 실제 PC 에서** (1.5.0) | 미검증. 두 PC 사이에서 주고받아 본 적이 없고, 실제 운영체제 대화상자, Windows 의 파일 잠금, 적용 도중 런처가 강제로 꺼진 경우, CurseForge 에서 받은 모드가 든 프로필(API 키 없음)을 해 보지 못했다 |
| **게임 실행 표지 파일의 전체 흐름** (1.5.0) | 따로따로만 확인했다. 모드가 파일을 만들고 갱신하고 지우는 것은 게임 테스트와 CI 로, 런처가 그 파일을 보고 거절하는 것은 단위 테스트와 E2E(테스트가 직접 만든 표지 파일)로 봤다. 실제 게임이 쓴 표지를 보고 런처가 거절하는 것을 이어서 본 적은 없다. Windows 에서는 게임 밖에서 `RunningMarker` 클래스만 돌려 봤다 |
| **멘션 알림의 실제 소리와 실제 서버** (1.5.0) | **소리는 사용자가 실제 게임에서 잘 난다고 확인했다 (2026-12-11).** CI 에는 소리 장치가 없어서 "종소리를 이 음높이와 음량으로 내라"는 요청이 나가는 것까지만 본다. 채팅 플러그인이 있는 서버에서 울리는지는 따로 확인받지 않았다 (테스트는 `tellraw` 로 흉내 낸 줄로만 본다) |
| **체력바와 Iris·셰이더 팩** (1.5.0) | 미검증 |

## 4. 남은 일

### 사용자의 결정을 기다리는 것

1. **Microsoft 로그인 + 게임 직접 실행**: 구현됨. 아래 "1.3.0 에서 해결한 것" 참고.
2. **포션 HUD 의 "기본 아이콘 숨김" 기본값**: 지금은 꺼짐. 켜짐으로 바꿀지 물어봤고 답을 받지 못했다.
3. **릴리스 자동화 (GitHub Actions)**: 태그를 올리면 빌드해서 릴리스를 만드는 워크플로를 제안했고 답을 받지 못했다.
4. ~~1.5.0 을 `main` 에 합치고 릴리스할지~~ 1.5.0 은 2026-11-30 에 릴리스했다.
5. **프로필을 적용할 때 "프로필에 없는 내 모드는 끄기"의 기본값.** 지금은 켜짐이다 (프로필 = 준 사람의 구성 그대로). 받는 사람이 원래 쓰던 모드를 켜 둔 채 프로필의 모드를 더하는 쪽이 기본이어야 한다면 꺼짐으로 바꾼다.
6. **독립 FastPack 모드를 모드 id `fastpack` 만으로 알아보는 것.** 같은 id 를 쓰는 다른 모드가 있으면 그것도 꺼지고 켤 수 없다.
7. **인벤토리 HUD 의 기본 위치** (지금은 화면 오른쪽 위). 릴리스한 뒤에 바꾸면 이미 설정 파일이 있는 사용자에게는 적용되지 않는다. 알려진 겹침은 5번 "1.5.0 의 인벤토리 HUD 와 컨테이너 미리보기"에 있다.
8. **멘션 알림의 기본값과, 플러그인이 만든 접속·환영·킬 안내에 울리는 것** (모듈은 지금 기본 꺼짐. 킬 로그 같은 줄에도 울릴 수 있어서, 업데이트한 기존 사용자에게 갑자기 소리가 나지 않게 했다). 그 줄들을 어떻게 할지 고를 것: 그대로 둔다 / 서버에 들어간 직후 잠깐 울리지 않는 시간을 둔다 / "서버 메시지도 확인"(`mention_system`)의 기본값을 꺼짐으로 바꾼다 (그러면 채팅 플러그인을 쓰는 서버에서는 멘션에도 울리지 않는다). 닉네임 강조, 소리 고르기, 별명 추가는 넣지 않았다.
9. **서버 팩 순서 기억을 서버마다 따로 둘지** (지금은 모든 서버 공통).
10. **사용자의 게임 폴더에 들어 있는 독립 FastPack 모드 파일을 언제 지울지.** 1.5.0 런처는 플레이할 때 그 파일을 꺼 두기만 한다. 지우는 것은 1.5.0 을 설치해서 확인한 뒤로 미뤄 뒀다. 내장 FastPack 이 잘 작동한다고 사용자가 확인했다 (2026-12-11). 독립 모드 파일을 지울지는 아직 정하지 않았다.
11. **1.5.0 의 설계·계획 문서를 저장소에 올릴지.** 지금은 올리지 않았고, 결정과 이유는 이 문서의 5번에 옮겨 적었다.
12. ~~채팅 검색의 기본 키 Y 가 Xaero's Minimap 의 "Minimap Settings" 키(기본 Y)와 겹친다.~~ **사용자 결정(2026-12-05)**: 기본 키는 Y 그대로 두고, Cafeteria 의 모드 설정 화면 안에서 키를 바꿀 수 있게 한다 → 1.9.1 의 키 버튼. 겹치면 그 버튼이 빨갛게 알린다.
13. ~~채팅 검색의 한도가 알맞은지~~ **사용자 결정(2026-12-05)**: 기록 메시지 10만 개, 결과 최근 메시지 1000개를 그대로 둔다.
14. **1.9.0 실제 확인**: 실제 계정으로 스킨·망토 바꾸기와 자동 업데이트는 사용자가 잘 된다고 확인했다 (2026-12-11. 클래식·슬림, 망토 빼기, "이전 스킨" 보관을 항목별로 따로 확인받지는 않았다). 남은 것: Windows 에서 새 런처 화면의 세부(저장 흐름, Alt+F4, 920x600 창, 125~150% 배율), 채팅 검색칸의 한글 입력. 사용자가 직접 확인하기로 했다 (2026-12-05).
15. **1.9.1 실제 확인**: 따로 뜨는 창과 자동 업데이트는 사용자가 잘 된다고 확인했다 (2026-12-11. 작업 표시줄, 끌기·크기·최대화, 설정 창을 닫을 때 저장을 항목별로 따로 확인받지는 않았다). 남은 것: Windows 에서 키 버튼으로 키 바꾸기(실제 키보드, 마우스 옆 버튼, 겹침 표시), 배치 화면에서 채팅 검색칸 옮기기(GUI 높이가 300 안팎인 화면에서 버튼과 걸친 경우 포함), 공식 런처에 등록한 스킨이 들어오는지.
16. **2.0.0 실제 확인** (사용자가 게임을 하지 않을 때, 실제 Windows): **실제 사용자의 `.cafeteria` 를 `1.21.4 Fabric` 프로필로 옮기는 것과 자동 업데이트는 사용자가 실제 PC 에서 잘 된다고 확인했다 (2026-12-11).** 그 밖에는 개발 PC 에서 게임·런처 창을 띄우지 않기로 해서 자동 테스트로만 확인했다. 못 한 것: Windows 에서 실제 마우스로 프로필 탭·새 프로필 창·플레이 옆 프로필 고르기·스크린샷 창의 폴더 탐색을 눌러 보는 것, 옛 폴더 옮기기의 어려운 경우(월드가 큰 사용자 폴더, 백신이 파일을 잡고 있는 경우, 한글 사용자 이름 경로), 1.20.1·26.3 의 Fabric·바닐라와 옵티파인을 내 계정으로 켜서 서버에 들어가 보는 것, 다른 프로필에서 설정 가져오기를 실제 `options.txt` 로 해 보는 것, 공식 런처 방식으로 바닐라·옵티파인 항목이 열리는 것. `launch-smoke` 는 로그인 없이 게임이 **리소스를 다 불러오고 첫 화면에 가는 것까지**만 본다 (서버에 들어가거나 월드를 여는 것은 보지 않는다. 한글 경로도 못 본다).
17. **지금은 멈춤 (2026-12-24)**: 남은 두 버전(1.8.9 와 1.12.2)은 만들지 않게 될 수도 있다고 사용자가 말했다 ("아마 우리가 말했떤 버전들은 제작 폐기될수도 있을것같음"). 아주 버린 것은 아니지만, 사용자가 하자고 하기 전에는 설계도 시작하지 않고 1.12.2 의 로더도 묻지 않는다. 아래는 그 전까지의 계획이다. **2.0.0 뒤의 버전 계획** (사용자 결정 2026-12-10, 설계 문서는 `docs/superpowers/specs/2026-12-07-profiles-multiversion-design.md` 의 Unresolved 를 이어받았고 저장소에는 올리지 않았다): 2.0.0 과 2.1.0(26.3 의 Cafeteria 모드) 뒤에 Minecraft 버전 셋을 더 넣는다. **26.4, 1.12.2, 1.8.9** 이고 모두 런처 프로필과 Cafeteria 모드를 갖춘 완전 지원이며, 이 밖의 버전은 계획이 없다. 버전마다 설계 문서부터 쓴다. 제안한 순서는 26.4 → 1.20.1 모드(이미 계획) → 1.8.9 → 1.12.2. 1.8.9 와 1.12.2 의 로더는 처음에 Legacy Fabric 을 기본안으로 두었으나 아래의 사용자 결정(포지는 1.8.9 때, 1.12.2 는 나중에)으로 바뀌었다. 26.4 는 2.2.0 에서 더했다. **사용자 결정 (2026-12-11)**: 26.4 는 26.3 을 26.4 로 올리지 않고 `mod-26.3/` 을 복사한 별도 트리(`mod-26.4/`)로 둔다 (접근 A. 사용자 발언: "ㅇㅇ A로 진행하고, 그럼 포지는 걍 1.8.9 할떄 쓰는걸로 ㄱㄱ"). **포지는 1.8.9 작업 때 쓴다.** **1.12.2 의 로더는 사용자가 나중에 정한다** (사용자 결정 2026-12-11, 발언: "1.12.2 로더는 다음에 정해줄게". 기본안이던 Legacy Fabric 으로 정해 두지 말고 1.12.2 설계를 시작할 때 묻는다). **26.4 는 26.3 을 바꾸는 것이 아니라 따로 더한 버전이다**: 26.3 프로필을 26.4 로 올리는 기능(월드·설정 유지)은 넣지 않는다 (사용자 결정 2026-12-11, 발언: "26.4는 따로 추가하는거야 26.3을 26.4로 바꾸는게 아니라"). 26.4 를 쓰려면 26.4 프로필을 새로 만들고 다른 프로필의 설정을 가져온다. **겉날개 스왑은 1.20.1·1.12.2·1.8.9 에 넣지 않는다** (철퇴와 함께 쓰는 기능인데 철퇴는 1.21 부터 있다. 사용자 결정 2026-12-11, 발언: "겉날개 스왑은 철퇴용이라서 1.12.2랑 1.8.9는 저거 겉날개 스왑 추가하지 말라고 따로 적어놔", "ㅇㅇ 1.20.1도 빼놔."). **1.20.1 모드 다음에는 공통 코드를 합친다** (사용자 결정 2026-12-11, 발언: "1.20.1 작업 먼저 다 하고 너 추천대로 공통 코드 합치는 식으로 진행하자"). 1.8.9·1.12.2 는 그 뒤다. **아직 열려 있는 것**: (가) ~~1.20.1 모드의 검사 방법과 버전 번호~~ → Claude 가 정함 (2026-12-11, 사용자가 설계를 맡김): 2.3.0 으로 내고, 검사는 Fabric 의 클라이언트 게임 테스트 API 를 1.20.1 로 옮겨 다른 판과 같은 게임 테스트를 돌린다 (설계 문서 `docs/superpowers/specs/2026-12-11-mod-1.20.1-design.md`, 저장소에는 올리지 않는다). **닫음**: 1.20.1 게임 테스트 여섯 작업이 통과했다 (실행 `48759845741`, 3번 표 "모드 2.3.0 게임 테스트") (나) 모드가 더한 블록이 든 월드를 바닐라로 열 때 경고만 할지 백업까지 할지 (지금은 경고만) (다) 26.3 과 26.4 옵티파인을 정식판이 나오면 더하는 일. 옵티파인 새 판(예: 1.21.4 J4 정식)은 CLAUDE.md 의 "옵티파인 새 판을 더할 때" 대로 더한다.
18. **`launcher/src/renderer/app.js` 가 3.6천 줄이다** (2.0.0 에서 프로필 화면이 붙어 커졌다). 나누게 되면 **첫 후보는 프로필 화면 덩어리**(app.js 의 대략 570~1202 줄: 프로필 탭, 새 프로필·편집 창, 옵티파인 상태 칸, 클라이언트 설정 가져오기 창, 홈의 프로필 고르기)다. 지금은 동작을 바꾸지 않으려고 한 파일로 두었다.
19. **2.1.0 실제 확인** (사용자가 게임을 하지 않을 때, 실제 Windows): 26.3 모드는 GitHub Actions(Linux, xvfb, 소프트웨어 렌더링)의 게임 테스트와 Windows 러너의 `launch-smoke`(모드 목록에 `cafeteria`)로만 확인했다. **못 한 것**: (가) Windows 한국어 입력 — 한국어 자판의 한/영 키가 RAlt 와 LANG1 중 무엇으로 오는지(확장 코드 E0 72 면 우리 믹스인이 LANG1 로 바꾸는지), 한/영 키를 뗄 때 키 떼기가 오는지(안 오면 SDL 이 눌린 채로 보고 두 번째부터 반복으로 와서 무시된다), 모듈을 켠 채 시작한 세션에서 모듈을 끄면 26.3 의 입력기 조합 표시가 살아나는지(SDL 이 처음에 입력기가 없다고 기억할 수 있다), 채팅·표지판·책에서 입력기가 꺼진 채로 유지되는지(창 전환 뒤 포함), Xaero 웨이포인트 이름 입력 (나) 26.3 프로필을 내 계정으로 실제로 켜서 서버에 들어가 보는 것 (다) 1.21.4 에서 만든 `cafeteria.json` 의 매크로를 26.3 으로 가져와 쓰는 것 (실제 키보드·마우스) (라) 2.0.0 → 2.1.0 자동 업데이트. 사용자가 게임 중이 아닐 때 사용자 PC 에서 한 번 확인해야 한다. **사용자 결정 (2026-12-11)**: 26.3·26.4 도 우리 한글 조합기를 쓴다. 바닐라의 윈도우 IME 조합 표시에 맡기지 않는다 (발언: "우리조합기 쓰게 하는거고"). **사용자 결정 (2026-12-11)**: 26.3·26.4 의 실제 확인은 사용자가 나중에 직접 한다 (발언: "26버전은 내가 나중에 확인해볼게"). 공통 코드는 1.20.1 모드 뒤에 합친다 (17번). 26.4 는 26.3 을 두고 더하기로 정했다 (17번).
20. **2.2.1 과 2.3.0 묶음 (2026-12-11 시작, 둘 다 릴리스함)**: 2.2.1 에 넣을 것 — 26.4 표지판의 꽉 찬 줄 고침, 버전이 다른 프로필로 모드 옮기기. 2.3.0 에 넣을 것 — 1.20.1 Cafeteria 모드(겉날개 스왑 없음, 17번). 그다음 공통 코드 합치기를 기능 변화 없이 따로 낸다 (그때는 2.3.1 로 내기로 했으나, 2.3.1 은 서버 리소스팩 빨리 읽기가 됐고 합치기는 2.4.0 뒤로 미뤘다. 1번 "다음에 할 일"). **사용자 결정 (2026-12-11)**: 런처 업데이트만 먼저 내고 1.20.1 모드는 그다음에 낸다 (발언: "런처 업데이트만 먼저 내보고, 그다음에 1.20.1에도 같이 추가하는식으로"). 그래서 2.2.1 = 모드 옮기기 + 26.4 표지판 고침, 2.3.0 = 1.20.1 Cafeteria 모드. 설계 문서는 Claude 가 쓰고 스스로 검토한 뒤 바로 진행한다 (사용자 결정 2026-12-11, 발언: "스펙은 너가 쓰고서 너가 검토하고 괜찮은것같으면 바로 작업 시작하는식으로 진행해"). 이번에 하지 않는 것(사용자 결정): 26.4.1 지원, 2.0.1 후보(겉날개 스왑 대기 표시, 옛 폴더 두 번 옮기기 막기, 첫 시작 옮기기 시간 제한), 테스트·CI 정리. 진행: 표지판 고침은 `feature/2.3.0` 의 `ff4e7bf` (26.4 게임 테스트 여섯 작업 통과 `48671916333`, 5번 2.2.0 의 "꽉 찬 표지판 줄"). **2.2.1 은 2026-12-11 에 릴리스했다** (`main` 의 `9d943f6`, 태그 `v2.2.1`). **2.3.0 은 2026-12-11 에 릴리스했다** (`main` 의 `f49c399`, 태그 `v2.3.0`).
    - **버전이 다른 프로필로 모드 옮기기** (사용자 요청 2026-12-11, 발언: "모드도 버전을 다르게 이전할때 만약 그 해당 버전에 맞는 모드가 있다면 그 모드들은 버전업을 하여서 옮기고, 만약 없다면 안옮기고 해당 버전에 맞는 모드가 없습니다 나중에 다시 시도해주세요. 이런식으로 띄워줘."): 프로필끼리 설정 가져오기에 모드를 더하고, 모드 묶음도 버전이 다르면 거절하는 대신 같은 방식으로 적용한다. 그 버전에 맞는 파일이 있는 모드는 그 버전으로 받아 넣고, 없는 모드는 넣지 않고 이름과 함께 알린다.

21. **모드 옮기기의 남은 보완 네 가지** (2.2.1 의 모드 옮기기에서 마지막 고침 묶음에 넣지 않고 릴리스 때 이 목록에 올리기로 한 것. 드물거나 다시 하면 되거나 설계 문서에 쓴 대로라서, 막판에 받는 쪽 놓기 규칙을 바꾸는 위험이 이득보다 컸다. 2.2.1 은 이 넷 없이 나갔다): (가) **받는 쪽에서 꺼 둔 필수 의존 모드**: 옮긴 모드가 필요로 하는 모드가 받는 쪽에 이미 있지만 꺼져 있으면 있는 것으로 세고 그대로 꺼 둔 채 둔다 (`mod-transfer.js` 가 어떤 일치든 있는 것으로 센다). 그러면 옮긴 모드가 켜져도 Fabric 의 "의존 모드 없음" 시작 오류가 날 수 있다. 제안: 사용자에게 알리고(프로필끼리 가져오기는 받는 쪽 파일을 바꾸지 않으므로 알림 문구에 이름을 넣는다), 모드 묶음에서는 그 의존 모드를 켜 준다 (설계의 "켠다" 뜻). (나) **`settingsSources` 검사가 해시를 계산한다**: 가져오기 창을 열 때마다 모든 Fabric 보내는 쪽의 옮길 수 있는 jar 를 하나씩 해시해서(`listMovableMods`) 모드가 많은 폴더에서는 창이 느리게 열릴 수 있다. 해시 없이 가리는 검사로 바꾼다. (다) **알림에 "모드 사이트에 없음"으로 적힌 모드가 다른 모드의 필수 의존으로 놓일 수 있다**: 모드 하나가 알림에 못 옮긴 것으로 이름이 올라도, 옮겨진 다른 모드가 그 모드를 필수로 필요로 하면 같은 모드가 받는 쪽에 들어간다 (알림과 결과가 어긋남). (라) **옛 모드 묶음 안의 FastPack 은 통째로 거절한다**: Cafeteria 에 FastPack 이 들어오기 전에 만든 묶음처럼 `SUPERSEDED_MOD_IDS` 의 모드가 든 묶음은 받는 쪽에 Cafeteria 가 있으면 적용하지 않고 멈춘다 (같은 버전 묶음의 예전 동작과 같고 설계 문서의 글자 그대로). 제안: 프로필끼리 가져오기는 그 모드만 건너뛰므로, 묶음도 건너뛰고 알리는 쪽이 낫다.
22. **알려진 빈틈: Java 17 + LWJGL 3.3.1 에서 Sodium 과 Cafeteria 를 함께 돌리는 CI 작업이 없다.** 1.20.1 게임 테스트의 Sodium 작업은 러너의 게임을 JDK 21 로 돌리는데 Loom 이 그때 LWJGL 을 3.3.2 로 바꾸고, Sodium 0.5.13 은 3.3.1 이 아니면 시작을 거절한다. 그래서 그 작업만 Sodium 의 LWJGL 검사를 끄고(`-Dsodium.checks.issue2561=false`) 3.3.2 로 돈다. 실제 사용자는 런처의 Java 17 과 바닐라 LWJGL 3.3.1 을 쓰므로 그 검사가 통과하는 조합인데, 그 조합을 CI 가 본 적은 없다. 그 조합에서 문제가 나면 그 조합으로 돌리는 작업을 더한다 (러너에서 게임을 Java 17 로 돌리는 방법을 찾아야 한다).
23. **1.20.1 판의 남은 일** (2.3.0 의 마지막 검토에서 나왔고 고치지 않은 것): (가) **채팅 슬라이드가 한 번 더 돈다**: 검색 중이 아닐 때 바닐라가 채팅 줄을 다시 만들면(채팅 설정이나 창 크기를 바꿀 때, 서버가 메시지를 지울 때) 줄마다 새 줄처럼 슬라이드가 한 번 돈다. 네 트리 모두 같고 겉모습만 다르다 (`ChatComponentMixin` 의 `cafeteria$refreshDuringSearch` 가 `cafeteria$refreshing` 을 켜지 않고 원본을 부른다). 1.21.4 를 건드려야 해서 2.3.0 에서는 고치지 않았다. 네 트리 모두 고칠지는 사용자가 정한다. (나) **`FastPackServer.TARGET` 이 접속에 실패한 뒤에도 남는다** (네 트리 모두): `ConnectScreen` 을 거치지 않는 다음 접속(렐름 등)이 그 낡은 주소를 서버 이름으로 가져가서, 팩을 남기고 내리는 판단이 틀릴 수 있다. 드물다. 같은 렐름 쪽으로, 1.20.1 의 렐름은 접속하기 전에 팩을 받으므로(`GetServerDetailsTask` → `downloadAndSelectResourcePack`) FastPack 이 그 팩을 그 전에 들어갔던 서버의 것으로 기록한다 (`cafeteria$current` 는 나갈 때 비우지 않는다. 그 서버가 팩을 보내지 않으면 다음 시작에 그 서버에서 렐름의 팩이 미리 올라올 수 있다. 1.20.1 만). 공통 코드 합치기는 동작을 바꾸지 않으므로 두 고침은 거기에 넣지 않고 따로 낸다. (다) **다른 1.20.1 모드와 함께 쓰기**: Xaero's Minimap·World Map 과 Sodium 밖의 모드(Iris, Zoomify, 프리룩·프리캠 모드, 채팅 모드)와 함께 돌려 본 적이 없다. 이미 있던 1.20.1 Fabric 프로필에도 업데이트 뒤 다음 플레이부터 Cafeteria 가 들어간다. (라) **나중에 더할 검사**: 체력바와 핫바 빠른 변경의 줄 표시를 `HudRenderCallback` 이 대신 그리는 경우(`testHudFallback` 은 세 자리를 모두 막지만 Cafeteria HUD 를 그린 횟수만 센다), 다른 모드가 그 콜백을 채팅보다 먼저 부르게 한 경우(`HudLayers` 의 설명대로 한 프레임에 한 번만 그리는지), Java 17 + LWJGL 3.3.1 에서 Sodium 과 함께 켜는 `launch-smoke` 칸 (22번), FastPack 의 복구 훅(`cafeteria$onRecovery`).
24. ~~2.4.0: 모드 패널의 전체 켜기·끄기, UI 편의성, 최적화~~ (사용자 요청 2026-12-17). **2.4.0 에 넣었다** (5번 "2.4.0 의 모드", "2.4.0 의 런처"). 설계와 계획 문서는 저장소에 올리지 않았다. 정한 것: 갑옷 HUD 의 기본 자리는 핫바 오른쪽으로 바꾸고 옮긴 적이 없는 기존 사용자에게도 적용한다. 게임 안에서 Cafeteria 가 아닌 모드를 켜고 끄는 것은 하지 않는다 (런처에서 한다).
25. **문의와 개발자 메시지함** (사용자 요청 2026-12-17, 자세한 것은 2026-12-18): 런처 왼쪽 메뉴의 스킨 바로 아래에서 버그 신고·건의·질문을 보내고 답을 받는다. 개발자로 등록된 계정의 런처에만 메시지함이 보이고, 거기서 관리하고 답한다. 개발자는 소유자가 추가하고 제거한다. 설계와 계획을 썼다. **사용자 결정: 맨 나중에 만든다.** 시작하기 전에 사용자가 정할 것: 글을 맡아 둘 작은 서버를 누구 계정으로 어디에 둘지 (보낼 때 개발자의 PC 가 꺼져 있을 수 있어서 런처끼리 바로 보낼 수는 없다).
26. **로그인용 Azure 앱 등록과 Minecraft 로그인 허가 — 사용자가 등록·신청할 차례** (사용자 2026-12-25: "우리 이제 azure 등록이랑 저거 마인크래프트 공식 로그인 허가 요청 해야할듯"). 등록 안내와 신청서 답을 텍스트 문서 두 개로 써서 사용자에게 줬고, 새 로그인은 브랜치 **`feature/own-ms-login`** 에 따로 만들어 두었다. **허가가 나기 전에는 합치지도 릴리스하지도 않는다** (사용자 결정 2026-12-25: "바로 업데이트 해놓지 말고, 따로 만들어두고, 등록 완료되면 그걸로 런처 교체하는식으로 ㄱㄱ … 허가 나면 교체하는식으로 진행하셈"). 먼저 내면 마지막 단계(Minecraft 토큰)가 403 으로 막혀 아무도 새로 로그인할 수 없다. 배포한 런처의 로그인은 공식 런처의 공개 클라이언트 ID 를 쓰는 비공식 방식 그대로다. 교체하는 차례와 정한 것은 아래 "우리 앱 ID 로 로그인 바꾸기"에 있다. 저장소는 공개로 둔다 (신청서에 적었고, 비공개로 돌리면 설치된 런처의 자동 업데이트도 멈춘다).
27. **실제 PC 에서 2.3.1 의 적용 시간**: 사용자 PC 는 확인했다 (2026-12-17, `latest.log`): 72~101초 걸리던 서버 팩이 6.2초가 됐고 `전체 훑기` 는 0번이다. 느린 PC(5~10분)의 사용자는 그때 2.3.0 이었다: 게임을 켜면서 지난번 서버 팩을 미리 불러오느라 4분 30초가 넘게 검은 화면이었다 (2.3.1 이 고친 문제). 2.3.1 로 올린 뒤의 시간은 아직 모른다 (그래픽 메모리나 램이 모자라 생기는 시간이 섞였을 수 있다).
28. **2.3.1 전체 리뷰에서 미룬 작은 것**: FastPack 의 오래된 로그 몇 줄(`FastPackState` 의 기록 읽기·쓰기·표지, `DownloadedPackSourceMixin` 의 저장 실패)은 예외를 그대로 적어서 PC 의 경로가 들어갈 수 있다. `ReloadableResourceManagerMixin` 이 다른 모드와 겹쳐 붙지 않으면 걸린 시간을 몰라 채팅 알림이 "NaN초"로 나온다. 같은 주소로 다시 들어갔는데 그 서버(로비 등)가 팩을 보내지 않으면 남겨 둔 팩이 계속 보인다 (2.3.0 까지와 같다). 닫힌 팩의 zip 색인은 다음에 색인을 찾을 때까지 메모리에 남는다 (큰 팩 하나에 몇 MB).
29. ~~공통 코드 합치기~~ (사용자 결정 2026-12-17: 2.4.0 다음에 한다. 네 벌을 따로 고치느라 작업이 오래 걸린다는 이야기에서 나왔다). **2026-12-19 에 합쳤다** (5번 "공통 코드 합치기". 따로 릴리스하지 않고 2.5.0 에 함께 낸다). 설계와 계획을 썼다 (2026-12-18, 저장소에는 올리지 않았다): 똑같은 파일은 `shared/`(네 버전)·`shared-1x/`(1.20.1·1.21.4)·`shared-26/`(26.3·26.4)로 옮기고, 버전마다 다른 바닐라 호출은 이름이 같은 함수(`compat` 패키지)로 감싼다. Gradle 프로젝트 넷과 jar 의 이름은 그대로이고, 본 코드의 Java 파일은 587개에서 302개가 됐다 (계획은 280개쯤). 런처는 원래 한 벌이라 이 일로 빨라지지 않는다. 잰 것 (2.4.0 의 코드): `mod/` 와 줄 단위로 견주면 다른 트리의 본 코드는 1.20.1 이 94%, 26.3 이 92% 같고, 26.4 는 26.3 과 98% 같다. 게임 테스트는 91·91·99%. 본 코드 144개 파일 가운데 38개는 네 트리가 글자까지 같다.
30. **2.4.0 에서 미룬 작은 것**: (가) 히트박스 대상이 "전체"이고 엔티티가 아주 많으면(주민 200명) 프레임마다 1.4ms 가 든다. 선을 모아 한 번에 그리면 줄지만 그리는 차례가 바뀐다. (나) 배치 화면의 채팅 예시 줄이 꽉 찬 실제 채팅의 맨 윗줄과 겹친다 (2.4.0 전부터). (다) 검사가 없는 것: 배치 화면에서 끄는 도중 창 크기가 바뀌거나 화면이 강제로 닫히는 경우, 전체 스위치를 끌 때 FastPack 이 남겨 둔 팩을 내리는 것, 영어 패널의 줄 배치. (라) 런처가 켤 때만 새 버전을 확인하던 것은 켜 둔 동안에도 한 시간마다 확인하게 했다 (33번). 받는 중에 플레이를 누르면 옛 버전으로 켜지는 것은 그대로다. (마) 런처의 오래된 문제: 예전 jar 가 잠겨 있을 때 모드를 업데이트하면 두 jar 가 다 남는다. 켜고 끌 때 바꿀 이름의 파일이 이미 있으면 그 파일을 휴지통이 아니라 바로 지운다. `installer.js` 의 `NO_OFFICIAL_LAUNCHER`·`BAD_PROFILES` 는 `details` 에 PC 의 경로를 넣는다. (바) 런처의 드문 경우 (전체 리뷰에서 찾음): 설치본이 깨져 electron-updater 를 읽지 못하면 Electron 의 오류 창이 그대로 뜬다. 꺼 둔 Cafeteria 를 새 버전으로 바꾸다 복사에 실패하면 꺼 둔 것을 잊고 다음에는 켠 채 넣는다. 예전 jar 를 휴지통으로 보낸 뒤 새 jar 를 넣지 못하면 예전 것이 휴지통에 있다고 말해 주지 않는다. 모드를 알아보는 일(`identifyLocalMods`)이 도는 동안 넣은 모드의 기록은 지워질 수 있다. (사) 런처 화면의 작은 것: 업데이트를 받는 중에 찾기 칸에 글자를 치면 그 줄의 [업데이트] 가 다시 누를 수 있는 모습이 된다. 크게 보기의 [복사] 가 실패하면 알림이 그림 뒤에 뜬다. 같은 모드를 두 프로필에 함께 받으면(받는 중에 프로필을 바꿔 다시 [설치]) 진행 표시의 이름(`install:<사이트>:<모드>`, `main.js:1179`)에 프로필이 없어서 두 진행률이 새 버튼 하나에 섞이고, 앞의 받기가 먼저 끝나면 그 이름을 지워 새 버튼은 끝날 때까지 마지막 % 에 멈춘다 (`app.js:2716-2738`, `4893-4894`). 앞 프로필의 모드 목록이 잠깐 보이던 것, 한꺼번에 끄고 켠 뒤 버튼이 잠긴 채 남던 것, 홈의 프로필 목록을 펼쳐 둔 동안 키보드 초점이 풀리던 것은 2.5.0 의 런처 정리에서 고쳤다.
31. **2.4.0 실제 확인** (실제 Windows 설치본에서만 알 수 있는 것): 2.3.1 → 2.4.0 자동 업데이트, 런처 창이 뜨는 시간, 켜자마자 [플레이] 를 눌렀을 때의 로그인, 첫 내려받기의 작업 표시줄 막대와 남은 시간, 지운 모드·스크린샷이 휴지통에 가는지, 게임이 켜져 있을 때 모드를 끄거나 지우면 나오는 글, 스크린샷 [복사] 뒤 붙여 넣기.
32. ~~갑옷 HUD~~ (사용자 요청 2026-12-18): 아이콘 아래에 바닐라의 내구도 게이지도 보이게 하고, 왼손에 든 물건도 한 줄로 보여 준다. 원인은 확인했다: `ArmorHud` 가 주 손(`getMainHandItem()`)만 읽고, 바닐라의 아이템 꾸밈(`renderItemDecorations`)을 부르지 않는다. 네 트리가 모두 같다. 왼손까지 여섯 줄이 되면 GUI 높이 240 에서 10줄 점수판의 맨 아랫줄을 12픽셀 덮는다 (270 부터는 닿지 않는다. 기본 자리는 그대로 두기로 했다). 공통 코드를 합친 다음에 한 곳만 고친다. 설계와 계획을 썼다 (저장소에는 올리지 않았다). **2026-12-19 에 끝냈다** (5번 "2.5.0 의 모드: 갑옷 HUD". 2.5.0 에 함께 낸다).
33. ~~런처의 말과 배치 정리~~ (사용자 요청 2026-12-18): 어색한 말("고르기", "보이는 모드 끄기", "모드 묶음" 등)을 바꾸고 설명을 줄인다. 프로필 카드의 버튼은 [플레이] 와 [⋯] 만 남긴다. 내 모드와 모드 찾기에서 프로필을 바로 바꾼다. 설정에 폴더 열기(런처·프로필·로그)를 둔다. 켜 둔 동안에도 한 시간에 한 번 새 버전을 확인한다 (그때 찾은 것으로는 스스로 다시 시작하지 않는다). 설정을 내보낼 때 매크로 문구가 함께 저장된다고 알린다. 같은 날 간단한 애니메이션도 청했다. 설계와 계획을 썼다 (저장소에는 올리지 않았다). **2026-12-19 에 `feature/launcher-tidy` 에서 끝냈다** (5번 "2.5.0 의 런처". 2.5.0 에 함께 낸다). 남긴 작은 빈틈은 35번.
34. **인게임 화면 정리** (사용자 요청 2026-12-18): 오른쪽 Shift 의 배치 화면, 거기서 [설정] 으로 여는 기능 목록, 기능의 세부 설정 화면을 읽기 쉽게 다시 짜고, 누른 것에 대한 대답으로 짧게(0.2초 이하) 움직이게 한다. 사용자 결정: 공통 코드를 합친 다음에 한다 (화면 코드가 한 벌이 된 뒤라 빠르다). 2.5.0 에는 넣지 않고 2.5.1 로 냈다 (사용자 결정 2026-12-19). **끝냈다** (5번 "2.5.1 의 인게임 화면"). 같은 릴리스에 사용자가 더한 것: 배치 화면의 [+ 추가] 빼기, 겹친 HUD 의 앞뒤 차례(우클릭 메뉴와 PageUp·PageDown, 늘 켜져 있고 끄는 설정 없음).
35. **알려진 작은 빈틈: 2.5.0 의 런처 정리** (최종 검토에서 찾았고 고치지 않은 것. 되돌아간 동작도, 사용자에게 틀린 말을 하는 것도 아니다): (가) 켜 둔 동안의 새 버전 확인을 해도 되는지(`main.js:392` 의 `mayCheck`)는 플레이 준비·런처가 띄운 게임·공식 런처를 먼저 읽고 게임 실행 표지(`await isGameRunning()`)를 기다린다. 그 몇 밀리초 사이에 플레이를 누르면 확인이 시작될 수 있다 (표지를 보게 하기 전에도 플레이를 누르기 바로 전에 시작한 확인은 막지 못했으므로 새로 생긴 문제는 아니다. 그 확인이 찾은 버전으로 스스로 다시 시작하지는 않는다). (나) [⋯] 메뉴를 항목·Esc·Tab 으로 닫으면 `closeMenu` 가 먼저 [⋯] 에 키보드 포커스를 돌려주므로(본문을 굴리지 않게 `preventScroll`) 그 뒤의 `anchor.focus()`(`app.js:1259`, `2003`, `2019`)는 아무것도 하지 않는다. 그래서 반쯤 가려진 [⋯] 에서 Esc 를 눌러도 그 버튼이 보이게 굴러가지 않는다. (다) 프로필 카드의 "실행 중"은 `profileView` 가 파일을 읽기 전에 잡아 둔 `game` 으로 정한다 (`main.js:709`, `740-741`). 그사이 게임이 꺼지면 화면이 상태를 다음에 새로 받을 때까지 남는다. (라) 모드 찾기의 CurseForge 키 안내(`app.js:2631`)는 "…받을 수 있어요"로 끝나 다른 글(-습니다)과 말투가 다르다. 키 안내라 이번 정리에서 그대로 두었다. (마) 프로필 폴더를 읽을 수 없을 때 메인의 오류 `PROFILE_UNAVAILABLE`(`profiles.js:499`, `profile-settings-import.js:89`, `profile-view.js:82`)은 "폴더가 연결돼 있는지", 화면의 안내(`app.js:929`, `1402`)는 "드라이브가 연결돼 있는지"라고 한다.
36. **알려진 작은 빈틈: 2.5.1 의 인게임 화면** (최종 검토에서 찾았고 고치지 않은 것): (가) 줄여 보이는 선택지 값(영어 "24-hour (14:0…")에 마우스를 올려도 전체 값이 나오지 않는다. (나) ~~채팅 검색 자리 표시에도 [맨 앞으로 가져오기]·[맨 뒤로 보내기] 가 나오지만 아무 일도 하지 않는다~~ (2.6.2 에서 고침. 채팅창의 메뉴도). (다) 버튼 막대 띠 안에 있는 요소의 이름표가 버튼 막대를 가릴 수 있다. (라) ~~끄는 중에 H 를 누르면 조작법 판이 열리고 끌기는 이어진다~~ (2.6.2 에서 고침). (마) Shift+Tab 으로 시계 형식 칸에 돌아오면 그 줄의 이름이 가려진다. (바) 하위 화면에서 돌아올 때는 미끄러지는 움직임이 없다. (사) 위·아래 방향키는 화면 밖으로 굴러간 줄에 닿지 않는다.
37. ~~콤보 HUD 의 콤보를 더 오래 보여 주기~~ (사용자 요청 2026-12-19, 2.6.2 에서 끝냄). 사용자의 답(2026-12-24): 시간을 막대로 직접 정한다. 0.5초부터 10초, 그 오른쪽은 무기한. 리치 표시도 똑같이 한다 (5번 "2.6.2 의 모드"). 콤보가 이어지는 시간도 이것을 따라가게 하는 것은 2.6.3 에서 넣었다.
38. **2.6.0 실제 확인** (실제 Windows 설치본과 실제 계정에서만 알 수 있는 것). **(가)의 자동 업데이트와 (다)는 됐다** (2026-12-24, 사용자 PC 의 기록에서 봄: 설치된 런처가 2.5.3 에서 스스로 2.6.1 까지 올라갔고, 26.4.1 프로필로 서버에 들어가 플레이했다). 나머지는 아직 모른다: (가) 2.5.3 → 2.6.0 자동 업데이트와, 그 뒤에 쓰던 로그인이 그대로 있는지. (나) 실제 Microsoft 계정 둘을 추가해 바꾸고(추가한 뒤 다른 창을 누르지 말고 기다려서, 왼쪽 아래와 알림에 새 계정의 이름이 나오는지도 본다), 바꾼 계정으로 플레이해 서버에 들어가는 것과 스킨 탭이 따라오는 것. 계정을 추가하는 로그인 창은 열 때마다 새 세션이라 앞 계정으로 저절로 로그인되지 않아야 한다 (`login-window.js`). (다) 26.4.1 프로필을 만들어 서버에 들어가는 것. (라) 설정 창에서 프로필을 바꾸고 가져오는 것. (마) 2.6.1: Sodium 이 있는 26.4 프로필에서, 서버에 들어가 있을 때와 게임을 막 켰을 때(FastPack 이 팩을 남겨 둔 채) 비디오 설정이 열리는지.
39. **내가 맞은 거리 표시** (사용자 요청 2026-12-24: "내가 맞고있는 리치도 표시되도록 만들자". 바로가 아니라 나중에). 지금의 리치 표시(`ReachHud`)는 내가 때린 거리만 보여 준다. 상대가 나를 때린 거리도 보여 준다. 만들기 전에 확인해 둔 것: 지원하는 다섯 버전 모두 서버가 `ClientboundDamageEventPacket` 으로 누가 때렸는지(`sourceCauseId`, `sourceDirectId`)를 알려 주므로 그 상대의 눈에서 내 판정 상자까지를 재면 된다. 상대의 자리는 내 화면에 보이는 자리라서 핑만큼 어긋나는 참고값이다. 1.8.9 와 1.12.2 에는 이 패킷이 없다. 정할 것: 따로 켜고 끄는 표시로 둘지 리치 표시에 함께 적을지, 화살처럼 멀리서 맞은 것은 뺄지. 유지 시간은 `HoldSetting` 을 그대로 쓴다.

### 1.3.0 에서 해결한 것: Microsoft 로그인 + 게임 직접 실행

- 예전에 걸림돌로 본 것은 Azure 앱 등록과 Minecraft API 사용 허가였다. 이번에는 **마인크래프트 공식 런처의 공개 클라이언트 ID**(`00000000402b5328`)로 로그인 창을 열어서 그 둘이 필요 없다. 참고한 다른 런처(`msmc` 라이브러리)가 같은 방식을 쓰고, 실제 PC 에서 확인된 방식이다.
- **위험**: 이것은 Microsoft 의 승인을 받은 방식이 아니라 **비공식 방식**이다. Microsoft 가 이 클라이언트 ID 를 막으면 모든 사용자의 로그인이 안 된다. 그래서 공식 런처 방식을 설정에서 고를 수 있게 남겨 뒀다 (대비책).
- 절차: 로그인 창에서 Microsoft 승인 코드, 토큰, Xbox Live, XSTS, Minecraft 토큰, 프로필 순서. refresh 토큰은 `userData/account.json` 에 암호화(`safeStorage`)해 두고 필요할 때 갱신한다. 모두 런처 안에 직접 구현했다 (5번 참고).
- 사용자가 정한 것은 그대로다: 비정품(오프라인) 로그인과 토큰 붙여 넣기 로그인은 넣지 않았다. 여러 계정 전환(2.6.0 에서 넣었다), 스킨 표시(1.9.0), 1.21.4 외 버전(2.0.0), Windows x64 가 아닌 곳에서의 바로 실행(그런 곳은 공식 런처 방식으로만 동작)도 하지 않았다.
- 만들어진 것: 게임 파일 받기(약 630MB, 처음 한 번), Java 21 받기, 실행 인수 조립, 홈의 계정 줄과 "실행 중" 표시, 설정의 "게임 실행 방식"(`launchMode`: `direct` 기본 / `official`).

### 확인이 필요한 것

- **1.5.0 의 남은 실제 확인.** FastPack(실제 서버), 멘션 알림 소리, 자동 업데이트는 사용자가 실제 Windows 에서 잘 된다고 확인했다 (2026-12-11). 사용자가 게임을 하지 않을 때 해 볼 것:
  - 게임 안: 인벤토리 HUD, 컨테이너 미리보기(Shift), 체력바(다른 플레이어가 있는 서버에서. Iris·셰이더 팩을 쓴다면 그 조합도), FastPack 의 서버 팩 순서 바꾸기.
  - 런처: 프로필을 내보내서 다른 PC 에서 가져오기, Cafeteria 설정 내보내기·가져오기, 게임을 켜 둔 채로 가져오기를 눌러 거절되는지, 독립 FastPack 모드가 mods 폴더에 있을 때 플레이를 누르면 꺼지는지.
  - 게임을 켜 둔 동안에는 업데이트 설치가 기다리는지.
- 3번 표의 미검증 항목들. 특히 Windows 에서 설치 → 플레이 → 게임 안 기능을 한 번 돌려 보는 것.
- 안개 제거를 Windows(실제 그래픽 카드)에서 써 보는 것, Iris·셰이더 팩과 함께 써 보는 것. 사용자가 게임을 하지 않을 때 `./gradlew runClientGameTest` 를 돌리면 `testNoFog` 까지 확인된다.
- 1.2.2 런처가 1.3.0 으로 스스로 업데이트하는 것은 2026-11-24 에 확인했다. (1.2.2 이전 버전은 업데이트 주소가 옛 저장소 이름 `cafeteria-client` 로 돼 있어서 자동으로 올라오지 않는다)
- Windows 실제 실행 검사에서 남은 것 (로그인, 게임 실행, 로그인 유지, Windows 빌드, 자동 업데이트는 2026-11-24 에 통과): 로그아웃 후 `account.json` 삭제, 공식 런처 방식으로 바꿔 기존 동작, 아무것도 없는 PC 에 설치 파일로 새로 설치, 업데이트된 설치본에서 플레이, 공식 런처가 없는 PC 에서 게임 파일을 전부 내려받기.

### 우리 앱 ID 로 로그인 바꾸기 (2026-12-25 시작, 허가를 기다리는 중)

**지금**: 1번과 2번을 마쳤다 (2026-12-25. 로그인 페이지가 열리고 토큰 주소도 이 ID 를 받아들인다). ID 는 브랜치의 `constants.js` 에 넣었다. 3번의 시험 로그인도 사용자가 해서 예상대로 "Minecraft 단계, HTTP 403" 으로 끝났다 (Microsoft·Xbox 단계는 우리 ID 로 통과). 남은 것은 사용자가 신청서를 내고 허가를 기다리는 것이다.

**교체하는 차례**

1. 사용자가 Azure 에 "Cafeteria Launcher" 를 등록하고 애플리케이션(클라이언트) ID 를 보낸다 (비밀 값이 아니다. 비밀번호·카드 번호는 받지 않는다).
2. 그 ID 로 로그인 페이지가 열리는지 본다. 제목이 "Microsoft 계정에 로그인" 이면 된 것이고, 돌아올 주소나 계정 유형이 틀렸으면 `invalid_request`·`unauthorized_client` 가 나온다. 플랫폼을 "웹"으로 잘못 고른 것은 여기서 보이지 않고 3번에서 보인다.

   ```bash
   curl -sL -A "Mozilla/5.0" -H "Accept-Language: ko" "https://login.microsoftonline.com/consumers/oauth2/v2.0/authorize?client_id=<ID>&response_type=code&redirect_uri=https%3A%2F%2Flogin.microsoftonline.com%2Fconsumers%2Foauth2%2Fnativeclient&scope=XboxLive.signin%20offline_access&code_challenge=E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM&code_challenge_method=S256" | grep -oE "<title>[^<]*|unauthorized_client|invalid_request"
   ```

3. 브랜치의 `constants.js` `MSA.clientId` 에 넣고, 사용자가 시험용 런처(브랜치의 소스 실행. `CAFETERIA_USER_DATA`, `CAFETERIA_DATA_DIR`, `CAFETERIA_GAME_DIR`, `CAFETERIA_MINECRAFT_DIR` 을 임시 폴더로)로 로그인해 본다. **"Minecraft 단계, HTTP 403" 으로 끝나면 등록은 맞게 된 것**이다 (남은 것은 허가뿐). 그다음에 사용자가 신청서를 낸다.
4. 허가 메일이 오면 같은 시험용 런처로 로그인 → 게임 켜기 → 서버 들어가기를 사용자와 확인한다.
5. 그동안 바뀐 `main` 을 브랜치에 합치고 CI 를 본 뒤 `main` 에 합친다. 버전(2.8.0 예정)은 `CLAUDE.md` 의 "버전을 올릴 때 고칠 곳"대로 올리고, 이 문서의 "1.3.0 에서 해결한 것"(위험, 절차)과 README 의 검증 현황(Microsoft 로그인 창)을 고친다. README 의 로그인 설명은 브랜치에 이미 고쳐 두었다.
6. 패치노트 초안: "Microsoft 로그인을 Cafeteria 런처의 앱 ID 로 바꿨습니다. 이미 로그인한 계정은 그대로 이어지고, 새로 로그인할 때 Microsoft 가 Cafeteria Launcher 를 허용할지 한 번 물을 수 있습니다." / "보호자의 Microsoft 가족 그룹에 없는 미성년자 계정은 새로 로그인할 수 없습니다. 런처가 푸는 방법을 알려 줍니다." / "홈 아래에 Minecraft 공식 제품이 아니라는 안내를 넣었습니다."
7. 릴리스한 뒤, 옛 ID 로 갱신하는 길(`OLD_MSA`)을 언제 없앨지 사용자에게 묻는다. 없애면 그때까지 다시 로그인하지 않은 사람은 한 번 다시 로그인해야 한다.

**정한 것** (Claude 가 추천대로 정하고 사용자에게 알린 것. 바꿀 수 있다)

- 돌아올 주소는 `https://login.microsoftonline.com/consumers/oauth2/nativeclient` 이고 로그인 창은 지금처럼 런처 안의 창이다. 개인 계정만, 비밀 키 없는 공개 앱, PKCE(S256).
- **이미 로그인한 사람은 끊기지 않는다**: `account.json` 에 계정마다 토큰을 받은 앱(`clientId`)을 적고, 적혀 있지 않으면 옛 ID 로 갱신한다. 옛 ID 가 막히면 다시 로그인하라고 알린다. 새 로그인은 모두 우리 ID 로 한다.
- **미성년자 계정**: 가족 그룹에 없는 미성년자가 막히는 오류(`2148916238`, `XBOX_CHILD`)는 우리 ID 를 쓸 때만 난다고 Minecraft Wiki 에 적혀 있다 (직접 겪은 것은 아니다). 옛 ID 로 돌려보내지 않고, 보호자가 가족 그룹에 추가하는 것과 "공식 런처로 실행" 두 가지를 알려 준다.
- "Minecraft 공식 제품이 아닙니다" 문구는 README 맨 위(이미 `main` 에 있다)와 런처 홈 맨 아래(브랜치)에 둔다. Mojang 의 사용 지침이 요구한다.
- 신청서에는 지금 배포한 버전이 공식 런처의 공개 ID 를 쓴다는 것을 먼저 밝혔다.

**신청서에 적어서 앞으로 지켜야 하는 것**: 오프라인 로그인이나 로그인을 건너뛰는 기능을 넣지 않는다. 자바 에디션 프로필이 없는 계정으로는 게임을 켜지 않는다. 로그인 토큰을 PC 밖의 우리 쪽으로 보내지 않는다. 게임 파일을 나눠 주지 않고 Mojang 의 서버에서 받는다. 공식 제품이 아니라는 문구를 README 와 런처에 둔다. 런처와 모드는 무료로, 저장소는 공개로 둔다. 허가 전에는 이 ID 가 든 런처를 내지 않는다.

**확인한 것**: 브랜치의 `32e7077` 에서 런처 검사(실행 `51782496298`) 13개 작업이 모두 통과했다: 단위 테스트(884개, 실패 0, 건너뜀 2), 화면 흐름 검사(진짜 로그인 창에 가짜 Microsoft 페이지를 주고, 토큰 주소마다 그 앱의 ID 와 검증값이 맞아야 통과한다), 게임 실행 12칸. 진짜 Microsoft 서버에는 계정 없이 물어봤다: 이미 등록된 다른 앱의 ID 로 로그인 창에 로그인 페이지가 열렸고, 토큰 주소는 지어낸 코드를 `invalid_grant` 로만 거절했다(주소와 보내는 형식은 맞다는 뜻). Windows 에서 브랜치를 소스로 실행해 로그인 버튼이 진짜 로그인 창을 여는 것도 봤다 (ID 가 비어 있어 `unauthorized_client` 에서 멈춘다).

**확인하지 못한 것**: 우리 ID 로 하는 로그인의 마지막 단계(Minecraft 토큰과 프로필. 허가가 있어야 한다), 우리 ID 의 로그인이 런처를 다시 켜도 이어지는지, 미성년자 계정의 오류.

**알아 둔 사실**

- 앱을 등록하려면 디렉터리(테넌트)가 있어야 하는데, 사용자에게 이미 있다. 같은 절차로 다른 앱 둘을 등록해 허가받은 적이 있고, 신청하고 하루와 이틀이 걸렸다. 디렉터리를 오래 쓰지 않으면 Microsoft 가 막고 20일 뒤에 지우므로 가끔 들어가 봐야 한다.
- 허가 전의 앱 ID 로는 Minecraft 토큰을 받는 단계(`login_with_xbox`)가 403 (`Invalid app registration, see https://aka.ms/AppRegInfo`)으로 거절된다.
- 신청서는 https://aka.ms/mce-reviewappid, 조건을 적은 Mojang 의 글은 https://help.minecraft.net/hc/en-us/articles/16254801392141 이다. 2주가 지나도 답이 없으면 `enforce@minecraft.net` 에 물어볼 수 있다.
- 우리 ID 를 나중에 다른 것으로 바꾸면 그 ID 로 로그인한 사람이 모두 다시 로그인해야 한다.
- Mojang 의 사용 지침은 문의할 방법으로 채팅이나 포럼 링크는 안 된다고 적고 있다. 그래서 README 에 사용자가 정한 공개 문의 메일 `jamsucraft@naver.com` 을 GitHub Issues 링크와 함께 적었다.

### FastPack: 독립 모드에서 내장 기능으로

- 1.4.0 까지 FastPack(서버 리소스팩을 재접속 때 다시 적용하지 않게 하는 기능)은 이 저장소 밖에서 따로 관리하는 독립 FastPack 모드(Fabric 모드 id `fastpack`)였다. 1.5.0 에서 같은 기능을 Cafeteria 모드 안에 넣었다 (5번 "1.5.0 의 FastPack 내장").
- 독립 모드는 지금도 따로 있을 수 있으므로 두 겹으로 겹치지 않게 한다. 런처가 플레이 전에 그 모드를 꺼 두고, 그래도 함께 올라오면 내장 쪽이 잠긴다.
- 예전에 독립 모드에서 찾았던 두 문제는 내장 쪽에 고친 채로 들어 있다.
  1. 연결이 맺어지기 전에 `connection.getRemoteAddress()` 를 읽어 null 이 나오면 같은 서버를 "다른 서버"로 판정해 팩을 다시 적용했다 → 접속을 시작할 때 고른 주소(`host:port`)를 서버 키로 쓴다 (`ConnectScreenMixin`, `FastPackServer`).
  2. 싱글플레이 월드에 들어갈 때 남겨 둔 서버 팩이 그대로 적용됐다 → 월드 로드 전에 정리한다. `doWorldLoad` 안에서 리소스를 다시 읽으면 멈추므로, 로드를 취소하고 정리가 끝난 뒤에 다시 호출한다 (`MinecraftMixin`). 리소스팩(`resources.zip`)이 든 월드는 다르다: 바닐라가 월드 팩을 올리려고 리소스를 다시 읽으므로, 우리는 남겨 둔 팩을 잊기만 하고(기록도 지운다) 따로 다시 읽지 않는다 (`DownloadedPackSourceMixin` 의 `cafeteria$onLocalWorld`). 그 한 번의 다시 읽기가 서버 팩도 내린다. 깨진 `resources.zip` 이어도 바닐라는 빈 월드 팩으로 다시 읽는다.
- 내장 FastPack 과, 서버 리소스팩을 다루는 다른 모드와의 호환성은 `shared/tools/pack_server.py` 와 `ServerResourcePackTest` 로 확인한다 (3번의 `serverpack` 작업, README 의 개발 항목).

## 5. 알아 두면 좋은 결정과 함정

- **줌과 손**: 줌은 월드를 그리는 시야각만 바꾼다(`GameRendererMixin` 이 `renderLevel` 안의 `getFov` 호출 결과만 수정). 손은 확대되지 않는다. 사용자가 "줌하면 팔도 같이 줌된다"고 한 것은 손이 커진다는 뜻이 아니라 **줌한 화면에 손이 남아 시야를 가린다**는 뜻이었다. 그래서 줌하는 동안 손을 화면 아래로 내리는 것을 기본으로 했다(`zoom_hand_hidden`).
- **메뉴 배경**: 바닐라는 메뉴 배경을 25% 만 어둡게 하고 흐림 효과를 건다. 사용자 환경에서 ESC 메뉴 배경이 까맣게 나왔는데, 원인은 재현하지 못했다(흐림 효과가 깨지는 것으로 추정). `menu_background` 모듈이 흐림을 건너뛰고 어둡기를 직접 정한다.
- **HUD 는 채팅보다 앞에** 그린다 (`IdentifiedLayer.CHAT` 뒤에 레이어를 붙임). 사용자 요청이다.
- **스크린샷 복사**: 게임이 `java.awt.headless=true` 로 켜 두는 것을 모드 초기화 때 false 로 바꿔서 AWT 클립보드를 쓴다. macOS 는 지원하지 않는다.
- **설정 id 를 일부러 바꾼 적이 있다**: `zoom_hide_hand`(기본 꺼짐) → `zoom_hand_hidden`(기본 켜짐). 이미 저장된 "꺼짐"이 남지 않게 하려는 것이었다.
- **모드 업데이트는 자동으로 바꾸지 않는다.** 확인만 자동이고 교체는 버튼을 누를 때만 한다. 새 파일을 받아 해시를 검증한 뒤에 예전 파일을 지운다.
- **같은 모드 id 의 jar 를 추가하면 예전 파일을 지운다.** 사이트에 없는 모드(직접 만든 모드 등)의 업데이트 방법이다. Cafeteria 모드 자체는 런처가 관리하므로 따로 넣지 못하게 막았다. 1.5.0 부터는 Cafeteria 에 같은 기능이 들어 있는 모드(`SUPERSEDED_MOD_IDS`)도 추가하지 못한다.
- **설치 파일은 Wine 없이 만든다.** `launcher/scripts/build-win.js` 가 electron-builder 안의 `UninstallerReader` 를 쓰도록 바꾸고, 빌드 뒤에 NSIS 무결성 검사를 직접 해 본다.
- **서명되지 않은 실행 파일**이라 Windows 가 처음 실행할 때 경고를 띄운다.
- **로그인과 게임 실행은 라이브러리(`msmc`, `minecraft-launcher-core`) 대신 직접 구현했다.** `minecraft-launcher-core` 는 호스트 허용 목록도 해시 검증도 없이 받아서 CLAUDE.md 의 런처 보안 규칙을 지킬 수 없다. `msmc` 는 `http.js`(시스템 프록시, 테스트용 가짜 fetch)를 거치지 않고 의존성을 끌어오는데, 로그인 절차 자체는 요청 6개뿐이라 직접 만들었다. 새 npm 의존성은 없다. 다운로드는 기존 `http.download`(허용 목록, sha1, `.part`)를 그대로 쓴다.
- **고정 해시 사슬과 Fabric 구성 고정**: `constants.js` 에 `1.21.4.json` 과 Java 런타임 목록의 주소와 sha1 을 고정하고, 거기서 `client.jar`, 라이브러리, 에셋 인덱스, 에셋, Java 파일의 sha1 이 이어진다. 바로 실행에서는 `meta.fabricmc.net` 의 Fabric 프로필 JSON 을 **받지 않는다** (고정할 해시가 없어 사슬이 끊긴다). 대신 `mainClass`, JVM 인수, 라이브러리 8개의 이름과 sha1 을 `constants.js` 의 `FABRIC` 에 고정했고, 실제 서버 검사가 그 값이 Fabric 서버의 지금 내용과 같은지 비교한다. 공식 런처 방식은 지금처럼 프로필 JSON 을 받아 `.minecraft` 에 저장한다. Minecraft, Fabric, Java 버전을 올릴 때는 이 상수를 같이 바꿔야 한다.
- **게임 파일 위치**: 런처 데이터 폴더 `%APPDATA%\.cafeteria` 고정 (`paths.js` 의 `dataDir()`, 테스트용 `CAFETERIA_DATA_DIR`). 게임 폴더 설정을 바꿔도 게임 파일은 여기 남는다. Java 는 `runtime/<component>-<version>` 폴더(예: `java-runtime-delta-21.0.7`)에 두고 파일 목록은 `runtime/<component>-<version>.json` 에 둔다. 버전이 폴더 이름에 들어 있어서 Java 를 올려도 예전 파일과 섞이지 않는다.
- **`javaw.exe` 를 쓴다** (`java.exe` 아님). `java.exe` 는 콘솔 창이 뜨는데, 그 창을 숨기려고 `windowsHide` 를 켜면 게임 창까지 숨겨질 위험이 있다. 참고한 다른 런처에서 실제로 확인된 조합이 `javaw.exe` 에 `windowsHide` 를 켜지 않는 것이라 따랐다. 2026-11-24 실제 실행에서 게임 창이 정상으로 떴다. 한계: JVM 이 아예 못 뜨면 `javaw.exe` 가 오류 창을 띄우고, 그 창을 닫을 때까지 런처는 "실행 중"으로 본다. 게임을 켜 둔 채 런처를 껐다 켜면, 새로 켠 런처는 그 게임을 모른다. `ALREADY_RUNNING` 검사는 그 런처가 직접 띄운 게임만 보므로 플레이를 막지 않고 보통의 플레이 절차를 그대로 밟는다. 이때 실행 중인 게임이 모드 jar 를 열어 두고 있어서 모드 복사 단계(`installer.js` 의 `installMods`)가 실패할 수 있다. 실제로 어떻게 되는지는 **확인하지 못했다**. 1.5.0 의 게임 실행 표지 파일은 Cafeteria 설정 가져오기, 프로필 적용, 설치 복구에만 쓰고 플레이 버튼에는 쓰지 않으므로 이 한계는 그대로다.
- **목록 파일(`1.21.4.json`, 에셋 인덱스, Java 목록)은 매번 디스크 내용의 sha1 을 확인**하고 맞을 때만 쓴다. 일반 게임 파일은 평소에는 크기만 보고, 받을 때는 항상 해시를 검증한 뒤 임시 파일에서 이름을 바꾼다. 설치 복구는 전체 sha1 을 다시 계산한다. 공식 런처의 `.minecraft` 에 같은 파일이 있고 sha1 이 맞으면 복사해서 다시 받지 않는다 (Java 는 대상이 아님).
- **자동 업데이트에 "게임 중 설치 금지"를 넣지 않았다.** 참고한 다른 런처에는 있지만, NSIS 설치 프로그램은 설치 폴더 안의 프로세스만 끝내고 게임은 `%APPDATA%\.cafeteria` 의 Java 로 돌기 때문에 업데이트가 게임을 죽이지 않는다. 또 넣으면 "플레이 후 런처 닫기"를 켠 사용자는 런처가 늘 게임 중에 꺼져서 업데이트가 영영 설치되지 않는다. 1.3.0 에서는 업데이트 코드를 바꾸지 않았다. (1.3.0 때의 결정이다. 1.5.0 에서 런처가 스스로 다시 시작해 설치하는 길을 더했는데, 그 길은 런처가 띄운 게임이 켜져 있는 동안에는 기다린다. 런처를 끌 때의 조용한 설치에는 지금도 게임이 켜져 있는지를 따지는 조건이 없다. 아래 "1.5.0 의 런처: 스스로 설치하는 업데이트" 참고.)
- **Windows 에서 처음 드러난 테스트 2건** (1.3.0 작업을 시작할 때 Windows 의 `npm test` 기준선이 106개 중 2 실패였다. 커밋 `dcf3716`): (1) `importer.test.js` 가 구분자가 다른 경로를 그대로 비교했다. 양쪽을 `path.normalize` 로 맞췄다. (2) `mod-installer.js` 가 `a:b.jar` 같은 이름을 Windows 에서 거부하지 못했다. Windows 의 `path.basename` 이 콜론까지를 잘라 `b.jar` 로 만들기 때문이다. `path.basename` 을 부르기 전에 `:` 가 든 원래 이름을 거부하도록 고쳤다.
- **클라우드 세션의 제약**(로컬 CLI 에는 없음): 릴리스를 만들 수 없었고, 사용자가 요청하지 않은 외부 모드(Sodium·Iris)를 받아 실행하는 것은 권한 단계에서 거부됐다.

### 1.4.0 의 바닐라 HUD 조절 (타이틀, 스코어보드, 보스바, 채팅)

- 바닐라가 그리는 것을 다시 그리지 않는다. 그리기 메서드(`Gui.renderTitle`, `Gui.displayScoreboardSidebar`, `BossHealthOverlay.render`)를 `@WrapMethod`(`require = 0`)로 감싸 이동·배율 변환만 걸고, 예외로 끝나도 변환을 되돌린다. 옮기지 않았고 100%면 변환을 걸지 않아서 화면이 바닐라와 같다.
- 바닐라가 그릴 상자는 모드가 같은 계산으로 따로 구한다 (`TitleHud.box`, `ScoreboardHud.box`, `BossbarHud.box`). **Minecraft 버전을 올릴 때 바닐라의 배치 숫자가 바뀌었는지 확인해야 한다.** 숫자가 어긋나면 편집 화면의 테두리와 옮긴 자리가 실제 그림과 어긋난다 (게임 테스트가 픽셀로 잡는다). 타이틀 상자는 접근성 설정의 "글자 배경"이 "모든 곳"이면 바닐라가 글자 뒤에 까는 배경(글자 둘레로 2, 타이틀은 4배라 화면에서 8픽셀)까지 넣는다.
- 상자는 필요할 때만 구한다. 믹스인은 상자를 구하는 식만 넘기고(`VanillaHudElement.begin`), 옮기지 않았고 100%면 편집 화면처럼 상자를 묻는 쪽이 있을 때만 계산한다. 스코어보드 상자는 점수 목록을 걸러서 정렬해야 나오므로, 매 프레임 구하면 바닐라가 하는 일을 한 번 더 하게 된다. 옮겼거나 크기를 바꾼 요소는 변환에 상자가 필요해서 프레임마다 한 번 구한다 (바닐라 계산과 합쳐 두 번. 사용자가 손댄 경우에만 드는 비용이다).
- 옮기기 전에는 바닐라 자리를 따른다 (`VanillaHudElement` 의 `moved` 가 false). 크기만 바꾸면 바닐라 상자가 여유 공간에서 차지하던 비율을 유지해서 가운데·오른쪽 끝 정렬이 남는다. 한 번 옮기면(`setPosition`) 다른 HUD 처럼 비율로 기억하고, 설정 파일에 `"moved": true` 로 남는다. 꼭짓점을 끌어도 옮긴 것으로 친다. 옮기지 않았고 100%면 요소의 자리는 바닐라 상자 그대로다 (화면보다 넓어서 양쪽으로 넘친 타이틀도 그 자리를 가리킨다). 크기를 바꾼 뒤에도 화면보다 크면 왼쪽·위에 붙인다.
- "화면에 떠 있는지"는 `HudRenderer.frame()` 으로 가린다. 바닐라의 스코어보드·타이틀·보스바는 같은 프레임에서 우리 HUD 레이어(채팅 뒤)보다 먼저 그려진다. 떠 있지 않으면 편집 화면에서만 예시를 그린다.
- 채팅 배율은 `ChatComponent.getScale()` 과 `getWidth()` 의 반환값에 곱한다 (`@ModifyReturnValue`). 그리기·줄바꿈·마우스 좌표 변환이 모두 이 두 값을 거쳐서 한 줄의 글자 수와 클릭 위치가 유지된다. 채팅은 옮기지 않는다 (사용자가 "배율만"으로 정함).
- 다만 "폭 ÷ 글자 배율"을 계산하는 네 곳(`render`, `addMessageToDisplayQueue`, `getMessageLineIndexAt`, `handleChatQueueClicked`)은 `@ModifyArg`(`require = 0`)로 배율을 곱하기 전의 두 값을 쓴다. 배율을 곱한 폭은 정수로 내림되므로 그 값을 다시 나누면 1~2픽셀 좁아지기 때문이다 (기본 설정에서 151개 배율 중 120개가 그랬다). 네 곳 모두 그 메서드에서 `Mth.floor(double)`(`render` 는 `Mth.ceil(float)`)을 처음 부르는 자리다. **Minecraft 버전을 올릴 때 이 순서가 그대로인지 확인해야 한다.** 주입에 실패하면 줄바꿈 폭이 1~2픽셀 좁아질 뿐 게임은 켜진다 (`testChatScale` 의 4-1 단계가 잡는다).
- 크기 설정 id 는 그대로 `scale` 이고 단위만 0.1 에서 0.01 로 줄였다. 저장된 값은 그대로 읽힌다.

### 1.4.0 의 안개 제거 (`no_fog`)

- 사용자가 요청한 것: 켜고 끌 수 있는 안개 제거, 그리고 물·용암에 들어갔을 때 맑게 보이는 것. 스위치 셋(거리 / 물속 / 용암 속, 기본 모두 켜짐)과 "기본 꺼짐", "단축키 없이 설정 화면에서만"은 설계를 보여 주고 승인받았다.
- `FogRenderer.setupFog` 의 반환값을 `@ModifyReturnValue`(`require = 0`)로 바꾼다. 지형용 안개(`FOG_TERRAIN`)일 때만 시작·끝 거리를 아주 멀리(`NoFogModule.FAR_START`, `FAR_END`) 보내고 색과 모양은 그대로 둔다. 끝 거리를 0(`FogParameters.NO_FOG`)으로 두지 않는 이유: Sodium 은 "렌더 거리와 안개 끝 거리 중 작은 쪽"까지만 청크를 찾아서, 끝이 0이면 지형이 사라진다.
- 건드리지 않는 것: 하늘용 안개(`FOG_SKY`. 그래서 물속에서 위를 보면 물색이고 용암 속 배경은 주황색 그대로다), 실명·어둠 효과가 걸린 동안의 안개(용암·물속에서도), 가루눈 속, 다른 모드가 추가한 안개 종류.
- 물속에서는 화면 전체에 덮이는 물 무늬(`ScreenEffectRenderer.renderWater`)도 그리지 않는다 (`require = 0`). 이것만으로도 벽 색이 파란 쪽으로 10쯤 밀려서, 게임 테스트가 공기 중 색과 똑같은지로 잡는다. 실명·어둠 중에도 무늬는 숨긴다 (안개만 남긴다).
- 물속·용암 속 스위치만 켜고 거리 스위치를 꺼도, 액체 안에 있는 동안에는 거리 안개가 없다 (두 거리를 한꺼번에 멀리 보내기 때문).
- 용암 속에서 화면을 가리는 불꽃은 이 기능이 아니라 `낮은 화염`이 내린다.
- **Sodium 과 함께일 때의 한계**: Sodium 0.6.13 은 카메라가 움직일 때만 "그릴 청크 목록"을 다시 만든다. 액체 속에 가만히 선 채로 안개 제거를 켜면 안개 밖에 있던 청크는 마우스를 움직여야 나타난다. 미리 켜 둔 채로 들어가면 처음부터 보인다. Sodium 쪽 동작이라 모드에서 손대지 않았고(README 에 적어 둠), 게임 테스트는 켠 뒤 카메라를 1픽셀 움직인다 (`nudgeCamera`).
- 게임 테스트 `testNoFog`: 20칸 위에 바다 랜턴으로 폭 1칸 통로를 만들고 끝에 라임색 콘크리트를 세워 화면 한가운데 색을 잰다. 바다 랜턴이라 공기·물·용암 어디서나 벽이 같은 밝기다. 검사하는 동안 입자는 "최소", 낮은 화염은 100%로 둔다 (불꽃과 입자가 재는 자리를 덮는다).
- 서버에 따라 금지하는 기능일 수 있다. 그래서 기본은 꺼짐이고 README 의 "서버 규칙" 안내에 넣었다.

### 1.5.0 의 공통 사정

- 1.5.0 의 의도: 따로 모드를 넣어 해결하던 것(인벤토리 보기, 셜커 상자 내용 보기, 체력바, FastPack)을 Cafeteria 안에 넣고, 런처는 손대지 않아도 최신으로 유지되며, 모드 구성과 클라이언트 설정을 파일 하나로 다른 사람에게 넘길 수 있게 한다. 멘션 알림과 서버 팩 순서 변경은 작업 도중에 더한 요청이다.
- 새 믹스인은 모두 부가 기능이라 `require = 0` 이다. 다른 모드와 겹쳐 주입에 실패하면 게임은 켜지고 그 부분만 빠진다.
- 작업하는 동안 개발 PC 에서는 게임 창과 런처 창을 띄우지 않았다. 게임 테스트와 런처 화면 검사(E2E)는 GitHub Actions 로만 돌렸고, 개발 PC(Windows)에서 돌린 것은 모드 빌드, 런처 단위 테스트, 게임 밖에서 일부 클래스(`RunningMarker`)를 돌린 확인뿐이다. 그래서 1.5.0 에서 게임 안 동작과 런처 화면이 "통과"했다는 말은 모두 Linux 자동 테스트를 뜻한다.

### 1.5.0 의 인벤토리 HUD 와 컨테이너 미리보기

- **인벤토리 HUD 는 기본 꺼짐**이다. 업데이트 직후 화면에 새 요소가 갑자기 생기지 않게 했다. 27칸이 모두 비면 숨는 것은 갑옷 HUD 와 같은 규칙이다.
- **기본 위치는 화면 오른쪽 위**다. 처음에는 오른쪽 아래(키스트로크 위)로 정했는데, 오른쪽 가장자리의 가운데와 아래는 갑옷 HUD 와 키스트로크 HUD 가 차지하고 있어 흔한 화면 크기(GUI 높이 240~270)에서 162×54 짜리가 들어갈 자리가 없어서 바꿨다.
  - **알려진 겹침**: 바닐라의 효과 아이콘과 알림(토스트)이 같은 구석에 그려진다. GUI 너비가 약 510 보다 좁으면 보스바가 떠 있을 때 왼쪽 끝이 조금 겹친다 (1920×1080 화면에서 GUI 배율이 "자동"이면 GUI 너비가 480 이라 여기에 해당한다). 편집 화면에서 옮기면 되고, 포션 HUD 의 "기본 아이콘 숨김"(`potion_hide_vanilla`)을 켜면 바닐라 효과 아이콘은 사라진다. 작은 GUI 에는 이 크기가 들어갈 빈 자리가 어디에도 없어서, 늘 보이는 갑옷·키스트로크 HUD 와 겹치지 않는 쪽을 골랐다.
  - 릴리스한 뒤에 기본 위치를 바꾸면 이미 설정 파일이 있는 사용자에게는 적용되지 않는다 (4번의 결정 대기 항목).
- **컨테이너 미리보기는 툴팁 그림으로 넣는다.** `ItemStack.getTooltipImage()` 의 반환값을 바꿔 우리 자료를 돌려주는 방식이고 바닐라 꾸러미와 같은 길이다. 위치·테두리·화면 밖 처리를 바닐라 툴팁이 해 주고, 인벤토리·상자·크리에이티브·다른 모드의 화면 어디서나 같은 길로 나온다. 툴팁을 통째로 바꾸지 않으므로 다른 모드가 덧붙인 툴팁 줄도 남는다.
- 미리보기가 나오지 않는 경우(바닐라 툴팁 그대로): 숨김 표시(`HIDE_TOOLTIP`, `HIDE_ADDITIONAL_TOOLTIP`)가 있는 아이템(서버가 감춘 내용을 드러내지 않는다), 아직 열지 않은 전리품 상자(`CONTAINER_LOOT`), 54번 칸 뒤에도 내용물이 있는 아이템(격자에 다 그릴 수 없는데 글자 줄을 숨기면 정보가 사라진다), 렌더 스레드가 아닌 곳(툴팁 글자 줄은 검색 색인을 만드는 스레드에서도 만들어지는데 키 상태는 렌더 스레드에서만 읽는다).
- **글자 줄은 툴팁이 실제로 우리 격자를 보여 줄 때만 숨긴다** (`ContainerPreviewModule.replacesText`: 렌더 스레드에서, 다시 들어오는 호출을 막는 표시를 두고 `stack.getTooltipImage()` 를 불러 그 결과가 `ContainerPreviewTooltip` 인지 본다). 다른 모드가 같은 아이템에 자기 툴팁 그림을 내거나 바닐라 그림(꾸러미)이 나오면 글자 줄을 남긴다. 우리가 "바꿨다"고만 판단해서 숨기면, 다른 모드의 그림이 이긴 경우 내용물 정보가 화면에서 사라진다. 대가로 Shift 를 누르고 있는 동안에는 프레임마다 내용물을 두 번 복사한다.
- 엔더 상자는 클라이언트가 내용을 모르므로 대상이 아니다. 꾸러미는 바닐라에 미리보기가 이미 있다.

### 1.5.0 의 체력바 (`health_bar`)

- **월드 안에 그리지 않고 HUD 단계에서 그린다.** 요구는 "서버가 붙인 칭호나 이름표와 겹치면 항상 우리 것이 앞에 보인다"였다. Fabric `WorldRenderEvents.END` 로 그 프레임의 행렬과 카메라 위치를 받아 두고, 상대 머리 위 지점을 화면 좌표로 옮겨 HUD 층에서 2D 로 그린다. 월드 안에 그려지는 것(바닐라 이름표, 서버가 띄운 글자 표시 엔티티, 갑옷 거치대 이름)은 모두 그 전에 끝나므로 어떤 방식의 칭호든 우리 것이 앞에 온다.
  - 버린 방법 1: 월드 안에서 이름표처럼 그리기(깊이 검사 끄기). 그리는 순서와 렌더 종류에 따라 서버의 글자 표시 엔티티가 위에 올 수 있어 "항상 앞"을 보장하지 못한다.
  - 버린 방법 2: 바닐라 이름표 그리기에 끼어들어 이름 옆에 붙이기. 서버가 바닐라 이름표를 숨기고 자체 이름표를 쓰면 아예 불리지 않는데, 칭호를 쓰는 서버가 바로 그런 서버다.
- 층은 바닐라 HUD 의 맨 앞 단계(`IdentifiedLayer.MISC_OVERLAYS`) **앞**에 붙였다. 그래서 조준선·핫바·채팅은 체력바 위에 오고, F1 로 HUD 를 숨기면 함께 숨는다.
- **대상 고르기는 틱마다, 그리기는 프레임마다** 한다. 시야 판정이 블록 광선을 쏘기 때문에 프레임마다 하지 않는다.
- **벽 뒤와 투명한 상대는 표시하지 않는다.** 표시하면 위치가 드러나는 기능이 된다. 카메라에서 상대의 눈 높이와 머리 위 지점으로 블록 광선을 쏴서 하나라도 막히지 않으면 보이는 것으로 친다. 웅크린 상대는 32블록까지만 표시한다 (바닐라가 웅크린 상대의 이름표를 숨기는 거리. 바닐라보다 멀리서 드러내지 않는다). 내가 탄 엔티티와 갑옷 거치대도 대상이 아니다.
- 겹친 체력바는 가까운 것이 먼 것을 덮는다. 순서만으로는 안 되고 깊이(z)를 0.1 씩 나눠 그린다. GUI 는 깊이 검사를 하고 그림자 있는 글자는 본 글자가 조금 앞에 그려져서, 같은 깊이에 그리면 먼 체력바의 글자가 가까운 체력바의 배경을 뚫고 보이기 때문이다.
- **화면 밖에 있는 체력바와 글자는 그리지 않는다 (2.7.1).** 사용자가 사람이 많은 서버에서 보라색 가로줄이 한 프레임씩 깜빡인다고 알려 줬고, 같은 서버를 바닐라로 하면 나오지 않았다. 바로 옆에 선 상대의 기준점은 카메라 앞쪽으로의 거리가 0.1칸 안팎이라, 체력바가 글자의 점 하나가 수십 픽셀인 크기로 화면 밖 수천 픽셀에 놓인다. GUI 는 화면 밖의 글자를 버리지 않고, 그 서버의 리소스팩은 글자 셰이더를 바꿔 두어서 그런 글자가 화면 안의 정해진 높이에 납작하게 눌린 채로 나타났다 (가로 자리는 그대로고 세로 자리와 색만 바뀌었다). 녹화한 영상에서 줄이 나온 프레임을 떼어, 그 상대의 체력바를 계산한 자리와 크기로 놓고 눌러 본 그림과 견줘서 확인했다. 체력바 전체가 화면에 걸치지 않으면 그리지 않고, 걸쳐도 이름·체력 수치·방어도 가운데 화면 밖에 있는 것은 내지 않는다 (같은 자리에서 웅크린 상대는 체력 줄만 화면에 걸치고 이름은 화면 위쪽 멀리에 있다). 깊이(z)는 그리지 않는 것도 하나씩 받는다 (1.x 의 겹침 검사가 그것을 쓴다).
- **카메라 앞쪽으로 0.5칸 안에 있는 대상에는 그리지 않는다 (2.7.1, `NEAREST`).** 같은 영상에서, 낮은 곳에 선 상대를 뚫고 지나가는 순간 체력바의 초록이 한 프레임 동안 화면 전체를 덮은 것이 나왔다. 마주 보고 몸이 맞닿은 거리(0.6칸)에서는 체력 줄이 화면 위쪽에 보이므로 그보다 조금 안쪽으로 정했다.
- 기준점은 바닐라 이름표의 글자 자리다. 이름 아래 점수(belowName)를 쓰는 서버에서는 바닐라 이름이 더 위로 올라가므로 "높이 조정"으로 맞춘다.
- 값은 서버가 보내 준 그대로다. 서버가 체력을 감추거나 가짜로 보내면 그대로 표시된다. 흡수 체력은 플레이어만 서버가 알려 준다.
- 기본 꺼짐. 서버에 따라 금지하는 기능일 수 있어 README 의 "서버 규칙" 안내에 넣었다.
- **Iris·셰이더 팩과의 조합은 확인하지 못했다.** 월드 그리기와 무관한 HUD 단계에서 그리므로 영향이 없을 것으로 보고 고른 방식이지만, 실제로 돌려 본 적은 없다.

### 1.5.0 의 FastPack 내장 (`fastpack`)

독립 FastPack 모드 0.5.0 의 기능을 Cafeteria 모듈로 옮긴 것이다. 무엇을 건너뛰는지는 `DownloadedPackSourceMixin` 의 머리 주석에 정리돼 있다.

- **두 겹으로 겹치지 않게 한다.** (1) 런처가 독립 모드를 꺼 둔다 (아래 "1.5.0 의 런처: 내장 기능과 겹치는 모드"). (2) 그래도 함께 올라오면 내장 쪽이 잠긴다. 잠김만 있으면 독립 모드 파일이 남아 있는 동안 내장 기능을 계속 쓸 수 없어서 (1)을 주된 방법으로 뒀다.
- **"잠김"과 "꺼짐"은 다르다.**
  - 잠김: `FabricLoader.isModLoaded("fastpack")` 이 참일 때다. 게임이 켜져 있는 동안 바뀌지 않으므로 내장 쪽 코드는 정말 아무것도 하지 않는다. 모든 믹스인이 첫 줄에서 돌아가고, 기록 파일도 건드리지 않고(독립 모드가 같은 파일을 쓴다), 메뉴의 카드는 흐려지고 스위치와 설정 화면이 열리지 않는다. 저장된 켜짐·꺼짐 값은 그대로 둬서 독립 모드를 빼면 원래 값으로 돌아온다.
  - 꺼짐: 모듈이나 "서버 재접속 때 유지"(`fastpack_rejoin`)를 끈 것이다. 도중에 다시 켜질 수 있으므로, 팩을 내리고 올리는 일은 바닐라에 맡기되 "지금 무엇이 적용돼 있고 어느 서버에 있는지"는 계속 따라간다. 그러지 않으면 접속 → 끔 → 나가기(바닐라가 팩을 내림) → 켬 → 재접속에서 팩이 없는데도 "같은 팩"이라며 건너뛴다.
  - 그래서 **모듈 밖의 코드는 `Modules.FASTPACK.isEnabled()` 를 직접 보지 말고 `FastPack.active()`, `rejoin()`, `restart()`, `parallel()`, `serverOrder()` 를 물어야 한다.** 잠김까지 넣어서 답해 준다.
- **마지막 서버 팩 기록은 독립 모드와 같은 파일, 같은 형식**이다 (`config/fastpack-lastpack.properties`: `server`, `count`, `pack.N.id`, `pack.N.path`). 독립 모드를 뺀 직후에도 다시 적용 없이 이어지게 하려는 것이다. 또 파일 경로와 서버 주소는 기기마다 다른 값이라, 다른 사람과 주고받는 `cafeteria.json` 에 넣지 않으려는 것이기도 하다.
- 대상 클래스에 더하는 필드와 메서드 이름은 모두 `cafeteria$` 로 시작한다. 독립 모드도 같은 클래스에 같은 일을 하는 것들을 더하므로, 이름이 같으면 함께 올라왔을 때 하나로 합쳐져 한쪽이 버려진다.
- **설정을 진입점보다 먼저 읽는다.** 서버 리소스팩을 관리하는 바닐라 객체(`DownloadedPackSource`)는 `Minecraft` 생성자 안에서 Fabric 진입점보다 **먼저** 만들어진다. 게임을 켤 때의 미리 불러오기는 그때 판단해야 하므로 `ConfigManager.ensureLoaded()`(한 번에 한 스레드만)를 두고 FastPack 쪽이 스스로 부른다. 진입점에서 만든 상태에 기대는 코드를 FastPack 쪽에 넣으면 안 된다.
- **미리 불러오기의 되풀이 죽음 방지 표지** (독립 모드에는 없던 것): 미리 불러온 팩 때문에 게임이 켜지다 죽으면 다음에도 같은 팩을 불러와 또 죽는다. 그래서 미리 불러오기 직전에 `config/cafeteria-fastpack-loading` 을 만들고 게임이 다 켜지면 지운다. 켤 때 이 파일이 남아 있으면 지난번에 끝까지 켜지지 못한 것으로 보고 미리 불러오지 않으며 기록을 지운다. 부작용: 게임이 켜지는 도중에 사용자가 창을 닫아도 같은 일이 일어나서, 다음 실행에서 기록을 한 번 버린다.
- **"변경 없이 완료" 문제의 원인**: 바닐라의 `Options.updateResourcePacks` 는 저장돼 있던 팩 목록과 새 목록이 다를 때만 리소스를 다시 읽는다. 그런데 Fabric API 가 모드마다 숨은 리소스팩을 자동으로 선택에 넣고 저장할 때만 뺀다. 그래서 게임을 켠 뒤 처음 리소스팩 화면에서 "완료"를 누르면 두 목록이 달라서 아무것도 바꾸지 않았어도 다시 읽는다. 큰 서버 팩을 남겨 둔 상태면 이 다시 읽기가 1분 넘게 걸릴 수 있다.
  - 고침: 그 목록 비교(`List.equals`)의 결과를 `@ModifyExpressionValue` 로 바꾼다. 스위치(`fastpack_reapply_on_done`)가 꺼져 있으면, 바닐라가 "같다"고 했거나 **지금 읽혀 있는 팩**(`ResourceManager.listPacks()` 의 id, 순서대로)이 **지금 선택된 팩**과 같을 때 "같다"고 알려 준다. 켜져 있으면 언제나 다시 읽는다. 내장 FastPack 이 꺼져 있거나 잠겨 있으면 바닐라 결과 그대로다.
  - 틀릴 수 있는 방향은 "같은데 다르다고 봄 = 바닐라처럼 다시 읽음"뿐이다. 다시 읽을 때마다 팩을 끼워 넣는 모드가 있으면 두 목록이 늘 달라서 이 고침은 듣지 않는다.
- **독립 모드(0.5.0)와 달라진 점**
  - 서버 리소스팩을 거절하면(서버 목록의 "사용 안 함", 받겠느냐는 물음에 "아니요", 필수 팩의 물음에 "연결 끊기") 남겨 둔 팩도 내리고 기록도 지운다. 독립 모드는 그대로 뒀다. 물음에서 거절한 경우 상태(남겨 둔 팩, 기록)는 그 자리에서 정리하고, 리소스 다시 읽기는 그 틱의 끝으로 미룬다 (아래 "리소스를 다시 읽는 곳"). 월드에 들어와 있는 채로 거절했으면 2초 기다렸다 다시 읽는다.
  - 리소스팩이 든 싱글 월드를 열 때 남겨 둔 팩을 따로 다시 읽어 내리지 않는다 (4번 "FastPack: 독립 모드에서 내장 기능으로"의 2). 독립 모드 0.5.0 은 이때 따로 다시 읽는데, 그 다시 읽기는 월드가 늦게 열리면 게임을 멈추게 할 수 있다.
  - 기록 파일에 적힌 팩의 경로는 게임 폴더의 `downloads` 아래만 받는다 (기록 파일을 고쳐서 다른 곳의 파일을 팩으로 읽게 하지 못하게).
  - 실제로 적용에 성공한 팩만 기억한다 (깨진 팩은 기록하지 않는다).
  - 되풀이 죽음 방지 표지 (위).
  - 옮기지 않은 것: 독립 모드의 설정 창, 단축키, Mod Menu 연결, 독립 모드의 설정 파일 값. 설정은 오른쪽 Shift 메뉴에서 한다.
- **알려진 한계**: 서버(또는 프록시의 로비 서버)가 팩을 더 보내지 않아도, 같은 주소에 있는 동안은 남겨 둔 팩이 계속 적용돼 있다. FastPack 은 "서버가 팩을 내리라고 한 것"과 "이번에는 팩을 보내지 않은 것"을 주소로만 가른다. 사용자는 "남겨 둔 팩 지금 정리" 버튼으로 내린다.
- 서버가 접속 중에 다른 주소로 넘겨도(transfer) 처음 고른 주소를 그대로 서버 키로 쓴다 (`FastPackServer`). 접속 주소를 적어 두지 못하는 길(Realms 등)에서는 연결의 상대 주소를 기다려서 쓴다. **둘 다 실제로 돌려 본 적은 없다.**
- 나눠 받기(`ParallelDownload`)는 8MB 가 넘는 팩을 4MB 조각으로 나눠 연결 6개까지로 받는다. 팩을 올려 둔 서버가 Range 요청을 받지 않거나 도중에 실패하면 아무것도 돌려주지 않아서(`compat/PackDownload.tryDownload` 가 null, 1.20.1 은 false) 바닐라가 원래대로 받는다.
- **로그에는 팩 주소의 호스트만 남긴다** (`FastPack.host`, `FastPack.safeText`. 오류 글 속의 주소도 호스트만 남긴다). 서버에 따라 플레이어마다 서명이 든 주소를 주고, `latest.log` 는 사용자가 도움을 청할 때 붙여 넣는 파일이다. `serverpack` 작업이 `[FastPack]` 줄에 팩 경로가 없는지 확인한다.
- **리소스를 다시 읽는 곳**: FastPack 이 시작하는 다시 읽기를 바닐라의 호출 도중에 시작하면 안 된다. 바로 뒤에 바닐라가 하는 일이 그 다시 읽기를 깨뜨려 게임이 로딩 화면에서 멈출 수 있다. 실제로 두 곳이 그랬다. (1) 리소스팩이 든 싱글 월드: 우리 다시 읽기와 바닐라의 월드 팩 다시 읽기가 겹치고, 월드 로드의 기다림 반복이 대기 작업을 돌리지 않아 끝나지 않을 수 있었다 → 다시 읽지 않는다 (위). (2) 물음에서 필수 팩을 거절: 바닐라가 곧 접속을 끊으며 `dropAllTasks()` 로 대기 작업을 버려, 다시 읽기의 작업 하나만 잃어도 로딩 화면이 끝나지 않을 수 있었다 → 상태만 정리하고 다시 읽기는 `CafeteriaClient` 의 틱 끝(`END_CLIENT_TICK`)에서 `FastPack.reloadIfDeferred()` 로 한다. 이 도우미는 한 번만 돌고, 잠겼거나 미룬 것이 없으면 아무것도 하지 않으며, 로딩 화면이 떠 있거나 끊긴 연결이 아직 처리되지 않았으면 다음 틱까지 기다린다. 그 사이 바닐라가 다시 읽으면 미룬 것은 지운다. 다른 서버에 들어갈 때도 2.3.1 부터는 이 도우미로 미룬다 (5번 "2.3.1 의 모드"). 그 밖에 FastPack 이 다시 읽는 곳("남겨 둔 팩 지금 정리", "서버 재접속 때 유지"를 끌 때, `doWorldLoad` 앞)은 이런 호출 도중이 아니라 그대로 뒀다. 두 경우 모두 코드와 바닐라 1.21.4 소스를 읽어서 찾은 것이고 재현하지는 못했다. 게임 테스트는 고친 뒤의 흐름이 한 번만 다시 읽고 끝나는 것을 보며, 경합이 없어졌다는 것까지 보여 주지는 못한다. 필수가 아닌 팩을 "아니요"로 거절했는데 서버(플러그인)가 거절한 사람을 조금 뒤에 내보내는 경우도 같은 틈이 있어서, 월드에 들어와 있는 채로 거절하면 도우미가 2초(`RELOAD_GRACE_TICKS`) 더 기다린다. 그 사이에 접속이 끊기면 끊김 처리가 끝난 틱에 바로 다시 읽는다 (게임 테스트: 실행 1 과 3 의 "거절(월드에서 아니요)", 처음 1초 동안 다시 읽지 않고 그 뒤 정확히 한 번). 2초보다 늦게 내보내는 서버나, "남겨 둔 팩 지금 정리"·"서버 재접속 때 유지" 끄기와 겹쳐 내보내지는 경우에는 아직 틈이 있다 (뒤의 둘은 바닐라의 다시 읽기도 같다). 완전히 막으려면 `Minecraft.disconnect` 의 `dropAllTasks()` 앞에서 로딩 화면이 떠 있으면 대기 작업을 먼저 돌리는 방법이 있다.

### 1.5.0 의 서버 팩 순서 변경 (`fastpack_server_order`)

- 바닐라에서 서버 리소스팩은 "필수 + 맨 위 + 자리 고정"이라 내 팩을 그 위에 둘 수 없다. 스위치를 켜면 고정을 풀어 리소스팩 화면에서 순서를 바꿀 수 있다. 기본 꺼짐이고, FastPack 모듈이 꺼져 있거나 잠겨 있으면 동작하지 않는다.
- **방식**: `Pack.isFixedPosition()` 의 답을 서버 팩에 한해 바꾸고(`PackMixin`), 고른 팩 목록이 다시 만들어질 때 기억해 둔 자리로 옮긴다(`PackRepositoryMixin`, `ServerPackOrder`). 서버 팩을 만들 때 고정 표시를 빼는 방법은 버렸다. 팩을 만든 뒤에는 스위치를 바꿔도 반영되지 않기 때문이다.
- **기억하는 것은 서버 팩의 자리가 아니라 "서버 팩보다 위에 둔 내 팩"** 이다 (`config/cafeteria-server-pack-order.json` 의 `above`). 서버 팩의 id 는 접속할 때마다 바뀌어서 서버 팩 쪽을 기억할 수 없다. 같은 이유로 **서버마다 따로가 아니라 전체 공통**이다 (4번의 결정 대기 항목).
- 서버 팩 id 는 `options.txt` 의 리소스팩 목록에 저장하지 않는다 (`OptionsMixin`. 바닐라와 같게, 다음 실행 때 없는 팩으로 남지 않게). "완료"를 눌렀을 때 서버 팩의 자리만 바뀐 경우에도 리소스를 다시 읽게 한다 (바닐라는 내 팩 목록이 그대로면 다시 읽지 않는다).
- 필수 서버 팩도 옮길 수는 있지만 뺄 수는 없다.
- 팩 저장소(`PackRepository`)는 데이터팩에도 쓰이고 서버 스레드에서도 불린다. 그래서 서버 팩이 없는 목록은 설정도 파일도 보지 않고 받은 그대로 돌려준다.
- **알려진 한계** (README 의 "알아 둘 점"에 사용자 말로 적었다)
  - 스위치를 켠 직후에는 리소스팩 화면에 서버 팩이 아직 맨 위로 보인다. 예전 기억이 있는데 그대로 화면을 닫으면("완료"든 Esc 든 둘 다 저장한다) "맨 위"가 새로 기억되고 예전 기억은 사라진다. 예전 기억을 살리려면 스위치를 켠 다음 **리소스팩 화면을 열기 전에** 리소스를 다시 읽어야 한다 (아무 화면도 열려 있지 않을 때 F3 + T, 또는 서버 팩이 새로 적용될 때. 팩을 남겨 둔 채 같은 서버에 다시 들어가는 것은 다시 읽지 않는다). "완료를 누르기 전에 다시 읽으면 된다"고 안내하면 틀린다. 리소스팩 화면 안에서는 F3 + T 가 듣지 않고, 화면을 나가는 길은 모두 저장이다.
  - 스위치를 끈 직후에는 서버 팩이 곧바로 맨 위로 돌아가지 않는다. 끈 뒤 처음 연 리소스팩 화면에는 옮겨 둔 자리에 그대로 보이고(다시 고정된다), 두 번째로 열 때부터 맨 위로 보인다. 어느 쪽이든 게임에 보이는 것은 리소스를 다시 읽기 전까지 예전 순서다. 기억은 남아서, 다시 켜고 리소스를 다시 읽으면 돌아온다.
  - 한 번의 게임 실행에서 이 기능으로 서버 팩을 옮긴 적이 있으면, 스위치를 끈 뒤 그 실행이 끝날 때까지는 팩 목록이 다시 만들어질 때마다 그 서버 팩이 맨 위로 돌아간다 (접근성의 고대비 팩처럼 바닐라가 그 위에 덧붙이는 팩보다도 위다). 게임을 다시 켜면 "꺼짐"은 바닐라와 똑같다.
- 내 팩을 서버 팩 위에 두면 같은 파일은 내 팩이 이긴다. 서버의 아이템·화면이 다르게 보일 수 있고 팩 순서를 규칙으로 정한 서버가 있을 수 있어 README 의 "서버 규칙" 안내에 넣었다.

### 1.5.0 의 멘션 알림 (`mention`)

- **믹스인 없이 Fabric 의 메시지 이벤트로 듣는다** (`ClientReceiveMessageEvents.CHAT`·`GAME`, `ClientSendMessageEvents`). 채팅창에 줄을 넣는 곳에 믹스인을 거는 방법은 누가 보냈는지 알 수 없어 내 메시지를 가려낼 수 없어서 버렸다.
- 닉네임은 로그인한 계정 이름이다. 대소문자를 가리지 않고, 앞뒤에 영문·숫자·밑줄이 붙어 있지 않을 때만 맞는 것으로 본다.
- **줄의 글자는 화면에 그려지는 대로 읽는다** (`StringDecomposer.getPlainText`. 글 속의 색 코드는 화면에 보이지 않으므로 무시된다).
- **보이지 않는 줄에는 울리지 않는다**: 채팅 설정이 "숨김"일 때, 소셜 화면에서 숨기거나 차단한 사람의 이름이 든 서버 메시지(바닐라가 채팅창에 올리지 않는 줄)일 때. 액션바에 뜨는 줄도 보지 않는다.
- **바닐라의 안내 줄에는 울리지 않는다**: 접속·사망·발전 과제·명령어 결과. 번역 키가 `chat.type.` 으로 시작하지 않는 번역 줄, 그리고 `chat.type.advancement.*` 와 `chat.type.admin` 이다.
- **내 메시지 가려내기**: 보낸 사람을 아는 채팅은 보낸 사람으로 가린다 (계정의 UUID, 또는 서버가 지금 나에게 준 UUID. 계정 인증을 하지 않는 서버는 닉네임으로 만든 UUID 를 쓴다). 채팅 플러그인이 있는 서버는 채팅을 보낸 사람 없이 보내므로, 내가 채팅이나 명령어를 보낸 뒤 3초 안에 처음 오는 내 닉네임이 든 줄 하나를 내 것으로 본다.
- **알려진 한계**
  - 그 3초 사이에 다른 사람이 서버 메시지 형식으로 나를 부르면 그 한 줄은 놓친다.
  - 채팅 속 버튼(명령어 실행)을 눌러 보낸 명령어는 Fabric 의 보내기 이벤트가 오지 않아 3초 규칙이 걸리지 않는다. 그 답에 내 닉네임이 서버 메시지로 오면 울린다.
  - 드물게, 내 채팅이 돌아오는 줄과 다른 사람의 멘션이 엇갈리면 내 것이 돌아온 줄에 울릴 수 있다.
  - 플러그인이 새로 만들어 보내는 접속·환영·킬 안내는 번역 줄이 아니라 보통 글자로 와서 채팅과 구분할 수 없고, 내 닉네임이 들어 있으면 울린다. "서버 메시지도 확인"(`mention_system`)을 끄면 서버가 만든 줄은 아예 보지 않는다 (그러면 채팅 플러그인을 쓰는 서버에서는 멘션도 울리지 않는다).
  - 닉네임 플러그인이 바꿔 보여 주는 이름은 모른다.
- 소리는 노트 블록 종소리 두 음(음높이 1.0 → 1.335, 2틱 간격)을 위치 없는 UI 소리로 낸다. 음량 기본 30%, 울린 뒤 1초 동안은 다시 울리지 않는다. **실제 소리를 들어 본 사람이 없다** (CI 에는 소리 장치가 없다). 30% 가 알맞은 크기인지는 사용자가 들어 봐야 안다.
- 기본 꺼짐: 킬 로그 같은 줄에도 울릴 수 있어서, 업데이트한 기존 사용자에게 갑자기 소리가 나지 않게 했다.

### 1.5.0 의 게임 실행 표지 파일 (모드 + 런처)

- **왜**: 런처는 자기가 직접 띄운 게임만 안다. 공식 런처 방식으로 켠 게임, 런처를 닫았다 다시 연 뒤에도 켜져 있는 게임은 모른다. 그 상태에서 Cafeteria 설정을 가져오면 게임이 꺼질 때 자기 설정으로 덮어써서 가져온 것이 사라지고, 프로필을 적용하면 게임이 잡고 있는 jar 를 바꾸려다 실패한다.
- **약속**: 모드는 켜져 있는 동안 `<게임 폴더>/config/cafeteria.running` 을 두고 **5초마다** 수정 시각을 갱신한다 (`RunningMarker.java`. 내용은 프로세스 번호 한 줄이고 참고용이다). 런처는 수정 시각이 **20초 안**이면 켜져 있다고 본다 (`game-running.js` 의 `RUNNING_FRESH_MS`). 두 숫자는 함께 움직여야 한다. 런처가 직접 띄운 게임이 있으면 파일을 보지 않고 켜져 있다고 답한다.
- 갱신은 게임 틱이 아니라 따로 도는 데몬 스레드가 한다. 로딩 화면이나 리소스 다시 읽기처럼 틱이 멈추는 동안에도 갱신돼야 하기 때문이다. 파일을 쓰거나 지우지 못해도 게임에는 영향이 없고 경고를 한 번만 남긴다.
- 쓰는 곳: Cafeteria 설정 가져오기, 프로필 적용, 설치 복구(바로 실행 방식). **쓰지 않는 곳**: 플레이 버튼의 상태, 자동 업데이트의 "한가함" 판단 (런처가 다시 시작해도 따로 켜진 게임에는 영향이 없다).
- **표지가 못 보는 경우**: 아직 켜지는 중이라 모드의 진입점이 돌기 전인 게임, 1.5.0 보다 오래된 Cafeteria 모드로 켠 게임, 20초 넘게 멈춰 있는 게임(디버거 등).
- **꺼질 때의 틈**: 모드는 꺼지는 과정의 맨 앞(`CLIENT_STOPPING`)에서 설정을 저장한 바로 다음에 표지를 지운다. 순서가 중요하다. 런처는 표지가 없어지면 설정 파일을 바꿀 수 있으므로 그 순간에는 설정 저장이 끝나 있어야 한다. 그 뒤 월드 저장과 창 닫기가 이어지는 몇 초 동안 런처는 "꺼짐"으로 보지만 게임 프로세스는 아직 모드 jar 를 잡고 있다. 그 사이의 프로필 적용은 Windows 에서 `FILE_IN_USE`("모드 파일을 바꿀 수 없습니다")로 실패하고 바꾼 것을 되돌린다. 다시 하면 된다. Cafeteria 설정 가져오기는 저장이 이미 끝나 있어서 안전하다.
- 그 밖에 알아 둘 것: 노트북이 절전에서 깨어난 직후에는 런처가 직접 띄우지 않은 게임을 최대 5초쯤 "꺼짐"으로 볼 수 있다. 한 게임 폴더로 게임을 둘 켰다가 하나를 끄면 그 게임이 표지를 지우지만, 남은 게임이 5초 안에 다시 만든다.
- CI 는 게임이 꺼질 때마다 표지가 지워졌는지 확인한다 (3번).

### 1.5.0 의 런처: 스스로 설치하는 업데이트

- **설치되는 길은 두 가지다** (`updater.js` 의 머리 주석).
  1. 한가할 때 스스로 다시 시작: 내려받기가 끝나고 런처가 하는 일이 없으면 "곧 다시 시작한다"고 알리고 3초 뒤 `quitAndInstall(false, true)` 를 부른다. 1.5.0 에서 더했다. 2.5.0 부터 켜 둔 동안의 확인(한 시간마다, 창으로 돌아왔을 때)이 찾은 버전은 이 길을 타지 않는다 (5번 "2.5.0 의 런처"). "재시작해서 설치" 버튼도 같은 호출이다. 버튼으로 시작한 버전은 그 실행에서 스스로 다시 설치하지 않는다. 버튼을 누르면 상태는 버튼이 보이는 `ready` 에 `restarting: true` 가 붙은 것이 되고(설치를 부르기 전에 알린다), 설정 화면은 "새 버전 X 을 설치합니다. 런처가 곧 다시 시작됩니다.", 사이드바는 "새 버전 X 설치 중... 곧 다시 시작합니다"를 보여 준다. 런처가 꺼지지 않으면 그 문구인 채로 버튼을 다시 누를 수 있다. 이 표시는 메모리에만 있고 `update-state.json` 에는 적지 않는다.
  2. 런처를 끌 때 조용히 설치: 전부터 켜져 있던 `autoInstallOnAppQuit`. "플레이 후 런처 닫기"를 켠 사용자는 대개 이쪽으로 설치된다.
- **둘 다 실제 Windows 에서 해 본 적이 없다.** 실제 PC 에서 확인된 것은 버튼을 눌러 설치하는 것뿐이다 (1.2.2 → 1.3.0). 1.3.0·1.4.0 설치본도 끌 때 조용히 설치하므로 2번 길은 1.5.0 을 릴리스할 때 볼 수 있다. 1번 길은 1.4.0 이하에 없어서 1.5.0 다음 릴리스에서야 볼 수 있다.
- **"한가함"**: 처리 중인 요청이 없고(`in-flight.js`), 플레이 준비 중이 아니고, 로그인 중이 아니고, 이 런처가 띄운 게임이 켜져 있지 않고, 프로필 가져오기 창에서 요약을 보고 있지 않고, 설정 페이지에 저장하지 않은 값이 없을 때다 (1.9.0, `unsaved-settings.js`). 바쁘면 기다렸다가 요청이나 게임이 끝날 때 다시 판단한다. 알린 뒤 3초 사이에 바빠지거나 설정에서 자동 업데이트를 끄면 취소한다.
- **공식 런처 방식**: 공식 런처를 한 번 띄운 뒤로는 런처를 끌 때까지 스스로 다시 시작하지 않는다 (`main.js` 의 `officialLaunched`). 공식 런처에서 사용자가 게임을 켰는지, 아직 켜는 중인지를 런처가 알 수 없기 때문이다. 받아 둔 업데이트는 런처를 끌 때나 다음에 켰을 때 설치된다. 처음 설계는 "공식 런처가 열린 뒤에는 한가한 것으로 본다"였는데, 그러면 플레이를 누르고 3초 뒤에 런처가 꺼질 수 있어서 검토에서 바꿨다. 이때도 사이드바에는 "새 버전 X 준비 완료 (하던 일이 끝나면 자동으로 설치)"가, 설정 화면의 상태 줄에는 "…하던 일이 끝나면 자동으로 설치합니다."가 나온다 (이번 실행에서는 스스로 설치하지 않으므로 정확한 문구는 아니다).
- **되풀이 방지**: 어떤 버전을 스스로 설치하려고 했다는 것을 설치를 시작하기 **전에** 사용자 데이터 폴더의 `update-state.json`(`{ "autoInstallAttempt": "<버전>" }`)에 적는다. 다음에 켰을 때 여전히 그 버전이 새 버전이면 설치가 끝나지 않은 것이므로 스스로 설치하지 않고 버튼에 맡긴다. 이 기록이 없으면 설치에 실패하는 PC 에서 런처가 켤 때마다 다시 시작하는 일이 되풀이된다.
  - 기록을 읽거나 쓰지 못할 때도 스스로 설치하지 않는다 (막을 수 없으면 하지 않는 쪽으로). 같은 실행 안에서는 기록과 상관없이 한 버전을 한 번만 시도한다. 버튼으로 시작한 설치도 그 한 번으로 친다.
- 스위치는 기존 `autoUpdate` 하나다. 압축본(zip)으로 쓰는 런처는 지금처럼 알림만 한다.
- **알려진 한계** (1.5.0 전부터 있던 것)
  - "재시작해서 설치"를 두 번 누르면(또는 눌렀는데 런처가 꺼지지 않아 다시 누르면) `quitAndInstall` 이 두 번 불리고, electron-updater 6.8.11 은 런처가 꺼질 때 조용한 설치 프로그램을 하나 더 띄울 수 있다. 런처가 꺼지지 않는 경우를 위해 버튼은 일부러 다시 누를 수 있게 뒀다.
  - 설치 실패가 electron-updater 의 `error` 이벤트로 오면 상태가 `idle` 이 되어 사이드바 알림이 사라지거나, "업데이트를 확인하지 못했다"는 투의 문구가 나온다 (설치에 실패했다는 말이 아니다).

### 1.5.0 의 런처: 모드 프로필과 Cafeteria 설정 공유

- **프로필 파일(`<이름>.cafeteria-profile`)은 zip 이다.**
  - `profile.json`: `format`(1), `type`(`cafeteria-profile`), `name`, `createdWith`, `minecraft`(`1.21.4`), `hasSettings`, `mods`. 모드 하나는 `kind`(`modrinth` 또는 `file`), `title`, `version`, `fileName`, `sha1`, `size`.
  - `mods/<fileName>`: Modrinth 에 없어서 파일째 넣은 jar.
  - `config/cafeteria.json`: 게임 안 Cafeteria 설정 (넣기로 한 경우만).
- 형식을 이렇게 정한 이유: 모든 jar 를 통째로 묶으면 크고 받는 쪽이 출처를 확인할 수 없다. 목록만 공유하면 사이트에 없는 모드가 빠진다. 그래서 Modrinth 에 똑같은 파일이 올라와 있는 모드는 해시만 적고(`modrinth`), 나머지는 파일째 넣는다(`file`). CurseForge 에서 받은 모드도 Modrinth 에 같은 파일이 없으면 파일째 넣는다 (받는 사람에게 API 키가 없어도 되게).
- 내보내는 것은 켜져 있는 모드 가운데 기본 모드와 내장 기능과 겹치는 모드를 뺀 것이다. 넣지 않는 것: 계정·토큰, CurseForge 키, 런처 설정, `options.txt`, 서버 목록, 다른 모드의 설정. 파일을 쓰기 전에, 만든 내용을 받는 쪽과 같은 규칙으로 한 번 읽어 보고 넣을 jar 도 받는 쪽과 같은 검사를 한다. 걸리면 파일을 만들지 않는다 (받는 사람 누구도 적용하지 못할 프로필을 내보내지 않으려는 것이다).
- **보안 규칙: 프로필 파일은 믿지 않는다.** 모르는 사람이 만든 파일일 수 있다.
  - 내려받을 주소는 프로필에서 읽지 않는다 (형식에 주소가 없다). sha1 을 Modrinth API 에 물어서 받은 주소만 쓰고, `DOWNLOAD_HOSTS` 와 sha1·sha512 검증을 거친다.
  - zip 에서는 `profile.json`, 목록에 적힌 `mods/<fileName>`, `config/cafeteria.json` 만 읽는다. 파일 이름에 경로 구분자가 있으면 거절하고, 대소문자만 다른 이름은 같은 이름으로 본다 (Windows 에서는 같은 파일이다).
  - 한도(`profile-file.js` 의 `LIMITS`): 프로필 파일 200MB, `profile.json` 1MB, 모드 300개, 파일째 든 jar 하나 100MB(합도 200MB 안), 설정 1MB, Modrinth 에서 받을 파일의 합 2GB. zip 라이브러리(adm-zip)가 파일을 통째로 메모리에 올리므로 크게 잡지 않았다. 프로필로 들어온 jar 를 열어 볼 때도 항목 수·이름 길이·폴더 깊이·`fabric.mod.json` 크기에 한도를 둔다.
  - 받지 않는 jar: 모드 id 가 기본 모드(`cafeteria`, `fabric-api`), 내장 기능과 겹치는 모드(`fastpack`), 로더가 쓰는 id(`minecraft`, `java`, `fabricloader`)인 것, 파일 이름이 `cafeteria-client-` 로 시작하는 것, 프로필 안에서 모드 id 가 서로 같은 것. Modrinth 에서 받은 jar 도 받은 뒤에 같은 검사를 한다.
  - **고른 파일의 경로와 내용의 지문(sha256)은 메인 프로세스가 기억하고 화면에 넘기지 않는다** (`profile-flow.js`). 화면은 "방금 고른 것을 적용"이라고만 할 수 있어서 다른 파일을 적용하게 만들 수 없고, 요약을 본 뒤에 파일이 바뀌었으면 적용하지 않는다.
- **적용은 전부 아니면 전무다.** 없는 모드를 mods 폴더 안의 임시 폴더(`.cafeteria-profile-tmp-<임의 글자>`)에 전부 준비한 뒤에만 mods 폴더를 바꾼다. 게임이 켜져 있는지는 준비하기 전과 mods 폴더를 바꾸기 직전(`beforeSwap`)에 한 번씩 본다. 준비하는 사이에 게임이 켜졌으면 `GAME_RUNNING` 으로 거절하고 아무것도 바꾸지 않는다. 하나라도 준비하지 못하면 아무것도 바꾸지 않는다. 바꾸는 동안 한 일을 차례로 적어 두고, 하나라도 실패하면 거꾸로 되돌린다 (게임이 jar 를 잡고 있으면 `FILE_IN_USE`). 예전 파일은 지우지 않고 임시 폴더로 옮겨 두었다가 전부 성공한 뒤에 지운다. 설정은 맨 마지막에 쓰고, 쓰지 못하면 모드도 되돌린다.
- 프로필로 새로 들어오는 모드와 모드 id 가 같은 파일, 또는 파일 이름이 같은 파일(대소문자 무시, 켜진 것·꺼진 것 모두. 모드 id 가 다른 모드여도)은 프로필의 파일에 자리를 내주고 적용이 끝나면 지워진다 (`profile.js` 의 `planPlacements`, `swapMods`). 모드를 끌 때 같은 이름의 `.disabled` 파일이 이미 있으면 그 파일도 같은 길로 지워진다. 적용 알림의 `, 바꾼 모드 N개` 가 이렇게 지워진 파일의 수다 (없으면 나오지 않는다).
- 프로필의 모드가 이미 있으면, 그 모드와 모드 id 나 내용이 같은 다른 켜진 파일은 "프로필에 없는 내 모드는 끄기"와 관계없이 끈다 (지우지 않는다). 한 모드에 켜진 파일이 둘이면 게임이 켜지지 않기 때문이다.
- 화면의 "프로필에 없는 내 모드는 끄기 (삭제하지 않습니다)"는 프로필에 없는 모드에만 맞는 말이다. README 에 지워지는 경우를 따로 적었다.
- 필요한 다른 모드(의존성)는 따로 찾지 않는다. 프로필은 내보낸 사람의 구성 그대로다.
- **알려진 한계**
  - 이미 mods 폴더에 있는 jar 는 런처가 한도 없이 읽는다 (`mods.js` 의 메타데이터 읽기. 예전부터 있던 약점이다). 한도를 보는 것은 프로필로 들어오는 jar 뿐이다.
  - 적용 도중 런처가 강제로 꺼지면 mods 폴더에 `.cafeteria-profile-tmp-*` 폴더가 남는다. 옮겨 둔 원래 파일이 들어 있을 수 있어서 자동으로 지우지 않는다. 되돌리기까지 실패한 경우에도 이 폴더를 남기고 이름을 알려 준다. 적용이 끝난 뒤 임시 폴더를 지울 때는 잠깐 잡혀 있는 파일(백신 등)을 위해 다섯 번까지 다시 시도하고, 그래도 못 지우면 말없이 남는다.
  - 프로필로 들어온 jar 가운데 한도 안인데 런처가 읽지 못하는 것(같은 이름의 항목이 둘, 틀린 CRC 등)은 거절하지 않고 런처의 모드 목록과 똑같이 "모드 id 없음"으로 다룬다. 그런 jar 가운데 게임(Java)은 읽어 내는 것이 있어서, 받지 않는 모드 id 검사를 빠져나갈 수 있다. 그 검사는 실수와 손으로 고친 프로필을 막는 것이지 일부러 꾸민 jar 를 막는 것이 아니다 (`profile-file.js` 의 `readJarModId` 설명). 프로필에 든 jar 는 어차피 내 PC 에서 실행되는 코드라서, 믿을 수 있는 사람의 프로필만 적용하라는 경고가 마지막 방어선이다.
- **Cafeteria 설정 공유**(`.cafeteria-settings`)는 `{ "format": 1, "type": "cafeteria-settings", "createdWith", "settings": { cafeteria.json 의 내용 } }` 이다. 가져올 때 1MB 이하인지와 형식을 검사하고, 확인을 받고, 기존 설정을 `cafeteria.json.bak` 으로 남긴 뒤 임시 파일에 써서 이름을 바꾼다. 게임이 켜져 있는지는 파일을 고르기 전과 쓰기 직전에 한 번씩 본다. 값 하나하나의 검사는 모드가 읽을 때 한다 (모르는 모듈·설정은 무시한다).
- 프로필을 내보낼 때 설정을 넣기로 했는데 `cafeteria.json` 이 없거나 읽을 수 없으면(형식이 틀림, 너무 큼) 설정 없이 만들고, 알림이 `, Cafeteria 설정 포함` 또는 `, Cafeteria 설정은 없거나 읽을 수 없어서 넣지 못함` 으로 어느 쪽인지 알려 준다.
- 설정 공유를 게임 안이 아니라 런처에 둔 이유: 게임이 꺼질 때 설정을 다시 저장하므로 게임이 꺼져 있을 때 바꿔야 하고, 파일을 고르는 화면이 런처에 이미 있다. HUD 위치는 비율로 저장돼 있어 화면 크기가 달라도 옮겨진다. 기기마다 다른 값(FastPack 의 마지막 서버 팩, 서버 팩 순서 기억)은 `cafeteria.json` 에 없어서 따라가지 않는다.
- 하지 않은 것: 런처 안에 여러 프로필을 만들어 두고 바꿔 쓰기(게임 폴더는 하나다), 링크·코드로 공유(서버가 필요하다), 게임 안에서 설정 주고받기.
- 다른 클라이언트에서 가져오는 "설정 가져오기"의 "다른 모드 설정"은 Cafeteria 모드가 게임 폴더마다 따로 두는 파일을 빼고 가져온다: 이름이 `cafeteria` 로 시작하는 것(`cafeteria.json`, `cafeteria.running`, `cafeteria-fastpack-loading`, `cafeteria-server-pack-order.json`)과 `fastpack-lastpack.properties` (대소문자 무시, `importer.js`). 다른 곳의 표지·기록 파일을 가져오면 게임이 켜져 있다고 잘못 보거나 없는 팩을 찾는다. 이름이 `cafeteria` 로 시작하는 다른 모드의 설정 파일도 함께 빠진다.
- 2.2.1: 다른 클라이언트 가져오기(`importer.js` `importItems`)의 `options.txt` 는 `mergeOptionsAcross`(`sourceMinecraft: null`: 원본의 형식은 그 파일의 `version` 줄에서 읽는다)로 쓴다. 받는 쪽에 파일이 있으면 [덮어쓰기]와 상관없이 조작키+게임 설정만 합친다. 받는 쪽에 없으면(R19) `resourcePacks` 를 포함한 원본의 모든 줄을 받는 게임의 `version`·키 이름으로 바꿔 쓴다 (새 클라이언트의 파일을 그대로 복사하면 옛 게임이 읽지 못하는 키 이름 하나에 파일 나머지를 버린다). 바꾸는 파일(`options.txt` 와 덮어쓴 파일)은 가져오기 한 번에 백업 하나(kind `other-client`)이고, 쓰다 실패하면 되돌리고 그 백업은 지운다. `import:run` 은 받는 프로필의 게임이 켜져 있으면 `GAME_RUNNING` 으로 거절한다.

### 1.5.0 의 런처: 내장 기능과 겹치는 모드

- 대상은 `constants.js` 의 `SUPERSEDED_MOD_IDS`(지금은 `fastpack` 하나)이고 **모드 id 로만** 알아본다. 파일 이름이나 만든 사람은 보지 않는다. 같은 id 를 쓰는 다른 모드가 있으면 그것도 막힌다 (4번의 결정 대기 항목).
- **플레이를 누를 때** 켜져 있는 대상 jar 를 `.jar.disabled` 로 바꾼다(지우지 않는다). 무엇을 껐는지는 플레이가 성공한 결과에 실려서 그때만 알림으로 나온다. 이름을 바꾼 뒤 다른 단계가 실패하면(`ALREADY_RUNNING`, 실행·설치 실패) 알림은 나오지 않지만, 목록의 "Cafeteria 에 내장" 꼬리표와 눌리지 않는 스위치로 늘 알 수 있다. 공식 런처 방식에서도 같은 mods 폴더를 쓰므로 똑같이 한다. 파일을 바꾸지 못해도(다른 프로그램이 잡고 있는 경우) 플레이는 막지 않는다. 그때는 모드 쪽의 잠김이 겹침을 막는다.
- "내 모드"에서 대상 모드를 켜는 것과 파일로 추가하는 것은 거절한다. 끄기와 지우기는 된다. 목록에는 "Cafeteria 에 내장" 꼬리표가 붙는다. 프로필에는 넣지 않고, 받은 프로필에 들어 있으면 받지 않는다. 모드 업데이트 확인에서도 뺀다 ("확인한 모드 N개"에 세지 않고 "확인할 수 없는 모드"에도 나오지 않는다. 새 버전을 받아도 켤 수 없다).
- 새로 내장하는 기능이 생기면 `SUPERSEDED_MOD_IDS` 에 그 모드 id 를 더하고, 모드 쪽에는 `lockedReason()` 으로 잠김을 넣는다.

### 1.9.0 의 채팅 검색 (`chat_search`)

- 사용자 요청: 채팅에서 글자를 찾는 검색칸. 기본 켜짐, 기본 키 Y.
- **기록**: 모듈이 켜져 있는 동안 받은 채팅을 메모리에 쌓는다 (메시지 최대 10만 개, 저장하지 않으므로 게임을 끄면 사라진다). 서버를 옮기거나 채팅을 지워도 남고, 서버가 지운 메시지는 기록에서도 뺀다. 채팅 시간 글자(`ChatTimeModule`)는 검색 대상에서 뺀다. 대소문자는 가리지 않는다.
- **결과는 채팅창 자체를 걸러서 보여 준다** (최근 메시지 1000개. 맞은 개수는 그보다 많아도 센다). 따로 결과 목록 화면을 만들지 않았다. 맞은 글자에 노란 밑줄을 긋고 개수를 보여 준다. 검색을 풀면 원래 채팅이 돌아온다. 걸이는 `ChatComponentMixin`(줄 목록과 그리기)과 `ChatScreenMixin`.
- 검색칸에 초점이 있는 동안 Enter·위·아래·Tab 은 채팅 입력으로 넘어가지 않게 막는다. 검색칸이 가린 채팅 줄은 클릭과 마우스 올림 툴팁을 받지 않는다 (`ChatSearchModule.covers`).
- **Y 키**: 열린 화면이 없을 때만 먹고, 채팅을 열면서 바로 검색칸에 입력이 들어간다 (`MinecraftInvoker`, `ScreenInvoker`, `ChatScreenAccessor` 로 채팅 화면을 모듈에서 연다). 기본 위치는 채팅창 바로 위이고, 검색칸 오른쪽 끝(개수 글자 자리까지 잡은 폭 `ChatSearchBar.WIDTH`)을 채팅 배경 오른쪽 끝에 맞춘다 (`defaultX`, `defaultY`). 처음에는 채팅창 왼쪽 끝에 두었는데 기본 HUD(FPS·CPS·핑)와 Xaero 미니맵을 가려서 옮겼다. GUI 높이가 240 안팎(2560x1440 자동 배율, 작은 창)이면 보스바 자리와 겹칠 수 있다 (그 크기에서는 채팅 위에 검색칸 너비만큼 빈자리가 없다).
- **위치는 끌기 손잡이로 옮긴다** (1.9.1 부터 배치 화면에서도). 왼쪽 손잡이를 끌어 옮기고, 화면 여유 공간에 대한 비율로 모듈 JSON 에 저장한다. "위치 초기화" 버튼이 지운다.
- 번역 키 `cafeteria.module.chat_search`, `cafeteria.chat_search.*`, 설정 `key.cafeteria.chat_search`. 게임 테스트 `testChatSearch`.
- **알려진 문제**: 기본 키 Y 가 Xaero's Minimap 의 "Minimap Settings" 와 겹친다 (사용자가 Y 를 그대로 두기로 했고, 1.9.1 의 키 버튼으로 바꿀 수 있다). Windows 한글 입력기로 검색칸에 쓰는 것은 확인하지 못했다.

### 1.9.1 의 키 버튼과 배치 화면의 채팅 검색칸

- 사용자 요청: 채팅 검색 키를 Cafeteria 의 모드 설정 화면 안에서 바꿀 수 있게, 그리고 채팅 검색칸을 오른쪽 Shift 배치 화면에서도 옮길 수 있게 (채팅을 열고 손잡이를 끄는 것이 불편하다). 채팅 화면의 손잡이는 남긴다.
- **키 버튼**: `Module.keyMapping()` 을 재정의한 모듈(채팅 검색·줌·프리룩·풀브라이트·히트박스·매크로)의 세부 설정 화면 맨 앞 칸. 바닐라 조작 설정과 같은 `KeyMapping` 을 바꾸고 `KeyMapping.resetMapping()` 과 `options.save()` 로 바로 저장한다 (조작 설정 화면을 닫을 때까지 미루지 않는다). 기다리는 중 Esc 는 키 없음이고 화면을 닫지 않는다. 마우스는 가운데·엄지 버튼만 키가 되고, 왼쪽·오른쪽 클릭은 기다리기를 그만두고 평소 클릭으로 넘어간다 (버튼을 다시 누르거나 다른 버튼을 누를 수 있게). 겹침 표시는 바닐라 `KeyBindsList` 와 같은 기준(`KeyMapping.same`)과 같은 모양(빨간 `[ ]`, `controls.keybinds.duplicateKeybinds` 툴팁)이다. Cafeteria 키는 `KeyState` 가 직접 세서 겹쳐도 둘 다 동작하므로, 빨간 표시는 "둘이 함께 눌린다"는 뜻이다. "기본값으로"는 키도 되돌린다. 모드 설정 키(오른쪽 Shift)는 모듈이 아니라서 버튼이 없다.
- **배치 화면의 채팅 검색칸**: 자리 표시 `hud/ChatSearchHud`(`Modules.CHAT_SEARCH_BAR`)를 `HudEditScreen.enabledElements()` 에 더한다. 층은 타이틀·스코어보드·보스바 위, FPS 같은 작은 요소 아래다 (GUI 높이 240 안팎에서 기본 자리가 보스바 예시와 겹치는데 옮기려는 쪽은 검색칸이고, 넓은 검색칸이 작은 요소 위에 있으면 그 밑의 작은 요소를 잡을 수 없다). `Modules.HUD`·`ALL` 에 넣지 않은 까닭: 설정의 HUD 탭에 카드가 하나 더 생기고, 설정 파일에 자리가 두 번 저장되기 때문이다. 자리(`x`·`y`)와 켜짐은 채팅 검색 모듈의 것을 그대로 쓴다. `HudElement` 에 `resizable()`(손잡이·휠), `removable()`(Delete), `settingsModule()`(우클릭) 걸이를 더했다. 예시는 배치 화면에서만 그린다 (`HudRenderer` 는 `Modules.HUD` 만 돈다). "전체 위치 초기화"(`CafeteriaScreen`)도 되돌린다.
- **배치 화면 버튼과 걸친 요소 (1.6.1 의 규칙을 바꿈)**: 1.6.1 부터 버튼 자리에 놓인 HUD 요소가 버튼보다 먼저 잡혔다. 그런데 채팅 검색칸의 기본 자리가 GUI 높이 285~315 안팎(1440x900 의 자동 배율 3 등)에서 [설정]·[완료] 줄(y 63~83)에 걸려서, 그 규칙대로면 배치 화면을 열자마자 버튼이 눌리지 않았다 (최종 리뷰에서 찾음. 검색칸의 보이지 않는 개수 자리가 [완료]를 막는 경우도 있었다). 처음에는 버튼과 걸친 요소를 모두 버튼 아래로 보냈는데(`b22a668`), 기존 검사의 FPS(191, 71)처럼 [설정] 아래로 2픽셀만 나온 작은 요소를 잡을 수 없게 되어 실패했다 (실행 `47395442073`). 그래서 지금 규칙은 이렇다 (`HudEditScreen.aboveButtons`): 두 버튼을 감싸는 네모 밖으로 가로·세로 6픽셀(`GRAB_SIZE`) 이상인 곳이 남는 요소는 버튼 아래에 그리고, 버튼 자리는 버튼이 먼저 눌리며, 요소는 버튼 밖으로 나온 곳을 잡는다 (검색칸은 버튼 줄보다 넓다). 그런 곳이 남지 않는 요소는 1.6.1 처럼 버튼 위에 그리고 먼저 잡는다 (버튼에 가려 다시 옮길 수 없게 되는 것을 막던 1.6.1 의 이유). 그리는 차례(`render`), 누르는 차례(`elementAt`), 마우스를 올린 흰 테두리·손잡이(`reachable`)가 같은 규칙을 따른다. 버튼은 `Screen.render` 가 먼저 그리지 않도록 그동안만 숨기고 요소 사이에서 직접 그린다 (Fabric 게임 테스트의 `clickScreenButton` 이 화면의 위젯 목록에서 버튼을 찾으므로 위젯 목록에는 남긴다). 꼭짓점 손잡이는 전처럼 버튼보다 먼저다. 검색칸 예시(`ChatSearchBar.drawPreview`)는 개수 글자 자리까지 배경을 칠해 잡히는 영역이 그대로 보인다.
- 게임 테스트 `testModuleKeyButton`, `testChatSearchInHudEditor`. `testChatSearchInHudEditor` 는 끝에서 창 높이를 바꿔 GUI 높이 300 에서 버튼과 걸친 기본 자리(버튼이 눌리는지, 검색칸 끝을 잡아 옮기는지)를 보고 창을 되돌린다. [설정] 안에 다 들어간 FPS 를 끌어 버튼보다 먼저 잡히는지도 본다 (`testHudEditor` 의 FPS(191, 71)도 [설정] 아래로 2픽셀만 나와서 먼저 잡혀야 한다). 배치 화면에 HUD 만 두고 재는 기존 검사(맞춤, 박스 선택, Ctrl+A 개수, 보스바·인벤토리 예시 픽셀, 채팅 배율)는 그동안 채팅 검색을 끈다 (CI 의 GUI 427x240 에서 검색칸 기본 자리 x 127~332, y 7~19 가 보스바 줄과 겹친다).

### 1.9.1 의 런처: 따로 뜨는 창 (스크린샷·패치노트·설정)

- 사용자 요청: 설정·스크린샷·패치노트는 누르면 따로 창이 뜨기를 원했다 (1.9.0 은 내용 영역을 덮는 페이지였다). 앱 안에 띄우는 창도 제안했지만, 사용자는 운영체제의 별도 창(작업 표시줄에 따로 보이고, 옮기고 크기를 바꾸고 최소화·최대화·닫기)을 골랐다.
- **구조**: 메인의 `page-windows.js` 가 페이지마다 창 하나를 관리한다. 창은 같은 `index.html` 을 `?page=<screenshots|patchnotes|settings>[&section=settings-…]` 로 띄우고, 화면(`app.js`)은 `PAGE_WINDOW` 로 그 페이지만 창 가득 보여 준다 (`body.page-window`: 제목 줄·사이드바·본문을 숨긴다. 시작은 `startPageWindow`, 런처 창은 `startLauncher`). 테두리 없는 창이고 머리 줄이 끌기 영역, 머리 줄 오른쪽에 최소화·최대화·닫기 버튼이 있다. 이미 열린 칸을 다시 누르면 새로 만들지 않고 앞으로 가져온다 (최소화돼 있으면 되살린다). 설정 창은 처음 보여 줄 섹션을 주소로 받고, 열려 있을 때는 `page-section` 알림으로 받는다 (모드 찾기의 "CurseForge 키" 버튼). 창은 런처 창 가운데에 열리고 화면 작업 영역 안으로 맞춘다. 부모 창이 없어서 작업 표시줄에 따로 보인다. 알약 칸은 창이 열려 있는 동안 눌린 모습이다 (`page-windows` 알림).
- **최소 권한**: 메인은 페이지 창이 보낸 요청 가운데 `PAGE_CHANNELS[페이지]` 와 창 버튼(`WINDOW_CHANNELS`)만 받고, 나머지는 `FORBIDDEN` 으로 거절한다 (`handle()`). 런처 창은 전부 받는다. 그래서 페이지 창은 로그인·플레이·모드·스킨·프로필·업데이트 설치·다른 창 열기(`page:open`)를 보낼 수 없다. 알림도 `PAGE_EVENTS` 에 있는 것만 페이지 창에 보낸다 (런처 창은 전부 받는다). `page-windows.test.js` 가 목록의 요청·알림 이름이 `main.js` 에 실제로 있는지 확인한다. 스크린샷 끌기(`screenshots:drag`)는 스크린샷 창에서만 받는다.
- **요청을 보낸 창**: `handle()` 이 `AsyncLocalStorage`(`requestWindow`)에 요청을 보낸 창을 넣어 두고, 대화상자(`dialog.*`)와 창 버튼은 `senderWindow()` 에 붙는다 (설정 창에서 여는 파일 대화상자는 설정 창 위에 뜬다).
- **설정 창의 저장**: X·Esc·저장 버튼은 저장한 뒤 닫고, 저장하지 못하면 닫지 않는다. X 를 거치지 않은 닫기(Alt+F4, 작업 표시줄, 런처 창을 닫아 함께 닫힐 때)는 `beforeunload` 로 멈추고 먼저 저장해 보며, 저장하지 못하면 "저장하지 않고 설정 창을 닫을까요?" 를 묻는다. 메인에서 설정을 받기 전에는 컨트롤을 잠근다. 저장하면 `settings-saved` 알림으로 런처 창(플레이 방식·계정 줄, 게임 폴더가 바뀌면 모드 목록, CurseForge 키)과 스크린샷 창(게임 폴더)이 따라 바뀐다. 런처 창은 다시 활성화될 때도 상태를 새로 받는다.
- **저장하지 않은 설정 창이 있을 때**: `unsaved-settings.js` 는 설정 창에서 온 `settings:dirty` 만 받는다. 그동안 자동 업데이트는 기다리고, 플레이(`game:play`)와 "재시작해서 설치"(`update:install`)는 거절하고 설정 창을 앞으로 가져온다 (한 창이던 1.9.0 에서는 설정 페이지가 홈을 덮고 있어서 저장하지 않은 채 플레이를 누를 수 없었다). 설정 창이 닫히면 지운다.
- **닫기**: 런처 창을 닫으면 열린 페이지 창을 모두 닫는다 (설정 창은 저장하고 닫힌다). 설정 창이 저장하지 못해 남기로 하면 런처 창 없이 설정 창만 남고, 런처를 다시 실행하면 그 창을 보여 준다. 플레이 후 런처 닫기(`app.quit()`)는 플레이를 누른 뒤 그 몇 초(바로 실행 8초, 공식 런처 1.5초) 사이에 설정 창에 저장하지 않은 변경 사항이 생기면 설정 창의 `beforeunload` 에 막힐 수 있다. 설정 창은 저장하고 닫히지만, 창이 닫히는 차례에 따라 런처 창이 남을 수 있다 (확인하지 않음. 플레이는 저장하지 않은 설정 창이 있으면 거절되므로 드문 경우다).
- E2E: `openPage(name, open)` 가 `app.waitForEvent('window')` 로 새 창을 받아 그 창에서 검사한다 (`ui` 가 지금 다루는 창). 패치노트 창에서 금지된 요청이 `FORBIDDEN` 으로 거절되는지, 칸을 다시 누르면 창이 늘지 않는지, 설정 창을 밖에서 닫을 때 저장·물음, 저장하지 않은 설정 창이 있을 때 플레이 거절, 런처 창을 닫을 때 설정 창의 변경 사항이 저장되는지 본다.
- **확인하지 못한 것**: 실제 Windows 에서 창 여러 개 (작업 표시줄 아이콘, 머리 줄 끌기와 두 번 눌러 최대화, 창 가장자리로 크기 바꾸기, 여러 모니터와 125~150% 배율), 설정 창을 열어 둔 채 NSIS 업데이트 설치.

### 1.9.1 의 런처: 공식 런처에 등록한 스킨 가져오기

- 사용자 요청: 공식 Minecraft 런처에 등록해 둔 스킨도 자동으로 가져오기. 제안한 방식(공식 런처 파일은 읽기만, 스킨 탭을 열 때마다, 이름·슬림/클래식 유지, 같은 그림은 건너뛰기, Cafeteria 에서 지운 스킨은 다시 가져오지 않기, 60개까지, 망토는 무시)으로 하기로 했다.
- `skins.js` 의 `importOfficial()` 이 `getSkins()` 때마다(스킨 탭을 열 때) 공식 런처 폴더(`paths.minecraftDir()`)의 `launcher_custom_skins.json` 을 읽는다. 쓰는 항목: `customSkins.<키>.name`, `skinImage`(data:image/png;base64), `slim`, `created`. 파일은 읽기만 한다.
- 한도: 파일 32MiB, 항목 200개, 그림 문자열 1.5MiB, 키 200자. 그림은 `checkSkinFile`(64x64·64x32 PNG)을 거친다. 이름은 `cleanName`(32자, 비면 "스킨"). 망토(`capeId`)는 가져오지 않는다.
- 처리한 키(가져온 것과 같은 그림이라 건너뛴 것)는 `library.json` 의 `officialHandled` 에 남겨 다음에는 보지 않는다. 그래서 Cafeteria 에서 지운 스킨은 다시 들어오지 않는다. 보관함에 넣지 못하면 그 키를 지워 다음에 다시 시도한다. 보관함이 60개면 멈춘다.
- 가져온 스킨의 등록 시각(`addedAt`)은 공식 런처의 `created` 이다 (읽을 수 없으면 지금). 오래된 것부터 가져오고, 보관함에서는 Cafeteria 에서 최근에 더한 스킨보다 뒤에 선다.
- 어떤 문제가 있어도 던지지 않고 그 항목이나 가져오기 전체를 건너뛴다. 로그에 경로나 파일 내용을 남기지 않는다. 가져오면 화면이 "공식 Minecraft 런처에 등록한 스킨 N개를 가져왔습니다." 를 알린다.
- 단위 테스트 `skins.test.js`(가짜 파일), E2E(테스트가 만든 `launcher_custom_skins.json`: 새 스킨 하나와 이미 있는 그림 하나 → 하나만 가져오고, 공식 파일은 그대로, 지운 뒤 다시 열어도 들어오지 않음).
- **확인하지 못한 것**: 실제 공식 런처가 만든 파일로 가져오기. 공식 런처가 파일 형식을 바꾸면 조용히 아무것도 가져오지 않는다.

### 1.9.0 의 런처 화면 개편 (스킨 탭, 패치노트, 설정 페이지)

- **구성**: 사이드바 홈·내 모드·모드 찾기·스킨. 사이드바 아래는 업데이트 안내 → 계정 줄(바로 실행 방식이거나 로그인했을 때만) → Minecraft·런처 버전 → 둥근 세 칸 버튼(카메라 = 스크린샷 페이지, 두루마리 = 패치노트 페이지, 톱니바퀴 = 설정 페이지. 이름은 마우스를 올리면 나온다). 스크린샷·패치노트·설정은 내용 영역을 덮는 페이지이고 X 와 Esc 로 닫는다. 홈은 "포함된 PvP 기능" 대신 가장 최근 패치노트를 보여 준다.
- **페이지로 만들고 별도 창을 쓰지 않았다.** 스크린샷·패치노트·설정은 한 창 안에서 내용 영역을 덮는 페이지로 열고 X·Esc 로 닫는다 (창을 새로 띄우지 않는다). **1.9.1 에서 사용자 요청으로 따로 뜨는 창으로 바꿨다** (위 "1.9.1 의 런처: 따로 뜨는 창"). 이 항목의 "다른 곳으로 가기"·"런처 창 닫기" 이야기는 1.9.0 의 것이다.
- **설정은 초안 모델이다.** 설정 페이지의 값은 초안이고 **저장** / **되돌리기** / **기본값** 으로 다룬다. X·Esc·다른 곳으로 가기는 저장으로 친다. 저장이 실패하면 페이지가 닫히지 않고 남는다. 런처 창 닫기(제목 줄 X, Alt+F4, 작업 표시줄의 `beforeunload`)와 "재시작해서 설치"도 먼저 저장하고, 실패하면 저장하지 않고 닫을지 묻는다. 저장하지 않은 값이 있는 동안 자동 업데이트는 스스로 다시 시작하지 않는다 (`unsaved-settings.js`). 메인은 저장된 값으로 일하므로, 게임 폴더·실행 방식을 바꾸고 저장하기 전에는 그 값으로 바로 일하는 버튼(게임 폴더·로그 폴더 열기, 설정 가져오기, Cafeteria 설정 공유, 설치 복구)을 막는다 (`data-needs-saved`, 최종 리뷰에서 찾은 것). 주의: 화면의 `beforeunload` 는 모든 페이지 내림을 창 닫기로 본다 (지금은 화면에 페이지 이동·다시 읽기 길이 없다). 링크 이동이나 다시 읽기를 더하면 이것도 함께 고친다. Windows 종료·로그오프 때는 `beforeunload` 가 돌지 않아 저장하지 않은 설정은 저장되지 않는다 (알려진 한계). 바뀐 항목만 저장하고, 저장하는 동안에는 입력을 잠근다. Java 실행 파일·공식 런처 위치·게임 폴더 고르기는 경로만 돌려주고(`settings:choose*`가 바로 저장하지 않는다) 저장은 설정 페이지가 한다. `settings:defaults` 는 기본값을 주고(게임 폴더와 CurseForge 키는 그대로), 예전의 `settings:reset` 은 없앴다. `SettingsStore` 는 임시 파일에 써서 이름을 바꾸고, 쓰기를 차례대로 처리한다.
- **스킨 탭**: 보관함은 최신순 격자(최대 60개)이고 "사용"·"지우기"·"새 스킨 추가"가 있다. 미리보기는 **CSS 3D(`skin-viewer.js`)** 로 만들고 끌어서 회전한다. 클래식·슬림, 망토를 고르고 "적용". WebGL·skinview3d 는 쓰지 않았고 새 npm 의존성도 없다.
- **스킨 서비스(`skins.js`) 규칙**: Mojang Minecraft Services 호출(프로필, 스킨, 망토)은 메인 프로세스에서만 하고 액세스 토큰은 밖으로 나가지 않는다. 텍스처는 `TEXTURE_HOSTS`(textures.minecraft.net)에서 https 로만, 크기 한도와 PNG 검사를 거쳐 받고 화면에는 data: 주소로 넘긴다. 게임 폴더에는 쓰지 않는다 (보관함은 userData `skins/`). 오류 메시지·`details` 에 토큰이나 경로를 넣지 않는다. 고른 스킨 파일의 경로는 메인 프로세스만 기억한다. 다른 스킨으로 바꾸기 전에 지금 쓰는 직접 올린 스킨을 "이전 스킨"으로 자동 보관한다. 바꾸는 일은 한 번에 하나씩 차례대로 처리한다 (CLAUDE.md 의 스킨 보안 규칙).
- **패치노트**: `patch-notes.json`(새 버전이 맨 앞)을 `patch-notes.js` 가 읽어 화면에 준다. 새 버전을 낼 때 맨 위에 항목을 더하지 않으면 `patch-notes.test.js` 가 실패한다.
- 확인한 것은 가짜 Mojang 응답 단위 테스트와 Linux E2E 뿐이다 (3번 표). **실제 계정 스킨 적용과 Windows 화면은 미검증.**

### 1.7.1 다음의 런처: 스크린샷 탭, 프로필 끌어다 놓기, "모든 파일" 필터

- 사용자 요청: 런처에 스크린샷 탭(보기, 폴더 열기, 끌어서 다른 곳에 옮기기), 프로필 가져오기 창에서 받은 프로필이 안 보이는 사람이 있으니 끌어다 놓아도 되게 하고 파일 종류를 "전체"로 고를 수 있게.
- **스크린샷**: 화면은 스크린샷을 **파일 이름으로만** 가리킨다. 메인 프로세스가 `screenshots.js` 의 `resolveScreenshot` 으로 이름을 검사한다: 문자열, 255자 이하, `/` `\` `:` 와 제어 문자 없음, 확장자 png·jpg·jpeg, 풀린 경로가 screenshots 폴더 바로 안, `lstat` 으로 보통 파일(폴더·심볼릭 링크 거절). 목록(`screenshots:list`)은 24장씩 썸네일을 data: 주소(JPEG)로 보낸다. Windows·macOS 는 `nativeImage.createThumbnailFromPath`, 다른 OS 는 `createFromPath().resize()`. 크게 보기(`screenshots:view`)는 원본을 data: 주소로 보낸다 (64MB 넘으면 거절).
- **창 밖으로 끌기**: 썸네일의 `dragstart` 에서 브라우저 끌기를 막고 `ipcRenderer.send('screenshots:drag', 이름)` → 메인이 `event.sender.startDrag({ file, icon })`. `startDrag` 는 끌기가 시작된 그때 불러야 해서 `handle`(invoke)이 아니라 `ipcMain.on` 으로 받고, 이름 검사도 동기(`lstatSync`)다. 보낸 쪽이 런처 창인지는 `handle` 과 같게 본다. 파일은 복사로 옮겨진다(받는 프로그램이 정한다).
- **프로필 끌어다 놓기**: "내 모드"에 놓은 파일 가운데 이름이 `.cafeteria-profile` 로 끝나는 것은 모드로 넣지 않고 가져오기로 보낸다 (한 번에 하나, 나머지 jar 는 예전처럼 모드로 추가). 보안 규칙(고른 파일의 경로와 지문은 메인 프로세스만 기억, 화면에서 받지 않음) 때문에 **경로가 아니라 내용을 보낸다**: 화면이 200MB(`LIMITS.fileBytes`) 이하인지 본 뒤 `File.arrayBuffer()` → `profile:chooseData` → `profile-flow.js` 의 `chooseData` 가 Uint8Array 만 받고 한도를 다시 보고 OS 임시 폴더(`cafeteria-profile-<임의>`)에 써서 대화상자로 고른 파일과 똑같이 다룬다 (같은 `inspectProfile`, 요약 → 적용, 적용 때 다시 읽기·지문 비교, 게임 켜짐 확인, 되돌리기). 임시 폴더는 적용이 끝나거나(성공·실패), 그만두거나, 다시 고를 때 지운다. 런처가 요약을 보는 중에 강제로 꺼지면 OS 임시 폴더에 남는다.
- **"모든 파일 (*.*)"**: 프로필 가져오기와 Cafeteria 설정 가져오기의 파일 고르기 창에 두 번째 필터로 넣었다 (각 형식이 먼저). 받으면서 확장자가 바뀐 파일도 고를 수 있다. 어떤 파일을 골라도 내용 검사는 그대로다.
- Cafeteria 설정 파일(`.cafeteria-settings`)의 끌어다 놓기는 하지 않았다. 설정 가져오기 버튼이 "설정" 화면에 있어서 놓을 곳을 새로 만들어야 하고, 지금 흐름(`importFlow`)은 경로를 받는다.
- 확인한 것: 단위 테스트(`screenshots.test.js`, `profile-flow.test.js` 의 끌어다 놓은 프로필), Windows 에서 `nativeImage` 썸네일 함수가 도는지. E2E 에 스크린샷 탭(빈 안내문, 최신순 썸네일, 크게 보기, 잘못된 이름 거절), 프로필 끌어다 놓기, 대화상자의 필터 이름을 더했다 (CI 에서만 돈다). **창 밖으로 끌어 놓기(`startDrag`)는 자동 테스트로 확인할 수 없어서 실제 Windows 에서 탐색기·디스코드로 끌어 봐야 한다.**

### 2.0.0 의 런처: 프로필

설계는 `docs/superpowers/specs/2026-12-07-profiles-multiversion-design.md`(프로필)와 `2026-12-07-optifine-loader-design.md`(옵티파인)이고, 저장소에는 올리지 않았다. 사용자 요청: "루나클처럼 버전 선택, 버전마다 모드·프로필 다르게, 페브릭 뺐다 꼈다, 스크린샷 폴더는 열면 프로필 폴더를 고르고 뒤로가기는 홈, FastPack 도 프로필마다 다른 팩, 클라이언트 설정은 프로필에서 가져오기 (1.21.4 는 건들지 마). 옵티파인도 추가". 모드 코드는 이 프로필 작업으로는 바뀌지 않았다 (모드는 게임 폴더 기준으로 파일을 두므로 폴더만 나누면 스크린샷·FastPack·설정이 저절로 나뉜다).

- **구조**: 프로필 하나 = 게임 폴더 하나 (`--gameDir`). `%APPDATA%\.cafeteria\profiles\<버전>-<로더>[-n]\` (영문·숫자·`.`·`-` 만, 겹치면 `-2`). 라이브러리·에셋·Java·버전 파일은 프로필끼리 같이 쓴다. 원본은 폴더 안의 `cafeteria-profile.json` (id `p-…`, 이름 1~32자, `minecraft`, `loader`, `javaPath`, 시각)이고, `profiles/profiles.json` 은 고른 프로필·순서·`profiles/` 밖의 프로필(`external`)·옮기기 상태만 가진다. 둘 다 임시 파일에 쓰고 이름을 바꾼다. 목록 파일이 깨지거나 없어지면 `profiles/*/cafeteria-profile.json` 으로 다시 만들고(깨진 파일은 `.broken`), 정보 파일이 깨지면 폴더 이름에서 버전과 로더를 읽어 다시 만든다. 최대 20개, 마지막 하나는 지울 수 없다. 화면은 프로필을 id 로만 가리키고 경로는 메인만 안다.
- **버전은 만든 뒤에 바꿀 수 없다** (다른 버전의 모드·월드가 섞이지 않게). 로더는 언제든 바꾼다 (`fabric` · `vanilla` · `optifine`. 포지는 1.8.9 작업 때 더하고, 1.12.2 의 로더는 사용자가 나중에 정한다, 4번 17).
- **버전 표** (`constants.js` 의 `VERSIONS`): 버전마다 `versionJson`(주소와 sha1), `javaRuntime`(1.20.1 = gamma/17, 1.21.4 = delta/21, 26.3 · 26.4 = epsilon/25), `fabricLibraries`(26.3 과 26.4 는 난독화가 없어 intermediary 가 없다), `fabricApi`, `cafeteria`(그 버전에 Cafeteria 모드가 있나. 2.3.0 부터 모두 `true`), `optifine`(1.21.4 = HD U J3, 1.20.1 = HD U I6, 26.3 · 26.4 = `null`). `constants.test.js` 가 모든 버전을 실제 서버와 비교한다. `cafeteria` 가 `true` 인 버전은 런처에 그 버전(`+<버전>`)의 모드 jar 가 있어야 한다 (없으면 설치 오류. 설치 파일에는 버전마다 하나씩 들어 있다. 2.6.0 부터 다섯). `SUPERSEDED_MOD_IDS`(FastPack)는 그 프로필에 Cafeteria 모드가 들어갈 때만 적용해서, Cafeteria 가 없는 버전은 독립 FastPack 을 막지 않는다.
- **처음 켤 때 옮기기** (`profile-migration.js`, 프로필이 하나도 없을 때만): 기본 위치의 `.cafeteria` 에서 `libraries`·`assets`·`runtime`·`versions`·`profiles`(와 옵티파인 파일 폴더)만 빼고 모두 `profiles/1.21.4-fabric/` 로 항목마다 이름을 바꿔 옮긴다 (같은 드라이브 안이라 빠르다). 전체 설정의 `javaPath` 는 그 프로필로 간다. 규칙: ① 설정에 게임 폴더를 따로 정해 두었다면 옮기지 않고 그 폴더를 `external` 프로필로 쓴다 (그 안에 `cafeteria-profile.json` 만 둔다). 그 폴더를 열 수 없으면(드라이브가 빠짐, 그 자리에 파일이 있음 등) 그 폴더는 건드리지 않고 기본 위치에 빈 `1.21.4 Fabric` 을 만들고(옛 `javaPath` 는 그대로 가져온다), 그 폴더를 `profiles.json` 의 옮기기 상태(`migration.unreachable`, 메인만 읽고 화면에는 보내지 않는다)에 적어 둔다. 다음 실행부터 실행마다 한 번 그 폴더를 읽어 보고 (3초 안에 답이 없으면 읽을 수 없는 것으로 본다. 늦게 온 답은 버린다), 읽을 수 있고 그 폴더의 게임이 꺼져 있으면 `1.21.4 Fabric (예전 폴더)` 라는 `external` 프로필로 더하고 그 값을 지운다. 두 번 모두 경로 없이 알린다. 읽을 수 있는데 더하지 못하면(프로필 20개, 같은 이름의 프로필, 폴더에 쓸 수 없음) 처음 한 번만 경로 없이 알리고 알렸음을 옮기기 상태(`migration.notAdoptedShown`)에 적어 두며, 그 뒤로는 알리지 않고 실행마다 다시 해 본다 (원인이 없어지면 더한다) ② 게임이 켜져 있으면(표지 파일이 20초 안) 이번에는 옮기지 않고 옛 폴더를 `external` 로 두며 `migration.state = pending`, 다음에 켤 때 다시 한다 ③ 옮기기 전에 할 일을 `profiles/.migration.json` 에 적고 옮긴 것을 적어 가며 하고, 하나라도 실패하면 옮긴 것을 되돌리고 옛 폴더를 그대로 쓴다. 런처가 도중에 꺼져도 다음 실행이 그 파일을 보고 이어서 하거나 되돌린다 ④ **내용을 바꾸는 파일은 `config/fastpack-lastpack.properties` 의 `pack.<n>.path` 값 하나뿐이다** (모드가 `<게임 폴더>/downloads` 밖의 경로를 버리므로, 옛 `downloads` 로 시작하는 경로를 새 폴더로 고친다. Java Properties 형식과 다른 줄은 건드리지 않는다). 테스트는 옮기기 전후의 모든 파일 해시가 같음을 본다 (그 파일만 예외). 데이터 폴더 밖의 예외가 하나 있다: 다 옮긴 뒤 공식 런처의 `launcher_profiles*.json` 에 있는 `cafeteria-client` 항목이 옛 폴더를 가리키면 그 항목의 `gameDir` 만 새 폴더로 고친다 (`installer.repointProfile`. 1.x 가 공식 런처 방식으로 넣어 둔 항목을 공식 런처에서 바로 열면 거의 빈 옛 폴더로 게임이 켜져 데이터가 갈라지기 때문이다. 항목이 없거나 다른 곳을 가리키면 그대로 두고 새로 넣지 않으며, 쓰지 못하면 경로 없이 로그만 남긴다). 새로 설치한 사람은 빈 `1.21.4 Fabric` 프로필을 만든다.
- **실행** (`play-direct.js`, `game-launch.js`): 고른 프로필의 버전 표로 게임 파일을 준비하고, Fabric 이면 Fabric 구성과 `mods/` 의 Fabric API·(있으면) Cafeteria jar, 바닐라면 버전 정보의 `mainClass` 와 인수만, 옵티파인이면 `net.minecraft.launchwrapper.Launch` + `--tweakClass optifine.OptiFineTweaker` 로 띄운다. `--version` 은 Fabric = `fabric-loader-0.20.1-<버전>`, 바닐라 = `<버전>`, 옵티파인 = `<버전>-OptiFine_<판>`. 공식 런처 방식은 `cafeteria-client` 항목 하나를 플레이할 때마다 고른 프로필로 다시 쓴다.
- **로더를 바꿀 때 조작키 지키기** (`options-file.js`): 바닐라(와 옵티파인)는 `options.txt` 를 저장할 때 자기가 모르는 줄(모드 조작키)을 지운다. 그래서 바닐라·옵티파인으로 켜기 직전에 `options.txt` 의 조작키 줄(`key_` 로 시작하는 줄)을 `cafeteria-options-keep.txt` 로 보관(이미 있으면 새로 만들지 않는다. 바닐라가 지운 뒤의 파일로 덮어쓰지 않게)하고, Fabric 으로 켜기 전에 지금 `options.txt` 에 **없는 키의 줄만** 되살려 끝에 더한 뒤 보관본을 지운다. 두 파일에 다 있으면 지금 값이 이긴다. **한계: 런처 밖에서 그 폴더를 바닐라로 켜면 보관이 안 되어 모드 조작키가 기본값으로 돌아간다. 옵티파인 자신의 키(`key_of.*`)도 로더를 바꾸면 기본값으로 돌아갈 수 있다.**
- **옵티파인** (`optifine.js`): 재배포가 금지라 **런처는 받지 않는다.** 프로필 편집의 [옵티파인 받는 곳 열기](`EXTERNAL_HOSTS` 에 `optifine.net`)와 [받은 파일 고르기](메인이 파일 대화상자를 열고 크기·sha1 을 표와 맞춘 뒤 런처 데이터 폴더의 `optifine/` 에 복사. 표에 없으면 `OPTIFINE_UNKNOWN_FILE`)로 사용자가 파일을 준다. 설치는 그 버전의 Mojang Java 로 `optifine.Patcher` 를 돌려 결과 jar 를 임시 파일에 만들고 **내용 지문**(항목 이름·CRC32·크기로 만든 sha1. 결과 jar 자체의 sha1 은 매번 다르다)이 표와 같을 때만 제자리로 옮긴다. `launchwrapper-of-2.3.jar` 는 옵티파인 jar 에서 꺼내 sha1 확인. 옵티파인 프로필은 모드 작업을 거절(`OPTIFINE_PROFILE`)하고 파일이 없으면 플레이를 거절(`OPTIFINE_MISSING`). 26.3 과 26.4 는 `optifine: null` 이라 프로필은 만들 수 있지만(카드에 "정식판 대기 중") 플레이·설치 복구는 `OPTIFINE_UNSUPPORTED` 로 거절한다 (2.2.1). **옵티파인 jar 를 저장소·캐시·CI 아티팩트·설치 파일에 넣지 않는다.**
- **클라이언트 설정 가져오기** (`profile-settings-import.js`): 받는 쪽 프로필에서 원본 프로필을 골라 Cafeteria 설정(`config/cafeteria.json` 통째), 조작키(`options.txt` 의 `key_` 줄), 게임 설정(`options.txt` 의 나머지. 단 `resourcePacks`·`incompatibleResourcePacks` 는 받는 쪽 값을 둔다), 서버 목록(`servers.dat`, 기본 끔)을 고른 만큼 복사한다. **절대 복사하지 않는 것**: FastPack 기록, 서버 팩 순서, `downloads/`, 모드, 월드, 스크린샷, 리소스팩. `options.txt` 는 받는 쪽 줄 순서를 두고 고른 묶음의 줄만 바꾼다 (2.2.0 까지는 `version` 을 두 파일 중 작은 값으로 적었다. 2.2.1 부터는 받는 게임의 데이터 버전을 적고 가져오는 줄을 그 형식으로 고친다: 아래 "2.2.1 의 런처: 다른 버전끼리 설정 합치기"). 바꾸기 전에 백업(2.2.1 부터 `.bak` 대신 `settings-backups.js`: `.cafeteria-backups/<id>/`, 프로필마다 5개, 가져오기 한 번에 하나, 프로필 카드의 [설정 되돌리기] = IPC `profiles:listBackups`·`profiles:restoreBackup`, id `legacy` 는 2.2.0 의 `.bak`), 받는 쪽 게임이 켜져 있으면 거절. 가져오기 창은 `보내는 → 받는` 줄과 [방향 바꾸기]를 두고, 받는 쪽이 `isFresh` 가 아니면 보내는 쪽을 미리 고르지 않는다 (2.2.1. 한 사용자가 설정이 든 프로필 카드에서 눌렀다가 반대로 덮어쓴 일에서). **런처가 스스로 어떤 프로필의 설정을 바꾸는 일은 없다** (새 프로필은 기본값으로 시작, 사용자가 누를 때만).
- **스크린샷 창**: 홈(프로필 폴더 목록: 최근 사진, 이름, `버전 · 로더`, 장 수) → 프로필 → 사진. 폴더를 읽을 수 없는 프로필(`profiles/` 밖의 폴더가 연결돼 있지 않음, `screenshots` 자리에 파일이 있는 등. `unavailable`·`unreadable`)의 칸은 흐리게, 장 수 대신 "폴더를 읽을 수 없음" 으로 그리고 누를 수 없다. `screenshots:folders` 가 홈 목록을 주고, 나머지 요청은 `profileId` 를 받는다 (없는 id 는 `NO_PROFILE`). 프로필이 만들어지거나 지워지면 메인이 `profiles-changed` 를 보낸다 (`PAGE_CHANNELS`·`PAGE_EVENTS` 에 넣었다).
- **다른 기능과의 관계**: 모드 묶음은 고른 프로필에 적용하고 버전이 다르면 거절, 바닐라·옵티파인이면 거절. Cafeteria 설정 내보내기·가져오기는 고른 프로필의 `config/cafeteria.json` 을 쓰고 Cafeteria 가 없는 프로필이면 막는다. 설정 창에서 게임 폴더와 Java 경로를 뺐다 (프로필마다). 스킨은 계정에 묶여 있어 그대로다.
- **알려진 한계**:
  1. **`external` 프로필은 `profiles/profiles.json` 을 잃으면 목록에서 빠진다.** 폴더는 그대로 있다. `profiles/` 아래의 프로필은 폴더마다 정보 파일이 있어 되살아난다.
  2. **바닐라·옵티파인과 Cafeteria 가 없는 버전(2.3.0 부터는 없다. 모든 버전에 Cafeteria 가 있다)은 표지 파일이 없어서**, "게임이 켜져 있나"는 런처가 직접 띄운 게임만 알 수 있다 (런처를 껐다 켠 뒤나 런처 밖에서 켠 게임은 "꺼짐"으로 보인다). 가져오기·지우기가 켜진 게임에 대해 거절되지 않을 수 있다.
  3. **런처 밖에서 그 폴더를 바닐라로 켜면** 조작키 보관이 안 되어 모드 조작키가 기본값으로 돌아간다 (위).
  4. **사용자 지정 게임 폴더를 쓰던 사람**의 첫 프로필은 그 폴더를 그대로 쓰지만, 새로 만드는 프로필은 **기본 위치**(`%APPDATA%\.cafeteria\profiles`)에 생긴다. 폴더 위치를 고르는 기능은 아직 없다.
  5. 로더를 바꾸면 옵티파인 자신의 키가 기본값으로 돌아갈 수 있다 (위).
  6. 모드가 더한 블록·아이템이 든 싱글 월드를 바닐라로 열면 그것이 사라질 수 있다 (편집 창에 경고만 한다).
  7. **처음 켤 때 열 수 없던 설정의 게임 폴더**(위 ①)는 다시 연결될 때까지 런처를 켤 때마다 한 번 열어 본다. 창을 띄우기 전에 보지만 3초 안에 답이 없으면(연결이 끊긴 네트워크 폴더 등) 읽을 수 없는 것으로 보고 넘어가므로, 그 때문에 런처 창이 3초 넘게 늦게 뜨지는 않는다 (`RECONNECT_WAIT_MS`. 그 읽기는 OS 가 포기할 때까지 남아 있다가 답이 버려진다). 이 한도는 답하지 않는 폴더에만 걸린다: 빨리 답한 뒤의 실행 확인(`isLegacyRunning`)과 더하기(`store.adopt`)에는 한도가 없어서 느리게 답하는 폴더는 창을 더 늦출 수 있고, 2.0.0 을 처음 켤 때 그 폴더를 더해 보는 첫 시도에도 한도가 없어 연결이 끊긴 네트워크 폴더면 그 한 번은 OS 가 포기할 때까지 기다린다. 2.0.0 에는 그 폴더를 잊게 하는 버튼이 없다 (설정 창에서 게임 폴더를 뺐다). 이미 더한 `external` 프로필의 폴더는 시작할 때 기다리는 한도 없이 읽는다 (`ProfileStore.load`): 그런 프로필이 연결이 끊긴 네트워크 폴더에 있으면 그만큼 창이 늦게 뜬다.
- **실행 확인용 Windows CI** (`.github/workflows/launcher.yml` 의 `launch-smoke`, `launcher/test/smoke/launch-smoke.js`): 버전 셋 × Fabric·바닐라 여섯 칸과 1.20.1·1.21.4 옵티파인 두 칸, 모두 8칸을 Windows 러너에서 런처의 메인 모듈로 실제로 띄운다 (로그인 없이 오프라인 이름, Mesa 소프트웨어 GL, 데이터·게임 폴더 경로에 띄어쓰기와 `é`). 한글 경로는 영어 Windows 러너의 코드 페이지로 Java 인수를 바꿀 수 없어서 확인하지 못한다. 받은 게임 파일은 버전마다 한 벌(Fabric 칸이 저장, 바닐라·옵티파인 칸은 읽기만)만 캐시하고 키는 `versionJson`·`javaRuntime`·`fabricLibraries` 의 해시다 (**Fabric API 는 넣지 않는다**: 저장하지 않는 프로필 폴더로 받으므로, Fabric API 만 올려도 버전마다 새 캐시 약 1.7 GB 가 생기면 저장소의 10 GB 한도를 넘긴다). 옵티파인 칸은 그 안에서 optifine.net 의 미러 페이지(`adloadx`)를 거쳐 받고 sha1 을 확인하며, 아무 데도 올리지 않는다.

### 2.0.0 의 모드: 핫바 빠른 변경 (`hotbar_cycle`)과 겉날개 스왑 (`elytra_swap`)

- **핫바 빠른 변경**: 기본 꺼짐. 키(기본 왼쪽 Alt)를 누른 채 휠을 돌리면 핫바가 바로 위·아래 인벤토리 줄과 바뀐다 (미끄러지는 움직임, 줄 표시). 키는 모듈 세부 설정의 키 버튼.
- **겉날개 스왑**: 기본 켜짐이지만 **기본 키가 없다** (모듈 설정의 키 버튼이나 조작 설정에서 정한다). 한 번 누르면 입은 흉갑과 인벤토리에서 가장 쓸 만한 겉날개를 바꾼다. 귀속 저주가 걸린 것, 내구도가 1 남아 날 수 없는 겉날개(`nextDamageWillBreak`, 바닐라가 활공을 허락하지 않는다), 쌓인 아이템은 건너뛰고, 되돌릴 때는 방금 벗은 흉갑을 입는다. 핫바 빠른 변경이 묶음을 보낸 지 10틱(0.5 초)이 안 됐거나 되돌림을 맞추는 중(`HotbarCycleModule.unsettled`)이면 누름을 버리지 않고 남겨 두었다가 그것이 끝난 첫 틱에 처리한다 (`HOTBAR_WAIT_TICKS`. 그때 바꿔 입을 수 없으면 다른 누름처럼 버린다). 묶음의 나이는 확인할 클릭(`pending`)이 남아 있는 동안만 세므로, 되돌림을 맞추어 `pending` 이 비면 10틱 전이라도 그 틱에 처리한다 (되돌림을 늦게 잘못 알아본 경우에는 그 배치로 계산한다. 핫바 빠른 변경의 한계와 같다). 기다리는 동안 더 누른 것도 모두 남겨 두었다가 한 틱에 처리하므로, 두 번 누르면 바꿔 입었다가 되돌린다 (`testElytraSwapDoublePress` 와 같은 규칙. 기다리는 동안 알려 주는 표시는 2.0.1 후보). 겉날개 스왑은 클라이언트가 예상한 배치로 클릭을 계산하므로, 서버가 그 묶음을 되돌리면 클릭이 다른 아이템에 닿아 귀속 저주가 걸린 흉갑을 입힐 수도 있기 때문이다. **한계**: 왕복이 0.5 초보다 느린 서버에서는 막지 못한다. 검사: `testElytraSwapWaitsForHotbarCycle`.
- **둘 다 인벤토리 화면을 열지 않고 칸을 클릭**한다. 부정행위 방지가 엄격한 서버는 거절하거나 의심할 수 있다. 클릭 하나가 거절돼도 모든 아이템은 어느 칸에든 남는다 (사라지지 않는다).
- **핫바 빠른 변경의 되돌림 감지**: 서버가 자기 클릭을 되돌리면 알아채고 줄을 다시 맞춘다. 되돌린 것 같은 배치(앞부분만 받은 것 같은 배치)가 `SETTLE_TICKS`(3틱) 동안, 그리고 처음 본 뒤(무엇이 바뀌면 다시 본 뒤) `SETTLE_MILLIS`(150 ms)가 지나도록 그대로여야 고치므로 보통 처음 본 뒤 3~4틱째(t3·t4)에 고친다. 그동안 휠로 옮긴 다음 변경은 붙잡아 두고, 그사이 화면이 열리는 등 바꿀 수 없게 되면 붙잡아 둔 변경은 취소한다. **잡지 못하는 것**: 앞선 묶음은 되돌리고 뒤의 묶음은 남긴 경우 / 되돌림이 마지막 묶음에서 2 초(`CHECK_TICKS`, 40틱) 뒤에 오는 경우 / 확인할 클릭이 `MAX_PENDING`(클릭 144 번, 꽉 찬 묶음 여덟 개. 묶음은 9·18 클릭이라 변경 8~16 번)을 넘어 오래된 묶음을 받아들인 것으로 친 경우 / 확인하는 동안 같은 칸을 다른 일이 바꾼 경우 / 인벤토리를 다시 보내지 않고 클릭을 버리는 서버. **잘못 고칠 수 있는 것**: 서버가 받아들인 클릭의 결과 가운데 뒷부분이 150 ms 와 3틱 넘게 늦게 오면 그 사이의 앞부분을 되돌림으로 보고 고친다 (RTT 가 큰 연결의 TCP 재전송, 서버가 클릭을 처리하다 멈춤). 또 150 ms 는 그 사이에 패킷 처리가 있음을 꼭 보장하지는 않는다: 한 프레임이 돌 틱 수는 틱을 돌기 전에 정해지므로, 150~200 ms 넘게 멈춘 뒤 몰아서 도는 틱(4번 이상) 도중에 다시 멈춰 150 ms 가 지나면 같은 프레임의 t3 에서 고칠 수 있다 (두 번 연달아 멈춰야 한다). 검사: `testHotbarCycleTransientPrefix` 6) 이 한 프레임에 몰아서 도는 틱 네 번(한 `runOnClient` 안에서 `tick` 네 번)으로는 150 ms 전에 고치지 않음을 고정한다. **복구**: 서버에 다시 들어가거나 죽었다 살아나거나 차원을 옮기면 그때 배치가 기준 줄이 되고, 어긋난 아이템은 손으로 정리한다.
- **왼쪽 Alt 겹침**: 프리룩과 핫바 빠른 변경의 기본 키가 같다. 프리룩이 "누르는 동안"(기본)이면 핫바를 돌리는 동안 카메라가 돈다. 둘 중 하나를 다른 키로 바꾸라고 안내한다. 핫바 빠른 변경이 켜져 있고 두 키가 같을 때만, "토글" 프리룩은 누를 때가 아니라 뗄 때 바뀌고, 누르는 동안 휠로 핫바를 바꿨거나 화면이 열렸거나 창이 비활성이 되었으면(Alt+Tab) 바뀌지 않는다 (`FreelookModule.tick`). 그 밖에는 예전처럼 누를 때 바뀐다. 조작 설정은 두 모듈이 **모두 켜져 있을 때만** 겹친 키를 빨갛게 표시한다 (`KeyBindsListKeyEntryMixin`, `require = 0`).
- 믹스인은 부가 기능이라 `require = 0`.

### 2.1.0 의 모드: 26.3 판 (`mod-26.3/`)

- **구조**: `mod-26.3/` 는 `mod/` 를 그대로 복사한 별도 Gradle 빌드다 (복사 커밋 `0c3d8ae`, 기준 `mod/` 는 `b89198b`). Java 25, Loom 1.19.7(리맵 없는 판. 플러그인 id `net.fabricmc.fabric-loom`, `mappings` 줄 없음, `modImplementation` 대신 `implementation`, `remapJar` 대신 `jar`), Fabric API `0.168.0+26.3`, Fabric Loader 0.20.1. 모드 id, 설정 id, 번역 키, 기본값, FastPack 기록 파일 형식은 `mod/` 와 같다. jar 이름은 `cafeteria-client-<버전>+26.3.jar`. 공통 코드는 1.20.1 모드 다음에 합친다고 정했고 (사용자 결정 2026-12-11, 4번 17), 2026-12-19 에 합쳤다 (5번 "공통 코드 합치기").
- **고침을 두 트리에 옮기던 법** (공통 코드를 합치기 전, 2.4.0 까지. 지금은 5번 "공통 코드 합치기"): `mod/` 를 고치면 같은 고침을 `mod-26.3/` 에도 한다. 복사 이후 `mod/` 에서 바뀐 것은 `git diff b89198b <커밋> -- mod` (또는 `git log --oneline b89198b..<커밋> -- mod`)로 본다. 파일 이름과 클래스는 같게 유지했으므로 같은 경로의 파일에 26.3 의 이름으로 옮기면 된다 (`GuiGraphics` → `GuiGraphicsExtractor` 등). 버전 번호만 바꾼 커밋은 옮기지 않는다. 게임 테스트도 양쪽에 둔다 (`mod-26.3/src/gametest`). 2.0.0 의 핫바 빠른 변경·겉날개 스왑·조작 설정 키 겹침 믹스인도 이렇게 옮겼다.
- **26.3 이 1.21.4 와 다른 곳** (코드를 옮길 때 조용히 틀리기 쉬운 것):
  - **키 값**: `cafeteria.json` 의 매크로 키(`macros[].key`)는 GLFW 코드 그대로다. 26.3 은 SDL 번호를 쓰므로 `util/KeyCodes` 가 읽을 때 GLFW → 26.3, 쓸 때 26.3 → GLFW 로 바꾼다 (그래서 1.21.4 에서 만든 설정을 26.3 프로필로 가져와도, 그 반대도 같은 키다). 26.3 에 없는 키(F25 등)는 키 없음으로 읽고 로그에 한 줄 남긴다. 정하지 않은 -1 은 로그 없이 키 없음이 된다. 숫자패드 `.`(GLFW 330 ↔ SDL 99)와 메뉴 키(GLFW 348 ↔ SDL 101 APPLICATION)는 이름이 달라서 따로 짝을 지어 놓았다. 한계: Windows 의 ISO 자판 전용 키(GLFW 162)는 이름으로만 바꾸므로 안 맞을 수 있다. 바닐라 `options.txt` 에도 같은 틈이 있다.
  - **마우스 버튼 상수**: 26.3 은 SDL 번호(왼쪽 1, 가운데 2, 오른쪽 3, 그다음 4~8)를 쓴다. 숫자 리터럴(0/1/2)은 컴파일이 통과해서 조용히 틀리므로 `InputConstants.MOUSE_BUTTON_*` 를 쓴다. 매크로의 마우스 버튼도 GLFW(0~7) ↔ SDL 로 바꾼다.
  - **글자 색 알파**: 26.3 의 `text()` 는 알파가 0 이면 아무것도 그리지 않는다. 색 리터럴은 8자리 `0xAARRGGBB`, RGB 만 주는 값(`ChatFormatting.getColor()`, `TextColor.getValue()`)은 `ARGB.opaque(...)` 로 감싼다. `testEveryHudElementVisible` 이 글자가 실제로 그려지는지 (배경을 끈 채) 잰다.
  - **공통 코드에서는** (2026-12-19 부터): 위 두 가지를 `InputConstants`·`ARGB` 대신 `compat/Keys.MOUSE_*`·`Click.isLeft()`·`isRight()` 와 `0xFF000000 | rgb` 로 쓴다 (네 판이 함께 쓰는 코드이고 1.20.1 에는 `ARGB` 가 없다. `CLAUDE.md` 의 "26.x 모드의 조용히 틀리기 쉬운 것", 5번 "공통 코드 합치기").
  - **그리기**: `GuiGraphics` 대신 `GuiGraphicsExtractor`, HUD 층은 `HudElementRegistry`. 키·마우스 이벤트를 받는 믹스인은 창을 `window == minecraft.getWindow().handle()` 로 확인한다 (바닐라 26.3 과 같은 검사, Fabric `TestInput` 도 실제 창 핸들을 넘긴다). Ctrl+클릭은 `hasControlDownWithQuirk()` 로 1.21.4 와 같게 (macOS 의 Cmd).
  - **채팅 지연 대기열**: 26.3 에는 `chatListener().clearQueue()` 가 없어서 `GuiMixin` 은 `flushQueue()` 를 부른다. 효과: 채팅 지연이 0 보다 큰 상태에서 서버를 바꾸면, 옛 서버의 지연 채팅이 버려지지 않고 서버 바꿈 구분선 위에 나타난다 (바닐라 26.3 의 `clearMessages` 도 같게 비운다). 1.21.4 처럼 버리려면 `ChatListener.delayedMessageQueue` 접근자를 더해야 한다.
  - **키 겹침 표시**: 26.3 의 모드 키 버튼은 26.3 바닐라 조작 설정의 노란 `[ ]` 표시를 쓰되, 겹침 규칙은 1.21.4 것을 그대로 둔다 — 기본값끼리인 두 키도 겹친 것으로 센다. 두 모듈이 모두 켜져 있을 때 프리룩과 핫바 빠른 변경의 왼쪽 Alt 겹침은 실제로 문제이기 때문이다.
  - **한글 입력(Windows)**: SDL 은 글자 입력을 시작할 때마다, 그리고 창 초점이 돌아올 때 입력기를 다시 붙인다. 그래서 `KoreanChatModule.tick` 이 매 틱 `ImeControl.setDisabled` 로 실제 상태를 맞추고, `TextInputManagerMixin` 이 SDL 이 글자 입력을 시작한 직후 `ImeControl.reapply` 로 원하는 상태를 다시 건다. 한/영 키 처리는 `KeyboardHandlerFirstMixin` 에 있다. 우리 한글 조합기는 26.3 에서도 그대로 쓴다 (26.4 도 같다. 사용자 결정 2026-12-11, 4번 19). 한/영 키는 RAlt 또는 LANG1 으로 온다. **Windows 실제 확인은 못 했다** (4번 19번).
  - **게임 테스트 CI**: `gametest-26.3.yml` 은 Ubuntu 24.04 러너의 Mesa 를 24.04 출시 버전(24.0.5)으로 내린다. 지금 Mesa 로는 Xvfb 가 sRGB 를 지원하는 GLX visual 을 주지 않아 26.3 의 OpenGL 백엔드가 창을 만들지 못한다 (자세한 것은 그 파일의 주석). 그래픽 API 는 강제하지 않고 로그의 `Using graphics backend OpenGL` 만 확인한다. 함께 올리는 모드는 Xaero's Minimap 26.6.2, Sodium 0.9.4 이고, 다른 모드를 올리지 않는 작업은 믹스인 엄격 검사(`-PstrictMixins`)를 켠다.
  - **런처 쪽**: 런처는 프로필의 Minecraft 버전과 같은 `+<버전>` jar 만 `mods/` 에 넣고 다른 버전의 `cafeteria-client` jar 는 지운다 (`installer.findBundledMod`, `ensureMods`). Fabric API 는 26.3 도 런처가 설치하는 `0.168.0+26.3` 으로 고정이다 (이 모드가 쓰는 API 는 0.169.0 과 같아서 올리지 않았다).

### 2.2.0 의 모드: 26.4 판 (`mod-26.4/`)

- **구조**: `mod-26.4/` 는 `mod-26.3/` 을 그대로 복사한 별도 Gradle 빌드다 (복사 기준 `mod-26.3/` 은 `3a5261d`). 26.3 과 같은 Java 25, Loom 1.19.7(리맵 없음), Fabric Loader 0.20.1 이고, Fabric API 는 `0.169.3+26.4`(Modrinth release. `0.169.3+26.4.1` 은 beta 라 쓰지 않는다), `fabric.mod.json` 은 `"minecraft": "~26.4"`, `"java": ">=25"`. 모드 id, 설정 id, 번역 키, 기본값, 키 값 저장 형식(GLFW), FastPack 기록 파일 형식은 26.3 과 같다. jar 이름은 `cafeteria-client-<버전>+26.4.jar`. 공통 코드는 1.20.1 모드 다음에 합친다고 정했고 (사용자 결정 2026-12-11, 4번 17), 2026-12-19 에 합쳤다 (5번 "공통 코드 합치기").
- **고침을 세 트리에 옮기던 법** (공통 코드를 합치기 전, 2.4.0 까지. 지금은 5번 "공통 코드 합치기"): `mod/` 나 `mod-26.3/` 를 고치면 `mod-26.4/` 에도 같은 고침을 한다. 복사 이후 `mod-26.3/` 에서 바뀐 것은 `git diff 3a5261d <커밋> -- mod-26.3` 으로 본다. 파일 이름과 클래스는 같게 유지했다. 게임 테스트도 `mod-26.4/src/gametest` 에 둔다.
- **26.3 과 다른 곳** (설계 `docs/superpowers/specs/2026-12-11-mod-26.4-design.md`, 저장소에는 올리지 않았다):
  - **`Mth.clamp` 가 없어졌다**: `util/MathUtil.clamp`(int·float·double)을 두고 모든 호출을 바꿨다. `Math.clamp` 로 바꾸지 않는다 — 최솟값이 최댓값보다 크면 예외를 던지는데, 화면보다 큰 HUD 요소나 화면보다 짧은 목록의 스크롤이 그 경우다. `MathUtilTest` 가 26.3 `Mth.clamp` 의 결과를 고정한다.
  - **그리기 서명**: 화면의 `extractRenderState`·`extractBackground`, 위젯의 `extractWidgetRenderState`·`extractContents`, `CommandSuggestions.extractRenderState` 가 마우스 좌표와 partialTick 인수를 잃었다. 마우스 좌표는 `g.mouseX()`·`g.mouseY()` 로 얻는다. Fabric 의 `HudElement` 도 `extractRenderState(GuiGraphicsExtractor)` 하나다 (DeltaTracker 없음). 그래서 체력바 층은 26.4 의 `compat/Hooks` 가 `graphics.deltaTracker()` 로 얻은 것을 `WorldToScreen.PartialTicks` 로 감싸 `HealthBarRenderer.render` 에 넘긴다.
  - **`GuiGraphicsExtractor.partialTicks()` 는 위치 보간 값이 아니다**: 지난 프레임 뒤에 지난 틱 수(`DeltaTracker.getGameTimeDeltaTicks()`)를 돌려준다. 26.3 의 화면 `extractRenderState` 가 받던 float 와 같은 값이라 화면에서는 그 float 대신 써도 되지만, 엔티티 위치 보간(체력바)에는 `graphics.deltaTracker().getGameTimeDeltaPartialTick(...)` 을 쓴다. 움직이지 않는 테스트 엔티티로는 이 차이를 게임 테스트가 잡지 못하므로 `HealthBarRenderer` 를 고칠 때 눈으로 확인한다.
  - **이름이 바뀐 것**: `RenderPipelines.GUI_TEXTURED` → `GuiPipeline.TEXTURED`, `SimpleSoundInstance.forUI` 가 `Holder<SoundEvent>` 를 받음(`forUI(holder)` 가 높이 1, 크기 0.25 로 26.3 의 `forUI(holder, 1.0F)` 와 같은 소리), `camera.getFluidInCamera()` → `getFogType()`, `AbstractWidget.visible` 이 protected 가 돼서 `isVisible()`·`setVisible()`.
  - **믹스인 일곱 곳**: 서술자가 바뀐 것은 ChatComponentMixin(`extractRenderState` 에서 int 둘 빠짐), ChatScreenMixin, EditBoxMixin, GuiMixin(DeltaTracker 인수가 빠짐), FogRendererMixin(`setupFog` 끝에 boolean 이 더해짐)이다. PlayerTabOverlayMixin 은 탭 칸 폭 상수(13)가 `extractRenderState` 에서 `extractContents` 로 옮겨 갔다. `require = 0` 믹스인은 대상이 옮겨 가도 오류 없이 꺼지므로 엄격 검사(`-PstrictMixins`)가 있는 CI 작업과 `testTabPing`, `testNoFog` 가 지킨다. 필수 믹스인(줌, 프리룩, 히트박스, 키 입력)의 대상은 그대로다.
  - **표지판 한글**: 바닐라가 `TextFieldHelper` 를 없애서 `TextFieldHelperMixin` 과 그 항목(`cafeteria.mixins.json`)을 지웠다. 26.4 의 표지판 입력칸(`AbstractSignEditScreen$SignLineEditBox`)은 `EditBox` 를 넓히므로 `EditBoxMixin`(`charTyped` 머리)이 받는다. `testKoreanSignAndBook` 이 확인한다. 책은 그대로 `MultilineTextFieldMixin` 이 받는다.
  - **표지판 줄의 한/영 표시**: 26.3 처럼 표지판 줄에는 그리지 않는다 (`EditBoxMixin.cafeteria$showHangulMode` 는 지금 화면이 `AbstractSignEditScreen` 이면 그리지 않는다. 줄 오른쪽 끝의 표시가 긴 줄의 글자를 가리기 때문). `testKoreanSignAndBook` 이 표시 자리에 흰 글자 픽셀이 없는지 재고, 같은 방법으로 채팅 입력칸에서는 표시를 찾는다.
  - **꽉 찬 표지판 줄**: 줄 폭을 넘기는 글자는 바닐라가 넣지 않는다. 그때 조합 중이던 마지막 글자는 보통 글자로 남는다 (26.3 은 그 글자를 바로 지웠다). 바닐라가 그 글자를 선택된 채로 두므로 `EditBoxMixin.cafeteria$apply` 가 선택을 풀어서, 다음 키가 그 글자를 덮어쓰지 않는다. `testKoreanSignAndBook` 이 확인한다. **2.2.1**: 같은 길이로 바꾸는 키(가 → 각)가 거절될 때도 알아본다. 글자 수가 그대로라 예전에는 받아들인 것으로 보고 선택을 남겼다 (다음 키가 그 글자를 덮어써 한 글자를 잃었다). 이제 `insertText` 뒤에 선택이 남아 있어도 거절로 본다 (받아들인 `insertText` 는 언제나 선택을 비운다). 한글 폭이 모두 같은 바닐라 글꼴에서는 생기지 않고 한글 폭이 서로 다른 리소스팩 글꼴에서 생긴다. `testKoreanSignAndBook` 이 받침 있는 글자를 넓게 재는 글꼴을 그 줄에 끼워 확인한다 (고치기 전 코드에서 실패하는 것도 봤다, `48671843575`). 1.21.4·26.3 의 표지판은 `TextFieldHelper` 라서 폭 때문에 거절되는 일이 없다.
  - **글자를 받는 조건**: 26.4 의 `EditBox` 는 `capturesInput()`(`canConsumeInput()` 이면서 편집 중. 방향키로 초점만 옮겨 온 입력칸은 Enter·Space·클릭 전까지 편집 중이 아니다)일 때만 글자를 받는다. `EditBoxMixin` 의 한글 조합·지우기·한/영 키·한/영 표시도 같은 조건을 쓴다 (26.3 의 `capturesInput()` 은 `canConsumeInput()` 과 같다).
  - **게임 테스트 CI**: `gametest-26.4.yml` 은 `gametest-26.3.yml` 과 같은 구성(캐시 채우기 작업 + 여섯 작업)이고 함께 올리는 모드만 26.4 판이다 (Xaero's Minimap 26.6.3 + World Map 1.47.4, Sodium 0.9.4). 월드 안에서 클라이언트 명령어를 실행하는 검사는 `testScreenshotCopy` 가 이미 한다.
  - **런처 쪽**: `VERSIONS['26.4']` — 버전 JSON 과 Java(`java-runtime-epsilon` 25) 는 26.3 과 같은 런타임이고 intermediary 는 없다. `launcher.yml` 은 JDK 25 로 `mod-26.3`, 같은 JDK 25 로 `mod-26.4`(Gradle 캐시 열쇠는 `gametest-26.4.yml` 의 캐시 채우기 작업과 같게 `mod-26.4` 의 Gradle 파일), JDK 21 로 `mod` 순으로 빌드한 뒤 `copy-mod.js` 를 돌린다.

### 2.2.1 의 런처: 모드 옮기기

설계는 `docs/superpowers/specs/2026-12-11-mod-transfer-design.md` (저장소에는 올리지 않았다). 설정 가져오기에 "모드" 항목이 생기고, 모드 묶음도 Minecraft 버전이 달라도 적용된다.

- **무엇을 옮기나**: 보내는 쪽 `mods/` 의 모드 목록에 보이는 jar. 기본 모드(Cafeteria, Fabric API), `SUPERSEDED_MOD_IDS`, 로더 id 는 뺀다. 꺼 둔 모드는 꺼진 채로 옮긴다. 받는 쪽에 같은 모드(같은 sha1, 같은 Fabric 모드 id, 같은 Modrinth 프로젝트)가 있으면 켜져 있든 꺼져 있든 건너뛰고 받는 쪽 파일은 바꾸거나 지우지 않는다. 그래서 다시 하면 빠진 것만 더해진다. 두 프로필이 모두 Fabric 일 때만 고를 수 있고 기본으로 켜져 있다.
- **같은 버전**은 파일을 그대로 복사한다 (네트워크 없음, `cafeteria-mods.json` 의 기록도 옮겨 적는다). **다른 버전**은 Modrinth 에만 묻는다 (CurseForge 키로 찾는 길은 두지 않았다). 받을 주소와 해시는 Modrinth 의 답에서만 얻는다.
- **`POST /version_files/update`**: 옮길 모드들의 sha1 을 한꺼번에 보내 받는 버전·Fabric 의 최신 판을 얻는다 (모드 몇 개든 요청은 몇 번뿐). 먼저 정식판만 묻고, 정식판이 없는 것은 종류를 가리지 않고 한 번 더 묻는다. 모드 찾기로 설치할 때와 같은 파일(최신 정식판, 없으면 최신)이 골라진다. 그 판의 필수 의존 모드는 같은 규칙으로 깊이 5 까지 찾아 함께 넣는다 (Fabric API 와 이미 있는 것은 뺀다).
- **실패 나누기**:
  - 다시 하면 될 수 있는 것은 전체를 멈추고 아무것도 바꾸지 않는다 (같이 고른 설정도): 네트워크 오류, 사이트의 5xx·429, `HASH_MISMATCH`, 디스크 오류.
  - **"맞는 파일 없음"(`noVersion`)과 "사이트에 없음"(`failed` 의 `not-on-site`)은 그 모드만 건너뛰고 이름을 남는 알림(`notice`, 닫을 때까지 남는다)으로 알린다.** 필수 의존 모드에 맞는 파일이 없거나 사이트에서 없어졌으면 그것을 필요로 하는 모드도 넣지 않고 "맞는 파일 없음"에 적는다 (의존 모드 없이 넣으면 게임이 켜지지 않는다).
  - 그 밖의 모드별 실패(사이트가 알려 준 파일 이름이 올바르지 않음, 받지 않는 모드 id, 읽지 못하는 jar, 안전 검사를 넘지 못함)는 두 흐름이 다르다. **프로필끼리 가져오기는 그 모드만 건너뛰고 이름을 알린다(`bad-file`, "파일에 문제가 있음").** **버전이 다른 모드 묶음은 아무것도 바꾸지 않고 멈춘다(`PROFILE_MODS_UNAVAILABLE`)** — 묶음은 남이 만든 파일이라 일부만 적용된 상태를 만들지 않는다.
- **모드 묶음(다른 버전)**: 사이트 모드는 위와 같이 받는 버전 파일로 넣는다 (sha1 을 Modrinth 에 물어 얻은 주소만). 파일째 든 모드는 다른 버전용이라 넣지 않고 "사이트에 없음"에 적는다. 단 받는 쪽에 sha1 또는 Fabric 모드 id 가 같은 파일이 이미 있으면 이미 있음으로 센다. 받는 쪽에 이미 있는 같은 모드는 받지 않고 그 파일을 쓰며, 꺼져 있으면 켠다. "묶음에 없는 모드 끄기"는 같은 모드(프로젝트 또는 모드 id)면 파일 버전이 달라도 묶음에 있는 것으로 본다. 미리 보기의 `present` 는 다른 버전 파일의 sha1 끼리 견준 것이라 뜻이 없으므로 화면은 `crossVersion` 일 때 "이미 있음"을 보이지 않는다. `LIMITS`, 받지 않는 모드 id, 두 번의 게임 실행 확인, 준비 뒤 한꺼번에 바꾸기, 설정은 마지막에, 실패하면 되돌리기는 같은 버전 묶음과 같다.
- **쓰는 곳**: 받는 버전 파일을 찾아 임시 폴더에 준비하는 단계(`mod-transfer.js` 의 `stageForVersion`)를 두 흐름이 같이 쓴다. 프로필끼리 가져오기는 `profile-mods-import.js` 가 그 단계와 같은 버전 복사를 묶어 `importSettings` 안에서 설정과 한 번에 적용·되돌리기 한다. 묶음은 `applyProfile` 이 쓴다. 놓기·되돌리기는 기존 `planPlacements`·`createJournal`·`swapMods` 를 그대로 쓴다.
- **화면**: 설정 가져오기 창의 "모드" 체크 상자(고를 수 없으면 까닭을 적는다), 묶음 미리 보기의 한 줄 안내(`#profile-import-version`)와 모드 줄 표시("이 버전에 맞게 받음", "다른 버전용 파일 — 넣지 않음"). 파일째 든 모드 경고는 버전이 다르면 숨긴다. 남는 알림은 `notice(lines)` 하나를 두 곳이 쓴다.
- **확인**: 단위 테스트와 화면 흐름 검사(E2E)는 GitHub Actions 에서. 실제 Modrinth 로 Krypton 을 1.21.4 에서 26.4 로 옮기는 단계가 E2E 에 있다. **실제 Windows PC 에서 써 본 것은 없다.**

### 2.2.1 의 런처: 다른 버전끼리 설정 합치기

설계는 `docs/superpowers/specs/2026-12-11-settings-import-fixes-design.md` 의 D (저장소에는 올리지 않았다). 2.2.0 까지는 버전이 다른 프로필끼리 `options.txt` 를 합칠 때 `version` 을 두 파일 중 작은 값으로 적었다. 그러면 받는 게임이 받는 쪽 줄까지 옛 파일로 보고 다시 고쳐서, 1.21.4 → 26.4 는 조작키만 골라도 받는 쪽의 그래픽 프리셋·그래픽 API·그래픽 분리 넷(잎 투명 등)이 바뀌었고, 1.20.1 → 1.21.4·26.4 는 메뉴 흐림이 바뀌었다. 26.x → 1.21.4·1.20.1 은 옛 버전에 없는 키 이름(`key.keyboard.lang1` 등) 하나에서 게임이 `options.txt` 를 읽다 멈춰 그 뒤의 설정(소리 크기 등)이 모두 기본값이 됐다.

- **규칙** (`options-file.js` 의 `mergeOptionsAcross`, `options-upgrade.js` 의 `upgradeTarget`·`toTargetFormat`):
  - 합친 파일의 `version` 은 받는 게임의 데이터 버전이다. 받는 쪽 `options.txt` 가 없거나 `version` 줄이 없으면(읽지 못하는 값도. 게임은 0 으로 읽어 이름으로 적은 키 값에서 파일 전체를 읽지 못한다) 받는 쪽 줄은 이미 받는 게임의 형식으로 보고 그 `version` 을 적는다 (줄이 없으면 맨 위에 더한다). 받는 쪽 `version` 이 받는 게임보다 옛 값이면 받는 게임이 그 파일을 처음 읽을 때와 같게 받는 쪽 줄을 먼저 올린다: 그 사이의 고침을 파일 전체에 쓰고, 게임이 늘 쓰는 줄(`useVbo`, `onboardAccessibility`, `preferredGraphicsBackend`, `graphicsPreset`, `graphicsMode` 줄이 없으면 그래픽 분리 넷의 '멋짐' 값)도 그 줄이 없어도 쓴다 (`applyFixes` 의 `wholeFile`). 이름이 바뀐 줄과 새로 생긴 줄은 끝에 더한다. 받는 쪽 `version` 이 받는 게임보다 새 값일 때만 그 `version` 을 둔다. 2.2.1 의 첫 고침은 받는 쪽 `version` 을 두고 받는 쪽 파일이 없으면 보내는 쪽 `version` 을 적었는데, 그러면 새 26.4 프로필에 1.21.4 의 조작키를 가져온 뒤(4189 가 남는다) 26.3 의 게임 설정을 가져올 때 26.4 가 처음 읽으며 가져온 그래픽 분리 값과 그래픽 API 를 다시 고쳤고, 조작키만 가져와도 그래픽 프리셋이 custom 이 됐다 (검토에서 찾음).
  - 가져오는 줄은 받는 게임의 데이터 버전 형식으로 맞춘다. 보내는 쪽이 옛 형식이면 받는 게임의 `DataFixers` 에 OPTIONS 로 등록된 고침 가운데 그 사이의 것을 **가져오는 줄에만** 쓴다. 게임이 파일마다 늘 쓰는 값(`useVbo`, `onboardAccessibility`, `preferredGraphicsBackend`, 그래픽 분리 넷과 `graphicsPreset`)은 그 줄(그래픽 분리와 프리셋은 `graphicsMode` 줄)을 가져올 때만 쓴다. 1.20.1·1.21.4 의 `Options.load` 가 하는 `fancyGraphics` → `graphicsMode` 도 넣었다.
  - 보내는 쪽이 새 형식이면 고침은 쓰지 않고, 이름만 바뀐 키(`OptionsRenameFieldFix`. 지금은 26.4 의 `key_key.socialInteractions` → `key_key.otherPlayers`)를 받는 버전 이름으로 되돌린다. 받는 게임이 모르는 줄(26.x 의 `graphicsPreset` 등)은 그대로 더해지고 받는 게임이 읽지 않는다 (26.x 의 그래픽 설정은 1.20.1·1.21.4 로 옮겨지지 않는다).
  - 키 값은 받는 게임의 이름표로 바꾼다 (`key-names.js`. 1.20.1·1.21.4 는 GLFW, 26.3·26.4 는 SDL 이름표). 다른 이름표 사이는 실제 키로 잇는다: 같은 이름끼리, 단 GLFW 의 `keypad.decimal`·`menu`·`world.2` 는 SDL 의 `keypad.period`·`application`·`world.1` 과 같은 키다. 숫자로 적은 이름(`key.keyboard.65`, `key.mouse.2`)도 보내는 게임이 읽는 실제 키로 잇는다 (`key.mouse.2` 는 1.21.4 에서 오른쪽, 26.x 에서 가운데). 받는 게임에 없는 키(26.x 의 `lang1`, 1.2x 의 `f25` 등)의 줄은 가져오지 않고 받는 쪽 줄을 두며, 끝난 알림의 가져온 줄과 되돌리기 안내 사이에 `이 버전에 없는 키라서 옮기지 않은 조작키: key.drop` 처럼 알린다 (`importSettings` 결과의 `skippedKeys`, 있을 때만).
  - 보내는 쪽 `version` 줄이 없으면 그 프로필의 게임 형식으로 본다. 보내는 쪽 Minecraft 버전을 모를 때(`sourceMinecraft` 가 null. 프로필끼리 가져오기에서는 생기지 않는다)는 `version` 이 없으면 0, 이름표는 데이터 버전이 26.3 이상이면 SDL, 1.21.4 이하면 GLFW 로 보고, 그 사이면 잇지 않고 받는 쪽 이름표에 있는 이름만 가져온다. 키 값이 이름이 되기 전(데이터 버전 1446 전)의 파일도 받는 쪽 파일이 있든 없든 받는 게임의 고침으로 이름이 된다.
- **표는 실제 게임에서 뽑았다**: 고침 목록(`GAMES[버전].fixes` 의 차례·데이터 버전·하는 일)은 각 게임 jar 의 `DataFixers`, 키 이름표는 `InputConstants` 에서 뽑았다. `options-upgrade.test.js` 는 모든 고침이 읽는 줄이 든 옛 파일을 실제 게임의 `DataFixers` 로 고친 결과(`test/unit/fixtures/options-upgrade/`)와, `key-names.test.js` 는 이름표(`fixtures/key-names/`)와 실제 `getKey` 로 읽어 본 결과와 견준다. `options-file.test.js` 의 버전 쌍 기대값은 합친 파일을 받는 버전의 실제 게임 `Options` 로 읽고 저장해 확인한 것이다.
- **새 Minecraft 버전을 더할 때**: `options-upgrade.js` 의 `GAMES` 에 그 버전(데이터 버전, 이름표, 고침 목록)을 넣는다 (`GAMES` 의 버전이 `SUPPORTED_MINECRAFT` 와 같은지 테스트가 본다). 고침 목록과 이름표는 그 게임 jar 에서 다시 뽑는다.
- **모드의 `util/KeyCodes` 와 다른 점**: ISO 키보드의 `\|` 키(Windows 의 GLFW `world.2`, SDL `world.1`)를 모드는 같은 이름끼리 잇고(알려진 한계로 적혀 있다) 런처는 실제 키로 잇는다.
- **확인**: 단위 테스트, 그리고 새 코드로 합친 파일을 받는 버전의 실제 게임 `Options`(1.20.1·1.21.4·26.3·26.4)로 읽혀 본 것 (버전 쌍마다 조작키·게임 설정·둘 다, 받는 쪽 파일이 없을 때도. 받는 쪽 파일이 없으면 게임 기본값과 다른 줄은 고른 줄과 가져온 `graphicsMode` 에서 나온 그래픽 줄뿐이다). 옛 `version` 의 받는 쪽 파일은 받는 게임마다 둘 이상을 런처가 올린 것과 그 게임이 그 파일을 읽고 저장한 것이 바이트까지 같았다. 끝난 알림은 E2E(CI)가 본다. **실제 Windows PC 의 런처로 해 본 것은 없다.**

### 2.3.0 의 모드: 1.20.1 판 (`mod-1.20.1/`)

설계는 `docs/superpowers/specs/2026-12-11-mod-1.20.1-design.md` (저장소에는 올리지 않았다). 1.21.4 모드와 같은 기능을 1.20.1 Fabric 에서 낸다. **겉날개 스왑만 넣지 않는다** (사용자 결정, 4번 17).

- **구조**: `mod-1.20.1/` 은 `mod/` 를 그대로 복사한 넷째 별도 Gradle 빌드다 (복사 기준 `mod/` 는 `f28ce3a`, 순수 복사 커밋 `70adac6`). 대상은 Java 17(`release 17`, 믹스인 `JAVA_17`)이고 Gradle 은 JDK 21, Loom 1.13.6(리맵 있는 판), Mojang 공식 매핑, Fabric Loader 0.20.1, Fabric API `0.92.13+1.20.1`. `fabric.mod.json` 은 `"minecraft": "1.20.1"`, `"java": ">=17"` (1.20.2 이후에서는 Fabric Loader 가 jar 를 받지 않는다). 모드 id, 설정 id, 기본값, 번역 파일(2.4.0 까지는 `ko_kr.json`·`en_us.json` 을 `mod/` 와 바이트까지 같게 두고 `menu_blur` 의 "쓸 수 없음" 문구 키 하나만 달랐다. 지금은 네 판이 `shared/` 의 한 벌을 쓴다), 키 값 저장 형식(GLFW), FastPack 기록 파일 형식, 패키지·클래스 이름은 `mod/` 와 같다. jar 이름은 `cafeteria-client-<버전>+1.20.1.jar`.
- **고침을 네 트리에 옮기던 법** (공통 코드를 합치기 전, 2.4.0 까지. 지금은 5번 "공통 코드 합치기"): `mod/` 를 고치면 `mod-1.20.1/` 에도 같은 고침을 한다 (1.20.1 의 이름·API 에 맞게). 복사 이후 `mod/` 에서 바뀐 것은 `git diff f28ce3a <커밋> -- mod`. 게임 테스트도 `mod-1.20.1/src/gametest` 에 둔다. 겉날개 스왑 쪽 고침은 옮기지 않는다. 공통 코드는 이 판 다음에 합친다고 정했고 (4번 17), 2026-12-19 에 합쳤다.
- **첫 판단 결과** (옮기기 전에 믹스인 40개와 기능을 Loom 이 만든 1.20.1 Mojang 이름 jar 의 `javap` 로 하나씩 확인했다. 대상 클래스·메서드·서술자·`@At` 대상·`@Shadow` 등 143곳이 모두 1.20.1 에 있었다): **핵심 기능(줌, 프리룩, 히트박스, 키 입력, 설정 화면·HUD 배치, 매크로, 한글 채팅, FastPack, 핫바 빠른 변경)이 막히지 않았다.** 1.21.4 와 같은 메서드에 거는 것이 대부분이고, 대상이 없어서 같은 일을 하는 다른 곳에 건 것(새 자리)은 채팅(`ChatComponent` 의 `addMessage` 가 한 메서드로 합쳐져 있다), 타이틀 HUD(`renderTitle` 이 없고 `Gui.render` 안), 백그라운드 절약(`FramerateLimitTracker` 대신 `Minecraft.getFramerateLimit`), 비 입자 줄이기(`WeatherEffectRenderer` 대신 `LevelRenderer`), 깨끗한 메뉴 배경, FastPack 의 서버 팩 흐름이다. 믹스인 클래스 목록을 `mod/` 와 견주면 차이는 이것뿐이다. 1.21.4 에만 있는 것은 `WeatherColumnAccessor` 하나다 (대상 `WeatherEffectRenderer$ColumnInstance` 가 1.20.1 에 없고, 비 입자 줄이기는 칸 위치를 지역 변수로 읽어서 필요 없다). 1.20.1 에만 있는 것은 `CommandSuggestionsAccessor`·`PauseScreenAccessor`(1.21.4 의 `CommandSuggestions.isVisible()`·`PauseScreen.showsPauseMenu()` 가 1.20.1 에 없어서 필드를 읽는다)와 `ChatListenerMixin`(멘션 알림, 아래)이다. `DownloadedPackSourceMixin`·`HttpUtilMixin` 은 대상(1.21.4 의 여러 개짜리 서버 팩 `client.resources.server.DownloadedPackSource`, `HttpUtil.downloadFile`)이 1.20.1 에 없어서 처음에 잠시 뺐다가, 같은 이름으로 1.20.1 의 대상(`client.resources.DownloadedPackSource`, `HttpUtil.downloadTo`)에 다시 지었다 (아래 FastPack 항목). `MinecraftInvoker`·`ScreenInvoker`·`ChatScreenAccessor` 를 포함한 나머지는 같은 이름으로 있다.
- **믹스인이 붙었는지**는 배포 환경(지역 변수 표가 없다)에서만 알 수 있어서 게임 테스트 CI 의 믹스인 엄격 검사(`-PstrictMixins`)가 지킨다. 다른 모드와 겹치면 붙지 않는 `require = 0` 믹스인의 규칙은 다른 판과 같다.
- **HUD 는 세 자리, `HudRenderCallback` 이 대신 그린다**: 1.20.1 의 Fabric API 에는 HUD 층 API 가 없어서 `GuiMixin` 이 `Gui.render` 안의 1.21.4 와 같은 세 자리에서 `hud/HudLayers` 를 부른다 (체력바 = 맨 처음, 핫바 빠른 변경 줄 표시 = 핫바 바로 뒤, Cafeteria HUD = 채팅 바로 뒤). 체력바는 모든 바닐라 HUD 아래에, Tab 목록은 HUD 위에 그린다 (1.21.4 와 같은 차례. Tab 목록은 `PlayerTabOverlay.render` 를 감싸 깊이를 당긴다). 이 주입이 다른 모드 때문에 붙지 않으면 바닐라 HUD 를 다 그린 뒤 불리는 `HudRenderCallback`(1.20.1 의 `compat/Hooks` 가 등록한다)이 안 그려진 층만 대신 그리고, 어느 차례로 불려도 한 프레임에 한 번만 그린다 (`testHudFallback`). 그 경우 체력바는 반투명 바닐라 HUD 픽셀 아래에서 완전히 가려진다 (1.21.4 는 비친다. 다른 모드가 주입을 막은 드문 경우라 그대로 둠). 자막은 1.21.4 와 달리 Cafeteria HUD 아래에 놓인다.
- **깨끗한 메뉴 배경**: 1.20.1 바닐라에는 메뉴 흐림이 없다 (1.20.5 부터). 그래서 "배경 흐림"(`menu_blur`) 설정은 "1.20.1 에서는 쓸 수 없음"으로 흐리게 보이고 클릭은 무시하며, 값은 `cafeteria.json` 에 그대로 남아 1.21.4 로 가져가도 유지된다. 월드 안의 어둡게 덮는 값(`menu_dim`)은 1.21.4 와 같다. 월드 밖 화면은 1.20.1 바닐라의 흙 배경 그대로다 (덮개를 바꾸면 파노라마가 없어 검은 화면이 된다). 1.20.1 바닐라에 없던 흐림·파노라마를 모드가 새로 그리지 않기로 했다 (사용자가 설계를 맡김, 2026-12-11).
- **게임 테스트와 바꾼 검사**: 1.20.1 용 Fabric API 에는 `fabric-client-gametest-api-v1` 이 없어서 4.1.1 의 74개 파일을 1.20.1 로 옮겨 테스트 모드에 넣었다 (공개 API 19개 클래스의 `javap` 출력이 원본과 같다). 1.20.1 의 `Main` 은 `run()` 의 예외를 삼켜 종료 코드 0 으로 끝나서, 옮긴 쪽은 충돌 보고서를 남기고 0 이 아닌 코드로 끝낸다. 옮긴 게임 테스트 API 를 넣은 작업에서 그것을 봤다: 버릴 브랜치의 `2e5e94e` 를 돌린 CI 실행 `48700042463` 에서 게임 작업 둘이 청크 그리기 기다리기(`waitForChunksRender`)의 60초 시간 초과로 실패했고, 그 실패가 종료 코드 255 로 잡혀 작업이 실패했다. 그 작업의 마지막 실행 `48703156579` 는 옮긴 도구의 증명 검사가 모두 통과한 실행이다. 2.6.2 에서 원본과 다르게 고친 곳이 하나 더 있다: `NetworkSynchronizer.waitForPacketHandlers` 는 패킷이 왔는지 본 뒤 잠그기 전에 온 신호를 놓쳐서, 가끔 10초를 기다리다 `Detected interfacing with packets at a lower level` 로 실패했다 (실행 `51410766987` 의 Sodium 작업). 잠근 뒤에 한 번 더 본다. **1.21.4 가 쓰는 공식 4.1.1 에도 같은 빈틈이 있다**: 1.21.4 의 게임 작업이 이 문구로 떨어지면 모드의 문제가 아니므로 떨어진 작업만 다시 돌린다. 1.21.4 의 검사는 모두 같은 동작을 재는 형태로 남았고(위치·색·문턱값은 1.20.1 화면에서 다시 쟀다), 바꾼 것과 이유는 다음뿐이다 (코드 주석에도 있다).
  - 옮긴 도구: 스크린샷 프레임이 주 렌더 타깃에 그려지지 않아 메뉴 어둡기가 두 번 걸리던 것을 고쳐 값이 맞게 됨 (56% → 74.8%). 한 번 모두 검은 스크린샷이 나온 일이 있어 한 틱 기다리고 한 색뿐인 스크린샷을 거절한다. 도구 증명의 시간 확인(②)은 싱글 월드 20틱 뒤 통합 서버 월드 시간이 20 이상 늘었는지로 잰다 (클라이언트 월드 시간은 로그에만 남긴다).
  - `testMenuBackground`: "배경 흐림"은 쓸 수 없음으로 보이는지 잰다. 모듈을 끄면 바닐라 배경이 돌아오는 검사는 선명도가 아니라 밝기(`vanilla < game * 0.6`)로 잰다 (1.20.1 바닐라 배경은 흐림이 아니라 어두운 그라데이션. 잰 값 38.7% / 38.5%).
  - `testContainerPreview`: 1.21.4 의 "툴팁 전체 숨김 표시" 검사는 뺐다 (1.20.1 에는 그 표시가 없어 입력을 만들 수 없다). "추가 정보 숨김"(`HideFlags`) 검사는 그대로다.
  - `testTitlePlacement`: `/time set` 이 클라이언트에 20틱마다 오는 시간 동기화로만 가서, 클라이언트 낮 시간이 정오 근처가 될 때까지 기다린다 (실제로 한 번 흔들렸다).
  - `testHealthBar`: 1.20.1 에는 `rotate` 명령이 없어 `tp` 의 피치 90 으로 내려다보게 한다. 체력바가 핫바 뒤에 비치지 않는지(`testHealthBarUnderHotbar`), Tab 목록이 HUD 를 덮는지(`testTabListOverHud`), `Gui.render` 주입이 안 붙었을 때 층이 한 번씩만 그려지는지(`testHudFallback`)는 1.20.1 에서 더한 검사다. 고치기 전 코드에서 실패하는 것을 CI 로 봤다 (3번 표).
  - `testServerList`: 서버 목록의 앞 화면으로 돌아가는 버튼이 1.20.1 에서는 `gui.back` 이 아니라 `gui.cancel`("취소") 이다. 누른 뒤 Esc 메뉴로 돌아오는 같은 결과를 잰다.
  - `testConfig`: 1.21.4 형식의 `elytra_swap` 항목이 든 설정 파일이 오류 없이 읽히고 다른 모듈 설정(줌 배율)도 읽히며, 다시 저장하면 그 항목이 빠지는지 잰다 (아래 한계).
  - `ServerResourcePackTest`: 모든 검사를 남겼다. 팩 id 가 없어서 `PACK_ID` 를 지우고 순서 검사의 id 비교를 `"server"` 와 같은지로, 순서 4 의 "팩이 다시 들어왔는지"는 `Pack` 객체가 새로 만들어졌는지로 바꿨다. `pack_format` 은 15. "깨진 팩" 검사는 1.20.1 의 계속/연결 끊기 물음을 누르는 단계를 더했고, 깨진 팩 두 번째는 다시 읽기 0번(1.21.4 는 1번)에 같은 물음이 다시 뜨는지를 잰다.
- **FastPack 은 서버 팩 하나짜리다**: 1.20.1 의 `DownloadedPackSource`(`client.resources`, 폴더 `server-resource-packs`)는 서버 팩을 하나만 다루고 팩 id 가 없다 (1.21.4 는 여러 개). 그래서 모든 동작이 한 팩으로 된다. 유지·완료 처리는 `DownloadedPackSourceMixin`(`downloadAndSelectResourcePack`, `clearServerPack`, `setServerPack`), 나눠 받기는 `HttpUtil.downloadTo` 를 감싼다 (1.21.4 의 `HttpUtilMixin` 자리). 마지막 서버 팩 기록 파일의 키와 형식은 그대로고 값만 다르다: 경로는 `server-resource-packs` 아래, `pack.0.id` 는 파일 이름의 `nameUUIDFromBytes`, `count` 가 1 이 아니면 되살리지 않고 로그를 남긴다. 독립 FastPack 모드의 1.20.1 판은 알려진 것이 없고, 그런 판이 쓴 기록은 값 형식이 달라 다시 쓰이지 않을 수 있다 (팩을 다시 받는다). 1.21.4 와 눈에 보이는 차이 둘: (1) **물음에 "아니요"를 누르면 남겨 둔 팩이 다시 읽기 전 2 초 동안 그대로 보인다.** 1.20.1 은 월드에 들어온 뒤에 물음을 띄워서 1.21.4 의 "월드 안에서 거절"과 같은 길을 탄다 (거절 → 2 초 뒤 다시 읽기). (2) **깨진 팩은 바닐라의 "계속 / 연결 끊기" 물음이 뜬다** (1.21.4 에는 없다). 계속을 누르면 들어가고 다시 읽기는 한 번이다. 서버 팩이 하나뿐이라 서버 팩 순서 변경도 그 하나를 내 팩 아래로 옮기는 것이다. 나머지(같은 팩이면 다시 읽지 않기, 다른 서버·싱글 월드 정리, 잠금, 다시 읽기를 틱 끝으로 미루기, 로그에 호스트만)는 1.21.4 와 같고 `serverpack` 작업 다섯 번의 실행이 지킨다.
- **믹스인 하나가 다르다 — 멘션 알림**: 1.21.4·26.x 의 멘션 알림은 믹스인 없이 Fabric API 의 `ClientReceiveMessageEvents.GAME` 으로 만들었다. 1.20.1 의 Fabric API 0.92 는 그 이벤트를 바닐라 `ChatListener` 의 "일치하는 이름 숨기기" 분기 안에서만 불러서 서버가 보낸 줄에 믿고 쓸 수 없다. 그래서 1.20.1 은 `ChatListenerMixin`(`require = 0`, `ChatComponent.addMessage(Component)`)으로 받는다 (오버레이 줄은 빼고, 같은 `MentionModule` 길). `ClientSendMessageEvents` 는 그대로다. 그 믹스인이 어긋나면 서버 줄의 멘션 알림만 조용히 멈추므로 `testMention` 과 엄격 검사가 지킨다. 같은 CI 에서 1.20.1 의 위젯이 `clicked()` 로 클릭을 정하는 것도 드러나, 채팅 검색 바의 `clicked` 가 마우스가 위에 있을 때만 참을 돌려주게 고쳤다 (그래야 손잡이를 끌 수 있다).
- **다른 모드와 함께**: 게임 테스트 CI 는 Xaero's Minimap 26.6.0 + World Map 1.47.0, Sodium 0.5.13 과 함께도 돈다 (받은 파일은 Modrinth API 의 sha512 와 다시 대조). **Sodium 작업은 LWJGL 검사를 끄고(`-Dsodium.checks.issue2561=false`) 3.3.2 로 돈다**: 러너의 게임이 JDK 21 이라 Loom 이 LWJGL 을 3.3.2 로 바꾸는데 Sodium 0.5.13 은 3.3.1 만 받는다. 사용자는 런처의 Java 17 과 바닐라 LWJGL 3.3.1 로 켜서 그 검사가 통과하는 조합인데, **그 조합을 CI 가 돌린 적은 없다** (4번 22). 1.20.1 에는 OpenGL 만 있어서(26.x 처럼 그래픽 API 를 고르지 않는다) 그래픽 API 확인 단계는 두지 않았다.
- **알려진 제한**:
  - **1.20.1 에서 저장한 설정을 1.21.4 로 가져오면 겉날개 스왑 설정이 기본값이 된다.** 1.20.1 은 설정을 저장할 때 `Modules.ALL` 에 있는 모듈만 쓰므로, 1.21.4 에서 가져온 `cafeteria.json` 의 `elytra_swap` 항목은 1.20.1 이 한 번 저장하면 지워진다 (읽기는 오류 없이 된다. 줌 배율 같은 다른 설정은 그대로 이어진다).
  - 메뉴 배경: 위 "깨끗한 메뉴 배경". 월드 밖에서는 이 모듈이 바닐라 모습을 바꾸지 않는다.
  - 1.20.1 의 `blit` 은 블렌딩을 켜지 않으므로 포션 HUD 아이콘과 체력바의 하트·갑옷 그림은 그릴 때 직접 켠다 (일부가 투명한 리소스팩 아이콘의 가장자리가 불투명해지는 것을 막으려는 것인데, 그 효과는 게임 테스트로 재지 않았다).
  - 서버 팩을 받는 도중에 서버를 나가면, 1.20.1 바닐라는 받기의 마지막 단계만 취소해서 그 팩이 나중에(다른 서버나 메뉴에서) 다 받아져 올라간다 (1.21.4 는 나간 뒤에 받아진 팩을 올리지 않는다). 올라가는 것은 바닐라와 같게 두었고, 다음에 서버나 월드에서 나갈 때 바닐라대로 내려간다. 2.3.0 의 마지막 검토 전까지는 FastPack 이 그 팩을 지금 있는 서버의 것으로 기록하고 나갈 때 남겨 두어서, 다시 들어가도 게임을 다시 켜도 그 팩이 보였다. 고친 방법: `DownloadedPackSourceMixin` 이 `downloadAndSelectResourcePack` 머리에서 지금 접속이 받기 시작한 팩의 파일 이름(바닐라처럼 팩 주소의 SHA-1)을 적어 두고, 접속이 바뀌면(들어가기, 나가기, 싱글 월드) 지운다. 다 받아진 팩의 파일 이름이 그것과 다르면 올리기만 하고 기록하거나 남겨 두지 않는다. `serverpack` 작업의 실행 3 이 다른 서버에서 다 받아지는 경우와 메뉴에서 다 받아지는 경우를 본다 (팩 서버의 `--hold` 가 받기를 붙잡아 두었다가 테스트가 놓아준다).
  - `ChatComponentMixin` 은 채팅 검색 중에 기록에 더할 때 바닐라 코드를 복사해 100 을 그대로 쓴다 (무한 채팅이 꺼져 있으면 다른 모드가 올린 기록 한도를 무시한다).
- **런처**: `VERSIONS['1.20.1'].cafeteria = true`. 런처가 1.20.1 Fabric 프로필에 `+1.20.1` jar 를 넣고 (`installer.findBundledMod`), 설치 파일에는 jar 가 넷 들어간다 (`scripts/copy-mod.js` 가 넷 모두와 버전이 런처와 같은지 확인한다). `launcher.yml` 은 JDK 25 로 `mod-26.3`·`mod-26.4`, JDK 21 로 `mod`·`mod-1.20.1` 을 빌드한 뒤 `copy-mod.js` 를 돌린다. `launch-smoke` 의 1.20.1 Fabric 칸도 모드 목록에 `cafeteria` 를 본다. 독립 FastPack 모드는 1.20.1 프로필에서도 플레이할 때 꺼지고 켜기·추가가 거절된다. **새 프로필 창의 기본 버전은 1.21.4 로 그대로 둔다** (버전 표가 오래된 것부터 놓여 있어서 "처음 나오는 Cafeteria 버전"으로 하면 1.20.1 이 되지만, 사용자에게 기본이 바뀌지 않게 `renderer/app.js` 가 1.21.4 를 먼저 고른다. 다른 버전은 창에서 고른다. 글자 하나로 박혀 있어서 상수나 "가장 새 Cafeteria 버전" 규칙으로 바꾸는 것은 공통 코드 합치기 때의 정리 후보). 1.20.1 의 서버 팩 폴더(`server-resource-packs/`)를 런처가 따로 다루는 곳은 없다 (설정 가져오기는 정한 항목만 복사하고, 옛 폴더 옮기기는 1.21.4 의 `downloads/` 만 다룬다). Cafeteria 가 없는 버전은 이제 없어서 "이 버전의 Cafeteria 기능은 준비 중" 분기는 닿지 않지만 지우지 않았다 (테스트가 그 분기를 임시로 켜서 덮는다).
- **확인**: 1.20.1 모드 게임 테스트 여섯 작업 통과(3번 표), 런처 단위 테스트·E2E·`launch-smoke` 통과 (Java 17 런타임에서 `cafeteria` 가 올라옴). **실제 Windows 와 실제 1.20.1 서버에서 사람이 써 보지 못했다.** 다른 판과 같이 개발 PC 에서 게임을 띄우지 않고 CI 로만 확인했다.

### 2.3.1 의 모드: 리소스팩 빨리 읽기 (`pack/`)와 FastPack 고침

사용자 신고(2026-12-17): 서버 리소스팩 적용에 1분쯤, 느린 PC 는 5~10분이 걸리고 FastPack 이 오히려 독이 되는 경우가 있다.

- **원인은 바닐라의 읽는 방법이다.** 파일이 3만 개가 넘고 네임스페이스와 글꼴 공급자가 많은 팩(글꼴로 아이콘과 화면을 그리는 서버 팩이 그렇다)에서 두 곳이 시간의 대부분을 쓴다. 게임 밖에서 바닐라 클래스를 직접 불러 쟀다 (파일 33,224개, 네임스페이스 100개, 켜지는 오버레이 7개, 글꼴 공급자 1,845개인 팩).
  - **zip 목록**: `FilePackResources.listResources` 는 폴더 하나를 물을 때마다 zip 의 항목을 처음부터 끝까지 훑고, `ZipFile` 의 잠금 하나를 모든 스레드가 나눠 쓴다. 폴더 종류 × 네임스페이스 × (오버레이 + 1) 번 훑는다. 84초 → 3~5초. 스레드를 늘리면 오히려 느려진다.
  - **글꼴**: `FontSet` 은 글자 하나마다 공급자를 앞에서부터 물어본다 (공급자 1,845개 × 글자 127,511개). 렌더 스레드 15초 → 0.4초, 작업 스레드 14초 → 0.1초.
  - FastPack 은 이 다시 읽기를 더 하게 만들고 있었다: 켤 때 미리 불러오기(그 서버에 가지 않으면 헛일), 다른 서버로 갈 때 내리기와 올리기로 두 번.
- **빠른 길은 결과를 바꾸지 않는다.** `ZipEntryIndex` 는 항목을 이름순으로 한 번 늘어놓고 묻는 폴더의 구간만 바닐라의 거르기에 넘긴다 (색인은 열린 `ZipFile` 을 열쇠로 한 약한 참조다. 팩을 닫은 뒤 다음에 색인을 찾을 때 지워진다). `GlyphSelection` 은 공급자마다 가진 글자만 훑고 앞의 공급자가 맡은 글자는 건너뛴다. 모르는 종류의 공급자가 하나라도 있으면 그 글꼴은 바닐라대로 한다. FastPack 을 끄거나 잠겨 있어도 돈다.
- **아틀라스** (1.21.4, 1.20.1): 바닐라는 한 번 커진 아틀라스를 줄이지 않아서 큰 팩을 내린 뒤에도 그 크기(16384x16384 면 1 GB 가 넘는다)로 남는다. 앞 크기를 최솟값으로 쓰지 않게 했다. 26.x 바닐라는 이미 그렇게 한다.
- **다른 서버에 들어갈 때**: 남겨 둔 팩을 미리 내리지 않고 그 서버가 무엇을 보내는지 본 뒤에 정한다. 같은 팩이면 0번, 다른 팩이면 그 적용 한 번, 들어가지 못하면 앞 서버의 팩을 그대로 둔다. 팩을 보내지 않으면 월드에 들어온 뒤 2초(`RELOAD_GRACE_TICKS`)를 기다렸다가 내린다. **알려진 모습**: 그 2초 동안은 앞 서버의 팩이 보인다. 1.20.1 은 서버 팩이 늘 월드에 들어온 뒤에 와서 이 기다림에 기댄다.
- **기록은 그 팩의 다시 읽기가 끝났을 때 적는다** (`saveAfterReload`. `startReload` 안의 `reloadResourcePacks()` 가 돌려준 작업에 건다). 바닐라의 `onReloadSuccess` 를 믿으면 안 된다: 다른 다시 읽기(남겨 둔 팩 내리기 등)가 도는 중에 팩이 오면 바닐라는 그 적용을 뒤로 밀어 두고, **앞의 것이 끝날 때** 이 팩도 적용됐다고 한다. 그때 적으면 앞의 짧은 시간이 적혀서 오래 걸리는 팩을 켤 때마다 미리 불러오게 된다 (전체 리뷰에서 찾음. 검사: `packPushedWhileDropping`).
- **1.20.1 에서 서버 팩 자리를 비우는 일**(`reloadIfDeferred`)은 바닐라의 `downloadLock` 을 쥐고 한다. 접속 스레드가 그 잠금을 쥐고 새 팩을 넣기 때문이다. 게임 스레드에서는 `lock()` 이 아니라 **`tryLock()`** 이어야 한다: 바닐라는 쥔 채로 게임 스레드를 기다리기도 해서 서로 기다리다 멈춘다 (검사: `packBeingSetWhileDropping`).
- **미리 불러오기 한도**: 적용에 걸린 시간을 `config/cafeteria-fastpack-seconds` 에 적고 20초를 넘거나 모르면 건너뛴다. 2.3.0 까지의 기록에는 시간이 없어서 업데이트한 뒤 첫 실행은 미리 불러오지 않는다. 기록 파일의 형식은 독립 모드와 같아야 해서 거기에 넣지 않았고, `cafeteria.json` 은 프로필끼리 주고받는 설정이라 PC 마다 다른 값을 넣지 않았다.
- **같은 팩 알아보기**: 1.21.4 이상은 파일 이름이 내용의 sha1 이라 서버가 팩 id 나 주소를 바꿔도 같은 팩으로 본다. 1.20.1 은 파일 이름이 주소에서 나와서 주소가 바뀌면 한 번 더 읽는다 (전과 같다).
- **느리다는 말이 나오면**: `latest.log` 의 `[리소스팩] 리소스를 다 읽었습니다 (…초, 서버 팩 …개, zip 색인 …개, 전체 훑기 …번, 글꼴 …번)` 을 받는다. `전체 훑기` 가 0 이 아니면 빠른 길이 붙지 않은 것이다 (다른 모드와 겹침). 0 인데 느리면 다른 원인(그래픽 메모리, 램, 텍스처)이다. 런처 설정의 "추가 JVM 인수"에 `-Dcafeteria.vanillaPackLoading=true` 를 넣으면 바닐라대로 읽어서 견줄 수 있다.
- **검사에서 배운 것**: 26.x 의 게임 테스트 API 는 전용 서버를 켜면서 이 플레이어를 화이트리스트에 넣는다. "들어가지 못하는 서버"를 만들려면 켠 뒤에 화이트리스트를 비워야 한다. zip 에 이름이 같은 항목이 둘이면 JDK 는 방금 훑은 쪽의 내용을 주므로, 목록을 다 만든 뒤에 내용을 읽어야 바닐라와 견줄 수 있다.
- **CI 의 429**: 26.3 의 게임 작업이 다시 돌려도 같은 모듈에서 계속 429 로 실패했다. `main` 에 저장된 Gradle 캐시에 그 모듈들의 기록이 빠져 있어서 빌드마다 Maven Central 에 다시 묻던 것이다. 캐시를 지우고 새로 채우면 두 번째 빌드부터는 묻지 않는 것을 확인하고 지웠다.

### 2.4.0 의 모드: 전체 스위치, 화면 편의성, 멈칫거림

사용자 요청(2026-12-17): 모드 패널에서 모드를 껐다 켤 수 있게, 인게임 최적화와 UI 편의성 개선. 고칠 곳은 화면과 코드를 하나씩 훑어 목록으로 만든 뒤 골랐다.

- **전체 스위치** (`MasterSwitch`): 목록 화면 위의 [Cafeteria: 켜짐] 이 모든 모듈을 한꺼번에 끈다. 저장된 값은 그대로라 다시 켜면 돌아온다. 꺼져 있을 때 모듈의 키를 누르면 핫바 위에 꺼져 있다고 알린다 (켜도 일하지 않을 키, 곧 따로 꺼 둔 모듈의 키는 조용하다).
  - 켜거나 끄는 순간 누르고 있던 키는 뗄 때까지 듣지 않는다 (`KeyState.ignoreUntilReleased`). 떼었는지는 `KeyState.tick()` 이 틱마다 본다. `isHeld` 를 물을 때만 보면, 꺼져 있어 키를 묻지 않는 모듈이 나중에 켠 뒤의 첫 누름을 놓친다 (실제로 그랬다).
  - FastPack 도 함께 꺼진다. 남겨 둔 서버 팩을 바로 내리므로 다음 접속에서는 팩을 다시 적용한다.
  - 무한 채팅의 한도는 이 스위치를 보지 않는다 (`isSwitchedOn`). 보면 끈 뒤의 첫 채팅 한 줄에 쌓아 둔 기록이 100줄로 잘린다.
  - 스코어보드·보스바·타이틀은 바닐라의 모습으로 돌아간다. 이때 배치 화면은 예시가 실제 것 위에 겹치지 않게 실제 것을 그리지 않는다.
- **Cafeteria 화면의 틀** (`PanelScreen`): 본문은 줄(24) 단위로 구른다. 반쯤 잘린 위젯이 없어서 어느 버전에서도 잘라 그리기가 필요 없다. 보이지 않는 줄의 위젯은 감춘다(눌리지도 초점을 받지도 않는다). 본문이 넘치는 화면에서는 휠이 화면을 굴리고, 다 보이는 화면에서만 커서 아래의 값을 바꾼다. 색 화면의 불투명도는 뺐다 (색을 쓰는 곳이 모두 불투명하게 그려서 쓰인 적이 없다).
- **메뉴 키로 닫기**: 글자칸에 초점이 있으면 닫지 않는다 (오른쪽 Shift+ㅂ = ㅃ). 그래서 빈 곳·카드·색 네모를 누르면 초점을 풀고, 목록을 열 때 검색칸에 초점을 주지 않는다 (치기 시작하면 검색칸으로 간다).
- **배치 화면**: 되돌리기 50단계(`EditHistory`), 이름표, 마우스를 올리면 나오는 이름, [+ 추가](꺼 둔 요소 켜기), H 로 접는 조작법. 겹쳐 그리는 층 사이의 깊이는 300 이다 (아이템 그림이 바탕보다 150~232 앞에 그려져서 1 로는 갑옷 HUD 가 버튼을 뚫고 나온다). 26.x 는 그린 차례대로 쌓인다.
- **Esc 메뉴의 버튼** (`PauseButtons`): 바닐라 버튼 묶음 바로 아래 한 줄. [Cafeteria] 는 전체 스위치를 꺼도 있다 (메뉴 키를 몰라도 들어갈 수 있게). Mod Menu 가 있으면 [서버 목록] 은 1.8.8 부터처럼 "모드" 버튼의 오른쪽 반이다. **자리는 그 뒤에 바뀌었다**: [Cafeteria] 는 2.5.3, [서버 목록] 은 2.6.2 부터 [게임으로 돌아가기] 오른쪽의 정사각형이다 (5번 "2.6.2 의 모드"). 처음 쓰는 사람에게는 첫 월드에서 메뉴 키를 한 번 알린다 (`hinted`).
- **키 겹침** (26.x): F3 과 함께 누르는 디버그 키들이 조작 설정의 키가 됐고 기본이 C 인 것이 있어서, 줌의 키 버튼이 처음부터 노랗게 보였다 (2.1.0 부터). 이 키들은 F3 없이는 일하지 않으므로 겹침으로 보지 않는다 (`compat/Keys.isDebugCombo`. 2.4.0 에는 `KeyState` 에 있었다. 모듈의 키 버튼과 매크로가 함께 쓴다. 바닐라 조작 설정은 두 키 가운데 하나라도 기본값이 아니면 이것도 겹침으로 본다).
- **누르고 있는 Enter**: 키보드로 버튼을 누르고 있으면 되풀이된 Enter 가 바뀐 화면으로 간다. 키 버튼의 키가 Enter 로 정해져 `options.txt` 에 저장되고, "모든 HUD 위치를 초기화할까요?" 에 저절로 [초기화] 가 눌렸다 (전체 리뷰에서 찾음). 되풀이된 Enter·Space 는 Cafeteria 화면에 넘기지 않는다 (`KeyState.heldPress`, `KeyboardHandlerMixin`). 글자칸에 치는 빈칸은 글자 입력으로 따로 와서 그대로 들어간다.
- **멈칫거림**: 잰 값은 CI 의 소프트웨어 렌더링 기준이다. 기본으로 켜진 HUD 를 한 번 그리는 시간이 207~272us 에서 122~166us 로 줄었다 (키스트로크는 그리는 종류가 13번 바뀌던 것이 2번, 인벤토리는 81번이 3번). 채팅 1만 개일 때 다시 줄바꿈 한 번이 73~122ms, 검색 한 번이 58~97ms 라서 횟수를 줄였다: 채팅 크기는 손을 뗄 때, 검색은 입력이 멈추고 0.15초 뒤에. 재 보고 뺀 것: 대상이 아닌 엔티티의 히트박스(그리기 호출이 늘지 않는다), 시계와 글자 HUD 의 계산(0.1~2.6us).
- **26.4 의 마지막 입력**: `KeyboardHandler` 가 Enter 를 화면에 넘기기 전에 마지막 입력을 키보드로 바꾼다. 색 화면에서 색 칸을 마우스로 누른 뒤 Enter 를 치면 [완료] 여야 하는데 "키보드로 고른 색 칸"으로 봤다. 초점이 옮겨질 때 적어 두는 것으로 고쳤다 (`ColorPickerScreen.focusedByKey`). 마우스로 고르다 Enter 로 마치면 마지막 입력을 마우스로 되돌린다. 그대로 두면 돌아간 화면이 첫 버튼에 초점을 두어 다음 Enter 가 그 버튼을 누른다. 공통 코드를 합친 뒤로는 네 판이 이 코드를 함께 쓴다 (1.20.1·1.21.4·26.3 에서 바뀐 것은 아래 "공통 코드 합치기"의 "동작이 바뀐 곳").

### 2.4.0 의 런처: Cafeteria 끄기, 내 모드, 휴지통, 플레이와 알림

고칠 곳은 화면과 코드를 하나씩 훑어 목록으로 만든 뒤 골랐다.

- **Cafeteria 모드 끄기**: "내 모드"의 스위치로 끈다 (삭제는 못 한다. Fabric API 는 잠겨 있다). 파일 이름에 `.disabled` 를 붙이는 것뿐이고, 꺼 둔 프로필에는 새 버전도 꺼진 채로 넣는다. 꺼 두면 홈이 알려 주고 [켜기] 를 보여 준다. 겹치는 모드(독립 FastPack)는 Cafeteria 를 켜 둔 프로필에서만 막는다.
- **`cafeteria.json` 의 `enabled`·`hinted`** 는 사람마다의 값이라 내보내지 않고 받지도 않는다. 설정 파일이 없던 사람이 받으면 `hinted: false` 를 넣어, 그 사람에게도 첫 안내가 나오게 한다 (모드는 설정 파일이 있으면 이미 쓰던 사람으로 본다).
- **내 모드**: 이름·설명·파일 이름으로 찾기, [전체·켜짐·꺼짐·새 버전], 보이는 모드를 한꺼번에 끄고 켜기와 [되돌리기]. 다른 Minecraft 버전용이거나 Fabric 모드가 아닌 파일은 표시만 하고 막지 않는다 (막았다가 틀리면 멀쩡한 모드를 못 쓴다).
- **지우기는 휴지통으로**: 지운 모드, 새 jar 를 직접 넣을 때의 예전 파일, 스크린샷. 휴지통으로 보내지 못하면 그대로 두고 알린다.
- **플레이**: 프로필 카드에도 [플레이] 가 있다. 첫 내려받기는 남은 시간을 보여 주고 작업 표시줄에 막대를 그린다.
- **알림**은 오른쪽 아래이고 홈에서는 플레이 줄 위다. 오류는 닫을 때까지 남는다. 셋을 넘으면 저절로 사라지는 것, 오래된 것 차례로 지우고 [되돌리기] 가 있는 것은 맨 나중에 지운다. 업데이트하지 못한 모드의 목록을 경고들이 밀어내지 않게 경고는 하나로 모은다.
- **`mods` 폴더를 읽을 수 없는 프로필**: 그래도 런처의 상태와 설정 가져오기 목록은 온다. Cafeteria 가 꺼져 있는지 보려고 폴더를 읽게 되면서 여기서 실패하면 프로필 목록도 [플레이] 도 나오지 않았다 (전체 리뷰에서 찾음).
- **시작 속도**: electron-updater 를 창이 뜬 뒤에 읽고, 로그인은 창이 뜬 뒤 미리 갱신한다. 이 PC 에서 모듈을 읽는 시간만 쟀을 때 0.3~1.5초였다 (설치본의 시간은 재지 못했다).
- **E2E 로 설치본의 길 보기**: `test/e2e/installed.js` 가 `main.js` 에게만 Windows 로 보이게 하고 업데이트·로그인·보안 저장소를 가짜로 바꾼다. 리눅스 CI 에서 업데이트와 바로 실행의 로그인 순서를 볼 수 있다.

### 2.5.1 의 인게임 화면

- **기능 목록** (`CafeteriaScreen`): 전체 스위치와 카드의 켜고 끄기가 공통 `SwitchButton` 이다 (켜짐·꺼짐 글자 + 24x12 바탕 + 손잡이, 폭은 두 글자 중 넓은 쪽). 칸 수는 카드 폭 160 이상인 가장 많은 칸(3·2·1), 패널 폭 600 까지.
- **움직임** (`Motion`): 시계는 `Util.getMillis`, 감속은 ease-out cubic, 시간은 `SWITCH` 120, `TAB` 150, `OPEN` 150, `SCROLL` 120, `UNFOLD` 120 (ms). 게임 테스트는 끄고 돌고 `testMotion` 만 켠다. 그 검사는 `screenshotAt` 으로 시계를 멈춰 정해진 순간을 찍는다. **함정**: 움직임을 끈 채로 연 화면도 연 시각은 적어 두므로, 켠 직후에는 남은 올라오기가 그려진다. 휠 미끄러짐만 잴 때는 `waitOpened` 로 기다린다.
- **패널 틀** (`PanelScreen`, 세부·매크로·색 화면): 본문은 12px 단위(`UNIT`)로 놓고(`addToBodyAt`, 줄 단위는 `addToBody`) 픽셀 단위로 미끄러지며 구른다 (휠 한 칸 24, 막대를 끌면 바로). 본문 높이는 24 의 배수라 매크로·색 화면의 줄은 그대로다. 본문의 위젯은 `addWidget` 으로만 넣고 틀이 본문 자리로 잘라 그린다 (본문 밖을 누르면 그 위젯들은 잠깐 감춰져 눌리지 않는다). 열릴 때 6px 아래에서 올라오며 **위젯 자리도 실제로 옮긴다** (`follow`: 본문 밖 위젯은 `setY`, 본문은 `layoutBody`, 위젯이 아닌 자리는 하위 화면의 `moved`). 한 프레임은 한 자리·한 스크롤로 그린다: 26.x 는 배경을 `draw` 앞에 따로 그리므로 `drawBackground` 에서, 1.x 는 `draw` 에서 정한다. 다시 만들 때(창 크기, GUI 배율, 기본값으로, 자식 화면에서 돌아올 때)는 올라오지 않는다. 키보드 초점이 본문의 위젯으로 가면 그 위젯이 다 보이게(위아래 한 줄 여유) 구르고, 굴러 나간 위젯은 초점을 잃는다.
- **세부 설정 화면** (`ModuleSettingsScreen`, 패널 420x300 까지): 한 줄에 설정 하나 (이름 흰 글자, 설명 흐린 글자 두 줄까지. 더 길면 둘째 줄을 … 로 끝내고 그 줄의 툴팁에 전체). 줄 높이 24(설명 한 줄)·36(두 줄), 글자 설정은 아래에 글자칸 줄 24. 부품은 오른쪽 열(폭 110)의 오른쪽 끝(`controlRight`)에 맞춘다: 스위치, `ModeButton`("◀ 값 ▶". 왼쪽 16px 이나 Shift 는 앞 값. 판마다 클릭 자리를 받는 메서드가 달라 화면이 누르기 전에 `aim` 으로 알려 준다), 값만 적은 슬라이더, `#RRGGBB` 색 칸. [R] 은 부품 바로 왼쪽(글자 설정은 첫 줄 오른쪽 끝)에 기본값과 다를 때만 (`shownInBody`). 키 줄이 맨 위 (`cafeteria.screen.key_row`). 동작 버튼은 설정이 있으면 가는 선 하나 뒤에 글자 폭대로 흘려 놓고, 상태 글은 그 아래 두 줄까지. 게임 테스트용 접근자(`rowBounds`, `rowText`, `rowTooltip`, `controlRight`, `separatorY`, `statusY`)를 `testDetailRows` 가 쓴다.
- **배치 화면** (`HudEditScreen`): [+ 추가] 와 위쪽 세 줄 안내를 뺐다. 버튼은 위쪽 가운데 불투명한 막대의 [설정]·[조작법]·[완료] 이고 **폭이 같다** (64. 막대가 채팅 검색칸(205)보다 넓으면 검색칸이 막대 위로 올라와 [설정] 을 가린다). [조작법]·H 는 화면을 어둡게 덮는 조작법 판을 펼친다 (아무 곳이나 누르거나 H·Esc 로 접고, 펼친 동안 다른 키는 먹는다). 요소를 우클릭하면 메뉴 [세부 설정]·[맨 앞으로 가져오기]·[맨 뒤로 보내기], PageUp·PageDown 도 같다. 차례는 `HudElement` 의 `layer`(0 이 아니면 설정 파일에 적는다)를 `HudOrder` 가 정렬하고, 배치 화면이 고르고 그리는 차례와 `HudRenderer.order()` 가 따른다. 옮길 수 없는 요소(채팅)는 늘 맨 뒤, 채팅 검색칸의 차례는 저장하지 않는다. R 과 전체 초기화는 차례를 바꾸지 않는다.

### 2.5.0 의 모드: 갑옷 HUD 의 게이지와 왼손

사용자 요청(2026-12-18, 4번 32): 갑옷 HUD 에 숫자로 내구도만 나오니 바닐라에서 보던 게이지도 보이게 하고, 왼손에 든 것이 나오지 않는 것을 고친다. 공통 코드를 합친 다음 `shared/` 의 `hud/ArmorHud` 한 곳만 고쳤고 2026-12-19 에 끝냈다 (2.5.0 에 함께 낸다). 설계와 계획은 저장소에 올리지 않았다.

- **게이지**: 바닐라의 아이템 꾸밈(1.x 는 `renderItemDecorations`, 26.x 는 `itemDecorations`)을 `compat/Canvas.itemDecorations` 로 부른다. 그래서 닳은 물건에만, 인벤토리와 같은 색과 길이로 나오고 HUD 크기를 따른다 (재사용 대기 그늘도 바닐라가 함께 그린다. 검사는 게이지만 본다). 겹친 개수는 옆의 글자(`x16`)로 보이므로 바닐라의 개수 글자는 빈 글자(`""`)를 넘겨 뺀다. 게이지를 켜고 끄는 스위치는 두지 않았다.
- **왼손**: 주 손 다음 줄이다. "손에 든 아이템"(`armor_hand`. id 는 주 손만 보여 주던 때의 것 그대로)이 두 손을 함께 켜고 끈다. 내구도가 없는 물건(토템 등)도 주 손처럼 아이콘이 나오고, 겹친 물건은 `x<개수>` 다.
- **그리는 차례**: 아이콘을 모두 → 게이지를 모두 → 글자를 모두 그린다 (줄마다 번갈아 그리면 1.x 는 그리기 호출이 줄 수만큼 는다). 1.x 의 `testHudDrawCalls` 는 닳은 물건을 둘 두고 잰다. 하나뿐이면 1.20.1 은 줄마다 그려도 호출이 한도 안이라 모아 그리는 것이 고정되지 않았다 (`aa2cc74`).
- **알고 둔 것**: 왼손까지 여섯 줄이면 높이가 84 에서 101 이 되어, GUI 높이 240 에서는 기본 자리의 갑옷 HUD 가 10줄 점수판의 맨 아랫줄을 12픽셀 덮는다 (270 부터는 닿지 않는다). 그 크기에는 여섯 줄이 들어갈 빈 곳이 없어서 기본 자리는 그대로 두었다 (배치 화면에서 옮기거나 줄일 수 있다. `testArmorDefaultPlace` 가 다섯 줄과 여섯 줄을 본다).
- **확인**: 게임 테스트 `HudTests.checkArmorGauges`(닳은 물건에만 게이지, HUD 크기 50%·200%, 왼손만 들었을 때의 줄 수, 64개를 든 왼손에 바닐라의 개수 글자가 없는지)와 `testArmorDefaultPlace`·`testHudDrawCalls`. 검사를 먼저 넣고(`6e98861`) 구현했다(`ce5e245`). `aa2cc74` 에서 네 워크플로가 모두 통과했다 (1.21.4 `50454819117`, 1.20.1 `50454819037`, 26.3 `50454819017`, 26.4 `50454819027`. 캐시 채우기와 여섯 작업 모두). 실제 Windows 게임에서는 확인하지 않았다.

### 2.5.0 의 런처: 말과 배치, 프로필 선택 칸, 켜 둔 동안의 새 버전 확인, 움직임

사용자 요청(2026-12-18, 4번 33): 어색한 말과 많은 버튼, 긴 설명을 정리하고, 내 모드에서 프로필을 바로 바꾸고, 설정에서 폴더를 열고, 켜 둔 동안에도 새 버전을 확인한다. 같은 날 간단한 애니메이션도 청했다. 모드 쪽 일과 파일이 겹치지 않아 `feature/launcher-tidy` 에서 나란히 했고 2026-12-19 에 끝냈다 (2.5.0 에 함께 낸다). 설계와 계획은 저장소에 올리지 않았다.

- **말**: 고르다 → 선택, 지우다·빼다 → 삭제(목록에서만 없애면 제거), 넣다·더하다 → 추가, (새 판으로) 바꾸다 → 업데이트, 모드 묶음 → 모드팩, 보내는/받는 프로필 → 가져올/적용할 프로필. 설명은 한 줄로 줄이고 더 할 말은 마우스를 올리면 나오는 글로 옮겼다. 되돌릴 수 없는 일의 경고와 보안 안내는 남겼다. 화면 글에 옛 말이 다시 들어오면 `test/unit/wording.test.js` 가 실패한다. 파일 형식과 코드의 이름, 옛 패치노트의 말은 그대로다.
- **프로필 카드**: 카드를 누르면 선택되고 버튼은 [플레이] 와 [⋯] 둘이다. [⋯] 는 편집 · 폴더 열기 · 설정 가져오기 · 이전 설정으로 되돌리기 · 삭제 (`profiles/` 밖의 프로필은 "목록에서 제거". 프로필이 하나뿐이면 설정 가져오기와 삭제가 없다). 이름이 `1.21.4 Fabric` 처럼 버전과 로더를 말하면 `버전 · 로더` 줄을 뺀다. 메뉴는 창에 하나(`#popup-menu`, `openMenu`)이고 방향키·Tab·Esc 로 다루며, 본문이 구르거나 창 크기가 바뀌면 닫힌다.
- **프로필 선택 칸** (`createProfilePicker`): 홈의 칸을 내 모드와 모드 찾기의 머리글에도 두었다. 선택은 런처 전체에서 하나다 (보기만 하는 선택을 따로 두면 모드를 엉뚱한 프로필에 넣기 쉽다). 바꾸면 그 자리에서 그 프로필의 모드가 나오고 모드 찾기는 그 프로필의 버전으로 다시 찾으며, 늦게 온 앞 프로필의 목록은 버린다. [설치] 는 누른 때 선택돼 있던 프로필에 넣고(메인이 요청을 받을 때 정한다), 받는 동안 선택이 바뀌었으면 알림에 넣은 프로필의 이름을 적는다.
- **내 모드**: 머리글은 [모드 추가]·[업데이트 확인]·[⋯](모드 폴더 열기·모드팩 내보내기·모드팩 가져오기). 바닐라·옵티파인 프로필은 목록과 검색칸 대신 안내와 [Fabric 으로 변경] 을 보인다. 걸러 보기는 전체·켜짐·꺼짐·업데이트이고, 검색하거나 걸러 보는 동안에는 [3개 모두 끄기] 처럼 수를 적는다. 업데이트 확인 줄은 확인하지 못한 것을 따로 적는다 ("직접 추가한 모드 N개는 확인할 수 없습니다". 하나도 확인하지 못했고 실패한 것이 있으면 "업데이트를 확인하지 못했습니다").
- **설정 창**: 런처 다음에 "폴더" 칸이 있다 (런처·프로필·로그 폴더 [열기]. 로그 폴더는 "관리"에서 옮겼고, 셋 다 초안과 상관없이 바로 연다). "공식 Minecraft 런처 위치"는 실행 방식이 "공식 런처로 실행"일 때만 보인다. 아래 줄의 [되돌리기] 는 [변경 취소] 가 됐다 (프로필의 "이전 설정으로 되돌리기"와 헷갈려서). 프로필에 하는 항목은 런처 창에서 선택한 프로필을 적는다 (그 프로필을 바꾸는 줄은 "적용할 프로필: X", 로그 폴더 줄은 "프로필: X", 프로필 폴더 줄은 "‘X’의 모드, 월드, 스크린샷").
- **매크로 안내**: 모드팩 내보내기에서 "Cafeteria 설정 포함"을 켰을 때와 설정의 Cafeteria 설정 내보내기에 "매크로 문구도 함께 저장됩니다. 비밀번호가 들어 있지 않은지 확인하세요." 가 나온다. 문구를 적은 매크로가 있는 프로필에서만 보인다 (메인이 그 프로필의 `cafeteria.json` 에서 `modules.macro.macros` 를 읽는다: `clientSettings:hasMacros`).
- **켜 둔 동안의 새 버전 확인** (`updater.js` 의 `startPeriodicChecks`·`checkIfDue`): 켤 때의 확인은 그대로이고, 그 뒤로 한 시간마다와 한 시간 넘게 지난 뒤 런처 창으로 돌아왔을 때 확인한다. 자동 업데이트가 켜져 있고, 플레이 준비 중이 아니고, 런처가 띄운 게임이 없고, 공식 런처를 연 적이 없고, 어느 프로필 폴더에도 게임 실행 표지가 없을 때만 한다 (`main.js` 의 `mayCheck`). 이 확인이 찾은 버전으로는 스스로 다시 시작하지 않는다 (`auto: 'off'`. 사이드바의 [재시작해서 설치] 나 런처를 끌 때 설치된다). 압축본은 새 버전을 알린 동안(`available`)에는 확인하지 않는다. PC 시계를 되돌려 마지막 확인이 앞날이 되면 할 때가 된 것으로 본다. 타이머가 부른 확인이 실패해도 다음 타이머를 건다. E2E 의 `installed.js` 는 이제 설치본처럼(언인스톨러가 있는 것처럼) 보이게 하고, `CAFETERIA_E2E_UPDATE` 에 버전을 주면 그 버전을 찾아 다 받았다고 답하며, `quitAndInstall` 을 부른 것을 적어 둔다.
- **움직임**: 누른 것에 대한 대답으로만 움직인다 (사이드바 탭의 선택 표시, 메뉴와 선택 칸, 대화상자, 알림, 누르는 버튼, 스위치 등). 나타날 때 160ms, 사라질 때 110ms 이고 값은 `styles.css` 의 `--motion-in`·`--motion-out` 둘이다. `transform`·`opacity`·색만 움직인다 (진행 막대의 폭만 예외). Windows 의 애니메이션 효과를 끈 사람(`prefers-reduced-motion: reduce`)에게는 움직이지 않는다. 사라지는 중인 알림은 셋을 셀 때 빼고 누를 수 없다. `test/unit/motion.test.js` 가 `styles.css` 를 보고, E2E 는 보통 움직임 없이 돌며 움직임을 재는 곳에서만 켠다.
- **줄바꿈**: 안내, 플레이 상태, 알림, 대화상자, 설정 창의 한국어 글은 낱말 가운데에서 줄을 바꾸지 않는다 (`word-break: keep-all`, `overflow-wrap: anywhere`. E2E 의 `brokenWords` 가 본다). 좁은 창에서 스킨 탭의 로그인 안내는 버튼을 글 아래로 내린다.
- **확인**: 단위 테스트와 Linux E2E(CI)로만 확인한다. Windows 의 실제 화면과 설치본에서의 한 시간마다 확인은 보지 못했다.

### 공통 코드 합치기 (`shared/`, `shared-1x/`, `shared-26/`)

사용자 결정(2026-12-17): 2.4.0 다음에 네 판의 코드를 합친다 (4번 29). 네 벌을 따로 고치느라 작업이 오래 걸린다는 이야기에서 나왔다. 2026-12-19 에 끝냈고 따로 릴리스하지 않는다 (2.5.0 에 함께 낸다). 설계와 계획은 저장소에 올리지 않았다.

- **폴더**: `shared/` 는 네 판이, `shared-1x/` 는 1.20.1·1.21.4 가, `shared-26/` 은 26.3·26.4 가 함께 쓴다. Gradle 프로젝트는 그대로 넷(`mod/`, `mod-1.20.1/`, `mod-26.3/`, `mod-26.4/`)이고 jar 이름도 같다. 각 `build.gradle` 의 `sourceSets` 가 `shared/` 와 그 판의 짝 폴더에서 `src/main/java`·`src/gametest/java` 를, `shared/` 에서 `src/main/resources` 를 더한다 (26.x 는 `shared-26/src/test/java` 도). 공통 폴더에는 Gradle 파일이 없다. 번역 파일은 판마다 쓰던 키를 모은 한 벌이다 (`cafeteria.unavailable` 은 1.20.1 만, `key.category.cafeteria.main` 은 26.x 만 쓴다). 판 폴더에 남은 것: `fabric.mod.json`, `cafeteria.mixins.json`(공통 폴더의 믹스인도 여기에 적는다), 게임 테스트의 `fabric.mod.json`(진입점 목록)과 `CafeteriaClientGameTest`, `gradle.properties`, 그리고 아래의 판마다 다른 코드.
- **`compat` 패키지**: 판마다 다른 바닐라 호출을 같은 이름·같은 모양의 클래스로 감싸고, 공통 코드는 바닐라 대신 이것을 부른다.
  - 판마다 한 벌: `BaseScreen`(화면의 바탕. 바닐라의 `render`(26.x 는 `extractRenderState`), `mouseClicked`, `keyPressed` 등을 final 로 막고 `drawBackground`, `draw`, `mouseDown`, `mouseDrag`, `mouseUp`, `wheel`, `keyDown`, `keyUp` 을 부른다), `BaseWidget`, `Canvas`(그리기: `batch`, `raise`, 아이콘), `Hooks`(Fabric API 에 등록하는 것), `Widgets`. 26.x 는 `BaseButton`·`Sounds` 도 판마다 한 벌이다 (26.3 과 26.4 의 바닐라 인수가 다르다).
  - 짝마다 한 벌: `BaseTooltip`, `Click`, `KeyPress`, `Keys` (`shared-1x/`, `shared-26/`). 1.x 의 `BaseButton`·`Sounds` 도 `shared-1x/` 에 있다.
  - 1.21.4·1.20.1·26.x 에 한 벌씩(`mod/`, `mod-1.20.1/`, `shared-26/`): `ContainerContents`, `Effects`, `Features`, `Game`, `Glyphs`, `HitboxRenderer`, `PackDownload`, `Packs`, `Sidebar`, `Stacks`, `WorldToScreen`.
- **새 코드를 둘 곳**: 공통 폴더에 쓴다 → 바닐라가 판마다 달라 쓸 수 없으면 `compat` 에 함수를 더한다 → 그래도 안 되는 것(믹스인 대부분)은 판 폴더나 짝 폴더에 둔다. 한 빌드의 두 소스 폴더에 같은 경로의 파일이 있으면 빌드가 실패한다.
- **Java 17**: 1.20.1 이 `release 17` 로 컴파일하므로 `shared/` 와 `shared-1x/` 는 Java 17 수준으로 쓴다. 1.21.4 는 `release 21` 이라 이것을 잡지 못한다. 그래서 `shared/` 나 `shared-1x/` 를 고치면 `mod-1.20.1` 도 빌드하고, `shared/` 를 고치면 넷을 모두 빌드한다. 게임 테스트 워크플로도 그 판이 쓰는 공통 폴더가 바뀌면 돈다 (`shared/` 는 넷 모두).

잰 것 (2026-12-19, `40e4044`. 본 코드 `src/main/java` 의 Java 파일을 `git ls-files` 로 셌다):

| 폴더 | Java 파일 | 그 가운데 믹스인 | 그 가운데 `compat` |
| --- | --- | --- | --- |
| `shared/` | 97 | 8 | 0 |
| `shared-1x/` | 28 | 17 | 6 |
| `shared-26/` | 58 | 36 | 15 |
| `mod/` (1.21.4) | 42 | 24 | 16 |
| `mod-1.20.1/` | 44 | 25 | 16 |
| `mod-26.3/` | 17 | 9 | 7 |
| `mod-26.4/` | 16 | 8 | 7 |
| 합계 | 302 | 127 | 67 |

2.4.0 에는 네 트리에 587개(믹스인 204개, 63,379 줄)였고 지금은 302개(28,087 줄)다. 한 빌드가 컴파일하는 본 코드는 1.21.4 가 167개, 1.20.1 이 169개, 26.3 이 172개, 26.4 가 171개이고, 판마다의 믹스인 수(49·50·53·52)는 그대로다. 게임 테스트(1.20.1 에 옮겨 둔 게임 테스트 API 74개 파일을 뺀 것)는 58,966 줄에서 31,428 줄이 됐다.

- **`shared/` 밖에 남은 것과 까닭** (짝 폴더 둘과 판 폴더 넷의 본 코드 205개):
  - 믹스인 119개: 대상(클래스, 메서드, 서술자, `@At` 의 자리)이 1.x 와 26.x 에서, 또는 판마다 다르다. 네 판에서 같은 8개만 `shared/` 에 있다 (같은데 두 벌인 것은 아래 "주석을 빼면 같은 파일").
  - `compat` 67개 (위).
  - 그 밖의 19개: `gui/PanelConfirmScreen`(네 벌. 바닐라 `ConfirmScreen` 을 이어서 `BaseScreen` 을 쓸 수 없고, 재정의하는 배경 메서드의 모양이 판마다 다르다), 1.20.1 의 `hud/HudLayers`(HUD 세 자리와 `HudRenderCallback`)와 `fastpack/ServerJoinKeeper`(1.20.1 의 서버 팩 클래스는 서버에 들어가고 나가는 것과 팩을 거절하는 것을 스스로 알지 못해서, 그 일이 일어나는 바닐라 코드의 믹스인이 여기로 알린다), 짝마다 한 벌인 `module/ChatCopyModule`, `module/ChatSearchModule`, `module/ScreenshotModule`, `util/ChatLineLookup`, `util/ImeControl`(채팅 줄 `GuiMessage` 의 패키지, 클릭 이벤트(26.x 는 `ClickEvent.OpenFile` 레코드), 창의 입력(GLFW 와 SDL) 등이 1.x 와 26.x 에서 다르다), 26.x 의 `util/KeyCodes`, 겉날개 스왑 `module/ElytraSwapModule`(`mod/` 와 `shared-26/`).
- **주석을 빼면 같은 파일**: 1.21.4 와 26.x 가 같고 1.20.1 은 다르거나 없는 14개가 `mod/` 와 `shared-26/` 에 한 벌씩 있다. 1.21.4·26.3·26.4 셋만 함께 쓰는 폴더가 없어서다: `compat/` 의 `Features`, `PackDownload`, `Packs`, `Sidebar`, `Stacks`, 믹스인 `ConnectScreenMixin`, `FilePackResourcesMixin`, `FontManagerMixin`, `FontSetMixin`, `FramerateLimitTrackerMixin`, `HttpUtilMixin`, `KeyBindsListKeyEntryMixin`, `ReloadableResourceManagerMixin`, `ServerPackManagerAccessor`. `compat/Sounds` 도 `shared-1x/` 와 `mod-26.3/` 의 것이 같다 (26.4 만 다르다). 한쪽을 고치면 다른 쪽도 같게 고친다. 특히 `PackDownload` 는 받은 팩을 바닐라와 똑같이 만들어야 하는 곳이다 (같은 폴더, 같은 이름, 같은 해시 검사, 같은 크기 제한).
- **겉날개 스왑**은 1.20.1 에 넣지 않는다 (사용자 결정, 4번 17). 공통 코드는 `compat/Features.elytraSwap()` 으로 모듈을 받고, 1.20.1 은 null 이라 모듈 목록에 들어가지 않는다.
- **동작이 바뀐 곳** (이 밖에 보이는 동작은 바꾸지 않았다). 1 과 2 는 26.4 에서 고친 색 화면의 코드(위 "2.4.0 의 모드"의 "26.4 의 마지막 입력")를 네 판이 함께 쓰게 되어 생겼다. 1.20.1·1.21.4·26.3 은 Enter 로 마지막 입력이 바뀌지 않아서 Enter 때의 마지막 입력도 함께 본다 (`ColorPickerScreen.keyDown`):
  1. 색상표의 색 칸을 마우스로 누른 뒤 초점을 옮기지 못하는 방향키를 누르고 Enter 를 치면, 1.20.1·1.21.4·26.3 도 26.4 처럼 [완료] 를 누른다 (전에는 그 색을 다시 골랐다).
  2. 글자칸을 마우스로 누르고 칸 안에서 방향키를 쓴 뒤 Enter 로 마치면 마지막 입력을 마우스로 되돌려서, 1.21.4·26.3 도 26.4 처럼 돌아간 화면이 첫 위젯에 초점을 두지 않는다 (1.20.1 바닐라는 원래 두지 않는다).
  3. 리소스팩 화면의 "완료"에서 읽혀 있는 팩과 고른 팩이 같은지 보는 `FastPack.samePacks` 가 네 판 모두 26.x 의 것(읽혀 있는 목록에서 이어지는 같은 id 를 한 팩으로 센다)이 됐다. 1.x 의 바닐라는 같은 id 를 이어서 읽지 않으므로, 답이 달라지는 것은 다른 모드가 그렇게 만들 때뿐이다.
- **기록 보기**: 공통 폴더로 옮긴 파일에 `git log --follow` 를 쓰면 git 이 옮기기 전의 여러 벌 가운데 하나를 골라 그 기록만 잇는다. 모든 벌의 기록은 `git log -- '*/src/main/java/io/github/lhj080902/cafeteria/<경로>'`, 1.21.4 의 기록만은 `git log -- mod/src/main/java/io/github/lhj080902/cafeteria/<경로>` 로 본다.
- **게임 테스트**: 네 판이 같은 검사와 도우미는 `shared/src/gametest` 의 `Checks`, `Inputs` 와 주제별 클래스(`HudTests`, `ScreenTests`, `ChatTests`, `ModuleTests`, `FastPackTests`, `WorldTests`)에, 짝 두 판이 같은 것은 짝 폴더의 `PairHelpers`, `TestKeys` 와 `PairHudTests`, `PairScreenTests`, `PairChatTests`, `PairModuleTests`, `PairFastPackTests`, `PairWorldTests` 에 있다. 26.x 의 `PackLoadingTest`·`ServerResourcePackTest` 도 `shared-26/` 에 있다. 판 폴더에는 `CafeteriaClientGameTest`(그 판의 `runTest`, 곧 부르는 차례와 그 판에만 남긴 검사. 1.21.4 는 49개, 1.20.1 은 31개, 26.3·26.4 는 4개씩이고 무엇을 왜 남겼는지는 파일 머리 주석에 있다), `TreeHelpers`(공통 검사가 부르는, 판마다 다른 도우미), 1.x 의 `PackLoadingTest`·`ServerResourcePackTest` 가 남았다. 1.20.1 에 옮겨 둔 게임 테스트 API 와 1.20.1 의 게임 테스트용 믹스인 둘(`HudLayersTestMixin`, `LivingEntityTestAccessor`)도 `mod-1.20.1/` 에 그대로 있다. 검사는 판마다의 `runTest` 가 불러야 돈다.
- **아직 겹치는 것** (나중에 정리한다): 1.x 의 `PackLoadingTest` 와 `ServerResourcePackTest` 는 판마다 한 벌이라, 1.21.4 와 1.20.1 이 같은 멤버가 20개와 62개 있다 (그 가운데 네 판이 같은 것은 17개와 55개).
- **확인한 것**: 옮기는 단계마다 네 판을 빌드하고, 만든 jar 를 옮기기 전의 jar 와 `tools/compare_jars.py` 로 견줘 달라진 항목은 하나씩 까닭을 확인했다. 게임 테스트는 이 PC 에서 돌리지 않고 CI 로 돌렸다: `5cdb419` 에서 네 워크플로(1.21.4, 1.20.1, 26.3, 26.4)가 모두 통과했고, 마지막 검토의 고침을 더한 `986f9d8` 에서도 모두 통과했다. 실제 Windows 의 게임에서는 확인하지 않았다.

### Ixeris 와 윈도우 입력기 (2.5.2)

한글 채팅은 게임 창의 윈도우 입력기를 떼어 두고(`ImmAssociateContextEx`) 한/영 키를 Cafeteria 가 받는다. 윈도우의 입력기 호출은 **창을 만든 스레드**에서 해야 듣는다. 다른 스레드에서 떼면 연결은 바뀌어도 창의 입력기가 따라오지 않아 한/영 키가 윈도우 입력기로 가고(GLFW 는 `VK_PROCESSKEY` 를 버린다) Cafeteria 는 받지 못한다. 한/영 맞추기(`ImmSetConversionStatus`)는 다른 스레드의 입력기 문맥이라 거절된다. 바닐라는 창의 스레드가 렌더 스레드라 문제가 없지만, **Ixeris** 는 창과 이벤트를 메인 스레드에 두고 게임을 "Render thread" 에서 돌린다 (받은 게임 로그: Ixeris 4.7.1 과 함께일 때 한/A 표시가 가끔 바뀌지 않았다. 창이 초점을 잃었다 되찾으면 맞춰져서 "됐다 안 됐다" 한다).

`util/WindowThread`(`shared/`)가 Ixeris 의 공개 API(`me.decce.ixeris.api.IxerisApi` 의 `isEnabled`·`isOnMainThread`·`runLaterOnMainThread`, 4.7.1 에서 확인)를 리플렉션으로 찾아 메인 스레드에 맡기고, 두 `ImeControl`(1.x 는 `shared-1x`, 26.x 는 `shared-26`)의 떼고 붙이기와 한/영 맞추기가 이것을 부른다. 읽기(`isKorean`)는 그대로 지금 스레드에서 한다. Ixeris 가 없거나 꺼져 있거나 API 가 달라지면 예전처럼 지금 스레드에서 한다. 창의 스레드를 따로 두는 다른 모드가 생기면 여기에 더한다. 실제 PC 에서는 사용자가 문제가 없어진 것 같다고 알려 줬다 (2026-12-24, 3번).

### 2.6.0 의 26.4.1: 폴더 하나에서 jar 둘

사용자 요청(2026-12-23): "지금 26.4.1 버전 나와서 26.4.1 버전도 만들어야할듯". 26.4 때의 결정(버전은 바꾸는 것이 아니라 따로 더한다)을 따라 26.4 를 그대로 두고 26.4.1 을 더했다. 설계와 계획은 저장소에 올리지 않았다.

- **바뀐 것이 거의 없다**: 26.4 → 26.4.1 은 클라이언트의 클래스 파일 56개(바깥 클래스 30개)가 바뀌고 1개(`ClearLevelChunkHeightmapsFix`, 월드의 DataFixer)가 늘었다. 모드가 쓰는 것은 그 가운데 셋(`Camera`, `Minecraft`, `Identifier`)이고 믹스인이 거는 자리는 그대로다. `mod-26.4/` 를 26.4.1 과 Fabric API `0.170.1+26.4.1` 로 빌드하면 만들어진 jar 가 26.4 의 것과 같다 (항목 221개. 다른 것은 `MANIFEST.MF` 와 `fabric.mod.json` 의 버전 글자뿐. `tools/compare_jars.py`).
- **폴더를 나누지 않았다**: `mod-26.4/` 가 Gradle 속성 `minecraft_version` 으로 고른다 (주지 않으면 26.4, `./gradlew build "-Pminecraft_version=26.4.1"` 이면 26.4.1. PowerShell 은 따옴표가 없으면 점에서 인수를 자른다). Fabric API 판은 `gradle.properties` 의 `fabric_api_version_<버전>` 이다. `fabric.mod.json` 의 `"minecraft": "~26.4"` 는 26.4.1 도 받는다. 나중에 26.4.1 에만 다른 코드가 필요해지면 그때 폴더를 나눈다. 두 jar 는 `mod-26.4/build/libs/` 에 함께 쌓이고, 런처의 `copy-mod.js` 가 `+<버전>.jar` 로 하나씩 고른다 (하나라도 없으면 어느 명령을 돌릴지 알리고 멈춘다).
- **런처의 버전 표**: 26.4 의 `versionJson` 고정값을 Mojang 이 지금 주는 것으로 올렸다. 에셋 색인의 id 가 두 버전 모두 `36` 이라 파일 하나(`assets/indexes/36.json`)를 함께 쓴다. 옛 고정값이면 두 버전을 오갈 때마다 색인을 다시 받고 인터넷이 없으면 켜지지 않는다. `constants.test.js` 가 두 버전의 색인이 같은 파일인지 실제 서버로 본다.
- **`options.txt`**: 데이터 버전은 5141 이고, 26.4 에서 늘어난 options DataFixer 는 없다. 키 이름도 같다.
- **옵티파인**: 26.4.1 도 정식판이 없다 (`null`). 옵티파인 프로필은 만들어 둘 수 있다.
- **게임 테스트**: `gametest-26.4.yml` 이 게임 작업 여섯을 두 버전으로 돌린다 (캐시 채우기까지 13개). 버전은 작업의 환경 변수 `ORG_GRADLE_PROJECT_minecraft_version` 으로 준다. 명령마다 `-P` 를 붙이면 하나를 빠뜨렸을 때 조용히 26.4 로 돈다. 로그의 모드 목록에 `minecraft <버전>` 이 있는지도 본다. 함께 올리는 Xaero's Minimap 26.6.4, World Map 1.47.5, Sodium 0.9.4 는 두 버전을 모두 받는 판이다.
- **26.4 프로필은 26.4 로 남는다** (프로필의 버전은 만든 뒤에 바꿀 수 없다. 5번 "2.0.0 의 런처: 프로필"). 옮기려면 26.4.1 프로필을 새로 만들고 설정과 모드를 가져온다.

### 2.6.0 의 런처: 계정 전환

사용자 요청(2026-12-19, 2026-12-23): "우리 런처에 계정 전환 추가". 1.3.0 에서는 계정을 하나만 두기로 했었다. 토큰을 붙여 넣는 로그인과 오프라인 로그인을 넣지 않는 결정은 그대로다.

- **저장** (`account.js`): `account.json` 은 `{ selected, accounts: [{ name, uuid, refreshToken: { encrypted } | null }] }` 이다. 2.5.3 까지의 모양(계정 하나 `{ name, uuid, refreshToken }`)은 계정 하나짜리 목록으로 읽고 다음에 쓸 때 새 모양이 된다. 그래서 업데이트해도 로그인이 이어지고, 거꾸로 2.5.3 이하로 내리면 새 모양을 읽지 못해 다시 로그인해야 한다. refresh 토큰은 계정마다 `safeStorage` 로 암호화한 것만 디스크에 쓰고, 암호화를 쓸 수 없으면 쓰지 않는다. 계정이 하나도 없으면 파일도 없다.
- **화면에 넘기는 것** (`publicView`): `{ loggedIn, id, name, expired?, accounts: [{ id, name, expired }] }`. `loggedIn` 은 선택한 계정을 지금 쓸 수 있다는 뜻이다. 화면은 계정을 id(uuid)로만 가리키고, 목록에 없는 id 는 `NO_ACCOUNT` 로 거절한다.
- **만료된 계정**은 토큰만 지우고 이름을 목록에 남긴다. 다른 계정으로 저절로 바꾸지 않는다 (엉뚱한 계정으로 서버에 들어가지 않게). 선택한 계정에서 로그아웃하면 남은 계정 가운데 쓸 수 있는 첫 계정(없으면 첫 계정)이 선택되고 화면이 그 이름을 알린다.
- **겹치는 일**: 계정 하나가 객체 하나다. 로그아웃하면 객체가 목록에서 빠지고 다시 로그인하면 새 객체로 바뀌므로, 갱신이 도는 사이에 로그아웃하거나 다시 로그인해도 늦게 끝난 갱신이 목록과 파일을 되돌리지 못한다. 갱신은 계정마다 한 번에 하나이고, 파일 쓰기는 한 줄로 서서 차례가 온 때의 목록을 쓴다. 접근 토큰은 계정마다 메모리에 기억해서 오갈 때 다시 받지 않는다. 전환이나 로그아웃을 파일에 쓰지 못하면(다른 프로그램이 파일을 잡고 있는 등) 바꾼 것을 되돌리고 오류를 낸다. 되돌리지 않으면 화면에는 바뀐 것으로 보이다가 런처를 다시 켜면 앞 계정으로 돌아간다.
- **로그인한 뒤에도 앞 계정으로 보이던 것** (1.9.1 부터 있던 문제): 화면의 `state.info.account = await …` 는 기다리기 전의 `state.info` 를 잡아 두고 거기에 적는다. 로그인 창이 닫히면 런처 창이 포커스를 받아 상태를 새로 받으므로(1.9.1 부터) 로그인 결과가 버려진 객체에 적히고, 왼쪽 아래는 창에 포커스가 다시 올 때까지 "로그인하지 않음"이나 앞 계정으로 남았다. 받은 값을 상수에 담은 뒤에 넣는다. 같은 꼴이던 설정 저장 두 곳도 고쳤고 `renderer-state.test.js` 가 다시 생기는 것을 막는다.
- **전환과 플레이**: 플레이를 준비하는 동안 `account:select` 는 `BUSY` 로 거절하고, 화면은 [계정 전환]·[로그아웃] 을 막는다. 켜져 있는 게임은 켤 때의 계정 그대로다. 로그인을 마치는 중에 플레이를 누르면 켜지 않고 알린다 (앞 계정으로 켜지거나 로그인 창이 또 떴다). 전환하거나 로그아웃하면 새 계정의 로그인을 미리 갱신해서 만료를 바로 알린다 (`refreshLoginInBackground`).
- **스킨 탭** (`skins.js`, `app.js` 의 `followAccount`): 쓰는 계정이 바뀌면 앞 계정의 스킨·망토와 고르던 것을 버리고 새로 받는다. 메인은 받은 프로필에 주인(계정 id)을 적어 두고 주인이 지금 계정일 때만 보여 준다. 적용은 누른 때의 계정으로 받은 토큰 하나로 끝내므로, 앞 일을 기다리거나 적용하는 중에 계정을 바꿔도 누른 때의 계정에 끝까지 적용된다. 스킨을 적용할 때 다른 스킨의 적용 기록(`appliedUrl`)을 모두 지우던 것을 **같은 그림의 기록만** 지우게 바꿨다: 모두 지우면 계정을 오갈 때마다 "이전 스킨"이 하나씩 늘어난다. 스킨 보관함은 모든 계정이 함께 쓴다.
- **계정 줄**: `renderAccount()` 가 그린다. 메뉴는 프로필 카드의 [⋯] 와 같은 `#popup-menu` 이고, `openMenu` 의 항목에 `checked` 를 주면 하나를 선택하는 항목이 된다 (●). 계정 줄에 버튼이 둘이 되면서 920x600 창에서 아래쪽 세 칸 버튼이 창 밖으로 나가서, 만료된 때는 "계정" 글자를 빼고 창 높이가 640 아래면 탭 단추를 조금 낮춘다.
- 하지 않은 것: 프로필마다 다른 계정, 두 계정으로 게임 두 개 켜기, 계정의 얼굴 그림.
- **확인**: 단위 테스트(`account.test.js`, `skins.test.js`)와 가짜 로그인 서버를 쓰는 Linux E2E 로만 봤다. 실제 계정 둘로는 해 보지 못했다 (4번 38).

### 2.6.0 의 런처: 설정 창의 프로필 선택

사용자 요청(2026-12-23): "설정에서 설정 가져오기에서는 프로필 선택 기능이 없던데 거기 추가해주고". 두 가지로 읽혀서(어느 프로필로 가져올지, 어느 프로필에서 가져올지) 비용이 작은 둘 다 넣었다.

- **적용할 프로필 칸** (`#settings-profile-picker`): 홈·내 모드·모드 찾기의 것과 같은 부품(`createProfilePicker`)이다. **선택은 런처 전체에서 하나다** (5번 "2.5.0 의 런처"의 결정): 여기서 바꾸면 홈의 프로필과 설정 창의 다른 항목(공유, 설치 복구, 폴더)도 따라 바뀐다. 설정 창에는 프로필 탭이 없으므로 목록 아래의 "프로필 관리"·"새 프로필"은 없다. 칸이 본문과 함께 굴러가므로, 펼칠 때 목록이 다 보이게 본문을 굴린다.
- **[다른 프로필에서 가져오기]**: 프로필 카드의 [⋯] → 설정 가져오기와 같은 창(`openSettingsImport`, `bindSettingsImportDialog`)을 설정 창 안에 띄운다. 프로필이 하나면 버튼이 없다.
- **Esc** 는 펼친 목록이나 열린 창만 닫는다. 그 밖에서는 예전처럼 저장하고 설정 창을 닫는다.
- **런처 창에 무엇이 떠 있어도 설정 창에서 프로필을 바꿀 수 있다** (예전에는 프로필을 바꾸는 곳이 런처 창뿐이라 대화상자가 뜨면 바꿀 수 없었다). 그래서 넷을 고쳤다: ① 모드팩 내보내기·가져오기 창은 프로필이 바뀌면 닫는다. 그대로 두면 창에 적힌 것과 다른 프로필을 내보내거나, 메인이 이미 잊은 파일을 적용하려다 오류가 난다. 내보내는 중이면 끝날 때까지 두고, 누른 때의 프로필을 내보낸다. ② 모드 삭제는 화면이 보던 프로필의 id 를 함께 보낸다. 확인이 떠 있는 동안 프로필이 바뀌면 다른 프로필의 같은 이름 파일을 지울 수 있었다. ③ 설정 창에서 모드를 가져오는 동안 런처 창의 모드 찾기로 같은 모드를 설치할 수 있어서, 파일을 놓기 직전에 받는 프로필의 모드를 다시 보고 그사이 들어온 것은 놓지 않는다 (두 벌이 되면 하나를 꺼도 그 모드가 켜져 있다). ④ 폴더를 읽을 수 없는 프로필이라 가져올 설정을 찾지 못했으면, 다른 프로필을 선택할 때 다시 찾는다.
- **권한**: 설정 창이 보낼 수 있는 요청(`PAGE_CHANNELS.settings`)에 `profiles:select`, `profiles:settingsSources`, `profiles:importSettings` 셋을 더했다. 프로필 만들기·편집·삭제와 이전 설정으로 되돌리기, 계정 요청은 런처 창만 보낼 수 있다.
- 프로필을 바꿔도 찾아 둔 다른 클라이언트의 설정 목록은 그대로 둔다 (다시 찾기는 PC 의 폴더를 훑는 일이다).

### 2.6.1 의 모드: Sodium 의 비디오 설정에서 게임이 꺼지던 것

- **무슨 일이었나**: Sodium 은 비디오 설정 화면을 열 때 설정 이름으로 검색 색인을 만든다 (`BigramSearchIndex.rebuildIndex`. 검색칸이 생긴 Sodium 0.8 부터다. 우리가 지원하는 버전 가운데서는 26.3 이상용 Sodium 에만 있다). 글자도 숫자도 없는 이름이 하나라도 있으면 거기서 예외가 난다: 기호뿐이면 `StringIndexOutOfBoundsException`, 빈 글이면 `IllegalStateException`. 게임은 클릭에서 난 예외를 로그에만 남기고 넘어가므로 버튼을 만들지 못한 화면이 남고, 다음 프레임에 그것을 그리다가 `applyButton` 이 null 이라며 꺼진다. **충돌 보고서에는 뒤의 것만 있다.** 앞의 것은 로그의 바로 앞줄 "Error executing task on Client" 에 있다.
- **어디서 온 이름인가**: 서버 리소스팩의 번역 파일이 `options.cutoutLeaves`(나뭇잎 너머 보임)를 그림 글자 하나(U+F5C1)로 바꿔 두었다. FastPack 이 그 팩을 남겨 두거나 게임을 켤 때 미리 불러오면 서버 밖에서도 그 이름이라, 타이틀 화면에서 눌러도 꺼졌다. Sodium 의 새 판(2026-12-24 의 26.4 용 최신 0.9.4 와 그 뒤의 베타)에도 고침이 없다.
- **고침**: `shared-26` 의 `SodiumSearchIndexMixin` 이 색인을 만들 때 그런 이름을 null 로 넘긴다. Sodium 은 이름이 null 이면 건너뛴다. 그 설정은 목록에 그대로 있고 검색으로만 찾을 수 없다 (찾을 글자가 없다). 다른 모드의 클래스를 고치는 첫 믹스인이라 `@Pseudo` 와 이름 문자열로 대상을 적는다: Sodium 의 구조가 바뀌면 붙지 않을 뿐이다 (`require = 0`).
- **Sodium 이 없을 때**: 믹스인 설정의 `plugin`(`shared-26` 의 `util/MixinPlugin`)이 Sodium 이 있을 때만 그 믹스인을 올린다. `@Pseudo` 만으로는 모자랐다: 게임은 켜지지만 Mixin 이 대상 클래스를 찾다가 `Error loading class: …/BigramSearchIndex (… ClassNotFoundException …)` 경고를 켤 때마다 로그에 남긴다. 게임 테스트는 모두 통과했고, 런처의 실행 확인(`launch-smoke` 의 "클래스·Java 버전 오류 없음")이 26.3 · 26.4 · 26.4.1 의 Fabric 칸에서 잡았다 (실행 `51378363839`). Mixin 은 대상 클래스를 읽기 전에 플러그인에 묻는다.
- **검사**: `testSodiumVideoSettings` (Sodium 과 함께 도는 작업만). 이름 넷을 그림 글자 · 밑줄 · 빈칸 · 빈 글로 바꾼 팩을 켜고 설정의 [비디오 설정] 을 누른다. 그 전까지 게임 테스트는 Sodium 의 비디오 설정을 한 번도 열어 보지 않았다. Sodium 을 올릴 때 이 검사가 떨어지면 믹스인의 대상(`rebuildIndex`, `TextSource.getText`)이 그대로 있는지부터 본다.
- **Sodium 개발자에게는 알리지 않았다** (사용자 결정 2026-12-24: "일단 놔두자").

### 2.6.1 의 모드: "포화도 바로 반영" 을 지움

- 사용자 요청이다 (작동하지 않는 더미로 알고 있었다). 배고픔을 다루는 것은 이 모듈(`saturation_estimate`, 1.8.8) 하나였고, 런처와 설치 파일에는 배고픔 관련 파일이 없다.
- **더미는 아니었다**: 서버가 알려 주지 않는 사이에 줄어드는 포화도를 계산해 내 `FoodData` 를 줄이던 것이라, AppleSkin 같은 모드의 포화도 표시만 움직이게 했고 혼자서는 화면에 보이는 것이 없었다. 지운 뒤로 그 표시는 서버가 알려 줄 때(배고픔 칸이 바뀌거나 포화도가 0 이 될 때)만 바뀐다. 1.8.8 전과 같다.
- 지운 것: `module/SaturationModule`, 믹스인 `LivingEntityMixin` · `PlayerMixin`(네 판)과 `ClientPacketListenerMixin`(1.21.4 와 26.x. 1.20.1 의 것은 FastPack 이 쓰므로 포화도 부분만), 번역 키, `testSaturationEstimate`. 쓰던 `cafeteria.json` 의 `saturation_estimate` 항목은 읽지 않고, 다음에 저장할 때 없어진다.

### 2.6.2 의 모드: 콤보·리치의 유지 시간과 [서버 목록] 버튼

- **유지 시간** (`HoldSetting`, 설정 id `hold_time`. `ComboHud.hold` 와 `ReachHud.hold` 가 하나씩 갖고 값은 따로 정한다): 사용자의 말은 "시간을 그냥 자기가 직접 정해서 원하는 시간만큼 (0.5초 부터 10초 / 10초 이후로 바를 옭기면, 무기한까지)" 이고, 리치 표시도 "똑같이" 하라고 했다. 마지막으로 때린 뒤 유지되는 시간이다. 리치는 그동안 떠 있고, **콤보는 떠 있기도 하고 이어지기도 한다** (2.6.3): 그 안에 다시 때리면 이어지고, 지나면 끊기며 숫자도 사라진다 (`CombatTracker.tick` 이 `Modules.COMBO.hold` 를 본다). 무기한이면 시간으로는 끊기지 않는다. 내가 맞으면 유지 시간과 상관없이 끊기지만, 화면은 세는 값(`combo()`)이 아니라 마지막으로 때렸을 때의 값(`lastCombo()`)을 그리므로 숫자는 유지 시간까지 남고, 그 뒤에 때리면 1 부터다. 지나서 끊긴 콤보는 유지 시간을 다시 늘려도 되살아나지 않는다 (둘을 함께 0 으로 한다). 2.6.2 에서는 세는 시간이 3초로 고정이어서(`COMBO_TIMEOUT_TICKS`), 짧게 정하면 이어지는 콤보의 숫자가 먼저 사라졌고 길게 정하면 떠 있는 숫자가 다음 타격에 1 로 돌아갔다. 기본은 둘 다 3초다. 아주 짧게(0.5초) 정하면 콤보가 거의 이어지지 않는다: 맞은 상대의 무적 시간이 0.5초(10틱)이고, 1.9 이후의 검은 다 휘두르는 데 0.6초가 넘게 걸린다.
- 무기한은 슬라이더의 마지막 칸이다: 10초의 다음 칸(10.5)을 무기한으로 읽고 글자도 그렇게 보인다 (`HoldSetting`). `cafeteria.json` 에는 10.5 로 저장된다. 한도를 늘리려면 `HoldSetting.FOREVER` 와 함께 저장된 10.5 의 뜻도 옮겨야 한다. 무기한이어도 월드(서버)에서 나가거나 다른 서버로 옮겨 가면 지운다 (`CombatTracker.reset`: 플레이어가 없는 틱과 `ClientPlayConnectionEvents.JOIN`). 1.20.2 부터는 프록시가 서버를 옮겨 줄 때 설정 단계를 거치느라 플레이어가 잠깐 없어지지만, 1.20.1 은 월드 안에서 로그인 패킷을 다시 받을 뿐이라 JOIN 이 필요하다. 1.20.1 에서 로그인 패킷 없이 리스폰 패킷만 보내는 프록시라면 지워지지 않는다 (차원 이동과 구별할 수 없다. 다음에 때리면 바뀐다). 같은 서버 안에서 월드나 차원을 옮길 때는 일부러 지우지 않는다: 싸움이 끝나고 로비로 보내져도 정한 시간 동안은 떠 있어야 한다.
- **[서버 목록]** (`PauseButtons.addSquare`): [Cafeteria] 와 같은 20x20 정사각형이고 글자는 "S" 다. 26.4 부터 바닐라 Esc 메뉴에 작은 버튼 줄(친구 등)이 생겨 묶음이 길어지면서, 묶음 바로 아래에 두던 [서버 목록] 이 [연결 끊기] 바로 밑으로 내려가 잘못 누르기 쉬웠다. Mod Menu 의 "모드" 버튼을 반으로 나누던 것(1.8.8, 그때의 사용자 요청)은 없앴다. 자리는 [게임으로 돌아가기] 의 오른쪽 → 한 칸 더 오른쪽 → 왼쪽 → 아랫줄의 같은 차례로, 보이는 다른 버튼과 겹치지 않는 첫 자리다. [Cafeteria] 를 먼저 놓으므로 보통은 C 다음이 S 다.
- 배치 화면: 옮길 수 없는 채팅창과 채팅 검색칸의 우클릭 메뉴에서 듣지 않는 앞뒤 차례 줄을 뺐고, 끌거나 크기를 바꾸거나 네모로 고르는 도중의 H 는 받지 않는다.
- 검사: `testCombat` 안의 `checkCombatHold`(때리고 나서 정한 시간마다 세는 콤보와 떠 있는 콤보, 떠 있는 리치), `testHoldSliders`(두 표시의 슬라이더 두 끝과 저장), `testCombatClearedAfterLeaving`, `testCombatClearedOnServerSwitch`(1.20.1 만. 월드 안에서 로그인 패킷을 다시 보낸다. **Xaero's World Map 이 있으면 건너뛴다**: 그 모드의 지도 스레드는 월드가 새로 만들어지면 저장 파일을 다시 읽으려고 서버 스레드에 일을 맡기고 기다리는데, 게임 테스트의 서버는 클라이언트와 한 걸음씩 맞춰 돌아서 그때 월드에서 나가면 셋이 서로를 기다린다. 임시 브랜치에서 되풀이해 스레드 상태로 확인했다: 서버 옮기기를 넣으면 다섯 작업 모두 여섯 번 안에 멈추고, 빼면 100번에 한 번도 멈추지 않았다, 실행 `51410061198`), `testPauseButtons`(창 크기 다섯, 다른 모드의 버튼), `testServerList`.

### 2.6.2 의 런처: 옛 업데이트 상태가 [재시작해서 설치] 를 숨기던 것

`state:get` 의 답은 업데이트 상태를 맨 끝에 읽어도, 답이 화면에 닿기 전에 확인이 끝나면 그 뒤에 보낸 `update` 알림이 먼저 닿을 수 있다. 그러면 옛 답이 새 상태를 덮어 사이드바의 버튼이 사라졌다 (E2E 가 가끔 여기서 실패해서 알았다). 메인이 상태가 바뀔 때마다 번호(`updateSeq`)를 올려 화면에 넘기는 것(`update` 알림, `state:get`, `update:check`)에 붙이고, 화면(`renderUpdate`)은 이미 받은 것보다 작은 번호를 버린다. 창이 막 열려 첫 답을 기다리는 동안 온 알림도 적어 두고 견준다 (`updater.test.js` 가 `renderUpdate` 를 가짜 화면 요소로 돌려 두 경우를 본다).

### 2.7.0 의 모드: 잠수크래프트 연동 내장 (`jamsucraft/`)

- **사용자의 결정 (2026-12-25)**: 따로 만들던 연동 모드 1.0.1 을 Cafeteria 안에 넣는다. 지원하는 다섯 버전 모두. 끄는 버튼 없이 늘 켜져 있다. [서버 목록](S) 은 [Cafeteria](C) 오른쪽이 아니라 아래로 내린다.
- jar 를 품지 않고 소스를 `shared/` 로 옮겼다 (화면이 Cafeteria 의 모양을 따르고 jar 하나로 끝난다). `core/` 는 원본 그대로이고 Cafeteria 에 맞춘 것은 `Jamsucraft`, `SafeScreen`, 바탕 그리기뿐이다. 우리 서버에 보내는 모드 버전은 연동의 버전(`Jamsucraft.VERSION`)이지 Cafeteria 의 버전이 아니다.
- **독립 모드와 함께 올라오면** 내장 쪽은 키도 등록하지 않고 쉰다. 토큰 파일과 단축키 이름이 같아서 연결과 정해 둔 키가 이어진다.
- **게임을 끌 때** 나왔다고 알리느라 길면 3초 걸린다. 실행 표지(`RunningMarker`)는 그 뒤에 지운다.
- **시험**: `JamsucraftTests`. 가짜 사이트로 연결·붙잡기(`testJamsucraft`), Esc 메뉴와 키(`testJamsucraftInGame`). 전용 서버에 드나드는 것(`testPlaying`)은 `serverpack` 작업의 마지막 실행이 부른다. 옮긴 단위 테스트는 `shared/src/test` 에 있다.

### 2.8.0 의 모드: 3D 모델 빨리 그리기 (모듈 `item_models`, `itemmodel/`, 26.x)

- **켜고 끄기**: `ItemModelsModule`(기본 꺼짐, 기타 탭). 묶음마다 `ItemModelWriter.begin` 이 모듈의 `isEnabled()`(전체 스위치 포함)를 보므로 끄면 다음 프레임부터 바닐라가 그리고, 풀어 둔 모델도 버린다. 시험판 모드가 있거나 Sodium 의 함수를 찾지 못하면 카드가 잠긴다. 1.x 에는 없다 (`Features.itemModels()` 가 null).
- **왜 느렸나**: 바닐라의 `ItemFeatureRenderer` 는 프레임마다 렌더 스레드에서 면을 하나씩 따라가며 꼭짓점을 쓴다 (`putBakedQuad`). 3D 리소스팩 서버는 무기·모자·가구가 모두 면이 많은 아이템 모델이라 프레임마다 수만~십수만 면이 된다. 그래픽카드가 아니라 CPU 한 코어가 막힌다. Sodium·Lithium·ImmediatelyFast·EntityCulling 을 모두 넣어도 이 시간은 거의 그대로였다.
- **어떻게**: `ItemFeatureRendererMixin` 이 묶음 하나(`buildGroup`)를 감싸고 아이템마다 `ItemModelWriter.submit` 에 넘긴다. 모델은 `UnpackedModel` 로 풀어 두고(`ModelCache`: 면 목록 객체를 열쇠로, 두 번째로 볼 때부터, 5초쯤 쓰지 않으면 버림), 버퍼 자리는 묶음마다 한 번에 얻고, 내용은 묶음이 끝날 때 한꺼번에 쓴다. 면이 4,000개를 넘으면 공용 스레드 풀과 나눠 쓰고, 렌더 스레드는 다른 스레드가 이미 집어 간 조각만 기다린다.
- **결과는 원래 방식과 바이트까지 같아야 한다.** 좌표는 `Matrix4f.transformPosition` 과 같은 차례의 `fma` 로 셈한다 (반짝임은 바닐라가 같은 자리에 다시 그리므로 끝자리만 달라도 깜빡인다). 모델을 처음 쓸 때 실제 `putBakedQuad` 와 한 번 맞춰 보고(`verify`), 다르면 그 모델은 계속 원래 방식으로 그린다.
- **Sodium** 은 `BufferBuilder.putBakedQuad` 를 자기 것으로 바꿔서 두 가지가 다르다: 법선(면의 방향이 아니라 진짜 기울기. 맞추지 않으면 돌려 놓은 부분의 밝기가 달라진다)과 움직이는 텍스처(그린 텍스처만 움직인다. 알리지 않으면 멈춘다). `SodiumBridge` 가 Sodium 의 함수를 이름으로 찾아 똑같이 한다. 찾지 못하면 빠른 길을 쓰지 않고 로그에 한 줄 남긴다. **Sodium 을 올릴 때 이 로그와 CI 의 sodium 작업을 본다.**
- **원래 방식으로 그리는 것**: 반짝이는 아이템, 발광 외곽선, 바뀔 수 있는 면 목록, 셰이더(Iris)를 켠 동안(꼭짓점 형식이 늘어난다).
- 믹스인 넷은 `mixin/itemmodel/` 에 있다. 시험판 모드(`cafeteria-fps-test`)가 함께 있으면 `MixinPlugin` 이 올리지 않는다.
- **재 본 것** (서버 로비, GTX 1660, Vulkan, 1920x1080, 시야 12, Sodium + Iris(셰이더 끔), 엔티티 846개, 프레임마다 17,289면): 98 → 143 FPS, 느린 1% 58 → 86, 모델 계산 3.68 → 0.87 ms. 이때는 히트박스 줄이기도 함께 켜고 껐다.
- **1.21.4 와 1.20.1 에는 없다**: 그 판들은 엔티티를 그리는 구조가 달라서 따로 만들어야 한다. 멀리 있는 3D 장식을 줄이는 것은 하지 않는다 (사용자 결정).
- 검사는 `ItemModelTest` (따로 있는 진입점, 26.x 의 모든 게임 작업에서 돈다). 셰이더를 켠 검사는 Iris 를 `-PextraMods` 로 줄 때만 돌고 CI 에는 없다. 히트박스는 `WorldTests.testHitbox`(네 판).

## 6. 버전 기록

| 버전 | 내용 |
| --- | --- |
| 1.0.0 | 모드(프리룩, 줌, 히트박스, FPS·CPS·핑·키스트로크 HUD, 설정 화면), 런처(설치, 모드 관리, Modrinth·CurseForge 검색·설치, 설정) |
| 1.1.0 | 풀브라이트 단축키, HUD 편집(맞춤·방향키·휠), 좌표·갑옷·포션·콤보·리치 HUD, 낮은 화염, 튜토리얼 끄기 / 런처: 직접 넣은 모드 아이콘, 설정 가져오기, 자동 업데이트 |
| 1.2.0 | 깨끗한 메뉴 배경, HUD 박스 선택, 채팅 시간, 무한 채팅, 스크린샷 [복사] 버튼, HUD 를 채팅 앞에 / 런처: 모드 업데이트 확인·교체 |
| 1.2.1 | 포션 효과 HUD 에 효과 아이콘, 바닐라 효과 아이콘 숨기기 옵션 |
| 1.2.2 | 줌하는 동안 손을 화면 아래로 내림 (기본 켜짐) |
| 1.3.0 | 런처: Microsoft 로그인(로그인 유지, 로그아웃), 공식 런처 없이 게임 바로 실행(게임 파일과 Java 21 자동 받기, 해시 검증), 설정의 "게임 실행 방식", Windows 에서 드러난 테스트 2건 수정. 모드 코드는 그대로(번호만 맞춤) |
| 1.4.0 | HUD 편집: 꼭짓점을 끌어 크기 조절(1% 단위), 타이틀·스코어보드·보스바 위치·크기, 채팅 배율. 안개 제거(거리·물속·용암 속). 런처 코드는 그대로(번호만 맞춤) |
| 1.5.0 | 모드: 인벤토리 HUD, 컨테이너 미리보기, 체력바, FastPack 내장(서버 리소스팩 유지, 나눠 받기, 변경 없이 완료 처리, 서버 팩 순서 변경), 멘션 알림, 게임 실행 표지 파일 / 런처: 내려받은 업데이트를 한가할 때 스스로 설치, 모드 프로필 내보내기·가져오기, Cafeteria 설정 공유, 내장 기능과 겹치는 모드(FastPack) 꺼 두기 / CI: 런처 단위 테스트와 E2E(`launcher.yml`), 서버 리소스팩 작업과 FastPack 잠김 작업(`gametest.yml`) |
| 1.6.0 | 모드: 오른쪽 Shift 는 HUD 배치 화면부터 열고 [설정]으로 모듈 목록(탭, 한 줄 3개), 전체 위치 초기화는 설정 안에서 확인을 거쳐, 배치 화면엔 선택 위치 초기화(R). 무한 채팅이 서버를 나갔다 들어와도 유지. 체력바 높이 조정 -3~+2. 런처 코드는 그대로(번호만 맞춤) |
| 1.6.1 | 모드: HUD 배치 화면의 [설정]·[완료]·선택 위치 초기화 버튼을 화면 아래(핫바를 가림)에서 위쪽 안내문 바로 아래로 옮김. 끄는 동안에는 숨기고, 버튼 자리에 놓인 HUD 요소는 버튼보다 먼저 잡힘. 런처 코드는 그대로(번호만 맞춤) |
| 1.7.0 | 모드: 포만도 표시, 탭 핑 숫자, 채팅 애니메이션, 한글 채팅(두벌식), 매크로, 백그라운드 절약, 비 입자 줄이기, 세부 설정의 [사용] 버튼, 사용자 지정 색상, 채팅 시간 줄바꿈 들여쓰기, 좌표 HUD 폭 맞춤, HUD 요소 위치 초기화를 우클릭 설정 안으로, 프리룩 보강(Entity#turn), SoupVisuals 와 겹치는 곳 양보(SoupCompat). 런처 코드는 그대로(번호만 맞춤) |
| 1.7.1 | 모드: 포만도 표시를 AppleSkin 모양으로(닭다리 모양 금색 테두리, 늘어날 포화도 미리보기, 음식 툴팁). 한글 채팅이 실제 키보드에서 낱자(ㅇㅏㄴ)로 나오던 것 수정(글자 키의 키 눌림이 조합을 끊었다), 한/영 키 스캔코드 추가와 알 수 없는 키 스캔코드 로그, 모든 입력칸의 한/A 표시. 매크로: Ctrl·Shift·Alt 조합 키, 편집 단축키(오른쪽 Ctrl), 명령어 자동완성. 런처 코드는 그대로(번호만 맞춤) |
| 1.8.0 | 모드: 한/영 키 전역 처리와 윈도우 입력기 끄기(한글 상태에서도 WASD), 시계 HUD(형식 직접 수정, 줄 바꿈, 기본 형식 버튼), 토글 달리기 유지, 빗줄기 양 줄이기, 색상 고르기를 색상 막대·큰 네모·불투명도 막대로, 포만도 미리보기 깜빡임 없앰. 런처: 스크린샷 탭(썸네일, 크게 보기, 창 밖으로 끌어 놓기, 폴더 열기), 프로필 가져오기의 "모든 파일" 필터와 끌어다 놓기 |
| 1.8.1 | 모드: 배치 화면에서 Delete 로 선택한 HUD 끄기. 런처: 스크린샷 탭에 최신순·오래된순 정렬과 쪽 번호 넘김("더 보기" 대신). 모드: 포만도 표시가 먹은 직후 바로 반영(바닐라는 서버의 "다 먹음" 알림을 받은 뒤 올려서 핑만큼 늦다. 클라이언트에서 다 먹는 틱을 알아채 먹은 뒤 값을 1.5초 동안 예측해 그린다) |
| 1.8.2 | 모드: SoupVisuals 기능이 켜졌다 꺼졌다 하던 것 수정. SoupVisuals 는 키를 정하지 않은 기능의 키를 -1 로 두고 같은 번호의 키가 오면 켜고 끄는데, 1.8.0 에서 윈도우 입력기를 끄면서 한/영 키가 -1(GLFW_KEY_UNKNOWN)로 들어와 기능이 전부 깜빡였다. `KeyboardHandlerFirstMixin`(우선순위 2000)이 한/영을 먼저 받아 바꾸고, -1 로 오는 한/영 신호와 SoupVisuals 가 있을 때의 -1 키는 넘기지 않는다. 런처 코드는 그대로(번호만 맞춤) |
| 1.8.3 | 모드: 줌 중 감도 낮춤이 SoupVisuals 와 함께일 때 먹지 않던 것 수정(SoupVisuals 가 `turnPlayer` 의 `LocalPlayer.turn` 호출을 감싸 직접 부르면서 우리 보정을 건너뛰었다. 보정을 `EntityMixin` 의 `Entity#turn` 인수로 옮겼다), 줌 전환 속도 설정(`zoom_speed`, 1~10, 기본 3. 전에는 고정으로 약 6 의 빠르기라 너무 빠르다고 함), 히트박스 켜기/끄기 키(`key.cafeteria.hitbox`, 기본은 정하지 않음, 누르면 핫바 위에 켜짐/꺼짐). 포만도 표시는 내 실제 포화도만 그린다 (사용자 요청). 1.8.1 의 "먹은 직후 예측"과 들고 있는 음식의 "늘어날 포화도" 테두리를 뺐다. 배고픔 칸 미리보기와 툴팁은 그대로. 런처 코드는 그대로(번호만 맞춤) |
| 1.8.4 | 모드: 포만도 표시(`food_info`) 제거 — 사용자가 AppleSkin 모드를 쓰기로 함 (바닐라 서버는 포화도를 배고픔 칸이 바뀔 때만 보내서 클라이언트만으로는 정확히 보일 수 없다. 리소스팩으로도 불가능). 모드 코드는 그대로(번호만 맞춤) |
| 1.8.5 | 런처: 스크린샷 지우기 (카드의 ×, 크게 보기의 지우기·Delete. 한 번 묻고 `shell.trashItem` 으로 휴지통에. 이름 검사는 `resolveScreenshot`). 모드 코드는 그대로(번호만 맞춤) |
| 1.8.6 | 한글 채팅: 쌍자음·ㅒ·ㅖ 를 `Screen.hasShiftDown()` 으로 정한다 (Caps Lock 이 켜져 있으면 Shift 없이 쌍자음이 들어갔다). `EditBoxMixin`. 글자 HUD 상자를 모두 지금 글자 폭에 맞춤 (`TextHudElement.fixedWidth` 기본값 false) |
| 1.8.11 | 한글 채팅을 표지판과 책과 깃펜(본문, 제목)에도 적용. 바닐라는 이 둘에 `EditBox` 가 아닌 `TextFieldHelper` 를 써서, 윈도우 입력기를 꺼 둔 상태로는 한글을 칠 수 없었다 (`TextFieldHelperMixin`, `BookEditScreenMixin`). 표지판·책 화면에는 한/A 표시가 없다. 런처 코드는 그대로(번호만 맞춤) |
| 2.0.0 | 런처: 프로필(버전 1.20.1·1.21.4·26.3 × 로더 Fabric·바닐라·옵티파인, 프로필마다 폴더), 옛 `.cafeteria` 를 `1.21.4 Fabric` 으로 옮기기, 클라이언트 설정 가져오기, 스크린샷 창 폴더 탐색, 프로필마다 FastPack 팩, 옵티파인(직접 받은 파일 확인), "모드 프로필" → "모드 묶음", Windows CI 실행 확인(`launch-smoke`). 모드: 핫바 빠른 변경, 겉날개 스왑. 26.3·1.20.1 의 Cafeteria 모드는 없음 (2.1.0 부터) |
| 2.1.0 | 모드: **26.3 판 Cafeteria 모드**(`mod-26.3/`, Java 25, Loom 1.19.7) — 2.0.0 까지의 `mod/` 기능 전부(핫바 빠른 변경, 겉날개 스왑 포함). 설정의 키 값은 GLFW 로 저장해 1.21.4 의 설정을 그대로 가져올 수 있다. 런처: 26.3 프로필에 `+26.3` jar 를 넣음(설치 파일에 jar 둘), `copy-mod.js` 가 두 jar 를 모두 요구, `VERSIONS['26.3'].cafeteria = true`. CI: `gametest.yml` 에 Gradle 캐시 채우기 작업(Maven Central 429 대비), `launcher.yml` 이 두 모드를 빌드. 1.20.1 의 Cafeteria 모드는 아직 없음 |
| 2.2.0 | 모드: **26.4 판 Cafeteria 모드**(`mod-26.4/`, `mod-26.3/` 의 `3a5261d` 를 복사, Java 25, Loom 1.19.7, Fabric API `0.169.3+26.4`) — 26.3 의 기능 전부. `Mth.clamp` 가 없어져 `util/MathUtil.clamp` 를 둠, 화면·위젯·HUD 의 그리기 서명이 `GuiGraphicsExtractor` 하나만 받는 것으로 바뀜, 믹스인 일곱 곳을 26.4 jar 에 맞춤(표지판 한글은 `EditBoxMixin` 이 받고 `TextFieldHelperMixin` 은 지움). 런처: 26.4 프로필에 `+26.4` jar 를 넣음(설치 파일에 jar 셋), `copy-mod.js` 가 세 jar 를 모두 요구, `VERSIONS['26.4']`(`cafeteria = true`, 옵티파인 없음). CI: `gametest-26.4.yml`, `launcher.yml` 이 모드를 셋 빌드하고 `launch-smoke` 열 칸. `mod/` 와 `mod-26.3/` 는 `mod_version` 만 올림 |
| 2.2.1 | 런처: **정식판이 없는 버전(26.3·26.4)의 옵티파인 프로필을 미리 만들 수 있음**(메인은 로더 `optifine` 을 모든 버전에서 받고, 플레이 등은 `OPTIFINE_UNSUPPORTED` 로 거절, 카드에 "정식판 대기 중". 정식판을 더하는 절차는 그대로), **모드 옮기기** — 다른 프로필에서 설정을 가져올 때 "모드" 도 함께 옮김(같은 버전은 파일 복사, 다른 버전은 Modrinth 에서 그 버전의 파일을 찾아 받음, 받는 쪽의 기존 모드는 건드리지 않음, Fabric 프로필끼리만), 다른 Minecraft 버전용 모드 묶음도 적용, **다른 버전끼리 설정 가져오기 고침**(합친 파일을 받는 게임의 데이터 버전으로 적고 가져오는 줄을 그 형식으로, 옛 형식의 받는 쪽 줄은 그 게임이 읽을 때처럼 먼저 올림, 키 이름을 받는 버전의 이름표로, 받는 버전에 없는 키는 옮기지 않고 알림). 모드: 26.4 에서 표지판 줄이 꽉 찼을 때 한글을 이어 입력하면 마지막 글자가 덮어써지던 것을 고침(`EditBoxMixin`). 1.20.1 Cafeteria 모드는 2.3.0 으로 미룸 (사용자 결정 2026-12-11). `mod/`, `mod-26.3/`, `mod-26.4/` 는 `mod_version` 을 2.2.1 로 올림 |
| 2.5.0 | 모드(네 트리): **공통 코드 합치기**(`shared/`·`shared-1x/`·`shared-26/` 와 `compat` 패키지. 보이는 동작은 그대로이고 색 화면의 Enter 두 경우와 `FastPack.samePacks` 만 네 판이 같아졌다), **갑옷 HUD 의 내구도 게이지와 왼손**(바닐라의 아이템 꾸밈, "손에 든 아이템" 이 두 손). 런처: **말과 배치 정리**(선택·삭제·추가·업데이트·모드팩·가져올/적용할 프로필, 설명 한 줄), 프로필 카드는 [플레이]·[⋯], 내 모드·모드 찾기의 프로필 선택 칸, 설정의 폴더 칸과 [변경 취소], 매크로 문구 안내, 켜 둔 동안 한 시간마다 새 버전 확인(스스로 다시 시작하지 않음), 누른 것에 대한 짧은 움직임, 낱말 가운데에서 줄 바꾸지 않기. 인게임 화면 정리는 2.5.1 로 미뤘다 |
| 2.5.1 | 모드(네 트리): **인게임 화면 정리** (HUD 배치 화면의 앞뒤 차례(우클릭 메뉴 [세부 설정]·[맨 앞으로 가져오기]·[맨 뒤로 보내기], PageUp·PageDown)와 조작법 판(H), [+ 추가] 를 뺀 같은 폭의 [설정]·[조작법]·[완료], 한 줄에 설정 하나인 세부 설정 화면, 기능 목록의 스위치와 칸 폭, 0.2초 이하의 짧은 움직임) |
| 2.5.2 | 모드(네 트리): Ixeris 와 함께일 때 윈도우 입력기를 게임 창의 스레드에서 다룬다 (한/영 키를 눌러도 한/A 표시가 가끔 바뀌지 않던 것) |
| 2.5.3 | 모드(네 트리): Esc 메뉴의 [Cafeteria] 를 [게임으로 돌아가기] 오른쪽의 작은 정사각형으로 옮김 (맨 아래 버튼을 잘못 누르던 것) |
| 2.6.0 | 모드: **26.4.1 판** (`mod-26.4/` 가 `minecraft_version` 속성으로 26.4 와 26.4.1 의 jar 를 하나씩 만든다. 코드는 같다). 런처: 26.4.1 프로필(`VERSIONS['26.4.1']`, 설치 파일에 jar 다섯, 옵티파인 없음), 26.4 의 `versionJson` 고정값 올림, **계정 전환**(`account.json` 에 계정 여럿, 만료된 계정은 이름을 남김, 스킨 탭이 계정을 따라감), 설정 창의 설정 가져오기에 **적용할 프로필 칸**과 [다른 프로필에서 가져오기]. CI: `gametest-26.4.yml` 이 두 버전으로 13개 작업, `launch-smoke` 열두 칸 |
| 2.7.0 | 모드(모두): 잠수크래프트 연동 내장(`jamsucraft/`), Esc 메뉴의 [서버 목록] 을 [Cafeteria] 바로 아래로. 런처: `SUPERSEDED_MOD_IDS` 에 `jamsucraft` |
| 2.7.1 | 모드(모두): 화면 밖에 있는 체력바와 글자(서버 리소스팩의 글자 셰이더가 그것을 화면 안의 가로줄로 그렸다), 카메라 바로 앞 0.5칸 안의 체력바를 그리지 않음. 런처는 번호만 |
| 2.8.0 | 모드(26.3 · 26.4 · 26.4.1): **3D 모델 빨리 그리기**(모듈 `item_models`, 기본 꺼짐. `itemmodel/`). 모드(모두): 히트박스의 "장식 제외"(`hitbox_skip_decorations`, 기본 켜짐: 디스플레이·interaction·marker·크기 없는 상자). 런처: `SUPERSEDED_MOD_IDS` 에 `cafeteria-fps-test` (아직 릴리스하지 않음) |
| 2.6.3 | 모드(모두): 콤보가 이어지는 시간도 콤보 HUD 의 유지 시간(`hold_time`)을 따라감 (전에는 3초로 고정). 런처는 번호만 |
| 2.6.2 | 모드(모두): 콤보와 리치 HUD 의 유지 시간(`hold_time`, 0.5~10초와 무기한), Esc 메뉴의 [서버 목록] 도 [게임으로 돌아가기] 오른쪽의 작은 정사각형(글자 "S"), 배치 화면의 채팅창·채팅 검색칸 메뉴에서 앞뒤 차례 줄 뺌, 끄는 중의 H 는 받지 않음. 런처: 옛 업데이트 상태가 [재시작해서 설치] 를 숨기던 것 고침 |
| 2.6.1 | 모드(26.3 · 26.4 · 26.4.1): Sodium 과 함께일 때 비디오 설정에서 게임이 꺼지던 것 고침 (서버 리소스팩이 설정 이름을 그림 글자로 바꿔 둔 때. `SodiumSearchIndexMixin`). 모드(모두): "포화도 바로 반영"(`saturation_estimate`) 삭제 (사용자 요청). 런처는 번호만 |
| 2.4.0 | 모드(네 트리): **전체 스위치**(목록 화면의 [Cafeteria: 켜짐], 저장된 값은 그대로), 화면 모양과 편의성(카드의 켜짐·꺼짐 글자와 바로 켜고 끄기, 창 폭에 맞는 칸 수, 탭 이동 단축키, 세부·매크로·색 화면의 공통 틀, 설정마다 설명, 방향키·휠, 키 겹침과 "키 없음" 표시, 매크로 겹침·자동완성 자리·한 번 더 눌러 삭제, 색 코드 입력), 배치 화면(되돌리기, [+ 추가], 이름 보기, 조작법 접기), Esc 메뉴의 [Cafeteria]·[서버 목록] 자리, 처음 쓰는 사람에게 메뉴 키 안내, 스코어보드·보스바 숨기기, 갑옷 HUD 기본 자리(핫바 오른쪽), HUD 모아 그리기, 채팅 크기·검색의 멈칫거림 줄임. 런처: **Cafeteria 모드 켜고 끄기**, 내 모드 찾기·거르기·한꺼번에 켜고 끄기, 다른 버전용 모드 표시, 지우기는 휴지통으로, 프로필 카드의 [플레이], 남은 시간과 작업 표시줄, 알림 모양, 스크린샷 복사·여러 장 지우기, 로그인 미리 갱신, 빠른 시작 |
| 2.3.1 | 모드(네 트리): **서버 리소스팩 적용이 느리던 것 고침** — zip 항목 색인, 글꼴 공급자 고르기, 아틀라스 줄이기(1.21.4·1.20.1), 다른 서버로 갈 때 다시 읽기 두 번을 한 번(같은 팩이면 0번)으로, 적용에 20초 넘게 걸린 팩은 켤 때 미리 불러오지 않음, 걸린 시간을 로그와 채팅으로. 새 검사 `PackLoadingTest`, 서버 리소스팩 작업은 게임을 일곱 번 켬. 런처: 홈의 알림을 플레이 줄 위로 올림 |
| 2.3.0 | 모드: **1.20.1 판 Cafeteria 모드**(`mod-1.20.1/`, `mod/` 의 `f28ce3a` 를 복사, Java 17 대상(Gradle 은 JDK 21), Loom 1.13.6, Fabric API `0.92.13+1.20.1`) — 1.21.4 의 기능 전부, 겉날개 스왑만 없음. 1.20.1 용 Fabric API 에 없는 게임 테스트 API(`fabric-client-gametest-api-v1` 4.1.1)를 테스트 모드에 옮겨 넣음, HUD 는 `Gui.render` 의 세 자리에서 그리고 주입이 안 붙으면 `HudRenderCallback` 이 대신 그림, 멘션 알림은 `ChatListenerMixin`, FastPack 은 서버 팩 하나, "배경 흐림"은 쓸 수 없음. 런처: 1.20.1 프로필에 `+1.20.1` jar 를 넣음(설치 파일에 jar 넷), `copy-mod.js` 가 네 jar 를 모두 요구, `VERSIONS['1.20.1'].cafeteria = true`, 1.20.1 프로필의 독립 FastPack 도 꺼짐, 새 프로필 창의 기본 버전은 1.21.4 그대로. CI: `gametest-1.20.1.yml`(캐시 채우기 + 게임 작업 여섯), `launcher.yml` 이 네 모드를 빌드 |
| 1.9.1 | 모드: 키가 있는 모듈(채팅 검색·줌·프리룩·풀브라이트·히트박스·매크로)의 세부 설정 화면 맨 위에 키 버튼(조작 설정과 같은 키, 바로 저장, Esc 는 키 없음, 마우스 가운데·옆 버튼, 겹치면 빨간 [ ] 와 툴팁, "기본값으로"가 키도 되돌림). 오른쪽 Shift 배치 화면에서 채팅 검색칸 옮기기(크기 바꾸기·Delete 없음, 우클릭은 채팅 검색 설정, 채팅창 안의 손잡이도 그대로). 배치 화면의 [설정]·[완료] 버튼과 걸친 HUD 요소는 버튼 밖으로 잡을 곳(6x6)이 남으면 버튼 아래, 남지 않으면 1.6.1 처럼 버튼 위. 런처: 스크린샷·패치노트·설정을 따로 뜨는 창으로(`page-windows.js`, 페이지 창은 목록에 있는 요청만), 공식 런처에 등록한 스킨 가져오기(`importOfficial`), 저장하지 않은 설정 창이 있으면 플레이·업데이트 설치를 미루고 설정 창을 보여 줌. 2026-12-05 릴리스 |
| 1.9.0 | 모드: 채팅 검색(`chat_search`, 기본 키 Y). 런처: 스킨 탭(보관함, 3D 미리보기, 클래식·슬림, 망토, 적용), 패치노트(홈에 최근 것, 페이지), 설정 페이지(저장·되돌리기·기본값, 초안 모델), 사이드바 아래 구성 변경(계정 줄, 버전, 스크린샷·패치노트·설정의 세 칸 버튼), 스크린샷·패치노트·설정을 별도 창이 아닌 페이지로. 설정 저장을 원자적으로. 2026-12-05 릴리스 |
| 1.8.12 | 한글 채팅이 다른 모드의 기본 입력칸에서도 제대로 저장되게(Xaero 웨이포인트 이름이 "한글" → "한" 으로 저장되던 것). 입력칸을 직접 만든 모드 화면은 윈도우 한글 입력기에 맡김. 새 모듈 채팅 복사(`chat_copy`, Ctrl+좌클릭). `<` 뒤 네모 글자는 서버가 넣는 U+200B 라서 고치지 않음(사용자 결정). 런처 코드는 그대로(번호만 맞춤) |
| 1.8.10 | 채팅 애니메이션: 채팅을 위로 올려 보는 중(`chatScrollbarPos` > 0)에는 새 줄이 와도 밀어 올리지 않음 (다른 사람이 채팅할 때마다 위아래로 흔들렸다) |
| 1.8.9 | 음식 배고픔 미리보기 내장 리소스팩 제거 (사용자 요청). 어느 서버의 팩이 기본 글꼴의 U+E2F0~ 을 칭호 아이콘에 써서, 우리 팩의 U+E2F1·E2F2 닭다리가 닉네임 옆 칭호를 덮었다. 다시 만들 일이 있으면 기본 글꼴의 사설 영역(U+E000~F8FF)은 피할 것 |
| 1.8.8 | 포화도 바로 반영(`saturation_estimate`): 서버가 알려 주지 않는 사이의 포화도 감소를 클라이언트가 계산해 내 `FoodData` 에 직접 반영 (AppleSkin 표시가 멈춰 있던 것). 서버 목록 버튼을 Mod Menu "모드" 버튼을 반으로 나눈 자리로 |
| 1.8.7 | 매크로: 마우스 가운데·엄지 버튼을 매크로 키로 (`Macro.mouse`, `MacroModule.onMousePressed` 를 `MouseHandlerMixin` 이 부름, 편집 화면은 키를 기다릴 때 버튼 2 이상을 받음). 왼쪽·오른쪽 버튼은 받지 않는다. 게임 중 서버 목록 (Esc 메뉴 → 서버 목록 → 고르면 나와서 바로 접속). 음식 배고픔 미리보기 내장 리소스팩 (항상 켜짐, 순서만 바꿈) |

## 7. 로컬에서 시작하기

필요한 것: Git, JDK 21, Node.js 22 이상. 릴리스까지 하려면 GitHub CLI(`gh`).

```bash
git clone https://github.com/lhj080902/cafeteria
```

```bash
cd cafeteria
```

```bash
claude
```

처음 빌드할 때 Gradle 이 Minecraft 와 라이브러리를 내려받으므로 시간이 걸린다. Windows 에서는 게임 테스트가 실제 게임 창을 띄운다.
