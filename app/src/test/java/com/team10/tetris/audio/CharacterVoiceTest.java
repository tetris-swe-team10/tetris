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
        assertTrue(CharacterVoice.ERWIN.resource().endsWith("voice-erwin.wav"));
    }

    @Test void declaredDurationsMatchEveryPackagedWav() throws Exception {
        for (CharacterVoice voice : CharacterVoice.values()) {
            try (var input = CharacterVoice.class.getResourceAsStream(voice.resource())) {
                assertNotNull(input, voice.resource());
                try (var audio = javax.sound.sampled.AudioSystem.getAudioInputStream(
                        new java.io.BufferedInputStream(input))) {
                    var format = audio.getFormat();
                    assertEquals(javax.sound.sampled.AudioFormat.Encoding.PCM_SIGNED, format.getEncoding());
                    assertEquals(16, format.getSampleSizeInBits());
                    assertEquals(48000, format.getSampleRate());
                    assertEquals(voice.durationMs(), Math.round(audio.getFrameLength() * 1000 / format.getFrameRate()), voice.name());
                    byte[] samples = audio.readAllBytes();
                    assertEquals(audio.getFrameLength() * format.getFrameSize(), samples.length);
                    int peak = 0;
                    for (int offset = 0; offset < samples.length; offset += 2) {
                        int sample = (short) ((samples[offset] & 0xff) | (samples[offset + 1] << 8));
                        peak = Math.max(peak, Math.abs(sample));
                    }
                    assertTrue(peak > 0 && peak < 32767, voice.name() + ": 무음이나 클리핑 없이 재생");
                }
            }
        }
    }
}
