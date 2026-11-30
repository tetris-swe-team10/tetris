# 팀 작업 현황과 인수인계

## 2026-12-01 · A/Codex 데모 9번 음악

- 사용자 요청으로 데모 ON의 게임 화면에서 9/숫자패드 9를 누르면 기존 `cut_225sec` 악마의 아이 편집본을 46초부터 재생한다. 내 PC 음악만 변경하며 다음 판 곡 순서는 유지한다. 관련 음원 이슈 #308, 기존 BGM PR #314의 후속 로컬 작업이다.
- 음원 SHA-256 `8538C4F8DB4EF4301EB263D5ADD9EDC38655BBCF586571FD1CACF4DD8B932715` 확인. GameMusicPlaybackTest에 46초 실제 위치·종료 후 0초 반복 검증을 추가했다.
- A-codex 작업 트리 기준 컴파일·MenuMusicTest 3개·diff 공백 검사 통과. 명령: `:app:test --tests '*MenuMusicTest' :app:uiTest --tests '*GameMusicPlaybackTest' --offline --console=plain`. UI 테스트가 결과 없이 대기해 중단했고, `-I app/build/bgm-replacement-check.init.gradle --no-configuration-cache`로 UI만 분리 재시도해도 대기가 지속되어 중단했다. UI 통과·실제 청취·전체 회귀는 미확인이다.
- 후속(Claude): 같은 작업 트리에서 `:app:test --tests "*MenuMusicTest" :app:uiTest --tests "*GameMusicPlaybackTest"`를 다시 실행해 MenuMusicTest 3개·GameMusicPlaybackTest 1개가 통과했다(46초 시작·종료 후 0초 반복 포함). 사용자 요청으로 커밋·push·demo-main 병합까지 진행했다. 실제 청취·전체 회귀는 미실행.


## 2026-12-01 · A/Codex PR #314 리뷰 반영

- CI 후속: macOS 단위·패키징 통과 뒤 전체 UI에서 메모리 부족과 기존 화면 기대값 오류가 확인됐다. UI 테스트에 소프트웨어 렌더러·1GB 힙·5클래스 단위 JVM 재시작을 적용한다. 시작 화면 글꼴·체커 바탕·작업 영역에 따른 P2P 카드 축소를 현재 화면에 맞춰 검증한다. 게임의 렌더러나 디자인은 변경하지 않는다. 공유 폴더의 다른 BGM 미커밋 수정은 제외하고 정확한 커밋 스냅샷으로 후속 검증한다.
- xeohyun 리뷰 1~3 반영: 파일 형식 손상은 `*.broken-*` 백업 성공 후 기본 프로필/설정으로 저장을 재개한다. IO 읽기 오류·백업 실패는 원본을 보호하고 저장을 차단한다. 자산을 백업에서 자동 추출하지는 않는다. 방 코드 제한은 방 전체 대신 원격 주소별 20회로 바꾸고, 최종 점수 주석은 보드 우선 동작을 그대로 설명하도록 수정했다.
- 병합된 demo-main #316(배경·캐릭터 독립 장착)을 A-codex에 통합하고 프로필 테스트 생성자를 두 장착 필드에 맞췄다. #315 에렌 음성은 기존 로컬 변경과 같은 해시임을 확인했다. 임시 보존본 `app/build/pr314-voice-eren-preserved.wav`와 stash `preserve-eren-before-pr314-reviewed-merge`를 남겼고 현재 파일의 내용은 동일하다.
- CI에서 실패한 DropSpeedSettingsTest는 선택한 초기 속도에 가산점이 없도록 기대값을 수정했다. ScoringDifficultyTest는 줄 삭제 후 숨은 줄로 생성되는 규칙에 맞춰, 그 위치에서 고정되면 게임 오버·추가 점수 없음까지 검증한다. 게임 규칙을 테스트에 맞춰 되돌리지 않았다.
- Windows 선별 검증 143개 통과: 단위 132(15클래스), UI 11(3클래스). 명령은 `:app:test`에 AtomicFileTest·LocalProfileStoreTest·GuestProfileTest·SettingsReadFailureTest·SettingsManagerTest·SettingsPersistenceTest·ProfileStoreAdapterTest·MultiRoomTest·MultiLocalhostTest·ShopRulesTest·CharacterShopTest·DropSpeedSettingsTest·ScoringDifficultyTest·RequirementScoringProbabilityTest·P2pMatchTest를 `--tests '*클래스명'`으로 지정하고, `:app:uiTest`에 ShopScreenUiTest·CharacterShopUiTest·SettingsInteractionTest를 지정했다. 공통 인자: `-I app/build/pr314-review-fixes.init.gradle --no-configuration-cache --console=plain`(출력 경로만 분리).
- 같은 PR에 커밋·푸시하고 리뷰 답글 후 사용자 승인에 따라 demo-main에 병합한다. 위 결과는 로컬 선별 검증이며 전체 CI·배포·macOS·여러 PC 측정과 구분한다.

## 2026-12-01 · A/Codex 악마의 아이 편집본 교체

- 사용자 제공 `cut_225sec.mp3`를 기존 `audio/game-akuma-no-ko.mp3`에 추가 변환 없이 복사했다(8,988,480 bytes, SHA-256 `8538C4F8DB4EF4301EB263D5ADD9EDC38655BBCF586571FD1CACF4DD8B932715`). 세 곡 선택 순서·0초 시작·같은 곡 반복은 그대로다.
- FFmpeg 전체 디코딩 성공(약 224.71초). Windows MenuMusicTest 3개와 GameMusicPlaybackTest 1개 통과. 명령: `.\gradlew.bat :app:test --tests '*MenuMusicTest' :app:uiTest --tests '*GameMusicPlaybackTest' -I app/build/bgm-replacement-check.init.gradle --no-configuration-cache --console=plain`. init script는 출력 경로만 분리하며 커밋하지 않는다.
- 사용자 커밋·푸시·PR 요청에 따라 A-codex의 기존 demo-main 대상 PR #314에 별도 커밋으로 반영한다. 기존 미커밋 `voice-eren.wav`는 수정하거나 포함하지 않는다. 전체 회귀·완곡 청취·자연 종료 반복·새 배포 ZIP은 미검증이다. 상세 출처·크기는 menu-music.md와 media-credits.md에 갱신했다.

## 2026-12-01 · A/Codex 점검 6건 및 main 통합

- 사용자 전달 점검 1~6을 A-codex에서 수정했다. 프로필 읽기 실패 후 저장 차단, 설정 읽기 실패의 IOException 전달, 다인 입장 대기 5초·방 코드 20회 잠금, 네 화면의 공통 착지/삭제 연출, 순위 파일 한 번 읽기를 적용했다.
- main c98ad8b와 demo-main #311(5243a7d)을 통합한다. 최종 점수는 최신 수신 보드를 우선하며, 초기 낙하 간격 기준 가산점·같은 판 중복 기록 방지·상대 IP·세로 창 보정을 반영한다. 데모의 음악·음성·영상·HOLD·다인·채팅·상점 및 현대식 대전 규칙을 보존했다. 새 IP 조회는 두 채팅 채널 래퍼에서도 전달한다.
- 작업 중 외부 checkout/pull로 브랜치와 병합 메타데이터가 바뀌었다. 수정 파일을 보존해 A-codex로 복귀했고 검증한 트리를 main과 최신 데모를 부모로 하는 로컬 통합 커밋으로 기록한다. main이나 원격 demo-main을 직접 변경·푸시하지 않는다. 원격 PR·동료 리뷰는 별도다.
- Windows 선별 검증 304개 통과: 단위 247(27클래스), UI 57(12클래스). 잘못된 Unicode/IO 원본 보존, 저장 경로 모두 차단, 방 코드 19/20회 경계·방장 예외·5초 유휴 종료, 점수 메시지 불일치, 순위 재시도·이름 수정·읽기 횟수, 네 화면 연출과 설정 OFF, 실제 localhost P2P/다인 재경기를 확인했다. 전체 회귀·커버리지·macOS·여러 PC LAN·새 배포본은 확인하지 않았다.
- 상세 범위·실행 명령·경계 조건·검증 산출물: [점검 수정](../audit-fixes-20261201.md). 읽기 실패 실행의 프로필 변경은 저장되지 않으며 재실행이 필요하다. 코드 20회 오류 잠금 뒤에는 방을 다시 만들어야 한다. 보드 우선 비교는 완전한 부정행위 방지가 아니다.

## 2026-12-01 · A/Codex 세 번째 게임 BGM (#308)

- 사용자 제공 「悪魔の子(Akuma no Ko)」 MP3를 편집 없이 game-akuma-no-ko.mp3로 추가했다(9,171,074 bytes). A-codex, 기준 demo-main f3adb74. main에는 추가하지 않는다.
- 새 판마다 My War → ətˈæk 0N tάɪtn → Akuma no Ko → My War 순서로 선택한다. 한 판에서는 선택된 곡만 0초부터 반복하고, 게임 중 설정 화면에서도 이어 재생한다.
- Windows 선별 테스트 4개 통과: MenuMusicTest 3, GameMusicPlaybackTest 1. 세 곡 리소스, 실제 세 번째 곡 시작·반복, 네 번째 판 첫 곡 복귀, 메뉴 111초 시작과 설정 전환 유지 확인. 완곡 청취·실제 완곡 종료·배포 ZIP·전체 회귀는 미실행이다.
- 검증 명령: `.\gradlew.bat :app:test --tests '*MenuMusicTest' :app:uiTest --tests '*GameMusicPlaybackTest' --offline`. 실제 실행은 init script로 출력 경로만 app/build/bgm-third-check 아래에 분리했다.
- 사용량으로 중단된 테스트를 사용자 충전 후 재실행했다. 사용자 요청으로 코드·테스트·출처 문서를 함께 커밋·푸시하고 demo-main 대상 PR로 게시한다. 동료 리뷰·병합 전이며, 세 곡 목록·출처는 menu-music.md와 media-credits.md에 기록했다.

## 2026-12-01 · A/Codex 재경기 종료 영상 초기화 (로컬)

- 사용자 재현: 첫 P2P 영상은 정상 재생됐으나 재경기 종료 영상이 곧바로 닫힘. 키를 누르지 않은 상태였다. 기준 demo-main `c12b890`, 작업 A-codex.
- 재사용 시 PAUSED 전환 후 seek(0)으로 이전 EOF 상태를 지우고 PLAYING 전환 후 진행을 관측한다. 새 재생 확인 전의 이전 종료 알림을 무시하며, 새 결과 화면이 공유 재생기를 사용할 때 이전 화면의 재생·watchdog을 정리한다.
- 수정 전 지연 종료 알림 회귀 실패와 실제 두 번째 재생이 4초 준비 실패로 종료되는 것을 재현했다. 최종 Windows 선별 테스트 38개 통과(재생기 4, 선택 실행 실제 재생 1, P2P 17, 다인 세로 6, 같은 PC 10). 실제 새 화면 2개가 같은 MediaPlayer를 사용해 처음부터 자연 종료함을 확인했다(첫 회 약 12.22초/로딩 포함, 둘째 약 10.37초, 파일 약 10.256초).
- 실제 재생 검증은 `TETRIS_MEDIA_REPLAY_TEST=1`로 켜는 MediaFinishClipReplayTest다. 개발 PC의 네이티브 영상 지원이 필요해 일반 실행은 이 테스트를 건너뛴다. 명령·근거는 [finish-clip](../finish-clip.md).
- 현재 로컬 수정이며 미커밋·미푸시·미병합이다. 전체 회귀·커버리지·macOS·실제 두 PC P2P 재경기·배포 ZIP은 미실행이다.

## 2026-12-01 · A/Codex 빠른 시연 단축키 (로컬)

- 사용자 요청으로 A-codex에 데모 ON 단축키를 추가했다. 6=1줄, 7=4줄 완성 후 실제 삭제, 8=시간제한 종료 10초 전(120초 판의 경과 1분 50초). 명세: [demo-rules](../demo-rules.md).
- 1인 일반/아이템, 같은 PC/AI, P2P, 다인 화면에 연결했다. 온라인 시간 이동은 방장만 요청하며 참가자와 다인 서버의 타이머에 반영한다. 기존 최종 점수 확정 경로를 사용한다. 새 메시지를 지원하는 빌드를 모든 PC에서 사용해야 한다.
- 직접 관련 테스트 90개를 선별 확인했다(단위 66, 화면 23, 새 시간 이동 메시지의 실제 소켓 전송 1). 기존 데모 테스트의 예약 안내 문구 기대값을 최신 HUD에 맞춘 뒤 재실행 통과했다. 초기 변수명 컴파일 오류도 수정했다.
- 검증은 Gradle `--init-script app/build/voice-gain-check.init.gradle`로 출력 경로만 분리했다. 대상은 DemoControlsTest, GameKeyInputTest, MultiRoomTest, MultiFinalScoreTest, P2pMatchTest, DemoShortcutsUiTest, LineClearDemoViewTest, P2pGameViewTest, MultiScreensUiTest, SocketConnectionChannelTest.finalScorePassesTheSocketFilter다. 선별 통과이며 전체 회귀·공식 커버리지·실제 여러 PC 플레이는 미실행이다.
- 사용자 커밋·푸시·PR 요청에 따라 기존 A-codex 음성 PR #282에 단축키 변경도 함께 게시한다. PR 제목·본문에서 두 변경과 검증 범위를 구분한다. main/demo-main 병합은 아직 하지 않았다.

## 2026-12-01 · A/Codex demo-main P2P 최종 점수 동기화

- 사용자 요청으로 main #128/#127의 P2P 시간제한 최종 점수 확정 처리를 A-codex에 이식했다. 기준 demo-main `680cd01`. 데모 채팅·공격 연출·추가 점수 규칙은 유지한다.
- 입력·낙하·공격 마감, 삭제 중인 행의 점수 정산, 첫 확정 점수 보관, 양쪽 준비 후 판정, 5초 미응답 연결 종료를 반영했다. 새 `FinalScoreMessage`를 사용하므로 양쪽 PC 모두 수정 빌드가 필요하다.
- Windows 선별 검증 64건 통과: `P2pMatchTest` 25, `SocketConnectionChannelTest` 18, `SocketConnectionChannelHealthTest` 3, `P2pGameViewTest` 17, `P2pFinalScoreUiTest` 1.
- 명령: `.\gradlew.bat :app:test --tests '*P2pMatchTest' --tests '*SocketConnectionChannel*Test' :app:uiTest --tests '*P2pGameViewTest' --tests '*P2pFinalScoreUiTest' --offline`.
- 동료 리뷰·demo-main 병합 전이며 전체 회귀·커버리지·실제 두 PC LAN 검증은 미실행이다.

## 2026-11-29 · 전용 서버 제거

- 사용자 요청으로 전용 서버와 온라인 계정·잔액·구매·MMR/랭킹, TLS/프레임 경로, 전용 실행/배포 작업을 제거한다(D-020).
- 기존 1:1 P2P·3~4인 P2P 및 다인 채팅 중계, 로컬 프로필·상점은 유지한다. 별도 서버 연동을 다시 진행하지 않는다.
- R-A-005는 취소됐다. 아래 서버·온라인 항목은 삭제 전 과거 이력이며 현재 할 일이 아니다.
- 제거 검증: P2P 소켓·다인 방·채팅·실제 localhost·프로필·접속/다인/캐릭터 상점 UI의 관련 테스트 59개 통과. 실행 JAR에 server 패키지·전용 리소스·MessageFrame·MultiGameModel이 없고 Gradle runServer/serverZip 작업도 없음을 확인했다. 전체 회귀·두 PC 검증은 실행하지 않았다.

## 2026-11-28 · A/Codex 서버·온라인

- 사용자 최신 역할 배분으로 Claude는 화면/소리/로컬, Codex는 서버/온라인을 맡는다. Issue #138, A-codex → demo-main. 이전 Codex UI/효과음 보관은 handoff-codex-ui-20261128 태그와 R-A-005를 따른다.
- PR #120은 동료 리뷰의 시간제한 최종 점수 지적을 수정하고 관련 테스트 후 demo-main에 병합했다(9d6e759). Claude의 #123/#126/#130/#133/#135/#137은 이번 병합 대상이 아니다.
- 전용 서버·방 코드·준비/시작·전원 동의 재대전·친선/경쟁전·서버 프로필/구매/장착·MMR/랭킹과 서버 ZIP을 구현했다. 실제 TCP/TLS 및 두 화면 입장→결과→재대전 선별 테스트 통과. 상세 명령/범위/한계는 과거 서버 PR #141에 기록했다.
- [프로필 계약](https://github.com/tetris-swe-team10/tetris/blob/07c5bf46197d499640f7beea75d4af8dfe2fc336/docs/coordination/profile-online-contract.md)은 main에 게시했지만 Claude 확인은 아직이다. [연결 요청 R-A-005](requests/R-A-005.md)의 화면·로컬 프로필·음악·채팅 연동은 미완료다. 실제 두 PC/인터넷 검증·공식 전체 커버리지·최종 시안 검증은 하지 않았다.
- 아래 과거 '로컬 미커밋' 상태는 당시 기록이다. 해당 작업은 보관 커밋/태그로 보존했으며 새 서버 PR에 섞지 않는다.

## 2026-11-26 · A/Codex 일반모드 캐릭터 등장

- 이슈 #119, 대상 demo-main, 브랜치 A-codex. 사용자 제공 리바이 이미지로 한 번에 4줄 이상 삭제 완료 시 왼쪽 아래 등장 연출을 추가했다.
- 350ms 진입 → 2초 전체 표시 → 350ms 퇴장. 누적 삭제·아이템 모드·대전에는 발동하지 않는다. 기존 게임 루프·DesignStage를 사용하고 게임 규칙은 변경하지 않았다.
- CharacterCutInTest 2건 + GameViewEffectsUiTest 3건 통과. 게임 화면 캡처로 이미지 표시·보드 분리 확인. 전체 테스트·커버리지는 미측정.
- 2026-11-27 사용자 커밋·push·PR 요청에 따라 기존 [PR #118](https://github.com/tetris-swe-team10/tetris/pull/118)에 추가한다(A-codex → demo-main). 배경음과 캐릭터 연출을 함께 리뷰하며 main에는 반영하지 않는다. 상세: docs/screen-effects.md. 직전 선별 테스트 통과 후 제품 코드 변경이 없어 테스트는 중복 실행하지 않았다.

## 2026-11-26 · A/Codex 배경음 demo-main PR 준비

- 이슈: [#117](https://github.com/tetris-swe-team10/tetris/issues/117), PR: [#118](https://github.com/tetris-swe-team10/tetris/pull/118), 구현 커밋 b183ec9. A-codex → demo-main으로 push·PR 게시 완료. main에는 넣지 않는다.
- 기준: A-codex와 origin/demo-main 모두 b0c385f. 별도 코드 병합 없이 동일 기준에서 작업했다.
- A-claude의 main/demo-main 운영 지침(AGENTS.md·ai-guide 3-1절)을 반영하되, 사용자 지정 A-codex 브랜치는 유지했다.
- 최신 검증: MenuMusicTest 2건, GameMusicPlaybackTest 1건, MenuMusicPlaybackTest 1건, GameFlowTest 4건 총 8건 통과. 실제 MP3 음소거 재생·종료 콜백 검증. 전체 커버리지·완곡 청취·배포 EXE는 미검증.
- 병합 조건: PR의 실질적인 동료 리뷰와 차단 지적 해결 후. 이번 작업에서 자동 병합하지 않는다.

## 2026-11-26 · A/Codex 음악 규칙 정정

- 최신 사용자 정정: 1:51 시작은 메뉴곡 「心臓を捧げよ！」에만 적용하며 첫 종료 후 0초부터 반복한다.
- 게임곡은 게임마다 My War / ətˈæk 0N tάɪtn 순서로 선택하고, 선택한 한 곡만 0초부터 반복한다. 게임 중 설정은 선택 곡과 재생 위치를 유지한다.
- 아래의 게임곡 111초 시작·곡 종료 시 다른 곡 전환 기록은 이 정정으로 대체한다.
- 검증: 최신 GameMusicPlaybackTest 1건·MenuMusicPlaybackTest 1건 통과. 실제 MP3를 음소거 재생하고 종료 콜백을 호출해 검증했다. 완곡 청취·배포 EXE는 미검증. 커밋·push는 하지 않음.
## 2026-11-26 · A/Codex 게임 음악 시작 위치·설정 유지

- 사용자 수정 요청: 플레이 중 설정을 열어도 게임 음악 유지. 새 게임은 첫 게임곡의 1:51부터 시작하고, 순환 재생은 0:00으로 복귀한다.
- 화면 내부에 기존 게임 뷰가 포함됐는지 확인해 설정 복귀와 새 게임을 구분한다. 새 게임은 첫 곡의 시작 위치를 111초로 지정하고, 곡 종료 시 0초로 복원해 이후 순환에 적용되지 않게 한다. 정지 상태에서 무시되는 seek 대신 시작 위치 지정을 사용한다.
- 기존 ‘게임 음악 위치를 재경기에도 유지’ 규칙은 이 요청으로 대체한다. 시작 메뉴의 설정 음악과 곡 순서·종료 영상 무음 정책은 유지한다.
- 검증: 게임 음악 2건·메뉴 단위 2건·메뉴 재생 1건·화면 전환 4건, 관련 테스트 총 9건 통과. 실제 MP3를 음소거 재생했으며 곡 종료는 콜백으로 검증했다. 완곡 청취·배포 EXE 검증은 하지 않았다.

## 2026-11-26 · A/Codex 게임 음악 추가

- 사용자 제공 두 곡을 `My War → ətˈæk 0N tάɪtn → 첫 곡` 순서로 교대 재생하도록 추가했다. `A-codex`를 계속 사용하며 아직 로컬 미커밋 상태다.
- 메뉴·게임 음악은 동시에 재생하지 않는다. `MusicPlaylist`로 기존 재생·자원 관리 코드를 재사용하고, 대전 종료 영상과 겹치지 않도록 AppController의 기존 종료 콜백에서 음악만 일시정지한다. B/C 게임 로직은 수정하지 않음.
- 이전 ‘게임 음악 미지정’ 기록은 이 요청으로 대체됨. 완곡 EOF·배포 EXE·전체 커버리지는 별도 미검증이며, 직접 영향 테스트 결과는 [배경음 명세](../menu-music.md)에 구분해 기록한다.
- 관련 테스트 8건 통과, 종료 콜백 보완 후 직접 영향 UI 5건 재확인 통과. 두 게임 MP3의 원본/리소스 SHA-256 일치와 diff 공백 검사도 확인했다.

## 2026-11-26 · A/Codex 메뉴 배경음

- 사용자 정정에 따라 브랜치 이름을 `A-codex`로 바꾸고 앞으로 Codex 작업에 이 브랜치 하나를 사용한다. Claude는 `A-claude`로 구분한다. 같은 폴더의 브랜치는 공유되므로 두 도구를 동시에 실행하려면 별도 체크아웃이 필요하다.
- 첨부 MP3를 원본 그대로 `audio/menu-background.mp3` 리소스로 넣었다. `MenuMusic`가 반복 재생·메뉴 간 이어 재생·플레이 화면 진입 일시정지·오디오 실패 시 무음 진행·창 종료 정리를 담당한다. `AppController`의 공통 화면 전환에 연결했으며 B/C 게임 로직과 기존 종료 영상은 바꾸지 않았다.
- `MenuMusicTest` 2건, `MenuMusicPlaybackTest` 1건, 직접 영향 `GameFlowTest` 4건 통과. 실제 MP3 재생 검증은 음소거 상태로 진행했다. 전체 테스트·공식 커버리지·배포 EXE 재검증은 미실행.
- 게임 음악은 아직 미지정이므로 플레이 화면은 이번 메뉴 음악을 재생하지 않는다. 상세 동작·한계는 [메뉴 배경음](../menu-music.md) 참고.
- 현재 로컬 구현이며 커밋·push·PR·main 병합은 아직 수행하지 않음.
- 추가 JAR 확인은 Gradle 데몬 시작 대기가 계속되어 중단했다. 기능 테스트 7건 통과와 배포 JAR/EXE 검증은 구분한다.

## 2026-11-17 · A 평가 문서 정리

- 사용자 지시에 따라 main에서 A 문서만 정리. B/C의 구현·디자인·공용 렌더러 교체는 담당 팀원이 전담하며 A가 대신 수정하지 않는다.
- A 작업의 리뷰·병합 완료 상태를 갱신하고, 아이템 요구사항별 완료 조건·기존 테스트를 연결했다. [A 평가 시연 절차](../tasks/A-evaluation.md)는 작성했지만 실제 두 사람 플레이 결과는 전부 미실행으로 남겼다.
- 후속: A 실제 플레이·증거 기록 → 재현된 A 오류만 수정. B의 최종 커버리지 공유 후 A 부족 영역만 보강.
- 제품 코드·테스트 코드는 바꾸지 않음. 이번 문서 정리를 게임 기능 재검증이나 커버리지 측정으로 표현하지 않는다.
- 문서 7개 상대 링크·참조 테스트 메서드 42개와 제품 메서드 2개의 존재·diff 공백 검사 통과. 게임 테스트는 문서 변경이라 재실행하지 않았다.

## 2026-11-17 · PR #59·#64 병합 완료

- 사용자 최종 지시로 보완 커밋 `589fc87`·main 반영 `06c280e`를 push하고 [답글](https://github.com/tetris-swe-team10/tetris/pull/59#issuecomment-6935240709)을 등록했다.
- #59는 `d05fd53`, #64는 `f1ad236`으로 main 병합 완료. B의 #59 리뷰와 A/Codex의 [#64 리뷰](https://github.com/tetris-swe-team10/tetris/pull/64#pullrequestreview-5931179778)를 확인했다. C 리뷰 완료를 대신 주장하지 않는다.
- 검증: #64 관련 27건 통과, #59 보완 관련 엔진·줄 삭제 테스트 통과, main 반영 후 대전·결과 저장 흐름 선별 통과. 전체 테스트·공식 커버리지는 이번에 측정하지 않았다.
- 후속: 두 PR이 병합되었으므로 B의 공용 렌더러 교체·`VersusBoardRenderer` 삭제 연동을 진행할 수 있다. 현재 대전 화면은 아직 임시 렌더러를 사용한다.
- 병합된 main `f1ad236`에서 `LocalVersusViewTest`·`GameFlowTest`·`CanvasBoardRendererTest` 선별 UI 검증도 통과했다.
- 아래의 ‘로컬 미커밋/병합 대기’는 이전 작업 시점 기록이며 현재 상태가 아니다. `app/bin` 변경은 끝까지 보존·커밋 제외.

## 2026-11-17 · A/Codex 리뷰 후속 (로컬 미커밋)

- 현재 `C:/GitHub/tetris`의 `feature/local-versus`에서 작업. 별도 worktree는 생성되지 않았으며 기존 `app/bin` 변경을 보존했다.
- B의 PR #64 HEAD `1f0bd5f` 리뷰 완료: [리뷰 댓글](https://github.com/tetris-swe-team10/tetris/pull/64#pullrequestreview-5931179778). 차단 문제를 찾지 못함. 새 루프·입력 11건 + 직접 영향 UI 16건 선별 통과. 전체 테스트·공식 커버리지·두 PC 실측 미실행.
- #59 B 리뷰의 비차단 제안인 완성 행 결과 재사용·AppController import 정리를 로컬 반영. `LocalVersusMatchTest`·`GameEngineTest`·`LineClearItemTest` 선별 통과.
- R-A-001은 B 응답 확인, Q-A-001은 답변 확인·종료로 기록. 공용 렌더러 실제 교체는 두 PR 병합 후 B 후속 작업이며 완료되지 않음.
- 이번 보완은 커밋·push하지 않았다. main/PR 병합도 실행하지 않음. C 리뷰 및 후속 연동 상태는 별도 확인 필요.

## 2026-11-16 · A파트 로컬 구현

- 시작 루틴: fetch 후 원격 main `33026c7` 확인. PR #56/#54 병합을 확인하고 `feature/local-versus` 생성.
- 기존 루틴 수정은 `084f999`로 보존한 뒤 이 브랜치에 `c3071a0`로 적용. 기존 `app/bin` 변경은 보존·제외.
- [역할별 작업](../tasks/README.md)에 A/B/C 할 일·연동·평가 범위를 분리. 교수님 PDF 3~6쪽과 노션을 대조.
- A: 공격 큐·회색 보드·2인 대전 모델·시간제한·시작 메뉴·두 보드 화면·2인 키 저장·아이템 명세서 구현. [A 상세와 검증](../tasks/A-local-versus.md).
- 사용자 승인 기본값은 D-009. C 최종 목업·B 공용 렌더러 연동과 동료 리뷰는 후속 작업.
- 대전·키·직렬화·직접 영향 엔진/아이템 및 대전 UI/시작 메뉴 선별 검증 통과. 전체 테스트·공식 커버리지 미실행.
- Issue [#58](https://github.com/tetris-swe-team10/tetris/issues/58), PR [#59](https://github.com/tetris-swe-team10/tetris/pull/59). 기능 `f3aafd4`·문서 `3d992f5` 커밋과 push 완료. 즉시 병합은 철회되어 D-010에 따라 동료 리뷰 대기, 자동 병합 미설정.
- B `pepcsy` / C `xeohyun` 공식 리뷰 요청과 [요청서 전달 댓글](https://github.com/tetris-swe-team10/tetris/pull/59#issuecomment-6904853696) 등록. 응답·동료 검증 완료로 표기하지 않음.
- B 리팩토링 리뷰·C 디자인·B 공용 렌더러 최종 연동은 대기. Q-A-001에서 렌더러 생성 진입점 문의.

> 갱신일: 2026-11-09 · 기준: 원격 main `c68d0fb`와 첨부 Notion 사본 · 이번 문서 병합에서 원격을 확인했으며 기능은 재실행하지 않음

## 노션에서 확인되는 기여 분야

| 사람 | 노션·기존 문서에 남은 분야 | 담당 근거를 읽을 때 주의 |
| --- | --- | --- |
| 박서현 | 요구사항·운영 방식, 시작 메뉴, 설정, 색맹 디자인, B/K, 아이템 명세 | 문서 생성자와 전체 구현 전담자는 같다고 단정하지 않음 |
| 정수연 | 개발환경 수정, 종료·기록, 색맹 구현·통합, L, 기존 W 명세 | 이후 공통 코드 수정은 커밋·PR와 함께 확인 |
| 정혜원 | 초기 환경, 기본 게임·조작, 점수·난이도·확률, E·고스트, 점검·배포 | AI 도움을 포함한 실제 변경 근거를 이슈·PR로 연결 |

이 표는 과거 기록의 색인이다. 새 작업의 assignee·일정·소유권을 정한 배정표가 아니다. 공동 코드 변경은 관련 팀원과 연동 규칙을 기록한다.

## 이번 정리에서 확인한 상태

- 일반/아이템 모드·난이도·점수·기록·설정·E/B/K/L/W·고스트·폰트 관련 코드/명세가 main에 존재한다. 배포 기능은 당시 PR #54에 따로 있었다(2026-11-15 병합, 아래 갱신 참고). [코드 지도](../project-overview.md)를 따른다.
- 이번 작업의 범위는 AI 지침과 문서 정리다. 게임 테스트·커버리지 수치를 새로 측정하지 않았다.
- 원문 29개와 이미지·CSV 총 38개 파일을 [Notion 자료](../notion/README.md)에 보존했다. 각 원문의 완료/미완료 상태는 과거 메타데이터다.
- 문서 초안의 부모였던 패키징 커밋을 이번 main 병합 범위에서 분리했다. PR #54는 원격에서 open·미병합으로 확인했으며, 문서 병합으로 패키징도 병합됐다고 표시하지 않는다.
- 기존 `app/bin`의 로컬 변경·산출물은 이번 문서 작업에 포함하지 않는다.

## 2026-11-15 갱신

- Windows 패키징 PR #54를 main `e28985d`에 병합했다(README 충돌만 해결). `packageWindowsZip`·`verifyWindowsPackage`는 Windows x64에서만 실행되며, 병합 후 Windows 실측은 아직 하지 않았다.
- 3차 대전 모드 역할과 인터페이스는 [3차 역할 분담](req3-roles.md)과 PR #56을 따른다.

## 다음 확인 순서

후속 문서 작업(2026-11-09): `docs/session-routines`에서 [시작·종료 루틴](../session-routines.md)을 추가했다. AI 진입점·문서 지도에 연결했으며, 문서 링크 검증만 수행하고 게임 테스트는 실행하지 않았다. 루틴 작성 완료와 실제 루틴 실행·커밋·원격 반영은 구분한다.

1. [열린 질문](questions.md)에 적힌 원문·e-class 해석과 평가 증거를 확인한다.
2. 최신 GitHub 이슈·PR에서 해결된 과거 점검 항목을 찾아 중복 작업을 줄인다.
3. 제출용으로 필요한 시점에만 같은 커밋에서 전체 커버리지를 새로 측정하고 보고서를 연결한다.
4. 스프린트별 실제 스토리 담당, 완료 조건, PR·리뷰·이월 사유를 기록한다. 과거에 없던 스프린트·승인·리뷰를 만들어 넣지 않는다.

## 2026-11-16 · A/Claude 세션 종료 기록

- 기준: main `ceae0d4`. PR #59(`feature/local-versus`, HEAD `05c8c41`) 구현·협업 문서는 아직 main에 없음.
- 열린 PR(모두 B `pepcsy`·C `xeohyun` 리뷰 요청만 완료, 동료 리뷰 0건, 병합 전, 자동 병합 미설정):
  - #59 같은 PC 대전 구현. 이번 세션에 협업 안내에 D-011 반영 문서 커밋 추가.
  - #60 `docs/req3-notion-source` 3차 역할 분담 노션 원문 보존(원본 바이트·SHA-256 확인).
  - #61 `fix/remove-unused-pause-button` 화면에 붙지 않은 일시정지 버튼 코드 제거. GameView 사용 UI 테스트 9개 클래스 19건 통과.
  - #62 `fix/remove-unused-guava` 미사용 Guava 제거. `:app:test` 232건, `verifyWindowsPackage` 통과.
  - #63 `fix/score-read-error` 기록 파일 읽기 실패 안내·저장 재시도. `GameFlowTest` 4건 통과, 새 테스트는 수정 전 코드에서 실패 확인.
- main 직접 반영: [P-A-002](proposals/P-A-002.md) 리디자인 제안(B/C 의견 수집 전), [D-011](decisions.md) 협업 기록 문서는 PR 없이 main 반영(사용자 지시).
- 점검 출처: ponytail-audit(Claude)·Codex 점검은 AI 자체 점검이며 동료 리뷰가 아니다. 점검 1번(일시정지 복귀 버그)은 오탐으로 정정했다.
- 미실행: 전체 `uiTest`, 공식 Line Coverage, 두 PC 실측.
- 다음 사람이 먼저 할 일: PR #59~#63 리뷰 코멘트 확인 → 차단 지적 수정·답글 → 리뷰 조건 충족 후 병합. 리뷰 부담이 크면 #59를 우선 요청한다. #59 병합 후 `docs/tasks/source-req3-plan.md`의 "원문 보존 못 함" 문구를 #60 기준으로 갱신한다.
- 로컬 `app/bin` 변경은 커밋하지 않고 보존했다.

## 작업 단위 인수인계 양식

```text
작업/요구사항 ID:
담당자·상태:
기준 브랜치·커밋:
관련 이슈·PR:
완료한 변경:
실행한 관련 검증·결과:
미실행/남은 작업:
결정·질문 ID:
다른 팀원에게 필요한 연동 정보:
```

## 스프린트 기록 양식

| 스프린트·기간 | 사용자 스토리·완료 조건 | 책임자 | Issue/PR | 검증·리뷰 | 이월·사유 |
| --- | --- | --- | --- | --- | --- |
| 실제 진행 시 작성 | 실제 기능 기준 | 실제 배정 | 실제 링크 | 실제 실행/리뷰 | 미완료면 명시 |
