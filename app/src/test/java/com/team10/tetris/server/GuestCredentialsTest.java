package com.team10.tetris.server;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GuestCredentialsTest {
    @TempDir Path dir;
    @Test void serverCredentialsPersistSeparatelyAndNeverPrintTokens() throws Exception {
        Path file = dir.resolve("credentials.properties");
        var store = new GuestCredentials(file);
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        assertTrue(store.load("a").isEmpty());
        store.save("a", a, "secret-a"); store.save("b", b, "secret-b");
        var restored = new GuestCredentials(file);
        assertEquals(a, restored.load("a").orElseThrow().id());
        assertEquals("secret-b", restored.load("b").orElseThrow().token());
        assertFalse(restored.load("a").orElseThrow().toString().contains("secret-a"));
        assertFalse(new OnlineProtocol.Login(a, "secret-a").toString().contains("secret-a"));
        Files.writeString(file, "a.id=invalid\na.token=secret-a\n");
        assertThrows(java.io.IOException.class, () -> restored.load("a"));
    }
}
