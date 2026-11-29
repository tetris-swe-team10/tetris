package com.team10.tetris.profile;

import java.io.IOException;

/**
 * 게스트 프로필을 읽고 쓰는 곳. 지금은 이 PC의 파일({@link LocalProfileStore})이고, 전용 서버가 생기면 서버와 맞추는 구현을 같은
 * 인터페이스로 끼운다(docs/profile-contract.md). FX 스레드에서 쓴다.
 */
public interface ProfileStore {
    /** 저장된 프로필. 없으면 새로 만들어 저장한 뒤 돌려준다. 같은 PC에서는 항상 같은 id를 돌려준다. */
    GuestProfile load();

    /** 프로필을 저장한다. 실패하면 이전 파일은 그대로 둔다. */
    void save(GuestProfile profile) throws IOException;
}
