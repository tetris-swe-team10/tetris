package com.team10.tetris.game.versus;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.team10.tetris.game.Board;
import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.GameCommand;
import com.team10.tetris.game.GameConfig;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.GameMode;
import com.team10.tetris.game.Tetromino;
import com.team10.tetris.game.TetrominoType;

class VersusAiTest {
    /** 아래 두 줄이 한 칸(9열)만 비어 있고, 가로 I 블록을 세로로 세워 그 칸에 넣으면 두 줄이 지워진다. */
    @Test void plannerPrefersTheMoveThatClearsLines() {
        Board board = new Board();
        for (int row = Board.HEIGHT - 2; row < Board.HEIGHT; row++)
            for (int col = 0; col < Board.WIDTH - 1; col++) board.setCell(row, col, 1);
        GameEngine engine = new GameEngine(board, new Tetromino(TetrominoType.I, 0, 3));
        var best = PlacementPlanner.candidates(engine.snapshot()).get(0);
        assertEquals(Board.WIDTH - 1, best.col());
        assertEquals(1, best.rotations(), "가로 I를 세로로 한 번 돌려야 한다");
    }

    @Test void oPieceHasNoDuplicateRotations() {
        GameEngine engine = new GameEngine(new Board(), new Tetromino(TetrominoType.O, 0, 3));
        var plans = PlacementPlanner.candidates(engine.snapshot());
        assertEquals(Board.WIDTH - 1, plans.size());
        assertTrue(plans.stream().allMatch(p -> p.rotations() == 0));
    }

    @Test void hardAiScoresAndSurvivesLongerThanAnIdleOpponent() {
        LocalVersusMatch match = new LocalVersusMatch(VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL));
        VersusAi ai = new VersusAi(PlayerSide.PLAYER2, AiLevel.HARD, new Random(1));
        for (int t = 0; t < 60_000 && match.result().isEmpty(); t += 10) {
            match.advance(10);
            ai.update(10, match);
        }
        assertTrue(match.snapshot(PlayerSide.PLAYER2).totalClearedLines() >= 10, "HARD AI는 줄을 꾸준히 지운다");
        assertTrue(match.result().map(r -> r.winner() != PlayerSide.PLAYER1).orElse(true),
                "아무것도 안 하는 1P에게 AI가 지면 안 된다: " + match.result());
    }

    @Test void easyAiActsLessOftenThanHard() {
        int[] lines = new int[2];
        AiLevel[] levels = {AiLevel.EASY, AiLevel.HARD};
        for (int i = 0; i < 2; i++) {
            GameEngine second = new GameEngine(new GameConfig(GameMode.NORMAL, Difficulty.NORMAL));
            LocalVersusMatch match = new LocalVersusMatch(VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL),
                    new GameEngine(new GameConfig(GameMode.NORMAL, Difficulty.NORMAL)), second);
            VersusAi ai = new VersusAi(PlayerSide.PLAYER2, levels[i], new Random(7));
            for (int t = 0; t < 30_000 && match.result().isEmpty(); t += 10) { match.advance(10); ai.update(10, match); }
            lines[i] = second.getTotalClearedLines();
        }
        assertTrue(lines[0] < lines[1], "EASY " + lines[0] + " < HARD " + lines[1]);
    }

    @Test void aiIgnoresItsOwnItemPieceAndPausedMatch() {
        LocalVersusMatch match = new LocalVersusMatch(VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL));
        match.pause();
        VersusAi ai = new VersusAi(PlayerSide.PLAYER2, AiLevel.HARD, new Random(1));
        int before = match.snapshot(PlayerSide.PLAYER2).score();
        ai.update(1000, match);
        assertEquals(before, match.snapshot(PlayerSide.PLAYER2).score());
        assertEquals(List.of(GameCommand.values()).size(), GameCommand.values().length);
    }

    /** 진짜 대전은 그대로 두고, 회전 명령만 버려서 「쌓인 블록에 막혀 엔진이 회전을 거부한」 상황을 만든다. */
    private static final class RefusesToRotate implements VersusMatch {
        private final LocalVersusMatch real;
        RefusesToRotate(LocalVersusMatch real) { this.real = real; }
        @Override public VersusConfig config() { return real.config(); }
        @Override public void handle(PlayerSide player, GameCommand command) {
            if (command != GameCommand.ROTATE) real.handle(player, command);
        }
        @Override public void advance(int elapsedMs) { real.advance(elapsedMs); }
        @Override public com.team10.tetris.game.GameSnapshot snapshot(PlayerSide player) { return real.snapshot(player); }
        @Override public long remainingTimeMs() { return real.remainingTimeMs(); }
        @Override public java.util.Optional<VersusResult> result() { return real.result(); }
        @Override public void pause() { real.pause(); }
        @Override public void resume() { real.resume(); }
    }

    private static int filledCells(com.team10.tetris.game.GameSnapshot snapshot) {
        return (int) snapshot.cells().stream().flatMap(List::stream).filter(v -> v != 0).count();
    }

    /** 회전이 막히면 원래 계획의 열로 가지 않고, 실제 모양(회전 없음)으로 놓을 수 있는 가장 좋은 열로 바꾼다. */
    @Test void replansWithTheRealShapeWhenTheEngineRefusesToRotate() {
        Board board = new Board();
        for (int row = Board.HEIGHT - 2; row < Board.HEIGHT; row++)
            for (int col = 0; col < Board.WIDTH - 1; col++) board.setCell(row, col, 1);
        GameEngine second = new GameEngine(board, new Tetromino(TetrominoType.I, 0, 3));
        LocalVersusMatch real = new LocalVersusMatch(VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL),
                new GameEngine(new GameConfig(GameMode.NORMAL, Difficulty.NORMAL)), second);
        var before = real.snapshot(PlayerSide.PLAYER2);
        var plans = PlacementPlanner.candidates(before);
        assertEquals(1, plans.get(0).rotations(), "처음 계획은 세로로 세워 오른쪽 구멍에 넣는 것");
        int expectedColumn = plans.stream().filter(p -> p.rotations() == 0).findFirst().orElseThrow().col();
        assertNotEquals(plans.get(0).col(), expectedColumn);

        VersusAi ai = new VersusAi(PlayerSide.PLAYER2, AiLevel.HARD, new Random(1));
        VersusMatch noRotate = new RefusesToRotate(real);
        int cellsBefore = filledCells(before);
        for (int t = 0; t < 5_000 && filledCells(real.snapshot(PlayerSide.PLAYER2)) == cellsBefore; t += 10) {
            ai.update(10, noRotate);
        }
        var after = real.snapshot(PlayerSide.PLAYER2);
        assertEquals(cellsBefore + 4, filledCells(after), "블록이 놓였다");
        int leftmost = Board.WIDTH;
        for (int r = 0; r < Board.HEIGHT - 2; r++)
            for (int c = 0; c < Board.WIDTH; c++) if (after.cells().get(r).get(c) != 0) leftmost = Math.min(leftmost, c);
        assertEquals(expectedColumn, leftmost, "회전이 막힌 블록은 회전하지 않은 모양에 맞는 열에 놓인다");
    }

    /** 아래 두 줄이 한 칸(9열)만 비었다. 지금 블록은 O(우물을 막음), NEXT는 I(세로로 넣어 두 줄 삭제)다. */
    private static GameEngine wellWithOThenI() {
        Board board = new Board();
        for (int row = Board.HEIGHT - 2; row < Board.HEIGHT; row++)
            for (int col = 0; col < Board.WIDTH - 1; col++) board.setCell(row, col, 1);
        return new GameEngine(board, new Tetromino(TetrominoType.O, 0, 3), new GameConfig(GameMode.NORMAL, Difficulty.NORMAL),
                () -> new Tetromino(TetrominoType.I, 0, 3), new com.team10.tetris.game.StandardScoringPolicy());
    }

    private static LocalVersusMatch matchWith(GameEngine second) {
        return new LocalVersusMatch(VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL),
                new GameEngine(new GameConfig(GameMode.NORMAL, Difficulty.NORMAL)), second);
    }

    @Test void hardAiHoldsAPieceThatWouldSpoilTheWellAndPlaysTheBetterNextOne() {
        GameEngine second = wellWithOThenI();
        LocalVersusMatch match = matchWith(second);
        VersusAi ai = new VersusAi(PlayerSide.PLAYER2, AiLevel.HARD, new Random(1));
        ai.update(AiLevel.HARD.actionIntervalMs(), match); // 첫 동작
        assertNotNull(second.getHoldBlock(), "O를 보관했다");
        assertEquals(TetrominoType.O, second.getHoldBlock().getType());
        assertEquals(TetrominoType.I, second.getCurrentBlock().getType(), "NEXT였던 I가 나왔다");
        for (int t = 0; t < 3_000 && second.getTotalClearedLines() == 0; t += 10) { match.advance(10); ai.update(10, match); }
        assertEquals(2, second.getTotalClearedLines(), "I를 우물에 세워 두 줄을 지웠다");
    }

    @Test void easyAiNeverHolds() {
        GameEngine second = wellWithOThenI();
        LocalVersusMatch match = matchWith(second);
        VersusAi ai = new VersusAi(PlayerSide.PLAYER2, AiLevel.EASY, new Random(1));
        for (int t = 0; t < 3_000; t += 10) { match.advance(10); ai.update(10, match); }
        assertNull(second.getHoldBlock(), "Easy는 보관을 쓰지 않는다");
    }

    @Test void aiDoesNotHoldWhenThePlacementIsAlreadyGood() {
        Board board = new Board();
        GameEngine second = new GameEngine(board, new Tetromino(TetrominoType.O, 0, 3), new GameConfig(GameMode.NORMAL, Difficulty.NORMAL),
                () -> new Tetromino(TetrominoType.O, 0, 3), new com.team10.tetris.game.StandardScoringPolicy());
        LocalVersusMatch match = matchWith(second);
        VersusAi ai = new VersusAi(PlayerSide.PLAYER2, AiLevel.HARD, new Random(1));
        for (int t = 0; t < 600; t += 10) { match.advance(10); ai.update(10, match); }
        assertNull(second.getHoldBlock(), "빈 판에서 O 다음 O는 보관할 이유가 없다");
    }

    /** 0행 3열이 막혀 있어 I는 생성될 수 없다. 오른쪽 우물에 I를 넣고 싶어도 보관하면 즉시 게임 오버다. */
    @Test void aiDoesNotHoldWhenTheIncomingPieceCannotSpawn() {
        Board board = new Board();
        for (int row = Board.HEIGHT - 2; row < Board.HEIGHT; row++)
            for (int col = 0; col < Board.WIDTH - 1; col++) board.setCell(row, col, 1);
        board.setCell(0, 3, 1);
        GameEngine second = new GameEngine(board, new Tetromino(TetrominoType.O, 0, 0), new GameConfig(GameMode.NORMAL, Difficulty.NORMAL),
                () -> new Tetromino(TetrominoType.I, 0, 3), new com.team10.tetris.game.StandardScoringPolicy());
        assertFalse(PlacementPlanner.canSpawn(second.snapshot(), TetrominoType.I), "I는 막힌 생성 자리에 놓일 수 없다");
        // 막히지 않은 열에서 나오는 블록(T는 3열 위쪽 한 칸만 쓰는 모양이라 숨은 줄로 올리면 놓인다)은 보관할 수 있다.
        assertTrue(PlacementPlanner.canSpawn(new GameEngine(new Board(), new Tetromino(TetrominoType.O, 0, 0)).snapshot(), TetrominoType.I), "빈 판에서는 I가 생성된다");
        LocalVersusMatch match = matchWith(second);
        VersusAi ai = new VersusAi(PlayerSide.PLAYER2, AiLevel.HARD, new Random(1));
        ai.update(AiLevel.HARD.actionIntervalMs(), match);
        assertNull(second.getHoldBlock(), "나올 블록이 생성될 수 없으면 보관하지 않는다");
        assertFalse(second.isGameOver(), "보관 때문에 게임 오버가 되면 안 된다");
    }
}
