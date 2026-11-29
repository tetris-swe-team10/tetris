package com.team10.tetris.ui;

import javafx.scene.input.KeyCode;

/** 키캡에 적을 짧은 글자. */
public final class KeyText {
    private KeyText() {}

    public static String of(KeyCode code) {
        return switch (code) {
            case LEFT -> "←";
            case RIGHT -> "→";
            case UP -> "↑";
            case DOWN -> "↓";
            case SPACE -> "Space";
            case ENTER -> "Enter";
            case SLASH -> "/";
            case PERIOD -> ".";
            case COMMA -> ",";
            case SEMICOLON -> ";";
            case QUOTE -> "'";
            case OPEN_BRACKET -> "[";
            case CLOSE_BRACKET -> "]";
            case BACK_SLASH -> "\\";
            case MINUS -> "-";
            case EQUALS -> "=";
            case BACK_QUOTE -> "`";
            default -> code.getName();
        };
    }

    /** 한 글자 키는 좁게, 긴 이름은 넓게 그리기 위한 판단. */
    public static boolean isShort(String text) {
        return text.length() <= 1;
    }
}
