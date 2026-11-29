package com.team10.tetris.settings;

import java.util.Objects;
import java.util.function.Consumer;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.skin.ComboBoxListViewSkin;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.control.Separator;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * 전체 설정 화면과 일시정지 창이 함께 사용하는 설정 항목 모음.
 * P2P 게임 중 창({@link #forP2pGame})은 내 화면에만 영향을 주는 항목(화면 모드·조작 키·색맹 모드)과 저장만 보여 준다.
 */
public final class SettingsPanel extends VBox {
    private final GameSettings settings;
    private final boolean p2pGame;
    private final Consumer<DisplayMode> onDisplayModeChanged;
    private final Runnable onScoreReset;
    private final Runnable onKeyChangeRequested;
    private final Label persistenceStatus = new Label();

    public SettingsPanel(
            GameSettings settings,
            Consumer<DisplayMode> onDisplayModeChanged,
            Runnable onScoreReset,
            Runnable onKeyChangeRequested) {
        this(settings, onDisplayModeChanged, onScoreReset, onKeyChangeRequested, false);
    }

    private SettingsPanel(
            GameSettings settings,
            Consumer<DisplayMode> onDisplayModeChanged,
            Runnable onScoreReset,
            Runnable onKeyChangeRequested,
            boolean p2pGame) {
        this.p2pGame = p2pGame;
        this.settings = Objects.requireNonNull(settings);
        this.onDisplayModeChanged = Objects.requireNonNull(onDisplayModeChanged);
        this.onScoreReset = Objects.requireNonNull(onScoreReset);
        this.onKeyChangeRequested = onKeyChangeRequested;

        getStyleClass().add("settings-panel");
        setSpacing(12);
        setMinWidth(0);
        setMinHeight(VBox.USE_PREF_SIZE);

        rebuild();
    }

    /**
     * P2P 게임 중 ESC 창용. 두 사람의 규칙을 바꾸는 항목(낙하 속도·데모 모드)과
     * 게임과 관계없는 항목(화면 흔들림·점수 초기화·설정 초기화)은 뺀다.
     */
    public static SettingsPanel forP2pGame(GameSettings settings, Consumer<DisplayMode> onDisplayModeChanged) {
        return new SettingsPanel(settings, onDisplayModeChanged, () -> { }, null, true);
    }

    private void rebuild() {
        getChildren().clear();
        if (p2pGame) {
            getChildren().addAll(
                    createDisplayModeSection(),
                    new Separator(),
                    createControlsSection(null),
                    new Separator(),
                    createToggleSection(
                            "색맹 모드",
                            "색상 외에도 블록을 쉽게 구분할 수 있도록 표시합니다.",
                            settings.isColorBlindMode(),
                            settings::setColorBlindMode),
                    persistenceStatus);
            return;
        }
        VBox demoItems = createDemoItemSection();
        demoItems.setVisible(settings.isDemoMode());
        demoItems.setManaged(settings.isDemoMode());

        getChildren().addAll(
                createDropSpeedSection(),
                new Separator(),
                createDisplayModeSection(),
                new Separator(),
                createControlsSection(onKeyChangeRequested),
                new Separator(),
                createToggleSection(
                        "색맹 모드",
                        "색상 외에도 블록을 쉽게 구분할 수 있도록 표시합니다.",
                        settings.isColorBlindMode(),
                        settings::setColorBlindMode),
                createToggleSection(
                        "화면 흔들림",
                        "1인 게임에서 블록이 내려앉거나 줄이 지워질 때 화면을 위아래로 흔듭니다.",
                        settings.isScreenShake(),
                        settings::setScreenShake),
                createToggleSection(
                        "데모 모드",
                        "ON이면 아래 지정한 줄 간격으로 아이템을 지급합니다.",
                        settings.isDemoMode(),
                        enabled -> {
                            settings.setDemoMode(enabled);
                            demoItems.setVisible(enabled);
                            demoItems.setManaged(enabled);
                        }),
                demoItems,
                new Separator(),
                createScoreSection(),
                persistenceStatus);
    }

    private VBox createDemoItemSection() {
        VBox section = createSection("데모 아이템 지급 간격",
                "데모 ON · 아이템 모드에서만 적용됩니다. 변경 후 새로 지우는 줄부터 계산합니다.");
        Label value = new Label(settings.getDemoItemLines() + "줄마다");
        value.getStyleClass().add("settings-section-title");
        Button less = new Button("−");
        Button more = new Button("+");
        less.setId("demo-item-lines-less");
        more.setId("demo-item-lines-more");
        less.setAccessibleText("아이템 지급 간격 줄이기");
        more.setAccessibleText("아이템 지급 간격 늘리기");
        less.setOnAction(event -> {
            settings.setDemoItemLines(Math.max(1, settings.getDemoItemLines() - 1));
            value.setText(settings.getDemoItemLines() + "줄마다");
        });
        more.setOnAction(event -> {
            settings.setDemoItemLines(Math.min(100, settings.getDemoItemLines() + 1));
            value.setText(settings.getDemoItemLines() + "줄마다");
        });
        HBox row = new HBox(12, less, value, more);
        row.setAlignment(Pos.CENTER_LEFT);
        section.getChildren().add(row);
        return section;
    }

    private VBox createDropSpeedSection() {
        VBox section = createSection(
                "기본 낙하 속도",
                "시작 간격을 선택합니다. 이후 줄 삭제에 따른 가속량은 난이도에 따릅니다.");

        ToggleGroup group = new ToggleGroup();
        HBox choices = new HBox(10);
        choices.getStyleClass().add("settings-choice-row");

        for (DropSpeed speed : DropSpeed.values()) {
            ToggleButton button = new ToggleButton(speed.label());
            button.setToggleGroup(group);
            button.setSelected(speed == settings.getDropSpeed());
            button.setMaxWidth(Double.MAX_VALUE);
            button.setOnAction(event -> {
                settings.setDropSpeed(speed);
                button.setSelected(true);
            });
            HBox.setHgrow(button, Priority.ALWAYS);
            choices.getChildren().add(button);
        }

        section.getChildren().add(choices);
        return section;
    }

    private VBox createDisplayModeSection() {
        VBox section = createSection(
                "화면 모드",
                "목록을 열어 애플리케이션 표시 방식을 선택합니다.");

        ComboBox<DisplayMode> modes = new ComboBox<>();
        modes.getItems().setAll(DisplayMode.values());
        modes.setValue(settings.getDisplayMode());
        modes.setMaxWidth(Double.MAX_VALUE);
        modes.setOnShown(event -> {
            if (modes.getSkin() instanceof ComboBoxListViewSkin<?> skin
                    && skin.getPopupContent() instanceof ListView<?> list) {
                list.getFocusModel().focus(modes.getSelectionModel().getSelectedIndex());
                if (list.getProperties().putIfAbsent("settings-mode-keys", true) == null) {
                    list.addEventFilter(KeyEvent.KEY_PRESSED, key -> {
                        KeyCode code = key.getCode();
                        if (code == KeyCode.UP || code == KeyCode.DOWN
                                || code == KeyCode.LEFT || code == KeyCode.RIGHT) {
                            int delta = code == KeyCode.UP || code == KeyCode.LEFT ? -1 : 1;
                            int next = Math.floorMod(list.getFocusModel().getFocusedIndex() + delta,
                                    modes.getItems().size());
                            list.getFocusModel().focus(next);
                            list.scrollTo(next);
                            key.consume();
                        } else if (code == KeyCode.HOME || code == KeyCode.END
                                || code == KeyCode.PAGE_UP || code == KeyCode.PAGE_DOWN) {
                            int next = code == KeyCode.HOME || code == KeyCode.PAGE_UP
                                    ? 0 : modes.getItems().size() - 1;
                            list.getFocusModel().focus(next);
                            list.scrollTo(next);
                            key.consume();
                        } else if (code == KeyCode.ENTER || code == KeyCode.SPACE) {
                            int index = list.getFocusModel().getFocusedIndex();
                            modes.hide();
                            if (index >= 0) modes.setValue(modes.getItems().get(index));
                            modes.requestFocus();
                            key.consume();
                        } else if (code == KeyCode.ESCAPE || code == KeyCode.TAB) {
                            modes.hide();
                            modes.requestFocus();
                            key.consume();
                        } else {
                            // 기본 문자 검색 등으로 확인 없이 값이 적용되는 것을 막는다.
                            key.consume();
                        }
                    });
                }
            }
        });
        modes.setOnAction(event -> {
            DisplayMode selected = modes.getValue();
            if (selected != null) {
                settings.setDisplayMode(selected);
                onDisplayModeChanged.accept(selected);
            }
        });

        section.getChildren().add(modes);
        return section;
    }

    private VBox createControlsSection(Runnable onKeyChangeRequested) {
        VBox section = createSection(
                "조작 키",
                settings.getKeyBindings().description());
        Button changeButton = new Button("키 변경");
        changeButton.getStyleClass().add("secondary-button");
        changeButton.setId("change-keys");
        changeButton.setOnAction(event -> {
            if (onKeyChangeRequested != null) { onKeyChangeRequested.run(); return; }
            KeyBindingDialog dialog = new KeyBindingDialog(getScene() == null ? null : getScene().getWindow(),
                    settings.getKeyBindings());
            dialog.showAndWait().ifPresent(keys -> {
                settings.setKeyBindings(keys);
                ((Label) section.getChildren().get(1)).setText(keys.description());
                persistenceStatus.setText("키를 변경했습니다. 재실행 후에도 유지하려면 설정 저장을 눌러 주세요.");
            });
            changeButton.requestFocus();
        });
        section.getChildren().add(changeButton);
        return section;
    }

    private VBox createToggleSection(
            String title,
            String description,
            boolean selected,
            Consumer<Boolean> onChanged) {
        VBox text = createSection(title, description);
        ToggleButton toggle = new ToggleButton();
        toggle.getStyleClass().add("switch-button");
        toggle.setMinWidth(Region.USE_PREF_SIZE);
        toggle.setSelected(selected);
        updateToggleText(toggle);
        toggle.setOnAction(event -> {
            onChanged.accept(toggle.isSelected());
            updateToggleText(toggle);
        });

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox row = new HBox(16, text, spacer, toggle);
        row.setAlignment(Pos.CENTER_LEFT);
        return new VBox(row);
    }

    /** 화면 하단: 복귀 버튼은 왼쪽, 저장·초기화는 오른쪽에 배치한다. */
    public HBox createFooter(Button... navigationButtons) {
        Button save = new Button("설정 저장");
        save.setId("save-settings"); save.getStyleClass().add("primary-button");
        save.setOnAction(event -> {
            try {
                settings.save(); persistenceStatus.setText("설정을 저장했습니다.");
            } catch (java.io.IOException exception) {
                persistenceStatus.setText("설정을 저장하지 못했습니다. 저장 위치와 권한을 확인해 주세요.");
            }
        });
        Button reset = new Button("설정 초기화");
        reset.setId("reset-settings"); reset.getStyleClass().add("secondary-button");
        reset.setOnAction(event -> {
            try {
                settings.resetDefaults();
                onDisplayModeChanged.accept(settings.getDisplayMode());
                persistenceStatus.setText("기본 설정을 복원하고 저장했습니다. 점수 기록은 유지됩니다.");
                rebuild();
                javafx.application.Platform.runLater(() -> {
                    reset.requestFocus();
                });
            } catch (java.io.IOException exception) {
                persistenceStatus.setText("설정 초기화에 실패했습니다. 기존 설정을 유지합니다.");
            }
        });
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox actions = new HBox(10);
        actions.getChildren().addAll(navigationButtons);
        actions.getChildren().add(spacer);
        actions.getChildren().add(save);
        if (!p2pGame) actions.getChildren().add(reset);
        actions.setId("settings-footer");
        actions.getStyleClass().add("settings-actions");
        persistenceStatus.setId("settings-save-status");
        persistenceStatus.setWrapText(true); persistenceStatus.getStyleClass().add("settings-description");
        persistenceStatus.visibleProperty().bind(persistenceStatus.textProperty().isNotEmpty());
        persistenceStatus.managedProperty().bind(persistenceStatus.visibleProperty());
        return actions;
    }

    private VBox createScoreSection() {
        VBox section = createSection(
                "스코어보드",
                "저장된 게임 기록을 모두 삭제합니다.");
        Button resetButton = new Button("점수 초기화");
        resetButton.getStyleClass().add("danger-button");
        resetButton.setOnAction(event -> onScoreReset.run());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox resetRow = new HBox(spacer, resetButton);
        resetRow.setAlignment(Pos.CENTER_RIGHT);
        section.getChildren().add(resetRow);
        return section;
    }

    private VBox createSection(String title, String description) {
        Label titleLabel = new Label(title);
        titleLabel.getStyleClass().add("settings-section-title");
        Label descriptionLabel = new Label(description);
        descriptionLabel.getStyleClass().add("settings-description");
        descriptionLabel.setWrapText(true);
        VBox section = new VBox(6, titleLabel, descriptionLabel);
        section.setMinWidth(0);
        return section;
    }

    private void updateToggleText(ToggleButton toggle) {
        toggle.setText(toggle.isSelected() ? "ON" : "OFF");
    }
}
