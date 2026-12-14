package yia;

import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.CRC32;
import javax.imageio.ImageIO;

public final class PngTest {
    static byte[] png(int size, int type) throws IOException {
        var result = new ByteArrayOutputStream();
        var image = new BufferedImage(size, size, type);
        image.setRGB(0, 3, 0x55223344);
        if (!ImageIO.write(image, "png", result)) throw new IllegalStateException();
        return result.toByteArray();
    }

    static byte[] insert(byte[] png, String type) {
        int cursor = 33;
        var crc = new CRC32();
        byte[] tag = type.getBytes(StandardCharsets.US_ASCII);
        crc.update(tag);
        return ByteBuffer.allocate(png.length+12).put(png,0,cursor).putInt(0).put(tag)
                .putInt((int)crc.getValue()).put(png,cursor,png.length-cursor).array();
    }

    public static void main(String[] args) throws IOException {
        byte[] rgba = png(256, BufferedImage.TYPE_INT_ARGB);
        assert Pixels.simple(rgba);
        assert Pixels.simple(png(128, BufferedImage.TYPE_INT_RGB));
        assert !Pixels.simple(png(129, BufferedImage.TYPE_INT_RGB));
        assert !Pixels.simple(png(32, BufferedImage.TYPE_INT_RGB));
        assert !Pixels.simple(png(128, BufferedImage.TYPE_BYTE_GRAY));
        assert !Pixels.simple(png(256, BufferedImage.TYPE_BYTE_INDEXED));
        for (String type : new String[]{"tRNS","acTL","fcTL","fdAT","PLTE","CgBI","IHDR","IEND","abcd"}) {
            assert !Pixels.simple(insert(rgba,type));
        }
        assert !Pixels.simple(Arrays.copyOf(rgba,rgba.length+1));
        for (int i=0; i<rgba.length; i++) {
            assert !Pixels.simple(Arrays.copyOf(rgba,i));
            rgba[i]^=1;
            assert !Pixels.simple(rgba);
            rgba[i]^=1;
        }
        assert !Pixels.simple(ByteBuffer.wrap(rgba.clone()).putInt(33,Integer.MAX_VALUE).array());
        System.out.println("PNG feature and fallback checks passed");
    }
}
