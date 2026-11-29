package com.team10.tetris.ui;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

import com.team10.tetris.game.TetrominoType;

import javafx.scene.image.Image;

final class BlockArtwork {
    static final Image GARBAGE = load("stone/garbage");
    static final Image GHOST = load("special/ghost");
    private static final Map<TetrominoType, Image> STONE = loadSet("stone");
    private static final Map<TetrominoType, Image> COLOR_BLIND = loadSet("colorblind");

    private BlockArtwork() {}

    static Image tile(BlockPalette palette, TetrominoType type) {
        return (palette == BlockPalette.COLOR_BLIND ? COLOR_BLIND : STONE).get(type);
    }

    private static Map<TetrominoType, Image> loadSet(String folder) {
        Map<TetrominoType, Image> tiles = new EnumMap<>(TetrominoType.class);
        for (TetrominoType type : TetrominoType.values()) {
            tiles.put(type, load(folder + "/" + type.name()));
        }
        return tiles;
    }

    private static Image load(String name) {
        String path = "/com/team10/tetris/wallsiege/blocks/" + name + ".png";
        return new Image(Objects.requireNonNull(BlockArtwork.class.getResource(path), path).toExternalForm());
    }
}
