import java.nio.file.*;
import java.util.zip.ZipFile;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;

/** Prepare call-site substitutions in the private build. Keep both input JARs untouched. */
public final class Tune {
    static final String MANAGER = "zombie/Lua/LuaManager";

    static void tuneLookup(ClassNode owner) {
        int replaced = 0;
        for (var method : owner.methods) {
            if (!method.name.equals("RunLuaInternal") ||
                !method.desc.equals("(Ljava/lang/String;Z)Ljava/lang/Object;")) continue;
            for (var instruction : method.instructions.toArray()) {
                if (!(instruction instanceof MethodInsnNode call)
                        || call.getOpcode()!=INVOKEINTERFACE || !call.owner.equals("java/util/List")
                        || !call.name.equals("contains") || !call.desc.equals("(Ljava/lang/Object;)Z")) continue;
                if (!(call.getPrevious() instanceof VarInsnNode local) || local.getOpcode()!=ALOAD || local.var!=0
                        || !(local.getPrevious() instanceof FieldInsnNode field) || field.getOpcode()!=GETSTATIC
                        || !field.owner.equals(MANAGER) || !field.name.equals("loaded")
                        || !field.desc.equals("Ljava/util/List;")) throw new IllegalStateException("Lookup changed");
                method.instructions.set(call, new MethodInsnNode(INVOKESTATIC, "yia/LoadedLua", "contains",
                        "(Ljava/util/List;Ljava/lang/Object;)Z", false));
                replaced++;
            }
        }
        if (replaced != 1) throw new IllegalStateException("Expected one loaded module lookup");
    }

    static void tunePlainText(ClassNode owner) {
        int replaced=0;
        for (var method : owner.methods) {
            if (!method.name.equals("reportMissingArgumentsFromPastAbuse")
                    || !method.desc.equals("(Ljava/lang/String;Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/String;"))
                continue;
            for (var instruction : method.instructions.toArray()) {
                if (!(instruction instanceof MethodInsnNode call) || call.getOpcode()!=INVOKEVIRTUAL
                        || !call.owner.equals("java/lang/String") || !call.name.equals("formatted")
                        || !call.desc.equals("([Ljava/lang/Object;)Ljava/lang/String;")) continue;
                // Retain the game's own argument fixups and error recovery around the call.
                if (!(call.getPrevious() instanceof MethodInsnNode fixup)
                        || fixup.getOpcode()!=INVOKESTATIC || !fixup.owner.equals(owner.name)
                        || !fixup.name.equals("fixupArgs")) continue;
                method.instructions.set(call,new MethodInsnNode(INVOKESTATIC,"yia/PlainText","format",
                        "(Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/String;",false));
                replaced++;
            }
        }
        if (replaced!=1) throw new IllegalStateException("Expected one translation formatter");
    }

    static void prepare(String name) throws Exception {
        String file = name + ".class";
        if (Files.exists(Path.of("pzopt/overrides",file)) || Files.exists(Path.of("merged",file)))
            throw new IllegalStateException("Unexpected override "+name);
        try (var game = new ZipFile("projectzomboid.jar")) {
            ClassReader original = new ClassReader(game.getInputStream(game.getEntry(file)));
            ClassNode owner = new ClassNode();
            original.accept(owner, 0);
            switch(name) {
                case MANAGER -> tuneLookup(owner);
                case "zombie/core/Translator" -> tunePlainText(owner);
                default -> throw new IllegalArgumentException(name);
            }
            ClassWriter writer = new ClassWriter(original, 0);
            owner.accept(writer);
            Path output = Path.of("tuned",file);
            Files.createDirectories(output.getParent());
            Files.write(output,writer.toByteArray());
        }
    }
    public static void main(String[] args) throws Exception {
        for (String name : Bridge.TUNED) prepare(name);
    }
}
