package yia.launch;

import java.io.IOException;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static yia.launch.Fileset.*;

final class Reference {
    private Reference() {}

    private static String listHash(List<String> lines) {
        return digest((String.join("\n", lines) + "\n").getBytes(StandardCharsets.UTF_8));
    }

    static void verifyProfile(Properties reference) throws IOException {
        var vm = new ArrayList<>(Profile.lines("tuned.vmargs"));
        vm.addAll(Profile.AGENTS);
        require(listHash(vm).equals(reference.getProperty("vmAgents")), "JVM arguments or agent order changed.");
        for (boolean unlimited : new boolean[]{false,true}) {
            var entries = Profile.settings(unlimited).entrySet().stream()
                    .map(e -> e.getKey()+"="+e.getValue()).sorted().toList();
            require(listHash(entries).equals(reference.getProperty(unlimited ? "uncapped" : "saved")),
                    "The effective optimizer settings differ from the reference.");
        }
    }

    static void verify(Path game, Progress progress) throws IOException {
        progress.stage("Checking the client", "Game files, optimizer classes and shaders");
        var reference = properties("reference.properties");
        verifyProfile(reference);
        var hashes = new TreeMap<String, String>();
        for (String sub : List.of("merged", "tuned", "media/shaders", "pzopt", ".mdc-patches",
                Profile.GAME_JAR, "pzopt.properties")) {
            collect(game, sub, hashes);
        }
        for (String name : reference.stringPropertyNames()) {
            if (name.endsWith(".class") || name.endsWith(".jar") || name.endsWith(".json"))
                require(reference.getProperty(name).equals(hashes.get(name)), "Reference mismatch in " + name + ".");
        }
        require(hashes.size() == Integer.parseInt(reference.getProperty("count"))
                        && reference.getProperty("runtime").equals(tree(hashes)),
                "The generated runtime has changed. Repair the client before playing.");
        for (String name : List.of("media/lua", "media/ui/pzopt")) {
            require(reference.getProperty(name).equals(tree(game, name)),
                    "Unexpected files under " + name + ". Verify your Steam installation, then repair the client.");
        }
        require(digest(game.resolve("bridge.jar")).equals(digest(resource("bridge.jar"))), "Launcher agent changed.");
        require(digest(game.resolve("media/ui/yia/autumn.png")).equals(digest(resource("art/autumn.png"))),
                "Unexpected loading artwork. Repair the client.");
        var extra = new HashMap<String,String>();
        collect(game, "join", extra);
        var loading=properties("loading.properties");
        require(extra.equals(loading), "Local loading code differs from the verified build.");
        try (var entries = Files.list(game)) {
            for (var path : entries.toList()) {
                String name = path.getFileName().toString();
                require(!Files.isSymbolicLink(path) && !name.endsWith(".class") &&
                        (!Files.isDirectory(path, NOFOLLOW_LINKS) || Set.of("media", "natives", "linux64", "win64",
                                "merged", "tuned", "join", "pzopt", ".mdc-patches").contains(name)),
                        "Unexpected item in this client. Repair the client before playing.");
            }
        }
        progress.stage("Client verified", "All " + hashes.size() + " reference files match");
    }

    static String recipe() throws IOException {
        var hash = sha256();
        for (var file : List.of("profiles/reference.properties", "profiles/loading.properties", "profiles/packages.lock", "profiles/client.properties",
                "profiles/experimental.properties", "profiles/tuned.properties", "profiles/tuned.vmargs", "art/autumn.png", "bridge.jar")) {
            hash.update(sha256().digest(resource(file)));
        }
        return "b42222-" + hex(hash.digest()).substring(0, 16);
    }
}
