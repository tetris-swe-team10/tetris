package com.team10.tetris.ui;

import com.team10.tetris.game.GameSnapshot;
import com.team10.tetris.game.versus.AttackLines;

import javafx.scene.canvas.Canvas;

/**
 * 스냅샷만 받아 보드를 그린다. 엔진·컨트롤러를 모른다. (구현: 역할 B, GameView에서 그리기 코드를 분리)
 *
 * <p>1인 게임, 같은 PC 대전(역할 A), P2P 상대 보드(역할 C)가 모두 이 인터페이스로 그린다.
 * P2P에서는 {@code BoardStateMessage}로 받은 상대 {@link GameSnapshot}을 변환 없이 그대로 넘긴다.
 */
public interface BoardRenderer {

    /** 고정 블록, 현재 블록, 고스트, 회색(공격) 칸, 줄 삭제·아이템 연출을 그린다. */
    void drawBoard(Canvas canvas, GameSnapshot snapshot);

    /** 보드 위 숨은 줄로 튀어나온 조작 블록 칸을 그린다({@link CanvasBoardRenderer#overflowAbove}로 만든 캔버스). */
    default void drawOverflow(Canvas canvas, GameSnapshot snapshot) { }

    /** NEXT 블록을 그린다. */
    void drawNext(Canvas canvas, GameSnapshot snapshot);

    /** 보관 칸. 이번 블록에서 이미 보관했으면 흐리게 그린다. */
    void drawHold(Canvas canvas, GameSnapshot snapshot);

    /** 대기 중인 공격 줄(받은 줄 표시 영역)을 그린다. 비어 있으면 빈 영역만 그린다. */
    void drawPendingAttack(Canvas canvas, AttackLines pending);

    /** 일반 / 색맹 팔레트 전환 */
    void setPalette(BlockPalette palette);
}
