# 로컬 게스트 프로필과 상점 저장 약속

2026-11-29 사용자 요청으로 전용 서버·온라인 인증·코인·MMR 연동을 제거했다. 이 문서는 로컬 프로필만 설명한다. 기존 서버 연동 결정 D-018/D-019의 온라인 부분은 D-020으로 폐기했다.

| 필드 | 뜻 |
| --- | --- |
| id | 설치별 임의 UUID. 하드웨어 식별자를 읽지 않는다 |
| nickname | 제어 문자 제거·공백 정리 후 1~12자. P2P 표시 이름 |
| ownedSkins | 보유 스킨 ID. default 포함 |
| equippedBackground | 장착한 배경 ID |
| equippedCharacter | 장착한 캐릭터 ID |
| points | 게임 종료 시 적립하고 로컬 상점에서 쓰는 점수 |
| serverToken | 과거 저장 파일과 호환하기 위한 미사용 필드. 인증·전송 기능은 없으며 로그에 표시하지 않는다 |

`ProfileStore.load()` / `save(GuestProfile)`와 `LocalProfileStore`를 사용한다. 설정 파일과 같은 폴더의 `profile.properties`에 저장하며 올바른 ID·보유 내역을 보존한다. 앱은 `GameSettings`의 프로필 캐시를 사용하고 상점은 저장 성공 후에만 구매·장착을 반영한다. 설정 초기화로 프로필을 초기화하지 않는다. 기존 `equippedSkin`은 상품 종류에 해당하는 장착 항목으로 옮긴다.

잠금·권한 등 IO 오류로 파일을 읽지 못하면 원본은 수정하지 않고 해당 실행의 저장을 거절한다. 잘못된 Unicode escape처럼 파일 형식이 손상됐으면 같은 폴더에 `profile.properties.broken-*` 백업을 만든 뒤 새 프로필을 저장한다. 백업에 실패하면 원본을 덮어쓰지 않는다. 손상 파일에서 자산을 자동 추출하지는 않으며, 백업은 수동 복구용으로 남긴다. 존재하지 않는 파일의 첫 생성과 읽을 수 있는 파일의 개별 값 복구는 유지한다.

검증은 LocalProfileStoreTest, GuestProfileTest, ProfileStoreAdapterTest, CharacterShopTest, 상점 UI 테스트를 참고한다. 재설치·PC 변경 시 자동 복구 기능은 없다.
