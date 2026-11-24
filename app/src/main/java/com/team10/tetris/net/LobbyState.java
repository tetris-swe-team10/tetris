package com.team10.tetris.net;

import java.util.Objects;

import com.team10.tetris.game.versus.VersusConfig;

/**
 * 대기실 상태. (소유: 역할 B) 서버가 기준 상태를 갖고, 바뀔 때마다 클라이언트에게 보낸다.
 *
 * @param config        서버가 고른 대전 방식(모드·난이도·시간제한)
 * @param serverReady   서버가 게임 시작 준비를 눌렀는지
 * @param clientReady   클라이언트가 게임 시작 준비를 눌렀는지
 * @param clientInLobby 클라이언트가 게임을 마치고 대기실에 돌아와 있는지. false를 받은 클라이언트가
 *                      대기실에 있으면 {@link ReadyChanged}로 돌아왔음을 다시 알린다.
 */
public record LobbyState(VersusConfig config, boolean serverReady, boolean clientReady, boolean clientInLobby)
        implements NetMessage {
    public LobbyState {
        Objects.requireNonNull(config);
    }
}
