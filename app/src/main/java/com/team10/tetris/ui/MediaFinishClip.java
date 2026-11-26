package com.team10.tetris.ui;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import javafx.animation.PauseTransition;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;
import javafx.scene.media.MediaView;
import javafx.util.Duration;

/**
 * 리소스 {@value #RESOURCE}의 영상(mp4: H.264 영상 + AAC 소리)을 소리와 함께 한 번 재생한다.
 * 파일이 없으면 재생기를 만들지 않고, 재생에 실패하면 영상 없이 바로 {@code onDone}을 불러 게임 흐름이 막히지 않는다.
 */
public final class MediaFinishClip implements FinishClip {
    public static final String RESOURCE = "/com/team10/tetris/clips/versus-finish.mp4";
    /** 영상이 멈추거나 끝 신호가 오지 않을 때를 위한 최대 재생 시간. */
    static final Duration MAX_DURATION = Duration.seconds(12);

    private final StackPane view = new StackPane();
    private final MediaView mediaView = new MediaView();
    private MediaPlayer player;
    private Runnable onDone;
    private PauseTransition timeout;

    private MediaFinishClip() {
        view.setStyle("-fx-background-color: black;");
        view.getChildren().add(mediaView);
        mediaView.setPreserveRatio(true);
        mediaView.fitWidthProperty().bind(view.widthProperty());
        mediaView.fitHeightProperty().bind(view.heightProperty());
        view.setVisible(false);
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
            // JavaFX Media는 jar 안의 파일을 직접 읽지 못해 임시 파일로 꺼내서 재생한다.
            Path file = Files.createTempFile("team10-finish-", ".mp4");
            file.toFile().deleteOnExit();
            try (InputStream in = MediaFinishClip.class.getResourceAsStream(RESOURCE)) {
                Files.copy(in, file, StandardCopyOption.REPLACE_EXISTING);
            }
            player = new MediaPlayer(new Media(file.toUri().toString()));
            mediaView.setMediaPlayer(player);
            player.setOnEndOfMedia(this::finish);
            player.setOnError(this::finish);
            player.setAutoPlay(true);
            view.setVisible(true);
            timeout = new PauseTransition(MAX_DURATION);
            timeout.setOnFinished(event -> finish());
            timeout.play();
        } catch (IOException | RuntimeException failure) {
            finish();
        }
    }

    @Override public void skip() { finish(); }

    private void finish() {
        Runnable done = onDone;
        if (done == null) return;
        onDone = null;
        if (timeout != null) timeout.stop();
        if (player != null) {
            player.stop();
            player.dispose();
            player = null;
        }
        mediaView.setMediaPlayer(null);
        view.setVisible(false);
        done.run();
    }
}
