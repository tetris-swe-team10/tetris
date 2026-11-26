package com.team10.tetris.ui;

import java.util.HashMap;
import java.util.Map;

import javafx.scene.image.Image;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;

/**
 * V12 Wall Siege의 돌 벽돌 질감 블록 한 칸. 바탕색에 거친 점 무늬(고정된 값이라 깜빡이지 않음)와
 * 윗·왼쪽은 밝게, 아랫·오른쪽은 어둡게 한 가장자리, 어두운 테두리를 입힌다.
 * 같은 색·크기는 한 번만 만들어 다시 쓴다.
 */
final class BrickTexture {
    private static final Map<String, Image> CACHE = new HashMap<>();

    private BrickTexture() {}

    static synchronized Image of(Color base, int size) {
        int cell = Math.max(size, 3);
        return CACHE.computeIfAbsent(base + "@" + cell, key -> create(base, cell));
    }

    private static Image create(Color base, int size) {
        WritableImage image = new WritableImage(size, size);
        PixelWriter writer = image.getPixelWriter();
        int grain = Math.max(1, Math.round(size / 10f));
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                writer.setColor(x, y, pixel(base, size, grain, x, y));
            }
        }
        return image;
    }

    private static Color pixel(Color base, int size, int grain, int x, int y) {
        if (x == 0 || y == 0 || x == size - 1 || y == size - 1) return shade(base, -0.55);
        double amount = noise(x / grain, y / grain) * 0.09;
        if (x <= grain || y <= grain) amount += 0.14;
        if (x >= size - 1 - grain || y >= size - 1 - grain) amount -= 0.2;
        return shade(base, amount);
    }

    /** 칸 안의 좌표에서 -1~1 사이의 고정된 값. 블록이 움직여도 점 무늬가 변하지 않는다. */
    private static double noise(int i, int j) {
        int h = i * 73856093 ^ j * 19349663 ^ 0x5bd1e995;
        h ^= h >>> 13;
        h *= 0x5bd1e995;
        h ^= h >>> 15;
        return ((h & 0xFFFF) / 32767.5) - 1.0;
    }

    /** 양수는 흰색 쪽, 음수는 검은색 쪽으로 섞는다. */
    private static Color shade(Color base, double amount) {
        Color target = amount >= 0 ? Color.WHITE : Color.BLACK;
        return base.interpolate(target, Math.min(1, Math.abs(amount)));
    }
}
