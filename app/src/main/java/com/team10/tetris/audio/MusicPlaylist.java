package com.team10.tetris.audio;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.IntFunction;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;
import javafx.util.Duration;

/** 선택한 곡의 반복 재생·자원 관리. FX 스레드에서 사용한다. */
final class MusicPlaylist implements AutoCloseable {
    private final List<String> resources;
    private final IntFunction<MediaPlayer> playerFactory;
    private final List<MediaPlayer> players;
    private final List<Path> extractedFiles;
    private int current;
    private int nextGameTrack;
    private boolean playing;
    private boolean failed;
    private boolean closed;
    private Duration pendingStart;
    private double volume = 0.25;

    MusicPlaylist(List<String> resources) { this(resources, null); }

    MusicPlaylist(List<String> resources, IntFunction<MediaPlayer> playerFactory) {
        this.resources = List.copyOf(resources);
        if (resources.isEmpty()) throw new IllegalArgumentException("At least one track required");
        this.playerFactory = playerFactory == null ? this::loadPlayer : playerFactory;
        players = new ArrayList<>(Collections.nCopies(resources.size(), null));
        extractedFiles = new ArrayList<>(Collections.nCopies(resources.size(), null));
    }

    void setPlaying(boolean enabled) {
        playing = enabled;
        if (closed || failed) return;
        try {
            if (enabled) playCurrent();
            else if (players.get(current) != null) players.get(current).pause();
        } catch (RuntimeException failure) { disable(failure); }
    }

    /** 0~1. 이미 만든 재생기에도 바로 적용한다. */
    void setVolume(double volume) {
        this.volume = Math.max(0, Math.min(1, volume));
        for (MediaPlayer player : players) if (player != null) player.setVolume(this.volume);
    }

    void restartAt(Duration position) {
        restartAt(nextGameTrack, position);
        nextGameTrack = (nextGameTrack + 1) % resources.size();
    }

    void restartAt(int track, Duration position) {
        Objects.requireNonNull(position);
        Objects.checkIndex(track, resources.size());
        if (position.lessThan(Duration.ZERO) || position.isUnknown() || position.isIndefinite())
            throw new IllegalArgumentException("Invalid start position");
        if (closed || failed) return;
        try {
            for (MediaPlayer player : players) if (player != null) player.stop();
            current = track;
            pendingStart = position;
        } catch (RuntimeException failure) { disable(failure); }
    }

    private void playCurrent() {
        int track = current;
        MediaPlayer player = players.get(track);
        if (player == null) {
            player = Objects.requireNonNull(playerFactory.apply(track));
            players.set(track, player);
            player.setCycleCount(1);
            player.setVolume(volume);
            MediaPlayer created = player;
            player.setOnError(() -> disable(created.getError()));
            player.setOnHalted(() -> disable(created.getError()));
            player.setOnReady(() -> {
                if (!closed && !failed && playing && current == track) playReady(created);
            });
            player.setOnEndOfMedia(() -> repeatTrack(track));
        }
        if (player.getStatus() != MediaPlayer.Status.UNKNOWN) playReady(player);
    }

    private void playReady(MediaPlayer player) {
        if (pendingStart != null) {
            // STOPPED에서는 seek가 무시되므로 재생 시작 위치를 지정한다.
            player.setStartTime(pendingStart);
            pendingStart = null;
        }
        player.play();
    }

    private void repeatTrack(int finishedTrack) {
        if (closed || failed || current != finishedTrack) return;
        try {
            players.get(current).stop();
            players.get(current).setStartTime(Duration.ZERO);
            if (playing) playCurrent();
        } catch (RuntimeException failure) { disable(failure); }
    }

    private MediaPlayer loadPlayer(int track) {
        String resource = resources.get(track);
        // 배포 JAR에서도 같은 방식으로 읽도록 트랙마다 한 번만 임시 파일로 꺼낸다.
        try (InputStream input = MusicPlaylist.class.getResourceAsStream(resource)) {
            if (input == null) throw new IOException("Missing music resource: " + resource);
            Path file = Files.createTempFile("team10-music-", ".mp3");
            extractedFiles.set(track, file);
            file.toFile().deleteOnExit();
            Files.copy(input, file, StandardCopyOption.REPLACE_EXISTING);
            return new MediaPlayer(new Media(file.toUri().toString()));
        } catch (IOException failure) { throw new UncheckedIOException(failure); }
    }

    private void disable(Throwable failure) {
        if (failed || closed) return;
        failed = true;
        release();
        System.err.println("배경음을 재생하지 못했습니다: " + failure);
    }

    @Override public void close() { closed = true; release(); }

    private void release() {
        for (int track = 0; track < players.size(); track++) {
            MediaPlayer previous = players.set(track, null);
            if (previous != null) {
                try { previous.dispose(); }
                catch (RuntimeException failure) { System.err.println("배경음 종료 실패: " + failure); }
            }
            Path file = extractedFiles.set(track, null);
            if (file != null) {
                try { Files.deleteIfExists(file); }
                catch (IOException ignored) { /* 아직 잡힌 파일은 앱 종료 때 삭제한다. */ }
            }
        }
    }
}
