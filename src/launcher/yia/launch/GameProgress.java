package yia.launch;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.nio.file.Path;
import java.util.*;

/** Recognize fixed engine milestones only. Never retain or display arbitrary console output. */
final class GameProgress {
    private static final java.util.regex.Pattern SCRIPT_COUNT =
            java.util.regex.Pattern.compile("\\[YIA\\] Lua (shared|client) ([0-9]{1,7})( done)?");
    private static final java.util.regex.Pattern DEFINITION_COUNT =
            java.util.regex.Pattern.compile("\\[YIA\\] Definitions ([0-9]{1,7})( done)?");
    // Report intervals with two observed boundaries, even when hundreds of
    // file counters have pushed the original milestones out of the timeline.
    static final class Durations {
        private static final String RESET="Reloading Lua / ";
        private static final List<String> STEPS=List.of("Finding game files", "Indexing server mods",
                "Loading mod packs", "Translations and mod settings", "Item definitions and scripts",
                "Mod animations", "Outfits and models", "Animation sets and actions", "Finding Lua files",
                "Running mod startup events");
        private static final String READY="Server scripts ready / Waiting for world data";
        private static final String WORLD="Loading the world / Requesting game data";
        private static final String EXIT="Loading screen closed / Continue in the game";
        private final Map<String,Long> times=new HashMap<>();
        private long boot=-1, startupLua=-1, started=-1, toMenu=-1;

        void retry() { times.clear(); }
        void note(String label,long when) {
            switch (label) {
                case "Game process started" -> started=when;
                case "Menu reached" -> {
                    if (started>=0 && when>=started && toMenu<0) toMenu=when-started;
                }
                case "Loading game assets / Lua" -> {
                    if (startupLua<0) boot=when;
                }
                case "Loading game assets / Models and animation" -> {
                    if (boot>=0 && startupLua<0) startupLua=when-boot;
                }
                case "Checking Workshop items / Steam", "Checking server mods / Installed files",
                        "Verifying Lua files / Server checksums", "Lua checksum finished",
                        "Connecting / Waiting for the server", "First server mod entry",
                        "Joining the world / Server queue", "Loading the world / Map files",
                        "Tile definitions finished", "Preparing the world / Map zones ready",
                        "Streaming the map / Nearby chunks", "Map streaming wait finished",
                        "Preparing the world / Mod initialization", "Preparing the world / World objects",
                        "Preparing the world / Waiting for assets", "Asset wait finished", READY, WORLD, EXIT ->
                    times.putIfAbsent(label,when);
                default -> {
                    if (label.startsWith(RESET) && STEPS.contains(label.substring(RESET.length())))
                        times.putIfAbsent(label,when);
                }
            }
        }

        private void span(StringBuilder out,String name,String a,String b) {
            Long from=times.get(a), to=times.get(b);
            if (from!=null && to!=null && to>=from) out.append(name).append(" = ").append(to-from).append('\n');
        }

        String report() {
            var out=new StringBuilder();
            if (toMenu>=0) out.append("Game process to menu = ").append(toMenu).append('\n');
            if (startupLua>=0) out.append("Startup Lua = ").append(startupLua).append('\n');
            span(out,"Connection setup to loading screen exit","Connecting / Waiting for the server",EXIT);
            span(out,"Connection setup to first mod","Connecting / Waiting for the server","First server mod entry");
            span(out,"First mod to server scripts ready","First server mod entry",READY);
            span(out,"Workshop checks and updates","Checking Workshop items / Steam","Checking server mods / Installed files");
            span(out,"Server mod reload",RESET+STEPS.get(0),READY);
            for (int i=0;i<STEPS.size();i++) {
                String name=STEPS.get(i);
                span(out,"  "+(name.equals("Finding Lua files") ? "Finding and running Lua files" : name),
                        RESET+name,i+1<STEPS.size()?RESET+STEPS.get(i+1):READY);
            }
            span(out,"Server queue","Joining the world / Server queue",WORLD);
            span(out,"World loading",WORLD,EXIT);
            span(out,"  World request to map scan",WORLD,"Loading the world / Map files");
            span(out,"  Lua checksum","Verifying Lua files / Server checksums","Lua checksum finished");
            span(out,"  Tiles loaded to map zones ready","Tile definitions finished","Preparing the world / Map zones ready");
            span(out,"  Map streaming wait","Streaming the map / Nearby chunks","Map streaming wait finished");
            span(out,"  Streaming done to world events","Map streaming wait finished","Preparing the world / Mod initialization");
            span(out,"  World events to object setup","Preparing the world / Mod initialization","Preparing the world / World objects");
            span(out,"  Final asset wait","Preparing the world / Waiting for assets","Asset wait finished");
            return out.isEmpty() ? "" : "\nMeasured intervals (ms). Some overlap. Indented rows are parts of a stage.\n"+out;
        }
    }

    private final Durations durations=new Durations();

    private final Progress ui;
    private final boolean joining;
    private int modCount, workshopChecks, startupMods;
    // Keep bounded fingerprints for this session only. Reports contain counts alone.
    private final Set<String> preset=new HashSet<>(), repeated=new HashSet<>();
    private boolean incompletePreset, incompleteLogin;

    private void modEntry(String line,String entry) {
        if (connected) modCount++;
        else startupMods++;
        // Never treat a truncated line or a decoding error as a matching name.
        if (line.length()>=512 || entry.isBlank() || entry.indexOf('\uFFFD')>=0 ||
                (!connected && startupMods>4096)) {
            if (connected) incompleteLogin=true;
            else incompletePreset=true;
            return;
        }
        if (incompletePreset || (connected && preset.isEmpty())) return;
        String id=Fileset.digest(entry.getBytes(StandardCharsets.UTF_8));
        if (!connected) preset.add(id);
        else if (preset.contains(id)) repeated.add(id);
    }

    private boolean canCompare() {
        return menuReached && modCount>0 && !incompletePreset && !incompleteLogin;
    }

    // Small overlaps can be dependencies of the player's optional client mods.
    int presetHint() {
        if (!joining || !inWorld || !canCompare()) return 0;
        int count=repeated.size();
        return count>1 && count>modCount/2 ? count : 0;
    }

    private void newAttempt() {
        if (!closed && samples!=null) samples=samples.onConnection();
        durations.retry();
        playerWait = playerReply = -1;
        networkStopped = false;
        modCount = workshopChecks = 0;
        repeated.clear();
        incompleteLogin=false;
    }
    private boolean menuReached;
    private boolean connected;
    private boolean inWorld;
    private final long start;
    private final Path report;
    private final GameBuild build;
    private long textureLimit=-1;
    private final List<String> stages = new ArrayList<>();
    private long connectedAt = -1, connectedFor = -1;
    private long playerWait = -1, playerReply = -1;
    private boolean networkStopped;
    private boolean interfaceOff;
    boolean viewInterfaceOff() { return interfaceOff; }
    private boolean attempted;
    private LoadingStats samples;
    private ThreadPoolExecutor writer;

    // Reading the game's console must not block on a slow disk. Every report
    // contains the full timeline, so only the newest pending copy is useful.
    static ThreadPoolExecutor reportWriter() {
        var pool=new ThreadPoolExecutor(1,1,5,TimeUnit.SECONDS,new ArrayBlockingQueue<>(1),task->{
            Thread worker=new Thread(task,"YIA local report");
            worker.setDaemon(true);
            return worker;
        },new ThreadPoolExecutor.DiscardOldestPolicy());
        pool.allowCoreThreadTimeOut(true);
        return pool;
    }
    private int attempts;
    private String lastStage="Starting game";
    private boolean closed;
    private long texturePeak=-1;
    private static final java.util.regex.Pattern TEXTURE_LIMIT = java.util.regex.Pattern.compile(
            "\\[MinidoracatJavaPatch\\]\\[TexPipelineGuard\\] active vanillaLimitBytes=[0-9]{1,13} effectiveLimitBytes=([0-9]{1,13})");
    private static final java.util.regex.Pattern TEXTURE_PEAK = java.util.regex.Pattern.compile(
            "\\[MinidoracatJavaPatch\\]\\[TexPipelineGuard\\] (?:bytes=[0-9]+ )?hwmBytes=([0-9]{1,13})(?: .*|$)");

    GameProgress(Progress ui, boolean joining, long start) {
        this(ui, joining, start, null);
    }

    GameProgress(Progress ui, boolean joining, long start, Path report) {
        this(ui, joining, start, report, GameBuild.LEGACY);
    }

    GameProgress(Progress ui, boolean joining, long start, Path report, GameBuild build) {
        this.build=build;
        this.report = report;
        this.ui = ui;
        this.joining = joining;
        this.start = start;
    }

    boolean inWorld() { return inWorld; }

    private long elapsed() { return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start); }

    // Every label passed here is fixed by this launcher. Never accept text from a log or a mod.
    private void mark(String label) {
        lastStage=label;
        // Keep the initial stages and latest events even after several login retries.
        if (stages.size()==192) {
            stages.subList(48,96).clear();
            stages.add(48,"-\tEarlier stages omitted");
        }
        long time=elapsed();
        durations.note(label,time);
        stages.add(time+"\t"+label);
    }

    void launched() { mark("Game process started"); }

    void launched(LoadingStats stats) {
        launched();
        if (report!=null) writer=reportWriter();
        samples=stats;
        samples.start(this::snapshot);
    }

    // Some mod loaders do not emit any events for minutes. Preserve samples
    // through these gaps, even if the game has to be closed by the player.
    private synchronized void snapshot() {
        if (!closed && !inWorld) save(lastStage);
    }

    private String playerStatus() {
        if (playerReply >= 0) return "Player reply recorded";
        if (playerWait < 0) return "Loading screen closed";
        return networkStopped ? "Network stopped before a recorded player reply" :
                closed ? "Game closed before a recorded player reply" : "Waiting for player reply";
    }

    private void save(String end) {
        if (report==null || !(attempted || joining)) return;
        String summary = "Years in Autumn  |  Build " + build.version +
                "\nMilliseconds from launch request. Timings use the game’s console events.\n"+
                "Client = "+(build.tuned() ? "YIA + MiniDoraCat + PZ Optimization" : "Steam game without optimizers")+"\n"+
                (textureLimit<0 ? "" : "Active texture queue limit (MiB) = "+(textureLimit>>20)+"\n")+
                (menuReached ? "Startup mod entries = "+startupMods+"\n" : "")+
                "Login attempts seen = "+attempts+"\nMod entries seen on last attempt = "+modCount+"\n"+
                (canCompare() ?
                        "Distinct mod names seen at startup and during login = "+repeated.size()+"\n" : "")+
                "Status = "+end+"\n"+
                (texturePeak<0 ? "" : "Peak texture pipeline memory observed (MiB) = "+(texturePeak>>20)+"\n")+
                (inWorld && connectedFor>=0 ? "Last connection to loading screen exit (ms) = "+connectedFor+"\n" : "")+
                (interfaceOff ? "ViewpointUI disabled itself. Check the Viewpoint and Interface add-on versions.\n" : "")+
                (playerWait >= 0 && playerReply >= playerWait ?
                        "Waiting for player reply (ms) = "+(playerReply-playerWait)+"\n" : "")+
                durations.report()+
                "\nElapsed ms\tStage\n0\tLaunch requested\n"+String.join("\n",stages)+"\n"+
                (samples==null ? "" : samples.report());
        Runnable write=()->{
            try {
                Fileset.atomicWrite(report,summary.getBytes(StandardCharsets.UTF_8));
            } catch (IOException | SecurityException ignored) {
                // A read-only folder must never prevent gameplay.
            }
        };
        if (writer==null) write.run();
        else writer.execute(write);
    }

    synchronized void closed() {
        closed=true;
        if (samples!=null) samples.close();
        if ((attempted || joining) && !inWorld) save("Game closed before a loading screen exit");
        if (inWorld && playerWait >= 0 && playerReply < 0) save(playerStatus());
        if (writer!=null) {
            writer.shutdown();
            try {
                if (!writer.awaitTermination(5,TimeUnit.SECONDS)) writer.shutdownNow();
            } catch (InterruptedException stopped) {
                writer.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
    }

    private void milestone(String title, String detail) {
        if (!title.equals("Loading server mods")) mark(title+" / "+detail);
        ui.gameStage(title, detail, elapsed(), inWorld);
    }

    synchronized void line(String line) {
        // The loading screen exits before the local player handshake. Keep its timer
        // separate and never save the connection identifier in the game's reply.
        if (inWorld && !networkStopped && playerReply < 0 && line.startsWith("WARN : General ")) {
            int marker = line.indexOf("> ");
            if (marker >= 0 && line.substring(0,marker).stripTrailing().endsWith(" at ConnectedPacket.parse")
                    && line.substring(marker+2).matches("ReceivePlayerConnect: guid=-?[0-9]+ mtu=[0-9]+\\.?")) {
                playerReply=elapsed();
                mark("Player reply recorded");
                save(playerStatus());
            }
            return;
        }
        if (!line.startsWith("LOG  : ") && !line.startsWith("WARN : Multiplayer ")) return;
        int cut = line.indexOf("> ");
        if (cut < 0) return;
        String message = line.substring(cut + 2);
        if (line.startsWith("WARN : Multiplayer ") && message.startsWith("ReceiveAccessDenied: ")) {
            connected = inWorld = false;
            connectedAt = -1;
            attempted = true;
            if (message.startsWith("ReceiveAccessDenied: Wrong username or password")) {
                milestone("Check your server login", "Retry in the game with your registered name");
            } else {
                milestone("Connection declined", "Check the game for details");
            }
            save("Server sign-in declined");
            return;
        }
        if (line.startsWith("LOG  : Lua ") && message.startsWith("UDPConnecting")) {
            inWorld = connected = false;
            attempted = true;
            newAttempt();
            attempts++;
            connectedAt = elapsed();
            milestone("Contacting the server", "Signing in through the game");
            return;
        }
        if (line.startsWith("LOG  : Mod ") && message.startsWith("loading ")) {
            if (!connected && (menuReached || attempted)) return;
            modEntry(line,message.substring("loading ".length()));
            if (!connected) return;
            if (modCount == 1) mark("First server mod entry");
            if (modCount == 1 || modCount % 5 == 0) milestone("Loading server mods", modCount + " mod entries");
            return;
        }
        if (!line.startsWith("LOG  : General ")) return;
        if (inWorld && !networkStopped) {
            if (playerWait < 0 && playerReply < 0 && message.equals("Waiting for player-connect response from server")) {
                playerWait=elapsed();
                mark("Waiting for player reply");
                save(playerStatus());
                return;
            }
            if (message.equals("waiting for UdpEngine thread termination")) {
                networkStopped=true;
                mark("Network shutdown recorded (also occurs on normal quit)");
                save(playerStatus());
                return;
            }
        }
        if (!interfaceOff && message.equals("[ViewpointUI] Viewpoint changed; the interface stays off")) {
            // Report the add-on's own decision. Never enable or edit third-party code.
            interfaceOff=true;
            milestone("ViewpointUI is off", "Check the Interface add-on version");
            save(inWorld ? playerStatus() : "Check the optional Interface add-on");
            return;
        }
        if (!inWorld && message.startsWith("[MinidoracatJavaPatch][TexPipelineGuard] ")) {
            var limit=TEXTURE_LIMIT.matcher(message);
            if (build.tuned() && limit.matches()) textureLimit=Long.parseLong(limit.group(1));
            var peak=TEXTURE_PEAK.matcher(message);
            if (peak.matches()) texturePeak=Math.max(texturePeak,Long.parseLong(peak.group(1)));
            return;
        }
        if (!inWorld && message.equals("[ZB] java mod list to load:")) {
            milestone("ZombieBuddy", "Checking client mods");
            return;
        }
        if (!inWorld && message.startsWith("[ZB] Loader.loadMods() took ")) {
            milestone("ZombieBuddy", "Client mod loader finished");
            return;
        }
        if (!inWorld && message.startsWith("[Viewpoint] classes ahead:")) {
            milestone("Viewpoint", "Preparing the renderer");
            return;
        }
        if (!inWorld && message.startsWith("[Viewpoint] renderer started in ")) {
            milestone("Viewpoint", "Renderer started");
            return;
        }
        if (connected && message.startsWith("[YIA] Reset ")) {
            String stage=switch(message) {
                case "[YIA] Reset media" -> "Finding game files";
                case "[YIA] Reset mods" -> "Indexing server mods";
                case "[YIA] Reset packs" -> "Loading mod packs";
                case "[YIA] Reset languages" -> "Translations and mod settings";
                case "[YIA] Reset definitions" -> "Item definitions and scripts";
                case "[YIA] Reset animations" -> "Mod animations";
                case "[YIA] Reset outfits" -> "Outfits and models";
                case "[YIA] Reset actions" -> "Animation sets and actions";
                case "[YIA] Reset lua" -> "Finding Lua files";
                case "[YIA] Reset events" -> "Running mod startup events";
                default -> null;
            };
            if (stage!=null) {
                milestone("Reloading Lua",stage);
                save(stage);
            }
            return;
        }
        if (message.startsWith("[YIA] Definitions ")) {
            var files=DEFINITION_COUNT.matcher(message);
            if (!files.matches()) return;
            boolean done=files.group(2)!=null;
            milestone((connected ? "Server" : "Startup")+" definitions",
                    Integer.parseInt(files.group(1))+" files"+(done ? "  ·  Finished" : ""));
            if (!inWorld && done) save("Definitions read");
            return;
        }
        if (message.startsWith("[YIA] Lua ")) {
            var scripts=SCRIPT_COUNT.matcher(message);
            if (!scripts.matches()) return;
            int n=Integer.parseInt(scripts.group(2));
            boolean done=scripts.group(3)!=null;
            String name=(connected ? "Server" : "Startup")+" Lua";
            String group=scripts.group(1).equals("shared") ? "Shared" : "Client";
            milestone(name,group+"  ·  "+n+" files"+(done ? "  ·  Finished" : ""));
            if (!inWorld && (done || n==0)) save("Loading Lua");
            return;
        }
        if (connected && (message.startsWith("ConnectToServerState: WorkshopConfirm GetItemState()=")
                || message.startsWith("ConnectToServerState: GetItemState()="))) {
            if (workshopChecks++ == 0) milestone("Checking Workshop items", "Steam");
            return;
        }
        if (connected && message.startsWith("[YIA] Precompiling ")) {
            milestone("Preparing mod scripts", modCount + " mod entries loaded");
            return;
        }
        if (connected && message.startsWith("[PersistentSurvivalCommunity]") &&
                message.contains("(OnResetLua:ConnectedToServer)")) {
            milestone("Server scripts ready", "Waiting for world data");
            return;
        }
        switch (message) {
            case "Loading networking libraries..." -> milestone("Starting Project Zomboid", "Networking");
            case "Loading UI texture pack" -> milestone("Loading game assets", "Interface textures");
            case "Loading Scripts" -> milestone("Loading game assets", "Base scripts");
            case "Loading Lua" -> {
                milestone("Loading game assets", "Lua");
                save("Loading Lua");
            }
            case "Loading models and animations" -> {
                milestone("Loading game assets", "Models and animation");
                save("Loading models and animation");
            }
            case "STATE: exit zombie.gameStates.TermsOfServiceState" -> {
                if (!menuReached) mark("Menu reached");
                menuReached=true;
                milestone(joining ? "Continue in the game" : "Main menu", joining ? "Use your YIA account. Leave Server Password blank." : "Choose a game");
            }
            case "ConnectToServerState: Start" -> {
                // Direct joins can reach setup without a UDPConnecting line. Count the
                // attempt once and report only the intervals whose endpoints we saw.
                if (connectedAt < 0 || connected) {
                    attempts++;
                    connectedAt = -1;
                }
                attempted = true;
                newAttempt();
                connected = true;
                inWorld = false;
                milestone("Connecting", "Waiting for the server");
            }
            case "ConnectToServerState: TestTCP" -> milestone("Connecting", "Checking server requirements");
            case "ConnectToServerState: WorkshopInit", "ConnectToServerState: WorkshopQuery",
                    "ConnectToServerState: WorkshopConfirm" -> milestone("Checking Workshop items", "Steam");
            case "ConnectToServerState: WorkshopUpdate" -> milestone("Updating Workshop items", "Follow progress in the game");
            case "ConnectToServerState: ServerWorkshopItemScreen" ->
                    milestone("Check the game window", "Workshop confirmation");
            case "ConnectToServerState: CheckMods" -> milestone("Checking server mods", "Installed files");
            case "ConnectToServerState: Fail" -> {
                connected = false;
                connectedAt = -1;
                milestone("Connection stopped", "Check the game for details");
                save("Connection stopped");
            }
            case "STATE: exit zombie.gameStates.MainScreenState" -> milestone("Joining the world", "Server queue");
            case "STATE: exit zombie.gameStates.LoadingQueueState" -> milestone("Loading the world", "Requesting game data");
            case "IsoMetaGrid.Create: begin scanning directories" -> milestone("Loading the world", "Map files");
            case "client: DoLuaChecksum start" -> milestone("Verifying Lua files", "Server checksums");
            case "client: DoLuaChecksum end" -> mark("Lua checksum finished");
            case "WorldStreamer.isBusy() loop end" -> mark("Map streaming wait finished");
            case "bWaitForAssetLoadingToFinish2 start" -> milestone("Preparing the world", "Waiting for assets");
            case "bWaitForAssetLoadingToFinish2 end" -> {
                mark("Asset wait finished");
                milestone("Finishing loading", "Check the game window");
            }
            case "LoadTileDefinitions start" -> milestone("Loading the world", "Tile definitions");
            case "LoadTileDefinitions end" -> mark("Tile definitions finished");
            case "triggerEvent OnLoadedMapZones" -> milestone("Preparing the world", "Map zones ready");
            case "GlobalObjects.initSystems() start" -> milestone("Preparing the world", "World objects");
            case "WorldStreamer.isBusy() loop start" -> milestone("Streaming the map", "Nearby chunks");
            case "triggerEvent OnGameTimeLoaded" -> milestone("Preparing the world", "Mod initialization");
            case "STATE: exit zombie.gameStates.GameLoadingState" -> {
                connectedFor=connectedAt<0 ? -1 : elapsed()-connectedAt;
                inWorld = true;
                connected = false;
                milestone("Loading screen closed", "Continue in the game");
                if (samples!=null) samples.close();
                save("Loading screen closed");
                connectedAt = -1;
            }
            default -> { }
        }
    }

    void read(InputStream output) throws IOException {
        // Bound the memory used even if a mod prints one very long line.
        try (var reader = new InputStreamReader(output, StandardCharsets.UTF_8)) {
            char[] buffer = new char[16384];
            var line = new StringBuilder();
            for (int n; (n = reader.read(buffer)) != -1;) {
                for (int i = 0; i < n; i++) {
                    char c = buffer[i];
                    if (c == '\n') {
                        line(line.toString());
                        line.setLength(0);
                    } else if (c != '\r' && line.length() < 512) {
                        line.append(c);
                    }
                }
            }
            if (line.length() > 0) line(line.toString());
        }
    }
}
