package com.team10.tetris.screen;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.team10.tetris.input.MenuCommand;
import com.team10.tetris.input.MenuKeyBindings;

import javafx.css.PseudoClass;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;

public final class StartScreen extends BorderPane {
    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");
    private static final double DESIGN_WIDTH = 960, DESIGN_HEIGHT = 640;

    private final Map<StartMenuAction, Runnable> actionHandlers;
    private final MenuKeyBindings keyBindings;
    private final List<StartMenuAction> menuActions = List.of(StartMenuAction.values());
    private final List<Button> menuButtons;
    private final MenuSelectionModel selection = new MenuSelectionModel(menuActions.size());

    public StartScreen(
            Map<StartMenuAction, Runnable> actionHandlers,
            MenuKeyBindings keyBindings) {
        com.team10.tetris.ui.AppFonts.apply(this);
        this.actionHandlers = Map.copyOf(Objects.requireNonNull(actionHandlers));
        this.keyBindings = Objects.requireNonNull(keyBindings);

        getStyleClass().add("start-screen");
        // 부모 스타일시트(fonts.css의 *)가 장면 스타일시트보다 우선하므로, 표시 글꼴 규칙이 이기도록 같은 단계에 붙인다.
        getStylesheets().add(Objects.requireNonNull(
                StartScreen.class.getResource("/com/team10/tetris/start-screen.css")).toExternalForm());
        // V12 Wall Siege A1: 960x640 시안 좌표대로 배치하고 창 크기에 맞춰 통째로 줄이고 늘린다.
        ImageView logo = new ImageView(new Image(Objects.requireNonNull(
                StartScreen.class.getResource("/com/team10/tetris/wallsiege/logo-tetris.png")).toExternalForm()));
        logo.setFitWidth(374); logo.setFitHeight(104);
        logo.relocate(28, 22);
        Label eyebrow = new Label("SEOULTECH / SOFTWARE ENGINEERING");
        eyebrow.getStyleClass().add("eyebrow");
        eyebrow.relocate(40, 126);

        menuButtons = menuActions.stream().map(this::createMenuButton).toList();
        Pane menu = new Pane();
        menu.getStyleClass().add("menu");
        menu.setPrefSize(284, 372);
        menu.getChildren().addAll(menuButtons);
        for (int i = 0; i < menuButtons.size(); i++) {
            Button button = menuButtons.get(i);
            button.setMinSize(260, 48); button.setPrefSize(260, 48); button.setMaxSize(260, 48);
            button.relocate(10, 12 + 58 * i);
        }
        // 모서리 리벳 4개 (시안: 4px 원, #8a6a4a). JavaFX는 SVG 이미지를 읽지 못해 원으로 그린다.
        for (double[] corner : new double[][] {{8, 8}, {272, 8}, {8, 360}, {272, 360}}) {
            Circle rivet = new Circle(corner[0], corner[1], 2, Color.web("#8a6a4a"));
            rivet.setMouseTransparent(true);
            menu.getChildren().add(rivet);
        }
        menu.relocate(28, 172);

        Label guide = new Label("↑ ↓ / W S 이동  ·  Enter / Space 선택");
        guide.getStyleClass().add("guide");
        guide.relocate(40, 594);

        Pane design = new Pane(logo, eyebrow, menu, guide);
        design.setPrefSize(DESIGN_WIDTH, DESIGN_HEIGHT);
        design.setMinSize(DESIGN_WIDTH, DESIGN_HEIGHT);
        design.setMaxSize(DESIGN_WIDTH, DESIGN_HEIGHT);
        Pane stage = new Pane(design) {
            @Override protected void layoutChildren() {
                double scale = Math.max(.1, Math.min(getWidth() / DESIGN_WIDTH, getHeight() / DESIGN_HEIGHT));
                design.resize(DESIGN_WIDTH, DESIGN_HEIGHT);
                design.setScaleX(scale); design.setScaleY(scale);
                // 크기 조절은 중심 기준이라 왼쪽 위 모서리가 맞도록 옮긴다.
                design.setLayoutX(-DESIGN_WIDTH * (1 - scale) / 2);
                design.setLayoutY(-DESIGN_HEIGHT * (1 - scale) / 2);
            }
        };
        stage.setMinSize(0, 0);
        setCenter(stage);

        setFocusTraversable(true);
        setOnKeyPressed(event -> keyBindings.commandFor(event.getCode())
                .ifPresent(command -> {
                    handleCommand(command);
                    event.consume();
                }));

        updateSelection();
    }

    public void requestMenuFocus() {
        requestFocus();
    }

    private void handleCommand(MenuCommand command) {
        switch (command) {
            case MOVE_PREVIOUS -> selection.movePrevious();
            case MOVE_NEXT -> selection.moveNext();
            case CONFIRM -> activateSelectedMenu();
        }
        updateSelection();
    }

    private void activateSelectedMenu() {
        menuButtons.get(selection.selectedIndex()).fire();
    }

    private Button createMenuButton(StartMenuAction action) {
        Button button = new Button(action.label());
        Runnable handler = actionHandlers.get(action);

        button.getStyleClass().add("menu-button");
        // fonts.css의 * 규칙이 CSS 파일의 글꼴 지정보다 우선하므로 기존 화면처럼 인라인으로 지정한다.
        button.setStyle("-fx-font-family: 'Black Han Sans';");
        button.setMaxWidth(Double.MAX_VALUE);
        button.setDisable(handler == null);
        if (handler != null) {
            button.setOnAction(event -> handler.run());
        }
        button.setOnMouseEntered(event -> selectMenuAction(action));
        button.setOnMouseMoved(event -> selectMenuAction(action));
        return button;
    }

    private void selectMenuAction(StartMenuAction action) {
        selection.select(menuActions.indexOf(action));
        updateSelection();
    }

    private void updateSelection() {
        for (int index = 0; index < menuButtons.size(); index++) {
            Button button = menuButtons.get(index);
            boolean selected = index == selection.selectedIndex();
            button.pseudoClassStateChanged(SELECTED, selected);
            button.setText((selected ? "▶ " : "") + menuActions.get(index).label());
        }
    }
}
