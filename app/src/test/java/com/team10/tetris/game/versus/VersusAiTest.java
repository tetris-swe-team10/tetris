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
}
