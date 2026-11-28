package com.team10.tetris.server;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import com.team10.tetris.server.OnlineProtocol.*;

/** 서버가 소유하는 프로필·재화·구매·레이팅. 저장 성공 전 메모리 상태도 바꾸지 않는다. */
public final class AccountRepository {
    private record Stored(Account account, String tokenHash) implements Serializable { }
    private record Data(Map<UUID, Stored> accounts, Set<UUID> completed) implements Serializable { }
    private final Path file;
    private Data data = new Data(new HashMap<>(), new HashSet<>());
    private final SecureRandom random = new SecureRandom();
    public static final List<Skin> SKINS = List.of(new Skin("default", "기본", 0), new Skin("armin", "아르민", 20));

    public AccountRepository(Path file) throws IOException {
        this.file = file.toAbsolutePath();
        if (Files.exists(this.file)) {
            try (var in = new AccountInput(Files.newInputStream(this.file))) {
                in.setObjectInputFilter(ObjectInputFilter.Config.createFilter(
                        "maxdepth=32;maxarray=100000;com.team10.tetris.**;java.lang.*;java.util.*;!*"));
                data = (Data) in.readObject();
                if (in.legacy) {
                    Path backup = this.file.resolveSibling(this.file.getFileName() + ".v1.bak");
                    if (!Files.exists(backup)) Files.copy(this.file, backup);
                }
            } catch (ClassNotFoundException | ClassCastException e) { throw new IOException("Invalid account store", e); }
        }
    }

    public synchronized Registered register(UUID id, String nickname) throws IOException {
        Objects.requireNonNull(id);
        if (data.accounts.containsKey(id)) throw new IllegalArgumentException("ID already registered; restore its token");
        byte[] secret = new byte[32]; random.nextBytes(secret);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
        var profile = new PublicProfile(id, nickname, Set.of("default"), "default");
        var account = new Account(profile, 0, 1000, 0, 0, 0, 0);
        Map<UUID, Stored> next = new HashMap<>(data.accounts);
        next.put(id, new Stored(account, hash(token)));
        persist(new Data(next, data.completed));
        return new Registered(id, token, account);
    }

    public synchronized Account authenticate(UUID id, String token) {
        Stored stored = data.accounts.get(id);
        if (stored == null || token == null || token.length() > 128 || !MessageDigest.isEqual(
                stored.tokenHash.getBytes(StandardCharsets.US_ASCII), hash(token).getBytes(StandardCharsets.US_ASCII)))
            throw new SecurityException("Invalid guest credentials");
        return stored.account;
    }

    public synchronized Account get(UUID id) { return Objects.requireNonNull(data.accounts.get(id), "Unknown account").account; }

    public synchronized Account rename(UUID id, String nickname) throws IOException {
        Account a = get(id); PublicProfile p = a.profile();
        return replace(id, new Account(new PublicProfile(id, nickname, p.ownedSkins(), p.equippedSkin()),
                a.coins(), a.rating(), a.rankedGames(), a.wins(), a.losses(), a.draws()));
    }

    public synchronized Account buy(UUID id, String skinId) throws IOException {
        Skin skin = SKINS.stream().filter(s -> s.id().equals(skinId)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown skin"));
        Account a = get(id); PublicProfile p = a.profile();
        if (p.ownedSkins().contains(skinId)) return a;
        if (a.coins() < skin.price()) throw new IllegalArgumentException("Not enough coins");
        Set<String> owned = new HashSet<>(p.ownedSkins()); owned.add(skinId);
        return replace(id, new Account(new PublicProfile(id, p.nickname(), owned, p.equippedSkin()),
                a.coins() - skin.price(), a.rating(), a.rankedGames(), a.wins(), a.losses(), a.draws()));
    }

    public synchronized Account equip(UUID id, String skin) throws IOException {
        Account a = get(id); PublicProfile p = a.profile();
        return replace(id, new Account(new PublicProfile(id, p.nickname(), p.ownedSkins(), skin),
                a.coins(), a.rating(), a.rankedGames(), a.wins(), a.losses(), a.draws()));
    }

    /** 서버 판정만 호출한다. 동일 match ID의 결과를 재전송해도 두 번 반영하지 않는다. */
    synchronized void finish(UUID matchId, Map<UUID, Integer> places, boolean ranked) throws IOException {
        if (data.completed.contains(matchId)) return;
        if (ranked && places.size() != 2) throw new IllegalArgumentException("Ranked matches require two players");
        Map<UUID, Stored> next = new HashMap<>(data.accounts);
        for (var entry : places.entrySet()) {
            UUID id = entry.getKey(); Account a = get(id);
            int delta = 0, win = 0, loss = 0, draw = 0;
            if (ranked) {
                var peer = places.entrySet().stream().filter(e -> !e.getKey().equals(id)).findFirst().orElseThrow();
                int comparison = Integer.compare(peer.getValue(), entry.getValue());
                double actual = comparison > 0 ? 1 : comparison < 0 ? 0 : .5;
                double expected = 1 / (1 + Math.pow(10, (get(peer.getKey()).rating() - a.rating()) / 400.0));
                delta = (int) Math.round(32 * (actual - expected));
                win = comparison > 0 ? 1 : 0; loss = comparison < 0 ? 1 : 0; draw = comparison == 0 ? 1 : 0;
            }
            Account updated = new Account(a.profile(), Math.addExact(a.coins(), entry.getValue() == 1 ? 10 : 5),
                    Math.max(0, a.rating() + delta), a.rankedGames() + (ranked ? 1 : 0),
                    a.wins() + win, a.losses() + loss, a.draws() + draw);
            next.put(id, new Stored(updated, data.accounts.get(id).tokenHash));
        }
        Set<UUID> completed = new HashSet<>(data.completed); completed.add(matchId);
        persist(new Data(next, completed));
    }

    public synchronized List<Rank> ranking(int limit) {
        if (limit < 1 || limit > 100) throw new IllegalArgumentException("Limit: 1..100");
        List<Account> accounts = data.accounts.values().stream().map(Stored::account).filter(a -> a.rankedGames() > 0)
                .sorted(Comparator.comparingInt(Account::rating).reversed().thenComparing(a -> a.profile().id().toString())).toList();
        List<Rank> result = new ArrayList<>();
        for (int i = 0; i < Math.min(limit, accounts.size()); i++) {
            Account a = accounts.get(i); result.add(new Rank(i + 1, a.profile().id(), a.profile().nickname(),
                    a.rating(), a.rankedGames(), a.wins(), a.losses(), a.draws()));
        }
        return List.copyOf(result);
    }

    private Account replace(UUID id, Account value) throws IOException {
        Map<UUID, Stored> next = new HashMap<>(data.accounts);
        next.put(id, new Stored(value, data.accounts.get(id).tokenHash));
        persist(new Data(next, data.completed));
        return value;
    }

    private void persist(Data next) throws IOException {
        // shortcut: 계정 전체를 한 파일에 저장한다. 이용자가 늘면 트랜잭션 DB로 교체한다.
        Files.createDirectories(file.getParent());
        Path temp = Files.createTempFile(file.getParent(), "accounts-", ".tmp");
        try {
            try (var out = new ObjectOutputStream(Files.newOutputStream(temp))) { out.writeObject(next); }
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            data = next;
        } finally { Files.deleteIfExists(temp); }
    }

    private static String hash(String token) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }

    /** PR #141 초기 계정 파일의 4필드 타입만 읽고, 비밀이 없는 새 전송 타입으로 변환한다. */
    private record LegacyProfile(UUID id, String nickname, Set<String> ownedSkins, String equippedSkin) implements Serializable { }
    private static final class AccountInput extends ObjectInputStream {
        boolean legacy;
        AccountInput(InputStream input) throws IOException { super(input); enableResolveObject(true); }
        @Override protected ObjectStreamClass readClassDescriptor() throws IOException, ClassNotFoundException {
            ObjectStreamClass descriptor = super.readClassDescriptor();
            if (descriptor.getName().equals("com.team10.tetris.profile.GuestProfile")
                    && descriptor.getFields().length == 4 && descriptor.getField("id") != null
                    && "Ljava/util/UUID;".equals(descriptor.getField("id").getTypeString())) {
                legacy = true;
                return ObjectStreamClass.lookup(LegacyProfile.class);
            }
            return descriptor;
        }
        @Override protected Object resolveObject(Object value) throws IOException {
            if (value instanceof LegacyProfile old) {
                Set<String> owned = new HashSet<>(old.ownedSkins()); owned.add("default");
                try { return new PublicProfile(old.id(), old.nickname(), owned, old.equippedSkin()); }
                catch (RuntimeException invalid) { throw new InvalidObjectException("Invalid legacy account profile"); }
            }
            return value;
        }
    }
}
