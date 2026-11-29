package com.team10.tetris.multi;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import com.team10.tetris.game.*;
import com.team10.tetris.game.versus.*;
import com.team10.tetris.net.FakeConnectionChannel;
import com.team10.tetris.multi.MultiProtocol.*;

class MultiFinalScoreTest {
    @Test void deadlineSettlesPendingClearAndReturnsOneFinalScore() {
        Board board = new Board();
        for (int r = 18; r < 20; r++) for (int c = 0; c < 10; c++)
            if (c != 3 && c != 4) board.setCell(r, c, 1);
        var engine = new GameEngine(board, new Tetromino(TetrominoType.O, 18, 3));
        engine.setBaseDropIntervalMs(100000);
        var channel = new FakeConnectionChannel();
        var config = new VersusConfig(VersusRule.TIME_LIMIT, Difficulty.NORMAL, 1);
        var match = new MultiMatch(channel, 1, new MatchStart(config,
                List.of(new PlayerInfo(1, "one", true, false, false))), engine);
        match.install();
        match.advance(900);
        match.handle(GameCommand.HARD_DROP);
        match.advance(100);
        assertEquals(1500, engine.getScore());
        channel.receiveFromPeer(new CollectFinalScores(7));
        channel.receiveFromPeer(new CollectFinalScores(7));
        var finals = channel.sentMessages().stream().filter(FinalScore.class::isInstance)
                .map(FinalScore.class::cast).toList();
        assertEquals(List.of(new FinalScore(7, 1500)), finals);
        assertTrue(channel.sentMessages().stream().noneMatch(SendAttack.class::isInstance));
        match.handle(GameCommand.HARD_DROP);
        match.advance(1000);
        assertEquals(1500, engine.getScore());
    }
}
