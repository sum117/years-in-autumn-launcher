package yia.workshop;

import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import javax.swing.JOptionPane;

/** Steam Workshop equivalent of the portable bootstrap. Runs on the game's JRE. */
public final class Start {
    static final int NORMAL = 42;
    static final String APP = "108600";

    static Path game(Path root, boolean windows, Map<String,String> env, List<String> original) throws IOException {
        if ((!APP.equals(env.get("SteamAppId")) && !APP.equals(env.get("SteamGameId"))) || original.isEmpty())
            throw new IOException("Use the full launch option, including %command%, in Project Zomboid on Steam.");
        Path home = windows ? root : root.resolve("projectzomboid");
        Path target = root.resolve(windows ? "ProjectZomboid64.exe" : "projectzomboid.sh");
        if (!Files.isRegularFile(home.resolve("projectzomboid.jar")) || !Files.isRegularFile(target))
            throw new IOException("Check the game files in Steam and use the default Project Zomboid launch mode.");

        // Native Linux Steam can wrap the game in several runtime entry points.
        // Keep that vector intact. No part of it is parsed as a YIA setting.
        Path first = Path.of(original.get(0));
        if (first.isAbsolute() && Files.isRegularFile(first)) {
            if (Files.isSameFile(first, target)) return home;
            if (!windows && first.getFileName().toString().equals("steam-launch-wrapper")
                    && original.contains("AppId=" + APP)) {
                for (int i = 1; i < original.size(); i++) {
                    if (!original.get(i - 1).equals("--")) continue;
                    Path arg = Path.of(original.get(i));
                    if (arg.isAbsolute() && Files.isRegularFile(arg) && Files.isSameFile(arg, target)) return home;
                }
            }
        }
        throw new IOException("Steam did not supply the default Project Zomboid command. Restore the launch option from the Workshop page.");
    }

    static ProcessBuilder launcher(Path home, boolean windows, Path jar, String digest) throws Exception {
        Path java = home.resolve(windows ? "jre64/bin/java.exe" : "jre64/bin/java");
        if (!Files.isRegularFile(java)) throw new IOException("Verify the Project Zomboid installation in Steam.");
        if (!Files.isRegularFile(jar) || Files.size(jar) > 16 * 1024 * 1024 ||
                !HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(jar))).equals(digest))
            throw new IOException("The YIA Workshop download is incomplete. Let Steam finish updating or resubscribe to the launcher.");
        var command = new ProcessBuilder(java.toString(), "-Xmx384m", "-Dyia.bootstrap=true",
                "-jar", jar.toString(), "--game", home.toString());
        command.environment().keySet().removeIf(key -> key.equalsIgnoreCase("CLASSPATH") ||
                key.equalsIgnoreCase("JAVA_TOOL_OPTIONS") || key.equalsIgnoreCase("JDK_JAVA_OPTIONS") ||
                key.equalsIgnoreCase("_JAVA_OPTIONS"));
        return command;
    }

    static int run(ProcessBuilder ui, List<String> original) throws IOException, InterruptedException {
        int result = ui.inheritIO().start().waitFor();
        // Only the launcher's explicit Normal game selection hands control back to Steam.
        if (result == NORMAL) return new ProcessBuilder(original).inheritIO().start().waitFor();
        if (result != 0) throw new IOException("YIA closed with code " + result +
                ". Check the Workshop download and your desktop display, or clear Launch Options to play normally.");
        return 0;
    }

    public static void main(String[] args) {
        try {
            var original = List.of(args);
            boolean windows = java.io.File.separatorChar == '\\';
            Path home = game(Path.of("").toAbsolutePath(), windows, System.getenv(), original);
            Path jar = Path.of(Start.class.getProtectionDomain().getCodeSource().getLocation().toURI())
                    .resolveSibling("YIA.jar");
            String digest;
            try (var hash = Start.class.getResourceAsStream("/YIA.sha256")) {
                if (hash == null) throw new IOException("Missing YIA checksum. Resubscribe to the launcher.");
                digest = new String(hash.readAllBytes(), java.nio.charset.StandardCharsets.US_ASCII).trim();
            }
            System.exit(run(launcher(home, windows, jar, digest), original));
        } catch (Exception failure) {
            String message = failure.getMessage();
            System.err.println("Years in Autumn: " + message);
            if (!GraphicsEnvironment.isHeadless())
                JOptionPane.showMessageDialog(null, message, "Years in Autumn", JOptionPane.ERROR_MESSAGE);
            System.exit(1);
        }
    }
}
