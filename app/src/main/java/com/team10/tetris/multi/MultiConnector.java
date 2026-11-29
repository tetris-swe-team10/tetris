package com.team10.tetris.multi;

import java.io.IOException;
import java.util.Objects;
import java.util.concurrent.Executor;

import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.net.SocketConnectionChannel;

import javafx.application.Platform;

/** 다인 대전 접속 화면이 서버를 열고 접속하는 방법. 테스트에서는 포트 0과 테스트 스레드를 쓴다. */
public interface MultiConnector {

    /** 내 PC에 다인 서버를 연다. 포트를 열 수 없으면 예외. */
    MultiServer openServer() throws IOException;

    /** {@code host:port}의 다인 서버에 접속하는 채널. 결과는 상태 콜백으로 알린다. */
    ConnectionChannel connect(String host, int port);

    /** 서버를 열 포트. 접속할 때도 이 포트를 쓴다. */
    int port();

    /** 실제 소켓, 기본 포트, FX 스레드 콜백. */
    static MultiConnector socket() {
        return socket(MultiProtocol.DEFAULT_PORT, Platform::runLater);
    }

    static MultiConnector socket(int port, Executor uiExecutor) {
        Objects.requireNonNull(uiExecutor);
        return new MultiConnector() {
            @Override
            public MultiServer openServer() throws IOException {
                return MultiServer.open(port);
            }

            @Override
            public ConnectionChannel connect(String host, int serverPort) {
                return SocketConnectionChannel.connect(host, serverPort,
                        SocketConnectionChannel.DEFAULT_CONNECT_TIMEOUT_MS, uiExecutor);
            }

            @Override
            public int port() {
                return port;
            }
        };
    }
}
