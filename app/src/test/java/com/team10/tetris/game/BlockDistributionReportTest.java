package com.team10.tetris.game;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.team10.tetris.NfrReport;

/**
 * 요구사항 2-18~2-20(평가표 6-9·6-10, R2 5쪽): 실제 게임이 블럭을 만드는 경로({@code new GameEngine(config)})로
 * 난이도별 10만 개를 뽑아 설정 확률과의 차이를 보여 준다. 시드를 고정하지 않으므로 실행할 때마다 새 표본이다.
 * 판정은 확률별 상대 오차 5% 이내(퍼센트포인트 ±5%보다 엄격, D-016)이다. 마지막 줄에는 요구사항 PDF 기준
 * 「다른 블럭 가중치 10일 때 I는 Easy 12·Hard 8」(D-022)과 그 설정 확률 대비 실제 I 확률을 함께 적는다.
 */
@Tag("nfr")
class BlockDistributionReportTest {
    private static final int SAMPLES = 100_000;

    private static final String LINE = "=".repeat(84);
    private static final String RULE = "  " + "-".repeat(82);

    @Test
    @DisplayName("2-18~2-20: real game generator, 100,000 blocks per difficulty, within +/-5% of configured probability")
    void realGameGeneratorFollowsDifficultyProbabilities() {
        List<String> csv = new ArrayList<>(List.of("difficulty,block,expected_percent,observed_percent,relative_error_percent"));
        Map<Difficulty, int[]> countsByDifficulty = new EnumMap<>(Difficulty.class);
        boolean allPass = true;

        System.out.println();
        System.out.println(LINE);
        System.out.printf("  Block probability measurement | real game generator (new GameEngine) | %,d blocks per difficulty | no fixed seed%n", SAMPLES);
        System.out.println("  Rule: each block within 5% relative error of its configured probability (allowed = configured x 0.95 ~ x 1.05)");
        System.out.println(LINE);

        for (Difficulty difficulty : Difficulty.values()) {
            String requirement = requirementOf(difficulty);
            NfrReport.begin(requirement, difficulty + " difficulty | generating " + String.format("%,d", SAMPLES) + " blocks");
            GameEngine game = new GameEngine(new GameConfig(GameMode.NORMAL, difficulty));
            int[] counts = new int[TetrominoType.values().length];
            for (int i = 1; i <= SAMPLES; i++) {
                counts[game.createRandomTetromino().getType().ordinal()]++;
                if (i % 25_000 == 0) NfrReport.step(requirement, String.format("%,7d generated | I so far %,6d (%.2f%%)",
                        i, counts[TetrominoType.I.ordinal()], 100.0 * counts[TetrominoType.I.ordinal()] / i));
            }
            countsByDifficulty.put(difficulty, counts);
            int totalWeight = totalWeight(difficulty);

            System.out.println();
            System.out.printf("  Weights  I %d : other %d (sum %d)  ->  I = x%.1f of one other block%n",
                    difficulty.weight(TetrominoType.I), difficulty.weight(TetrominoType.O), totalWeight,
                    (double) difficulty.weight(TetrominoType.I) / difficulty.weight(TetrominoType.O));
            System.out.println("  Block Weight     Count  Config(%)  Actual(%)  Diff(%p)   Allowed(%)       RelErr    Result");
            System.out.println(RULE);
            double worstRelative = 0;
            double worstPoints = 0;
            for (TetrominoType type : TetrominoType.values()) {
                double expected = 100.0 * difficulty.weight(type) / totalWeight;
                double observed = 100.0 * counts[type.ordinal()] / SAMPLES;
                double relative = 100.0 * Math.abs(observed - expected) / expected;
                worstRelative = Math.max(worstRelative, relative);
                worstPoints = Math.max(worstPoints, Math.abs(observed - expected));
                csv.add(difficulty + "," + type + "," + String.format("%.2f", expected) + ","
                        + String.format("%.2f", observed) + "," + String.format("%.2f", relative));
                System.out.printf("  %-4s  %6d  %,8d   %7.2f   %7.2f   %+7.2f   %6.2f ~ %6.2f     %5.2f%%     %s%s%n",
                        type, difficulty.weight(type), counts[type.ordinal()], expected, observed, observed - expected,
                        expected * 0.95, expected * 1.05, relative, relative <= 5 ? "PASS" : "FAIL",
                        type == TetrominoType.I ? "   <- I block" : "");
            }
            System.out.println(RULE);
            boolean pass = worstRelative <= 5;
            allPass &= pass;
            double expectedI = 100.0 * difficulty.weight(TetrominoType.I) / totalWeight;
            NfrReport.result(requirement,
                    difficulty + " block distribution (real generator, " + String.format("%,d", SAMPLES) + " blocks)",
                    String.format("I %.2f%% (configured %.2f%%), max diff %.2f%%p | relative %.1f%%",
                            100.0 * counts[TetrominoType.I.ordinal()] / SAMPLES, expectedI, worstPoints, worstRelative),
                    "relative error <= 5%", pass);
        }

        printComparison(countsByDifficulty);

        int other = Difficulty.EASY.weight(TetrominoType.O);
        int easyI = Difficulty.EASY.weight(TetrominoType.I);
        int hardI = Difficulty.HARD.weight(TetrominoType.I);
        boolean ratioPass = other == 10 && easyI == 12 && hardI == 8
                && Difficulty.HARD.weight(TetrominoType.O) == 10 && Difficulty.NORMAL.weight(TetrominoType.I) == 10;
        System.out.println();
        NfrReport.result("2-19/2-20", "I block weight (others = 10, as in the requirement example)",
                String.format("Easy I %d(x%.1f) %.2f%% (configured %.2f%%) | Hard I %d(x%.1f) %.2f%% (configured %.2f%%)",
                        easyI, easyI / (double) other, observedPercent(countsByDifficulty, Difficulty.EASY, TetrominoType.I),
                        100.0 * easyI / (easyI + 6 * other),
                        hardI, hardI / (double) other, observedPercent(countsByDifficulty, Difficulty.HARD, TetrominoType.I),
                        100.0 * hardI / (hardI + 6 * other)),
                "I 12:10 / 8:10, actual distribution within 5% relative error above", ratioPass);
        System.out.println(LINE);
        System.out.println(allPass && ratioPass
                ? "  FINAL RESULT: PASS | all 7 blocks within range for all 3 difficulties, I weight 12 / 10 / 8"
                : "  FINAL RESULT: FAIL | check the FAIL rows above (block-distribution.csv)");
        System.out.println(LINE);
        System.out.println();

        NfrReport.csv("block-distribution.csv", csv);
        assertTrue(allPass, "Some block differs from its configured probability by more than 5% (see block-distribution.csv)");
        assertTrue(ratioPass, "I block weight differs from the requirement example (Easy 12 / Hard 8 when others are 10)");
    }

    /** 세 난이도를 한 표에 나란히 놓고, 마지막에 I 블럭 가중치와 배율을 요약한다. */
    private static void printComparison(Map<Difficulty, int[]> countsByDifficulty) {
        System.out.println();
        System.out.println(LINE);
        System.out.println("  [Side-by-side by difficulty]  each cell: actual(%) / configured(%)");
        System.out.println(LINE);
        System.out.print("  Block");
        for (Difficulty difficulty : Difficulty.values()) System.out.printf("   %-15s", difficulty);
        System.out.println();
        System.out.println(RULE);
        for (TetrominoType type : TetrominoType.values()) {
            System.out.printf("  %-4s", type);
            for (Difficulty difficulty : Difficulty.values()) {
                double expected = 100.0 * difficulty.weight(type) / totalWeight(difficulty);
                System.out.printf("   %6.2f / %6.2f", observedPercent(countsByDifficulty, difficulty, type), expected);
            }
            System.out.println(type == TetrominoType.I ? "   <- I block" : "");
        }

        System.out.println();
        System.out.println("  [I block weight summary]  requirement: with others = 10, Easy I 12 (20% more) | Hard I 8 (20% less)");
        System.out.println("  Level   I : other  sum   I config(%) I actual(%)  I vs one other (config / actual)");
        System.out.println(RULE);
        for (Difficulty difficulty : Difficulty.values()) {
            int[] counts = countsByDifficulty.get(difficulty);
            int iWeight = difficulty.weight(TetrominoType.I);
            int otherWeight = difficulty.weight(TetrominoType.O);
            int total = totalWeight(difficulty);
            int iCount = counts[TetrominoType.I.ordinal()];
            double observedRatio = iCount / ((SAMPLES - iCount) / 6.0);
            System.out.printf("  %-6s  %3d : %-3d  %4d   %8.2f   %8.2f      x%.2f / x%.3f%n", difficulty,
                    iWeight, otherWeight, total, 100.0 * iWeight / total,
                    100.0 * iCount / SAMPLES, (double) iWeight / otherWeight, observedRatio);
        }
    }

    private static String requirementOf(Difficulty difficulty) {
        return difficulty == Difficulty.NORMAL ? "2-18" : difficulty == Difficulty.EASY ? "2-19" : "2-20";
    }

    private static double observedPercent(Map<Difficulty, int[]> countsByDifficulty, Difficulty difficulty, TetrominoType type) {
        return 100.0 * countsByDifficulty.get(difficulty)[type.ordinal()] / SAMPLES;
    }

    private static int totalWeight(Difficulty difficulty) {
        int total = 0;
        for (TetrominoType type : TetrominoType.values()) total += difficulty.weight(type);
        return total;
    }
}
