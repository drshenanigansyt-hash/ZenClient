package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Automates the piston method of breaking bedrock on the block your crosshair is on: place a piston against it, power
 * it with a redstone block so it extends into the bedrock, then mine the spot. Honest limits: breaking bedrock is a
 * version- and server-dependent exploit. On a vanilla / patched server it will not work no matter what, and the exact
 * timing varies between Minecraft versions; this runs the mechanical sequence players use, it is not magic. Survival
 * only (a creative dig would just break the piston), and server-visible. Needs a piston, a redstone block and a
 * netherite/diamond pickaxe in your hotbar. Off after a relaunch.
 */
public class BedrockBreaker extends Module {
    private final Setting.Number delay = this.add(new Setting.Number("Action delay", "Ticks between placing, powering and mining", 2.0, 1.0, 10.0));
    private final Setting.Bool sticky = this.add(new Setting.Bool("Allow sticky", "Use a sticky piston if that is what you have", true));
    private final Setting.Bool switchBack = this.add(new Setting.Bool("Switch back", "Return to the hotbar slot you had selected", true));

    private enum Stage { IDLE, POWER, MINE }

    private Stage stage = Stage.IDLE;
    private BlockPos target;
    private BlockPos piston;
    private int sinceAction;
    private int attempts;
    private int returnSlot = -1;
    private boolean noted;

    public BedrockBreaker() {
        super("Bedrock Breaker", "Breaks the bedrock you aim at with the piston method (needs a piston, a redstone block and a pickaxe). Version- and server-dependent.", Category.UTILITY);
        this.restoreOnLoad = false;
    }

    @Override
    public void onEnable() {
        this.reset();
        if (!this.noted) {
            this.noted = true;
            this.say(Lang.t("Aim at a bedrock block. This is the piston exploit: it does nothing on a server/version where it is patched."));
        }
    }

    @Override
    public void onDisable() {
        if (this.stage == Stage.MINE && MC.gameMode != null) {
            MC.gameMode.stopDestroyBlock();
        }
        if (this.returnSlot >= 0 && this.switchBack.get() && MC.player != null) {
            MC.player.getInventory().setSelectedSlot(this.returnSlot);
        }
        this.reset();
        this.returnSlot = -1;
    }

    private void reset() {
        this.stage = Stage.IDLE;
        this.target = null;
        this.piston = null;
        this.sinceAction = 0;
        this.attempts = 0;
    }

    private void say(String text) {
        if (MC.player != null) {
            MC.player.displayClientMessage(Component.literal("[Bedrock Breaker] " + text), false);
        }
    }

    private int pistonSlot(LocalPlayer me) {
        int slot = CombatUtil.hotbar(s -> s.is(Items.PISTON));
        if (slot < 0 && this.sticky.get()) {
            slot = CombatUtil.hotbar(s -> s.is(Items.STICKY_PISTON));
        }
        return slot;
    }

    private void select(LocalPlayer me, int slot) {
        if (me.getInventory().getSelectedSlot() != slot) {
            if (this.returnSlot < 0) {
                this.returnSlot = me.getInventory().getSelectedSlot();
            }
            me.getInventory().setSelectedSlot(slot);
        }
    }

    /** A block face to click so a block lands in `cell`: a solid neighbour of `cell`, nearest and in reach. */
    private BlockHitResult placeAt(LocalPlayer me, BlockPos cell, double reach) {
        BlockState at = MC.level.getBlockState(cell);
        if (!at.canBeReplaced()) {
            return null;
        }
        Vec3 eye = me.getEyePosition();
        BlockHitResult best = null;
        double bestDist = Double.MAX_VALUE;
        for (Direction d : Direction.values()) {
            BlockPos neighbour = cell.relative(d);
            if (MC.level.getBlockState(neighbour).blocksMotion()) {
                Direction face = d.getOpposite();
                Vec3 hitPoint = Vec3.atCenterOf(neighbour).add(face.getUnitVec3().scale(0.5));
                double dist = eye.distanceTo(hitPoint);
                if (dist <= reach && dist < bestDist) {
                    bestDist = dist;
                    best = new BlockHitResult(hitPoint, face, neighbour, false);
                }
            }
        }
        return best;
    }

    private void use(LocalPlayer me, BlockHitResult hit) {
        if (MC.gameMode.useItemOn(me, InteractionHand.MAIN_HAND, hit).consumesAction()) {
            me.swing(InteractionHand.MAIN_HAND);
        }
        this.sinceAction = 0;
    }

    @Override
    public void onTick() {
        LocalPlayer me = MC.player;
        if (me == null || MC.level == null || MC.gameMode == null) {
            return;
        }
        if (MC.gameMode.getPlayerMode() != GameType.SURVIVAL || MC.screen != null || CombatUtil.busy()) {
            if (this.stage != Stage.IDLE) {
                this.reset();
            }
            return;
        }

        double reach = me.blockInteractionRange();
        this.sinceAction++;

        if (this.stage == Stage.IDLE) {
            if (!(MC.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
                return;
            }
            BlockPos aim = hit.getBlockPos();
            if (!MC.level.getBlockState(aim).is(Blocks.BEDROCK)) {
                return;
            }
            // The piston goes in the cell between the bedrock and you, so it faces the bedrock when placed
            BlockPos cell = aim.relative(hit.getDirection());
            int slot = this.pistonSlot(me);
            BlockHitResult place = this.placeAt(me, cell, reach);
            if (slot < 0) {
                if (this.sinceAction > 40) {
                    this.say(Lang.t("Put a piston, a redstone block and a pickaxe in your hotbar."));
                    this.sinceAction = 0;
                }
                return;
            }
            if (place == null) {
                return;
            }
            this.target = aim.immutable();
            this.piston = cell.immutable();
            this.select(me, slot);
            this.use(me, place);
            this.stage = Stage.POWER;
            this.attempts = 0;
            return;
        }

        if (this.target == null || !MC.level.getBlockState(this.target).is(Blocks.BEDROCK) && this.stage != Stage.MINE) {
            this.finish(me, this.target != null && MC.level.getBlockState(this.target).isAir());
            return;
        }
        if (++this.attempts > 60) {
            this.finish(me, false);
            return;
        }
        if (this.sinceAction < this.delay.get().intValue()) {
            return;
        }

        switch (this.stage) {
            case POWER -> {
                int slot = CombatUtil.hotbar(s -> s.is(Items.REDSTONE_BLOCK));
                if (slot < 0) {
                    this.say(Lang.t("No redstone block in the hotbar to power the piston."));
                    this.finish(me, false);
                    return;
                }
                // Power the piston from above so it extends toward the bedrock
                BlockPos powerCell = this.piston.above();
                BlockHitResult place = this.placeAt(me, powerCell, reach);
                if (place == null) {
                    place = this.placeAt(me, this.piston.below(), reach);
                }
                if (place == null) {
                    this.finish(me, false);
                    return;
                }
                this.select(me, slot);
                this.use(me, place);
                this.stage = Stage.MINE;
            }
            case MINE -> {
                int pick = CombatUtil.hotbar(s -> s.is(Items.NETHERITE_PICKAXE) || s.is(Items.DIAMOND_PICKAXE));
                if (pick < 0) {
                    this.say(Lang.t("No pickaxe in the hotbar."));
                    this.finish(me, false);
                    return;
                }
                this.select(me, pick);
                if (MC.level.getBlockState(this.target).isAir()) {
                    this.finish(me, true);
                    return;
                }
                Direction face = MC.hitResult instanceof BlockHitResult h ? h.getDirection() : Direction.UP;
                MC.gameMode.startDestroyBlock(this.target, face);
                MC.gameMode.continueDestroyBlock(this.target, face);
                me.swing(InteractionHand.MAIN_HAND);
                this.sinceAction = 0;
            }
            default -> this.reset();
        }
    }

    private void finish(LocalPlayer me, boolean broke) {
        if (this.stage == Stage.MINE) {
            MC.gameMode.stopDestroyBlock();
        }
        if (broke) {
            this.say(Lang.t("Bedrock broken."));
        }
        if (this.returnSlot >= 0 && this.switchBack.get()) {
            me.getInventory().setSelectedSlot(this.returnSlot);
            this.returnSlot = -1;
        }
        this.reset();
    }

    @Override
    public String info() {
        return this.stage == Stage.IDLE ? "" : this.stage.name().toLowerCase();
    }
}
