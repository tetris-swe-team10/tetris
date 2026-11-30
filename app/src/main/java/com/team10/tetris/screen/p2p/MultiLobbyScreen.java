package com.team10.tetris.screen.p2p;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.team10.tetris.chat.ChatPanel;
import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusRule;
import com.team10.tetris.multi.MultiLobbyFlow;
import com.team10.tetris.multi.MultiProtocol;
import com.team10.tetris.multi.MultiProtocol.PlayerInfo;
import com.team10.tetris.multi.RoomChatFeed;
import com.team10.tetris.net.LocalAddresses;
import com.team10.tetris.net.LocalAddresses.LocalAddress;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Pane;
import javafx.util.Duration;

/**
 * 다인 대기실 화면. 방장은 방 주소를 보여 주고 방식·난이도를 고른 뒤 게임을 시작하고, 손님은 준비를 누른다.
 * 참가자 목록은 최대 4칸. 상태와 동작은 {@link MultiLobbyFlow}에 있다. P2P 대기실(D4)과 같은 부품·배치를 쓴다.
 */
public final class MultiLobbyScreen extends P2pScreen {

    private final MultiLobbyFlow flow;
    private final ChatPanel chat, portraitChat;
    private Button mainButton;
    private Label latencyLabel;
    private final Timeline latencyRefresh = new Timeline(new KeyFrame(Duration.seconds(1), event -> refreshLatency()));

    public MultiLobbyScreen(MultiLobbyFlow flow) {
        this.flow = Objects.requireNonNull(flow);
        this.chat = ChatPanel.lobby(new RoomChatFeed(flow.chat()), this::requestFocus);
        this.portraitChat = ChatPanel.lobbyPortrait(new RoomChatFeed(flow.chat()), this::requestFocus);
        flow.setOnChange(this::render);
        render();
        latencyRefresh.setCycleCount(Animation.INDEFINITE);
        sceneProperty().addListener((observable, old, scene) -> {
            if (scene == null) latencyRefresh.stop();
            else latencyRefresh.play();
        });
    }

    void refreshLatency() {
        if (latencyLabel != null) latencyLabel.setText(P2pLobbyScreen.latencyText(flow.latencyMs()));
    }

    /** 목록 한 칸의 상태 글자. */
    static String status(PlayerInfo player) {
        if (!player.inLobby()) return "돌아오는 중";
        if (player.host()) return "방장";
        return player.ready() ? "준비 완료" : "대기 중";
    }

    @Override
    protected Node preferredFocus() {
        return mainButton;
    }

    @Override
    protected List<Node> build() {
        boolean host = flow.isHost();
        List<Node> nodes = new ArrayList<>(heading(host ? "MULTI LOBBY · 방장" : "MULTI LOBBY · 손님", "다인 대기실", host
                ? "방 주소를 알려 주세요. 손님이 모두 준비되면 게임을 시작할 수 있습니다."
                : "방장이 고른 방식으로 대전합니다. 준비를 누르고 방장이 시작하기를 기다리세요."));
        if (portrait()) {
            nodes.add(playersPanel());
            nodes.add(settingsPanel(host));
            nodes.add(at(portraitChat, 24, 742));
            return nodes;
        }
        nodes.add(settingsPanel(host));
        nodes.add(playersPanel());
        nodes.add(at(chat, 56, 502));
        nodes.add(at(label((host ? "← → 방식·난이도  ·  Enter 선택  ·  Esc 방 닫기" : "Enter 준비  ·  Esc 나가기") + "  ·  T 채팅", "p2p-guide"), 56, 612));
        return nodes;
    }

    @Override
    protected boolean onExtraKey(KeyEvent event) {
        if (event.getCode() == javafx.scene.input.KeyCode.T) {
            (portrait() ? portraitChat : chat).focusInput();
            return true;
        }
        int emoji = ChatPanel.emojiIndexOf(event.getCode());
        if (emoji < 0) return false;
        (portrait() ? portraitChat : chat).sendEmoji(emoji);
        return true;
    }

    @Override
    protected void goBack() {
        flow.leave();
    }

    private Pane settingsPanel(boolean host) {
        if (portrait()) return portraitSettingsPanel(host);
        Pane panel = at(panel(440, 372), 56, 124);
        double y = 20;
        if (host) {
            List<LocalAddress> addresses = LocalAddresses.ipv4();
            panel.getChildren().add(at(label("방 주소 (참가자에게 알려 주세요)", "p2p-card-overline"), 22, y));
            String address = addresses.isEmpty() ? "주소 확인 실패" : addresses.get(0).address();
            panel.getChildren().add(at(label(address, "p2p-setting-value"), 22, y + 20));
            if (flow.roomCode() != null) {
                panel.getChildren().add(at(label("방 코드", "p2p-card-overline"), 290, y));
                panel.getChildren().add(at(label(flow.roomCode(), "p2p-setting-value"), 290, y + 20));
            }
            panel.getChildren().add(at(label("포트 " + flow.hostingPort()
                    + (addresses.size() > 1 ? " · 다른 주소: " + addresses.get(1).address() : ""), "p2p-help"), 22, y + 58));
            y = 102;
            panel.getChildren().add(at(label("대전 방식", "p2p-card-overline"), 22, y));
            double x = 22;
            for (VersusRule rule : VersusRule.values()) {
                String text = rule == VersusRule.TIME_LIMIT
                        ? rule.label() + " " + VersusConfig.DEFAULT_TIME_LIMIT_SECONDS + "초" : rule.label();
                boolean selected = rule == flow.config().rule();
                double width = rule == VersusRule.TIME_LIMIT ? 150 : 96;
                Button chip = chip((selected ? "● " : "") + text, selected, () -> flow.selectRule(rule));
                panel.getChildren().add(place(chip, x, y + 24, width, 34));
                x += width + 8;
            }
            y += 76;
            panel.getChildren().add(at(label("난이도 (모두 동일)", "p2p-card-overline"), 22, y));
            x = 22;
            for (Difficulty difficulty : Difficulty.values()) {
                boolean selected = difficulty == flow.config().difficulty();
                Button chip = chip((selected ? "● " : "") + difficulty.toString().toUpperCase(), selected,
                        () -> flow.selectDifficulty(difficulty));
                panel.getChildren().add(place(chip, x, y + 24, 96, 34));
                x += 104;
            }
            panel.getChildren().add(at(wrap(label("방식을 바꾸면 손님의 준비가 풀립니다.", "p2p-help"), 392), 22, 270));
            String text = flow.canStart() ? "게임 시작" : flow.players().size() < MultiProtocol.MIN_PLAYERS
                    ? MultiProtocol.MIN_PLAYERS + "명 이상 모이면 시작" : "모두 준비하면 시작";
            mainButton = primary(text, flow::requestStart);
            mainButton.setDisable(!flow.canStart());
            panel.getChildren().add(place(mainButton, 22, 304, 244, 48));
            panel.getChildren().add(place(secondary("방 닫기", this::goBack), 278, 304, 136, 48));
        } else {
            panel.getChildren().add(at(label("대전 방식 (방장이 선택)", "p2p-card-overline"), 22, y));
            panel.getChildren().add(at(label(P2pLobbyScreen.describe(flow.config()), "p2p-setting-value"), 22, 46));
            panel.getChildren().add(at(wrap(label("방장이 바꾸면 여기에 바로 반영되고, 준비가 풀립니다.", "p2p-help"), 392), 22, 92));
            panel.getChildren().add(at(wrap(label("공격 줄은 살아 있는 상대 중 받을 줄이 가장 적은 사람에게 자동으로 갑니다. "
                    + "마지막까지 남은 사람이 1위입니다.", "p2p-help"), 392), 22, 130));
            boolean inLobby = flow.me().map(PlayerInfo::inLobby).orElse(true);
            mainButton = primary(flow.myReady() ? "준비 취소" : "게임 시작 준비", flow::toggleReady);
            mainButton.setDisable(!inLobby);
            panel.getChildren().add(place(mainButton, 22, 304, 244, 48));
            panel.getChildren().add(place(secondary("나가기", this::goBack), 278, 304, 136, 48));
        }
        return panel;
    }

    private Pane playersPanel() {
        if (portrait()) return portraitPlayersPanel();
        Pane panel = at(panel(388, 372), 516, 124);
        List<PlayerInfo> players = flow.players();
        panel.getChildren().add(at(label("참가자 " + players.size() + "/" + MultiProtocol.MAX_PLAYERS, "p2p-card-overline"), 22, 20));
        for (int i = 0; i < MultiProtocol.MAX_PLAYERS; i++) {
            double y = 46 + 60 * i;
            panel.getChildren().add(i < players.size() ? playerRow(players.get(i), i + 1, y) : emptyRow(i + 1, y));
        }
        latencyLabel = pill(P2pLobbyScreen.latencyText(flow.latencyMs()), flow.lagging() ? "lag" : "ok");
        panel.getChildren().add(at(latencyLabel, 22, 294));
        if (flow.lagging()) {
            Label warning = label("연결이 느립니다.", "p2p-notice");
            warning.getStyleClass().addAll("error", "lag");
            panel.getChildren().add(at(warning, 170, 300));
        }
        panel.getChildren().add(at(wrap(label("결과 화면에 남은 사람은 '돌아오는 중'으로 표시되고, 모두 돌아와야 시작할 수 있습니다.", "p2p-help-small"), 344), 22, 332));
        return panel;
    }

    /** 세로 시안(I-P22): 참가자 목록을 위에 한 줄씩 넓게, 대전 설정을 그 아래에 둔다. */
    private Pane portraitPlayersPanel() {
        Pane panel = at(panel(592, 336), 24, 116);
        List<PlayerInfo> players = flow.players();
        panel.getChildren().add(at(label("참가자 " + players.size() + "/" + MultiProtocol.MAX_PLAYERS, "p2p-card-overline"), 22, 16));
        for (int i = 0; i < MultiProtocol.MAX_PLAYERS; i++) {
            double y = 42 + 56 * i;
            panel.getChildren().add(i < players.size() ? playerRow(players.get(i), i + 1, y, 548) : emptyRow(i + 1, y, 548));
        }
        latencyLabel = pill(P2pLobbyScreen.latencyText(flow.latencyMs()), flow.lagging() ? "lag" : "ok");
        panel.getChildren().add(at(latencyLabel, 22, 274));
        if (flow.lagging()) {
            Label warning = label("연결이 느립니다.", "p2p-notice");
            warning.getStyleClass().addAll("error", "lag");
            panel.getChildren().add(at(warning, 170, 280));
        }
        panel.getChildren().add(at(wrap(label("결과 화면에 남은 사람은 '돌아오는 중'으로 표시되고, 모두 돌아와야 시작할 수 있습니다.", "p2p-help-small"), 548), 22, 308));
        return panel;
    }

    private Pane portraitSettingsPanel(boolean host) {
        Pane panel = at(panel(592, 270), 24, 462);
        if (host) {
            List<LocalAddress> addresses = LocalAddresses.ipv4();
            panel.getChildren().add(at(label("방 주소 (참가자에게 알려 주세요)", "p2p-card-overline"), 22, 14));
            String address = addresses.isEmpty() ? "주소 확인 실패" : addresses.get(0).address();
            panel.getChildren().add(at(label(address, "p2p-setting-value"), 22, 32));
            if (flow.roomCode() != null) {
                panel.getChildren().add(at(label("방 코드", "p2p-card-overline"), 330, 14));
                panel.getChildren().add(at(label(flow.roomCode(), "p2p-setting-value"), 330, 32));
            }
            panel.getChildren().add(at(label("포트 " + flow.hostingPort()
                    + (addresses.size() > 1 ? " · 다른 주소: " + addresses.get(1).address() : ""), "p2p-help"), 22, 66));
            panel.getChildren().add(at(label("대전 방식", "p2p-card-overline"), 22, 92));
            double x = 22;
            for (VersusRule rule : VersusRule.values()) {
                String text = rule == VersusRule.TIME_LIMIT
                        ? rule.label() + " " + VersusConfig.DEFAULT_TIME_LIMIT_SECONDS + "초" : rule.label();
                boolean selected = rule == flow.config().rule();
                double width = rule == VersusRule.TIME_LIMIT ? 150 : 96;
                Button chip = chip((selected ? "● " : "") + text, selected, () -> flow.selectRule(rule));
                panel.getChildren().add(place(chip, x, 114, width, 34));
                x += width + 8;
            }
            panel.getChildren().add(at(label("난이도 (모두 동일)", "p2p-card-overline"), 22, 156));
            x = 22;
            for (Difficulty difficulty : Difficulty.values()) {
                boolean selected = difficulty == flow.config().difficulty();
                Button chip = chip((selected ? "● " : "") + difficulty.toString().toUpperCase(), selected,
                        () -> flow.selectDifficulty(difficulty));
                panel.getChildren().add(place(chip, x, 178, 96, 34));
                x += 104;
            }
            String text = flow.canStart() ? "게임 시작" : flow.players().size() < MultiProtocol.MIN_PLAYERS
                    ? MultiProtocol.MIN_PLAYERS + "명 이상 모이면 시작" : "모두 준비하면 시작";
            mainButton = primary(text, flow::requestStart);
            mainButton.setDisable(!flow.canStart());
            panel.getChildren().add(place(mainButton, 22, 218, 300, 40));
            panel.getChildren().add(place(secondary("방 닫기", this::goBack), 334, 218, 150, 40));
        } else {
            panel.getChildren().add(at(label("대전 방식 (방장이 선택)", "p2p-card-overline"), 22, 14));
            panel.getChildren().add(at(label(P2pLobbyScreen.describe(flow.config()), "p2p-setting-value"), 22, 38));
            panel.getChildren().add(at(wrap(label("방장이 바꾸면 여기에 바로 반영되고, 준비가 풀립니다.", "p2p-help"), 548), 22, 84));
            panel.getChildren().add(at(wrap(label("공격 줄은 살아 있는 상대 중 받을 줄이 가장 적은 사람에게 자동으로 갑니다. "
                    + "마지막까지 남은 사람이 1위입니다.", "p2p-help"), 548), 22, 120));
            boolean inLobby = flow.me().map(PlayerInfo::inLobby).orElse(true);
            mainButton = primary(flow.myReady() ? "준비 취소" : "게임 시작 준비", flow::toggleReady);
            mainButton.setDisable(!inLobby);
            panel.getChildren().add(place(mainButton, 22, 218, 300, 40));
            panel.getChildren().add(place(secondary("나가기", this::goBack), 334, 218, 150, 40));
        }
        return panel;
    }

    private Pane playerRow(PlayerInfo player, int number, double y) {
        return playerRow(player, number, y, 344);
    }

    private Pane playerRow(PlayerInfo player, int number, double y, double width) {
        boolean me = player.id() == flow.myId();
        boolean highlighted = player.inLobby() && (player.host() || player.ready());
        Pane row = place(new Pane(), 22, y, width, 58);
        row.getStyleClass().addAll("p2p-player-row", highlighted ? "ready" : "waiting");
        Label slot = place(label(player.host() ? "♛" : String.valueOf(number), "p2p-slot-small"), 7, 7, 44, 44);
        slot.setAlignment(Pos.CENTER);
        Label name = at(label(player.name() + (me ? " (나)" : ""), "p2p-player-name"), 64, 8);
        Label state = at(label(status(player), highlighted ? "p2p-player-ready" : "p2p-player-wait"), 64, 33);
        row.getChildren().addAll(slot, name, state);
        return row;
    }

    private Pane emptyRow(int number, double y) {
        return emptyRow(number, y, 344);
    }

    private Pane emptyRow(int number, double y, double width) {
        Pane row = place(new Pane(), 22, y, width, 58);
        row.getStyleClass().addAll("p2p-player-row", "waiting");
        row.setOpacity(0.5);
        Label slot = place(label(String.valueOf(number), "p2p-slot-small"), 7, 7, 44, 44);
        slot.setAlignment(Pos.CENTER);
        row.getChildren().addAll(slot, at(label("빈 자리", "p2p-player-wait"), 64, 21));
        return row;
    }

    private static Label wrap(Label label, double width) {
        label.setWrapText(true);
        label.setPrefWidth(width);
        return label;
    }
}
