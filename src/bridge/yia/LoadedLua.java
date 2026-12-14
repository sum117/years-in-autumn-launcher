package yia;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/** A positive slot hint for the exact ArrayList used by LuaManager on build 42.22.2. */
public final class LoadedLua {
    private static final int MAX_HINTS = 8192;
    private static final ThreadLocal<HashMap<String,Integer>> HINTS =
            ThreadLocal.withInitial(HashMap::new);

    private LoadedLua() {}

    public static boolean contains(List<?> loaded, Object path) {
        if (loaded.getClass() != ArrayList.class || !(path instanceof String key)) {
            return loaded.contains(path);
        }
        var hints = HINTS.get();
        Integer hint = hints.get(key);
        if (hint != null && hint < loaded.size()) {
            // A reload, a removal, a list replacement or a same-size edit can invalidate a slot.
            // Match the current key every time. The game still reads its own current return value.
            try {
                if (key.equals(loaded.get(hint))) return true;
            } catch (IndexOutOfBoundsException changedDuringLookup) {
                return loaded.contains(key);
            }
        }
        int slot = loaded.indexOf(key);
        if (slot < 0) {
            if (hint != null) hints.remove(key);
            return false;
        }
        if (hints.size() >= MAX_HINTS) hints.clear();
        hints.put(key, slot);
        return true;
    }
}
