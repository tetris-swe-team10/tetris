package com.team10.tetris.ui;

import java.util.ArrayList;
import java.util.List;

import com.team10.tetris.game.GameCommand;
import com.team10.tetris.game.versus.PlayerSide;
import com.team10.tetris.input.VersusKeyBindings;

import javafx.geometry.VPos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.input.KeyCode;
import javafx.scene.paint.Color;
import javafx.scene.text.TextAlignment;

/** 키보드 그림에 두 플레이어의 조작키를 색으로 표시한다. 그림에 없는 키는 옆의 목록으로 안내한다. */
public final class KeyboardGuide extends Canvas {
    public static final Color PLAYER1 = Color.web("#f87171");
    public static final Color PLAYER2 = Color.web("#60a5fa");
    private static final double U = 34, GAP = 3;
    private static final double WIDTH_UNITS = 18.6, ROWS = 5;
    private record Key(KeyCode code, String label, double x, double y, double w) {}
    private static final List<Key> LAYOUT = layout();

    public KeyboardGuide() {
        super(WIDTH_UNITS * U, ROWS * U);
    }

    /** 키가 바뀌면 다시 호출해 색을 갱신한다. */
    public void draw(VersusKeyBindings keys) {
        GraphicsContext g = getGraphicsContext2D();
        g.clearRect(0, 0, getWidth(), getHeight());
        g.setTextAlign(TextAlignment.CENTER);
        g.setTextBaseline(VPos.CENTER);
        for (Key key : LAYOUT) {
            VersusKeyBindings.Input input = key.code() == null ? null : keys.inputFor(key.code()).orElse(null);
            double x = key.x() * U, y = key.y() * U, w = key.w() * U - GAP, h = U - GAP;
            g.setFill(input == null ? Color.web("#1e293b") : input.player() == PlayerSide.PLAYER1 ? PLAYER1 : PLAYER2);
            g.fillRoundRect(x, y, w, h, 6, 6);
            g.setStroke(Color.web("#475569"));
            g.strokeRoundRect(x, y, w, h, 6, 6);
            if (input == null) {
                g.setFill(Color.web("#94a3b8"));
                g.setFont(AppFonts.bold(10));
                g.fillText(key.label(), x + w / 2, y + h / 2, w - 4);
            } else {
                g.setFill(Color.web("#0b1220"));
                g.setFont(AppFonts.bold(11));
                g.fillText(key.label(), x + w / 2, y + h * 0.32, w - 4);
                g.setFont(AppFonts.bold(9));
                g.fillText(shortName(input.command()), x + w / 2, y + h * 0.72, w - 2);
            }
        }
    }

    static String shortName(GameCommand command) {
        return switch (command) {
            case LEFT -> "왼쪽";
            case RIGHT -> "오른쪽";
            case DOWN -> "내리기";
            case ROTATE -> "회전";
            case HARD_DROP -> "즉시";
            case HOLD -> "보관";
        };
    }

    /** 그림에 나타나는 키 코드. 목록 안내와 비교하는 테스트에서 쓴다. */
    static boolean isDrawn(KeyCode code) {
        return LAYOUT.stream().anyMatch(k -> k.code() == code);
    }

    private static List<Key> layout() {
        List<Key> keys = new ArrayList<>();
        row(keys, 0, new Object[][] {{KeyCode.BACK_QUOTE, "`", 1.0}, {KeyCode.DIGIT1, "1", 1.0}, {KeyCode.DIGIT2, "2", 1.0},
                {KeyCode.DIGIT3, "3", 1.0}, {KeyCode.DIGIT4, "4", 1.0}, {KeyCode.DIGIT5, "5", 1.0}, {KeyCode.DIGIT6, "6", 1.0},
                {KeyCode.DIGIT7, "7", 1.0}, {KeyCode.DIGIT8, "8", 1.0}, {KeyCode.DIGIT9, "9", 1.0}, {KeyCode.DIGIT0, "0", 1.0},
                {KeyCode.MINUS, "-", 1.0}, {KeyCode.EQUALS, "=", 1.0}, {KeyCode.BACK_SPACE, "Back", 2.0}});
        row(keys, 1, new Object[][] {{null, "Tab", 1.5}, {KeyCode.Q, "Q", 1.0}, {KeyCode.W, "W", 1.0}, {KeyCode.E, "E", 1.0},
                {KeyCode.R, "R", 1.0}, {KeyCode.T, "T", 1.0}, {KeyCode.Y, "Y", 1.0}, {KeyCode.U, "U", 1.0}, {KeyCode.I, "I", 1.0},
                {KeyCode.O, "O", 1.0}, {KeyCode.P, "P", 1.0}, {KeyCode.OPEN_BRACKET, "[", 1.0}, {KeyCode.CLOSE_BRACKET, "]", 1.0},
                {KeyCode.BACK_SLASH, "\\", 1.5}});
        row(keys, 2, new Object[][] {{KeyCode.CAPS, "Caps", 1.75}, {KeyCode.A, "A", 1.0}, {KeyCode.S, "S", 1.0},
                {KeyCode.D, "D", 1.0}, {KeyCode.F, "F", 1.0}, {KeyCode.G, "G", 1.0}, {KeyCode.H, "H", 1.0}, {KeyCode.J, "J", 1.0},
                {KeyCode.K, "K", 1.0}, {KeyCode.L, "L", 1.0}, {KeyCode.SEMICOLON, ";", 1.0}, {KeyCode.QUOTE, "'", 1.0},
                {KeyCode.ENTER, "Enter", 2.25}});
        row(keys, 3, new Object[][] {{null, "Shift", 2.25}, {KeyCode.Z, "Z", 1.0}, {KeyCode.X, "X", 1.0}, {KeyCode.C, "C", 1.0},
                {KeyCode.V, "V", 1.0}, {KeyCode.B, "B", 1.0}, {KeyCode.N, "N", 1.0}, {KeyCode.M, "M", 1.0},
                {KeyCode.COMMA, ",", 1.0}, {KeyCode.PERIOD, ".", 1.0}, {KeyCode.SLASH, "/", 1.0}, {null, "Shift", 2.75}});
        row(keys, 4, new Object[][] {{null, "Ctrl", 1.25}, {null, "Win", 1.25}, {null, "Alt", 1.25}, {KeyCode.SPACE, "Space", 6.25},
                {null, "Alt", 1.25}, {null, "Win", 1.25}, {null, "Menu", 1.25}, {null, "Ctrl", 1.25}});
        keys.add(new Key(KeyCode.UP, "↑", 16.6, 3, 1));
        keys.add(new Key(KeyCode.LEFT, "←", 15.6, 4, 1));
        keys.add(new Key(KeyCode.DOWN, "↓", 16.6, 4, 1));
        keys.add(new Key(KeyCode.RIGHT, "→", 17.6, 4, 1));
        return List.copyOf(keys);
    }

    private static void row(List<Key> keys, double y, Object[][] cells) {
        double x = 0;
        for (Object[] cell : cells) {
            keys.add(new Key((KeyCode) cell[0], (String) cell[1], x, y, (Double) cell[2]));
            x += (Double) cell[2];
        }
    }
}
