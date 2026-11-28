# 전용 온라인 서버 — demo-main 추가 기능

2026-11-28 · Codex 서버/온라인 담당 구현. 교수님 평가용 main과 별개이며, Claude의 상점·채팅·V13 화면 연동은 후속 작업이다.

## 실행과 확인

Java 21이 필요하다. 프로젝트 루트에서 서버와 게임을 **각각 다른 터미널**로 실행한다.

```powershell
.\gradlew.bat :app:runServer
.\gradlew.bat :app:run
```

게임의 P2P 접속 화면 → **전용 서버** → 주소 `127.0.0.1`, 포트 `52012` → 닉네임 입력 후 접속한다. 두 게임 창으로 같은 서버에 접속하고, 한쪽에서 방을 만든 뒤 다른 쪽에서 방 코드로 입장한다. 참가자 준비 → 방장 시작 순서다. 결과 화면의 **재대전 동의**는 전원이 동의했을 때 다음 판을 시작한다. 한 명만 누르면 대기한다.

```powershell
.\gradlew.bat :app:serverZip
```

`app/build/distributions/Tetris-Online-Server.zip`을 전부 풀어 Windows는 `start-server.bat`, macOS/Linux는 `./start-server.sh`로 실행한다. Java 런타임은 포함하지 않는다. 게임 JAR·기존 엔진과 의존성을 그대로 사용하며 서버 실행은 JavaFX 창을 만들지 않는다. 별도 인자는 예를 들어 다음과 같다.

```powershell
.\start-server.bat --port 52013 --bind 127.0.0.1 --data .\server-data\accounts.bin
```

## 다른 PC에서 접속

기본값은 같은 PC에서만 접속할 수 있다. 외부 주소에 바인딩하거나 원격 서버에 접속할 때는 **TLS가 필수**다. 운영자는 서버 이름/IP에 맞는 SAN이 있는 인증서와 개인 키 저장소를 준비하고 클라이언트가 발급자를 신뢰하도록 설정한다. 인증서/호스트 이름 검증을 끄는 옵션은 제공하지 않는다.

압축을 푼 서버 폴더에서 Java의 표준 키 저장소 속성을 사용한다. 아래 경로와 비밀번호는 운영 환경 값으로 바꾼다. 비밀 값은 저장소에 커밋하지 않는다.

```powershell
java -Djavax.net.ssl.keyStore=C:\private\server.p12 -Djavax.net.ssl.keyStorePassword=YOUR_PASSWORD -cp "lib/*" com.team10.tetris.server.ServerMain --bind 0.0.0.0 --port 52012 --tls
```

클라이언트도 신뢰할 수 있는 인증서를 사용해야 한다. 사설 CA를 쓰는 경우 게임 JVM에 `javax.net.ssl.trustStore`와 `javax.net.ssl.trustStorePassword`를 설정한다(예: 게임 실행 터미널의 `JAVA_TOOL_OPTIONS`). 접속 화면에서 인증서와 일치하는 서버 이름, 포트, TLS를 선택한다. 방화벽 포트 허용·공인 주소/포트 전달·인증서 배포는 운영자가 준비한다. **실제 두 PC LAN/인터넷 접속은 이번 자동 검증에 포함하지 않았다.**

## 구조와 판정

- `DedicatedServer`의 단일 실행기에서 방과 계정을 변경한다. `ServerRoom`이 기존 `MultiRoom`과 서버 내부의 `MultiMatch`들을 재사용한다. 클라이언트는 `Play(GameCommand)`만 보내고 서버가 엔진·점수·공격·승패를 결정한다. 클라이언트의 보드/점수/승리 주장 메시지는 받지 않는다.
- 친선전은 2~4명, 경쟁전은 일반 규칙·보통 난이도 2명이다. 방 코드는 혼동 문자를 제외한 임의 영숫자 6자리다. 방장 이탈 시 남은 참가자에게 방장을 넘기며 서버 프로세스는 유지한다.
- 경쟁전은 서버 결과만 MMR에 반영한다. 친선전은 MMR을 바꾸지 않는다. 결과·재화·MMR은 경기 ID별로 한 번만 함께 저장한다. 저장 실패 시 이전 계정 상태를 유지하고 재시도하며, 해당 방의 새 입장/시작/재대전을 막는다.
- 토큰 인증, 중복 로그인 차단, 프레임 256KiB, 수신·송신 대기열 32개, 접속 32개, 방 8개, 인증 대기 10초, 세션 요청 초당 120개 제한을 둔다. 기존 P2P 스트림 형식은 유지하고 전용 서버만 길이 제한 프레임을 사용한다.

## Claude가 연결할 API

공유 타입은 [프로필 계약](coordination/profile-online-contract.md)을 따른다. `OnlineClient.connect(host, port, tls, Platform::runLater)`로 접속하고 `onMessage`에서 `OnlineProtocol` 응답을 받는다. 메시지 리스너는 한 개이므로 화면 전환 시 소유권을 넘긴다. 아래는 순서 예시이며 UI가 직접 잔액·보유 목록을 바꿔 서버에 저장하지 않는다.

| 요청 | 응답/동작 |
| --- | --- |
| 최초 `Register(localProfile.id(), nickname)` | `Registered(id, token, account)`, `Catalog` |
| 재접속 `Login(id, token)` | `Profile(account)`, `Catalog` |
| `GetProfile`, `Rename(nickname)` | `Profile`; 닉네임 변경은 방 밖에서만 허용 |
| `BuySkin(skinId)`, `EquipSkin(skinId)` | 서버가 보유·잔액 확인/저장 후 `Profile` 반환 |
| `ListRooms`, `CreateRoom(title, mode, config)`, `JoinRoom(code)` | `Rooms` 또는 본인 좌석/방 코드가 포함된 `RoomState` |
| `Ready(boolean)`, `Start`, `Play(command)` | 서버 판정 이후 `RoomState` |
| `Rematch(boolean)`, `LeaveRoom` | 전원 동의 시 다음 판; 퇴장 시 `LeftRoom` |
| `Leaderboard(1..100)` | 경쟁전 기록이 있는 계정의 `Ranking` |

오류는 `Error(code, message)`다. 전용 코드는 `AUTH_REQUIRED`, `ROOM_NOT_FOUND`, `ROOM_FULL`, `ROOM_IN_PROGRESS`, `NOT_OWNER`, `NOT_READY`, `STORE_FAILED`이며 나머지 잘못된 요청은 `INVALID_REQUEST`다. 연결 실패는 `ConnectionState.DISCONNECTED`로 전달한다.

현재 기능 확인용 `OnlineHubScreen`은 첫 서버 접속 시 UUID를 생성하고, 서버별 자격 증명을 사용자 홈 `.team10-tetris/online-credentials.properties`에 저장한다. Claude의 로컬 `ProfileStore` 연결 시 최초 Register에 기존 게스트 UUID를 넘기고 Profile 응답을 로컬 캐시로 저장한다. 비밀 토큰은 GuestProfile에 넣지 않는다. 서버 주소 표기가 바뀌면 현재 자격 증명 키도 달라지므로 같은 주소 표기를 유지한다. 토큰 분실 시 UUID만으로 복구할 수 없다.

## 첫 버전 기본값과 한계

다음 수치는 **구현 기본값이며 팀 합의·과제 원문 요구사항이 아니다.** 최초 MMR 1000, Elo K=32, MMR 하한 0, 1위 10코인·그 외 5코인, 기본 리바이 무료·아르민 20코인이다. 동률 1위도 10코인이다. 유료 결제·자동 매칭·게스트 중복 생성/승부 조작 방지 시스템은 없다. 경쟁전도 방을 만들어 입장하는 방식이다.

계정은 서버 파일에 저장하고 토큰은 SHA-256 해시로 보관한다. 한 서버 프로세스가 파일 하나를 단독 사용한다. 원자적 파일 교체를 사용하므로 지원하는 로컬 파일시스템이 필요하다. 서버를 끄면 진행 중 게임/방은 복구하지 않는다. 결과 저장이 계속 실패하는 동안 서버까지 종료하면 미저장 결과는 복구할 수 없다. 운영 백업과 파일 접근 권한은 운영자가 관리한다. 계정 수가 커지면 파일 전체 저장 방식은 DB로 교체해야 한다.

Claude 소유인 채팅·이모티콘 UI, 상점·스킨 UI, 음량/소리·V13 디자인은 이 PR에 섞지 않는다. 현재 전용 서버는 채팅 메시지를 중계하지 않으며 후속 연동이 필요하다. `MenuMusic`의 게임 화면 분류에도 `MultiGameView`를 추가하는 연결이 필요하다.

## 검증 범위

관련 단위/실제 TCP 테스트에서 인증·잘못된 방 코드·준비/시작·권한·클라이언트 결과 위조 거부·게임 종료·전원 재대전·방장 이전·구매/장착·서버 재시작 복구·MMR 중복 반영 방지·디스크 저장 실패를 확인했다. TLS는 임시 인증서로 신뢰 연결 성공과 잘못된 서버 이름 거부를 확인했다. UI 테스트는 실제 서버에 두 화면을 연결하여 입장→시작→결과→재대전을 확인했다.

기존 P2P `SocketConnectionChannelTest`, 다인 대전 `MultiRoomTest`/`MultiFinalScoreTest`/`MultiLocalhostTest`, 관련 화면 테스트도 선별 검증했다. 최종 송신 제한 보완까지 서로 다른 테스트 59건이 통과했다(중복 실행 제외). Windows에서 실제 ZIP을 풀어 JAVA_HOME만 설정된 환경의 start-server.bat 실행과 Unix 스크립트 LF/실행 권한도 확인했다. macOS/Linux 실제 실행은 하지 않았다.

전체 테스트·공식 커버리지·최소 사양 측정·실제 두 PC 지연·최종 디자인/스피커 확인은 별도다.
