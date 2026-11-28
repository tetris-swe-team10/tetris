# 대전 공격 전송·수신 연출

> 2026-11-28 · A/Codex · A-codex → demo-main 전용 · [이슈 #131](https://github.com/tetris-swe-team10/tetris/issues/131)

- 같은 PC 대전은 양방향, 1:1 P2P는 내 공격 송신과 상대 공격 수신에 적용한다. 별도 다인 대전은 이번 범위 밖이다.
- 공격이 발생하면 공격한 보드에서 받는 보드로 금빛 궤적이 360ms 동안 이동하고 `+줄 수`를 표시한다. 도착하면 받는 보드 테두리를 240ms 동안 붉게 강조한다. 동시·연속 공격은 함께 표시한다.
- `LocalVersusMatch`의 실제 전달 줄 수, `P2pMatch`의 실제 송신·수신 줄 수를 누적 관찰한다. 대기열 크기 변화나 점수로 공격을 추측하지 않는다. 최초 관찰에서 과거 공격은 재생하지 않는다.
- 같은 값을 다시 그리거나 대기 공격을 보드에 넣어도 재발동하지 않는다. 수신 후 대기열 최대치로 잘린 줄이 있어도 실제 공격 수신 자체는 표시한다.
- `AttackEffect` Canvas를 기존 DesignStage의 게임 층 위·메뉴 오버레이 아래에 둔다. 창 크기에 함께 맞춰지고 마우스 입력을 통과시킨다. 같은 PC 일시정지에서는 연출도 멈추며 화면 이탈 시 기존 게임 타이머와 함께 중단된다.
- 별도의 애니메이션 타이머·외부 이미지·음원·라이브러리는 추가하지 않았다. 이번 작업은 시각 연출이며 별도 공격 효과음은 포함하지 않는다.
- 준비 작업으로 최신 demo-main #114를 A-codex 보관 작업과 통합했다(6f56bf5). 회전 판정·착지 효과음·기존 알림을 함께 유지했고, ModernRulesTest의 옛 가중치 숫자 의존 검증은 Normal의 실제 I 확률 1/7 검증으로 바꿨다.

## 관련 검증

```powershell
.\gradlew.bat :app:test --tests '*P2pMatchTest' --tests '*LocalVersusMatchTest' --tests '*ModernBonusTest' :app:uiTest --tests '*AttackEffectTest' --tests '*LocalVersusViewTest' --tests '*P2pGameViewTest' --offline
.\gradlew.bat :app:uiTest --tests '*AttackEffectTest' --offline
.\gradlew.bat :app:test --tests '*ModernRulesTest' :app:uiTest --tests '*GameViewEffectsUiTest' --offline
```

- 첫 대전 모델·화면 선별 실행 통과. 이후 P2pMatchTest에 송신·수신 카운터 검증을 더해 21건 통과.
- AttackEffectTest 최종 3건 통과: 양방향 이동·수신 강조·종료, 실제 같은 PC 공격과 중복 방지, P2P 수신과 대기열 재그리기의 중복 방지.
- LocalVersusViewTest 7건·P2pGameViewTest 9건 통과. 통합 회귀 ModernRulesTest 6건·GameViewEffectsUiTest 4건 통과.
- ModernRulesTest의 옛 가중치 10 기대가 통합 후 30과 달라 처음 한 번 실패했고, 동일한 실제 확률 1/7을 확인하도록 바꾼 뒤 통과했다.
- 실제 화면 캡처: app/build/ui-smoke/attack-flight.png. 이동 중 공격 줄 수 표시와 보드 사이 배치를 확인했다. 캡처는 빌드 산출물로 커밋하지 않는다.

실제 두 PC·전체 회귀·커버리지·배포 패키지는 이번에 검증하지 않았다. 공격 연출 코드는 현재 로컬 미커밋이며 원격 게시·병합은 아직 하지 않았다.
