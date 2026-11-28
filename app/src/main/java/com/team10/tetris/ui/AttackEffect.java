package com.team10.tetris.ui;

import java.util.ArrayList;
import java.util.List;
import javafx.geometry.Rectangle2D;
import javafx.scene.canvas.Canvas;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;

/** 공격을 보드 사이로 날리고 수신 보드를 짧게 강조한다. 게임 시계만 사용한다. */
public final class AttackEffect extends Canvas {
    private static final int FLIGHT_MS = 360, IMPACT_MS = 240;
    private final Rectangle2D[] boards;
    private final long[] seen = {-1, -1};
    private final List<Shot> shots = new ArrayList<>();
    private static final class Shot {
        final int source, lines;
        int age;
        Shot(int source, int lines) { this.source = source; this.lines = lines; }
    }

    public AttackEffect(Rectangle2D left, Rectangle2D right) {
        super(DesignStage.WIDTH, DesignStage.HEIGHT);
        boards = new Rectangle2D[]{left, right};
        setId("attack-effect");
        setMouseTransparent(true);
        setVisible(false);
    }

    /** 누적 전송 줄 수의 증가만 표시한다. 최초 관찰에서 지난 공격은 재생하지 않는다. */
    public void observe(int source, long totalLines) {
        long before = seen[source];
        seen[source] = totalLines;
        if (before >= 0 && totalLines > before) {
            shots.add(new Shot(source, (int) Math.min(Integer.MAX_VALUE, totalLines - before)));
            draw();
        }
    }

    public void advance(int ms) {
        if (ms < 0) throw new IllegalArgumentException("Negative elapsed time");
        if (shots.isEmpty()) return;
        for (Shot shot : shots) shot.age = (int) Math.min(FLIGHT_MS + IMPACT_MS, (long) shot.age + ms);
        shots.removeIf(shot -> shot.age >= FLIGHT_MS + IMPACT_MS);
        draw();
    }

    private void draw() {
        var g = getGraphicsContext2D();
        g.clearRect(0, 0, getWidth(), getHeight());
        setVisible(!shots.isEmpty());
        for (Shot shot : shots) {
            Rectangle2D from = boards[shot.source], to = boards[1 - shot.source];
            if (shot.age < FLIGHT_MS) {
                double t = (double) shot.age / FLIGHT_MS;
                double x = from.getMinX() + from.getWidth() / 2;
                double y = from.getMinY() + from.getHeight() / 2;
                double dx = to.getMinX() + to.getWidth() / 2 - x;
                double dy = to.getMinY() + to.getHeight() / 2 - y;
                for (int tail = 5; tail >= 0; tail--) {
                    double p = Math.max(0, t - tail * .035);
                    g.setFill(Color.rgb(255, 170 + tail * 10, 50, 1.0 - tail * .15));
                    double radius = 10 - tail;
                    g.fillOval(x + dx * p - radius, y + dy * p - Math.sin(Math.PI * p) * 80 - radius,
                            radius * 2, radius * 2);
                }
                g.setFill(Color.WHITE);
                g.setFont(Font.font(18));
                g.fillText("+" + shot.lines, x + dx * t + 14, y + dy * t - Math.sin(Math.PI * t) * 80);
            } else {
                double opacity = 1 - (double) (shot.age - FLIGHT_MS) / IMPACT_MS;
                g.setStroke(Color.rgb(255, 100, 60, opacity));
                g.setLineWidth(6);
                g.strokeRect(to.getMinX() - 3, to.getMinY() - 3, to.getWidth() + 6, to.getHeight() + 6);
            }
        }
    }
}
