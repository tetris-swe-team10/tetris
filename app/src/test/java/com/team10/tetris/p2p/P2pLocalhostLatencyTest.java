package com.team10.tetris.p2p;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import com.team10.tetris.NfrReport;
import com.team10.tetris.net.P2pRole;
import com.team10.tetris.net.SocketConnectionChannel;

/**
 * 요구사항 8-24(키 입력 → 화면 표시 200ms 이하)의 프로그램 쪽 지연. 한 PC 안에서 실제 소켓(127.0.0.1)으로 두 {@link P2pMatch}를 잇고,
 * 한쪽에서 키를 누른 시각부터 상대가 다음 프레임에서 바뀐 블럭을 발견한 시각까지 잰다(같은 시계라 편도 그대로).
 *
 * <p>입력 처리, 50ms 주기 보드 전송, 직렬화, 소켓, 수신, 프레임 반영까지 게임 코드 경로를 모두 포함한다.
 * 공유기·와이파이 구간은 포함하지 않으므로, 같은 LAN 두 PC 측정은 {@code P2pLatencyBench}로 따로 한다.
 */
@Tag("nfr")
@Timeout(60)
class P2pLocalhostLatencyTest {
    private static final int SAMPLES = 20;
    private static final double LIMIT_MS = 200;

    @Test
    @DisplayName("8-24: 실제 소켓으로 연결한 두 대전에서 키 입력이 상대 화면 상태에 200ms 미만으로 반영된다")
    void keyInputReachesOpponentFrameWithinTwoHundredMs() throws Exception {
        SocketConnectionChannel[] listening = new SocketConnectionChannel[1];
        try (P2pLatencyProbe server = new P2pLatencyProbe("server", ui -> {
                    try { return listening[0] = SocketConnectionChannel.listen(0, ui); }
                    catch (IOException failure) { throw new UncheckedIOException(failure); }
                });
             P2pLatencyProbe client = new P2pLatencyProbe("client", ui -> SocketConnectionChannel.connect(
                     "127.0.0.1", listening[0].localPort(), SocketConnectionChannel.DEFAULT_CONNECT_TIMEOUT_MS, ui))) {
            assertTrue(server.awaitConnected(5_000) && client.awaitConnected(5_000), "localhost 연결 실패");
            server.start(P2pRole.SERVER);
            client.start(P2pRole.CLIENT);
            assertTrue(server.awaitOpponentBoard(5_000) && client.awaitOpponentBoard(5_000), "첫 보드 상태를 받지 못함");

            List<String> csv = new ArrayList<>(List.of("direction,index,one_way_ms,round_trip_ms"));
            List<Double> oneWays = new ArrayList<>();
            int lost = 0;
            for (int i = 1; i <= SAMPLES; i++) {
                for (var direction : List.of(new Object[]{"server->client", server}, new Object[]{"client->server", client})) {
                    P2pLatencyProbe sender = (P2pLatencyProbe) direction[1];
                    P2pLatencyProbe.Sample sample = sender.measureOnce(i, 2_000);
                    if (sample == null) {
                        lost++;
                        csv.add(direction[0] + "," + i + ",timeout,timeout");
                        continue;
                    }
                    double oneWay = sample.sameClockOneWayMs();
                    oneWays.add(oneWay);
                    csv.add(direction[0] + "," + i + "," + String.format("%.2f", oneWay) + ","
                            + String.format("%.2f", sample.roundTripMs()));
                }
                Thread.sleep(100);
            }
            NfrReport.csv("p2p-localhost-latency.csv", csv);
            double worst = oneWays.stream().mapToDouble(Double::doubleValue).max().orElse(Double.NaN);
            double average = oneWays.stream().mapToDouble(Double::doubleValue).average().orElse(Double.NaN);
            boolean pass = lost == 0 && worst < LIMIT_MS;
            NfrReport.result("8-24", "P2P 키 입력 → 상대 화면(127.0.0.1, 양방향 " + SAMPLES + "회씩)",
                    "평균 " + NfrReport.ms(average) + " · 최대 " + NfrReport.ms(worst) + (lost > 0 ? " · 응답 없음 " + lost : ""),
                    "200ms 미만(같은 LAN 실측은 p2pBench)", pass);
            assertTrue(lost == 0, "상대에게 2초 안에 표시되지 않은 입력 " + lost + "회");
            assertTrue(worst < LIMIT_MS, "입력 → 상대 화면 최대 " + worst + "ms");
        }
    }
}
