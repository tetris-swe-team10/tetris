package com.team10.tetris.server;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AccountRepositoryTest {
    @TempDir Path dir;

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
