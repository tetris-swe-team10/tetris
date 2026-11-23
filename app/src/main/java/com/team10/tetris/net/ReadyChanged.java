package com.team10.tetris.net;

/**
 * 클라이언트가 대기실에서 준비/준비 취소를 요청하는 메시지. (소유: 역할 B)
 * 서버는 받으면 상태를 바꾸고 {@link LobbyState}로 알려 준다. 대기실로 돌아온 클라이언트도 {@code false}를 보내 동기화한다.
 */
public record ReadyChanged(boolean ready) implements NetMessage {
}
