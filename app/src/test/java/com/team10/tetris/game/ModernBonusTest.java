package com.team10.tetris.game;

import static org.junit.jupiter.api.Assertions.*;

import com.team10.tetris.game.ModernBonus.Spin;
import com.team10.tetris.game.versus.AttackLines;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 시연용 T-스핀·백투백·콤보 규칙. */
class ModernBonusTest {
    private static Board boardWith(int[]... cells) {
        Board board = new Board();
        for (int[] c : cells) board.setCell(c[0], c[1], 1);
        return board;
    }

    // T 블록(뾰족한 쪽 아래)이 (17,4)에 있으면 중심은 (17,5), 모서리는 (16,4)(16,6)(18,4)(18,6)이고 앞쪽은 아래 두 칸이다.
    private static Tetromino tDown() { return new Tetromino(TetrominoType.T, 17, 4); }

    @Test void threeCornersWithBothFrontOnesIsAFullTSpin() {
        Board board = boardWith(new int[] {18, 4}, new int[] {18, 6}, new int[] {16, 4});
        assertEquals(Spin.FULL, ModernBonus.detectTSpin(board, tDown(), true));
    }

    @Test void threeCornersWithOneFrontOneIsAMini() {
        Board board = boardWith(new int[] {16, 4}, new int[] {16, 6}, new int[] {18, 4});
        assertEquals(Spin.MINI, ModernBonus.detectTSpin(board, tDown(), true));
    }

    @Test void needsThreeCornersARotationAndATPiece() {
        assertEquals(Spin.NONE, ModernBonus.detectTSpin(boardWith(new int[] {18, 4}, new int[] {18, 6}), tDown(), true));
        Board full = boardWith(new int[] {18, 4}, new int[] {18, 6}, new int[] {16, 4});
        assertEquals(Spin.NONE, ModernBonus.detectTSpin(full, tDown(), false), "마지막 동작이 회전이 아니면 아니다");
        assertEquals(Spin.NONE, ModernBonus.detectTSpin(full, new Tetromino(TetrominoType.L, 17, 4), true));
    }

    @Test void wallsCountAsBlockedCorners() {
        // 세로로 선 T(뾰족한 쪽 오른쪽)를 왼쪽 벽에 붙이면 벽 바깥 두 모서리가 막힌 것으로 센다. 여기에 (19,1)을 더하면 세 곳이다.
        Tetromino piece = new Tetromino(TetrominoType.T, 17, 0);
        piece.rotateClockwise(); piece.rotateClockwise(); piece.rotateClockwise();
        assertEquals(Spin.NONE, ModernBonus.detectTSpin(new Board(), piece, true), "벽 두 곳만으로는 부족");
        assertEquals(Spin.MINI, ModernBonus.detectTSpin(boardWith(new int[] {19, 1}), piece, true));
    }

    @Test void comboBonusFollowsTheTableByDisplayedCombo() {
        int[] expected = {0, 1, 1, 2, 2, 3, 3, 4, 4, 4, 5, 5};
        for (int combo = 0; combo < expected.length; combo++)
            assertEquals(expected[combo], ModernBonus.comboAttack(combo), "콤보 " + combo);
    }

    @Test void bannerNamesSpinsTetrisBackToBackAndDisplayedCombo() {
        assertEquals("", ModernBonus.banner(0, Spin.FULL, true, 3));
        assertEquals("", ModernBonus.banner(2, Spin.NONE, false, 1), "일반 삭제는 글이 없다");
        assertEquals("TETRIS", ModernBonus.banner(4, Spin.NONE, false, 1));
        assertEquals("T-SPIN DOUBLE", ModernBonus.banner(2, Spin.FULL, false, 1));
        assertEquals("T-SPIN MINI SINGLE\nBACK-TO-BACK\n2 COMBO", ModernBonus.banner(1, Spin.MINI, true, 3));
        assertEquals("1 COMBO", ModernBonus.banner(1, Spin.NONE, false, 2), "화면 콤보는 연속 횟수 - 1");
    }

    @Test void engineRaisesANewBannerOnlyForNoteworthyClears() {
        GameEngine engine = new GameEngine(GameConfig.DEFAULT);
        assertEquals(0, engine.getClearBannerSeq());
        tetris(engine);
        assertEquals(1, engine.getClearBannerSeq());
        assertEquals("TETRIS", engine.getClearBanner());
        tetris(engine);
        assertEquals(2, engine.getClearBannerSeq());
        assertEquals("TETRIS\nBACK-TO-BACK\n1 COMBO", engine.getClearBanner());
    }

    @Test void backToBackOnlyForTetrisAndSpinClears() {
        assertTrue(ModernBonus.isDifficult(4, Spin.NONE));
        assertTrue(ModernBonus.isDifficult(1, Spin.MINI));
        assertTrue(ModernBonus.isDifficult(2, Spin.FULL));
        assertFalse(ModernBonus.isDifficult(3, Spin.NONE));
        assertFalse(ModernBonus.isDifficult(0, Spin.FULL));
    }

    @Test void attackCountsFollowTheDemoRules() {
        assertEquals(0, ModernBonus.attackLines(1, Spin.NONE, false, 1));
        assertEquals(2, ModernBonus.attackLines(2, Spin.NONE, false, 1), "main과 같다: 2줄 삭제 = 2줄 공격");
        assertEquals(3, ModernBonus.attackLines(3, Spin.NONE, false, 1), "3줄 삭제 = 3줄 공격");
        assertEquals(4, ModernBonus.attackLines(4, Spin.NONE, false, 1), "4줄 삭제 = 4줄 공격");
        assertEquals(2, ModernBonus.attackLines(1, Spin.FULL, false, 1), "T-스핀 싱글");
        assertEquals(6, ModernBonus.attackLines(3, Spin.FULL, false, 1), "T-스핀 트리플");
        assertEquals(0, ModernBonus.attackLines(1, Spin.MINI, false, 1), "미니는 싱글과 같다");
        assertEquals(5, ModernBonus.attackLines(4, Spin.NONE, true, 1), "백투백 +1");
        assertEquals(1, ModernBonus.attackLines(1, Spin.MINI, true, 1), "미니 싱글도 백투백이면 +1");
        assertEquals(1, ModernBonus.attackLines(1, Spin.NONE, false, 2), "1콤보(두 번째 연속 삭제): 싱글도 +1");
        assertEquals(6, ModernBonus.attackLines(4, Spin.NONE, false, 4), "3콤보 테트리스: 4 + 2");
        assertEquals(9, ModernBonus.attackLines(4, Spin.NONE, false, 20), "10콤보 이상은 +5");
        assertEquals(0, ModernBonus.attackLines(0, Spin.FULL, true, 3));
    }

    @Test void bonusPointsReplaceTheLineScoreForSpinsAndAddBackToBackAndCombo() {
        ScoringPolicy scoring = new StandardScoringPolicy();
        assertEquals(0, ModernBonus.bonusPoints(scoring, 2, Spin.NONE, false, 1, 1), "일반 삭제는 기존 점수 그대로");
        assertEquals(700, ModernBonus.bonusPoints(scoring, 1, Spin.FULL, false, 1, 1), "T-스핀 싱글 800 = 기본 100 + 700");
        assertEquals(100, ModernBonus.bonusPoints(scoring, 1, Spin.MINI, false, 1, 1), "미니 싱글 200 = 기본 100 + 100");
        assertEquals(400, ModernBonus.bonusPoints(scoring, 4, Spin.NONE, true, 1, 1), "테트리스 백투백 +절반");
        assertEquals(100, ModernBonus.bonusPoints(scoring, 1, Spin.NONE, false, 3, 1), "3콤보 = 2 × 50");
        assertEquals(1400, ModernBonus.bonusPoints(scoring, 1, Spin.FULL, false, 1, 2), "레벨 2: T-스핀 싱글 1600 = 기본 200 + 1400");
    }

    // 엔진 통합: 세로 I로 테트리스를 두 번 연속 만든다.
    private static void tetris(GameEngine engine) {
        Board board = engine.getBoard();
        for (int row = 16; row < Board.HEIGHT; row++) for (int col = 0; col < Board.WIDTH - 1; col++) board.setCell(row, col, 1);
        engine.setCurrentBlock(new Tetromino(TetrominoType.I, 12, 9));
        assertTrue(engine.rotateClockwise(), "세로 I");
        engine.hardDrop();
        assertEquals(GameState.CLEARING, engine.getState());
        engine.advanceClear(GameEngine.LINE_CLEAR_DURATION_MS);
    }

    @Test void twoTetrisesInARowGiveBackToBackComboAndLargerAttacks() {
        GameEngine engine = new GameEngine(GameConfig.DEFAULT);
        List<Integer> sent = new ArrayList<>();
        engine.setAttackListener((AttackLines lines) -> sent.add(lines.size()));
        int before = engine.getScore();
        tetris(engine);
        int first = engine.getScore() - before;
        tetris(engine);
        int second = engine.getScore() - before - first;
        assertEquals(List.of(4, 6), sent, "첫 테트리스 4줄, 둘째는 4 + 백투백 1 + 콤보 1");
        assertTrue(second >= first + 400, "둘째 테트리스는 백투백(+400)과 콤보(+50)가 붙는다: " + first + " → " + second);
    }

    @Test void plainEnginesKeepTheMainRules() {
        GameEngine engine = new GameEngine(new Board(), null);
        assertFalse(engine.isModernRules());
        List<Integer> sent = new ArrayList<>();
        engine.setAttackListener((AttackLines lines) -> sent.add(lines.size()));
        tetris(engine);
        tetris(engine);
        assertEquals(List.of(4, 4), sent, "main 규칙: 지운 줄 수만큼, 백투백·콤보 없음");
    }
}
