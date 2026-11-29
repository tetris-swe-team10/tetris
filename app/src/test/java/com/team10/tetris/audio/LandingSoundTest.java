package com.team10.tetris.audio;

import static org.junit.jupiter.api.Assertions.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import com.team10.tetris.game.*;
import com.team10.tetris.game.versus.*;

class LandingSoundTest {
    @Test void observesNewLandingsWithoutReplayingOldOnes() {
        AtomicInteger played = new AtomicInteger();
        LandingSound sound = LandingSound.forTest(played::incrementAndGet);
        sound.observe(5);
        sound.observe(5);
        assertEquals(0, played.get(), "Existing landings are only the baseline");
        sound.observe(6);
        sound.observe(6);
        assertEquals(1, played.get());
        sound.observe(8);
        assertEquals(3, played.get(), "Each unseen landing plays once");
        sound.observe(0);
        sound.observe(1);
        assertEquals(4, played.get(), "A reset must not replay old landings");
    }

    @Test void fallingDoesNotPlayButHardAndAutomaticLockDo() {
        AtomicInteger played = new AtomicInteger();
        LandingSound sound = LandingSound.forTest(played::incrementAndGet);
        GameEngine engine = new GameEngine(new Board(), new Tetromino(TetrominoType.O, 0, 3));
        sound.observe(engine.getLandingCount());
        engine.moveDown();
        sound.observe(engine.getLandingCount());
        assertEquals(0, played.get());
        engine.hardDrop();
        sound.observe(engine.getLandingCount());
        assertEquals(1, played.get());
        for (int i = 0; i < 30 && engine.getLandingCount() == 1; i++) engine.moveDown();
        sound.observe(engine.getLandingCount());
        assertEquals(2, played.get());
    }

    @Test void versusCountsBothPlayersSeparately() {
        LocalVersusMatch match = new LocalVersusMatch(VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL));
        assertEquals(0, match.landingCount(PlayerSide.PLAYER1));
        match.handle(PlayerSide.PLAYER1, GameCommand.HARD_DROP);
        assertEquals(1, match.landingCount(PlayerSide.PLAYER1));
        assertEquals(0, match.landingCount(PlayerSide.PLAYER2));
    }

    @Test void p2pOnlyReportsLocalLandings() {
        var link = new com.team10.tetris.net.LinkedFakeChannels();
        var config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
        var server = new com.team10.tetris.p2p.P2pMatch(link.server(), com.team10.tetris.net.P2pRole.SERVER, config);
        var client = new com.team10.tetris.p2p.P2pMatch(link.client(), com.team10.tetris.net.P2pRole.CLIENT, config);
        server.install();
        client.install();
        server.handle(GameCommand.HARD_DROP);
        assertEquals(1, server.myLandingCount());
        assertEquals(0, client.myLandingCount());
    }

    @Test void multiOnlyReportsMyOwnLandings() {
        var players = java.util.List.of(new com.team10.tetris.multi.MultiProtocol.PlayerInfo(1, "나", true, false, false),
                new com.team10.tetris.multi.MultiProtocol.PlayerInfo(2, "상대", false, false, false),
                new com.team10.tetris.multi.MultiProtocol.PlayerInfo(3, "셋째", false, false, false));
        var match = new com.team10.tetris.multi.MultiMatch(new com.team10.tetris.net.FakeConnectionChannel(), 1,
                new com.team10.tetris.multi.MultiProtocol.MatchStart(VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL), players));
        match.install();
        assertEquals(0, match.myLandingCount());
        match.handle(GameCommand.HARD_DROP);
        assertEquals(1, match.myLandingCount(), "내 블록이 고정되면 센다");
    }

    @Test void gainFollowsTheEffectVolumeAndZeroIsSilent() {
        assertEquals(0, LandingSound.gainFor(0));
        assertEquals(0, LandingSound.gainFor(-5));
        assertEquals(LandingSound.BASE_GAIN, LandingSound.gainFor(100), 1e-9, "100%는 원래 크기(65%)");
        assertEquals(LandingSound.BASE_GAIN / 2, LandingSound.gainFor(50), 1e-9);
        assertEquals(LandingSound.BASE_GAIN, LandingSound.gainFor(500), 1e-9, "100을 넘어도 넘치지 않는다");
    }
}
