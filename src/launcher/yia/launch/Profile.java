package yia.launch;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static yia.launch.Fileset.*;

/** The same ordered arguments and inputs are used for class verification and play. */
public final class Profile {
    public static final String BUILD = "42.22.2";
    public static final String SERVER = "66.51.99.128:16261";
    public static final String COMMUNITY = "https://discord.gg/hCEdeJwNzq";
    public static final String SOURCE = "https://github.com/sum117/years-in-autumn-launcher";
    static final boolean WINDOWS = File.separatorChar == '\\';
    static final String GAME_JAR = "projectzomboid.jar";
    static final String MAIN = "zombie.gameStates.MainScreenState";
    public static final List<String> AGENTS = List.of(
            "-javaagent:.mdc-patches/MinidoracatClientPatches.jar=modules=core,client-fixes-standard",
            "-javaagent:bridge.jar=tuned",
            "-javaagent:pzopt/agent/pzopt-agent.jar");

    public static final List<String> CURRENT_AGENTS = List.of(
            AGENTS.get(0),
            "-javaagent:bridge.jar=b42230",
            "-javaagent:pzopt/agent/pzopt-agent.jar");

    private Profile() {}

    static List<String> lines(String file) throws IOException {
        return new String(resource("profiles/" + file), StandardCharsets.UTF_8).lines()
                .filter(v -> !v.isBlank() && !v.startsWith("#")).toList();
    }

    public static Map<String,String> settings(boolean unlimited) throws IOException {
        var result = new LinkedHashMap<String,String>();
        for (String file : List.of("experimental.properties", "tuned.properties")) {
            for (String line : lines(file)) {
                require(line.matches("[a-zA-Z][a-zA-Z0-9]*=[a-zA-Z0-9_.-]+"), "Invalid optimizer setting.");
                String[] pair = line.split("=", 2);
                require(result.putIfAbsent(pair[0], pair[1]) == null, "Duplicate optimizer setting.");
            }
        }
        require(result.size() == 66 && "false".equals(result.get("luaChecksumExempt"))
                && "full".equals(result.get("luaZombieWriters")), "Incompatible optimizer settings.");
        if (!unlimited) result.put("uncappedFps", "auto");
        return result;
    }

    // Match MiniDoraCat's standard and low-memory watermarks. This limits
    // queued native buffers independently of the player's chosen Java heap.
    static int textureBufferMb(long physical) {
        return Main.recommended(physical) ? 4096 : 64;
    }

    public static int textureBufferMb() {
        return textureBufferMb(Main.memory());
    }

    static Path java(Path steam) {
        return steam.resolve(WINDOWS ? "jre64/bin/java.exe" : "jre64/bin/java");
    }

    static void validateGame(Path steam) throws IOException {
        require(Files.isRegularFile(java(steam)) && Files.isDirectory(steam.resolve("media")),
                "Choose the Project Zomboid Steam folder with its bundled Java runtime.");
        require(digest(steam.resolve(GAME_JAR)).equals(properties("reference.properties").getProperty(GAME_JAR)),
                "This profile needs Project Zomboid " + BUILD + " (3d39148846). Use normal play or get a matching launcher.");
    }

    static List<String> command(Path steam, Path home, boolean unlimited) throws IOException {
        return command(steam,home,unlimited,GameBuild.LEGACY);
    }

    static List<String> command(Path steam, Path home, boolean unlimited, GameBuild build) throws IOException {
        require(build.tuned(), "A tuned command needs a supported optimizer profile.");
        var result = new ArrayList<String>();
        result.add(java(steam).toString());
        result.addAll(List.of("--enable-native-access=ALL-UNNAMED", "--add-exports=java.base/jdk.internal.misc=ALL-UNNAMED",
                "-XX:-OmitStackTraceInFastThrow",
                WINDOWS ? "-Djava.library.path=." : "-Djava.library.path=linux64/:natives/:."));
        result.addAll(lines("tuned.vmargs"));
        result.add("-Djava.awt.headless=true");
        result.add("-Duser.home=" + home);
        result.add("-Dzomboid.steam=1");
        result.add("-Dzomboid.znetlog=1");
        settings(unlimited).forEach((k, v) -> result.add("-Dpzopt." + k + "=" + v));
        if (build==GameBuild.CURRENT) result.add("-Dpzopt.textureBufferMb="+textureBufferMb());
        result.addAll(build.agents());
        return result;
    }

    static List<String> game(Path steam, Path data, boolean unlimited, boolean connect, boolean fast) throws IOException {
        return game(steam, data, unlimited, connect, fast, GameMemory.REFERENCE);
    }

    static List<String> game(Path steam, Path data, boolean unlimited, boolean connect, boolean fast,
                             GameMemory heap) throws IOException {
        return game(steam,data,unlimited,connect,fast,heap,GameBuild.LEGACY);
    }

    static List<String> game(Path steam, Path data, boolean unlimited, boolean connect, boolean fast,
                             GameMemory heap, GameBuild build) throws IOException {
        var result = command(steam, data.resolve("home"), unlimited,build);
        heap.apply(result);
        if (fast) result.add("-Dyia.fastJoin=true");
        if (connect && fast && build == GameBuild.CURRENT) result.add("-Dyia.joinServer=" + SERVER);
        result.addAll(List.of("-cp", "." + File.pathSeparator + GAME_JAR, MAIN, "-cachedir=" + data.resolve("player")));
        if (connect) result.addAll(List.of("+connect", SERVER));
        return result;
    }

    static ProcessBuilder process(List<String> args, Path steam, Path cwd) {
        var builder = new ProcessBuilder(args).directory(cwd.toFile()).redirectErrorStream(true);
        var env = builder.environment();
        for (String key : List.of("_JAVA_OPTIONS", "JDK_JAVA_OPTIONS", "JAVA_TOOL_OPTIONS", "CLASSPATH")) env.remove(key);
        if (WINDOWS) {
            env.put("PATH", cwd.toAbsolutePath() + ";" + steam.resolve("jre64/bin") +
                    ";" + env.getOrDefault("PATH", ""));
        } else {
            String extra = env.getOrDefault("LD_LIBRARY_PATH", "");
            env.put("LD_LIBRARY_PATH", cwd.resolve("linux64") + ":" + cwd.resolve("natives") + ":" + cwd + ":" +
                    steam.resolve("jre64/lib") + (extra.isEmpty() ? "" : ":" + extra));
        }
        return builder;
    }

    // A missing file in an existing profile can mean the player intentionally reset it.
    private static void copyControls(Path source, Path target) throws IOException {
        if (!Files.isDirectory(source, NOFOLLOW_LINKS)) return;
        for (String name : List.of("keysB42.ini", "layout.ini", "entityLayout.ini")) {
            Path file = source.resolve(name);
            if (!Files.isRegularFile(file, NOFOLLOW_LINKS)) continue;
            byte[] bytes;
            try (var input = Files.newInputStream(file, NOFOLLOW_LINKS)) {
                bytes = input.readNBytes(1_048_576);
            } catch (IOException unavailable) {
                continue; // An unreadable optional preference must not prevent first launch.
            }
            if (bytes.length == 0 || bytes.length == 1_048_576) continue;
            directory(target);
            Files.write(target.resolve(name), bytes, StandardOpenOption.CREATE_NEW);
        }
    }

    static void preferences(Path data, Path original) throws IOException {
        preferences(data,original,true);
    }

    static void preferences(Path data, Path original, boolean tuned) throws IOException {
        directory(data.resolve("home"));
        Path dest = data.resolve("player");
        boolean firstUse = Files.notExists(dest, NOFOLLOW_LINKS);
        directory(dest);
        Path old = original.resolve("Zomboid/options.ini");
        if (firstUse) copyControls(old.resolveSibling("Lua"), dest.resolve("Lua"));
        Path options = dest.resolve("options.ini");
        if (Files.isRegularFile(old, NOFOLLOW_LINKS) && !Files.exists(options, NOFOLLOW_LINKS)
                && Files.size(old) < 1_048_576) {
            byte[] bytes = Files.readAllBytes(old);
            if (new String(bytes, StandardCharsets.ISO_8859_1).lines().anyMatch("version=8"::equals)) {
                Files.write(options, bytes, StandardOpenOption.CREATE_NEW);
            }
        }
        if (!tuned) return;
        directory(dest.resolve("pzopt"));
        Path frameCap = dest.resolve("pzopt/framecap.ini");
        if (!Files.exists(frameCap, NOFOLLOW_LINKS)) Files.writeString(frameCap,
                "menuFramerateIndex=16\ngameFps=0\n", StandardOpenOption.CREATE_NEW);
    }
}
