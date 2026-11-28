package com.team10.tetris.server;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AccountRepositoryTest {
    @TempDir Path dir;

    @Test void preContractFileKeepsIdTokenAssetsAndHistoryAfterUpgrade() throws Exception {
        Path file = dir.resolve("accounts.bin");
        try (var input = getClass().getResourceAsStream("/com/team10/tetris/server/accounts-v1.bin")) {
            Files.copy(Objects.requireNonNull(input), file);
        }
        byte[] original = Files.readAllBytes(file);
        UUID id = UUID.fromString("00000000-0000-0000-0000-000000000001");
        var repository = new AccountRepository(file);
        var account = repository.authenticate(id, "legacy-test-token");
        assertEquals(Set.of("default", "levi", "armin"), account.profile().ownedSkins());
        assertEquals("armin", account.profile().equippedSkin());
        assertEquals(20, account.coins()); assertEquals(1016, account.rating());
        assertEquals(1, account.rankedGames());
        assertArrayEquals(original, Files.readAllBytes(file.resolveSibling("accounts.bin.v1.bak")));
        repository.finish(UUID.fromString("00000000-0000-0000-0000-000000000002"), Map.of(id, 1), false);
        assertEquals(20, repository.get(id).coins(), "Completed match IDs survive migration");
        repository.rename(id, "가".repeat(12));
        var reopened = new AccountRepository(file).authenticate(id, "legacy-test-token");
        assertEquals("가".repeat(12), reopened.profile().nickname());
        assertEquals(20, reopened.coins());
    }

    @Test void authPurchaseEquipAndRestartPreserveServerOwnedData() throws Exception {
        Path file = dir.resolve("accounts.bin");
        var repository = new AccountRepository(file);
        var a = repository.register(UUID.randomUUID(), "one");
        var b = repository.register(UUID.randomUUID(), "two");
        assertThrows(SecurityException.class, () -> repository.authenticate(a.id(), b.token()));
        assertThrows(IllegalArgumentException.class, () -> repository.equip(a.id(), "armin"));
        assertThrows(IllegalArgumentException.class, () -> repository.buy(a.id(), "armin"));
        assertThrows(IllegalArgumentException.class, () -> repository.register(a.id(), "hijack"));
        UUID first = UUID.randomUUID();
        repository.finish(first, Map.of(a.id(), 1, b.id(), 2), true);
        repository.finish(first, Map.of(a.id(), 1, b.id(), 2), true);
        assertEquals(10, repository.get(a.id()).coins());
        assertEquals(1016, repository.get(a.id()).rating());
        assertEquals(984, repository.get(b.id()).rating());
        repository.finish(UUID.randomUUID(), Map.of(a.id(), 1, b.id(), 2), false);
        assertEquals(1016, repository.get(a.id()).rating(), "Friendly games do not change MMR");
        repository.buy(a.id(), "armin");
        assertEquals(0, repository.get(a.id()).coins());
        repository.buy(a.id(), "armin");
        assertEquals(0, repository.get(a.id()).coins(), "Repeated purchase is idempotent");
        repository.equip(a.id(), "armin");
        repository.rename(a.id(), "newName");
        var restored = new AccountRepository(file);
        assertEquals("armin", restored.authenticate(a.id(), a.token()).profile().equippedSkin());
        assertEquals("newName", restored.get(a.id()).profile().nickname());
        assertEquals(a.id(), restored.ranking(10).get(0).id());
        assertEquals(1, restored.get(a.id()).rankedGames());
    }

    @Test void failedSaveDoesNotChangeBalancesAndCorruptStoreIsNotOverwritten() throws Exception {
        Path file = dir.resolve("accounts.bin");
        var repository = new AccountRepository(file);
        var a = repository.register(UUID.randomUUID(), "one");
        Files.delete(file); Files.createDirectory(file); Files.writeString(file.resolve("blocker"), "keep");
        assertThrows(java.io.IOException.class, () -> repository.rename(a.id(), "changed"));
        assertEquals("one", repository.get(a.id()).profile().nickname());
        Path corrupt = dir.resolve("corrupt.bin"); Files.writeString(corrupt, "not a store");
        assertThrows(java.io.IOException.class, () -> new AccountRepository(corrupt));
        assertEquals("not a store", Files.readString(corrupt));
    }
}
