package yia.launch;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.concurrent.TimeUnit;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static yia.launch.Fileset.*;

final class Install {
    final Path steam, data, root, app;
    final Progress progress;

    Install(Path steam, Path data, Path app, Progress progress) throws IOException {
        this.steam = steam.toRealPath();
        this.data = storage(data);
        this.root = this.data.resolve("clients").resolve(Reference.recipe());
        this.app = app.toRealPath();
        this.progress = progress;
        Path saves = storage(Path.of(System.getProperty("user.home"),"Zomboid"));
        require(!this.data.startsWith(this.steam) && !this.data.startsWith(saves),
                "Use a separate YIA folder outside the game and its regular profile.");
        for (Path dir : List.of(this.data.resolve("clients"),root,this.data.resolve("home"),this.data.resolve("player"))) {
            require(!Files.isSymbolicLink(dir), "Unexpected link in the YIA folder.");
        }
    }

    private static Path storage(Path requested) throws IOException {
        Path absolute = requested.toAbsolutePath().normalize();
        Path existing = absolute;
        while (existing != null && !Files.exists(existing, NOFOLLOW_LINKS)) existing = existing.getParent();
        require(existing != null, "Choose a local folder for your YIA data.");
        return existing.toRealPath().resolve(existing.relativize(absolute));
    }

    Path current() throws IOException {
        var path = root.resolve("active");
        if (!Files.exists(path, NOFOLLOW_LINKS)) return null;
        require(Files.isRegularFile(path, NOFOLLOW_LINKS) && Files.size(path)<128, "Invalid client selection.");
        String name = Files.readString(path).trim();
        require(name.matches("client-[0-9a-f-]{36}"), "Invalid client selection.");
        var selected = root.resolve(name);
        require(!Files.isSymbolicLink(selected), "Unexpected link in the client location.");
        return selected;
    }

    static boolean excluded(String key) {
        return key.equals("media/lua/client/pzopt") || key.equals("media/lua/shared/pzopt")
                || key.equals("media/ui/pzopt") || key.startsWith("media/shaders/pzopt_");
    }

    // The original Steam installation stays untouched. Copy only the game's data and native
    // runtime. The game continues to resolve its Workshop items via Steam on each connection.
    void stock(Path target) throws IOException {
        progress.stage("Reading your Steam installation", "Finding the game assets");
        var files = new ArrayList<Path>();
        var dirs = new ArrayList<Path>();
        long[] bytes = {0};
        for (String name : List.of("media", "natives", "linux64", "win64", Profile.GAME_JAR, "stdlib.lbc",
                "stdlib.lua", "steam_appid.txt", "steam_api64.dll")) {
            Path base = steam.resolve(name);
            if (!Files.exists(base, NOFOLLOW_LINKS)) continue;
            Files.walkFileTree(base, new SimpleFileVisitor<>() {
                @Override public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes a) throws IOException {
                    Path rel = steam.relativize(dir);
                    if (excluded(key(rel))) return FileVisitResult.SKIP_SUBTREE;
                    require(a.isDirectory() && !a.isOther(), "Cannot copy linked game data.");
                    dirs.add(rel);
                    return FileVisitResult.CONTINUE;
                }
                @Override public FileVisitResult visitFile(Path file, BasicFileAttributes a) throws IOException {
                    Path rel = steam.relativize(file);
                    if (excluded(key(rel))) return FileVisitResult.CONTINUE;
                    require(a.isRegularFile(), "Cannot copy linked game files.");
                    files.add(rel);
                    bytes[0] = Math.addExact(bytes[0], a.size());
                    return FileVisitResult.CONTINUE;
                }
            });
        }
        long needed = bytes[0] + 250_000_000L;
        require(Files.getFileStore(target).getUsableSpace() >= needed, "Free at least " +
                ((needed + 999_999_999) / 1_000_000_000) + " GB for a separate game copy.");
        for (Path dir : dirs) Files.createDirectory(target.resolve(dir));
        long copied = 0;
        long next = 0;
        for (var rel : files) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Setup cancelled.");
            Files.copy(steam.resolve(rel), target.resolve(rel), NOFOLLOW_LINKS);
            copied += Files.size(target.resolve(rel));
            if (copied >= next || copied == bytes[0]) {
                progress.show("Preparing a separate copy", "Game assets", copied, bytes[0]);
                next = copied + 4_000_000;
            }
        }
        Path appId = target.resolve("steam_appid.txt");
        if (Files.exists(appId)) require("108600".equals(Files.readString(appId).strip()), "Wrong Steam application.");
        else Files.writeString(appId, "108600\n", StandardOpenOption.CREATE_NEW);
        require(Files.isDirectory(target.resolve("natives")) && Files.isRegularFile(target.resolve("stdlib.lbc")),
                "Game files are missing. Verify Project Zomboid in Steam.");
        require(digest(target.resolve(Profile.GAME_JAR)).equals(properties("reference.properties").getProperty(Profile.GAME_JAR)),
                "The game changed during setup. Check the Steam version and try again.");
    }

    void run(List<String> cmd, Path cwd, String step) throws IOException, InterruptedException {
        Path log = Files.createTempFile(root, "verify-", ".txt");
        try {
            var process = Profile.process(cmd, steam, cwd).redirectOutput(log.toFile()).start();
            try {
                require(process.waitFor(120, TimeUnit.SECONDS), step + " timed out.");
                if (process.exitValue() != 0) {
                    Path failed = root.resolve("verification-error.txt");
                    Files.move(log, failed, StandardCopyOption.REPLACE_EXISTING);
                    throw new IOException(step + " failed. See " + failed);
                }
            } finally {
                if (process.isAlive()) process.destroyForcibly().waitFor();
            }
            if (step.startsWith("Checking")) {
                String text = Files.readString(log);
                require(text.contains("Verified 19 Standard classes, 10 shared classes, 66 settings")
                        && text.contains("483 classes") && text.contains("applied=19 mismatched=0"),
                        "The optimizer or Standard agent did not load correctly.");
            }
        } finally {
            Files.deleteIfExists(log);
        }
    }

    void check(Path tree, boolean uncapped) throws IOException, InterruptedException {
        check(tree, uncapped, false, GameMemory.REFERENCE);
        check(tree, uncapped, true, GameMemory.choose(Main.memory(),0));
    }

    void check(Path tree, boolean uncapped, boolean fast, GameMemory heap) throws IOException, InterruptedException {
        String step = "Checking " + (uncapped ? "uncapped FPS" : "your saved frame limit");
        progress.stage(step, (fast ? "Faster loading" : "Original profile") + "  ·  " + heap.label() + "  ·  Agents and settings");
        var cmd = Profile.game(steam,data,uncapped,false,fast,heap);
        int cp=cmd.indexOf("-cp");
        require(cp>0 && cmd.get(cp+2).equals(Profile.MAIN), "Invalid verification command.");
        cmd.subList(cp,cmd.size()).clear();
        // Exercise the actual maximum and optimizer options with a small initial allocation.
        require(cmd.remove(heap.fixed() ? "-Xms8g" : "-Xms1g") &&
                cmd.remove(heap.fixed() ? "-XX:+AlwaysPreTouch" : "-XX:-AlwaysPreTouch"), "Invalid memory profile.");
        cmd.addAll(List.of("-Xverify:all", "-Xms64m", "-XX:-AlwaysPreTouch", "-cp",
                String.join(File.pathSeparator, ".", Profile.GAME_JAR, app.toString()), "Check",
                uncapped ? "uncapped" : "saved", Integer.toString(heap.limit()), Boolean.toString(heap.fixed())));
        run(cmd, tree, step);
    }

    void assemble(Path target, List<Path> packages) throws IOException, InterruptedException {
        stock(target);
        progress.stage("Assembling the client", "MiniDoraCat Standard and PZ Optimization");
        Packages.optimizer(packages.get(0), target);
        Path art=target.resolve("media/ui/yia");
        Files.createDirectory(art);
        Files.write(art.resolve("autumn.png"),resource("art/autumn.png"),StandardOpenOption.CREATE_NEW);
        Packages.standard(packages.get(1), target);
        Files.write(target.resolve("pzopt.properties"), resource("profiles/client.properties"), StandardOpenOption.CREATE_NEW);
        Files.write(target.resolve("bridge.jar"), resource("bridge.jar"), StandardOpenOption.CREATE_NEW);
        String classpath = String.join(File.pathSeparator, app.toString(), target.resolve("bridge.jar").toString(),
                packages.get(2).toString(), packages.get(3).toString());
        for (String step : List.of("Merge", "Tune", "FastJoin")) {
            progress.stage("Building local classes", step);
            run(List.of(Profile.java(steam).toString(), "-Xmx384m", "-cp", classpath, step), target, step);
        }
        Reference.verify(target, progress);
        check(target, true);
        check(target, false);
    }

    Path setup(boolean online) throws IOException, InterruptedException {
        Profile.validateGame(steam);
        directory(root);
        directory(data.resolve("home"));
        Path previous;
        try {
            previous = current();
        } catch (IOException invalid) {
            // A repair can replace a damaged selection. Never remove the unknown target.
            previous = null;
        }
        var packages = Packages.resolve(data.resolve("packages"), online, progress);
        var stage = Files.createTempDirectory(root, "staging-");
        try {
            assemble(stage, packages);
            var next = root.resolve("client-" + UUID.randomUUID());
            Files.move(stage, next, StandardCopyOption.ATOMIC_MOVE);
            try {
                atomicWrite(root.resolve("active"), next.getFileName().toString().getBytes(StandardCharsets.US_ASCII));
            } catch (IOException failure) {
                removeTree(next);
                throw failure;
            }
            if (previous != null && Files.isDirectory(previous, NOFOLLOW_LINKS)) {
                try {
                    removeTree(previous);
                } catch (IOException ignored) {
                    progress.stage("Client ready", "An older copy is still in the clients folder.");
                }
            }
            return next;
        } finally {
            removeTree(stage);
        }
    }
}
