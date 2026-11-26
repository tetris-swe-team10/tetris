package com.team10.tetris.achievement;

import com.team10.tetris.game.versus.PlayerSide;
import com.team10.tetris.game.versus.VersusResult;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/**
 * 도전과제 달성 여부와 대전 승수·연승을 파일에 저장한다.
 * 같은 PC 대전은 계정이 없으므로 승수와 연승은 1P/2P 자리별로 센다.
 */
public final class AchievementManager {
    public static final int WINS_GOAL = 5;
    public static final int STREAK_GOAL = 5;

    private final Path file;
    private final Set<Achievement> unlocked = EnumSet.noneOf(Achievement.class);
    private final Map<PlayerSide, Integer> wins = new EnumMap<>(PlayerSide.class);
    private final Map<PlayerSide, Integer> streak = new EnumMap<>(PlayerSide.class);

    public AchievementManager() {
        this(Path.of(System.getProperty("user.home"), ".team10-tetris", "achievements.properties"));
    }

    public AchievementManager(Path file) {
        this.file = file;
        for (PlayerSide side : PlayerSide.values()) { wins.put(side, 0); streak.put(side, 0); }
        load();
    }

    public boolean isUnlocked(Achievement achievement) { return unlocked.contains(achievement); }
    public int wins(PlayerSide side) { return wins.get(side); }
    public int streak(PlayerSide side) { return streak.get(side); }

    /** 한 판이 끝났을 때 호출한다. 이번에 새로 달성한 도전과제를 돌려준다. */
    public List<Achievement> recordScore(int score) {
        List<Achievement> fresh = new ArrayList<>();
        for (Achievement achievement : Achievement.values())
            if (achievement.requiredScore() > 0 && score >= achievement.requiredScore()) unlock(achievement, fresh);
        if (!fresh.isEmpty()) save();
        return fresh;
    }

    /** 대전이 끝났을 때 호출한다. 무승부와 패배는 연승을 끊는다. */
    public List<Achievement> recordVersusResult(VersusResult result) {
        List<Achievement> fresh = new ArrayList<>();
        PlayerSide winner = result.winner();
        for (PlayerSide side : PlayerSide.values()) if (side != winner) streak.put(side, 0);
        if (winner != null) {
            int totalWins = wins.merge(winner, 1, Integer::sum);
            int run = streak.merge(winner, 1, Integer::sum);
            unlock(Achievement.FIRST_WIN, fresh);
            if (totalWins >= WINS_GOAL) unlock(Achievement.WINS_5, fresh);
            if (run >= STREAK_GOAL) unlock(Achievement.STREAK_5, fresh);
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
        for (PlayerSide side : PlayerSide.values()) {
            wins.put(side, count(properties, "wins." + side.name()));
            streak.put(side, count(properties, "streak." + side.name()));
        }
    }

    private static int count(Properties properties, String key) {
        try { return Math.max(0, Integer.parseInt(properties.getProperty(key, "0").trim())); }
        catch (NumberFormatException exception) { return 0; }
    }

    private void save() {
        Properties properties = new Properties();
        properties.setProperty("unlocked", String.join(",", unlocked.stream().map(Enum::name).toList()));
        for (PlayerSide side : PlayerSide.values()) {
            properties.setProperty("wins." + side.name(), String.valueOf(wins.get(side)));
            properties.setProperty("streak." + side.name(), String.valueOf(streak.get(side)));
        }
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
