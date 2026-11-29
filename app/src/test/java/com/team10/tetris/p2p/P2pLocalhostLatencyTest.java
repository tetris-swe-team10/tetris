package com.team10.tetris.p2p;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import com.team10.tetris.NfrReport;
import com.team10.tetris.net.P2pRole;
import com.team10.tetris.net.SocketConnectionChannel;

/**
 * 요구사항 8-24(키 입력 → 화면 표시 200ms 이하)를 한 PC 안에서 실제 두 PC처럼 확인한다.
 *
 * <p>서버 쪽은 <b>별도 JVM 프로세스</b>로 {@link P2pLatencyBench}를 띄우고, 이 테스트가 클라이언트가 된다. 두 쪽이 각자 JavaFX 스레드와
 * 실제 P2P 게임 화면({@link P2pGameView})을 가지므로 두 PC에서 하나씩 실행하는 것과 같은 구조다(네트워크만 127.0.0.1).
 * 한 JVM에 화면 두 개를 띄우면 JavaFX 스레드 하나가 두 화면을 그려 프레임이 절반 가까이 떨어지므로 그렇게 하지 않는다.
 *
 * <p>측정: 한쪽 화면에 좌우 키 이벤트 → 상대 화면 Canvas에 바뀐 블럭이 그려진 프레임 → 응답 도착까지의 <b>왕복</b>.
 * 두 프로세스의 시계를 같다고 가정하지 않으므로 왕복을 상한으로 판정한다(왕복 ≤ 200ms면 입력 → 상대 화면도 200ms 이하).
 * 양쪽이 동시에 입력하고, 서버 프로세스의 판정도 출력에서 확인한다. 모니터가 실제로 갱신되는 약 한 프레임은 포함하지 않는다.
 * 창을 띄운 직후 준비 입력 {@value P2pLatencyBench#WARM_UP_INPUTS}회는 값을 보여 주되 판정에서 뺀다.
 *
 * <p>한 PC에서 화면 두 개를 그리므로 PC 부하에 따라 값이 흔들린다(관측 왕복 최대 54~193ms). 그래서 {@code benchmark} 태그로
 * {@code uiTest}·전체 측정에서는 빼고 {@code nfrTest}에서만 참고 측정으로 돌린다. 평가 판정은 두 PC 실측({@code p2pBench})으로 한다.
 */
@Tag("ui")
@Tag("nfr")
@Tag("benchmark")
@Timeout(120)
class P2pLocalhostLatencyTest {
    private static final int SAMPLES = 20;
    private static final double LIMIT_MS = 200;
    private static final long INPUT_PERIOD_MS = 334;

    @Test
    @DisplayName("8-24: 두 프로세스의 실제 P2P 게임 화면에서 키 입력 → 상대 화면 그리기 → 응답 왕복이 200ms 이하")
    void keyInputIsDrawnOnOpponentScreenWithinTwoHundredMs() throws Exception {
        int port;
        try (ServerSocket free = new ServerSocket(0)) { port = free.getLocalPort(); }

        NfrReport.begin("8-24", "서버 프로세스(별도 JVM)와 이 테스트(클라이언트)에 실제 P2P 게임 화면을 띄우고, 양쪽이 초당 3회 좌우 키 입력");
        List<String> serverOutput = new CopyOnWriteArrayList<>();
        CountDownLatch listening = new CountDownLatch(1);
        Process server = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8",
                "-cp", System.getProperty("java.class.path"),
                P2pLatencyBench.class.getName(), "server", String.valueOf(SAMPLES), String.valueOf(port))
                .redirectErrorStream(true).start();
        Thread reader = new Thread(() -> {
            try (BufferedReader lines = new BufferedReader(new InputStreamReader(server.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = lines.readLine()) != null) {
                    serverOutput.add(line);
                    if (line.contains("서버 대기 중")) listening.countDown();
                    if (!line.isBlank() && !line.startsWith("상대에게 알려 줄") && !line.contains("WARNING")
                            && !line.contains("경고") && !line.contains("PlatformImpl")) {
                        NfrReport.step("8-24", "[서버 프로세스] " + line.strip());
                    }
                }
            } catch (Exception ended) {
                // 프로세스가 끝나면 종료
            }
        }, "bench-server-output");
        reader.setDaemon(true);
        reader.start();

        try {
            assertTrue(listening.await(30, TimeUnit.SECONDS), "서버 프로세스가 대기 상태가 되지 않음");
            List<String> csv = new ArrayList<>(List.of("index,round_trip_ms,ping_ms"));
            List<Double> roundTrips = new ArrayList<>();
            int lost = 0;
            try (P2pLatencyProbe client = new P2pLatencyProbe(executor -> SocketConnectionChannel.connect(
                    "127.0.0.1", port, SocketConnectionChannel.DEFAULT_CONNECT_TIMEOUT_MS, executor))) {
                assertTrue(client.awaitConnected(10_000), "서버 프로세스에 연결하지 못함");
                client.start(P2pRole.CLIENT, "8-24 측정 · 클라이언트 화면(테스트)", 560);
                assertTrue(client.awaitOpponentDrawn(15_000), "상대(서버) 보드가 화면에 그려지지 않음");
                Thread.sleep(1_500);
                for (int i = 1; i <= P2pLatencyBench.WARM_UP_INPUTS; i++) {
                    P2pLatencyProbe.Sample warmUp = client.measureOnce(0, 2_000);
                    NfrReport.step("8-24", warmUp == null ? "[클라이언트] 준비 입력 " + i + ": 응답 없음(판정 제외)"
                            : String.format("[클라이언트] 준비 입력 %d: 왕복 %.1fms (판정 제외)", i, warmUp.roundTripMs()));
                    Thread.sleep(INPUT_PERIOD_MS);
                }
                for (int i = 1; i <= SAMPLES; i++) {
                    long started = System.nanoTime();
                    P2pLatencyProbe.Sample sample = client.measureOnce(i, 2_000);
                    if (sample == null) {
                        lost++;
                        csv.add(i + ",timeout,");
                        NfrReport.step("8-24", String.format("[클라이언트] %2d번째 키 입력: 2초 안에 응답 없음", i));
                    } else {
                        roundTrips.add(sample.roundTripMs());
                        csv.add(i + "," + String.format("%.2f", sample.roundTripMs()) + "," + sample.pingMs());
                        NfrReport.step("8-24", String.format("[클라이언트] %2d번째 키 입력 → 서버 화면에 그려진 뒤 응답까지 왕복 %.1fms %s",
                                i, sample.roundTripMs(), sample.roundTripMs() <= LIMIT_MS ? "(200ms 이하)" : "(200ms 초과)"));
                    }
                    long waitMs = INPUT_PERIOD_MS - (System.nanoTime() - started) / 1_000_000L;
                    if (waitMs > 0) Thread.sleep(waitMs);
                }
                client.sendDone();
                assertTrue(server.waitFor(60, TimeUnit.SECONDS), "서버 프로세스가 측정을 마치지 않음");
            }
            reader.join(5_000);
            NfrReport.csv("p2p-localhost-latency.csv", csv);

            double worst = roundTrips.stream().mapToDouble(Double::doubleValue).max().orElse(Double.NaN);
            double average = roundTrips.stream().mapToDouble(Double::doubleValue).average().orElse(Double.NaN);
            boolean clientPass = lost == 0 && worst <= LIMIT_MS;
            boolean serverPass = serverOutput.stream().anyMatch(line -> line.startsWith("판정: 충족"));
            String serverSummary = serverOutput.stream().filter(line -> line.startsWith("왕복(상한)")).findFirst()
                    .map(line -> line.replace("왕복(상한)", "").strip()).orElse("결과 없음");
            NfrReport.result("8-24", "P2P 키 입력 → 상대 화면(두 프로세스·127.0.0.1, 양방향 " + SAMPLES + "회씩, 왕복 상한)",
                    String.format("클라이언트 입력 평균 %.1f · 최대 %.1fms / 서버 입력 %s", average, worst, serverSummary)
                            + (lost > 0 ? " · 응답 없음 " + lost : ""),
                    "왕복 200ms 이하(같은 LAN 두 PC는 p2pBench)", clientPass && serverPass);
            assertTrue(lost == 0, "응답이 오지 않은 입력 " + lost + "회");
            assertTrue(worst <= LIMIT_MS, "클라이언트 입력 왕복 최대 " + worst + "ms");
            assertTrue(serverPass, "서버 프로세스 쪽 판정이 충족이 아님:\n" + String.join("\n", serverOutput));
        } finally {
            if (server.isAlive()) server.destroyForcibly();
        }
    }
}
