// Thin shim so Ghost can request the Companion module to switch off without a direct dependency cycle.
package fr.allan.zenclient.util;

import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.module.modules.Companion;

public final class CompanionBridge {
    private static volatile boolean desiredOn = true;

    private CompanionBridge() {}

    public static void setDesired(boolean on) {
        desiredOn = on;
        Companion c = Modules.companion;
        if (c == null) return;
        if (!on && c.isActive()) c.setActive(false);
    }

    public static boolean desiredOn() {
        return desiredOn;
    }
}
