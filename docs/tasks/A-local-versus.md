# A · 혜원 · 같은 PC 대전

목표: V-1~V-10 전체 흐름과 N-3 아이템 요구사항 명세서를 책임진다.
상태: 2026-11-17 기준 핵심 구현·리뷰·main 병합 완료. 구현 PR #59, B 리팩토링 리뷰 PR #64.
사용자 지시: B/C 구현·디자인·공용 렌더러 연동은 각 담당자가 전담한다. A는 평가 자료·자기 코드 점검·자기 코드의 오류 수정만 진행한다.

## 요구사항과 할 일

- [x] V-1 시작 메뉴 → 일반/아이템/시간제한 → 공통 난이도 선택
- [x] V-2 두 엔진·두 보드와 독립 키 입력
- [x] V-3 자연 완성 2줄 이상 삭제 → 마지막 블록 칸을 빈칸으로 보낸다
- [x] V-4 받은 줄 표시 → 현재 블록 처리 후 다음 블록 생성 직전 삽입
- [x] V-5 회색 칸 식별, 압축·아이템 파괴 후 식별도 함께 갱신
- [x] V-6 10줄 대기 제한, 기존 줄 우선, 새 줄 아래 추가·넘친 아래쪽 절단
- [x] V-7 상단 넘침·생성 불가 판정 → 상대 승리, 종료 이후 조작 차단
- [x] V-8 대전 결과는 ScoreboardManager에 저장하지 않음
- [x] 대전 종료 시 가운데 결과 창(승패·점수·삭제 줄)과 다시 하기/메인 메뉴 버튼 (2026-11-25)
- [x] 같은 PC 대전 시작 전 조작키 안내 창(키보드 그림에 1P 빨강·2P 파랑 표시, 키 설정·시작·취소 버튼, 뒤 화면 블러)과 대전 화면의 스크롤·잘린 키 안내 문구 제거 (2026-11-25)
- [x] V-9 기존 E/B/K/L/W 사용, B/K 자신에게 적용
- [x] V-10 120초·점수 비교·무승부·양쪽 일시정지
- [x] 2인 키 변경·저장·전체 충돌 검사, 재시작·메인 복귀
- [x] N-3 [아이템 요구사항 명세](../item-requirements.md)
- [x] B 리팩토링 PR 리뷰: [#64 A 리뷰](https://github.com/tetris-swe-team10/tetris/pull/64#pullrequestreview-5931179778), 관련 27건 선별 통과

## 코드와 연동

| 범위 | 파일/계약 |
| --- | --- |
| 공격 | `GameEngine.receiveAttack`, `AttackListener`, `AttackLines`, `Board.insertGarbage` |
| 한 판 | `LocalVersusMatch implements VersusMatch` |
| 화면·키 | `LocalVersusView`, `VersusKeyBindings`, `AppController` |
| 그리기 | `BoardRenderer` 주입. 1인 게임과 같은 `CanvasBoardRenderer` 사용(임시 `VersusBoardRenderer`는 2026-11-19 삭제) |
| C에게 제공 | 공격 콜백·수신 진입점, `GameSnapshot.garbageCells/pendingAttack` |

2인 키는 1인 키 설정을 덮어쓰지 않고 `~/.team10-tetris/versus-keys.properties`에 저장한다.
기본값: 1P A/D/W/S/Space, 2P 방향키/Enter. ESC 양쪽 일시정지.

## 검증

2026-11-16 로컬 선별 검증 통과: 대전 엔진·키·인터페이스 직렬화, 기존 보드·엔진·폭탄 연출·L·W 직접 영향 범위, 대전 UI·시작 메뉴 레이아웃.
공용 엔진에 추가한 수신 로직 때문에 기존 ‘빈 수신 함수’ 전제만 제거하고, 실제 수신 후 회색 칸·대기 줄 직렬화 검증을 추가했다.
2026-11-17에는 B 동료 리뷰·수정 답글을 거쳐 #59를 `d05fd53`으로 main에 병합했다. #64도 `f1ad236`으로 병합했고, 통합 main에서 대전 UI·결과 저장·공용 렌더러 선별 검증이 통과했다. 전체 회귀 테스트·공식 커버리지는 이번 A 작업에서 측정하지 않았다. Issue [#58](https://github.com/tetris-swe-team10/tetris/issues/58).

```powershell
.\gradlew.bat :app:test --tests '*LocalVersusMatchTest' --tests '*VersusKeyBindingsTest' --tests '*VersusInterfaceTypesTest' --offline
.\gradlew.bat :app:uiTest --tests '*LocalVersusViewTest' --tests '*StartScreenLayoutTest' --offline
```

직접 영향 검증에 사용한 추가 선택자: `*GameEngineTest`, `*BoardTest`, `*BombFlashTest`, `*LineClearItemTest`, `*WeightItemTest`.
화면 확인 이미지: `app/build/ui-smoke/local-versus.png` (로컬 산출물, Git 제외).

`LocalVersusMatchTest`: 무공격·다중 줄 구멍·삭제 연출 시점·대기 10줄 경계·회색 압축·넘침·타이머·무승부·승패.
`VersusKeyBindingsTest`: 두 사람 매핑·충돌 거부·저장/불러오기·손상 파일 복구.
화면·렌더러는 별도 UI 테스트로 검증한다. B/C 미완성 기능과 LAN 실측은 이 PR 완료 범위가 아니다.

## A의 남은 일

- [x] 이슈·PR·동료 리뷰·병합 근거 정리
- [x] 아이템 명세와 기존 테스트의 추적표 작성: [명세서](../item-requirements.md)
- [x] [A 평가 시연·점검 절차](A-evaluation.md) 작성 (절차 작성과 실제 시연 완료는 구분)
- [ ] 실제 두 사람 플레이 후 시연표에 실행 환경·결과·화면 근거 기록
- [ ] B의 최종 커버리지 공유 후 A 코드의 부족 영역만 확인·보강
- [ ] A 점검에서 재현된 오류가 있으면 해당 코드·관련 테스트만 수정

## 다른 역할의 후속 작업 (A가 구현하지 않음)

- B: 공용 렌더러 교체·임시 렌더러 제거. A는 자기 화면의 결과 확인만 지원한다.
- C: 최종 화면 디자인·P2P 진행. A는 요청받은 인터페이스 설명·오류 재현만 지원한다.

게시: [PR #59](https://github.com/tetris-swe-team10/tetris/pull/59) 병합 완료. B 리뷰 및 [수정 답글](https://github.com/tetris-swe-team10/tetris/pull/59#issuecomment-6935240709) 확인. C의 리뷰 완료를 대신 주장하지 않는다.
