# 외부 음악·그림·영상의 출처와 이용 안내

앱과 저장소에 들어 있는 외부 자료의 출처와 이용 허락 상태를 한곳에 적는다. 이슈 #160(점검 3번). **아래 「미확인」은 이용 허락을 저장소에서 확인할 수 없다는 뜻이며, 허락이 없다고 단정하는 것이 아니다.**

| 자료 | 파일 | 출처 기록 | 이용 허락 |
| --- | --- | --- | --- |
| 메뉴 음악 「心臓を捧げよ！」 | `audio/menu-background.mp3` (약 10MB) | 사용자(팀원) 제공 MP3 ([menu-music.md](menu-music.md)) | **미확인** — 상업 음원으로 보임 |
| 게임 음악 「My War」 | `audio/game-my-war.mp3` (약 11MB) | 사용자 제공 MP3 | **미확인** — 상업 음원으로 보임 |
| 게임 음악 「ətˈæk 0N tάɪtn」 | `audio/game-attack-on-titan.mp3` (약 10MB) | 사용자 제공 MP3 | **미확인** — 상업 음원으로 보임 |
| 게임 음악 「悪魔の子(Akuma no Ko)」 | `audio/game-akuma-no-ko.mp3` (8,988,480 bytes) | 사용자 제공 ヒグチアイ / Ai Higuchi Anime Special Ver. `cut_225sec` 편집본으로 교체, 추가 편집 없이 복사(2026-12-01) | **미확인** — 원출처 URL·이용 허락 미제공 |
| 4줄 삭제 캐릭터 그림 | `images/levi.png` | 사용자 제공, 원본을 편집 없이 복사 ([screen-effects.md](screen-effects.md)) | **미확인** — 상업 작품의 캐릭터로 보임 |
| 상점 캐릭터 엘빈 | `images/annie.png`(기존 경로 유지) | 사용자 제공 `엘빈.png`, 2026-11-29 애니 이미지를 편집 없이 교체 ([character-shop.md](character-shop.md)) | **미확인** — 원출처 URL·이용 허락 미제공 |
| 상점 캐릭터 미카사 | `images/mikasa.png` | 사용자 제공 `미카사.png`, 편집 없이 복사 ([character-shop.md](character-shop.md)) | **미확인** — 원출처 URL·이용 허락 미제공 |
| 상점 캐릭터 한지 | `images/hange.png` | 사용자 제공 `한지.png`, 편집 없이 복사 ([character-shop.md](character-shop.md)) | **미확인** — 원출처 URL·이용 허락 미제공 |
| 상점 캐릭터 에렌 | `images/eren.png` | 사용자 제공 `에렌.png`, 편집 없이 복사 ([character-shop.md](character-shop.md)) | **미확인** — 원출처 URL·이용 허락 미제공 |
| 대전 종료 영상 | `clips/versus-finish.mp4` (약 2MB) | 사용자 제공 ([finish-clip.md](finish-clip.md)) | **미확인** — 출처 기록 없음 |
| 블록 착지 효과음 | `audio/block-land.mp3` | 사용자 제공 `block.mp3`, SHA-256 `ACE413E3…FA95` ([landing-sound.md](landing-sound.md)) | 사용자가 확인한 것으로 봄 |
| 공격 효과음 | `audio/attack.wav` | 이 프로젝트에서 직접 합성(PR #137 브랜치) | 해당 없음(직접 제작) |
| 캐릭터 대사 5종 | `audio/voice-levi.wav`, `voice-erwin.wav`, `voice-mikasa.wav`, `voice-hange.wav`, `voice-eren.wav` | 사용자 제공 「리바이/엘빈/미카사/한지/에렌 대사.mp3」를 2배 증폭·피크 제한 후 WAV 변환(2026-12-01), [연결·길이](screen-effects.md) | **미확인** — 원출처 URL·이용 허락 미제공 |
| 글꼴 | `fonts/*` | [fonts.md](fonts.md), `fonts/README.md`(출처·해시), `OFL-*.txt` | SIL Open Font License 1.1 |

## 지금의 사용 범위
- 이 앱은 **소프트웨어공학 수업 팀 프로젝트의 시연용**이다. 위 「미확인」 자료는 팀 안과 수업 시연에서만 쓰는 것으로 한다.
- **저장소를 공개하거나 실행 파일(ZIP)을 수업 밖에 나눠 주기 전에는** 이 자료들을 허락받았거나 저작권 없는 자료로 바꿔야 한다. 음악 4곡(41,029,258바이트, 약 41MB)은 git 기록에도 남아 있다는 점도 함께 고려한다.

## 바꾸는 방법
- 같은 파일 이름으로 교체하면 코드를 고치지 않아도 된다: 음악은 `MenuMusic`·`MusicPlaylist`가 위 이름을 그대로 읽고, 곡 순서와 시작 위치(메뉴 곡은 1:51부터)만 `menu-music.md`에 적힌 대로 맞춘다.
- 캐릭터 그림은 `images/levi.png`(260×260으로 줄여 쓴다), 영상은 `clips/versus-finish.mp4`(H.264+AAC)를 같은 이름으로 바꾼다. 영상 파일이 없으면 영상 없이 결과 창만 보인다.
- 바꾼 뒤 이 표를 함께 고친다.
