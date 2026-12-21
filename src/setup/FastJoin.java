import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.ZipFile;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

import static org.objectweb.asm.Opcodes.*;

/** Local additions remain separate from the reference classes. */
public final class FastJoin {
    static final String MANAGER = "zombie/scripting/ScriptManager";
    static final String IMAGES = "zombie/asset/FileTask_LoadImageData";
    static final String BLUR = "pzopt/VisBlur";
    static final String LOADING = "zombie/gameStates/GameLoadingState";
    static final String LUA = "zombie/Lua/LuaManager";
    static final String PRECOMPILE = "pzopt/LuaPrecompiler";
    static final String COMPILER = "se/krka/kahlua/luaj/compiler/LuaCompiler";
    static final String FILES = "zombie/ZomboidFileSystem";
    static final String CORE = "zombie/core/Core";
    static final String ANIMATOR = "zombie/core/skinnedmodel/advancedanimation/AdvancedAnimator";
    static final Map<String,String> INPUTS = Map.of(
            CORE, "6b7f79408af5b1317335399c703cc32eed340bf06da7d6106774610a705e0b0c",
            ANIMATOR, "59d3e9a1d52dd22ad7f8a51a318b11ed2d3aeccfee743826e7bd34ed4f286266",
            LUA, "96156d1bbc0e27e9efd833daf0d8d50ef8c663e7d0b025f6e605d657dc7ebe84",
            PRECOMPILE, "79caecd9062a5080ebff4e23d7b96053015cf1826bf7aaf7951c7fa9dc5e5beb",
            COMPILER, "af167b0a3940498c03d8e730015cdbae577bbe194d7b33d606a55c902d1f3ec0",
            BLUR, "58a8db943f789f268d643936ee1b4ad418f0de357e710b3ece3e7bc5818d33c7",
            LOADING, "30d95675878c94a56f3b8b616fb7ed32ac90b7a21798dde85e7a06f3476436f2",
            IMAGES, "26048a4569614440db20ce4175feb403c30224216c9a539b16fe5eb9f274c157",
            MANAGER, "8aee81a03fb7c09a9e9844ba9388a943aef9b313ea00017b8f2a33f16f4f0f99",
            FILES, "9f902cc912c7802a08f80614f5f8d3b74f249fc5f2c0204eb759f2e74dda175e");
    static final Map<String,String> INPUTS_23 = Map.of(
            CORE, "1c3d21ebe044f70aac0445070022835e92e8254e93b466151115ed1462e2dce2",
            ANIMATOR, "59d3e9a1d52dd22ad7f8a51a318b11ed2d3aeccfee743826e7bd34ed4f286266",
            LUA, "7fd88911f9a4151abc3543f97cc8cbb955d131f333d62d187b01ca1b91b37870",
            PRECOMPILE, "1124360a9c3c52a17dc30e23949d4e8c53251ad7e2b66a81b157e8b12adae972",
            COMPILER, "ce143e067e0c907520530f0d9b16ae51fb65d55ed606491b319d97d111c77823",
            BLUR, "58a8db943f789f268d643936ee1b4ad418f0de357e710b3ece3e7bc5818d33c7",
            LOADING, "ca0320271378d8ed5b36401c002979e79eb572018da669a5520031482b6146b6",
            IMAGES, "26048a4569614440db20ce4175feb403c30224216c9a539b16fe5eb9f274c157",
            MANAGER, "f27be7978b3a6756d7f11ecc2cefc09fbc08641113dfbd241702a3d2b1d0cffc",
            FILES, "d0fd5f975bc3b94d1721bcd7f485c3e0068d1cdb66baf68d6dd2d18af37ee39d");
    static final String MODULE = "zombie/scripting/objects/ScriptModule";
    static final String ITEM = "Lzombie/scripting/objects/Item;";

    static void require(boolean ok, String detail) {
        if (!ok) throw new IllegalStateException("Unrecognized loading code: " + detail);
    }

    static AbstractInsnNode next(AbstractInsnNode n) {
        do { n = n.getNext(); } while (n != null && n.getOpcode() < 0);
        return n;
    }

    static void itemLookup(ClassNode owner) {
        MethodNode lookup = owner.methods.stream().filter(m ->
                m.name.equals("FindItem") && m.desc.equals("(Ljava/lang/String;Z)" + ITEM)).findFirst().orElseThrow();
        var calls = new ArrayList<MethodInsnNode>();
        for (var insn : lookup.instructions) {
            if (insn instanceof MethodInsnNode c && c.owner.equals(MODULE) && c.name.equals("getItem")
                    && c.desc.equals("(Ljava/lang/String;)" + ITEM)) calls.add(c);
        }
        require(calls.size() == 2, "call count");
        // Both pinned builds iterate the module list after a miss but repeatedly asks the same
        // module in slot 3, including the same imports. Never substitute the loop's
        // module in slot 6. That would change answers for unqualified names.
        for (var c : calls) {
            var unpack = c.getPrevious();
            require(unpack instanceof MethodInsnNode u && u.owner.equals(MANAGER) && u.name.equals("getItemName")
                    && unpack.getPrevious() instanceof VarInsnNode name && name.getOpcode() == ALOAD && name.var == 1
                    && name.getPrevious() instanceof VarInsnNode module && module.getOpcode() == ALOAD && module.var == 3,
                    "repeated query");
        }
        var save = next(calls.get(0));
        require(save instanceof VarInsnNode result && save.getOpcode() == ASTORE && result.var == 4
                && next(save) instanceof VarInsnNode get && get.getOpcode() == ALOAD && get.var == 4
                && next(get).getOpcode() == IFNONNULL, "first result");
        var done = (JumpInsnNode)next(next(save));
        AbstractInsnNode end = next(done.label);
        require(end instanceof VarInsnNode value && end.getOpcode() == ALOAD && value.var == 4 &&
                next(end).getOpcode() == ARETURN, "return path");

        // One call at a time on the game's loader. No item or miss is cached across
        // calls, script resets, file edits, or connections. Keep ordinary gameplay intact.
        var branch = new InsnList();
        branch.add(new MethodInsnNode(INVOKESTATIC, "java/lang/Thread", "currentThread", "()Ljava/lang/Thread;", false));
        branch.add(new MethodInsnNode(INVOKEVIRTUAL, "java/lang/Thread", "getName", "()Ljava/lang/String;", false));
        branch.add(new LdcInsnNode("GameLoadingThread"));
        branch.add(new MethodInsnNode(INVOKEVIRTUAL, "java/lang/String", "equals", "(Ljava/lang/Object;)Z", false));
        branch.add(new JumpInsnNode(IFNE, done.label));
        lookup.instructions.insert(done, branch);
    }

    // isTranslationMod keeps the mod's details in slot 2 up to every return. Ask there about what the mod requires.
    static void translationMods(ClassNode owner) {
        MethodNode test = owner.methods.stream().filter(m -> m.name.equals("isTranslationMod")
                && m.desc.equals("(Ljava/lang/String;)Z")).findFirst().orElseThrow();
        var returns = new ArrayList<AbstractInsnNode>();
        boolean details = false;
        for (var insn : test.instructions) {
            if (insn.getOpcode() == IRETURN) returns.add(insn);
            if (insn instanceof MethodInsnNode c && c.name.equals("getAvailableModDetails"))
                details = next(insn) instanceof VarInsnNode v && v.getOpcode() == ASTORE && v.var == 2;
        }
        require(!returns.isEmpty() && details, "translation mod test");
        for (var result : returns) {
            var ask = new InsnList();
            ask.add(new VarInsnNode(ALOAD, 2));
            ask.add(new MethodInsnNode(INVOKESTATIC, "yia/TranslationMods", "joins", "(ZLjava/lang/Object;)Z", false));
            test.instructions.insertBefore(result, ask);
        }
        test.maxStack = Math.max(test.maxStack, 2);
    }

    private static final String RELOAD = "yia$reloadFiles";
    private static final String MOD_LIST = "(Ljava/lang/String;)V";

    // File workers use synchronized getString while looking up the canonical
    // spelling of an animation. Reset clears the map before init and loadMods
    // repopulate it. Keep those three operations on getString's own monitor.
    // The JVM releases it on every exit, including an exception in a mod.
    static void fileIndex(ClassNode owner) {
        require(owner.fields.stream().anyMatch(f -> f.name.equals("instance") &&
                f.desc.equals("L"+FILES+";") && (f.access & (ACC_STATIC | ACC_FINAL)) == (ACC_STATIC | ACC_FINAL)),
                "single file system");
        require(owner.methods.stream().anyMatch(m -> m.name.equals("getString") &&
                m.desc.equals("(Ljava/lang/String;)Ljava/lang/String;") &&
                (m.access & (ACC_STATIC | ACC_SYNCHRONIZED)) == ACC_SYNCHRONIZED), "asset reader lock");
        require(owner.methods.stream().noneMatch(m -> m.name.equals(RELOAD)), "unexpected index method");
        var reload = new MethodNode(ACC_PUBLIC | ACC_SYNTHETIC | ACC_SYNCHRONIZED,
                RELOAD, MOD_LIST, null, null);
        reload.visitVarInsn(ALOAD, 0);
        reload.visitMethodInsn(INVOKEVIRTUAL, FILES, "Reset", "()V", false);
        reload.instructions.add(resetMarker("media"));
        reload.visitVarInsn(ALOAD, 0);
        reload.visitMethodInsn(INVOKEVIRTUAL, FILES, "init", "()V", false);
        reload.instructions.add(resetMarker("mods"));
        reload.visitVarInsn(ALOAD, 0);
        reload.visitVarInsn(ALOAD, 1);
        reload.visitMethodInsn(INVOKEVIRTUAL, FILES, "loadMods", MOD_LIST, false);
        reload.visitInsn(RETURN);
        reload.visitMaxs(2, 2);
        owner.methods.add(reload);
    }

    static boolean singleton(AbstractInsnNode n) {
        return n instanceof FieldInsnNode field && field.getOpcode() == GETSTATIC &&
                field.owner.equals(FILES) && field.name.equals("instance") && field.desc.equals("L"+FILES+";");
    }

    static void useFileIndex(MethodNode m) {
        int count = 0;
        for (var first : m.instructions.toArray()) {
            if (!singleton(first) || !(next(first) instanceof MethodInsnNode reset) ||
                    !reset.owner.equals(FILES) || !reset.name.equals("Reset")) continue;
            require(reset.getOpcode() == INVOKEVIRTUAL && reset.desc.equals("()V"), "file reset");
            var second = next(reset);
            var init = next(second);
            var third = next(init);
            var modList = next(third);
            var load = next(modList);
            require(singleton(second) && init instanceof MethodInsnNode method &&
                    method.getOpcode() == INVOKEVIRTUAL && method.owner.equals(FILES) &&
                    method.name.equals("init") && method.desc.equals("()V"), "base media index");
            require(singleton(third) && modList instanceof VarInsnNode arg &&
                    arg.getOpcode() == ALOAD && arg.var == 1 && load instanceof MethodInsnNode loadCall &&
                    loadCall.getOpcode() == INVOKEVIRTUAL && loadCall.owner.equals(FILES) &&
                    loadCall.name.equals("loadMods") && loadCall.desc.equals(MOD_LIST), "mod media index");
            for (var n : List.of(reset, second, init, third)) m.instructions.remove(n);
            ((MethodInsnNode)load).name = RELOAD;
            count++;
        }
        require(count == 1, "file index rebuild count");
    }

    private static InsnList resetMarker(String phase) {
        var mark=new InsnList();
        mark.add(new FieldInsnNode(GETSTATIC,"java/lang/System","out","Ljava/io/PrintStream;"));
        mark.add(new LdcInsnNode("[YIA] Reset "+phase));
        mark.add(new MethodInsnNode(INVOKEVIRTUAL,"java/io/PrintStream","println","(Ljava/lang/String;)V",false));
        return mark;
    }

    // The game's single Reloading Lua badge spans all of these steps. Print
    // fixed markers only, without arguments, paths, player data or mod names.
    static void resetProgress(ClassNode owner, boolean current) {
        var phases=new LinkedHashMap<String,String>();
        if (!current) {
            phases.put(FILES+".init","media");
            phases.put(FILES+".loadMods","mods");
        }
        phases.put(FILES+".loadModPackFiles","packs");
        phases.put("zombie/core/Translator.loadFiles","languages");
        phases.put(MANAGER+".Load","definitions");
        phases.put("zombie/core/skinnedmodel/ModelManager.loadModAnimations","animations");
        phases.put("zombie/core/skinnedmodel/population/OutfitManager.init","outfits");
        phases.put(ANIMATOR+".load","actions");
        phases.put(LUA+".LoadDirBase","lua");
        phases.put("zombie/ZomboidGlobals.Load","events");
        var m=owner.methods.stream().filter(f->f.name.equals("ResetLua") &&
                f.desc.equals("(Ljava/lang/String;Ljava/lang/String;)V")).findFirst().orElseThrow();
        if (current) useFileIndex(m);
        var seen=new ArrayList<String>();
        for (var n:m.instructions.toArray()) {
            if (!(n instanceof MethodInsnNode c)) continue;
            String phase=phases.get(c.owner+"."+c.name);
            if (phase==null) continue;
            m.instructions.insertBefore(n,resetMarker(phase));
            seen.add(phase);
        }
        require(seen.equals(new ArrayList<>(phases.values())),"reload progress order");
        m.maxStack+=2;
    }

    // Only the two optional roots in the mod scanner. Keep its normal visitor
    // and diagnostics for existing roots, unreadable paths and failed children.
    static void modAnimations(ClassNode owner) {
        var m=owner.methods.stream().filter(f->f.name.equals("loadModMedia") &&
                f.desc.equals("(Ljava/lang/String;)Ljava/util/List;")).findFirst().orElseThrow();
        int checks=0;
        for (var n:m.instructions.toArray()) {
            if (!(n instanceof MethodInsnNode c) || !c.owner.equals(ANIMATOR) || !c.name.equals("searchFolders")) continue;
            AbstractInsnNode file=previous(previous(n)), uri=previous(file), list=previous(uri), pop=next(next(n));
            int slot=5+checks;
            require(previous(n) instanceof MethodInsnNode t && t.name.equals("toPath") &&
                    file instanceof VarInsnNode f && f.getOpcode()==ALOAD && f.var==slot &&
                    uri instanceof VarInsnNode u && u.getOpcode()==ALOAD && u.var==3 &&
                    list instanceof VarInsnNode l && l.getOpcode()==ALOAD && l.var==1 &&
                    next(n) instanceof MethodInsnNode a && a.name.equals("addAll") && pop.getOpcode()==POP,
                    "optional animation paths");
            var skip=new LabelNode();
            var guard=new InsnList();
            guard.add(new VarInsnNode(ALOAD,slot));
            guard.add(new MethodInsnNode(INVOKESTATIC,"yia/ModFiles","missing","(Ljava/io/File;)Z",false));
            guard.add(new JumpInsnNode(IFNE,skip));
            m.instructions.insertBefore(list,guard);
            m.instructions.insert(pop,skip);
            String path="java/io/File";
            m.instructions.insert(skip,new FrameNode(F_NEW,7,new Object[]{"java/lang/String","java/util/List",
                    path,"java/net/URI",path,path,path},0,null));
            checks++;
        }
        require(checks==2,"animation directory guards");
    }

    static InsnList definitionCount(boolean done) {
        var add=new InsnList();
        add.add(new VarInsnNode(ALOAD,5));
        add.add(new MethodInsnNode(INVOKEINTERFACE,"java/util/Set","size","()I",true));
        add.add(new InsnNode(done ? ICONST_1 : ICONST_0));
        add.add(new MethodInsnNode(INVOKESTATIC,"yia/ModFiles","progress","(IZ)V",false));
        return add;
    }

    // Keep the original stream, filenames, error handling, parser, checksum
    // calls and execution order. Only replace the loop that builds the text.
    static void definitions(ClassNode owner, boolean current) {
        // In 42.23.0 LoadFile lost its last boolean. The reader and each line
        // moved back by one slot. The game still appends LF to every line.
        String desc = current ? "(Lzombie/scripting/ScriptLoadMode;Ljava/lang/String;)V"
                : "(Lzombie/scripting/ScriptLoadMode;Ljava/lang/String;Z)V";
        int reader = current ? 4 : 5;
        int loops=0,steps=0,finished=0;
        for (var m:owner.methods) {
            if (m.name.equals("Load") && m.desc.equals("()V")) {
                for (var i:m.instructions.toArray()) {
                    if (!(i instanceof MethodInsnNode c)) continue;
                    if (c.owner.equals(MANAGER) && c.name.equals("LoadFile")) {
                        m.instructions.insert(c,definitionCount(false));
                        steps++;
                    }
                    if (c.owner.equals("zombie/network/NetChecksum$Checksummer") && c.name.equals("addFile")) {
                        var exit=next(next(c));
                        require(next(c).getOpcode()==GOTO && exit instanceof FieldInsnNode field &&
                                field.owner.equals("zombie/network/GameClient") && field.name.equals("client"),
                                "item script loop exit");
                        m.instructions.insertBefore(exit,definitionCount(true));
                        steps++;
                    }
                    if (c.owner.equals(MANAGER) && c.name.equals("loadScripts")) {
                        m.instructions.insertBefore(c,new MethodInsnNode(INVOKESTATIC,"yia/ModFiles","finished","()V",false));
                        finished++;
                    }
                }
            }
            if (!m.name.equals("LoadFile") ||
                    !m.desc.equals(desc)) continue;
            for (var i:m.instructions.toArray()) {
                if (!(i instanceof MethodInsnNode c) || !c.owner.equals("java/io/BufferedReader") ||
                        !c.name.equals("readLine")) continue;
                var start=previous(i);
                var branch=next(next(next(i)));
                require(start instanceof VarInsnNode r && r.getOpcode()==ALOAD && r.var==reader &&
                        next(i).getOpcode()==DUP && next(next(i)) instanceof VarInsnNode save &&
                        save.getOpcode()==ASTORE && save.var==reader+1 && branch.getOpcode()==IFNULL, "item line reader");
                var end=((JumpInsnNode)branch).label;
                require(previous(end) instanceof JumpInsnNode back && back.getOpcode()==GOTO &&
                        next(back.label)==start,"item line loop");
                var copy=new InsnList();
                copy.add(new VarInsnNode(ALOAD,0));
                copy.add(new FieldInsnNode(GETFIELD,MANAGER,"buf","Ljava/lang/StringBuilder;"));
                copy.add(new MethodInsnNode(INVOKESTATIC,"yia/ModFiles","lines",
                        "(Ljava/io/BufferedReader;Ljava/lang/StringBuilder;)V",false));
                m.instructions.insertBefore(i,copy);
                for (var n=i;n!=end;) {
                    var after=n.getNext();
                    if (n.getOpcode()>=0) m.instructions.remove(n);
                    n=after;
                }
                m.localVariables.removeIf(v->v.name.equals("inputLine") && v.index==reader+1);
                loops++;
            }
        }
        require(loops==1 && steps==2 && finished==1,"item definition reader");
    }

    static void modFiles(ClassNode owner) {
        MethodNode load = owner.methods.stream().filter(m -> m.name.equals("loadModPackFiles")
                && m.desc.equals("()V")).findFirst().orElseThrow();
        int edits = 0;
        for (var n : load.instructions.toArray()) {
            if (n.getOpcode() != RETURN) continue;
            var start = new InsnList();
            start.add(new VarInsnNode(ALOAD, 0));
            start.add(new FieldInsnNode(GETFIELD, FILES, "activeFileMap", "Ljava/util/Map;"));
            start.add(new MethodInsnNode(INVOKESTATIC, "yia/ModCompile", "prepare", "(Ljava/util/Map;)V", false));
            load.instructions.insertBefore(n, start);
            edits++;
        }
        require(edits == 1, "mod pack initialization");
    }

    // Leave scheduling, the texture queue, GPU upload, exception handling and stream
    // ownership with the game. Only replace the construction of an uncompressed image.
    static void images(ClassNode owner) {
        var call=owner.methods.stream().filter(m -> m.name.equals("call") && m.desc.equals("()Ljava/lang/Object;"))
                .findFirst().orElseThrow();
        String image="zombie/core/textures/ImageData";
        int edits=0;
        for (var n : call.instructions.toArray()) {
            if (!(n instanceof TypeInsnNode t) || n.getOpcode()!=NEW || !t.desc.equals(image)) continue;
            var duplicate=next(n);
            var stream=next(duplicate);
            var self=next(stream);
            var mask=next(self);
            var init=next(mask);
            require(duplicate.getOpcode()==DUP &&
                    stream instanceof VarInsnNode s && s.getOpcode()==ALOAD && s.var==2 &&
                    self instanceof VarInsnNode a && a.getOpcode()==ALOAD && a.var==0 &&
                    mask instanceof FieldInsnNode m && m.getOpcode()==GETFIELD && m.owner.equals(IMAGES)
                    && m.name.equals("mask") && m.desc.equals("Z") &&
                    init instanceof MethodInsnNode c && c.getOpcode()==INVOKESPECIAL && c.owner.equals(image)
                    && c.name.equals("<init>") && c.desc.equals("(Ljava/io/InputStream;Z)V"), "image stream");
            call.instructions.remove(n);
            call.instructions.remove(duplicate);
            call.instructions.insertBefore(init,new MethodInsnNode(INVOKESTATIC,"yia/Pixels","load",
                    "(Ljava/io/BufferedInputStream;Z)Ljava/lang/Object;",false));
            call.instructions.set(init,new TypeInsnNode(CHECKCAST,image));
            edits++;
        }
        require(edits==1,"image loader");
    }

    static AbstractInsnNode previous(AbstractInsnNode n) {
        do { n=n.getPrevious(); } while (n != null && n.getOpcode()<0);
        return n;
    }

    static void resize(ClassNode owner) {
        // Reattaching a larger color texture leaves the original depth renderbuffer behind.
        // Discard the pair together, then let the same allocation path build the new pair.
        var m=owner.methods.stream().filter(f -> f.name.equals("reduce")).findFirst().orElseThrow();
        String fbo="zombie/core/textures/TextureFBO";
        int edits=0;
        for (var n:m.instructions.toArray()) {
            if (!(n instanceof MethodInsnNode call) || !call.name.equals("destroy") ||
                    !call.owner.equals("zombie/core/textures/Texture")) continue;
            var read=previous(n);
            var branch=previous(read);
            var guard=previous(branch);
            for (var field:List.of(guard,read)) {
                require(field instanceof FieldInsnNode get && field.getOpcode()==GETSTATIC &&
                        get.owner.equals(BLUR) && get.name.equals("reduceTex"),"blur texture lifetime");
            }
            require(branch.getOpcode()==IFNULL && next(n).getOpcode()==NEW,"resize guard");
            for (var field:List.of(guard,read))
                m.instructions.set(field,new FieldInsnNode(GETSTATIC,BLUR,"reduceFbo","L"+fbo+";"));
            call.owner=fbo;
            var clear=new InsnList();
            clear.add(new InsnNode(ACONST_NULL));
            clear.add(new FieldInsnNode(PUTSTATIC,BLUR,"reduceFbo","L"+fbo+";"));
            m.instructions.insert(call,clear);
            edits++;
        }
        require(edits==1,"visibility blur");
    }

    static void artwork(ClassNode owner) {
        var render=owner.methods.stream().filter(m->m.name.equals("render") && m.desc.equals("()V"))
                .findFirst().orElseThrow();
        int count=0;
        for (var n:render.instructions.toArray()) {
            if (!(n instanceof MethodInsnNode call) || !call.owner.equals("zombie/core/SpriteRenderer")
                    || !call.name.equals("renderi") || !(next(n) instanceof VarInsnNode self)
                    || self.getOpcode()!=ALOAD || self.var!=0 ||
                    !(next(self) instanceof FieldInsnNode f) || !f.owner.equals(LOADING) || !f.name.equals("stage")) continue;
            var add=new InsnList();
            for (var method:List.of("getScreenWidth","getScreenHeight")) {
                add.add(new MethodInsnNode(INVOKESTATIC,"zombie/core/Core","getInstance","()Lzombie/core/Core;",false));
                add.add(new MethodInsnNode(INVOKEVIRTUAL,"zombie/core/Core",method,"()I",false));
            }
            add.add(new MethodInsnNode(INVOKESTATIC,"yia/LoadingArt","draw","(II)V",false));
            render.instructions.insert(n,add);
            count++;
        }
        require(count==1,"loading background");
    }

    static void parserInput(ClassNode owner) {
        // Only change private, single-use parser readers. Keep Lua's public APIs,
        // content key, compiler, closure construction and fallback paths intact.
        boolean worker=owner.name.equals(PRECOMPILE);
        int edits=0,reads=0,limits=0,buffers=0;
        for (var m:owner.methods) {
            boolean parse=worker ? m.name.startsWith("lambda$compileOne$") :
                    m.name.equals("loadis") && m.desc.startsWith("(Ljava/io/Reader;Ljava/lang/String;Lse/");
            if (!parse && !(worker && (m.name.equals("compileOne") || m.name.equals("start")))) continue;
            for (var n:m.instructions.toArray()) {
                if (worker && m.name.equals("start") && n instanceof MethodInsnNode limit &&
                        limit.owner.equals("java/lang/Math") && limit.name.equals("max") && limit.desc.equals("(II)I")) {
                    // Leave CPU time for the main loader, Steam, and the asset workers.
                    var cap=new InsnList();
                    cap.add(new InsnNode(ICONST_4));
                    cap.add(new MethodInsnNode(INVOKESTATIC,"java/lang/Math","min","(II)I",false));
                    m.instructions.insert(n,cap);
                    limits++;
                }
                if (!worker && n instanceof IntInsnNode capacity && capacity.getOpcode()==SIPUSH && capacity.operand==16384) {
                    var target=next(n);
                    if (target instanceof MethodInsnNode init && init.owner.equals("java/lang/StringBuilder")
                            && init.name.equals("<init>") && init.desc.equals("(I)V")) {
                        capacity.operand=4096;
                        buffers++;
                    } else if (target instanceof IntInsnNode array && array.getOpcode()==NEWARRAY && array.operand==T_CHAR) {
                        m.instructions.insertBefore(array,new VarInsnNode(ALOAD,0));
                        m.instructions.set(array,new MethodInsnNode(INVOKESTATIC,"yia/LuaSource","scratch",
                                "(ILjava/io/Reader;)[C",false));
                        buffers++;
                    }
                }
                if (parse && n instanceof TypeInsnNode t && t.getOpcode()==NEW && t.desc.equals("java/io/StringReader")) {
                    t.desc="yia/LuaSource";
                    edits++;
                }
                if (!(n instanceof MethodInsnNode c)) continue;
                if (parse && c.owner.equals("java/io/StringReader")) {
                    require((c.name.equals("<init>") && c.desc.equals("(Ljava/lang/String;)V")) ||
                            (c.name.equals("read") && c.desc.equals("()I")), "reader calls");
                    c.owner="yia/LuaSource";
                    edits++;
                } else if (worker && c.owner.equals(PRECOMPILE) && c.name.equals("readAll")) {
                    require(c.desc.equals("(Ljava/lang/String;)Ljava/lang/String;"),"source read");
                    c.owner="yia/LuaSource";
                    c.name="readFile";
                    reads++;
                }
            }
        }
        require(limits==(worker?1:0) && buffers==(worker?0:2),"Lua parser buffers and workers");
        require(edits==(worker?3:2) && reads==(worker?1:0),"compiler input");
    }

    static InsnList report(boolean done) {
        var add=new InsnList();
        add.add(new VarInsnNode(ALOAD,0));
        add.add(new VarInsnNode(ILOAD,1));
        add.add(new VarInsnNode(ALOAD,5));
        add.add(new MethodInsnNode(INVOKEVIRTUAL,"java/util/HashSet","size","()I",false));
        add.add(new InsnNode(done ? ICONST_1 : ICONST_0));
        add.add(new MethodInsnNode(INVOKESTATIC,"yia/LuaSource","progress","(Ljava/lang/String;ZIZ)V",false));
        return add;
    }

    // Client-only mods can run after the directory scan. Follow the game's
    // successful return branch after LuaManager.loaded.add(path), including
    // scripts with no return value. Keep the original write and both checks.
    static void loadedScript(ClassNode owner) {
        int sites=0;
        for (var m:owner.methods) {
            if (!m.name.equals("RunLuaInternal") || !m.desc.equals("(Ljava/lang/String;Z)Ljava/lang/Object;")) continue;
            for (var n:m.instructions.toArray()) {
                if (n.getOpcode()!=IFEQ || !(previous(n) instanceof MethodInsnNode success)
                        || !success.owner.equals("se/krka/kahlua/integration/LuaReturn")
                        || !success.name.equals("isSuccess") || !success.desc.equals("()Z")
                        || !(previous(success) instanceof VarInsnNode result) || result.getOpcode()!=ALOAD
                        || previous(result).getOpcode()!=POP) continue;
                require(previous(previous(result)) instanceof MethodInsnNode add && add.getOpcode()==INVOKEINTERFACE
                        && add.owner.equals("java/util/List") && add.name.equals("add")
                        && add.desc.equals("(Ljava/lang/Object;)Z")
                        && previous(add) instanceof VarInsnNode path && path.getOpcode()==ALOAD && path.var==2
                        && previous(path) instanceof FieldInsnNode list && list.getOpcode()==GETSTATIC
                        && list.owner.equals(LUA) && list.name.equals("loaded") && list.desc.equals("Ljava/util/List;"),
                        "completed Lua script");
                var hook=new InsnList();
                hook.add(new VarInsnNode(ALOAD,2));
                hook.add(new MethodInsnNode(INVOKESTATIC,"yia/ViewpointEvents","loaded","(Ljava/lang/String;)V",false));
                hook.add(new VarInsnNode(ALOAD,0)); // resolved path, including any mod override
                hook.add(new MethodInsnNode(INVOKESTATIC,"yia/JoinServer","loaded","(Ljava/lang/String;)V",false));
                m.instructions.insert(n,hook);
                sites++;
            }
        }
        require(sites==1,"Lua completion site");
    }

    static void luaLoading(ClassNode owner) {
        int steps=0,parents=0,readers=0;
        for (var m:owner.methods) {
            if (m.name.equals("RunLuaInternal") && m.desc.equals("(Ljava/lang/String;Z)Ljava/lang/Object;")) {
                for (var n:m.instructions) {
                    if (n instanceof TypeInsnNode t && t.getOpcode()==NEW && t.desc.equals("java/io/BufferedReader")) {
                        t.desc="yia/LuaSource$Input";
                        readers++;
                    } else if (n instanceof MethodInsnNode c && c.owner.equals("java/io/BufferedReader")
                            && c.name.equals("<init>") && c.desc.equals("(Ljava/io/Reader;)V")) {
                        c.owner="yia/LuaSource$Input";
                        readers++;
                    }
                }
            }
            if (m.name.equals("LoadDirBase") && m.desc.equals("(Ljava/lang/String;Z)V")) {
                require((m.access&ACC_STATIC)!=0,"Lua folder loader");
                for (var n:m.instructions.toArray()) {
                    if (n instanceof VarInsnNode v && v.getOpcode()==ASTORE && v.var==5) {
                        require(previous(n) instanceof MethodInsnNode ctor && ctor.owner.equals("java/util/HashSet")
                                && ctor.name.equals("<init>"),"Lua uniqueness set");
                        m.instructions.insert(n,report(false));
                        steps++;
                    }
                    if (n instanceof MethodInsnNode c && c.owner.endsWith("/CoopMaster") && c.name.equals("update")) {
                        m.instructions.insert(n,report(false));
                        steps++;
                    }
                    if (n.getOpcode()==RETURN) {
                        m.instructions.insertBefore(n,report(true));
                        steps++;
                    }
                }
                m.maxStack=Math.max(4,m.maxStack);
            }
            if (m.name.equals("searchFolders") && m.desc.equals("(Ljava/net/URI;Ljava/io/File;)V")) {
                // Resolve the parent once per nonempty directory. Children still use
                // the game's live listing, relative names, sorting and mod order.
                for (var n:m.instructions.toArray()) {
                    if (!(n instanceof MethodInsnNode c) || !c.owner.equals("java/io/File") ||
                            !c.name.equals("getCanonicalFile")) continue;
                    require(previous(c) instanceof VarInsnNode f && f.getOpcode()==ALOAD && f.var==1 &&
                            next(c) instanceof MethodInsnNode p && p.name.equals("getAbsolutePath"), "Lua directory");
                    var list=Arrays.stream(m.instructions.toArray()).filter(i->i instanceof MethodInsnNode l &&
                            l.owner.equals("java/io/File") && l.name.equals("list")).findFirst().orElseThrow();
                    var save=next(list);
                    require(save instanceof VarInsnNode v && v.getOpcode()==ASTORE && v.var==2, "Lua listing");
                    var resolve=new InsnList();
                    resolve.add(new VarInsnNode(ALOAD,2));
                    resolve.add(new InsnNode(ARRAYLENGTH));
                    var nonempty=new LabelNode();
                    resolve.add(new JumpInsnNode(IFNE,nonempty));
                    resolve.add(new InsnNode(RETURN));
                    resolve.add(nonempty);
                    resolve.add(new FrameNode(F_NEW,3,new Object[]{"java/net/URI","java/io/File","[Ljava/lang/String;"},0,null));
                    resolve.add(new VarInsnNode(ALOAD,1));
                    m.instructions.remove(c);
                    resolve.add(c);
                    resolve.add(new VarInsnNode(ASTORE,1));
                    m.instructions.insert(save,resolve);
                    parents++;
                }
            }
        }
        require(steps==3 && parents==1 && readers==2,"Lua load progress and parent directory");
    }

    // MiniDoraCat transforms Core before this bridge sees it. Layer the
    // progress markers on that pinned result, preserving every existing hook.
    static byte[] patchedCore(String file) throws Exception {
        try (var patches=new ZipFile(".mdc-patches/MinidoracatClientPatches.jar")) {
            return patches.getInputStream(patches.getEntry("mdc/m/core/patched/"+file)).readAllBytes();
        }
    }

    static void prepare(ZipFile game, String name, boolean current) throws Exception {
        String file = name + ".class";
        boolean override = name.equals(LOADING) || name.equals(COMPILER);
        boolean tuned = name.equals(LUA);
        byte[] bytes = name.equals(CORE) ? patchedCore(file) : name.startsWith("pzopt/") ? Files.readAllBytes(Path.of(file)) :
                tuned ? Files.readAllBytes(Path.of("tuned", file)) :
                override ? Files.readAllBytes(Path.of("pzopt/overrides", file)) :
                game.getInputStream(game.getEntry(file)).readAllBytes();
        require(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes))
                .equals((current ? INPUTS_23 : INPUTS).get(name)), "build for "+name);
        for (String dir : List.of("merged", "tuned", "pzopt/overrides")) {
            require(Files.exists(Path.of(dir, file)) == ((override && dir.equals("pzopt/overrides"))
                    || (tuned && dir.equals("tuned"))), "class overlap");
        }
        var input = new ClassReader(bytes);
        var owner = new ClassNode();
        input.accept(owner, tuned || name.equals(ANIMATOR) ? ClassReader.EXPAND_FRAMES : 0);
        switch (name) {
            case CORE -> resetProgress(owner,current);
            case ANIMATOR -> modAnimations(owner);
            case MANAGER -> {
                itemLookup(owner);
                definitions(owner,current);
            }
            case FILES -> {
                modFiles(owner);
                if (current) {
                    fileIndex(owner);
                    translationMods(owner);
                }
            }
            case PRECOMPILE, COMPILER -> parserInput(owner);
            case LUA -> {
                luaLoading(owner);
                if (current) loadedScript(owner);
            }
            case IMAGES -> images(owner);
            case LOADING -> artwork(owner);
            case BLUR -> resize(owner);
            default -> throw new IllegalStateException(name);
        }
        var writer = new ClassWriter(input, 0);
        owner.accept(writer);
        Path out = Path.of("join", file);
        Files.createDirectories(out.getParent());
        Files.write(out, writer.toByteArray(), StandardOpenOption.CREATE_NEW);
    }

    public static void main(String[] args) throws Exception {
        try (var game = new ZipFile("projectzomboid.jar")) {
            boolean current = Arrays.equals(args, new String[]{"42.23.0"});
            require(current || args.length==0, "build selection");
            require(INPUTS.keySet().equals(INPUTS_23.keySet()), "loading class list");
            for (String name : INPUTS.keySet()) prepare(game,name,current);
        }
    }
}
