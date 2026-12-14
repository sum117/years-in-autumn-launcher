package yia.launch;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Pin only a complete, known two-CCD 9950X3D layout. Respect pre-existing restrictions. */
final class Placement {
    private Placement() {}

    static Set<Integer> ids(String list) {
        var set = new TreeSet<Integer>();
        for (String item : list.strip().split(",")) {
            String[] parts = item.split("-", -1);
            int first = Integer.parseInt(parts[0]);
            int last = parts.length == 2 ? Integer.parseInt(parts[1]) : first;
            if (parts.length > 2 || first < 0 || last < first || last > 4095) throw new IllegalArgumentException();
            for (int i = first; i <= last; i++) set.add(i);
        }
        return set;
    }

    static String selection(Path sys, String cpuInfo, String status) {
        if (!Pattern.compile("(?m)^model name\\s*:\\s*AMD Ryzen 9 9950X3D\\b").matcher(cpuInfo).find()) return "";
        try {
            Set<Integer> allowed = ids(status.lines().filter(s -> s.startsWith("Cpus_allowed_list:"))
                    .findFirst().orElseThrow().split(":", 2)[1]);
            if (allowed.size() != 32 || !allowed.equals(ids(Files.readString(sys.resolve("online"))))) return "";
            var groups = new HashMap<String, Set<Integer>>();
            for (int cpu : allowed) {
                Path cache = sys.resolve("cpu" + cpu + "/cache/index3");
                if (!Files.readString(cache.resolve("level")).trim().equals("3")) return "";
                String size = Files.readString(cache.resolve("size")).trim();
                var peers = ids(Files.readString(cache.resolve("shared_cpu_list")));
                if (!peers.contains(cpu) || peers.size() != 16 || !allowed.containsAll(peers)
                        || !peers.equals(groups.computeIfAbsent(size, key -> peers))) return "";
            }
            if (!groups.keySet().equals(Set.of("32768K", "98304K"))
                    || !Collections.disjoint(groups.get("32768K"), groups.get("98304K"))) return "";
            return groups.get("98304K").stream().map(String::valueOf).collect(Collectors.joining(","));
        } catch (IOException | RuntimeException unavailable) {
            return "";
        }
    }

    static String current() {
        if (Profile.WINDOWS || !Files.isExecutable(Path.of("/usr/bin/taskset"))) return "";
        try {
            return selection(Path.of("/sys/devices/system/cpu"), Files.readString(Path.of("/proc/cpuinfo")),
                    Files.readString(Path.of("/proc/self/status")));
        } catch (IOException | RuntimeException unavailable) {
            return "";
        }
    }

    static List<String> apply(List<String> cmd) {
        String mask = current();
        if (mask.isEmpty()) return cmd;
        var result = new ArrayList<>(List.of("/usr/bin/taskset", "--cpu-list", mask));
        result.addAll(cmd);
        return result;
    }
}
