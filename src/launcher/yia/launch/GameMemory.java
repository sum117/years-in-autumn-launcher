package yia.launch;

import java.io.IOException;
import java.util.List;

import static yia.launch.Fileset.require;

/** Preferences are MiB. A saved value of 0 means to recompute at launch. */
public record GameMemory(int limit, boolean fixed) {
    static final int TARGET = 6144;
    static final int STEP = 512;
    static final int DEFAULT_UNKNOWN = 3072;
    static final GameMemory REFERENCE = new GameMemory(8192, true);

    public GameMemory {
        if (limit < 1024 || limit > 32768 || limit % STEP != 0 || (fixed && limit != 8192))
            throw new IllegalArgumentException("Invalid game memory limit.");
    }

    static int maximum(long bytes) {
        if (bytes <= 0) return DEFAULT_UNKNOWN;
        long mib = bytes >> 20;
        // Leave approximately half for native textures, system services and other programs.
        return Math.max(1024, (int)Math.min(64, (mib + 256) / 1024) * STEP);
    }

    static int minimum(long bytes) {
        return Math.min(maximum(bytes), 3072);
    }

    static int automatic(long bytes) {
        int max = maximum(bytes);
        if (max >= TARGET) return TARGET;
        if (bytes <= 0) return DEFAULT_UNKNOWN;
        // On smaller systems allow extra room for non-Java memory and warn before play.
        return Math.max(minimum(bytes), (int)(((bytes >> 20) * 3 / 8 + STEP/2) / STEP) * STEP);
    }

    static int read(String value) {
        if (value == null || !value.matches("[0-9]{1,5}")) return 0;
        int n = Integer.parseInt(value);
        return n >= 3072 && n <= 32768 && n % STEP == 0 ? n : 0;
    }

    static GameMemory choose(long bytes, int requested) {
        int n = requested == 0 ? automatic(bytes) : Math.min(maximum(bytes), Math.max(minimum(bytes), requested));
        return new GameMemory(n, n == 8192 && Main.recommended(bytes));
    }

    public String label() {
        return (limit/1024) + (limit % 1024 == 0 ? "" : ".5") + " GiB";
    }

    /** For Steam's Launch Options. The game's own launcher hands Java only what stands before the two dashes. */
    String launchOption() {
        return "-Xmx" + (limit % 1024 == 0 ? limit/1024 + "g" : limit + "m") + " --";
    }

    private static void change(List<String> args, String old, String next) throws IOException {
        int i = args.indexOf(old);
        require(i >= 0 && i == args.lastIndexOf(old), "The reference memory options changed.");
        args.set(i, next);
    }

    void apply(List<String> args) throws IOException {
        if (fixed) return;
        change(args, "-Xms8g", "-Xms1g");
        change(args, "-Xmx8g", "-Xmx" + limit + "m");
        change(args, "-XX:+AlwaysPreTouch", "-XX:-AlwaysPreTouch");
        change(args, "-Dpzopt.gcPreTouch=true", "-Dpzopt.gcPreTouch=false");
        change(args, "-Dpzopt.gcHeapFixed=true", "-Dpzopt.gcHeapFixed=false");
    }
}
