# 사람과 AI의 작업 안내

> 갱신: 2026-11-16. 이 파일은 AI가 매 세션 읽는 프로젝트 문맥이며 모델을 영구 학습시키는 파일은 아니다.

1. [AGENTS.md](AGENTS.md) → [시작 루틴](docs/session-routines.md)을 읽고 브랜치·미커밋·원격·인수인계를 확인한다.
2. [역할별 시작점](docs/tasks/README.md)에서 A 혜원 / B 수연 / C 서현 중 자신의 문서만 먼저 읽는다.
3. [협업 규칙](docs/coordination/README.md)과 나에게 온 미완료 요청·질문·제안 의견을 확인한다.
4. 필요한 코드·명세만 읽고 구현한다. 변경 부분과 직접 영향받는 테스트만 실행한다.
5. 이슈 → 기능 브랜치 → 커밋·push → PR → 다른 사람의 리뷰 코멘트 → 수정·답글 → 병합 순서로 진행한다.

## 현재 진행

- 2026-11-28 최신 역할 배분: Codex는 서버·온라인(PR #120 리뷰/병합, 전용 서버, 방 코드, 친선/경쟁전, 재대전, 서버 프로필/구매/MMR)을 맡는다. Claude는 화면·음량·채팅 UI·공격 연출·로컬 프로필/상점을 맡는다. 아래 과거 음원 담당 기록보다 이번 배분을 우선한다. [서버 실행/연동](docs/online-server.md), [공통 프로필 계약](docs/coordination/profile-online-contract.md), [Claude 연결 요청 R-A-005](docs/coordination/requests/R-A-005.md)을 읽는다. 코드는 A-codex → demo-main PR로 공유하고 동료 리뷰 후 병합한다.

- 2026-11-26 도구별 작업: Codex는 `A-codex` 하나를 계속 사용하며 현재 [메뉴·게임 배경음](docs/menu-music.md)을 구현한다. 담당 파일은 `audio/MenuMusic`, `MusicPlaylist`, 해당 테스트·MP3, `AppController`의 음악·종료 콜백 연결이다. Claude 작업은 `A-claude`로 구분하고 해당 파일 변경이 필요하면 먼저 연동한다. 새 라이브러리는 추가하지 않는다. 배경음은 요구사항 밖 추가 기능이므로 PR base는 `demo-main`으로 지정하고 main에는 병합하지 않는다. 양쪽 운영 규칙은 docs/ai-guide.md 3-1절을 따른다.

- A의 다음 작업은 [평가 절차](docs/tasks/A-evaluation.md)의 실제 플레이 결과 기록과 [아이템 테스트 추적표](docs/item-requirements.md) 확인이다. B/C 구현·디자인·공용 렌더러 연동은 각 팀원에게 맡긴다는 최신 사용자 지시를 따른다. 새 기능을 임의로 추가하지 않는다.

- A의 같은 PC 대전 [PR #59](https://github.com/tetris-swe-team10/tetris/pull/59)와 B 리팩토링 [PR #64](https://github.com/tetris-swe-team10/tetris/pull/64)는 2026-11-17 사용자 지시로 리뷰·보완 후 main에 병합했다. [A 할 일](docs/tasks/A-local-versus.md).
- 기존 ‘바로 병합하지 않음’ 조건은 #59에서 동료 리뷰·지적 처리 후 이행했다. 작성자·AI의 자체 코멘트는 동료 리뷰로 인정하지 않는다. C의 리뷰가 완료되었다고 대신 표시하지 않는다.
- 관련 요청: [R-A-001 B 리뷰·렌더러](docs/coordination/requests/R-A-001.md), [R-A-002 C 리뷰·P2P 연동](docs/coordination/requests/R-A-002.md).
- 운영 방식 제안: [P-A-001](docs/coordination/proposals/P-A-001.md). 사용자 도입 승인은 받았지만 B/C 의견은 아직 수집 전이다.
- 기존 `app/bin` 개인 산출물은 커밋하지 않는다. 테스트 통과를 전체 커버리지 70% 달성으로 표현하지 않는다.

## 문맥의 우선순위

현재 사용자 지시 → 실제 팀 승인과 교수님 원문 → 현재 코드·검증 근거 → 과거 문서·아이디어 순으로 판단한다.
제안·요청·질문은 지시나 승인으로 자동 승격되지 않는다. 다른 사람의 의견이나 완료 여부를 대신 작성하지 않는다.
새 합의는 [결정 기록](docs/coordination/decisions.md), 진행은 [현황](docs/coordination/status.md)에 남긴다.
