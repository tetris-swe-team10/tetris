package com.team10.tetris.score;

import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.GameMode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** TSV 영속성 및 모드/난이도별 상위10개 순위를 관리한다. */
public class ScoreboardManager {
    public static final int MAX_RECORDS = 10;
    public static final int UNRANKED = -1;
    private static final Comparator<GameRecord> ORDER = Comparator.comparingInt(GameRecord::score).reversed()
            .thenComparing(GameRecord::playedAt, Comparator.reverseOrder());
    private final Path filePath;

    public ScoreboardManager() {
        this(Path.of(System.getProperty("user.home"), ".team10-tetris", "scores.tsv"));
    }
    public ScoreboardManager(Path filePath) { this.filePath = filePath; }

    private String encode(GameRecord record) {
        String name = Base64.getEncoder().encodeToString(record.playerName().getBytes(StandardCharsets.UTF_8));
        return name + "\t" + record.score() + "\t" + record.clearedLines() + "\t" + record.playedAt()
                + "\t" + record.mode().name() + "\t" + record.difficulty().name() + System.lineSeparator();
    }

    public void save(GameRecord record) throws IOException {
        if (record == null) throw new IllegalArgumentException("게임 기록이 null일 수 없습니다.");
        Path parent = filePath.toAbsolutePath().getParent();
        Files.createDirectories(parent);
        Files.writeString(filePath, encode(record), StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    public List<GameRecord> getRecords() throws IOException {
        List<GameRecord> records = new ArrayList<>();
        if (!Files.exists(filePath)) return records;
        for (String line : Files.readAllLines(filePath, StandardCharsets.UTF_8)) {
            if (line.isBlank()) continue;
            String[] parts = line.split("\t", -1);
            if (parts.length != 4 && parts.length != 6) continue;
            try {
                records.add(new GameRecord(
                        new String(Base64.getDecoder().decode(parts[0]), StandardCharsets.UTF_8),
                        Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), LocalDateTime.parse(parts[3]),
                        parts.length == 4 ? GameMode.NORMAL : GameMode.valueOf(parts[4]),
                        parts.length == 4 ? Difficulty.NORMAL : Difficulty.valueOf(parts[5])));
            } catch (IllegalArgumentException | java.time.format.DateTimeParseException exception) {
                // 손상된 행만 건너뛴다. 파일 전체를 초기화하지 않는다.
            }
        }
        records.sort(ORDER);
        return records;
    }

    public List<GameRecord> getRecords(GameMode mode, Difficulty difficulty) throws IOException {
        Objects.requireNonNull(mode); Objects.requireNonNull(difficulty);
        return getRecords().stream().filter(r -> r.mode() == mode && r.difficulty() == difficulty).toList();
    }
    public List<GameRecord> getTopRecords(int limit) throws IOException {
        if (limit < 0) throw new IllegalArgumentException("조회 개수는 음수일 수 없습니다.");
        return getRecords().stream().limit(limit).toList();
    }
    public List<GameRecord> getTopRecords(GameMode mode, Difficulty difficulty, int limit) throws IOException {
        if (limit < 0) throw new IllegalArgumentException("조회 개수는 음수일 수 없습니다.");
        return getRecords(mode, difficulty).stream().limit(limit).toList();
    }
    public int getHighScore(GameMode mode, Difficulty difficulty) throws IOException {
        return getRecords(mode, difficulty).stream().findFirst().map(GameRecord::score).orElse(0);
    }
    public boolean isHighScore(int score, GameMode mode, Difficulty difficulty) throws IOException {
        if (score <= 0) return false;
        List<GameRecord> records = getRecords(mode, difficulty);
        return records.size() < MAX_RECORDS || score > records.get(MAX_RECORDS - 1).score();
    }
    public int saveAndGetRank(GameRecord record) throws IOException {
        if (record == null) throw new IllegalArgumentException("게임 기록이 null일 수 없습니다.");
        List<GameRecord> all = new ArrayList<>(getRecords());
        int existing = -1;
        for (int i = 0; i < all.size(); i++) {
            if (sameGame(all.get(i), record)) { existing = i; break; }
        }
        if (existing >= 0) {
            all.set(existing, record); // 재시도·이름 수정도 같은 판은 한 줄만 유지한다.
        } else {
            List<GameRecord> group = all.stream()
                    .filter(r -> r.mode() == record.mode() && r.difficulty() == record.difficulty()).toList();
            if (record.score() <= 0 || (group.size() >= MAX_RECORDS
                    && record.score() <= group.get(MAX_RECORDS - 1).score())) return UNRANKED;
            all.add(record);
        }
        all.sort(ORDER);
        List<GameRecord> kept = trim(all);
        StringBuilder content = new StringBuilder();
        for (GameRecord keptRecord : kept) content.append(encode(keptRecord));
        com.team10.tetris.io.AtomicFile.write(filePath, content.toString());
        int index = kept.stream().filter(r -> r.mode() == record.mode() && r.difficulty() == record.difficulty())
                .toList().indexOf(record);
        return index < 0 ? UNRANKED : index + 1;
    }
    public int saveAndGetRank(String playerName, int score, int clearedLines,
            GameMode mode, Difficulty difficulty) throws IOException {
        return saveAndGetRank(new GameRecord(playerName, score, clearedLines, LocalDateTime.now(), mode, difficulty));
    }
    public void clear() throws IOException { Files.deleteIfExists(filePath); }

    private static boolean sameGame(GameRecord a, GameRecord b) {
        return a.score() == b.score() && a.clearedLines() == b.clearedLines() && a.playedAt().equals(b.playedAt())
                && a.mode() == b.mode() && a.difficulty() == b.difficulty();
    }

    private static List<GameRecord> trim(List<GameRecord> all) {
        List<GameRecord> kept = new ArrayList<>();
        for (GameMode mode : GameMode.values()) {
            for (Difficulty difficulty : Difficulty.values()) {
                all.stream().filter(r -> r.mode() == mode && r.difficulty() == difficulty)
                        .limit(MAX_RECORDS).forEach(kept::add);
            }
        }
        return kept;
    }
}
