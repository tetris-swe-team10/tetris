package com.team10.tetris.server;

import static org.junit.jupiter.api.Assertions.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import com.team10.tetris.profile.*;
import com.team10.tetris.server.OnlineProtocol.*;

class OnlineProfileSyncTest {
    @TempDir Path dir;
    private static Account account(UUID id, int coins, Set<String> owned, String equipped) {
        return new Account(new PublicProfile(id, "가".repeat(12), owned, equipped), coins, 1000, 0, 0, 0, 0);
    }

    @Test void offlineCharacterPurchaseSurvivesLoginWithoutGrantingServerOwnership() throws Exception {
        var store = new LocalProfileStore(dir.resolve("profile.properties"));
        var local = store.load();
        store.save(new GuestProfile(local.id(), local.nickname(), Set.of("default", "annie"), "annie", null, 123));
        var credentials = new GuestCredentials(dir.resolve("credentials.properties"));
        var sync = new OnlineProfileSync(store, credentials); sync.authentication("server", "guest");
        UUID id = UUID.fromString(local.id()); var authoritative = account(id, 0, Set.of("default"), "default");
        sync.registered(new Registered(id, "test-token", authoritative));
        assertTrue(store.load().ownedSkins().contains("annie"));
        assertEquals(123, store.load().points());
        assertFalse(authoritative.profile().ownedSkins().contains("annie"), "Offline ownership never changes online authorization");
    }

    @Test void localIdSurvivesAndOnlyServerAssetsAreCached() throws Exception {
        var store = new LocalProfileStore(dir.resolve("profile.properties"));
        var credentials = new GuestCredentials(dir.resolve("credentials.properties"));
        GuestProfile local = store.load(); UUID id = UUID.fromString(local.id());
        store.save(new GuestProfile(local.id(), "offline", Set.of("default", "armin"), "armin", "other-server-token", 99999));
        var sync = new OnlineProfileSync(store, credentials);
        var register = assertInstanceOf(Register.class, sync.authentication("server-one", "new name"));
        assertEquals(id, register.installationId());
        sync.registered(new Registered(id, "issued-test-token", account(id, 0, Set.of("default"), "default")));
        assertEquals(99999, store.load().points(), "Offline points are not online coins");
        assertEquals(Set.of("default"), store.load().ownedSkins());
        assertEquals(id.toString(), store.load().id());
        assertFalse(store.load().toString().contains("issued-test-token"));
        var reopened = new LocalProfileStore(dir.resolve("profile.properties"));
        var restarted = new OnlineProfileSync(reopened, credentials);
        var login = assertInstanceOf(Login.class, restarted.authentication("server-one", "ignored"));
        assertEquals(id, login.id()); assertEquals("issued-test-token", login.token());
        restarted.update(account(id, 5, Set.of("default", "armin"), "armin"));
        assertEquals(99999, reopened.load().points()); assertEquals("armin", reopened.load().equippedSkin());
        assertInstanceOf(Register.class, restarted.authentication("server-two", "guest"), "Never reuse a different server's token");
        assertFalse(java.io.Serializable.class.isAssignableFrom(GuestProfile.class), "Secret-bearing local profile is not a wire object");
    }

    @Test void mismatchedIdsAreRejectedWithoutOverwritingEitherFile() throws Exception {
        var store = new LocalProfileStore(dir.resolve("profile.properties"));
        var credentials = new GuestCredentials(dir.resolve("credentials.properties"));
        UUID id = UUID.fromString(store.load().id()), other = UUID.randomUUID();
        var sync = new OnlineProfileSync(store, credentials); sync.authentication("server", "guest");
        sync.registered(new Registered(id, "test-token", account(id, 0, Set.of("default"), "default")));
        byte[] before = Files.readAllBytes(dir.resolve("profile.properties"));
        assertThrows(SecurityException.class, () -> sync.update(account(other, 999, Set.of("default"), "default")));
        assertThrows(SecurityException.class, () -> sync.registered(new Registered(other, "bad", account(other, 0, Set.of("default"), "default"))));
        assertArrayEquals(before, Files.readAllBytes(dir.resolve("profile.properties")));
        credentials.save("legacy-server", other, "legacy-token");
        assertThrows(IOException.class, () -> sync.authentication("legacy-server", "guest"));
        assertEquals(other, credentials.load("legacy-server").orElseThrow().id());
        assertEquals(id.toString(), store.load().id());
    }

    @Test void profileSaveFailureKeepsIssuedCredentialsForRetry() throws Exception {
        var disk = new LocalProfileStore(dir.resolve("profile.properties"));
        boolean[] fail = {false};
        ProfileStore store = new ProfileStore() {
            public GuestProfile load() { return disk.load(); }
            public void save(GuestProfile p) throws IOException { if (fail[0]) throw new IOException("disk unavailable"); disk.save(p); }
        };
        var credentials = new GuestCredentials(dir.resolve("credentials.properties"));
        var sync = new OnlineProfileSync(store, credentials); sync.authentication("server", "guest");
        UUID id = UUID.fromString(store.load().id()); fail[0] = true;
        var account = account(id, 12, Set.of("default"), "default");
        assertThrows(IOException.class, () -> sync.registered(new Registered(id, "test-token", account)));
        assertEquals("test-token", credentials.load("server").orElseThrow().token());
        assertEquals(0, store.load().points());
        fail[0] = false;
        var retry = new OnlineProfileSync(store, credentials);
        assertInstanceOf(Login.class, retry.authentication("server", "guest"));
        retry.update(account); assertEquals(0, store.load().points());
        assertEquals(account.profile().nickname(), store.load().nickname());
    }
}
