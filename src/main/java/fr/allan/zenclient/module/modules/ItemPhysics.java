package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;

public class ItemPhysics extends Module {
    public ItemPhysics() {
        super("Item Physics", "Dropped items lie flat on the ground instead of floating and spinning.", Category.RENDER);
    }
}
