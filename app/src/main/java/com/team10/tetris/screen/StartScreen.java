package com.team10.tetris.screen;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.team10.tetris.input.MenuCommand;
import com.team10.tetris.input.MenuKeyBindings;

import javafx.animation.PauseTransition;
import javafx.css.PseudoClass;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Pane;
import javafx.scene.shape.Rectangle;
import javafx.geometry.Pos;
import javafx.scene.transform.Scale;
import com.team10.tetris.ui.AppFonts;
import javafx.scene.paint.Color;
import javafx.scene.layout.Region;
import java.util.function.Consumer;
import com.team10.tetris.game.versus.AiLevel;
import javafx.scene.shape.Circle;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.util.Duration;
import com.team10.tetris.ui.KeyText;

public final class StartScreen extends BorderPane {
    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

    private final Map<StartMenuAction, Runnable> actionHandlers;
    private final MenuKeyBindings keyBindings;
    private final List<StartMenuAction> menuActions = List.of(StartMenuAction.values());
    private final List<Button> menuButtons;
    private final MenuSelectionModel selection = new MenuSelectionModel(menuActions.size());
    /** 메뉴에서 쓰지 않는 키를 눌렀을 때 사용 가능한 키 안내를 보여 주는 시간(요구사항 1-8). */
    static final Duration KEY_HINT_DURATION = Duration.seconds(2);
    private final MenuLayout layout;
    private final PauseTransition hideKeyHint = new PauseTransition(KEY_HINT_DURATION);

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
        menu.getChildren().addAll(menuButtons);
        // 버튼이 6개 넘으면 줄이고, 7개 넘으면(AI 대전이 들어가 8개) 더 줄여 같은 판 안에 들어가게 한다. 판 높이는 버튼 수에 맞춘다.
        double buttonHeight = menuButtons.size() > 7 ? 36 : menuButtons.size() > 6 ? 42 : 48;
        double rowPitch = menuButtons.size() > 7 ? 44 : menuButtons.size() > 6 ? 50 : 58;
        double menuHeight = menuButtons.size() > 6 ? 14 + rowPitch * (menuButtons.size() - 1) + buttonHeight + 14 : 372;
        menu.setPrefSize(284, menuHeight);
        for (int i = 0; i < menuButtons.size(); i++) {
            Button button = menuButtons.get(i);
            button.setMinSize(260, buttonHeight);
            button.setPrefSize(260, buttonHeight);
            button.setMaxSize(260, buttonHeight);
            button.relocate(12, 14 + rowPitch * i);
        }
        for (double[] corner : new double[][] {{10, 10}, {274, 10}, {10, menuHeight - 10}, {274, menuHeight - 10}}) {
            Circle rivet = new Circle(corner[0], corner[1], 2, Color.web("#8a6a4a"));
            rivet.setMouseTransparent(true);
            menu.getChildren().add(rivet);
        }
        layout = new MenuLayout(menu);
        setCenter(layout);
        hideKeyHint.setOnFinished(event -> layout.hideKeyHint());

        setFocusTraversable(true);
        setOnKeyPressed(this::onKeyPressed);

        updateSelection();
    }

    private static final class MenuLayout extends Pane {
        private final ImageView sky = image("bg-dusk-sky.png");
        private final ImageView character = image("menu-visual.png");
        private final ImageView wall = image("wall-front.png");
        private final ImageView hand = image("menu-visual-hand.png");
        private final ImageView logo = image("logo-tetris.png");
        private final Label eyebrow = new Label("SEOULTECH / SOFTWARE ENGINEERING");
        private static final String GUIDE_TEXT = "↑ ↓ / W S 이동  ·  Enter / Space 선택";
        private final Label guide = new Label(GUIDE_TEXT);
        private final Label keyHint = new Label();
        private final Pane menu;
        private final Pane controls;
        private final Scale scale = new Scale();
        private final Rectangle clip = new Rectangle();
        /** 난이도 선택 카드를 띄울 때만 쓴다: 화면 전체를 어둡게 덮는 막과, 메뉴와 같은 배율로 그리는 카드 층. */
        private final Region dim = new Region();
        private final Pane dialogLayer = new Pane();
        private final Scale dialogScale = new Scale();
        private Pane dialog;

        MenuLayout(Pane menu) {
            this.menu = menu;
            eyebrow.getStyleClass().add("eyebrow");
            guide.getStyleClass().add("guide");
            eyebrow.setManaged(false);
            guide.setManaged(false);
            keyHint.getStyleClass().add("key-hint");
            keyHint.setId("start-key-hint");
            keyHint.setManaged(false);
            keyHint.setVisible(false);
            keyHint.setMouseTransparent(true);
            controls = new Pane(logo, eyebrow, menu, guide, keyHint);
            controls.setManaged(false);
            controls.getTransforms().add(scale);
            controls.setPickOnBounds(false);
            dim.setStyle("-fx-background-color: rgba(8, 5, 4, 0.62);");
            dim.setManaged(false);
            dim.setVisible(false);
            dialogLayer.setManaged(false);
            dialogLayer.setVisible(false);
            dialogLayer.setPickOnBounds(false);
            dialogLayer.getTransforms().add(dialogScale);
            getChildren().addAll(sky, character, wall, hand, controls, dim, dialogLayer);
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
            dialogScale.setX(fit * controlScale);
            dialogScale.setY(fit * controlScale);
            dim.resizeRelocate(0, 0, width, height);
            dialogLayer.resizeRelocate(left, top, designWidth / controlScale, designHeight / controlScale);
            if (dialog != null) {
                // 카드는 시안(960×640)처럼 화면 가운데에 놓는다.
                dialog.relocate((designWidth / controlScale - AiLevelDialog.WIDTH) / 2,
                        (designHeight / controlScale - AiLevelDialog.HEIGHT) / 2);
            }
            controls.resizeRelocate(left, top, designWidth / controlScale, designHeight / controlScale);
            place(logo, portrait ? 133 : wide ? 147 / controlScale : 28,
                    portrait ? 90 : wide ? 77 / controlScale : 22, 374, 104);
            eyebrow.setAlignment(portrait ? Pos.TOP_CENTER : Pos.TOP_LEFT);
            eyebrow.resizeRelocate(portrait ? 0 : wide ? 167.25 / controlScale : 40,
                    portrait ? 212 : wide ? 252.5 / controlScale : 126, portrait ? 640 : 330, 22);
            menu.relocate(portrait ? 178 : wide ? 147 / controlScale : 28,
                    portrait ? 270 : wide ? 330.13 / controlScale : 172);
            guide.setAlignment(portrait ? Pos.TOP_CENTER : Pos.TOP_LEFT);
            double guideX = portrait ? 0 : wide ? 332 / controlScale : 40;
            double guideY = portrait ? 850 : wide ? 1002.38 / controlScale : 594;
            guide.resizeRelocate(guideX, guideY, portrait ? 640 : 300, 24);
            // 안내 창은 아래 안내 문구 자리에서 위로 한 줄 커진다. 메뉴 버튼을 가리지 않는다.
            keyHint.setAlignment(portrait ? Pos.CENTER : Pos.CENTER_LEFT);
            // 가로 화면은 메뉴 판과 왼쪽을 맞추고, 메뉴 판 바로 아래(6px)보다 위로 올라가지 않는다.
            double menuBottom = menu.getLayoutY() + menu.getPrefHeight();
            keyHint.resizeRelocate(portrait ? 140 : menu.getLayoutX(), Math.max(guideY - 30, menuBottom + 6),
                    portrait ? 360 : 324, 56);
        }

        boolean dialogOpen() {
            return dialog != null;
        }

        void showDialog(Pane card) {
            dialog = card;
            dialogLayer.getChildren().setAll(card);
            dim.setVisible(true);
            dialogLayer.setVisible(true);
            requestLayout();
        }

        void closeDialog() {
            dialog = null;
            dialogLayer.getChildren().clear();
            dim.setVisible(false);
            dialogLayer.setVisible(false);
        }

        /** 아래 안내 문구 대신 「누른 키 + 사용 가능한 키」를 보여 준다. */
        void showKeyHint(String keyName) {
            keyHint.setText(keyName + " 키는 사용할 수 없습니다\n" + GUIDE_TEXT);
            keyHint.setVisible(true);
            guide.setVisible(false);
        }

        void hideKeyHint() {
            keyHint.setVisible(false);
            guide.setVisible(true);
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

    private void onKeyPressed(KeyEvent event) {
        if (layout.dialogOpen()) return; // 난이도 선택 카드가 열려 있으면 메뉴는 움직이지 않는다
        var command = keyBindings.commandFor(event.getCode());
        if (command.isPresent()) {
            hideKeyHint.stop();
            layout.hideKeyHint();
            handleCommand(command.get());
            event.consume();
        } else if (showsKeyHint(event)) {
            layout.showKeyHint(KeyText.of(event.getCode()));
            hideKeyHint.playFromStart();
            event.consume();
        }
    }

    /** 단축키·조합키·미디어 키처럼 메뉴 조작을 의도하지 않은 입력에는 안내를 띄우지 않는다. */
    static boolean showsKeyHint(KeyEvent event) {
        KeyCode code = event.getCode();
        if (code == KeyCode.UNDEFINED || code.isModifierKey() || code.isMediaKey()) return false;
        if (code == KeyCode.WINDOWS || code == KeyCode.COMMAND || code == KeyCode.CONTEXT_MENU) return false;
        return !(event.isAltDown() || event.isControlDown() || event.isMetaDown() || event.isShortcutDown());
    }

    /**
     * AI 대전 난이도 선택 카드(Final v2 J2)를 시작 화면 위에 띄운다. [대전 시작]을 누르면 고른 난이도를 넘기고,
     * [취소]·ESC는 카드만 닫는다.
     */
    public void openAiDialog(Consumer<AiLevel> onStart) {
        Objects.requireNonNull(onStart);
        if (layout.dialogOpen()) return;
        AiLevelDialog dialog = new AiLevelDialog(level -> {
            layout.closeDialog();
            requestFocus();
            onStart.accept(level);
        }, () -> {
            layout.closeDialog();
            requestFocus();
        });
        layout.showDialog(dialog);
        dialog.focusStart();
    }

    /** 난이도 선택 카드가 떠 있는지(테스트용). */
    boolean aiDialogOpen() {
        return layout.dialogOpen();
    }

    /** 안내가 보이는지(테스트용). */
    boolean keyHintVisible() {
        return layout.keyHint.isVisible();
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
        if (action == StartMenuAction.AI_VERSUS) button.getStyleClass().add("menu-button-sub"); // 도전 과제: 시안(J1)처럼 작고 어둡게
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
        }
    }
}
