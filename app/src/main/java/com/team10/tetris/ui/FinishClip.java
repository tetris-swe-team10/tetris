package com.team10.tetris.ui;

import javafx.scene.layout.Region;

/** 대전이 끝나고 결과 창이 뜨기 전에 재생하는 짧은 영상. 재생이 끝나거나 건너뛰면 {@code onDone}을 한 번만 부른다. */
public interface FinishClip {
    /** 화면 전체를 덮는 영상 층. 평소에는 숨어 있다. */
    Region view();

    /** 영상을 재생한다. 끝났거나 실패했거나 건너뛰었을 때 {@code onDone}을 한 번 부른다. */
    void play(Runnable onDone);

    boolean playing();

    /** 재생 중이면 바로 끝낸다. */
    void skip();
}
