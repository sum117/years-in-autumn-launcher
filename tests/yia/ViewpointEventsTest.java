package yia;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;

/** Synthetic event tables and a three-byte input. No game or mod needed. */
public final class ViewpointEventsTest {
    private static final String SHA256 = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static final String OLD = "OnDoTileBuilding2";
    private static final String KEYBOARD = "OnDoTileBuilding_Keyboard";
    private static final String JOYPAD = "OnDoTileBuilding_Joypad";

    public static final class Table {
        private final HashMap<Object,Object> fields = new HashMap<>();
        public void rawset(Object key, Object value) { fields.put(key, value); }
        public Object rawget(Object key) { return fields.get(key); }
    }

    private static boolean alias(Table globals, String... files) throws Exception {
        return ViewpointEvents.alias(Table.class, globals, List.of(files), 3, SHA256);
    }

    private static void check(Path path) throws Exception {
        var globals = new Table();
        var events = new Table();
        var keyboard = new Table();
        var joypad = new Table();
        var original = new Table();
        String file = path.toString().replace('\\', '/');
        assert !ViewpointEvents.buildingScript(null);
        assert !ViewpointEvents.buildingScript("short");
        assert !ViewpointEvents.buildingScript("Viewpoint_Build.lua");
        assert !ViewpointEvents.buildingScript(file + ".bak");
        assert !ViewpointEvents.buildingScript(file.replace("client/", "server/"));
        assert ViewpointEvents.buildingScript(file);
        assert ViewpointEvents.buildingScript(file.toLowerCase(java.util.Locale.ROOT));
        Files.writeString(path, "abc");
        globals.rawset("Events", events);
        events.rawset(JOYPAD, joypad);
        events.rawset(KEYBOARD, keyboard);
        keyboard.rawset("Add", new Object());
        keyboard.rawset("Remove", new Object());
        assert !alias(globals, file);
        globals.rawset("ViewpointBuild", new Table());
        assert !alias(globals, file);
        globals.rawset("Viewpoint", new Table());
        assert !alias(globals);
        assert !alias(globals, "media/lua/client/Viewpoint_Build.lua");
        assert !alias(globals, file, file);
        assert !alias(globals, file + ".old");
        events.rawset(KEYBOARD, null);
        assert !alias(globals, file);
        events.rawset(KEYBOARD, keyboard);
        keyboard.rawset("Remove", null);
        assert !alias(globals, file);
        keyboard.rawset("Remove", new Object());
        events.rawset(OLD, original);
        assert !alias(globals, file);
        assert events.rawget(OLD) == original;
        events.rawset(OLD, null);
        Files.writeString(path, "abd");
        assert !alias(globals, file);
        Files.writeString(path, "abcd");
        assert !alias(globals, file);
        Files.delete(path);
        assert !alias(globals, file);
        assert events.rawget(OLD) == null;
        Files.writeString(path, "abc");
        assert alias(globals, "unrelated", file);
        assert events.rawget(OLD) == keyboard;
        assert events.rawget(KEYBOARD) == keyboard;
        assert events.rawget(JOYPAD) == joypad;
        assert !alias(globals, file);
        var second = new Table();
        globals.rawset("Events", second);
        assert !alias(globals, file);
        assert second.rawget(OLD) == null;
    }

    private static String hash(byte[] data) throws Exception {
        return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(data));
    }

    private static void audio() throws Exception {
        byte[] code = { 1, 2, (byte) 184, 0, 4, 5 };
        byte[] after = { 1, 2, 0, 0, 0, 5 };
        String before = hash(code), expected = hash(after);
        assert java.util.Arrays.equals(ViewpointAudio.omitVoidCall(code, 2, before, expected), after);
        assert hash(code).equals(before);
        assert ViewpointAudio.omitVoidCall(code, 2, expected, expected) == null;
        assert ViewpointAudio.omitVoidCall(code, 2, before, before) == null;
        assert ViewpointAudio.omitVoidCall(after, 2, expected, expected) == null;
        assert ViewpointAudio.omitVoidCall(code, -1, before, expected) == null;
        assert ViewpointAudio.omitVoidCall(code, code.length - 1, before, expected) == null;
        assert ViewpointAudio.keepGameAudio(null, new byte[1900]) == null;
        assert ViewpointAudio.keepGameAudio(ViewpointEventsTest.class.getProtectionDomain(), new byte[1900]) == null;
    }

    public static void main(String[] args) throws Exception {
        audio();
        var root = Files.createTempDirectory("event-test-");
        try {
            var client = Files.createDirectories(root.resolve("media/lua/client"));
            check(client.resolve("Viewpoint_Build.lua"));
        } finally {
            try (var tree = Files.walk(root)) {
                for (Path p : tree.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(p);
            }
        }
        System.out.println("Viewpoint keyboard event and audio compatibility tests passed");
    }
}
