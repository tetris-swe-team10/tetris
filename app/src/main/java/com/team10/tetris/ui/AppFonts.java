package com.team10.tetris.ui;

import java.io.IOException;
import java.io.InputStream;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;

/** OS 설치 글꼴 대신 앱에 포함한 동일한 한글 글꼴을 사용한다. */
public final class AppFonts {
    public static final String FAMILY = "Noto Sans KR";
    /** 제목·큰 버튼용 표시 글꼴(Wall Siege 시안). */
    public static final String DISPLAY_FAMILY = "Black Han Sans";
    /** V13 큰 제목(진격풍). */
    public static final String TITLE_FAMILY = "East Sea Dokdo";
    /** V13 소제목·버튼. */
    public static final String HEADING_FAMILY = "Hahmlet Black";
    /** V13 영문·숫자. */
    public static final String NUMERIC_FAMILY = "Cinzel Black";
    private static boolean loaded;

    private AppFonts() { }

    public static synchronized void load() {
        if (loaded) return;
        for (String weight : new String[]{"Regular", "Bold"}) {
            String resource = "/com/team10/tetris/fonts/NotoSansKR-" + weight + ".otf";
            try (InputStream stream = AppFonts.class.getResourceAsStream(resource)) {
                Font font = stream == null ? null : Font.loadFont(stream, 13);
                if (font == null || !FAMILY.equals(font.getFamily()))
                    throw new IllegalStateException("공통 글꼴을 불러오지 못했습니다: " + resource);
            } catch (IOException exception) {
                throw new IllegalStateException("공통 글꼴 읽기에 실패했습니다: " + resource, exception);
            }
        }
        String display = "/com/team10/tetris/fonts/BlackHanSans-Regular.ttf";
        try (InputStream stream = AppFonts.class.getResourceAsStream(display)) {
            Font font = stream == null ? null : Font.loadFont(stream, 13);
            if (font == null || !DISPLAY_FAMILY.equals(font.getFamily()))
                throw new IllegalStateException("표시 글꼴을 불러오지 못했습니다: " + display);
        } catch (IOException exception) {
            throw new IllegalStateException("표시 글꼴 읽기에 실패했습니다: " + display, exception);
        }
        loadV13("EastSeaDokdo-Regular.ttf", TITLE_FAMILY);
        loadV13("Hahmlet-Black.ttf", HEADING_FAMILY);
        loadV13("Cinzel-Black.ttf", NUMERIC_FAMILY);
        loaded = true;
    }

    private static void loadV13(String file, String family) {
        String resource = "/com/team10/tetris/fonts/" + file;
        try (InputStream stream = AppFonts.class.getResourceAsStream(resource)) {
            Font font = stream == null ? null : Font.loadFont(stream, 13);
            if (font == null || !family.equals(font.getFamily()))
                throw new IllegalStateException("V13 글꼴을 불러오지 못했습니다: " + resource);
        } catch (IOException exception) {
            throw new IllegalStateException("V13 글꼴 읽기에 실패했습니다: " + resource, exception);
        }
    }

    public static void apply(javafx.scene.Parent root) {
        load();
        String stylesheet = java.util.Objects.requireNonNull(AppFonts.class.getResource(
                "/com/team10/tetris/fonts.css")).toExternalForm();
        if (!root.getStylesheets().contains(stylesheet)) root.getStylesheets().add(stylesheet);
    }

    public static Font bold(double size) {
        load();
        return Font.font(FAMILY, FontWeight.BOLD, size);
    }
}
