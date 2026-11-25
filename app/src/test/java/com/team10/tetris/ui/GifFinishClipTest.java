package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.ImageOutputStream;

import org.junit.jupiter.api.Test;

class GifFinishClipTest {
    /** 색이 다른 2x2 그림 여러 장으로 움직이는 gif를 만든다. delaysCs는 1/100초 단위. */
    private static byte[] gif(Color[] colors, int[] delaysCs) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageWriter writer = ImageIO.getImageWritersByFormatName("gif").next();
        try (ImageOutputStream out = ImageIO.createImageOutputStream(bytes)) {
            writer.setOutput(out);
            ImageWriteParam param = writer.getDefaultWriteParam();
            writer.prepareWriteSequence(null);
            for (int i = 0; i < colors.length; i++) {
                BufferedImage image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = image.createGraphics();
                g.setColor(colors[i]);
                g.fillRect(0, 0, 2, 2);
                g.dispose();
                IIOMetadata metadata = writer.getDefaultImageMetadata(ImageTypeSpecifier.createFromRenderedImage(image), param);
                String format = metadata.getNativeMetadataFormatName();
                IIOMetadataNode root = (IIOMetadataNode) metadata.getAsTree(format);
                IIOMetadataNode control = new IIOMetadataNode("GraphicControlExtension");
                control.setAttribute("disposalMethod", "none");
                control.setAttribute("userInputFlag", "FALSE");
                control.setAttribute("transparentColorFlag", "FALSE");
                control.setAttribute("delayTime", Integer.toString(delaysCs[i]));
                control.setAttribute("transparentColorIndex", "0");
                root.appendChild(control);
                metadata.setFromTree(format, root);
                writer.writeToSequence(new IIOImage(image, null, metadata), param);
            }
            writer.endWriteSequence();
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }

    @Test void decodesEveryFrameWithItsColorAndDelay() throws Exception {
        byte[] data = gif(new Color[] {Color.RED, Color.BLUE, Color.GREEN}, new int[] {5, 8, 12});
        List<GifFinishClip.Frame> frames = GifFinishClip.decode(new ByteArrayInputStream(data));
        assertEquals(3, frames.size());
        assertEquals(List.of(50, 80, 120), frames.stream().map(GifFinishClip.Frame::delayMs).toList());
        assertEquals(0xFFFF0000, frames.get(0).image().getRGB(0, 0));
        assertEquals(0xFF0000FF, frames.get(1).image().getRGB(1, 1));
        assertEquals(0xFF00FF00, frames.get(2).image().getRGB(0, 1));
    }

    @Test void veryShortOrMissingDelaysGetAReadableMinimum() throws Exception {
        List<GifFinishClip.Frame> frames = GifFinishClip.decode(new ByteArrayInputStream(
                gif(new Color[] {Color.RED, Color.BLUE}, new int[] {0, 1})));
        assertEquals(List.of(100, 20), frames.stream().map(GifFinishClip.Frame::delayMs).toList());
    }

    @Test void garbageIsNotAGifAndGivesNoFrames() throws Exception {
        assertTrue(GifFinishClip.decode(new ByteArrayInputStream(new byte[] {1, 2, 3, 4})).isEmpty());
    }

    @Test void noClipFileMeansNoPlayer() {
        assertNull(GifFinishClip.loadIfPresent(), "gif를 넣기 전에는 재생기를 만들지 않는다");
    }
}
