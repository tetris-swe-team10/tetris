package com.team10.tetris.profile;

import java.io.IOException;
import java.util.Optional;

/** 현재 게스트의 로컬 저장 계약. 서버의 구매·잔액 변경 권한을 뜻하지 않는다. */
public interface ProfileStore {
    Optional<GuestProfile> load() throws IOException;
    void save(GuestProfile profile) throws IOException;
}
