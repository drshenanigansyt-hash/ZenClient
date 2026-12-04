package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/**
 * Cobweb escape (UHC): stuck in a web, you are a sitting duck. This swaps to your sword (or shears), which cut webs in a
 * fraction of a second, breaks the web you are in (feet first, then head) and goes back to your weapon.
 */
public class WebBreaker extends Module {
    private final Setting.Bool switchBack = this.add(new Setting.Bool("Switch back", "Go back to the slot you held", true));
    private BlockPos web;
    private int back = -1;
    private int age;

    public WebBreaker() {
        super("Web Breaker", "When you are stuck in a cobweb, swaps to your sword and cuts it, then back to your weapon (UHC).", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    private void done(LocalPlayer p) {
        if (this.web != null && MC.gameMode != null) {
            MC.gameMode.stopDestroyBlock();
        }
        if (p != null && (Boolean)this.switchBack.get() && this.back >= 0) {
            p.getInventory().setSelectedSlot(this.back);
        }
        this.web = null;
        this.back = -1;
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null || MC.level == null || MC.gameMode == null) {
            return;
        }
        if (this.web != null) {
            if (!MC.level.getBlockState(this.web).is(Blocks.COBWEB) || ++this.age > 40 || MC.screen != null) {
                this.done(p);
            } else {
                MC.gameMode.continueDestroyBlock(this.web, Direction.UP);
                p.swing(InteractionHand.MAIN_HAND);
            }
            return;
        }
        if (MC.screen != null || CombatUtil.busy()) {
            return;
        }
        BlockPos feet = p.blockPosition();
        BlockPos stuck = MC.level.getBlockState(feet).is(Blocks.COBWEB) ? feet
            : MC.level.getBlockState(feet.above()).is(Blocks.COBWEB) ? feet.above() : null;
        if (stuck == null) {
            return;
        }
        int tool = CombatUtil.hotbar(s -> s.is(Items.SHEARS));
        if (tool < 0) {
            tool = CombatUtil.hotbar(s -> BuiltInRegistries.ITEM.getKey(s.getItem()).getPath().endsWith("_sword"));
        }
        if (tool < 0) {
            return;
        }
        this.back = p.getInventory().getSelectedSlot();
        p.getInventory().setSelectedSlot(tool);
        this.web = stuck;
        this.age = 0;
        MC.gameMode.startDestroyBlock(stuck, Direction.UP);
        p.swing(InteractionHand.MAIN_HAND);
        CombatUtil.acted();
    }

    @Override
    public void onDisable() {
        this.done(MC.player);
    }
}
