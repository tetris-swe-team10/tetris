# B · 수연 · 리팩토링과 P2P 대기실

목표: 공용 표시·입력 구조와 연결 시작부터 양쪽 준비 완료까지 책임진다.
출처·공통 완료 기준: [작업 시작점](README.md).

## 1주차

- [ ] 현재 전체 Line Coverage 측정, 기준 커밋·명령·부족 패키지 공유
- [ ] `GameView` 그리기를 `BoardRenderer` 구현으로 분리
- [ ] 회색 칸·받은 공격·고스트·암전·아이템 연출 포함
- [ ] 게임 루프와 입력 분리, 씬 입력을 플레이어별 전달 가능하게 유지
- [ ] 기존 1인 게임 영향 부분과 분리한 코드 테스트, PR 작성 → A 리뷰

## 2주차 · P-1~P-4, P-7 감지, P-8~P-10

- [x] `ConnectionChannel`: Socket/ServerSocket 연결·해제·송수신 스레드 — `SocketConnectionChannel`, localhost 테스트 `SocketConnectionChannelTest` (#74)
- [ ] 랙·끊김 감지, `ConnectionState`·`latencyMs` 제공
- [ ] P2P 메뉴·서버 IP·클라이언트 IP·접속 진행·최근 IP 저장
- [ ] 서버만 모드 선택, 양쪽 준비 완료 후 시작
- [ ] 대기실 수신 핸들러에서 `P2pGameLauncher.start` 동기 호출
- [ ] 끊김 오류 → P2P 첫 화면, 게임 종료 후 대기실 재사용
- [ ] localhost 연결·준비·시작·끊김·재연결 자동 테스트
- [ ] 최종 커버리지 측정·공유 (70% 공동 책임)

## 연동 경계

C는 `ConnectionChannel`을 사용해 게임 중 스냅샷·공격·종료를 송수신한다.
콜백은 메시지 순서대로 하나씩 전달한다. `start`가 반환되기 전에 C가 게임 수신 핸들러를 설치한다.
A 화면도 공용 렌더러를 주입받으므로 기존 `BoardRenderer` 시그니처를 유지한다.
랙/끊김 기준은 팀 결정 필요 항목이며, 자동화 결과를 실제 LAN 200ms 측정 결과로 쓰지 않는다.
