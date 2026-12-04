package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.FlipText;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.PriceBook;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/**
 * Watches trade menus (title has the Menu word) for the usual scams: items swapped or taken out just before you accept
 * (any change in the menu you didn't make with a click, shown for 10 seconds), and renamed items made to look like
 * something else ("Netherite Ingot" that is really dirt). Shows the trade's worth at AH prices too.
 */
public class TradeChecker extends Module {
    private final Setting.Text word = this.add(new Setting.Text("Menu word", "Word in the trade menu's title", "trade"));
    private final Setting.Bool every = this.add(new Setting.Bool("Every menu", "Check every chest menu, not just trades (renamed items in the AH too)", false));
    private final Map<Integer, String> snapshot = new HashMap<>();
    private final List<String> changes = new ArrayList<>();
    private AbstractContainerScreen<?> watching;
    private long changedAt;
    private long lastPress;

    public TradeChecker() {
        super(
            "Trade Scam Checker",
            "Warns in trade menus when items are swapped or taken out at the last moment, or renamed to look like something else, and shows the trade's AH worth.",
            Category.UTILITY
        );
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof AbstractContainerScreen<?> acs) {
                ScreenEvents.afterRender(screen).register((s, g, mx, my, delta) -> {
                    if (this.isActive() && this.watched(acs)) this.draw(acs, g);
                });
            }
        });
    }

    private boolean watched(AbstractContainerScreen<?> s) {
        return this.every.get() || FlipText.plain(s.getTitle().getString()).contains(this.word.get().toLowerCase());
    }

    private static String id(ItemStack s) {
        return s.isEmpty() ? "" : s.getCount() + " " + s.getHoverName().getString() + "|" + PriceBook.key(s);
    }

    @Override
    public void onTick() {
        if (MC.player == null) return;
        long now = System.currentTimeMillis();
        long window = MC.getWindow().handle();
        if (GLFW.glfwGetMouseButton(window, 0) == GLFW.GLFW_PRESS || GLFW.glfwGetMouseButton(window, 1) == GLFW.GLFW_PRESS) this.lastPress = now;
        if (!(MC.screen instanceof AbstractContainerScreen<?> s) || !this.watched(s)) {
            this.watching = null;
            return;
        }
        if (s != this.watching) {
            this.watching = s;
            this.snapshot.clear();
            this.changes.clear();
            this.changedAt = 0;
        }
        boolean mine = now - this.lastPress < 600L || !s.getMenu().getCarried().isEmpty();
        boolean first = this.snapshot.isEmpty();
        for (Slot slot : s.getMenu().slots) {
            if (slot.container instanceof Inventory) continue;
            String now2 = id(slot.getItem());
            String before = this.snapshot.put(slot.index, now2);
            if (!first && !mine && before != null && !before.equals(now2)) {
                String was = before.isEmpty() ? Lang.t("nothing") : before.substring(0, before.indexOf('|'));
                String is = now2.isEmpty() ? Lang.t("nothing") : now2.substring(0, now2.indexOf('|'));
                this.changes.add(0, was + " → " + is);
                while (this.changes.size() > 4) this.changes.remove(this.changes.size() - 1);
                this.changedAt = now;
            }
        }
    }

    private void draw(AbstractContainerScreen<?> s, GuiGraphics g) {
        List<String[]> lines = new ArrayList<>();
        long since = System.currentTimeMillis() - this.changedAt;
        if (this.changedAt > 0 && since < 10_000L) {
            lines.add(new String[]{Lang.f("⚠ Items changed %.1f s ago, without your click: check again before accepting", since / 1000.0), "red"});
            for (String c : this.changes) lines.add(new String[]{"   " + c, "red"});
        }
        double worth = 0;
        int unknown = 0;
        for (Slot slot : s.getMenu().slots) {
            if (slot.container instanceof Inventory) continue;
            ItemStack st = slot.getItem();
            if (st.isEmpty()) continue;
            if (st.has(DataComponents.CUSTOM_NAME)) {
                String shown = st.getHoverName().getString();
                String real = st.getItem().getName(st).getString();
                if (!FlipText.plain(shown).equals(FlipText.plain(real))) {
                    lines.add(new String[]{Lang.f("⚠ Renamed: \"%s\" is really %s", shown, real), "yellow"});
                }
            }
            int[] u = {0};
            worth += PriceBook.value(st, u);
            unknown += u[0];
        }
        if (lines.isEmpty()) lines.add(new String[]{Lang.t("✔ Trade check: nothing suspicious"), "green"});
        if (worth > 0) lines.add(new String[]{Lang.f("Items in this menu ≈ %s at AH prices", FlipText.format(worth) + (unknown > 0 ? "+" : "")), "gray"});
        int y = 6;
        for (String[] l : lines) {
            int color = switch (l[1]) {
                case "red" -> 0xFFFF5C5C;
                case "yellow" -> 0xFFFFD24D;
                case "green" -> 0xFF5CE07A;
                default -> 0xFFBFC7D5;
            };
            int w = MC.font.width(l[0]);
            g.fill(4, y - 2, 10 + w, y + 9, 0xC0101018);
            g.drawString(MC.font, l[0], 7, y, color, false);
            y += 12;
        }
    }
}
