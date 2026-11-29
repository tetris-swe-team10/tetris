package com.team10.tetris.game;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

import com.team10.tetris.game.versus.AttackLines;
import com.team10.tetris.multi.MultiProtocol.PlayerBoard;
import com.team10.tetris.net.BoardStateMessage;
import org.junit.jupiter.api.Test;

/** 네트워크로 받은 보드 그림 검사: 엔진이 만든 그림은 통과하고, 그리기 코드를 깨는 그림은 거절한다. */
class GameSnapshotValidationTest {
    /** 한 칸씩 바꿔 끼운 그림을 만든다(검사 없이 만들 수 있는 정식 생성자 사용). */
    private static GameSnapshot with(GameSnapshot s, UnaryOperator<Fields> change) {
        Fields f = change.apply(new Fields(s));
        return new GameSnapshot(f.cells, f.current, f.next, s.config(), f.state, s.score(), s.totalClearedLines(),
                s.dropIntervalMs(), f.clearing, f.types, false, false, f.effects, false, f.garbage, f.pending, f.hold, false);
    }

    private static final class Fields {
        List<List<Integer>> cells;
        PieceSnapshot current, next, hold;
        GameState state;
        List<Integer> clearing;
        List<List<TetrominoType>> types;
        List<CellPosition> effects;
        List<List<Boolean>> garbage;
        AttackLines pending;

        Fields(GameSnapshot s) {
            cells = s.cells(); current = s.currentBlock(); next = s.nextBlock(); hold = s.holdBlock(); state = s.state();
            clearing = s.clearingRows(); types = s.cellTypes(); effects = s.effectCells(); garbage = s.garbageCells();
            pending = s.pendingAttack();
        }
    }

    private static GameSnapshot good() {
        GameEngine engine = new GameEngine(new GameConfig(GameMode.ITEM, Difficulty.NORMAL));
        engine.hardDrop();
        return engine.snapshot();
    }

    @Test
    void snapshotsTheEngineMakesAreWellFormedInEveryMode() {
        for (GameMode mode : GameMode.values()) {
            GameEngine engine = new GameEngine(new GameConfig(mode, Difficulty.HARD));
            assertDoesNotThrow(() -> engine.snapshot().requireWellFormed(), mode.name());
        }
        GameEngine engine = new GameEngine(new GameConfig(GameMode.NORMAL, Difficulty.NORMAL));
        for (int i = 0; i < 6; i++) { engine.moveLeft(); engine.hardDrop(); engine.advanceClear(GameEngine.LINE_CLEAR_DURATION_MS); }
        assertDoesNotThrow(() -> engine.snapshot().requireWellFormed());
        assertDoesNotThrow(() -> good().requireWellFormed(), "아이템 모드");
        assertDoesNotThrow(() -> new BoardStateMessage(1, engine.snapshot()));
        assertDoesNotThrow(() -> new PlayerBoard(2, 1, engine.snapshot()));
    }

    @Test
    void aBoardThatIsTooSmallOrHasHolesIsRejected() {
        GameSnapshot s = good();
        assertThrows(IllegalArgumentException.class, () -> with(s, f -> { f.cells = List.of(); return f; }).requireWellFormed(), "빈 보드");
        assertThrows(IllegalArgumentException.class, () -> with(s, f -> { f.cells = s.cells().subList(0, 19); return f; }).requireWellFormed(), "19줄");
        assertThrows(IllegalArgumentException.class, () -> with(s, f -> {
            List<List<Integer>> shortRow = new ArrayList<>(s.cells());
            shortRow.set(5, s.cells().get(5).subList(0, 9));
            f.cells = shortRow;
            return f;
        }).requireWellFormed(), "9칸 줄");
        assertThrows(RuntimeException.class, () -> with(s, f -> {
            List<List<Integer>> withNull = new ArrayList<>(s.cells());
            List<Integer> row = new ArrayList<>(s.cells().get(3));
            row.set(4, null);
            withNull.set(3, row);
            f.cells = withNull;
            return f;
        }).requireWellFormed(), "null 칸(만드는 단계에서 이미 거절)");
        assertThrows(IllegalArgumentException.class, () -> with(s, f -> { f.types = List.of(); return f; }).requireWellFormed(), "종류 표");
    }

    @Test
    void outOfRangeRowsMissingFieldsAndOversizedPiecesAreRejected() {
        GameSnapshot s = good();
        assertThrows(IllegalArgumentException.class, () -> with(s, f -> { f.clearing = List.of(99); return f; }).requireWellFormed());
        assertThrows(IllegalArgumentException.class, () -> with(s, f -> { f.clearing = List.of(-1); return f; }).requireWellFormed());
        assertThrows(IllegalArgumentException.class, () -> with(s, f -> { f.state = null; return f; }).requireWellFormed());
        assertThrows(IllegalArgumentException.class, () -> with(s, f -> { f.garbage = List.of(List.of(true)); return f; }).requireWellFormed(),
                "회색 칸 표는 비었거나 보드 크기여야 한다");
        List<List<Integer>> big = new ArrayList<>();
        for (int i = 0; i < 5; i++) big.add(List.of(1, 1, 1, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> with(s, f -> {
            f.next = new PieceSnapshot(TetrominoType.O, 0, 0, big);
            return f;
        }).requireWellFormed(), "4×4보다 큰 블록");
        assertThrows(IllegalArgumentException.class, () -> with(s, f -> {
            f.current = new PieceSnapshot(null, 0, 0, List.of(List.of(1)));
            return f;
        }).requireWellFormed(), "종류도 아이템도 없는 블록");
    }

    @Test
    void emptyOrRaggedPieceShapesAreRejectedBecauseTheRendererNeedsARectangle() {
        GameSnapshot s = good();
        for (List<List<Integer>> shape : List.<List<List<Integer>>>of(
                List.of(), List.of(List.of()), List.of(List.of(1, 1), List.of(1)), List.of(List.of(1), List.of(1, 1)))) {
            assertThrows(IllegalArgumentException.class, () -> with(s, f -> {
                f.next = new PieceSnapshot(TetrominoType.O, 0, 0, shape);
                return f;
            }).requireWellFormed(), "NEXT 모양: " + shape);
            assertThrows(IllegalArgumentException.class, () -> with(s, f -> {
                f.hold = new PieceSnapshot(TetrominoType.O, 0, 0, shape);
                return f;
            }).requireWellFormed(), "HOLD 모양: " + shape);
        }
        assertDoesNotThrow(() -> with(s, f -> {
            f.next = new PieceSnapshot(TetrominoType.I, 0, 0, List.of(List.of(1, 1, 1, 1)));
            return f;
        }).requireWellFormed(), "1행 4열 직사각형은 올바르다");
    }

    @Test
    void messagesRefuseABadSnapshotSoTheyCanNeverReachTheScreen() {
        GameSnapshot bad = with(good(), f -> { f.cells = List.of(); return f; });
        assertThrows(IllegalArgumentException.class, () -> new BoardStateMessage(1, bad));
        assertThrows(IllegalArgumentException.class, () -> new PlayerBoard(1, 1, bad));
    }
}
