package com.team10.tetris.chat;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import com.team10.tetris.chat.ChatSession.Result;
import com.team10.tetris.net.ChatMessage;
import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.net.EmojiMessage;
import com.team10.tetris.net.LinkedFakeChannels;
import com.team10.tetris.net.NetMessage;
import com.team10.tetris.net.ReadyChanged;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ChatSessionTest {
    @Test void remoteAddressIsForwardedThroughTheChatChannel() {
        var raw = new com.team10.tetris.net.FakeConnectionChannel();
        var chat = new ChatSession(raw);
        assertEquals("", chat.remoteAddress());
        raw.setRemoteAddress("192.168.0.42");
        assertEquals("192.168.0.42", chat.remoteAddress());
    }
    private final AtomicLong now = new AtomicLong(10_000);
    private LinkedFakeChannels link;
    private ChatSession mine;
    private ChatSession theirs;

    @BeforeEach
    void connect() {
        link = new LinkedFakeChannels();
        mine = new ChatSession(link.server(), now::get);
        theirs = new ChatSession(link.client(), now::get);
    }

    @Test
    void textAndEmojiReachThePeerAndAreLoggedOnBothSides() {
        assertEquals(Result.SENT, mine.sendText("  안녕하세요  "));
        now.addAndGet(ChatSession.MIN_INTERVAL_MS);
        assertEquals(Result.SENT, mine.sendEmoji(ChatEmoji.FIRE));

        assertEquals(2, theirs.entries().size());
        assertEquals("안녕하세요", theirs.entries().get(0).text());
        assertFalse(theirs.entries().get(0).mine());
        assertEquals(ChatEmoji.FIRE, theirs.entries().get(1).emoji());
        assertTrue(mine.entries().get(0).mine(), "내가 보낸 것도 내 기록에 남는다");
        assertEquals(2, mine.entries().size());
    }

    @Test
    void sendingTooOftenEmptyOrTooLongIsRefused() {
        assertEquals(Result.SENT, mine.sendText("하나"));
        assertEquals(Result.TOO_FAST, mine.sendText("둘"), "글·이모티콘 합쳐 1초에 한 번");
        assertEquals(Result.TOO_FAST, mine.sendEmoji(ChatEmoji.LAUGH));
        now.addAndGet(ChatSession.MIN_INTERVAL_MS - 1);
        assertEquals(Result.TOO_FAST, mine.sendText("셋"));
        now.addAndGet(1);
        assertEquals(Result.SENT, mine.sendText("넷"));
        assertEquals(Result.EMPTY, mine.sendText("   \n\t "), "공백뿐인 글은 보내지 않는다");
        now.addAndGet(ChatSession.MIN_INTERVAL_MS);
        assertEquals(Result.TOO_LONG, mine.sendText("가".repeat(ChatSession.MAX_TEXT + 1)));
        assertEquals(Result.SENT, mine.sendText("가".repeat(ChatSession.MAX_TEXT)), "너무 긴 글은 빈도 제한을 쓰지 않는다");
        assertEquals(3, theirs.entries().size(), "거부된 것은 상대에게 가지 않는다");
    }

    @Test
    void messagesThatAreNotChatPassThroughInOrderEvenWhenTheHandlerComesLate() {
        mine.sendText("채팅");
        link.client().close();
        LinkedFakeChannels second = new LinkedFakeChannels();
        ChatSession a = new ChatSession(second.server(), now::get);
        ChatSession b = new ChatSession(second.client(), now::get);
        a.send(new ReadyChanged(true));
        a.sendText("중간 채팅");
        now.addAndGet(ChatSession.MIN_INTERVAL_MS);
        a.send(new ReadyChanged(false));

        List<NetMessage> seen = new ArrayList<>();
        b.setOnMessage(seen::add);
        assertEquals(List.of(new ReadyChanged(true), new ReadyChanged(false)), seen, "채팅은 빼고 순서대로 보관했다가 전달");
        assertEquals("중간 채팅", b.entries().get(0).text(), "채팅은 핸들러가 없어도 바로 기록");
    }

    @Test
    void replacingTheHandlerWhileDeliveringSendsTheNextMessageToTheNewOne() {
        List<String> first = new ArrayList<>(), later = new ArrayList<>();
        theirs.setOnMessage(message -> {
            first.add("a");
            theirs.setOnMessage(next -> later.add("b"));
        });
        mine.send(new ReadyChanged(true));
        mine.send(new ReadyChanged(false));
        assertEquals(List.of("a"), first);
        assertEquals(List.of("b"), later);
    }

    @Test
    void controlCharactersAreStrippedAndBadIncomingIsDropped() {
        ConnectionChannel raw = link.server();
        raw.send(new ChatMessage("a\nb\u0007c"));
        raw.send(new ChatMessage("   "));
        raw.send(new ChatMessage("나".repeat(ChatSession.MAX_TEXT + 1)));
        raw.send(new EmojiMessage("HACK"));
        raw.send(new EmojiMessage("THUMBS_UP"));
        // 위 메시지는 mine이 감싼 서버 채널로 보냈으므로 theirs가 받는다.
        assertEquals(2, theirs.entries().size());
        assertEquals("abc", theirs.entries().get(0).text());
        assertEquals(ChatEmoji.THUMBS_UP, theirs.entries().get(1).emoji());
    }

    @Test
    void mutingStopsRecordingThePeersChatButNotTheGameMessages() {
        theirs.setMuted(true);
        List<NetMessage> seen = new ArrayList<>();
        theirs.setOnMessage(seen::add);
        mine.sendText("안 보임");
        now.addAndGet(ChatSession.MIN_INTERVAL_MS);
        mine.sendEmoji(ChatEmoji.THUMBS_DOWN);
        mine.send(new ReadyChanged(true));
        assertTrue(theirs.entries().isEmpty());
        assertEquals(List.of(new ReadyChanged(true)), seen, "게임 메시지는 계속 전달");
        theirs.setMuted(false);
        now.addAndGet(ChatSession.MIN_INTERVAL_MS);
        mine.sendText("보임");
        assertEquals("보임", theirs.entries().get(0).text());
    }

    @Test
    void disconnectedChannelRefusesAndTheLogKeepsOnlyTheLatest() {
        for (int i = 0; i < ChatSession.MAX_LOG + 5; i++) {
            mine.sendText("m" + i);
            now.addAndGet(ChatSession.MIN_INTERVAL_MS);
        }
        assertEquals(ChatSession.MAX_LOG, mine.entries().size());
        assertEquals("m5", mine.entries().get(0).text(), "오래된 것부터 버린다");
        mine.close();
        now.addAndGet(ChatSession.MIN_INTERVAL_MS);
        assertEquals(Result.DISCONNECTED, mine.sendText("끊김 뒤"));
    }

    @Test
    void updateListenerFiresOnRecordAndOnMute() {
        List<String> events = new ArrayList<>();
        theirs.addOnUpdate(() -> events.add("u"));
        mine.sendText("hi");
        theirs.setMuted(true);
        assertEquals(2, events.size());
    }

    @Test
    void nicknamesAreExchangedValidatedAndDefaultToMeAndPeer() {
        assertEquals("나", mine.myName());
        assertEquals("상대", mine.peerName());
        List<String> changes = new ArrayList<>();
        theirs.addOnNameChange(() -> changes.add(theirs.peerName()));
        mine.setMyNickname("  리바이  ");
        assertEquals("리바이", mine.myName());
        assertEquals("리바이", theirs.peerName(), "상대에게 닉네임이 전달된다");
        assertEquals(List.of("리바이"), changes);
        mine.setMyNickname("   ");
        mine.setMyNickname("가".repeat(ChatSession.MAX_NICKNAME + 1));
        assertEquals("리바이", mine.myName(), "비었거나 너무 길면 무시");
        link.server().send(new com.team10.tetris.net.NicknameMessage("가".repeat(40)));
        link.server().send(new com.team10.tetris.net.NicknameMessage("\n\t"));
        assertEquals("리바이", theirs.peerName(), "잘못된 닉네임이 와도 이전 값 유지");
    }

    @Test
    void aNicknameSentBeforeThePeerSessionExistsIsStillDelivered() {
        LinkedFakeChannels early = new LinkedFakeChannels();
        ChatSession first = new ChatSession(early.server(), now::get);
        first.setMyNickname("먼저");
        ChatSession late = new ChatSession(early.client(), now::get); // 상대 세션은 나중에 만들어도 보관된 메시지를 받는다
        assertEquals("먼저", late.peerName());
        first.close();
        first.setMyNickname("끊김 뒤");
        assertEquals("끊김 뒤", first.myName(), "끊긴 뒤에는 보내지 않지만 내 이름은 바뀐다");
        assertEquals("먼저", late.peerName());
    }

    @Test
    void emojiIsSentWithTheSharedLowercaseIdAndInvisibleOrDirectionChangingCharactersAreRemoved() {
        List<com.team10.tetris.net.NetMessage> wire = new ArrayList<>();
        link.client().setOnMessage(wire::add); // 상대 세션을 거치지 않고 실제로 오가는 값을 본다
        ChatSession raw = new ChatSession(link.server(), now::get);
        raw.sendEmoji(ChatEmoji.THUMBS_UP);
        assertEquals(new EmojiMessage("thumbs_up"), wire.get(0), "보내는 값은 공유 소문자 id");
        link.server().send(new EmojiMessage("THUMBS_UP")); // 대소문자만 다른 이름도 받는다
        assertEquals("aA", ChatSession.clean("a‮A​"), "방향 바꿈(U+202E)·폭 0 문자 제거");
        assertEquals("ab", ChatSession.clean("a b "), "줄·문단 구분 문자 제거");
        assertEquals("a b", ChatSession.clean(" a b­ "), "소프트 하이픈(서식 문자)도 제거");
    }

    @Test
    void theReceivingSideLimitsHowManyMessagesItAcceptsPerSecond() {
        for (int i = 0; i < 12; i++) link.client().send(new ChatMessage("빠른 글 " + i));
        assertEquals(ChatSession.MAX_INCOMING_PER_SECOND, mine.entries().size(), "1초에 5개까지만 기록한다");
        now.addAndGet(1_000);
        link.client().send(new ChatMessage("다시 받는다"));
        assertEquals(ChatSession.MAX_INCOMING_PER_SECOND + 1, mine.entries().size(), "1초가 지나면 다시 받는다");
    }

    @Test
    void emojiServerIdsMatchTheSharedNamesAndTheSixAreInOrder() {
        assertEquals(List.of("thumbs_up", "thumbs_down", "cry", "laugh", "fire", "question"),
                java.util.Arrays.stream(ChatEmoji.values()).map(ChatEmoji::serverId).toList());
        assertEquals("붐따", ChatEmoji.THUMBS_DOWN.label());
        assertEquals("👎", ChatEmoji.THUMBS_DOWN.glyph());
    }

    @Test void emojiMessagesShowOnlyTheEmojiWithoutItsName() {
        var entry = new ChatSession.Entry(true, null, ChatEmoji.FIRE, 0);
        assertEquals("나 : 🔥", ChatPanel.describe(entry, "나", "상대"));
    }
}
