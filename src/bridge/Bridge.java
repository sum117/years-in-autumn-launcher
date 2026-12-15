import java.io.File;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import java.lang.instrument.*;
import java.security.*;

public final class Bridge implements ClassFileTransformer {
    static final Set<String> TUNED=Set.of("zombie/Lua/LuaManager", "zombie/core/Translator");
    static final Set<String> JOIN=Boolean.getBoolean("yia.fastJoin")
            ? Set.of("zombie/core/Core", "zombie/core/skinnedmodel/advancedanimation/AdvancedAnimator",
                     "zombie/scripting/ScriptManager", "zombie/ZomboidFileSystem", "zombie/asset/FileTask_LoadImageData",
                     "zombie/gameStates/GameLoadingState", "pzopt/VisBlur", "pzopt/LuaPrecompiler",
                     "se/krka/kahlua/luaj/compiler/LuaCompiler") : Set.of();
    // The game replaces System.err during DebugLog.init. Its formatter loads
    // character classes. Logging through it inside transform would re-enter
    // the loader while IsoGameCharacter itself is being defined.
    private final java.io.PrintStream startupLog=System.err;
    private boolean linuxViewpoint;
    final Map<String,byte[]> expected=new HashMap<>(), merged=new HashMap<>();
    static final Set<String> observed=java.util.concurrent.ConcurrentHashMap.newKeySet();
    public static void premain(String arg, Instrumentation inst) throws Exception {
        Bridge b=new Bridge();
        boolean current="b42230".equals(arg);
        b.linuxViewpoint=current && !JOIN.isEmpty() && Boolean.getBoolean("yia.scanWorkshop")
                && "Linux".equals(System.getProperty("os.name"));
        b.standard(current ? 12 : 10);
        if (current || "tuned".equals(arg)) {
            b.tune();
        } else if (arg!=null) throw new IllegalArgumentException("Unknown bridge mode");
        for(var c:inst.getAllLoadedClasses()) if(b.expected.containsKey(c.getName().replace('.','/')))
            throw new IllegalStateException("Already loaded "+c);
        inst.addTransformer(b,true);
        System.err.println(current ? "[YIA] 42.23.0 bridge armed for 12 shared classes" : "[YIA] Standard merge armed for 10 classes");
    }
    private void standard(int expectedCount) throws Exception {
        Path root=Path.of("merged");
        try (var files=Files.walk(root); var zip=new ZipFile(".mdc-patches/MinidoracatClientPatches.jar")) {
            for(var p:files.filter(Files::isRegularFile).toList()){
                var file=root.relativize(p).toString().replace(File.separatorChar,'/');
                String name=file.substring(0,file.length()-6);
                expected.put(name,zip.getInputStream(zip.getEntry("mdc/m/client-fixes-standard/patched/"+file)).readAllBytes());
                merged.put(name,Files.readAllBytes(p));
                if(Files.exists(Path.of("pzopt/overrides",file))) throw new IllegalStateException("Duplicate "+file);
            }
        }
        if(merged.size()!=expectedCount || !"armed".equals(Class.forName("zombie.mdc.MdcAgent").getMethod("state").invoke(null)))
            throw new IllegalStateException("Missing Standard or wrong merge");
    }
    private void tune() throws Exception {
        try(var stock=new ZipFile("projectzomboid.jar");
            var patches=new ZipFile(".mdc-patches/MinidoracatClientPatches.jar")) {
            for (var name:java.util.stream.Stream.concat(TUNED.stream(), JOIN.stream()).toList()) {
                String file=name+".class";
                boolean optimized=name.equals("zombie/gameStates/GameLoadingState")
                        || name.equals("se/krka/kahlua/luaj/compiler/LuaCompiler");
                expected.put(name,name.equals("zombie/core/Core") ?
                        patches.getInputStream(patches.getEntry("mdc/m/core/patched/"+file)).readAllBytes()
                        : name.startsWith("pzopt/") ? Files.readAllBytes(Path.of(file))
                        : optimized ? Files.readAllBytes(Path.of("pzopt/overrides",file))
                        : stock.getInputStream(stock.getEntry(file)).readAllBytes());
                boolean extended=JOIN.contains(name) || (!JOIN.isEmpty() && name.equals("zombie/Lua/LuaManager"));
                merged.put(name,Files.readAllBytes(Path.of(extended ? "join" : "tuned",file)));
                if(Files.exists(Path.of("pzopt/overrides",file))!=optimized)
                    throw new IllegalStateException("Unexpected override "+name);
            }
        }
        System.err.println("[YIA] Script lookup and plain text fast paths armed");
    }
    public byte[] transform(ClassLoader loader,String name,Class<?> c,ProtectionDomain domain,byte[] bytes) {
        if (name==null || loader!=ClassLoader.getSystemClassLoader()) return null;
        if (linuxViewpoint && "viewpoint/Main".equals(name)) {
            byte[] audio=yia.ViewpointAudio.keepGameAudio(domain,bytes);
            if (audio!=null) startupLog.println("[YIA] Viewpoint 0.1.7.1 on Linux keeps Project Zomboid audio");
            return audio;
        }
        if (!expected.containsKey(name)) return null;
        if (!Arrays.equals(bytes,expected.get(name))) {
            startupLog.println("[YIA] Unexpected input, refusing partial merge: "+name);
            return new byte[1]; // force ClassFormatError, transformers silently swallow exceptions
        }
        if(observed.add(name)) startupLog.println("[YIA] "+
                (TUNED.contains(name)?"Tuned ":JOIN.contains(name)?"Join ":"Merged ")+name);
        return merged.get(name);
    }
}
