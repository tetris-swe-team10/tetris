package com.team10.tetris.server;

import java.io.IOException;
import java.util.Objects;
import java.util.UUID;
import com.team10.tetris.net.NetMessage;
import com.team10.tetris.profile.*;
import com.team10.tetris.server.OnlineProtocol.*;

/** 비동기 서버 응답을 Claude 소유의 로컬 저장 계약에 연결한다. 저장소 안에서는 통신하지 않는다. */
public final class OnlineProfileSync {
    private final ProfileStore profiles;
    private final GuestCredentials credentials;
    private String server;
    private UUID expectedId;
    private String token;

    public OnlineProfileSync(ProfileStore profiles, GuestCredentials credentials) {
        this.profiles = Objects.requireNonNull(profiles); this.credentials = Objects.requireNonNull(credentials);
    }

    public NetMessage authentication(String server, String nickname) throws IOException {
        GuestProfile local = profiles.load();
        UUID id = UUID.fromString(local.id());
        var saved = credentials.load(server);
        if (saved.isPresent() && !saved.get().id().equals(id))
            throw new IOException("이 서버의 기존 계정 ID가 로컬 프로필과 다릅니다. 기존 로그인 파일을 보존하고 계정을 확인해 주세요.");
        // 서버 주소가 확인되지 않은 로컬 serverToken은 로그인에 사용하지 않는다.
        profiles.save(saved.isPresent() ? local : local.withNickname(nickname));
        this.server = server; expectedId = id;
        token = saved.map(GuestCredentials.Credential::token).orElse(null);
        return token == null ? new Register(id, profiles.load().nickname()) : new Login(id, token);
    }

    public void registered(Registered response) throws IOException {
        if (!Objects.equals(expectedId, response.id()) || !response.id().equals(response.account().profile().id()))
            throw new SecurityException("서버 응답의 계정 ID가 다릅니다.");
        if (response.token() == null || response.token().isBlank() || response.token().length() > 128)
            throw new SecurityException("잘못된 서버 인증 정보입니다.");
        token = response.token();
        update(response.account());
    }

    public void update(Account account) throws IOException {
        if (expectedId == null || account == null || account.profile() == null || !expectedId.equals(account.profile().id())
                || !expectedId.toString().equals(profiles.load().id()))
            throw new SecurityException("서버 응답의 계정 ID가 다릅니다.");
        var p = account.profile();
        var owned = new java.util.HashSet<>(p.ownedSkins());
        // 일반 모드에서 점수로 산 캐릭터는 보존하되 온라인 권한은 서버 Account만 사용한다.
        for (String id : profiles.load().ownedSkins())
            if (com.team10.tetris.shop.SkinCatalog.find(id).map(s -> s.characterImage() != null).orElse(false)) owned.add(id);
        // Claude의 오프라인 points를 온라인 코인 잔액으로 덮어쓰거나 서버 자산으로 승격하지 않는다.
        var cached = new GuestProfile(expectedId.toString(), p.nickname(), owned, p.equippedSkin(), token, profiles.load().points());
        if (token == null) throw new SecurityException("인증되지 않은 프로필 응답입니다.");
        // 프로필 저장이 실패해도 발급받은 계정으로 다시 로그인할 수 있도록 자격 증명을 먼저 보존한다.
        credentials.save(server, expectedId, token);
        profiles.save(cached);
    }
}
