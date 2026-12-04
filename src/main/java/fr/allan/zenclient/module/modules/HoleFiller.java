package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Crystal PvP hole filler: a "hole" (one-block pit walled by blast-proof blocks) is where a crystal player hides from
 * crystals. This fills the empty holes next to the enemy with obsidian before they can step in, leaving them in the open.
 * It never fills a hole you are standing in, and only the ones within your reach.
 */
public class HoleFiller extends Module {
    private final Setting.Number enemyRange = this.add(new Setting.Number("Enemy range", "Only with an enemy this close to you, in blocks", 6.0, 2.0, 12.0));
    private final Setting.Number around = this.add(new Setting.Number("Around enemy", "Fill holes this close to the enemy, in blocks", 2.0, 1.0, 4.0));
    private final Setting.Number delay = this.add(new Setting.Number("Delay", "Ticks between two fills", 3.0, 1.0, 20.0));
    private final Setting.Bool switchBack = this.add(new Setting.Bool("Switch back", "Go back to the slot you held", true));
    private int wait;

    public HoleFiller() {
        super("Hole Filler", "Fills the safe holes next to the enemy with obsidian so they cannot hide from your crystals (Crystal kit).", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    private static boolean blastProof(BlockPos p) {
        return MC.level.getBlockState(p).getBlock().getExplosionResistance() >= 600.0F;
    }

    /** A 1x1 hole: two blocks of air, a blast-proof floor and four blast-proof walls. */
    static boolean hole(BlockPos p) {
        if (!MC.level.getBlockState(p).canBeReplaced() || !MC.level.isEmptyBlock(p.above()) || !blastProof(p.below())) {
            return false;
        }
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (!blastProof(p.relative(d))) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null || MC.level == null || MC.gameMode == null || MC.screen != null) {
            return;
        }
        if (this.wait > 0) {
            this.wait--;
            return;
        }
        if (CombatUtil.busy()) {
            return;
        }
        Player enemy = CombatUtil.nearestEnemy(this.enemyRange.get());
        if (enemy == null) {
            return;
        }
        int r = this.around.get().intValue();
        BlockPos center = enemy.blockPosition();
        BlockPos mine = p.blockPosition();
        Vec3 eye = p.getEyePosition();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos h = center.offset(dx, dy, dz);
                    if (h.equals(mine) || h.equals(center) || !hole(h)) {
                        continue;
                    }
                    if (!MC.level.getEntities(null, new AABB(h)).isEmpty()) {
                        continue;
                    }
                    BlockPos floor = h.below();
                    Vec3 click = new Vec3(floor.getX() + 0.5, floor.getY() + 1.0, floor.getZ() + 0.5);
                    if (eye.distanceTo(click) > p.blockInteractionRange()) {
                        continue;
                    }
                    int obby = CombatUtil.hotbarOrRefill(s -> s.is(Items.OBSIDIAN));
                    if (obby < 0) {
                        return;
                    }
                    var inv = p.getInventory();
                    int prev = inv.getSelectedSlot();
                    inv.setSelectedSlot(obby);
                    if (MC.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, new BlockHitResult(click, Direction.UP, floor, false)).consumesAction()) {
                        p.swing(InteractionHand.MAIN_HAND);
                        CombatUtil.acted();
                        this.wait = this.delay.get().intValue();
                    }
                    if ((Boolean)this.switchBack.get()) {
                        inv.setSelectedSlot(prev);
                    }
                    return;
                }
            }
        }
    }
}
