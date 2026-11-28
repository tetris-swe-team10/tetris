package com.team10.tetris.profile;

import java.io.Serializable;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** 로컬/온라인 공통 표시 정보. 비밀 인증 토큰과 잔액은 포함하지 않는다. */
public record GuestProfile(UUID id, String nickname, Set<String> ownedSkins, String equippedSkin)
        implements Serializable {
    public GuestProfile {
        Objects.requireNonNull(id);
        nickname = Objects.requireNonNull(nickname).strip();
        if (nickname.isEmpty() || nickname.length() > 10) throw new IllegalArgumentException("Nickname: 1..10 characters");
        ownedSkins = Set.copyOf(ownedSkins);
        if (!ownedSkins.contains(equippedSkin)) throw new IllegalArgumentException("Skin is not owned");
    }
}
