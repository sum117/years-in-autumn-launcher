import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

/** The game redirects stderr before the server and character classes finish loading. */
public final class BridgeTest {
    public static void main(String[] args) {
        var original=System.err;
        var early=new ByteArrayOutputStream();
        var redirected=new ByteArrayOutputStream();
        String name="zombie/characters/IsoGameCharacter";
        byte[] input={1,2}, merged={3,4};
        var loader=ClassLoader.getSystemClassLoader();
        try (var startup=new PrintStream(early,true,StandardCharsets.UTF_8);
             var game=new PrintStream(redirected,true,StandardCharsets.UTF_8)) {
            System.setErr(startup);
            var bridge=new Bridge();
            bridge.expected.put(name,input);
            bridge.merged.put(name,merged);
            // The game's formatter loads IsoGameCharacter when printing a log line.
            // Neither a successful transform nor a mismatch may use it here.
            System.setErr(game);
            assert bridge.transform(null,name,null,null,input)==null;
            assert bridge.transform(loader,"other",null,null,input)==null;
            assert bridge.transform(loader,name,null,null,input.clone())==merged;
            assert bridge.transform(loader,name,null,null,input)==merged;
            assert bridge.transform(loader,name,null,null,new byte[]{5}).length==1;
            assert redirected.size()==0;
            var lines=early.toString(StandardCharsets.UTF_8).lines().toList();
            assert lines.size()==2;
            assert lines.get(0).equals("[YIA] Merged "+name);
            assert lines.get(1).contains("refusing partial merge");
        } finally {
            Bridge.observed.remove(name);
            System.setErr(original);
        }
        System.out.println("Bridge diagnostics stay on the startup stream");
    }
}
