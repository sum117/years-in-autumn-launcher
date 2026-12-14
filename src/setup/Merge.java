import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import java.io.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;

/** Offline, on a private staging tree. Never rewrite either upstream JAR. */
public class Merge {
    static ClassNode read(byte[] b) {
        ClassNode n = new ClassNode();
        new ClassReader(b).accept(n, 0);
        return n;
    }
    static void check(boolean ok, String why) {
        if (!ok) throw new IllegalStateException(why);
    }
    static MethodNode match(ClassNode n, MethodNode source) {
        return n.methods.stream().filter(m -> m.name.equals(source.name) && m.desc.equals(source.desc))
                .findFirst().orElseThrow(() -> new IllegalStateException(n.name+" missing "+source.name+source.desc));
    }
    static List<MethodInsnNode> hooks(MethodNode m) {
        List<MethodInsnNode> list = new ArrayList<>();
        for (var i : m.instructions)
            if (i instanceof MethodInsnNode call && (call.owner.startsWith("zombie/mdc/")
                    || call.owner.endsWith("/MinidoracatTextureLeakGuard"))) list.add(call);
        return list;
    }
    static void merge(ClassNode dst, MethodNode src) {
        var m = match(dst, src);
        var calls = hooks(src);
        var list = m.instructions;
        switch (m.name) {
            case "<init>" -> {
                for (var hook : calls) {
                    String field = switch (hook.name) {
                        case "wrapQueue" -> "floorBloodSplats";
                        case "wrapFade" -> "floorBloodSplatsFade";
                        default -> throw new IllegalStateException(hook.name);
                    };
                    for (var i : list.toArray())
                        if (i instanceof FieldInsnNode f && f.getOpcode()==PUTFIELD
                                && f.owner.equals(dst.name) && f.name.equals(field))
                            list.insertBefore(f, hook.clone(null));
                }
            }
            case "loadInMainThread" -> {
                for (var i : list.toArray())
                    if (i instanceof MethodInsnNode c && c.owner.equals("zombie/iso/objects/IsoLightSwitch")
                            && c.name.equals("chunkLoaded") && c.desc.equals(calls.get(0).desc)) {
                        list.insert(c, calls.get(0).clone(null));
                        list.insert(c, new VarInsnNode(ALOAD, 0));
                    }
            }
            case "dispose", "getData", "getMipMapCount", "freeMemory", "updateMain",
                 "receiveChunkNotReady", "receiveChunkPart", "receiveNotRequired" -> {
                check(calls.size()==1 && src.instructions.getFirst()!=null,m.name);
                var h = calls.get(0);
                var prefix = new InsnList();
                prefix.add(new VarInsnNode(ALOAD,0));
                if (Type.getArgumentTypes(h.desc).length==2)
                    prefix.add(new VarInsnNode(m.name.equals("receiveChunkNotReady") ? ILOAD : ALOAD,1));
                prefix.add(h.clone(null));
                list.insert(prefix);
            }
            case "updateMultiTrackBoneTransformsInternal", "addEquippedModelInstance",
                 "getRoom", "getIsoRoom", "CalculateBuildingsToCollapse", "createSteamAvatar" -> {
                var h = calls.get(0);
                var originalName = h.name.equals("createSteamAvatarFixed") ? "createSteamAvatar" : h.name;
                for (var i : list.toArray())
                    if (i instanceof MethodInsnNode c && c.name.equals(originalName)) {
                        String desc = c.getOpcode()==INVOKESTATIC ? c.desc : "(L"+c.owner+";"+c.desc.substring(1);
                        if (desc.equals(h.desc)) list.set(c, h.clone(null));
                    }
            }
            // Choose one implementation for the entire blood pass and the upload throttle.
            case "renderOneLevel_Blood", "waitFileTask" -> dst.methods.set(dst.methods.indexOf(m),src);
            default -> throw new IllegalStateException("Unclassified hook "+m.name);
        }
        var actual = hooks(match(dst,src));
        check(actual.size()==calls.size(), dst.name+"."+m.name+" expected "+calls.size()+" got "+actual.size());
        for (int i=0;i<calls.size();i++) {
            var a=actual.get(i); var b=calls.get(i);
            check(a.owner.equals(b.owner)&&a.name.equals(b.name)&&a.desc.equals(b.desc),m.name+" hook mismatch");
        }
        System.out.println(dst.name+"."+m.name+m.desc+" "+actual.size()+" hooks");
    }
    static byte[] write(ClassNode n) {
        var out = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        n.accept(out);
        return out.toByteArray();
    }
    public static void main(String[] args) throws Exception {
        Path overrides = Path.of("pzopt/overrides");
        Path result = Path.of("merged");
        int classes=0,methods=0;
        try (var mdc = new ZipFile(".mdc-patches/MinidoracatClientPatches.jar");
             var game = new ZipFile("projectzomboid.jar")) {
            for (var entry : Collections.list(mdc.entries())) {
                if (!entry.getName().contains("/patched/") || !entry.getName().endsWith(".class")
                        || !entry.getName().startsWith("mdc/m/client-fixes-standard/")) continue;
                var name = entry.getName().split("/patched/")[1];
                Path path = overrides.resolve(name);
                if (!Files.exists(path)) continue;
                var source = read(mdc.getInputStream(entry).readAllBytes());
                var target = read(Files.readAllBytes(path));
                int start=methods;
                for (var m : source.methods) if (!hooks(m).isEmpty()) { merge(target,m); methods++; }
                check(methods>start, "No hooks "+name);
                Files.createDirectories(result.resolve(name).getParent());
                Files.write(result.resolve(name), write(target));
                Files.delete(path);
                classes++;
            }
            check(classes==10 && methods==19, "Wrong overlap count "+classes+"/"+methods);
            // Horde Master forces alpha independently of the player's facing. Keep the game's
            // actual model allocation path. No deferred slots or transient first-sight sprites.
            String world="zombie/iso/IsoWorld.class";
            var stock=read(game.getInputStream(game.getEntry(world)).readAllBytes());
            var opt=read(Files.readAllBytes(overrides.resolve(world)));
            var cull=stock.methods.stream().filter(m->m.name.equals("sceneCullZombies")&&m.desc.equals("()V")).findFirst().orElseThrow();
            opt.methods.set(opt.methods.indexOf(match(opt,cull)),cull);
            Files.write(overrides.resolve(world),write(opt));
            // Keep original network serialization even when the renderer uses optimized IsoObject.
            String object="zombie/iso/IsoObject.class";
            var original=read(game.getInputStream(game.getEntry(object)).readAllBytes());
            var optimized=read(Files.readAllBytes(overrides.resolve(object)));
            int restored=0;
            for (var method:original.methods) {
                if (!method.name.startsWith("syncIsoObject") && !method.name.startsWith("syncFluidContainer")) continue;
                optimized.methods.set(optimized.methods.indexOf(match(optimized,method)),method);
                restored++;
            }
            check(restored==5, "IsoObject sync signatures");
            Files.write(overrides.resolve(object),write(optimized));
            try(var checksums=Files.newDirectoryStream(overrides.resolve("zombie/network"),"NetChecksum*.class")){
                for(var p:checksums) Files.delete(p);
            }
            System.out.println("Merged "+classes+" classes / "+methods+" methods. Restored sceneCullZombies.");
        }
    }
}
