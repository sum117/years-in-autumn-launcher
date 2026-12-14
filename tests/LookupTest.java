import java.util.*;
import yia.LoadedLua;

public final class LookupTest {
    static long checks;
    static void same(List<?> paths, Object query) {
        boolean expected = paths.contains(query);
        if (LoadedLua.contains(paths, query) != expected) throw new AssertionError("Query " + query);
        checks++;
    }

    public static void main(String[] args) {
        var rng = new Random(808);
        var paths = new ArrayList<String>();
        for (int i=0; i<20_000; i++) {
            var item = "mod/Lua/" + i + ".lua";
            paths.add(item);
            if (i % 2 == 0) same(paths, new String(item));
        }
        for (String p : List.of("Aa","BB","AaAa","BBBB","a/A","a/a")) {
            paths.add(p);
            same(paths, new String(p));
            same(paths, p);
        }
        Collections.reverse(paths);
        same(paths, "Aa");
        same(paths, "BB");
        paths.set(paths.indexOf("Aa"), "AaAa");
        same(paths, "Aa");
        paths.remove("BB");
        same(paths, "BB");
        paths.clear();
        same(paths, "AaAa");
        same(paths, null);
        paths.add(null);
        same(paths, null);
        same(List.of(42), 42);
        same(new ArrayList<>(List.of("other")), "a/A");
        for (int i=0; i<40_000; i++) {
            String p = "module/" + rng.nextInt(100);
            switch (rng.nextInt(9)) {
                case 0,1 -> paths.add(p);
                case 2 -> paths.remove(p);
                case 3 -> { if (!paths.isEmpty()) paths.set(rng.nextInt(paths.size()),p); }
                case 4 -> { if (!paths.isEmpty()) paths.remove(rng.nextInt(paths.size())); }
                case 5 -> Collections.reverse(paths);
                case 6 -> { if (rng.nextInt(100) == 0) paths = new ArrayList<>(); }
                default -> {}
            }
            same(paths, p);
            same(paths, new String(p));
            same(paths, "missing/" + i);
        }
        var custom = new ArrayList<String>() {
            @Override public boolean contains(Object query) {return true;}
        };
        same(custom, "arbitrary");
        System.out.println("Loaded script lookup parity checks " + checks);
    }
}
