package com.team10.tetris.ui;

import java.util.Objects;
import java.util.function.IntSupplier;
import com.team10.tetris.audio.CharacterVoice;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;

/** 게임 루프 시간으로만 움직여 일시정지·화면 이탈 시 함께 멈춘다. */
public final class CharacterCutIn extends ImageView {
    static final int SLIDE_MS = 350;
    private static final String DEFAULT_IMAGE = "/com/team10/tetris/images/levi.png";
    private static final double SIZE = 320, LEFT = 16, TOP = 320;
    private static final double PORTRAIT_SIZE = 194, PORTRAIT_X = 426, PORTRAIT_Y = 650, PORTRAIT_WIDTH = 640;
    private int elapsed;
    private int previousCleared = -1;
    private CharacterVoice voice;
    private MediaPlayer player;
    private IntSupplier volume = () -> 100;
    private boolean playbackPaused;
    /** 세로 화면에서는 오른쪽에서 나오고 그림을 좌우로 뒤집어 안쪽(왼쪽)을 보게 한다. */
    private boolean portrait;

    CharacterCutIn() {
        this(DEFAULT_IMAGE);
    }
    public CharacterCutIn(String resource) {
        useImage(resource);
        setId("four-line-character");
        setFitWidth(SIZE);
        setFitHeight(SIZE);
        setPreserveRatio(true);
        setManaged(false);
        setMouseTransparent(true);
        setAccessibleText("4줄 이상 삭제 축하 캐릭터");
        relocate(LEFT, TOP);
        setVisible(false);
    }

    public void useImage(String resource) {
        stopVoice();
        setVisible(false);
        String path = resource == null ? DEFAULT_IMAGE : resource;
        voice = CharacterVoice.forImage(path);
        setImage(new Image(Objects.requireNonNull(CharacterCutIn.class.getResource(path)).toExternalForm(),
                SIZE, SIZE, true, true));
    }

    void play() {
        if (getImage() == null) return;
        stopVoice();
        elapsed = 0;
        setTranslateX(offscreen());
        setVisible(true);
        int percent = Math.clamp(volume.getAsInt(), 0, 100);
        if (voice != null && percent > 0) {
            try {
                MediaPlayer created = new MediaPlayer(new Media(Objects.requireNonNull(
                        CharacterCutIn.class.getResource(voice.resource())).toExternalForm()));
                player = created;
                created.setVolume(percent / 100.0);
                created.setOnError(() -> { if (player == created) voiceFailed(); });
                created.setOnEndOfMedia(() -> { if (player == created) stopVoice(); });
                created.setOnReady(() -> { if (player == created && !playbackPaused) created.play(); });
            } catch (RuntimeException failure) {
                System.err.println("캐릭터 대사를 재생하지 못했습니다: " + failure);
                stopVoice();
            }
        }
    }

    public void setVolumeSupplier(IntSupplier volume) { this.volume = Objects.requireNonNull(volume); }

    /** 내 누적 삭제 수만 관찰한다. 재그리기나 따로 지운 2+2줄은 재생하지 않는다. */
    public void observeCleared(int total) {
        int before = previousCleared;
        previousCleared = total;
        if (before >= 0 && total - before >= 4) play();
    }

    /** 대전에서는 내 보드 왼쪽의 여백, 세로 다인 화면에서는 보드 아래에 둔다. */
    public void layoutForBattle(boolean portraitLayout) {
        portrait = false;
        setScaleX(1);
        setFitWidth(portraitLayout ? 140 : 100);
        setFitHeight(getFitWidth());
        relocate(12, portraitLayout ? 744 : 430);
        if (isVisible()) advance(0);
    }

    public void dismiss() { setVisible(false); stopVoice(); }

    int holdDurationMs() { return voice == null ? 2000 : voice.durationMs() + 1000; }

    void setPlaybackPaused(boolean paused) {
        if (playbackPaused == paused) return;
        playbackPaused = paused;
        if (player != null) {
            if (paused) player.pause();
            else {
                player.setVolume(Math.clamp(volume.getAsInt(), 0, 100) / 100.0);
                player.play();
            }
        }
    }

    void stopVoice() {
        if (player == null) return;
        MediaPlayer old = player;
        player = null;
        old.dispose();
    }

    private void voiceFailed() {
        if (player != null) System.err.println("캐릭터 대사를 재생하지 못했습니다: " + player.getError());
        stopVoice();
    }

    public void advance(int ms) {
        if (!isVisible()) return;
        int holdMs = holdDurationMs();
        elapsed = Math.min(2 * SLIDE_MS + holdMs, elapsed + Math.max(0, ms));
        double hidden;
        if (elapsed < SLIDE_MS) hidden = 1 - ease((double) elapsed / SLIDE_MS);
        else if (elapsed < SLIDE_MS + holdMs) hidden = 0;
        else hidden = ease((double) (elapsed - SLIDE_MS - holdMs) / SLIDE_MS);
        setTranslateX(offscreen() * hidden);
        if (elapsed == 2 * SLIDE_MS + holdMs) {
            setVisible(false);
            stopVoice();
        }
    }

    void layoutFor(boolean portrait) {
        this.portrait = portrait;
        setFitWidth(portrait ? PORTRAIT_SIZE : SIZE);
        setFitHeight(portrait ? PORTRAIT_SIZE : SIZE);
        setScaleX(portrait ? -1 : 1);
        relocate(portrait ? PORTRAIT_X : LEFT, portrait ? PORTRAIT_Y : TOP);
        if (isVisible()) advance(0);
    }

    /** 화면 밖에 숨었을 때의 가로 이동량: 가로 화면은 왼쪽으로, 세로 화면은 오른쪽으로 나간다. */
    private double offscreen() {
        return portrait ? PORTRAIT_WIDTH - getLayoutX() : -(getFitWidth() + getLayoutX());
    }

    private static double ease(double t) { return t * t * (3 - 2 * t); }
}
