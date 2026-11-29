package com.team10.tetris.server;

import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;

/** 예: --port 52012 --bind 127.0.0.1 --data ./server-data/accounts.bin [--tls] */
public final class ServerMain {
    private ServerMain() { }
    public static void main(String[] args) throws Exception {
        int port = DedicatedServer.DEFAULT_PORT;
        String bind = "127.0.0.1";
        Path data = Path.of("server-data", "accounts.bin");
        boolean tls = false;
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--tls")) { tls = true; continue; }
            if (i + 1 >= args.length) throw new IllegalArgumentException("Missing option value");
            switch (args[i]) {
                case "--port" -> port = Integer.parseInt(args[++i]);
                case "--bind" -> bind = args[++i];
                case "--data" -> data = Path.of(args[++i]);
                default -> throw new IllegalArgumentException("Unknown server option: " + args[i]);
            }
        }
        DedicatedServer server = DedicatedServer.open(new InetSocketAddress(bind, port), data, tls);
        Runtime.getRuntime().addShutdownHook(new Thread(server::close));
        System.out.println("Tetris server listening on " + bind + ":" + server.port() + " (TLS=" + tls + ")");
        new CountDownLatch(1).await();
    }
}
