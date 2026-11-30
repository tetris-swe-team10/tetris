package com.team10.tetris.audio;

/** 사용자 제공 대사를 2배 증폭한 WAV의 길이. 파일 교체 시 길이와 CharacterVoiceTest도 함께 갱신한다. */
public enum CharacterVoice {
    LEVI("levi", "levi", 1824),
    ERWIN("annie", "erwin", 1584),
    MIKASA("mikasa", "mikasa", 2712),
    HANGE("hange", "hange", 3960),
    EREN("eren", "eren", 2112);

    private final String imageName, audioName;
    private final int durationMs;

    CharacterVoice(String imageName, String audioName, int durationMs) {
        this.imageName = imageName;
        this.audioName = audioName;
        this.durationMs = durationMs;
    }

    public int durationMs() { return durationMs; }
    public String resource() { return "/com/team10/tetris/audio/voice-" + audioName + ".wav"; }

    public static CharacterVoice forImage(String resource) {
        if (resource != null)
            for (CharacterVoice voice : values())
                if (resource.endsWith("/" + voice.imageName + ".png")) return voice;
        return null;
    }
}
