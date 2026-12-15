package yia.workshop;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/** Stand-in for the launcher, used only in a temporary, empty Steam library. */
public final class Fixture {
    public static void main(String[] args) throws Exception {
        if (args.length != 2 || !args[0].equals("--game") || !Boolean.getBoolean("yia.bootstrap")
                || System.getenv("CLASSPATH") != null) throw new AssertionError();
        Path root = Files.createTempDirectory(Path.of("").toAbsolutePath(), "win");
        Files.createDirectories(root.resolve("jre64/bin"));
        Path target = root.resolve("ProjectZomboid64.exe");
        Files.createFile(target);
        Files.createFile(root.resolve("projectzomboid.jar"));
        Path java = Files.createFile(root.resolve("jre64/bin/java.exe"));
        Path win = Start.game(root, true, Map.of("SteamGameId","108600"), List.of(target.toString()));
        Path jar = Path.of(Fixture.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(jar)));
        if (!win.equals(root) || !Start.launcher(win, true, jar, digest).command().get(0).equals(java.toString()))
            throw new AssertionError();
        Files.writeString(Path.of("ui"), args[1]);
        System.exit(Integer.parseInt(System.getenv("FIXTURE_CODE")));
    }
}
