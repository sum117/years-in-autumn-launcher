package yia.launch;

import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import yia.ModCompile;
import yia.ModFiles;
import static yia.launch.Fileset.*;

public final class LauncherTest {
    private static final Progress QUIET = (stage,details,done,total) -> {};
    private interface Operation { void run() throws Exception; }

    private static void rejected(Operation action) throws Exception {
        try {
            action.run();
        } catch (IOException expected) {
            return;
        }
        throw new AssertionError("Expected the launcher to refuse this input");
    }

    public static void main(String[] args) throws Exception {
        if (args.length==1 && args[0].equals("--sample")) {
            System.in.read();
            return;
        }
        Path root = Files.createTempDirectory("YIA test ç ");
        try {
            paths(root);
            setupProgress(root);
            gameFiles(root);
            downloads(root);
            options(root);
            buildSelection(root);
            affinity(root);
            durations();
            assert Window.duration(0).equals("0s");
            assert Window.duration(60).equals("1m 0s");
            assert Window.loadingTime("6 GiB",700,4,false).endsWith("11m 40s ELAPSED");
            assert Window.loadingTime("6 GiB",701,65,false).endsWith("LAST UPDATE 1m 5s AGO");
            assert !Window.loadingTime("6 GiB",702,66,true).contains("LAST UPDATE");
            progress(root);
            worldProgress(root);
            reportQueue();
            statistics(root);
            preferences(root);
            settings(root.resolve("settings"));
            memory(root);
            buddy(root);
            var theme = new Theme();
            assert theme.art.getWidth() == 1920 && theme.icon.getWidth() == 512;
        } finally {
            removeTree(root);
        }
        System.out.println("Launcher tests passed");
    }

    private static void paths(Path root) throws Exception {
        Path app = Path.of(Main.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        Path data = root.resolve("profile");
        Path steam = Files.createDirectory(root.resolve("game"));
        rejected(() -> new Install(steam, steam.resolve("cache"), app, QUIET));
        rejected(() -> new Install(steam, Path.of(System.getProperty("user.home"),"Zomboid","test"), app, QUIET));
        if (!Profile.WINDOWS) {
            Path indirect=Files.createSymbolicLink(root.resolve("redirect"),steam);
            rejected(() -> new Install(steam,indirect.resolve("data"),app,QUIET));
        }
        var install = new Install(steam, data, app, QUIET);
        assert install.root.startsWith(data);
        assert install.current() == null;
        rejected(() -> Profile.validateGame(steam));
        try (var first = new Session(install)) {
            rejected(() -> new Session(install).close());
            rejected(()->first.verify(new Preferences(0,false,true,false)));
            rejected(() -> first.play(false, false, false, true, true, System.nanoTime()));
        }
        try (var again = new Session(install)) {
            assert again.install == install;
        }
        directory(install.root);
        Path active = install.root.resolve("active");
        atomicWrite(active, "../other".getBytes(StandardCharsets.UTF_8));
        rejected(install::current);
        String name = "client-" + UUID.randomUUID();
        atomicWrite(active, name.getBytes(StandardCharsets.UTF_8));
        assert install.current().equals(install.root.resolve(name));
        if (!Profile.WINDOWS) {
            Files.createSymbolicLink(install.root.resolve(name),steam);
            rejected(install::current);
        }
        Path folder=root.resolve("AnimSets");
        assert ModFiles.missing(folder.toFile());
        Files.createDirectory(folder);
        assert !ModFiles.missing(folder.toFile());
        assert !ModFiles.missing(active.toFile());
        if (!Profile.WINDOWS) {
            Path link=Files.createSymbolicLink(root.resolve("broken"),root.resolve("missing-target"));
            assert !ModFiles.missing(link.toFile());
            Files.delete(link);
        }
        var media = root.resolve("media");
        String add = root.resolve("mods/a/Example.lua").toString();
        var candidates = ModCompile.candidates(Map.of(
                "media/lua/shared/a.lua", add, "media/lua/server/b.lua", "ignore",
                "media/lua/client/base.lua", media.resolve("base.lua").toString(), "media/ui/x.png", "ignore"), media);
        assert candidates.equals(List.of(add.replace('\\','/')));
        if (!Profile.WINDOWS) {
            Path link = Files.createSymbolicLink(root.resolve("linked"), active);
            rejected(() -> digest(link));
            rejected(() -> tree(root, "linked"));
            removeTree(link);
            assert Files.isRegularFile(active);
        }
    }

    private static void setupProgress(Path root) throws Exception {
        Path steam = Files.createDirectory(root.resolve("game copy"));
        Path media = Files.createDirectory(steam.resolve("media"));
        Files.writeString(steam.resolve("stdlib.lua"),"fixture");
        Files.createDirectory(steam.resolve("natives"));
        Path target = Files.createDirectory(root.resolve("stage"));
        Path app = Path.of(Main.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        for (int i = 0; i < 1024; i++) Files.createFile(media.resolve("sample " + i));
        var stages = new ArrayList<String>();
        var install = new Install(steam, root.resolve("profile for setup"), app, (phase, detail, copied, size) -> {
            stages.add(detail);
            if (detail.equals("1024 game files found")) Thread.currentThread().interrupt();
        });
        // An interrupted scan must end before any game files are copied.
        try {
            install.copyStock(target,false);
            throw new AssertionError("A cancelled scan started copying");
        } catch (InterruptedIOException expected) {
            assert stages.contains("1024 game files found");
        } finally {
            Thread.interrupted();
        }
        try (var files = Files.list(target)) {
            assert files.findAny().isEmpty();
        }
    }

    private static void gameFiles(Path root) throws Exception {
        Path steam = Files.createDirectories(root.resolve("Steam Library/steamapps/common/ProjectZomboid"));
        Files.createDirectory(steam.resolve("media"));
        Path app = Path.of(Main.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        var install = new Install(steam, root.resolve("layout data"), app, QUIET, GameBuild.CURRENT);
        // Reproduce the Windows depot without requiring game files or loading native code.
        var libraries = List.of("bink2w64.dll", "bink64.dll", "fmod.dll", "fmodintegration64.dll",
                "fmodstudio.dll", "imgui-java64.dll", "jassimp64.dll", "jnidispatch.dll", "Lighting64.dll",
                "PZBullet64.dll", "PZClipper64.dll", "PZPathFind64.dll", "PZPopMan64.dll", "RakNet64.dll",
                "steam_api64.dll", "ZNetJNI64.dll", "ZNetNoSteam64.dll");
        var extras = List.of("ProjectZomboid64.exe", "ZombieBuddy.jar", "zbNative.dll", "unrelated.dll", "imgui.ini");
        for (String name : libraries) Files.writeString(steam.resolve(name),name);
        for (String name : extras) Files.writeString(steam.resolve(name),name);
        for (String name : List.of("stdlib.lua", "stdlib.lbc", Profile.GAME_JAR)) Files.writeString(steam.resolve(name),name);
        GameFiles.verify(steam,true,"test");
        rejected(() -> GameFiles.verify(steam,false,"test"));
        Path target = Files.createDirectory(root.resolve("Windows copy"));
        install.copyStock(target,true);
        for (String name : libraries) assert Files.mismatch(steam.resolve(name),target.resolve(name)) == -1;
        for (String name : extras) assert !Files.exists(target.resolve(name));
        assert !Files.exists(target.resolve("natives")) && !Files.exists(target.resolve("win64"));
        assert Files.readString(target.resolve("stdlib.lua")).equals("stdlib.lua");
        assert Files.readString(target.resolve("steam_appid.txt")).strip().equals("108600");
        assert !Files.exists(steam.resolve("steam_appid.txt"));
        Path sourceId = steam.resolve("steam_appid.txt");
        for (String id : List.of("\ufeff108600\r\n", "108600\0", "108600\r\n", "", "380870")) {
            Files.writeString(sourceId, id);
            Path copy = Files.createTempDirectory(root, "App ID ");
            install.copyStock(copy,true);
            assert Files.readString(copy.resolve("steam_appid.txt")).equals("108600\n");
            assert Files.readString(sourceId).equals(id);
        }
        Path idFile = target.resolve("steam_appid.txt");
        Files.writeString(idFile, "108600\r\n");
        GameFiles.verifyClient(target,true);
        Files.writeString(idFile, "380870");
        rejected(() -> GameFiles.verifyClient(target,true));
        Files.delete(idFile);
        rejected(() -> GameFiles.verifyClient(target,true));
        Path occupied = Files.createTempDirectory(root, "Occupied ");
        Files.writeString(occupied.resolve("steam_appid.txt"), "keep");
        rejected(() -> install.copyStock(occupied,true));
        assert Files.readString(occupied.resolve("steam_appid.txt")).equals("keep");
        Path missing = steam.resolve("PZPathFind64.dll");
        Files.delete(missing);
        Path empty = Files.createDirectory(root.resolve("Incomplete game"));
        try {
            install.copyStock(empty,true);
            throw new AssertionError("Accepted missing Windows DLL");
        } catch (IOException expected) {
            assert expected.getMessage().contains(missing.getFileName().toString());
        }
        try (var entries = Files.list(empty)) { assert entries.findAny().isEmpty(); }
        if (!Profile.WINDOWS) {
            Files.createSymbolicLink(missing,steam.resolve("unrelated.dll"));
            rejected(() -> GameFiles.verify(steam,true,"test"));
        }
        Files.createDirectories(steam.resolve("natives"));
        Files.writeString(steam.resolve("natives/libPZPathFind64.so"),"linux");
        Path linux = Files.createDirectory(root.resolve("Linux copy"));
        install.copyStock(linux,false);
        assert Files.readString(linux.resolve("steam_appid.txt")).equals("108600\n");
        assert Files.readString(sourceId).equals("380870");
        assert Files.readString(linux.resolve("natives/libPZPathFind64.so")).equals("linux");
        for (String name : libraries) assert !Files.exists(linux.resolve(name));
        Files.delete(linux.resolve("stdlib.lua"));
        rejected(() -> GameFiles.verify(linux,false,"test"));
    }

    private static void downloads(Path root) throws Exception {
        var lock = Packages.lock();
        assert lock.size() == 4;
        assert lock.get(0).name().equals("pzopt-3d39148846-classes.zip");
        assert lock.get(1).name().contains("42.22.2-0.3.9");
        for (String url : List.of("https://github.com.example.org/x", "http://github.com/x",
                "https://github.com:80/x", "https://example.org@github.com/a", "file:///bin")) {
            assert !Packages.trusted(URI.create(url));
        }
        for (String name : List.of("../up", "/bin", "a//b", "a\\b", "d:/evil", "x/./file", "")) {
            rejected(() -> Packages.destination(root, name));
        }
        assert Packages.destination(root, "media/test").equals(root.resolve("media/test"));
        Path cache = root.resolve("cache");
        rejected(() -> Packages.resolve(cache, false, QUIET));
        byte[] bytes = "sample".getBytes(StandardCharsets.UTF_8);
        var fixture = new Packages.Artifact(digest(bytes), bytes.length, URI.create("https://github.com/a.zip"));
        var output = new ByteArrayOutputStream();
        Packages.transfer(new ByteArrayInputStream(bytes), output, fixture, QUIET);
        assert Arrays.equals(bytes, output.toByteArray());
        rejected(() -> Packages.transfer(new ByteArrayInputStream(new byte[7]), output, fixture, QUIET));
        rejected(() -> Packages.transfer(new ByteArrayInputStream(new byte[5]), output, fixture, QUIET));
        var file = cache.resolve(lock.get(0).name());
        Files.write(file, bytes);
        assert fixture.valid(file);
        assert !lock.get(0).valid(file);
        rejected(() -> Packages.resolve(cache, true, QUIET));
        assert Arrays.equals(bytes, Files.readAllBytes(file));
        Files.write(file, new byte[bytes.length]);
        assert !fixture.valid(file);
        rejected(() -> Packages.standard(bytes, GameBuild.LEGACY));
        rejected(() -> Packages.standard(bytes, GameBuild.CURRENT));
    }

    private static void options(Path root) throws Exception {
        Path steam = root.resolve("game"), home = root.resolve("profile");
        var options = Main.Options.parse(new String[]{"--game",steam.toString(),"--data",home.toString(),
                "--verify","--offline","--reference","--uncapped"});
        assert options.game().equals(steam) && options.data().equals(home);
        assert options.offline() && options.unlimited() && !options.fast() && options.action().equals("--verify");
        rejected(() -> Main.Options.parse(new String[]{"--game"}));
        rejected(() -> Main.Options.parse(new String[]{"--menu","--join","--game",steam.toString()}));
        rejected(() -> Main.Options.parse(new String[]{"--game",steam.toString(),"-nosteam"}));
        var reference = properties("reference.properties");
        Reference.verifyProfile(reference);
        for (String key : List.of("vmAgents","saved","uncapped")) {
            Object old = reference.setProperty(key,"00");
            rejected(() -> Reference.verifyProfile(reference));
            reference.put(key,old);
        }
        assert !Main.recommended(16L<<30) && Main.recommended(31L<<30);
        for (boolean uncapped : new boolean[]{true,false}) {
            var settings = Profile.settings(uncapped);
            assert settings.size() == 66 && settings.get("luaChecksumExempt").equals("false");
            assert "auto".equals(settings.get("uncappedFps")) != uncapped;
            var menu = Profile.game(steam,home,uncapped,false,false);
            assert menu.stream().filter(x -> x.startsWith("-javaagent:")).toList().equals(Profile.AGENTS);
            assert menu.containsAll(List.of("-Xmx8g","-Dzomboid.steam=1","-cachedir="+home.resolve("player")));
            assert !menu.contains("+connect") && !menu.contains("-Dyia.fastJoin=true") && !menu.contains("-nosteam");
            assert menu.stream().filter(x -> x.startsWith("-Dpzopt.")).count() == 66;
            var join = Profile.game(steam,home,uncapped,true,true);
            assert join.subList(join.size()-2, join.size()).equals(List.of("+connect","66.51.99.128:16261"));
            assert join.contains("-Dyia.fastJoin=true");
            assert join.stream().noneMatch(v -> v.startsWith("-Dyia.joinServer="));
            assert join.stream().noneMatch(s -> s.toLowerCase(Locale.ROOT).contains("password"));
            assert !Profile.process(menu,steam,home).environment().containsKey("_JAVA_OPTIONS");
        }
    }

    private static void workshopLookup(Path root) throws Exception {
        File client=root.resolve("staging").toFile();
        var steam=root.resolve("Test drive/steamapps");
        for (var name:List.of("ProjectZomboid","ProjectZomboid/projectzomboid")) {
            Path base=steam.resolve("common").resolve(name);
            Path runtime=Files.createDirectories(base.resolve("jre64"));
            assert yia.WorkshopSource.installed(client,runtime)==client;
            Files.createFile(base.resolve(Profile.GAME_JAR));
            assert yia.WorkshopSource.installed(client,runtime)==client;
            Path mods=Files.createDirectories(steam.resolve("workshop/content/108600"));
            assert yia.WorkshopSource.installed(client,runtime).equals(base.toFile());
            assert yia.WorkshopSource.installed(client,base.resolve("jre"))==client;
            Files.delete(mods);
        }
        Path other=Files.createDirectories(root.resolve("Other game/jre64"));
        Files.createFile(other.getParent().resolve(Profile.GAME_JAR));
        assert yia.WorkshopSource.installed(client,other)==client;
        assert yia.WorkshopSource.installed(client,Path.of("jre64"))==client;
    }

    private static void buildSelection(Path root) throws Exception {
        var current=GameBuild.STEAM;
        assert GameBuild.identify("88987df1947615122ef2e565f16ea61ad8c090e32107efed7511416ca45e436f")==GameBuild.CURRENT;
        assert GameBuild.identify("3c4a7c5f149d784758c6fb5f8fa85f3a21d572e38bc081400e89035f8120d287")==GameBuild.LEGACY;
        assert GameBuild.identify("0".repeat(64))==GameBuild.UNKNOWN;

        Path game=Files.createDirectory(root.resolve("updated game"));
        Path data=Files.createDirectory(root.resolve("separate data"));
        Files.createDirectories(Profile.java(game).getParent());
        Files.createFile(Profile.java(game));
        Files.createDirectory(game.resolve("media"));
        Files.createDirectory(game.resolve("natives"));
        Files.createFile(game.resolve("stdlib.lbc"));
        Files.writeString(game.resolve(Profile.GAME_JAR),"Unsupported update");
        assert GameBuild.detect(game)==GameBuild.UNKNOWN;
        rejected(()->current.verifySteam(game));
        rejected(()->Profile.validateGame(game));
        var args=new Main.Options(game,data,"--menu",true,false,true);
        current.checkOptions(args);
        rejected(()->GameBuild.UNKNOWN.checkOptions(args));
        rejected(()->current.checkOptions(new Main.Options(game,data,"--join",false,true,true)));
        rejected(()->current.checkOptions(new Main.Options(game,data,"--menu",false,false,false)));
        Path app=Path.of(Main.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        var install=new Install(game,data,app,QUIET,current);
        var saved=new Preferences(6144,true,true,true);
        assert GameBuild.LEGACY.effective(saved)==saved;
        assert current.effective(saved).equals(new Preferences(6144,false,false,false,true));
        try (var session=new Session(install)) {
            rejected(()->session.verify(saved));
            rejected(()->session.play(false,false,true,saved,System.nanoTime()));
        }
        assert !Files.exists(GameBuild.steamData(data)) && !Files.exists(data.resolve("packages"));
        var update=GameBuild.CURRENT;
        var plain=new Preferences(6144,true,true,true,true);
        assert update.selection(plain)==GameBuild.STEAM;
        assert update.selection(saved)==update;
        assert GameBuild.LEGACY.selection(plain)==GameBuild.LEGACY;
        assert update.effective(saved)==saved && update.buddy() && !current.buddy();
        rejected(()->ZombieBuddy.append(new ArrayList<>(),game,data,current));
        assert update.profile(data).getParent().equals(data);
        assert !update.profile(data).equals(GameBuild.steamData(data));
        var plainArgs=Main.Options.parse(new String[]{"--game",game.toString(),"--data",data.toString(),"--plain","--verify"});
        assert update.selection(Preferences.load(plainArgs,update))==GameBuild.STEAM;
        rejected(()->Main.Options.parse(new String[]{"--game",game.toString(),"--plain","--uncapped"}));
        rejected(()->Main.Options.parse(new String[]{"--game",game.toString(),"--plain","--reference"}));
        rejected(()->GameBuild.LEGACY.checkOptions(plainArgs));
        rejected(()->update.checkOptions(new Main.Options(game,data,"--menu",false,false,false)));
        update.checkOptions(new Main.Options(game,data,"--join",false,true,true));
        var tuned=new Install(game,data,app,QUIET,update);
        assert !tuned.root.equals(new Install(game,data,app,QUIET).root);
        assert tuned.root.getFileName().toString().matches("b42230-[a-f0-9]{16}");
        try (var test=new Session(tuned)) {
            rejected(()->test.verify(saved));
            rejected(()->test.play(true,false,true,saved,System.nanoTime()));
        }
        assert !Files.exists(data.resolve("packages")) && !Files.exists(tuned.root);
        var lock=Packages.lock(update);
        assert lock.size()==4 && lock.get(0).name().equals("pzopt-bda9fe80f6-classes.zip");
        assert lock.get(0).hash().equals("69e1b4a14fa72f016b71bce0a1a7f3c39230ea83a67af4f02d43a6392c9529e7");
        assert lock.get(1).name().equals("MinidoracatClientPatches-42.23.0-0.3.15.zip");
        assert lock.get(1).hash().equals("dfe737a9aea2cdefa90160cac108e32e0d20b5bd90f54ec3cbb10d634a14d2fa");
        assert lock.subList(2,4).equals(Packages.lock().subList(2,4));
        rejected(()->Packages.lock(GameBuild.STEAM));
        var ref=properties(update.resourceName("reference.properties"));
        Reference.verifyProfile(ref,update);
        rejected(()->Reference.verifyProfile(ref,GameBuild.LEGACY));
        rejected(()->Reference.verifyProfile(properties("reference.properties"),update));
        assert ref.getProperty("count").equals("2018");
        for (String name : List.of("ImageData","TextureID","TextureIDAssetManager"))
            assert ref.getProperty("merged/zombie/core/textures/"+name+".class").matches("[0-9a-f]{64}");
        for (long mib : new long[]{-1, 8192, 16384, 24576, 30719}) assert Profile.textureBufferMb(mib << 20)==64;
        for (long mib : new long[]{30720, 32768, 65536}) assert Profile.textureBufferMb(mib << 20)==4096;
        assert properties(update.resourceName("loading.properties")).size()==10;
        for (boolean cap : new boolean[]{false,true}) {
            for (boolean fast : new boolean[]{false,true}) {
                var cmd=Profile.game(game,tuned.profile,cap,true,fast,new GameMemory(6144,false),update);
                assert cmd.stream().filter(v->v.startsWith("-javaagent:")).toList().equals(Profile.CURRENT_AGENTS);
                assert cmd.contains("-Dpzopt.textureBufferMb="+Profile.textureBufferMb());
                assert cmd.stream().noneMatch(v->v.contains("ZombieBuddy"));
                assert Profile.CURRENT_AGENTS.equals(List.of(
                        "-javaagent:.mdc-patches/MinidoracatClientPatches.jar=modules=core,client-fixes-standard",
                        "-javaagent:bridge.jar=b42230","-javaagent:pzopt/agent/pzopt-agent.jar"));
                assert cmd.contains("-Dyia.fastJoin=true")==fast;
                assert cmd.contains("-Dyia.joinServer="+Profile.SERVER)==fast;
                var menu=Profile.game(game,tuned.profile,cap,false,fast,new GameMemory(6144,false),update);
                assert menu.stream().noneMatch(v -> v.startsWith("-Dyia.joinServer="));
                assert cmd.contains("-Dpzopt.uncappedFps="+(cap ? "true" : "auto"));
                assert cmd.containsAll(List.of("-Dpzopt.luaChecksumExempt=false","-Dpzopt.luaZombieWriters=full",
                        "-Duser.home="+tuned.profile.resolve("home"),"-cachedir="+tuned.profile.resolve("player")));
                assert cmd.subList(cmd.size()-2,cmd.size()).equals(List.of("+connect",Profile.SERVER));
            }
        }
        saved.write(data);
        assert Preferences.load(args).equals(saved);
        assert Preferences.load(args,update).equals(new Preferences(6144,false,true,false));
        assert Preferences.load(plainArgs,update).equals(new Preferences(6144,false,true,false,true));
        plain.write(data,update);
        assert Preferences.load(args,update).equals(plain);
        assert Preferences.load(args,current).equals(plain);
        assert update.selection(Preferences.load(args,update))==GameBuild.STEAM;
        assert Preferences.load(args).equals(saved);
        new Preferences(0,false,true,false).write(data);
        assert Preferences.load(args,update).equals(plain);
        saved.write(data,update);
        assert Preferences.load(args,update).equals(saved);
        assert Preferences.load(args).equals(new Preferences(0,false,true,false));
        workshopLookup(root);
        Path space=GameBuild.steamData(data);
        assert space.getParent().equals(data) && !space.equals(data.resolve("player"));
        directory(space);
        Profile.preferences(space,root,false);
        assert Files.isDirectory(space.resolve("home")) && Files.isDirectory(space.resolve("player"));
        assert !Files.exists(space.resolve("player/pzopt")) && !Files.exists(data.resolve("player"));

        for (boolean connect: new boolean[]{false,true}) {
            for (int limit: new int[]{3072,6144,8192,12288}) {
                var cmd=GameBuild.steamCommand(game,data,connect,new GameMemory(limit,false));
                assert cmd.get(0).equals(Profile.java(game).toString());
                assert cmd.containsAll(List.of("-Xmx"+limit+"m","-Dzomboid.steam=1",
                        "-Duser.home="+space.resolve("home"),"-cachedir="+space.resolve("player")));
                assert cmd.stream().filter(v->v.startsWith("-Xmx")).count()==1 && cmd.contains("-XX:+UseG1GC");
                assert cmd.stream().noneMatch(v->v.contains("javaagent") || v.contains("pzopt")
                        || v.contains("bridge.jar") || v.contains("fastJoin") || v.contains("yia.joinServer") || v.equals("-nosteam"));
                int cp=cmd.indexOf("-cp");
                assert cp>0 && cmd.get(cp+1).equals(Profile.GAME_JAR) && cmd.get(cp+2).equals(Profile.MAIN);
                assert cmd.contains("+connect")==connect && cmd.contains(Profile.SERVER)==connect;
                if (connect) assert cmd.subList(cmd.size()-2,cmd.size()).equals(List.of("+connect",Profile.SERVER));
                var process=Profile.process(cmd,game,game);
                assert process.directory().equals(game.toFile());
                assert !process.environment().containsKey("CLASSPATH");
            }
        }

        var report=data.resolve("join-times.txt");
        for (var profile : List.of(current, GameBuild.STEAM, GameBuild.LEGACY)) {
            var events=new GameProgress(QUIET,true,System.nanoTime(),report,profile);
            events.launched();
            String guard="LOG  : General      f:0> [MinidoracatJavaPatch][TexPipelineGuard] active "+
                    "vanillaLimitBytes=67108864 effectiveLimitBytes=";
            events.line(guard+(profile==current ? "4294967296" : "67108864"));
            events.line(guard+"malformed");
            events.line("LOG  : General      f:0> STATE: exit zombie.gameStates.GameLoadingState");
            events.closed();
            String text=Files.readString(report);
            assert text.contains("Build "+profile.version);
            assert text.contains("42.22.2")==(profile==GameBuild.LEGACY);
            String expected=profile==GameBuild.STEAM ? "Steam game without optimizers" :
                    "YIA + MiniDoraCat + PZ Optimization";
            assert text.lines().filter(l -> l.startsWith("Client = ")).toList().equals(List.of("Client = "+expected));
            var limit=text.lines().filter(l -> l.startsWith("Active texture queue")).toList();
            assert limit.equals(profile==GameBuild.STEAM ? List.of() :
                    List.of("Active texture queue limit (MiB) = "+(profile==current ? "4096" : "64")));
        }
    }

    private static void affinity(Path root) throws Exception {
        Path sys = Files.createDirectory(root.resolve("system"));
        String cpu = "model name\t: AMD Ryzen 9 9950X3D 16-Core Processor";
        String status = "Cpus_allowed_list:\t0-31";
        Files.writeString(sys.resolve("online"),"0-31");
        for (int i=0; i<32; i++) {
            Path cache = Files.createDirectories(sys.resolve("cpu"+i+"/cache/index3"));
            Files.writeString(cache.resolve("level"),"3\n");
            Files.writeString(cache.resolve("size"),i%16<8?"98304K":"32768K");
            Files.writeString(cache.resolve("shared_cpu_list"),i%16<8?"0-7,16-23":"8-15,24-31");
        }
        assert Placement.selection(sys,cpu,status).equals("0,1,2,3,4,5,6,7,16,17,18,19,20,21,22,23");
        assert Placement.selection(sys,cpu,status.replace("31","29")).isEmpty();
        assert Placement.selection(sys,"unknown",status).isEmpty();
        Files.delete(sys.resolve("cpu0/cache/index3/level"));
        assert Placement.selection(sys,cpu,status).isEmpty();
    }

    private static void reportQueue() throws Exception {
        var writer=GameProgress.reportWriter();
        var running=new java.util.concurrent.CountDownLatch(1);
        var release=new java.util.concurrent.CountDownLatch(1);
        var entries=new ArrayList<Integer>();
        try {
            writer.execute(()->{
                running.countDown();
                try { release.await(5,java.util.concurrent.TimeUnit.SECONDS); }
                catch (InterruptedException stop) { Thread.currentThread().interrupt(); }
                entries.add(0);
            });
            assert running.await(5,java.util.concurrent.TimeUnit.SECONDS);
            for (int i=1;i<=500;i++) {
                int snapshot=i;
                writer.execute(()->entries.add(snapshot));
            }
            assert writer.getQueue().size()==1;
        } finally {
            release.countDown();
            writer.shutdown();
        }
        assert writer.awaitTermination(5,java.util.concurrent.TimeUnit.SECONDS);
        assert entries.equals(List.of(0,500));
    }

    private static void statistics(Path root) throws Exception {
        assert LoadingStats.counters("79 13 33 49329 1014 8451")
                .equals(new LoadingStats.Reading("79 13 33 49329 1014",8451));
        assert LoadingStats.counters("2 - - 1 - -").equals(new LoadingStats.Reading("2 - - 1 -",-1));
        assert LoadingStats.counters("2 - - 1 -").equals(new LoadingStats.Reading("2 - - 1 -",-1));
        assert LoadingStats.counters("- - - - - 8412").peakMiB()==8412;
        for (String line:new String[]{"0 0 0 IP 88","name","0 0 0 0 0\n1","0 0 0 0",
                "1 2 3 4 5 -2","1 2 3 4 5 name","1 2 3 4 5 12345678912345","1 2 3 4 5 6 7","",null}) {
            assert LoadingStats.counters(line).equals(LoadingStats.Reading.MISSING);
        }
        var memory=new LoadingStats.Memory();
        memory.sample(25,-1,-1);
        assert memory.summary().isEmpty();
        memory.sample(2025,5200,3800);
        memory.sample(4025,1415,9173);
        memory.sample(6025,-1,9150);
        memory.sample(8025,1415,-1);
        assert memory.summary().equals("\nGame peak resident memory (MiB) = 9173"+
                "\nLowest sampled available RAM (MiB) = 1415"+
                "\nLowest available RAM sample (ms from launch) = 4025");
        memory.sample(10025,0,-1);
        assert memory.summary().contains("available RAM (MiB) = 0\n");
        Path fixture=Files.writeString(root.resolve("reading"),"nope: 4\nMemAvailable:   4310 kB\n"+
                "VmHWM:  7286000 kB\nread_bytes: 520010\nsome avg10=1 avg60=1 avg300=1 total=6789\n");
        assert LoadingStats.proc(fixture,"MemAvailable:")==4310;
        assert LoadingStats.proc(fixture,"VmHWM:")==7286000;
        assert LoadingStats.proc(fixture,"read_bytes:")==520010;
        assert LoadingStats.proc(fixture,"some ")==6789;
        assert LoadingStats.proc(fixture,"missing")==-1;
        assert LoadingStats.proc(root.resolve("missing"),"x")==-1;
        var auto=new Preferences(0,false,true,false);
        String defaultPlan=LoadingStats.configuration(auto);
        assert defaultPlan.contains("Game memory selection = Auto");
        assert defaultPlan.contains("YIA loading and display fixes = on");
        assert defaultPlan.contains("ZombieBuddy requested = no");
        assert defaultPlan.contains("Frame limit selection = Saved");
        String custom=LoadingStats.configuration(new Preferences(12288,true,false,true));
        assert custom.contains("Game memory selection = Manual");
        assert custom.contains("YIA loading and display fixes = off");
        assert custom.contains("ZombieBuddy requested = yes");
        assert custom.contains("Frame limit selection = Uncapped");
        sampleConnections(root,auto,defaultPlan);
    }

    private static void sampleConnections(Path root,Preferences auto,String defaultPlan) throws Exception {
        String sample="[0-9]+( ([0-9]+|-)){"+(Profile.WINDOWS ? 8 : 5)+"}";
        String javaExe=Path.of(System.getProperty("java.home"),"bin",Profile.WINDOWS ? "java.exe" : "java").toString();
        var child=new ProcessBuilder(javaExe,"-Xmx32m","-XX:ActiveProcessorCount=1","-cp",
                System.getProperty("java.class.path"),LauncherTest.class.getName(),"--sample").start();
        long start=System.nanoTime();
        try (var stats=new LoadingStats(child,root.resolve("YIA.jar"),start,GameMemory.choose(16L<<30,0),auto)) {
            var report=root.resolve("loading.txt");
            var timeline=new GameProgress(QUIET,true,start,report);
            timeline.launched(stats);
            long end=start+5_000_000_000L;
            while (!Files.isRegularFile(report) && System.nanoTime()<end) Thread.sleep(10);
            String first=Files.readString(report);
            assert first.contains(defaultPlan) && !first.contains("New samples for this connection");
            assert stats.onConnection()==stats;
            assert first.contains("Game process started") && first.lines().anyMatch(s->s.matches(sample));
            String exit="LOG  : General      f:0> STATE: exit zombie.gameStates.GameLoadingState";
            timeline.line(exit);
            long retry=java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start);
            timeline.line("LOG  : Lua          f:0> UDPConnecting private-name");
            timeline.line("LOG  : General      f:0> ConnectToServerState: Start");
            long due=System.nanoTime()+5_000_000_000L;
            while (!Files.readString(report).contains("New samples for this connection") && System.nanoTime()<due)
                Thread.sleep(10);
            timeline.line(exit);
            timeline.closed();
            String text=Files.readString(report);
            assert text.contains("Status = Loading screen closed");
            assert text.contains("New samples for this connection");
            assert !text.contains("private-name");
            assert text.contains("Game heap limit (MiB) = 6144");
            assert text.lines().filter(s->s.matches(sample))
                    .allMatch(s->Long.parseLong(s.split(" ")[0])>=retry);
            assert text.lines().anyMatch(s->s.matches(sample));
            assert text.contains("Game_peak_MiB");
            if (!Profile.WINDOWS && LoadingStats.proc(Path.of("/proc",Long.toString(child.pid()),"status"),"VmHWM:")>=0)
                assert text.contains("Game peak resident memory (MiB) = ");
            assert !text.contains(root.toString()) && !text.contains("--sample");
        } finally {
            child.destroyForcibly().waitFor();
        }
    }

    private static void durations() {
        var d=new GameProgress.Durations();
        d.note("Loading game assets / Lua",110);
        d.note("Loading game assets / Models and animation",232);
        d.note("Checking Workshop items / Steam",240);
        d.note("Checking Workshop items / Steam",245);
        d.note("Checking server mods / Installed files",370);
        d.note("Reloading Lua / Finding game files",390);
        d.note("Reloading Lua / Indexing server mods",400);
        d.note("Reloading Lua / injected text",403);
        d.note("Reloading Lua / Finding Lua files",423);
        d.note("Reloading Lua / Running mod startup events",543);
        d.note("Server scripts ready / Waiting for world data",998);
        d.note("Loading the world / Requesting game data",1001);
        d.note("Streaming the map / Nearby chunks",1020);
        d.note("Map streaming wait finished",1500);
        assert !d.report().contains("World loading");
        d.note("Loading screen closed / Continue in the game",1901);
        String text=d.report();
        assert text.contains("Startup Lua = 122\n") && text.contains("Workshop checks and updates = 130\n");
        assert text.contains("Server mod reload = 608\n") && text.contains("Finding game files = 10\n");
        assert text.contains("Finding and running Lua files = 120\n") && text.contains("Running mod startup events = 455\n");
        assert text.contains("World loading = 900\n") && text.contains("Map streaming wait = 480\n");
        assert !text.contains("Indexing server mods") && !text.contains("injected") && !text.contains("Lua checksum");
        d.retry();
        assert d.report().contains("Startup Lua = 122\n") && !d.report().contains("Server mod reload");
        d.note("Lua checksum finished",2011);
        d.note("Verifying Lua files / Server checksums",2050);
        assert !d.report().contains("Lua checksum");
    }

    private static void worldProgress(Path root) throws Exception {
        var d=new GameProgress.Durations();
        d.note("Game process started",10);
        d.note("Menu reached",510);
        d.note("Connecting / Waiting for the server",600);
        d.note("First server mod entry",805);
        d.note("Server scripts ready / Waiting for world data",1220);
        d.note("Joining the world / Server queue",1230);
        d.note("Loading the world / Requesting game data",1250);
        d.note("Loading the world / Map files",1300);
        d.note("Tile definitions finished",1540);
        d.note("Preparing the world / Map zones ready",1740);
        d.note("Map streaming wait finished",2000);
        d.note("Preparing the world / Mod initialization",4060);
        d.note("Preparing the world / World objects",4560);
        d.note("Preparing the world / Waiting for assets",4600);
        assert !d.report().contains("Final asset wait");
        d.note("Asset wait finished",6250);
        d.note("Asset wait finished",6251);
        String text=d.report();
        for (String line : List.of("Game process to menu = 500", "Connection setup to first mod = 205",
                "First mod to server scripts ready = 415", "Server queue = 20",
                "World request to map scan = 50", "Tiles loaded to map zones ready = 200",
                "Streaming done to world events = 2060", "World events to object setup = 500",
                "Final asset wait = 1650")) assert text.contains(line+"\n") : line;
        d.retry();
        assert d.report().contains("Game process to menu = 500\n");
        assert !d.report().contains("Final asset wait") && !d.report().contains("first mod");
        d.note("Asset wait finished",7200);
        d.note("Preparing the world / Waiting for assets",7500);
        assert !d.report().contains("Final asset wait");

        String prefix="LOG  : General      f:0 st:0> ";
        String mod="LOG  : Mod          f:0 st:0> loading private-name";
        var rows=new ArrayList<String>();
        var path=root.resolve("world.txt");
        var p=new GameProgress((title,detail,done,total)->rows.add(title+" "+detail), true,System.nanoTime(),path);
        p.launched();
        p.line(mod);
        p.line(prefix+"STATE: exit zombie.gameStates.TermsOfServiceState");
        p.line(mod);
        p.line(prefix+"ConnectToServerState: Start");
        p.line(mod);
        p.line(prefix+"STATE: exit zombie.gameStates.LoadingQueueState");
        p.line(prefix+"LoadTileDefinitions end");
        p.line(prefix+"triggerEvent OnLoadedMapZones");
        p.line(prefix+"WorldStreamer.isBusy() loop end");
        p.line(prefix+"triggerEvent OnGameTimeLoaded");
        p.line(prefix+"GlobalObjects.initSystems() start");
        p.line(prefix+"bWaitForAssetLoadingToFinish2 start");
        assert rows.get(rows.size()-1).contains("Waiting for assets");
        p.line(prefix+"bWaitForAssetLoadingToFinish2 end private-name");
        assert rows.get(rows.size()-1).contains("Waiting for assets");
        p.line(prefix+"bWaitForAssetLoadingToFinish2 end");
        p.line(prefix+"STATE: exit zombie.gameStates.GameLoadingState");
        p.closed();
        String report=Files.readString(path);
        assert report.contains("Startup mod entries = 1\n") && report.contains("on last attempt = 1\n");
        assert report.contains("Distinct mod names seen at startup and during login = 1\n");
        assert report.contains("Game process to menu") && report.contains("Connection setup to first mod");
        assert report.contains("World events to object setup") && report.contains("Final asset wait");
        assert report.contains("Tiles loaded to map zones ready") && !report.contains("private-name");
        assert !report.contains("Last connection to loading screen exit");
        assert report.contains("Login attempts seen = 1\n");
        assert report.contains("Connection setup to loading screen exit = ");

        // A failed sign-in can be followed by a connection without a Lua sign-in marker.
        // A retry must not inherit a timer from a previous attempt.
        for (String failed : List.of(
                "WARN : Multiplayer f:0> ReceiveAccessDenied: Wrong username or password",
                prefix+"ConnectToServerState: Fail",
                "")) {
            var retry=new GameProgress(QUIET,true,System.nanoTime(),path,GameBuild.CURRENT);
            retry.launched();
            retry.line("LOG  : Lua f:0> UDPConnecting private-name");
            retry.line(prefix+"ConnectToServerState: Start");
            if (!failed.isEmpty()) retry.line(failed);
            retry.line(prefix+"ConnectToServerState: Start");
            retry.line(prefix+"STATE: exit zombie.gameStates.GameLoadingState");
            retry.closed();
            String summary=Files.readString(path);
            assert summary.contains("Login attempts seen = 2\n");
            assert summary.contains("Connection setup to loading screen exit = ");
            assert !summary.contains("Last connection to loading screen exit");
            assert !summary.contains("private-name");
        }

        String overlap="Distinct mod names seen at startup and during login";
        for (int trial=0;trial<6;trial++) {
            var q=new GameProgress((a,b,c,total)->{},true,System.nanoTime(),path);
            q.launched();
            q.line(mod);
            q.line(mod);
            if (trial==3) q.line(mod+"x".repeat(512));
            if (trial==4) for (int i=0;i<4096;i++) q.line(mod+i);
            q.line(prefix+"STATE: exit zombie.gameStates.TermsOfServiceState");
            q.line(prefix+"ConnectToServerState: Start");
            q.line(mod);
            q.line(mod);
            q.line(mod+"-other");
            if (trial==1 || trial==2) {
                q.line(prefix+"ConnectToServerState: Fail");
                q.line(prefix+"ConnectToServerState: Start");
                q.line(mod+"-other");
                if (trial==2) q.line(mod);
            }
            if (trial==5) q.line(mod+"\uFFFD");
            q.line(prefix+"STATE: exit zombie.gameStates.GameLoadingState");
            assert q.presetHint()==0;
            q.closed();
            String savedReport=Files.readString(path);
            assert !savedReport.contains("private-name") && !savedReport.contains(Fileset.digest("private-name".getBytes()));
            if (trial>=3) assert !savedReport.contains(overlap);
            else assert savedReport.contains(overlap+" = "+(trial==1?0:1)+"\n");
        }
        for (int trial=0;trial<4;trial++) {
            var q=new GameProgress(QUIET,trial!=2,System.nanoTime());
            for (int i=1;i<=3;i++) q.line(mod+i);
            q.line(prefix+"STATE: exit zombie.gameStates.TermsOfServiceState");
            q.line(prefix+"ConnectToServerState: Start");
            for (int i=1;i<=(trial==1?6:5);i++) q.line(mod+i);
            if (trial==3) q.line(mod+"x".repeat(512));
            assert q.presetHint()==0;
            q.line(prefix+"STATE: exit zombie.gameStates.GameLoadingState");
            assert q.presetHint()==(trial==0?3:0);
            q.line(prefix+"ConnectToServerState: Start");
            assert q.presetHint()==0;
            q.closed();
        }
    }

    private static void progress(Path root) throws Exception {
        var messages = new ArrayList<String>();
        var progress = new GameProgress((title, text, done, all) -> messages.add(title+" "+text), true, System.nanoTime(), root.resolve("join-times.txt"));
        progress.launched();
        String prefix = "LOG  : General      f:0 st:0> ";
        String mod = "LOG  : Mod          f:0 st:0> loading not-for-display\n";
        String data = mod + prefix+"ConnectToServerState: Start\r\n" + mod.repeat(5) +
                "unexpected " + "x".repeat(200000) + "\n" + prefix+"client: DoLuaChecksum start\n" +
                prefix + "STATE: exit zombie.gameStates.GameLoadingState";
        progress.read(new ByteArrayInputStream(data.getBytes(StandardCharsets.UTF_8)));
        assert progress.inWorld();
        assert messages.size() == 5 && messages.get(2).contains("5 mod entries");
        assert messages.stream().noneMatch(s -> s.contains("not-for-display"));
        progress.line(prefix+"ConnectToServerState: Start");
        assert !progress.inWorld();
        progress.line("WARN : Multiplayer f:0 at AccessDeniedPacket.processClientLoading> ReceiveAccessDenied: Wrong username or password given");
        assert messages.get(messages.size()-1).startsWith("Check your server login");
        progress.line("LOG  : Lua f:0> UDPConnecting not-for-display");
        assert messages.get(messages.size()-1).startsWith("Contacting the server");
        progress.line(prefix+"ConnectToServerState: Start");
        int count = messages.size();
        for (int i=0; i<250; i++) {
            progress.line(prefix+"ConnectToServerState: WorkshopConfirm GetItemState()=not-for-display");
        }
        assert messages.size() == count+1 && messages.get(count).startsWith("Checking Workshop items");
        progress.line(mod.trim());
        progress.line(prefix+"[ZB] java mod list to load:");
        progress.line(prefix+"[ZB] Loader.loadMods() took not-for-display");
        progress.line(prefix+"[Viewpoint] classes ahead: not-for-display");
        progress.line(prefix+"[Viewpoint] renderer started in not-for-display");
        String texture=prefix+"[MinidoracatJavaPatch][TexPipelineGuard] bytes=123 hwmBytes=";
        progress.line(texture+"1477767500 not-for-display");
        progress.line(texture+"1925");
        progress.line(prefix+"[MinidoracatJavaPatch][TexPipelineGuard] hwmBytes=1610612736");
        progress.line(texture+"9999999999999999999999999");
        progress.line(prefix+"[YIA] Reset packs");
        assert Files.readString(root.resolve("join-times.txt")).contains("Reloading Lua / Loading mod packs");
        progress.line(prefix+"[YIA] Precompiling not-for-display");
        progress.line(prefix+"[YIA] Reset definitions");
        assert messages.get(messages.size()-1).contains("Item definitions and scripts");
        progress.line(prefix+"[YIA] Definitions 1250");
        assert messages.get(messages.size()-1).contains("1250 files");
        progress.line(prefix+"[YIA] Definitions 2613 done");
        progress.line(prefix+"[YIA] Lua shared 250");
        progress.line(prefix+"[YIA] Lua client 1779 done");
        int n=messages.size();
        progress.line(prefix+"[YIA] Lua shared 123 not-for-display");
        progress.line(prefix+"[YIA] Reset definitions not-for-display");
        progress.line(prefix+"[YIA] Reset not-for-display");
        progress.line(prefix+"[YIA] Definitions 250 not-for-display");
        progress.line(prefix+"[YIA] Definitions 12345678901");
        progress.line(prefix+"[YIA] Lua token 250");
        progress.line(prefix+"[YIA] Lua client 54321678987654321");
        assert messages.size()==n;
        progress.line(prefix+"STATE: exit zombie.gameStates.GameLoadingState");
        assert !progress.viewInterfaceOff();
        var saved=root.resolve("join-times.txt");
        String duration=Files.readAllLines(saved).stream().filter(s->s.startsWith("Last connection")).findFirst().orElseThrow();
        String warning="[ViewpointUI] Viewpoint changed; the interface stays off";
        progress.line(prefix+warning+" not-for-display");
        progress.line("LOG  : Lua f:0> "+warning);
        assert !progress.viewInterfaceOff();
        progress.line(prefix+warning);
        assert progress.viewInterfaceOff();
        progress.closed();
        String timeline=Files.readString(saved);
        assert timeline.contains("ViewpointUI disabled itself.") && timeline.contains("Status = Loading screen closed");
        assert Files.readAllLines(saved).contains(duration);
        assert timeline.contains("Peak texture pipeline memory observed (MiB) = 1536");
        assert timeline.contains("Viewpoint / Renderer started");
        assert timeline.contains("ZombieBuddy / Client mod loader finished");
        assert timeline.contains("Server definitions / 2613 files  ·  Finished");
        assert timeline.contains("Server Lua / Shared  ·  250 files");
        assert timeline.contains("Server Lua / Client  ·  1779 files  ·  Finished");
        assert timeline.contains("Game process started") && timeline.contains("Loading screen closed");
        assert timeline.contains("Last connection to loading screen exit (ms)") && timeline.contains("on last attempt = 1");
        assert timeline.contains("Login attempts seen = 3\n");
        var handshakeFile=root.resolve("player-reply.txt");
        var login=new GameProgress(QUIET,true,System.nanoTime(),handshakeFile,GameBuild.CURRENT);
        String wait=prefix+"Waiting for player-connect response from server";
        String reply="WARN : General      f:0 st:0 at ConnectedPacket.parse        > ReceivePlayerConnect: guid=8390445588990 mtu=1492";
        String stop=prefix+"waiting for UdpEngine thread termination";
        login.line(prefix+"ConnectToServerState: Start");
        login.line(reply);
        login.line(prefix+"STATE: exit zombie.gameStates.GameLoadingState");
        login.line(wait);
        login.line(reply.replace("ConnectedPacket.parse","OtherMod.parse"));
        assert Files.readString(handshakeFile).contains("Status = Waiting for player reply");
        login.line(reply);
        login.line(reply);
        login.line(stop);
        String confirmed=Files.readString(handshakeFile);
        assert confirmed.contains("Status = Player reply recorded");
        assert confirmed.contains("Waiting for player reply (ms) = ");
        assert !confirmed.contains("Last connection to loading screen exit (ms) = ");
        assert confirmed.lines().filter(l->l.endsWith("\tPlayer reply recorded")).count()==1;
        assert !confirmed.contains("839044") && !confirmed.contains("1492");
        login.line("LOG  : Lua f:0> UDPConnecting private-name");
        login.line(prefix+"ConnectToServerState: Start");
        login.line(prefix+"STATE: exit zombie.gameStates.GameLoadingState");
        login.line(wait);
        login.line(stop);
        login.line(reply);
        login.closed();
        String interrupted=Files.readString(handshakeFile);
        assert interrupted.contains("Status = Network stopped before a recorded player reply");
        assert interrupted.contains("Login attempts seen = 2");
        assert interrupted.contains("Last connection to loading screen exit (ms) = ");
        assert !interrupted.contains("Waiting for player reply (ms) = ") && !interrupted.contains("private-name");
        var boot=new GameProgress((a,b,c,d)->{},true,System.nanoTime(),root.resolve("boot-times.txt"));
        boot.line(prefix+"Loading Lua");
        boot.line(prefix+"[YIA] Lua shared 1017 done");
        assert Files.readString(root.resolve("boot-times.txt")).contains("Startup Lua / Shared  ·  1017 files");
        boot.closed();
        assert Files.readString(root.resolve("boot-times.txt")).contains("Game closed");
        var retries=new GameProgress(QUIET,true,System.nanoTime(),root.resolve("retries.txt"));
        retries.launched();
        for (int i=0;i<350;i++) retries.line(prefix+"ConnectToServerState: WorkshopInit");
        retries.line(prefix+"STATE: exit zombie.gameStates.GameLoadingState");
        String report=Files.readString(root.resolve("retries.txt"));
        assert report.contains("Earlier stages omitted") && report.contains("Game process started");
        assert report.contains("Loading screen closed / Continue in the game") && report.lines().count()<210;
        assert !timeline.contains("not-for-display") && !timeline.contains("user") && !timeline.contains("password");
        assert messages.stream().noneMatch(s -> s.contains("not-for-display"));
    }

    private static void buddy(Path root) throws Exception {
        var game = Files.createDirectories(root.resolve("example/steamapps/common/ProjectZomboid"));
        rejected(()->ZombieBuddy.source(game, root));
        Files.writeString(game.resolve("ZombieBuddy.jar"), "incorrect");
        rejected(()->ZombieBuddy.source(game, root));
        var dir=Files.createDirectories(root.resolve("example/steamapps/workshop/content/108600/3619862853/mods/ZombieBuddy/libs"));
        Files.writeString(dir.resolve("ZombieBuddy.jar"), "unexpected change");
        rejected(()->ZombieBuddy.source(game, root));
        var options = new Main.Options(game,root.resolve("buddy"),"",true,false,true);
        assert !Preferences.load(options).buddy();
        new Preferences(12288,false,true,true).write(options.data());
        assert Preferences.load(options).buddy();
        assert !Preferences.load(new Main.Options(game,options.data(),"",true,false,false)).buddy();
    }

    private static void memory(Path root) throws Exception {
        assert GameMemory.automatic(-1)==3072 && GameMemory.automatic(0)==3072;
        assert GameMemory.automatic(8L<<30)==3072;
        for (int gb : new int[]{12,16,24,32,64}) assert GameMemory.automatic((long)gb<<30)==6144;
        for (int mb=1024;mb<=131072;mb+=63) {
            long ram=(long)mb<<20;
            assert GameMemory.minimum(ram)<=GameMemory.automatic(ram) && GameMemory.automatic(ram)<=GameMemory.maximum(ram);
            assert GameMemory.choose(ram,0).limit()<=6144;
        }
        assert GameMemory.choose(32L<<30,12288).label().equals("12 GiB");
        assert GameMemory.choose(16L<<30,0).launchOption().equals("-Xmx6g --");
        assert new GameMemory(6656,false).launchOption().equals("-Xmx6656m --");
        assert GameMemory.choose(32L<<30,8192).equals(GameMemory.REFERENCE);
        assert GameMemory.choose(16L<<30,12288).limit()==8192;
        assert GameMemory.read("-512")==0 && GameMemory.read("3141")==0 && GameMemory.read("12288")==12288;
        Path data=root.resolve("memory");
        var opts=new Main.Options(root,data,"",true,false,true);
        assert Preferences.load(opts).memory()==0;
        var override=new Preferences(12288,true,true,false);
        override.write(data);
        assert Preferences.load(opts).equals(override);
        for (int requested : new int[]{0,4096,6144,8192,12288}) {
            var heap=GameMemory.choose(32L<<30,requested);
            var args=Profile.game(root,data,false,true,true,heap);
            assert args.stream().filter(v->v.startsWith("-Xmx")).count()==1;
            assert args.stream().filter(v->v.startsWith("-Xms")).count()==1;
            assert args.stream().filter(v->v.startsWith("-javaagent:")).toList().equals(Profile.AGENTS);
            assert args.contains(heap.fixed()?"-Xmx8g":"-Xmx"+heap.limit()+"m");
            assert args.contains(heap.fixed()?"-XX:+AlwaysPreTouch":"-XX:-AlwaysPreTouch");
            assert args.contains("-Dpzopt.gcHeapFixed="+heap.fixed());
            assert args.contains("-Dpzopt.gcPreTouch="+heap.fixed());
            assert args.contains("-Dpzopt.luaChecksumExempt=false");
        }
    }

    private static Map<String,String> contents(Path dir) throws Exception {
        var found = new TreeMap<String,String>();
        if (!Files.exists(dir)) return found;
        try (var files = Files.walk(dir)) {
            for (Path file : files.filter(Files::isRegularFile).toList())
                found.put(key(dir.relativize(file)), Files.readString(file) + Files.getLastModifiedTime(file));
        }
        return found;
    }

    private static void settings(Path root) throws Exception {
        Path normal = PlayerSettings.normal(root);
        Path lua = Files.createDirectories(normal.resolve("Lua"));
        var mine = Map.of("options.ini", "version=8\nwidth=1440\n", "Lua/keysB42.ini", "VERSION=2\r\nForward=key:17\r\n",
                "Lua/layout.ini", "[1920x1080]\n", "Lua/ModOptions.ini", "tickbox|SWFancyLanterns|beltSlots|true\r\n",
                "Lua/NeatUI/settings.ini", "scale=2", "Lua/YIAUI_windows_Years_In_Autumn_Test.ini", "x=1");
        Files.createDirectories(lua.resolve("NeatUI"));
        for (var entry : mine.entrySet()) Files.writeString(normal.resolve(entry.getKey()), entry.getValue());
        for (String left : List.of("Lua/ServerListSteam.txt", "Lua/pz_modlist_settings.cfg", "Lua/other.lua", "mods/default.txt", "db/servers.db")) {
            Files.createDirectories(normal.resolve(left).getParent());
            Files.writeString(normal.resolve(left), "stays");
        }
        var before = contents(normal);

        for (var build : List.of(GameBuild.CURRENT, GameBuild.STEAM)) {
            Path profile = build.profile(root);
            Path player = profile.resolve("player");
            assert !PlayerSettings.offer(normal, profile);
            Profile.preferences(profile, root, build.tuned());
            assert !PlayerSettings.offer(normal, profile);
            var copied = contents(player);
            copied.remove("pzopt/framecap.ini");
            assert copied.keySet().equals(new TreeSet<>(mine.keySet())) : copied.keySet();
            for (var entry : mine.entrySet()) assert Files.readString(player.resolve(entry.getKey())).equals(entry.getValue());

            Files.writeString(player.resolve("Lua/keysB42.ini"), "my bindings");
            Files.delete(player.resolve("Lua/layout.ini"));
            Profile.preferences(profile, root, build.tuned());
            assert Files.readString(player.resolve("Lua/keysB42.ini")).equals("my bindings");
            assert !Files.exists(player.resolve("Lua/layout.ini"));

            var again = PlayerSettings.copy(normal, profile);
            assert again.files() == 2 && again.replaced().startsWith(profile);
            assert Files.readString(again.replaced().resolve("Lua/keysB42.ini")).equals("my bindings");
            assert Files.readString(player.resolve("Lua/keysB42.ini")).contains("key:17");
            assert PlayerSettings.copy(normal, profile).equals(new PlayerSettings.Result(0, null));
        }

        Path older = root.resolve("older");
        Files.createDirectories(older.resolve("player"));
        Profile.preferences(older, root);
        assert Files.notExists(older.resolve("player/Lua")) && PlayerSettings.offer(normal, older);
        assert !PlayerSettings.offer(root.resolve("no game"), older);
        PlayerSettings.answered(older);
        assert !PlayerSettings.offer(normal, older);
        assert contents(normal).equals(before);

        if (!Profile.WINDOWS) {
            Path linked = root.resolve("linked");
            Files.createDirectories(linked);
            Files.createSymbolicLink(linked.resolve("player"), normal);
            rejected(() -> PlayerSettings.copy(normal, linked));
            assert contents(normal).equals(before);
            Files.createSymbolicLink(lua.resolve("entityLayout.ini"), lua.resolve("other.lua"));
        }
        Files.write(lua.resolve("keysB42.ini"), new byte[1_048_576]);
        Files.writeString(lua.resolve("layout.ini"), "");
        Files.writeString(normal.resolve("options.ini"), "version=7\n");
        Path partial = root.resolve("partial");
        Profile.preferences(partial, root);
        var kept = contents(partial.resolve("player")).keySet();
        for (String bad : List.of("Lua/keysB42.ini", "Lua/layout.ini", "Lua/entityLayout.ini", "options.ini"))
            assert !kept.contains(bad);
        assert kept.contains("Lua/ModOptions.ini");
    }

    private static void preferences(Path root) throws Exception {
        Path old = Files.createDirectories(root.resolve("Zomboid")).resolve("options.ini");
        Files.writeString(old, "version=8\nwidth=1440\n");
        Path oldMods=Files.createDirectories(old.getParent().resolve("mods")).resolve("default.txt");
        String oldPreset="VERSION = 1,\nmods\n{\n    mod = ServerPack,\n}\n";
        Files.writeString(oldMods,oldPreset);
        Path profile = root.resolve("profile");
        Profile.preferences(profile, root);
        Path menu=profile.resolve("player/mods");
        assert !Files.exists(menu.resolve("default.txt"));
        Files.createDirectories(menu);
        assert !ZombieBuddy.enabled(profile);
        for (String name : List.of("ZombieBuddy", "\\ZombieBuddy")) {
            Files.writeString(menu.resolve("default.txt"),"VERSION = 1,\nmods\n{\n    mod = "+name+",\n}\n");
            assert ZombieBuddy.enabled(profile);
        }
        String clientPreset="VERSION = 1,\nmods\n{\n    mod = LocalCamera,\n}\n";
        Files.writeString(menu.resolve("default.txt"),clientPreset);
        Path copy = profile.resolve("player/options.ini");
        assert Files.mismatch(old,copy) == -1;
        Files.writeString(copy, "version=8\nwidth=1920\n");
        Profile.preferences(profile, root);
        assert Files.readString(oldMods).equals(oldPreset);
        assert Files.readString(menu.resolve("default.txt")).equals(clientPreset) && !ZombieBuddy.enabled(profile);
        assert Files.readString(copy).contains("1920") && Files.readString(old).contains("1440");
        assert Files.readString(profile.resolve("player/pzopt/framecap.ini")).contains("gameFps=0");
    }
}
