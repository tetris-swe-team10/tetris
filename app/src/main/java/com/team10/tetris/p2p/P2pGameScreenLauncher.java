package com.team10.tetris.p2p;

import java.util.Objects;
import java.util.function.Consumer;

import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.input.GameKeyBindings;
import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.net.P2pGameLauncher;
import com.team10.tetris.net.P2pRole;
import com.team10.tetris.ui.BlockPalette;
import com.team10.tetris.ui.CanvasBoardRenderer;

import javafx.scene.Parent;

/**
 * 실제 P2P 게임 화면을 띄우는 {@link P2pGameLauncher}.
 *
 * <p>계약: {@link #start} 안에서 게임 핸들러를 설치하고 첫 보드 상태를 보낸 뒤 반환한다.
 * 결과 화면에서 [대기실로]를 누르면 {@link Exit#returnToLobby()}, 연결이 끊겼으면 {@link Exit#returnToP2pStart()}.
 * 두 사람의 속도가 같도록 낙하 속도 설정은 적용하지 않고 대전 기본값을 쓴다.
 */
public final class P2pGameScreenLauncher implements P2pGameLauncher {

    private final Consumer<Parent> showScreen;
    private final GameKeyBindings keys;
    private final boolean colorBlind;
    private final Consumer<P2pMatch.Outcome> onOutcome;
    private java.util.function.IntConsumer onFinalScore = score -> { };
    private final com.team10.tetris.chat.ChatSession chat;
    private java.util.function.IntSupplier attackVolume = () -> 100;
    private java.util.function.IntSupplier effectVolume = () -> 100;
    private java.util.function.BooleanSupplier screenShake = () -> true;

    /**
     * @param showScreen 화면 전환 방법
     * @param keys       1인 게임 조작 키
     * @param colorBlind 색맹 모드 팔레트 사용 여부
     */
    public P2pGameScreenLauncher(Consumer<Parent> showScreen, GameKeyBindings keys, boolean colorBlind) {
        this(showScreen, keys, colorBlind, outcome -> { });
    }

    /** @param onOutcome 승패가 정해졌을 때 한 번 받는다(도전과제 기록용) */
    public P2pGameScreenLauncher(Consumer<Parent> showScreen, GameKeyBindings keys, boolean colorBlind,
            Consumer<P2pMatch.Outcome> onOutcome) {
        this(showScreen, keys, colorBlind, onOutcome, null);
    }

    /** @param chat 있으면 게임 화면에도 채팅을 붙인다(대기실과 같은 기록) */
    public P2pGameScreenLauncher(Consumer<Parent> showScreen, GameKeyBindings keys, boolean colorBlind,
            Consumer<P2pMatch.Outcome> onOutcome, com.team10.tetris.chat.ChatSession chat) {
        this.showScreen = Objects.requireNonNull(showScreen);
        this.keys = Objects.requireNonNull(keys);
        this.colorBlind = colorBlind;
        this.onOutcome = Objects.requireNonNull(onOutcome);
        this.chat = chat;
    }

    /** 「화면 흔들림」 설정을 알려 주는 곳. 설정과 연결한다. */
    public P2pGameScreenLauncher withScreenShake(java.util.function.BooleanSupplier screenShake) {
        this.screenShake = Objects.requireNonNull(screenShake);
        return this;
    }

    /** 착지음 음량(0~100)을 알려 주는 곳. 설정과 연결한다. */
    public P2pGameScreenLauncher withEffectVolume(java.util.function.IntSupplier effectVolume) {
        this.effectVolume = Objects.requireNonNull(effectVolume);
        return this;
    }

    /** 공격음 음량(0~100)을 알려 주는 곳. 설정과 연결한다. */
    public P2pGameScreenLauncher withAttackVolume(java.util.function.IntSupplier attackVolume) {
        this.attackVolume = Objects.requireNonNull(attackVolume);
        return this;
    }

    /** 결과가 정해질 때 내 최종 점수를 받는다(상점 점수 적립용). */
    public P2pGameScreenLauncher withFinalScore(java.util.function.IntConsumer onFinalScore) {
        this.onFinalScore = Objects.requireNonNull(onFinalScore);
        return this;
    }

    @Override
    public void start(ConnectionChannel channel, P2pRole role, VersusConfig config, Exit exit) {
        P2pMatch match = new P2pMatch(channel, role, config);
        match.install();
        CanvasBoardRenderer renderer = new CanvasBoardRenderer();
        renderer.setPalette(BlockPalette.of(colorBlind));
        P2pGameView view = new P2pGameView(match, renderer, keys, exit::returnToLobby, exit::returnToP2pStart, chat);
        view.setOnOutcome(onOutcome);
        view.setOnFinalScore(onFinalScore);
        view.setAttackVolume(attackVolume);
        view.setEffectVolume(effectVolume);
        view.setScreenShake(screenShake);
        showScreen.accept(view);
        view.requestFocus();
    }
}
