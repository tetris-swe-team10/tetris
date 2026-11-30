package com.team10.tetris.p2p;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.team10.tetris.game.Board;
import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.GameCommand;
import com.team10.tetris.game.GameConfig;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.StandardScoringPolicy;
import com.team10.tetris.game.Tetromino;
import com.team10.tetris.game.TetrominoType;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusRule;
import com.team10.tetris.net.ConnectionState;
import com.team10.tetris.net.P2pRole;
import com.team10.tetris.net.SocketConnectionChannel;
import org.junit.jupiter.api.Test;

/** 가짜 채널이 아니라 실제 localhost 소켓으로, 2줄을 지운 쪽의 공격이 상대 엔진까지 도착하는지 확인한다. */
class P2pSocketAttackTest {
    @Test
    void clearingTwoLinesOverARealSocketPutsTwoPendingLinesOnTheOpponent() throws Exception {
        ExecutorService ui = Executors.newSingleThreadExecutor();
        SocketConnectionChannel server = SocketConnectionChannel.listen(0, ui);
        SocketConnectionChannel client = SocketConnectionChannel.connect("127.0.0.1", server.localPort(), 5000, ui);
        try {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while ((server.state() != ConnectionState.CONNECTED || client.state() != ConnectionState.CONNECTED)
                    && System.nanoTime() < deadline) Thread.sleep(20);
            assertEquals(ConnectionState.CONNECTED, server.state());
            assertEquals(ConnectionState.CONNECTED, client.state());

            VersusConfig config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
            Board board = new Board();
            for (int r = 18; r < 20; r++) for (int c = 0; c < Board.WIDTH; c++) if (c != 3 && c != 4) board.setCell(r, c, 1);
            GameEngine engine = new GameEngine(board, new Tetromino(TetrominoType.O, 0, 3), GameConfig.DEFAULT,
                    () -> new Tetromino(TetrominoType.O, 0, 3), new StandardScoringPolicy());
            P2pMatch serverMatch = ui.submit(() -> {
                P2pMatch match = new P2pMatch(server, P2pRole.SERVER, config, engine);
                match.install();
                return match;
            }).get(5, TimeUnit.SECONDS);
            P2pMatch clientMatch = ui.submit(() -> {
                P2pMatch match = new P2pMatch(client, P2pRole.CLIENT, config);
                match.install();
                return match;
            }).get(5, TimeUnit.SECONDS);

            ui.submit(() -> { serverMatch.handle(GameCommand.HARD_DROP); serverMatch.advance(500); }).get(5, TimeUnit.SECONDS);

            int pending = 0;
            long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (pending < 2 && System.nanoTime() < until) {
                Thread.sleep(20);
                pending = ui.submit(() -> clientMatch.mySnapshot().pendingAttack().size()).get(5, TimeUnit.SECONDS);
            }
            assertEquals(2, pending, "실제 소켓으로도 공격 2줄이 상대 대기열에 도착한다");
        } finally {
            server.close();
            client.close();
            ui.shutdownNow();
        }
    }
}
