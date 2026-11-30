package com.team10.tetris.game;

/** 입력과 시간 진행을 조정한다. JavaFX에 의존하지 않아 자동 테스트할 수 있다. */
public final class GameController {
    private final GameEngine engine;
    private long fallElapsedMs;
    /** 현재 블록이 바닥에 닿아 있던 누적 시간. 인피니티의 무한 버티기를 막는 상한 계산에 쓴다. */
    private long groundedMs;
    /** 이 블록이 지금까지 내려간 가장 깊은 줄. 더 내려가면 바닥 시간을 다시 채운다. */
    private int lowestRow = Integer.MIN_VALUE;
    /** shortcut: 임시 팀 기본값(5초). 사용자 결정이 나오면 바꾼다. */
    static final long INFINITY_LIMIT_MS = 5000;
    public GameController(GameEngine engine) { this.engine = engine; }
    public void handle(GameCommand command) {
        if (engine.getState() != GameState.PLAYING) return;
        Tetromino previous = engine.getCurrentBlock();
        boolean moved = false;
        switch (command) {
            case LEFT -> moved = engine.moveLeft();
            case RIGHT -> moved = engine.moveRight();
            case DOWN -> engine.moveDown();
            case ROTATE -> moved = engine.rotateClockwise();
            case HARD_DROP -> {
                boolean drilling = engine.isWeightDrilling();
                engine.hardDrop();
                // 이미 파괴 중인 무게추에는 하드 드롭이 아무것도 하지 않으므로 파괴 타이머(60ms)도 그대로 둔다.
                if (!drilling) fallElapsedMs = 0;
            }
            case HOLD -> engine.hold();
        }
        if (engine.getState() != GameState.PLAYING || previous != engine.getCurrentBlock()) {
            fallElapsedMs = 0;
            groundedMs = 0;
            lowestRow = Integer.MIN_VALUE;
        } else if (moved && engine.isModernRules() && groundedMs < INFINITY_LIMIT_MS && engine.isGrounded()) {
            fallElapsedMs = 0; // 인피니티: 바닥에서 움직이거나 돌리면 고정이 미뤄진다
        }
        trackDepth();
    }
    private void trackDepth() {
        Tetromino block = engine.getCurrentBlock();
        if (block != null && block.getRow() > lowestRow) { lowestRow = block.getRow(); groundedMs = 0; }
    }
    public void advance(int elapsedMs) {
        if (elapsedMs < 0) throw new IllegalArgumentException("Negative elapsed time");
        int remaining = elapsedMs;
        while (remaining > 0) {
            if (engine.getState() == GameState.ITEM_EFFECT) {
                int step = Math.min(remaining, engine.getItemEffectRemainingMs());
                engine.advanceItemEffect(step);
                fallElapsedMs = 0;
                remaining -= step;
            } else if (engine.getState() == GameState.CLEARING) {
                int step = Math.min(remaining, engine.getClearRemainingMs());
                engine.advanceClear(step);
                fallElapsedMs = 0;
                remaining -= step;
            } else if (engine.getState() == GameState.PLAYING) {
                int interval = engine.isWeightDrilling() ? GameEngine.WEIGHT_DRILL_INTERVAL_MS : engine.getDropIntervalMs();
                int step = (int) Math.min(remaining, Math.max(0, interval - fallElapsedMs));
                fallElapsedMs += step;
                remaining -= step;
                if (engine.isModernRules() && engine.isGrounded()) groundedMs += step;
                if (fallElapsedMs >= interval) {
                    fallElapsedMs = 0;
                    Tetromino before = engine.getCurrentBlock();
                    engine.tick();
                    if (before != engine.getCurrentBlock()) { groundedMs = 0; lowestRow = Integer.MIN_VALUE; }
                    trackDepth();
                }
            } else break;
        }
    }

    public void pause() { engine.pause(); fallElapsedMs = 0; }
    public void resume() { engine.resume(); fallElapsedMs = 0; }
    public GameSnapshot snapshot() { return engine.snapshot(); }
}
