package fr.allan.zenclient.module.bedwars;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;

/** A Bed Wars module (Bed Wars tab), with the chat / HUD / game start-end hooks of {@link Bedwars}. */
public abstract class BwModule extends Module implements Bedwars.Hooks {
    protected BwModule(String name, String description) {
        super(name, description, Category.BEDWARS);
    }
}
