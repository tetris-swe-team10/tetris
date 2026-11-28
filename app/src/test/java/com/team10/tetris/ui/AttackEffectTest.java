package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.*;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.geometry.Rectangle2D;
import javafx.scene.SnapshotParameters;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import com.team10.tetris.game.*;
import com.team10.tetris.game.versus.*;

@Tag("ui")
class AttackEffectTest {
    private static void fx(Runnable body) throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); }
        catch (IllegalStateException ready) { }
        FutureTask<Void> task = new FutureTask<>(body, null);
        Platform.runLater(task);
        task.get(25, TimeUnit.SECONDS);
    }

    private static double alpha(AttackEffect effect, int x, int y) {
        SnapshotParameters parameters = new SnapshotParameters();
        parameters.setFill(Color.TRANSPARENT);
        return effect.snapshot(parameters, null).getPixelReader().getColor(x, y).getOpacity();
    }

    @Test void travelsBothWaysHighlightsRecipientAndDoesNotReplayOnRedraw() throws Exception {
        fx(() -> {
            AttackEffect effect = new AttackEffect(new Rectangle2D(120, 84, 200, 400),
                    new Rectangle2D(620, 84, 200, 400));
            assertTrue(effect.isMouseTransparent());
            effect.observe(0, 3);
            effect.observe(1, 0);
            assertFalse(effect.isVisible(), "Do not replay pre-existing attacks");
            effect.observe(0, 5);
            assertTrue(effect.isVisible());
            assertTrue(alpha(effect, 220, 284) > 0);
            effect.advance(360);
            assertTrue(alpha(effect, 617, 284) > 0, "Right recipient flashes");
            effect.observe(0, 5);
            effect.advance(240);
            assertFalse(effect.isVisible(), "Redraw must not extend the same attack");
            effect.observe(1, 2);
            effect.advance(360);
            assertTrue(alpha(effect, 117, 284) > 0, "Left recipient flashes");
            effect.advance(240);
            assertFalse(effect.isVisible());
        });
    }

    @Test void realLocalAttackTriggersOnceAfterClearAndDoesNotChangeGameState() throws Exception {
        fx(() -> {
            Board board = new Board();
            for (int r = 18; r < 20; r++) for (int c = 0; c < 10; c++)
                if (c != 3 && c != 4) board.setCell(r, c, 1);
            var engine = new GameEngine(board, new Tetromino(TetrominoType.O, 18, 3));
            var peer = new GameEngine(GameConfig.DEFAULT);
            var match = new LocalVersusMatch(VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL), engine, peer);
            var view = new LocalVersusView(match, new CanvasBoardRenderer(), () -> {}, () -> {},
                    com.team10.tetris.input.VersusKeyBindings.defaults());
            view.setFinishClip(null);
            var effect = (AttackEffect) view.lookup("#attack-effect");
            match.handle(PlayerSide.PLAYER1, GameCommand.HARD_DROP);
            view.redraw();
            assertFalse(effect.isVisible());
            match.advance(300);
            view.redraw();
            assertEquals(2, match.sentAttackLines(PlayerSide.PLAYER1));
            assertTrue(effect.isVisible());
            var scene = new javafx.scene.Scene(view, 960, 640);
            view.applyCss();
            view.layout();
            effect.advance(180);
            var image = scene.snapshot(null);
            var png = new java.awt.image.BufferedImage(960, 640, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < 640; y++) for (int x = 0; x < 960; x++)
                png.setRGB(x, y, image.getPixelReader().getArgb(x, y));
            try {
                var out = java.nio.file.Path.of("build", "ui-smoke", "attack-flight.png");
                java.nio.file.Files.createDirectories(out.getParent());
                javax.imageio.ImageIO.write(png, "png", out.toFile());
            } catch (java.io.IOException failure) { throw new AssertionError(failure); }
            scene.setRoot(new javafx.scene.layout.Pane());
            var before = match.snapshot(PlayerSide.PLAYER2);
            effect.advance(600);
            view.redraw();
            assertFalse(effect.isVisible());
            assertEquals(before, match.snapshot(PlayerSide.PLAYER2));
        });
    }

    @Test void p2pReceiptIsNotReplayedByPendingQueueOrRedraw() throws Exception {
        fx(() -> {
            var channel = new com.team10.tetris.net.FakeConnectionChannel();
            var match = new com.team10.tetris.p2p.P2pMatch(channel, com.team10.tetris.net.P2pRole.CLIENT,
                    VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL));
            match.install();
            var view = new com.team10.tetris.p2p.P2pGameView(match, new CanvasBoardRenderer(),
                    com.team10.tetris.input.GameKeyBindings.defaults(), () -> {}, () -> {});
            view.setFinishClip(null);
            var effect = (AttackEffect) view.lookup("#attack-effect");
            var row = java.util.List.of(true, true, true, true, false, true, true, true, true, true);
            channel.receiveFromPeer(new com.team10.tetris.net.AttackMessage(
                    new AttackLines(java.util.Collections.nCopies(2, row))));
            view.redraw();
            assertTrue(effect.isVisible());
            assertEquals(2, match.mySnapshot().pendingAttack().size());
            effect.advance(600);
            view.redraw();
            assertFalse(effect.isVisible());
            assertEquals(2, match.mySnapshot().pendingAttack().size());
        });
    }
}
