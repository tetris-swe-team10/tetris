package com.team10.tetris.multi;

import java.util.List;
import java.util.Optional;
import com.team10.tetris.game.*;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.multi.MultiProtocol.*;

/** 기존 다인 화면이 로컬 엔진과 전용 서버의 읽기 전용 상태를 같은 방식으로 그린다. */
public interface MultiGameModel {
    int myId();
    VersusConfig config();
    List<PlayerInfo> players();
    List<PlayerInfo> opponents();
    String nameOf(int id);
    GameSnapshot mySnapshot();
    int myLandingCount();
    Optional<GameSnapshot> board(int id);
    Optional<Integer> place(int id);
    boolean leftGame(int id);
    boolean iAmOut();
    long remainingTimeMs();
    Optional<List<Standing>> standings();
    boolean finished();
    boolean disconnected();
    boolean lagging();
    long latencyMs();
    List<MultiMatch.AttackEvent> recentAttacks();
    void handle(GameCommand command);
    void advance(int ms);
    void setOnChange(Runnable onChange);
}
