package com.team10.tetris.game;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.random.RandomGenerator;

/** 7종을 한 주기로 섞어 차례로 내보낸다. 한 주기 안에서는 중복이 없고 같은 블록이 3연속 나오지 않는다. */
public final class SevenBagGenerator implements PieceGenerator {
    private final RandomGenerator random;
    private final List<TetrominoType> bag = new ArrayList<>();

    public SevenBagGenerator(RandomGenerator random) { this.random = Objects.requireNonNull(random); }

    @Override public Tetromino next() {
        if (bag.isEmpty()) {
            bag.addAll(List.of(TetrominoType.values()));
            Collections.shuffle(bag, random);
        }
        return new Tetromino(bag.remove(bag.size() - 1), 0, 3);
    }
}
