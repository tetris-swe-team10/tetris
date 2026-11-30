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
    /** 보관 중인 블록을 꺼내 쓸 때 / 빈 보관 칸에 현재 블록을 넣을 때 필요한 점수 차이. */
    private static final double HOLD_MARGIN_TAKE = 0.4, HOLD_MARGIN_STORE = 0.9;

    private final PlayerSide side;
    private final AiLevel level;
    private final Random random;
    private int accumulatedMs;
    private boolean planned;
    private int rotationsLeft, targetCol, actions, lastRow = Integer.MAX_VALUE;
    private TetrominoType lastType;
    /** 이 블록은 쌓인 블록에 막혀 엔진이 회전을 거부했다. 회전 없이 놓을 곳으로 다시 계획한다. */
    private boolean rotationBlocked;
    /** 이 블록은 놓지 않고 보관(Hold)하는 게 더 낫다고 계획했다. 다음 동작에서 보관 키를 누른다. */
    private boolean wantHold;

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
        if (wantHold) {
            wantHold = false;
            planned = false; // 보관하면 다른 블록이 나오므로 새로 계획한다(그 블록에서는 이미 보관했으므로 다시 보관하지 않는다)
            match.handle(side, GameCommand.HOLD);
            return;
        }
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
        // 놓을 곳이 없는 블록도 보관으로 피할 수 있으니 보관 판단을 먼저 한다.
        wantHold = !rotationBlocked && shouldHold(snapshot, plans);
        if (wantHold) return;
        if (plans.isEmpty()) { rotationsLeft = 0; targetCol = snapshot.currentBlock().col(); return; }
        if (rotationBlocked) {
            plans = plans.stream().filter(plan -> plan.rotations() == 0).toList();
            if (plans.isEmpty()) { rotationsLeft = 0; targetCol = snapshot.currentBlock().col(); return; }
        }
        int pick = random.nextDouble() < level.mistakeChance() ? random.nextInt(Math.min(3, plans.size())) : 0;
        rotationsLeft = plans.get(pick).rotations();
        targetCol = plans.get(pick).col();
    }

    /**
     * 현재 블록을 놓는 것보다, 보관했을 때 나오는 블록(보관 중이면 그 블록, 비었으면 NEXT)을 놓는 편이 눈에 띄게 좋으면 보관한다.
     * 보관 칸이 비어 있으면 현재 블록을 미루는 셈이라 더 큰 차이가 있을 때만 쓴다. 한 블록에 한 번, 아이템 블록은 보관할 수 없다.
     */
    private boolean shouldHold(GameSnapshot snapshot, List<PlacementPlanner.Plan> plans) {
        PieceSnapshot piece = snapshot.currentBlock();
        if (!level.usesHold() || snapshot.holdUsed() || piece.item() != null) return false;
        PieceSnapshot alternative = snapshot.holdBlock() != null ? snapshot.holdBlock() : snapshot.nextBlock();
        if (alternative == null) return false;
        // 나올 블록이 생성 자리에 놓일 수 없으면 보관하자마자 게임 오버다(엔진과 같은 생성 규칙으로 확인).
        if (!PlacementPlanner.canSpawn(snapshot, alternative.type())) return false;
        List<PlacementPlanner.Plan> other = PlacementPlanner.candidates(snapshot, alternative.type());
        if (other.isEmpty()) return false;
        double current = plans.isEmpty() ? Double.NEGATIVE_INFINITY : plans.get(0).score();
        double margin = snapshot.holdBlock() != null ? HOLD_MARGIN_TAKE : HOLD_MARGIN_STORE;
        return other.get(0).score() > current + margin;
    }
}
