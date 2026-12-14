import java.lang.reflect.*;
import java.util.*;

/** Optional local compatibility test. Uses synthetic item definitions with the installed game's classes. */
public final class GameLookups {
    static final String NORMAL = "Comparison", LOADING = "GameLoadingThread";
    static Class<?> manager, module, bucket, item;
    static Object scripts;
    static Method find;
    static int checks;

    @SuppressWarnings("unchecked")
    static Object module(String name, boolean disabled) throws Exception {
        var m = module.getConstructor().newInstance();
        module.getField("name").set(m, name);
        module.getField("disabled").setBoolean(m, disabled);
        ((Map<String,Object>)manager.getField("moduleMap").get(scripts)).put(name,m);
        ((List<Object>)manager.getField("moduleList").get(scripts)).add(m);
        return m;
    }

    @SuppressWarnings("unchecked")
    static Map<String,Object> items(Object mod) throws Exception {
        var field = bucket.getDeclaredField("scriptMap");
        field.setAccessible(true);
        return (Map<String,Object>)field.get(module.getField("items").get(mod));
    }

    static Object compare(String name, boolean fallback) throws Exception {
        Thread.currentThread().setName(NORMAL);
        Object expected = find.invoke(scripts, name, fallback);
        Thread.currentThread().setName(LOADING);
        Object actual = find.invoke(scripts, name, fallback);
        checks++;
        if (actual != expected) throw new AssertionError("Different lookup result for " + name);
        return actual;
    }

    @SuppressWarnings("unchecked")
    public static void main(String[] args) throws Exception {
        if (!Boolean.getBoolean("yia.fastJoin")) throw new IllegalArgumentException("Enable accelerated joining for this test");
        manager = Class.forName("zombie.scripting.ScriptManager");
        module = Class.forName("zombie.scripting.objects.ScriptModule");
        item = Class.forName("zombie.scripting.objects.Item");
        bucket = Class.forName("zombie.scripting.ScriptBucket");
        scripts = manager.getField("instance").get(null);
        find = manager.getMethod("FindItem", String.class, boolean.class);
        Object base = module("Base",false);
        Object other = module("Example",false);
        Object another = module("Pack", false);
        for (int i=0; i<100; i++) module("Stub" + i, i%4 == 0);
        var baseItems = items(base);
        var otherItems = items(other);
        var imports = (List<String>)module.getField("imports").get(base);
        var named = item.getConstructor().newInstance();
        var changed = item.getConstructor().newInstance();
        for (int i = 0; i < 1000; i++) {
            compare("Missing" + i, true);
            compare("Example.Missing" + i, false);
            compare("Base.Missing" + i, false);
            compare("Unknown.Missing" + i, i%2 == 0);
        }
        for (int i = 0; i < 4; i++) {
            otherItems.put("ExampleItem", named);
            compare("ExampleItem", true);
            compare("Example.ExampleItem", true);
            imports.add("Example");
            compare("ExampleItem", true);
            compare("Base.ExampleItem", false);
            baseItems.put("ExampleItem", changed);
            if (compare("Base.ExampleItem", true) != changed) throw new AssertionError("Edit was invisible");
            baseItems.remove("ExampleItem");
            compare("ExampleItem", true);
            imports.clear();
            otherItems.clear();
            if (compare("ExampleItem", true) != null) throw new AssertionError("Stale result after removal");
            module.getField("disabled").setBoolean(another,i%2==0);
        }
        System.out.println("Game item lookups matched for " + checks + " queries");
    }
}
