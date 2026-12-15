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
    final Path steam, data, profile, root, app;
    final GameBuild build;
    final Progress progress;

    Install(Path steam, Path data, Path app, Progress progress) throws IOException {
        this(steam,data,app,progress,GameBuild.LEGACY);
    }

    Install(Path steam, Path data, Path app, Progress progress, GameBuild build) throws IOException {
        this.build=build;
        this.steam = steam.toRealPath();
        this.data = storage(data);
        this.profile = build.profile(this.data);
        this.root = this.data.resolve("clients").resolve(build.tuned() ? Reference.recipe(build) : "unused");
        this.app = app.toRealPath();
        this.progress = progress;
        Path saves = storage(Path.of(System.getProperty("user.home"),"Zomboid"));
        require(!this.data.startsWith(this.steam) && !this.data.startsWith(saves),
                "Use a separate YIA folder outside the game and its regular profile.");
        for (Path dir : List.of(this.data.resolve("clients"),root,profile,profile.resolve("home"),profile.resolve("player"))) {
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
        require(build.tuned(),"No generated client for this profile.");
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

    private static void checkCancelled() throws InterruptedIOException {
        if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Setup cancelled.");
    }

    // The original Steam installation stays untouched. Copy only the game's data and native
    // runtime. The game continues to resolve its Workshop items via Steam on each connection.
    void stock(Path target) throws IOException {
        copyStock(target, Profile.WINDOWS);
        require(digest(target.resolve(Profile.GAME_JAR)).equals(build.hash()),
                "The game changed during setup. Check the Steam version and try again.");
    }

    void copyStock(Path target, boolean windows) throws IOException {
        GameFiles.verify(steam, windows, "Verify Project Zomboid in Steam.");
        progress.stage("Reading your Steam installation", "Finding the game assets");
        var files = new ArrayList<Path>();
        var dirs = new ArrayList<Path>();
        long[] bytes = {0};
        for (String name : GameFiles.inputs(windows)) {
            Path base = steam.resolve(name);
            if (!Files.exists(base, NOFOLLOW_LINKS)) continue;
            if (!name.equals("media") && !name.equals("natives") && !name.equals("linux64"))
                require(Files.isRegularFile(base, NOFOLLOW_LINKS), "Invalid game file " + name + ".");
            Files.walkFileTree(base, new SimpleFileVisitor<>() {
                @Override public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes a) throws IOException {
                    checkCancelled();
                    Path rel = steam.relativize(dir);
                    if (excluded(key(rel))) return FileVisitResult.SKIP_SUBTREE;
                    require(a.isDirectory() && !a.isOther(), "Cannot copy linked game data.");
                    dirs.add(rel);
                    return FileVisitResult.CONTINUE;
                }
                @Override public FileVisitResult visitFile(Path file, BasicFileAttributes a) throws IOException {
                    checkCancelled();
                    Path rel = steam.relativize(file);
                    if (excluded(key(rel))) return FileVisitResult.CONTINUE;
                    require(a.isRegularFile(), "Cannot copy linked game files.");
                    files.add(rel);
                    bytes[0] = Math.addExact(bytes[0], a.size());
                    if (files.size() % 1024 == 0)
                        progress.stage("Reading your Steam installation", files.size() + " game files found");
                    return FileVisitResult.CONTINUE;
                }
            });
        }
        checkCancelled();
        long needed = bytes[0] + 250_000_000L;
        require(Files.getFileStore(target).getUsableSpace() >= needed, "Free at least " +
                ((needed + 999_999_999) / 1_000_000_000) + " GB for a separate game copy.");
        progress.stage("Preparing a separate copy", files.size() + " game files");
        for (Path dir : dirs) {
            checkCancelled();
            Files.createDirectory(target.resolve(dir));
        }
        long copied = 0;
        long next = 0;
        int count = 0;
        for (Path rel : files) {
            checkCancelled();
            Files.copy(steam.resolve(rel), target.resolve(rel), NOFOLLOW_LINKS);
            copied += Files.size(target.resolve(rel));
            count++;
            if (copied >= next || count % 512 == 0 || count == files.size()) {
                progress.show("Preparing a separate copy", count + " / " + files.size() + " files", copied, bytes[0]);
                next = copied + 4_000_000;
            }
        }
        Path appId = target.resolve("steam_appid.txt");
        if (Files.exists(appId)) require("108600".equals(Files.readString(appId).strip()), "Wrong Steam application.");
        else Files.writeString(appId, "108600\n", StandardOpenOption.CREATE_NEW);
        GameFiles.verify(target, windows, "Repair the YIA client.");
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
                if (build==GameBuild.LEGACY) {
                    require(text.contains("Verified 19 Standard classes, 10 shared classes, 66 settings")
                            && text.contains("483 classes") && text.contains("applied=19 mismatched=0"),
                            "The optimizer or Standard agent did not load correctly.");
                } else {
                    require(text.contains("Verified 22 Standard classes, 12 shared classes, 67 settings")
                            && text.contains("active for revision bda9fe80f6: 496 classes")
                            && text.contains("applied=22 mismatched=0")
                            && text.contains("[YIA] 42.23.0 bridge armed for 12 shared classes"),
                            "The optimizer or YIA agent did not load correctly.");
                }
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
        var cmd = Profile.game(steam,profile,uncapped,false,fast,heap,build);
        int cp=cmd.indexOf("-cp");
        require(cp>0 && cmd.get(cp+2).equals(Profile.MAIN), "Invalid verification command.");
        cmd.subList(cp,cmd.size()).clear();
        // Exercise the actual maximum and optimizer options with a small initial allocation.
        require(cmd.remove(heap.fixed() ? "-Xms8g" : "-Xms1g") &&
                cmd.remove(heap.fixed() ? "-XX:+AlwaysPreTouch" : "-XX:-AlwaysPreTouch"), "Invalid memory profile.");
        cmd.addAll(List.of("-Xverify:all", "-Xms64m", "-XX:-AlwaysPreTouch", "-cp",
                String.join(File.pathSeparator, ".", Profile.GAME_JAR, app.toString()), "Check",
                uncapped ? "uncapped" : "saved", Integer.toString(heap.limit()), Boolean.toString(heap.fixed())));
        if (build==GameBuild.CURRENT) cmd.add(build.version);
        run(cmd, tree, step);
    }

    void assemble(Path target, List<Path> packages) throws IOException, InterruptedException {
        stock(target);
        progress.stage("Assembling the client", "MiniDoraCat Standard and PZ Optimization");
        Packages.optimizer(packages.get(0), target,build);
        Path art=target.resolve("media/ui/yia");
        Files.createDirectory(art);
        Files.write(art.resolve("autumn.png"),resource("art/autumn.png"),StandardOpenOption.CREATE_NEW);
        Packages.standard(packages.get(1), target, build);
        Files.write(target.resolve("pzopt.properties"), resource("profiles/"+build.resourceName("client.properties")), StandardOpenOption.CREATE_NEW);
        Files.write(target.resolve("bridge.jar"), resource("bridge.jar"), StandardOpenOption.CREATE_NEW);
        String classpath = String.join(File.pathSeparator, app.toString(), target.resolve("bridge.jar").toString(),
                packages.get(packages.size()-2).toString(), packages.get(packages.size()-1).toString());
        for (String step : List.of("Merge", "Tune", "FastJoin")) {
            progress.stage("Building local classes", step);
            var cmd = new ArrayList<>(List.of(Profile.java(steam).toString(), "-Xmx384m", "-cp", classpath, step));
            if (build==GameBuild.CURRENT && !step.equals("Tune")) cmd.add(build.version);
            run(cmd, target, step);
        }
        Reference.verify(target, progress,build);
        check(target, true);
        check(target, false);
    }

    Path setup(boolean online) throws IOException, InterruptedException {
        require(build.tuned(),"A tuned game is required for setup.");
        build.validate(steam);
        GameFiles.verify(steam, Profile.WINDOWS, "Verify Project Zomboid in Steam.");
        directory(root);
        directory(profile);
        directory(profile.resolve("home"));
        Path previous;
        try {
            previous = current();
        } catch (IOException invalid) {
            // A repair can replace a damaged selection. Never remove the unknown target.
            previous = null;
        }
        var packages = Packages.resolve(data.resolve("packages"), online, progress,build);
        var stage = Files.createTempDirectory(root, "staging-");
        try {
            assemble(stage, packages);
            build.validate(steam);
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
