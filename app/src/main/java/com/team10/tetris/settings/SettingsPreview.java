package com.team10.tetris.settings;

import com.team10.tetris.game.Tetromino;
import com.team10.tetris.game.TetrominoType;

import com.team10.tetris.ui.BlockPalette;
import com.team10.tetris.ui.CanvasBoardRenderer;

import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/** Block and keyboard reference alongside the settings list. */
final class SettingsPreview extends VBox {
    private final VBox blocksColumn;
    private final VBox keysColumn;
    private final Separator separator = new Separator();
    private final Label note = label("키를 바꾼 뒤 「설정 저장」을 눌러야 재실행 후에도 유지됩니다.", "settings-description");

    SettingsPreview(GameSettings settings) {
        super(8);
        getStyleClass().addAll("settings-panel", "settings-preview");
        setMinWidth(USE_PREF_SIZE);
        setPrefWidth(224);
        blocksColumn = new VBox(8,
                label("PREVIEW", "settings-eyebrow"),
                label("블록 미리보기", "settings-section-title"),
                blocks(settings));
        keysColumn = new VBox(8,
                label("KEYS", "settings-eyebrow"),
                key("↑ ↓", "항목 이동"), key("← →", "옵션 이동"),
                key("Enter", "선택 · 확정"), key("ESC", "뒤로"));
        note.setWrapText(true);
        note.setMaxWidth(190);
        setPortrait(false);
    }

    /** 세로 화면(Final v2 I-P5)이면 블록 미리보기와 KEYS를 왼쪽·오른쪽 두 칸으로 나란히 놓는다. */
    void setPortrait(boolean portrait) {
        getChildren().clear();
        keysColumn.getChildren().remove(note);
        if (portrait) {
            keysColumn.getChildren().add(note);
            HBox columns = new HBox(60, blocksColumn, keysColumn);
            getChildren().add(columns);
        } else {
            getChildren().addAll(blocksColumn, separator, keysColumn);
        }
    }

    private static VBox blocks(GameSettings settings) {
        TetrominoType[] types = {TetrominoType.I, TetrominoType.O, TetrominoType.T, TetrominoType.S,
                TetrominoType.Z, TetrominoType.J, TetrominoType.L};
        Canvas normal = new Canvas(188, 66);
        Canvas accessible = new Canvas(188, 22);
        normal.setAccessibleText("기본 블록 일곱 종류");
        accessible.setAccessibleText("색맹 모드 블록 일곱 종류");
        int[] x = {0, 57, 89, 137, 0, 43, 88};
        for (int i = 0; i < types.length; i++) {
            int[][] shape = new Tetromino(types[i], 0, 0).getShape();
            for (int row = 0; row < shape.length; row++) {
                for (int col = 0; col < shape[row].length; col++) {
                    if (shape[row][col] != 0) {
                        CanvasBoardRenderer.drawSwatch(normal.getGraphicsContext2D(),
                                x[i] + col * 13, (i < 4 ? 0 : 34) + row * 13, 13, BlockPalette.NORMAL, types[i]);
                    }
                }
            }
            CanvasBoardRenderer.drawSwatch(accessible.getGraphicsContext2D(),
                    i * 27, 0, 22, BlockPalette.COLOR_BLIND, types[i]);
        }
        return new VBox(6,
                paletteRow("기본", normal, settings.colorBlindModeProperty().not()),
                paletteRow("색맹 모드 (색 + 무늬)", accessible, settings.colorBlindModeProperty()));
    }

    private static VBox paletteRow(String caption, Canvas canvas, javafx.beans.value.ObservableBooleanValue active) {
        Label selected = label("사용 중", "settings-palette-current");
        selected.visibleProperty().bind(active);
        HBox header = new HBox(8, label(caption, "settings-description"), selected);
        header.setAlignment(Pos.CENTER_LEFT);
        return new VBox(4, header, canvas);
    }

    private static HBox key(String key, String action) {
        HBox row = new HBox(12, label(key, "settings-keycap"), label(action, "settings-section-title"));
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private static Label label(String text, String styleClass) {
        Label label = new Label(text);
        label.getStyleClass().add(styleClass);
        return label;
    }
}
