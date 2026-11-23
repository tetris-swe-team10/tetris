package com.team10.tetris.net;

import java.util.Objects;

import com.team10.tetris.game.versus.VersusConfig;

/**
 * 양쪽이 준비되면 서버가 보내는 게임 시작 메시지. (소유: 역할 B)
 * 받은 쪽은 이 메시지를 처리하는 핸들러 안에서 {@link P2pGameLauncher#start}를 동기 호출한다.
 */
public record StartGame(VersusConfig config) implements NetMessage {
    public StartGame {
        Objects.requireNonNull(config);
    }
}
