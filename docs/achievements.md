# 도전과제(업적) 알림

> 작성 2026-11-24 · 담당 A · 브랜치 `feature/achievements`(main에 병합하기 전 팀 확인 필요)

스팀 도전과제처럼 조건을 달성하면 창 오른쪽 아래에 「도전과제 달성! (이름)」 알림이 3.5초 동안 나타난다. 여러 개를 한 번에 달성하면 차례로 보여 준다.

> 교수님 Requirements 3의 「도전 과제」(12쪽)는 컴퓨터 대전·P2P 채팅·다인 대전이다. 이 기능은 그 목록에 없는 팀의 추가 기능이며, 「명확히 언급되지 않은 부분은 자유롭게 구현」(2쪽)에 해당한다.

| 이름 | 조건 | 기록 시점 |
| --- | --- | --- |
| 점수 1,000 / 5,000 / 20,000 | 한 판의 최종 점수가 기준 이상(2026-11-24 새 점수 체계 기준) | 일반·아이템 게임이 끝나 종료 화면이 뜰 때 |
| 첫 승리 | 같은 PC 대전에서 처음으로 이김 | 대전이 끝난 순간 |
| 5승 | 한 자리(1P 또는 2P)의 누적 승리가 5번 | 대전이 끝난 순간 |
| 5연승 | 한 자리가 5번 연속으로 이김. 상대 승리와 무승부는 연승을 끊음 | 대전이 끝난 순간 |

- 같은 PC 대전에는 계정이 없어서 승수와 연승은 1P/2P 자리별로 센다. P2P 대전이 완성되면 같은 `AchievementManager.recordVersusResult`를 호출하면 된다.
- 저장 위치: `~/.team10-tetris/achievements.properties`(달성 목록, 자리별 승수·연승). 스코어보드 초기화와는 별개다. 저장에 실패해도 그 실행에서는 메모리 값으로 동작한다.
- 코드: `achievement/Achievement`(목록), `achievement/AchievementManager`(조건·저장), `ui/AchievementToast`(알림 창), `AppController`(호출), `LocalVersusView.setOnFinished`(대전 종료 전달).
- 테스트: `AchievementManagerTest`(조건·연승·재시작·손상 파일), `AchievementToastUiTest`(문구·오른쪽 아래), `LocalVersusViewTest.reportsTheFinishedMatchExactlyOnce`.
