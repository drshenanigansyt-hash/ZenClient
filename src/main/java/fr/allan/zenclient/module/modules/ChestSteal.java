package fr.allan.zenclient.module.modules;

import com.mojang.blaze3d.platform.InputConstants;
import fr.allan.zenclient.config.Safety;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayDeque;
import java.util.Locale;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Steal / Dump buttons on chests, barrels, ender chests, shulker boxes, hoppers and dispensers. Steal shift-clicks every
 * item of the container into your inventory, Dump shift-clicks your inventory into it. Plain vanilla shift-clicks
 * (ClickType.QUICK_MOVE), a few per tick, stopping when the screen closes. With Safeguards on it refuses menus a server
 * made up (a shop or /ah menu is a chest menu too): only containers with a vanilla title are used.
 */
public class ChestSteal extends Module {
    private final Setting.Number clicks = this.add(new Setting.Number("Clicks per tick", "Slots moved each tick (lower it if the server kicks you)", 4.0, 1.0, 27.0));
    private final Setting.Bool hotbar = this.add(new Setting.Bool("Include hotbar", "Dump also moves your hotbar items", false));
    private final Setting.Text skip = this.add(new Setting.Text("Skip items", "Dump keeps these items (comma separated item ids, e.g. totem_of_undying,elytra)", "totem_of_undying,elytra"));
    private KeyMapping stealKey;
    private KeyMapping dumpKey;
    private boolean stealWas;
    private boolean dumpWas;
    private final ArrayDeque<Integer> queue = new ArrayDeque<>();
    private AbstractContainerScreen<?> working;
    private int workingId = -1;

    public ChestSteal() {
        super("Chest Steal", "Steal and Dump buttons on chests, barrels, shulkers and hoppers: shift-clicks everything out of (or into) the container a few slots per tick.", Category.UTILITY);
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!this.isActive() || !(screen instanceof AbstractContainerScreen<?> acs) || !supported(acs.getMenu())) {
                return;
            }
            int left = (w - 176) / 2;
            int top = (h - height(acs.getMenu())) / 2;
            Screens.getButtons(screen).add(Button.builder(Component.literal(Lang.t("Steal")), b -> this.start(acs, true)).bounds(left + 68, top + 3, 34, 12).build());
            Screens.getButtons(screen).add(Button.builder(Component.literal(Lang.t("Dump")), b -> this.start(acs, false)).bounds(left + 104, top + 3, 34, 12).build());
        });
    }

    /** Called once by ZenClient with the two Controls keys ("Chest steal", "Chest dump"). */
    public void keys(KeyMapping steal, KeyMapping dump) {
        this.stealKey = steal;
        this.dumpKey = dump;
    }

    private static boolean supported(AbstractContainerMenu m) {
        return m instanceof ChestMenu || m instanceof ShulkerBoxMenu || m instanceof HopperMenu || m instanceof DispenserMenu;
    }

    private static int height(AbstractContainerMenu m) {
        if (m instanceof ChestMenu c) {
            return 114 + c.getRowCount() * 18;
        }
        return m instanceof ShulkerBoxMenu ? 168 : m instanceof HopperMenu ? 133 : 166;
    }

    private static boolean vanillaTitle(AbstractContainerScreen<?> s) {
        if (s.getTitle().getContents() instanceof TranslatableContents tc) {
            String k = tc.getKey();
            return k.startsWith("container.") || k.startsWith("block.minecraft.");
        }
        return false;
    }

    private boolean down(KeyMapping k) {
        if (k == null || k.isUnbound()) {
            return false;
        }
        InputConstants.Key key = InputConstants.getKey(k.saveString());
        return key.getType() == InputConstants.Type.KEYSYM && InputConstants.isKeyDown(MC.getWindow(), key.getValue());
    }

    public void start(AbstractContainerScreen<?> screen, boolean steal) {
        LocalPlayer p = MC.player;
        if (p == null || MC.gameMode == null || screen == null || !supported(screen.getMenu()) || screen.getMenu().containerId != p.containerMenu.containerId) {
            return;
        }
        if (Safety.isOn() && !vanillaTitle(screen)) {
            p.displayClientMessage(Component.literal("[Chest Steal] " + Lang.t("This menu is not a plain container (Safeguards is on), so it was left alone")), true);
            return;
        }
        this.queue.clear();
        AbstractContainerMenu menu = screen.getMenu();
        for (Slot slot : menu.slots) {
            boolean mine = slot.container == p.getInventory();
            if (steal && !mine && slot.hasItem()) {
                this.queue.add(slot.index);
            } else if (!steal && mine && slot.hasItem() && this.dumpable(slot.getContainerSlot(), slot.getItem())) {
                this.queue.add(slot.index);
            }
        }
        this.working = screen;
        this.workingId = menu.containerId;
    }

    private boolean dumpable(int invSlot, ItemStack stack) {
        if (invSlot < 0 || invSlot > 35 || invSlot < 9 && !this.hotbar.get()) {
            return false;
        }
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        for (String token : this.skip.get().split(",")) {
            String t = token.trim().toLowerCase(Locale.ROOT);
            if (t.startsWith("minecraft:")) {
                t = t.substring(10);
            }
            if (!t.isEmpty() && id.contains(t)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void onDisable() {
        this.queue.clear();
        this.working = null;
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null || MC.gameMode == null) {
            this.queue.clear();
            this.working = null;
            return;
        }
        if (MC.screen instanceof AbstractContainerScreen<?> acs && supported(acs.getMenu())) {
            boolean s = down(this.stealKey);
            boolean d = down(this.dumpKey);
            if (s && !this.stealWas) {
                this.start(acs, true);
            }
            if (d && !this.dumpWas) {
                this.start(acs, false);
            }
            this.stealWas = s;
            this.dumpWas = d;
        } else {
            this.stealWas = false;
            this.dumpWas = false;
        }
        if (this.working == null) {
            return;
        }
        AbstractContainerMenu menu = p.containerMenu;
        if (MC.screen != this.working || menu.containerId != this.workingId || !menu.getCarried().isEmpty()) {
            if (MC.screen != this.working || menu.containerId != this.workingId) {
                this.queue.clear();
            }
            if (this.queue.isEmpty()) {
                this.working = null;
            }
            return;
        }
        for (int n = this.clicks.get().intValue(); n > 0 && !this.queue.isEmpty(); ) {
            int index = this.queue.poll();
            if (index < menu.slots.size() && menu.getSlot(index).hasItem()) {
                MC.gameMode.handleInventoryMouseClick(menu.containerId, index, 0, ClickType.QUICK_MOVE, p);
                n--;
            }
        }
        if (this.queue.isEmpty()) {
            this.working = null;
        }
    }
}
