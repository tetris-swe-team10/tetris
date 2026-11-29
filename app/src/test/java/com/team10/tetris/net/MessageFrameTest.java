package com.team10.tetris.net;

import static org.junit.jupiter.api.Assertions.*;
import java.io.*;
import org.junit.jupiter.api.Test;
import com.team10.tetris.server.OnlineProtocol;

class MessageFrameTest {
    @Test void framesRoundTripAndRejectOversizeBeforeReadingBody() throws Exception {
        var buffer = new ByteArrayOutputStream();
        MessageFrame.write(new DataOutputStream(buffer), new OnlineProtocol.ListRooms());
        assertInstanceOf(OnlineProtocol.ListRooms.class, MessageFrame.read(new DataInputStream(new ByteArrayInputStream(buffer.toByteArray()))));
        buffer.reset(); new DataOutputStream(buffer).writeInt(MessageFrame.MAX_BYTES + 1);
        assertThrows(IOException.class, () -> MessageFrame.read(new DataInputStream(new ByteArrayInputStream(buffer.toByteArray()))));
        buffer.reset();
        assertThrows(IllegalArgumentException.class, () -> MessageFrame.write(new DataOutputStream(buffer),
                new OnlineProtocol.JoinRoom("X".repeat(MessageFrame.MAX_BYTES + 1))));
    }
}
