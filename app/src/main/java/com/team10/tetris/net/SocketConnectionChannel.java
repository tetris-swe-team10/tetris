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
import java.util.concurrent.LinkedBlockingQueue;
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
 * 받는 쪽은 {@link #INPUT_FILTER}로 우리 패키지와 기본 값·컬렉션 타입만 역직렬화하고, 그 밖의 타입이 오면 연결을 끊는다.
 * 보낸 뒤에 내용이 바뀌지 않는 메시지(record 등)만 보낸다.
 *
 * <p>지연 측정·랙 판정은 아직 없다. {@link #latencyMs()}는 -1을 반환한다.
 */
public final class SocketConnectionChannel implements ConnectionChannel {

    /** 서버가 여는 기본 포트. 사용자는 IP만 입력한다. */
    public static final int DEFAULT_PORT = 52010;

    /** 클라이언트 접속·초기 인사(스트림 헤더 교환) 제한 시간. */
    public static final int DEFAULT_CONNECT_TIMEOUT_MS = 5_000;

    /** 받을 수 있는 타입: 우리 게임 클래스, java.lang 값 타입, java.util 컬렉션. 그 밖은 거부한다. */
    static final ObjectInputFilter INPUT_FILTER = ObjectInputFilter.Config.createFilter(
            "maxdepth=32;maxarray=100000;com.team10.tetris.**;java.lang.*;java.util.*;!*");

    private static final NetMessage STOP_WRITER = new NetMessage() { };

    private final Executor uiExecutor;
    private final Queue<NetMessage> inbox = new ConcurrentLinkedQueue<>();
    private final BlockingQueue<NetMessage> outbox = new LinkedBlockingQueue<>();
    private final Object stateLock = new Object();

    private volatile Consumer<NetMessage> onMessage;
    private volatile Consumer<ConnectionState> onStateChanged = state -> { };
    private volatile ConnectionState state = ConnectionState.CONNECTING;
    private volatile ServerSocket serverSocket;
    private volatile Socket socket;
    private boolean dispatching;

    private SocketConnectionChannel(Executor uiExecutor) {
        this.uiExecutor = Objects.requireNonNull(uiExecutor);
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
        SocketConnectionChannel channel = new SocketConnectionChannel(uiExecutor);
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
        Objects.requireNonNull(host);
        if (timeoutMs <= 0) throw new IllegalArgumentException("timeoutMs must be positive");
        SocketConnectionChannel channel = new SocketConnectionChannel(uiExecutor);
        channel.startThread("p2p-connect", () -> channel.connectAndRead(host, port, timeoutMs));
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

    @Override
    public long latencyMs() {
        return -1;
    }

    @Override
    public void close() {
        changeState(ConnectionState.DISCONNECTED);
        outbox.clear();
        outbox.add(STOP_WRITER);
        closeQuietly(serverSocket);
        closeQuietly(socket);
    }

    /** 핸들러가 없어 보관 중인 메시지 수. (테스트용) */
    int bufferedMessageCount() {
        return inbox.size();
    }

    private void acceptAndRead() {
        try (ServerSocket server = serverSocket) {
            Socket accepted = server.accept();
            serverSocket = null;
            server.close();
            communicate(accepted);
        } catch (IOException e) {
            close();
        }
    }

    private void connectAndRead(String host, int port, int timeoutMs) {
        try {
            Socket created = new Socket();
            socket = created;
            created.connect(new InetSocketAddress(host, port), timeoutMs);
            communicate(created);
        } catch (IOException | IllegalArgumentException e) {
            close();
        }
    }

    /** 스트림을 준비하고 CONNECTED로 바꾼 뒤, 연결이 끝날 때까지 메시지를 읽는다. */
    private void communicate(Socket connected) {
        socket = connected;
        try {
            if (state == ConnectionState.DISCONNECTED) return;
            connected.setTcpNoDelay(true);
            connected.setSoTimeout(DEFAULT_CONNECT_TIMEOUT_MS);
            // 양쪽 모두 출력 스트림 헤더를 먼저 보내야 상대의 입력 스트림 생성이 멈추지 않는다.
            ObjectOutputStream out = new ObjectOutputStream(new BufferedOutputStream(connected.getOutputStream()));
            out.flush();
            ObjectInputStream in = new ObjectInputStream(new BufferedInputStream(connected.getInputStream()));
            in.setObjectInputFilter(INPUT_FILTER);
            connected.setSoTimeout(0);

            startThread("p2p-send", () -> writeLoop(out));
            changeState(ConnectionState.CONNECTED);
            readLoop(in);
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
            inbox.add(message);
            uiExecutor.execute(this::drain);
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
