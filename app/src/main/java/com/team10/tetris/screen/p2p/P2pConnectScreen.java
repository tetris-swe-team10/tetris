package com.team10.tetris.screen.p2p;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.team10.tetris.net.LocalAddresses;
import com.team10.tetris.net.LocalAddresses.LocalAddress;
import com.team10.tetris.net.P2pRole;
import com.team10.tetris.screen.p2p.P2pConnectFlow.Step;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

/**
 * P2P 대전 접속 화면: 첫 화면(서버/클라이언트 선택) → 서버 대기 / 클라이언트 접속 → 연결 완료.
 * V12 Wall Siege D1~D3 시안(960x640)을 창 크기에 맞춰 확대·축소한다.
 *
 * <p>상태와 동작은 {@link P2pConnectFlow}가 갖고, 이 클래스는 단계별 화면만 그린다.
 * 테마·배치·키보드는 {@link P2pScreen} 공용 부품을 쓴다. IP 입력칸에서는 Enter가 접속이다.
 */
public final class P2pConnectScreen extends P2pScreen {

    /** 접속 화면에 보여 주는 최근 주소의 최대 개수(시안의 칸 수). 저장은 그대로 5개까지 한다. */
    static final int RECENT_SHOWN = 3;

    private final P2pConnectFlow flow;
    private final Runnable onExit;
    private TextField addressField;
    private Runnable onMultiVersus;

    public P2pConnectScreen(P2pConnectFlow flow, Runnable onExit) {
        this.flow = Objects.requireNonNull(flow);
        this.onExit = Objects.requireNonNull(onExit);
        flow.setOnChange(this::render);
        render();
    }

    /**
     * 첫 화면에 3~4명이 하는 다인 대전(도전 과제, 시연용 브랜치) 입구를 보여 준다. null이면 보여 주지 않는다.
     * 1:1 P2P 흐름은 바뀌지 않는다.
     */
    public void setOnMultiVersus(Runnable onMultiVersus) {
        this.onMultiVersus = onMultiVersus;
        render();
    }

        /** 현재 단계 (테스트용). */
    Step step() {
        return flow.step();
    }

    @Override
    protected Node preferredFocus() {
        return addressField;
    }

    @Override
    protected List<Node> build() {
        addressField = null;
        return switch (flow.step()) {
            case CHOOSE -> chooseView();
            case HOSTING -> hostingView();
            case CLIENT_INPUT, CONNECTING -> clientView();
            case CONNECTED -> connectedView();
        };
    }

    @Override
    protected void goBack() {
        if (flow.back()) onExit.run();
    }

    // ---- D1 첫 화면 ----

    private List<Node> chooseView() {
        List<Node> nodes = new ArrayList<>(heading("P2P VERSUS", "P2P 대전",
                "같은 와이파이의 두 PC를 연결합니다. 한 사람이 먼저 서버를 열어 주세요."));
        Button openServer = primary("서버 열기", flow::openServer);
        Button joinServer = secondary("접속하기", flow::chooseClient);
        if (portrait()) {
            nodes.add(at(choiceCard("● SERVER", true, "서버로 열기", "내 IP를 화면에 보여 주고 상대의 접속을 기다립니다.", "▣", openServer), 24, 116));
            nodes.add(at(choiceCard("CLIENT", false, "클라이언트로 접속", "서버 화면에 보이는 IP를 입력해 접속합니다.", "⇄", joinServer), 24, 456));
        } else {
            nodes.add(at(choiceCard("● SERVER", true, "서버로 열기", "내 IP를 화면에 보여 주고 상대의 접속을 기다립니다.", "▣", openServer), 56, 124));
            nodes.add(at(choiceCard("CLIENT", false, "클라이언트로 접속", "서버 화면에 보이는 IP를 입력해 접속합니다.", "⇄", joinServer), 492, 124));
        }
        if (!flow.notice().isEmpty()) {
            Label notice = label(flow.notice(), flow.noticeIsError() ? "p2p-notice" : "p2p-description");
            if (flow.noticeIsError()) notice.getStyleClass().add("error");
            notice.setWrapText(true);
            notice.setPrefWidth(portrait() ? 592 : (onMultiVersus == null ? 600 : 440));
            nodes.add(at(notice, portrait() ? 24 : 56, portrait() ? 796 : 536));
        }
        nodes.add(guide(GUIDE));
        if (onMultiVersus != null) {
            Runnable openMulti = onMultiVersus;
            nodes.add(portrait() ? place(secondary("다인 대전 (3~4명) ▶", openMulti::run), 224, 838, 200, 44)
                    : place(secondary("다인 대전 (3~4명) ▶", openMulti::run), 512, 548, 200, 44));
        }
        nodes.add(portrait() ? place(secondary("시작 화면으로", this::goBack), 436, 838, 180, 44)
                : place(secondary("시작 화면으로", this::goBack), 724, 548, 180, 44));
        return nodes;
    }

    private Pane choiceCard(String tag, boolean primaryTag, String title, String description, String icon, Button action) {
        if (portrait()) return portraitChoiceCard(tag, primaryTag, title, description, icon, action);
        Pane card = panel(412, 400);
        Label chip = label(tag, "p2p-tag");
        if (primaryTag) chip.getStyleClass().add("selected");
        place(chip, 22, 20, 96, 28);
        chip.setAlignment(Pos.CENTER);
        Label name = at(label(title, "p2p-card-title"), 22, 68);
        Label text = at(label(description, "p2p-card-description"), 22, 114);
        text.setWrapText(true);
        text.setPrefWidth(364);
        Label slot = place(label(icon, "p2p-slot"), 22, 168, 364, 130);
        slot.setAlignment(Pos.CENTER);
        action.getStyleClass().add("p2p-wide");
        place(action, 22, 326, 364, 48);
        card.getChildren().addAll(chip, name, text, slot, action);
        return card;
    }

    /** 세로 시안(I-P9): 592×328 카드 두 장을 위아래로 쌓는다. */
    private Pane portraitChoiceCard(String tag, boolean primaryTag, String title, String description, String icon, Button action) {
        Pane card = panel(592, 328);
        Label chip = label(tag, "p2p-tag");
        if (primaryTag) chip.getStyleClass().add("selected");
        place(chip, 24, 22, 96, 28);
        chip.setAlignment(Pos.CENTER);
        Label name = at(label(title, "p2p-card-title"), 24, 70);
        Label text = at(wrap(label(description, "p2p-card-description"), 544), 24, 116);
        Label slot = place(label(icon, "p2p-slot"), 24, 150, 544, 90);
        slot.setAlignment(Pos.CENTER);
        action.getStyleClass().add("p2p-wide");
        place(action, 24, 256, 544, 48);
        card.getChildren().addAll(chip, name, text, slot, action);
        return card;
    }

    // ---- D2 서버 대기 ----

    private List<Node> hostingView() {
        List<Node> nodes = new ArrayList<>(heading("SERVER · 내 역할: 서버", "서버 열기",
                "아래 주소를 상대에게 알려 주세요. 상대가 접속하면 자동으로 넘어갑니다."));
        List<LocalAddress> addresses = LocalAddresses.ipv4();
        boolean tall = portrait();
        double left = tall ? 28 : 26;
        Pane info = tall ? at(panel(592, 300), 24, 116) : at(panel(560, 300), 56, 124);
        info.getChildren().add(at(label("내 IP 주소", "p2p-card-overline"), left, tall ? 24 : 22));
        info.getChildren().add(at(label(addresses.isEmpty() ? "주소 확인 실패" : addresses.get(0).address(), "p2p-ip"), left, tall ? 48 : 46));
        double y = tall ? 138 : 136;
        if (addresses.isEmpty()) {
            info.getChildren().add(at(label("명령 프롬프트에서 ipconfig로 IPv4 주소를 확인하세요.", "p2p-ip-extra"), left, y));
        } else {
            info.getChildren().add(at(label(addresses.get(0).deviceName() + " · 포트 " + flow.hostingPort(), "p2p-ip-extra"), left, y));
            for (LocalAddress other : addresses.subList(1, Math.min(addresses.size(), 3))) {
                y += 20;
                info.getChildren().add(at(label("다른 주소: " + other.address() + " (" + other.deviceName() + ")", "p2p-ip-extra"), left, y));
            }
        }
        info.getChildren().add(place(new Region(), left, tall ? 180 : 178, tall ? 536 : 504, 1));
        info.getChildren().get(info.getChildren().size() - 1).getStyleClass().add("p2p-divider");
        info.getChildren().add(at(label("명령 프롬프트에서 ipconfig로 IPv4 주소를 확인하세요.", "p2p-notice"), left, tall ? 198 : 196));
        info.getChildren().add(at(pill("● 접속 대기 중…", "waiting"), left, tall ? 240 : 238));
        nodes.add(info);

        if (tall) {
            // I-P10: 진행 상태 세 단계를 가로 한 줄로
            Pane steps = at(panel(592, 116), 24, 428);
            steps.getChildren().add(at(label("진행 상태", "p2p-card-overline"), 20, 20));
            stepAcross(steps, 20, "서버 열기", "완료", 2);
            stepAcross(steps, 210, "상대 접속", "대기 중", 1);
            stepAcross(steps, 400, "대기실 이동", "—", 0);
            nodes.add(steps);
            nodes.add(place(secondary("취소", this::goBack), 24, 560, 592, 48));
        } else {
            Pane steps = at(panel(268, 300), 636, 124);
            steps.getChildren().add(at(label("진행 상태", "p2p-card-overline"), 18, 18));
            step(steps, 58, "서버 열기", "완료", 2);
            step(steps, 130, "상대 접속", "대기 중", 1);
            step(steps, 202, "대기실 이동", "—", 0);
            nodes.add(steps);

            nodes.add(place(secondary("취소", this::goBack), 56, 448, 260, 48));
        }
        nodes.add(guide("Esc 취소  ·  상대가 접속하면 대기실로 자동 이동"));
        return nodes;
    }

    /** 진행 단계 한 줄: state 2 완료(붉은 원), 1 진행 중(금색 테두리), 0 아직(어두운 테두리). */
    private static void step(Pane parent, double y, String title, String state, int status) {
        Circle circle = new Circle(29, y + 11, 11);
        circle.setFill(status == 2 ? Color.web("#8e2418") : Color.web("#0e0a08"));
        circle.setStroke(status == 0 ? Color.web("#6a5240") : Color.web("#e0b060"));
        circle.setStrokeWidth(2);
        Label name = at(label(title, "p2p-step-title"), 52, y);
        Label text = at(label(state, status == 1 ? "p2p-step-active" : "p2p-step-state"), 52, y + 22);
        parent.getChildren().addAll(circle, name, text);
    }

    /** 세로 시안의 진행 단계: 원(22×22)이 왼쪽 x에, 제목과 상태가 그 오른쪽에 놓인다. */
    private static void stepAcross(Pane parent, double x, String title, String state, int status) {
        Circle circle = new Circle(x + 11, 67, 11);
        circle.setFill(status == 2 ? Color.web("#8e2418") : Color.web("#0e0a08"));
        circle.setStroke(status == 0 ? Color.web("#6a5240") : Color.web("#e0b060"));
        circle.setStrokeWidth(2);
        Label name = at(label(title, "p2p-step-title"), x + 34, 56);
        Label text = at(label(state, status == 1 ? "p2p-step-active" : "p2p-step-state"), x + 34, 78);
        parent.getChildren().addAll(circle, name, text);
    }

    // ---- D3 클라이언트 접속 ----

    private List<Node> clientView() {
        boolean connecting = flow.step() == Step.CONNECTING;
        List<Node> nodes = new ArrayList<>(heading("CLIENT · 내 역할: 클라이언트", "서버에 접속",
                "서버 화면에 보이는 IP를 입력하세요. 두 PC가 같은 와이파이에 있어야 합니다."));
        boolean tall = portrait();
        double left = tall ? 28 : 26, fieldWidth = tall ? 536 : 504;
        Pane input = tall ? at(panel(592, 400), 24, 116) : at(panel(560, 400), 56, 124);
        input.getChildren().add(at(label("서버 IP", "p2p-eyebrow"), left, tall ? 24 : 22));
        TextField field = new TextField(flow.host());
        field.textProperty().addListener((observable, before, draft) -> flow.updateHostDraft(draft));
        field.setPromptText("192.168.0.12");
        field.getStyleClass().add("p2p-input");
        field.setDisable(connecting);
        field.setOnAction(event -> flow.connect(field.getText()));
        place(field, left, tall ? 44 : 42, fieldWidth, 40);
        input.getChildren().add(field);
        input.getChildren().add(at(label("IP 주소 형식이 올바르지 않으면 예: 192.168.0.12 처럼 안내합니다.", "p2p-help"), left, tall ? 96 : 94));
        double recentTop = tall ? 136 : 134, rowTop = tall ? 162 : 160, rowPitch = tall ? 52 : 52;
        if (!connecting && !flow.recentHosts().isEmpty()) {
            // 최근 접속 주소 (P-8). 누르면 바로 그 주소로 접속한다.
            input.getChildren().add(at(label("최근 접속", "p2p-card-overline"), left, recentTop));
            List<String> hosts = flow.recentHosts();
            for (int i = 0; i < Math.min(RECENT_SHOWN, hosts.size()); i++) {
                String recentHost = hosts.get(i);
                Button row = chip(recentHost, i == 0, () -> flow.connect(recentHost));
                row.getStyleClass().add("recent");
                place(row, left, rowTop + rowPitch * i, fieldWidth, 44);
                input.getChildren().add(row);
                if (i == 0) {
                    Label last = label("마지막 접속", "p2p-help");
                    last.setMouseTransparent(true);
                    last.setPrefWidth(120);
                    last.setAlignment(Pos.CENTER_RIGHT);
                    input.getChildren().add(at(last, left + fieldWidth - 14 - 120, rowTop + 13));
                }
            }
        }
        Button connect = primary(connecting ? "접속 중…" : tall ? "접속하기" : "접속", () -> flow.connect(field.getText()));
        connect.setDisable(connecting);
        connect.getStyleClass().add("p2p-wide");
        input.getChildren().add(place(connect, left, 328 + (tall ? 2 : 0), fieldWidth, 48));
        nodes.add(input);

        Pane status = tall ? at(panel(592, 284), 24, 528) : at(panel(268, 400), 636, 124);
        double statusLeft = tall ? 20 : 18, statusWidth = tall ? 552 : 228;
        status.getChildren().add(at(label("연결 상태", "p2p-card-overline"), statusLeft, tall ? 20 : 18));
        if (connecting) {
            status.getChildren().add(at(pill("● " + flow.notice(), "waiting"), statusLeft, tall ? 52 : 50));
        } else if (!flow.notice().isEmpty()) {
            Region box = place(new Region(), statusLeft, tall ? 96 : 102, statusWidth, tall ? 60 : 96);
            box.getStyleClass().add("p2p-error-box");
            Label text = label(flow.notice(), "p2p-notice");
            text.getStyleClass().add("error");
            text.setWrapText(true);
            place(text, statusLeft + 12, tall ? 106 : 112, statusWidth - 24, tall ? 44 : 80);
            status.getChildren().addAll(box, text);
        }
        status.getChildren().add(at(wrap(label("최근 IP는 접속에 성공한 서버만 최대 5개 저장합니다.", "p2p-help"), statusWidth), statusLeft, tall ? 172 : 222));
        Button back = secondary(connecting ? "취소" : "뒤로", this::goBack);
        status.getChildren().add(place(back, statusLeft, tall ? 216 : 328, statusWidth, 48));
        nodes.add(status);
        addressField = field;
        return nodes;
    }

    // ---- 연결 완료 ----

    /** 연결 완료 직후 대기실로 넘어가기 전까지 잠깐 보이는 화면. */
    private List<Node> connectedView() {
        String roleText = flow.role() == P2pRole.SERVER ? "서버" : "클라이언트";
        List<Node> nodes = new ArrayList<>(heading("CONNECTED", "연결되었습니다",
                "내 역할: " + roleText + (flow.role() == P2pRole.CLIENT ? " · 서버: " + flow.host() : "")));
        Pane done = at(panel(560, 200), 56, 124);
        done.getChildren().add(at(label("✓", "p2p-card-icon"), 26, 22));
        done.getChildren().add(at(label("연결 완료", "p2p-card-title"), 26, 78));
        done.getChildren().add(at(label("대기실로 이동합니다.", "p2p-card-description"), 26, 128));
        nodes.add(done);
        nodes.add(place(secondary("연결 끊기", flow::disconnect), 56, 360, 260, 48));
        nodes.add(guide(GUIDE));
        return nodes;
    }

    private static Label wrap(Label label, double width) {
        label.setWrapText(true);
        label.setPrefWidth(width);
        return label;
    }
}
