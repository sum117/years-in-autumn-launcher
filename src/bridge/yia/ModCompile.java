package yia;

import java.lang.invoke.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Warm the upstream compiler only after the game resolves the server's installed files. */
public final class ModCompile {
    private ModCompile() {}
    private static volatile boolean joined;
    private static volatile Object current,reading;

    static void definitionsDone() { reading=null; }
    static boolean active() { return joined; }

    public static List<String> candidates(Map<?,?> active, Path media) {
        String prefix = media.toAbsolutePath().normalize().toString().replace('\\','/') + "/";
        var result = new ArrayList<String>();
        for (var entry : active.entrySet()) {
            if (!(entry.getKey() instanceof String key) || !(entry.getValue() instanceof String value)) continue;
            if (!key.endsWith(".lua") || !(key.startsWith("media/lua/shared/") || key.startsWith("media/lua/client/")
                    || (key.startsWith("media/maps/") && key.endsWith("/objects.lua")))) continue;
            String path = value.replace('\\','/');
            if (path.startsWith(prefix) || path.isBlank() || path.endsWith("/")) continue;
            result.add(path);
        }
        return result;
    }

    public static void prepare(Map<?,?> map) {
        // The other call to loadModPackFiles is during normal startup. It already has its own precompiler.
        if (!StackWalker.getInstance().walk(s -> s.anyMatch(f -> f.getClassName().equals("zombie.core.Core")
                && f.getMethodName().equals("ResetLua")))) return;
        joined=true;
        Object batch=new Object();
        current=batch;
        reading=null;
        try {
            var compiler = Class.forName("pzopt.LuaPrecompiler");
            if (!(Boolean)compiler.getMethod("enabled").invoke(null)) return;
            MethodHandle compile = MethodHandles.privateLookupIn(compiler, MethodHandles.lookup()).findStatic(
                    compiler, "compileOne", MethodType.methodType(void.class, String.class, String.class));
            List<String> paths = candidates(map, Path.of("media"));
            int workers = Math.max(1,Math.min(3,Runtime.getRuntime().availableProcessors()/4));
            var definitions=workers>=2 ? ModFiles.definitions(map,Path.of("media")) : List.<String>of();
            if (paths.isEmpty() && definitions.isEmpty()) return;
            // Keep neighbouring files together for read-ahead. The game still
            // loads and executes them in its own exact order on the main thread.
            paths.sort(Comparator.naturalOrder());
            reading=batch;
            var next = new AtomicInteger();
            ExecutorService executor = Executors.newFixedThreadPool(workers, r -> {
                var t = new Thread(r,"YIA mod compiler");
                t.setDaemon(true);
                t.setPriority(Thread.NORM_PRIORITY - 1);
                return t;
            });
            try {
                Runnable consume=() -> {
                    for (int index; current==batch && (index=next.getAndIncrement()) < paths.size();) {
                        String path = paths.get(index);
                        String name = path.substring(path.lastIndexOf('/') + 1);
                        try {
                            compile.invokeExact(path,name);
                        } catch (Throwable problem) {
                            if (problem instanceof Error fatal) throw fatal;
                            return; // Normal Lua loading can still compile every source.
                        }
                    }
                };
                if (!definitions.isEmpty()) {
                    executor.submit(()->{
                        ModFiles.readAhead(definitions,()->reading==batch);
                        consume.run();
                    });
                    workers--;
                }
                for (int w=0; w<workers; w++) executor.submit(consume);
            } finally {
                executor.shutdown();
            }
            System.err.println("[YIA] Precompiling " + paths.size() + " active mod scripts");
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            System.err.println("[YIA] Using the normal script compiler");
        }
    }
}
