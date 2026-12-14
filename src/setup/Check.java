import java.lang.management.ManagementFactory;
import java.util.*;
import java.util.zip.ZipFile;
import yia.launch.Profile;

/** Exercise the real agents with the game's own JVM without starting a world or Steam. */
public final class Check {
    static void check(boolean condition, String reason) {
        if (!condition) throw new IllegalStateException(reason);
    }

    public static void main(String[] args) throws Exception {
        check(args.length==3 && Set.of("uncapped","saved").contains(args[0]) &&
                Set.of("true","false").contains(args[2]), "Expected the frame limit and game memory profile");
        boolean uncapped = "uncapped".equals(args[0]);
        var heap=new yia.launch.GameMemory(Integer.parseInt(args[1]),Boolean.parseBoolean(args[2]));
        long expected=(long)heap.limit()<<20;
        check(Runtime.getRuntime().maxMemory()==expected,"Unexpected Java maximum");
        var agents = ManagementFactory.getRuntimeMXBean().getInputArguments().stream()
                .filter(x -> x.startsWith("-javaagent:")).toList();
        check(agents.equals(Profile.AGENTS), "Agent order changed");
        var loader = Check.class.getClassLoader();
        for (String name : java.util.stream.Stream.concat(Bridge.TUNED.stream(), Bridge.JOIN.stream()).toList()) {
            Class.forName(name.replace('/', '.'), false, loader).getDeclaredMethods();
            check(Bridge.observed.contains(name), "Missing tuning for " + name);
        }
        int count = 0;
        try (var jar = new ZipFile(".mdc-patches/MinidoracatClientPatches.jar")) {
            for (var entry : Collections.list(jar.entries())) {
                String file = entry.getName();
                if (!file.matches("mdc/m/(core|client-fixes-standard)/patched/.+\\.class")) continue;
                String name = file.split("/patched/")[1].replace('/', '.');
                Class.forName(name.substring(0,name.length()-6), false, loader).getDeclaredMethods();
                count++;
            }
        }
        String status = (String)Class.forName("zombie.mdc.MdcAgent").getMethod("status").invoke(null);
        check(count == 19 && status.contains("applied=19 mismatched=0") &&
                Bridge.observed.size() == 10 + Bridge.TUNED.size() + Bridge.JOIN.size(), status);
        System.out.println(status);
        var config = Class.forName("pzopt.Config");
        var value = config.getMethod("value", String.class);
        var values = Profile.settings(uncapped);
        if (!heap.fixed()) {
            values.put("gcPreTouch","false");
            values.put("gcHeapFixed","false");
        }
        for (var pair : values.entrySet()) {
            String actual = (String)value.invoke(null, pair.getKey());
            check(pair.getValue().equals(actual), "Unexpected " + pair.getKey() + " = " + actual);
        }
        for (String pair : List.of("ENABLED=true", "HORDE_BATCH=exact", "ATLAS_BATCH=true",
                "CHAR_DRAW_PREP=true", "ANIMATOR_PARALLEL=true", "ANIM_BATCH_ASYNC=true",
                "ENTITY_UPDATE_PARALLEL=true", "POSTUPDATE_PARALLEL=true", "LUA_JIT=true",
                "LUA_ZOMBIE_WRITERS=full", "LUA_CHECKSUM_EXEMPT=false", "UPDATE_CHECK=false",
                "GPU_PSTATE=off", "UI_MAX_HZ=60", "FRAME_THREADS=4", "CHAR_DRAW_THREADS=6")) {
            String key = pair.split("=")[0];
            check(pair.equals(key + "=" + config.getField(key).get(null)), "Wrong effective setting " + key);
        }
        check((Boolean)Class.forName("pzopt.Overrides").getMethod("enabled").invoke(null), "Optimizer disabled");
        check(Arrays.stream(Class.forName("zombie.iso.IsoWorld").getDeclaredMethods())
                .anyMatch(m -> m.getName().equals("pzoptSortZombiesByScore")), "World override missing");
        System.out.println("Verified 19 Standard classes, 10 shared classes, " + values.size() + " settings, " +
                (uncapped ? "uncapped" : "saved cap") + ", " + heap.label());
    }
}
