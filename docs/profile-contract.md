# 게스트 프로필과 서버 연동 약속 (Claude ↔ Codex)

> **단일 계약이 우선한다(D-018/D-019, 2026-11-28).** 서버 연동의 유일한 기준은 [profile-online-contract.md](https://github.com/tetris-swe-team10/tetris/blob/main/docs/coordination/profile-online-contract.md)(main)이다. 이 문서와 다르면 그쪽을 따른다. 특히 로컬 점수 필드는 `coins`가 아니라 **`points`**(게임 점수, 서버로 올리거나 서버 값으로 덮어쓰지 않음)이고, 서버 전송용 자료형은 토큰 없는 `OnlineProtocol.PublicProfile`이다. 아래 내용 중 「서버가 코인·보유 스킨을 기준으로 덮어쓴다」는 설명은 이 단일 계약으로 대체됐다.

가입 없이 쓰는 게스트 프로필의 저장 규칙. 서버·랭킹·구매를 맡는 쪽(Codex)이 이 약속에 맞춰 붙인다. 이슈 #139.

## 프로필 값 (`profile/GuestProfile`)
| 필드 | 뜻 | 규칙 |
| --- | --- | --- |
| `id` | 설치별 임의 UUID | 설치할 때 한 번 만든다. 하드웨어 식별자는 읽지 않는다. **공개해도 되는 이름표**일 뿐이며 이것만으로 구매·랭킹 권한을 주면 안 된다 |
| `nickname` | 대전 상대·순위표에 보이는 이름 | `Nickname` 규칙: 제어 문자 없음, 공백 정리, 1~12자. 서버도 같은 규칙으로 다시 검증한다 |
| `ownedSkins` | 보유 스킨 이름 모음 | 기본 스킨 `default`는 항상 포함 |
| `equippedSkin` | 장착 스킨 | 보유 스킨 중 하나 |
| `serverToken` | **서버가 발급한 비밀 토큰** | 서버를 처음 쓸 때 서버가 발급해 클라이언트가 저장한다. 없으면 null. 화면·로그에 찍지 않고(`toString`은 가림) 다른 사람에게 보내지 않는다 |

## 저장소 (`profile/ProfileStore`)
```java
GuestProfile load();                       // 없으면 새로 만들어 저장 후 반환. 같은 PC는 항상 같은 id
void save(GuestProfile profile) throws IOException;
```
- 지금 구현은 `LocalProfileStore`: 설정 파일과 같은 폴더의 `profile.properties`(`~/.team10-tetris/`). 값이 깨지면 키마다 따로 복구한다(올바른 id는 유지).
- 앱에서는 `GameSettings.getProfile()/getNickname()/setNickname()`으로 쓴다. 설정 초기화는 프로필을 바꾸지 않는다.
- 닉네임은 설정 화면의 「닉네임」 줄에서 바꾼다.

## 서버와 붙일 때 (Codex 몫)
1. **발급**: 서버는 처음 보는 `id`에 `serverToken`을 발급하고, 이후 요청은 `id + serverToken` 쌍으로 확인한다. 토큰 없는 `id`로 구매·MMR 변경을 받지 않는다.
2. **서버가 기준**: 온라인 자산(보유 스킨·재화·MMR)은 서버가 기준이다. 서버에 연결하면 로컬의 `ownedSkins`·`equippedSkin`은 서버 값으로 덮어쓴다(`ProfileStore` 구현을 서버와 맞추는 것으로 끼운다). 로컬 값은 오프라인 표시용이다.
3. **닉네임 중복·금칙어**는 서버가 정한다. 로컬은 형식만 확인한다.
4. **복구**: `profile.properties`를 잃으면 `id`가 바뀌어 서버 쪽 자산과 끊긴다. 복구 코드·프로필 이전 방법은 서버 쪽 과제(미정).
5. 토큰은 파일에 평문으로 저장된다(POSIX는 소유자만 읽기, Windows는 사용자 폴더 권한). 더 강한 보관이 필요하면 별도 과제.

## 한계
- 스킨·상점 화면, 닉네임을 채팅·대기실에 표시하는 연결은 다음 작업이다(채팅은 PR #135 병합 뒤).
- 재설치·PC 변경 시 복구는 아직 없다.

검증: `GuestProfileTest`(규칙·파일·복구·설정 연결), `NicknameUiTest`(변경 창·설정 줄).
