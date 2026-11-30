package com.team10.tetris.net;

/**
 * 게임 중 클라이언트가 기권했음을 서버에 알린다. 서버는 받으면 자기 승리로 확정한다.
 * 기권한 쪽은 결과를 기다리지 않고 바로 결과 화면을 보여 주므로 서버는 결과를 다시 보내지 않는다.
 */
public record ForfeitMessage() implements NetMessage {
}
