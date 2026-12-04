package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.item.ItemStack;

/**
 * A Sort button on chests, barrels, ender chests and shulker boxes (or sorting by itself when one opens): items grouped
 * by type, empty slots at the end. Done with ordinary clicks, one swap per tick (pick up, put down, put back), only
 * while nothing is on the cursor; it stops when the menu closes.
 */
public class AutoSort extends Module {
    private final Setting.Bool onOpen = this.add(new Setting.Bool("Sort on open", "Sort every chest as soon as you open it", false));
    private final Setting.Number speed = this.add(new Setting.Number("Swaps per tick", "Raise for faster sorting (too fast can get you kicked)", 1.0, 1.0, 4.0));
    private AbstractContainerScreen<?> sorting;

    public AutoSort() {
        super("Auto Sort", "A Sort button on chests, barrels, ender chests and shulker boxes: groups items by type, empty slots last.", Category.UTILITY);
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!this.isActive() || !(screen instanceof AbstractContainerScreen<?> acs) || size(acs.getMenu()) == 0) return;
            int rows = size(acs.getMenu()) / 9;
            int left = (w - 176) / 2;
            int top = (h - (114 + rows * 18)) / 2;
            Screens.getButtons(screen).add(Button.builder(Component.literal(Lang.t("Sort")), b -> this.sorting = acs).bounds(left + 176 - 36, top + 3, 32, 12).build());
            if (this.onOpen.get()) this.sorting = acs;
        });
    }

    /** Slots that belong to the container (not your inventory), 0 for menus it doesn't sort. */
    private static int size(AbstractContainerMenu menu) {
        if (menu instanceof ChestMenu chest) return chest.getRowCount() * 9;
        if (menu instanceof ShulkerBoxMenu) return 27;
        return 0;
    }

    private static String key(ItemStack s) {
        return s.isEmpty() ? "~" : BuiltInRegistries.ITEM.getKey(s.getItem()).getPath() + "|" + s.getHoverName().getString();
    }

    @Override
    public void onTick() {
        if (this.sorting == null) return;
        if (MC.screen != this.sorting || MC.player == null || MC.gameMode == null) {
            this.sorting = null;
            return;
        }
        AbstractContainerMenu menu = this.sorting.getMenu();
        for (int step = 0; step < ((Double)this.speed.get()).intValue(); step++) {
            if (!menu.getCarried().isEmpty()) return;
            int n = size(menu);
            List<String> now = new ArrayList<>();
            for (int i = 0; i < n; i++) now.add(key(menu.getSlot(i).getItem()));
            List<String> want = new ArrayList<>(now);
            want.sort(String::compareTo);
            int i = 0;
            while (i < n && now.get(i).equals(want.get(i))) i++;
            if (i == n) {
                this.sorting = null;
                MC.player.displayClientMessage(Component.literal("[Auto Sort] " + Lang.t("Sorted")), true);
                return;
            }
            int j = i + 1;
            while (j < n && !now.get(j).equals(want.get(i))) j++;
            if (j == n) {
                this.sorting = null;
                return;
            }
            MC.gameMode.handleInventoryMouseClick(menu.containerId, j, 0, ClickType.PICKUP, MC.player);
            MC.gameMode.handleInventoryMouseClick(menu.containerId, i, 0, ClickType.PICKUP, MC.player);
            if (!menu.getCarried().isEmpty()) MC.gameMode.handleInventoryMouseClick(menu.containerId, j, 0, ClickType.PICKUP, MC.player);
        }
    }
}
