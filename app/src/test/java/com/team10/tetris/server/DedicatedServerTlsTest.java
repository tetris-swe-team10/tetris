package com.team10.tetris.server;

import static org.junit.jupiter.api.Assertions.*;
import java.net.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import com.team10.tetris.net.*;

@Timeout(60)
class DedicatedServerTlsTest {
    @TempDir Path dir;
    @Test void trustedTlsWorksAndWrongServerNameIsRejected() throws Exception {
        Path keyFile = dir.resolve("test.p12");
        String executable = System.getProperty("os.name").startsWith("Windows") ? "keytool.exe" : "keytool";
        Process keytool = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", executable).toString(),
                "-genkeypair", "-alias", "test", "-keyalg", "RSA", "-storetype", "PKCS12", "-keystore", keyFile.toString(),
                "-storepass", "test-password", "-dname", "CN=localhost", "-ext", "SAN=dns:localhost", "-validity", "2", "-noprompt")
                .redirectErrorStream(true).redirectOutput(dir.resolve("keytool.log").toFile()).start();
        if (!keytool.waitFor(30, TimeUnit.SECONDS)) { keytool.destroyForcibly(); fail("keytool timed out"); }
        assertEquals(0, keytool.exitValue());
        KeyStore keys = KeyStore.getInstance("PKCS12");
        try (var input = Files.newInputStream(keyFile)) { keys.load(input, "test-password".toCharArray()); }
        KeyManagerFactory km = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        km.init(keys, "test-password".toCharArray());
        TrustManagerFactory tm = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()); tm.init(keys);
        SSLContext context = SSLContext.getInstance("TLS"); context.init(km.getKeyManagers(), tm.getTrustManagers(), null);
        SSLContext previous = SSLContext.getDefault();
        ExecutorService callbacks = Executors.newSingleThreadExecutor();
        DedicatedServer server = null;
        OnlineClient good = null, bad = null;
        try {
            SSLContext.setDefault(context);
            server = DedicatedServer.open(new InetSocketAddress("127.0.0.1", 0), dir.resolve("accounts.bin"), true);
            List<NetMessage> received = new CopyOnWriteArrayList<>();
            good = OnlineClient.connect("localhost", server.port(), true, callbacks);
            good.onMessage(received::add);
            good.send(new OnlineProtocol.Register(UUID.randomUUID(), "TLS"));
            long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
            while (received.stream().noneMatch(OnlineProtocol.Registered.class::isInstance) && System.nanoTime() < until) Thread.sleep(10);
            assertTrue(received.stream().anyMatch(OnlineProtocol.Registered.class::isInstance));
            bad = OnlineClient.connect("127.0.0.1", server.port(), true, callbacks);
            until = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
            while (bad.state() != ConnectionState.DISCONNECTED && System.nanoTime() < until) Thread.sleep(10);
            assertEquals(ConnectionState.DISCONNECTED, bad.state(), "Certificate has localhost, not an IP SAN");
        } finally {
            if (good != null) good.close(); if (bad != null) bad.close(); if (server != null) server.close();
            callbacks.shutdown(); callbacks.awaitTermination(2, TimeUnit.SECONDS); SSLContext.setDefault(previous);
        }
    }
}
