# 2026-12-01 코드 점검 6건 수정

작업 브랜치 `A-codex`, 반영 대상 `demo-main`. 사용자가 전달한 점검 1~6을 수정한다.

| 항목 | 변경 | 검증 |
| --- | --- | --- |
| 프로필 원본 보존 | 읽기 실패한 저장소는 그 실행 동안 모든 저장을 거부한다. 기본 프로필로 기존 포인트·스킨을 덮어쓰지 않는다. | LocalProfileStoreTest: 잘못된 Unicode·읽기 IO 오류 뒤 원본 보존, 후속 저장 차단, 다음 저장소에서 복구 |
| main 통합 | `origin/main` c98ad8b의 수정을 데모에 통합한다. 최종 점수 메시지보다 최신 보드 점수를 우선한다. 초기 속도 기준 가산점, 중복 기록 방지, 상대 IP와 세로 창 크기 보정도 반영한다. | P2pMatchTest, RequirementScoringProbabilityTest, ScoreboardManagerTest, PortraitWindowSizeTest 등 |
| 다인 입장 제한 | 접속 후 5초 안에 Join이 없으면 종료하고, 정상 입장 때 타이머를 해제한다. 방 전체에서 코드가 20회 틀리면 이후 손님 입장을 잠그며 방장은 허용한다. | MultiRoomTest: 경계 시간, 정상 입장 유지, 20회 잠금, 방장 예외, 거절·끊김 정리 |
| 설정 원본 보존 | 색맹·난이도·음량·전체 설정 저장 모두 읽기 실패를 IOException으로 반환한다. 일부 값만 든 파일로 덮어쓰지 않는다. | SettingsReadFailureTest: 모든 저장 경로의 손상·IO 오류 |
| 연출 규칙 공유 | ScreenShake/GlowPulse의 두 공통 함수를 네 게임 화면에서 호출한다. 같은 PC 대전의 일반 착지·1줄 삭제도 연출한다. | BoardFeedbackRulesTest, ScreenShakeTest, LocalVersusViewTest 및 다른 세 화면 UI 테스트 |
| 순위 파일 읽기 | saveAndGetRank가 목록을 한 번만 읽어 순위·그룹당 10개 정리·원자적 저장에 사용한다. 재시도와 이름 수정은 같은 판을 중복 저장하지 않는다. | ScoreboardManagerTest 읽기 횟수, ScoreboardGroupsTest, 점수판 UI 테스트 |

## 통합 시 보존한 차이

- main에서 평가 범위 때문에 제거한 HOLD·음악·영상·도전과제·문서를 demo-main에서 삭제하지 않는다. 데모의 채팅·상점·다인 대전·현대식 대전 규칙도 유지한다.
- main의 벽 보정·고정 지연 테스트는 데모 대전에도 현대식 규칙을 적용하는 기존 정책에 맞췄다. main의 1인 화면 테스트는 데모의 큰 세로 보드·HOLD 배치를 검증하도록 옮겼다.
- 기준 demo-main c710483에서 시작했고, 작업 중 공유 폴더가 외부 checkout/pull로 전환되어 main 병합 메타데이터가 사라졌다. 수정 파일은 보존됐으며 A-codex로 복귀해 demo-main #311(5243a7d)의 P2P 흔들림 설정도 반영했다. 최종 통합은 검증한 트리와 두 부모 커밋을 기록한다.

## 동작의 한계

- 보드 우선 점수 비교는 main과 동일한 일관성 검사다. 보드 자체도 상대가 보내므로 완전한 부정행위 방지는 아니다. 한 번도 보드가 오지 않았을 때 메시지 점수를 쓰는 기존 main 정책은 유지한다.
- 코드 20회 오류 잠금은 방 전체에 적용된다. 정상 손님도 새로 입장할 수 없으므로 방을 다시 만들어야 한다. 이미 입장한 참가자는 유지된다. IP별 제한이나 전용 인증 서버는 추가하지 않는다.
- 프로필을 읽지 못한 실행에서는 포인트·스킨 변경이 저장되지 않는다. 설정 저장 오류는 기존 호출자의 오류 표시·로그로 전달한다.
- 전체 회귀·커버리지·macOS·실제 여러 PC LAN 및 새 배포 ZIP 검증은 별도다.

## 실행 명령

Windows에서 관련 단위 테스트 **247개(27개 클래스)**, UI 테스트 **57개(12개 클래스)**가 통과했다. 재실행은 클래스별 최신 결과만 세었고 실패·건너뜀은 0이다. 실제 소켓 검증은 같은 PC localhost이며 여러 PC LAN 측정은 아니다.

재현 명령(이번에 선별 실행한 클래스의 합집합):

```powershell
.\gradlew.bat :app:test --tests '*LocalProfileStoreTest' --tests '*GuestProfileTest' --tests '*ProfileStoreAdapterTest' --tests '*SettingsReadFailureTest' --tests '*SettingsManagerTest' --tests '*SettingsPersistenceTest' --tests '*GameSettingsTest' --tests '*ScoreboardManagerTest' --tests '*ScoreboardGroupsTest' --tests '*MultiRoomTest' --tests '*MultiFinalScoreTest' --tests '*MultiLocalhostTest' --tests '*P2pMatchTest' --tests '*ScreenShakeTest' --tests '*BoardFeedbackRulesTest' --tests '*RequirementScoringProbabilityTest' --tests '*P2pContractTest' --tests '*ModernRulesTest' --tests '*ModernBonusTest' --tests '*RotationAndLockDelayTest' --tests '*SoloGameSessionTest' --tests '*PortraitWindowSizeTest' --tests '*SocketConnectionChannelTest' --tests '*P2pSocketAttackTest' --tests '*GameEngineTest' --tests '*ChatSessionTest' --tests '*RoomChatTest' --no-configuration-cache --console=plain
.\gradlew.bat :app:uiTest --tests '*LocalVersusViewTest' --tests '*GameViewEffectsUiTest' --tests '*P2pGameViewTest' --tests '*MultiBattleFeedbackUiTest' --tests '*PortraitGameViewTest' --tests '*SettingsInteractionTest' --tests '*PortraitPauseSettingsTest' --tests '*P2pLobbyScreenTest' --tests '*ScoreboardViewLayoutTest' --tests '*V13GameOverViewTest' --tests '*ShopScreenUiTest' --tests '*CharacterShopUiTest' --no-configuration-cache --console=plain
```

실제 실행은 출력 충돌을 피하도록 `-I app/build/six-fixes-check.init.gradle`로 빌드 경로만 분리했고 여러 선별 실행으로 나누었다. 최초 main 테스트의 데모 API 차이, 새 연출 테스트의 redraw 누락, main 전용 HUD 기대값을 바로잡은 뒤 위 결과를 얻었다. 최종 XML과 합계는 `app/build/six-fixes-check/verified-results/`, `verified-counts.json`에 보존했다. 산출물은 커밋하지 않는다. [작업 현황](coordination/status.md)도 참고한다.
