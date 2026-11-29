package com.team10.tetris.net;

import java.io.*;

/** 전용 서버 전용 길이 제한 프레임. 기존 P2P 스트림 형식은 변경하지 않는다. */
final class MessageFrame {
    static final int MAX_BYTES = 256 * 1024;
    static void write(DataOutputStream out, NetMessage message) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream() {
            @Override public synchronized void write(int value) {
                if (count >= MAX_BYTES) throw new IllegalArgumentException("Message exceeds frame limit");
                super.write(value);
            }
            @Override public synchronized void write(byte[] value, int offset, int length) {
                if ((long) count + length > MAX_BYTES) throw new IllegalArgumentException("Message exceeds frame limit");
                super.write(value, offset, length);
            }
        };
        try (var objects = new ObjectOutputStream(buffer)) { objects.writeObject(message); }
        out.writeInt(buffer.size()); buffer.writeTo(out); out.flush();
    }
    static NetMessage read(DataInputStream in) throws IOException, ClassNotFoundException {
        int length = in.readInt();
        if (length < 1 || length > MAX_BYTES) throw new IOException("Invalid frame length");
        byte[] bytes = in.readNBytes(length);
        if (bytes.length != length) throw new EOFException("Truncated frame");
        try (var objects = new ObjectInputStream(new ByteArrayInputStream(bytes))) {
            objects.setObjectInputFilter(SocketConnectionChannel.INPUT_FILTER);
            Object value = objects.readObject();
            if (!(value instanceof NetMessage message)) throw new IOException("Not a network message");
            return message;
        }
    }
}
