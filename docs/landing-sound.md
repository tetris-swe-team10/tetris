# 블록 착지 효과음

> 2026-11-27 · A/Codex · A-codex → demo-main 전용 · [이슈 #125](https://github.com/tetris-swe-team10/tetris/issues/125)

- 블록이 실제 고정될 때 효과음을 한 번 재생한다. 자동 낙하·소프트 드롭·하드 드롭 모두 동일하며, 이동·회전·일반 재그리기는 재생하지 않는다.
- 일반·아이템 모드, 같은 PC 대전 양쪽 플레이어에 적용한다. P2P와 **다인 대전(`MultiGameView`)**은 내 엔진의 착지만 재생한다(다른 참가자의 착지는 알 수 없다).
- `LandingSound.observe`가 엔진 착지 횟수 증가를 감지한다. 최초 관찰은 기준만 저장하고 이전 착지는 재생하지 않는다. 게임 로직·점수·네트워크 메시지는 바꾸지 않았다.
- JavaFX `AudioClip` 하나를 지연 생성해 재사용한다. 크기는 **설정의 착지음 음량(0~100, 기본 100)에 0.65를 곱한 값**이고 0이면 재생하지 않는다(PR #133 설정). 배경음과 독립적으로 재생한다. 빠른 착지나 같은 PC 양쪽 착지는 소리가 겹칠 수 있다. 로딩·재생 오류는 기록 후 효과음만 비활성화한다.
- 효과음 파일은 **사용자가 직접 제공한 `block.mp3`**(13,440 bytes, SHA-256 `ACE413E3555581E74D9FA00E13EC56840134F1DC57981BDB61D1FBFCD561FA95`)를 편집 없이 `app/src/main/resources/com/team10/tetris/audio/block-land.mp3`로 복사한 것이다(2026-11-28 교체). 이전 소리(`freesound_community-loud-thud-45719`)는 쓰지 않는다. **출처**: 사용자(팀원)가 제공한 파일이다. 이용 허락은 사용자가 확인한 것으로 보며 저장소에는 허락 기록이 없다(다른 외부 자료의 출처 정리는 PR #161의 `docs/media-credits.md`).

## 검증

```powershell
.\gradlew.bat :app:test --tests '*LandingSoundTest' :app:uiTest --tests '*LandingSoundPlaybackTest' --tests '*GameViewEffectsUiTest' --offline
```

착지 감지 단위 테스트(중복·초기화, 이동/고정, 같은 PC 양쪽, P2P·다인 내 착지만, 음량→재생 크기)와 MP3 음소거 재생 테스트로 확인한다. 스피커로 들었을 때의 음량·체감 타이밍과 배포 JAR/EXE에서의 재생은 사람이 직접 확인해야 한다.
