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
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * P2P 대전 접속 화면: 첫 화면(서버/클라이언트 선택) → 서버 대기 / 클라이언트 접속 → 연결 완료.
 *
 * <p>상태와 동작은 {@link P2pConnectFlow}가 갖고, 이 클래스는 단계별 화면만 그린다.
 * 색·모양은 {@code p2p.css}에만 있고 여기서는 styleClass만 붙인다(임시 테마, 교체 쉬움).
 * 반응형: 창 크기에 맞춰 기준 글자 크기(1em) 하나만 바꾸고, 내용은 가운데 정렬, 좁은 창에서는 카드를 세로로 쌓는다.
 *
 * <p>키보드: 방향키·WASD 이동, Enter 선택, Esc 뒤로. IP 입력칸에서는 Enter가 접속이다.
 */
public final class P2pConnectScreen extends BorderPane {

    static final String GUIDE = "← → / ↑ ↓ 이동 · Enter 선택 · Esc 뒤로";

    /** 960x640 창에서의 기준 글자 크기(px). p2p.css의 1em이다. */
    static final double BASE_FONT_PX = 12;
    /** 이 너비보다 좁으면 카드를 세로로 쌓는다. */
    static final double STACK_BELOW_WIDTH = 720;

    private final P2pConnectFlow flow;
    private final Runnable onExit;
    private final VBox content = new VBox();
    private final StackPane centered = new StackPane(content);
    private final List<Button> navigation = new ArrayList<>();
    private TextField addressField;
    private boolean stacked;

    public P2pConnectScreen(P2pConnectFlow flow, Runnable onExit) {
        this.flow = Objects.requireNonNull(flow);
        this.onExit = Objects.requireNonNull(onExit);
        getStylesheets().add(Objects.requireNonNull(
                getClass().getResource("/com/team10/tetris/p2p.css")).toExternalForm());
        getStyleClass().add("p2p-screen");

        content.getStyleClass().add("p2p-content");
        content.setFillWidth(true);
        content.setMaxHeight(Region.USE_PREF_SIZE);
        centered.setAlignment(Pos.CENTER);
        centered.setMinWidth(0);
        ScrollPane scroll = new ScrollPane(centered);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setMinSize(0, 0);
        scroll.getStyleClass().add("p2p-scroll");
        scroll.viewportBoundsProperty().addListener((observable, old, bounds) -> applyWindowSize(bounds.getWidth(), bounds.getHeight()));
        setCenter(scroll);

        setFocusTraversable(true);
        // 버튼이 Enter·방향키를 먼저 소비하지 않도록 캡처 단계에서 처리한다. 입력칸 타이핑은 그대로 둔다.
        addEventFilter(KeyEvent.KEY_PRESSED, this::handleKey);
        flow.setOnChange(this::render);
        render();
    }

    /** 화면을 붙인 뒤 기본 포커스를 둔다. */
    public void focusDefault() {
        if (addressField != null && !addressField.isDisabled()) {
            addressField.requestFocus();
            addressField.end();
        } else {
            navigation.stream().filter(button -> !button.isDisabled()).findFirst()
                    .ifPresentOrElse(Button::requestFocus, this::requestFocus);
        }
    }

    /** 현재 단계 (테스트용). */
    Step step() {
        return flow.step();
    }

    /** 카드를 세로로 쌓았는지 (테스트용). */
    boolean stacked() {
        return stacked;
    }

    /** 창 크기 비율 (960x640 = 1, 0.9~1.6). */
    static double scaleFor(double width, double height) {
        return Math.max(0.9, Math.min(1.6, Math.min(width / 960, height / 640)));
    }

    /**
     * 창 크기에 맞춰 기준 글자 크기 하나만 바꾼다. p2p.css가 em 단위라 글자·여백·버튼이 함께 비례한다.
     * 색·모양은 건드리지 않으므로 테마 교체와 무관하다.
     */
    private void applyWindowSize(double width, double height) {
        if (width <= 0 || height <= 0) return;
        setStyle(String.format(java.util.Locale.ROOT, "-fx-font-size: %.2fpx;", BASE_FONT_PX * scaleFor(width, height)));
        centered.setMinHeight(height);
        boolean narrow = width < STACK_BELOW_WIDTH;
        if (narrow != stacked) {
            stacked = narrow;
            render();
        }
    }

    private void render() {
        navigation.clear();
        addressField = null;
        List<Node> children = switch (flow.step()) {
            case CHOOSE -> chooseView();
            case HOSTING -> hostingView();
            case CLIENT_INPUT, CONNECTING -> clientView();
            case CONNECTED -> connectedView();
        };
        content.getChildren().setAll(children);
        if (getScene() != null) focusDefault();
    }

    private List<Node> chooseView() {
        Button openServer = primary("서버 열기", flow::openServer);
        Button joinServer = primary("접속하기", flow::chooseClient);
        VBox server = card("server-card", "SERVER", "▣", "", "서버로 열기",
                "내 IP를 화면에 보여 주고 상대의 접속을 기다립니다.", openServer);
        VBox client = card("client-card", "CLIENT", "⇄", "client-accent", "클라이언트로 접속",
                "서버 화면에 보이는 IP를 입력해 접속합니다.", joinServer);
        // 넓으면 두 카드를 같은 너비로 나란히, 좁으면 세로로 쌓는다.
        GridPane cards = new GridPane();
        cards.getStyleClass().add("p2p-cards");
        int columns = stacked ? 1 : 2;
        for (int i = 0; i < columns; i++) {
            ColumnConstraints column = new ColumnConstraints();
            column.setPercentWidth(100.0 / columns);
            column.setHgrow(Priority.ALWAYS);
            cards.getColumnConstraints().add(column);
        }
        cards.add(server, 0, 0);
        cards.add(client, stacked ? 0 : 1, stacked ? 1 : 0);
        server.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        client.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);

        List<Node> nodes = new ArrayList<>(heading("P2P VERSUS", "P2P 대전",
                "같은 와이파이의 두 PC를 연결합니다. 한 사람이 먼저 서버를 열어 주세요."));
        addNotice(nodes);
        nodes.add(cards);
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

        List<Node> nodes = new ArrayList<>(heading("SERVER", "상대를 기다리는 중",
                "아래 주소를 상대에게 알려 주세요. 상대가 접속하면 자동으로 넘어갑니다."));
        nodes.add(info);
        nodes.add(status("CONNECTING", "접속 대기 중…", false));
        nodes.add(footer(secondary("취소", this::goBack), null));
        return nodes;
    }

    private List<Node> clientView() {
        boolean connecting = flow.step() == Step.CONNECTING;
        addressField = new TextField(flow.host());
        addressField.setPromptText("192.168.0.12");
        addressField.getStyleClass().add("p2p-input");
        addressField.setDisable(connecting);
        addressField.setOnAction(event -> flow.connect(addressField.getText()));
        VBox input = new VBox(label("서버 IP", "p2p-card-overline"), addressField);
        input.getStyleClass().addAll("p2p-card", "client-card");

        List<Node> nodes = new ArrayList<>(heading("CLIENT", "서버에 접속",
                "서버 화면에 보이는 IP를 입력하세요. 두 PC가 같은 와이파이에 있어야 합니다."));
        nodes.add(input);
        if (connecting) {
            nodes.add(status("CONNECTING", flow.notice(), false));
        } else if (!flow.notice().isEmpty()) {
            nodes.add(status("실패", flow.notice(), true));
        }
        Button connect = primary(connecting ? "접속 중…" : "접속", () -> flow.connect(addressField.getText()));
        connect.setDisable(connecting);
        nodes.add(footer(secondary(connecting ? "취소" : "뒤로", this::goBack), connect));
        return nodes;
    }

    private List<Node> connectedView() {
        String roleText = flow.role() == P2pRole.SERVER ? "서버" : "클라이언트";
        VBox done = card("ok-card", "CONNECTED", "✓", "ok-accent", "연결 완료",
                "대기실(모드 선택·준비)은 다음 단계에서 이 화면을 대신합니다.", null);
        List<Node> nodes = new ArrayList<>(heading("CONNECTED", "연결되었습니다",
                "내 역할: " + roleText + (flow.role() == P2pRole.CLIENT ? " · 서버: " + flow.host() : "")));
        nodes.add(done);
        nodes.add(footer(secondary("연결 끊기", flow::disconnect), null));
        return nodes;
    }

    private List<Node> heading(String eyebrow, String title, String description) {
        Label descriptionLabel = label(description, "p2p-description");
        descriptionLabel.setWrapText(true);
        VBox heading = new VBox(label(eyebrow, "p2p-eyebrow"), label(title, "p2p-title"), descriptionLabel);
        heading.getStyleClass().add("p2p-heading");
        return List.of(heading);
    }

    private void addNotice(List<Node> nodes) {
        if (flow.notice().isEmpty()) return;
        Label notice = label(flow.notice(), "p2p-notice");
        notice.setWrapText(true);
        if (flow.noticeIsError()) notice.getStyleClass().add("error");
        nodes.add(notice);
    }

    private HBox status(String badgeText, String message, boolean error) {
        Label badge = label(badgeText, "p2p-badge");
        Label text = label(message, "p2p-notice");
        text.setWrapText(true);
        if (error) {
            badge.getStyleClass().add("error");
            text.getStyleClass().add("error");
        }
        HBox row = new HBox(badge, text);
        row.getStyleClass().add("p2p-status");
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private VBox card(String kind, String overline, String icon, String iconAccent, String title,
            String description, Button action) {
        Label iconLabel = label(icon, "p2p-card-icon");
        if (!iconAccent.isEmpty()) iconLabel.getStyleClass().add(iconAccent);
        Label descriptionLabel = label(description, "p2p-card-description");
        descriptionLabel.setWrapText(true);
        VBox card = new VBox(label(overline, "p2p-card-overline"), iconLabel, label(title, "p2p-card-title"),
                descriptionLabel);
        if (action != null) {
            Region spacer = new Region();
            VBox.setVgrow(spacer, Priority.ALWAYS);
            action.setMaxWidth(Double.MAX_VALUE);
            card.getChildren().addAll(spacer, action);
        }
        card.getStyleClass().addAll("p2p-card", kind);
        return card;
    }

    private HBox footer(Button left, Button right) {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Label guide = label(GUIDE, "p2p-guide");
        guide.setWrapText(true);
        guide.setMinWidth(0);
        HBox row = right == null ? new HBox(left, spacer, guide) : new HBox(left, spacer, guide, right);
        row.getStyleClass().add("p2p-footer");
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private Button primary(String text, Runnable action) {
        return button(text, "p2p-primary-button", action);
    }

    private Button secondary(String text, Runnable action) {
        return button(text, "p2p-secondary-button", action);
    }

    private Button button(String text, String styleClass, Runnable action) {
        Button button = new Button(text);
        button.getStyleClass().add(styleClass);
        button.setOnAction(event -> action.run());
        navigation.add(button);
        return button;
    }

    private static Label label(String text, String styleClass) {
        Label label = new Label(text);
        label.getStyleClass().add(styleClass);
        return label;
    }

    private void goBack() {
        if (flow.back()) onExit.run();
    }

    private void handleKey(KeyEvent event) {
        KeyCode code = event.getCode();
        boolean typing = getScene() != null && getScene().getFocusOwner() instanceof TextField;
        if (code == KeyCode.ESCAPE) {
            goBack();
            event.consume();
            return;
        }
        if (typing) {
            if (code == KeyCode.DOWN) {
                moveFocus(0);
                event.consume();
            }
            return;
        }
        switch (code) {
            case LEFT, UP, A, W -> moveFocus(-1);
            case RIGHT, DOWN, D, S -> moveFocus(1);
            case ENTER -> fireFocused();
            default -> {
                return;
            }
        }
        event.consume();
    }

    /** 이동 가능한 버튼 사이에서 포커스를 옮긴다. delta가 0이면 첫 버튼. */
    private void moveFocus(int delta) {
        List<Button> enabled = navigation.stream().filter(button -> !button.isDisabled()).toList();
        if (enabled.isEmpty()) return;
        Node owner = getScene() == null ? null : getScene().getFocusOwner();
        int current = enabled.indexOf(owner);
        int next = delta == 0 || current < 0 ? 0 : Math.floorMod(current + delta, enabled.size());
        enabled.get(next).requestFocus();
    }

    private void fireFocused() {
        if (getScene() != null && getScene().getFocusOwner() instanceof Button button && navigation.contains(button)) {
            button.fire();
        }
    }
}
