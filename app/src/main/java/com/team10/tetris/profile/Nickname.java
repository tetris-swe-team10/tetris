package com.team10.tetris.profile;

/** 닉네임 규칙: 제어 문자 없이 공백을 정리한 1~{@value #MAX_LENGTH}자. 화면 표시·서버 전송 전에 모두 이 규칙으로 정리한다. */
public final class Nickname {
    public static final int MAX_LENGTH = 12;

    private Nickname() { }

    /** 제어 문자를 지우고 앞뒤 공백을 빼며 안쪽 연속 공백은 하나로 줄인다. */
    public static String clean(String raw) {
        StringBuilder out = new StringBuilder();
        for (char c : raw.toCharArray()) if (!Character.isISOControl(c)) out.append(c);
        return out.toString().strip().replaceAll("\\s+", " ");
    }

    /** 정리한 뒤 비어 있지 않고 {@value #MAX_LENGTH}자 이하인가. */
    public static boolean isValid(String raw) {
        if (raw == null) return false;
        String cleaned = clean(raw);
        return !cleaned.isEmpty() && cleaned.length() <= MAX_LENGTH;
    }

    /** 처음 정해 주는 이름: 「게스트」와 ID에서 뽑은 숫자 4자리. 같은 ID는 항상 같은 이름. */
    public static String defaultFor(String id) {
        return "게스트" + String.format("%04d", Math.floorMod(id.hashCode(), 10_000));
    }
}
