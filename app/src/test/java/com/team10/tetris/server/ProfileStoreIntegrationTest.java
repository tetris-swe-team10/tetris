package com.team10.tetris.server;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import com.team10.tetris.net.*;
import com.team10.tetris.profile.*;
import com.team10.tetris.server.OnlineProtocol.*;

@Timeout(30)
class ProfileStoreIntegrationTest {
    @TempDir Path dir;
    private static void await(BooleanSupplier condition) throws Exception {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
        while (!condition.getAsBoolean()) { if (System.nanoTime() > until) fail("Server profile response timed out"); Thread.sleep(10); }
    }

    @Test void tcpPurchaseEquipAndServerRestartUseTheSameLocalIdentity() throws Exception {
        Path profileFile = dir.resolve("profile.properties"), accountFile = dir.resolve("accounts.bin");
        var local = new LocalProfileStore(profileFile);
        local.save(local.load().withPoints(12345));
        UUID id = UUID.fromString(local.load().id());
        var repository = new AccountRepository(accountFile);
        Registered registered = repository.register(id, "local");
        UUID peer = repository.register(UUID.randomUUID(), "peer").id();
        repository.finish(UUID.randomUUID(), Map.of(id, 1, peer, 2), false);
        repository.finish(UUID.randomUUID(), Map.of(id, 1, peer, 2), false);
        var credentials = new GuestCredentials(dir.resolve("credentials.properties"));
        credentials.save("server", id, registered.token());
        ExecutorService callbacks = Executors.newSingleThreadExecutor();
        List<Throwable> errors = new CopyOnWriteArrayList<>();
        try {
            for (int attempt = 0; attempt < 2; attempt++) {
                var disk = new LocalProfileStore(profileFile);
                var sync = new OnlineProfileSync(disk, credentials);
                var authentication = sync.authentication("server", "local");
                List<Account> received = new CopyOnWriteArrayList<>();
                try (var server = DedicatedServer.open(0, accountFile);
                     var client = OnlineClient.connect("127.0.0.1", server.port(), false, callbacks)) {
                    client.onMessage(message -> {
                        try {
                            if (message instanceof Profile p) { sync.update(p.account()); received.add(p.account()); }
                            else if (message instanceof OnlineProtocol.Error error) errors.add(new AssertionError(error));
                        } catch (Exception failure) { errors.add(failure); }
                    });
                    client.send(authentication); await(() -> !received.isEmpty() || !errors.isEmpty());
                    assertTrue(errors.isEmpty(), errors.toString());
                    if (attempt == 0) {
                        assertEquals(20, received.get(0).coins());
                        client.send(new BuySkin("armin"));
                        await(() -> received.stream().anyMatch(a -> a.profile().ownedSkins().contains("armin")) || !errors.isEmpty());
                        client.send(new EquipSkin("armin"));
                        await(() -> received.stream().anyMatch(a -> a.profile().equippedSkin().equals("armin")) || !errors.isEmpty());
                    }
                    assertTrue(errors.isEmpty(), errors.toString());
                    var restored = new LocalProfileStore(profileFile).load();
                    assertEquals(id.toString(), restored.id());
                    assertEquals("armin", restored.equippedSkin()); assertEquals(12345, restored.points());
                    assertEquals(0, received.get(received.size() - 1).coins());
                    assertEquals(registered.token(), restored.serverToken());
                    assertFalse(received.toString().contains(registered.token()));
                }
            }
        } finally { callbacks.shutdown(); callbacks.awaitTermination(3, TimeUnit.SECONDS); }
    }
}
