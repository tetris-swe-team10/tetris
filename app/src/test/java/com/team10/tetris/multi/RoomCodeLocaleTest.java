package com.team10.tetris.multi;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Locale;

import org.junit.jupiter.api.Test;

/** 방 코드는 기본 로캘과 상관없이 ASCII 숫자 여섯 자리여야 한다(게스트가 ASCII 키보드로 입력한다). */
class RoomCodeLocaleTest {
    @Test
    void roomCodeIsSixAsciiDigitsEvenInAnArabicLocale() throws Exception {
        Locale original = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("ar-EG"));
        try (MultiServer server = MultiServer.open(0)) {
            assertTrue(server.roomCode().matches("[0-9]{6}"), server.roomCode());
        } finally {
            Locale.setDefault(original);
        }
    }
}
