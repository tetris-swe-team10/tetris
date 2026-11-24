package com.team10.tetris.screen.p2p;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.net.ConnectionState;
import com.team10.tetris.net.FakeConnectionChannel;
import com.team10.tetris.screen.p2p.P2pConnectFlow.Step;

/** 접속 흐름과 최근 접속 주소 저장 (P-8). */
class P2pConnectRecentHostsTest {

    @TempDir
    Path dir;

    private final List<FakeConnectionChannel> created = new ArrayList<>();
    private final List<String> hosts = new ArrayList<>();

    private final P2pConnector connector = new P2pConnector() {
        @Override public ConnectionChannel listen() {
            return create();
        }

        @Override public ConnectionChannel connect(String host) {
            hosts.add(host);
            return create();
        }

        private FakeConnectionChannel create() {
            FakeConnectionChannel channel = new FakeConnectionChannel();
            channel.changeState(ConnectionState.CONNECTING);
            created.add(channel);
            return channel;
        }
    };

    private RecentHosts store() {
        return new RecentHosts(dir.resolve("p2p-recent-hosts.txt"));
    }

    private FakeConnectionChannel last() {
        return created.get(created.size() - 1);
    }

    @Test
    void successfulConnectionIsRemembered() {
        P2pConnectFlow flow = new P2pConnectFlow(connector, store());
        flow.chooseClient();
        flow.connect("192.168.0.12");
        last().changeState(ConnectionState.CONNECTED);

        assertEquals(List.of("192.168.0.12"), flow.recentHosts());
        assertEquals(List.of("192.168.0.12"), store().load());
    }

    @Test
    void failedCancelledOrInvalidConnectionIsNotRemembered() {
        P2pConnectFlow flow = new P2pConnectFlow(connector, store());
        flow.chooseClient();
        flow.connect("10.0.0.1");
        last().changeState(ConnectionState.DISCONNECTED);
        flow.connect("10.0.0.2");
        flow.back();
        flow.connect("300.0.0.1");

        assertEquals(List.of(), flow.recentHosts());
        assertEquals(List.of(), store().load());
    }

    @Test
    void serverSideDoesNotRemember() {
        P2pConnectFlow flow = new P2pConnectFlow(connector, store());
        flow.openServer();
        last().changeState(ConnectionState.CONNECTED);
        assertEquals(Step.CONNECTED, flow.step());
        assertEquals(List.of(), store().load());
    }

    @Test
    void nextLaunchPrefillsMostRecentHost() {
        store().remember("10.0.0.1");
        store().remember("10.0.0.2");

        P2pConnectFlow flow = new P2pConnectFlow(connector, store());
        assertEquals(List.of("10.0.0.2", "10.0.0.1"), flow.recentHosts());
        flow.chooseClient();
        assertEquals("10.0.0.2", flow.host());
    }

    @Test
    void typedHostIsNotOverwrittenByPrefill() {
        store().remember("10.0.0.1");
        P2pConnectFlow flow = new P2pConnectFlow(connector, store());
        flow.chooseClient();
        flow.connect("bad");
        flow.back();
        flow.chooseClient();
        assertEquals("bad", flow.host());
    }

    @Test
    void reconnectingMovesHostToFront() {
        store().remember("10.0.0.1");
        store().remember("10.0.0.2");
        P2pConnectFlow flow = new P2pConnectFlow(connector, store());
        flow.chooseClient();
        flow.connect("10.0.0.1");
        last().changeState(ConnectionState.CONNECTED);
        assertEquals(List.of("10.0.0.1", "10.0.0.2"), flow.recentHosts());
    }

    @Test
    void flowWithoutStoreHasNoRecentHosts() {
        P2pConnectFlow flow = new P2pConnectFlow(connector);
        flow.chooseClient();
        flow.connect("10.0.0.1");
        last().changeState(ConnectionState.CONNECTED);
        assertEquals(List.of(), flow.recentHosts());
    }
}
