package com.team10.tetris.screen.p2p;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusRule;
import com.team10.tetris.net.P2pRole;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Pos;
import javafx.util.Duration;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * P2P 대기실 화면. 서버는 대전 모드·난이도를 고르고, 클라이언트는 같은 설정을 본다.
 * 양쪽 모두 준비를 누르면 게임 화면으로 넘어간다. 상태와 동작은 {@link P2pLobbyFlow}에 있다.
 * 넓은 창에서는 설정 카드와 준비 카드를 나란히, 좁은 창에서는 세로로 쌓는다.
 */
public final class P2pLobbyScreen extends P2pScreen {

    private final P2pLobbyFlow flow;
    private Button readyButton;
    private Label latencyLabel;
    /** 지연 값은 1초마다 글자만 바꾼다(화면 전체를 다시 그리면 포커스가 바뀌므로). */
    private final Timeline latencyRefresh = new Timeline(new KeyFrame(Duration.seconds(1), event -> refreshLatency()));

    public P2pLobbyScreen(P2pLobbyFlow flow) {
        this.flow = Objects.requireNonNull(flow);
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
        VBox settings = server ? serverSettings() : clientSettings();
        VBox players = playersCard(server);
        String readyText = !flow.peerInLobby() ? "상대를 기다리는 중" : flow.myReady() ? "준비 취소" : "게임 시작 준비";
        readyButton = primary(readyText, flow::toggleReady);
        readyButton.setDisable(!flow.canToggleReady());

        List<Node> nodes = new ArrayList<>();
        nodes.add(heading(server ? "LOBBY · SERVER" : "LOBBY · CLIENT", "대기실", server
                ? "대전 방식을 고르고 준비를 누르세요. 두 사람 모두 준비되면 게임이 시작됩니다."
                : "서버가 고른 방식으로 대전합니다. 준비를 누르면 서버도 준비됐을 때 시작됩니다."));
        nodes.add(columns(settings, players));
        nodes.add(footer(secondary("나가기", this::goBack), readyButton));
        return nodes;
    }

    @Override
    protected void goBack() {
        flow.leave();
    }

    private VBox serverSettings() {
        FlowPane rules = new FlowPane();
        rules.getStyleClass().add("p2p-chips");
        for (VersusRule rule : VersusRule.values()) {
            String text = rule == VersusRule.TIME_LIMIT
                    ? rule.label() + " " + VersusConfig.DEFAULT_TIME_LIMIT_SECONDS + "초" : rule.label();
            rules.getChildren().add(chip(text, rule == flow.config().rule(), () -> flow.selectRule(rule)));
        }
        FlowPane difficulties = new FlowPane();
        difficulties.getStyleClass().add("p2p-chips");
        for (Difficulty difficulty : Difficulty.values()) {
            difficulties.getChildren().add(chip(difficulty.toString(), difficulty == flow.config().difficulty(),
                    () -> flow.selectDifficulty(difficulty)));
        }
        VBox card = new VBox(label("대전 모드", "p2p-card-overline"), rules,
                label("난이도 (두 사람 동일)", "p2p-card-overline"), difficulties);
        card.getStyleClass().add("p2p-card");
        return card;
    }

    private VBox clientSettings() {
        Label value = label(describe(flow.config()), "p2p-setting-value");
        Label hint = label("서버가 바꾸면 여기에 바로 반영됩니다.", "p2p-card-description");
        hint.setWrapText(true);
        VBox card = new VBox(label("대전 방식 (서버가 선택)", "p2p-card-overline"), value, hint);
        card.getStyleClass().add("p2p-card");
        return card;
    }

    private VBox playersCard(boolean server) {
        VBox card = new VBox(label("준비 상태", "p2p-card-overline"),
                playerRow("나 (" + (server ? "서버" : "클라이언트") + ")", flow.myReady() ? "준비 완료" : "대기 중",
                        flow.myReady(), true),
                playerRow("상대 (" + (server ? "클라이언트" : "서버") + ")",
                        !flow.peerInLobby() ? "돌아오는 중" :flow.peerReady() ? "준비 완료" : "대기 중",
                        flow.peerInLobby() && flow.peerReady(), false));
        latencyLabel = label(latencyText(flow.latencyMs()), "p2p-card-description");
        card.getChildren().add(latencyLabel);
        if (flow.lagging()) card.getChildren().add(notice("연결이 느립니다. 네트워크 상태를 확인하세요.", true));
        card.getStyleClass().addAll("p2p-card", "client-card");
        return card;
    }

    private HBox playerRow(String name, String state, boolean ready, boolean first) {
        Label badge = label(state, "p2p-badge");
        badge.getStyleClass().add(ready ? "ready" : "waiting");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox row = new HBox(label(name, "p2p-player-name"), spacer, badge);
        row.getStyleClass().add("p2p-player-row");
        if (first) row.getStyleClass().add("first");
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }
}
