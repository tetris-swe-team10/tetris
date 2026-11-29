package com.team10.tetris.server;

import java.io.IOException;
import java.net.*;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.*;
import com.team10.tetris.net.*;
import com.team10.tetris.server.OnlineProtocol.*;

/** GUI·플레이어 PC와 독립된 TCP 서버. 방과 계정 변경은 단일 서버 실행기에서 처리한다. */
public final class DedicatedServer implements AutoCloseable {
    public static final int DEFAULT_PORT = 52012;
    private final ServerSocket listener;
    private final AccountRepository accounts;
    private volatile Thread loopThread;
    private final ScheduledExecutorService loop = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "online-server"); thread.setDaemon(true); loopThread = thread; return thread;
    });
    private final Set<Session> sessions = new HashSet<>();
    private final Map<UUID, Session> loggedIn = new HashMap<>();
    private final Map<String, ServerRoom> rooms = new LinkedHashMap<>();
    private final SecureRandom random = new SecureRandom();
    private volatile boolean closed;

    private DedicatedServer(ServerSocket socket, AccountRepository accounts) {
        listener = socket; this.accounts = accounts;
        long[] previous = {System.nanoTime()};
        loop.scheduleAtFixedRate(() -> {
            long now = System.nanoTime();
            int elapsed = (int) Math.min(1000, TimeUnit.NANOSECONDS.toMillis(now - previous[0]));
            previous[0] = now;
            try {
                for (ServerRoom room : List.copyOf(rooms.values())) room.advance(elapsed);
                rooms.values().removeIf(ServerRoom::empty);
                for (Session session : List.copyOf(sessions))
                    if (session.id == null && now - session.createdAt > TimeUnit.SECONDS.toNanos(10)) session.channel.close();
            } catch (RuntimeException failure) { System.err.println("Server tick failed: " + failure.getClass().getSimpleName()); }
        }, 50, 50, TimeUnit.MILLISECONDS);
        Thread accept = new Thread(this::accept, "online-accept"); accept.setDaemon(true); accept.start();
    }

    public static DedicatedServer open(int port, Path accountFile) throws IOException {
        return open(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), accountFile, false);
    }

    /** 외부 인터페이스는 토큰이 평문으로 노출되지 않도록 TLS를 요구한다. */
    public static DedicatedServer open(InetSocketAddress address, Path accountFile, boolean tls) throws IOException {
        if (address.isUnresolved()) throw new IllegalArgumentException("Unresolved server address");
        if (!address.getAddress().isLoopbackAddress() && !tls)
            throw new IllegalArgumentException("External binding requires TLS");
        AccountRepository accounts = new AccountRepository(accountFile);
        ServerSocket socket = tls ? javax.net.ssl.SSLServerSocketFactory.getDefault().createServerSocket() : new ServerSocket();
        try { socket.bind(address); return new DedicatedServer(socket, accounts); }
        catch (IOException | RuntimeException failure) { socket.close(); throw failure; }
    }

    private void accept() {
        try {
            while (!closed) {
                Socket socket = listener.accept();
                try { loop.execute(() -> {
                    if (closed || sessions.size() >= 32) { try { socket.close(); } catch (IOException ignored) { } return; }
                    var channel = SocketConnectionChannel.acceptedDedicated(socket, this::execute);
                    Session session = new Session(channel); sessions.add(session);
                    channel.setOnMessage(session::receive);
                    channel.setOnStateChanged(state -> { if (state == ConnectionState.DISCONNECTED) session.disconnect(); });
                    if (channel.state() == ConnectionState.DISCONNECTED) session.disconnect();
                }); } catch (RejectedExecutionException stopped) { socket.close(); }
            }
        } catch (IOException failure) { if (!closed) close(); }
    }

    private void execute(Runnable action) {
        try { loop.execute(action); } catch (RejectedExecutionException ignored) { }
    }
    public int port() { return listener.getLocalPort(); }
    public boolean closed() { return closed; }
    @Override public void close() {
        if (closed) return;
        closed = true;
        try { listener.close(); } catch (IOException ignored) { }
        execute(() -> {
            for (Session session : List.copyOf(sessions)) session.channel.close();
            sessions.clear(); loggedIn.clear(); rooms.clear();
        });
        loop.shutdown();
        if (Thread.currentThread() != loopThread) {
            try { loop.awaitTermination(5, TimeUnit.SECONDS); }
            catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
        }
    }

    private String newCode() {
        String alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        String code;
        do {
            StringBuilder value = new StringBuilder();
            for (int i = 0; i < 6; i++) value.append(alphabet.charAt(random.nextInt(alphabet.length())));
            code = value.toString();
        } while (rooms.containsKey(code));
        return code;
    }

    private final class Session {
        final ConnectionChannel channel;
        final long createdAt = System.nanoTime();
        UUID id;
        ServerRoom room;
        long rateWindow = System.nanoTime();
        int requests;
        Session(ConnectionChannel channel) { this.channel = channel; }

        void receive(NetMessage message) {
            try {
                long now = System.nanoTime();
                if (now - rateWindow >= TimeUnit.SECONDS.toNanos(1)) { rateWindow = now; requests = 0; }
                if (++requests > 120) { channel.close(); return; }
                if (message instanceof Register register) {
                    if (id != null) throw new IllegalStateException("Already logged in");
                    Registered registered = accounts.register(register.installationId(), register.nickname());
                    id = registered.id(); loggedIn.put(id, this); channel.send(registered); sendCatalog(); return;
                }
                if (message instanceof Login login) {
                    if (id != null) throw new IllegalStateException("Already logged in");
                    Account account = accounts.authenticate(login.id(), login.token());
                    if (loggedIn.containsKey(login.id())) throw new IllegalStateException("Guest already online");
                    id = login.id(); loggedIn.put(id, this); channel.send(new Profile(account)); sendCatalog(); return;
                }
                if (id == null) throw new SecurityException("Login required");
                if (message instanceof GetProfile) channel.send(new Profile(accounts.get(id)));
                else if (message instanceof Rename rename) {
                    if (room != null) throw new IllegalStateException("Leave the room before renaming");
                    channel.send(new Profile(accounts.rename(id, rename.nickname())));
                } else if (message instanceof BuySkin buy) channel.send(new Profile(accounts.buy(id, buy.skinId())));
                else if (message instanceof EquipSkin equip) channel.send(new Profile(accounts.equip(id, equip.skinId())));
                else if (message instanceof Leaderboard board) channel.send(new Ranking(accounts.ranking(board.limit())));
                else if (message instanceof ListRooms) channel.send(new Rooms(rooms.values().stream().map(ServerRoom::info).toList()));
                else if (message instanceof CreateRoom create) {
                    if (room != null) throw new IllegalStateException("Already in a room");
                    if (rooms.size() >= 8) throw new IllegalStateException("Server room limit reached");
                    String title = Objects.requireNonNull(create.title()).strip();
                    if (title.isEmpty() || title.length() > 30) throw new IllegalArgumentException("Room title: 1..30 characters");
                    ServerRoom created = new ServerRoom(newCode(), title, create.mode(), create.config(), accounts);
                    created.join(id, channel::send); rooms.put(created.code, created); room = created;
                } else if (message instanceof JoinRoom join) {
                    if (room != null) throw new IllegalStateException("Already in a room");
                    String code = Objects.requireNonNull(join.code()).strip().toUpperCase(Locale.ROOT);
                    ServerRoom target = rooms.get(code);
                    if (target == null) throw new RequestFailure("ROOM_NOT_FOUND", "방 코드가 없거나 만료됐습니다.");
                    target.join(id, channel::send); room = target;
                } else if (message instanceof LeaveRoom) { leave(); channel.send(new LeftRoom()); }
                else if (message instanceof Ready ready) requireRoom().ready(id, ready.value());
                else if (message instanceof Start) requireRoom().start(id);
                else if (message instanceof Play play) requireRoom().play(id, play.command());
                else if (message instanceof com.team10.tetris.multi.RoomChat.Send chat) requireRoom().chat(id, chat);
                else if (message instanceof Rematch rematch) requireRoom().rematch(id, rematch.agree());
                else throw new IllegalArgumentException("Unsupported server message");
            } catch (RequestFailure invalid) { channel.send(new OnlineProtocol.Error(invalid.code, invalid.getMessage())); }
            catch (SecurityException denied) { channel.send(new OnlineProtocol.Error("AUTH_REQUIRED", denied.getMessage())); }
            catch (IllegalArgumentException | IllegalStateException | NullPointerException invalid) {
                channel.send(new OnlineProtocol.Error("INVALID_REQUEST", Objects.toString(invalid.getMessage(), "Invalid request")));
            } catch (IOException failure) { channel.send(new OnlineProtocol.Error("STORE_FAILED", "Account save failed")); }
        }
        void sendCatalog() { channel.send(new Catalog(AccountRepository.SKINS)); }
        ServerRoom requireRoom() { if (room == null) throw new IllegalStateException("Join a room first"); return room; }
        void leave() {
            ServerRoom previous = room; room = null;
            if (previous != null) { previous.leave(id); if (previous.empty()) rooms.remove(previous.code); }
        }
        void disconnect() { leave(); sessions.remove(this); if (id != null) loggedIn.remove(id, this); }
    }
}
