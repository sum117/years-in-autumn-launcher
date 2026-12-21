package yia.launch;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static yia.launch.Fileset.*;

/**
 * Brings over what a player set up in the normal game. Only named settings files are copied. Mod lists, saved
 * accounts, Java mod approvals and saves stay behind. The normal Zomboid folder is read and never written.
 */
final class PlayerSettings {
    private static final int LIMIT = 1_048_576;
    private static final String MARK = "settings-imported.txt";

    /** Files the game and the server's mods write under Zomboid/Lua. */
    private static final List<String> FILES = List.of(
            "keysB42.ini", "layout.ini", "entityLayout.ini", "ModOptions.ini", "emote.ini",
            "saved_builds.txt", "saved_outfits.txt",
            "AutoAll_Cookbook.txt", "CHStatusHUD.ini", "CleanHotbarConfig.txt", "CleanUIConfig.txt",
            "CompanionDogs_settings.ini", "KnoxHudScale.ini", "LSConfig.ini", "LSNoteExclude.ini", "LSUIPrefs.ini",
            "MinidoracatBuilder/favorites.txt", "MinidoracatBuilder/hotbar.txt", "MinidoracatBuilder/window.txt",
            "Mini_health_conf.ini", "NVFramework_ClientOptions.ini", "NeatCraftingConfig.txt", "NeatUI/settings.ini",
            "NeatUIEquipment.ini", "RUNE_EXP_conf.ini", "ServerEconomyContrabandHUD.ini", "ShortcutConfig.txt",
            "SmarterStorage/MyPresets.ini", "TryBeforeYouWear.ini", "VorpallySauced_AffixPool.txt",
            "WorldEssentialsKnoxClassic.ini", "WorldEssentialsStreamerMode.ini", "spncharcustom_saved_outfits.txt");
    /** One file per server and character name. */
    private static final List<String> PER_CHARACTER = List.of(
            "OneLifeChat_", "OneLifePlayerStats_", "YIAChat_", "YIAUI_", "YIAWardrobe_");

    /** The number of files copied, and the folder holding the ones they replaced, or null. */
    record Result(int files, Path replaced) {}

    private PlayerSettings() {}

    static Path normal(Path home) {
        return home.resolve("Zomboid");
    }

    private static Map<String,byte[]> read(Path normal) throws IOException {
        var names = new ArrayList<>(FILES);
        Path lua = normal.resolve("Lua");
        if (Files.isDirectory(lua)) {
            try (var files = Files.list(lua)) {
                files.map(p -> p.getFileName().toString())
                        .filter(n -> PER_CHARACTER.stream().anyMatch(n::startsWith)).sorted().forEach(names::add);
            }
        }
        var found = new LinkedHashMap<String,byte[]>();
        byte[] options = content(normal.resolve("options.ini"));
        if (options != null && new String(options, StandardCharsets.ISO_8859_1).lines().anyMatch("version=8"::equals))
            found.put("options.ini", options);
        for (String name : names) {
            byte[] bytes = content(lua.resolve(name));
            if (bytes != null) found.put("Lua/" + name, bytes);
        }
        return found;
    }

    private static byte[] content(Path file) {
        if (!Files.isRegularFile(file, NOFOLLOW_LINKS)) return null;
        try (var input = Files.newInputStream(file, NOFOLLOW_LINKS)) {
            byte[] bytes = input.readNBytes(LIMIT);
            return bytes.length == 0 || bytes.length == LIMIT ? null : bytes;
        } catch (IOException unreadable) {
            return null; // One unreadable preference must not stop the others or the launch.
        }
    }

    /** True once for a player folder that was in use before this launcher could copy settings. */
    static boolean offer(Path normal, Path profile) throws IOException {
        return Files.isDirectory(profile.resolve("player"), NOFOLLOW_LINKS)
                && !Files.exists(profile.resolve(MARK), NOFOLLOW_LINKS) && !read(normal).isEmpty();
    }

    static void answered(Path profile) throws IOException {
        directory(profile);
        atomicWrite(profile.resolve(MARK), "Asked about normal game settings. Use Settings > Import settings to copy them again.\n"
                .getBytes(StandardCharsets.US_ASCII));
    }

    static Result copy(Path normal, Path profile) throws IOException {
        Path player = profile.resolve("player");
        var found = read(normal);
        Path replaced = null;
        int copied = 0;
        for (var entry : found.entrySet()) {
            Path target = player.resolve(entry.getKey());
            directory(target.getParent());
            require(!target.getParent().toRealPath().startsWith(normal.toRealPath()),
                    "The YIA player folder is linked to your normal Zomboid folder. Remove that link first.");
            if (Files.isRegularFile(target, NOFOLLOW_LINKS)) {
                if (Arrays.equals(Files.readAllBytes(target), entry.getValue())) continue;
                if (replaced == null) replaced = Files.createDirectory(profile.resolve("settings-before-" +
                        LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS"))));
                Path kept = replaced.resolve(entry.getKey());
                directory(kept.getParent());
                Files.copy(target, kept);
            }
            atomicWrite(target, entry.getValue());
            copied++;
        }
        answered(profile);
        return new Result(copied, replaced);
    }
}
