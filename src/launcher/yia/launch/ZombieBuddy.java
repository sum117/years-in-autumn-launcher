package yia.launch;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static yia.launch.Fileset.*;

/** Optional installed Java mod loader. Never import the player's Java mod approvals. */
final class ZombieBuddy {
    static final String VERSION = "2.3.4";
    static final String WORKSHOP = "https://steamcommunity.com/sharedfiles/filedetails/?id=3619862853";
    private static final String HASH = "eb79b9876332010733a8e0d7ce4fe0377846059a9e28859029e2a0fb449f6cf2";
    private static final String NAME = "ZombieBuddy.jar";

    private ZombieBuddy() {}

    static Path source(Path game, Path home) throws IOException {
        var choices = new ArrayList<Path>();
        for (Path dir=game; dir!=null && dir.getFileName()!=null; dir=dir.getParent()) {
            if (dir.getFileName().toString().equalsIgnoreCase("steamapps")) {
                choices.add(dir.resolve("workshop/content/108600/3619862853/mods/ZombieBuddy/libs").resolve(NAME));
                break;
            }
        }
        choices.add(game.resolve(NAME));
        choices.add(home.resolve("Zomboid/mods/ZombieBuddy/libs").resolve(NAME));
        for (Path path:choices) {
            if (!Files.exists(path, NOFOLLOW_LINKS)) continue;
            require(Files.isRegularFile(path, NOFOLLOW_LINKS) && Files.size(path)==13254999 &&
                    HASH.equals(digest(path)), "ZombieBuddy changed. This launcher supports "+VERSION+
                    ". Update the launcher or turn off ZombieBuddy in Settings.");
            return path;
        }
        throw new IOException("Subscribe to ZombieBuddy "+VERSION+" in the Workshop, or disable it in Settings.");
    }

    /** The loader only starts mods that the player also turned on in this profile's own mod list. */
    static boolean enabled(Path profile) {
        try {
            return Files.readString(profile.resolve("player/mods/default.txt")).lines()
                    .anyMatch(v -> v.strip().matches("mod\\s*=\\s*\\\\?ZombieBuddy,?"));
        } catch (IOException missing) {
            return false;
        }
    }

    static void append(List<String> args, Path game, Path data) throws IOException {
        append(args,game,data,GameBuild.LEGACY);
    }

    static void append(List<String> args, Path game, Path data, GameBuild build) throws IOException {
        require(build.buddy(), "ZombieBuddy needs a compatible tuned profile.");
        Path input=source(game, Path.of(System.getProperty("user.home")));
        Path parent=data.resolve("packages");
        directory(parent);
        Path dir=parent.resolve("ZombieBuddy-"+VERSION);
        directory(dir);
        Path agent=dir.resolve(NAME);
        require(!agent.toString().contains("="), "Choose a YIA data folder without an equals sign.");
        if (!Files.exists(agent,NOFOLLOW_LINKS)) {
            byte[] content=Files.readAllBytes(input);
            require(HASH.equals(digest(content)), "ZombieBuddy changed while copying. Try again after Steam finishes.");
            atomicWrite(agent,content);
        }
        require(HASH.equals(digest(agent)), "The local ZombieBuddy copy has changed. Check the YIA packages folder.");
        int pos=args.indexOf("-cp");
        require(pos>0 && args.stream().filter(s -> s.startsWith("-javaagent:")).toList().equals(build.agents()),
                "Expected the verified YIA agents before ZombieBuddy.");
        // Both launchers invoke the JRE directly. Keep the loader's normal approval dialogs.
        int headless=args.indexOf("-Djava.awt.headless=true");
        require(headless>=0,"Unexpected game display settings.");
        args.set(headless,"-Djava.awt.headless=false");
        if (build==GameBuild.CURRENT) args.add(pos++,"-Dyia.scanWorkshop=true");
        args.add(pos, "-javaagent:"+agent);
    }
}
