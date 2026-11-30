package com.team10.tetris.game;
import java.io.Serializable;
import java.util.List;

import com.team10.tetris.game.versus.AttackLines;

/**
 * UI에 전달하는 읽기 전용 값. CLEARING에서는 압축 전 보드와 행 좌표를 유지한다.
 * cellTypes는 cells와 같은 좌표의 고정 블록 종류이며, 빈칸이나 종류를 모르는 칸은 null이다.
 *
 * <p>대전용(3차): garbageCells는 cells와 같은 좌표에서 상대에게 받은 회색 줄 칸이면 true다.
 * 대전이 아니면 빈 목록이다. pendingAttack은 아직 보드에 들어오지 않은 대기 공격 줄이다.
 *
 * <p>P2P 전송 계약: 스냅샷과 구성 값은 모두 {@link Serializable}이다. 보내는 쪽은 자기 엔진의
 * 스냅샷을 변환 없이 메시지에 담고, 받는 쪽은 역직렬화된 스냅샷을 그대로 렌더러에 넘긴다.
 * 새 필드를 추가할 때도 직렬화 가능한 값만 넣는다.
 */
public record GameSnapshot(List<List<Integer>> cells, PieceSnapshot currentBlock,
        PieceSnapshot nextBlock, GameConfig config, GameState state, int score,
        int totalClearedLines, int dropIntervalMs, List<Integer> clearingRows,
        List<List<TetrominoType>> cellTypes, boolean blackoutActive, boolean rotationLocked,
        List<CellPosition> effectCells, boolean effectFlashVisible,
        List<List<Boolean>> garbageCells, AttackLines pendingAttack,
        PieceSnapshot holdBlock, boolean holdUsed) implements Serializable {
    /** 보관 칸 정보가 없는 스냅샷(대전·테스트 호환). */
    public GameSnapshot(List<List<Integer>> cells, PieceSnapshot currentBlock,
            PieceSnapshot nextBlock, GameConfig config, GameState state, int score,
            int totalClearedLines, int dropIntervalMs, List<Integer> clearingRows,
            List<List<TetrominoType>> cellTypes, boolean blackoutActive, boolean rotationLocked,
            List<CellPosition> effectCells, boolean effectFlashVisible,
            List<List<Boolean>> garbageCells, AttackLines pendingAttack) {
        this(cells, currentBlock, nextBlock, config, state, score, totalClearedLines,
                dropIntervalMs, clearingRows, cellTypes, blackoutActive, rotationLocked,
                effectCells, effectFlashVisible, garbageCells, pendingAttack, null, false);
    }
    /** 대전 정보가 없는 기존 호출용. 회색 칸 없음, 대기 공격 없음. */
    public GameSnapshot(List<List<Integer>> cells, PieceSnapshot currentBlock,
            PieceSnapshot nextBlock, GameConfig config, GameState state, int score,
            int totalClearedLines, int dropIntervalMs, List<Integer> clearingRows,
            List<List<TetrominoType>> cellTypes, boolean blackoutActive, boolean rotationLocked,
            List<CellPosition> effectCells, boolean effectFlashVisible) {
        this(cells, currentBlock, nextBlock, config, state, score, totalClearedLines,
                dropIntervalMs, clearingRows, cellTypes, blackoutActive, rotationLocked,
                effectCells, effectFlashVisible, List.of(), AttackLines.EMPTY);
    }

    /**
     * 네트워크에서 받은 그림이 화면 그리기에 안전한지 확인한다: 보드는 {@link Board#HEIGHT}줄×{@link Board#WIDTH}칸, 줄 번호는 보드 안,
     * 필수 값은 null이 아니고, 블록 모양은 4×4 이하. 그리기 코드는 이 크기를 믿고 {@code get(row).get(col)}을 부르므로,
     * 모자라거나 null이 섞인 그림이 들어오면 매 프레임 에러가 나 결과 창까지 막힌다. 틀리면 IllegalArgumentException.
     */
    public GameSnapshot requireWellFormed() {
        requireGrid(cells, "cells", true);
        requireGrid(cellTypes, "cellTypes", false);
        if (garbageCells == null) throw new IllegalArgumentException("garbageCells is null");
        if (!garbageCells.isEmpty()) requireGrid(garbageCells, "garbageCells", true);
        if (clearingRows == null || clearingRows.stream().anyMatch(row -> row == null || row < 0 || row >= Board.HEIGHT))
            throw new IllegalArgumentException("clearingRows outside board");
        if (effectCells == null || hasNull(effectCells)) throw new IllegalArgumentException("effectCells");
        if (config == null || state == null) throw new IllegalArgumentException("missing field");
        for (PieceSnapshot piece : new PieceSnapshot[] {currentBlock, nextBlock, holdBlock}) requirePiece(piece);
        return this;
    }

    private static void requireGrid(List<? extends List<?>> grid, String name, boolean noNulls) {
        if (grid == null || grid.size() != Board.HEIGHT) throw new IllegalArgumentException(name + " rows");
        for (List<?> row : grid) {
            if (row == null || row.size() != Board.WIDTH || (noNulls && hasNull(row)))
                throw new IllegalArgumentException(name + " columns");
        }
    }

    /** 불변 목록은 contains(null)에서 NPE를 던지므로 직접 훑는다. */
    private static boolean hasNull(List<?> list) {
        for (Object element : list) if (element == null) return true;
        return false;
    }

    private static void requirePiece(PieceSnapshot piece) {
        if (piece == null) return;
        if (piece.shape() == null || piece.shape().isEmpty() || piece.shape().size() > 4
                || (piece.type() == null && piece.item() == null))
            throw new IllegalArgumentException("piece");
        // 렌더러(NEXT·HOLD)는 첫 행이 있다고 보고 모든 행이 같은 폭이라고 가정한다.
        int width = piece.shape().get(0) == null ? 0 : piece.shape().get(0).size();
        for (List<Integer> row : piece.shape()) {
            if (row == null || row.isEmpty() || row.size() > 4 || row.size() != width || hasNull(row))
                throw new IllegalArgumentException("piece shape");
        }
        if (piece.item() != null && piece.item().symbol() == null) throw new IllegalArgumentException("item symbol");
    }

    /** 회색(공격 받은) 칸이면 true. 대전이 아니거나 정보가 없으면 false. */
    public boolean isGarbage(int row, int col) {
        return !garbageCells.isEmpty() && garbageCells.get(row).get(col);
    }

    /** 읽기 전용 보드로 착지 위치만 예측한다. 점수·아이템·게임 상태를 바꾸지 않는다. */
    public PieceSnapshot ghostBlock() {
        if (blackoutActive || currentBlock == null
                || (state != GameState.PLAYING && state != GameState.PAUSED)
                || !canPlaceGhost(currentBlock.row())) return null;
        int row = currentBlock.row();
        while (canPlaceGhost(row + 1)) row++;
        return new PieceSnapshot(currentBlock.type(), row, currentBlock.col(), currentBlock.shape());
    }

    private boolean canPlaceGhost(int originRow) {
        for (int r = 0; r < currentBlock.shape().size(); r++) {
            for (int c = 0; c < currentBlock.shape().get(r).size(); c++) {
                if (currentBlock.shape().get(r).get(c) == 0) continue;
                int row = originRow + r, col = currentBlock.col() + c;
                if (row < -Board.HIDDEN_ROWS || row >= Board.HEIGHT || col < 0 || col >= Board.WIDTH
                        || (row >= 0 && cells.get(row).get(col) != 0)) return false;
            }
        }
        return true;
    }

    public GameSnapshot(List<List<Integer>> cells, PieceSnapshot currentBlock,
            PieceSnapshot nextBlock, GameConfig config, GameState state, int score,
            int totalClearedLines, int dropIntervalMs, List<Integer> clearingRows,
            List<List<TetrominoType>> cellTypes, boolean blackoutActive, boolean rotationLocked) {
        this(cells, currentBlock, nextBlock, config, state, score, totalClearedLines,
                dropIntervalMs, clearingRows, cellTypes, blackoutActive, rotationLocked, List.of(), false);
    }
    public GameSnapshot(List<List<Integer>> cells, PieceSnapshot currentBlock,
            PieceSnapshot nextBlock, GameConfig config, GameState state, int score,
            int totalClearedLines, int dropIntervalMs, List<Integer> clearingRows,
            List<List<TetrominoType>> cellTypes) {
        this(cells, currentBlock, nextBlock, config, state, score, totalClearedLines,
                dropIntervalMs, clearingRows, cellTypes, false, false);
    }
    public GameSnapshot {
        cells = cells.stream().map(List::copyOf).toList();
        clearingRows = List.copyOf(clearingRows);
        effectCells = List.copyOf(effectCells);
        garbageCells = garbageCells == null ? List.of() : garbageCells.stream().map(List::copyOf).toList();
        pendingAttack = pendingAttack == null ? AttackLines.EMPTY : pendingAttack;
        // null을 담을 수 있도록 List.copyOf 대신 Stream.toList()로 복사
        cellTypes = cellTypes.stream().map(row -> row.stream().toList()).toList();
    }
}
