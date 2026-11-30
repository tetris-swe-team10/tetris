package com.team10.tetris.screen.p2p;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.team10.tetris.ui.AppFonts;
import com.team10.tetris.ui.DesignStage;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

/**
 * P2P 화면(접속·대기실·임시 게임)이 함께 쓰는 공용 부품: 테마 CSS, 시안 좌표 배치, 키보드 조작, 화면 조각.
 *
 * <p>V12 Wall Siege D1~D4 시안(960x640)의 좌표를 그대로 쓰고 창 크기에 맞춰 통째로 줄이고 늘린다. 스크롤을 쓰지 않는다.
 * 하위 화면은 {@link #build()}에서 {@link #at}·{@link #size}로 위치를 정한 노드를 돌려준다.
 *
 * <p>테마: 색·모양은 {@code p2p.css}에만 있고 코드는 styleClass만 붙인다.
 *
 * <p>키보드: 방향키·WASD 이동, Enter 선택, Esc 뒤로. 입력칸에서는 타이핑을 방해하지 않는다.
 */
abstract class P2pScreen extends BorderPane {

    static final String GUIDE = "← → / ↑ ↓ 이동  ·  Enter 선택  ·  Esc 뒤로";

    private static final String DISPLAY_FONT = "-fx-font-family: 'Black Han Sans';";
    private static final java.util.Set<String> DISPLAY_LABELS =
            java.util.Set.of("p2p-title", "p2p-card-title", "p2p-ip", "p2p-setting-value", "p2p-player-name");

    private final Pane layer;
    private final DesignStage stage = new DesignStage();
    private final List<Button> navigation = new ArrayList<>();
    private boolean portrait;

    P2pScreen() {
        AppFonts.apply(this);
        getStylesheets().add(Objects.requireNonNull(
                P2pScreen.class.getResource("/com/team10/tetris/p2p.css")).toExternalForm());
        getStyleClass().add("p2p-screen");

        Region wall = new Region();
        wall.getStyleClass().add("p2p-wall");
        Region dim = new Region();
        dim.getStyleClass().add("p2p-dim");
        stage.fullBleed(wall);
        stage.fullBleed(dim);
        layer = stage.layer();
        setCenter(stage);

        // 창이 세로(너비 < 높이)로 바뀌면 Final v2 세로 시안(640×900) 배치로 다시 그린다.
        javafx.beans.value.ChangeListener<Number> reshape = (observable, before, after) -> {
            boolean wantPortrait = getWidth() > 0 && getWidth() < getHeight();
            if (wantPortrait == portrait) return;
            portrait = wantPortrait;
            stage.setDesignSize(wantPortrait ? 640 : DesignStage.WIDTH, wantPortrait ? 900 : DesignStage.HEIGHT);
            render();
        };
        widthProperty().addListener(reshape);
        heightProperty().addListener(reshape);

        setFocusTraversable(true);
        // 버튼이 Enter·방향키를 먼저 소비하지 않도록 캡처 단계에서 처리한다.
        addEventFilter(KeyEvent.KEY_PRESSED, this::handleKey);
    }

    /** 세로 배치(Final v2, 640×900)인지. {@link #build()}가 배치를 고를 때 쓴다. */
    protected final boolean portrait() {
        return portrait;
    }

    /** 현재 상태로 화면 조각을 만든다. 버튼은 {@link #primary}/{@link #secondary}/{@link #chip}으로 만들어야 키보드 이동에 포함된다. */
    protected abstract List<Node> build();

    /** Esc·뒤로 버튼. */
    protected abstract void goBack();

    /** 글자를 입력 중이 아닐 때 화면이 따로 처리할 키. 처리했으면 true. */
    protected boolean onExtraKey(KeyEvent event) {
        return false;
    }

    /** 화면을 그린 뒤 먼저 포커스를 줄 노드. 없으면 첫 버튼. */
    protected Node preferredFocus() {
        return null;
    }

    /** 현재 상태로 다시 그린다. */
    protected final void render() {
        navigation.clear();
        // 채팅 입력 중에 상대가 준비를 바꿔 다시 그려도 입력칸 포커스를 유지한다.
        Node owner = getScene() == null ? null : getScene().getFocusOwner();
        boolean typingChat = owner instanceof TextField field && field.getProperties().containsKey("chat");
        layer.getChildren().setAll(build());
        if (getScene() == null) return;
        if (typingChat) {
            Node input = owner.getScene() == getScene() ? owner : layer.lookup(".chat-input");
            if (input instanceof TextField field) {
                focusText(field);
                return;
            }
        }
        focusDefault();
    }

    /** 화면을 붙인 뒤 기본 포커스를 둔다. */
    public void focusDefault() {
        Node preferred = preferredFocus();
        if (preferred != null && !preferred.isDisabled()) {
            if (preferred instanceof TextField field) focusText(field);
            else preferred.requestFocus();
            return;
        }
        navigation.stream().filter(button -> !button.isDisabled()).findFirst()
                .ifPresentOrElse(Button::requestFocus, this::requestFocus);
    }

    /**
     * 입력칸에 포커스를 주고 커서를 끝에 둔다. JavaFX는 포커스가 옮겨 가는 순간에만 한글 입력기(IME)를 켤지 정하는데,
     * 입력기 연결은 입력칸 스킨이 만들어질 때 생긴다. 스킨 전에 포커스를 주면 입력기가 꺼진 채 남아 자음·모음이 따로 들어가므로
     * 먼저 CSS를 적용해 스킨을 만든다.
     */
    private static void focusText(TextField field) {
        if (field.getSkin() == null && field.getScene() != null) field.applyCss();
        field.requestFocus();
        field.end();
    }

    // ---- 화면 조각 (시안 좌표) ----

    /** 제목 묶음: 왼쪽 위에 제목·소제목, 오른쪽 위에 설명. */
    protected final List<Node> heading(String eyebrow, String title, String description) {
        List<Node> nodes = new ArrayList<>();
        if (portrait) {
            Label portraitTitle = label(title, "p2p-title");
            portraitTitle.getStyleClass().add("p2p-title-portrait");
            nodes.add(at(portraitTitle, 24, 20));
            nodes.add(at(label(eyebrow, "p2p-eyebrow"), 26, 62));
            if (!description.isEmpty()) nodes.add(at(wrapped(label(description, "p2p-description"), 592), 24, 88));
            return nodes;
        }
        nodes.add(at(label(title, "p2p-title"), 56, 32));
        nodes.add(at(label(eyebrow, "p2p-eyebrow"), 58, 84));
        if (!description.isEmpty()) {
            Label text = label(description, "p2p-description");
            text.setWrapText(true);
            text.setPrefWidth(424);
            text.setAlignment(Pos.TOP_RIGHT);
            text.setTextAlignment(javafx.scene.text.TextAlignment.RIGHT);
            nodes.add(at(text, 480, 52));
        }
        return nodes;
    }

    /** 키 안내 한 줄(왼쪽 아래). */
    protected final Label guide(String text) {
        Label guide = portrait ? at(label(text, "p2p-guide"), 24, 852) : at(label(text, "p2p-guide"), 56, 594);
        guide.setVisible(false); // 키 안내 줄은 시작 화면에만 둔다
        return guide;
    }

    /** 위쪽 하이라이트 선과 네 모서리 리벳이 있는 어두운 판. */
    protected static Pane panel(double width, double height) {
        Pane panel = new Pane();
        panel.getStyleClass().add("p2p-card");
        size(panel, width, height);
        Region highlight = new Region();
        highlight.getStyleClass().add("p2p-highlight");
        size(highlight, width - 4, 1);
        panel.getChildren().add(highlight);
        for (double[] corner : new double[][] {{8, 8}, {width - 12, 8}, {8, height - 16}, {width - 12, height - 16}}) {
            Circle rivet = new Circle(corner[0], corner[1], 2, Color.web("#8a6a4a"));
            rivet.setMouseTransparent(true);
            panel.getChildren().add(rivet);
        }
        return panel;
    }

    /** 알약 모양 상태 표시. */
    protected static Label pill(String text, String... extraClasses) {
        Label pill = label(text, "p2p-badge");
        pill.getStyleClass().addAll(extraClasses);
        return pill;
    }

    protected final Button primary(String text, Runnable action) {
        return button(text, "p2p-primary-button", action);
    }

    protected final Button secondary(String text, Runnable action) {
        return button(text, "p2p-secondary-button", action);
    }

    /** 선택지 버튼(모드·난이도·최근 주소). 선택된 것은 selected 클래스로 강조한다. */
    protected final Button chip(String text, boolean selected, Runnable action) {
        Button chip = new Button(text);
        chip.getStyleClass().add("p2p-chip");
        if (selected) chip.getStyleClass().add("selected");
        chip.setOnAction(event -> action.run());
        navigation.add(chip);
        return chip;
    }

    private Button button(String text, String styleClass, Runnable action) {
        Button button = new Button(text);
        button.getStyleClass().add(styleClass);
        // fonts.css의 * 규칙이 CSS 파일의 글꼴 지정보다 우선하므로 표시 글꼴은 인라인으로 지정한다.
        button.setStyle(DISPLAY_FONT);
        button.setOnAction(event -> action.run());
        navigation.add(button);
        return button;
    }

    protected static Label wrapped(Label label, double width) {
        label.setWrapText(true);
        label.setPrefWidth(width);
        return label;
    }

    protected static Label label(String text, String styleClass) {
        Label label = new Label(text);
        label.getStyleClass().add(styleClass);
        if (DISPLAY_LABELS.contains(styleClass)) label.setStyle(DISPLAY_FONT);
        return label;
    }

    protected static <T extends Node> T at(T node, double x, double y) {
        node.relocate(x, y);
        return node;
    }

    protected static void size(Region region, double width, double height) {
        region.setMinSize(width, height);
        region.setPrefSize(width, height);
        region.setMaxSize(width, height);
    }

    /** 위치와 크기를 한 번에. */
    protected static <T extends Region> T place(T region, double x, double y, double width, double height) {
        size(region, width, height);
        region.relocate(x, y);
        return region;
    }

    // ---- 키보드 ----

    private void handleKey(KeyEvent event) {
        KeyCode code = event.getCode();
        boolean typing = getScene() != null && getScene().getFocusOwner() instanceof TextField;
        if (code == KeyCode.ESCAPE) {
            // 채팅 입력 중 Esc는 입력만 끝낸다(대기실에서 나가지 않는다).
            if (typing && getScene().getFocusOwner().getProperties().containsKey("chat")) requestFocus();
            else goBack();
            event.consume();
            return;
        }
        if (!typing && onExtraKey(event)) {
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
        if (getScene() != null && getScene().getFocusOwner() instanceof javafx.scene.control.ButtonBase button && !button.isDisabled()) {
            button.fire();
        }
    }
}
