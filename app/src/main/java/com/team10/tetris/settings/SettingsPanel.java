package com.team10.tetris.settings;

import java.util.Objects;
import java.util.function.Consumer;

import com.team10.tetris.game.Difficulty;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.skin.ComboBoxListViewSkin;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.control.Slider;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * 전체 설정 화면과 일시정지 창이 함께 사용하는 설정 항목 모음.
 * P2P 게임 중 창({@link #forP2pGame})은 내 화면에만 영향을 주는 항목(화면 모드·조작 키·색맹 모드·화면 흔들림)과 저장만 보여 준다.
 */
public final class SettingsPanel extends VBox {
    private final GameSettings settings;
    private final boolean p2pGame;
    private final boolean inGame;
    private final Consumer<DisplayMode> onDisplayModeChanged;
    private final Runnable onScoreReset;
    private final Runnable onKeyChangeRequested;
    private final Label persistenceStatus = new Label();
    private SettingsData savedSettings;

    public SettingsPanel(
            GameSettings settings,
            Consumer<DisplayMode> onDisplayModeChanged,
            Runnable onScoreReset,
            Runnable onKeyChangeRequested) {
        this(settings, onDisplayModeChanged, onScoreReset, onKeyChangeRequested, false, false);
    }

    /** 게임 중 일시정지 창용. 난이도는 게임을 시작할 때 정한 값이 기록에 쓰이므로 여기서 바꾸지 않는다. */
    public static SettingsPanel forPause(
            GameSettings settings,
            Consumer<DisplayMode> onDisplayModeChanged,
            Runnable onScoreReset,
            Runnable onKeyChangeRequested) {
        return new SettingsPanel(settings, onDisplayModeChanged, onScoreReset, onKeyChangeRequested, false, true);
    }

    private SettingsPanel(
            GameSettings settings,
            Consumer<DisplayMode> onDisplayModeChanged,
            Runnable onScoreReset,
            Runnable onKeyChangeRequested,
            boolean p2pGame,
            boolean inGame) {
        this.p2pGame = p2pGame;
        this.inGame = inGame;
        this.settings = Objects.requireNonNull(settings);
        savedSettings = settings.snapshot();
        this.onDisplayModeChanged = Objects.requireNonNull(onDisplayModeChanged);
        this.onScoreReset = Objects.requireNonNull(onScoreReset);
        this.onKeyChangeRequested = onKeyChangeRequested;

        getStyleClass().add("settings-panel");
        setSpacing(4);
        setMinWidth(0);
        setMinHeight(VBox.USE_PREF_SIZE);

        rebuild();
    }

    /**
     * P2P 게임 중 ESC 창용. 두 사람의 규칙을 바꾸는 항목(난이도·데모 모드)과
     * 게임과 관계없는 항목(점수 초기화·설정 초기화)은 뺀다.
     */
    public static SettingsPanel forP2pGame(GameSettings settings, Consumer<DisplayMode> onDisplayModeChanged) {
        return new SettingsPanel(settings, onDisplayModeChanged, () -> { }, null, true, true);
    }

    private void rebuild() {
        getChildren().clear();
        if (p2pGame) {
            getChildren().addAll(
                    createDisplayModeSection(),
                    createControlsSection(null),
                    createToggleSection(
                            "색맹 모드",
                            "색상 외에도 블록을 쉽게 구분할 수 있도록 표시합니다.",
                            settings.isColorBlindMode(),
                            settings::previewColorBlindMode),
                    createScreenShakeSection());
            return;
        }
        VBox demoItems = createDemoItemSection();
        demoItems.setDisable(!settings.isDemoMode());

        if (!inGame) getChildren().add(createDifficultySection());
        getChildren().addAll(
                createDisplayModeSection(),
                createControlsSection(onKeyChangeRequested),
                createToggleSection(
                        "색맹 모드",
                        "색상 외에도 블록을 쉽게 구분할 수 있도록 표시합니다.",
                        settings.isColorBlindMode(),
                        settings::previewColorBlindMode),
                createScreenShakeSection(),
                createToggleSection(
                        "데모 모드",
                        "ON: 6 한 줄 · 7 네 줄 삭제 · 8 종료 10초 전. 아이템 지급 간격도 조절합니다.",
                        settings.isDemoMode(),
                        enabled -> {
                            settings.setDemoMode(enabled);
                            demoItems.setDisable(!enabled);
                        }),
                demoItems,
                createVolumeSection("배경음 음량", "메뉴와 게임 배경음의 크기입니다.",
                        settings.getBgmVolume(), value -> settings.setBgmVolume(value, false)),
                createVolumeSection("착지음 음량", "블록이 내려앉을 때 나는 효과음의 크기입니다.",
                        settings.getEffectVolume(), value -> settings.setEffectVolume(value, false)),
                createVolumeSection("공격음 음량", "공격을 보내거나 받을 때 나는 효과음의 크기입니다.",
                        settings.getAttackVolume(), value -> settings.setAttackVolume(value, false)),
                createNicknameSection(),
                createScoreSection());

    }

    private VBox createScreenShakeSection() {
        return createToggleSection(
                "화면 흔들림",
                "1인 게임과 대전에서 블록이 내려앉거나 줄을 지울 때 보드에 흔들림 효과를 적용합니다.",
                settings.isScreenShake(),
                settings::setScreenShake);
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
        row.getStyleClass().add("settings-choice-row");
        return attachControl(section, row);
    }

    /** R2: 설정에서 easy·normal·hard 난이도를 고른다. 고르는 즉시 저장되고, 게임 시작 때 고르는 값과 같다. */
    private VBox createDifficultySection() {
        VBox section = createSection("난이도", "게임 시작 때 고르는 난이도와 같은 값입니다. 줄 삭제에 따른 가속량이 난이도에 따릅니다.");

        ToggleGroup group = new ToggleGroup();
        HBox choices = new HBox(10);
        choices.getStyleClass().addAll("settings-choice-row", "settings-speed-row");

        for (Difficulty difficulty : Difficulty.values()) {
            ToggleButton button = new ToggleButton(difficulty.toString());
            button.setToggleGroup(group);
            button.setSelected(difficulty == settings.getDifficulty());
            button.setMinWidth(Region.USE_PREF_SIZE);
            button.setOnAction(event -> {
                settings.setDifficulty(difficulty);
                button.setSelected(true);
            });
            choices.getChildren().add(button);
        }

        return attachControl(section, choices);
    }

    /** 음량: 0~100을 5 단위로 움직이는 슬라이더와 현재 값. 마우스로 끌거나 ←→로 5씩 바꾼다. */
    private VBox createVolumeSection(String title, String description, int current,
            java.util.function.IntConsumer onChanged) {
        VBox text = createSection(title, description);
        Slider slider = new Slider(0, 100, current);
        slider.getStyleClass().add("volume-slider");
        slider.setMajorTickUnit(5);
        slider.setMinorTickCount(0);
        slider.setSnapToTicks(true);
        slider.setBlockIncrement(5);
        slider.setPrefWidth(200);
        slider.setFocusTraversable(true);
        Label value = new Label(volumeText(current));
        value.getStyleClass().add("settings-section-title");
        value.setMinWidth(56);
        value.setAlignment(Pos.CENTER_RIGHT);
        // 미리 듣기는 즉시 반영하되 파일 저장은 설정 저장 버튼에서만 한다.
        slider.valueProperty().addListener((observable, before, after) -> {
            int volume = (int) Math.round(after.doubleValue());
            value.setText(volumeText(volume));
            if (volume != (int) Math.round(before.doubleValue())) onChanged.accept(volume);
        });
        HBox control = new HBox(12, slider, value);
        control.setAlignment(Pos.CENTER_RIGHT);
        return attachControl(text, control);
    }

    private static String volumeText(int volume) { return volume == 0 ? "끔" : volume + "%"; }

    private VBox createDisplayModeSection() {
        VBox section = createSection(
                "화면 모드",
                "목록을 열어 애플리케이션 표시 방식을 선택합니다.");

        ComboBox<DisplayMode> modes = new ComboBox<>();
        modes.getItems().setAll(DisplayMode.values());
        modes.setValue(settings.getDisplayMode());
        modes.setPrefWidth(160);
        modes.setOnShown(event -> {
            if (modes.getSkin() instanceof ComboBoxListViewSkin<?> skin
                    && skin.getPopupContent() instanceof ListView<?> list) {
                list.getFocusModel().focus(modes.getSelectionModel().getSelectedIndex());
                if (list.getProperties().putIfAbsent("settings-mode-keys", true) == null) {
                    list.getStyleClass().add("settings-mode-popup");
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

        return attachControl(section, modes);
    }

    private VBox createControlsSection(Runnable onKeyChangeRequested) {
        VBox section = createSection(
                "조작 키",
                settings.getKeyBindings().description());
        Button changeButton = new Button("키 변경");
        changeButton.setMinWidth(Region.USE_PREF_SIZE);

        changeButton.getStyleClass().add("secondary-button");
        changeButton.setId("change-keys");
        changeButton.setOnAction(event -> {
            if (onKeyChangeRequested != null) { onKeyChangeRequested.run(); return; }
            KeyBindingDialog dialog = new KeyBindingDialog(getScene() == null ? null : getScene().getWindow(),
                    settings.getKeyBindings());
            dialog.showAndWait().ifPresent(keys -> {
                settings.setKeyBindings(keys);
                ((Label) section.getChildren().get(1)).setText(keys.description());
                persistenceStatus.setText("키를 변경했습니다. 적용하려면 설정 저장을 눌러 주세요.");
            });
            changeButton.requestFocus();
        });
        return attachControl(section, changeButton);
    }

    private VBox createToggleSection(
            String title,
            String description,
            boolean selected,
            Consumer<Boolean> onChanged) {
        VBox text = createSection(title, description);
        ToggleGroup group = new ToggleGroup();
        ToggleButton off = new ToggleButton("OFF");
        ToggleButton on = new ToggleButton("ON");
        for (ToggleButton button : new ToggleButton[] {off, on}) {
            button.setToggleGroup(group);
            button.setAccessibleText(title + " " + button.getText());
        }
        off.setSelected(!selected);
        on.setSelected(selected);
        off.setOnAction(event -> {
            off.setSelected(true);
            onChanged.accept(false);
        });
        on.setOnAction(event -> {
            on.setSelected(true);
            onChanged.accept(true);
        });

        HBox segment = new HBox(2, off, on);
        segment.getStyleClass().addAll("settings-choice-row", "settings-switch-row");
        return attachControl(text, segment);
    }

    /** 화면 하단: 복귀 버튼은 왼쪽, 저장·초기화는 오른쪽에 배치한다. */
    public HBox createFooter(Button... navigationButtons) {
        for (Button button : navigationButtons)
            button.addEventFilter(javafx.event.ActionEvent.ACTION, event -> discardChanges());
        Button save = new Button("설정 저장");
        save.setId("save-settings"); save.getStyleClass().add("primary-button");
        save.setOnAction(event -> {
            try {
                settings.save();
                savedSettings = settings.snapshot();
                persistenceStatus.setText("설정을 저장했습니다.");
            } catch (java.io.IOException exception) {
                persistenceStatus.setText("설정을 저장하지 못했습니다. 저장 위치와 권한을 확인해 주세요.");
            }
        });
        Button reset = new Button("설정 초기화");
        reset.setId("reset-settings"); reset.getStyleClass().add("secondary-button");
        reset.setOnAction(event -> {
            try {
                settings.resetDefaults();
                savedSettings = settings.snapshot();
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
        HBox actions = new HBox(10);
        actions.getChildren().addAll(navigationButtons);
        persistenceStatus.setMinWidth(0);
        persistenceStatus.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(persistenceStatus, Priority.ALWAYS);
        actions.getChildren().add(persistenceStatus);
        if (!p2pGame) actions.getChildren().add(reset);
        actions.getChildren().add(save);
        actions.setId("settings-footer");
        actions.getStyleClass().add("settings-actions");
        persistenceStatus.setId("settings-save-status");
        persistenceStatus.setWrapText(true);
        persistenceStatus.getStyleClass().addAll("settings-description", "settings-save-status");
        persistenceStatus.visibleProperty().bind(persistenceStatus.textProperty().isNotEmpty());


        return actions;
    }

    /** 마지막 저장 이후의 변경만 되돌리고 저장한 값은 유지한다. */
    public void discardChanges() {
        DisplayMode before = settings.getDisplayMode();
        settings.restore(savedSettings);
        if (before != savedSettings.displayMode()) onDisplayModeChanged.accept(savedSettings.displayMode());
    }

    /** 게스트 닉네임: 현재 이름을 보여 주고 「변경」으로 창을 연다. */
    private VBox createNicknameSection() {
        VBox section = createSection("닉네임", "현재: " + settings.getNickname() + " · 대전 상대에게 보이는 이름입니다.");
        Button change = new Button("변경");
        change.getStyleClass().add("secondary-button");
        change.setId("change-nickname");
        change.setOnAction(event -> {
            NicknameDialog dialog = new NicknameDialog(getScene() == null ? null : getScene().getWindow(), settings.getNickname());
            dialog.showAndWait().ifPresent(name -> {
                settings.setNickname(name);
                ((Label) section.getChildren().get(1)).setText("현재: " + settings.getNickname() + " · 대전 상대에게 보이는 이름입니다.");
                persistenceStatus.setText("닉네임을 바꿨습니다.");
            });
            change.requestFocus();
        });
        return attachControl(section, change);
    }

    private VBox createScoreSection() {
        VBox section = createSection(
                "스코어보드",
                "저장된 게임 기록을 모두 삭제합니다.");
        Button resetButton = new Button("점수 초기화");
        resetButton.getStyleClass().add("danger-button");
        resetButton.setOnAction(event -> onScoreReset.run());

        return attachControl(section, resetButton);
    }

    private static VBox attachControl(VBox text, Node control) {
        HBox.setHgrow(text, Priority.ALWAYS);
        HBox line = new HBox(12, text, control);
        line.setAlignment(Pos.CENTER_LEFT);
        VBox row = new VBox(line);
        row.getStyleClass().add("settings-row");
        return row;
    }

    private VBox createSection(String title, String description) {
        Label titleLabel = new Label(title);
        titleLabel.getStyleClass().add("settings-section-title");
        Label descriptionLabel = new Label(description);
        descriptionLabel.getStyleClass().add("settings-description");
        descriptionLabel.setWrapText(true);
        VBox section = new VBox(0, titleLabel, descriptionLabel);
        section.setMinWidth(0);
        return section;
    }

}
