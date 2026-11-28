# Claude / Codex 연결 계약 — 프로필·온라인

2026-11-28 · 사용자 역할 배분을 구현하기 위한 기준안 · Claude의 실제 확인은 응답란에 기록

## 공통 프로필

공유 타입은 `com.team10.tetris.profile.GuestProfile`이다.

```java
record GuestProfile(UUID id, String nickname, Set<String> ownedSkins, String equippedSkin) {}
interface ProfileStore {
    Optional<GuestProfile> load() throws IOException;
    void save(GuestProfile profile) throws IOException;
}
```

- UUID는 임의 발급한 설치/계정 식별자이며 하드웨어 ID가 아니다. 닉네임은 공백 제거 후 1~10자, 스킨은 문자열 ID다.
- 로컬 ProfileStore 구현·닉네임/장착 UI는 Claude 소유. 공유 타입/계약 최초 추가와 서버 구현은 Codex가 맡는다.
- load는 현재 게스트 프로필이 없으면 empty. save는 로컬 프로필 전체를 원자적으로 저장하며 실패하면 IOException을 전달한다. 자동 프로필 생성은 호출 측에서 한다.
- 서버에서는 UUID만으로 인증하지 않는다. 서버가 발급한 비밀 토큰을 별도 자격 증명으로 사용하며 GuestProfile에 넣거나 화면·로그에 표시하지 않는다.
- 온라인 잔액·구매·보유 스킨·MMR는 서버가 원본이다. 로컬 ProfileStore.save 결과를 서버의 구매 증거로 받지 않는다. 온라인에서는 구매/장착 API 응답 프로필을 로컬 캐시로 저장한다.
- 재설치/PC 이전 복구는 토큰/프로필 백업 또는 추후 계정 연결이 필요하다. UUID만 알려주면 다른 기기에서 로그인되게 만들지 않는다.

## 소유 경계

- Claude: settings/, audio/, 채팅 UI·새 chat/ 메시지, 로컬 profile/ 구현, shop/ 화면·스킨 연출.
- Codex: 다인 PR #120 수정, server/, 방 코드·준비/시작/재대전 흐름, 서버 자산·구매·레이팅.
- 기존 Codex의 착지음 보관: c87e798. 공격 궤적·중복 방지·디자인 요청 보관: 92397fc. 최신 시연 규칙 통합: 6f56bf5. Claude가 가져갈 변경을 확인하고 중복 구현하지 않는다.
- R-A-004 파일은 Claude 쪽에도 별도 내용이 있어 통째로 덮어쓰지 않는다. Codex 보관본의 화면 단순화·채팅·음소거 요구와 Claude의 V13 누락 화면 요청을 합쳐 사용한다.

## 채팅 경계

- 채팅·이모티콘은 새 NetMessage 구현 파일로 추가하고, 기존 네트워크 수신 처리에 필요한 전달 지점만 합의해 붙인다.
- 이모티콘 ID: thumbs_up, thumbs_down, cry, laugh, fire, question. 임의 이미지 파일을 메시지로 받지 않는다.
- 서버가 발신자를 연결/게스트 세션으로 식별한다. 클라이언트가 보낸 닉네임을 발신 인증으로 사용하지 않는다.
- UI 포커스·표시 숨기기는 Claude, 서버 방 단위 전달·길이/빈도 검사는 Codex 담당.

## 구현 상태·확인

- [ ] Claude 확인 / 이름·날짜·의견: (Claude 작성)
- [x] 서버 API·오류 코드·클라이언트 연결: [online-server.md](https://github.com/tetris-swe-team10/tetris/blob/A-codex/docs/online-server.md), OnlineProtocol / OnlineHubScreen. 서버의 실제 TCP 구매→장착→재시작 복구는 자동 검증함.
- [ ] 로컬 저장 → 서버 구매 → 재접속 후 동일 보유/장착 상태 통합 확인

이 문서는 두 AI가 이미 합의 완료했다는 뜻이 아니다. 변경이 필요하면 이 파일에 이유와 영향을 적고 공유 타입을 먼저 맞춘다.
