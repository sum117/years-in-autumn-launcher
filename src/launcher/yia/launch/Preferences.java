package yia.launch;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Properties;
import static yia.launch.Fileset.*;

/** No account identifiers, credentials, addresses or personal paths belong here. */
record Preferences(int memory, boolean unlimited, boolean fast, boolean buddy, boolean plain) {
    Preferences(int memory, boolean unlimited, boolean fast, boolean buddy) {
        this(memory,unlimited,fast,buddy,false);
    }
    static Preferences load(Main.Options options) throws IOException {
        return load(options,GameBuild.LEGACY);
    }

    private static String filename(GameBuild build) {
        return build==GameBuild.CURRENT || build==GameBuild.STEAM ?
                "preferences-42.23.properties" : "preferences.properties";
    }

    static Preferences load(Main.Options options, GameBuild build) throws IOException {
        if (!options.fast()) return new Preferences(8192, options.unlimited(), false, false);
        var saved = new Properties();
        Path path = options.data().resolve(filename(build));
        if (build==GameBuild.CURRENT && !Files.exists(path,LinkOption.NOFOLLOW_LINKS)) {
            // Carry over the slider. A different game version gets its own
            // explicit choices for client mods, optimizers and frame limits.
            int memory=load(options,GameBuild.LEGACY).memory();
            return new Preferences(memory,options.unlimited(),true,false,options.plain());
        }
        if (Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) && Files.size(path) < 4096) {
            try (var input = Files.newInputStream(path)) {
                saved.load(input);
            } catch (IllegalArgumentException invalid) {
                saved.clear();
            }
        }
        return new Preferences(GameMemory.read(saved.getProperty("heapMiB")),
                options.unlimited() || "true".equals(saved.getProperty("unlimited")),
                !"false".equals(saved.getProperty("fastJoin")), "true".equals(saved.getProperty("zombieBuddy")),
                options.plain() || "true".equals(saved.getProperty("plain42_23")));
    }

    void write(Path data) throws IOException {
        write(data,GameBuild.LEGACY);
    }

    void write(Path data, GameBuild build) throws IOException {
        directory(data);
        String body = "heapMiB=" + memory + "\nunlimited=" + unlimited + "\nfastJoin=" + fast + "\nzombieBuddy=" + buddy + "\n" +
                (plain ? "plain42_23=true\n" : "");
        atomicWrite(data.resolve(filename(build)), body.getBytes(StandardCharsets.US_ASCII));
    }

    GameMemory heap() {
        return GameMemory.choose(Main.memory(), memory);
    }
}
