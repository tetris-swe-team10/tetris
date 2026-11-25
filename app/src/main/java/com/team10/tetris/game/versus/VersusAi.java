package com.team10.tetris.game.versus;

import java.util.List;
import java.util.Objects;
import java.util.Random;

import com.team10.tetris.game.GameCommand;
import com.team10.tetris.game.GameSnapshot;
import com.team10.tetris.game.GameState;
import com.team10.tetris.game.PieceSnapshot;
import com.team10.tetris.game.TetrominoType;

/** 대전의 한 쪽을 키보드 대신 조작한다. 화면 타이머가 흘려 준 시간만큼 키를 하나씩 누른다. */
public final class VersusAi {
    private static final int MAX_ACTIONS_PER_PIECE = 30;

    private final PlayerSide side;
    private final AiLevel level;
    private final Random random;
    private int accumulatedMs;
    private boolean planned;
    private int rotationsLeft, targetCol, actions, lastRow = Integer.MAX_VALUE;
    private TetrominoType lastType;

    public VersusAi(PlayerSide side, AiLevel level, Random random) {
        this.side = Objects.requireNonNull(side);
        this.level = Objects.requireNonNull(level);
        this.random = Objects.requireNonNull(random);
    }

    public PlayerSide side() { return side; }
    public AiLevel level() { return level; }

    public void update(int elapsedMs, VersusMatch match) {
        accumulatedMs += elapsedMs;
        while (accumulatedMs >= level.actionIntervalMs()) {
            accumulatedMs -= level.actionIntervalMs();
            if (match.result().isPresent()) { accumulatedMs = 0; return; }
            act(match);
        }
    }

    private void act(VersusMatch match) {
        GameSnapshot snapshot = match.snapshot(side);
        PieceSnapshot piece = snapshot.currentBlock();
        if (snapshot.state() != GameState.PLAYING || piece == null) return;
        if (piece.type() == null) { match.handle(side, GameCommand.HARD_DROP); planned = false; return; }
        if (!planned || piece.type() != lastType || piece.row() < lastRow) plan(snapshot);
        lastType = piece.type();
        lastRow = piece.row();
        if (rotationsLeft > 0 && actions++ < MAX_ACTIONS_PER_PIECE) {
            rotationsLeft--;
            match.handle(side, GameCommand.ROTATE);
        } else if (piece.col() < targetCol && actions++ < MAX_ACTIONS_PER_PIECE) {
            match.handle(side, GameCommand.RIGHT);
        } else if (piece.col() > targetCol && actions++ < MAX_ACTIONS_PER_PIECE) {
            match.handle(side, GameCommand.LEFT);
        } else {
            match.handle(side, GameCommand.HARD_DROP);
            planned = false;
        }
    }

    private void plan(GameSnapshot snapshot) {
        List<PlacementPlanner.Plan> plans = PlacementPlanner.candidates(snapshot);
        planned = true;
        actions = 0;
        if (plans.isEmpty()) { rotationsLeft = 0; targetCol = snapshot.currentBlock().col(); return; }
        int pick = random.nextDouble() < level.mistakeChance() ? random.nextInt(Math.min(3, plans.size())) : 0;
        rotationsLeft = plans.get(pick).rotations();
        targetCol = plans.get(pick).col();
    }
}
