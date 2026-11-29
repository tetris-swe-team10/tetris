package com.team10.tetris.net;

/**
 * 게임 중 클라이언트가 더 이상 블록을 쌓을 수 없게 되었음을 서버에 알린다. 승패는 서버가 판정한다.
 *
 * @param score 막힌 시점의 점수
 */
public record TopOutMessage(int score) implements NetMessage {
}
