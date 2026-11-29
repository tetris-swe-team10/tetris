package com.team10.tetris.shop;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.team10.tetris.profile.GuestProfile;
import com.team10.tetris.settings.GameSettings;
import com.team10.tetris.shop.ShopRules.Outcome;
import com.team10.tetris.ui.AppFonts;
import com.team10.tetris.ui.DesignStage;
import com.team10.tetris.ui.GameView;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;

/**
 * 스킨 상점(V13 스타일을 따른 임시 화면, 시안 없음). 1180×750 좌표로 배치해 창 크기에 맞춰 줄이고 늘리며 스크롤을 쓰지 않는다.
 * ←→(A·D)로 카드를 고르고 Enter(Space)로 구매·장착, ESC로 돌아간다. 구매·장착은 바로 프로필에 저장한다.
 */
public final class ShopScreen extends BorderPane {
    static final double CARD_W = 200, CARD_H = 384, GAP = 20, LEFT = 80, TOP = 190;

    private final GameSettings settings;
    private final Runnable onBack;
    private final List<Skin> skins = SkinCatalog.all();
    private final List<Card> cards = new ArrayList<>();
    private final Label pointsLabel = new Label();
    private final Label message = new Label();
    private final Label pageLabel = new Label();
    private int selected;

    /** 카드 하나의 바뀌는 부분. */
    private record Card(Skin skin, Pane pane, Label status, Button action) { }

    public ShopScreen(GameSettings settings, Runnable onBack) {
        this.settings = Objects.requireNonNull(settings);
        this.onBack = Objects.requireNonNull(onBack);
        AppFonts.apply(this);
        getStyleClass().addAll("game-screen", "shop-screen");
        getStylesheets().add(Objects.requireNonNull(ShopScreen.class.getResource("/com/team10/tetris/game-screen.css")).toExternalForm());
        getStylesheets().add(Objects.requireNonNull(ShopScreen.class.getResource("/com/team10/tetris/shop.css")).toExternalForm());

        Region sky = new Region();
        sky.getStyleClass().add("game-sky");
        Region wall = new Region();
        wall.getStyleClass().add("game-wall");
        Region dim = new Region();
        dim.getStyleClass().add("game-dim");

        List<Node> nodes = new ArrayList<>();
        Label eyebrow = new Label("SHOP");
        eyebrow.getStyleClass().add("v13-cap");
        eyebrow.relocate(LEFT, 44);
        Label title = new Label("상점");
        title.getStyleClass().add("v13-title");
        title.relocate(LEFT, 62);
        Pane pointPanel = new Pane();
        pointPanel.getStyleClass().add("v13-panel");
        size(pointPanel, 240, 84);
        pointPanel.relocate(860, 66);
        Label pointCaption = new Label("보유 점수");
        pointCaption.getStyleClass().add("v13-cap");
        pointCaption.relocate(20, 10);
        pointsLabel.getStyleClass().addAll("v13-num-mid", "fs-30");
        pointsLabel.relocate(20, 30);
        pointPanel.getChildren().addAll(pointCaption, pointsLabel);
        Label intro = new Label("배경과 캐릭터를 구매하고 장착하세요. 캐릭터는 4줄 삭제 시 등장합니다.");
        intro.getStyleClass().add("v13-dim");
        intro.relocate(LEFT + 2, 150);
        nodes.addAll(List.of(eyebrow, title, pointPanel, intro));

        for (int i = 0; i < skins.size(); i++) nodes.add(buildCard(i));

        message.getStyleClass().add("v13-body");
        message.setId("shop-message");
        message.setPrefWidth(780);
        message.relocate(LEFT, 598);
        Label guide = new Label("← → 스킨 선택  ·  Enter 구매/장착  ·  ESC 돌아가기");
        guide.getStyleClass().add("v13-dim");
        guide.relocate(LEFT, 640);
        Button back = new Button("시작 화면으로");
        back.getStyleClass().add("v13-button");
        back.setFocusTraversable(false);
        size(back, 220, 48);
        back.relocate(LEFT, 672);
        back.setOnAction(event -> onBack.run());
        nodes.addAll(List.of(message, guide, back));

        Button previous = new Button("◀"), next = new Button("▶");
        previous.setOnAction(event -> select(selected - 5)); next.setOnAction(event -> select(selected + 5));
        previous.setId("shop-previous-page"); next.setId("shop-next-page");
        for (Button arrow : List.of(previous, next)) { arrow.getStyleClass().add("v13-button"); arrow.setFocusTraversable(false); size(arrow, 44, 40); }
        previous.relocate(900, 590); next.relocate(1056, 590);
        pageLabel.relocate(962, 598); pageLabel.getStyleClass().add("v13-body");
        nodes.addAll(List.of(previous, pageLabel, next));

        DesignStage stage = new DesignStage(1180, 750);
        stage.fullBleed(sky);
        stage.fullBleed(wall);
        stage.fullBleed(dim);
        stage.layer(nodes.toArray(new Node[0]));
        setCenter(stage);
        GameView.applyV13Fonts(stage);

        selected = Math.max(0, indexOf(settings.getProfile().equippedSkin()));
        setFocusTraversable(true);
        addEventFilter(KeyEvent.KEY_PRESSED, this::onKey);
        refresh();
    }

    private Pane buildCard(int index) {
        Skin skin = skins.get(index);
        Pane card = new Pane();
        card.setId("shop-item-" + skin.id());
        card.getStyleClass().add("v13-panel");
        size(card, CARD_W, CARD_H);
        card.relocate(LEFT + (index % 5) * (CARD_W + GAP), TOP);

        // 미리보기: 기본 하늘 위에 스킨 색을 덮은 모습(게임 배경과 같은 방식)
        Pane preview = new Pane();
        size(preview, 180, 150);
        preview.relocate(10, 10);
        preview.setClip(new Rectangle(180, 150));
        Region previewSky = new Region();
        previewSky.getStyleClass().add("game-sky");
        size(previewSky, 180, 150);
        Region previewWall = new Region();
        previewWall.getStyleClass().add("game-wall");
        size(previewWall, 180, 150);
        preview.getChildren().addAll(previewSky, previewWall);
        if (skin.hasTint()) preview.getChildren().add(tintLayer(skin, 180, 150));
        if (skin.characterImage() != null) {
            var image = new javafx.scene.image.Image(Objects.requireNonNull(getClass().getResource(skin.characterImage())).toExternalForm(), 180, 150, true, true);
            var character = new javafx.scene.image.ImageView(image);
            character.relocate((180 - image.getWidth()) / 2, (150 - image.getHeight()) / 2);
            preview.getChildren().add(character);
        }
        preview.setMouseTransparent(true);

        Label name = new Label(skin.name());
        name.getStyleClass().add("v13-head");
        name.relocate(14, 172);
        Label description = new Label(skin.description());
        description.getStyleClass().add("v13-dim");
        description.setWrapText(true);
        description.setPrefWidth(172);
        description.setMinHeight(54);
        description.setMaxHeight(54);
        description.setAlignment(Pos.TOP_LEFT);
        description.relocate(14, 208);
        Label status = new Label();
        status.getStyleClass().add("v13-sub");
        status.relocate(14, 274);
        Button action = new Button();
        action.setId("shop-action-" + skin.id());
        action.getStyleClass().add("v13-button");
        action.setFocusTraversable(false);
        size(action, 172, 44);
        action.relocate(14, 316);
        action.setOnAction(event -> {
            selected = index;
            act();
        });
        card.setOnMouseClicked(event -> {
            selected = index;
            refresh();
        });
        card.getChildren().addAll(preview, name, description, status, action);
        cards.add(new Card(skin, card, status, action));
        return card;
    }

    /** 스킨 색을 덮는 층(게임 화면의 배경 덮개와 같은 색·진하기). */
    public static Region tintLayer(Skin skin, double width, double height) {
        Region tint = new Region();
        tint.setMouseTransparent(true);
        size(tint, width, height);
        tint.setBackground(new javafx.scene.layout.Background(new javafx.scene.layout.BackgroundFill(
                Color.web(skin.tint(), skin.tintOpacity()), null, null)));
        return tint;
    }

    // ---- 동작 ----

    private void onKey(KeyEvent event) {
        switch (event.getCode()) {
            case LEFT, A -> select(selected - 1);
            case RIGHT, D -> select(selected + 1);
            case ENTER, SPACE -> act();
            case ESCAPE -> onBack.run();
            default -> { return; }
        }
        event.consume();
    }

    private void select(int index) {
        selected = Math.floorMod(index, skins.size());
        refresh();
    }

    private void act() {
        Skin skin = skins.get(selected);
        GuestProfile profile = settings.getProfile();
        Outcome outcome = profile.ownedSkins().contains(skin.id()) ? ShopRules.equip(profile, skin.id())
                : ShopRules.buy(profile, skin.id());
        if (outcome.changed()) {
            try { settings.saveProfile(outcome.profile()); }
            catch (java.io.IOException failure) { message.setText("저장하지 못했습니다. 점수와 보유 상태는 유지됩니다."); refresh(); return; }
        }
        message.setText(describe(outcome, skin, profile));
        refresh();
    }

    static String describe(Outcome outcome, Skin skin, GuestProfile before) {
        return switch (outcome.result()) {
            case BOUGHT -> "「" + skin.name() + "」을(를) 샀어요. 한 번 더 Enter를 누르면 장착합니다.";
            case EQUIPPED -> "「" + skin.name() + "」을(를) 장착했어요. 다음 게임부터 적용됩니다.";
            case NOT_ENOUGH_POINTS -> "점수가 부족해요. 필요 " + skin.price() + " · 보유 " + before.points() + "";
            case ALREADY_EQUIPPED -> "이미 장착한 스킨이에요.";
            case ALREADY_OWNED -> "이미 가진 스킨이에요.";
            case NOT_OWNED, UNKNOWN_SKIN -> "이 스킨은 지금 쓸 수 없어요.";
        };
    }

    /** 점수·카드 상태·선택 표시를 프로필 기준으로 다시 맞춘다. */
    private void refresh() {
        GuestProfile profile = settings.getProfile();
        pointsLabel.setText(String.valueOf(profile.points()));
        pageLabel.setText((selected / 5 + 1) + " / " + ((skins.size() + 4) / 5));
        for (int i = 0; i < cards.size(); i++) {
            Card card = cards.get(i);
            card.pane().setVisible(i / 5 == selected / 5);
            boolean owned = profile.ownedSkins().contains(card.skin().id());
            boolean equipped = profile.equippedSkin().equals(card.skin().id());
            card.status().setText(equipped ? "● 장착 중" : owned ? "보유 중" : "◆ " + card.skin().price() + "점");
            card.action().setText(equipped ? "장착 중" : owned ? "장착" : "구매");
            card.action().setDisable(equipped);
            var classes = card.pane().getStyleClass();
            classes.remove("shop-selected");
            if (i == selected) classes.add("shop-selected");
        }
    }

    private int indexOf(String skinId) {
        for (int i = 0; i < skins.size(); i++) if (skins.get(i).id().equals(skinId)) return i;
        return -1;
    }

    private static void size(Region region, double width, double height) {
        region.setMinSize(width, height);
        region.setPrefSize(width, height);
        region.setMaxSize(width, height);
    }

    // ---- 테스트용 ----

    int selectedIndex() { return selected; }
    List<Button> actionButtons() { return cards.stream().map(Card::action).toList(); }
    Label messageLabel() { return message; }
    Label pointsLabel() { return pointsLabel; }
}
