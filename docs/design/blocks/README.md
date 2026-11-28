# 블록 도안 (Figma Final v2 · H 블록 도안)

Figma 「TETRIS · Final v2 (B4 기본틀)」 페이지의 `Block Sprite / 24px` 컴포넌트에서 뽑은 파일이다. 원본 한 칸은 24×24px이다.
현재 코드는 색 블록(`BlockPalette`)으로 그리며, 이 도안은 아직 적용되지 않았다(`docs/wall-siege-theme.md`의 "돌 질감 블록은 미적용").

| 폴더 | 내용 | 확대 방식 |
| --- | --- | --- |
| `stone/` | 일반 팔레트 돌 질감 I·O·T·S·Z·J·L, `garbage`(받은 공격 회색 칸) | 도트 원본을 nearest로 2·4배 |
| `colorblind/` | 색맹 팔레트 I~L (`BlockPalette.COLOR_BLIND` 색 + 무늬), SVG 포함 | 벡터에서 렌더링 |
| `special/` | `ghost`(착지 위치: 옅은 채움 + 밝은 테두리, 바탕 투명), `empty`(빈 보드 칸) | 벡터 |
| `items/` | 아이템 표시 오버레이 `badge-E`(작은 폭탄)·`B`(암전)·`K`(회전 잠금)·`L`(줄 삭제)·`W`(무게추). 바탕이 투명해 블록 칸 위에 겹쳐 그린다 | 벡터 |
| `sprite-24px.png` | 위 22칸을 간격 없이 이어 붙인 1줄 스프라이트(순서: stone I~L, garbage, ghost, empty, colorblind I~L, badge E·B·K·L·W) | — |

## 적용할 때
- 보드 칸 크기(현재 약 28.8px)에 맞춰 그릴 때 돌 질감은 `GraphicsContext.setImageSmoothing(false)`로 그려야 도트가 뭉개지지 않는다. 2배 이상이면 `@2x`·`@4x`를 고른다.
- 아이템 블록 = 해당 블록 칸 + `items/badge-*.png`를 같은 위치에 한 번 더 그린다.
- 색이나 무늬를 바꿀 때는 Figma 컴포넌트(`Tile / …`)를 고친 뒤 다시 내보낸다. 컴포넌트마다 PNG @1x·@2x·@4x(색맹·아이템·특수 칸은 SVG 포함) 내보내기 설정이 있다.
