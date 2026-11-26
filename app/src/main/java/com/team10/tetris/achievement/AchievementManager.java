package com.team10.tetris.achievement;

import com.team10.tetris.p2p.P2pMatch;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;

/**
 * 도전과제 달성 여부와 대전 승수·연승을 파일에 저장한다.
 * 대전 승리는 **P2P 대전에서 내가 이긴 판만** 센다(같은 PC 대전은 한 사람이 두 자리를 다 치를 수 있어 세지 않는다).
 */
public final class AchievementManager {
    public static final int WINS_GOAL = 5;
    public static final int STREAK_GOAL = 5;

    private final Path file;
    private final Set<Achievement> unlocked = EnumSet.noneOf(Achievement.class);
    private int wins;
    private int streak;

    public AchievementManager() {
        this(Path.of(System.getProperty("user.home"), ".team10-tetris", "achievements.properties"));
    }

    public AchievementManager(Path file) {
        this.file = file;
        load();
    }

    public boolean isUnlocked(Achievement achievement) { return unlocked.contains(achievement); }
    public int wins() { return wins; }
    public int streak() { return streak; }

    /** 한 판이 끝났을 때 호출한다. 이번에 새로 달성한 도전과제를 돌려준다. */
    public List<Achievement> recordScore(int score) {
        List<Achievement> fresh = new ArrayList<>();
        for (Achievement achievement : Achievement.values())
            if (achievement.requiredScore() > 0 && score >= achievement.requiredScore()) unlock(achievement, fresh);
        if (!fresh.isEmpty()) save();
        return fresh;
    }

    /**
     * P2P 대전이 끝났을 때 호출한다. 승리만 승수·연승을 올리고, 패배·무승부는 연승을 끊는다.
     * 연결 끊김은 승패가 아니므로 아무것도 바꾸지 않는다.
     */
    public List<Achievement> recordP2pResult(P2pMatch.Outcome outcome) {
        List<Achievement> fresh = new ArrayList<>();
        switch (outcome) {
            case WIN -> {
                wins++;
                streak++;
                unlock(Achievement.FIRST_WIN, fresh);
                if (wins >= WINS_GOAL) unlock(Achievement.WINS_5, fresh);
                if (streak >= STREAK_GOAL) unlock(Achievement.STREAK_5, fresh);
            }
            case LOSE, DRAW -> streak = 0;
            case DISCONNECTED -> { return fresh; }
        }
        save();
        return fresh;
    }

    private void unlock(Achievement achievement, List<Achievement> fresh) {
        if (unlocked.add(achievement)) fresh.add(achievement);
    }

    private void load() {
        if (!Files.exists(file)) return;
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (IOException | IllegalArgumentException exception) {
            return; // 읽을 수 없으면 처음부터 다시 센다. 다음 저장 때 새 파일로 바뀐다.
        }
        for (String name : properties.getProperty("unlocked", "").split(",")) {
            try { unlocked.add(Achievement.valueOf(name.trim())); } catch (IllegalArgumentException ignored) { }
        }
        wins = count(properties, "wins");
        streak = count(properties, "streak");
    }

    private static int count(Properties properties, String key) {
        try { return Math.max(0, Integer.parseInt(properties.getProperty(key, "0").trim())); }
        catch (NumberFormatException exception) { return 0; }
    }

    private void save() {
        Properties properties = new Properties();
        properties.setProperty("unlocked", String.join(",", unlocked.stream().map(Enum::name).toList()));
        properties.setProperty("wins", String.valueOf(wins));
        properties.setProperty("streak", String.valueOf(streak));
        Path target = file.toAbsolutePath();
        Path temporary = null;
        try {
            Files.createDirectories(target.getParent());
            temporary = Files.createTempFile(target.getParent(), "achievements-", ".tmp");
            try (Writer writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                properties.store(writer, "Tetris achievements");
            }
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException exception) {
            // shortcut: 저장에 실패해도 이번 실행 중에는 메모리 값으로 계속 동작한다. 필요하면 화면에 알림을 추가한다.
        } finally {
            if (temporary != null) try { Files.deleteIfExists(temporary); } catch (IOException ignored) { }
        }
    }
}
