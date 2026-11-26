package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class MediaFinishClipTest {
    @Test void aPlayerExistsExactlyWhenTheClipFileIsPresent() {
        boolean fileExists = MediaFinishClip.class.getResource(MediaFinishClip.RESOURCE) != null;
        assertEquals(fileExists, MediaFinishClip.loadIfPresent() != null,
                "영상 파일이 있을 때만 재생기를 만들고, 없으면 영상 없이 결과 창만 보여 준다");
    }
}
