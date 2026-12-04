package fr.allan.zenclient.module;

import fr.allan.zenclient.render.EspRenderer;

public interface WorldDrawable {
    boolean isActive();

    void draw(EspRenderer.Drawer drawer);
}
