package com.team10.tetris.audio;

import java.util.Objects;
import java.util.function.IntSupplier;
import javafx.scene.media.AudioClip;

/**
 * 블록이 실제로 고정될 때(착지 횟수가 늘 때) 짧은 효과음을 한 번 재생한다. FX 스레드에서 사용한다.
 * 소리 크기는 설정의 착지음 음량(0~100)에 {@value #BASE_GAIN}을 곱한 값이고 0이면 재생하지 않는다.
 */
public final class LandingSound {
    static final String RESOURCE = "/com/team10/tetris/audio/block-land.mp3";
    /** 음량 100%일 때의 재생 크기(원본 소리가 커서 65%로 낮춘다). */
    static final double BASE_GAIN = 0.65;
    private static AudioClip clip;
    private static boolean unavailable;
    private final Runnable play;
    private int previous = -1;

    /** 음량이 늘 100%인 재생기(테스트·설정이 없는 화면). */
    public LandingSound() { this(() -> 100); }

    /** @param volumePercent 착지음 음량(0~100)을 알려 주는 곳. 재생할 때마다 읽는다 */
    public LandingSound(IntSupplier volumePercent) {
        Objects.requireNonNull(volumePercent);
        this.play = () -> playClip(volumePercent.getAsInt());
    }

    private LandingSound(Runnable play) { this.play = Objects.requireNonNull(play); }

    /** 재생 동작을 바꿔 끼운 테스트용 재생기. */
    static LandingSound forTest(Runnable play) { return new LandingSound(play); }

    /** 음량(0~100)에 대한 재생 크기. 0 이하는 0(재생 안 함). */
    static double gainFor(int volumePercent) {
        return volumePercent <= 0 ? 0 : BASE_GAIN * Math.min(100, volumePercent) / 100.0;
    }

    public void observe(int count) {
        int before = previous;
        previous = count;
        if (before >= 0 && count > before) {
            for (int i = before; i < count; i++) play.run();
        }
    }

    private static void playClip(int volumePercent) {
        double gain = gainFor(volumePercent);
        if (unavailable || gain <= 0) return;
        try {
            if (clip == null) clip = new AudioClip(Objects.requireNonNull(
                    LandingSound.class.getResource(RESOURCE)).toExternalForm());
            clip.play(gain);
        } catch (RuntimeException failure) {
            unavailable = true;
            System.err.println("착지 효과음을 재생하지 못했습니다: " + failure);
        }
    }
}
