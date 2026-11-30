package com.team10.tetris.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.StackPane;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;
import javafx.scene.media.MediaView;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.util.Duration;

/** 앱 시작 시 한 번 재생하고 재생 실패나 건너뛰기에도 메뉴로 넘긴다. */
public final class StartupIntro extends StackPane {
    private static final System.Logger LOGGER = System.getLogger(StartupIntro.class.getName());
    private static final String RESOURCE = "/com/team10/tetris/video/startup-intro.mp4";
    /** 0.5초마다 재생 위치를 본다. 이 횟수 동안 위치가 그대로면 멈춘 것으로 보고 메뉴로 넘긴다(2초). */
    private static final int STALL_TICKS = 4;
    /** 재생이 시작되지 않은 채로 이만큼(4초) 지나면 실패로 본다. */
    private static final int START_TICKS = 8;

    private final Media media;
    private final MediaPlayer player;
    private final MediaView video;
    private final PauseTransition timeout = new PauseTransition(Duration.seconds(10));
    private final PauseTransition blackout = new PauseTransition(Duration.seconds(2));
    private final Runnable onFinished;
    private final StallDetector stall = new StallDetector(STALL_TICKS, START_TICKS);
    private final Timeline watchdog = new Timeline(new KeyFrame(Duration.millis(500), event -> checkProgress()));
    private boolean closed;
    private double lastPosition = -1;

    public StartupIntro(Runnable onFinished) throws IOException {
        this.onFinished = onFinished;
        media = new Media(extractResource().toUri().toString());
        player = new MediaPlayer(media);
        video = new MediaView(player);
        video.setPreserveRatio(true);
        video.fitWidthProperty().bind(widthProperty());
        video.fitHeightProperty().bind(heightProperty());
        setStyle("-fx-background-color: black;");

        Button skip = new Button("건너뛰기 · ESC");
        skip.setOnAction(event -> finish());
        setAlignment(skip, Pos.BOTTOM_RIGHT);
        setMargin(skip, new Insets(16));
        getChildren().addAll(video, skip);
        setFocusTraversable(true);
        setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                event.consume();
                finish();
            }
        });
        timeout.setOnFinished(event -> playbackFailed("재생 제한 시간 초과", null));
        blackout.setOnFinished(event -> finish());
        player.setOnReady(this::fitTimeoutToVideo);
        player.setOnEndOfMedia(this::holdBlack);
        player.setOnError(() -> playbackFailed("플레이어 오류", player.getError()));
        player.setOnHalted(() -> playbackFailed("재생 중단", player.getError()));
        media.setOnError(() -> playbackFailed("미디어 오류", media.getError()));
    }

    public void play() {
        if (closed) return;
        requestFocus();
        var error = player.getError() != null ? player.getError() : media.getError();
        if (error != null) {
            playbackFailed("재생 준비 실패", error);
            return;
        }
        timeout.playFromStart();
        player.play();
        watchdog.setCycleCount(Animation.INDEFINITE);
        watchdog.play();
    }

    /** 영상 길이를 알게 되면 제한 시간을 길이 + 3초(최소 10초)로 맞춘다. */
    private void fitTimeoutToVideo() {
        if (closed) return;
        double seconds = media.getDuration().toSeconds();
        if (Double.isNaN(seconds) || Double.isInfinite(seconds) || seconds <= 0) return;
        timeout.stop();
        timeout.setDuration(Duration.seconds(Math.max(10, seconds + 3)));
        timeout.playFromStart();
    }

    /** 영상이 중간에 멈추면(디코더 정지 등) 화면이 굳은 채로 남지 않게 건너뛴다. */
    private void checkProgress() {
        if (closed) return;
        var status = player.getStatus();
        double current = player.getCurrentTime().toMillis();
        // 마지막 프레임에서 끝 이벤트(onEndOfMedia)가 안 오는 경우가 있다(PLAYING, 6042ms로 멈춘 실측). 끝에 닿았으면 끝으로 처리한다.
        double total = media.getDuration().toMillis();
        boolean ended = endReached(current, total, lastPosition);
        lastPosition = current;
        if (ended) {
            holdBlack();
            return;
        }
        boolean running = status == MediaPlayer.Status.PLAYING || status == MediaPlayer.Status.STALLED;
        if (stall.tick(current, running)) {
            playbackFailed("재생 위치가 멈춤(" + status + ", " + (long) player.getCurrentTime().toMillis() + "ms)", null);
        }
    }

    public void close() {
        if (closed) return;
        closed = true;
        blackout.stop();
        watchdog.stop();
        releaseVideo();
    }

    private void holdBlack() {
        if (closed) return;
        watchdog.stop();
        getChildren().clear();
        releaseVideo();
        requestFocus();
        blackout.playFromStart();
    }

    private void releaseVideo() {
        timeout.stop();
        if (video.getMediaPlayer() != null) {
            video.setMediaPlayer(null);
            player.dispose();
        }
    }

    private void playbackFailed(String reason, Throwable error) {
        if (closed) return;
        LOGGER.log(System.Logger.Level.WARNING, "시작 인트로 재생 실패: " + reason, error);
        finish();
    }

    private void finish() {
        if (closed) return;
        close();
        onFinished.run();
    }

    /**
     * 영상이 끝났는지. 위치가 영상 길이에 닿았거나, 마지막 150ms 안에서 위치가 멈춰 있으면(끝 이벤트 누락) 끝으로 본다.
     * 마지막 150ms 안이라도 위치가 계속 움직이면 정상 재생 중이므로 자르지 않는다.
     */
    static boolean endReached(double currentMs, double totalMs, double previousMs) {
        if (!(totalMs > 0) || Double.isInfinite(totalMs)) return false;
        if (currentMs >= totalMs) return true;
        return currentMs >= totalMs - 150 && currentMs == previousMs;
    }

    /** 재생 위치가 오래 그대로인지 센다. 재생 중이 아니면 센 횟수를 지우되, 시작 전 대기는 따로 센다. */
    static final class StallDetector {
        private final int stallLimit, startLimit;
        private double last = -1;
        private int still, waiting;
        private boolean everRan;

        StallDetector(int stallLimit, int startLimit) {
            this.stallLimit = stallLimit;
            this.startLimit = startLimit;
        }

        /** 한 번 확인한다. 멈춘 것으로 판단되면 true. */
        boolean tick(double currentMs, boolean running) {
            if (!running) {
                still = 0;
                return !everRan && ++waiting >= startLimit;
            }
            if (currentMs > 0) everRan = true;
            if (currentMs != last) {
                last = currentMs;
                still = 0;
                return false;
            }
            return ++still >= stallLimit;
        }
    }

    private static Path extractResource() throws IOException {
        try (var input = StartupIntro.class.getResourceAsStream(RESOURCE)) {
            if (input == null) throw new IOException("인트로 리소스가 없습니다: " + RESOURCE);
            Path file = Files.createTempFile("team10-intro-", ".mp4");
            file.toFile().deleteOnExit();
            Files.copy(input, file, StandardCopyOption.REPLACE_EXISTING);
            return file;
        }
    }
}
