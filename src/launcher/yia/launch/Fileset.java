package yia.launch;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

final class Fileset {
    private Fileset() {}
    private static final ThreadLocal<byte[]> BUFFER = ThreadLocal.withInitial(() -> new byte[65536]);

    static void require(boolean test, String why) throws IOException {
        if (!test) throw new IOException(why);
    }

    static byte[] resource(String name) throws IOException {
        try (InputStream stream = Fileset.class.getResourceAsStream("/" + name)) {
            require(stream != null, "Missing launcher file " + name + ". Extract a new copy of the launcher.");
            return stream.readAllBytes();
        }
    }

    static Properties properties(String name) throws IOException {
        var result = new Properties();
        result.load(new ByteArrayInputStream(resource("profiles/" + name)));
        return result;
    }

    static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }

    static String hex(byte[] value) {
        return HexFormat.of().formatHex(value);
    }

    static String digest(byte[] value) {
        return hex(sha256().digest(value));
    }

    static String digest(Path file) throws IOException {
        require(Files.isRegularFile(file, NOFOLLOW_LINKS), "Missing or linked file " + file.getFileName());
        var hash = sha256();
        try (var input = Files.newInputStream(file, NOFOLLOW_LINKS)) {
            byte[] buffer = BUFFER.get();
            for (int n; (n = input.read(buffer)) >= 0;) hash.update(buffer, 0, n);
        }
        return hex(hash.digest());
    }

    static String key(Path relative) {
        return relative.toString().replace(File.separatorChar, '/');
    }

    static String tree(Map<String, String> hashes) {
        var digest = sha256();
        new TreeMap<>(hashes).forEach((name, hash) ->
                digest.update((hash + "  " + name + "\n").getBytes(StandardCharsets.UTF_8)));
        return hex(digest.digest());
    }

    static void collect(Path root, String sub, Map<String, String> hashes) throws IOException {
        var start = root.resolve(sub);
        Files.walkFileTree(start, new SimpleFileVisitor<>() {
            @Override public FileVisitResult visitFile(Path file, BasicFileAttributes attr) throws IOException {
                require(attr.isRegularFile(), "Unexpected link or device in " + sub);
                hashes.put(key(root.relativize(file)), digest(file));
                return FileVisitResult.CONTINUE;
            }
        });
    }

    static String tree(Path root, String sub) throws IOException {
        var hashes = new HashMap<String,String>();
        collect(root, sub, hashes);
        return tree(hashes);
    }

    static void directory(Path dir) throws IOException {
        Files.createDirectories(dir);
        require(Files.isDirectory(dir, NOFOLLOW_LINKS), "The launcher needs a private directory at " + dir);
    }

    static void removeTree(Path path) throws IOException {
        if (!Files.exists(path, NOFOLLOW_LINKS)) return;
        Files.walkFileTree(path, new SimpleFileVisitor<>() {
            @Override public FileVisitResult visitFile(Path file, BasicFileAttributes attr) throws IOException {
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult postVisitDirectory(Path dir, IOException error) throws IOException {
                if (error != null) throw error;
                Files.delete(dir);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    static void atomicWrite(Path destination, byte[] data) throws IOException {
        Path temp = Files.createTempFile(destination.getParent(), ".pending-", ".tmp");
        try {
            Files.write(temp, data);
            Files.move(temp, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
