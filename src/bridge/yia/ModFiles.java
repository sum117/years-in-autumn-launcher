package yia;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.BooleanSupplier;

public final class ModFiles {
    private ModFiles() {}

    /** Keep the normal scan on access failures and ambiguous filesystem results. */
    public static boolean missing(File folder) {
        return Files.notExists(folder.toPath(),LinkOption.NOFOLLOW_LINKS);
    }

    // The game appends LF after each BufferedReader.readLine result, including
    // the final line without a terminator. Preserve CR, LF and CRLF semantics
    // without allocating a String for every line in every item definition.
    private static final ThreadLocal<char[]> buffers=ThreadLocal.withInitial(()->new char[8192]);

    public static void lines(BufferedReader input,StringBuilder text) throws IOException {
        char[] block=buffers.get();
        boolean cr=false;
        for (int count; (count=input.read(block))!=-1; ) {
            int used=0;
            for (int i=0;i<count;i++) {
                char c=block[i];
                if (cr && c=='\n') {
                    cr=false;
                    continue;
                }
                cr=c=='\r';
                block[used++]=cr ? '\n' : c;
            }
            text.append(block,0,used);
        }
        int length=text.length();
        if (length!=0 && text.charAt(length-1)!='\n') text.append('\n');
    }

    public static void progress(int count,boolean done) {
        if (done || count%250==0) {
            System.out.println("[YIA] Definitions "+count+(done ? " done" : ""));
        }
    }

    public static void finished() {
        buffers.remove();
        ModCompile.definitionsDone();
    }

    /** Take a snapshot on the loader thread. Workers never access the live game map. */
    public static List<String> definitions(Map<?,?> active,Path media) {
        String base=media.toAbsolutePath().normalize().toString().replace('\\','/')+"/";
        var list=new ArrayList<String>();
        for (var entry:active.entrySet()) {
            if (!(entry.getKey() instanceof String key) || !(entry.getValue() instanceof String value) ||
                    !key.startsWith("media/scripts/") || !key.endsWith(".txt") || value.contains("tempNotWorking")) continue;
            String path=value.replace('\\','/');
            if (path.startsWith(base) || path.isBlank() || !path.toLowerCase(Locale.ROOT).endsWith(".txt")) continue;
            list.add(path);
        }
        list.sort(Comparator.naturalOrder());
        return list;
    }

    // One bounded sequential pass to warm the OS file cache on slower drives.
    // Nothing is returned to the game. Its reader and checksums always reopen
    // the current files, including after a mod update or a partial read here.
    static void readAhead(List<String> paths,BooleanSupplier active) {
        byte[] block=new byte[65536];
        long budget=64L<<20;
        for (int i=0; i<paths.size() && i<8192 && budget>0 && active.getAsBoolean(); i++) {
            try {
                Path path=Path.of(paths.get(i));
                if (!path.isAbsolute() || !Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)) continue;
                try (var in=Files.newInputStream(path,StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS)) {
                    budget-=in.readNBytes(block,0,(int)Math.min(budget,block.length));
                }
            } catch (IOException | RuntimeException ignored) {
                // Leave inaccessible files to the game's normal error handling.
            }
        }
    }
}
