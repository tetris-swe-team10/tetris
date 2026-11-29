package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.*;

import javafx.application.Platform;
import javafx.scene.text.Font;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** V13 글꼴 3종이 앱에 포함되어 JavaFX가 그 이름으로 찾아 쓰는지, 라이선스 문서가 함께 있는지 확인한다. */
@Tag("ui")
class V13FontsTest {
    @Test void bundledV13FontsAreRegisteredByTheirFamilyNames() {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException started) { }
        AppFonts.load();
        for (String family : new String[] {AppFonts.TITLE_FAMILY, AppFonts.HEADING_FAMILY, AppFonts.NUMERIC_FAMILY})
            assertEquals(family, Font.font(family, 20).getFamily(), family);
        for (String license : new String[] {"OFL-EastSeaDokdo.txt", "OFL-Hahmlet.txt", "OFL-Cinzel.txt"})
            assertNotNull(AppFonts.class.getResource("/com/team10/tetris/fonts/" + license), license);
    }
}
