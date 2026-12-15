package yia;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

/** Used only as input to the optimizer's Workshop scanner. The local mod roots stay unchanged. */
public final class WorkshopSource {
    private WorkshopSource() {}

    public static File game(File staging) {
        if (!Boolean.getBoolean("yia.scanWorkshop")) return staging;
        // Both bootstrap programs use the exact game's bundled Java runtime.
        return installed(staging, Path.of(System.getProperty("java.home")));
    }

    public static File installed(File staging, Path runtime) {
        Path game=runtime.getParent();
        if (game==null || !game.isAbsolute() || !"jre64".equalsIgnoreCase(runtime.getFileName().toString()) ||
                !Files.isRegularFile(game.resolve("projectzomboid.jar"))) return staging;
        for (Path dir=game; dir!=null && dir.getFileName()!=null; dir=dir.getParent()) {
            if ("steamapps".equalsIgnoreCase(dir.getFileName().toString()) &&
                    Files.isDirectory(dir.resolve("workshop/content/108600"))) return game.toFile();
        }
        return staging;
    }
}
