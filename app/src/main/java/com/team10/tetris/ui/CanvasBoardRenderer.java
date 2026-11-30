package com.team10.tetris.ui;

import com.team10.tetris.game.Board;
import com.team10.tetris.game.GameSnapshot;
import com.team10.tetris.game.PieceSnapshot;
import com.team10.tetris.game.TetrominoType;
import com.team10.tetris.game.versus.AttackLines;

import javafx.geometry.VPos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.TextAlignment;

/**
 * {@link BoardRenderer}의 공용 구현. {@link GameView}의 그리기 코드를 그대로 옮겼다.
 *
 * <p>스냅샷만 보고 그리므로 1인 게임, 같은 PC 대전, P2P 상대 보드에서 같이 쓴다.
 * 칸 크기는 캔버스 크기에서 계산한다(보드: 폭 / {@link Board#WIDTH}, NEXT: 짧은 변 / 5).
 * 1인 게임의 280×560 보드와 120×120 NEXT 캔버스에서는 기존과 같은 28px·24px 칸이 된다.
 */
public final class CanvasBoardRenderer implements BoardRenderer {

    // 무늬 간격은 칸 폭의 약 22%, 선 굵기는 1.75px
    private static final double PATTERN_SPACING_RATIO = 0.22;
    private static final double PATTERN_LINE_WIDTH = 1.75;
    private static final double OUTLINE_WIDTH = 1.5;
    private static final int PREVIEW_CELLS = 5;
    private static final double BEVEL_RATIO = 0.1;
    private static final Color BEVEL_LIGHT = Color.rgb(255, 255, 255, 0.38);
    private static final Color BEVEL_DARK = Color.rgb(0, 0, 0, 0.34);

    static final Color BOARD_BACKGROUND = Color.web("#120C0A");
    static final Color BLACKOUT_BACKGROUND = Color.web("#010205");
    static final Color PANEL_BACKGROUND = Color.web("#1A1411");

    private static final Color CHECKER_DARK = Color.web("#1A1511");
    private static final Color CHECKER_LIGHT = Color.web("#211A15");
    private final boolean checkerboard;

    public CanvasBoardRenderer() {
        this(false);
    }

    public CanvasBoardRenderer(boolean checkerboard) {
        this.checkerboard = checkerboard;
    }

    private BlockPalette palette = BlockPalette.NORMAL;

    @Override
    public void setPalette(BlockPalette palette) {
        this.palette = palette == null ? BlockPalette.NORMAL : palette;
    }

    @Override
    public void drawBoard(Canvas canvas, GameSnapshot snapshot) {
        drawBoard(canvas, snapshot, null);
    }

    /** Local effect marker in board coordinates, retained while the active piece is hidden. */
    void drawBoard(Canvas canvas, GameSnapshot snapshot, PieceSnapshot.ItemMarker effectItem) {
        GraphicsContext gc = canvas.getGraphicsContext2D();
        gc.setImageSmoothing(false);
        double cell = canvas.getWidth() / Board.WIDTH;

        gc.setFill(snapshot.blackoutActive() ? BLACKOUT_BACKGROUND : BOARD_BACKGROUND);
        gc.fillRect(0, 0, canvas.getWidth(), canvas.getHeight());
        if (checkerboard && !snapshot.blackoutActive()) {
            for (int row = 0; row < Board.HEIGHT; row++) {
                for (int col = 0; col < Board.WIDTH; col++) {
                    gc.setFill((row + col) % 2 == 0 ? CHECKER_DARK : CHECKER_LIGHT);
                    gc.fillRect(col * cell, row * cell, cell, cell);
                }
            }
        }

        // 안내선은 고정 블록 뒤에 그려 쌓인 블록을 가리지 않는다.
        PieceSnapshot ghost = snapshot.ghostBlock();
        if (ghost != null) {
            drawDropGuides(gc, snapshot.currentBlock(), ghost, cell);
            var current = snapshot.currentBlock();
            if (checkerboard && current.item() != null && "W".equals(current.item().symbol())) {
                double x = (current.col() + current.item().col()) * cell;
                double y = (current.row() + current.item().row() + 1) * cell;
                gc.setFill(Color.rgb(200, 66, 43, .18));
                double width = Math.min(4 * cell, canvas.getWidth() - x);
                gc.fillRect(x, y, width, canvas.getHeight() - y);
            }
        }

        // 고정 블록은 조작 블록의 실제 점유 영역 중심에서 지름 4칸만 보인다.
        gc.save();
        if (snapshot.blackoutActive() && snapshot.currentBlock() != null) {
            PieceSnapshot focus = snapshot.currentBlock();
            int minRow = Integer.MAX_VALUE, maxRow = -1, minCol = Integer.MAX_VALUE, maxCol = -1;
            for (int r = 0; r < focus.shape().size(); r++) {
                for (int c = 0; c < focus.shape().get(r).size(); c++) {
                    if (focus.shape().get(r).get(c) != 0) {
                        minRow = Math.min(minRow, r); maxRow = Math.max(maxRow, r);
                        minCol = Math.min(minCol, c); maxCol = Math.max(maxCol, c);
                    }
                }
            }
            double cx = (focus.col() + (minCol + maxCol + 1) / 2.0) * cell;
            double cy = (focus.row() + (minRow + maxRow + 1) / 2.0) * cell;
            gc.beginPath();
            gc.arc(cx, cy, 2 * cell, 2 * cell, 0, 360);
            gc.closePath();
            gc.clip();
            gc.setFill(Color.web("#1E1612"));
            gc.fillRect(0, 0, canvas.getWidth(), canvas.getHeight());
        }
        // 고정된 블록 (받은 공격 줄은 회색)
        for (int row = 0; row < Board.HEIGHT; row++) {
            for (int col = 0; col < Board.WIDTH; col++) {
                if (snapshot.cells().get(row).get(col) != 0) {
                    double x = col * cell + 1;
                    double y = row * cell + 1;
                    if (snapshot.isGarbage(row, col)) {
                        gc.drawImage(BlockArtwork.GARBAGE, x, y, cell - 2, cell - 2);
                    } else {
                        drawSwatch(gc, x, y, cell - 2, palette, snapshot.cellTypes().get(row).get(col));
                    }
                }
            }
        }

        gc.restore();

        if (ghost != null && ghost.row() > snapshot.currentBlock().row()) drawGhost(gc, ghost, cell);

        // 현재 블록
        if (snapshot.currentBlock() != null) {
            PieceSnapshot block = snapshot.currentBlock();
            var shape = block.shape();

            for (int row = 0; row < shape.size(); row++) {
                for (int col = 0; col < shape.get(row).size(); col++) {
                    if (shape.get(row).get(col) == 1) {
                        drawSwatch(gc, (block.col() + col) * cell + 1, (block.row() + row) * cell + 1,
                                cell - 2, palette, block.type());
                    }
                }
            }
            drawItemMarkers(gc, block, block.col() * cell, block.row() * cell, cell);
        }

        // 삭제 예정 행과 아이템 효과는 압축 전 좌표에 표시한다.
        boolean lineItem = checkerboard && effectItem != null && "L".equals(effectItem.symbol());
        for (int row : snapshot.clearingRows()) {
            gc.setFill(lineItem && row == effectItem.row()
                    ? Color.web("#FFD174", .8) : Color.rgb(255, 255, 255, .75));
            gc.fillRect(0, row * cell, canvas.getWidth(), cell);
        }
        if (snapshot.effectFlashVisible()) {
            boolean bomb = checkerboard && effectItem != null && "E".equals(effectItem.symbol());
            gc.setFill(bomb ? Color.web("#FB9159", .65) : Color.rgb(255, 255, 255, .75));
            if (bomb) gc.setStroke(Color.web("#FFAD66"));
            for (var target : snapshot.effectCells()) {
                double x = target.col() * cell, y = target.row() * cell;
                gc.fillRect(x, y, cell, cell);
                if (bomb) gc.strokeRect(x + 1, y + 1, cell - 2, cell - 2);
            }
        }

        if (checkerboard && !snapshot.blackoutActive()) return;

        // 어두운 화면에서도 셀 경계를 구분할 수 있도록 밝기를 확보한다.
        gc.setStroke(Color.web("#3A2E26"));

        for (int row = 0; row < Board.HEIGHT; row++) {
            for (int col = 0; col < Board.WIDTH; col++) {
                gc.strokeRect(col * cell, row * cell, cell, cell);
            }
        }
    }

    /**
     * 보드 캔버스 바로 위에 붙는 숨은 줄 높이의 투명 캔버스를 만든다. 보드의 위치·크기·배율·흔들림을 따라간다.
     * 만든 캔버스는 보드와 같은 부모에, 보드 뒤에 넣는다.
     */
    public static Canvas overflowAbove(Canvas board) {
        Canvas overflow = new Canvas();
        overflow.setMouseTransparent(true);
        overflow.widthProperty().bind(board.widthProperty());
        overflow.heightProperty().bind(board.widthProperty().divide(Board.WIDTH).multiply(Board.HIDDEN_ROWS));
        overflow.scaleXProperty().bind(board.scaleXProperty());
        overflow.scaleYProperty().bind(board.scaleYProperty());
        overflow.translateXProperty().bind(board.translateXProperty());
        overflow.translateYProperty().bind(board.translateYProperty());
        overflow.layoutXProperty().bind(board.layoutXProperty());
        // 배율은 가운데 기준이라, 보드가 보이는 윗변에 넘침 칸의 보이는 아랫변을 맞춘다.
        overflow.layoutYProperty().bind(javafx.beans.binding.Bindings.createDoubleBinding(() -> {
            double scale = board.getScaleY();
            double boardTop = board.getLayoutY() + board.getHeight() * (1 - scale) / 2;
            return boardTop - overflow.getHeight() * (1 + scale) / 2;
        }, board.layoutYProperty(), board.heightProperty(), board.scaleYProperty(), overflow.heightProperty()));
        return overflow;
    }

    /** 보드 바로 위 캔버스(숨은 줄 높이)에 조작 블록 중 보드 위로 튀어나온 칸만 그린다. 없으면 투명하다. */
    @Override
    public void drawOverflow(Canvas canvas, GameSnapshot snapshot) {
        GraphicsContext gc = canvas.getGraphicsContext2D();
        gc.clearRect(0, 0, canvas.getWidth(), canvas.getHeight());
        PieceSnapshot block = snapshot.currentBlock();
        if (block == null || snapshot.blackoutActive()) return;
        double cell = canvas.getWidth() / Board.WIDTH;
        for (int r = 0; r < block.shape().size(); r++) {
            for (int c = 0; c < block.shape().get(r).size(); c++) {
                int row = block.row() + r;
                if (block.shape().get(r).get(c) != 1 || row >= 0 || row < -Board.HIDDEN_ROWS) continue;
                drawSwatch(gc, (block.col() + c) * cell + 1, (Board.HIDDEN_ROWS + row) * cell + 1,
                        cell - 2, palette, block.type());
            }
        }
    }

    @Override
    public void drawNext(Canvas canvas, GameSnapshot snapshot) {
        drawPreview(canvas, snapshot.nextBlock(), false);
    }

    @Override
    public void drawHold(Canvas canvas, GameSnapshot snapshot) {
        drawPreview(canvas, snapshot.holdBlock(), snapshot.holdUsed());
    }

    private void drawPreview(Canvas canvas, PieceSnapshot piece, boolean dimmed) {
        GraphicsContext gc = canvas.getGraphicsContext2D();
        gc.setImageSmoothing(false);
        clearPreview(canvas, gc);
        if (piece == null) return;
        var shape = piece.shape();

        int top = shape.size(), bottom = -1, left = Integer.MAX_VALUE, right = -1;
        for (int row = 0; row < shape.size(); row++) {
            for (int col = 0; col < shape.get(row).size(); col++) {
                if (shape.get(row).get(col) == 0) continue;
                top = Math.min(top, row);
                bottom = Math.max(bottom, row);
                left = Math.min(left, col);
                right = Math.max(right, col);
            }
        }
        if (bottom < 0) return;
        int columns = right - left + 1, rows = bottom - top + 1;
        double fit = Math.min(canvas.getWidth() / columns, canvas.getHeight() / rows);
        int cell = (int) Math.min(fit, checkerboard ? 22 : Math.min(canvas.getWidth(), canvas.getHeight()) / PREVIEW_CELLS);
        if (cell <= 2) return;
        int x = ((int) canvas.getWidth() - columns * cell) / 2 - left * cell;
        int y = ((int) canvas.getHeight() - rows * cell) / 2 - top * cell;
        gc.save();
        if (dimmed) gc.setGlobalAlpha(0.35);
        for (int row = top; row <= bottom; row++) {
            for (int col = left; col < shape.get(row).size() && col <= right; col++) {
                if (shape.get(row).get(col) == 1) {
                    drawSwatch(gc, x + col * cell, y + row * cell, cell - 2, palette, piece.type());
                }
            }
        }
        drawItemMarkers(gc, piece, x, y, cell);
        gc.restore();
    }

    private void clearPreview(Canvas canvas, GraphicsContext gc) {
        if (checkerboard) {
            gc.clearRect(0, 0, canvas.getWidth(), canvas.getHeight());
        } else {
            gc.setFill(PANEL_BACKGROUND);
            gc.fillRect(0, 0, canvas.getWidth(), canvas.getHeight());
        }
    }

    /** 대기 줄을 캔버스 아래쪽에 붙여 그린다. 마지막 줄(가장 아래에 들어갈 줄)이 맨 아래에 온다. */
    @Override
    public void drawPendingAttack(Canvas canvas, AttackLines pending) {
        GraphicsContext gc = canvas.getGraphicsContext2D();
        gc.setImageSmoothing(false);
        gc.setFill(PANEL_BACKGROUND);
        gc.fillRect(0, 0, canvas.getWidth(), canvas.getHeight());
        double cell = canvas.getWidth() / Board.WIDTH;
        double bottom = canvas.getHeight();
        if (checkerboard && cell > 0) {
            gc.setStroke(Color.web("#36271e"));
            double top = Math.max(0, bottom - cell * AttackLines.MAX_PENDING_LINES);
            for (int col = 0; col <= Board.WIDTH; col++) gc.strokeLine(col * cell, top, col * cell, bottom);
            for (int row = 0; row <= AttackLines.MAX_PENDING_LINES; row++) {
                double y = bottom - row * cell;
                if (y >= 0) gc.strokeLine(0, y, canvas.getWidth(), y);
            }
        }
        if (pending == null || pending.isEmpty()) return;
        for (int r = 0; r < pending.size(); r++) {
            double y = bottom - (pending.size() - r) * cell;
            for (int c = 0; c < Board.WIDTH; c++) {
                if (pending.rows().get(r).get(c)) {
                    gc.drawImage(BlockArtwork.GARBAGE, c * cell + 1, y + 1, cell - 2, cell - 2);
                }
            }
        }
    }

    /** 좌우 끝 열의 실제 점유 칸을 기준으로 현재 블록 아래와 착지 위치 위를 연결한다. */
    private static void drawDropGuides(GraphicsContext gc, PieceSnapshot current, PieceSnapshot ghost, double cell) {
        if (ghost.row() <= current.row()) return;
        int left = Integer.MAX_VALUE, right = -1;
        for (var row : current.shape()) {
            for (int col = 0; col < row.size(); col++) {
                if (row.get(col) != 0) { left = Math.min(left, col); right = Math.max(right, col); }
            }
        }
        gc.save();
        gc.setStroke(Color.web("#CBD5E1", 0.42));
        gc.setLineWidth(1);
        gc.setLineDashes(5, 5);
        for (int side = 0; side < 2; side++) {
            int col = side == 0 ? left : right;
            int top = -1, bottom = -1;
            for (int row = 0; row < current.shape().size(); row++) {
                if (current.shape().get(row).get(col) != 0) {
                    if (top < 0) top = row;
                    bottom = row;
                }
            }
            double start = (current.row() + bottom + 1) * cell;
            double end = (ghost.row() + top) * cell;
            double x = (current.col() + col + side) * cell + (side == 0 ? 2 : -2);
            if (end > start) gc.strokeLine(x, start, x, end);
        }
        gc.restore();
    }

    private static void drawGhost(GraphicsContext gc, PieceSnapshot ghost, double cell) {
        for (int row = 0; row < ghost.shape().size(); row++) {
            for (int col = 0; col < ghost.shape().get(row).size(); col++) {
                if (ghost.shape().get(row).get(col) == 0) continue;
                gc.drawImage(BlockArtwork.GHOST, (ghost.col() + col) * cell,
                        (ghost.row() + row) * cell, cell, cell);
            }
        }
    }

    /** 부착형은 한 칸, 블록형 아이템은 모든 점유 칸에 배지를 그린다. */
    private static void drawItemMarkers(GraphicsContext gc, PieceSnapshot piece, double x, double y, double size) {
        var item = piece.item();
        if (item == null) return;
        for (int r = 0; r < piece.shape().size(); r++) {
            for (int c = 0; c < piece.shape().get(r).size(); c++) {
                boolean marked = piece.isItemPiece()
                        ? piece.shape().get(r).get(c) != 0
                        : r == item.row() && c == item.col();
                if (marked) drawItemMarker(gc, x + c * size, y + r * size, size, item.symbol());
            }
        }
    }

    private static void drawItemMarker(GraphicsContext gc, double x, double y, double size, String symbol) {
        var pictogram = ItemPictogram.image(symbol);
        if (pictogram != null) {
            double frame = size * .78;
            double left = x + (size - frame) / 2;
            double top = y + (size - frame) / 2;
            double icon = size * .52;
            gc.save();
            gc.setFill(Color.web("#120c0a"));
            gc.fillRoundRect(left, top, frame, frame, 4, 4);
            gc.setStroke(Color.web("#e0b060"));
            gc.setLineWidth(1);
            gc.strokeRoundRect(left, top, frame, frame, 4, 4);
            gc.drawImage(pictogram, x + (size - icon) / 2, y + (size - icon) / 2, icon, icon);
            gc.restore();
            return;
        }
        gc.save();
        double inset = 3;
        gc.setFill(Color.web("#111827"));
        gc.fillRoundRect(x + inset, y + inset, size - 2 * inset, size - 2 * inset, 4, 4);
        gc.setStroke(Color.WHITE);
        gc.setLineWidth(1);
        gc.strokeRoundRect(x + inset, y + inset, size - 2 * inset, size - 2 * inset, 4, 4);
        gc.setFill(Color.WHITE);
        gc.setFont(AppFonts.bold(size * 0.64));
        gc.setTextAlign(TextAlignment.CENTER);
        gc.setTextBaseline(VPos.CENTER);
        gc.fillText(symbol, x + size / 2, y + size / 2, size - 6);
        gc.restore();
    }

    /** 설정 미리보기와 게임에서 같은 도안으로 한 칸을 그린다. */
    public static void drawSwatch(GraphicsContext gc, double x, double y, double size,
            BlockPalette palette, TetrominoType type) {
        var artwork = BlockArtwork.tile(palette, type);
        if (artwork == null) {
            drawSwatch(gc, x, y, size, palette.styleOf(type));
        } else {
            gc.drawImage(artwork, x, y, size, size);
        }
    }

    // 블록 한 칸: 채우기 → 무늬 → 입체 테두리(V13: 윗·왼쪽 밝게, 아래·오른쪽 어둡게) → 외곽선
    public static void drawSwatch(GraphicsContext gc, double x, double y, double size, BlockStyle style) {
        gc.setFill(style.fill());
        gc.fillRect(x, y, size, size);

        if (style.pattern() != BlockPattern.NONE) {
            // 무늬가 칸 밖으로 나가지 않도록 칸 영역으로 자름
            gc.save();
            gc.beginPath();
            gc.rect(x, y, size, size);
            gc.closePath();
            gc.clip();

            drawPattern(gc, x, y, size, style);

            gc.restore();
        }

        drawBevel(gc, x, y, size);

        gc.setStroke(BlockPalette.OUTLINE);
        gc.setLineWidth(OUTLINE_WIDTH);
        gc.strokeRect(x + OUTLINE_WIDTH / 2, y + OUTLINE_WIDTH / 2, size - OUTLINE_WIDTH, size - OUTLINE_WIDTH);
        gc.setLineWidth(1);
    }

    /**
     * V13 블록의 입체감: 외곽선 안쪽 가장자리에 윗·왼쪽은 밝은 띠, 아래·오른쪽은 어두운 띠를 얹는다.
     * 반투명이라 어떤 팔레트(색맹 모드 무늬 포함)의 색과 무늬도 그대로 읽힌다. 띠 폭은 칸 크기에 비례해(약 10%) 작은 NEXT·HOLD 칸에서도 보인다.
     */
    private static void drawBevel(GraphicsContext gc, double x, double y, double size) {
        double inner = size - 2 * OUTLINE_WIDTH;
        if (inner <= 4) return; // 너무 작은 칸은 생략
        double band = Math.max(1, inner * BEVEL_RATIO);
        double left = x + OUTLINE_WIDTH, top = y + OUTLINE_WIDTH;
        gc.setFill(BEVEL_LIGHT);
        gc.fillRect(left, top, inner, band);
        gc.fillRect(left, top + band, band, inner - band);
        gc.setFill(BEVEL_DARK);
        gc.fillRect(left + band, top + inner - band, inner - band, band);
        gc.fillRect(left + inner - band, top + band, band, inner - 2 * band);
    }

    // 무늬는 화면 기준으로 그려서 블록이 회전해도 방향이 바뀌지 않음
    private static void drawPattern(GraphicsContext gc, double x, double y, double size, BlockStyle style) {
        double spacing = size * PATTERN_SPACING_RATIO;

        gc.setStroke(style.patternColor());
        gc.setFill(style.patternColor());
        gc.setLineWidth(PATTERN_LINE_WIDTH);

        switch (style.pattern()) {
            case HORIZONTAL_LINES -> drawHorizontalLines(gc, x, y, size, spacing);
            case VERTICAL_LINES -> drawVerticalLines(gc, x, y, size, spacing);
            case GRID -> {
                drawHorizontalLines(gc, x, y, size, spacing);
                drawVerticalLines(gc, x, y, size, spacing);
            }
            case DIAGONAL_RIGHT -> drawDiagonalLines(gc, x, y, size, spacing, true);
            case DIAGONAL_LEFT -> drawDiagonalLines(gc, x, y, size, spacing, false);
            case CROSS_DIAGONAL -> {
                drawDiagonalLines(gc, x, y, size, spacing, true);
                drawDiagonalLines(gc, x, y, size, spacing, false);
            }
            case DOTS -> drawDots(gc, x, y, size);
            case NONE -> {
            }
        }
    }

    private static void drawHorizontalLines(GraphicsContext gc, double x, double y, double size, double spacing) {
        for (double offset = spacing; offset < size; offset += spacing) {
            gc.strokeLine(x, y + offset, x + size, y + offset);
        }
    }

    private static void drawVerticalLines(GraphicsContext gc, double x, double y, double size, double spacing) {
        for (double offset = spacing; offset < size; offset += spacing) {
            gc.strokeLine(x + offset, y, x + offset, y + size);
        }
    }

    // rising == true 이면 '/', false 이면 '\'
    private static void drawDiagonalLines(
            GraphicsContext gc, double x, double y, double size, double spacing, boolean rising) {
        // 선 사이의 수직 거리가 spacing이 되도록 가로 방향 간격을 넓힘
        double step = spacing * Math.sqrt(2);

        for (double offset = step; offset < size * 2; offset += step) {
            if (rising) {
                gc.strokeLine(x + offset - size, y + size, x + offset, y);
            } else {
                gc.strokeLine(x + offset - size, y, x + offset, y + size);
            }
        }
    }

    private static void drawDots(GraphicsContext gc, double x, double y, double size) {
        double radius = size * 0.11;

        for (double cy : new double[] {0.3, 0.7}) {
            for (double cx : new double[] {0.3, 0.7}) {
                gc.fillOval(x + size * cx - radius, y + size * cy - radius, radius * 2, radius * 2);
            }
        }
    }
}
