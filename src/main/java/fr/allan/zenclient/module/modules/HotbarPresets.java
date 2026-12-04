package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;

/**
 * Three saved hotbar layouts: Save keeps which item goes in each hotbar slot, Load puts them back by swapping items in
 * from your inventory, one swap per tick (only with no menu open). A slot whose item you no longer have is left as it is.
 */
public class HotbarPresets extends Module {
    private final Setting.Text[] presets = new Setting.Text[3];
    private String[] loading;
    private int slot;

    public HotbarPresets() {
        super("Hotbar Presets", "Save up to 3 hotbar layouts and put one back in a click: items are swapped in from your inventory.", Category.UTILITY);
        for (int i = 0; i < 3; i++) {
            int n = i + 1;
            this.presets[i] = this.add(new Setting.Text("Preset " + n, "Saved layout (filled by Save " + n + ")", ""));
            this.add(new Setting.Action("Save " + n, "Remember the hotbar as it is now as preset " + n, () -> this.save(n - 1)));
            this.add(new Setting.Action("Load " + n, "Arrange the hotbar like preset " + n, () -> this.load(n - 1)));
        }
    }

    private void say(String text) {
        if (MC.player != null) {
            MC.player.displayClientMessage(Component.literal("[Hotbar Presets] " + text), false);
        }
    }

    private void save(int i) {
        if (MC.player == null) {
            return;
        }
        String[] ids = new String[9];
        for (int s = 0; s < 9; s++) {
            ItemStack stack = MC.player.getInventory().getItem(s);
            ids[s] = stack.isEmpty() ? "" : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        }
        this.presets[i].set(String.join(",", ids));
        fr.allan.zenclient.config.Config.save();
        this.say(Lang.f("Preset %d saved", i + 1));
    }

    private void load(int i) {
        String text = this.presets[i].get();
        if (text.isBlank()) {
            this.say(Lang.f("Preset %d is empty: use Save %d first", i + 1, i + 1));
            return;
        }
        String[] ids = text.split(",", -1);
        this.loading = new String[9];
        for (int s = 0; s < 9; s++) {
            this.loading[s] = s < ids.length ? ids[s] : "";
        }
        this.slot = 0;
        if (!this.isActive()) {
            this.setActive(true);
        }
    }

    @Override
    public void onTick() {
        if (this.loading == null || MC.player == null || MC.gameMode == null || MC.screen != null) {
            return;
        }
        while (this.slot < 9) {
            int s = this.slot++;
            String want = this.loading[s];
            ItemStack have = MC.player.getInventory().getItem(s);
            if (want.isEmpty() || !have.isEmpty() && BuiltInRegistries.ITEM.getKey(have.getItem()).toString().equals(want)) {
                continue;
            }
            // the first one in the main inventory (or a later hotbar slot not yet arranged)
            for (int from = 9; from < 36 + 9; from++) {
                int inv = from < 36 ? from : from - 36;
                if (inv < 9 && inv <= s) {
                    continue;
                }
                ItemStack stack = MC.player.getInventory().getItem(inv);
                if (!stack.isEmpty() && BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(want)) {
                    // inventory menu slots: main inventory keeps its index, hotbar is 36-44
                    int menuSlot = inv < 9 ? 36 + inv : inv;
                    MC.gameMode.handleInventoryMouseClick(MC.player.inventoryMenu.containerId, menuSlot, s, ClickType.SWAP, MC.player);
                    return;
                }
            }
        }
        this.loading = null;
        this.say(Lang.t("Hotbar arranged"));
    }
}
