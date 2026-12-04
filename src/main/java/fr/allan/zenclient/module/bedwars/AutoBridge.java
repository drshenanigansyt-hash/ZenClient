package fr.allan.zenclient.module.bedwars;

import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Places blocks under your feet as you walk off an edge, so you bridge just by walking (and tower by holding jump).
 * It clicks against a neighbouring block exactly like a normal right click; it does not turn your head or hide anything,
 * so the server sees blocks placed without you looking at them and anticheats (Grim included) flag it.
 */
public class AutoBridge extends BwModule {
    private final Setting.Bool switchBlocks = this.add(new Setting.Bool("Switch to blocks", "Pick a block stack from your hotbar when your hand holds something else", true));
    private final Setting.Bool tower = this.add(new Setting.Bool("Tower", "Hold jump while standing still to build straight up", true));
    private final Setting.Bool sneakOnly = this.add(new Setting.Bool("Only while sneaking", "Only bridge while you hold sneak", false));
    private final Setting.Number perTick = this.add(new Setting.Number("Blocks per tick", "How many blocks it may place each tick (2 keeps up with sprinting)", 1.0, 1.0, 3.0));
    private boolean warned;

    public AutoBridge() {
        super("Auto Bridge", "Places blocks under you as you walk off edges, so you bridge just by walking. Anticheats flag it.");
        this.restoreOnLoad = false;
    }

    /** A block worth bridging with: a full cube that is not a bed, TNT or something that falls or does something when placed. */
    static boolean bridgeBlock(ItemStack s) {
        if (!(s.getItem() instanceof BlockItem bi)) {
            return false;
        }
        Block b = bi.getBlock();
        if (b == Blocks.TNT || b instanceof net.minecraft.world.level.block.BedBlock || b instanceof net.minecraft.world.level.block.FallingBlock) {
            return false;
        }
        return b.defaultBlockState().isCollisionShapeFullBlock(MC.level, BlockPos.ZERO);
    }

    private boolean selectBlocks(LocalPlayer p) {
        if (bridgeBlock(p.getMainHandItem())) {
            return true;
        }
        if (!(Boolean)this.switchBlocks.get()) {
            return false;
        }
        Inventory inv = p.getInventory();
        int best = -1;
        for (int i = 0; i < 9; i++) {
            ItemStack s = inv.getItem(i);
            if (bridgeBlock(s) && (best < 0 || s.getCount() > inv.getItem(best).getCount())) {
                best = i;
            }
        }
        if (best < 0) {
            if (!this.warned) {
                this.warned = true;
                Bedwars.notify(Lang.t("Auto Bridge"), Lang.t("No blocks in your hotbar"), 0xFFFFB03D);
            }
            return false;
        }
        inv.setSelectedSlot(best);
        return true;
    }

    /** Places at pos by clicking a solid neighbour; true when it went through. */
    private boolean place(LocalPlayer p, BlockPos pos) {
        BlockState here = MC.level.getBlockState(pos);
        if (!here.canBeReplaced() || p.getBoundingBox().intersects(new net.minecraft.world.phys.AABB(pos))) {
            return false; // already solid, or it would go inside you
        }
        for (Direction d : new Direction[]{Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
            BlockPos n = pos.relative(d);
            BlockState ns = MC.level.getBlockState(n);
            if (ns.canBeReplaced()) {
                continue;
            }
            Direction face = d.getOpposite();
            Vec3 hit = Vec3.atCenterOf(n).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
            InteractionResult r = MC.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, new BlockHitResult(hit, face, n, false));
            if (r.consumesAction()) {
                p.swing(InteractionHand.MAIN_HAND);
                return true;
            }
        }
        return false;
    }

    /** No neighbour to click against (a diagonal gap): fill one of the side blocks first, which then supports the target. */
    private boolean bridgeGap(LocalPlayer p, BlockPos pos) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos side = pos.relative(d);
            if (MC.level.getBlockState(side).canBeReplaced() && this.place(p, side)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null || MC.level == null || MC.gameMode == null || MC.screen != null || p.isSpectator() || p.getAbilities().flying) {
            return;
        }
        if ((Boolean)this.sneakOnly.get() && !p.isShiftKeyDown()) {
            return;
        }
        var mv = p.input.getMoveVector();
        boolean moving = mv.x != 0.0F || mv.y != 0.0F;
        boolean towering = (Boolean)this.tower.get() && p.input.keyPresses.jump() && !moving;
        if (!moving && !towering) {
            return;
        }
        // the block under your feet now, and the one you are about to step onto
        Vec3 pos = p.position();
        Vec3 v = p.getDeltaMovement();
        BlockPos under = BlockPos.containing(pos.x, pos.y - 0.5, pos.z);
        BlockPos ahead = BlockPos.containing(pos.x + v.x * 2.0, pos.y - 0.5, pos.z + v.z * 2.0);
        if (towering) {
            under = BlockPos.containing(pos.x, Math.floor(pos.y) - 1.0, pos.z);
        }
        boolean needUnder = MC.level.getBlockState(under).canBeReplaced();
        boolean needAhead = !ahead.equals(under) && MC.level.getBlockState(ahead).canBeReplaced() && !towering;
        if (!needUnder && !needAhead || !this.selectBlocks(p)) {
            return;
        }
        this.warned = false;
        int budget = this.perTick.get().intValue();
        if (needUnder && budget > 0 && (this.place(p, under) || this.bridgeGap(p, under))) {
            budget--;
        }
        if (needAhead && budget > 0 && bridgeBlock(p.getMainHandItem())) {
            if (!this.place(p, ahead)) {
                this.bridgeGap(p, ahead);
            }
        }
    }
}
