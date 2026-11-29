package com.team10.tetris.server;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import com.team10.tetris.server.OnlineProtocol.PublicProfile;

class PublicProfileTest {
    @Test void nicknameMatchesClaudeAndPublicDataHasNoToken() {
        UUID id = UUID.randomUUID();
        var profile = new PublicProfile(id, "  가나\t다라  ", Set.of("default"), "default");
        assertEquals("가나다라", profile.nickname());
        assertEquals("가".repeat(12), new PublicProfile(id, "가".repeat(12), Set.of("default"), "default").nickname());
        assertThrows(IllegalArgumentException.class, () -> new PublicProfile(id, "가".repeat(13), Set.of("default"), "default"));
        assertThrows(IllegalArgumentException.class, () -> new PublicProfile(id, "guest", Set.of("levi"), "levi"));
        assertThrows(IllegalArgumentException.class, () -> new PublicProfile(id, "guest", Set.of("default"), "armin"));
        assertTrue(Arrays.stream(PublicProfile.class.getRecordComponents()).noneMatch(c -> c.getName().toLowerCase().contains("token")));
    }
}
