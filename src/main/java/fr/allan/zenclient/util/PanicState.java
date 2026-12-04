package fr.allan.zenclient.util;

import fr.allan.zenclient.module.Module;

import java.util.IdentityHashMap;
import java.util.Map;

public final class PanicState {
    private static final Map<Module, Boolean> PRIOR = new IdentityHashMap<>();

    private PanicState() {}

    public static void apply(boolean hide, Module... targets) {
        if (hide) {
            for (Module m : targets) {
                if (m == null) continue;
                PRIOR.putIfAbsent(m, m.isActive());
                if (m.isActive()) m.setActive(false);
            }
        } else {
            for (Module m : targets) {
                if (m == null) continue;
                Boolean was = PRIOR.remove(m);
                if (was != null && was) m.setActive(true);
            }
        }
    }
}
