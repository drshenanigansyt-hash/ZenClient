package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

/**
 * Eagle: fast-bridging helper. While you hold a block, stand on the ground and are out at an edge (air under your
 * feet), it holds the real sneak key so you do not fall; it lets go once you are back over a block. Plain, visible
 * sneaking.
 */
public class Eagle extends Module {
    private final Setting.Bool blocksOnly = this.add(new Setting.Bool("Blocks only", "Only while you hold a block", true));
    private final Setting.Bool onlyBackwards = this.add(new Setting.Bool("Only backwards", "Only when you are not pressing forward (bridging backwards)", true));
    private boolean held;

    public Eagle() {
        super("Eagle", "Sneaks for you at the edge of a block while you hold blocks, so you can bridge without falling.", Category.MOVEMENT);
        this.restoreOnLoad = false;
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        boolean want = false;
        if (p != null && MC.level != null && MC.screen == null && p.onGround() && !p.getAbilities().flying) {
            ItemStack s = p.getMainHandItem();
            boolean holding = !this.blocksOnly.get() ? !s.isEmpty() : s.getItem() instanceof BlockItem;
            boolean forward = MC.options.keyUp.isDown();
            if (holding && !(this.onlyBackwards.get() && forward)) {
                BlockPos below = BlockPos.containing(p.getX(), p.getY() - 0.5, p.getZ());
                want = MC.level.getBlockState(below).isAir();
            }
        }
        if (want) {
            MC.options.keyShift.setDown(true);
            this.held = true;
        } else if (this.held) {
            this.held = false;
            CombatUtil.release(MC.options.keyShift);
        }
    }

    @Override
    public void onDisable() {
        if (this.held) {
            this.held = false;
            CombatUtil.release(MC.options.keyShift);
        }
    }
}