package fr.allan.zenclient.agent;

import java.util.List;

/** One injection read from a compiled mixin handler (the same data Mixin itself would read). */
final class Hook {
    enum Kind { INJECT, WRAP, REDIRECT, MODIFY_ARG, MODIFY_VAR, MODIFY_EXPR }

    /** An @At: HEAD, RETURN, TAIL or INVOKE (target = owner;name(desc) with ordinal and shift). */
    record At(String value, String target, int ordinal, boolean after) {
    }

    /** A handler parameter filled from the target method's locals (MixinExtras @Local). */
    record Local(int param, int ordinal, boolean argsOnly, int index) {
    }

    Kind kind;
    String mixin;
    String handlerName;
    String handlerDesc;
    boolean handlerStatic;
    List<String> targets;
    List<String> methods;
    List<At> ats;
    boolean cancellable;
    boolean require = true;
    int index = -1;
    int ordinal = -1;
    boolean argsOnly;
    List<Local> locals = List.of();

    /** Descriptor of the handler once it is static (instance handlers get the target object first). */
    String staticDesc() {
        return this.handlerStatic ? this.handlerDesc : "(Ljava/lang/Object;" + this.handlerDesc.substring(1);
    }

    @Override
    public String toString() {
        return this.kind + " " + this.mixin + "." + this.handlerName + " -> " + this.targets + " " + this.methods + " " + this.ats;
    }
}
