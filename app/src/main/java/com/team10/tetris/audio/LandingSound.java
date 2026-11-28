package com.team10.tetris.audio;

import java.util.Objects;
import javafx.scene.media.AudioClip;

/** 착지 횟수가 증가할 때만 짧은 효과음을 재생한다. FX 스레드에서 사용한다. */
public final class LandingSound {
    static final String RESOURCE = "/com/team10/tetris/audio/block-land.mp3";
    private static AudioClip clip;
    private static boolean unavailable;
    private final Runnable play;
    private int previous = -1;

    public LandingSound() { this(LandingSound::playClip); }
    LandingSound(Runnable play) { this.play = Objects.requireNonNull(play); }

    public void observe(int count) {
        int before = previous;
        previous = count;
        if (before >= 0 && count > before) {
            for (int i = before; i < count; i++) play.run();
        }
    }

    private static void playClip() {
        if (unavailable) return;
        try {
            if (clip == null) clip = new AudioClip(Objects.requireNonNull(
                    LandingSound.class.getResource(RESOURCE)).toExternalForm());
            clip.play(0.65);
        } catch (RuntimeException failure) {
            unavailable = true;
            System.err.println("착지 효과음을 재생하지 못했습니다: " + failure);
        }
    }
}
