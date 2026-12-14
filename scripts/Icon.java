import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import javax.imageio.ImageIO;

/** Encode the YIA badge as a multi-resolution Windows icon at build time. */
final class Icon {
    public static void main(String[] args) throws IOException {
        var badge = ImageIO.read(Path.of(args[0]).toFile());
        int[] sizes = {16,24,32,48,64,128,256};
        var header = ByteBuffer.allocate(6+sizes.length*16).order(ByteOrder.LITTLE_ENDIAN);
        header.putShort((short)0).putShort((short)1).putShort((short)sizes.length);
        var images = new ByteArrayOutputStream();
        for (int size : sizes) {
            var image = new BufferedImage(size,size,BufferedImage.TYPE_INT_ARGB);
            var graphics = image.createGraphics();
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.drawImage(badge,0,0,size,size,null);
            graphics.dispose();
            int start = images.size();
            if (!ImageIO.write(image,"png",images)) throw new IOException("Missing PNG encoder");
            header.put((byte)size).put((byte)size).putShort((short)0).putShort((short)1).putShort((short)32);
            header.putInt(images.size()-start).putInt(header.capacity()+start);
        }
        try (var out = Files.newOutputStream(Path.of(args[1]))) {
            out.write(header.array());
            images.writeTo(out);
        }
    }
}
