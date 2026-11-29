package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import com.team10.tetris.game.Board;
import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.GameConfig;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.GameMode;
import com.team10.tetris.game.Tetromino;
import com.team10.tetris.game.TetrominoType;
import com.team10.tetris.game.versus.LocalVersusMatch;
import com.team10.tetris.game.versus.PlayerSide;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusRule;
import com.team10.tetris.input.GameKeyBindings;
import com.team10.tetris.input.VersusKeyBindings;
import com.team10.tetris.net.LinkedFakeChannels;
import com.team10.tetris.net.P2pRole;
import com.team10.tetris.p2p.P2pGameView;
import com.team10.tetris.p2p.P2pMatch;

import javafx.application.Platform;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.Pane;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 공격 연출: 날아가는 빛과 부딪힘, 공격 한 번에 연출 한 번, 효과음 자원. */
@Tag("ui")
class AttackFxUiTest {
    private interface Body { void run() throws Exception; }

    private static void onFx(Body body) throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException ready) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try { body.run(); } catch (Throwable t) { failure.set(t); } finally { done.countDown(); }
        });
        assertTrue(done.await(60, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private static AttackFx fxIn(Node root) {
        return (AttackFx) root.lookupAll("*").stream().filter(n -> n instanceof AttackFx).findFirst().orElseThrow();
    }

    /** 오른쪽 한 칸만 비운 아래 4줄에 세로 I를 떨어뜨려 4줄을 지운다(공격이 생긴다). */
    private static void clearFour(GameEngine engine) {
        for (int row = 16; row < Board.HEIGHT; row++)
            for (int col = 1; col < Board.WIDTH; col++) engine.getBoard().setCell(row, col, 1);
        engine.setCurrentBlock(new Tetromino(TetrominoType.I, 12, 0));
        engine.rotateClockwise();
        engine.hardDrop();
        engine.advanceClear(GameEngine.LINE_CLEAR_DURATION_MS);
    }

    @Test
    void firingFliesToTheOtherBoardThenImpactsAndCleansUp() throws Exception {
        onFx(() -> {
            AttackFx fx = new AttackFx();
            Scene scene = new Scene(new Pane(fx), 960, 640);
            scene.getRoot().applyCss();
            fx.fire(new Rectangle2D(126, 90, 200, 400), new Rectangle2D(626, 90, 200, 400), 4);
            assertEquals(1, fx.running());
            assertEquals(2, fx.getChildren().size(), "날아가는 빛과 꼬리");
            assertTrue(fx.isMouseTransparent(), "마우스를 막지 않는다");
        });
        // 비행 0.3초 + 부딪힘 약 1.1초가 끝나면 모두 치워진다.
        AtomicReference<AttackFx> kept = new AtomicReference<>();
        onFx(() -> {
            AttackFx fx = new AttackFx();
            new Scene(new Pane(fx), 960, 640);
            fx.fire(new Rectangle2D(126, 90, 200, 400), new Rectangle2D(626, 90, 200, 400), 2);
            kept.set(fx);
        });
        long deadline = System.currentTimeMillis() + 4_000;
        while (System.currentTimeMillis() < deadline && kept.get().running() > 0) Thread.sleep(100);
        assertEquals(0, kept.get().running(), "연출이 끝나면 running이 0");
        assertTrue(kept.get().getChildren().isEmpty(), "붙인 노드를 모두 치운다");
    }

    @Test
    void localVersusShowsOneEffectPerAttackAndNotForQueuedLinesLater() throws Exception {
        onFx(() -> {
            var cfg = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
            var gc = new GameConfig(GameMode.NORMAL, Difficulty.NORMAL);
            GameEngine first = new GameEngine(gc), second = new GameEngine(gc);
            var match = new LocalVersusMatch(cfg, first, second);
            var view = new LocalVersusView(match, new CanvasBoardRenderer(), () -> { }, () -> { }, VersusKeyBindings.defaults());
            view.setFinishClip(null);
            view.setAttackVolume(() -> 0);
            new Scene(view, 960, 640);
            view.applyCss();
            view.layout();
            AttackFx fx = fxIn(view);
            view.redraw();
            assertEquals(0, fx.running(), "공격이 없으면 연출도 없다");
            assertEquals(0, match.attackSeq(PlayerSide.PLAYER1));

            clearFour(first);
            assertEquals(1, match.attackSeq(PlayerSide.PLAYER1), "공격 한 번이 횟수 1");
            assertEquals(0, match.attackSeq(PlayerSide.PLAYER2));
            assertTrue(match.attackLines(PlayerSide.PLAYER1) > 0);
            for (int i = 0; i < 5; i++) view.redraw();
            assertEquals(1, fx.running(), "여러 번 다시 그려도 연출은 한 번");

            match.advance(2_000); // 받는 쪽이 대기 공격을 보드에 끼워 넣는 시간
            for (int i = 0; i < 5; i++) view.redraw();
            assertEquals(1, match.attackSeq(PlayerSide.PLAYER1));
            assertEquals(1, fx.running(), "대기 공격이 끼워 들어가도 새 연출은 없다");
        });
    }

    @Test
    void p2pShowsOneEffectForSentAndOneForReceivedAttack() throws Exception {
        onFx(() -> {
            LinkedFakeChannels link = new LinkedFakeChannels();
            VersusConfig config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
            GameEngine mine = P2pMatch.engineFor(config), theirs = P2pMatch.engineFor(config);
            P2pMatch server = new P2pMatch(link.server(), P2pRole.SERVER, config, mine);
            server.install();
            P2pMatch client = new P2pMatch(link.client(), P2pRole.CLIENT, config, theirs);
            client.install();
            P2pGameView view = new P2pGameView(server, new CanvasBoardRenderer(), GameKeyBindings.defaults(), () -> { }, () -> { });
            view.setAttackVolume(() -> 0);
            new Scene(view, 960, 640);
            view.applyCss();
            view.layout();
            AttackFx fx = fxIn(view);
            view.redraw();
            assertEquals(0, fx.running());

            clearFour(mine);
            assertEquals(1, server.sentAttackSeq());
            assertEquals(1, client.receivedAttackSeq(), "상대가 받은 횟수");
            for (int i = 0; i < 4; i++) view.redraw();
            assertEquals(1, fx.running(), "내가 보낸 공격 한 번에 연출 한 번");

            clearFour(theirs);
            assertEquals(1, server.receivedAttackSeq());
            for (int i = 0; i < 4; i++) view.redraw();
            assertEquals(2, fx.running(), "받은 공격에도 연출 한 번(보낸 것과 따로)");
            assertEquals(1, server.sentAttackSeq());

            // 대기 줄이 가득 차 있으면(상한 10줄) 받은 공격은 하나도 들어가지 못하니 연출도 없다.
            var full = new java.util.ArrayList<java.util.List<Boolean>>();
            for (int i = 0; i < 10; i++) full.add(java.util.Collections.nCopies(Board.WIDTH, true));
            mine.receiveAttack(new com.team10.tetris.game.versus.AttackLines(full));
            int seqBefore = server.receivedAttackSeq();
            clearFour(theirs);
            assertEquals(seqBefore, server.receivedAttackSeq(), "가득 찼으면 받은 공격 횟수가 늘지 않는다");
        });
    }

    @Test
    void capturesTheFlightAndTheImpact() throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException ready) { }
        Platform.runLater(() -> {
            try {
                var gc = new GameConfig(GameMode.NORMAL, Difficulty.NORMAL);
                GameEngine first = new GameEngine(gc);
                var match = new LocalVersusMatch(VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL), first, new GameEngine(gc));
                var view = new LocalVersusView(match, new CanvasBoardRenderer(), () -> { }, () -> { }, VersusKeyBindings.defaults());
                view.setFinishClip(null);
                view.setAttackVolume(() -> 0);
                Scene scene = new Scene(view, 960, 640);
                view.applyCss();
                view.layout();
                view.redraw();
                clearFour(first);
                view.redraw();
                var flight = new javafx.animation.PauseTransition(javafx.util.Duration.millis(230));
                flight.setOnFinished(e -> {
                    try {
                        capture(scene, "flight");
                        var impact = new javafx.animation.PauseTransition(javafx.util.Duration.millis(200));
                        impact.setOnFinished(e2 -> {
                            try { capture(scene, "impact"); } catch (Throwable t) { failure.set(t); } finally { done.countDown(); }
                        });
                        impact.play();
                    } catch (Throwable t) { failure.set(t); done.countDown(); }
                });
                flight.play();
            } catch (Throwable t) { failure.set(t); done.countDown(); }
        });
        assertTrue(done.await(30, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private static void capture(Scene scene, String name) throws Exception {
        var image = scene.snapshot(null);
        var png = new java.awt.image.BufferedImage((int) image.getWidth(), (int) image.getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < png.getHeight(); y++)
            for (int x = 0; x < png.getWidth(); x++) png.setRGB(x, y, image.getPixelReader().getArgb(x, y));
        java.nio.file.Path out = java.nio.file.Path.of("build/ui-smoke/attack-" + name + ".png");
        java.nio.file.Files.createDirectories(out.getParent());
        javax.imageio.ImageIO.write(png, "png", out.toFile());
    }

    @Test
    void attackSoundResourceIsAShortValidWavAndRateGetsLowerForBiggerAttacks() throws Exception {
        try (var stream = javax.sound.sampled.AudioSystem.getAudioInputStream(
                new java.io.BufferedInputStream(AttackSound.class.getResourceAsStream(AttackSound.RESOURCE)))) {
            double seconds = stream.getFrameLength() / stream.getFormat().getFrameRate();
            assertTrue(seconds > 0.1 && seconds < 1.0, "짧은 효과음: " + seconds);
        }
        assertEquals(1.0, AttackSound.rateFor(2));
        assertTrue(AttackSound.rateFor(3) < AttackSound.rateFor(2));
        assertTrue(AttackSound.rateFor(4) < AttackSound.rateFor(3));
        AttackSound.play(0, 4, true); // 음량 0이면 아무 일도 하지 않는다
    }
}
