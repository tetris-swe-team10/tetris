# AI 대전 (도전 과제 · 컴퓨터 대전)

> 작성 2026-11-25 · 담당 A · 브랜치 `feature/ai-versus`. 3차 요구사항의 **도전 과제(컴퓨터 대전)**라서 이 브랜치에서만 진행하고 main에 병합하지 않는다(팀 규칙: [req3-roles.md](coordination/req3-roles.md)).

같은 PC 대전 화면에서 2P를 키보드 대신 AI가 조작한다. 시작 메뉴의 **AI 대전**에서 난이도를 고르면 시작한다. 규칙은 일반 모드·Normal 낙하 속도로 고정이며 공격 전달·승패는 같은 PC 대전과 같다.

## 난이도

| 난이도 | 키 입력 간격 | 실수(최선 대신 상위 3곳 중 선택) |
| --- | --- | --- |
| Easy | 450ms | 35% |
| Normal | 220ms | 10% |
| Hard | 80ms | 0% |

간격은 이동·회전·하드 드롭 키 하나를 누르는 시간이다. 블록마다 계획을 한 번 세우고(회전 → 좌우 이동 → 하드 드롭) 키를 하나씩 누른다.

## 판단 방식 (학습 없음)

`PlacementPlanner`가 현재 블록의 모든 회전·열을 시뮬레이션해 점수를 매긴다.

`점수 = 0.76×지운 줄 − 0.51×전체 높이 − 0.36×구멍 − 0.18×울퉁불퉁함`

데이터나 학습 과정 없이 고정 가중치만 쓴다. Hold와 다음 블록은 고려하지 않는다(더 강하게 만들려면 다음 블록까지 탐색).

## 코드

- `game/versus/AiLevel`, `PlacementPlanner`, `VersusAi` — JavaFX에 의존하지 않는다.
- `LocalVersusView.setAi` — AI 쪽 키보드 입력을 무시하고 프레임마다 `VersusAi.update`를 호출한다.
- `AppController.showAiVersusSelection` — 난이도 선택 후 대전 시작. `StartMenuAction.AI_VERSUS` 버튼.

## 검증 (선별 실행)

`VersusAiTest` 5개(계획 선택, O 블록 중복 회전 제거, Hard가 60초에 약 50줄을 지움, Easy가 Hard보다 적게 지움, 일시정지 중 무동작)와 `LocalVersusViewTest`(AI 쪽 키 무시·스스로 플레이)를 돌렸다. 전체 테스트·커버리지는 측정하지 않았다. 사람이 직접 AI와 대전해 난이도 체감을 확인하지는 않았다.

## demo-main 이식 (2026-12-01)
도전 과제 기능이라 **main에는 병합하지 않고 demo-main에만** 둔다. 11-26의 `feature/ai-versus`(PR #97, 닫힘)를 최신 demo-main 위로 다시 얹었다.
- 시작 메뉴에 「AI 대전」이 더해져 버튼이 8개가 됐다. 메뉴 판은 같은 372px 안에 들어가도록 버튼 높이 36·간격 44로 줄였다(`StartScreen`).
- 난이도 선택 창(`ChoiceDialog`)에는 `dialog.css`의 게임 테마를 붙였지만 대화상자 모양이라 Final v2 화면과는 다르다.
- 대전 화면의 음량·화면 흔들림·종료 후 배경음 정지는 일반 같은 PC 대전과 같게 연결했다.

