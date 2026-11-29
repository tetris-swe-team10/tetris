package com.team10.tetris.net;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Objects;
import java.util.Queue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import javafx.application.Platform;

/**
 * TCP 소켓으로 상대 PC와 연결하는 {@link ConnectionChannel} 구현. (역할 B)
 *
 * <p>만드는 방법
 * <ul>
 *   <li>서버: {@link #listen(int)} — 포트를 열고 {@link ConnectionState#CONNECTING} 상태로 상대 접속을 기다린다.</li>
 *   <li>클라이언트: {@link #connect(String, int)} — 상대에게 접속을 시도한다.</li>
 * </ul>
 * 연결은 백그라운드 스레드에서 진행하므로 호출한 화면(FX 스레드)을 멈추지 않는다.
 * 연결되면 {@link ConnectionState#CONNECTED}, 접속 실패·상대 종료·통신 오류면 {@link ConnectionState#DISCONNECTED}가 된다.
 * DISCONNECTED는 끝 상태이며 다시 연결하려면 새 채널을 만든다.
 *
 * <p>스레드 구성
 * <ul>
 *   <li>연결·수신 스레드: 접속을 맺은 뒤 소켓에서 메시지를 읽는다.</li>
 *   <li>송신 스레드: {@link #send}가 넣은 메시지를 순서대로 보낸다. {@code send}는 기다리지 않고 바로 반환한다.
 *       연결되기 전에 보낸 메시지는 연결된 뒤 전송한다.</li>
 *   <li>메시지·상태 콜백은 생성 시 받은 실행기(기본 {@code Platform.runLater}, 즉 FX 스레드)에서
 *       {@link ConnectionChannel}의 전달 순서 계약대로 하나씩 호출한다.</li>
 * </ul>
 * FX 스레드에서 채널을 만든 직후 같은 흐름에서 핸들러를 등록하면 첫 상태 변화도 놓치지 않는다.
 *
 * <p>직렬화: 메시지는 Java 직렬화로 보낸다. 같은 객체를 다시 보내도 최신 내용이 가도록 메시지마다 스트림을 초기화한다.
 * 받는 쪽은 {@link #newStreamFilter()}로 우리 패키지와 기본 값·컬렉션 타입만 역직렬화하고, 그 밖의 타입이 오면 연결을 끊는다.
 * 보낸 뒤에 내용이 바뀌지 않는 메시지(record 등)만 보낸다.
 *
 * <p>연결 점검(D-013): 연결 후 {@link #PING_INTERVAL_MS}마다 핑을 보내고 상대는 자동으로 응답한다.
 * 핑/응답은 채널 안에서만 처리하며 핸들러에는 전달하지 않는다. 왕복 지연은 {@link #latencyMs()}로 제공한다.
 * 왕복이 {@link #LAG_THRESHOLD_MS}를 넘으면 {@link ConnectionState#LAGGING}, {@link #LAG_RECOVERY_COUNT}번 연속
 * 기준 이하이면 다시 {@link ConnectionState#CONNECTED}, {@link #NO_RESPONSE_TIMEOUT_MS} 동안 아무것도 받지 못하면
 * {@link ConnectionState#DISCONNECTED}가 된다. 판정 로직은 {@link ConnectionHealth}에 있다.
 */
public final class SocketConnectionChannel implements ConnectionChannel {

    /** 서버가 여는 기본 포트. 사용자는 IP만 입력한다. */
    public static final int DEFAULT_PORT = 52010;

    /** 클라이언트 접속·초기 인사(스트림 헤더 교환) 제한 시간. */
    public static final int DEFAULT_CONNECT_TIMEOUT_MS = 5_000;

    /** 메시지 하나의 최대 크기(바이트)와 객체 참조 수. */
    static final long MAX_MESSAGE_BYTES = 1_000_000;
    static final long MAX_MESSAGE_REFS = 100_000;

    private static final String TYPE_RULES =
            "maxdepth=32;maxarray=100000;com.team10.tetris.**;java.lang.*;java.util.*;!*";

    /**
     * 받을 수 있는 타입(우리 게임 클래스, java.lang 값 타입, java.util 컬렉션; 그 밖은 거부)과 메시지 하나의 크기·참조 상한.
     * 메시지마다 새 스트림을 여는 곳(테스트용 가짜 채널)에서 쓴다. 연결 동안 하나의 스트림을 계속 읽는 실제 채널은
     * 누적값이 쌓이므로 {@link #newStreamFilter()}를 쓴다.
     */
    static final ObjectInputFilter INPUT_FILTER = ObjectInputFilter.Config.createFilter(
            "maxbytes=" + MAX_MESSAGE_BYTES + ";maxrefs=" + MAX_MESSAGE_REFS + ";" + TYPE_RULES);

    /**
     * 연결 하나가 읽는 스트림용 필터. {@code ObjectInputFilter}의 바이트·참조 수는 스트림 전체의 누적값이라 그대로 상한을 걸면
     * 정상 대전도 오래 하면 끊긴다. 최상위 객체(depth 1)가 시작될 때의 값을 기준으로 삼아 <b>메시지 하나</b>의 증가량에만 상한을 건다.
     * 스트림 하나를 읽는 스레드 하나만 쓴다.
     *
     * <p><b>한계</b>: 문자열 한 개는 JDK가 필터를 부르지 않고 통째로 읽으므로, 한 메시지 안의 아주 긴 문자열은 <b>다 읽은 뒤</b> 다음 검사에서야
     * 거절된다(1MB 상한이 문자열을 읽는 도중에는 걸리지 않는다). 메모리를 쓰는 양은 문자열 한 개분(이 연결이 보내는 만큼)이며 이후 연결은 끊긴다.
     */
    static ObjectInputFilter newStreamFilter() {
        ObjectInputFilter types = ObjectInputFilter.Config.createFilter(TYPE_RULES);
        long[] start = new long[2]; // 현재 메시지가 시작될 때의 바이트·참조 누적값
        return info -> {
            // 문자열처럼 읽은 뒤에야 크기가 드러나는 내용은 다음 검사 때 잡히므로, 기준을 새로 잡기 전에 직전 메시지까지 먼저 확인한다.
            if (info.streamBytes() - start[0] > MAX_MESSAGE_BYTES || info.references() - start[1] > MAX_MESSAGE_REFS)
                return ObjectInputFilter.Status.REJECTED;
            if (info.depth() == 1 && info.serialClass() != null) {
                start[0] = info.streamBytes();
                start[1] = info.references();
            }
            return types.checkInput(info);
        };
    }

    /** 핑 주기 (D-013). */
    public static final long PING_INTERVAL_MS = 1_000;
    /** 왕복 지연이 이 값을 넘으면 랙 (D-013, 요구사항 P-5의 200ms). */
    public static final long LAG_THRESHOLD_MS = 200;
    /** 랙에서 정상으로 돌아오려면 연속으로 기준 이하여야 하는 횟수 (D-013). */
    public static final int LAG_RECOVERY_COUNT = 2;
    /** 이 시간 동안 아무것도 받지 못하면 끊김 (D-013). */
    public static final long NO_RESPONSE_TIMEOUT_MS = 5_000;

    private static final NetMessage STOP_WRITER = new NetMessage() { };

    private final Executor uiExecutor;
    private final ConnectionHealth.Settings healthSettings;
    private final ConnectionHealth health;
    private volatile ScheduledExecutorService healthCheck;
    private final Queue<NetMessage> inbox = new ConcurrentLinkedQueue<>();
    private boolean framed;
    private int outgoingLimit = Integer.MAX_VALUE;
    private final BlockingQueue<NetMessage> outbox = new LinkedBlockingQueue<>();
    private final Object stateLock = new Object();

    private volatile Consumer<NetMessage> onMessage;
    private volatile Consumer<ConnectionState> onStateChanged = state -> { };
    private volatile ConnectionState state = ConnectionState.CONNECTING;
    private volatile ServerSocket serverSocket;
    private volatile Socket socket;
    private boolean dispatching;

    private SocketConnectionChannel(Executor uiExecutor, ConnectionHealth.Settings healthSettings) {
        this.uiExecutor = Objects.requireNonNull(uiExecutor);
        this.healthSettings = Objects.requireNonNull(healthSettings);
        this.health = new ConnectionHealth(healthSettings);
    }

    /** 서버: {@code port}를 열고 접속을 기다린다. 콜백은 FX 스레드에서 호출한다. */
    public static SocketConnectionChannel listen(int port) throws IOException {
        return listen(port, Platform::runLater);
    }

    /**
     * 서버: {@code port}를 열고 접속을 기다린다. 포트를 열 수 없으면 바로 예외를 던진다.
     * 상대 한 명이 접속하면 더 이상 접속을 받지 않는다.
     *
     * @param port 0이면 비어 있는 포트를 자동 선택한다({@link #localPort()}로 확인)
     */
    public static SocketConnectionChannel listen(int port, Executor uiExecutor) throws IOException {
        return listen(port, uiExecutor, ConnectionHealth.Settings.DEFAULT);
    }

    /** 점검 기준을 바꿔 여는 서버. (테스트용) */
    static SocketConnectionChannel listen(int port, Executor uiExecutor, ConnectionHealth.Settings healthSettings)
            throws IOException {
        SocketConnectionChannel channel = new SocketConnectionChannel(uiExecutor, healthSettings);
        channel.serverSocket = new ServerSocket(port);
        channel.startThread("p2p-accept", channel::acceptAndRead);
        return channel;
    }

    /** 클라이언트: 기본 포트로 {@code host}에 접속한다. 콜백은 FX 스레드에서 호출한다. */
    public static SocketConnectionChannel connect(String host) {
        return connect(host, DEFAULT_PORT);
    }

    /** 클라이언트: {@code host:port}에 접속한다. 콜백은 FX 스레드에서 호출한다. */
    public static SocketConnectionChannel connect(String host, int port) {
        return connect(host, port, DEFAULT_CONNECT_TIMEOUT_MS, Platform::runLater);
    }

    /** 클라이언트: {@code host:port}에 접속한다. 실패하거나 {@code timeoutMs}를 넘기면 DISCONNECTED가 된다. */
    public static SocketConnectionChannel connect(String host, int port, int timeoutMs, Executor uiExecutor) {
        return connect(host, port, timeoutMs, uiExecutor, ConnectionHealth.Settings.DEFAULT);
    }

    /** 전용 서버용 TLS 접속. 표준 trustStore와 서버 이름 검증을 사용한다. */
    public static SocketConnectionChannel connectDedicated(String host, int port, int timeoutMs, boolean tls, Executor executor) {
        Objects.requireNonNull(host);
        if (timeoutMs <= 0) throw new IllegalArgumentException("timeoutMs must be positive");
        SocketConnectionChannel channel = new SocketConnectionChannel(executor, ConnectionHealth.Settings.DEFAULT);
        channel.framed = true;
        channel.outgoingLimit = 1024;
        channel.startThread("server-connect", () -> channel.connectAndRead(host, port, timeoutMs, tls));
        return channel;
    }

    /** 점검 기준을 바꿔 접속하는 클라이언트. (테스트용) */
    static SocketConnectionChannel connect(String host, int port, int timeoutMs, Executor uiExecutor,
            ConnectionHealth.Settings healthSettings) {
        Objects.requireNonNull(host);
        if (timeoutMs <= 0) throw new IllegalArgumentException("timeoutMs must be positive");
        SocketConnectionChannel channel = new SocketConnectionChannel(uiExecutor, healthSettings);
        channel.startThread("p2p-connect", () -> channel.connectAndRead(host, port, timeoutMs));
        return channel;
    }

    /**
     * 이미 접속을 받은 소켓을 채널로 감싼다. 여러 접속을 직접 받는 서버(다인 대전)가 접속마다 하나씩 만든다.
     * 1:1 서버·클라이언트와 같은 직렬화·입력 필터·연결 점검을 쓴다. 콜백은 {@code uiExecutor}에서 실행한다.
     */
    public static SocketConnectionChannel accepted(Socket accepted, Executor uiExecutor) {
        return accepted(accepted, uiExecutor, false);
    }

    public static SocketConnectionChannel acceptedDedicated(Socket accepted, Executor executor) {
        return accepted(accepted, executor, true);
    }

    private static SocketConnectionChannel accepted(Socket accepted, Executor uiExecutor, boolean framed) {
        Objects.requireNonNull(accepted);
        SocketConnectionChannel channel = new SocketConnectionChannel(uiExecutor, ConnectionHealth.Settings.DEFAULT);
        channel.framed = framed;
        if (framed) channel.outgoingLimit = 32;
        channel.socket = accepted;
        // 1:1 서버·클라이언트와 같은 인사(스트림 헤더 교환) 뒤에 통신을 시작한다. 인사에 실패하면 이 채널만 닫는다.
        channel.startThread("p2p-session", () -> channel.communicate(accepted));
        return channel;
    }

    /** 서버가 연 포트. 클라이언트이거나 이미 닫혔으면 -1. */
    public int localPort() {
        ServerSocket server = serverSocket;
        return server == null ? -1 : server.getLocalPort();
    }

    @Override
    public void send(NetMessage message) {
        Objects.requireNonNull(message);
        if (outbox.size() >= outgoingLimit) { close(); return; }
        if (state != ConnectionState.DISCONNECTED) outbox.add(message);
    }

    @Override
    public void setOnMessage(Consumer<NetMessage> handler) {
        onMessage = handler;
        uiExecutor.execute(this::drain);
    }

    @Override
    public void setOnStateChanged(Consumer<ConnectionState> handler) {
        onStateChanged = handler == null ? s -> { } : handler;
    }

    @Override
    public ConnectionState state() {
        return state;
    }

    /** 마지막으로 잰 왕복 지연(ms). 측정 전이면 -1. */
    @Override
    public long latencyMs() {
        return health.latencyMs();
    }

    @Override
    public void close() {
        changeState(ConnectionState.DISCONNECTED);
        ScheduledExecutorService check = healthCheck;
        if (check != null) check.shutdownNow();
        outbox.clear();
        outbox.add(STOP_WRITER);
        closeQuietly(serverSocket);
        closeQuietly(socket);
    }

    /** 핸들러가 없어 보관 중인 메시지 수. (테스트용) */
    int bufferedMessageCount() {
        return inbox.size();
    }

    /** 인사(핸드셰이크)에 성공한 접속 하나를 받을 때까지 기다린다. 잘못된 접속은 닫고 계속 기다린다. */
    private void acceptAndRead() {
        try (ServerSocket server = serverSocket) {
            while (state != ConnectionState.DISCONNECTED) {
                Socket accepted = server.accept();
                socket = accepted;
                Streams streams;
                try {
                    streams = handshake(accepted);
                } catch (IOException | RuntimeException e) {
                    closeQuietly(accepted);
                    continue;
                }
                serverSocket = null;
                server.close();
                communicate(accepted, streams);
                return;
            }
        } catch (IOException e) {
            close();
        }
    }

    private void connectAndRead(String host, int port, int timeoutMs) {
        connectAndRead(host, port, timeoutMs, false);
    }

    private void connectAndRead(String host, int port, int timeoutMs, boolean secure) {
        try {
            Socket created = secure ? javax.net.ssl.SSLSocketFactory.getDefault().createSocket() : new Socket();
            if (created instanceof javax.net.ssl.SSLSocket tls) {
                var parameters = tls.getSSLParameters();
                parameters.setEndpointIdentificationAlgorithm("HTTPS");
                tls.setSSLParameters(parameters);
            }
            socket = created;
            created.connect(new InetSocketAddress(host, port), timeoutMs);
            communicate(created);
        } catch (IOException | IllegalArgumentException e) {
            close();
        }
    }

    private record Streams(ObjectOutputStream out, ObjectInputStream in) { }

    private void communicate(Socket connected) {
        try {
            if (state == ConnectionState.DISCONNECTED) return;
            connected.setTcpNoDelay(true);
            connected.setSoTimeout(DEFAULT_CONNECT_TIMEOUT_MS);
            if (framed) communicateFramed(connected);
            else communicate(connected, handshake(connected));
        } catch (IOException | ClassNotFoundException | RuntimeException failure) {
            // 인사 실패는 이 접속만 닫으며, 기존 P2P 수신 경로의 재대기는 유지한다.
        } finally {
            close();
        }
    }

    /** 스트림 헤더를 주고받는다. 제한 시간 안에 올바른 헤더가 오지 않으면 예외를 던진다. */
    private static Streams handshake(Socket connected) throws IOException {
        connected.setTcpNoDelay(true);
        connected.setSoTimeout(DEFAULT_CONNECT_TIMEOUT_MS);
        // 양쪽 모두 출력 스트림 헤더를 먼저 보내야 상대의 입력 스트림 생성이 멈추지 않는다.
        ObjectOutputStream out = new ObjectOutputStream(new BufferedOutputStream(connected.getOutputStream()));
        out.flush();
        ObjectInputStream in = new ObjectInputStream(new BufferedInputStream(connected.getInputStream()));
        in.setObjectInputFilter(newStreamFilter());
        connected.setSoTimeout(0);
        return new Streams(out, in);
    }

    /** CONNECTED로 바꾼 뒤, 연결이 끝날 때까지 메시지를 읽는다. */
    private void communicate(Socket connected, Streams streams) {
        socket = connected;
        try {
            if (state == ConnectionState.DISCONNECTED) return;
            startThread("p2p-send", () -> writeLoop(streams.out()));
            changeState(ConnectionState.CONNECTED);
            startHealthCheck();
            readLoop(streams.in());
        } catch (IOException | ClassNotFoundException | RuntimeException e) {
            // 상대 종료, 통신 오류, 허용되지 않은 타입 모두 연결 종료로 처리한다.
        } finally {
            close();
        }
    }

    private void readLoop(ObjectInputStream in) throws IOException, ClassNotFoundException {
        while (state != ConnectionState.DISCONNECTED) {
            Object received = in.readObject();
            if (!(received instanceof NetMessage message)) {
                throw new IOException("NetMessage가 아닌 객체를 받았습니다: " + received.getClass().getName());
            }
            receive(message);
        }
    }

    private void receive(NetMessage message) {
            long now = System.nanoTime();
            if (message instanceof ConnectionHealth.Ping ping) {
                health.received(now);
                send(new ConnectionHealth.Pong(ping.sentNanos()));
            } else if (message instanceof ConnectionHealth.Pong pong) {
                health.pong(pong.sentNanos(), now);
                updateLagState();
            } else {
                if (framed && inbox.size() >= 32) { close(); return; }
                health.received(now);
                inbox.add(message);
                uiExecutor.execute(this::drain);
            }
    }

    private void communicateFramed(Socket connected) throws IOException, ClassNotFoundException {
        var out = new java.io.DataOutputStream(new BufferedOutputStream(connected.getOutputStream()));
        var in = new java.io.DataInputStream(new BufferedInputStream(connected.getInputStream()));
        out.writeInt(0x54545231); out.flush();
        if (in.readInt() != 0x54545231) throw new IOException("Not a compatible online server");
        connected.setSoTimeout(0);
        startThread("server-send", () -> {
            try {
                while (true) {
                    NetMessage message = outbox.take();
                    if (message == STOP_WRITER || state == ConnectionState.DISCONNECTED) return;
                    MessageFrame.write(out, message);
                }
            } catch (IOException | InterruptedException | RuntimeException failure) { close(); }
        });
        changeState(ConnectionState.CONNECTED); startHealthCheck();
        while (state != ConnectionState.DISCONNECTED) receive(MessageFrame.read(in));
    }

    /** 연결 후 주기적으로 핑을 보내고 랙·무응답을 점검한다. */
    private void startHealthCheck() {
        if (state == ConnectionState.DISCONNECTED) return;
        health.start(System.nanoTime());
        ScheduledExecutorService check = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "p2p-health");
            thread.setDaemon(true);
            return thread;
        });
        healthCheck = check;
        long every = healthSettings.checkEveryMs();
        check.scheduleAtFixedRate(this::checkHealth, 0, every, TimeUnit.MILLISECONDS);
        if (state == ConnectionState.DISCONNECTED) check.shutdownNow();
    }

    private void checkHealth() {
        if (state == ConnectionState.DISCONNECTED) return;
        long now = System.nanoTime();
        if (health.timedOut(now)) {
            close();
            return;
        }
        Long ping = health.tick(now);
        if (ping != null) send(new ConnectionHealth.Ping(ping));
        updateLagState();
    }

    private void updateLagState() {
        if (health.lagging()) {
            changeState(ConnectionState.LAGGING);
        } else if (state == ConnectionState.LAGGING) {
            changeState(ConnectionState.CONNECTED);
        }
    }

    private void writeLoop(ObjectOutputStream out) {
        try {
            while (true) {
                NetMessage message = outbox.take();
                if (message == STOP_WRITER || state == ConnectionState.DISCONNECTED) return;
                out.writeObject(message);
                out.reset();
                out.flush();
            }
        } catch (IOException | InterruptedException | RuntimeException e) {
            close();
        }
    }

    /** UI 실행기에서만 호출한다. 실행 중인 핸들러가 끝나면 다음 메시지를 그때의 핸들러에 넘긴다. */
    private void drain() {
        if (dispatching) return;
        dispatching = true;
        try {
            Consumer<NetMessage> handler;
            while ((handler = onMessage) != null && !inbox.isEmpty()) {
                handler.accept(inbox.poll());
            }
        } finally {
            dispatching = false;
        }
    }

    private void changeState(ConnectionState newState) {
        synchronized (stateLock) {
            if (state == newState || state == ConnectionState.DISCONNECTED) return;
            state = newState;
        }
        uiExecutor.execute(() -> onStateChanged.accept(newState));
    }

    private void startThread(String name, Runnable task) {
        Thread thread = new Thread(task, name);
        thread.setDaemon(true);
        thread.start();
    }

    private static void closeQuietly(AutoCloseable closeable) {
        if (closeable == null) return;
        try {
            closeable.close();
        } catch (Exception ignored) {
            // 닫는 중 오류는 이미 끊긴 상태이므로 무시한다.
        }
    }
}
