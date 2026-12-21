import java.util.*;
import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;

/** Exercise the file-index generator on synthetic methods without game files. */
public final class FileIndexTest {
    private static final String FS = FastJoin.FILES;
    private static final String TYPE = "L"+FS+";";
    private static final String LIST = "(Ljava/lang/String;)V";

    private static void rejects(Runnable operation) {
        try {
            operation.run();
            throw new AssertionError("Accepted changed bytecode");
        } catch (IllegalStateException expected) {
            assert expected.getMessage().startsWith("Unrecognized loading code");
        }
    }

    private static ClassNode fileSystem() {
        var owner = new ClassNode();
        owner.name = FS;
        owner.fields.add(new FieldNode(ACC_STATIC|ACC_FINAL, "instance", TYPE, null, null));
        owner.methods.add(new MethodNode(ACC_PUBLIC|ACC_SYNCHRONIZED, "getString",
                "(Ljava/lang/String;)Ljava/lang/String;", null, null));
        return owner;
    }

    private static MethodNode caller(int slot) {
        var method = new MethodNode(ACC_PUBLIC, "reload", LIST, null, null);
        for (String op : List.of("Reset", "init", "loadMods", "loadModPackFiles")) {
            method.visitFieldInsn(GETSTATIC, FS, "instance", TYPE);
            if (op.equals("loadMods")) method.visitVarInsn(ALOAD, slot);
            method.visitMethodInsn(INVOKEVIRTUAL, FS, op, op.equals("loadMods") ? LIST : "()V", false);
        }
        method.visitInsn(RETURN);
        return method;
    }

    private static List<String> calls(MethodNode m) {
        List<String> names = new ArrayList<>();
        for (var item : m.instructions) {
            if (item instanceof MethodInsnNode op && op.owner.equals(FS)) names.add(op.name);
            else if (item instanceof LdcInsnNode text) names.add(text.cst.toString());
        }
        return names;
    }

    private static ClassNode translationTest(boolean details) {
        var owner = new ClassNode();
        var test = new MethodNode(ACC_PRIVATE, "isTranslationMod", "(Ljava/lang/String;)Z", null, null);
        test.visitVarInsn(ALOAD, 1);
        test.visitMethodInsn(INVOKESTATIC, "zombie/gameStates/ChooseGameInfo", details ? "getAvailableModDetails" : "other",
                "(Ljava/lang/String;)Ljava/lang/Object;", false);
        test.visitVarInsn(ASTORE, 2);
        for (int answer : List.of(ICONST_0, ICONST_1)) { test.visitInsn(answer); test.visitInsn(IRETURN); }
        owner.methods.add(test);
        return owner;
    }

    private static void translations() {
        var owner = translationTest(true);
        FastJoin.translationMods(owner);
        int asked = 0;
        for (var insn : owner.methods.get(0).instructions) {
            if (insn.getOpcode() != IRETURN) continue;
            assert insn.getPrevious() instanceof MethodInsnNode c && c.owner.equals("yia/TranslationMods") && c.name.equals("joins");
            assert insn.getPrevious().getPrevious() instanceof VarInsnNode v && v.var == 2;
            asked++;
        }
        assert asked == 2;
        rejects(() -> FastJoin.translationMods(translationTest(false)));
    }

    public static void main(String[] args) {
        translations();
        ClassNode owner = fileSystem();
        FastJoin.fileIndex(owner);
        MethodNode index = owner.methods.get(1);
        assert (index.access & ACC_SYNCHRONIZED) != 0 && (index.access & ACC_STATIC) == 0;
        assert index.desc.equals(LIST);
        assert calls(index).equals(List.of("Reset", "[YIA] Reset media", "init", "[YIA] Reset mods", "loadMods"));
        MethodNode use = caller(1);
        FastJoin.useFileIndex(use);
        assert calls(use).equals(List.of(index.name,"loadModPackFiles"));
        assert use.instructions.getFirst() instanceof FieldInsnNode f && f.name.equals("instance");
        assert use.instructions.get(1) instanceof VarInsnNode v && v.var==1;

        rejects(() -> FastJoin.useFileIndex(use));
        rejects(() -> FastJoin.useFileIndex(caller(2)));
        rejects(() -> FastJoin.fileIndex(owner));
        ClassNode unsynchronized = fileSystem();
        unsynchronized.methods.get(0).access = ACC_PUBLIC;
        rejects(() -> FastJoin.fileIndex(unsynchronized));
        ClassNode mutable = fileSystem();
        mutable.fields.get(0).access = ACC_STATIC;
        rejects(() -> FastJoin.fileIndex(mutable));
        System.out.println("File index lock, original reload order and changed input checks passed");
    }
}
