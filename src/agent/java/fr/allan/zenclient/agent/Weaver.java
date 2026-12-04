package fr.allan.zenclient.agent;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.Frame;

/**
 * Puts mixin hooks into a target class as plain edits of its method bodies, which the JVM accepts on a class that is
 * already loaded (no method, field or interface is added, unlike with real mixins). Each hook becomes a call to the
 * mixin's handler, which the handler rewriter has made static, plus the small amount of glue Mixin would generate.
 */
final class Weaver implements Opcodes {
    static final String CI = "org/spongepowered/asm/mixin/injection/callback/CallbackInfo";
    static final String CIR = "org/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable";
    static final String RUNTIME = "fr/allan/zenclient/late/LateRuntime";
    private static final String OBJECT = "java/lang/Object";
    private final Hierarchy hierarchy;
    private final Consumer<String> log;
    /** How many places each hook went into, to tell the ones that matched nothing. */
    final Map<Hook, Integer> applied = new ConcurrentHashMap<>();

    Weaver(Hierarchy hierarchy, Consumer<String> log) {
        this.hierarchy = hierarchy;
        this.log = log;
    }

    private static final class Ctx {
        final ClassNode cn;
        final MethodNode mn;
        final boolean isStatic;
        final Type[] args;
        final Type ret;
        Map<AbstractInsnNode, Frame<BasicValue>> frames;

        Ctx(ClassNode cn, MethodNode mn) {
            this.cn = cn;
            this.mn = mn;
            this.isStatic = (mn.access & ACC_STATIC) != 0;
            this.args = Type.getArgumentTypes(mn.desc);
            this.ret = Type.getReturnType(mn.desc);
        }
    }

    /** Returns the new class bytes, or null to leave the class as it is. Throws if a hook cannot be put in. */
    byte[] weave(byte[] bytes, List<Hook> hooks) throws AnalyzerException {
        ClassNode cn = new ClassNode();
        new ClassReader(bytes).accept(cn, ClassReader.SKIP_FRAMES);
        boolean changed = false;
        for (MethodNode mn : cn.methods) {
            if (mn.instructions.size() == 0) {
                continue;
            }

            List<Hook> mine = new ArrayList<>();
            for (Hook hook : hooks) {
                if (matches(hook, mn)) {
                    mine.add(hook);
                }
            }

            if (!mine.isEmpty()) {
                changed |= this.weaveMethod(cn, mn, mine);
            }
        }

        if (!changed) {
            return null;
        }

        Hierarchy.Writer writer = new Hierarchy.Writer(org.objectweb.asm.ClassWriter.COMPUTE_FRAMES | org.objectweb.asm.ClassWriter.COMPUTE_MAXS, this.hierarchy);
        cn.accept(writer);
        return writer.toByteArray();
    }

    private static boolean matches(Hook hook, MethodNode mn) {
        for (String spec : hook.methods) {
            if (spec.indexOf('(') >= 0 ? (mn.name + mn.desc).equals(spec) : mn.name.equals(spec)) {
                return true;
            }
        }

        return false;
    }

    private boolean weaveMethod(ClassNode cn, MethodNode mn, List<Hook> hooks) throws AnalyzerException {
        Ctx c = new Ctx(cn, mn);
        // Where each INVOKE hook goes, found before anything is changed so ordinals mean the original method's calls
        Map<Hook.At, List<MethodInsnNode>> sites = new IdentityHashMap<>();
        boolean needFrames = false;
        for (Hook hook : hooks) {
            for (Hook.At at : hook.ats) {
                if (at.value().equals("INVOKE")) {
                    sites.put(at, findCalls(mn, at));
                }
            }

            for (Hook.Local l : hook.locals) {
                needFrames |= !l.argsOnly() && l.index() < 0;
            }
        }

        if (needFrames) {
            Analyzer<BasicValue> analyzer = new Analyzer<>(new Hierarchy.Types(this.hierarchy));
            Frame<BasicValue>[] frames = analyzer.analyze(cn.name, mn);
            AbstractInsnNode[] insns = mn.instructions.toArray();
            c.frames = new IdentityHashMap<>();
            for (int i = 0; i < insns.length; i++) {
                c.frames.put(insns[i], frames[i]);
            }
        }

        boolean changed = false;
        for (Hook hook : hooks) {
            if (!hook.handlerStatic && c.isStatic) {
                throw new IllegalStateException("instance handler for static method " + hook);
            }

            int n = switch (hook.kind) {
                case INJECT -> this.inject(c, hook, sites);
                case WRAP -> this.wrap(c, hook, sites.get(hook.ats.get(0)));
                case REDIRECT -> this.redirect(c, hook, sites.get(hook.ats.get(0)));
                case MODIFY_ARG -> this.modifyArg(c, hook, sites.get(hook.ats.get(0)));
                case MODIFY_EXPR -> this.modifyExpression(c, hook, sites.get(hook.ats.get(0)));
                case MODIFY_VAR -> this.modifyVariable(c, hook);
            };
            if (n > 0) {
                this.applied.merge(hook, n, Integer::sum);
                changed = true;
            }
        }

        return changed;
    }

    // ---- finding places

    private static List<MethodInsnNode> findCalls(MethodNode mn, Hook.At at) {
        String target = at.target();
        int semi = target.indexOf(';');
        int paren = target.indexOf('(');
        String owner = target.substring(target.startsWith("L") ? 1 : 0, semi);
        String name = target.substring(semi + 1, paren);
        String desc = target.substring(paren);
        List<MethodInsnNode> all = new ArrayList<>();
        for (AbstractInsnNode insn : mn.instructions) {
            if (insn instanceof MethodInsnNode m && m.owner.equals(owner) && m.name.equals(name) && m.desc.equals(desc)) {
                all.add(m);
            }
        }

        if (at.ordinal() >= 0) {
            return at.ordinal() < all.size() ? List.of(all.get(at.ordinal())) : List.of();
        }

        return all;
    }

    private static List<AbstractInsnNode> returns(MethodNode mn) {
        List<AbstractInsnNode> list = new ArrayList<>();
        for (AbstractInsnNode insn : mn.instructions) {
            if (insn.getOpcode() >= IRETURN && insn.getOpcode() <= RETURN) {
                list.add(insn);
            }
        }

        return list;
    }

    // ---- @Inject

    private int inject(Ctx c, Hook hook, Map<Hook.At, List<MethodInsnNode>> sites) {
        int count = 0;
        for (Hook.At at : hook.ats) {
            switch (at.value()) {
                case "HEAD" -> {
                    c.mn.instructions.insert(this.headLike(c, hook, c.mn.instructions.getFirst()));
                    count++;
                }
                case "RETURN", "TAIL" -> {
                    List<AbstractInsnNode> rets = returns(c.mn);
                    if (at.value().equals("TAIL") && rets.size() > 1) {
                        rets = List.of(rets.get(rets.size() - 1));
                    }

                    for (AbstractInsnNode r : rets) {
                        c.mn.instructions.insertBefore(r, this.atReturn(c, hook, r));
                        count++;
                    }
                }
                case "INVOKE" -> {
                    for (MethodInsnNode call : sites.get(at)) {
                        InsnList il = this.headLike(c, hook, call);
                        if (at.after()) {
                            c.mn.instructions.insert(call, il);
                        } else {
                            c.mn.instructions.insertBefore(call, il);
                        }

                        count++;
                    }
                }
                default -> this.log.accept("unsupported @At " + at.value() + " in " + hook);
            }
        }

        return count;
    }

    private static boolean returnable(Hook hook) {
        for (Type t : Type.getArgumentTypes(hook.handlerDesc)) {
            if (t.getSort() == Type.OBJECT && t.getInternalName().equals(CIR)) {
                return true;
            }
        }

        return false;
    }

    private static int newLocal(MethodNode mn, Type t) {
        int slot = mn.maxLocals;
        mn.maxLocals += t.getSize();
        return slot;
    }

    private void newCi(InsnList il, Ctx c, Hook hook, boolean returnable, int ci, int valSlot) {
        String cls = returnable ? CIR : CI;
        il.add(new TypeInsnNode(NEW, cls));
        il.add(new InsnNode(DUP));
        il.add(new LdcInsnNode(c.mn.name));
        il.add(new InsnNode(hook.cancellable ? ICONST_1 : ICONST_0));
        String desc = "(Ljava/lang/String;Z)V";
        if (valSlot >= 0) {
            il.add(new VarInsnNode(c.ret.getOpcode(ILOAD), valSlot));
            box(il, c.ret);
            desc = "(Ljava/lang/String;ZLjava/lang/Object;)V";
        }

        il.add(new MethodInsnNode(INVOKESPECIAL, cls, "<init>", desc, false));
        il.add(new VarInsnNode(ASTORE, ci));
    }

    // HEAD and INVOKE: stack neutral, and returns early when the handler cancels
    private InsnList headLike(Ctx c, Hook hook, AbstractInsnNode where) {
        boolean returnable = returnable(hook);
        int ci = newLocal(c.mn, Type.getObjectType(returnable ? CIR : CI));
        InsnList il = new InsnList();
        this.newCi(il, c, hook, returnable, ci, -1);
        this.handlerCall(il, c, hook, ci, where);
        if (hook.cancellable) {
            LabelNode go = new LabelNode();
            il.add(new VarInsnNode(ALOAD, ci));
            il.add(new MethodInsnNode(INVOKEVIRTUAL, CI, "isCancelled", "()Z", false));
            il.add(new JumpInsnNode(IFEQ, go));
            if (c.ret.getSort() == Type.VOID) {
                il.add(new InsnNode(RETURN));
            } else {
                returnValue(il, c.ret, ci);
                il.add(new InsnNode(c.ret.getOpcode(IRETURN)));
            }

            il.add(go);
        }

        return il;
    }

    // RETURN and TAIL: the value about to be returned is on the stack
    private InsnList atReturn(Ctx c, Hook hook, AbstractInsnNode ret) {
        boolean value = c.ret.getSort() != Type.VOID;
        boolean returnable = returnable(hook);
        if (value != returnable) {
            throw new IllegalStateException("handler " + hook.handlerDesc + " does not fit " + c.mn.desc);
        }

        int ci = newLocal(c.mn, Type.getObjectType(returnable ? CIR : CI));
        InsnList il = new InsnList();
        int valSlot = -1;
        if (value) {
            valSlot = newLocal(c.mn, c.ret);
            il.add(new VarInsnNode(c.ret.getOpcode(ISTORE), valSlot));
        }

        this.newCi(il, c, hook, returnable, ci, valSlot);
        this.handlerCall(il, c, hook, ci, ret);
        if (value) {
            if (hook.cancellable) {
                returnValue(il, c.ret, ci);
            } else {
                il.add(new VarInsnNode(c.ret.getOpcode(ILOAD), valSlot));
            }
        }

        return il;
    }

    private static void returnValue(InsnList il, Type ret, int ci) {
        il.add(new VarInsnNode(ALOAD, ci));
        String suffix = switch (ret.getSort()) {
            case Type.BOOLEAN -> "Z";
            case Type.BYTE -> "B";
            case Type.CHAR -> "C";
            case Type.SHORT -> "S";
            case Type.INT -> "I";
            case Type.LONG -> "J";
            case Type.FLOAT -> "F";
            case Type.DOUBLE -> "D";
            default -> "";
        };
        if (suffix.isEmpty()) {
            il.add(new MethodInsnNode(INVOKEVIRTUAL, CIR, "getReturnValue", "()Ljava/lang/Object;", false));
            checkCast(il, ret);
        } else {
            il.add(new MethodInsnNode(INVOKEVIRTUAL, CIR, "getReturnValue" + suffix, "()" + suffix, false));
        }
    }

    private void handlerCall(InsnList il, Ctx c, Hook hook, int ci, AbstractInsnNode where) {
        Type[] hp = Type.getArgumentTypes(hook.handlerDesc);
        int ciIndex = -1;
        for (int i = 0; i < hp.length && ciIndex < 0; i++) {
            if (hp[i].getSort() == Type.OBJECT && (hp[i].getInternalName().equals(CI) || hp[i].getInternalName().equals(CIR))) {
                ciIndex = i;
            }
        }

        if (ciIndex < 0) {
            throw new IllegalStateException("no callback info in " + hook.handlerDesc);
        }

        if (!hook.handlerStatic) {
            il.add(new VarInsnNode(ALOAD, 0));
        }

        int slot = c.isStatic ? 0 : 1;
        for (int i = 0; i < ciIndex; i++) {
            il.add(new VarInsnNode(c.args[i].getOpcode(ILOAD), slot));
            slot += c.args[i].getSize();
        }

        il.add(new VarInsnNode(ALOAD, ci));
        for (Hook.Local l : hook.locals) {
            if (l.param() > ciIndex) {
                il.add(new VarInsnNode(hp[l.param()].getOpcode(ILOAD), this.resolve(c, l, hp[l.param()], where, hook)));
            }
        }

        il.add(new MethodInsnNode(INVOKESTATIC, hook.mixin, hook.handlerName, hook.staticDesc(), false));
    }

    private int resolve(Ctx c, Hook.Local l, Type want, AbstractInsnNode where, Hook hook) {
        if (l.index() >= 0) {
            return l.index();
        }

        String desc = want.getDescriptor();
        int wanted = Math.max(l.ordinal(), 0);
        int seen = 0;
        if (l.argsOnly()) {
            int slot = c.isStatic ? 0 : 1;
            for (Type t : c.args) {
                if (t.getDescriptor().equals(desc) && seen++ == wanted) {
                    return slot;
                }

                slot += t.getSize();
            }
        } else if (c.frames != null && c.frames.get(where) != null) {
            Frame<BasicValue> f = c.frames.get(where);
            for (int i = 0; i < f.getLocals(); i++) {
                BasicValue v = f.getLocal(i);
                if (v != null && v.getType() != null && v.getType().getDescriptor().equals(desc) && seen++ == wanted) {
                    return i;
                }
            }
        }

        throw new IllegalStateException("no local " + desc + " #" + wanted + " for " + hook);
    }

    // ---- the call-site hooks

    private static Type[] callTypes(MethodInsnNode call) {
        Type[] args = Type.getArgumentTypes(call.desc);
        if (call.getOpcode() == INVOKESTATIC) {
            return args;
        }

        Type[] all = new Type[args.length + 1];
        all[0] = Type.getObjectType(call.owner);
        System.arraycopy(args, 0, all, 1, args.length);
        return all;
    }

    private static int[] spill(Ctx c, InsnList il, Type[] types) {
        int[] slots = new int[types.length];
        for (int i = 0; i < types.length; i++) {
            slots[i] = newLocal(c.mn, types[i]);
        }

        for (int i = types.length - 1; i >= 0; i--) {
            il.add(new VarInsnNode(types[i].getOpcode(ISTORE), slots[i]));
        }

        return slots;
    }

    private static void reload(InsnList il, Type[] types, int[] slots) {
        for (int i = 0; i < types.length; i++) {
            il.add(new VarInsnNode(types[i].getOpcode(ILOAD), slots[i]));
        }
    }

    // @WrapOperation: the call is handed to LateRuntime.wrap, which calls the handler with an Operation for the original
    private int wrap(Ctx c, Hook hook, List<MethodInsnNode> calls) {
        Type[] hp = Type.getArgumentTypes(hook.handlerDesc);
        for (MethodInsnNode call : calls) {
            Type[] all = callTypes(call);
            Type ret = Type.getReturnType(call.desc);
            InsnList il = new InsnList();
            int[] slots = spill(c, il, all);
            String key = hook.mixin + "|" + hook.handlerName + "|" + hook.staticDesc() + "|" + call.getOpcode() + "|" + call.owner + "|" + call.name + "|" + call.desc + "|"
                + (hook.handlerStatic ? "S" : "I");
            il.add(new LdcInsnNode(key));
            il.add(c.isStatic ? new InsnNode(ACONST_NULL) : new VarInsnNode(ALOAD, 0));
            pushInt(il, all.length);
            il.add(new TypeInsnNode(ANEWARRAY, OBJECT));
            for (int i = 0; i < all.length; i++) {
                il.add(new InsnNode(DUP));
                pushInt(il, i);
                il.add(new VarInsnNode(all[i].getOpcode(ILOAD), slots[i]));
                box(il, all[i]);
                il.add(new InsnNode(AASTORE));
            }

            pushInt(il, hook.locals.size());
            il.add(new TypeInsnNode(ANEWARRAY, OBJECT));
            for (int k = 0; k < hook.locals.size(); k++) {
                Hook.Local l = hook.locals.get(k);
                Type t = hp[l.param()];
                il.add(new InsnNode(DUP));
                pushInt(il, k);
                il.add(new VarInsnNode(t.getOpcode(ILOAD), this.resolve(c, l, t, call, hook)));
                box(il, t);
                il.add(new InsnNode(AASTORE));
            }

            il.add(new MethodInsnNode(INVOKESTATIC, RUNTIME, "wrap", "(Ljava/lang/String;Ljava/lang/Object;[Ljava/lang/Object;[Ljava/lang/Object;)Ljava/lang/Object;", false));
            if (ret.getSort() == Type.VOID) {
                il.add(new InsnNode(POP));
            } else {
                unbox(il, ret);
            }

            c.mn.instructions.insertBefore(call, il);
            c.mn.instructions.remove(call);
        }

        return calls.size();
    }

    // @Redirect: the handler takes the place of the call
    private int redirect(Ctx c, Hook hook, List<MethodInsnNode> calls) {
        for (MethodInsnNode call : calls) {
            Type[] all = callTypes(call);
            InsnList il = new InsnList();
            int[] slots = spill(c, il, all);
            if (!hook.handlerStatic) {
                il.add(new VarInsnNode(ALOAD, 0));
            }

            reload(il, all, slots);
            il.add(new MethodInsnNode(INVOKESTATIC, hook.mixin, hook.handlerName, hook.staticDesc(), false));
            c.mn.instructions.insertBefore(call, il);
            c.mn.instructions.remove(call);
        }

        return calls.size();
    }

    // @ModifyArg: one argument goes through the handler on its way to the call
    private int modifyArg(Ctx c, Hook hook, List<MethodInsnNode> calls) {
        Type[] hp = Type.getArgumentTypes(hook.handlerDesc);
        for (MethodInsnNode call : calls) {
            Type[] all = callTypes(call);
            int offset = call.getOpcode() == INVOKESTATIC ? 0 : 1;
            int arg = -1;
            if (hook.index >= 0) {
                arg = offset + hook.index;
            } else {
                for (int i = offset; i < all.length && arg < 0; i++) {
                    if (all[i].equals(hp[0])) {
                        arg = i;
                    }
                }
            }

            if (arg < 0 || arg >= all.length) {
                throw new IllegalStateException("no argument for " + hook);
            }

            InsnList il = new InsnList();
            int[] slots = spill(c, il, all);
            if (!hook.handlerStatic) {
                il.add(new VarInsnNode(ALOAD, 0));
            }

            il.add(new VarInsnNode(all[arg].getOpcode(ILOAD), slots[arg]));
            il.add(new MethodInsnNode(INVOKESTATIC, hook.mixin, hook.handlerName, hook.staticDesc(), false));
            il.add(new VarInsnNode(all[arg].getOpcode(ISTORE), slots[arg]));
            reload(il, all, slots);
            c.mn.instructions.insertBefore(call, il);
        }

        return calls.size();
    }

    // @ModifyExpressionValue: what the call returned goes through the handler
    private int modifyExpression(Ctx c, Hook hook, List<MethodInsnNode> calls) {
        for (MethodInsnNode call : calls) {
            Type ret = Type.getReturnType(call.desc);
            int tmp = newLocal(c.mn, ret);
            InsnList il = new InsnList();
            il.add(new VarInsnNode(ret.getOpcode(ISTORE), tmp));
            if (!hook.handlerStatic) {
                il.add(new VarInsnNode(ALOAD, 0));
            }

            il.add(new VarInsnNode(ret.getOpcode(ILOAD), tmp));
            il.add(new MethodInsnNode(INVOKESTATIC, hook.mixin, hook.handlerName, hook.staticDesc(), false));
            c.mn.instructions.insert(call, il);
        }

        return calls.size();
    }

    // @ModifyVariable at HEAD with argsOnly: an argument goes through the handler before the method starts
    private int modifyVariable(Ctx c, Hook hook) {
        if (hook.ats.isEmpty() || !hook.ats.get(0).value().equals("HEAD")) {
            this.log.accept("unsupported @ModifyVariable in " + hook);
            return 0;
        }

        Type want = Type.getReturnType(hook.handlerDesc);
        int slot = hook.index;
        if (slot < 0) {
            int seen = 0;
            int at = c.isStatic ? 0 : 1;
            for (Type t : c.args) {
                if (t.equals(want) && seen++ == Math.max(hook.ordinal, 0)) {
                    slot = at;
                    break;
                }

                at += t.getSize();
            }
        }

        if (slot < 0) {
            throw new IllegalStateException("no variable for " + hook);
        }

        InsnList il = new InsnList();
        if (!hook.handlerStatic) {
            il.add(new VarInsnNode(ALOAD, 0));
        }

        il.add(new VarInsnNode(want.getOpcode(ILOAD), slot));
        il.add(new MethodInsnNode(INVOKESTATIC, hook.mixin, hook.handlerName, hook.staticDesc(), false));
        il.add(new VarInsnNode(want.getOpcode(ISTORE), slot));
        c.mn.instructions.insert(il);
        return 1;
    }

    // ---- small bytecode helpers (shared with the handler rewriter)

    static void pushInt(InsnList il, int n) {
        if (n >= -1 && n <= 5) {
            il.add(new InsnNode(ICONST_0 + n));
        } else if (n >= Byte.MIN_VALUE && n <= Byte.MAX_VALUE) {
            il.add(new IntInsnNode(BIPUSH, n));
        } else if (n >= Short.MIN_VALUE && n <= Short.MAX_VALUE) {
            il.add(new IntInsnNode(SIPUSH, n));
        } else {
            il.add(new LdcInsnNode(n));
        }
    }

    private static String boxOf(Type t) {
        return switch (t.getSort()) {
            case Type.BOOLEAN -> "java/lang/Boolean";
            case Type.BYTE -> "java/lang/Byte";
            case Type.CHAR -> "java/lang/Character";
            case Type.SHORT -> "java/lang/Short";
            case Type.INT -> "java/lang/Integer";
            case Type.LONG -> "java/lang/Long";
            case Type.FLOAT -> "java/lang/Float";
            case Type.DOUBLE -> "java/lang/Double";
            default -> null;
        };
    }

    static void box(InsnList il, Type t) {
        String box = boxOf(t);
        if (box != null) {
            il.add(new MethodInsnNode(INVOKESTATIC, box, "valueOf", "(" + t.getDescriptor() + ")L" + box + ";", false));
        }
    }

    static void unbox(InsnList il, Type t) {
        String box = boxOf(t);
        if (box == null) {
            checkCast(il, t);
        } else {
            il.add(new TypeInsnNode(CHECKCAST, box));
            String name = switch (t.getSort()) {
                case Type.BOOLEAN -> "booleanValue";
                case Type.BYTE -> "byteValue";
                case Type.CHAR -> "charValue";
                case Type.SHORT -> "shortValue";
                case Type.INT -> "intValue";
                case Type.LONG -> "longValue";
                case Type.FLOAT -> "floatValue";
                default -> "doubleValue";
            };
            il.add(new MethodInsnNode(INVOKEVIRTUAL, box, name, "()" + t.getDescriptor(), false));
        }
    }

    static void checkCast(InsnList il, Type t) {
        if (t.getSort() == Type.OBJECT && t.getInternalName().equals(OBJECT)) {
            return;
        }

        il.add(new TypeInsnNode(CHECKCAST, t.getInternalName()));
    }
}
