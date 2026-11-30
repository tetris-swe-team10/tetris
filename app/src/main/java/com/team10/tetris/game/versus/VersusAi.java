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
    /** 이 블록은 쌓인 블록에 막혀 엔진이 회전을 거부했다. 회전 없이 놓을 곳으로 다시 계획한다. */
    private boolean rotationBlocked;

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
        boolean newPiece = piece.type() != lastType || piece.row() < lastRow;
        if (newPiece) rotationBlocked = false;
        if (!planned || newPiece) plan(snapshot);
        lastType = piece.type();
        lastRow = piece.row();
        if (rotationsLeft > 0 && actions++ < MAX_ACTIONS_PER_PIECE) {
            rotationsLeft--;
            match.handle(side, GameCommand.ROTATE);
            // 엔진이 회전을 거부해 모양이 그대로면, 원래 계획의 열로 가지 말고 실제 모양으로 다시 계획한다.
            PieceSnapshot rotated = match.snapshot(side).currentBlock();
            if (rotated != null && rotated.shape().equals(piece.shape())) {
                rotationBlocked = true;
                planned = false;
            }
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
        if (rotationBlocked) {
            plans = plans.stream().filter(plan -> plan.rotations() == 0).toList();
            if (plans.isEmpty()) { rotationsLeft = 0; targetCol = snapshot.currentBlock().col(); return; }
        }
        int pick = random.nextDouble() < level.mistakeChance() ? random.nextInt(Math.min(3, plans.size())) : 0;
        rotationsLeft = plans.get(pick).rotations();
        targetCol = plans.get(pick).col();
    }
}
