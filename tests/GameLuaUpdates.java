import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

/** Standalone compatibility check. Uses the generated classes to compile synthetic Lua without running it. */
public final class GameLuaUpdates {
    private static Method compile, lookup;
    private static Object origin;
    private static Field constants;
    private static final String FILE_NAME = "Update.lua";

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static Object cached(String name, String text) throws ReflectiveOperationException {
        return origin == null ? lookup.invoke(null, name, text) : lookup.invoke(null, name, text, origin);
    }

    private static Object expect(String source, String label) throws Exception {
        Object value = cached(FILE_NAME, source);
        if (value == null) {
            Field entries = Class.forName("pzopt.LuaPrecompiler").getDeclaredField("cache");
            entries.setAccessible(true);
            for (Object future : ((Map<?,?>) entries.get(null)).values()) ((Future<?>) future).get();
            throw new AssertionError("Missing expected compiled source");
        }
        Object[] items = (Object[]) constants.get(value);
        check(Arrays.equals(items, new Object[]{label}), "Expected " + label + " in " + Arrays.toString(items));
        return value;
    }

    private static Path stage(Path directory, String source, FileTime stamp) throws Exception {
        Path file = directory.resolve(FILE_NAME);
        Files.writeString(file, source);
        Files.setLastModifiedTime(file, stamp);
        check(Files.getLastModifiedTime(file).equals(stamp), "Cannot preserve the test timestamp");
        return file;
    }

    private static void submit(Path file) throws Exception {
        compile.invoke(null, file.toString(), FILE_NAME);
    }

    private static void verify(Path folder) throws Exception {
        Class<?> helper = Class.forName("pzopt.LuaPrecompiler");
        Path sourceDir = Path.of(helper.getProtectionDomain().getCodeSource().getLocation().toURI());
        check(sourceDir.getFileName().toString().equals("join"), "The test needs the generated join classes first among the optimizer classes");
        constants = Class.forName("se.krka.kahlua.vm.Prototype").getField("constants");
        compile = helper.getDeclaredMethod("compileOne", String.class, String.class);
        try {
            lookup = helper.getDeclaredMethod("lookup", String.class, String.class);
        } catch (NoSuchMethodException expectedOnNewerBuild) {
            Class<?> chunk = Class.forName("se.krka.kahlua.vm.ChunkOrigin");
            origin = chunk.getField("NONE").get(null);
            lookup = helper.getDeclaredMethod("lookup", String.class, String.class, chunk);
        }
        compile.setAccessible(true);
        lookup.setAccessible(true);
        Field enabled = helper.getDeclaredField("started");
        enabled.setAccessible(true);
        check(!enabled.getBoolean(null), "Run this check in a fresh standalone JVM");
        // Enable lookups only in this test process. Leave automatic discovery and the actual game off.
        enabled.setBoolean(null, true);
        String a = "return 'autumn-a'\n";
        String b = "return 'autumn-b'\n";
        FileTime stamp = FileTime.fromMillis(1700000000000L);
        Path file = stage(folder, a, stamp);
        long size = Files.size(file);
        check(cached(FILE_NAME, a) == null, "Unexpected cache entry before preload");
        submit(file);
        Object first = expect(a, "autumn-a");
        stage(folder, b, stamp);
        check(Files.size(file) == size, "Test files must be the same length");
        check(cached(FILE_NAME, Files.readString(file)) == null, "Updated file matched the previous source");
        submit(file);
        check(expect(b, "autumn-b") != first, "Changed contents reused an old prototype");
        check(cached("Other.lua", b) == null, "Wrong script identity");
        check(expect(a, "autumn-a") == first, "Original source was not preserved");
        testConcurrentSources(helper, folder, stamp);
        submit(stage(folder, a, stamp));
        check(expect(a, "autumn-a") == first, "Restored contents did not recover the correct entry");
        if (origin != null) {
            var ctor = origin.getClass().getConstructor(String.class, String.class, String.class);
            origin = ctor.newInstance("modOne/" + FILE_NAME, FILE_NAME, "modOne");
            check(expect(a, "autumn-a") == first, "First owner could not use its own source");
            origin = ctor.newInstance("modTwo/" + FILE_NAME, FILE_NAME, "modTwo");
            check(cached(FILE_NAME, a) == null, "Cross-mod lookup carried the previous owner's metadata");
            System.out.println("The second mod did not inherit another mod's origin.");
        }
        System.out.println("Verified changed contents at the same length and timestamp, followed by rollback.");
    }

    private static void testConcurrentSources(Class<?> helper, Path folder, FileTime stamp) throws Exception {
        int copies = 64;
        ExecutorService pool = Executors.newFixedThreadPool(3);
        try {
            var tasks = new ArrayList<Callable<Path>>();
            for (int i = 0; i < copies; i++) {
                String label = String.format(Locale.ROOT, "version-%02d", i);
                Path other = stage(Files.createDirectory(folder.resolve("mod " + i)), "return '" + label + "'\n", stamp);
                tasks.add(() -> {
                    submit(other);
                    return other;
                });
            }
            List<Future<Path>> work = pool.invokeAll(tasks);
            for (int i = 0; i < copies; i++) {
                String label = String.format(Locale.ROOT, "version-%02d", i);
                expect(Files.readString(work.get(i).get()), label);
            }
        } finally {
            pool.shutdownNow();
        }
        for (String field : List.of("failed", "compiled")) {
            var n = helper.getDeclaredField(field);
            n.setAccessible(true);
            int count = ((AtomicInteger) n.get(null)).get();
            check(count == (field.equals("failed") ? 0 : copies + 2), "Unexpected " + field + " count " + count);
        }
        System.out.println("Verified " + copies + " same-name inputs on three workers.");
    }

    public static void main(String[] args) throws Exception {
        Path temp = Files.createTempDirectory("YIA Lua update ");
        try {
            verify(temp);
        } finally {
            try (var files = Files.walk(temp)) {
                for (Path path : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
    }
}
