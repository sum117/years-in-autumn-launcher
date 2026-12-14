package yia;

import java.io.*;
import java.nio.file.*;
import java.util.*;

public final class DefinitionTest {
    private static void compare(String s) throws IOException {
        StringBuilder expected=new StringBuilder();
        try (var r=new BufferedReader(new StringReader(s))) {
            for (String line; (line=r.readLine())!=null; ) expected.append(line).append('\n');
        }
        var result=new StringBuilder();
        try (var r=new BufferedReader(new StringReader(s))) { ModFiles.lines(r,result); }
        assert result.toString().contentEquals(expected);
    }

    public static void main(String[] args) throws Exception {
        for (String line:List.of("","\r","\n","\r\n","\r\r\n","\n\r","A","A\nB","A\rB","\r\nA\r\nB\r\n",
                "\uFEFFcafé 🌲\r\n\t東\u0000西","\u0085\u2028\u2029"," ".repeat(8191)+"\r\nb",
                "abc".repeat(100000)+"\r")) compare(line);
        var rand=new Random(19);
        String alphabet="\r\n\u0000\u0085\t/abc 東京🚚";
        for (int i=0;i<400;i++) {
            StringBuilder text=new StringBuilder();
            for (int n=rand.nextInt(17000);n>0;n--) text.append(alphabet.charAt(rand.nextInt(alphabet.length())));
            compare(text.toString());
        }
        ModFiles.finished();
        Path dir=Files.createTempDirectory("yia-read-");
        Path file=dir.resolve("File.TXT");
        try {
            Files.writeString(file,"first");
            String path=file.toString();
            List<String> files=ModFiles.definitions(Map.of(
                    "media/scripts/ok.txt",path,
                    "media/scripts/base.txt",dir.resolve("media/base.txt").toString(),
                    "media/scripts/skip.txt",dir.resolve("tempNotWorking/skip.txt").toString(),
                    "media/scripts/image.txt",dir.resolve("image.png").toString(),
                    "media/lua/shared/a.txt",path),dir.resolve("media"));
            assert files.equals(List.of(path.replace('\\','/')));
            ModFiles.readAhead(files,()->true);
            assert Files.readString(file).equals("first");
            Files.writeString(file,"second");
            assert Files.readString(file).equals("second");
            ModFiles.readAhead(List.of(path,path),()->false);
            Files.delete(file);
            ModFiles.readAhead(files,()->true);
            assert !Files.exists(file);
        } finally {
            Files.deleteIfExists(file);
            Files.delete(dir);
        }
        System.out.println("Definition text parity and read-ahead tests passed");
    }
}
