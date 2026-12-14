package yia;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/** One parser and one immutable source per instance. Never shared or retained across files. */
public final class LuaSource extends Reader {
    private String text;
    private int offset;

    public LuaSource(String text) {
        this.text=Objects.requireNonNull(text);
    }

    @Override public int read() throws IOException {
        if (text==null) throw new IOException("Closed Lua source");
        return offset<text.length() ? text.charAt(offset++) : -1;
    }

    @Override public int read(char[] out,int start,int length) throws IOException {
        if (text==null) throw new IOException("Closed Lua source");
        Objects.checkFromIndexSize(start,length,out.length);
        if (length==0) return 0;
        int count=Math.min(length,text.length()-offset);
        if (count==0) return -1;
        text.getChars(offset,offset+count,out,start);
        offset+=count;
        return count;
    }

    @Override public void close() { text=null; }

    // The private file loader passes one reader directly to the compiler. Reuse
    // the large work array only for these readers. Each concurrent or nested read
    // gets a distinct buffer until it closes. No script text survives a release.
    private static final ThreadLocal<char[]> free=new ThreadLocal<>();

    public static final class Input extends BufferedReader {
        private char[] buffer;

        public Input(Reader reader) { super(reader,1024); }

        @Override public void close() throws IOException {
            try {
                super.close();
            } finally {
                if (buffer!=null) {
                    java.util.Arrays.fill(buffer,'\0');
                    free.set(buffer);
                    buffer=null;
                }
            }
        }
    }

    public static char[] scratch(int length,Reader reader) {
        if (length!=16384 || !(reader instanceof Input file) || file.buffer!=null) return new char[length];
        char[] buf=free.get();
        free.remove();
        file.buffer=buf==null ? new char[length] : buf;
        return file.buffer;
    }

    // The precompiler reads UTF-8 with replacement for malformed sequences. The
    // game still reopens the source, matches the content and runs its own checksums.
    public static String readFile(String path) throws IOException {
        try (var input=new FileInputStream(path)) {
            return new String(input.readAllBytes(),StandardCharsets.UTF_8);
        }
    }

    // Only ordinary shared/client loading passes have a player-facing count.
    public static void progress(String stage,boolean checksOnly,int count,boolean done) {
        if (done) free.remove();
        if (checksOnly || !("shared".equals(stage) || "client".equals(stage))) return;
        if (done || count%250==0) {
            System.out.println("[YIA] Lua "+stage+" "+count+(done ? " done" : ""));
        }
    }
}
