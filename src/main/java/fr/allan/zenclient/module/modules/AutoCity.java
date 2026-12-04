package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.config.Safety;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.duel.Fighter;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Crystal PvP "city": an enemy in a hole or a surround is safe from crystals until one of the walls at their feet is
 * gone. This mines that wall with your pickaxe (obsidian only: bedrock cannot be mined), puts a crystal into the gap,
 * right against their legs, and pops it. It skips the gap when the blast would hurt you more than "Max self damage".
 */
public class AutoCity extends Module {
    private final Setting.Number enemyRange = this.add(new Setting.Number("Enemy range", "Only with the enemy this close, in blocks", 5.0, 2.0, 6.0));
    private final Setting.Number maxSelf = this.add(new Setting.Number("Max self damage", "Skip a gap whose crystal would hurt you more than this", 8.0, 0.0, 20.0));
    private final Setting.Bool switchBack = this.add(new Setting.Bool("Switch back", "Go back to the slot you held", true));

    private enum Stage { IDLE, MINE, CRYSTAL, BREAK }

    private Stage stage = Stage.IDLE;
    private Player enemy;
    private BlockPos wall;
    private int age;
    private int prev = -1;

    public AutoCity() {
        super("Auto City", "Mines a wall of the enemy's hole or surround and crystals them through the gap (Crystal kit).", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    private static boolean surrounded(BlockPos feet) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (MC.level.getBlockState(feet.relative(d)).getBlock().getExplosionResistance() < 600.0F) {
                return false;
            }
        }
        return true;
    }

    /** The obsidian wall to mine: in reach, with obsidian or bedrock under it (for the crystal) and room above it. */
    private BlockPos pickWall(LocalPlayer me, BlockPos feet) {
        Fighter self = CrystalAura.fighter(me);
        Vec3 eye = me.getEyePosition();
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos w = feet.relative(d);
            var floor = MC.level.getBlockState(w.below());
            if (!MC.level.getBlockState(w).is(Blocks.OBSIDIAN) || !(floor.is(Blocks.OBSIDIAN) || floor.is(Blocks.BEDROCK))
                || !MC.level.isEmptyBlock(w.above())) {
                continue;
            }
            double dist = eye.distanceTo(Vec3.atCenterOf(w));
            if (dist > me.blockInteractionRange() || w.equals(me.blockPosition()) || w.equals(me.blockPosition().below())) {
                continue;
            }
            Vec3 boom = new Vec3(w.getX() + 0.5, w.getY(), w.getZ() + 0.5);
            float toSelf = CrystalAura.damage(me, self, boom, true);
            if (Safety.isOn() && (toSelf > this.maxSelf.get() || toSelf >= me.getHealth() + me.getAbsorptionAmount() - 1.0F)) {
                continue;
            }
            if (dist < bestDist) {
                bestDist = dist;
                best = w;
            }
        }
        return best;
    }

    private void reset(LocalPlayer me) {
        if (this.stage == Stage.MINE && MC.gameMode != null) {
            MC.gameMode.stopDestroyBlock();
        }
        if (me != null && (Boolean)this.switchBack.get() && this.prev >= 0) {
            me.getInventory().setSelectedSlot(this.prev);
        }
        this.stage = Stage.IDLE;
        this.enemy = null;
        this.wall = null;
        this.prev = -1;
    }

    @Override
    public void onTick() {
        LocalPlayer me = MC.player;
        if (me == null || MC.level == null || MC.gameMode == null) {
            return;
        }
        if (this.stage == Stage.IDLE) {
            if (MC.screen != null || CombatUtil.busy()) {
                return;
            }
            Player e = CombatUtil.nearestEnemy(this.enemyRange.get());
            if (e == null || !e.onGround() || !surrounded(e.blockPosition())) {
                return;
            }
            BlockPos w = this.pickWall(me, e.blockPosition());
            int pick = CombatUtil.hotbar(s -> s.is(Items.NETHERITE_PICKAXE) || s.is(Items.DIAMOND_PICKAXE));
            if (w == null || pick < 0 || CombatUtil.hotbar(s -> s.is(Items.END_CRYSTAL)) < 0) {
                return;
            }
            this.enemy = e;
            this.wall = w;
            this.prev = me.getInventory().getSelectedSlot();
            me.getInventory().setSelectedSlot(pick);
            MC.gameMode.startDestroyBlock(w, Direction.UP);
            this.stage = Stage.MINE;
            this.age = 0;
            return;
        }
        this.age++;
        if (this.enemy == null || !this.enemy.isAlive() || this.enemy.distanceTo(me) > this.enemyRange.get() + 2.0 || MC.screen != null || this.age > 200) {
            this.reset(me);
            return;
        }
        switch (this.stage) {
            case MINE -> {
                if (MC.level.getBlockState(this.wall).isAir()) {
                    this.stage = Stage.CRYSTAL;
                } else if (!this.surroundsEnemy()) {
                    this.reset(me); // they moved out: stop mining
                } else {
                    MC.gameMode.continueDestroyBlock(this.wall, Direction.UP);
                    me.swing(InteractionHand.MAIN_HAND);
                }
            }
            case CRYSTAL -> {
                int crystal = CombatUtil.hotbar(s -> s.is(Items.END_CRYSTAL));
                if (crystal < 0) {
                    this.reset(me);
                    return;
                }
                me.getInventory().setSelectedSlot(crystal);
                BlockPos floor = this.wall.below();
                MC.gameMode.useItemOn(me, InteractionHand.MAIN_HAND, new BlockHitResult(new Vec3(floor.getX() + 0.5, floor.getY() + 1.0, floor.getZ() + 0.5), Direction.UP, floor, false));
                me.swing(InteractionHand.MAIN_HAND);
                this.stage = Stage.BREAK;
                this.age = 180; // 20 ticks to see the crystal
            }
            case BREAK -> {
                for (EndCrystal c : MC.level.getEntitiesOfClass(EndCrystal.class, new AABB(this.wall).inflate(0.5))) {
                    if (c.isAlive()) {
                        MC.gameMode.attack(me, c);
                        me.swing(InteractionHand.MAIN_HAND);
                        this.reset(me);
                        return;
                    }
                }
            }
            default -> this.reset(me);
        }
    }

    /** The wall we mine is still next to the enemy's feet. */
    private boolean surroundsEnemy() {
        BlockPos feet = this.enemy.blockPosition();
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (feet.relative(d).equals(this.wall)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void onDisable() {
        this.reset(MC.player);
    }
}
