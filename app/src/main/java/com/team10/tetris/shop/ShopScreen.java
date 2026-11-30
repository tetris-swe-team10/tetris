package com.team10.tetris.shop;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.team10.tetris.game.Board;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.Tetromino;
import com.team10.tetris.game.TetrominoType;
import com.team10.tetris.profile.GuestProfile;
import com.team10.tetris.settings.GameSettings;
import com.team10.tetris.shop.ShopRules.Outcome;
import com.team10.tetris.ui.AppFonts;
import com.team10.tetris.ui.CanvasBoardRenderer;
import com.team10.tetris.ui.DesignStage;

import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** Final v2 상점. 선택한 상품의 미리보기와 구매·장착 동작을 한곳에 보여 준다. */
public final class ShopScreen extends BorderPane {
    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");
    private static final PseudoClass WARNING = PseudoClass.getPseudoClass("warning");
    private static final int PADDING = 40;

    private enum Category {
        BACKGROUNDS("배경 테마"), CHARACTERS("캐릭터");
        final String label;
        Category(String label) { this.label = label; }
        static Category of(Skin skin) {
            return skin.characterImage() == null ? BACKGROUNDS : CHARACTERS;
        }
    }

    private record Product(Skin skin, Button row, Image characterImage, Label status, Label selection) { }

    private final GameSettings settings;
    private final Runnable onBack;
    private final List<Skin> skins = SkinCatalog.all();
    private final List<Product> products = new ArrayList<>();
    private final DesignStage stage = new DesignStage();
    private final Label title = label("배경 테마 상점", "shop-title");
    private final Label intro = label("", "shop-muted");
    private final Label pointsLabel = label("", "shop-points");
    private final Label message = label("", "shop-message");
    private final Label guide = label("← → ↑ ↓ 상품 선택 · Enter 구매/장착 · ESC 뒤로", "shop-muted");
    private final Pane details = new Pane();
    private final StackPane preview = new StackPane();
    private final StackPane previewDefault = defaultBackground();
    private final Region artwork = new Region();
    private final Canvas sampleBoard = new Canvas(104, 204);
    private final ImageView character = new ImageView();
    private final Label name = label("", "shop-product-title");
    private final Label previewCaption = label("", "shop-accent");
    private final Label description = label("", "shop-muted");
    private final Label status = label("", "shop-accent");
    private final Button action = button("", "shop-primary");
    private final Button backgrounds = button(Category.BACKGROUNDS.label, "shop-tab");
    private final Button characters = button(Category.CHARACTERS.label, "shop-tab");
    private final Button back = button("시작 화면으로", "shop-secondary");
    private final VBox list = new VBox(8);
    private int selected;
    private boolean portrait;

    public ShopScreen(GameSettings settings, Runnable onBack) {
        this.settings = Objects.requireNonNull(settings);
        this.onBack = Objects.requireNonNull(onBack);
        AppFonts.load();
        getStyleClass().addAll("game-screen", "shop-screen");
        getStylesheets().addAll(
                ShopScreen.class.getResource("/com/team10/tetris/game-screen.css").toExternalForm(),
                ShopScreen.class.getResource("/com/team10/tetris/shop.css").toExternalForm());

        Label eyebrow = label("SHOP", "shop-accent");
        VBox header = new VBox(eyebrow, title);
        header.relocate(PADDING, 22);
        VBox balance = new VBox(1, label("보유 점수", "shop-muted"), pointsLabel);
        balance.setAlignment(Pos.TOP_RIGHT);
        balance.setPrefWidth(150);
        balance.layoutXProperty().bind(back.layoutXProperty());
        balance.setLayoutY(26);

        HBox tabs = new HBox(8, backgrounds, characters);
        backgrounds.setId("shop-backgrounds");
        characters.setId("shop-characters");
        backgrounds.setOnAction(event -> selectCategory(Category.BACKGROUNDS));
        characters.setOnAction(event -> selectCategory(Category.CHARACTERS));
        back.setOnAction(event -> onBack.run());
        status.setId("shop-status");
        action.setId("shop-action");
        action.setOnAction(event -> act());
        message.setId("shop-message");
        message.setWrapText(true);
        list.setId("shop-products");

        artwork.setId("shop-preview-artwork");
        preview.setId("shop-large-preview");
        preview.getChildren().addAll(previewDefault, artwork, sampleBoard, character);
        character.setPreserveRatio(true);
        character.setSmooth(true);
        details.getStyleClass().add("shop-detail");
        details.setId("shop-detail");
        details.getChildren().addAll(preview, previewCaption, name, description, status, action);

        for (int i = 0; i < skins.size(); i++) products.add(createProduct(i));
        Region dim = new Region();
        dim.getStyleClass().add("shop-background-dim");
        stage.fullBleed(defaultBackground());
        stage.fullBleed(dim);
        stage.layer(header, balance, intro, tabs, details, list, message, guide, back);
        setCenter(stage);
        widthProperty().addListener((observable, previous, current) -> updateOrientation());
        heightProperty().addListener((observable, previous, current) -> updateOrientation());
        setFocusTraversable(true);
        addEventFilter(KeyEvent.KEY_PRESSED, this::onKey);

        selected = Math.max(0, skins.indexOf(SkinCatalog.backgroundOf(settings.getProfile())));
        tabs.relocate(310, 83);
        position(false);
        refresh();
    }

    private Product createProduct(int index) {
        Skin skin = skins.get(index);
        StackPane thumbnail = new StackPane();
        thumbnail.setId("skin-preview-" + skin.id());
        size(thumbnail, 72, 42);
        if (!SkinArtwork.apply(thumbnail, skin)) thumbnail.getChildren().add(defaultBackground());
        Image image = skin.characterImage() == null ? null : loadCharacter(skin);
        if (image != null) {
            ImageView small = new ImageView(image);
            small.setFitWidth(68);
            small.setFitHeight(40);
            small.setPreserveRatio(true);
            thumbnail.getChildren().add(small);
        }
        Label rowStatus = label("", "shop-row-status");
        Label selection = label("선택", "shop-accent");
        Region gap = new Region();
        HBox.setHgrow(gap, javafx.scene.layout.Priority.ALWAYS);
        HBox line = new HBox(12, thumbnail, new VBox(2, label(skin.name(), "shop-row-title"), rowStatus),
                gap, selection);
        line.setAlignment(Pos.CENTER_LEFT);
        Button row = button("", "shop-row");
        row.setId("shop-item-" + skin.id());
        row.setGraphic(line);
        row.setOnAction(event -> select(index));
        return new Product(skin, row, image, rowStatus, selection);
    }

    private static StackPane defaultBackground() {
        Region sky = new Region();
        sky.getStyleClass().add("game-sky");
        Region wall = new Region();
        wall.getStyleClass().add("game-wall");
        return new StackPane(sky, wall);
    }

    private void updateOrientation() {
        boolean next = getWidth() > 0 && getHeight() > getWidth();
        if (next == portrait) return;
        portrait = next;
        position(portrait);
    }

    private void position(boolean narrow) {
        stage.setDesignSize(narrow ? 640 : 960, narrow ? 900 : 640);
        int detailWidth = narrow ? 560 : 510;
        int previewHeight = narrow ? 190 : 232;
        size(details, detailWidth, narrow ? 308 : 394);
        details.relocate(PADDING, 116);
        size(preview, detailWidth - 24, previewHeight);
        preview.relocate(12, 12);
        previewCaption.relocate(18, previewHeight + 26);
        name.relocate(18, previewHeight + 48);
        description.relocate(18, previewHeight + 88);
        status.relocate(detailWidth - 174, previewHeight + 56);
        size(action, 156, 40);
        action.relocate(detailWidth - 174, previewHeight + 79);
        list.relocate(narrow ? PADDING : 574, narrow ? 458 : 116);
        for (Product product : products) {
            size(product.row(), narrow ? 560 : 346, narrow ? 48 : 60);
        }
        sampleBoard.setWidth(narrow ? 82 : 102);
        sampleBoard.setHeight(narrow ? 164 : 204);
        character.setFitWidth(detailWidth - 36);
        character.setFitHeight(previewHeight - 12);
        renderSample();
        intro.relocate(PADDING, 83);
        size(message, narrow ? 560 : 880, 34);
        message.relocate(PADDING, narrow ? 765 : 540);
        guide.relocate(PADDING, narrow ? 811 : 596);
        size(back, 150, 40);
        back.relocate(narrow ? 450 : 770, narrow ? 834 : 580);
    }

    private void renderSample() {
        Board board = new Board();
        board.lock(new Tetromino(TetrominoType.O, 18, 0));
        board.lock(new Tetromino(TetrominoType.J, 18, 3));
        board.lock(new Tetromino(TetrominoType.L, 18, 7));
        var engine = new GameEngine(board, new Tetromino(TetrominoType.T, 5, 4));
        new CanvasBoardRenderer().drawBoard(sampleBoard, engine.snapshot());
    }

    private void onKey(KeyEvent event) {
        switch (event.getCode()) {
            case LEFT, A, UP -> select(selected - 1);
            case RIGHT, D, DOWN -> select(selected + 1);
            case ENTER, SPACE -> act();
            case ESCAPE -> onBack.run();
            default -> { return; }
        }
        event.consume();
    }

    private void selectCategory(Category category) {
        if (Category.of(skins.get(selected)) == category) return;
        for (int index = 0; index < skins.size(); index++) {
            if (Category.of(skins.get(index)) == category) {
                select(index);
                return;
            }
        }
    }

    private void select(int index) {
        int next = Math.floorMod(index, skins.size());
        if (next != selected) {
            message.setText("");
            selected = next;
        }
        refresh();
    }

    private void act() {
        Skin skin = skins.get(selected);
        GuestProfile profile = settings.getProfile();
        if (SkinCatalog.isEquipped(profile, skin)) return;
        Outcome outcome = profile.ownedSkins().contains(skin.id()) ? ShopRules.equip(profile, skin.id())
                : ShopRules.buy(profile, skin.id());
        if (outcome.changed()) {
            try {
                settings.saveProfile(outcome.profile());
            } catch (IOException failure) {
                showMessage("저장하지 못했습니다. 점수와 보유 상태는 유지됩니다.", true);
                return;
            }
        }
        showMessage(describe(outcome, skin, profile), !outcome.changed());
        refresh();
    }

    private void showMessage(String text, boolean warning) {
        message.setText(text);
        message.pseudoClassStateChanged(WARNING, warning);
    }

    private static String describe(Outcome outcome, Skin skin, GuestProfile before) {
        return switch (outcome.result()) {
            case BOUGHT -> "「" + skin.name() + "」을 구매했습니다. 장착하면 다음 게임부터 적용됩니다.";
            case EQUIPPED -> "「" + skin.name() + "」을 장착했습니다. 다음 1인 게임부터 적용됩니다.";
            case NOT_ENOUGH_POINTS -> shortage(skin, before);
            case ALREADY_EQUIPPED -> "이미 장착한 상품입니다.";
            case ALREADY_OWNED -> "이미 보유한 상품입니다.";
            case NOT_OWNED, UNKNOWN_SKIN -> "지금 사용할 수 없는 상품입니다.";
        };
    }

    private void refresh() {
        GuestProfile profile = settings.getProfile();
        Skin skin = skins.get(selected);
        Category category = Category.of(skin);
        boolean showCharacter = category == Category.CHARACTERS;
        pointsLabel.setText(points(profile.points()));
        title.setText(showCharacter ? "캐릭터 상점" : "배경 테마 상점");
        intro.setText(showCharacter ? "일반 모드에서 4줄 삭제 시 등장합니다." : "다음 1인 게임부터 적용됩니다.");
        backgrounds.pseudoClassStateChanged(SELECTED, !showCharacter);
        characters.pseudoClassStateChanged(SELECTED, showCharacter);

        List<Button> visible = new ArrayList<>();
        for (Product product : products) {
            if (Category.of(product.skin()) != category) continue;
            boolean chosen = product.skin().equals(skin);
            product.row().pseudoClassStateChanged(SELECTED, chosen);
            product.selection().setVisible(chosen);
            product.status().setText(status(profile, product.skin()));
            product.row().setAccessibleText(product.skin().name() + " · " + product.status().getText());
            visible.add(product.row());
        }
        if (!list.getChildren().equals(visible)) list.getChildren().setAll(visible);

        boolean hasArtwork = SkinArtwork.apply(artwork, skin);
        previewDefault.setVisible(!hasArtwork);
        sampleBoard.setVisible(!showCharacter);
        character.setVisible(showCharacter);
        character.setImage(products.get(selected).characterImage());
        previewCaption.setText(showCharacter ? "캐릭터 미리보기" : "게임 화면 미리보기");
        name.setText(skin.name());
        description.setText(skin.description());
        status.setText(status(profile, skin));
        boolean equipped = SkinCatalog.isEquipped(profile, skin);
        boolean owned = profile.ownedSkins().contains(skin.id());
        boolean shortOfPoints = !owned && profile.points() < skin.price();
        action.setText(equipped ? "장착 중" : owned ? "장착" : shortOfPoints ? "구매 불가" : "구매");
        action.setDisable(equipped || shortOfPoints);
        if (shortOfPoints && message.getText().isEmpty()) showMessage(shortage(skin, profile), true);
    }

    private static String status(GuestProfile profile, Skin skin) {
        if (SkinCatalog.isEquipped(profile, skin)) return "✓ 장착 중";
        if (profile.ownedSkins().contains(skin.id())) return "보유 중";
        return points(skin.price());
    }

    private static String shortage(Skin skin, GuestProfile profile) {
        return "점수가 부족합니다. 필요 " + points(skin.price()) + " · 보유 " + points(profile.points());
    }

    private static String points(int value) {
        return String.format(java.util.Locale.KOREA, "%,d점", value);
    }

    private static Image loadCharacter(Skin skin) {
        return new Image(Objects.requireNonNull(ShopScreen.class.getResource(skin.characterImage())).toExternalForm());
    }

    private static Label label(String text, String style) {
        Label label = new Label(text);
        label.getStyleClass().add(style);
        return label;
    }

    private static Button button(String text, String style) {
        Button button = new Button(text);
        button.getStyleClass().add(style);
        button.setFocusTraversable(false);
        return button;
    }

    private static void size(Region region, double width, double height) {
        region.setMinSize(width, height);
        region.setPrefSize(width, height);
        region.setMaxSize(width, height);
    }

    int selectedIndex() { return selected; }
    Button actionButton() { return action; }
    Label messageLabel() { return message; }
    Label pointsLabel() { return pointsLabel; }
}
