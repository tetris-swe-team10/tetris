# P2P 다인전 채팅 중계

별도 전용 서버는 2026-11-29 사용자 요청으로 제거했다. 여기서 중계하는 서버는 방장 PC가 여는 기존 3~4인 P2P 방의 MultiRoom이다. 1:1 채팅은 [p2p-chat.md](p2p-chat.md)를 참고한다.

- 클라이언트는 RoomChat.Send로 글 또는 이모티콘만 보낸다. MultiRoom이 실제 접속 좌석·닉네임·순번을 붙여 같은 방에 Event를 전달한다. 위조 Event는 중계하지 않는다.
- 글 100자, 좌석당 1초에 한 번, 제어 문자 제거, 이모티콘 6종을 검증한다.
- 이모티콘 ID: thumbs_up / thumbs_down / cry / laugh / fire / question. 기존 별칭 THUMBS_UP / BOOM / CRY / SMILE / FIRE / QUESTION도 입력으로 받는다.
- 대기실·게임·결과·대기실 복귀는 같은 RoomChatSession을 사용한다. 화면이 바뀌어도 기록이 유지되며 최대 100개, 오래되거나 중복된 순번은 무시한다. 음소거하면 이후 상대 메시지를 기록하지 않는다.

화면 연결은 `MultiLobbyFlow.chat()`에서 같은 세션을 받아 `entries()`, `failure()`, `setOnUpdate()`, `sendText()`, `sendEmoji()`, `setMuted()`를 사용한다. 입력/IME/디자인 연결은 별도 UI 작업이다.

검증: RoomChatTest, MultiRoomTest, 실제 TCP 3인 대기실→게임→결과→복귀를 확인하는 MultiLocalhostTest. 수동 두 PC 연결 확인은 [p2p-connection-check.md](p2p-connection-check.md)를 참고한다.
