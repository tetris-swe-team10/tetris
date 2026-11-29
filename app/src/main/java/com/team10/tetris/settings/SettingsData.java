package com.team10.tetris.settings;

import com.team10.tetris.input.GameKeyBindings;
import java.util.Objects;

/** 파일과 공유 상태 사이에 전달하는 검증된 설정 값. */
public record SettingsData(boolean colorBlindMode, DropSpeed dropSpeed, DisplayMode displayMode,
        boolean demoMode, int demoItemLines, GameKeyBindings keyBindings, boolean screenShake,
        int bgmVolume, int effectVolume, int attackVolume) {
    public static final int DEFAULT_BGM_VOLUME = 25, DEFAULT_EFFECT_VOLUME = 100, DEFAULT_ATTACK_VOLUME = 100;

    /** 음량 값이 없는 호출(테스트·옛 코드)용: 음량은 기본값. */
    public SettingsData(boolean colorBlindMode, DropSpeed dropSpeed, DisplayMode displayMode,
            boolean demoMode, int demoItemLines, GameKeyBindings keyBindings, boolean screenShake) {
        this(colorBlindMode, dropSpeed, displayMode, demoMode, demoItemLines, keyBindings, screenShake,
                DEFAULT_BGM_VOLUME, DEFAULT_EFFECT_VOLUME, DEFAULT_ATTACK_VOLUME);
    }
    public SettingsData {
        Objects.requireNonNull(dropSpeed); Objects.requireNonNull(displayMode); Objects.requireNonNull(keyBindings);
        if (demoItemLines < 1 || demoItemLines > 100) throw new IllegalArgumentException("Expected 1..100 lines");
        for (int volume : new int[] {bgmVolume, effectVolume, attackVolume})
            if (volume < 0 || volume > 100) throw new IllegalArgumentException("Expected volume 0..100");
    }
    public static SettingsData defaults() {
        return new SettingsData(false, DropSpeed.NORMAL, DisplayMode.WINDOWED, false, 1, GameKeyBindings.defaults(), true,
                DEFAULT_BGM_VOLUME, DEFAULT_EFFECT_VOLUME, DEFAULT_ATTACK_VOLUME);
    }
}
