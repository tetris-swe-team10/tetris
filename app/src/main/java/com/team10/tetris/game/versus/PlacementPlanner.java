package com.team10.tetris.game.versus;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import com.team10.tetris.game.Board;
import com.team10.tetris.game.GameSnapshot;
import com.team10.tetris.game.PieceSnapshot;
import com.team10.tetris.game.Tetromino;
import com.team10.tetris.game.TetrominoType;

/**
 * 현재 블록을 놓을 수 있는 모든 회전·열을 시뮬레이션해 휴리스틱 점수 순으로 돌려준다.
 * 점수 = 줄 삭제(+) − 구멍·전체 높이·울퉁불퉁함(−). 학습 없이 고정 가중치를 쓴다.
 * shortcut: 다음 블록까지 이어서 탐색하지 않는다(보관은 {@link VersusAi}가 한 수 앞 점수만 비교해 쓴다). 더 강한 AI가 필요하면 다음 블록까지 탐색한다.
 */
public final class PlacementPlanner {
    /** @param rotations 지금 모양에서 시계 방향으로 눌러야 하는 횟수, @param col 놓을 왼쪽 열 */
    public record Plan(int rotations, int col, double score) {}

    private PlacementPlanner() {}

    /** 놓을 수 있는 계획을 점수가 높은 순으로. 일반 테트로미노가 아니거나 놓을 곳이 없으면 빈 목록. 다음 블록은 고려하지 않는다. */
    public static List<Plan> candidates(GameSnapshot snapshot) {
        PieceSnapshot piece = snapshot.currentBlock();
        if (piece == null || piece.type() == null) return List.of();
        return candidates(snapshot, piece.type(), indexOf(piece));
    }

    /** 같은 보드에 {@code type} 블록이 처음 모양(회전 0)으로 나온다고 보고 계획을 돌려준다. 보관·NEXT 블록과 비교할 때 쓴다. */
    public static List<Plan> candidates(GameSnapshot snapshot, TetrominoType type) {
        return type == null ? List.of() : candidates(snapshot, type, 0);
    }

    private static List<Plan> candidates(GameSnapshot snapshot, TetrominoType type, int current) {
        boolean[][] grid = grid(snapshot);
        List<Plan> plans = new ArrayList<>();
        List<int[][]> seen = new ArrayList<>();
        for (int r = 0; r < 4; r++) {
            int[][] shape = shapeOf(type, r);
            if (seen.stream().anyMatch(s -> Arrays.deepEquals(s, shape))) continue;
            seen.add(shape);
            for (int col = 0; col + shape[0].length <= Board.WIDTH; col++) {
                Double score = evaluate(grid, shape, col);
                if (score != null) plans.add(new Plan(Math.floorMod(r - current, 4), col, score));
            }
        }
        plans.sort(Comparator.comparingDouble(Plan::score).reversed());
        return plans;
    }

    /**
     * 엔진이 이 블록을 생성 자리(0행 3열, 회전 0)에 놓을 수 있는지. 막혀 있으면 보드 위 숨은 줄로 한 칸씩 올려 보는 것까지
     * {@code GameEngine}의 생성 규칙과 같다(맨 아래 줄은 보드 안에 남도록 블록 높이-1, 최대 {@link Board#HIDDEN_ROWS}칸).
     * 보관으로 나올 블록이 놓일 자리가 없으면 바로 게임 오버이므로 보관하기 전에 확인한다.
     */
    public static boolean canSpawn(GameSnapshot snapshot, TetrominoType type) {
        if (type == null) return false;
        int[][] shape = shapeOf(type, 0);
        boolean[][] grid = grid(snapshot);
        int maxLift = Math.min(Board.HIDDEN_ROWS, shape.length - 1);
        for (int lift = 0; lift <= maxLift; lift++) {
            boolean free = true;
            for (int r = 0; r < shape.length && free; r++) {
                for (int c = 0; c < shape[r].length; c++) {
                    if (shape[r][c] == 0) continue;
                    int y = r - lift, x = 3 + c;
                    if (y >= 0 && (y >= Board.HEIGHT || x >= Board.WIDTH || grid[y][x])) { free = false; break; }
                }
            }
            if (free) return true;
        }
        return false;
    }

    private static Double evaluate(boolean[][] grid, int[][] shape, int col) {
        if (collides(grid, shape, 0, col)) return null;
        int row = 0;
        while (!collides(grid, shape, row + 1, col)) row++;
        boolean[][] after = new boolean[Board.HEIGHT][];
        for (int r = 0; r < Board.HEIGHT; r++) after[r] = grid[r].clone();
        for (int r = 0; r < shape.length; r++)
            for (int c = 0; c < shape[r].length; c++) if (shape[r][c] == 1) after[row + r][col + c] = true;
        int lines = 0;
        boolean[][] kept = new boolean[Board.HEIGHT][Board.WIDTH];
        int target = Board.HEIGHT - 1;
        for (int r = Board.HEIGHT - 1; r >= 0; r--) {
            boolean full = true;
            for (boolean cell : after[r]) full &= cell;
            if (full) lines++; else kept[target--] = after[r];
        }
        int[] heights = new int[Board.WIDTH];
        int holes = 0;
        for (int c = 0; c < Board.WIDTH; c++) {
            boolean covered = false;
            for (int r = 0; r < Board.HEIGHT; r++) {
                boolean cell = kept[r][c];
                if (cell && !covered) { heights[c] = Board.HEIGHT - r; covered = true; }
                else if (!cell && covered) holes++;
            }
        }
        int total = Arrays.stream(heights).sum(), bumpiness = 0;
        for (int c = 0; c + 1 < Board.WIDTH; c++) bumpiness += Math.abs(heights[c] - heights[c + 1]);
        return 0.76 * lines - 0.51 * total - 0.36 * holes - 0.18 * bumpiness;
    }

    private static boolean collides(boolean[][] grid, int[][] shape, int row, int col) {
        for (int r = 0; r < shape.length; r++)
            for (int c = 0; c < shape[r].length; c++) {
                if (shape[r][c] == 0) continue;
                int y = row + r, x = col + c;
                if (y >= Board.HEIGHT || grid[y][x]) return true;
            }
        return false;
    }

    private static boolean[][] grid(GameSnapshot snapshot) {
        boolean[][] grid = new boolean[Board.HEIGHT][Board.WIDTH];
        for (int r = 0; r < Board.HEIGHT; r++)
            for (int c = 0; c < Board.WIDTH; c++) grid[r][c] = snapshot.cells().get(r).get(c) != 0;
        return grid;
    }

    private static int[][] shapeOf(TetrominoType type, int rotations) {
        Tetromino piece = new Tetromino(type, 0, 0);
        for (int i = 0; i < rotations; i++) piece.rotateClockwise();
        return piece.getShape();
    }

    /** 지금 블록 모양이 시계 방향 몇 번 회전한 상태인지. 같은 모양이 여럿이면 가장 작은 값. */
    private static int indexOf(PieceSnapshot piece) {
        int[][] now = piece.shape().stream().map(row -> row.stream().mapToInt(Integer::intValue).toArray())
                .toArray(int[][]::new);
        for (int r = 0; r < 4; r++) if (Arrays.deepEquals(shapeOf(piece.type(), r), now)) return r;
        return 0;
    }
}
