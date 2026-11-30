package com.team10.tetris.p2p;

import java.util.Objects;
import java.util.function.Consumer;

import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.net.P2pGameLauncher;
import com.team10.tetris.net.P2pRole;
import com.team10.tetris.settings.DisplayMode;
import com.team10.tetris.settings.GameSettings;
import com.team10.tetris.ui.CanvasBoardRenderer;

import javafx.scene.Parent;

/**
 * 실제 P2P 게임 화면을 띄우는 {@link P2pGameLauncher}.
 *
 * <p>계약: {@link #start} 안에서 게임 핸들러를 설치하고 첫 보드 상태를 보낸 뒤 반환한다.
 * 결과 화면에서 [대기실로]를 누르면(기권한 쪽도 결과 화면을 거친다) {@link Exit#returnToLobby()}, 연결이 끊겼으면 {@link Exit#returnToP2pStart()}.
 * 두 사람의 속도가 같도록 낙하 속도 설정은 적용하지 않고 대전 기본값을 쓴다.
 * 조작 키·색맹 모드는 판을 시작할 때마다 설정에서 읽는다(게임 중 ESC 창에서 바꾼 값이 다음 판에도 이어진다).
 */
public final class P2pGameScreenLauncher implements P2pGameLauncher {

    private final Consumer<Parent> showScreen;
    private final GameSettings settings;
    private final Consumer<DisplayMode> onDisplayModeChanged;

    /**
     * @param showScreen           화면 전환 방법
     * @param settings             조작 키·색맹 모드. 게임 중 ESC 설정 창에서도 바꾼다
     * @param onDisplayModeChanged 설정 창에서 화면 모드를 바꿨을 때 창에 적용하는 방법
     */
    public P2pGameScreenLauncher(Consumer<Parent> showScreen, GameSettings settings,
            Consumer<DisplayMode> onDisplayModeChanged) {
        this.showScreen = Objects.requireNonNull(showScreen);
        this.settings = Objects.requireNonNull(settings);
        this.onDisplayModeChanged = Objects.requireNonNull(onDisplayModeChanged);
    }

    @Override
    public void start(ConnectionChannel channel, P2pRole role, VersusConfig config, Exit exit) {
        P2pMatch match = new P2pMatch(channel, role, config);
        match.install();
        P2pGameView view = new P2pGameView(match, new CanvasBoardRenderer(true), settings, onDisplayModeChanged,
                exit::returnToLobby, exit::returnToP2pStart);
        showScreen.accept(view);
        view.requestFocus();
    }
}
