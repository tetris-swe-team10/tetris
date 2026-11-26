package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class MediaFinishClipTest {
    @Test void noClipFileMeansNoPlayerSoTheResultShowsImmediately() {
        assertNull(MediaFinishClip.loadIfPresent(), "mp4를 넣기 전에는 재생기를 만들지 않는다");
    }
}
