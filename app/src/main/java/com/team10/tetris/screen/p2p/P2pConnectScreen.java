package com.team10.tetris.screen.p2p;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.team10.tetris.net.LocalAddresses;
import com.team10.tetris.net.LocalAddresses.LocalAddress;
import com.team10.tetris.net.P2pRole;
import com.team10.tetris.screen.p2p.P2pConnectFlow.Step;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;

/**
 * P2P 대전 접속 화면: 첫 화면(서버/클라이언트 선택) → 서버 대기 / 클라이언트 접속 → 연결 완료.
 *
 * <p>상태와 동작은 {@link P2pConnectFlow}가 갖고, 이 클래스는 단계별 화면만 그린다.
 * 테마·반응형·키보드는 {@link P2pScreen} 공용 부품을 쓴다. IP 입력칸에서는 Enter가 접속이다.
 */
public final class P2pConnectScreen extends P2pScreen {

    private final P2pConnectFlow flow;
    private final Runnable onExit;
    private TextField addressField;

    public P2pConnectScreen(P2pConnectFlow flow, Runnable onExit) {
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

    private List<Node> chooseView() {
        Button openServer = primary("서버 열기", flow::openServer);
        Button joinServer = primary("접속하기", flow::chooseClient);
        VBox server = card("server-card", "SERVER", "▣", "", "서버로 열기",
                "내 IP를 화면에 보여 주고 상대의 접속을 기다립니다.", openServer);
        VBox client = card("client-card", "CLIENT", "⇄", "client-accent", "클라이언트로 접속",
                "서버 화면에 보이는 IP를 입력해 접속합니다.", joinServer);

        List<Node> nodes = new ArrayList<>();
        nodes.add(heading("P2P VERSUS", "P2P 대전",
                "같은 와이파이의 두 PC를 연결합니다. 한 사람이 먼저 서버를 열어 주세요."));
        if (!flow.notice().isEmpty()) nodes.add(notice(flow.notice(), flow.noticeIsError()));
        nodes.add(columns(server, client));
        nodes.add(footer(secondary("시작 화면으로", this::goBack), null));
        return nodes;
    }

    private List<Node> hostingView() {
        List<LocalAddress> addresses = LocalAddresses.ipv4();
        Label ip = label(addresses.isEmpty() ? "주소 확인 실패" : addresses.get(0).address(), "p2p-ip");
        VBox info = new VBox(label("내 IP 주소", "p2p-card-overline"), ip);
        if (addresses.isEmpty()) {
            info.getChildren().add(label("명령 프롬프트에서 ipconfig로 IPv4 주소를 확인하세요.", "p2p-ip-extra"));
        } else {
            info.getChildren().add(label(addresses.get(0).deviceName() + " · 포트 " + flow.hostingPort(), "p2p-ip-extra"));
            for (LocalAddress other : addresses.subList(1, addresses.size())) {
                info.getChildren().add(label("다른 주소: " + other.address() + " (" + other.deviceName() + ")", "p2p-ip-extra"));
            }
        }
        info.getStyleClass().add("p2p-card");

        return List.of(
                heading("SERVER", "상대를 기다리는 중", "아래 주소를 상대에게 알려 주세요. 상대가 접속하면 자동으로 넘어갑니다."),
                info,
                status("CONNECTING", "접속 대기 중…", false),
                footer(secondary("취소", this::goBack), null));
    }

    private List<Node> clientView() {
        boolean connecting = flow.step() == Step.CONNECTING;
        TextField field = new TextField(flow.host());
        field.setPromptText("192.168.0.12");
        field.getStyleClass().add("p2p-input");
        field.setDisable(connecting);
        field.setOnAction(event -> flow.connect(field.getText()));
        VBox input = new VBox(label("서버 IP", "p2p-card-overline"), field);
        input.getStyleClass().addAll("p2p-card", "client-card");
        if (!connecting && !flow.recentHosts().isEmpty()) {
            // 최근 접속 주소 (P-8). 누르면 바로 그 주소로 접속한다.
            FlowPane recent = new FlowPane();
            recent.getStyleClass().add("p2p-chips");
            for (String recentHost : flow.recentHosts()) {
                recent.getChildren().add(chip(recentHost, false, () -> flow.connect(recentHost)));
            }
            input.getChildren().addAll(label("최근 접속", "p2p-card-overline"), recent);
        }

        List<Node> nodes = new ArrayList<>();
        nodes.add(heading("CLIENT", "서버에 접속",
                "서버 화면에 보이는 IP를 입력하세요. 두 PC가 같은 와이파이에 있어야 합니다."));
        nodes.add(input);
        if (connecting) {
            nodes.add(status("CONNECTING", flow.notice(), false));
        } else if (!flow.notice().isEmpty()) {
            nodes.add(status("실패", flow.notice(), true));
        }
        Button connect = primary(connecting ? "접속 중…" : "접속", () -> flow.connect(field.getText()));
        connect.setDisable(connecting);
        nodes.add(footer(secondary(connecting ? "취소" : "뒤로", this::goBack), connect));
        addressField = field;
        return nodes;
    }

    /** 연결 완료 직후 대기실로 넘어가기 전까지 잠깐 보이는 화면. */
    private List<Node> connectedView() {
        String roleText = flow.role() == P2pRole.SERVER ? "서버" : "클라이언트";
        VBox done = card("ok-card", "CONNECTED", "✓", "ok-accent", "연결 완료", "대기실로 이동합니다.", null);
        return List.of(
                heading("CONNECTED", "연결되었습니다",
                        "내 역할: " + roleText + (flow.role() == P2pRole.CLIENT ? " · 서버: " + flow.host() : "")),
                done,
                footer(secondary("연결 끊기", flow::disconnect), null));
    }
}
