# main 요구사항 충족 현황 (한 장 표)

> 작성 2026-11-29 · A(혜원)/Claude · 기준: `origin/main` `a3db910` · **main만 본다.** demo-main 전용 기능(상점·채팅·공격 연출·프로필·전용 서버 등)은 포함하지 않는다.
> 이 표는 코드와 테스트 **파일이 main에 있는지**를 읽어 만든 것이다. 이번에 테스트·커버리지·패키징을 새로 돌리지 않았고(최종 측정은 기능이 끝났다고 정한 뒤), 게임을 직접 플레이해 확인하지도 않았다.
> 항목 번호는 [시연 점검표](tasks/demo-checklist.md)와 같다. 점검표는 2026-11-24 기준 이력이라 P2P 등 상태가 낡았으므로, **현재 상태는 이 문서를 본다.**
> 요구사항 원문(교수님 PDF)을 이번에 다시 읽지는 않았다. 저장소의 전사본·점검표 기준이며, 원문과 다르면 원문이 우선이다.

## 표기

- ✅ 구현과 테스트 파일이 main에 있다. (직접 플레이한 시연은 아님)
- ⏳ 구현은 main에 있으나 평가 때 보여 줄 **실측·시연·재측정·범위 확인**이 남았다.
- ❌ main에서 구현이나 증거를 찾지 못했다.

## 요약

- ✅: 1~5장 전체(2-12·2-13 포함), 7장 전체, 8장 구현(8-24 제외), 6-7~6-14, 6-16~6-19.
- ⏳: 6-1, 6-2·6-3, 6-6, 6-15, 8-24~8-28(실측).
- ❌: 6-4·6-5(최소 사양 환경 측정 결과 없음. 방법과 한계는 [min-spec-measurement.md](min-spec-measurement.md)).

## 1. 시작 메뉴 (1-1~1-10, 3차 1-2)

| 번호 | 확인할 것 | 상태 | main 근거 |
| --- | --- | --- | --- |
| 1-1~1-6 | 게임 이름, 게임 시작·아이템 모드·설정·스코어보드·종료 | ✅ | `StartScreen`, `StartMenuAction`, `ModeSelectionScreen` |
| 1-7~1-9 | 키보드 이동, Enter 선택, 사용 가능 키 안내 | ✅ | `MenuKeyBindings`, `MenuSelectionModel`, `StartScreenLayoutTest` |
| 1-10 | 메뉴 추가가 쉬운 구조 | ✅ | `StartMenuAction`(enum) |
| 3차 1-2 | 시작 메뉴에서 P2P 대전 | ✅ | `StartMenuAction`, `screen/p2p/*` (11-24 점검표의 "PR 대기"는 해결됨) |

## 2. 테트리스 게임 (2-1~2-31)

| 번호 | 확인할 것 | 상태 | main 근거 |
| --- | --- | --- | --- |
| 2-1~2-6 | 20×10 보드, NEXT, 점수 갱신, 삭제 줄 표시 | ✅ | `Board`, `GameView`, `CanvasBoardRenderer` |
| 2-7~2-11 | 자동 낙하, 가속, 좌우·아래·회전·하드드롭 | ✅ | `GameEngine`, `GameEngineTest`, `ScoringDifficultyTest.difficultyChangesSpeedAtFiveLinesAndKeepsTheMinimum` |
| 2-12·2-13 | 초당 3회 이하 입력 모두 반영, 지연 1초 미만 | ✅ | `GameKeyInput`, `GameLoop`, `InputPerformanceTest`, `InputLatencyUiTest` |
| 2-14~2-16 | 일시정지·재개, 정지 중 종료 방법 | ✅ | ESC → `PauseSettingsPane` |
| 2-17~2-21 | 7종 블록, 난이도별 I 확률(Easy +20%·Hard −20%) | ✅ | `TetrominoType`, `Difficulty`(가중치 다른 블럭 10일 때 I 12/10/8, I 확률 Easy 16.67%, Normal 14.29%, Hard 11.76%), `WeightedPieceGenerator`. #127의 실제 확률 ±20%를 PDF 예시 가중치로 되돌림(D-022, #241) |
| 2-22~2-24 | 블록별 색, 비슷한 모양 대비, 색맹 모드 | ✅ | `BlockPalette`, `BlockPattern`, `BlockPaletteTest` |
| 2-25~2-28 | 1칸당 점수, 자동/수동 동일, 가속 시 추가 점수 | ✅ | `StandardScoringPolicy`, `ScoringDifficultyTest`, `StandardScoringPolicyTest`. #127에서 "선택한 시작 속도 대비 실제 가속"으로 고침 |
| 2-29~2-31 | 막히면 종료, 스코어보드 표시, 닫으면 메뉴/종료 | ✅ | `GameOverView`, `GameFlowTest` |

## 3. 스코어보드 (3-1~3-7)

| 번호 | 확인할 것 | 상태 | main 근거 |
| --- | --- | --- | --- |
| 3-1~3-4 | 점수 내림차순, 상위 10개, 난이도·모드 구분 | ✅ | `ScoreboardManager`(MAX_RECORDS=10), `ScoreboardGroupsTest` |
| 3-5~3-7 | 순위 안이면 이름 입력, 방금 기록 강조, 재실행 후 유지 | ✅ | `GameOverView`, `ScoreboardView`, `ScoreboardManagerTest` |

## 4. 설정 (4-1~4-6)

| 번호 | 확인할 것 | 상태 | main 근거 |
| --- | --- | --- | --- |
| 4-1 | 3가지 이상 화면 크기 | ✅ | `DisplayMode`(창·전체·세로) |
| 4-2~4-4 | 키 설정, 스코어보드 초기화, 색맹 모드 | ✅ | `KeyBindingDialog`, `SettingsPanel` |
| 4-5·4-6 | 재실행 후 설정 유지, 설정 초기화 | ✅ | `SettingsManager`, `SettingsPersistenceTest`. 잘못된 키 하나만 기본값으로 복구(#152) |

## 5. 아이템 모드 (5-1~5-16)

| 번호 | 확인할 것 | 상태 | main 근거 |
| --- | --- | --- | --- |
| 5-1~5-3 | 10줄마다 아이템, NEXT 표시, 문자 구분 | ✅ | `RandomItemAssigner`, `ItemIntegrationTest` |
| 5-4~5-7 | L: 무작위 위치, 그 줄 삭제, 점수 | ✅ | `LineClearItem`, `LineClearItemTest` |
| 5-8~5-10 | W: 너비 4 무게추, 지나간 칸 삭제, 좌우 금지 | ✅ | `WeightItem`, `WeightItemTest` |
| 5-11~5-16 | 직접 만든 아이템 3개(E·B·K)와 명세 | ✅ | `SmallBomb`, `Blackout`, `RotationLock`와 [small-bomb](small-bomb.md)·[blackout](blackout.md)·[rotation-lock](rotation-lock.md) |

## 6. 프로젝트 관리·비기능 (6-1~6-19)

| 번호 | 확인할 것 | 상태 | 근거와 남은 일 |
| --- | --- | --- | --- |
| 6-1 | Windows 11 또는 macOS 15에서 실행 | ⏳ | Windows ZIP과 macOS ZIP 패키징이 main에 있음(PR #70, [배포](distribution.md)). macOS 15에서 실제로 실행한 확인 기록은 없음(팀원이 맥북에서 실행 중) |
| 6-2·6-3 | 아이콘 포함 실행 파일, 더블클릭 실행 | ⏳ | `:app:verifyWindowsPackage`. 11-28 후보 빌드에서 통과(95.21MB). **최종 main 커밋에서 재검증 필요** |
| 6-4·6-5 | 최소 사양(1.2GHz·1GB RAM) 실행, 모든 조작 1초 미만 | ❌ | 최소 사양 환경 측정 결과 없음. 패키지 용량 검사와 입력 반응 테스트(고사양 PC)만 있음. 측정 방법과 한계: [min-spec-measurement.md](min-spec-measurement.md) |
| 6-6 | Line Coverage 70% 이상 | ⏳ | 마지막 측정 91.41%(11-28, #128 리뷰 수정 전 후보 기준). **현재 main 커밋은 재측정 전.** 기능이 끝났다고 정한 뒤 한 번 측정 |
| 6-7·6-8 | 2-12·2-13 단위 테스트 | ✅ | `InputPerformanceTest`(엔진), `InputLatencyUiTest`(화면). PR #70으로 main에 들어옴(macOS 패키징과 함께) |
| 6-9·6-10 | 무작위 생성·Easy/Hard 확률 자동 테스트 | ✅ | `ScoringDifficultyTest.actualGameGeneratorMatchesAllDifficultyDistributions` |
| 6-11 | 리팩토링·주석 내역 | ✅ | 병합 PR 이력 |
| 6-12~6-14 | VCS, 커밋 메시지, 저장소만 받아 빌드 | ✅ | GitHub, Gradle wrapper |
| 6-15 | 변경 반영 시 코드 리뷰 | ⏳ | 이전 PR 중 리뷰 없이 병합된 것이 있음(11-18 기준 32개 중 18개에 리뷰). 이후 PR은 리뷰 후 병합 |
| 6-16~6-19 | 진행 관리 도구, 팀원별 업무, 능력 고려 배분, 스프린트별 할 일 | ✅ | GitHub 마일스톤·Projects 보드·역할 라벨(2026-11-29 정리). 마일스톤은 지난 이슈를 나중에 묶은 것임을 숨기지 않는다 |

## 7. 같은 PC 대전 (7-1~7-22)

| 번호 | 확인할 것 | 상태 | main 근거 |
| --- | --- | --- | --- |
| 7-1~7-4 | 메뉴에서 대전, 일반/아이템/시간제한, 동시 플레이 | ✅ | `LocalVersusSetupScreen`, `LocalVersusView`, `LocalVersusMatch` |
| 7-5~7-13 | 2줄 이상 공격, 마지막 블록 제외, 대기 표시, 회색 줄, 최대 10줄 | ✅ | `VersusMatch`, `AttackLines`, `PenaltyController`와 대전 테스트 |
| 7-14~7-16 | 막힌 쪽 패배, 승자 표시, 스코어보드 미표시 | ✅ | `VersusResult`, `LocalVersusView` |
| 7-17·7-18 | 아이템 대전 | ✅ | `VersusRule`, 아이템 대전 테스트 |
| 7-19~7-22 | 제한시간 표시, 만료 시 고득점 승리 | ✅ | `LocalVersusMatch`(TIME_LIMIT) |

## 8. P2P 대전 (8-1~8-31)

11-24 점검표의 "PR 대기"는 모두 main에 병합됐다.

| 번호 | 확인할 것 | 상태 | main 근거 |
| --- | --- | --- | --- |
| 8-1~8-8 | 메뉴 진입, 서버/클라이언트, 서버 IP 표시·입력, 진행 안내, 대기실·모드 선택·양쪽 준비 | ✅ | `screen/p2p/*`, `P2pLobbyFlow`, `SocketConnectionChannel` |
| 8-9~8-23 | 두 PC 동시 플레이, 공격 규칙, 승패 후 대기 복귀, 아이템·시간제한 | ✅ | `P2pMatch`, `P2pGameView`, `P2pMatchTest`. 시간 만료는 `FinalScoreMessage`로 확정 점수 비교(#127·#128) |
| 8-10 | 게임 중 일시정지·나가기 | ✅ | 일시정지는 없음(D-020). ESC → `P2pSettingsPane`(게임 계속 진행, 화면 모드·조작 키·색맹 모드), [기권하기] → `P2pMatch.forfeit` 상대 승리 후 대기실. 두 PC 직접 플레이는 미확인 |
| 8-24~8-28 | 같은 LAN 200ms 이하, 지연 안내, 끊김 처리 | ⏳ | `ConnectionHealth`(핑·랙·무응답 끊김) 구현. **두 PC 실측 없음** |
| 8-29 | 네트워크 접속 자동 테스트 1개 이상 | ✅ | `SocketConnectionChannelTest`(localhost 소켓) |
| 8-30·8-31 | 최근 접속 IP 저장·사용 | ✅ | `RecentHosts`, `RecentHostsTest`, `P2pRecentHostsScreenTest` |

## 남은 일 (우선순위)

1. **직접 플레이 시연**을 한 번 한다(같은 PC 대전·P2P 두 PC·아이템 5종). 모든 ⏳의 바탕이 되는 증거다.
2. **6-4·6-5**: [측정 방법과 한계](min-spec-measurement.md)대로 앱 메모리·CPU를 측정해 표를 채운다(최소 사양 PC가 있으면 가장 좋다).
3. **6-1**: macOS ZIP 패키징은 PR #70으로 main에 들어와 있다. 맥북에서 실제로 실행한 결과를 배포 문서에 적는다.
4. **8-10**: P2P ESC 설정 창·기권(D-020)을 두 PC에서 직접 눌러 본다. 일시정지가 없는 해석은 평가 때 설명한다.
5. 기능이 끝났다고 정한 뒤: 최종 main 커밋에서 전체 테스트·커버리지·Windows 패키지를 한 번 측정하고 6-2·6-6·8-24를 갱신한다.

## 이 표의 한계

- ✅는 "main에 구현·테스트 파일이 있다"이지 "교수님 평가를 통과한다"가 아니다. 테스트가 지금 실제로 통과하는지는 이번에 돌리지 않았다(마지막 전체 통과: 11-28 후보 425건).
- 점수·확률은 팀 합의(가중치 12/10/8)에서 실제 확률 ±20%로 바뀌었다가([검증 보고서](requirements-verification-2026-11-28.md)), 2026-11-30 요구사항 PDF 예시와 맞추려고 가중치 12/10/8로 되돌렸다(D-022).
- 상세 근거와 위험: [main 요구사항 점검](main-requirements-audit-2026-11-28.md), [보완 검증 보고서](requirements-verification-2026-11-28.md).
