package com.team10.tetris.multi;

import java.util.Objects;
import java.util.function.Consumer;

import com.team10.tetris.input.GameKeyBindings;
import com.team10.tetris.multi.MultiProtocol.MatchStart;
import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.settings.DisplayMode;
import com.team10.tetris.settings.GameSettings;
import com.team10.tetris.ui.BlockPalette;
import com.team10.tetris.ui.CanvasBoardRenderer;

import javafx.scene.Parent;

/**
 * 실제 다인 대전 게임 화면을 띄우는 {@link MultiGameLauncher}. {@link #start} 안에서 게임 핸들러를 설치하고
 * 첫 보드 상태를 보낸 뒤 반환한다. 모두의 속도가 같도록 낙하 속도 설정은 적용하지 않고 대전 기본값을 쓴다.
 */
public final class MultiGameScreenLauncher implements MultiGameLauncher {

    private final Consumer<Parent> showScreen;
    private final GameKeyBindings keys;
    private final boolean colorBlind;
    private GameSettings settings;
    private Consumer<DisplayMode> onDisplayModeChanged;

    public MultiGameScreenLauncher withSettingsWindow(GameSettings settings, Consumer<DisplayMode> onDisplayModeChanged) {
        this.settings = Objects.requireNonNull(settings);
        this.onDisplayModeChanged = Objects.requireNonNull(onDisplayModeChanged);
        return this;
    }
    private java.util.function.BooleanSupplier demoMode = () -> false;

    public MultiGameScreenLauncher withDemoMode(java.util.function.BooleanSupplier enabled) {
        demoMode = Objects.requireNonNull(enabled);
        return this;
    }
    private java.util.function.BooleanSupplier screenShake = () -> true;
    private java.util.function.IntSupplier attackVolume = () -> 100;
    private java.util.function.IntSupplier effectVolume = () -> 100;
    private com.team10.tetris.chat.ChatFeed chat;
    private java.util.function.Supplier<com.team10.tetris.shop.Skin> skin = () -> com.team10.tetris.shop.SkinCatalog.DEFAULT;

    public MultiGameScreenLauncher(Consumer<Parent> showScreen, GameKeyBindings keys, boolean colorBlind) {
        this.showScreen = Objects.requireNonNull(showScreen);
        this.keys = Objects.requireNonNull(keys);
        this.colorBlind = colorBlind;
    }

    /** 착지음 음량(0~100)을 알려 주는 곳. 설정과 연결한다. */
    public MultiGameScreenLauncher withEffectVolume(java.util.function.IntSupplier effectVolume) {
        this.effectVolume = Objects.requireNonNull(effectVolume);
        return this;
    }

    public MultiGameScreenLauncher withScreenShake(java.util.function.BooleanSupplier enabled) {
        screenShake = Objects.requireNonNull(enabled);
        return this;
    }

    public MultiGameScreenLauncher withAttackVolume(java.util.function.IntSupplier volume) {
        attackVolume = Objects.requireNonNull(volume);
        return this;
    }

    /** 있으면 게임 화면에도 대기실과 같은 채팅을 붙인다. */
    public MultiGameScreenLauncher withChat(com.team10.tetris.chat.ChatFeed chat) {
        this.chat = chat;
        return this;
    }

    public MultiGameScreenLauncher withCharacterSkin(java.util.function.Supplier<com.team10.tetris.shop.Skin> skin) {
        this.skin = Objects.requireNonNull(skin);
        return this;
    }

    @Override
    public void start(ConnectionChannel channel, int myId, MatchStart start, Exit exit) {
        MultiMatch match = new MultiMatch(channel, myId, start);
        match.install();
        CanvasBoardRenderer renderer = new CanvasBoardRenderer();
        renderer.setPalette(BlockPalette.of(settings == null ? colorBlind : settings.isColorBlindMode()));
        MultiGameView view = new MultiGameView(match, renderer, settings == null ? keys : settings.getKeyBindings(), exit::returnToLobby, exit::leave, chat);
        if (settings != null) view.setSettingsWindow(settings, onDisplayModeChanged);
        view.setDemoMode(demoMode);
        view.setEffectVolume(effectVolume);
        view.setScreenShake(screenShake);
        view.setAttackVolume(attackVolume);
        view.setFinishClip(com.team10.tetris.ui.MediaFinishClip.loadIfPresent());
        view.setCharacterSkin(skin.get());
        showScreen.accept(view);
        view.requestFocus();
    }
}
