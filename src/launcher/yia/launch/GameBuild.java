package yia.launch;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static yia.launch.Fileset.*;

/** Select by the installed game, independently of anything in the client cache. */
enum GameBuild {
    LEGACY(Profile.BUILD),
    CURRENT("42.23.0"),
    STEAM("42.23.0"),
    UNKNOWN("Unknown");

    final String version;
    GameBuild(String version) { this.version=version; }

    boolean tuned() { return this==CURRENT || this==LEGACY; }
    boolean buddy() { return tuned(); }

    String resourceName(String file) {
        return this==LEGACY ? file : "42.23.0/"+file;
    }

    List<String> agents() {
        return this==LEGACY ? Profile.AGENTS : this==CURRENT ? Profile.CURRENT_AGENTS : List.of();
    }

    Path profile(Path data) {
        return switch(this) {
            case LEGACY -> data;
            case CURRENT -> data.resolve("profile-42.23");
            case STEAM -> steamData(data);
            case UNKNOWN -> throw new IllegalStateException("Unsupported build");
        };
    }

    GameBuild selection(Preferences saved) {
        return this==CURRENT && saved.plain() ? STEAM : this;
    }

    String hash() throws IOException {
        require(this!=UNKNOWN, "Unsupported game build.");
        return properties(resourceName("reference.properties")).getProperty(Profile.GAME_JAR);
    }

    static GameBuild identify(String sha) throws IOException {
        if (CURRENT.hash().equals(sha)) return CURRENT;
        if (LEGACY.hash().equals(sha)) return LEGACY;
        return UNKNOWN;
    }

    static GameBuild detect(Path game) throws IOException {
        Path jar=game.resolve(Profile.GAME_JAR);
        if (!Files.isRegularFile(jar,NOFOLLOW_LINKS) || !Files.isRegularFile(Profile.java(game))
                || !Files.isDirectory(game.resolve("media"))) return UNKNOWN;
        return identify(digest(jar));
    }

    void checkOptions(Main.Options options) throws IOException {
        require(this!=UNKNOWN, "Unsupported game build. Use Normal game or get a matching launcher.");
        if (this==STEAM) {
            require(options.fast() && !options.unlimited(), "The --reference and --uncapped options need the tuned build.");
        }
        require(this==LEGACY || options.fast(), "The --reference option needs the 42.22.2 profile.");
        require(!options.plain() || this==STEAM, "Use --plain with the 42.23.0 Steam game.");
    }

    void validate(Path game) throws IOException {
        require(this!=UNKNOWN && detect(game)==(this==STEAM ? CURRENT : this),
                "The installed game changed. Restart YIA to check the new build.");
    }

    void verifySteam(Path game) throws IOException {
        require(this==STEAM, "Choose the Steam profile.");
        validate(game);
        require(Files.isDirectory(game.resolve("natives")) && Files.isRegularFile(game.resolve("stdlib.lbc")),
                "Game files are missing. Verify Project Zomboid in Steam.");
    }

    Preferences effective(Preferences saved) {
        return switch(this) {
            case LEGACY -> saved;
            case CURRENT -> saved;
            case STEAM -> new Preferences(saved.memory(),false,false,false,true);
            default -> throw new IllegalStateException("Unsupported game");
        };
    }

    GameMemory heap(Preferences saved) {
        var chosen=saved.heap();
        return tuned() ? chosen : new GameMemory(chosen.limit(),false);
    }

    static Path steamData(Path data) { return data.resolve("steam-42.23"); }

    // Only the installed JAR supplies classes. No loose overrides, generated
    // clients, Java agents, custom shaders or optimizer switches are used.
    static List<String> steamCommand(Path game, Path data, boolean connect, GameMemory heap) {
        Path profile=steamData(data);
        var args=new ArrayList<>(List.of(Profile.java(game).toString(),
                "-Djava.awt.headless=true", "--enable-native-access=ALL-UNNAMED",
                "--add-exports=java.base/jdk.internal.misc=ALL-UNNAMED", "-XX:-OmitStackTraceInFastThrow",
                "-Xms1g", "-Xmx"+heap.limit()+"m", "-XX:+UseG1GC",
                "-Dzomboid.steam=1", "-Dzomboid.znetlog=1",
                "-Djava.library.path="+String.join(File.pathSeparator,
                        "natives",Profile.WINDOWS ? "win64" : "linux64","."),
                "-Duser.home="+profile.resolve("home"),
                "-cp",Profile.GAME_JAR,Profile.MAIN,"-cachedir="+profile.resolve("player")));
        if (connect) args.addAll(List.of("+connect",Profile.SERVER));
        return args;
    }
}
