package com.team10.tetris.multi;

import com.team10.tetris.multi.MultiProtocol.MatchStart;
import com.team10.tetris.net.ConnectionChannel;

/**
 * 다인 대기실 → 게임 화면 전환 지점. 1:1 P2P의 {@code P2pGameLauncher}와 같은 순서 계약을 따른다:
 * 대기실은 시작 메시지를 처리하는 핸들러 안에서 {@link #start}를 동기 호출하고,
 * 구현은 반환 전에 게임 핸들러를 설치한다.
 */
public interface MultiGameLauncher {

    void start(ConnectionChannel channel, int myId, MatchStart start, Exit exit);

    /** 게임 화면이 끝날 때 돌아갈 곳. */
    interface Exit {
        /** 결과 확인 후: 연결을 유지한 채 대기실로 */
        void returnToLobby();

        /** 연결 끊김 또는 나가기: 방을 떠나 다인 대전 첫 화면으로 */
        void leave();
    }
}
