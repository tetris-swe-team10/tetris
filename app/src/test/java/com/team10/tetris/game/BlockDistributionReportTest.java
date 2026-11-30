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
    @DisplayName("2-18~2-20: 실제 게임 생성기로 난이도별 10만 개를 뽑아 설정 확률 ±5% 이내")
    void realGameGeneratorFollowsDifficultyProbabilities() {
        List<String> csv = new ArrayList<>(List.of("difficulty,block,expected_percent,observed_percent,relative_error_percent"));
        Map<Difficulty, int[]> countsByDifficulty = new EnumMap<>(Difficulty.class);
        boolean allPass = true;

        System.out.println();
        System.out.println(LINE);
        System.out.printf("  블럭 생성 확률 측정 · 실제 게임 생성기(new GameEngine) · 난이도마다 %,d개 · 시드 고정 없음%n", SAMPLES);
        System.out.println("  판정: 블럭마다 설정 확률 대비 상대 오차 5% 이내 (허용 범위 = 설정 × 0.95 ~ 설정 × 1.05)");
        System.out.println(LINE);

        for (Difficulty difficulty : Difficulty.values()) {
            String requirement = requirementOf(difficulty);
            NfrReport.begin(requirement, difficulty + " 난이도 · 블럭 " + String.format("%,d", SAMPLES) + "개 생성");
            GameEngine game = new GameEngine(new GameConfig(GameMode.NORMAL, difficulty));
            int[] counts = new int[TetrominoType.values().length];
            for (int i = 1; i <= SAMPLES; i++) {
                counts[game.createRandomTetromino().getType().ordinal()]++;
                if (i % 25_000 == 0) NfrReport.step(requirement, String.format("%,7d개 생성 · 지금까지 I %,6d개 (%.2f%%)",
                        i, counts[TetrominoType.I.ordinal()], 100.0 * counts[TetrominoType.I.ordinal()] / i));
            }
            countsByDifficulty.put(difficulty, counts);
            int totalWeight = totalWeight(difficulty);

            System.out.println();
            System.out.printf("  가중치  I %d : 다른 블럭 %d (합 %d)  →  I는 다른 블럭 하나의 ×%.1f%n",
                    difficulty.weight(TetrominoType.I), difficulty.weight(TetrominoType.O), totalWeight,
                    (double) difficulty.weight(TetrominoType.I) / difficulty.weight(TetrominoType.O));
            System.out.println("  블럭  가중치      개수   설정(%)   실제(%)   차이(%p)    허용 범위(%)     상대 오차   판정");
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
                        expected * 0.95, expected * 1.05, relative, relative <= 5 ? "통과" : "실패",
                        type == TetrominoType.I ? "   <- I 블럭" : "");
            }
            System.out.println(RULE);
            boolean pass = worstRelative <= 5;
            allPass &= pass;
            double expectedI = 100.0 * difficulty.weight(TetrominoType.I) / totalWeight;
            NfrReport.result(requirement,
                    difficulty + " 블럭 분포(실제 생성기 " + SAMPLES / 10_000 + "만 개)",
                    String.format("I %.2f%% (설정 %.2f%%), 최대 오차 %.2f%%p · 상대 %.1f%%",
                            100.0 * counts[TetrominoType.I.ordinal()] / SAMPLES, expectedI, worstPoints, worstRelative),
                    "상대 오차 5% 이내", pass);
        }

        printComparison(countsByDifficulty);

        int other = Difficulty.EASY.weight(TetrominoType.O);
        int easyI = Difficulty.EASY.weight(TetrominoType.I);
        int hardI = Difficulty.HARD.weight(TetrominoType.I);
        boolean ratioPass = other == 10 && easyI == 12 && hardI == 8
                && Difficulty.HARD.weight(TetrominoType.O) == 10 && Difficulty.NORMAL.weight(TetrominoType.I) == 10;
        System.out.println();
        NfrReport.result("2-19·2-20", "I 블럭 가중치 (다른 블럭 10 기준, 요구사항 PDF 예시)",
                String.format("Easy I %d(×%.1f) %.2f%% (설정 %.2f%%) · Hard I %d(×%.1f) %.2f%% (설정 %.2f%%)",
                        easyI, easyI / (double) other, observedPercent(countsByDifficulty, Difficulty.EASY, TetrominoType.I),
                        100.0 * easyI / (easyI + 6 * other),
                        hardI, hardI / (double) other, observedPercent(countsByDifficulty, Difficulty.HARD, TetrominoType.I),
                        100.0 * hardI / (hardI + 6 * other)),
                "I 12:10 / 8:10, 실제 분포는 위 상대 오차 5% 이내", ratioPass);
        System.out.println(LINE);
        System.out.println(allPass && ratioPass
                ? "  최종 결과: 통과 · 세 난이도 7종 블럭 모두 허용 범위 안, I 가중치 12 / 10 / 8"
                : "  최종 결과: 실패 · 위 표에서 '실패' 줄을 확인하세요 (block-distribution.csv)");
        System.out.println(LINE);
        System.out.println();

        NfrReport.csv("block-distribution.csv", csv);
        assertTrue(allPass, "설정 확률과 5%를 넘게 차이 나는 블럭이 있음(block-distribution.csv 참고)");
        assertTrue(ratioPass, "I 블럭 가중치가 요구사항 예시(다른 블럭 10일 때 Easy 12·Hard 8)와 다름");
    }

    /** 세 난이도를 한 표에 나란히 놓고, 마지막에 I 블럭 가중치와 배율을 요약한다. */
    private static void printComparison(Map<Difficulty, int[]> countsByDifficulty) {
        System.out.println();
        System.out.println(LINE);
        System.out.println("  [난이도 나란히 비교]  칸마다 실제(%) / 설정(%)");
        System.out.println(LINE);
        System.out.print("  블럭");
        for (Difficulty difficulty : Difficulty.values()) System.out.printf("   %-15s", difficulty);
        System.out.println();
        System.out.println(RULE);
        for (TetrominoType type : TetrominoType.values()) {
            System.out.printf("  %-4s", type);
            for (Difficulty difficulty : Difficulty.values()) {
                double expected = 100.0 * difficulty.weight(type) / totalWeight(difficulty);
                System.out.printf("   %6.2f / %6.2f", observedPercent(countsByDifficulty, difficulty, type), expected);
            }
            System.out.println(type == TetrominoType.I ? "   <- I 블럭" : "");
        }

        System.out.println();
        System.out.println("  [I 블럭 가중치 요약]  요구사항: 다른 블럭 10일 때 Easy I 12(20% 더) · Hard I 8(20% 덜)");
        System.out.println("  난이도   I : 다른   합    I 설정(%)  I 실제(%)   다른 블럭 대비 I(설정 / 실제)");
        System.out.println(RULE);
        for (Difficulty difficulty : Difficulty.values()) {
            int[] counts = countsByDifficulty.get(difficulty);
            int iWeight = difficulty.weight(TetrominoType.I);
            int otherWeight = difficulty.weight(TetrominoType.O);
            int total = totalWeight(difficulty);
            int iCount = counts[TetrominoType.I.ordinal()];
            double observedRatio = iCount / ((SAMPLES - iCount) / 6.0);
            System.out.printf("  %-6s  %3d : %-3d  %4d   %8.2f   %8.2f      ×%.2f / ×%.3f%n", difficulty,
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
