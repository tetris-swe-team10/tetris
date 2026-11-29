package com.team10.tetris.ui;

import java.net.URL;

import javafx.scene.media.AudioClip;

/**
 * 공격 효과음(짧은 "슝"). 공격을 보내거나 받는 순간 한 번 재생한다. 소리 크기는 설정의 공격음 음량(0~100)이고 0이면 재생하지 않는다.
 * 줄 수가 많을수록 낮고 묵직하게, 소리는 공격이 가는 쪽(오른쪽/왼쪽 스피커)으로 치우친다. 재생에 실패해도 게임은 계속된다.
 */
public final class AttackSound {
    static final String RESOURCE = "/com/team10/tetris/audio/attack.wav";
    private static AudioClip clip;
    private static boolean failed;

    private AttackSound() { }

    /** 재생 속도: 1~2줄 보통, 3줄 조금 낮게, 4줄 이상 가장 낮게. */
    static double rateFor(int lines) {
        return lines >= 4 ? 0.7 : lines == 3 ? 0.85 : 1.0;
    }

    public static void play(int volumePercent, int lines, boolean towardRight) {
        if (volumePercent <= 0 || failed) return;
        try {
            if (clip == null) {
                URL url = AttackSound.class.getResource(RESOURCE);
                if (url == null) throw new IllegalStateException("Missing " + RESOURCE);
                clip = new AudioClip(url.toExternalForm());
            }
            clip.play(Math.min(1.0, volumePercent / 100.0), 0, rateFor(lines), towardRight ? 0.7 : -0.7, 1);
        } catch (RuntimeException failure) {
            failed = true;
            System.err.println("공격 효과음을 재생하지 못했습니다: " + failure);
        }
    }
}
