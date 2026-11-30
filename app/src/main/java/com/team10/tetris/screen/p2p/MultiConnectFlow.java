package com.team10.tetris.screen.p2p;

import java.io.IOException;
import java.util.List;
import java.util.Objects;

import com.team10.tetris.multi.MultiConnector;
import com.team10.tetris.multi.MultiProtocol;
import com.team10.tetris.multi.MultiProtocol.Join;
import com.team10.tetris.multi.MultiProtocol.Rejected;
import com.team10.tetris.multi.MultiProtocol.Welcome;
import com.team10.tetris.multi.MultiServer;
import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.net.ConnectionState;

/**
 * 다인 대전 첫 화면의 상태와 동작: 닉네임 입력 → 방 만들기(내 PC에 서버를 열고 방장으로 입장) 또는
 * 방 들어가기(방장 IP 입력). 서버가 입장을 허락하면 {@link Joined}로 대기실에 넘긴다. JavaFX에 의존하지 않는다.
 */
public final class MultiConnectFlow {

    /** 화면 단계. */
    public enum Step { CHOOSE, JOIN_INPUT, CONNECTING }

    /** 입장 완료. 이 콜백 안에서 대기실 핸들러를 설치해야 바로 뒤 목록 메시지를 놓치지 않는다. */
    @FunctionalInterface
    public interface Joined {
        /** @param server 방장이면 내가 연 서버, 손님이면 null */
        void joined(ConnectionChannel channel, int myId, MultiServer server);
    }

    static final String PORT_UNAVAILABLE = "방을 만들 수 없습니다. 이미 이 PC에서 다인 대전 방이 열려 있는지 확인하세요.";
    static final String CONNECT_FAILED = "접속하지 못했습니다. 방장 IP와 방이 열려 있는지, 같은 와이파이인지 확인하세요.";

    private final MultiConnector connector;
    private final RecentHosts recentHosts;
    private Step step = Step.CHOOSE;
    private String name = "";
    private String host = "";
    private String roomCode = "";
    private String notice = "";
    private boolean noticeIsError;
    private boolean hosting;
    private ConnectionChannel channel;
    private MultiServer server;
    private Runnable onChange = () -> { };
    private Joined onJoined = (channel, id, server) -> { };

    /** @param recentHosts 최근 접속 주소 저장소. 없으면 null */
    public MultiConnectFlow(MultiConnector connector, RecentHosts recentHosts) {
        this.connector = Objects.requireNonNull(connector);
        this.recentHosts = recentHosts;
    }

    public void setOnChange(Runnable onChange) {
        this.onChange = onChange == null ? () -> { } : onChange;
    }

    public void setOnJoined(Joined onJoined) {
        this.onJoined = Objects.requireNonNull(onJoined);
    }

    // ---- 조회 ----

    public Step step() {
        return step;
    }

    public String name() {
        return name;
    }

    public String host() {
        return host;
    }

    /** 방장 IP 입력칸의 아직 제출하지 않은 값을 기억한다. 화면이 가로↔세로로 다시 그려져도 입력이 남는다. */
    public void updateHostDraft(String draft) {
        if (step == Step.JOIN_INPUT) host = draft == null ? "" : draft;
    }

    /** 손님이 입력한 방 코드(앞뒤 공백 제외). */
    public String roomCode() {
        return roomCode;
    }

    /** 방 코드 입력칸의 값을 기억한다. 방장 화면에 보이는 숫자 6자리다. */
    public void setRoomCode(String code) {
        roomCode = code == null ? "" : code.strip();
    }

    public String notice() {
        return notice;
    }

    public boolean noticeIsError() {
        return noticeIsError;
    }

    /** 지금 방을 만드는 중인지(CONNECTING 단계에서 방장/손님 구분). */
    public boolean hosting() {
        return hosting;
    }

    public List<String> recentHosts() {
        return recentHosts == null ? List.of() : recentHosts.load();
    }

    /** 이전 화면에서 넘겨받은 안내(끊김 등). */
    public void showNotice(String message, boolean error) {
        setNotice(message, error);
        onChange.run();
    }

    // ---- 동작 ----

    /** 닉네임만 바꾼다(입력칸의 값을 기억). */
    public void setName(String name) {
        this.name = name == null ? "" : name;
    }

    /** 내 PC에 방을 만들고 방장으로 들어간다. */
    public void createRoom(String nickname) {
        if (step == Step.CONNECTING) return;
        setName(nickname);
        MultiServer opened;
        try {
            opened = connector.openServer();
        } catch (IOException e) {
            setNotice(PORT_UNAVAILABLE, true);
            onChange.run();
            return;
        }
        server = opened;
        hosting = true;
        attempt(connector.connect("127.0.0.1", opened.port()), opened.hostKey(), "");
    }

    /** 방 들어가기: IP 입력 단계로. */
    public void chooseJoin(String nickname) {
        if (step != Step.CHOOSE) return;
        setName(nickname);
        step = Step.JOIN_INPUT;
        setNotice("", false);
        onChange.run();
    }

    /** 방장 IP로 접속한다. */
    public void join(String input) {
        if (step != Step.JOIN_INPUT) return;
        host = input == null ? "" : input.strip();
        String normalized = P2pConnectFlow.normalizeHost(input);
        if (normalized == null) {
            setNotice(P2pConnectFlow.INVALID_ADDRESS, true);
            onChange.run();
            return;
        }
        host = normalized;
        hosting = false;
        attempt(connector.connect(normalized, connector.port()), 0, roomCode);
    }

    /** Esc·뒤로. 첫 화면에서 누르면 true(다인 대전을 떠남). */
    public boolean back() {
        switch (step) {
            case CONNECTING -> {
                cancel();
                step = hosting ? Step.CHOOSE : Step.JOIN_INPUT;
                setNotice("", false);
            }
            case JOIN_INPUT -> {
                step = Step.CHOOSE;
                setNotice("", false);
            }
            case CHOOSE -> {
                return true;
            }
        }
        onChange.run();
        return false;
    }

    // ---- 내부 ----

    private void attempt(ConnectionChannel opened, long hostKey, String code) {
        channel = opened;
        step = Step.CONNECTING;
        setNotice(hosting ? "방을 여는 중…" : "접속 중…", false);
        opened.setOnMessage(message -> {
            if (opened != channel) return;
            if (message instanceof Welcome welcome) {
                succeed(opened, welcome.yourId());
            } else if (message instanceof Rejected rejected) {
                fail(rejected.reason());
            }
        });
        opened.setOnStateChanged(state -> {
            if (opened == channel && state == ConnectionState.DISCONNECTED) fail(CONNECT_FAILED);
        });
        opened.send(new Join(name, hostKey, code));
        onChange.run();
        if (opened.state() == ConnectionState.DISCONNECTED && opened == channel) fail(CONNECT_FAILED);
    }

    private void succeed(ConnectionChannel joined, int myId) {
        MultiServer ownServer = hosting ? server : null;
        if (!hosting && recentHosts != null) recentHosts.remember(host);
        channel = null;
        server = null;
        step = hosting ? Step.CHOOSE : Step.JOIN_INPUT;
        setNotice("", false);
        onJoined.joined(joined, myId, ownServer);
    }

    private void fail(String reason) {
        cancel();
        step = hosting ? Step.CHOOSE : Step.JOIN_INPUT;
        setNotice(reason, true);
        onChange.run();
    }

    private void cancel() {
        ConnectionChannel closing = channel;
        channel = null;
        if (closing != null) {
            closing.setOnStateChanged(state -> { });
            closing.close();
        }
        if (server != null) {
            server.close();
            server = null;
        }
    }

    private void setNotice(String message, boolean error) {
        notice = message;
        noticeIsError = error;
    }

    /** 다인 대전 포트(안내 문구용). */
    public int port() {
        return connector.port() > 0 ? connector.port() : MultiProtocol.DEFAULT_PORT;
    }
}
