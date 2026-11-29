package com.team10.tetris.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import javafx.animation.PauseTransition;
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

    private final Media media;
    private final MediaPlayer player;
    private final MediaView video;
    private final PauseTransition timeout = new PauseTransition(Duration.seconds(10));
    private final PauseTransition blackout = new PauseTransition(Duration.seconds(2));
    private final Runnable onFinished;
    private boolean closed;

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
    }

    public void close() {
        if (closed) return;
        closed = true;
        blackout.stop();
        releaseVideo();
    }

    private void holdBlack() {
        if (closed) return;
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
