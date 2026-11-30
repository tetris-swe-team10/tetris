package com.team10.tetris.audio;

import java.util.List;
import java.util.Objects;
import com.team10.tetris.multi.MultiGameView;
import com.team10.tetris.p2p.P2pGameView;
import com.team10.tetris.ui.GameView;
import com.team10.tetris.ui.LocalVersusView;
import javafx.scene.Parent;
import javafx.scene.Node;
import javafx.util.Duration;

/**  화면 전환에 맞춰 메뉴 음악과 게임 음악 중 한쪽만 재생한다. */
public final class MenuMusic implements AutoCloseable {
    public static final String RESOURCE = "/com/team10/tetris/audio/menu-background.mp3";
    static final List<String> GAME_RESOURCES = List.of(
            "/com/team10/tetris/audio/game-my-war.mp3",
            "/com/team10/tetris/audio/game-attack-on-titan.mp3",
            "/com/team10/tetris/audio/game-akuma-no-ko.mp3");
    private final MusicPlaylist menu;
    private final MusicPlaylist gameplay;
    private Parent activeGame;

    public MenuMusic() {
        this(new MusicPlaylist(List.of(RESOURCE)), new MusicPlaylist(GAME_RESOURCES));
    }

    MenuMusic(MusicPlaylist menu, MusicPlaylist gameplay) {
        this.menu = Objects.requireNonNull(menu);
        this.gameplay = Objects.requireNonNull(gameplay);
        this.menu.restartAt(Duration.seconds(111));
    }

    /** 배경음 음량(0~1). 메뉴 곡과 게임 곡에 함께 적용한다. */
    public void setVolume(double volume) { menu.setVolume(volume); gameplay.setVolume(volume); }

    /** 데모 9번: 편집본 악마의 아이를 46초부터 바로 재생한다. */
    public void playDemoTrack() {
        gameplay.restartAt(2, Duration.seconds(46));
        setMenuVisible(false);
    }

    public void updateForScreen(Parent screen) {
        Parent game = findGameplay(Objects.requireNonNull(screen));
        if (game != null && game != activeGame) gameplay.restartAt(Duration.ZERO);
        activeGame = game;
        setMenuVisible(game == null);
    }

    private static Parent findGameplay(Parent screen) {
        if (isGameplayScreen(screen.getClass())) return screen;
        for (Node child : screen.getChildrenUnmodifiable()) {
            if (child instanceof Parent parent) {
                Parent game = findGameplay(parent);
                if (game != null) return game;
            }
        }
        return null;
    }

    static boolean isGameplayScreen(Class<?> screenType) {
        return GameView.class.isAssignableFrom(screenType)
                || LocalVersusView.class.isAssignableFrom(screenType)
                || P2pGameView.class.isAssignableFrom(screenType)
                || MultiGameView.class.isAssignableFrom(screenType);
    }

    void setMenuVisible(boolean visible) {
        if (visible) {
            gameplay.setPlaying(false);
            menu.setPlaying(true);
        } else {
            menu.setPlaying(false);
            gameplay.setPlaying(true);
        }
    }

    /** 대전 종료 영상의 자체 소리와 겹치지 않도록 화면 복귀까지 배경음만 멈춘다. */
    public void pause() { menu.setPlaying(false); gameplay.setPlaying(false); }

    @Override public void close() { menu.close(); gameplay.close(); }
}
