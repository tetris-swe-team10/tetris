# 대전 종료 영상 (mp4)

> 작성 2026-11-26 · 브랜치 `feature/versus-finish-clip`(V12 디자인 PR 위에 쌓음). 교수님 요구사항에는 없는 추가 연출이다(Req3 2쪽 「명확히 언급되지 않은 부분은 자유롭게 구현」).

같은 PC 대전과 P2P 대전에서 **승패가 갈렸을 때**(승리·패배) 결과 창이 뜨기 전에 짧은 영상을 소리와 함께 한 번 재생한다. 무승부·연결 끊김에는 재생하지 않는다. 재생 중 **Enter·Esc·Space**로 건너뛸 수 있다.

## 파일을 넣는 법

`app/src/main/resources/com/team10/tetris/clips/versus-finish.mp4`

- 이 파일이 있어야 재생된다. **없으면 영상 없이 결과 창만 뜬다.** 재생에 실패해도 영상 없이 결과 창으로 넘어가 게임이 막히지 않는다.
- 형식: mp4(영상 H.264, 소리 AAC). JavaFX Media가 읽을 수 있는 형식이어야 한다.
- 길이는 3~6초를 권한다. 재생 시간은 최대 12초까지만 쓰고 그 뒤에는 자동으로 결과 창으로 넘어간다. 화면 전체에 비율을 유지해 검은 배경 위에 그린다.
- 구현: `FinishClip`(틀), `MediaFinishClip`(재생기), `LocalVersusView`·`P2pGameView`의 `setFinishClip`. jar 안의 파일은 JavaFX Media가 직접 읽지 못해 임시 파일로 꺼내서 재생한다.

## 빌드와 용량
- `app/build.gradle`의 JavaFX 모듈에 `javafx.media`를 추가했다. 이 PC의 Gradle 캐시에 받아진 `javafx-media` 21은 약 1.1MB였다. 영상 파일 자체의 크기가 배포 ZIP에 그대로 더해진다.
- Windows 배포 패키지(`packageWindowsZip`)에서 영상이 실제로 재생되는지는 확인하지 못했다. 병합 전에 한 번 만들어 실행해 보아야 한다.

## 알아둘 점
- 영상 원본이 외부 작품이면 저장소를 공개하거나 배포 ZIP을 외부에 제출·공유하기 전에 다시 확인한다.

## 검증 (선별 실행)
`MediaFinishClipTest`(파일이 없으면 재생기 없음), `LocalVersusViewTest`(승패가 갈리면 영상 후 결과 창·건너뛰기·무승부는 영상 없음), `P2pGameViewTest`(패배 시 영상 후 결과 창)를 돌렸다. 영상 대신 가짜 재생기로 흐름만 확인했고, **실제 mp4 재생은 파일이 없어 확인하지 못했다.** 전체 테스트는 실행하지 않았다.
