# 메뉴·게임 배경음

> 2026-11-26 · A/Codex · 브랜치 `A-codex` · 대상 `demo-main` 전용 · 사용자 제공 MP3 사용

- 시작·모드 선택·시작 메뉴의 설정·기록·1인 결과·P2P 접속/대기실 등 게임 밖 화면에서 메뉴 음악 하나를 반복 재생한다.
- 1인 `GameView`, 같은 PC `LocalVersusView`, P2P `P2pGameView` 진입 시 메뉴 음악을 일시정지하고 게임 음악으로 전환한다. 메뉴로 나오면 게임 음악을 멈추고 메뉴 음악을 이어 재생한다.
- 메뉴 음악 「心臓を捧げよ！」는 앱의 첫 재생만 1:51부터 시작하고, 끝나면 0:00부터 반복한다. 메뉴 전환·게임에서 메뉴 복귀 시에는 이어 재생한다. 음량은 설정 화면의 슬라이더로(0~100, 5 단위, 마우스 드래그 또는 ←→) 조절하며 기본은 25%다. 설정창에서는 즉시 미리 듣고 **설정 저장**으로 확정한다. 저장 없이 나가면 이전 음량으로 돌아간다. 착지음·공격음 음량도 같은 저장 규칙을 따른다.
- 게임마다 `My War → ətˈæk 0N tάɪtn → 悪魔の子(Akuma no Ko) → My War…` 순서로 세 곡 중 한 곡을 선택한다. 선택한 게임곡은 0:00부터 시작하며, 곡이 끝나면 같은 곡을 0:00부터 반복한다. 설정을 열거나 닫아도 선택한 곡과 재생 위치를 유지한다.
- 게임 중 설정·일시정지 오버레이에서는 게임 음악을 끊지 않고 계속 재생한다. 설정을 닫아 같은 게임으로 복귀해도 곡 변경·재시작이 발생하지 않는다. 시작 메뉴에서 들어간 설정은 기존 메뉴 음악을 쓴다.
- 같은 PC·P2P 대전 종료 콜백에서는 배경음을 모두 일시정지해 기존 종료 영상 소리와 겹치지 않게 한다. 이후 메뉴·대기실 복귀 또는 재경기 때 화면에 맞는 음악을 재개한다. 기존 종료 영상·게임 규칙은 바꾸지 않는다.
- `MenuMusic`는 화면 분류를, `MusicPlaylist`는 곡 순서·재생기·임시 파일을 관리한다. 곡마다 플레이어를 한 번만 만들어 재사용한다(메뉴 1개, 게임 최대 3개). 리소스를 임시 MP3로 꺼내 배포 JAR에서도 사용하고, 창이 닫히면 모두 정리한다. 오디오 오류는 해당 목록만 비활성화하고 화면 전환은 계속한다.

## 파일

- 사용자 원본: `心臓を捧げよ！ - Linked Horizon.mp3`
- 리소스: `app/src/main/resources/com/team10/tetris/audio/menu-background.mp3`
- SHA-256: `52606883A9D4FAB40BE69C93EFA27AD76D743627DEB581A6A94CDC4C1E7D74D2`
- 크기: 10,432,504 bytes. 원본을 변환하거나 편집하지 않았다.

게임 음악도 사용자 제공 원본을 편집하지 않고 복사했다.

| 순서 | 원본 | 리소스 | 크기(bytes) |
| --- | --- | --- | --- |
| 1 | Attack on Titan Season 4 Opening『My War』FULL Version - Shinsei Kamattechan - Yuiiski.mp3 | `audio/game-my-war.mp3` | 11,147,673 |
| 2 | ətˈæk 0N tάɪtn - Hiroyuki SAWANO.mp3 | `audio/game-attack-on-titan.mp3` | 10,278,007 |
| 3 | ヒグチアイ _ 悪魔の子 (アニメスペシャルVer.) Ai Higuchi “Akuma no Ko” Anime Special Ver. - ヒグチアイ_[cut_225sec].mp3 | `audio/game-akuma-no-ko.mp3` | 8,988,480 |

2026-12-01 사용자 요청으로 3번 곡을 사용자 제공 `cut_225sec` 편집본으로 교체했다. 추가 변환 없이 그대로 복사했으며 SHA-256은 `8538C4F8DB4EF4301EB263D5ADD9EDC38655BBCF586571FD1CACF4DD8B932715`다. 전체 디코딩 기준 약 224.71초이며, 기존의 0초 시작·같은 곡 반복·세 곡 선택 순서는 유지한다.

데모 모드 ON 상태의 게임 화면에서 숫자 9(숫자패드 포함)를 누르면 이 편집본을 46초부터 즉시 재생한다. 곡 종료 후에는 0초부터 같은 곡을 반복하며, 다음 판의 곡 선택 순서는 바꾸지 않는다. 채팅 입력 중에는 단축키를 적용하지 않는다.

## 확인

`MenuMusicTest`는 플레이 화면 분류와 오디오 실패 시 재시도/화면 차단 방지를 확인한다.
`MenuMusicPlaybackTest`는 실제 MP3를 음소거 상태로 디코딩·재생하고, 일시정지·이어서 재생·반복 설정·자원 해제를 확인한다.
`GameMusicPlaybackTest`는 메뉴곡의 111초 시작·0초 반복, 게임별 곡 교대와 선택 곡의 0초 반복, 게임 설정에서 재생 유지를 확인한다. 곡 종료는 콜백으로 검증하며 완곡 청취 검증은 아니다.
`GameFlowTest`는 AppController 화면 전환의 직접 회귀 범위다. 자동 검증은 스피커로 들리는 음질이나 완곡 종료 지점의 반복을 직접 청취한 증거가 아니다.

2026-11-26 규칙 정정: 111초 시작은 메뉴곡에만 적용한다. 게임별 곡 교대·같은 곡 반복 테스트를 갱신했으며 최신 실행 결과는 작업 현황에 기록한다. 이전 순차 재생 테스트 결과는 현재 규칙의 검증 근거로 쓰지 않는다. 배포 EXE는 미검증이다.

```powershell
.\gradlew.bat :app:test --tests '*MenuMusicTest' --offline
.\gradlew.bat :app:uiTest --tests '*MenuMusicPlaybackTest' --tests '*GameFlowTest' --offline
# 게임곡 교대·화면 전환 변경 시
.\gradlew.bat :app:uiTest --tests '*GameMusicPlaybackTest' --tests '*GameFlowTest' --offline
```
