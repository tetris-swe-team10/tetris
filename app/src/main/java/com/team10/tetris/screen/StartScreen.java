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
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import javafx.geometry.Pos;
import javafx.scene.transform.Scale;
import com.team10.tetris.ui.AppFonts;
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
        AppFonts.apply(this);
        this.actionHandlers = Map.copyOf(Objects.requireNonNull(actionHandlers));
        this.keyBindings = Objects.requireNonNull(keyBindings);

        getStyleClass().add("start-screen");
        // 부모 스타일시트(fonts.css의 *)가 장면 스타일시트보다 우선하므로, 표시 글꼴 규칙이 이기도록 같은 단계에 붙인다.
        getStylesheets().add(Objects.requireNonNull(
                StartScreen.class.getResource("/com/team10/tetris/start-screen.css")).toExternalForm());
        menuButtons = menuActions.stream().map(this::createMenuButton).toList();
        Pane menu = new Pane();
        menu.getStyleClass().add("menu");
        menu.setPrefSize(284, 372);
        menu.getChildren().addAll(menuButtons);
        for (int i = 0; i < menuButtons.size(); i++) {
            Button button = menuButtons.get(i);
            button.setMinSize(260, 48);
            button.setPrefSize(260, 48);
            button.setMaxSize(260, 48);
            button.relocate(12, 14 + 58 * i);
        }
        for (double[] corner : new double[][] {{10, 10}, {274, 10}, {10, 362}, {274, 362}}) {
            Circle rivet = new Circle(corner[0], corner[1], 2, Color.web("#8a6a4a"));
            rivet.setMouseTransparent(true);
            menu.getChildren().add(rivet);
        }
        setCenter(new MenuLayout(menu));

        setFocusTraversable(true);
        setOnKeyPressed(event -> keyBindings.commandFor(event.getCode())
                .ifPresent(command -> {
                    handleCommand(command);
                    event.consume();
                }));

        updateSelection();
    }

    private static final class MenuLayout extends Pane {
        private final ImageView sky = image("bg-dusk-sky.png");
        private final ImageView character = image("menu-visual.png");
        private final ImageView wall = image("wall-front.png");
        private final ImageView hand = image("menu-visual-hand.png");
        private final ImageView logo = image("logo-tetris.png");
        private final Label eyebrow = new Label("SEOULTECH / SOFTWARE ENGINEERING");
        private final Label guide = new Label("↑ ↓ / W S 이동  ·  Enter / Space 선택");
        private final Pane menu;
        private final Pane controls;
        private final Scale scale = new Scale();
        private final Rectangle clip = new Rectangle();

        MenuLayout(Pane menu) {
            this.menu = menu;
            eyebrow.getStyleClass().add("eyebrow");
            guide.getStyleClass().add("guide");
            eyebrow.setManaged(false);
            guide.setManaged(false);
            controls = new Pane(logo, eyebrow, menu, guide);
            controls.setManaged(false);
            controls.getTransforms().add(scale);
            controls.setPickOnBounds(false);
            getChildren().addAll(sky, character, wall, hand, controls);
            setClip(clip);
            setMinSize(0, 0);
        }

        @Override protected void layoutChildren() {
            double width = getWidth();
            double height = getHeight();
            clip.setWidth(width);
            clip.setHeight(height);
            boolean portrait = width < height;
            boolean wide = width / Math.max(1, height) >= 1.65;
            double designWidth = portrait ? 640 : wide ? 1920 : 960;
            double designHeight = portrait ? 900 : wide ? 1080 : 640;
            double fit = Math.min(width / designWidth, height / designHeight);
            double left = (width - designWidth * fit) / 2;
            double top = (height - designHeight * fit) / 2;

            cover(sky, width, height, portrait ? .9 : .5);
            cover(wall, width, height, .5);
            double artLeft = portrait ? 97 : wide ? 418 : 282;
            double artTop = wide ? -215 : -100;
            double artWidth = portrait ? 1121.22 : wide ? 1726.627 : 937.443;
            double artHeight = portrait ? 804.771 : wide ? 1239.311 : 672.863;
            double imageWidth = portrait ? 1010.545 : wide ? 1556.194 : 844.909;
            double imageHeight = portrait ? 568.063 : wide ? 874.791 : 474.953;
            place(character, left + (artLeft + (artWidth - imageWidth) / 2) * fit,
                    top + (artTop + (artHeight - imageHeight) / 2) * fit, imageWidth * fit, imageHeight * fit);
            character.setRotate(14.62);
            hand.setVisible(wide);
            if (wide) {
                place(hand, left + 1608 * fit, top + 497 * fit, 331 * fit, 411 * fit);
                hand.setRotate(14.62);
            }

            double controlScale = wide ? 1.6875 : 1;
            scale.setX(fit * controlScale);
            scale.setY(fit * controlScale);
            controls.resizeRelocate(left, top, designWidth / controlScale, designHeight / controlScale);
            place(logo, portrait ? 133 : wide ? 147 / controlScale : 28,
                    portrait ? 90 : wide ? 77 / controlScale : 22, 374, 104);
            eyebrow.setAlignment(portrait ? Pos.TOP_CENTER : Pos.TOP_LEFT);
            eyebrow.resizeRelocate(portrait ? 0 : wide ? 167.25 / controlScale : 40,
                    portrait ? 212 : wide ? 252.5 / controlScale : 126, portrait ? 640 : 330, 22);
            menu.relocate(portrait ? 178 : wide ? 147 / controlScale : 28,
                    portrait ? 270 : wide ? 330.13 / controlScale : 172);
            guide.setAlignment(portrait ? Pos.TOP_CENTER : Pos.TOP_LEFT);
            guide.resizeRelocate(portrait ? 0 : wide ? 332 / controlScale : 40,
                    portrait ? 850 : wide ? 1002.38 / controlScale : 594, portrait ? 640 : 300, 24);
        }

        private static ImageView image(String name) {
            ImageView image = new ImageView(new Image(Objects.requireNonNull(
                    StartScreen.class.getResource("/com/team10/tetris/wallsiege/" + name)).toExternalForm()));
            image.setManaged(false);
            image.setMouseTransparent(true);
            return image;
        }

        private static void cover(ImageView view, double width, double height, double horizontalAnchor) {
            Image image = view.getImage();
            double scale = Math.max(width / image.getWidth(), height / image.getHeight());
            double scaledWidth = image.getWidth() * scale;
            double scaledHeight = image.getHeight() * scale;
            place(view, (width - scaledWidth) * horizontalAnchor, (height - scaledHeight) / 2,
                    scaledWidth, scaledHeight);
        }

        private static void place(ImageView view, double x, double y, double width, double height) {
            view.setX(x);
            view.setY(y);
            view.setFitWidth(width);
            view.setFitHeight(height);
        }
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
        button.setStyle("-fx-font-family: '" + AppFonts.DISPLAY_FAMILY + "';");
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
            if (selected != (button.getGraphic() != null)) {
                button.setGraphic(selected ? selectionIcon() : null);
            }
        }
    }
    private static StackPane selectionIcon() {
        Region triangle = new Region();
        triangle.getStyleClass().add("menu-play-triangle");
        StackPane badge = new StackPane(triangle);
        badge.getStyleClass().add("menu-play-badge");
        return badge;
    }

}
