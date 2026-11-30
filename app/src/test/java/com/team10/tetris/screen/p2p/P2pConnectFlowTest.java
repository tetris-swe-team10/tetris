package com.team10.tetris.screen.p2p;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.net.ConnectionState;
import com.team10.tetris.net.FakeConnectionChannel;
import com.team10.tetris.net.P2pRole;
import com.team10.tetris.screen.p2p.P2pConnectFlow.Step;

/** 접속 화면의 상태 흐름. 가짜 채널로 JavaFX 없이 확인한다. */
class P2pConnectFlowTest {

    /** 만든 가짜 채널을 기억하고, 처음 상태를 CONNECTING으로 둔다. */
    private static final class FakeConnector implements P2pConnector {
        final List<FakeConnectionChannel> created = new ArrayList<>();
        final List<String> hosts = new ArrayList<>();
        boolean portBusy;

        @Override
        public ConnectionChannel listen() throws IOException {
            if (portBusy) throw new IOException("Address already in use");
            return create();
        }

        @Override
        public ConnectionChannel connect(String host) {
            hosts.add(host);
            return create();
        }

        FakeConnectionChannel last() {
            return created.get(created.size() - 1);
        }

        private FakeConnectionChannel create() {
            FakeConnectionChannel channel = new FakeConnectionChannel();
            channel.changeState(ConnectionState.CONNECTING);
            created.add(channel);
            return channel;
        }
    }

    private final FakeConnector connector = new FakeConnector();
    private final P2pConnectFlow flow = new P2pConnectFlow(connector);

    @Test
    void startsAtChooseStep() {
        assertEquals(Step.CHOOSE, flow.step());
        assertEquals("", flow.notice());
        assertNull(flow.channel());
    }

    @Test
    void serverWaitsThenConnectsAndHandsOverChannel() {
        List<P2pRole> handedOver = new ArrayList<>();
        flow.setOnConnected((channel, role) -> handedOver.add(role));

        flow.openServer();
        assertEquals(Step.HOSTING, flow.step());
        assertEquals(P2pRole.SERVER, flow.role());

        connector.last().changeState(ConnectionState.CONNECTED);
        assertEquals(Step.CONNECTED, flow.step());
        assertEquals(List.of(P2pRole.SERVER), handedOver);
        assertSame(connector.last(), flow.channel());
    }

    @Test
    void busyPortShowsErrorOnFirstScreen() {
        connector.portBusy = true;
        flow.openServer();
        assertEquals(Step.CHOOSE, flow.step());
        assertTrue(flow.noticeIsError());
        assertEquals(P2pConnectFlow.PORT_UNAVAILABLE, flow.notice());
    }

    @Test
    void cancellingServerClosesChannelAndReturnsToFirstScreen() {
        flow.openServer();
        FakeConnectionChannel waiting = connector.last();

        assertFalse(flow.back());
        assertEquals(Step.CHOOSE, flow.step());
        assertEquals(ConnectionState.DISCONNECTED, waiting.state());
        assertEquals("", flow.notice());
    }

    @Test
    void invalidAddressStaysOnInputWithError() {
        flow.chooseClient();
        flow.connect("192.168.0.300");
        assertEquals(Step.CLIENT_INPUT, flow.step());
        assertEquals(P2pConnectFlow.INVALID_ADDRESS, flow.notice());
        assertTrue(connector.hosts.isEmpty());
        assertEquals("192.168.0.300", flow.host());
    }

    @Test
    void clientConnectsWithTrimmedAddress() {
        flow.chooseClient();
        flow.connect("  192.168.0.12 ");
        assertEquals(Step.CONNECTING, flow.step());
        assertEquals(List.of("192.168.0.12"), connector.hosts);
        assertTrue(flow.notice().contains("192.168.0.12"));

        connector.last().changeState(ConnectionState.CONNECTED);
        assertEquals(Step.CONNECTED, flow.step());
        assertEquals(P2pRole.CLIENT, flow.role());
    }

    @Test
    void failedConnectionReturnsToInputAndCanRetry() {
        flow.chooseClient();
        flow.connect("10.0.0.5");
        connector.last().changeState(ConnectionState.DISCONNECTED);

        assertEquals(Step.CLIENT_INPUT, flow.step());
        assertEquals(P2pConnectFlow.CONNECT_FAILED, flow.notice());
        assertTrue(flow.noticeIsError());
        assertEquals("10.0.0.5", flow.host());

        flow.connect("10.0.0.5");
        assertEquals(Step.CONNECTING, flow.step());
        assertEquals(2, connector.created.size());
    }

    @Test
    void cancellingWhileConnectingGoesBackToInput() {
        flow.chooseClient();
        flow.connect("localhost");
        FakeConnectionChannel trying = connector.last();

        flow.back();
        assertEquals(Step.CLIENT_INPUT, flow.step());
        assertEquals(ConnectionState.DISCONNECTED, trying.state());
        assertEquals("", flow.notice());
    }

    @Test
    void lostConnectionReturnsToFirstScreenWithError() {
        flow.openServer();
        connector.last().changeState(ConnectionState.CONNECTED);
        connector.last().changeState(ConnectionState.DISCONNECTED);
        System.out.printf("[8-26/8-27] connection lost -> screen step %s (P2P first screen) | error message: %s%n", flow.step(),
                P2pConnectFlow.CONNECTION_LOST.equals(flow.notice()) ? "CONNECTION_LOST shown" : "NOT shown");

        assertEquals(Step.CHOOSE, flow.step());
        assertEquals(P2pConnectFlow.CONNECTION_LOST, flow.notice());
        assertNull(flow.channel());
    }

    @Test
    void disconnectingByMeIsNotShownAsError() {
        flow.openServer();
        FakeConnectionChannel connected = connector.last();
        connected.changeState(ConnectionState.CONNECTED);

        flow.disconnect();
        assertEquals(Step.CHOOSE, flow.step());
        assertFalse(flow.noticeIsError());
        assertEquals(ConnectionState.DISCONNECTED, connected.state());
    }

    @Test
    void lateCallbackFromOldChannelIsIgnored() {
        flow.openServer();
        FakeConnectionChannel old = connector.last();
        flow.back();
        flow.chooseClient();

        old.changeState(ConnectionState.CONNECTED);
        assertEquals(Step.CLIENT_INPUT, flow.step());
    }

    @Test
    void stateChangedBeforeHandlerWasRegisteredIsApplied() {
        P2pConnectFlow quick = new P2pConnectFlow(new P2pConnector() {
            @Override public ConnectionChannel listen() {
                return new FakeConnectionChannel();
            }
            @Override public ConnectionChannel connect(String host) {
                FakeConnectionChannel failed = new FakeConnectionChannel();
                failed.changeState(ConnectionState.DISCONNECTED);
                return failed;
            }
        });
        quick.openServer();
        assertEquals(Step.CONNECTED, quick.step());

        quick.chooseClient();
        quick.connect("127.0.0.1");
        assertEquals(Step.CLIENT_INPUT, quick.step());
        assertEquals(P2pConnectFlow.CONNECT_FAILED, quick.notice());
    }

    @Test
    void backFromFirstScreenLeavesAndCloseReleasesChannel() {
        assertTrue(flow.back());
        flow.openServer();
        FakeConnectionChannel waiting = connector.last();
        flow.close();
        assertEquals(ConnectionState.DISCONNECTED, waiting.state());
    }

    @Test
    void notifiesScreenOnEveryChange() {
        List<Step> seen = new ArrayList<>();
        flow.setOnChange(() -> seen.add(flow.step()));
        flow.chooseClient();
        flow.connect("1.2.3.4");
        flow.back();
        assertEquals(List.of(Step.CLIENT_INPUT, Step.CONNECTING, Step.CLIENT_INPUT), seen);
    }

    @Test
    void acceptsOnlyIpv4OrLocalhost() {
        assertEquals("192.168.0.1", P2pConnectFlow.normalizeHost(" 192.168.0.1 "));
        assertEquals("localhost", P2pConnectFlow.normalizeHost("LOCALHOST"));
        assertEquals("255.255.255.255", P2pConnectFlow.normalizeHost("255.255.255.255"));
        assertNull(P2pConnectFlow.normalizeHost(null));
        assertNull(P2pConnectFlow.normalizeHost(""));
        assertNull(P2pConnectFlow.normalizeHost("192.168.0"));
        assertNull(P2pConnectFlow.normalizeHost("256.1.1.1"));
        assertNull(P2pConnectFlow.normalizeHost("01.2.3.4"));
        assertNull(P2pConnectFlow.normalizeHost("example.com"));
    }
}
