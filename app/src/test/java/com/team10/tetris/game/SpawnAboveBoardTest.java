package com.team10.tetris.game;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** 생성 자리가 막히면 보드 위 숨은 줄로 올려 살리고, 튀어나온 채 굳으면 게임 오버. */
class SpawnAboveBoardTest {
    private GameEngine engine(Board board) {
        return new GameEngine(board, new Tetromino(TetrominoType.O, 17, 0),
                new GameConfig(GameMode.NORMAL, Difficulty.NORMAL),
                () -> new Tetromino(TetrominoType.T, 0, 3), new StandardScoringPolicy());
    }

    @Test
    void blockedSpawnIsLiftedAboveTheBoardAndCanStillBePlayed() {
        Board board = new Board();
        board.setCell(1, 4, 1); // T 아래 가운데 칸만 막힘. 맨 위 줄은 비어 있다.
        GameEngine game = engine(board);

        game.hardDrop(); // O 착지 → 다음 T 생성

        assertEquals(GameState.PLAYING, game.getState());
        assertEquals(-1, game.getCurrentBlock().getRow(), "한 줄 위로 튀어나와 생성");
        for (int i = 0; i < 3; i++) assertTrue(game.moveLeft());
        game.hardDrop(); // 막힌 칸을 피해 보드 안에 완전히 굳는다
        assertEquals(GameState.PLAYING, game.getState());
    }

    @Test
    void lockingWhileStickingOutEndsTheGameAndKeepsThePieceVisible() {
        Board board = new Board();
        board.setCell(1, 4, 1);
        GameEngine game = engine(board);
        game.hardDrop();

        game.hardDrop(); // 그 자리에서 바로 굳힘: 위 줄이 보드 밖

        assertEquals(GameState.GAME_OVER, game.getState());
        assertEquals(-1, game.snapshot().currentBlock().row(), "튀어나온 블록이 스냅샷에 남는다");
        assertEquals(0, board.getCell(0, 4), "보드 밖 블록은 보드에 굳히지 않는다");
    }

    @Test
    void spawnThatCannotFitEvenWhenLiftedIsGameOver() {
        Board board = new Board();
        board.setCell(0, 4, 1);
        board.setCell(1, 4, 1);
        GameEngine game = engine(board);

        game.hardDrop();

        assertEquals(GameState.GAME_OVER, game.getState());
    }
}
