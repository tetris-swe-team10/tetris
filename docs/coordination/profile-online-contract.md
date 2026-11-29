# 프로필 단일 계약 — Claude / Codex

2026-11-28 · D-018 / D-019 · 사용자가 Codex에 기준 선택을 위임하여 확정. Claude의 확인과 최종 UI 반영은 별도다.

**로컬 프로필은 Claude 구현으로 통일한다.** 이 문서가 유일한 연동 기준이다. 기존 Codex의 4필드/Optional 초안과 Claude의 docs/profile-contract.md에서 다른 설명은 이 결정으로 대체한다. 이미 설정·로컬 저장·상점에서 사용하는 모델을 유지하는 것이 수정 범위가 작다.

## 유일한 로컬 계약 — Claude 소유

패키지: `com.team10.tetris.profile`.

```java
record GuestProfile(String id, String nickname, Set<String> ownedSkins,
                    String equippedSkin, String serverToken, int points) {}
interface ProfileStore {
    GuestProfile load();
    void save(GuestProfile profile) throws IOException;
}
```

- ID: 설치 시 한 번 생성한 UUID 문자열. 공개 식별자이며 권한 증명이 아니다. 서버 경계에서 UUID로 파싱할 수 있지만 로컬 필드는 String으로 유지한다.
- 닉네임: Claude의 Nickname.clean/isValid 규칙으로 공백 정리·제어 문자 제거 후 1~12자(현재 Java String.length 기준). 서버도 같은 규칙으로 다시 검증한다. 중복/금칙어 정책을 이번에 새로 추가하지 않는다.
- 스킨: 불변 보유 집합에 `default`를 항상 포함하고 장착은 보유 항목만 허용한다. Codex의 초기 기본값 `levi`는 대체 대상이다. 기존 자산을 단순 이름 변경만으로 삭제하거나 구매 권한으로 승격하지 않는다. 판매 목록·가격 변경은 별도다.
- serverToken: 서버 발급 비밀 또는 null. 로컬 저장용이며 로그에서는 가린다. GuestProfile 전체를 채팅·순위표·상대 보드·서버 요청으로 직렬화하지 않는다.
- points: 0 이상인 Claude의 로컬 게임 점수다. 동시 진행된 상점 변경(bc28c93~81c61e1)에 맞춰 D-019에서 초기 coins 필드를 대체했다. 서버 로그인/구매 응답으로 이 값을 덮어쓰지 않는다. 온라인 Account.coins/MMR의 증명이 아니며 서버로 업로드해 합치지 않는다. 온라인 재화 정책을 게임 점수로 통합하는 것은 별도 결정/구현이다.
- load: 없으면 생성·저장을 시도한 뒤 직접 반환한다. Optional/checked IOException을 추가하지 않는다. 저장 실패는 알리고 영구 보존 성공으로 표시하지 않는다. 같은 실행 중에는 동일 ID를 유지한다.
- save: 로컬 파일 저장이며 실패하면 IOException. 이 동기 메서드 안에서 네트워크 응답을 기다리지 않는다. 기존 5인자 생성자는 points=0 호환용으로 유지할 수 있다.

확인 근거: PR #140 HEAD 63e571f는 5필드다. Claude의 원격 A-claude-shop 81c61e1에는 points 포함 6필드와 5인자 호환 생성자가 있다. Codex는 이 커밋의 profile 파일 4개를 동일한 Git blob으로 채택했다. Claude의 별도 D-018 확인을 대신 주장하지 않는다.

## 서버 연결 — Codex 소유

- Codex는 profile/GuestProfile.java·ProfileStore.java·Nickname.java·LocalProfileStore.java의 다른 버전을 중복 정의하지 않는다. #141의 독립 4필드/Optional 정의를 제거하고 Claude 버전을 의존 기준으로 삼는다.
- 서버 전송/저장은 Codex 소유 `OnlineProtocol.PublicProfile`(ID·닉네임·보유·장착만)과 기존 Account(코인·MMR·전적)로 연결한다. PublicProfile에는 토큰이 없다. 이 자료형은 두 번째 로컬 프로필 계약이 아니다.
- 첫 등록은 로컬 ID/닉네임만 요청한다. 서버가 토큰을 발급한다. 이후 서버 주소에 연결된 ID+토큰으로 로그인한다. 서버가 구매·장착·경기 결과·MMR를 검증하고 확정한다.
- 응답을 받은 연결부가 ProfileStore.save로 서버 값을 캐시한다. 로컬 보유 목록·코인을 서버에 업로드해 합치거나 권한을 얻지 않는다. 저장 실패 시 이전 파일을 유지하고 실패를 알린다.
- 서버별 자격 증명은 기존 GuestCredentials를 사용한다. 로컬 serverToken 한 필드만으로 대상 서버를 추정하거나 다른 서버의 토큰을 새 서버에 자동 전송하지 않는다. serverToken은 마지막 인증 서버 값의 로컬 캐시다.
- 다른 ID의 서버 응답을 기존 로컬 프로필에 덮어쓰지 않는다. 이미 발급한 계정/토큰이 있으면 새 ID 자동 발급·자산 병합으로 해결하지 않고 기존 자격 증명을 보존해 안내한다.
- 기존 서버/로컬 파일은 호환 처리와 보존 테스트가 필요하다. 읽기 실패를 삭제·초기화로 해결하지 않는다. 기존 ID·토큰·구매 내역을 보존한 뒤 배포한다.

## 충돌 방지와 반영 순서

| 담당 | 소유 파일 | 다음 조치 |
| --- | --- | --- |
| Claude | profile/, 설정·상점·스킨 UI, docs/profile-contract.md | 위 계약 유지. docs/profile-contract.md 상단에 이 문서 링크와 D-018/D-019 우선 명시. 공유 필드 변경은 이 문서에 먼저 기록 |
| Codex | server/, OnlineProtocol, 서버 저장/네트워크 연결·테스트 | 중복 profile 타입 제거, 토큰 없는 PublicProfile 연결, 12자/default 적용, 저장 호환 처리 |
| 공용 | AppController 등의 진입점 | 필요한 연결만 수정. 상대의 디자인/음량 변경을 통째로 가져오지 않음 |

1. Claude의 프로필 커밋을 의존 기준으로 명시한다. Codex는 최종 #141 diff에 같은 profile 파일의 다른 정의가 남지 않게 한다.
2. 각자 전체 브랜치를 상대 브랜치에 무작정 병합하지 않는다. 공용 파일 충돌은 선택한 정의와 기존 화면 동작을 함께 보존해 해결한다.
3. **현재 #140/#141을 그대로 합쳐 호환된다고 표시하지 않는다.** 계약에 맞춘 코드 수정·관련 테스트·동료 리뷰 후 demo-main에 병합한다.
4. 검증: 로컬 ID 유지→등록/재로그인→서버 구매/장착→재시작 복구, 닉네임 12자 경계/default 보존, 일반 응답·로그에 토큰 없음, 잘못된 토큰·저장 실패·다른 ID 응답 거부. 관련 테스트만 실행한다.

화면·음량·채팅 UI·공격 연출은 Claude, 방/게임 서버·온라인 구매·MMR은 Codex 담당을 유지한다. 채팅 발신자는 서버 세션으로 확인한다. 이모티콘 ID는 thumbs_up / thumbs_down / cry / laugh / fire / question이다. 기존 UI 보관 태그 handoff-codex-ui-20261128은 담당 파일만 대조한다.

## 결정과 구현 상태

- [x] 사용자 위임으로 단일 계약 결정·문서화: A/Codex, 2026-11-28
- [x] Claude 확인: 2026-11-28, [R-A-005 응답](requests/R-A-005.md)
- [ ] Claude 원격 코드 병합: PR #140·#143(프로필·상점), #135(채팅), #155(음악) 병합 대기
- [x] Codex #141의 독립 타입을 Claude 동일 파일로 교체, 토큰 없는 PublicProfile/OnlineProfileSync 연결·기존 파일 호환 구현
- [x] LocalProfileStore→실제 TCP 서버→구매/장착→서버/로컬 재시작 복구 자동 검증
- [ ] Claude 최종 설정/상점 메모리 캐시까지 동일 ProfileStore로 연결 및 동료 리뷰

문서 확정은 양쪽 구현/확인 완료를 뜻하지 않는다. 현행 서버 설명 중 다른 내용은 위 후속 수정에서 갱신한다: [온라인 서버](https://github.com/tetris-swe-team10/tetris/blob/A-codex/docs/online-server.md).
