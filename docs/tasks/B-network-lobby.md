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
- [x] 랙·끊김 감지, `ConnectionState`·`latencyMs` 제공 — 채널 내부 핑/퐁 `ConnectionHealth`, 대기실 지연·랙 표시 (#82, D-013)
  - C 게임 화면은 `channel.latencyMs()`(측정 전 -1)와 상태 `LAGGING`으로 랙을 표시한다. 무응답 5초면 `DISCONNECTED`가 오므로 기존 끊김 처리(`returnToP2pStart`)를 그대로 쓴다
- [x] P2P 메뉴·서버 IP·클라이언트 IP·접속 진행·최근 IP 저장 — 접속 화면 `screen/p2p`(#76), 최근 IP `RecentHosts`(#80)
  - 최근 IP: 접속 성공한 서버 주소만 최근 5개 저장(`사용자 홈/.team10-tetris/p2p-recent-hosts.txt`), 입력칸 미리 채움·목록에서 선택 접속, 깨진 파일은 무시
  - 임시 디자인: C의 시작·모드 선택 스타일을 따른다. 색·모양은 `p2p.css` 맨 위 변수에만 있어 테마를 교체하기 쉽다
- [x] 서버만 모드 선택, 양쪽 준비 완료 후 시작 — `P2pLobbyFlow`·`P2pLobbyScreen` (#78)
- [x] 대기실 수신 핸들러에서 `P2pGameLauncher.start` 동기 호출 — `StartGame` 처리 중 호출, 계약 테스트 `P2pLobbyFlowTest` (#78)
- [ ] 끊김 오류 → P2P 첫 화면, 게임 종료 후 대기실 재사용 — 대기실 끊김·`Exit` 두 출구는 구현했다(#78). 게임 중 끊김 표시는 C 게임 화면 연결 후 확인
  - 대기실 메시지: `LobbyState`(서버 기준 상태, 클라이언트 복귀 여부 포함), `ReadyChanged`(클라이언트 준비 요청·복귀 알림), `StartGame`
  - 게임 후 복귀는 각자 버튼(D-012). 상대가 아직 결과 화면이면 "돌아오는 중"과 함께 준비가 잠기고, 누가 먼저 돌아와도 상태가 맞춰진다
  - C 구현 전에는 `PlaceholderP2pGameLauncher`(게임 준비 중 안내 + 대기실로)를 썼다(2026-11-28 삭제, 실제 `P2pGameScreenLauncher`로 대체). C 구현이 들어오면 `AppController.showP2pLobby`에서 교체하고 이 클래스를 지운다
- [ ] localhost 연결·준비·시작·끊김·재연결 자동 테스트
- [ ] 최종 커버리지 측정·공유 (70% 공동 책임)

## 연동 경계

C는 `ConnectionChannel`을 사용해 게임 중 스냅샷·공격·종료를 송수신한다.
콜백은 메시지 순서대로 하나씩 전달한다. `start`가 반환되기 전에 C가 게임 수신 핸들러를 설치한다.
A 화면도 공용 렌더러를 주입받으므로 기존 `BoardRenderer` 시그니처를 유지한다.
랙/끊김 기준은 팀 결정 필요 항목이며, 자동화 결과를 실제 LAN 200ms 측정 결과로 쓰지 않는다.

메시지에는 record·enum·`List`·기본 값처럼 실제 채널의 수신 허용 목록(`SocketConnectionChannel.INPUT_FILTER`)을 통과하는 타입만 담는다.
`java.time` 등 목록에 없는 타입을 담으면 실제 연결이 끊긴다. `FakeConnectionChannel`도 같은 목록을 적용하므로 테스트에서 먼저 실패한다.
두 PC 수동 확인은 [P2P 연결 확인](../p2p-connection-check.md)의 콘솔 데모로 한다.
