package com.team10.tetris;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;

/**
 * 비기능 요구사항 측정 테스트의 결과를 시연에서 바로 보여 주기 위한 기록기.
 * 한 줄 요약은 {@code build/performance/nfr-summary.txt}에 쌓이고, {@code gradlew nfrTest}가 끝날 때 표로 출력한다.
 * 회차별 원자료는 같은 폴더의 CSV로 남긴다.
 */
public final class NfrReport {
    private static final Path DIRECTORY = Path.of("build", "performance");
    public static final Path SUMMARY = DIRECTORY.resolve("nfr-summary.txt");

    private static final java.time.format.DateTimeFormatter CLOCK =
            java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss.SSS");
    private static long startedNanos = System.nanoTime();

    private NfrReport() {
    }

    /** 측정 하나를 시작한다. 제목을 출력하고, 이후 {@link #step}의 경과 시간을 0초부터 다시 센다. */
    public static synchronized void begin(String requirement, String title) {
        startedNanos = System.nanoTime();
        System.out.println();
        System.out.println("-- [" + requirement + "] " + title + " --");
    }

    /**
     * 회차 하나를 실행 즉시 한 줄로 출력한다. 예: {@code 21:30:05.123 (+1.002s) [2-12] 2번째 입력 → 2칸 반영, 0.31ms}.
     * 시연 때 측정이 실제 시간 간격으로 하나씩 진행되는 모습을 보여 준다.
     */
    public static synchronized void step(String requirement, String text) {
        double elapsed = (System.nanoTime() - startedNanos) / 1_000_000_000.0;
        System.out.printf("%s (+%6.3fs) [%s] %s%n", java.time.LocalTime.now().format(CLOCK), elapsed, requirement, text);
        System.out.flush();
    }

    /** 요구사항 하나의 측정 결과를 기록한다. 같은 내용을 테스트 표준 출력에도 남긴다. */
    public static synchronized void result(String requirement, String what, String measured, String limit,
            boolean pass) {
        String line = String.format("[%s] %s | measured: %s | limit: %s | %s",
                requirement, what, measured, limit, pass ? "PASS" : "FAIL");
        System.out.println(line);
        try {
            Files.createDirectories(DIRECTORY);
            Files.writeString(SUMMARY, line + System.lineSeparator(), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    /** 회차별 측정값을 CSV로 남기고 파일 경로를 돌려준다. */
    public static Path csv(String fileName, List<String> lines) {
        try {
            Files.createDirectories(DIRECTORY);
            Path output = DIRECTORY.resolve(fileName);
            Files.write(output, lines, StandardCharsets.UTF_8);
            return output;
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    /** 밀리초를 소수 한 자리로. */
    public static String ms(double value) {
        return String.format("%.1fms", value);
    }
}
