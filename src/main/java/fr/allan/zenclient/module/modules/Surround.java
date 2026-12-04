package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Crystal PvP surround: obsidian on the four sides of your feet, so crystals can only reach you from above. It works
 * while you stand still (the moment you stop to fight) and, by default, only with an enemy around; blown-up pieces are
 * put back. One click per block, like placing it yourself.
 */
public class Surround extends Module {
    private final Setting.Bool still = this.add(new Setting.Bool("Only when still", "Only while you stand still (moving keeps your hands free)", true));
    private final Setting.Number enemyRange = this.add(new Setting.Number("Enemy range", "Only with an enemy this close, in blocks (0 = always)", 8.0, 0.0, 32.0));
    private final Setting.Number perTick = this.add(new Setting.Number("Blocks per tick", "How many sides it may place each tick", 2.0, 1.0, 4.0));
    private final Setting.Bool switchBack = this.add(new Setting.Bool("Switch back", "Go back to the slot you held", true));

    public Surround() {
        super("Surround", "Puts obsidian on the four sides of your feet when you stop to fight, and back after it is blown up (Crystal kit).", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null || MC.level == null || MC.gameMode == null || MC.screen != null || !p.onGround() || CombatUtil.busy()) {
            return;
        }
        if ((Boolean)this.still.get() && p.getDeltaMovement().horizontalDistanceSqr() > 0.0004) {
            return;
        }
        if (this.enemyRange.get() > 0.0 && CombatUtil.nearestEnemy(this.enemyRange.get()) == null) {
            return;
        }
        int obby = CombatUtil.hotbarOrRefill(s -> s.is(Items.OBSIDIAN));
        if (obby < 0) {
            return;
        }
        BlockPos feet = BlockPos.containing(p.getX(), p.getY() + 0.2, p.getZ());
        var inv = p.getInventory();
        int prev = inv.getSelectedSlot();
        int placed = 0;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (placed >= this.perTick.get().intValue()) {
                break;
            }
            BlockPos side = feet.relative(d);
            if (!MC.level.getBlockState(side).canBeReplaced() || !MC.level.getEntities(null, new AABB(side)).isEmpty()) {
                continue; // already blocked, or someone / something is in the way
            }
            // click a solid face next to it: the ground under it first, else a neighbour
            BlockHitResult click = null;
            for (Direction from : new Direction[]{Direction.DOWN, d, d.getClockWise(), d.getCounterClockWise()}) {
                BlockPos n = side.relative(from);
                if (!MC.level.getBlockState(n).canBeReplaced()) {
                    Direction face = from.getOpposite();
                    Vec3 hit = Vec3.atCenterOf(n).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
                    click = new BlockHitResult(hit, face, n, false);
                    break;
                }
            }
            if (click == null || p.getEyePosition().distanceTo(click.getLocation()) > p.blockInteractionRange()) {
                continue;
            }
            inv.setSelectedSlot(obby);
            if (MC.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, click).consumesAction()) {
                p.swing(InteractionHand.MAIN_HAND);
                placed++;
            }
        }
        if (placed > 0) {
            CombatUtil.acted();
        }
        if ((Boolean)this.switchBack.get()) {
            inv.setSelectedSlot(prev);
        }
    }
}
