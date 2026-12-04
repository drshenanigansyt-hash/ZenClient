package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.mixin.ContainerScreenAccessor;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Items;

/**
 * Hover totem: with an inventory open, putting the mouse over a totem puts it in your offhand (when the offhand has none),
 * then, with "Hotbar slot" set, one more in that hotbar slot. You still choose the totem by pointing at it: nothing
 * happens with the inventory closed (Auto Totem is for that).
 */
public class HoverTotem extends Module {
    private final Setting.Number delay = this.add(new Setting.Number("Delay", "Ticks the mouse must rest on the totem first", 1.0, 0.0, 10.0));
    private final Setting.Number hotbarSlot = this.add(
        new Setting.Number("Hotbar slot", "Also keep a totem in this hotbar slot once the offhand has one (0 = off)", 0.0, 0.0, 9.0)
    );
    private Slot last;
    private int rested;
    private int cooldown;

    public HoverTotem() {
        super("Hover Totem", "In your inventory, hovering a totem puts it in your offhand (and a hotbar slot if you want): fast manual refills.", Category.COMBAT);
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null || MC.gameMode == null || !(MC.screen instanceof AbstractContainerScreen<?> screen)) {
            this.last = null;
            return;
        }
        if (this.cooldown > 0) {
            this.cooldown--;
            return;
        }
        Slot hovered = ((ContainerScreenAccessor)screen).zenclient$hoveredSlot();
        if (hovered != this.last) {
            this.last = hovered;
            this.rested = 0;
        }
        if (hovered == null || !(hovered.container instanceof Inventory) || !hovered.getItem().is(Items.TOTEM_OF_UNDYING)
            || hovered.getContainerSlot() == 40) {
            return;
        }
        if (this.rested++ < this.delay.get().intValue()) {
            return;
        }
        var menu = screen.getMenu();
        int index = hovered.getContainerSlot();
        int button = -1;
        if (!p.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) {
            button = 40; // SWAP with button 40 = the offhand
        } else {
            int want = this.hotbarSlot.get().intValue() - 1;
            if (want >= 0 && index != want && !p.getInventory().getItem(want).is(Items.TOTEM_OF_UNDYING)) {
                button = want;
            }
        }
        if (button >= 0) {
            MC.gameMode.handleInventoryMouseClick(menu.containerId, hovered.index, button, ClickType.SWAP, p);
            this.cooldown = 2;
        }
    }
}
