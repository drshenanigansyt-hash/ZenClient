package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.HudPanel;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import java.util.ArrayDeque;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

/** Clicks per second for the left and right mouse buttons (presses in the last second), read from the window each frame. */
public class CpsCounter extends Module {
    private final ArrayDeque<Long> left = new ArrayDeque<>();
    private final ArrayDeque<Long> right = new ArrayDeque<>();
    private boolean leftDown;
    private boolean rightDown;
    private int best;

    public CpsCounter() {
        super("CPS Counter", "Clicks per second for both mouse buttons, and your best this session.", Category.HUD);
    }

    private static int count(ArrayDeque<Long> clicks, long now) {
        while (!clicks.isEmpty() && now - clicks.peekFirst() > 1000L) {
            clicks.removeFirst();
        }
        return clicks.size();
    }

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        if (!this.isActive() || MC.player == null || MC.options.hideGui) {
            return;
        }
        long window = MC.getWindow().handle();
        long now = System.currentTimeMillis();
        // only clicks in the game, not in menus
        boolean l = MC.screen == null && GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean r = MC.screen == null && GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
        if (l && !this.leftDown) {
            this.left.addLast(now);
        }
        if (r && !this.rightDown) {
            this.right.addLast(now);
        }
        this.leftDown = l;
        this.rightDown = r;
        int lc = count(this.left, now);
        int rc = count(this.right, now);
        this.best = Math.max(this.best, lc);
        HudPanel.draw(g, "CPS Counter", 6, 200, "CPS", List.of(new String[]{"L | R", lc + " | " + rc}, new String[]{"Best", String.valueOf(this.best)}), 0xFF5CE07A);
    }
}
