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
            System.out.println("측정 도구 종료");
        }
    }

    private static void run(String[] args) throws Exception {
        if (args.length == 0 || !(args[0].equals("server") || args[0].equals("client"))
                || args[0].equals("client") && args.length < 2) {
            System.out.println("사용법: server [측정 횟수] [포트] | client <서버 IP> [측정 횟수] [포트]");
            return;
        }
        boolean server = args[0].equals("server");
        int first = server ? 1 : 2;
        int samples = args.length > first ? Integer.parseInt(args[first]) : 60;
        int port = args.length > first + 1 ? Integer.parseInt(args[first + 1]) : SocketConnectionChannel.DEFAULT_PORT;
        P2pRole role = server ? P2pRole.SERVER : P2pRole.CLIENT;

        if (!server) System.out.println(args[1] + ":" + port + " 에 접속 시도 중...");
        try (P2pLatencyProbe probe = new P2pLatencyProbe(ui -> {
            if (!server) return SocketConnectionChannel.connect(args[1], port,
                    SocketConnectionChannel.DEFAULT_CONNECT_TIMEOUT_MS, ui);
            try { return SocketConnectionChannel.listen(port, ui); }
            catch (IOException failure) { throw new UncheckedIOException(failure); }
        })) {
            if (server) { // 실제로 포트를 연 뒤에 알린다(자동 테스트가 이 줄을 보고 접속한다).
                System.out.println("서버 대기 중 · 포트 " + port);
                LocalAddresses.ipv4().forEach(address ->
                        System.out.println("상대에게 알려 줄 내 IP: " + address.address() + " (" + address.deviceName() + ")"));
            }
            if (!probe.awaitConnected(server ? 10 * 60_000 : 10_000)) {
                System.out.println("연결하지 못했습니다. 같은 와이파이인지, IP·방화벽을 확인하세요.");
                return;
            }
            System.out.println("연결됨. 실제 P2P 게임 화면을 띄워 측정을 준비합니다(창을 닫지 마세요)...");
            probe.start(role, "8-24 측정 · " + (server ? "서버" : "클라이언트") + " 화면", 40);
            if (!probe.awaitOpponentDrawn(10_000)) {
                System.out.println("상대 보드가 화면에 그려지지 않았습니다. 양쪽 모두 p2pBench로 실행했는지 확인하세요.");
                return;
            }
            Thread.sleep(1_500); // 첫 핑 값이 잡히도록 잠시 둔다.
            // 창을 막 띄운 직후 첫 그리기·JIT 준비 시간은 판정에서 뺀다(값은 그대로 보여 준다).
            for (int i = 1; i <= WARM_UP_INPUTS; i++) {
                P2pLatencyProbe.Sample warmUp = probe.measureOnce(0, 2_000);
                System.out.println(warmUp == null ? "준비 입력 " + i + "/" + WARM_UP_INPUTS + ": 응답 없음(판정 제외)"
                        : String.format("준비 입력 %d/%d: 왕복 %.1fms (판정 제외)", i, WARM_UP_INPUTS, warmUp.roundTripMs()));
                Thread.sleep(INPUT_PERIOD_MS);
            }
            System.out.printf("측정 시작: %d회, 초당 3회 입력%n", samples);

            List<P2pLatencyProbe.Sample> results = new ArrayList<>();
            int lost = 0;
            for (int i = 1; i <= samples; i++) {
                long started = System.nanoTime();
                P2pLatencyProbe.Sample sample = probe.measureOnce(i, 2_000);
                String clock = java.time.LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss.SSS"));
                if (sample == null) {
                    lost++;
                    System.out.printf("%s %3d번째 입력: 2초 안에 응답 없음%n", clock, i);
                } else {
                    results.add(sample);
                    System.out.printf("%s %3d번째 키 입력 → 상대 화면에 그려진 뒤 응답 도착까지 왕복 %6.1fms · 핑 %3dms %s%n", clock, i,
                            sample.roundTripMs(), sample.pingMs(), sample.roundTripMs() <= LIMIT_MS ? "(200ms 이하)" : "(200ms 초과)");
                }
                long waitMs = INPUT_PERIOD_MS - (System.nanoTime() - started) / 1_000_000L;
                if (waitMs > 0) Thread.sleep(waitMs);
            }
            report(role, results, lost, samples);
            probe.sendDone();
            System.out.println("상대 측정이 끝나기를 기다립니다(최대 2분)...");
            System.out.println(probe.awaitPeerDone(120_000) ? "상대도 측정을 마쳤습니다. 종료합니다."
                    : "2분 안에 상대 완료 신호를 받지 못했습니다. 종료합니다.");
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
        System.out.println("===== 8-24 측정 결과 (" + (role == P2pRole.SERVER ? "서버" : "클라이언트") + "에서 입력) =====");
        System.out.printf("응답 받은 입력: %d/%d (응답 없음 %d)%n", results.size(), samples, lost);
        if (!results.isEmpty()) {
            System.out.printf("왕복(상한)   최소 %.1f · 평균 %.1f · 95%% %.1f · 최대 %.1f ms%n",
                    min(roundTrips), average(roundTrips), percentile(roundTrips, 95), max(roundTrips));
            System.out.printf("추정 편도    평균 %.1f · 최대 %.1f ms (왕복 − 핑/2, 참고값)%n", average(estimates), max(estimates));
            System.out.printf("200ms 초과 왕복: %d회%n", over);
        }
        boolean pass = !results.isEmpty() && lost == 0 && over == 0;
        System.out.println(pass
                ? "판정: 충족 — 모든 입력이 왕복 200ms 이하이므로 키 입력 → 상대 화면 Canvas 그리기도 200ms 이하"
                : "판정: 확인 필요 — 응답 없음이나 200ms 초과가 있음. 네트워크를 바꿔 다시 재 보세요");
        System.out.println("기록 파일: " + output);
        System.out.println("※ 상대 화면 Canvas에 그려져 렌더링으로 넘어가는 시점까지입니다. 모니터가 실제로 갱신되는 약 한 프레임(17ms)은 포함하지 않습니다.");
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
