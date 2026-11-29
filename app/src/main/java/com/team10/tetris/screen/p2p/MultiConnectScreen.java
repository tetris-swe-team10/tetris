package com.team10.tetris.screen.p2p;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.team10.tetris.multi.MultiProtocol;
import com.team10.tetris.screen.p2p.MultiConnectFlow.Step;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;

/**
 * 다인 대전 첫 화면: 닉네임 → 방 만들기 / 방 들어가기(방장 IP 입력). 상태와 동작은 {@link MultiConnectFlow}에 있다.
 * P2P 접속 화면(V12 Wall Siege D1·D3)과 같은 부품·배치를 쓴다(960x640 시안 좌표, 창 크기에 맞춰 확대·축소).
 */
public final class MultiConnectScreen extends P2pScreen {

    private final MultiConnectFlow flow;
    private final Runnable onExit;
    private TextField focusField;

    public MultiConnectScreen(MultiConnectFlow flow, Runnable onExit) {
        this.flow = Objects.requireNonNull(flow);
        this.onExit = Objects.requireNonNull(onExit);
        flow.setOnChange(this::render);
        render();
    }

    /** 현재 단계 (테스트용). */
    Step step() {
        return flow.step();
    }

    @Override
    protected Node preferredFocus() {
        return focusField;
    }

    @Override
    protected List<Node> build() {
        focusField = null;
        if (flow.step() == Step.CHOOSE) return chooseView();
        if (flow.step() == Step.CONNECTING && flow.hosting()) return openingView();
        return joinView();
    }

    @Override
    protected void goBack() {
        if (flow.back()) onExit.run();
    }

    // ---- 첫 화면: 닉네임과 방 만들기 / 들어가기 ----

    private List<Node> chooseView() {
        List<Node> nodes = new ArrayList<>(heading("MULTI VERSUS · 도전 과제", "다인 대전",
                "같은 와이파이에서 " + MultiProtocol.MIN_PLAYERS + "~" + MultiProtocol.MAX_PLAYERS
                        + "명이 함께 대전합니다(2명은 P2P 대전). 한 사람이 방을 만들면 나머지는 방장 IP로 들어옵니다."));
        Pane namePanel = at(panel(848, 80), 56, 124);
        namePanel.getChildren().add(at(label("닉네임", "p2p-card-overline"), 22, 30));
        TextField name = new TextField(flow.name());
        name.setPromptText("최대 " + MultiProtocol.MAX_NAME_LENGTH + "자");
        name.getStyleClass().add("p2p-input");
        name.setTextFormatter(new TextFormatter<String>(change ->
                change.getControlNewText().length() <= MultiProtocol.MAX_NAME_LENGTH ? change : null));
        name.textProperty().addListener((observable, old, text) -> flow.setName(text));
        place(name, 100, 20, 320, 40);
        namePanel.getChildren().add(name);
        Label help = label("비워 두면 '플레이어'로 들어갑니다. 같은 이름이 있으면 뒤에 숫자가 붙습니다.", "p2p-help");
        namePanel.getChildren().add(at(help, 440, 32));
        nodes.add(namePanel);

        Button create = primary("방 만들기", () -> flow.createRoom(name.getText()));
        Button join = secondary("방 들어가기", () -> flow.chooseJoin(name.getText()));
        name.setOnAction(event -> create.requestFocus());
        nodes.add(at(choiceCard("● HOST", true, "방 만들기", "내 PC가 서버가 됩니다. 방장은 방식을 고르고 게임을 시작합니다.", "♛", create), 56, 220));
        nodes.add(at(choiceCard("GUEST", false, "방 들어가기", "방장 화면에 보이는 IP를 입력해 들어갑니다.", "⇄", join), 492, 220));
        if (!flow.notice().isEmpty()) {
            Label notice = label(flow.notice(), flow.noticeIsError() ? "p2p-notice" : "p2p-description");
            if (flow.noticeIsError()) notice.getStyleClass().add("error");
            notice.setWrapText(true);
            notice.setPrefWidth(640);
            nodes.add(at(notice, 56, 536));
        }
        nodes.add(guide(GUIDE));
        nodes.add(place(secondary("P2P 대전으로", this::goBack), 724, 548, 180, 44));
        focusField = name;
        return nodes;
    }

    private Pane choiceCard(String tag, boolean primaryTag, String title, String description, String icon, Button action) {
        Pane card = panel(412, 300);
        Label chip = label(tag, "p2p-tag");
        if (primaryTag) chip.getStyleClass().add("selected");
        place(chip, 22, 20, 96, 28);
        chip.setAlignment(Pos.CENTER);
        Label name = at(label(title, "p2p-card-title"), 22, 62);
        Label text = at(label(description, "p2p-card-description"), 22, 106);
        text.setWrapText(true);
        text.setPrefWidth(364);
        Label slot = place(label(icon, "p2p-slot-small"), 22, 152, 364, 64);
        slot.setAlignment(Pos.CENTER);
        action.getStyleClass().add("p2p-wide");
        place(action, 22, 232, 364, 48);
        card.getChildren().addAll(chip, name, text, slot, action);
        return card;
    }

    // ---- 방 여는 중 ----

    private List<Node> openingView() {
        List<Node> nodes = new ArrayList<>(heading("HOST · 방장", "방 만들기", "내 PC에 방을 열고 들어가는 중입니다."));
        Pane info = at(panel(560, 200), 56, 124);
        info.getChildren().add(at(label("진행 상태", "p2p-card-overline"), 26, 22));
        info.getChildren().add(at(pill("● " + flow.notice(), "waiting"), 26, 56));
        info.getChildren().add(at(label("포트 " + flow.port() + "을 사용합니다.", "p2p-help"), 26, 104));
        nodes.add(info);
        nodes.add(place(secondary("취소", this::goBack), 56, 348, 260, 48));
        nodes.add(guide("Esc 취소"));
        return nodes;
    }

    // ---- 방 들어가기 ----

    private List<Node> joinView() {
        boolean connecting = flow.step() == Step.CONNECTING;
        List<Node> nodes = new ArrayList<>(heading("GUEST · " + displayName(), "방 들어가기",
                "방장 화면에 보이는 IP를 입력하세요. 모든 PC가 같은 와이파이에 있어야 합니다."));
        Pane input = at(panel(560, 400), 56, 124);
        input.getChildren().add(at(label("방장 IP", "p2p-eyebrow"), 26, 22));
        TextField field = new TextField(flow.host());
        field.setPromptText("192.168.0.12");
        field.getStyleClass().add("p2p-input");
        field.setDisable(connecting);
        field.setOnAction(event -> flow.join(field.getText()));
        place(field, 26, 42, 504, 40);
        input.getChildren().add(field);
        input.getChildren().add(at(label("예: 192.168.0.12 · 방장의 대기실 화면 왼쪽 위에 보입니다.", "p2p-help"), 26, 88));
        input.getChildren().add(at(label("방 코드", "p2p-eyebrow"), 26, 114));
        TextField codeField = new TextField(flow.roomCode());
        codeField.setPromptText("숫자 6자리");
        codeField.getStyleClass().add("p2p-input");
        codeField.setDisable(connecting);
        codeField.textProperty().addListener((observable, before, after) -> flow.setRoomCode(after));
        codeField.setOnAction(event -> flow.join(field.getText()));
        place(codeField, 26, 134, 240, 36);
        input.getChildren().add(codeField);
        input.getChildren().add(at(label("방장 화면의 방 코드를 입력하세요.", "p2p-help"), 282, 144));
        List<String> hosts = flow.recentHosts();
        if (!connecting && !hosts.isEmpty()) {
            input.getChildren().add(at(label("최근 접속", "p2p-card-overline"), 26, 182));
            for (int i = 0; i < Math.min(P2pConnectScreen.RECENT_SHOWN, hosts.size()); i++) {
                String recent = hosts.get(i);
                Button row = chip(recent, i == 0, () -> flow.join(recent));
                row.getStyleClass().add("recent");
                place(row, 26, 204 + 42 * i, 504, 38);
                input.getChildren().add(row);
            }
        }
        Button connect = primary(connecting ? "들어가는 중…" : "들어가기", () -> flow.join(field.getText()));
        connect.setDisable(connecting);
        connect.getStyleClass().add("p2p-wide");
        // 최근 접속이 3개면 마지막 행이 y=326까지 차지하므로, 접속 버튼은 마지막 행 아래 12px 이상 띄운다.
        int shownRecent = connecting ? 0 : Math.min(P2pConnectScreen.RECENT_SHOWN, hosts.size());
        double connectY = Math.max(328, 204 + 42 * shownRecent - 4 + 12);
        input.getChildren().add(place(connect, 26, connectY, 504, 48));
        nodes.add(input);

        Pane status = at(panel(268, 400), 636, 124);
        status.getChildren().add(at(label("연결 상태", "p2p-card-overline"), 18, 18));
        if (connecting) {
            status.getChildren().add(at(pill("● " + flow.notice(), "waiting"), 18, 50));
        } else if (!flow.notice().isEmpty()) {
            Region box = place(new Region(), 18, 102, 228, 96);
            box.getStyleClass().add("p2p-error-box");
            Label text = label(flow.notice(), "p2p-notice");
            text.getStyleClass().add("error");
            text.setWrapText(true);
            place(text, 30, 112, 204, 80);
            status.getChildren().addAll(box, text);
        }
        Label help = label("방은 최대 " + MultiProtocol.MAX_PLAYERS + "명이고, 게임 중인 방에는 들어갈 수 없습니다.", "p2p-help");
        help.setWrapText(true);
        help.setPrefWidth(228);
        status.getChildren().add(at(help, 18, 222));
        status.getChildren().add(place(secondary(connecting ? "취소" : "뒤로", this::goBack), 18, 328, 228, 48));
        nodes.add(status);
        nodes.add(guide("Enter 들어가기  ·  Esc 뒤로"));
        focusField = connecting ? null : field;
        return nodes;
    }

    private String displayName() {
        String name = flow.name().strip();
        return name.isEmpty() ? "플레이어" : name;
    }
}
