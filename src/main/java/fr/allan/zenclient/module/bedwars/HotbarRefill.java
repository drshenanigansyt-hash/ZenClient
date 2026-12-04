package fr.allan.zenclient.module.bedwars;

import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** When the stack in your hand runs out (wool while bridging), swaps in the same item from your inventory. */
public class HotbarRefill extends BwModule {
    private final Setting.Bool blocksOnly = this.add(new Setting.Bool("Blocks only", "Only refill blocks (wool, end stone, wood...)", true));
    private int lastSlot = -1;
    private Item lastItem;

    public HotbarRefill() {
        super("Hotbar Refill", "When the blocks in your hand run out, the same blocks from your inventory slide into that slot.");
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null || MC.gameMode == null || MC.screen != null) {
            this.lastItem = null;
            return;
        }
        Inventory inv = p.getInventory();
        int sel = inv.getSelectedSlot();
        ItemStack now = inv.getItem(sel);
        if (sel != this.lastSlot) {
            // switched slot: remember what the new slot holds, nothing ran out
            this.lastSlot = sel;
            this.lastItem = now.isEmpty() ? null : now.getItem();
            return;
        }
        if (!now.isEmpty()) {
            this.lastItem = now.getItem();
            return;
        }
        // the stack in hand just ran out
        if (this.lastItem != null && (!(Boolean)this.blocksOnly.get() || this.lastItem instanceof BlockItem)) {
            for (int i = 9; i < 36; i++) {
                if (inv.getItem(i).is(this.lastItem)) {
                    MC.gameMode.handleInventoryMouseClick(p.inventoryMenu.containerId, i, sel, ClickType.SWAP, p);
                    break;
                }
            }
        }
        this.lastItem = null;
    }
}
