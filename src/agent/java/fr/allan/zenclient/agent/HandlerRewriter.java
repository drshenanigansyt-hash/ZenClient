package fr.allan.zenclient.agent;

import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import java.util.function.Consumer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Turns a mixin class into plain static handlers. A mixin handler is an instance method that runs "as" its target
 * (this is the target; @Shadow and @Unique members are the target's), which only works once Mixin has merged it. Here
 * every instance method becomes public static with the target object as an extra first parameter, and the members it
 * touches on {@code this} go through LateRuntime (reflection on the target, and per-object storage for @Unique).
 */
final class HandlerRewriter implements Opcodes {
    private static final String RUNTIME = Weaver.RUNTIME;

    private HandlerRewriter() {
    }

    static byte[] rewrite(byte[] bytes, Hierarchy hierarchy, Consumer<String> log) {
        ClassNode cn = new ClassNode();
        new ClassReader(bytes).accept(cn, ClassReader.SKIP_FRAMES);
        Set<String> shadowFields = new HashSet<>();
        Set<String> uniqueFields = new HashSet<>();
        Set<String> shadowMethods = new HashSet<>();
        Set<String> converted = new HashSet<>();
        cn.fields.forEach(f -> {
            if (MixinReader.isShadow(f)) {
                shadowFields.add(f.name);
            } else if (MixinReader.isUnique(f) && (f.access & ACC_STATIC) == 0) {
                uniqueFields.add(f.name);
            }
        });
        for (MethodNode m : cn.methods) {
            if (MixinReader.isShadow(m)) {
                shadowMethods.add(m.name + m.desc);
            } else if ((m.access & (ACC_STATIC | ACC_ABSTRACT | ACC_NATIVE)) == 0 && !m.name.startsWith("<")) {
                converted.add(m.name + m.desc);
            }
        }

        for (MethodNode m : cn.methods) {
            if (m.instructions.size() == 0) {
                continue;
            }

            for (AbstractInsnNode insn : m.instructions.toArray()) {
                switch (insn) {
                    case FieldInsnNode f when f.owner.equals(cn.name) -> fieldAccess(m, f, shadowFields, uniqueFields, log);
                    case MethodInsnNode call when call.owner.equals(cn.name) -> methodCall(m, call, cn, shadowMethods, converted, log);
                    case org.objectweb.asm.tree.InvokeDynamicInsnNode indy -> {
                        // A lambda or method reference that runs an instance method of the mixin would capture the target
                        for (Object arg : indy.bsmArgs) {
                            if (arg instanceof org.objectweb.asm.Handle handle && handle.getOwner().equals(cn.name) && handle.getTag() != H_INVOKESTATIC) {
                                log.accept("lambda in " + cn.name + "." + m.name + " uses the target: it will not work when injected late");
                            }
                        }
                    }
                    default -> {
                    }
                }
            }
        }

        for (MethodNode m : cn.methods) {
            boolean instance = converted.contains(m.name + m.desc);
            boolean handler = instance || ((m.access & ACC_STATIC) != 0 && isHandler(m));
            if (instance) {
                m.access |= ACC_STATIC;
                m.desc = "(Ljava/lang/Object;" + m.desc.substring(1);
            }

            if (handler) {
                m.access = (m.access & ~(ACC_PRIVATE | ACC_PROTECTED)) | ACC_PUBLIC;
                guard(cn, m);
            }
        }

        cn.access |= ACC_PUBLIC;
        cn.access &= ~ACC_INTERFACE;
        removeMixin(cn.visibleAnnotations);
        removeMixin(cn.invisibleAnnotations);
        ClassWriter writer = new Hierarchy.Writer(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS, hierarchy);
        cn.accept(writer);
        return writer.toByteArray();
    }

    /**
     * An @Inject handler returns nothing and only adds to the game's code, so when one throws, skipping it is safe: the
     * error is logged (once per handler) instead of crashing the game. Other handlers replace a value or a call, so they
     * are left as they are.
     */
    private static void guard(ClassNode cn, MethodNode m) {
        if (!Type.getReturnType(m.desc).equals(Type.VOID_TYPE) || m.instructions.size() == 0 || !hasAnnotation(m, "/injection/Inject;")) {
            return;
        }

        org.objectweb.asm.tree.LabelNode start = new org.objectweb.asm.tree.LabelNode();
        org.objectweb.asm.tree.LabelNode end = new org.objectweb.asm.tree.LabelNode();
        org.objectweb.asm.tree.LabelNode handler = new org.objectweb.asm.tree.LabelNode();
        m.instructions.insert(start);
        m.instructions.add(end);
        m.instructions.add(handler);
        m.instructions.add(new LdcInsnNode(cn.name.substring(cn.name.lastIndexOf('/') + 1) + "." + m.name));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, RUNTIME, "hookFailed", "(Ljava/lang/Throwable;Ljava/lang/String;)V", false));
        m.instructions.add(new InsnNode(RETURN));
        m.tryCatchBlocks.add(new org.objectweb.asm.tree.TryCatchBlockNode(start, end, handler, "java/lang/Throwable"));
    }

    private static boolean hasAnnotation(MethodNode m, String part) {
        for (java.util.List<AnnotationNode> list : new java.util.List[]{m.visibleAnnotations, m.invisibleAnnotations}) {
            if (list != null) {
                for (AnnotationNode a : list) {
                    if (a.desc.contains(part)) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    private static boolean isHandler(MethodNode m) {
        for (java.util.List<AnnotationNode> list : new java.util.List[]{m.visibleAnnotations, m.invisibleAnnotations}) {
            if (list != null) {
                for (AnnotationNode a : list) {
                    if (a.desc.contains("/injection/") || a.desc.contains("/injector/")) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    private static void removeMixin(java.util.List<AnnotationNode> list) {
        if (list != null) {
            for (Iterator<AnnotationNode> it = list.iterator(); it.hasNext();) {
                if (it.next().desc.equals(MixinReader.MIXIN)) {
                    it.remove();
                }
            }
        }
    }

    private static void fieldAccess(MethodNode m, FieldInsnNode f, Set<String> shadow, Set<String> unique, Consumer<String> log) {
        boolean isShadow = shadow.contains(f.name);
        boolean isUnique = unique.contains(f.name);
        if (!isShadow && !isUnique) {
            return;
        }

        Type type = Type.getType(f.desc);
        InsnList il = new InsnList();
        switch (f.getOpcode()) {
            case GETFIELD -> {
                il.add(new LdcInsnNode(f.name));
                if (isUnique) {
                    il.add(new LdcInsnNode(f.desc));
                    il.add(new MethodInsnNode(INVOKESTATIC, RUNTIME, "uget", "(Ljava/lang/Object;Ljava/lang/String;Ljava/lang/String;)Ljava/lang/Object;", false));
                } else {
                    il.add(new MethodInsnNode(INVOKESTATIC, RUNTIME, "sget", "(Ljava/lang/Object;Ljava/lang/String;)Ljava/lang/Object;", false));
                }

                Weaver.unbox(il, type);
            }
            case PUTFIELD -> {
                Weaver.box(il, type);
                il.add(new LdcInsnNode(f.name));
                il.add(new MethodInsnNode(INVOKESTATIC, RUNTIME, isUnique ? "uput" : "sput", "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/String;)V", false));
            }
            default -> {
                log.accept("static @Shadow/@Unique field " + f.name + " is not supported");
                return;
            }
        }

        m.instructions.insertBefore(f, il);
        m.instructions.remove(f);
    }

    private static void methodCall(MethodNode m, MethodInsnNode call, ClassNode cn, Set<String> shadow, Set<String> converted, Consumer<String> log) {
        String key = call.name + call.desc;
        if (shadow.contains(key)) {
            if (call.getOpcode() == INVOKESTATIC) {
                log.accept("static @Shadow method " + call.name + " is not supported");
                return;
            }

            // [self, a1..an] -> LateRuntime.scall(self, name, desc, Object[] args)
            Type[] args = Type.getArgumentTypes(call.desc);
            Type ret = Type.getReturnType(call.desc);
            Type[] all = new Type[args.length + 1];
            all[0] = Type.getObjectType("java/lang/Object");
            System.arraycopy(args, 0, all, 1, args.length);
            int[] slots = new int[all.length];
            for (int i = 0; i < all.length; i++) {
                slots[i] = m.maxLocals;
                m.maxLocals += all[i].getSize();
            }

            InsnList il = new InsnList();
            for (int i = all.length - 1; i >= 0; i--) {
                il.add(new VarInsnNode(all[i].getOpcode(ISTORE), slots[i]));
            }

            il.add(new VarInsnNode(ALOAD, slots[0]));
            il.add(new LdcInsnNode(call.name));
            il.add(new LdcInsnNode(call.desc));
            Weaver.pushInt(il, args.length);
            il.add(new TypeInsnNode(ANEWARRAY, "java/lang/Object"));
            for (int i = 0; i < args.length; i++) {
                il.add(new InsnNode(DUP));
                Weaver.pushInt(il, i);
                il.add(new VarInsnNode(args[i].getOpcode(ILOAD), slots[i + 1]));
                Weaver.box(il, args[i]);
                il.add(new InsnNode(AASTORE));
            }

            il.add(new MethodInsnNode(INVOKESTATIC, RUNTIME, "scall", "(Ljava/lang/Object;Ljava/lang/String;Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/Object;", false));
            if (ret.getSort() == Type.VOID) {
                il.add(new InsnNode(POP));
            } else {
                Weaver.unbox(il, ret);
            }

            m.instructions.insertBefore(call, il);
            m.instructions.remove(call);
        } else if (converted.contains(key) && call.getOpcode() != INVOKESTATIC) {
            // Another instance method of the mixin: the receiver already is the first thing on the stack
            call.setOpcode(INVOKESTATIC);
            call.desc = "(Ljava/lang/Object;" + call.desc.substring(1);
            call.itf = false;
        }
    }
}
