# 팀 작업 현황과 인수인계

## 2026-11-23 · B Line Coverage 중간 기준선 (#72)

- 기준: `origin/main` `0b1ffc4`. 미커밋 변경 없는 별도 worktree, Windows 11, Gradle toolchain Java 21.
- 명령: `.\gradlew.bat :app:test :app:uiTest :app:jacocoTestReport --rerun-tasks --offline`. `test` 255건·`uiTest` 33건 통과(실패·건너뜀 0).
- 전체 LINE **2743/2985 = 91.89%**. 대상은 main 코드 전체이며 GUI도 포함했다(제외 설정 없음). 낮은 곳: `controller` 45.2%(`AppController`), 루트 66.7%, `ui` 87.9%. 패키지별 표는 [#72 댓글](https://github.com/tetris-swe-team10/tetris/issues/72#issuecomment-7093870606)에 있다.
- **중간 기준선이며 최종 공식 수치가 아니다.** P2P 코드가 아직 없고 `net` 100%는 인터페이스만 있어서 나온 값이다. 새 P2P 코드에는 테스트를 함께 작성하고, 최종 70%는 2주차 통합 후 같은 방법으로 다시 측정한다(6-6).
- 같은 날 B가 PR #71(대전 화면 공용 렌더러 교체)을 Approve했다. 병합은 작성자에게 맡겼다.

## 2026-11-17 · PR #59·#64 병합 완료

- 사용자 최종 지시로 보완 커밋 `589fc87`·main 반영 `06c280e`를 push하고 [답글](https://github.com/tetris-swe-team10/tetris/pull/59#issuecomment-6935240709)을 등록했다.
- #59는 `d05fd53`, #64는 `f1ad236`으로 main 병합 완료. B의 #59 리뷰와 A/Codex의 [#64 리뷰](https://github.com/tetris-swe-team10/tetris/pull/64#pullrequestreview-5931179778)를 확인했다. C 리뷰 완료를 대신 주장하지 않는다.
- 검증: #64 관련 27건 통과, #59 보완 관련 엔진·줄 삭제 테스트 통과, main 반영 후 대전·결과 저장 흐름 선별 통과. 전체 테스트·공식 커버리지는 이번에 측정하지 않았다.
- 후속: 두 PR이 병합되었으므로 B의 공용 렌더러 교체·`VersusBoardRenderer` 삭제 연동을 진행할 수 있다. 현재 대전 화면은 아직 임시 렌더러를 사용한다.
- 병합된 main `f1ad236`에서 `LocalVersusViewTest`·`GameFlowTest`·`CanvasBoardRendererTest` 선별 UI 검증도 통과했다.
- 아래의 ‘로컬 미커밋/병합 대기’는 이전 작업 시점 기록이며 현재 상태가 아니다. `app/bin` 변경은 끝까지 보존·커밋 제외.

## 2026-11-17 · A/Codex 리뷰 후속 (로컬 미커밋)

- 현재 `C:/GitHub/tetris`의 `feature/local-versus`에서 작업. 별도 worktree는 생성되지 않았으며 기존 `app/bin` 변경을 보존했다.
- B의 PR #64 HEAD `1f0bd5f` 리뷰 완료: [리뷰 댓글](https://github.com/tetris-swe-team10/tetris/pull/64#pullrequestreview-5931179778). 차단 문제를 찾지 못함. 새 루프·입력 11건 + 직접 영향 UI 16건 선별 통과. 전체 테스트·공식 커버리지·두 PC 실측 미실행.
- #59 B 리뷰의 비차단 제안인 완성 행 결과 재사용·AppController import 정리를 로컬 반영. `LocalVersusMatchTest`·`GameEngineTest`·`LineClearItemTest` 선별 통과.
- R-A-001은 B 응답 확인, Q-A-001은 답변 확인·종료로 기록. 공용 렌더러 실제 교체는 두 PR 병합 후 B 후속 작업이며 완료되지 않음.
- 이번 보완은 커밋·push하지 않았다. main/PR 병합도 실행하지 않음. C 리뷰 및 후속 연동 상태는 별도 확인 필요.

## 2026-11-16 · A파트 로컬 구현

- 시작 루틴: fetch 후 원격 main `33026c7` 확인. PR #56/#54 병합을 확인하고 `feature/local-versus` 생성.
- 기존 루틴 수정은 `084f999`로 보존한 뒤 이 브랜치에 `c3071a0`로 적용. 기존 `app/bin` 변경은 보존·제외.
- [역할별 작업](../tasks/README.md)에 A/B/C 할 일·연동·평가 범위를 분리. 교수님 PDF 3~6쪽과 노션을 대조.
- A: 공격 큐·회색 보드·2인 대전 모델·시간제한·시작 메뉴·두 보드 화면·2인 키 저장·아이템 명세서 구현. [A 상세와 검증](../tasks/A-local-versus.md).
- 사용자 승인 기본값은 D-009. C 최종 목업·B 공용 렌더러 연동과 동료 리뷰는 후속 작업.
- 대전·키·직렬화·직접 영향 엔진/아이템 및 대전 UI/시작 메뉴 선별 검증 통과. 전체 테스트·공식 커버리지 미실행.
- Issue [#58](https://github.com/tetris-swe-team10/tetris/issues/58), PR [#59](https://github.com/tetris-swe-team10/tetris/pull/59). 기능 `f3aafd4`·문서 `3d992f5` 커밋과 push 완료. 즉시 병합은 철회되어 D-010에 따라 동료 리뷰 대기, 자동 병합 미설정.
- B `pepcsy` / C `xeohyun` 공식 리뷰 요청과 [요청서 전달 댓글](https://github.com/tetris-swe-team10/tetris/pull/59#issuecomment-6904853696) 등록. 응답·동료 검증 완료로 표기하지 않음.
- B 리팩토링 리뷰·C 디자인·B 공용 렌더러 최종 연동은 대기. Q-A-001에서 렌더러 생성 진입점 문의.

> 갱신일: 2026-11-09 · 기준: 원격 main `c68d0fb`와 첨부 Notion 사본 · 이번 문서 병합에서 원격을 확인했으며 기능은 재실행하지 않음

## 노션에서 확인되는 기여 분야

| 사람 | 노션·기존 문서에 남은 분야 | 담당 근거를 읽을 때 주의 |
| --- | --- | --- |
| 박서현 | 요구사항·운영 방식, 시작 메뉴, 설정, 색맹 디자인, B/K, 아이템 명세 | 문서 생성자와 전체 구현 전담자는 같다고 단정하지 않음 |
| 정수연 | 개발환경 수정, 종료·기록, 색맹 구현·통합, L, 기존 W 명세 | 이후 공통 코드 수정은 커밋·PR와 함께 확인 |
| 정혜원 | 초기 환경, 기본 게임·조작, 점수·난이도·확률, E·고스트, 점검·배포 | AI 도움을 포함한 실제 변경 근거를 이슈·PR로 연결 |

이 표는 과거 기록의 색인이다. 새 작업의 assignee·일정·소유권을 정한 배정표가 아니다. 공동 코드 변경은 관련 팀원과 연동 규칙을 기록한다.

## 이번 정리에서 확인한 상태

- 일반/아이템 모드·난이도·점수·기록·설정·E/B/K/L/W·고스트·폰트 관련 코드/명세가 main에 존재한다. 배포 기능은 당시 PR #54에 따로 있었다(2026-11-15 병합, 아래 갱신 참고). [코드 지도](../project-overview.md)를 따른다.
- 이번 작업의 범위는 AI 지침과 문서 정리다. 게임 테스트·커버리지 수치를 새로 측정하지 않았다.
- 원문 29개와 이미지·CSV 총 38개 파일을 [Notion 자료](../notion/README.md)에 보존했다. 각 원문의 완료/미완료 상태는 과거 메타데이터다.
- 문서 초안의 부모였던 패키징 커밋을 이번 main 병합 범위에서 분리했다. PR #54는 원격에서 open·미병합으로 확인했으며, 문서 병합으로 패키징도 병합됐다고 표시하지 않는다.
- 기존 `app/bin`의 로컬 변경·산출물은 이번 문서 작업에 포함하지 않는다.

## 2026-11-15 갱신

- Windows 패키징 PR #54를 main `e28985d`에 병합했다(README 충돌만 해결). `packageWindowsZip`·`verifyWindowsPackage`는 Windows x64에서만 실행되며, 병합 후 Windows 실측은 아직 하지 않았다.
- 3차 대전 모드 역할과 인터페이스는 [3차 역할 분담](req3-roles.md)과 PR #56을 따른다.

## 다음 확인 순서

후속 문서 작업(2026-11-09): `docs/session-routines`에서 [시작·종료 루틴](../session-routines.md)을 추가했다. AI 진입점·문서 지도에 연결했으며, 문서 링크 검증만 수행하고 게임 테스트는 실행하지 않았다. 루틴 작성 완료와 실제 루틴 실행·커밋·원격 반영은 구분한다.

1. [열린 질문](questions.md)에 적힌 원문·e-class 해석과 평가 증거를 확인한다.
2. 최신 GitHub 이슈·PR에서 해결된 과거 점검 항목을 찾아 중복 작업을 줄인다.
3. 제출용으로 필요한 시점에만 같은 커밋에서 전체 커버리지를 새로 측정하고 보고서를 연결한다.
4. 스프린트별 실제 스토리 담당, 완료 조건, PR·리뷰·이월 사유를 기록한다. 과거에 없던 스프린트·승인·리뷰를 만들어 넣지 않는다.

## 2026-11-16 · A/Claude 세션 종료 기록

- 기준: main `ceae0d4`. PR #59(`feature/local-versus`, HEAD `05c8c41`) 구현·협업 문서는 아직 main에 없음.
- 열린 PR(모두 B `pepcsy`·C `xeohyun` 리뷰 요청만 완료, 동료 리뷰 0건, 병합 전, 자동 병합 미설정):
  - #59 같은 PC 대전 구현. 이번 세션에 협업 안내에 D-011 반영 문서 커밋 추가.
  - #60 `docs/req3-notion-source` 3차 역할 분담 노션 원문 보존(원본 바이트·SHA-256 확인).
  - #61 `fix/remove-unused-pause-button` 화면에 붙지 않은 일시정지 버튼 코드 제거. GameView 사용 UI 테스트 9개 클래스 19건 통과.
  - #62 `fix/remove-unused-guava` 미사용 Guava 제거. `:app:test` 232건, `verifyWindowsPackage` 통과.
  - #63 `fix/score-read-error` 기록 파일 읽기 실패 안내·저장 재시도. `GameFlowTest` 4건 통과, 새 테스트는 수정 전 코드에서 실패 확인.
- main 직접 반영: [P-A-002](proposals/P-A-002.md) 리디자인 제안(B/C 의견 수집 전), [D-011](decisions.md) 협업 기록 문서는 PR 없이 main 반영(사용자 지시).
- 점검 출처: ponytail-audit(Claude)·Codex 점검은 AI 자체 점검이며 동료 리뷰가 아니다. 점검 1번(일시정지 복귀 버그)은 오탐으로 정정했다.
- 미실행: 전체 `uiTest`, 공식 Line Coverage, 두 PC 실측.
- 다음 사람이 먼저 할 일: PR #59~#63 리뷰 코멘트 확인 → 차단 지적 수정·답글 → 리뷰 조건 충족 후 병합. 리뷰 부담이 크면 #59를 우선 요청한다. #59 병합 후 `docs/tasks/source-req3-plan.md`의 "원문 보존 못 함" 문구를 #60 기준으로 갱신한다.
- 로컬 `app/bin` 변경은 커밋하지 않고 보존했다.

## 작업 단위 인수인계 양식

```text
작업/요구사항 ID:
담당자·상태:
기준 브랜치·커밋:
관련 이슈·PR:
완료한 변경:
실행한 관련 검증·결과:
미실행/남은 작업:
결정·질문 ID:
다른 팀원에게 필요한 연동 정보:
```

## 스프린트 기록 양식

| 스프린트·기간 | 사용자 스토리·완료 조건 | 책임자 | Issue/PR | 검증·리뷰 | 이월·사유 |
| --- | --- | --- | --- | --- | --- |
| 실제 진행 시 작성 | 실제 기능 기준 | 실제 배정 | 실제 링크 | 실제 실행/리뷰 | 미완료면 명시 |
