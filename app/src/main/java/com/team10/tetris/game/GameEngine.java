package com.team10.tetris.game;

import com.team10.tetris.game.item.ItemAssigner;
import com.team10.tetris.game.item.GameItem;
import com.team10.tetris.game.item.RandomItemAssigner;
import com.team10.tetris.game.item.SmallBomb;
import com.team10.tetris.game.item.Blackout;
import com.team10.tetris.game.item.RotationLock;
import com.team10.tetris.game.item.LineClearItem;
import com.team10.tetris.game.item.WeightItem;
import com.team10.tetris.game.item.WeightPiece;
import com.team10.tetris.game.versus.AttackLines;
import com.team10.tetris.game.versus.AttackListener;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

/** 순수 Java 모델: 점수·난이도·착지·삭제 상태 전이를 관리한다. */
public class GameEngine {
    public static final int INITIAL_DROP_INTERVAL_MS = 1000;
    public static final int LINE_CLEAR_DURATION_MS = 300;
    public static final int MIN_DROP_INTERVAL_MS = 200;
    /** 무게추 파괴 1칸 간격. 가장 빠른 자동 낙하(MIN_DROP_INTERVAL_MS)보다 빠르다. */
    public static final int WEIGHT_DRILL_INTERVAL_MS = 60;
    private static final int LINES_PER_SPEED_UP = 5;
    private static final int LINES_PER_ITEM = 10;
    private final PenaltyController penalties = new PenaltyController();
    /** 보드 위로 튀어나온 채 굳어 끝났는지. 게임 오버 스냅샷에 그 블록을 남긴다. */
    private boolean toppedOutAbove;
    private final Board board;
    private final GameConfig config;
    private final PieceGenerator generator;
    /** 테스트용: 어떤 블록 생성기를 쓰는지 확인한다. */
    PieceGenerator pieceGenerator() { return generator; }
    private final ScoringPolicy scoring;
    private final ItemAssigner itemAssigner;
    private int pendingItems;
    /** 보관 칸의 블록(없으면 null). 항상 위쪽 생성 위치·회전 0 상태로 보관한다. */
    private Tetromino holdBlock;
    /** 이번 블록에서 이미 보관했는지. 다음 블록이 생성되면 풀린다. */
    private boolean holdUsed;
    /** 보관 교체로 NEXT 뒤로 밀려난 블록들(순서대로 다시 나온다). */
    private final java.util.ArrayDeque<Tetromino> pushedBack = new java.util.ArrayDeque<>();
    private int itemLineInterval = LINES_PER_ITEM;
    private int itemProgress;
    private boolean demoMode;
    private GameItem demoRequestedItem;

    public int getItemLineInterval() { return itemLineInterval; }
    public int getLinesUntilNextItem() { return pendingItems > 0 ? 0 : itemLineInterval - itemProgress; }

    public boolean isItemDemoEnabled() { return demoMode && config.mode() == GameMode.ITEM; }
    public boolean isDemoEnabled() { return demoMode; }

    /** 시연용 완성 행을 만들고 실제 착지·줄 삭제 경로로 처리한다. */
    public boolean requestDemoClear(int lines) {
        if (!demoMode || state != GameState.PLAYING || (lines != 1 && lines != 4)) return false;
        currentBlock = new Tetromino(TetrominoType.I, Board.HEIGHT - lines, 3);
        if (lines == 4) currentBlock.rotateClockwise();
        for (int row = Board.HEIGHT - lines; row < Board.HEIGHT; row++)
            for (int col = 0; col < Board.WIDTH; col++) board.setCell(row, col, 1);
        int[][] shape = currentBlock.getShape();
        for (int row = 0; row < shape.length; row++)
            for (int col = 0; col < shape[row].length; col++)
                if (shape[row][col] != 0) board.setCell(currentBlock.getRow() + row, currentBlock.getCol() + col, 0);
        lastMoveRotation = false;
        resolveLanding();
        return true;
    }
    public String demoRequestedSymbol() { return demoRequestedItem == null ? "" : demoRequestedItem.symbol(); }
    public boolean requestDemoItem(int number) {
        if (!isItemDemoEnabled() || state != GameState.PLAYING) return false;
        GameItem item = switch (number) {
            case 1 -> new SmallBomb();
            case 2 -> new Blackout();
            case 3 -> new RotationLock();
            case 4 -> new WeightItem();
            case 5 -> new LineClearItem();
            default -> null;
        };
        if (item == null) return false;
        demoRequestedItem = item;
        return true;
    }


    public void configureDemoItems(boolean enabled, int lines) {
        if (lines < 1 || lines > 100) throw new IllegalArgumentException("Expected 1..100 lines");
        demoMode = enabled;
        if (!enabled) demoRequestedItem = null;
        int interval = enabled ? lines : LINES_PER_ITEM;
        if (itemLineInterval != interval) {
            itemLineInterval = interval;
            itemProgress = 0;
        }
    }
    private Tetromino currentBlock;
    private Tetromino nextBlock;
    private GameState state = GameState.PLAYING;
    private GameState stateBeforePause = GameState.PLAYING;
    private List<Integer> clearingRows = List.of();
    private int clearingElapsedMs;
    private GameItem pendingEffect;
    private CellPosition effectOrigin;
    private List<CellPosition> effectCells = List.of();
    private int effectElapsedMs;
    private int score;
    private int baseDropIntervalMs = INITIAL_DROP_INTERVAL_MS;
    private long speedUpCount;
    private int dropIntervalMs = INITIAL_DROP_INTERVAL_MS;
    private int totalClearedLines;
    private int lastClearedLines;
    private int landingCount;
    /** 시연용 현대 규칙: 회전 킥과 바닥 접촉 시 고정 지연 리셋(인피니티). */
    private boolean modernRules;
    private boolean lastMoveRotation;
    private ModernBonus.Spin pendingSpin = ModernBonus.Spin.NONE;
    private boolean backToBack;
    private int comboCount;
    private int bonusLines, bonusCombo;
    private ModernBonus.Spin bonusSpin = ModernBonus.Spin.NONE;
    private boolean bonusBackToBack;
    private String clearBanner = "";
    private int clearBannerSeq;

    /**
     * 실제 게임이 쓰는 생성자. 시연용 현대 규칙(Normal 7-bag, 벽 킥, 인피니티)을 켠다.
     * 다른 생성자는 기존 동작을 유지한다(테스트·고정 블록 fixture용).
     */
    public GameEngine(GameConfig config) {
        this(new Board(), null, config,
                config.difficulty() == Difficulty.NORMAL ? new SevenBagGenerator(new Random())
                        : new WeightedPieceGenerator(config.difficulty(), new Random()),
                new StandardScoringPolicy());
        modernRules = true;
    }
    public GameEngine(Board board, Tetromino currentBlock) {
        this(board, currentBlock, GameConfig.DEFAULT,
                new WeightedPieceGenerator(Difficulty.NORMAL, new Random()), new StandardScoringPolicy());
    }
    public GameEngine(Board board, Tetromino currentBlock, GameConfig config,
            PieceGenerator generator, ScoringPolicy scoring) {
        this(board, currentBlock, config, generator, scoring,
                new RandomItemAssigner(List.of(new SmallBomb(), new Blackout(), new RotationLock(), new LineClearItem(), new WeightItem()), new Random()));
    }
    public GameEngine(Board board, Tetromino currentBlock, GameConfig config,
            PieceGenerator generator, ScoringPolicy scoring, ItemAssigner itemAssigner) {
        this.board = Objects.requireNonNull(board);
        this.config = Objects.requireNonNull(config);
        this.generator = Objects.requireNonNull(generator);
        this.scoring = Objects.requireNonNull(scoring);
        this.itemAssigner = Objects.requireNonNull(itemAssigner);
        this.currentBlock = currentBlock == null ? createRandomTetromino() : currentBlock;
        nextBlock = createNextTetromino();
        if (!board.canPlace(this.currentBlock)) {
            state = GameState.GAME_OVER;
            penalties.reset();
            demoRequestedItem = null;
        }
    }
    public Board getBoard() { return board; }
    public Tetromino getCurrentBlock() { return currentBlock; }
    public Tetromino getNextBlock() { return nextBlock; }
    public GameConfig getConfig() { return config; }
    public GameState getState() { return state; }
    public int getScore() { return score; }
    public boolean isGameOver() { return state == GameState.GAME_OVER; }
    public boolean isPaused() { return state == GameState.PAUSED; }
    public int getDropIntervalMs() { return dropIntervalMs; }
    public int getTotalClearedLines() { return totalClearedLines; }
    public Tetromino getHoldBlock() { return holdBlock; }
    public boolean isHoldUsed() { return holdUsed; }
    /** 지금 보관할 수 있는지: 진행 중이고, 이번 블록에서 쓰지 않았고, 아이템 블록이 아니다. */
    public boolean canHold() {
        return state == GameState.PLAYING && !holdUsed && currentBlock.getItem() == null;
    }
    /**
     * 보관 칸이 비어 있으면 현재 블록을 보관하고 NEXT를 꺼낸다.
     * 보관 중인 블록이 있으면 그 블록을 꺼내고(보관 칸은 다시 빈다), 현재 블록은 NEXT 자리로 가며,
     * 원래 NEXT였던 블록은 그 뒤로 한 칸 밀린다. 한 블록당 한 번만 가능하며 아이템 블록은 효과 처리를 위해 보관하지 않는다.
     * 꺼낸 블록이 놓일 자리가 없으면 게임 오버다.
     */
    public boolean hold() {
        if (!canHold()) return false;
        Tetromino keep = new Tetromino(currentBlock.getType(), 0, 3);
        boolean placed;
        if (holdBlock == null) {
            holdBlock = keep;
            placed = spawnBlock();
        } else {
            Tetromino out = holdBlock;
            holdBlock = null;
            pushedBack.addFirst(nextBlock);
            nextBlock = keep;
            currentBlock = out;
            placed = placeAtSpawn(out);
        }
        holdUsed = true;
        lastMoveRotation = false;
        if (!placed) {
            state = GameState.GAME_OVER;
            penalties.reset();
            demoRequestedItem = null;
        }
        return true;
    }

    /** 5줄을 지울 때마다 1씩 오르는 레벨(1부터). 낙하 속도 단계와 같다. */
    public int getLevel() { return 1 + totalClearedLines / LINES_PER_SPEED_UP; }
    public int getLastClearedLines() { return lastClearedLines; }
    /** 블록이 바닥·쌓인 블록에 닿아 굳은 횟수. 화면 연출이 착지 순간을 알아채는 데 쓴다. */
    public int getLandingCount() { return landingCount; }
    public List<Integer> getClearingRows() { return clearingRows; }

    // ---- 대전(3차) 인터페이스: 구현은 역할 A ----
    private AttackListener attackListener = AttackListener.NONE;
    private final List<List<Boolean>> pendingAttack = new ArrayList<>();
    private boolean versusEnabled;
    private List<CellPosition> lastLockedCells = List.of();
    private AttackLines outgoingAttack = AttackLines.EMPTY;
    private boolean naturalAttackEligible;

    public void enableVersus() { versusEnabled = true; }

    /**
     * 2줄 이상 삭제해 공격 줄이 생기면 호출할 대상을 등록한다.
     * 자연 완성 줄의 삭제 연출 완료 시 마지막 블록 칸을 뺀 공격 줄을 전달한다.
     */
    public void setAttackListener(AttackListener listener) {
        versusEnabled = true;
        attackListener = listener == null ? AttackListener.NONE : listener;
    }

    /**
     * 상대에게 받은 공격 줄을 대기열에 넣는다. 다음 블록 생성 전에 보드 아래에 추가된다.
     * 대기 줄은 최대 10줄이며, 이미 10줄이면 무시, 넘치면 아래쪽을 잘라낸다.
     */
    public void receiveAttack(AttackLines lines) {
        Objects.requireNonNull(lines);
        if (state == GameState.GAME_OVER) return;
        versusEnabled = true;
        int available = AttackLines.MAX_PENDING_LINES - pendingAttack.size();
        pendingAttack.addAll(lines.rows().subList(0, Math.min(available, lines.size())));
    }

    /** 아직 보드에 들어오지 않은 대기 공격 줄의 읽기 전용 복사본. */
    public AttackLines getPendingAttack() {
        return new AttackLines(pendingAttack);
    }

    public GameSnapshot snapshot() {
        List<List<Integer>> cells = new ArrayList<>();
        List<List<TetrominoType>> cellTypes = new ArrayList<>();
        for (int row = 0; row < Board.HEIGHT; row++) {
            List<Integer> line = new ArrayList<>();
            List<TetrominoType> typeLine = new ArrayList<>();
            for (int col = 0; col < Board.WIDTH; col++) {
                line.add(board.getCell(row, col));
                typeLine.add(board.getCellType(row, col));
            }
            cells.add(line);
            cellTypes.add(typeLine);
        }
        boolean active = state == GameState.PLAYING
                || (state == GameState.PAUSED && stateBeforePause == GameState.PLAYING)
                || (state == GameState.GAME_OVER && toppedOutAbove);
        return new GameSnapshot(cells, active ? PieceSnapshot.of(currentBlock) : null,
                PieceSnapshot.of(nextBlock), config, state, score, totalClearedLines,
                dropIntervalMs, clearingRows, cellTypes, penalties.blackoutActive(), penalties.rotationLocked(),
                effectCells, !effectCells.isEmpty() && effectElapsedMs / 75 % 2 == 0,
                versusEnabled ? cells.stream().map(line -> line.stream().map(value -> value == Board.GARBAGE).toList()).toList() : List.of(),
                getPendingAttack(), holdBlock == null ? null : PieceSnapshot.of(holdBlock), holdUsed);
    }
    private boolean moveHorizontal(int delta) {
        if (state != GameState.PLAYING) return false;
        if (currentBlock instanceof WeightPiece weight && weight.isAnchored()) return false;
        currentBlock.move(0, delta);
        if (board.canPlace(currentBlock)) { lastMoveRotation = false; return true; }
        currentBlock.move(0, -delta);
        return false;
    }
    public boolean moveLeft() { return moveHorizontal(-1); }
    public boolean moveRight() { return moveHorizontal(1); }
    public boolean moveDown() {
        if (state != GameState.PLAYING) return false;
        if (currentBlock instanceof WeightPiece weight) {
            // 파괴는 tick()이 일정 간격으로 한 칸씩 진행한다. 아래 키로 건너뛰지 않는다.
            return !weight.isAnchored() && fallWeight(weight);
        }
        currentBlock.moveDown();
        if (board.canPlace(currentBlock)) {
            lastMoveRotation = false;
            score += scoring.dropPoints(1, dropIntervalMs, baseDropIntervalMs);
            return true;
        }
        currentBlock.move(-1, 0);
        resolveLanding();
        return false;
    }
    /** 닿기 전: 일반 블록과 같은 낙하·점수. 닿는 순간 좌우를 잠근다(바닥이면 바로 사라짐). */
    private boolean fallWeight(WeightPiece weight) {
        weight.moveDown();
        if (board.canPlace(weight)) {
            score += scoring.dropPoints(1, dropIntervalMs, baseDropIntervalMs);
            return true;
        }
        weight.move(-1, 0);
        anchorWeight(weight);
        if (weight.bottomRow() == Board.HEIGHT - 1) finishWeight();
        return false;
    }
    private void anchorWeight(WeightPiece weight) {
        penalties.finishActive(); // 일반 블록의 착지처럼 진행 중인 암전을 끝낸다.
        weight.anchor();
    }
    /** 파괴 중 한 칸: 내려간 자리와 겹치는 칸만 지운다. 점수·줄 수·압축 없음. */
    private void drillOneRow(WeightPiece weight) {
        weight.moveDown();
        int[][] shape = weight.getShape();
        for (int r = 0; r < shape.length; r++) {
            for (int c = 0; c < shape[r].length; c++) {
                int row = weight.getRow() + r, col = weight.getCol() + c;
                if (shape[r][c] != 0 && board.isInside(row, col)) board.setCell(row, col, 0);
            }
        }
        if (weight.bottomRow() == Board.HEIGHT - 1) finishWeight();
    }
    /** 바닥 도달: 보드에 남기지 않고 다음 블록으로 넘어간다. 생성 자리가 막히면 게임 오버. */
    private void finishWeight() {
        landingCount++;
        naturalAttackEligible = false;
        lastClearedLines = 0;
        resolveLockedBoard(Set.of());
    }
    private void resolveLanding() {
        landingCount++;
        if (abovePlayfield(currentBlock)) {
            // shortcut: 같은 착지로 줄이 지워질 수 있어도 보드 위로 튀어나온 채 굳으면 바로 게임 오버다.
            // 블록은 보드에 굳히지 않고 조작 블록으로 남겨 튀어나온 모양이 화면에 보이게 한다.
            toppedOutAbove = true;
            state = GameState.GAME_OVER;
            penalties.reset();
            demoRequestedItem = null;
            return;
        }
        naturalAttackEligible = currentBlock.getItem() == null
                || currentBlock.getItem().item() instanceof Blackout
                || currentBlock.getItem().item() instanceof RotationLock;
        List<CellPosition> locked = new ArrayList<>();
        int[][] shape = currentBlock.getShape();
        for (int r = 0; r < shape.length; r++)
            for (int c = 0; c < shape[r].length; c++)
                if (shape[r][c] != 0) locked.add(new CellPosition(currentBlock.getRow() + r, currentBlock.getCol() + c));
        lastLockedCells = List.copyOf(locked);
        penalties.finishActive();
        pendingSpin = modernRules && naturalAttackEligible
                ? ModernBonus.detectTSpin(board, currentBlock, lastMoveRotation) : ModernBonus.Spin.NONE;
        board.lock(currentBlock);
        lastClearedLines = 0;
        Set<Integer> requestedRows = Set.of();
        // 벌칙은 착지 때 종료하고, 삭제 효과만 연출 완료까지 보류한다.
        var attached = currentBlock.getItem();
        if (config.mode() == GameMode.ITEM && attached != null) {
            int row = currentBlock.getRow() + attached.row();
            int col = currentBlock.getCol() + attached.col();
            effectCells = List.copyOf(attached.item().previewCells(board, row, col));
            if (!effectCells.isEmpty() && attached.item().effectDurationMs() > 0) {
                pendingEffect = attached.item();
                effectOrigin = new CellPosition(row, col);
                effectElapsedMs = 0;
                state = GameState.ITEM_EFFECT;
                return;
            }
            effectCells = List.of();
            attached.item().onLock(board, row, col, penalties);
            requestedRows = attached.item().rowsToClear(board, row, col);
        }
        resolveLockedBoard(requestedRows);
    }
    private void resolveLockedBoard(Set<Integer> requestedRows) {
        List<Integer> fullRows = board.findFullRows();
        outgoingAttack = AttackLines.EMPTY;
        int attackCount = fullRows.size() >= 2 ? fullRows.size() : 0;
        bonusLines = 0;
        if (modernRules && fullRows.isEmpty()) {
            comboCount = 0; // 줄을 못 지운 착지는 어떤 블록이든 콤보를 끊는다
            attackCount = 0;
        } else if (modernRules && naturalAttackEligible) {
            int lines = fullRows.size();
            ModernBonus.Spin spin = pendingSpin;
            comboCount++;
            boolean difficult = ModernBonus.isDifficult(lines, spin);
            bonusLines = lines; bonusSpin = spin; bonusCombo = comboCount;
            bonusBackToBack = difficult && backToBack;
            attackCount = ModernBonus.attackLines(lines, spin, bonusBackToBack, comboCount);
            backToBack = difficult;
            String banner = ModernBonus.banner(lines, spin, bonusBackToBack, comboCount);
            if (!banner.isEmpty()) { clearBanner = banner; clearBannerSeq++; }
        }
        pendingSpin = ModernBonus.Spin.NONE;
        if (versusEnabled && naturalAttackEligible && attackCount > 0) {
            List<List<Boolean>> patterns = fullRows.stream().map(row -> {
                List<Boolean> line = new ArrayList<>();
                for (int col = 0; col < Board.WIDTH; col++)
                    line.add(board.getCell(row, col) != 0 && !lastLockedCells.contains(new CellPosition(row, col)));
                return line;
            }).toList();
            List<List<Boolean>> attackRows = new ArrayList<>();
            for (int i = 0; i < attackCount; i++) attackRows.add(patterns.get(Math.min(i, patterns.size() - 1)));
            outgoingAttack = new AttackLines(attackRows);
        }
        Set<Integer> rows = new TreeSet<>(requestedRows);
        rows.addAll(fullRows);
        clearingRows = List.copyOf(rows);
        if (clearingRows.isEmpty()) {
            spawnAfterLanding();
        } else {
            clearingElapsedMs = 0;
            state = GameState.CLEARING;
        }
    }
    public int getItemEffectRemainingMs() {
        return pendingEffect == null ? 0 : pendingEffect.effectDurationMs() - effectElapsedMs;
    }
    /** 줄 삭제와 동일한 게임 시계를 사용하며, 일시정지는 연출도 멈춘다. */
    public void advanceItemEffect(int elapsedMs) {
        if (elapsedMs < 0) throw new IllegalArgumentException("Negative elapsed time");
        if (state != GameState.ITEM_EFFECT) return;
        int duration = pendingEffect.effectDurationMs();
        effectElapsedMs = (int) Math.min(duration, (long) effectElapsedMs + elapsedMs);
        if (effectElapsedMs < duration) return;
        pendingEffect.onLock(board, effectOrigin.row(), effectOrigin.col(), penalties);
        Set<Integer> requestedRows = pendingEffect.rowsToClear(board, effectOrigin.row(), effectOrigin.col());
        pendingEffect = null;
        effectOrigin = null;
        effectCells = List.of();
        state = GameState.PLAYING;
        resolveLockedBoard(requestedRows);
    }
    /** Controller가 경과시간을 전달한다. 일시정지는 삭제 시간도 멈춘다. */
    public void advanceClear(int elapsedMs) {
        if (elapsedMs < 0) throw new IllegalArgumentException("Negative elapsed time");
        if (state != GameState.CLEARING) return;
        clearingElapsedMs = (int) Math.min(LINE_CLEAR_DURATION_MS, (long) clearingElapsedMs + elapsedMs);
        if (clearingElapsedMs < LINE_CLEAR_DURATION_MS) return;
        AttackLines attack = outgoingAttack;
        outgoingAttack = AttackLines.EMPTY;
        if (!attack.isEmpty()) attackListener.onAttack(attack);
        int previousLevel = totalClearedLines / LINES_PER_SPEED_UP;
        lastClearedLines = board.removeRows(clearingRows);
        totalClearedLines += lastClearedLines;
        if (config.mode() == GameMode.ITEM) {
            itemProgress += lastClearedLines;
            pendingItems += itemProgress / itemLineInterval;
            itemProgress %= itemLineInterval;
        }
        int level = previousLevel + 1;
        score += scoring.linePoints(lastClearedLines, level);
        if (board.isBlank()) score += scoring.allClearPoints(lastClearedLines, level);
        if (modernRules && bonusLines > 0) {
            score += ModernBonus.bonusPoints(scoring, bonusLines, bonusSpin, bonusBackToBack, bonusCombo, level);
            bonusLines = 0;
        }
        int currentLevel = totalClearedLines / LINES_PER_SPEED_UP;
        for (int i = previousLevel; i < currentLevel; i++) increaseSpeed();
        clearingRows = List.of();
        state = GameState.PLAYING;
        spawnAfterLanding();
    }
    private void spawnAfterLanding() {
        boolean fits = board.insertGarbage(getPendingAttack());
        pendingAttack.clear();
        lastLockedCells = List.of();
        if (!fits || !spawnBlock()) {
            state = GameState.GAME_OVER;
            penalties.reset();
            demoRequestedItem = null;
        } else {
            holdUsed = false;
        }
    }
    /** 바닥이나 쌓인 블록 위에 닿아 있어 한 칸 더 내려갈 수 없는지. */
    public boolean isGrounded() {
        if (state != GameState.PLAYING || currentBlock instanceof WeightPiece) return false;
        currentBlock.move(1, 0);
        boolean blocked = !board.canPlace(currentBlock);
        currentBlock.move(-1, 0);
        return blocked;
    }
    public boolean isModernRules() { return modernRules; }
    /** 마지막으로 보여 줄 T-스핀·백투백·콤보 글. 새 알림이 생길 때마다 seq가 1씩 늘어난다. */
    public String getClearBanner() { return clearBanner; }
    public int getClearBannerSeq() { return clearBannerSeq; }

    /** 회전이 막히면 제자리 → 좌우 1·2칸(I 블록은 3칸까지) → 위 1칸(바닥 킥) 순으로 밀어 넣어 본다. 모두 막히면 회전하지 않는다. */
    private static final int[][] KICKS = {{0, 0}, {0, -1}, {0, 1}, {0, -2}, {0, 2}, {0, -3}, {0, 3}, {-1, 0}, {-1, -1}, {-1, 1}};
    public boolean rotateClockwise() {
        if (state != GameState.PLAYING || penalties.rotationLocked() || !currentBlock.canRotate()) return false;
        currentBlock.rotateClockwise();
        for (int[] kick : modernRules ? KICKS : new int[][] {{0, 0}}) {
            if (Math.abs(kick[1]) == 3 && currentBlock.getType() != TetrominoType.I) continue;
            currentBlock.move(kick[0], kick[1]);
            if (board.canPlace(currentBlock)) { lastMoveRotation = true; return true; }
            currentBlock.move(-kick[0], -kick[1]);
        }
        currentBlock.rotateCounterClockwise();
        return false;
    }
    public Tetromino createRandomTetromino() { return generator.next(); }
    /** 10줄마다 새 NEXT에 공통 목록에서 선택한 아이템을 지급한다. */
    private Tetromino createNextTetromino() {
        if (!pushedBack.isEmpty()) return pushedBack.pollFirst(); // 보관 교체로 밀려난 블록을 먼저 쓴다
        Tetromino piece = createRandomTetromino();
        if (isItemDemoEnabled() && demoRequestedItem != null && demoRequestedItem.isAvailable(penalties)) {
            piece = new RandomItemAssigner(List.of(demoRequestedItem), new Random()).award(piece, penalties);
            demoRequestedItem.onAssigned(penalties);
            demoRequestedItem = null;
        } else if (config.mode() == GameMode.ITEM && pendingItems > 0) {
            piece = itemAssigner.award(piece, penalties);
            if (piece.getItem() != null) piece.getItem().item().onAssigned(penalties);
            pendingItems--;
        }
        return piece;
    }
    public int getClearRemainingMs() { return LINE_CLEAR_DURATION_MS - clearingElapsedMs; }
    public boolean spawnBlock() {
        if (state != GameState.PLAYING || !placeAtSpawn(nextBlock)) return false;
        currentBlock = nextBlock;
        lastMoveRotation = false;
        penalties.activatePending();
        if (config.mode() == GameMode.ITEM && currentBlock.getItem() != null) {
            currentBlock.getItem().item().onSpawn(penalties);
        }
        nextBlock = createNextTetromino();
        return true;
    }
    /**
     * 생성 자리가 막혔으면 보드 위 숨은 줄로 한 칸씩 올려 본다. 맨 아래 줄은 보드 안에 남는 높이까지만 올린다.
     * 놓을 수 없으면 원래 자리로 돌리고 false.
     */
    private boolean placeAtSpawn(Tetromino piece) {
        int maxLift = Math.min(Board.HIDDEN_ROWS, piece.getShape().length - 1);
        for (int lift = 0; lift <= maxLift; lift++) {
            if (board.canPlace(piece)) return true;
            if (lift < maxLift) piece.move(-1, 0);
        }
        piece.move(maxLift, 0);
        return false;
    }
    /** 블록 칸 중 하나라도 보드 위 숨은 줄에 있는지. */
    private static boolean abovePlayfield(Tetromino piece) {
        int[][] shape = piece.getShape();
        for (int r = 0; r < shape.length; r++)
            for (int c = 0; c < shape[r].length; c++)
                if (shape[r][c] != 0 && piece.getRow() + r < 0) return true;
        return false;
    }
    public int hardDrop() {
        if (state != GameState.PLAYING) return 0;
        // 무게추 하드 드롭: 누른 높이에서 바로 파괴를 시작한다(낙하 점수 없음).
        if (currentBlock instanceof WeightPiece weight) {
            if (!weight.isAnchored()) anchorWeight(weight);
            return 0;
        }
        int droppedRows = 0;
        while (moveDown()) droppedRows++;
        return droppedRows;
    }

    public boolean isWeightDrilling() {
        return state == GameState.PLAYING && currentBlock instanceof WeightPiece weight && weight.isAnchored();
    }
    public void tick() {
        if (state == GameState.PLAYING && currentBlock instanceof WeightPiece weight && weight.isAnchored()) {
            drillOneRow(weight); // 파괴 중에는 낙하 틱마다 한 칸
            return;
        }
        moveDown();
    }

    public void pause() {
        if (state != GameState.PAUSED && state != GameState.GAME_OVER) {
            stateBeforePause = state;
            state = GameState.PAUSED;
        }
    }
    public void resume() { if (state == GameState.PAUSED) state = stateBeforePause; }
    /** 기본 간격을 바꿔도 이미 도달한 가속 단계는 유지한다. */
    public void setBaseDropIntervalMs(int intervalMs) {
        if (intervalMs < MIN_DROP_INTERVAL_MS)
            throw new IllegalArgumentException("기본 낙하 간격은 200ms 이상이어야 합니다.");
        baseDropIntervalMs = intervalMs;
        updateDropInterval();
    }
    public void increaseSpeed() {
        speedUpCount++;
        updateDropInterval();
    }
    private void updateDropInterval() {
        dropIntervalMs = (int) Math.max(MIN_DROP_INTERVAL_MS,
                baseDropIntervalMs - speedUpCount * config.difficulty().speedStepMs());
    }
    /** 기존 fixture 호환. UI는 snapshot을 사용한다. */
    public void setCurrentBlock(Tetromino block) { currentBlock = Objects.requireNonNull(block); }
}
