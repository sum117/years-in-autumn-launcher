package yia.launch;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Properties;
import static yia.launch.Fileset.*;

/** No account identifiers, credentials, addresses or personal paths belong here. */
record Preferences(int memory, boolean unlimited, boolean fast, boolean buddy) {
    static Preferences load(Main.Options options) throws IOException {
        if (!options.fast()) return new Preferences(8192, options.unlimited(), false, false);
        var saved = new Properties();
        Path path = options.data().resolve("preferences.properties");
        if (Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) && Files.size(path) < 4096) {
            try (var input = Files.newInputStream(path)) {
                saved.load(input);
            } catch (IllegalArgumentException invalid) {
                saved.clear();
            }
        }
        return new Preferences(GameMemory.read(saved.getProperty("heapMiB")),
                options.unlimited() || "true".equals(saved.getProperty("unlimited")),
                !"false".equals(saved.getProperty("fastJoin")), "true".equals(saved.getProperty("zombieBuddy")));
    }

    void write(Path data) throws IOException {
        directory(data);
        String body = "heapMiB=" + memory + "\nunlimited=" + unlimited + "\nfastJoin=" + fast + "\nzombieBuddy=" + buddy + "\n";
        atomicWrite(data.resolve("preferences.properties"), body.getBytes(StandardCharsets.US_ASCII));
    }

    GameMemory heap() {
        return GameMemory.choose(Main.memory(), memory);
    }
}
