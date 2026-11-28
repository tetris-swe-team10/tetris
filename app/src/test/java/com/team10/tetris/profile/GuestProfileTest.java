package com.team10.tetris.profile;

import static org.junit.jupiter.api.Assertions.*;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GuestProfileTest {
    @Test void immutableProfileRequiresAnOwnedSkinAndBoundedNickname() {
        UUID id = UUID.randomUUID();
        GuestProfile profile = new GuestProfile(id, " Guest ", Set.of("levi"), "levi");
        assertEquals("Guest", profile.nickname());
        assertThrows(UnsupportedOperationException.class, () -> profile.ownedSkins().add("armin"));
        assertThrows(IllegalArgumentException.class, () -> new GuestProfile(id, "", Set.of("levi"), "levi"));
        assertThrows(IllegalArgumentException.class, () -> new GuestProfile(id, "Guest", Set.of("levi"), "armin"));
    }
}
