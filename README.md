# tetris

## [진격의 거인 테트리스](https://github.com/tetris-swe-team10/tetris/releases/tag/demo-main-20261201)

시연용(demo-main) 빌드: `Tetris(진격의거인).zip`을 내려받아 압축을 풀고 `Tetris.exe`를 실행합니다.

[macOS Apple Silicon용 ZIP](https://github.com/tetris-swe-team10/tetris/releases/download/demo-main-20261201/Tetris-AttackOnTitan-macOS-arm64.zip)을 내려받아 압축을 풀고 Finder에서 `Tetris.app`을 엽니다. Java 런타임이 포함되어 있습니다.

## [평가용 테트리스](https://github.com/tetris-swe-team10/tetris/releases/tag/main-20261201)

평가용(main) 빌드: `Tetris(평가용).zip`을 내려받아 같은 방법으로 실행합니다.

[macOS Apple Silicon용 ZIP](https://github.com/tetris-swe-team10/tetris/releases/download/main-20261201/Tetris-Evaluation-macOS-arm64.zip)을 내려받아 압축을 풀고 Finder에서 `Tetris.app`을 엽니다. Java 런타임이 포함되어 있습니다.

Java21 / JavaFX21 / Gradle 기반 소프트웨어공학 팀 프로젝트.

`docs/`는 로컬 문서 폴더입니다. 새로 복제한 저장소에는 포함되지 않습니다.

## 플레이 방법 (Windows)

빌드하지 않고 바로 실행할 수 있습니다. Java 설치는 필요 없습니다.

1. 위 링크에서 `Tetris(진격의거인).zip` 또는 `Tetris(평가용).zip`을 내려받습니다.
2. ZIP을 원하는 폴더에 **전부** 압축 해제합니다.
3. `Tetris` 폴더의 `Tetris.exe`를 실행합니다. 옆의 `app`·`runtime` 폴더가 필요하므로 EXE만 따로 옮기지 않습니다.
4. "Windows의 PC 보호" 창이 뜨면 `추가 정보` → `실행`을 누릅니다(서명하지 않은 실행 파일이라 표시될 수 있습니다).

설정과 점수 기록은 `%USERPROFILE%\.team10-tetris`에 저장됩니다. macOS용 실행 파일은 올려 두지 않았으므로 아래처럼 Mac에서 직접 만듭니다.
추가 기능 시연용 빌드는 [Releases](https://github.com/tetris-swe-team10/tetris/releases)의 시험판(Pre-release)에 따로 있습니다.

## main과 demo-main의 차이

두 버전 모두 [Releases](https://github.com/tetris-swe-team10/tetris/releases)에서 각각 `Tetris(진격의거인).zip`(시연용)·`Tetris(평가용).zip`(평가용)으로 내려받을 수 있습니다.

**main (평가용, Releases의 Latest)**: 저작권 문제가 될 수 있는 그림·음악·영상 없이, 과제 요구사항을 충족하는 기술만 넣은 버전입니다.

**demo-main (시연용, Releases의 Pre-release)**: main에 시연을 위한 진격의 거인 테마를 적용하고, demo-main에만 있는 아래 기능을 더한 버전입니다.

* 진격의 거인 테마: 화면·글꼴·블록 디자인, 시작 인트로 영상, 배경음·효과음·캐릭터 음성
* 캐릭터 5종 상점·장착, 4줄 삭제 때 캐릭터 등장 연출, 대전 종료 영상
* 다인 대전: 같은 와이파이에서 3~4명
* AI 대전: 컴퓨터 상대(보관 기능 사용)
* P2P·다인 대전 채팅과 이모티콘
* 도전 과제(업적)와 로컬 프로필
* 모던 규칙: Normal 7-bag, 벽 킥, T-스핀, 백투백, 콤보
* 대전 공격 연출(빛줄기·화면 흔들림)과 시연용 단축키

## 실행 파일 만들기

Windows 11 x64 배포 ZIP 생성: `./gradlew.bat :app:packageWindowsZip`

결과: `app/build/distributions/Tetris-Windows-x64.zip`. 전체를 압축 해제한 후 `Tetris/Tetris.exe`를 실행합니다.
아이콘과 전용 Java 21 런타임이 포함되므로 받는 사람은 Java를 설치하지 않아도 됩니다.
macOS·Linux에서는 해당 OS에서 `bash gradlew :app:packageZip`을 실행합니다. macOS ZIP을 풀고 Finder에서 `Tetris.app`을 엽니다.

Windows 패키지 자동 검증: `./gradlew.bat :app:verifyWindowsPackage`. 배포 방법 (`docs/distribution.md`)

프로젝트 관리·AI 작업 기준은 문서 지도 (`docs/README.md`)에서 시작합니다.
사람과 AI의 읽는 순서·역할별 요청·리뷰 후 병합 기준은 [read.md](read.md)에 있습니다.
AI 지침 (`docs/ai-guide.md`), 품질·평가 근거 (`docs/quality-and-evaluation.md`), 노션 정리·원문 (`docs/notion/README.md`)을 확인할 수 있습니다.

## 프로젝트 관리

진행 관리는 GitHub 이슈·마일스톤·PR로 하고, 계획·회의 기록은 노션에서 작성해 저장소에 보관 (`docs/notion/README.md`)합니다.

- 노션 링크: [노션] https://app.notion.com/p/3ddd09ed490a80779115ffbaef2ce739?v=3ddd09ed490a8075925f000cdeb56ff9&source=copy_link
- 진행 보드: [tetris 진행 관리](https://github.com/orgs/tetris-swe-team10/projects/1) — 전체 이슈의 상태(Backlog~Done)
- 개발 주기별 할 일: [마일스톤](https://github.com/tetris-swe-team10/tetris/milestones?state=all) — 1차 기본 게임, 2차 아이템 모드, 3차 대전 모드
- 팀원별 업무: 역할 라벨 [A·혜원](https://github.com/tetris-swe-team10/tetris/issues?q=label%3A%22%EC%97%AD%ED%95%A0+A%C2%B7%ED%98%9C%EC%9B%90%22), [B·수연](https://github.com/tetris-swe-team10/tetris/issues?q=label%3A%22%EC%97%AD%ED%95%A0+B%C2%B7%EC%88%98%EC%97%B0%22), [C·서현](https://github.com/tetris-swe-team10/tetris/issues?q=label%3A%22%EC%97%AD%ED%95%A0+C%C2%B7%EC%84%9C%ED%98%84%22)과 이슈 담당자
- 역할 배분과 이유: 역할별 시작점 · 역할 배분 이유 (`docs/tasks/README.md`), 노션 「Agile Planning」·「3차 요구사항 역할 분담 · 2주 계획」(노션 정리 (`docs/notion/README.md`))
- 코드 리뷰: [병합된 PR](https://github.com/tetris-swe-team10/tetris/pulls?q=is%3Apr+is%3Amerged)의 리뷰 기록
- 평가 체크리스트 · [평가표 1](https://docs.google.com/spreadsheets/d/18-g-NM_S75c2fQZOrozNrFA0NFdGRgWq/edit?gid=1611964339#gid=1611964339) · [평가표 2](https://docs.google.com/spreadsheets/d/1lU2ikf1qotHD8JT0zaqvbOMcUpVqQS14cPfk2wiwH_Q/edit?gid=1911909482#gid=1911909482)

```powershell
.\gradlew.bat :app:run
.\gradlew.bat :app:test
.\gradlew.bat :app:uiTest
```

`uiTest`는 실제 JavaFX 창을 사용하는 데스크톱 테스트이며 일반 로직 테스트와 분리되어 있습니다.

게임 시작 전에 난이도를 선택합니다. 한 판 동안 난이도를 변경할 수 없고, 기록은 모드·난이도별로 구분합니다.

점수·난이도 규칙, MVC 책임 분리, 삭제 상태와 팀원 연동 계약은 구현 설명 (`docs/scoring-difficulty.md`)을 참고하세요.

현재 블록의 착지 위치를 고스트 테두리로 표시하고, 좌우 끝에서 세로 점선으로 낙하 범위를 안내합니다.
이동·회전 시 갱신하며 B 암전 중에는 숨깁니다. 고스트 블록 명세 (`docs/ghost-block.md`)

아이템 모드에서 10줄마다 새 NEXT에 작은 폭탄 `E`가 붙습니다.
고정 시 해당 칸 중심 3×3 안의 삭제 대상이 0.3초간 깜빡인 뒤 사라집니다.
폭발 자체로 점수·줄 수를 올리거나 위 블록을 떨어뜨리지 않습니다.
경계 조건과 추가 아이템 연동은 작은 폭탄 명세 (`docs/small-bomb.md`)를 참고하세요.
줄 삭제 `L`은 고정 시 L이 있는 줄을 꽉 차지 않아도 삭제하며, 점수·줄 수는 일반 줄 삭제와 같습니다. 줄 삭제 명세 (`docs/line-clear-item.md`)
무게추 `W`는 너비 4칸 블록으로, 처음 닿으면 좌우가 잠기고 아래 4열을 한 칸씩 뚫으며 지운 뒤 바닥에서 사라집니다(파괴분 무득점). 무게추 명세 (`docs/weight-item.md`)

전체 코드의 Line Coverage 보고서는 아래 명령으로 생성합니다. `uiTest`는 데스크톱이 필요합니다.

```powershell
.\gradlew.bat :app:test :app:uiTest :app:jacocoTestReport
```

보고서: `app/build/reports/jacoco/test/html/index.html`

## 팀원이 읽을 문서 (2026-11-18)

### 세 사람 공통

| 문서 | 왜 읽나 |
| --- | --- |
| [평가표 1](https://docs.google.com/spreadsheets/d/18-g-NM_S75c2fQZOrozNrFA0NFdGRgWq/edit?gid=1611964339#gid=1611964339) · [평가표 2](https://docs.google.com/spreadsheets/d/1lU2ikf1qotHD8JT0zaqvbOMcUpVqQS14cPfk2wiwH_Q/edit?gid=1911909482#gid=1911909482) | 평가 체크리스트 원본 |
| 역할별 시작점 (`docs/tasks/README.md`) | A/B/C 책임, 공통 완료 기준, 역할 배분 이유 |
| 3차 역할·인터페이스 (`docs/coordination/req3-roles.md`) | 대전·P2P에서 서로 넘겨주는 클래스와 값 |
| 작업 현황 (`docs/coordination/status.md`) | 최근 인수인계와 남은 일 |
| 품질·평가 근거 (`docs/quality-and-evaluation.md`) | 테스트 선별 실행, 커버리지 측정 방법 |
| [진행 보드](https://github.com/orgs/tetris-swe-team10/projects/1) · [마일스톤](https://github.com/tetris-swe-team10/tetris/milestones?state=all) | 이슈 상태와 개발 주기별 할 일. 새 이슈는 마일스톤과 역할 라벨을 붙인다 |

### 역할별

| 역할 | 먼저 읽을 문서 | 나에게 온 요청·의견 요청 |
| --- | --- | --- |
| A 혜원 | A 할 일 (`docs/tasks/A-local-versus.md`), A 평가 시연 (`docs/tasks/A-evaluation.md`)(PR #66 병합 후) | 없음 |
| B 수연 | B 할 일 (`docs/tasks/B-network-lobby.md`) | [R-A-003 체크리스트 확인](https://github.com/tetris-swe-team10/tetris/issues/67), P-A-002 리디자인 의견 (`docs/coordination/proposals/P-A-002.md`) |
| C 서현 | C 할 일 (`docs/tasks/C-design-p2p-game.md`) | [R-A-003 체크리스트 확인](https://github.com/tetris-swe-team10/tetris/issues/67), P-A-002 리디자인 의견 (`docs/coordination/proposals/P-A-002.md`), PR #66·#68 리뷰 |

### 지켜야 할 것

- 동료 리뷰 후 병합. 작성자·AI의 자체 점검은 리뷰로 인정하지 않는다. 자동 병합은 쓰지 않는다.
- 제안·요청·질문 문서는 PR 없이 main에 바로 올린다(D-011). 코드·명세·운영 문서는 PR로 올린다.
- `app/bin` 같은 IDE 산출물과 개인 설정은 커밋하지 않는다. 선별 테스트 통과를 커버리지 70% 달성으로 표현하지 않는다.

## 디렉토리 구조

```text
tetris/
├─ README.md              이 파일: 실행·배포, 읽을 문서, 구조
├─ read.md                AI·사람의 작업 읽는 순서
├─ AGENTS.md, CLAUDE.md   AI 공통 작업 규칙
├─ app/
│  ├─ build.gradle        빌드·테스트(test/uiTest)·JaCoCo·Windows 패키징
│  ├─ bin/                IDE 산출물(커밋 금지)
│  └─ src/
│     ├─ main/java/com/team10/tetris/
│     │  ├─ App, Launcher         프로그램 시작점
│     │  ├─ controller/           화면 전환(AppController)
│     │  ├─ game/                 게임 규칙: 보드·블록·점수·난이도·엔진
│     │  │  ├─ item/              아이템 E·L·W·B·K
│     │  │  └─ versus/            같은 PC 대전: 공격 줄·승패·시간제한
│     │  ├─ input/                키 설정·입력(1인·2인·메뉴)
│     │  ├─ net/                  P2P 연결 계약(인터페이스·메시지)
│     │  ├─ score/                스코어보드 저장·순위
│     │  ├─ screen/               시작 메뉴·모드 선택 화면
│     │  ├─ settings/             설정 화면·저장·키 설정 창
│     │  └─ ui/                   게임 화면·보드 그리기·종료 화면·스코어보드
│     ├─ main/resources/com/team10/tetris/   CSS·폰트·아이콘
│     └─ test/java/com/team10/tetris/        main과 같은 패키지별 테스트
├─ docs/
│  ├─ README.md           문서 지도
│  ├─ tasks/              역할별 할 일, 시연 체크리스트, A 평가 시연
│  ├─ coordination/       협업 기록
│  │  ├─ proposals/       제안서 P-역할-번호
│  │  ├─ requests/        요청서 R-역할-번호
│  │  ├─ questions.md     질문 Q-번호
│  │  ├─ decisions.md     결정 D-번호
│  │  ├─ status.md        현황·인수인계
│  │  └─ req3-roles.md    3차 역할·인터페이스
│  ├─ notion/             노션 정리와 원문 보관(archive는 수정 금지)
│  └─ *.md                기능 명세: 점수·설정·고스트·아이템·폰트·배포
├─ packaging/             Windows 배포 안내문
├─ tools/                 아이콘 생성, Windows 패키지 검증 스크립트
├─ gradle/, gradlew*      Gradle wrapper·의존성 버전
└─ .github/               이슈·PR 템플릿
```
