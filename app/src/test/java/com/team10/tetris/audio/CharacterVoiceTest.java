package com.team10.tetris.audio;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CharacterVoiceTest {
    @Test void mapsAllFiveImagesIncludingLegacyErwinId() {
        String[] images = {"levi", "annie", "mikasa", "hange", "eren"};
        for (int i = 0; i < images.length; i++)
            assertEquals(CharacterVoice.values()[i], CharacterVoice.forImage("/images/" + images[i] + ".png"));
        assertNull(CharacterVoice.forImage(null));
        assertNull(CharacterVoice.forImage("/images/unknown.png"));
        assertTrue(CharacterVoice.ERWIN.resource().endsWith("voice-erwin.mp3"));
    }

    @Test void declaredDurationsMatchEveryPackagedMp3Frame() throws Exception {
        for (CharacterVoice voice : CharacterVoice.values()) {
            try (var input = CharacterVoice.class.getResourceAsStream(voice.resource())) {
                assertNotNull(input, voice.resource());
                byte[] bytes = input.readAllBytes();
                // 제공된 파일: MPEG-1 Layer III, 320kbps, 48kHz, 프레임당 960바이트·24ms.
                assertTrue(bytes.length > 0);
                assertEquals(0, bytes.length % 960);
                for (int offset = 0; offset < bytes.length; offset += 960) {
                    assertEquals(0xff, bytes[offset] & 0xff);
                    assertEquals(0xfb, bytes[offset + 1] & 0xff);
                    assertEquals(0xe4, bytes[offset + 2] & 0xfc);
                }
                assertEquals(voice.durationMs(), bytes.length / 960 * 24, voice.name());
            }
        }
    }
}
