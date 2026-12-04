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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Safe anchor (crystal tech): an anchor's blast hurts whoever it can "see". Put a glowstone block on your side of a
 * charged anchor and the blast cannot reach you, while it still hits the enemy on the other side. Anchor Aura waits for
 * this block before it detonates, and any charged anchor next to you (your own manual ones too) gets one.
 */
public class SafeAnchor extends Module {
    private final Setting.Number range = this.add(new Setting.Number("Range", "Shield charged anchors this close to you, in blocks", 5.0, 2.0, 6.0));
    private final Setting.Bool switchBack = this.add(new Setting.Bool("Switch back", "Go back to the slot you held", true));

    public SafeAnchor() {
        super("Safe Anchor", "Puts a glowstone block between you and a charged anchor so its blast hits them, not you (Crystal tech).", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    /** The block on your side of the anchor that blocks its blast from you, or null when there is none to use. */
    static BlockPos shieldSpot(LocalPlayer me, BlockPos anchor) {
        Vec3 d = me.position().subtract(Vec3.atCenterOf(anchor));
        Direction dir = Math.abs(d.x) > Math.abs(d.z) ? (d.x > 0 ? Direction.EAST : Direction.WEST) : (d.z > 0 ? Direction.SOUTH : Direction.NORTH);
        BlockPos spot = anchor.relative(dir);
        if (spot.equals(me.blockPosition()) || spot.equals(me.blockPosition().above())) {
            return null; // you are right against it: no room for a block in between
        }
        return spot;
    }

    /**
     * Makes sure the anchor is shielded before it goes off. Returns true when it placed the block now (so the detonation
     * waits a tick), false when the anchor is already shielded or cannot be.
     */
    public boolean shieldFirst(LocalPlayer me, BlockPos anchor) {
        if (!this.isActive() || MC.level == null || MC.gameMode == null) {
            return false;
        }
        BlockPos spot = shieldSpot(me, anchor);
        if (spot == null || !MC.level.getBlockState(spot).canBeReplaced() || !MC.level.getEntities(null, new AABB(spot)).isEmpty()) {
            return false; // nothing to do (already a block there, or no room)
        }
        int glow = CombatUtil.hotbar(s -> s.is(Items.GLOWSTONE));
        if (glow < 0) {
            return false;
        }
        // click a solid face next to the spot, never the anchor (glowstone on an anchor charges it instead)
        BlockHitResult click = null;
        for (Direction from : Direction.values()) {
            BlockPos n = spot.relative(from);
            if (n.equals(anchor) || from == Direction.UP || MC.level.getBlockState(n).canBeReplaced()) {
                continue;
            }
            Direction face = from.getOpposite();
            Vec3 hit = Vec3.atCenterOf(n).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
            if (me.getEyePosition().distanceTo(hit) <= me.blockInteractionRange()) {
                click = new BlockHitResult(hit, face, n, false);
                break;
            }
        }
        if (click == null) {
            return false;
        }
        var inv = me.getInventory();
        int prev = inv.getSelectedSlot();
        inv.setSelectedSlot(glow);
        boolean placed = MC.gameMode.useItemOn(me, InteractionHand.MAIN_HAND, click).consumesAction();
        if (placed) {
            me.swing(InteractionHand.MAIN_HAND);
            CombatUtil.acted();
        }
        if ((Boolean)this.switchBack.get()) {
            inv.setSelectedSlot(prev);
        }
        return placed;
    }

    @Override
    public void onTick() {
        LocalPlayer me = MC.player;
        if (me == null || MC.level == null || MC.screen != null || CombatUtil.busy()) {
            return;
        }
        int r = (int)Math.ceil(this.range.get());
        BlockPos at = me.blockPosition();
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-r, -2, -r), at.offset(r, 2, r))) {
            var s = MC.level.getBlockState(p);
            if (s.is(Blocks.RESPAWN_ANCHOR) && s.getValue(RespawnAnchorBlock.CHARGE) > 0
                && Vec3.atCenterOf(p).distanceTo(me.position()) <= this.range.get() && this.shieldFirst(me, p.immutable())) {
                return; // one block a tick
            }
        }
    }
}
