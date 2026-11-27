package com.team10.tetris.game;

/** 시연용 현대 규칙의 판정·점수·공격량(순수 계산). 값은 가이드라인식 임시 값이며 팀이 확정한 것이 아니다. */
public final class ModernBonus {
    public enum Spin { NONE, MINI, FULL }

    private static final int[] SPIN_POINTS = {0, 800, 1200, 1600};
    private static final int[] MINI_POINTS = {0, 200, 400};
    private static final int COMBO_POINTS = 50;
    /** 기본 공격량은 main(요구사항 V-3, D-009)과 같다: 2줄 이상 삭제하면 지운 줄 수만큼. 싱글은 0. */
    private static final int[] LINE_ATTACK = {0, 0, 2, 3, 4};
    private static final int T_SPIN_ATTACK_PER_LINE = 2;
    private static final int BACK_TO_BACK_ATTACK = 1;

    private ModernBonus() { }

    /** 마지막 동작이 회전인 T 블록이 세 모서리 이상 막혀 있으면 T-스핀. 뾰족한 쪽 두 모서리가 모두 막혀야 정식, 아니면 미니. */
    public static Spin detectTSpin(Board board, Tetromino piece, boolean lastMoveWasRotation) {
        if (!lastMoveWasRotation || piece.getType() != TetrominoType.T) return Spin.NONE;
        int[][] shape = piece.getShape();
        int centerRow = -1, centerCol = -1, missingRow = 0, missingCol = 0;
        int[][] dirs = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
        for (int r = 0; r < shape.length && centerRow < 0; r++) {
            for (int c = 0; c < shape[r].length; c++) {
                if (shape[r][c] == 0) continue;
                int neighbours = 0, mr = 0, mc = 0;
                for (int[] d : dirs) {
                    if (filled(shape, r + d[0], c + d[1])) neighbours++; else { mr = d[0]; mc = d[1]; }
                }
                if (neighbours == 3) { centerRow = r; centerCol = c; missingRow = mr; missingCol = mc; break; }
            }
        }
        if (centerRow < 0) return Spin.NONE;
        int nubRow = -missingRow, nubCol = -missingCol; // 뾰족한 쪽 = 빠진 방향의 반대
        int occupied = 0, front = 0;
        for (int dr = -1; dr <= 1; dr += 2) {
            for (int dc = -1; dc <= 1; dc += 2) {
                boolean blocked = blocked(board, piece.getRow() + centerRow + dr, piece.getCol() + centerCol + dc);
                if (blocked) occupied++;
                boolean onNubSide = (nubRow != 0 && dr == nubRow) || (nubCol != 0 && dc == nubCol);
                if (blocked && onNubSide) front++;
            }
        }
        if (occupied < 3) return Spin.NONE;
        return front == 2 ? Spin.FULL : Spin.MINI;
    }

    private static boolean filled(int[][] shape, int r, int c) {
        return r >= 0 && r < shape.length && c >= 0 && c < shape[r].length && shape[r][c] != 0;
    }

    private static boolean blocked(Board board, int row, int col) {
        return !board.isInside(row, col) || !board.isEmpty(row, col);
    }

    /** 테트리스·T-스핀(미니 포함) 줄 삭제는 백투백 대상이다. */
    public static boolean isDifficult(int lines, Spin spin) { return lines >= 4 || (lines > 0 && spin != Spin.NONE); }

    /** 기본 줄 점수 대신 쓰는 T-스핀 점수(레벨 곱 전). 일반 줄 삭제는 0을 돌려준다. */
    public static int spinPoints(int lines, Spin spin) {
        if (spin == Spin.FULL && lines >= 1 && lines < SPIN_POINTS.length) return SPIN_POINTS[lines];
        if (spin == Spin.MINI && lines >= 1 && lines < MINI_POINTS.length) return MINI_POINTS[lines];
        return 0;
    }

    /**
     * 기본 줄 점수에 더하는 보너스 점수. T-스핀은 기본 줄 점수를 T-스핀 점수로 바꾸고, 백투백은 그 줄 점수의 절반을 더하며,
     * 콤보는 2번째 연속 삭제부터 (연속 횟수 - 1) × 50 × 레벨을 더한다.
     */
    public static int bonusPoints(ScoringPolicy scoring, int lines, Spin spin, boolean backToBack, int comboCount, int level) {
        if (lines <= 0) return 0;
        int base = scoring.linePoints(lines, level);
        int spinTotal = spinPoints(lines, spin) * level;
        int clearTotal = spinTotal > 0 ? spinTotal : base;
        int bonus = clearTotal - base;
        if (backToBack) bonus += clearTotal / 2;
        bonus += Math.max(0, comboCount - 1) * COMBO_POINTS * level;
        return bonus;
    }

    /** 화면에 띄울 글. 일반 삭제이고 백투백·콤보도 없으면 빈 글. 콤보는 화면에 보이는 수(연속 횟수 - 1)로 적는다. */
    public static String banner(int lines, Spin spin, boolean backToBack, int comboCount) {
        if (lines <= 0) return "";
        String[] names = {"", "SINGLE", "DOUBLE", "TRIPLE"};
        java.util.List<String> parts = new java.util.ArrayList<>();
        if (spin == Spin.FULL) parts.add("T-SPIN " + names[Math.min(lines, 3)]);
        else if (spin == Spin.MINI) parts.add("T-SPIN MINI " + names[Math.min(lines, 3)]);
        else if (lines >= 4) parts.add("TETRIS");
        if (backToBack) parts.add("BACK-TO-BACK");
        if (comboCount - 1 >= 1) parts.add((comboCount - 1) + " COMBO");
        return String.join("\n", parts);
    }

    /** 콤보 보너스(참고 글 표). combo는 화면에 보이는 콤보 수, 즉 연속 삭제 횟수 - 1이다. */
    static int comboAttack(int combo) {
        if (combo <= 0) return 0;
        if (combo <= 2) return 1;
        if (combo <= 4) return 2;
        if (combo <= 6) return 3;
        if (combo <= 9) return 4;
        return 5;
    }

    /**
     * 대전 공격 줄 수. 기본은 main과 같고(싱글 0, 2·3·4줄 삭제는 그 줄 수), 그 위에 시연용 보너스를 더한다:
     * 정식 T-스핀은 지운 줄 × 2(미니는 일반과 같음), 백투백 +1, 콤보는 comboAttack(연속 삭제 횟수 - 1)(참고 글 표).
     * 올 클리어 보너스는 글에 정확한 값이 없어 넣지 않았다.
     */
    public static int attackLines(int lines, Spin spin, boolean backToBack, int comboCount) {
        if (lines <= 0) return 0;
        int attack = spin == Spin.FULL ? lines * T_SPIN_ATTACK_PER_LINE : LINE_ATTACK[Math.min(lines, 4)];
        if (backToBack) attack += BACK_TO_BACK_ATTACK;
        return attack + comboAttack(comboCount - 1);
    }
}
