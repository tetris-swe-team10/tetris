package com.team10.tetris.screen.p2p;

import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.regex.Pattern;

import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.net.ConnectionState;
import com.team10.tetris.net.P2pRole;
import com.team10.tetris.net.SocketConnectionChannel;

/**
 * P2P 대전 진입부터 연결 완료까지의 상태 흐름. 화면({@link P2pConnectScreen})과 분리해 JavaFX 없이 테스트한다.
 *
 * <p>모든 메서드와 채널 콜백은 한 스레드(FX 스레드)에서 호출한다고 가정한다.
 * 화면은 {@link #setOnChange}로 바뀐 상태를 받아 다시 그린다.
 */
public final class P2pConnectFlow {

    /** 지금 보여 줄 단계. */
    public enum Step {
        /** P2P 첫 화면: 서버/클라이언트 선택 */
        CHOOSE,
        /** 서버: 상대 접속을 기다리는 중 */
        HOSTING,
        /** 클라이언트: IP 입력 */
        CLIENT_INPUT,
        /** 클라이언트: 접속 시도 중 */
        CONNECTING,
        /** 연결 완료 */
        CONNECTED
    }

    static final String PORT_UNAVAILABLE = "서버를 열 수 없습니다. 이미 다른 서버가 실행 중인지 확인하세요.";
    static final String INVALID_ADDRESS = "IP 주소 형식이 올바르지 않습니다. 예: 192.168.0.12";
    static final String CONNECT_FAILED = "접속하지 못했습니다. 주소와 서버 실행 여부, 같은 와이파이인지 확인하세요.";
    static final String CONNECTION_LOST = "상대와의 연결이 끊겼습니다.";
    static final String DISCONNECTED_BY_ME = "연결을 끊었습니다.";

    private static final Pattern IPV4 = Pattern.compile(
            "((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)");

    private final P2pConnector connector;
    private Step step = Step.CHOOSE;
    private String notice = "";
    private boolean noticeIsError;
    private ConnectionChannel channel;
    private P2pRole role;
    private String host = "";
    private final RecentHosts recentHosts;
    private List<String> recent;
    private Runnable onChange = () -> { };
    private BiConsumer<ConnectionChannel, P2pRole> onConnected = (connected, connectedRole) -> { };

    /** 최근 접속 주소를 저장하지 않는 흐름. */
    public P2pConnectFlow(P2pConnector connector) {
        this(connector, null);
    }

    /** @param recentHosts 최근 접속 주소 저장소. null이면 저장하지 않는다. */
    public P2pConnectFlow(P2pConnector connector, RecentHosts recentHosts) {
        this.connector = Objects.requireNonNull(connector);
        this.recentHosts = recentHosts;
        this.recent = recentHosts == null ? List.of() : recentHosts.load();
    }

    /** 최근 접속한 서버 주소, 최신순. */
    public List<String> recentHosts() {
        return recent;
    }

    public void setOnChange(Runnable onChange) {
        this.onChange = onChange == null ? () -> { } : onChange;
    }

    /** 연결 완료 시 호출. 대기실 화면이 생기면 여기서 채널을 넘겨받는다. */
    public void setOnConnected(BiConsumer<ConnectionChannel, P2pRole> onConnected) {
        this.onConnected = onConnected == null ? (connected, connectedRole) -> { } : onConnected;
    }

    /** 첫 화면에 안내를 띄운다. 대기실·게임에서 돌아왔을 때(끊김 등) 쓴다. */
    public void showNotice(String message, boolean error) {
        closeChannel();
        role = null;
        moveTo(Step.CHOOSE, message == null ? "" : message, error);
    }

    /** 서버로 열고 상대를 기다린다. */
    public void openServer() {
        closeChannel();
        try {
            ConnectionChannel opened = connector.listen();
            role = P2pRole.SERVER;
            watch(opened);
            moveTo(Step.HOSTING, "", false);
            catchUp(opened);
        } catch (IOException | RuntimeException e) {
            role = null;
            moveTo(Step.CHOOSE, PORT_UNAVAILABLE, true);
        }
    }

    /** 클라이언트 IP 입력 단계로 간다. 입력한 적이 없으면 가장 최근 접속 주소를 미리 채운다. */
    public void chooseClient() {
        closeChannel();
        role = null;
        if (host.isEmpty() && !recent.isEmpty()) host = recent.get(0);
        moveTo(Step.CLIENT_INPUT, "", false);
    }

    /** 입력한 주소로 접속을 시도한다. 형식이 틀리면 입력 단계에 머물며 오류를 보여 준다. */
    public void connect(String input) {
        String normalized = normalizeHost(input);
        if (normalized == null) {
            host = input == null ? "" : input.strip();
            moveTo(Step.CLIENT_INPUT, INVALID_ADDRESS, true);
            return;
        }
        closeChannel();
        host = normalized;
        role = P2pRole.CLIENT;
        ConnectionChannel opened = connector.connect(normalized);
        watch(opened);
        moveTo(Step.CONNECTING, normalized + "에 접속 중…", false);
        catchUp(opened);
    }

    /**
     * 뒤로 가기(Esc·취소·뒤로 버튼).
     *
     * @return P2P 화면을 떠나 시작 메뉴로 가야 하면 true
     */
    public boolean back() {
        switch (step) {
            case CHOOSE -> {
                closeChannel();
                return true;
            }
            case CONNECTING -> {
                closeChannel();
                moveTo(Step.CLIENT_INPUT, "", false);
            }
            case CONNECTED -> disconnect();
            default -> {
                closeChannel();
                role = null;
                moveTo(Step.CHOOSE, "", false);
            }
        }
        return false;
    }

    /** 연결 완료 상태에서 연결을 끊고 첫 화면으로 간다. */
    public void disconnect() {
        closeChannel();
        role = null;
        moveTo(Step.CHOOSE, DISCONNECTED_BY_ME, false);
    }

    /** P2P 화면을 완전히 떠날 때 열린 채널을 닫는다. */
    public void close() {
        closeChannel();
    }

    public Step step() {
        return step;
    }

    /** 화면에 보여 줄 안내·오류 문구. 없으면 빈 문자열. */
    public String notice() {
        return notice;
    }

    public boolean noticeIsError() {
        return noticeIsError;
    }

    /** 마지막으로 입력·접속한 서버 주소. */
    public String host() {
        return host;
    }

    /** 화면을 다시 그려도 아직 접속하지 않은 IP 초안을 유지한다. */
    public void updateHostDraft(String draft) {
        if (step == Step.CLIENT_INPUT) host = draft == null ? "" : draft;
    }

    /** 내 역할. 서버를 열었거나 접속을 시작한 뒤에만 값이 있다. */
    public P2pRole role() {
        return role;
    }

    /** 현재 열려 있는 채널. 없으면 null. */
    public ConnectionChannel channel() {
        return channel;
    }

    /** 서버가 실제로 연 포트. 서버가 아니거나 알 수 없으면 기본 포트. */
    public int hostingPort() {
        if (channel instanceof SocketConnectionChannel socket && socket.localPort() > 0) return socket.localPort();
        return SocketConnectionChannel.DEFAULT_PORT;
    }

    /** 앞뒤 공백을 지운 IPv4 주소 또는 localhost. 형식이 틀리면 null. */
    static String normalizeHost(String input) {
        if (input == null) return null;
        String value = input.strip();
        if (value.equalsIgnoreCase("localhost")) return "localhost";
        return IPV4.matcher(value).matches() ? value : null;
    }

    private void watch(ConnectionChannel opened) {
        channel = opened;
        opened.setOnStateChanged(state -> {
            if (opened == channel) onState(state);
        });
    }

    /** 핸들러를 등록하기 전에 이미 상태가 바뀌었으면 지금 반영한다. 같은 변화가 콜백으로 다시 와도 무시된다. */
    private void catchUp(ConnectionChannel opened) {
        if (opened == channel && opened.state() != ConnectionState.CONNECTING) onState(opened.state());
    }

    private void onState(ConnectionState state) {
        switch (state) {
            case CONNECTED -> {
                if (step == Step.CONNECTED) return;
                // 접속에 성공한 서버 주소만 최근 목록에 남긴다 (P-8).
                if (role == P2pRole.CLIENT && recentHosts != null) recent = recentHosts.remember(host);
                moveTo(Step.CONNECTED, "", false);
                onConnected.accept(channel, role);
            }
            case DISCONNECTED -> {
                Step before = step;
                closeChannel();
                if (before == Step.CONNECTING) {
                    moveTo(Step.CLIENT_INPUT, CONNECT_FAILED, true);
                } else {
                    role = null;
                    moveTo(Step.CHOOSE, CONNECTION_LOST, true);
                }
            }
            default -> { }
        }
    }

    private void closeChannel() {
        ConnectionChannel old = channel;
        channel = null;
        if (old != null) old.close();
    }

    private void moveTo(Step next, String message, boolean error) {
        step = next;
        notice = message;
        noticeIsError = error;
        onChange.run();
    }
}
