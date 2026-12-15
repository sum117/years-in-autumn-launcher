package yia;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Client compatibility for the building cursor in Viewpoint 0.1.7.1 on 42.23.0. */
public final class ViewpointEvents {
    private static final String SCRIPT = "/media/lua/client/Viewpoint_Build.lua";
    private static final String SHA256 = "56165240c5ba69f1fb72f2da524bd4d2cd51cd1ead51a94f69e6e84972f08951";
    private static final int LENGTH = 6590;
    private static final String OLD = "OnDoTileBuilding2";
    private static final String KEYBOARD = "OnDoTileBuilding_Keyboard";

    private ViewpointEvents() {}

    static boolean buildingScript(String path) {
        return path != null && path.regionMatches(true, path.length() - SCRIPT.length(), SCRIPT, 0, SCRIPT.length());
    }

    // Check the file the game actually loaded, including local overrides. A
    // different script, a second match or a missing file leaves Events alone.
    static boolean matches(List<?> loaded, int length, String sha256) throws IOException {
        Path script = null;
        for (Object value : loaded) {
            if (!(value instanceof String path) || !buildingScript(path)) continue;
            if (script != null) return false;
            script = Path.of(path);
        }
        if (script == null || !script.isAbsolute() || !Files.isRegularFile(script, NOFOLLOW_LINKS)
                || Files.size(script) != length) return false;
        try (var input = Files.newInputStream(script, NOFOLLOW_LINKS)) {
            byte[] bytes = input.readNBytes(length + 1);
            if (bytes.length != length) return false;
            return sha256.equals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    // Use the existing event table. Its Add and Remove must share the game's
    // listener list. Never register callbacks here or redirect gamepad input.
    static boolean alias(Class<?> table, Object env, List<?> loaded, int length, String sha256)
            throws ReflectiveOperationException, IOException {
        if (!table.isInstance(env)) return false;
        var get = table.getMethod("rawget", Object.class);
        if (!table.isInstance(get.invoke(env, "ViewpointBuild")) || get.invoke(env, "Viewpoint") == null)
            return false;
        Object events = get.invoke(env, "Events");
        if (!table.isInstance(events) || get.invoke(events, OLD) != null) return false;
        Object keyboard = get.invoke(events, KEYBOARD);
        if (!table.isInstance(keyboard) || get.invoke(keyboard, "Add") == null ||
                get.invoke(keyboard, "Remove") == null || !matches(loaded, length, sha256)) return false;
        table.getMethod("rawset", Object.class, Object.class).invoke(events, OLD, keyboard);
        return true;
    }

    // Called on the Lua thread only after a successful RunLuaInternal.
    public static void loaded(String path) {
        // The launcher sets this flag only for 42.23 with ZombieBuddy selected.
        // ZombieBuddy remains responsible for all mod approvals.
        if (!buildingScript(path) || !Boolean.getBoolean("yia.scanWorkshop")) return;
        try {
            var manager = Class.forName("zombie.Lua.LuaManager");
            var table = Class.forName("se.krka.kahlua.vm.KahluaTable");
            if (manager.getField("loaded").get(null) instanceof List<?> loaded &&
                    !loaded.isEmpty() && path.equals(loaded.get(loaded.size() - 1)) &&
                    alias(table, manager.getField("env").get(null), loaded, LENGTH, SHA256)) {
                System.out.println("[YIA] Viewpoint building cursor uses the 42.23 keyboard event");
            }
        } catch (ReflectiveOperationException | IOException | RuntimeException | LinkageError e) {
            System.err.println("[YIA] Unable to check Viewpoint building controls (" +
                    e.getClass().getSimpleName() + ")");
        }
    }
}
