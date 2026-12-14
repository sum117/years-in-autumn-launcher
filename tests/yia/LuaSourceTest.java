package yia;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

public final class LuaSourceTest {
    private static void verify(byte[] bytes) throws Exception {
        var temp=Files.createTempFile("reader-", ".txt");
        try {
            Files.write(temp,bytes);
            var text=LuaSource.readFile(temp.toString());
            var expected=new StringBuilder();
            try (var current=new BufferedReader(new InputStreamReader(new FileInputStream(temp.toFile()),StandardCharsets.UTF_8))) {
                char[] block=new char[16384];
                for(int n;(n=current.read(block))>0;) expected.append(block,0,n);
            }
            assert text.contentEquals(expected);
            var r=new LuaSource(text);
            var random=new Random(bytes.length);
            int i=0;
            char[] block=new char[258];
            while (i<text.length()) {
                if (random.nextBoolean()) {
                    int c=r.read();
                    assert c==text.charAt(i);
                    i++;
                } else {
                    int limit=random.nextInt(1,257);
                    int n=r.read(block,2,limit);
                    assert n==Math.min(limit,text.length()-i);
                    assert text.regionMatches(i,new String(block,2,n),0,n);
                    i+=n;
                }
            }
            assert r.read()==-1 && r.read()==-1 && r.read(block,0,0)==0 && r.read(block)==-1;
            r.close();
            try { r.read(); throw new AssertionError(); } catch(IOException expectedFailure) { }
        } finally { Files.delete(temp); }
    }

    public static void main(String[] args) throws Exception {
        char[] old;
        try(var a=new LuaSource.Input(new StringReader("a"));var b=new LuaSource.Input(new StringReader("b"))) {
            old=LuaSource.scratch(16384,a);
            old[1]='A';
            assert old!=LuaSource.scratch(16384,b);
            assert old!=LuaSource.scratch(16384,a);
            assert LuaSource.scratch(32,a).length==32;
        }
        try(var fresh=new LuaSource.Input(new StringReader("b"))) {
            assert old[1]==0;
            assert LuaSource.scratch(16384,new StringReader("x"))!=old;
            assert LuaSource.scratch(16384,fresh)==old;
        }
        verify(new byte[0]);
        verify("\uFEFFlocal t='Ł ß あ 高 🌱 🍁'\r\nreturn t\n".repeat(2048).getBytes(StandardCharsets.UTF_8));
        var random=new Random(2026);
        for(int n:new int[]{1,2,3,10,4096,8191,8192,8193,32770,131072}) {
            var bytes=new byte[n];
            random.nextBytes(bytes);
            verify(bytes);
        }
        System.out.println("Lua source decoding and reader parity passed");
    }
}
