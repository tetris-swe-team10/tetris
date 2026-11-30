package com.team10.tetris.settings;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 음량 설정(배경음·착지음·공격음)의 기본값·저장·불러오기·검증. */
class VolumeSettingsTest {
    @TempDir Path temp;

    private Path file() { return temp.resolve("settings.properties"); }
    private GameSettings open() { return new GameSettings(new SettingsManager(file())); }

    @Test
    void defaultsKeepTodaysBackgroundMusicLevel() {
        GameSettings settings = open();
        assertEquals(25, settings.getBgmVolume(), "예전 고정 음량 0.25와 같다");
        assertEquals(100, settings.getEffectVolume());
        assertEquals(100, settings.getAttackVolume());
    }

    @Test
    void eachVolumeIsSavedSeparatelyAndSurvivesARestart() {
        GameSettings settings = open();
        settings.setBgmVolume(50);
        settings.setEffectVolume(0);
        settings.setAttackVolume(75);

        GameSettings next = open();
        assertEquals(50, next.getBgmVolume());
        assertEquals(0, next.getEffectVolume());
        assertEquals(75, next.getAttackVolume());
    }

    @Test
    void savingVolumesKeepsTheOtherSettingsInTheFile() throws IOException {
        Files.writeString(file(), "colorBlindMode=true\ndropSpeed=FAST\n", StandardCharsets.UTF_8);
        new SettingsManager(file()).saveVolumes(10, 20, 30);
        SettingsData data = new SettingsManager(file()).loadSettings();
        assertTrue(data.colorBlindMode());
        assertEquals(DropSpeed.NORMAL, data.dropSpeed(), "옛 속도는 무시하고 기본값으로 읽는다");
        assertTrue(Files.readString(file()).contains("dropSpeed=FAST"), "음량 저장은 기존 속도 키를 지우지 않는다");
        assertEquals(10, data.bgmVolume());
        assertEquals(20, data.effectVolume());
        assertEquals(30, data.attackVolume());
    }

    @Test
    void brokenOrOutOfRangeFileValuesFallBackPerKey() throws IOException {
        Files.writeString(file(), "bgmVolume=abc\neffectVolume=250\nattackVolume=40\n", StandardCharsets.UTF_8);
        SettingsData data = new SettingsManager(file()).loadSettings();
        assertEquals(25, data.bgmVolume());
        assertEquals(100, data.effectVolume());
        assertEquals(40, data.attackVolume(), "정상 값은 그대로");
    }

    @Test
    void outOfRangeValuesAreRejected() {
        GameSettings settings = open();
        assertThrows(IllegalArgumentException.class, () -> settings.setBgmVolume(-1));
        assertThrows(IllegalArgumentException.class, () -> settings.setAttackVolume(101));
        assertEquals(25, settings.getBgmVolume(), "거부하면 값이 바뀌지 않는다");
    }

    @Test
    void backgroundVolumeNotifiesListenersAndResetRestoresDefaults() throws IOException {
        GameSettings settings = open();
        List<Integer> seen = new ArrayList<>();
        settings.bgmVolumeProperty().addListener((observable, before, after) -> seen.add(after.intValue()));
        settings.setBgmVolume(75);
        settings.resetDefaults();
        assertEquals(List.of(75, 25), seen, "바꿀 때와 초기화할 때 배경음에 알린다");
        assertEquals(100, settings.getEffectVolume());
        assertEquals(25, open().getBgmVolume());
    }
}
