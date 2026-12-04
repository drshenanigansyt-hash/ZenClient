package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;

/** Stops you at block edges the way sneaking does, without slowing you down (see {@code mixin/PlayerMixin}). */
public class SafeWalk extends Module {
    public SafeWalk() {
        super("Safe Walk", "You can't walk off edges, like when sneaking, but at full speed. Great for bridging.", Category.MOVEMENT);
    }
}
