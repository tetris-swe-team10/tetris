package com.team10.tetris.multi;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import com.team10.tetris.net.*;

class RoomChatTest {
    @Test void remoteAddressIsForwardedThroughTheRoomChatChannel() {
        var raw = new FakeConnectionChannel();
        var chat = new RoomChatSession(raw);
        assertEquals("", chat.remoteAddress());
        raw.setRemoteAddress("192.168.0.42");
        assertEquals("192.168.0.42", chat.remoteAddress());
    }
    @Test void validatesTextEmojiAliasesAndSharedCooldown() {
        var limiter = new RoomChat.Limiter();
        assertThrows(RoomChat.Rejected.class, () -> limiter.accept(new RoomChat.Send(null, null), 0));
        assertThrows(RoomChat.Rejected.class, () -> limiter.accept(new RoomChat.Send("a".repeat(101), null), 0));
        assertEquals("안녕", limiter.accept(new RoomChat.Send(" \n안\t녕\r ", null), 0).text());
        assertEquals("CHAT_TOO_FAST", assertThrows(RoomChat.Rejected.class,
                () -> limiter.accept(new RoomChat.Send(null, "FIRE"), 999_999_999)).code);
        String[] input = {"THUMBS_UP", "BOOM", "CRY", "SMILE", "FIRE", "QUESTION"};
        String[] output = {"thumbs_up", "thumbs_down", "cry", "laugh", "fire", "question"};
        for (int i = 0; i < input.length; i++)
            assertEquals(output[i], limiter.accept(new RoomChat.Send(null, input[i]), (i + 1L) * 1_000_000_000).emoji());
        assertThrows(RoomChat.Rejected.class, () -> limiter.accept(new RoomChat.Send(null, "file:///private.png"), 8_000_000_000L));
        assertThrows(RoomChat.Rejected.class, () -> limiter.accept(new RoomChat.Send("text", "fire"), 8_000_000_000L));
    }

    @Test void sessionKeepsHistoryAcrossHandlersMutesOthersAndBoundsMemory() {
        var link = new LinkedFakeChannels();
        var session = new RoomChatSession(link.client()); session.enterRoom("one", 1);
        List<NetMessage> game = new ArrayList<>();
        link.server().send(new MultiProtocol.SetReady(true));
        session.setOnMessage(game::add);
        assertEquals(1, game.size());
        var event = new RoomChat.Event(1, 2, "peer", "hello", null);
        link.server().send(event); link.server().send(event);
        assertEquals(1, session.entries().size());
        session.setOnMessage(message -> {});
        session.setMuted(true);
        link.server().send(new RoomChat.Event(2, 2, "peer", "hidden", null));
        link.server().send(new RoomChat.Event(3, 1, "me", "visible", null));
        assertEquals(2, session.entries().size());
        session.setMuted(false);
        for (int i = 4; i <= 110; i++) link.server().send(new RoomChat.Event(i, 2, "peer", "hello", null));
        assertEquals(100, session.entries().size());
        session.enterRoom("two", 1); assertTrue(session.entries().isEmpty());
        link.server().send(new RoomChat.Event(1000, 2, "peer", "x".repeat(101), null));
        link.server().send(new RoomChat.Event(1001, 2, "peer", null, "file.png"));
        assertTrue(session.entries().isEmpty());
        link.server().send(new RoomChat.Event(1, 2, "peer", "valid", null));
        assertEquals(1, session.entries().size(), "Invalid content must not poison the receive sequence");
        link.server().send(new RoomChat.Failure("CHAT_TOO_FAST", "wait"));
        assertEquals("CHAT_TOO_FAST", session.failure().orElseThrow().code());
        session.clear(); assertTrue(session.failure().isEmpty());
    }
}
