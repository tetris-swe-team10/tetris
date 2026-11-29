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
import com.team10.tetris.ui.DesignStage;
import javafx.scene.layout.Region;
import javafx.scene.shape.Rectangle;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;

public final class StartScreen extends BorderPane {
    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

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
        // V13 진격풍 시작 화면: 1180x750 시안 좌표대로 배치하고 창 크기에 맞춰 통째로 줄이고 늘린다.
        Label titleTop = new Label("성벽");
        Label titleBottom = new Label("테트리스");
        for (Label title : new Label[] {titleTop, titleBottom}) {
            title.getStyleClass().add("title");
            title.setStyle("-fx-font-family: '" + com.team10.tetris.ui.AppFonts.TITLE_FAMILY + "';");
        }
        titleTop.relocate(60, -26);
        titleBottom.relocate(60, 90);
        Label eyebrow = new Label("WALL SIEGE TETRIS");
        eyebrow.getStyleClass().add("eyebrow");
        eyebrow.setStyle("-fx-font-family: '" + com.team10.tetris.ui.AppFonts.NUMERIC_FAMILY + "';");
        eyebrow.relocate(70, 286);

        menuButtons = menuActions.stream().map(this::createMenuButton).toList();
        Pane menu = new Pane();
        menu.getStyleClass().add("menu");
        menu.setPrefSize(380, 346);
        menu.setMinSize(380, 346);
        menu.setMaxSize(380, 346);
        menu.getChildren().addAll(menuButtons);
        for (int i = 0; i < menuButtons.size(); i++) {
            Button button = menuButtons.get(i);
            double height = menuButtons.size() > 6 ? 40 : 42;
            double step = menuButtons.size() > 6 ? 44 : 50;
            button.setMinSize(332, height); button.setPrefSize(332, height); button.setMaxSize(332, height);
            button.relocate(24, 22 + step * i);
        }
        // 모서리 리벳 4개 (시안: 4px 원, #8a6a4a). JavaFX는 SVG 이미지를 읽지 못해 원으로 그린다.
        for (double[] corner : new double[][] {{8, 8}, {372, 8}, {8, 338}, {372, 338}}) {
            Circle rivet = new Circle(corner[0], corner[1], 2, Color.web("#8a6a4a"));
            rivet.setMouseTransparent(true);
            menu.getChildren().add(rivet);
        }
        menu.relocate(64, 340);

        Label guide = new Label("↑ ↓ / W S 이동  ·  Enter / Space 선택");
        guide.getStyleClass().add("guide");
        guide.relocate(64, 700);
        Label credit = new Label("SeoulTech SE · Team 10");
        credit.getStyleClass().add("credit");
        credit.setStyle("-fx-font-family: '" + com.team10.tetris.ui.AppFonts.NUMERIC_FAMILY + "';");
        credit.setPrefWidth(260);
        credit.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
        credit.relocate(860, 710);

        // 메인 비주얼: 시안의 슬롯(560,40 · 560x520) 안에 14.62도 기울인 그림. 성벽 뒤, 로고·메뉴 앞쪽 아래에 둔다.
        ImageView visual = new ImageView(new Image(Objects.requireNonNull(
                StartScreen.class.getResource("/com/team10/tetris/wallsiege/menu-visual.png")).toExternalForm()));
        visual.setFitWidth(908.888); visual.setFitHeight(510.918);
        visual.relocate(-123 + 1008.429 / 2 - 908.888 / 2, -176 + 723.814 / 2 - 510.918 / 2);
        visual.setRotate(14.62);
        Pane slot = new Pane(visual);
        slot.setPrefSize(560, 520);
        slot.setMinSize(560, 520); slot.setMaxSize(560, 520);
        slot.setClip(new Rectangle(560, 520));
        slot.relocate(560, 40);
        Region wall = new Region();
        wall.getStyleClass().add("start-wall");
        Region shade = new Region();
        shade.getStyleClass().add("start-shade");
        shade.setPrefSize(560, 750);
        shade.setMouseTransparent(true);
        DesignStage stage = new DesignStage(1180, 750);
        Pane art = stage.layer(slot);
        art.setMouseTransparent(true);
        stage.fullBleed(wall);
        stage.layer(shade, titleTop, titleBottom, eyebrow, menu, guide, credit);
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
        button.setStyle("-fx-font-family: '" + com.team10.tetris.ui.AppFonts.HEADING_FAMILY + "';");
        button.setMaxWidth(Double.MAX_VALUE);
        if (action == StartMenuAction.EXIT) button.getStyleClass().add("menu-exit");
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
