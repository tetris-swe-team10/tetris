package com.team10.tetris.ui;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import javafx.animation.PauseTransition;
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
    /** 영상 길이를 알기 전에 쓰는 최대 재생 시간. 길이를 알면 길이 + 1초를 쓴다. */
    static final Duration MAX_DURATION = Duration.seconds(12);
    private static final Duration STALL_LIMIT = Duration.millis(1500);
    private static final Duration START_GRACE = Duration.seconds(4);

    private static final java.util.logging.Logger LOG = java.util.logging.Logger.getLogger(MediaFinishClip.class.getName());
    private static MediaPlayer sharedPlayer;
    private static Path sharedFile;

    private final StackPane view = new StackPane();
    private final MediaView mediaView = new MediaView();
    private final Region progress = new Region();
    private MediaPlayer player;
    private Runnable onDone;
    private PauseTransition timeout;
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

    /** V13 6-1: 오른쪽 위 건너뛰기 안내(Enter·Esc·Space)와 아래 재생 진행 막대. */
    private void buildOverlay() {
        javafx.scene.layout.HBox hint = new javafx.scene.layout.HBox(6);
        hint.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        hint.setMaxSize(javafx.scene.layout.Region.USE_PREF_SIZE, javafx.scene.layout.Region.USE_PREF_SIZE);
        hint.setPadding(new javafx.geometry.Insets(8, 12, 8, 12));
        hint.setStyle("-fx-background-color: rgba(8, 5, 4, 0.7); -fx-background-radius: 4;");
        for (String key : new String[] {"Enter", "Esc", "Space"}) {
            javafx.scene.control.Label cap = new javafx.scene.control.Label(key);
            cap.getStyleClass().add("v13-key");
            cap.setAlignment(javafx.geometry.Pos.CENTER);
            cap.setMinSize(key.length() * 8 + 16, 28);
            hint.getChildren().add(cap);
        }
        javafx.scene.control.Label text = new javafx.scene.control.Label("건너뛰기");
        text.getStyleClass().add("v13-body");
        hint.getChildren().add(text);
        StackPane.setAlignment(hint, javafx.geometry.Pos.TOP_RIGHT);
        StackPane.setMargin(hint, new javafx.geometry.Insets(12, 24, 0, 0));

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
        view.getChildren().addAll(track, progress, hint);
        AppFonts.apply(view);
        GameView.applyV13Fonts(hint);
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
        onDone = done;
        try {
            player = sharedPlayer();
            mediaView.setMediaPlayer(player);
            player.setOnEndOfMedia(this::finish);
            MediaPlayer current = player;
            player.setOnError(() -> { log("재생 오류", current.getError()); finish(); });
            player.setOnHalted(() -> { log("재생 중단", current.getError()); finish(); });
            view.setVisible(true);
            awaitingStart = true;
            startWatching();
            Runnable start = () -> {
                if (onDone == null || player != current) return;
                current.setOnStopped(null);
                awaitingStart = false;
                current.play();
            };
            Runnable prepare = () -> {
                if (onDone == null || player != current) return;
                if (current.getStatus() == MediaPlayer.Status.READY || current.getStatus() == MediaPlayer.Status.STOPPED) start.run();
                else {
                    // stop은 비동기라 완료 전에 play하면 이전 종료 위치가 남을 수 있다.
                    current.setOnStopped(start);
                    current.stop();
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
        timeout = new PauseTransition(MAX_DURATION);
        timeout.setOnFinished(event -> finish());
        timeout.play();
        watchdog = new Timeline(new KeyFrame(Duration.millis(250), event -> checkProgress()));
        watchdog.setCycleCount(Timeline.INDEFINITE);
        watchdog.play();
    }

    private void checkProgress() {
        if (player == null) return;
        updateProgress();
        Duration total = player.getTotalDuration();
        Duration current = awaitingStart ? Duration.ZERO : player.getCurrentTime();
        if (reachedEnd(current, total)) { finish(); return; }
        if (total != null && !total.isUnknown() && total.greaterThan(Duration.ZERO) && total.add(Duration.seconds(1)).lessThan(MAX_DURATION)
                && !timeout.getDuration().equals(total.add(Duration.seconds(1)))) {
            timeout.stop();
            timeout.setDuration(total.add(Duration.seconds(1)));
            timeout.playFrom(Duration.millis((System.nanoTime() - startedNanos) / 1_000_000.0));
        }
        long now = System.nanoTime();
        if (current.greaterThan(lastTime.add(Duration.millis(30)))) {
            lastTime = current;
            lastProgressNanos = now;
            return;
        }
        double sinceProgressMs = (now - lastProgressNanos) / 1_000_000.0;
        double sinceStartMs = (now - startedNanos) / 1_000_000.0;
        boolean started = lastTime.greaterThan(Duration.ZERO);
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
                && current.greaterThanOrEqualTo(total.subtract(Duration.millis(50)));
    }

    private void finish() {
        Runnable done = onDone;
        if (done == null) return;
        onDone = null;
        if (timeout != null) timeout.stop();
        if (watchdog != null) watchdog.stop();
        if (player != null) {
            player.setOnEndOfMedia(null);
            player.setOnError(null);
            player.setOnHalted(null);
            player.setOnReady(null);
            player.setOnStopped(null);
            try { player.stop(); } catch (RuntimeException ignored) { }
            player = null;
        }
        mediaView.setMediaPlayer(null);
        progress.setMaxWidth(0);
        view.setVisible(false);
        done.run();
    }
}
