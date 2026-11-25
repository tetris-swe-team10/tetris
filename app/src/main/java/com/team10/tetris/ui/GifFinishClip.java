package com.team10.tetris.ui;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.ImageInputStream;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;

/**
 * 리소스 {@value #GIF}(움직이는 gif)를 소리 {@value #WAV}(wav, 선택)와 함께 한 번 재생한다.
 * JDK에 들어 있는 {@code javax.imageio}·{@code javax.sound.sampled}만 쓰므로 추가 라이브러리가 없다.
 * gif 파일이 없으면 재생기를 만들지 않고, 재생 중 실패하면 영상 없이 바로 {@code onDone}을 불러 게임 흐름이 막히지 않는다.
 *
 * <p>shortcut: 프레임을 모두 메모리에 올리므로 짧고 작은 클립(가로 480px 안팎, 몇 초)만 쓴다. 재생 시간은 {@value #MAX_MS}ms까지만 쓴다.
 */
public final class GifFinishClip implements FinishClip {
    public static final String GIF = "/com/team10/tetris/clips/versus-finish.gif";
    public static final String WAV = "/com/team10/tetris/clips/versus-finish.wav";
    static final int MAX_MS = 12_000;
    private static final int DEFAULT_DELAY_MS = 100;

    /** gif 한 프레임: 합성이 끝난 전체 그림과 보여 줄 시간. */
    record Frame(BufferedImage image, int delayMs) {}

    private final StackPane view = new StackPane();
    private final ImageView imageView = new ImageView();
    private Timeline timeline;
    private Clip sound;
    private Runnable onDone;

    private GifFinishClip() {
        view.setStyle("-fx-background-color: black;");
        view.getChildren().add(imageView);
        imageView.setPreserveRatio(true);
        imageView.setSmooth(false);
        imageView.fitWidthProperty().bind(view.widthProperty());
        imageView.fitHeightProperty().bind(view.heightProperty());
        view.setVisible(false);
    }

    /** gif 파일이 들어 있으면 재생기를, 없으면 null을 돌려준다. */
    public static FinishClip loadIfPresent() {
        return GifFinishClip.class.getResource(GIF) == null ? null : new GifFinishClip();
    }

    @Override public Region view() { return view; }

    @Override public boolean playing() { return onDone != null; }

    @Override
    public void play(Runnable done) {
        if (onDone != null) return;
        onDone = done;
        List<Frame> frames;
        try (InputStream in = GifFinishClip.class.getResourceAsStream(GIF)) {
            frames = decode(in);
        } catch (IOException | RuntimeException failure) {
            frames = List.of();
        }
        if (frames.isEmpty()) {
            finish();
            return;
        }
        startSound();
        timeline = new Timeline();
        int elapsed = 0;
        for (Frame frame : frames) {
            WritableImage image = toFx(frame.image());
            timeline.getKeyFrames().add(new KeyFrame(Duration.millis(elapsed), event -> imageView.setImage(image)));
            elapsed += frame.delayMs();
            if (elapsed >= MAX_MS) break;
        }
        timeline.getKeyFrames().add(new KeyFrame(Duration.millis(Math.min(elapsed, MAX_MS)), event -> finish()));
        view.setVisible(true);
        timeline.play();
    }

    @Override public void skip() { finish(); }

    private void finish() {
        Runnable done = onDone;
        if (done == null) return;
        onDone = null;
        if (timeline != null) timeline.stop();
        if (sound != null) {
            sound.stop();
            sound.close();
            sound = null;
        }
        imageView.setImage(null);
        view.setVisible(false);
        done.run();
    }

    private void startSound() {
        if (GifFinishClip.class.getResource(WAV) == null) return;
        try (InputStream raw = GifFinishClip.class.getResourceAsStream(WAV);
                AudioInputStream audio = AudioSystem.getAudioInputStream(new BufferedInputStream(raw))) {
            sound = AudioSystem.getClip();
            sound.open(audio);
            sound.start();
        } catch (Exception failure) {
            // 소리 장치가 없거나 형식이 맞지 않으면 소리 없이 영상만 보여 준다.
            sound = null;
        }
    }

    private static WritableImage toFx(BufferedImage image) {
        int width = image.getWidth(), height = image.getHeight();
        WritableImage fx = new WritableImage(width, height);
        int[] pixels = image.getRGB(0, 0, width, height, null, 0, width);
        fx.getPixelWriter().setPixels(0, 0, width, height, PixelFormat.getIntArgbInstance(), pixels, 0, width);
        return fx;
    }

    /** gif의 프레임을 순서대로 읽어, 부분 프레임과 처리 방식(disposal)을 반영한 전체 그림으로 돌려준다. */
    static List<Frame> decode(InputStream in) throws IOException {
        List<Frame> frames = new ArrayList<>();
        try (ImageInputStream stream = ImageIO.createImageInputStream(in)) {
            var readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) return frames;
            ImageReader reader = readers.next();
            try {
                reader.setInput(stream, false, false);
                int width = 0, height = 0;
                BufferedImage canvas = null;
                BufferedImage previous = null;
                int total = reader.getNumImages(true);
                for (int i = 0; i < total; i++) {
                    BufferedImage part = reader.read(i);
                    var root = (IIOMetadataNode) reader.getImageMetadata(i).getAsTree("javax_imageio_gif_image_1.0");
                    int left = 0, top = 0, delay = DEFAULT_DELAY_MS;
                    String disposal = "none";
                    var descriptor = root.getElementsByTagName("ImageDescriptor");
                    if (descriptor.getLength() > 0) {
                        var node = (IIOMetadataNode) descriptor.item(0);
                        left = Integer.parseInt(node.getAttribute("imageLeftPosition"));
                        top = Integer.parseInt(node.getAttribute("imageTopPosition"));
                    }
                    var control = root.getElementsByTagName("GraphicControlExtension");
                    if (control.getLength() > 0) {
                        var node = (IIOMetadataNode) control.item(0);
                        delay = Integer.parseInt(node.getAttribute("delayTime")) * 10;
                        disposal = node.getAttribute("disposalMethod");
                    }
                    if (canvas == null) {
                        width = Math.max(part.getWidth() + left, 1);
                        height = Math.max(part.getHeight() + top, 1);
                        canvas = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
                    }
                    if ("restoreToPrevious".equals(disposal)) previous = copy(canvas);
                    Graphics2D g = canvas.createGraphics();
                    g.drawImage(part, left, top, null);
                    g.dispose();
                    frames.add(new Frame(copy(canvas), delay <= 0 ? DEFAULT_DELAY_MS : Math.max(delay, 20)));
                    if ("restoreToBackgroundColor".equals(disposal)) {
                        Graphics2D clear = canvas.createGraphics();
                        clear.setBackground(new Color(0, 0, 0, 0));
                        clear.clearRect(left, top, part.getWidth(), part.getHeight());
                        clear.dispose();
                    } else if ("restoreToPrevious".equals(disposal) && previous != null) {
                        canvas = copy(previous);
                    }
                }
            } finally {
                reader.dispose();
            }
        }
        return frames;
    }

    private static BufferedImage copy(BufferedImage source) {
        BufferedImage copy = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = copy.createGraphics();
        g.drawImage(source, 0, 0, null);
        g.dispose();
        return copy;
    }
}
