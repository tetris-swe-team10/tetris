package com.team10.tetris.screen.p2p;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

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
 * P2P 화면(접속·대기실·임시 게임)이 함께 쓰는 공용 부품: 테마 CSS, 반응형 배치, 키보드 조작, 화면 조각.
 *
 * <p>테마: 색·모양은 {@code p2p.css}에만 있고 코드는 styleClass만 붙인다. 테마를 바꿀 때 자바 코드는 고치지 않는다.
 *
 * <p>반응형: 모드 선택 화면과 같은 기준(가로 960·세로 700 기준, 0.9~1.5배, 760px 미만이면 세로로 쌓기)을 쓴다.
 * 창 크기에 맞춰 기준 글자 크기(1em) 하나만 바꾸면 em 단위인 CSS가 글자·여백·버튼을 함께 비례시킨다.
 * 내용은 가로·세로 가운데에 놓는다. 시작·모드 선택 화면 코드는 바꾸지 않는다.
 *
 * <p>키보드: 방향키·WASD 이동, Enter 선택, Esc 뒤로. 입력칸에서는 타이핑을 방해하지 않는다.
 */
abstract class P2pScreen extends BorderPane {

    static final String GUIDE = "← → / ↑ ↓ 이동 · Enter 선택 · Esc 뒤로";

    private static final String DISPLAY_FONT = "-fx-font-family: 'Black Han Sans';";
    private static final java.util.Set<String> DISPLAY_LABELS =
            java.util.Set.of("p2p-title", "p2p-card-title", "p2p-ip", "p2p-setting-value");

    /** 기준 창에서의 글자 크기(px). p2p.css의 1em이다. */
    static final double BASE_FONT_PX = 12;
    /** 이 너비보다 좁으면 카드를 세로로 쌓는다. (모드 선택 화면과 같음) */
    static final double STACK_BELOW_WIDTH = 760;

    private final VBox content = new VBox();
    private final StackPane centered = new StackPane(content);
    private final List<Button> navigation = new ArrayList<>();
    private boolean stacked;

    P2pScreen() {
        com.team10.tetris.ui.AppFonts.apply(this);
        getStylesheets().add(Objects.requireNonNull(
                P2pScreen.class.getResource("/com/team10/tetris/p2p.css")).toExternalForm());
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
        scroll.viewportBoundsProperty().addListener(
                (observable, old, bounds) -> applyWindowSize(bounds.getWidth(), bounds.getHeight()));
        setCenter(scroll);

        setFocusTraversable(true);
        // 버튼이 Enter·방향키를 먼저 소비하지 않도록 캡처 단계에서 처리한다.
        addEventFilter(KeyEvent.KEY_PRESSED, this::handleKey);
    }

    /** 현재 상태로 화면 조각을 만든다. 버튼은 {@link #primary}/{@link #secondary}로 만들어야 키보드 이동에 포함된다. */
    protected abstract List<Node> build();

    /** Esc·뒤로 버튼. */
    protected abstract void goBack();

    /** 화면을 그린 뒤 먼저 포커스를 줄 노드. 없으면 첫 버튼. */
    protected Node preferredFocus() {
        return null;
    }

    /** 현재 상태로 다시 그린다. */
    protected final void render() {
        navigation.clear();
        content.getChildren().setAll(build());
        if (getScene() != null) focusDefault();
    }

    /** 화면을 붙인 뒤 기본 포커스를 둔다. */
    public void focusDefault() {
        Node preferred = preferredFocus();
        if (preferred != null && !preferred.isDisabled()) {
            preferred.requestFocus();
            if (preferred instanceof TextField field) field.end();
            return;
        }
        navigation.stream().filter(button -> !button.isDisabled()).findFirst()
                .ifPresentOrElse(Button::requestFocus, this::requestFocus);
    }

    /** 카드를 세로로 쌓았는지. */
    boolean stacked() {
        return stacked;
    }

    /** 창 크기 비율 (가로 960·세로 700 기준, 0.9~1.5). */
    static double scaleFor(double width, double height) {
        return Math.max(0.9, Math.min(1.5, Math.min(width / 960, height / 700)));
    }

    /** 창 크기에 맞춰 기준 글자 크기 하나만 바꾼다. 색·모양은 건드리지 않는다. */
    private void applyWindowSize(double width, double height) {
        if (width <= 0 || height <= 0) return;
        setStyle(String.format(Locale.ROOT, "-fx-font-size: %.2fpx;", BASE_FONT_PX * scaleFor(width, height)));
        centered.setMinHeight(height);
        boolean narrow = width < STACK_BELOW_WIDTH;
        if (narrow != stacked) {
            stacked = narrow;
            render();
        }
    }

    // ---- 화면 조각 ----

    /** 제목 묶음. 설명이 비어 있으면 설명 줄을 넣지 않는다. */
    protected final VBox heading(String eyebrow, String title, String description) {
        VBox heading = new VBox(label(eyebrow, "p2p-eyebrow"), label(title, "p2p-title"));
        if (!description.isEmpty()) {
            Label descriptionLabel = label(description, "p2p-description");
            descriptionLabel.setWrapText(true);
            heading.getChildren().add(descriptionLabel);
        }
        heading.getStyleClass().add("p2p-heading");
        return heading;
    }

    protected final Label notice(String message, boolean error) {
        Label notice = label(message, "p2p-notice");
        notice.setWrapText(true);
        if (error) notice.getStyleClass().add("error");
        return notice;
    }

    protected final HBox status(String badgeText, String message, boolean error) {
        Label badge = label(badgeText, "p2p-badge");
        Label text = notice(message, error);
        if (error) badge.getStyleClass().add("error");
        HBox row = new HBox(badge, text);
        row.getStyleClass().add("p2p-status");
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    protected final VBox card(String kind, String overline, String icon, String iconAccent, String title,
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

    /** 넓으면 같은 너비로 나란히, 좁으면 세로로 쌓는다. */
    protected final GridPane columns(Region... items) {
        GridPane grid = new GridPane();
        grid.getStyleClass().add("p2p-cards");
        int count = stacked ? 1 : items.length;
        for (int i = 0; i < count; i++) {
            ColumnConstraints column = new ColumnConstraints();
            column.setPercentWidth(100.0 / count);
            column.setHgrow(Priority.ALWAYS);
            grid.getColumnConstraints().add(column);
        }
        for (int i = 0; i < items.length; i++) {
            items[i].setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
            grid.add(items[i], stacked ? 0 : i, stacked ? i : 0);
        }
        return grid;
    }

    protected final HBox footer(Button left, Button right) {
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

    protected final Button primary(String text, Runnable action) {
        return button(text, "p2p-primary-button", action);
    }

    protected final Button secondary(String text, Runnable action) {
        return button(text, "p2p-secondary-button", action);
    }

    /** 선택지 버튼(모드·난이도). 선택된 것은 selected 클래스로 강조한다. */
    protected final Button chip(String text, boolean selected, Runnable action) {
        Button chip = button(text, "p2p-chip", action);
        if (selected) chip.getStyleClass().add("selected");
        return chip;
    }

    private Button button(String text, String styleClass, Runnable action) {
        Button button = new Button(text);
        button.getStyleClass().add(styleClass);
        // fonts.css의 * 규칙이 CSS 파일의 글꼴 지정보다 우선하므로 표시 글꼴은 인라인으로 지정한다.
        if (!"p2p-chip".equals(styleClass)) button.setStyle(DISPLAY_FONT);
        button.setOnAction(event -> action.run());
        navigation.add(button);
        return button;
    }

    protected static Label label(String text, String styleClass) {
        Label label = new Label(text);
        label.getStyleClass().add(styleClass);
        if (DISPLAY_LABELS.contains(styleClass)) label.setStyle(DISPLAY_FONT);
        return label;
    }

    // ---- 키보드 ----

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
