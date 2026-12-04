package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Fast Place: shortens vanilla's 4-tick wait between two right-clicks while you hold blocks. Only the delay changes:
 * every placement is still one normal vanilla click. Crystals are left to Insane Crystals.
 */
public class FastPlace extends Module {
    /** Read by MinecraftMixin (a mixin cannot reach Modules for a module that is not registered yet). */
    public static FastPlace instance;

    private final Setting.Number delay = this.add(new Setting.Number("Delay", "Ticks between two right-clicks (vanilla: 4)", 1.0, 0.0, 4.0));
    private final Setting.Bool blocksOnly = this.add(new Setting.Bool("Blocks only", "Only while you hold a block (off: any item except crystals)", true));

    public FastPlace() {
        super("Fast Place", "Places blocks faster by shortening the wait between right-clicks.", Category.UTILITY);
        instance = this;
    }

    private static boolean applies(ItemStack s, boolean blocksOnly) {
        if (s.isEmpty() || s.is(Items.END_CRYSTAL)) {
            return false;
        }
        return !blocksOnly || s.getItem() instanceof BlockItem;
    }

    /** The right-click delay to use after this click, or -1 to leave vanilla's. Called by MinecraftMixin. */
    public int placeDelay() {
        LocalPlayer p = MC.player;
        if (!this.isActive() || p == null) {
            return -1;
        }
        boolean bo = this.blocksOnly.get();
        return applies(p.getMainHandItem(), bo) || applies(p.getOffhandItem(), bo) ? this.delay.get().intValue() : -1;
    }
}