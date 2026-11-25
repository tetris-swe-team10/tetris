# V12 Wall Siege 디자인 적용

> 작성 2026-11-25 · 브랜치 `feature/wall-siege-theme` · 시안: Figma 「SeoulTech Tetris · 3 Screen Demo」의 `V12 · Wall Siege` 섹션(A 메뉴 / B 1인 게임 / C 같은 PC 대전 / D P2P 연결 / E P2P 게임). 서현(C)이 금요일까지 개발하지 못해 혜원·수연이 나누어 적용한다. 1인 게임 틀은 **B4 몰입형 미니멀**로 정했다.

## 공통 기반 (이 PR)

| 항목 | 위치 |
| --- | --- |
| 색·부품 CSS 값(배경 `#120c0a`, 패널 `rgba(26,20,17,.92)`, 테두리 `#6a5240`, 금색 `#e0b060`, 붉은색 `#8e2418`, 버튼 `#2a211c`, 글자 `#f2e6d0`) | `wall-siege.css` (`.ws` 클래스 아래 `-ws-*` 값과 `.ws-panel`·`.ws-button`) |
| 표시 글꼴 **Black Han Sans**(제목·큰 버튼), 본문은 기존 Noto Sans KR | `fonts/BlackHanSans-Regular.ttf`, 라이선스 `fonts/OFL-BlackHanSans.txt`(SIL OFL 1.1), `AppFonts.DISPLAY_FAMILY` |
| 하늘·성벽·로고 이미지(시안의 이미지 원본) | `wallsiege/bg-dusk-sky.png`, `wall-front.png`, `logo-tetris.png` |

- 시안 화면은 960×640 기준 좌표를 그대로 쓰고 창 크기에 맞춰 통째로 줄이고 늘린다(스크롤 없음). **`ui/DesignStage`를 쓰면 된다**: `layer(...)`는 시안 좌표로 배치해 함께 확대·축소되는 층, `fullBleed(...)`는 창 전체를 덮는 배경(성벽·어둡게 가림). `StartScreen`·`ModeSelectionScreen`이 예시다.
- `fonts.css`의 `*` 규칙이 CSS 파일의 글꼴 지정보다 우선하므로, 표시 글꼴은 기존 화면처럼 노드에 인라인(`-fx-font-family`)으로 지정한다.
- JavaFX는 SVG 이미지를 읽지 못한다. 시안의 리벳(SVG)은 같은 색의 원으로 그렸다.
- 시안의 **메인 비주얼 이미지**(`wallsiege/menu-visual.png`, 거인 그림)는 시작 화면 오른쪽 슬롯(402,0 · 600×524)에 14.62도 기울여 넣었고 성벽이 그 앞을 가린다. 이 그림은 외부 작품의 장면으로 보인다. 저장소를 비공개로 두고 팀이 사용하기로 했으며, **저장소를 공개하거나 배포 ZIP을 제출·공유하기 전에 다시 확인한다.**

## 적용 현황

| 시안 | 상태 | 담당 |
| --- | --- | --- |
| A1 시작 메뉴 | 적용(이 PR). 메뉴 순서를 시안대로 게임 시작 → 같은 PC 대전 → P2P 대전 → 스코어보드 → 설정 → 게임 종료로 바꿨다 | 혜원 |
| A2 1인 모드 선택 | 적용(이 PR). 난이도를 이 화면의 EASY/NORMAL/HARD 칩으로 고르고(↑ ↓ 키도 가능), 두 모드가 같은 난이도를 쓴다. 예전 「난이도 선택」 팝업은 없어졌다. 아이템 칸은 시안의 「PNG」 자리 표시 대신 아이템 글자(E·B·K·L·W)를 보여 준다 | 혜원 |
| A3~A4, B4, C1~C4 | 미적용 | 혜원(제안) |
| D1~D4, E1~E4 | 미적용 | 수연(제안) |
| F 캐릭터 | 이번 범위 아님 | - |

## 검증 (선별 실행)
`StartScreenLayoutTest`(여러 창 크기에서 메뉴가 화면 안에 있음), `AppFontsViewTest`(표시·본문 글꼴 적용), `ModeSelectionLayoutTest`(모든 크기에서 버튼이 화면 안·스크롤 없음, 키·칩으로 모드·난이도 선택), `GameFlowTest`(시작 → 모드 선택 → 게임)를 돌렸다. 전체 테스트·커버리지는 측정하지 않았다. 시작 화면을 이미지로 렌더링해 시안과 대조했다.
