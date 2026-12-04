package fr.allan.zenclient.module.bedwars;

import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.BedItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

/** Warns you before you run out of blocks, so you don't get stuck mid-bridge. */
public class LowBlocks extends BwModule {
    private final Setting.Number threshold = this.add(new Setting.Number("Warn below", "Warn when you have fewer blocks than this", 16.0, 1.0, 64.0));
    private int blocks = -1;
    private boolean low;

    public LowBlocks() {
        super("Low Blocks Warning", "Warns you when you are about to run out of blocks.");
    }

    @Override
    public void onTick() {
        if (MC.player == null) {
            return;
        }
        int n = 0;
        var inv = MC.player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.getItem() instanceof BlockItem && !(s.getItem() instanceof BedItem)) {
                n += s.getCount();
            }
        }
        boolean nowLow = Bedwars.inGame && n < this.threshold.get();
        if (nowLow && !this.low && this.blocks >= this.threshold.get()) {
            Bedwars.notify(Lang.t("Low on blocks"), Lang.f("%d blocks left", n), 0xFFFFB03D);
            Bedwars.ping(1.0F);
        }
        this.low = nowLow;
        this.blocks = n;
    }

    @Override
    public void renderHud(GuiGraphics g) {
        if (this.low && MC.screen == null) {
            Bedwars.banner(g, Lang.f("%d BLOCKS LEFT", this.blocks), this.blocks == 0 ? 0xFFFF5A46 : 0xFFFFB03D, 0.72F, 1.0F);
        }
    }
}
