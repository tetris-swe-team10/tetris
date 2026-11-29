# 구매형 캐릭터와 테트리스 연출

사용자 요청 · 2026-11-28 구현, 2026-11-29 최신 demo-main에 통합. feature/character-shop → demo-main PR. 관련 #142(상점), #119(4줄 캐릭터).

| 이름(원본 파일명) | 상품 ID | 이미지 자원 | 가격 |
| --- | --- | --- | --- |
| 리바이 | levi | images/levi.png(기존) | 5,000점 |
| 애니 | annie | images/annie.png | 5,000점 |
| 미카사 | mikasa | images/mikasa.png | 5,000점 |
| 한지 | hange | images/hange.png | 5,000점 |
| 에렌 | eren | images/eren.png | 5,000점 |

가격은 사용자가 지정하지 않아 첫 구현 기본값이다. SkinCatalog.CHARACTER_PRICE에서 한 번에 바꾼다. 사용자 PNG 4개의 원본 바이트/투명도를 유지했다.

- 시작 화면 → 상점 → 캐릭터 탭에서 상품을 선택하고 구매 후 장착한다. 배경 테마 5종은 배경 테마 탭에 있다. 구매만 하면 자동 장착하지 않는다.
- 장착한 캐릭터는 **일반 모드에서 한 번에 4줄 이상 삭제 완료 시** 왼쪽 아래로 나온다. 350ms 진입 → 2초 전체 표시 → 350ms 퇴장. 비율을 유지해 전체 이미지를 표시하고 보드 조작을 막지 않는다. 누적 2+2줄·아이템 모드는 기존처럼 대상이 아니다.
- 기본 스킨에는 무료 리바이가 나오지 않는다. 리바이도 새 프로필에서는 구매해야 한다. 이미 보유한 항목을 회수하거나 중복 결제하지 않는다. 장착은 다음 게임부터 적용한다.
- 보유/장착/점수는 profile.properties에 저장한다. 저장 실패 시 점수 차감·소유/장착 상태를 바꾸지 않고 안내한다. 1인 게임 종료 점수를 적립하는 실행 연결도 재사용했다.
- 이 PR은 로컬 점수 상점이다. 별도 서버 PR #141의 Account/온라인 구매 정책을 변경하거나 포함하지 않는다. 서버와 합칠 때 로컬 구매 보존 연결을 추가해야 하며, 해당 보존 구현은 프로토타입 태그 character-shop-prototype-20261129에 남아 있다.

## 실행/검증

프로젝트 루트에서 `.\gradlew.bat :app:run` → 상점. 사용자 승인으로 같은 폴더의 feature/character-shop을 사용한다. 최신 demo-main 80a28f7 기준의 Claude 정리 커밋 102bec9를 반영했으며, 프로필·메뉴·점수 적립은 demo-main 구현을 그대로 사용한다. Claude PR의 생성/리뷰/병합은 하지 않았다.

CharacterShopTest: 5종 이름·가격·부족 점수·구매/중복 구매·장착·파일 복구·점수 적립 경계.
CharacterShopUiTest: 실제 카드 구매/장착→5개 이미지의 4줄 연출·페이지 범위·기본 미장착·누적 줄 차단·저장 실패.
기존 CharacterCutInTest/StartScreenLayoutTest/GameFlowTest와 GameSettingsTest/MenuSelectionModelTest도 선별 검증.
온라인 캐릭터 보존 테스트는 이 독립 상점 PR에 포함하지 않으며 서버 #141 통합 후 별도 실행한다. 전체 회귀·실제 스피커/두 PC 검증은 하지 않는다.

화면 캡처: app/build/ui-smoke/character-shop.png, character-levi/annie/mikasa/hange/eren.png.

## 공통 상점 파일을 통합할 때

2026-11-29 후속: Claude의 정리 커밋 `102bec9`(demo-main `80a28f7` 기준)를 기존 PR #166 브랜치에 반영했다. 프로필·시작 메뉴·점수 적립은 현재 demo-main 구현을 사용하고, 캐릭터 기능만 추가한다. 외부 자료 기록은 #161의 `docs/media-credits.md`를 재사용해 사용자 제공 이미지 4장을 추가했다. 5,000점은 첫 구현 기본값이며 팀 확정 가격으로 표시하지 않는다.

이 브랜치는 최신 demo-main의 GameView/AppController에 추가분만 반영했다. 실제 캐릭터 추가분은 Skin의 선택 이미지 필드(기존 6인자 생성자 호환), 카탈로그 5종, 이미지 4개, ShopScreen의 5개씩 페이지/미리보기, CharacterCutIn.useImage와 GameView의 장착 이미지 전달이다.

Claude 쪽에는 이미 상점 메뉴·GameSettings 프로필 저장/캐시·점수 적립이 있다. 로컬 실행을 위해 보완한 해당 진입/저장 코드를 중복 추가하지 않는다(특히 점수 적립). V13의 기존 좌표·글꼴 적용은 유지하면서 applySkin에 장착 이미지 연결을 넣는다. 기존 프로토타입의 V12 화면 전체를 덮어쓰지 않고 V13에 필요한 기능만 추가한다.
