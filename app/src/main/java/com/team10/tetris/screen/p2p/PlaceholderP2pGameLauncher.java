package com.team10.tetris.screen.p2p;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.net.ConnectionState;
import com.team10.tetris.net.P2pGameLauncher;
import com.team10.tetris.net.P2pRole;

import javafx.scene.Node;
import javafx.scene.Parent;

/**
 * C의 P2P 게임 화면이 준비되기 전까지 쓰는 임시 {@link P2pGameLauncher}. (역할 B, 임시)
 *
 * <p>게임은 진행하지 않고 "게임 화면 준비 중" 안내와 [대기실로] 버튼만 보여 준다.
 * 대기실 → 게임 시작 → 대기실 복귀·재경기 흐름을 확인하는 용도다.
 * C의 구현이 들어오면 {@code AppController}에서 이 클래스를 C의 구현으로 바꾸고 이 파일을 지운다.
 *
 * <p>계약: {@link #start} 안에서 게임 핸들러를 설치한다. 게임 중 받은 메시지는 버리고,
 * 연결이 끊기면 {@link Exit#returnToP2pStart()}를 호출한다.
 */
public final class PlaceholderP2pGameLauncher implements P2pGameLauncher {

    private final Consumer<Parent> showScreen;

    /** @param showScreen 화면을 바꾸는 방법 (AppController의 화면 전환) */
    public PlaceholderP2pGameLauncher(Consumer<Parent> showScreen) {
        this.showScreen = Objects.requireNonNull(showScreen);
    }

    @Override
    public void start(ConnectionChannel channel, P2pRole role, VersusConfig config, Exit exit) {
        channel.setOnMessage(message -> { });
        channel.setOnStateChanged(state -> {
            if (state == ConnectionState.DISCONNECTED) exit.returnToP2pStart();
        });
        Screen screen = new Screen(config, exit);
        showScreen.accept(screen);
        screen.focusDefault();
    }

    /** 임시 게임 화면. */
    static final class Screen extends P2pScreen {
        private final VersusConfig config;
        private final Exit exit;

        Screen(VersusConfig config, Exit exit) {
            this.config = config;
            this.exit = exit;
            render();
        }

        @Override
        protected List<Node> build() {
            java.util.List<Node> nodes = new java.util.ArrayList<>(heading("GAME", "게임 화면 준비 중", ""));
            javafx.scene.layout.Pane card = at(panel(560, 200), 56, 124);
            card.getChildren().add(at(label(P2pLobbyScreen.describe(config), "p2p-card-title"), 26, 30));
            javafx.scene.control.Label text = at(label("두 사람이 같은 방식으로 시작했습니다. 각자 [대기실로]를 누르면 대기실에서 다시 준비할 수 있습니다.",
                    "p2p-card-description"), 26, 90);
            text.setWrapText(true);
            text.setPrefWidth(508);
            card.getChildren().add(text);
            nodes.add(card);
            nodes.add(place(primary("대기실로", this::goBack), 56, 360, 260, 48));
            return nodes;
        }

        @Override
        protected void goBack() {
            exit.returnToLobby();
        }
    }
}
