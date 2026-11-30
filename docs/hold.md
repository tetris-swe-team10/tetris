# 블록 보관(Hold)

> 작성 2026-11-24 · 담당 A · 브랜치 `feature/hold`. 교수님 요구사항에는 없는 추가 기능이다(Req3 2쪽 「명확히 언급되지 않은 부분은 자유롭게 구현」).

떨어지는 블록을 보관 칸에 넣어 두었다가 나중에 꺼내 쓰는 기능이다. 일반·아이템·같은 PC 대전이 같은 `GameEngine`을 쓰므로 모두 적용된다.

## 조작

| 모드 | 키 | 비고 |
| --- | --- | --- |
| 1인 게임 | `C`(기본) | 설정의 「키 변경」에서 바꿀 수 있다(예전 설정 파일에 없으면 `C`). Shift는 보조 키 입력을 무시하는 기존 규칙 때문에 쓰지 않는다 |
| 같은 PC 대전 1P / 2P | `Q` / `/` | 2인 키 설정에서 바꿀 수 있다. 예전 키 파일에 보관 키가 없으면 기본값을 쓴다 |

## 규칙

- 보관 칸이 **비어 있을 때**: 현재 블록을 보관 칸에 넣고 **NEXT 블록**이 위쪽 생성 위치에서 나온다.
- 보관 칸이 **차 있을 때**(2026-11-29 변경, 사용자 요청): **보관 중이던 블록**이 나오고, **보관 칸은 다시 빈다.** 현재 블록은 NEXT 자리로 가고, 원래 NEXT였던 블록은 그 뒤로 한 칸 밀린다. 예) 현재 O·NEXT S·보관 I → 현재 I·NEXT O·보관 비움, 그다음 순서는 S.
- 보관한 블록은 항상 회전 0·생성 위치(0행 3열)로 돌아온다.
- **한 블록에 한 번만** 보관할 수 있다. 블록이 착지해 다음 블록이 나오면 다시 쓸 수 있다.
- **아이템 블록은 보관할 수 없다.** 아이템 효과(폭탄·암전·회전 잠금·줄 삭제·무게추) 처리가 착지에 묶여 있기 때문이다. NEXT를 꺼낸 블록이 아이템이면 그대로 쓴다.
- 진행 중(`PLAYING`)에만 가능하다. 일시정지·줄 삭제 연출·아이템 연출·종료 중에는 무시한다.
- 꺼낸 블록이 놓일 자리가 없으면 게임 오버다. demo-main에서는 한 줄 위(숨은 줄)로 올려도 막힐 때만 게임 오버다([시연 규칙](demo-rules.md)).
- 점수·낙하 속도에는 영향이 없다. 보관하면 낙하 시간은 새로 센다.

## 화면

- 1인 게임: 오른쪽 정보 영역의 「NEXT · HOLD」 카드에 `다음`과 `보관 (C)`를 나란히 보여 준다. 이미 보관했으면 보관 칸을 흐리게 그린다.
- 같은 PC 대전: 각 플레이어의 NEXT 아래에 HOLD 칸이 있다.
- P2P 대전 화면(`P2pGameView`)은 이 PR에 포함하지 않았다. `P2pMatch`는 같은 엔진을 쓰므로 `C` 키로 보관은 되지만 화면에 보관 칸이 없다. 연결할 때 `BoardRenderer.drawHold`를 호출하면 된다.

## 코드

`GameEngine.hold()/canHold()/getHoldBlock()/isHoldUsed()`, `GameCommand.HOLD`, `GameSnapshot.holdBlock/holdUsed`(기존 생성자는 보관 없음으로 유지), `BoardRenderer.drawHold`, `GameKeyBindings`(C 고정), `VersusKeyBindings`(Q·/).
테스트: `HoldTest`, `GameKeyBindingsTest`, `GameKeyInputTest`, `VersusKeyBindingsTest`, UI `HoldViewTest`, `CanvasBoardRendererTest`, `LocalVersusViewTest`.
