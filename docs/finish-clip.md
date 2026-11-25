# 대전 종료 영상 (gif + wav)

> 작성 2026-11-25 · 브랜치 `feature/versus-finish-clip`(V12 디자인 PR 위에 쌓음). 교수님 요구사항에는 없는 추가 연출이다(Req3 2쪽 「명확히 언급되지 않은 부분은 자유롭게 구현」).

같은 PC 대전과 P2P 대전에서 **승패가 갈렸을 때**(승리·패배) 결과 창이 뜨기 전에 짧은 영상을 한 번 재생한다. 무승부·연결 끊김에는 재생하지 않는다. 재생 중 **Enter·Esc·Space**로 건너뛸 수 있다.

## 파일을 넣는 법

| 파일 | 위치 | 설명 |
| --- | --- | --- |
| 움직이는 gif | `app/src/main/resources/com/team10/tetris/clips/versus-finish.gif` | 이 파일이 있어야 재생된다. 없으면 영상 없이 결과 창만 뜬다 |
| 소리 wav | `app/src/main/resources/com/team10/tetris/clips/versus-finish.wav` | 선택. 없으면 소리 없이 gif만 재생한다 |

- 권장 규격: gif는 가로 480px 안팎·3~4초·초당 12~15프레임, wav는 16-bit PCM 22kHz 모노(3초에 약 130KB). 소리 형식이 맞지 않으면 소리 없이 영상만 나온다.
- 재생 시간은 최대 12초까지만 쓴다. 화면 전체에 비율을 유지해 검은 배경 위에 그린다.
- 구현: `FinishClip`(틀), `GifFinishClip`(재생기), `LocalVersusView`·`P2pGameView`의 `setFinishClip`. JDK 기본 모듈(`javax.imageio`, `javax.sound.sampled`)만 쓰므로 새 의존성이 없고 배포 설정도 그대로다.

## 알아둘 점
- 소리와 화면은 시작 시점만 맞춘다(프레임이 느려져도 소리는 그대로 흐른다).
- gif는 256색이라 화질이 거칠다. 프레임을 모두 메모리에 올리므로 긴 클립은 피한다.
- 영상 원본이 외부 작품이라면 저장소를 공개하거나 배포 ZIP을 외부에 제출·공유하기 전에 다시 확인한다.

## 검증 (선별 실행)
`GifFinishClipTest`(gif 프레임 색·시간 읽기, 너무 짧은 시간 보정, gif가 아닌 파일, 파일이 없으면 재생기 없음), `LocalVersusViewTest`(승패가 갈리면 영상 후 결과 창·건너뛰기·무승부는 영상 없음), `P2pGameViewTest`(패배 시 영상 후 결과 창)를 돌렸다. **실제 gif·wav 재생은 파일이 없어 확인하지 못했다.** 전체 테스트는 실행하지 않았다.
