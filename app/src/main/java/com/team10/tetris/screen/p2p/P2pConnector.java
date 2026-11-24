package com.team10.tetris.screen.p2p;

import java.io.IOException;
import java.util.Objects;
import java.util.concurrent.Executor;

import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.net.SocketConnectionChannel;

import javafx.application.Platform;

/** P2P 접속 화면이 채널을 만드는 방법. 테스트에서는 가짜 채널을 돌려주는 구현을 넣는다. */
public interface P2pConnector {

    /** 서버로 접속을 기다리는 채널. 포트를 열 수 없으면 예외. */
    ConnectionChannel listen() throws IOException;

    /** {@code host}에 접속을 시도하는 채널. 결과는 상태 콜백으로 알린다. */
    ConnectionChannel connect(String host);

    /** 실제 소켓, 기본 포트, FX 스레드 콜백. */
    static P2pConnector socket() {
        return socket(SocketConnectionChannel.DEFAULT_PORT, Platform::runLater);
    }

    /** 실제 소켓으로 {@code port}를 쓰고 콜백은 {@code uiExecutor}에서 실행한다. */
    static P2pConnector socket(int port, Executor uiExecutor) {
        Objects.requireNonNull(uiExecutor);
        return new P2pConnector() {
            @Override
            public ConnectionChannel listen() throws IOException {
                return SocketConnectionChannel.listen(port, uiExecutor);
            }

            @Override
            public ConnectionChannel connect(String host) {
                return SocketConnectionChannel.connect(host, port,
                        SocketConnectionChannel.DEFAULT_CONNECT_TIMEOUT_MS, uiExecutor);
            }
        };
    }
}
