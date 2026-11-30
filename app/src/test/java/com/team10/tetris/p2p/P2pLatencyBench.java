package com.team10.tetris.p2p;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import com.team10.tetris.net.LocalAddresses;
import com.team10.tetris.net.P2pRole;
import com.team10.tetris.net.SocketConnectionChannel;

/**
 * 요구사항 8-24를 같은 LAN의 두 PC에서 재는 콘솔 도구(테스트 코드, 게임 배포본에 포함되지 않음). 사용법: docs/p2p-connection-check.md
 *
 * <pre>
 * 서버:       .\gradlew.bat :app:p2pBench -q --console=plain --args="server"
 * 클라이언트: .\gradlew.bat :app:p2pBench -q --console=plain --args="client 192.168.0.12"
 * 선택: 맨 뒤에 측정 횟수(기본 60), 포트(기본 52010)
 * </pre>
 *
 * 양쪽 PC에 실제 P2P 게임 화면을 띄우고 초당 3회 좌우 키 이벤트를 넣는다. 상대 화면 Canvas에 바뀐 블럭이 그려진 프레임에서
 * 돌려보낸 응답까지의 왕복 시간을 잰다.
 * 두 PC 시계가 달라 편도는 직접 잴 수 없으므로 <b>왕복값을 상한</b>으로 판정한다(왕복 ≤ 200ms면 입력 → 상대 화면도 200ms 이하).
 * 참고값으로 「왕복 − 핑 왕복/2」 추정 편도도 함께 적는다. 결과는 build/performance/p2p-lan-latency-서버|클라이언트.csv에 남는다.
 */
public final class P2pLatencyBench {
    private static final double LIMIT_MS = 200;
    private static final long INPUT_PERIOD_MS = 334; // 초당 3회
    /** 창을 띄운 직후 준비 입력 수(초당 3회로 약 3초). 첫 그리기·JIT 준비 시간이라 결과는 출력하되 판정에서는 뺀다. */
    static final int WARM_UP_INPUTS = 9;

    private P2pLatencyBench() {
    }

    public static void main(String[] args) throws Exception {
        try {
            run(args);
        } finally {
            javafx.application.Platform.exit(); // 게임 화면을 띄운 JavaFX가 프로그램 종료를 막지 않게 한다.
            System.out.println("Measurement tool finished");
        }
    }

    private static void run(String[] args) throws Exception {
        if (args.length == 0 || !(args[0].equals("server") || args[0].equals("client"))
                || args[0].equals("client") && args.length < 2) {
            System.out.println("Usage: server [samples] [port] | client <server IP> [samples] [port]");
            return;
        }
        boolean server = args[0].equals("server");
        int first = server ? 1 : 2;
        int samples = args.length > first ? Integer.parseInt(args[first]) : 60;
        int port = args.length > first + 1 ? Integer.parseInt(args[first + 1]) : SocketConnectionChannel.DEFAULT_PORT;
        P2pRole role = server ? P2pRole.SERVER : P2pRole.CLIENT;

        if (!server) System.out.println("Connecting to " + args[1] + ":" + port + " ...");
        try (P2pLatencyProbe probe = new P2pLatencyProbe(ui -> {
            if (!server) return SocketConnectionChannel.connect(args[1], port,
                    SocketConnectionChannel.DEFAULT_CONNECT_TIMEOUT_MS, ui);
            try { return SocketConnectionChannel.listen(port, ui); }
            catch (IOException failure) { throw new UncheckedIOException(failure); }
        })) {
            if (server) { // 실제로 포트를 연 뒤에 알린다(자동 테스트가 이 줄을 보고 접속한다).
                System.out.println("Server listening | port " + port);
                LocalAddresses.ipv4().forEach(address ->
                        System.out.println("My IP for the other player: " + address.address() + " (" + address.deviceName() + ")"));
            }
            if (!probe.awaitConnected(server ? 10 * 60_000 : 10_000)) {
                System.out.println("Could not connect. Check that both PCs are on the same Wi-Fi, and check the IP and firewall.");
                return;
            }
            System.out.println("Connected. Opening the real P2P game screen to measure (do not close the window)...");
            probe.start(role, "8-24 measurement | " + (server ? "server" : "client") + " screen", 40);
            if (!probe.awaitOpponentDrawn(10_000)) {
                System.out.println("The opponent board was not drawn. Make sure both PCs run p2pBench.");
                return;
            }
            Thread.sleep(1_500); // 첫 핑 값이 잡히도록 잠시 둔다.
            // 창을 막 띄운 직후 첫 그리기·JIT 준비 시간은 판정에서 뺀다(값은 그대로 보여 준다).
            for (int i = 1; i <= WARM_UP_INPUTS; i++) {
                P2pLatencyProbe.Sample warmUp = probe.measureOnce(0, 2_000);
                System.out.println(warmUp == null ? "Warm-up input " + i + "/" + WARM_UP_INPUTS + ": no answer (not judged)"
                        : String.format("Warm-up input %d/%d: round trip %.1fms (not judged)", i, WARM_UP_INPUTS, warmUp.roundTripMs()));
                Thread.sleep(INPUT_PERIOD_MS);
            }
            System.out.printf("Measurement started: %d samples, 3 inputs per second%n", samples);

            List<P2pLatencyProbe.Sample> results = new ArrayList<>();
            int lost = 0;
            for (int i = 1; i <= samples; i++) {
                long started = System.nanoTime();
                P2pLatencyProbe.Sample sample = probe.measureOnce(i, 2_000);
                String clock = java.time.LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss.SSS"));
                if (sample == null) {
                    lost++;
                    System.out.printf("%s input #%3d: no answer within 2 seconds%n", clock, i);
                } else {
                    results.add(sample);
                    System.out.printf("%s key input #%3d -> drawn on opponent screen, answer received | round trip %6.1fms | ping %3dms %s%n", clock, i,
                            sample.roundTripMs(), sample.pingMs(), sample.roundTripMs() <= LIMIT_MS ? "(<= 200ms)" : "(OVER 200ms)");
                }
                long waitMs = INPUT_PERIOD_MS - (System.nanoTime() - started) / 1_000_000L;
                if (waitMs > 0) Thread.sleep(waitMs);
            }
            report(role, results, lost, samples);
            probe.sendDone();
            System.out.println("Waiting for the other PC to finish (up to 2 minutes)...");
            System.out.println(probe.awaitPeerDone(120_000) ? "The other PC has finished too. Exiting."
                    : "No finish signal from the other PC within 2 minutes. Exiting.");
        }
    }

    private static void report(P2pRole role, List<P2pLatencyProbe.Sample> results, int lost, int samples)
            throws IOException {
        List<String> csv = new ArrayList<>(List.of("index,round_trip_ms,ping_ms,estimated_one_way_ms"));
        List<Double> roundTrips = new ArrayList<>();
        List<Double> estimates = new ArrayList<>();
        for (P2pLatencyProbe.Sample sample : results) {
            double roundTrip = sample.roundTripMs();
            double estimate = sample.pingMs() < 0 ? roundTrip : Math.max(0, roundTrip - sample.pingMs() / 2.0);
            roundTrips.add(roundTrip);
            estimates.add(estimate);
            csv.add(sample.index() + "," + String.format("%.2f", roundTrip) + "," + sample.pingMs() + ","
                    + String.format("%.2f", estimate));
        }
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        Path output = Path.of("build/performance/p2p-lan-latency-" + (role == P2pRole.SERVER ? "server" : "client")
                + "-" + stamp + ".csv").toAbsolutePath();
        Files.createDirectories(output.getParent());
        Files.write(output, csv);

        long over = roundTrips.stream().filter(value -> value > LIMIT_MS).count();
        System.out.println();
        System.out.println("===== 8-24 result (inputs on the " + (role == P2pRole.SERVER ? "server" : "client") + ") =====");
        System.out.printf("Answered inputs: %d/%d (no answer %d)%n", results.size(), samples, lost);
        if (!results.isEmpty()) {
            System.out.printf("Round trip (upper bound)  min %.1f | avg %.1f | 95%% %.1f | max %.1f ms%n",
                    min(roundTrips), average(roundTrips), percentile(roundTrips, 95), max(roundTrips));
            System.out.printf("Estimated one-way  avg %.1f | max %.1f ms (round trip - ping/2, reference only)%n", average(estimates), max(estimates));
            System.out.printf("Round trips over 200ms: %d%n", over);
        }
        boolean pass = !results.isEmpty() && lost == 0 && over == 0;
        System.out.println(pass
                ? "Verdict: PASS - every round trip is <= 200ms, so key input -> opponent Canvas drawing is also <= 200ms"
                : "Verdict: CHECK - some inputs had no answer or exceeded 200ms. Try again on another network");
        System.out.println("Record file: " + output);
        System.out.println("Note: measured until the opponent Canvas is drawn and handed to rendering. The ~1 frame (17ms) for the monitor to refresh is not included.");
    }

    private static double min(List<Double> values) { return values.stream().mapToDouble(Double::doubleValue).min().orElse(0); }
    private static double max(List<Double> values) { return values.stream().mapToDouble(Double::doubleValue).max().orElse(0); }
    private static double average(List<Double> values) { return values.stream().mapToDouble(Double::doubleValue).average().orElse(0); }

    private static double percentile(List<Double> values, int percent) {
        List<Double> sorted = values.stream().sorted().toList();
        int index = (int) Math.ceil(percent / 100.0 * sorted.size()) - 1;
        return sorted.get(Math.max(0, Math.min(index, sorted.size() - 1)));
    }
}
