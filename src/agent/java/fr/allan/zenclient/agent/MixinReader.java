package fr.allan.zenclient.agent;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

/** Reads the injections out of a compiled mixin class. The names in it already are the game's runtime names. */
final class MixinReader {
    static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";
    static final String SHADOW = "Lorg/spongepowered/asm/mixin/Shadow;";
    static final String UNIQUE = "Lorg/spongepowered/asm/mixin/Unique;";
    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";
    private static final String REDIRECT = "Lorg/spongepowered/asm/mixin/injection/Redirect;";
    private static final String MODIFY_ARG = "Lorg/spongepowered/asm/mixin/injection/ModifyArg;";
    private static final String MODIFY_VAR = "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;";
    private static final String WRAP = "Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;";
    private static final String MODIFY_EXPR = "Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;";
    private static final String LOCAL = "Lcom/llamalad7/mixinextras/sugar/Local;";

    private MixinReader() {
    }

    /** A parsed mixin class: where it points and what it injects. Accessor interfaces have no hooks. */
    record Mixin(String name, List<String> targets, List<Hook> hooks, boolean isInterface) {
    }

    static Mixin read(byte[] bytes) {
        ClassNode cn = new ClassNode();
        new ClassReader(bytes).accept(cn, ClassReader.SKIP_CODE | ClassReader.SKIP_FRAMES);
        AnnotationNode mixin = find(cn.visibleAnnotations, cn.invisibleAnnotations, MIXIN);
        if (mixin == null) {
            return null;
        }

        List<String> targets = new ArrayList<>();
        Object value = get(mixin, "value");
        if (value instanceof List<?> list) {
            for (Object o : list) {
                targets.add(((Type)o).getInternalName());
            }
        }

        Object priv = get(mixin, "targets");
        if (priv instanceof List<?> list) {
            for (Object o : list) {
                targets.add(((String)o).replace('.', '/'));
            }
        }

        List<Hook> hooks = new ArrayList<>();
        for (MethodNode m : cn.methods) {
            Hook h = hook(cn, m, targets);
            if (h != null) {
                hooks.add(h);
            }
        }

        return new Mixin(cn.name, targets, hooks, (cn.access & Opcodes.ACC_INTERFACE) != 0);
    }

    private static Hook hook(ClassNode cn, MethodNode m, List<String> targets) {
        Hook.Kind kind = null;
        AnnotationNode a = null;
        for (String desc : new String[]{INJECT, WRAP, REDIRECT, MODIFY_ARG, MODIFY_VAR, MODIFY_EXPR}) {
            AnnotationNode found = find(m.visibleAnnotations, m.invisibleAnnotations, desc);
            if (found != null) {
                a = found;
                kind = switch (desc) {
                    case INJECT -> Hook.Kind.INJECT;
                    case WRAP -> Hook.Kind.WRAP;
                    case REDIRECT -> Hook.Kind.REDIRECT;
                    case MODIFY_ARG -> Hook.Kind.MODIFY_ARG;
                    case MODIFY_VAR -> Hook.Kind.MODIFY_VAR;
                    default -> Hook.Kind.MODIFY_EXPR;
                };
                break;
            }
        }

        if (a == null) {
            return null;
        }

        Hook h = new Hook();
        h.kind = kind;
        h.mixin = cn.name;
        h.handlerName = m.name;
        h.handlerDesc = m.desc;
        h.handlerStatic = (m.access & Opcodes.ACC_STATIC) != 0;
        h.targets = targets;
        h.methods = strings(get(a, "method"));
        h.ats = new ArrayList<>();
        Object at = get(a, "at");
        if (at instanceof AnnotationNode node) {
            h.ats.add(at(node));
        } else if (at instanceof List<?> list) {
            for (Object o : list) {
                h.ats.add(at((AnnotationNode)o));
            }
        }

        if (h.ats.isEmpty() && kind == Hook.Kind.MODIFY_VAR) {
            h.ats.add(new Hook.At("HEAD", "", -1, false));
        }

        h.cancellable = Boolean.TRUE.equals(get(a, "cancellable"));
        Object require = get(a, "require");
        h.require = !(require instanceof Integer i) || i > 0;
        Object index = get(a, "index");
        h.index = index instanceof Integer i ? i : -1;
        Object ordinal = get(a, "ordinal");
        h.ordinal = ordinal instanceof Integer i ? i : -1;
        h.argsOnly = Boolean.TRUE.equals(get(a, "argsOnly"));
        h.locals = locals(m);
        return h;
    }

    private static Hook.At at(AnnotationNode a) {
        Object value = get(a, "value");
        Object target = get(a, "target");
        Object ordinal = get(a, "ordinal");
        Object shift = get(a, "shift");
        boolean after = shift instanceof String[] e && e.length == 2 && e[1].equals("AFTER");
        return new Hook.At(value instanceof String s ? s : "", target instanceof String s ? s : "", ordinal instanceof Integer i ? i : -1, after);
    }

    private static List<Hook.Local> locals(MethodNode m) {
        List<Hook.Local> result = new ArrayList<>();
        List<AnnotationNode>[] visible = m.visibleParameterAnnotations;
        List<AnnotationNode>[] invisible = m.invisibleParameterAnnotations;
        int count = Type.getArgumentTypes(m.desc).length;
        for (int i = 0; i < count; i++) {
            AnnotationNode local = null;
            if (invisible != null && i < invisible.length) {
                local = find(invisible[i], null, LOCAL);
            }

            if (local == null && visible != null && i < visible.length) {
                local = find(visible[i], null, LOCAL);
            }

            if (local != null) {
                Object ordinal = get(local, "ordinal");
                Object index = get(local, "index");
                result.add(new Hook.Local(i, ordinal instanceof Integer o ? o : -1, Boolean.TRUE.equals(get(local, "argsOnly")), index instanceof Integer x ? x : -1));
            }
        }

        return result;
    }

    static boolean hasAnnotation(List<AnnotationNode> visible, List<AnnotationNode> invisible, String desc) {
        return find(visible, invisible, desc) != null;
    }

    static boolean isShadow(FieldNode f) {
        return hasAnnotation(f.visibleAnnotations, f.invisibleAnnotations, SHADOW);
    }

    static boolean isShadow(MethodNode m) {
        return hasAnnotation(m.visibleAnnotations, m.invisibleAnnotations, SHADOW);
    }

    static boolean isUnique(FieldNode f) {
        return hasAnnotation(f.visibleAnnotations, f.invisibleAnnotations, UNIQUE);
    }

    private static List<String> strings(Object value) {
        List<String> result = new ArrayList<>();
        if (value instanceof List<?> list) {
            for (Object o : list) {
                result.add((String)o);
            }
        } else if (value instanceof String s) {
            result.add(s);
        }

        return result;
    }

    private static AnnotationNode find(List<AnnotationNode> a, List<AnnotationNode> b, String desc) {
        for (List<AnnotationNode> list : new List[]{a, b}) {
            if (list != null) {
                for (AnnotationNode node : list) {
                    if (node.desc.equals(desc)) {
                        return node;
                    }
                }
            }
        }

        return null;
    }

    private static Object get(AnnotationNode a, String name) {
        if (a.values != null) {
            for (int i = 0; i + 1 < a.values.size(); i += 2) {
                if (a.values.get(i).equals(name)) {
                    return a.values.get(i + 1);
                }
            }
        }

        return null;
    }
}
