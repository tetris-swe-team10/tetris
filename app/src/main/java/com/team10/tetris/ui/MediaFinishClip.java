package com.team10.tetris.ui;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import javafx.animation.Timeline;
import javafx.animation.KeyFrame;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;
import javafx.scene.media.MediaView;
import javafx.util.Duration;

/**
 * 리소스 {@value #RESOURCE}의 영상(mp4: H.264 영상 + AAC 소리)을 소리와 함께 한 번 재생한다.
 * 파일이 없으면 재생기를 만들지 않고, 재생에 실패하거나 멈추면 영상 없이 바로 {@code onDone}을 불러 게임 흐름이 막히지 않는다.
 *
 * <p>같은 {@link MediaPlayer}를 앱이 켜져 있는 동안 계속 재사용한다. 판마다 새로 만들고 {@code dispose}하면
 * 두 번째 재생부터 중간에 멈추는 일이 있어서다. 재생 위치가 1.5초 넘게 움직이지 않으면 멈춘 것으로 보고 바로 결과 창으로 넘어간다.
 */
public final class MediaFinishClip implements FinishClip {
    public static final String RESOURCE = "/com/team10/tetris/clips/versus-finish.mp4";
    private static final Duration STALL_LIMIT = Duration.millis(1500);
    private static final Duration START_GRACE = Duration.seconds(4);

    private static final java.util.logging.Logger LOG = java.util.logging.Logger.getLogger(MediaFinishClip.class.getName());
    private static MediaPlayer sharedPlayer;
    private static Path sharedFile;
    private static MediaFinishClip activeClip;

    private final StackPane view = new StackPane();
    private final MediaView mediaView = new MediaView();
    private final Region progress = new Region();
    private MediaPlayer player;
    private Runnable onDone;
    private Timeline watchdog;
    private Duration lastTime = Duration.ZERO;
    private long lastProgressNanos;
    private long startedNanos;
    private boolean awaitingStart;

    private MediaFinishClip() {
        view.setStyle("-fx-background-color: black;");
        view.getChildren().add(mediaView);
        view.getStylesheets().add(java.util.Objects.requireNonNull(
                MediaFinishClip.class.getResource("/com/team10/tetris/game-screen.css")).toExternalForm());
        buildOverlay();
        mediaView.setPreserveRatio(true);
        mediaView.fitWidthProperty().bind(view.widthProperty());
        mediaView.fitHeightProperty().bind(view.heightProperty());
        view.setVisible(false);
    }

    /** Video skip action and progress bar. */
    private void buildOverlay() {
        javafx.scene.control.Button skipButton = new javafx.scene.control.Button("건너뛰기");
        skipButton.getStyleClass().add("v13-button");
        skipButton.setOnAction(event -> skip());
        StackPane.setAlignment(skipButton, javafx.geometry.Pos.TOP_RIGHT);
        StackPane.setMargin(skipButton, new javafx.geometry.Insets(12, 24, 0, 0));

        Region track = new Region();
        track.setStyle("-fx-background-color: rgba(242, 230, 208, 0.18); -fx-background-radius: 2;");
        track.setMaxHeight(4);
        track.setPrefHeight(4);
        track.maxWidthProperty().bind(view.widthProperty().subtract(80));
        StackPane.setAlignment(track, javafx.geometry.Pos.BOTTOM_CENTER);
        StackPane.setMargin(track, new javafx.geometry.Insets(0, 0, 26, 0));
        progress.setStyle("-fx-background-color: #e0b060; -fx-background-radius: 2;");
        progress.setMaxHeight(4);
        progress.setPrefHeight(4);
        progress.setMaxWidth(0);
        StackPane.setAlignment(progress, javafx.geometry.Pos.BOTTOM_LEFT);
        StackPane.setMargin(progress, new javafx.geometry.Insets(0, 0, 26, 40));
        view.getChildren().addAll(track, progress, skipButton);
        AppFonts.apply(view);
        GameView.applyV13Fonts(skipButton);
    }

    private void updateProgress() {
        if (player == null) return;
        Duration total = player.getTotalDuration();
        if (total == null || total.isUnknown() || total.toMillis() <= 0) return;
        double ratio = Math.max(0, Math.min(1, player.getCurrentTime().toMillis() / total.toMillis()));
        progress.setMaxWidth((view.getWidth() - 80) * ratio);
    }

    /** 영상 파일이 들어 있으면 재생기를, 없으면 null을 돌려준다. */
    public static FinishClip loadIfPresent() {
        return MediaFinishClip.class.getResource(RESOURCE) == null ? null : new MediaFinishClip();
    }

    @Override public Region view() { return view; }

    @Override public boolean playing() { return onDone != null; }

    @Override
    public void play(Runnable done) {
        if (onDone != null) return;
        MediaFinishClip previous = activeClip;
        onDone = done;
        activeClip = this;
        if (previous != null && previous != this) previous.skip();
        if (activeClip != this || onDone == null) return;
        try {
            player = sharedPlayer();
            mediaView.setMediaPlayer(player);
            MediaPlayer current = player;
            player.setOnEndOfMedia(() -> {
                // 재사용 플레이어의 이전 종료 알림은 새 seek/재생보다 늦게 도착할 수 있다.
                if (player == current && !awaitingStart && lastTime.greaterThan(Duration.ZERO)
                        && reachedEnd(current.getCurrentTime().add(Duration.millis(50)), current.getTotalDuration())) finish();
            });
            player.setOnError(() -> { log("재생 오류", current.getError()); finish(); });
            player.setOnHalted(() -> { log("재생 중단", current.getError()); finish(); });
            view.setVisible(true);
            awaitingStart = true;
            startWatching();
            Runnable start = () -> {
                if (onDone == null || player != current) return;
                current.setOnPaused(null);
                // 재사용 시 EOF 상태를 지우려면 PAUSED에서 seek한 뒤 다시 재생해야 한다.
                current.seek(Duration.ZERO);
                current.setOnPlaying(() -> {
                    if (onDone == null || player != current) return;
                    current.setOnPlaying(null);
                    awaitingStart = false;
                });
                current.play();
            };
            Runnable prepare = () -> {
                if (onDone == null || player != current) return;
                if (current.getStatus() == MediaPlayer.Status.READY || current.getStatus() == MediaPlayer.Status.PAUSED) start.run();
                else {
                    current.setOnPaused(start);
                    current.pause();
                }
            };
            if (current.getStatus() == MediaPlayer.Status.UNKNOWN) current.setOnReady(prepare);
            else prepare.run();
        } catch (IOException | RuntimeException failure) {
            log("재생기를 만들지 못함", failure);
            discardSharedPlayer();
            finish();
        }
    }

    @Override public void skip() { finish(); }

    /** 한 번 만든 재생기를 다시 쓴다. 상태가 나빠졌으면 새로 만든다. */
    private static MediaPlayer sharedPlayer() throws IOException {
        if (sharedPlayer != null) {
            var status = sharedPlayer.getStatus();
            if (status == MediaPlayer.Status.HALTED || status == MediaPlayer.Status.STALLED
                    || status == MediaPlayer.Status.DISPOSED || status == MediaPlayer.Status.UNKNOWN) {
                discardSharedPlayer();
            }
        }
        if (sharedPlayer == null) {
            if (sharedFile == null || !Files.exists(sharedFile)) {
                // JavaFX Media는 jar 안의 파일을 직접 읽지 못해 임시 파일로 한 번만 꺼낸다.
                sharedFile = Files.createTempFile("team10-finish-", ".mp4");
                sharedFile.toFile().deleteOnExit();
                try (InputStream in = MediaFinishClip.class.getResourceAsStream(RESOURCE)) {
                    Files.copy(in, sharedFile, StandardCopyOption.REPLACE_EXISTING);
                }
            }
            sharedPlayer = new MediaPlayer(new Media(sharedFile.toUri().toString()));
        }
        return sharedPlayer;
    }

    /** 영상 없이 넘어가는 까닭을 콘솔에 남긴다(조용히 넘어가면 원인을 찾을 수 없다). */
    private static void log(String reason, Throwable cause) {
        LOG.log(java.util.logging.Level.WARNING, "대전 종료 영상을 건너뜀: " + reason, cause);
    }

    private static void discardSharedPlayer() {
        if (sharedPlayer != null) {
            try { sharedPlayer.dispose(); } catch (RuntimeException ignored) { }
            sharedPlayer = null;
        }
    }

    private void startWatching() {
        startedNanos = System.nanoTime();
        lastProgressNanos = startedNanos;
        lastTime = Duration.ZERO;
        watchdog = new Timeline(new KeyFrame(Duration.millis(250), event -> checkProgress()));
        watchdog.setCycleCount(Timeline.INDEFINITE);
        watchdog.play();
    }

    private void checkProgress() {
        if (player == null) return;
        updateProgress();
        Duration total = player.getTotalDuration();
        Duration current = awaitingStart ? Duration.ZERO : player.getCurrentTime();
        boolean started = lastTime.greaterThan(Duration.ZERO);
        if (reachedEnd(current, total)) {
            if (started) { finish(); return; }
            // 재사용 플레이어가 seek 완료 전 직전 판의 마지막 위치를 잠깐 보고할 수 있다.
            current = Duration.ZERO;
        }
        long now = System.nanoTime();
        if (current.greaterThan(lastTime.add(Duration.millis(30)))) {
            lastTime = current;
            lastProgressNanos = now;
            return;
        }
        double sinceProgressMs = (now - lastProgressNanos) / 1_000_000.0;
        double sinceStartMs = (now - startedNanos) / 1_000_000.0;
        if (started ? sinceProgressMs > STALL_LIMIT.toMillis() : sinceStartMs > START_GRACE.toMillis()) {
            // 멈췄다. 이 재생기는 믿지 않고 다음 재생 때 새로 만든다.
            log(started ? "재생이 멈춤" : "4초 안에 시작하지 못함", player.getError());
            discardSharedPlayer();
            finish();
        }
    }

    /** 종료 알림이 누락돼도 마지막 프레임에서 멈춤 감지 시간을 기다리지 않는다. */
    static boolean reachedEnd(Duration current, Duration total) {
        return current != null && total != null && !total.isUnknown() && !total.isIndefinite()
                && total.greaterThan(Duration.ZERO) && current.greaterThan(Duration.ZERO)
                && current.greaterThanOrEqualTo(total);
    }

    private void finish() {
        Runnable done = onDone;
        if (done == null) return;
        onDone = null;
        if (activeClip == this) activeClip = null;
        if (watchdog != null) watchdog.stop();
        if (player != null) {
            player.setOnEndOfMedia(null);
            player.setOnError(null);
            player.setOnHalted(null);
            player.setOnReady(null);
            player.setOnStopped(null);
            player.setOnPlaying(null);
            player.setOnPaused(null);
            try { player.stop(); } catch (RuntimeException ignored) { }
            player = null;
        }
        mediaView.setMediaPlayer(null);
        progress.setMaxWidth(0);
        view.setVisible(false);
        done.run();
    }
}
