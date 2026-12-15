package yia.launch;

import java.awt.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;

import static yia.launch.Fileset.*;

public final class Main {
    static final int NORMAL = 42;
    static final String COLLECTION = "https://steamcommunity.com/sharedfiles/filedetails/?id=3837825868";

    record Options(Path game, Path data, String action, boolean offline, boolean unlimited, boolean fast, boolean plain) {
        Options(Path game, Path data, String action, boolean offline, boolean unlimited, boolean fast) {
            this(game,data,action,offline,unlimited,fast,false);
        }
        static Options parse(String[] args) throws IOException {
            Path game = null;
            Path data = defaultData();
            boolean offline = false, unlimited = false, fast = true, plain = false;
            String action = "";
            for (int i=0; i<args.length; i++) {
                switch (args[i]) {
                    case "--game", "--data" -> {
                        String key = args[i++];
                        require(i < args.length && !args[i].isBlank(), "Missing folder for " + key);
                        if (key.equals("--game")) game = Path.of(args[i]);
                        else data = Path.of(args[i]);
                    }
                    case "--offline" -> offline = true;
                    case "--uncapped" -> unlimited = true;
                    case "--reference" -> fast = false;
                    case "--plain" -> plain = true;
                    case "--prepare", "--verify", "--join", "--menu" -> {
                        require(action.isEmpty(), "Choose one action.");
                        action = args[i];
                    }
                    default -> throw new IOException("Unknown launcher argument. See the README for supported options.");
                }
            }
            require(game != null, "Start YIA from the extracted folder or use --game with the installed game directory.");
            if (!Files.isRegularFile(game.resolve(Profile.GAME_JAR)) && Files.isDirectory(game.resolve("projectzomboid")))
                game = game.resolve("projectzomboid");
            require(!plain || (fast && !unlimited), "Use --plain without --uncapped or --reference.");
            return new Options(game.toAbsolutePath().normalize(), data.toAbsolutePath().normalize(),
                    action, offline, unlimited, fast, plain);
        }
    }

    static Path defaultData() {
        String var = System.getenv(Profile.WINDOWS ? "LOCALAPPDATA" : "XDG_DATA_HOME");
        Path home = Path.of(System.getProperty("user.home"));
        Path fallback = Profile.WINDOWS ? home.resolve("AppData/Local") : home.resolve(".local/share");
        Path parent = (var == null || var.isBlank() || !Path.of(var).isAbsolute()) ? fallback : Path.of(var);
        return parent.resolve("YearsInAutumn");
    }

    static long memory() {
        var os = java.lang.management.ManagementFactory.getOperatingSystemMXBean();
        if (os instanceof com.sun.management.OperatingSystemMXBean info) return info.getTotalMemorySize();
        return -1;
    }

    static boolean recommended(long bytes) {
        // Allow for hardware-reserved memory on 32 GiB machines.
        return bytes >= (30L << 30);
    }

    static String explain(Throwable error) {
        if (error instanceof FileSystemException fs) {
            String message = fs.getReason() == null ? fs.getClass().getSimpleName() : fs.getReason();
            return "Could not access " + fs.getFile() + ". " + message + ". Close the game and check folder permissions.";
        }
        return Objects.toString(error.getMessage(), error.getClass().getSimpleName());
    }

    public static void main(String[] args) throws Exception {
        long start = System.nanoTime();
        try {
            Options options = Options.parse(args);
            Path app = Path.of(Main.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            GameBuild build;
            try {
                build=GameBuild.detect(options.game());
            } catch (IOException unavailable) {
                if (!options.action().isEmpty()) throw unavailable;
                build=GameBuild.UNKNOWN;
            }
            if (options.action().isEmpty()) {
                GameBuild detected=build;
                SwingUtilities.invokeAndWait(() -> Window.open(options,app,detected));
                return;
            }
            var selected=Preferences.load(options,build);
            build=build.selection(selected);
            build.checkOptions(options);
            Progress reports = (phase, detail, done, total) -> {
                if (total < 0 || done == total) System.out.println(phase + "  " + detail);
            };
            var install = new Install(options.game(), options.data(), app, reports,build);
            try (var session = new Session(install)) {
                switch (options.action()) {
                    case "--prepare" -> {
                        if (build.tuned()) install.setup(!options.offline());
                        else session.verify(selected);
                    }
                    case "--verify" -> session.verify(selected);
                    case "--join", "--menu" -> {
                        if (build==GameBuild.STEAM) System.out.println("Steam client "+build.version+
                                " without optimizers. Joining requires the same server build.");
                        if (build==GameBuild.LEGACY && !recommended(memory())) System.out.println("MiniDoraCat Standard recommends 32 GB of system memory.");
                        if (build==GameBuild.CURRENT) System.out.println("YIA 42.23.0 with MiniDoraCat 0.3.15. Native buffer threshold "+
                                Profile.textureBufferMb()+" MiB.");
                        if (selected.heap().limit() < GameMemory.TARGET)
                            System.out.println("Below YIA's 6 GiB memory target. Long waits and crashes are possible.");
                        int code = session.play(false, !options.offline(), options.action().equals("--join"), selected, start);
                        require(code == 0, "The game closed with code " + code + ". Check the game log in the YIA player folder.");
                    }
                    default -> throw new IllegalArgumentException("Unknown action.");
                }
            }
            System.out.println("Completed in " + ((System.nanoTime()-start)/1_000_000) + " ms");
        } catch (Exception e) {
            String reason = explain(e);
            System.err.println(reason);
            boolean check=Arrays.asList(args).contains("--prepare") || Arrays.asList(args).contains("--verify");
            if (!check && !GraphicsEnvironment.isHeadless() && Profile.WINDOWS) {
                JOptionPane.showMessageDialog(null, reason, "Years in Autumn", JOptionPane.ERROR_MESSAGE);
            }
            System.exit(1);
        }
    }
}
