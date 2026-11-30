package com.team10.tetris.screen.p2p;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.team10.tetris.chat.ChatPanel;
import com.team10.tetris.chat.ChatSession;
import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusRule;
import com.team10.tetris.net.P2pRole;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.util.Duration;

/**
 * P2P 대기실 화면. 서버는 대전 모드·난이도를 고르고, 클라이언트는 같은 설정을 본다.
 * 양쪽 모두 준비를 누르면 게임 화면으로 넘어간다. 상태와 동작은 {@link P2pLobbyFlow}에 있다.
 * V12 Wall Siege D4 시안(960x640)을 창 크기에 맞춰 확대·축소한다.
 */
public final class P2pLobbyScreen extends P2pScreen {

    private final P2pLobbyFlow flow;
    private final ChatPanel chat;
    private final ChatPanel portraitChat;
    private final ChatSession session;
    private Button readyButton;
    private Label latencyLabel;
    /** 지연 값은 1초마다 글자만 바꾼다(화면 전체를 다시 그리면 포커스가 바뀌므로). */
    private final Timeline latencyRefresh = new Timeline(new KeyFrame(Duration.seconds(1), event -> refreshLatency()));

    public P2pLobbyScreen(P2pLobbyFlow flow) {
        this(flow, null);
    }

    /** @param chatSession 있으면 아래쪽에 채팅 띠를 둔다 */
    public P2pLobbyScreen(P2pLobbyFlow flow, ChatSession chatSession) {
        this.flow = Objects.requireNonNull(flow);
        this.session = chatSession;
        this.chat = chatSession == null ? null : ChatPanel.lobby(chatSession, this::requestFocus);
        this.portraitChat = chatSession == null ? null : ChatPanel.lobbyPortrait(chatSession, this::requestFocus);
        if (chatSession != null) chatSession.addOnNameChange(this::render); // 상대 닉네임이 도착하면 이름 표시를 다시 그린다
        flow.setOnChange(this::render);
        render();
        latencyRefresh.setCycleCount(Animation.INDEFINITE);
        sceneProperty().addListener((observable, old, scene) -> {
            if (scene == null) latencyRefresh.stop();
            else latencyRefresh.play();
        });
    }

    /** "지연 3ms" / 측정 전이면 "지연 측정 중". */
    static String latencyText(long latencyMs) {
        return latencyMs < 0 ? "지연 측정 중" : "지연 " + latencyMs + "ms";
    }

    /** 지연 글자만 최신 값으로 바꾼다. */
    void refreshLatency() {
        if (latencyLabel != null) latencyLabel.setText(latencyText(flow.latencyMs()));
    }

    /** 대전 방식을 한 줄로: "일반 · Normal" / "시간제한 120초 · Hard". */
    static String describe(VersusConfig config) {
        String rule = config.rule() == VersusRule.TIME_LIMIT
                ? config.rule().label() + " " + config.timeLimitSeconds() + "초"
                : config.rule().label();
        return rule + " · " + config.difficulty();
    }

    @Override
    protected Node preferredFocus() {
        return readyButton;
    }

    @Override
    protected List<Node> build() {
        boolean server = flow.role() == P2pRole.SERVER;
        List<Node> nodes = new ArrayList<>(heading(server ? "LOBBY · SERVER" : "LOBBY · CLIENT", "대기실", server
                ? "대전 방식을 고르고 준비를 누르세요. 두 사람 모두 준비되면 게임이 시작됩니다."
                : "서버가 고른 방식으로 대전합니다. 준비를 누르면 서버도 준비됐을 때 시작됩니다."));
        nodes.add(settingsPanel(server));
        nodes.add(playersPanel(server));
        ChatPanel activeChat = portrait() ? portraitChat : chat;
        if (activeChat != null) {
            ChatPanel previousChat = portrait() ? chat : portraitChat;
            if (previousChat.getScene() != null) {
                activeChat.inputField().setText(previousChat.inputField().getText());
            }
            activeChat.hideKeyHints();
            nodes.add(at(activeChat, portrait() ? 24 : 56, portrait() ? 752 : 502));
        }
        return nodes;
    }

    @Override
    protected void goBack() {
        flow.leave();
    }

    @Override
    protected boolean onExtraKey(KeyEvent event) {
        ChatPanel activeChat = portrait() ? portraitChat : chat;
        if (activeChat == null) return false;
        if (event.getCode() == javafx.scene.input.KeyCode.T) {
            activeChat.focusInput();
            return true;
        }
        int emoji = ChatPanel.emojiIndexOf(event.getCode());
        if (emoji < 0) return false;
        activeChat.sendEmoji(emoji);
        return true;
    }

    private Pane settingsPanel(boolean server) {
        if (portrait()) return portraitSettingsPanel(server);
        Pane panel = at(panel(440, 372), 56, 124);
        panel.getChildren().add(at(label("대전 방식 (서버가 선택)", "p2p-card-overline"), 22, 20));
        if (server) {
            double x = 22;
            for (VersusRule rule : VersusRule.values()) {
                String text = rule == VersusRule.TIME_LIMIT
                        ? rule.label() + " " + VersusConfig.DEFAULT_TIME_LIMIT_SECONDS + "초" : rule.label();
                boolean selected = rule == flow.config().rule();
                double width = rule == VersusRule.TIME_LIMIT ? 150 : 96;
                Button chip = chip((selected ? "● " : "") + text, selected, () -> flow.selectRule(rule));
                chip.setUserData(text);
                panel.getChildren().add(place(chip, x, 46, width, 34));
                x += width + 8;
            }
            panel.getChildren().add(at(label("난이도 (두 사람 동일)", "p2p-card-overline"), 22, 104));
            x = 22;
            for (Difficulty difficulty : Difficulty.values()) {
                boolean selected = difficulty == flow.config().difficulty();
                Button chip = chip((selected ? "● " : "") + difficulty.toString().toUpperCase(), selected,
                        () -> flow.selectDifficulty(difficulty));
                panel.getChildren().add(place(chip, x, 130, 96, 34));
                x += 104;
            }
            Region divider = place(new Region(), 22, 188, 392, 1);
            divider.getStyleClass().add("p2p-divider");
            panel.getChildren().addAll(divider, at(label("현재 설정", "p2p-card-overline"), 22, 204));
            panel.getChildren().add(at(label(describe(flow.config()), "p2p-setting-value"), 22, 226));
            panel.getChildren().add(at(wrap(label("클라이언트에는 서버가 바꾼 설정이 바로 반영됩니다.", "p2p-help"), 392), 22, 268));
        } else {
            panel.getChildren().add(at(label(describe(flow.config()), "p2p-setting-value"), 22, 66));
            panel.getChildren().add(at(wrap(label("서버가 바꾸면 여기에 바로 반영됩니다.", "p2p-help"), 392), 22, 112));
        }
        String readyText = !flow.peerInLobby() ? "상대를 기다리는 중" : flow.myReady() ? "준비 취소" : "게임 시작 준비";
        readyButton = primary(readyText, flow::toggleReady);
        readyButton.setDisable(!flow.canToggleReady());
        panel.getChildren().add(place(readyButton, 22, 300, 244, 48));
        panel.getChildren().add(place(secondary("나가기", this::goBack), 278, 300, 136, 48));
        return panel;
    }

    /** 세로 시안(I-P12·13): 592×400 대전 설정 판. 클라이언트는 같은 칩이 흐리게 보이고 누를 수 없다. */
    private Pane portraitSettingsPanel(boolean server) {
        Pane panel = at(panel(592, 400), 24, 116);
        panel.getChildren().add(at(label("대전 방식 (서버가 선택)", "p2p-card-overline"), 24, 22));
        double x = 24;
        for (VersusRule rule : VersusRule.values()) {
            String text = rule == VersusRule.TIME_LIMIT
                    ? rule.label() + " " + VersusConfig.DEFAULT_TIME_LIMIT_SECONDS + "초" : rule.label();
            boolean selected = rule == flow.config().rule();
            double width = rule == VersusRule.TIME_LIMIT ? 150 : 96;
            Button chip = chip((selected ? "● " : "") + text, selected, () -> flow.selectRule(rule));
            chip.setUserData(text);
            chip.setDisable(!server);
            panel.getChildren().add(place(chip, x, 48, width, 34));
            x += width + 8;
        }
        panel.getChildren().add(at(label("난이도 (두 사람 동일)", "p2p-card-overline"), 24, 106));
        x = 24;
        for (Difficulty difficulty : Difficulty.values()) {
            boolean selected = difficulty == flow.config().difficulty();
            Button chip = chip((selected ? "● " : "") + difficulty.toString().toUpperCase(), selected,
                    () -> flow.selectDifficulty(difficulty));
            chip.setDisable(!server);
            panel.getChildren().add(place(chip, x, 132, 96, 34));
            x += 104;
        }
        Region divider = place(new Region(), 24, 190, 544, 1);
        divider.getStyleClass().add("p2p-divider");
        panel.getChildren().addAll(divider, at(label("현재 설정", "p2p-card-overline"), 24, 206));
        panel.getChildren().add(at(label(describe(flow.config()), "p2p-setting-value"), 24, 228));
        panel.getChildren().add(at(wrap(label(server ? "클라이언트에는 서버가 바꾼 설정이 바로 반영됩니다."
                : "서버가 바꾸면 여기에 바로 반영됩니다.", "p2p-help"), 544), 24, 270));
        String readyText = !flow.peerInLobby() ? "상대를 기다리는 중" : flow.myReady() ? "준비 취소" : "게임 시작 준비";
        readyButton = primary(readyText, flow::toggleReady);
        readyButton.setDisable(!flow.canToggleReady());
        panel.getChildren().add(place(readyButton, 24, 328, 396, 48));
        panel.getChildren().add(place(secondary("나가기", this::goBack), 432, 328, 136, 48));
        return panel;
    }

    private Pane playersPanel(boolean server) {
        if (portrait()) return portraitPlayersPanel(server);
        Pane panel = at(panel(388, 372), 516, 124);
        panel.getChildren().add(at(label("준비 상태", "p2p-card-overline"), 22, 20));
        panel.getChildren().add(playerRow((session == null ? "나" : session.myName()) + " (" + (server ? "서버" : "클라이언트") + ")", server ? "S" : "C",
                flow.myReady() ? "준비 완료" : "대기 중", flow.myReady(), 54));
        panel.getChildren().add(playerRow((session == null ? "상대" : session.peerName()) + " (" + (server ? "클라이언트" : "서버") + ")", server ? "C" : "S",
                !flow.peerInLobby() ? "돌아오는 중" : flow.peerReady() ? "준비 완료" : "대기 중",
                flow.peerInLobby() && flow.peerReady(), 140));
        latencyLabel = pill(latencyText(flow.latencyMs()), flow.lagging() ? "lag" : "ok");
        panel.getChildren().add(at(latencyLabel, 22, 222));
        panel.getChildren().add(at(wrap(label("상대 IP: " + flow.peerAddress(), "p2p-help-small"), 200), 158, 224));
        if (flow.lagging()) {
            Region box = place(new Region(), 22, 256, 340, 60);
            box.getStyleClass().add("p2p-lag-box");
            Label warning = label("연결이 느립니다. 네트워크 상태를 확인하세요.", "p2p-notice");
            warning.getStyleClass().addAll("error", "lag");
            wrap(warning, 316);
            panel.getChildren().addAll(box, at(warning, 34, 266));
        }
        panel.getChildren().add(at(wrap(label("상대가 결과 화면에 있으면 '돌아오는 중'으로 표시되고 준비가 잠깁니다.", "p2p-help-small"), 340), 22, 326));
        return panel;
    }

    /** 세로 시안: 592×216 준비 상태 판. 두 사람이 한 줄에 나란히, 아이콘 칸 없이. */
    private Pane portraitPlayersPanel(boolean server) {
        Pane panel = at(panel(592, 216), 24, 528);
        panel.getChildren().add(at(label("준비 상태", "p2p-card-overline"), 24, 22));
        panel.getChildren().add(portraitPlayerRow("나 (" + (server ? "서버" : "클라이언트") + ")",
                flow.myReady() ? "준비 완료" : "대기 중", flow.myReady(), 24));
        panel.getChildren().add(portraitPlayerRow("상대 (" + (server ? "클라이언트" : "서버") + ")",
                !flow.peerInLobby() ? "돌아오는 중" : flow.peerReady() ? "준비 완료" : "대기 중",
                flow.peerInLobby() && flow.peerReady(), 304));
        latencyLabel = pill(latencyText(flow.latencyMs()), flow.lagging() ? "lag" : "ok");
        panel.getChildren().add(at(latencyLabel, 24, 140));
        panel.getChildren().add(at(wrap(label("상대 IP: " + flow.peerAddress(), "p2p-help-small"), 544), 24, 184));
        if (flow.lagging()) {
            Region box = place(new Region(), 158, 132, 410, 42);
            box.getStyleClass().add("p2p-lag-box");
            Label warning = label("연결이 느립니다. 네트워크 상태를 확인하세요.", "p2p-notice");
            warning.getStyleClass().addAll("error", "lag");
            wrap(warning, 386);
            panel.getChildren().addAll(box, at(warning, 170, 144));
        }
        panel.getChildren().add(at(wrap(label("상대가 결과 화면에 있으면 '돌아오는 중'으로 표시되고 준비가 잠깁니다.", "p2p-help-small"), 544), 24, 184));
        return panel;
    }

    private Pane portraitPlayerRow(String name, String state, boolean ready, double x) {
        Pane row = place(new Pane(), x, 52, 264, 72);
        row.getStyleClass().addAll("p2p-player-row", ready ? "ready" : "waiting");
        Label title = at(label(name, "p2p-player-name"), 10, 14);
        Label status = at(label(state, ready ? "p2p-player-ready" : "p2p-player-wait"), 10, 40);
        row.getChildren().addAll(title, status);
        return row;
    }

    private Pane playerRow(String name, String icon, String state, boolean ready, double y) {
        Pane row = place(new Pane(), 22, y, 340, 72);
        row.getStyleClass().addAll("p2p-player-row", ready ? "ready" : "waiting");
        Label slot = place(label(icon, "p2p-slot-small"), 8, 8, 52, 52);
        slot.setAlignment(Pos.CENTER);
        Label title = at(label(name, "p2p-player-name"), 74, 12);
        Label status = at(label(state, ready ? "p2p-player-ready" : "p2p-player-wait"), 74, 38);
        row.getChildren().addAll(slot, title, status);
        return row;
    }

    private static Label wrap(Label label, double width) {
        label.setWrapText(true);
        label.setPrefWidth(width);
        return label;
    }
}
