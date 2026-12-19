package yia.launch;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static yia.launch.Fileset.require;

/** Files supplied by the supported x64 game depots, relative to the game JAR. */
final class GameFiles {
    private GameFiles() {}

    static final String APP_ID_FILE = "steam_appid.txt";
    static final String APP_ID = "108600";

    // Windows ships its DLLs next to ProjectZomboid64.exe. Never glob that folder:
    // it can contain optional mod loaders, overlays and unrelated DLLs.
    private static final List<String> WINDOWS = List.of(
            "Lighting64.dll", "PZBullet64.dll", "PZClipper64.dll", "PZPathFind64.dll",
            "PZPopMan64.dll", "RakNet64.dll", "ZNetJNI64.dll", "steam_api64.dll",
            "fmod.dll", "fmodintegration64.dll", "fmodstudio.dll", "jassimp64.dll");
    private static final List<String> ADDITIONAL = List.of(
            "bink2w64.dll", "bink64.dll", "imgui-java64.dll", "jnidispatch.dll", "ZNetNoSteam64.dll");

    static List<String> inputs(boolean windows) {
        var files = new ArrayList<>(List.of("media", Profile.GAME_JAR, "stdlib.lua", "stdlib.lbc"));
        if (windows) {
            files.addAll(WINDOWS);
            files.addAll(ADDITIONAL);
        } else {
            files.add("natives");
            files.add("linux64");
        }
        return files;
    }

    static void verify(Path game, boolean windows, String recovery) throws IOException {
        required(game, "stdlib.lua", recovery);
        if (windows) {
            for (String name : WINDOWS) required(game, name, recovery);
        } else {
            require(Files.isDirectory(game.resolve("natives"), NOFOLLOW_LINKS),
                    "Missing Linux natives folder. " + recovery);
        }
    }

    static void verifyClient(Path game, boolean windows) throws IOException {
        verify(game, windows, "Repair the YIA client.");
        Path id = game.resolve(APP_ID_FILE);
        require(Files.isRegularFile(id, NOFOLLOW_LINKS) && Files.size(id) <= 64
                        && APP_ID.equals(new String(Files.readAllBytes(id), StandardCharsets.US_ASCII).strip()),
                "Invalid Steam ID in the YIA copy. Choose Settings > Repair.");
    }

    private static void required(Path game, String name, String recovery) throws IOException {
        require(Files.isRegularFile(game.resolve(name), NOFOLLOW_LINKS) && Files.size(game.resolve(name)) > 0,
                "Missing or invalid " + name + ". " + recovery);
    }
}
