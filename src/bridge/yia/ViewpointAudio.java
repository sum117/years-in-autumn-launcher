package yia;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.ProtectionDomain;
import java.util.Arrays;
import java.util.HexFormat;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Keep the game's own audio on Linux when the approved Viewpoint build tries to start Win32 audio. */
public final class ViewpointAudio {
    private static final String JAR = "912c196630a3d881f75aa393a211ee0b70637f5336aaa4cb023ca1338cddf3fa";
    private static final String MAIN = "4c434e1c4bc5a283f46fa4699f727f0bb5a799748b99370b23e421ff00bd1478";
    private static final String LINUX = "b783340eceedeb92930daf74ddbaddd23e7a35e4a9e7585579026b89de99d20b";

    private ViewpointAudio() {}

    // The hashes identify an exact input and output, including the constant pool.
    // No instruction moves. A no-argument void call has no effect on the operand stack.
    static byte[] omitVoidCall(byte[] input, int offset, String before, String after)
            throws NoSuchAlgorithmException {
        if (offset < 0 || offset > input.length - 3 || (input[offset] & 255) != 184) return null;
        var digest = MessageDigest.getInstance("SHA-256");
        if (!HexFormat.of().formatHex(digest.digest(input)).equals(before)) return null;
        var result = input.clone();
        Arrays.fill(result, offset, offset + 3, (byte) 0);
        return HexFormat.of().formatHex(digest.digest(result)).equals(after) ? result : null;
    }

    public static byte[] keepGameAudio(ProtectionDomain origin, byte[] input) {
        if (origin == null || origin.getCodeSource() == null || input.length != 1900) return null;
        var source = origin.getCodeSource().getLocation();
        if (source == null || !"file".equals(source.getProtocol())) return null;
        try {
            // Only after the mod loader requests the class. Read the original JAR without
            // changing the Workshop file, signature, mod selection or approval prompt.
            Path file = Path.of(source.toURI());
            if (!Files.isRegularFile(file, NOFOLLOW_LINKS) || Files.size(file) != 36787842L) return null;
            var digest = MessageDigest.getInstance("SHA-256");
            try (var in = new DigestInputStream(Files.newInputStream(file, NOFOLLOW_LINKS), digest)) {
                in.transferTo(OutputStream.nullOutputStream());
            }
            if (!HexFormat.of().formatHex(digest.digest()).equals(JAR)) return null;
            // In 0.1.7.1 only, main's code starts at 1694 and instruction 36 is
            // invokestatic viewpoint/sound/SoundTakeover.start()V. It calls WinBase
            // even when audio is disabled. Continue with the remaining registrations.
            return omitVoidCall(input, 1694 + 36, MAIN, LINUX);
        } catch (IOException | NoSuchAlgorithmException | URISyntaxException | RuntimeException e) {
            return null;
        }
    }
}
