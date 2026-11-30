package com.team10.tetris.ui;

import java.io.IOException;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import com.team10.tetris.game.GameCommand;
import com.team10.tetris.game.versus.PlayerSide;
import com.team10.tetris.input.VersusKeyBindings;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;

/**
 * 2인 키 설정 창. V12 Wall Siege C4 시안: 뒤 화면을 흐리고 어둡게 가린 채 가운데에 설정 판을 띄운다.
 * 「저장」을 누르면 파일에 저장하고 새 키를 돌려준다.
 * 뒤 화면이 세로 창(너비 &lt; 높이)이면 Final v2 세로 시안(I-P14, 640×900)대로 592×580 판을 (24,160)에 놓는다.
 */
public final class VersusKeyDialog {
    private static final String DISPLAY_FONT = "-fx-font-family: 'Black Han Sans';";
    private static final GameCommand[] ROWS = {GameCommand.LEFT, GameCommand.RIGHT, GameCommand.ROTATE,
            GameCommand.DOWN, GameCommand.HARD_DROP, GameCommand.HOLD};
    private static final String HELP = "변경 버튼을 누른 뒤 새 키를 입력하세요. ESC는 일시정지용입니다.";

    private final Stage stage = new Stage(StageStyle.TRANSPARENT);
    private final Path file;
    private final Map<PlayerSide, Map<GameCommand, Label>> caps = new EnumMap<>(PlayerSide.class);
    private final Label message = new Label(HELP);
    private final Label errorText = new Label();
    private final Region errorBox = new Region();
    private VersusKeyBindings draft;
    private VersusKeyBindings saved;
    private VersusKeyBindings.Input waiting;

    private VersusKeyDialog(Window owner, VersusKeyBindings current, Path file) {
        this.draft = Objects.requireNonNull(current);
        this.file = file;
        stage.initOwner(owner);
        stage.initModality(Modality.WINDOW_MODAL);
        stage.setX(owner.getX()); stage.setY(owner.getY());
        stage.setWidth(owner.getWidth()); stage.setHeight(owner.getHeight());
        boolean portrait = owner.getWidth() < owner.getHeight();

        Pane panel = panel(portrait ? 592 : 720, 580);
        panel.getStyleClass().add("keys-panel");
        Label title = at(new Label("2인 키 설정"), portrait ? 32 : 30, portrait ? 24 : 22);
        title.getStyleClass().add("keys-title");
        title.setStyle(DISPLAY_FONT);
        message.getStyleClass().add("keys-help");
        message.setPrefWidth(portrait ? 528 : 656);
        at(message, portrait ? 32 : 30, portrait ? 70 : 68);
        double[] columns = portrait ? new double[] {150, 350} : new double[] {198, 458};
        Label p1 = at(new Label("PLAYER 1"), columns[0], portrait ? 108 : 106);
        Label p2 = at(new Label("PLAYER 2"), columns[1], portrait ? 108 : 106);
        for (Label heading : new Label[] {p1, p2}) { heading.getStyleClass().add("keys-heading"); heading.setStyle(DISPLAY_FONT); }
        panel.getChildren().addAll(title, message, p1, p2);
        for (PlayerSide side : PlayerSide.values()) caps.put(side, new EnumMap<>(GameCommand.class));
        for (int row = 0; row < ROWS.length; row++) {
            GameCommand command = ROWS[row];
            double top = portrait ? 136 + 62 * row : 134 + 52 * row;
            Region band = at(new Region(), portrait ? 16 : 22, top);
            band.getStyleClass().add(row % 2 == 0 ? "keys-band-odd" : "keys-band-even");
            size(band, portrait ? 560 : 672, portrait ? 52 : 46);
            Label name = at(new Label(rowName(command)), portrait ? 32 : 38, top + (portrait ? 14 : 13));
            name.getStyleClass().add("keys-name");
            panel.getChildren().addAll(band, name);
            for (PlayerSide side : PlayerSide.values()) {
                double x = columns[side.ordinal()];
                Label cap = at(new Label(), x, top + (portrait ? 11 : 9));
                cap.setAlignment(Pos.CENTER);
                caps.get(side).put(command, cap);
                Button change = button("변경", 64, 32, 15);
                at(change, x + (portrait ? 118 : 130), top + (portrait ? 9 : 7));
                VersusKeyBindings.Input input = new VersusKeyBindings.Input(side, command);
                change.setOnAction(event -> { waiting = input; message.setText("새 키를 누르세요…"); clearError(); draw(); });
                panel.getChildren().addAll(cap, change);
            }
        }
        errorBox.getStyleClass().add("keys-error-box");
        size(errorBox, portrait ? 560 : 672, 40);
        at(errorBox, portrait ? 16 : 22, portrait ? 462 : 460);
        errorText.getStyleClass().add("keys-error-text");
        at(errorText, portrait ? 32 : 38, portrait ? 472 : 470);
        errorBox.setVisible(false);
        errorText.setVisible(false);
        panel.getChildren().addAll(errorBox, errorText);
        Button save = button("▶ 저장", portrait ? 264 : 320, 48, 22);
        save.getStyleClass().add("keys-primary");
        at(save, portrait ? 24 : 30, portrait ? 516 : 514);
        save.setOnAction(event -> {
            try { draft.save(file); saved = draft; stage.close(); }
            catch (IOException ex) { error("저장 실패: " + ex.getMessage()); }
        });
        Button close = button("닫기", portrait ? 264 : 320, 48, 22);
        at(close, portrait ? 304 : 366, portrait ? 516 : 514);
        close.setOnAction(event -> stage.close());
        panel.getChildren().addAll(save, close);
        draw();

        Pane layer = new Pane(portrait ? at(panel, 24, 160) : at(panel, 120, 30));
        DesignStage design = portrait ? new DesignStage(640, 900) : new DesignStage();
        Region dim = new Region();
        dim.setStyle("-fx-background-color: rgba(18, 12, 10, 0.78);");
        design.fullBleed(dim);
        design.layer(layer);
        Pane root = new Pane();
        root.getStyleClass().add("keys-root");
        root.setStyle("-fx-background-color: transparent;");
        design.prefWidthProperty().bind(root.widthProperty());
        design.prefHeightProperty().bind(root.heightProperty());
        root.getChildren().add(design);
        Scene scene = new Scene(root, Color.TRANSPARENT);
        scene.getStylesheets().add(Objects.requireNonNull(VersusKeyDialog.class.getResource("/com/team10/tetris/versus-keys.css")).toExternalForm());
        AppFonts.apply(root);
        scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (waiting != null) {
                event.consume();
                if (event.getCode() == KeyCode.ESCAPE) { waiting = null; message.setText(HELP); draw(); return; }
                try {
                    draft = draft.with(waiting, event.getCode());
                    waiting = null;
                    message.setText(HELP);
                    clearError();
                } catch (IllegalArgumentException ex) { error(ex.getMessage()); }
                draw();
            } else if (event.getCode() == KeyCode.ESCAPE) { event.consume(); stage.close(); }
        });
        stage.setScene(scene);
    }

    /** 키 설정 창을 띄우고 닫힐 때까지 기다린다. 저장했으면 새 키, 닫기만 했으면 비어 있다. */
    public static Optional<VersusKeyBindings> show(Window owner, VersusKeyBindings current, Path file) {
        VersusKeyDialog dialog = new VersusKeyDialog(owner, current, file);
        Node ownerRoot = owner.getScene() == null ? null : owner.getScene().getRoot();
        if (ownerRoot != null) ownerRoot.setEffect(new GaussianBlur(3));
        try { dialog.stage.showAndWait(); }
        finally { if (ownerRoot != null) ownerRoot.setEffect(null); }
        return Optional.ofNullable(dialog.saved);
    }

    /** 테스트용: 기다리지 않고 창만 만들어 보여 준다. */
    static VersusKeyDialog open(Window owner, VersusKeyBindings current, Path file) {
        VersusKeyDialog dialog = new VersusKeyDialog(owner, current, file);
        dialog.stage.show();
        return dialog;
    }

    Scene scene() { return stage.getScene(); }

    void close() { stage.close(); }

    private void error(String text) {
        errorText.setText(text);
        errorBox.setVisible(true);
        errorText.setVisible(true);
    }

    private void clearError() {
        errorBox.setVisible(false);
        errorText.setVisible(false);
    }

    private void draw() {
        for (PlayerSide side : PlayerSide.values()) {
            for (GameCommand command : ROWS) {
                VersusKeyBindings.Input input = new VersusKeyBindings.Input(side, command);
                Label cap = caps.get(side).get(command);
                boolean waitingHere = input.equals(waiting);
                String text = waitingHere ? "키 입력…" : KeyText.of(draft.keyFor(input));
                cap.setText(text);
                cap.getStyleClass().removeAll("keys-cap", "keys-cap-waiting");
                cap.getStyleClass().add(waitingHere ? "keys-cap-waiting" : "keys-cap");
                size(cap, waitingHere ? 110 : KeyText.isShort(text) ? 34 : 60, waitingHere ? 30 : 28);
            }
        }
    }

    private static String rowName(GameCommand command) {
        return switch (command) {
            case LEFT -> "왼쪽";
            case RIGHT -> "오른쪽";
            case ROTATE -> "회전";
            case DOWN -> "내리기";
            case HARD_DROP -> "바로 내리기";
            case HOLD -> "보관";
        };
    }

    private static Button button(String text, double width, double height, double fontSize) {
        Button button = new Button(text);
        button.getStyleClass().add("keys-button");
        button.setStyle(DISPLAY_FONT);
        button.getStyleClass().add(fontSize > 18 ? "keys-large" : "keys-small");
        button.setFocusTraversable(false);
        size(button, width, height);
        return button;
    }

    private static Pane panel(double width, double height) {
        Pane panel = new Pane();
        panel.getStyleClass().add("keys-panel");
        size(panel, width, height);
        Region highlight = new Region();
        highlight.getStyleClass().add("keys-highlight");
        size(highlight, width - 4, 1);
        panel.getChildren().add(highlight);
        for (double[] corner : new double[][] {{8, 8}, {width - 12, 8}, {8, height - 16}, {width - 12, height - 16}}) {
            Circle rivet = new Circle(corner[0], corner[1], 2, Color.web("#8a6a4a"));
            rivet.setMouseTransparent(true);
            panel.getChildren().add(rivet);
        }
        return panel;
    }

    private static void size(Region region, double width, double height) {
        region.setMinSize(width, height);
        region.setPrefSize(width, height);
        region.setMaxSize(width, height);
    }

    private static <T extends Node> T at(T node, double x, double y) {
        node.relocate(x, y);
        return node;
    }
}
