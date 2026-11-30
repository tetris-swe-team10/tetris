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

    @Test
    @DisplayName("2-18~2-20: 실제 게임 생성기로 난이도별 10만 개를 뽑아 설정 확률 ±5% 이내")
    void realGameGeneratorFollowsDifficultyProbabilities() {
        List<String> csv = new ArrayList<>(List.of("difficulty,block,expected_percent,observed_percent,relative_error_percent"));
        Map<Difficulty, Double> observedI = new EnumMap<>(Difficulty.class);
        boolean allPass = true;
        for (Difficulty difficulty : Difficulty.values()) {
            String requirement = difficulty == Difficulty.NORMAL ? "2-18" : difficulty == Difficulty.EASY ? "2-19" : "2-20";
            NfrReport.begin(requirement, difficulty + " 난이도: 실제 게임 생성기로 블럭 " + SAMPLES + "개 생성");
            GameEngine game = new GameEngine(new GameConfig(GameMode.NORMAL, difficulty));
            int[] counts = new int[TetrominoType.values().length];
            for (int i = 1; i <= SAMPLES; i++) {
                counts[game.createRandomTetromino().getType().ordinal()]++;
                if (i % 25_000 == 0) NfrReport.step(requirement, String.format("%,d개 생성 · 지금까지 I %d개(%.2f%%)",
                        i, counts[TetrominoType.I.ordinal()], 100.0 * counts[TetrominoType.I.ordinal()] / i));
            }
            int totalWeight = 0;
            for (TetrominoType type : TetrominoType.values()) totalWeight += difficulty.weight(type);
            double worstRelative = 0;
            double worstPoints = 0;
            for (TetrominoType type : TetrominoType.values()) {
                double expected = 100.0 * difficulty.weight(type) / totalWeight;
                double observed = 100.0 * counts[type.ordinal()] / SAMPLES;
                double relative = 100.0 * Math.abs(observed - expected) / expected;
                worstRelative = Math.max(worstRelative, relative);
                worstPoints = Math.max(worstPoints, Math.abs(observed - expected));
                if (type == TetrominoType.I) observedI.put(difficulty, observed);
                csv.add(difficulty + "," + type + "," + String.format("%.2f", expected) + ","
                        + String.format("%.2f", observed) + "," + String.format("%.2f", relative));
                NfrReport.step(requirement, String.format("%s 블럭 %,6d개 = %5.2f%% (설정 %5.2f%%, 차이 %.2f%%p)",
                        type, counts[type.ordinal()], observed, expected, Math.abs(observed - expected)));
            }
            boolean pass = worstRelative <= 5;
            allPass &= pass;
            double expectedI = 100.0 * difficulty.weight(TetrominoType.I) / totalWeight;
            NfrReport.result(requirement,
                    difficulty + " 블럭 분포(실제 생성기 " + SAMPLES / 10_000 + "만 개)",
                    String.format("I %.2f%% (설정 %.2f%%), 최대 오차 %.2f%%p · 상대 %.1f%%",
                            observedI.get(difficulty), expectedI, worstPoints, worstRelative),
                    "상대 오차 5% 이내", pass);
        }
        int other = Difficulty.EASY.weight(TetrominoType.O);
        int easyI = Difficulty.EASY.weight(TetrominoType.I);
        int hardI = Difficulty.HARD.weight(TetrominoType.I);
        boolean ratioPass = other == 10 && easyI == 12 && hardI == 8
                && Difficulty.HARD.weight(TetrominoType.O) == 10 && Difficulty.NORMAL.weight(TetrominoType.I) == 10;
        NfrReport.result("2-19·2-20", "I 블럭 가중치 (다른 블럭 10 기준, 요구사항 PDF 예시)",
                String.format("Easy I %d(×%.1f) %.2f%% (설정 %.2f%%) · Hard I %d(×%.1f) %.2f%% (설정 %.2f%%)",
                        easyI, easyI / (double) other, observedI.get(Difficulty.EASY), 100.0 * easyI / (easyI + 6 * other),
                        hardI, hardI / (double) other, observedI.get(Difficulty.HARD), 100.0 * hardI / (hardI + 6 * other)),
                "I 12:10 / 8:10, 실제 분포는 위 상대 오차 5% 이내", ratioPass);
        NfrReport.csv("block-distribution.csv", csv);
        assertTrue(allPass, "설정 확률과 5%를 넘게 차이 나는 블럭이 있음(block-distribution.csv 참고)");
        assertTrue(ratioPass, "I 블럭 가중치가 요구사항 예시(다른 블럭 10일 때 Easy 12·Hard 8)와 다름");
    }
}
