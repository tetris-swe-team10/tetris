# 다인전·전용 서버 채팅 중계

Codex 담당 서버/전송 구현, Issue #138, A-codex → demo-main PR #141. Claude의 채팅 UI 파일과 PR은 수정/병합하지 않는다.

## 서버 규칙

- `RoomChat.Send(text, emoji)`에서 둘 중 하나만 보낸다. 발신자 ID·닉네임은 요청에 없다. MultiRoom이 연결의 좌석과 이름으로 `RoomChat.Event(sequence, senderId, nickname, text, emoji)`를 만들고 **현재 같은 방 참가자에게만** 보낸다. 전용 서버는 토큰 인증 세션→서버 내부 좌석으로 연결한다.
- 보낸 사람도 서버 에코를 받는다. 클라이언트는 전송 직후 기록을 추가하지 않고 서버 Event만 기록하여 중복을 피한다. 클라이언트가 Event를 보내도 중계하지 않는다.
- 글은 제어 문자 제거·앞뒤 공백 정리 후 1~100자(Java String.length)다. 원문 4096자 초과는 거부한다. 이모티콘은 아래 6개만 받는다.
- 글/이모티콘을 합쳐 **좌석당 1초에 한 번** 허용한다. 거부 결과는 RoomChat.Failure(code, message)로 요청자에게만 보낸다. CHAT_INVALID / CHAT_TOO_LONG / CHAT_TOO_FAST를 사용한다. 방 재입장은 새 좌석이다. 전용 서버의 연결당 전체 요청 제한은 별도로 유지한다.
- 대기실·게임 중·결과 화면 모두 같은 중계를 쓴다. 신규 입장자에게 과거 기록은 재전송하지 않고 채팅을 서버 계정 파일에 저장하지 않는다.

| 서버 표준 ID | 뜻 | Claude 기존 enum ID도 입력으로 허용 |
| --- | --- | --- |
| thumbs_up | 따봉 | THUMBS_UP |
| thumbs_down | 붐따 | BOOM |
| cry | 우는 얼굴 | CRY |
| laugh | 웃는 얼굴 | SMILE |
| fire | 불 | FIRE |
| question | 물음표 | QUESTION |

반환 Event의 emoji는 표준 소문자 ID다. Claude UI가 기존 ChatEmoji를 재사용하면 thumbs_down→BOOM, laugh→SMILE 변환이 필요하다. 파일/이미지 URL을 받지 않는다.

## Claude 화면 연결 API

모든 호출/조회/콜백은 해당 연결의 UI 실행기에서 한다(FX면 FX 스레드).

```java
RoomChatSession chat = multiLobbyFlow.chat(); // P2P 다인전
// 또는 onlineClient.chat();                 // 전용 서버
chat.setOnUpdate(() -> { /* entries()/failure()로 화면 갱신 */ });
chat.sendText("안녕하세요");
chat.sendEmoji("fire");
chat.setMuted(true);
```

- RoomChatSession은 채팅만 가로채고 나머지 게임 메시지는 기존 핸들러에 전달한다. 기록은 최근 100개이며 동일/오래된 sequence는 무시한다. 수신 내용도 다시 검증한다. muted는 이후 상대 글/이모티콘을 기록하지 않으며 내 서버 에코와 게임 메시지는 유지한다. 같은 연결에서만 유지하고 설정 파일에 저장하지 않는다.
- `entries()`는 Event 목록, `failure()`는 마지막 거부 결과다. 내 메시지는 event.senderId와 flow.myId 또는 온라인 RoomState.myId를 비교한다.
- P2P 다인전은 MultiLobbyFlow가 연결을 한 번 감싼다. 게임 launcher.start에 넘어오는 channel도 같은 RoomChatSession이므로 대기실/게임 UI가 같은 객체를 사용한다. 화면을 바꿀 때 새 세션을 만들지 않는다.
- 전용 서버는 OnlineClient가 감싸고 방 상태/퇴장 응답에 따라 ID와 기록을 초기화한다. OnlineGameModel의 수신 핸들러로 바뀌어도 채팅은 유지된다. 새 방/퇴장에서는 이전 기록을 비운다.
- **Claude의 기존 1:1 ChatMessage/EmojiMessage/ChatSession을 이 PR에 복사하지 않았다.** 새 다인 UI는 위 API로 연결해야 한다. 기존 1:1 메시지를 그대로 서버에 보내도 중계되지 않는다. 채팅 입력 포커스·키 차단·배치/음소거 버튼 디자인은 Claude 담당이다.

## 검증

RoomChatTest: 내용·6개 ID/별칭·쿨다운 경계·중복/오래된 이벤트·잘못된 수신 내용·기록 상한·음소거.
MultiRoomTest: 서버가 붙인 좌석/이름·중계·전송 제한.
MultiLocalhostTest: 실제 TCP 3인 입장→대기실 채팅→게임→결과→복귀 후 동일 기록 유지.
DedicatedServerChatTest: 실제 TCP 3연결/2개 방의 격리, 미인증/발신자 위조 거부, 게임 중 전달, 음소거, 퇴장 시 기록 초기화.
관련 기존 접속/게임/프로필/UI까지 선별 40건 통과, serverZip 빌드 성공. 최신 명령/결과는 PR #141에 기록한다.

자동 검증은 한 PC에서 여러 TCP 연결로 진행한다. 실제 두 PC·최종 Claude UI 입력/IME/배치는 [접속 확인표](online-connection-check.md)에서 별도로 확인한다.
