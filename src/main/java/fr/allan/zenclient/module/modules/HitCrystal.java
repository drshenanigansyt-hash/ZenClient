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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The hit-crystal combo of crystal PvP: right after you hit a player with your weapon, a crystal goes down by their
 * feet and pops while they are still in their hurt time (obsidian first when there is nothing to put it on), then you
 * are back on your weapon. It only follows your own hits (unlike Crystal Aura, it never starts a fight), and it skips any
 * spot that would hurt you more than "Max self damage" (Crystal Aura's damage estimate, armour and blast protection
 * included).
 */
public class HitCrystal extends Module {
    private final Setting.Number minDamage = this.add(new Setting.Number("Min damage", "Only spots that deal at least this much to them", 4.0, 0.0, 30.0));
    private final Setting.Number maxSelf = this.add(new Setting.Number("Max self damage", "Skip spots that would hurt you more than this", 6.0, 0.0, 20.0));
    private final Setting.Bool obsidian = this.add(new Setting.Bool("Place obsidian", "Put obsidian down first when there is no obsidian or bedrock to use", true));
    private final Setting.Bool mobs = this.add(new Setting.Bool("Mobs", "Also after hits on hostile mobs (monsters, the Practice dummy); never animals, villagers or pets", false));
    private final Setting.Bool switchBack = this.add(new Setting.Bool("Switch back", "Back to your weapon when the combo is done", true));

    private enum Stage { IDLE, OBSIDIAN, CRYSTAL, BREAK }

    private Stage stage = Stage.IDLE;
    private LivingEntity victim;
    private BlockPos base;
    private int age;
    private int weapon = -1;

    public HitCrystal() {
        super("Hit Crystal", "After your hit on a player, places a crystal by their feet and pops it at once (obsidian first if needed). Crystal kit.", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    /** Called by the attack hook (MultiPlayerGameModeMixin) for every hit you make. */
    public void onAttack(Entity target) {
        if (!this.isActive() || this.stage != Stage.IDLE || !(target instanceof LivingEntity living) || target instanceof EndCrystal) {
            return;
        }
        boolean ok = target instanceof Player p ? CombatUtil.enemy(p) : (Boolean)this.mobs.get() && CombatUtil.hostile(target);
        LocalPlayer me = MC.player;
        if (!ok || me == null || me.getMainHandItem().is(Items.END_CRYSTAL)) {
            return;
        }
        this.victim = living;
        this.weapon = me.getInventory().getSelectedSlot();
        this.age = 0;
        this.stage = Stage.CRYSTAL;
    }

    /** Starts the crystal combo on {@code victim} now, whatever started it (Double Pop uses this right after a totem pop). */
    public boolean arm(LivingEntity victim) {
        LocalPlayer me = MC.player;
        if (this.stage != Stage.IDLE || me == null || victim == null || !victim.isAlive()) {
            return false;
        }
        this.victim = victim;
        this.weapon = me.getInventory().getSelectedSlot();
        this.age = 0;
        this.stage = Stage.CRYSTAL;
        return true;
    }

    public boolean busy() {
        return this.stage != Stage.IDLE;
    }

    private float selfDamageOk(LocalPlayer me, Vec3 at, Fighter self) {
        float toSelf = CrystalAura.damage(me, self, at, true);
        if (!Safety.isOn()) {
            return toSelf;
        }
        return toSelf > this.maxSelf.get() || toSelf >= me.getHealth() + me.getAbsorptionAmount() - 1.0F ? -1.0F : toSelf;
    }

    /** The best obsidian / bedrock top next to the victim to put a crystal on, or null. */
    private BlockPos bestBase(LocalPlayer me) {
        Fighter foe = CrystalAura.fighter(this.victim);
        Fighter self = CrystalAura.fighter(me);
        Vec3 eye = me.getEyePosition();
        double reach = me.blockInteractionRange();
        BlockPos feet = this.victim.blockPosition();
        BlockPos best = null;
        float bestScore = -1.0E9F;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int dy = -1; dy <= 0; dy++) {
                    BlockPos p = feet.offset(dx, dy - 1, dz);
                    BlockState s = MC.level.getBlockState(p);
                    if (!s.is(Blocks.OBSIDIAN) && !s.is(Blocks.BEDROCK) || !MC.level.isEmptyBlock(p.above())) {
                        continue;
                    }
                    Vec3 top = new Vec3(p.getX() + 0.5, p.getY() + 1.0, p.getZ() + 0.5);
                    AABB room = new AABB(p.getX(), p.getY() + 1.0, p.getZ(), p.getX() + 1.0, p.getY() + 3.0, p.getZ() + 1.0);
                    if (eye.distanceTo(top) > reach || !MC.level.getEntities((Entity)null, room).isEmpty()) {
                        continue;
                    }
                    float toThem = CrystalAura.damage(this.victim, foe, top, true);
                    float toMe = this.selfDamageOk(me, top, self);
                    if (toThem < this.minDamage.get() || toMe < 0.0F) {
                        continue;
                    }
                    float score = toThem - toMe;
                    if (score > bestScore) {
                        bestScore = score;
                        best = p.immutable();
                    }
                }
            }
        }
        return best;
    }

    /** An air block next to the victim's feet with solid ground under it, where obsidian can go. */
    private BlockPos obsidianSpot(LocalPlayer me) {
        BlockPos feet = this.victim.blockPosition();
        Vec3 eye = me.getEyePosition();
        Fighter self = CrystalAura.fighter(me);
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos spot = feet.relative(d).below();
            BlockPos under = spot.below();
            if (MC.level.getBlockState(spot).canBeReplaced() && !MC.level.getBlockState(under).canBeReplaced()
                && MC.level.isEmptyBlock(spot.above()) && MC.level.isEmptyBlock(spot.above(2))
                && eye.distanceTo(Vec3.atCenterOf(spot)) <= me.blockInteractionRange()
                && !spot.above().equals(me.blockPosition())
                && this.selfDamageOk(me, new Vec3(spot.getX() + 0.5, spot.getY() + 1.0, spot.getZ() + 0.5), self) >= 0.0F) {
                return spot;
            }
        }
        return null;
    }

    private void finish(LocalPlayer me) {
        if (me != null && (Boolean)this.switchBack.get() && this.weapon >= 0) {
            me.getInventory().setSelectedSlot(this.weapon);
        }
        this.stage = Stage.IDLE;
        this.victim = null;
        this.base = null;
        this.weapon = -1;
    }

    @Override
    public void onTick() {
        LocalPlayer me = MC.player;
        if (this.stage == Stage.IDLE) {
            return;
        }
        if (me == null || MC.level == null || MC.gameMode == null || this.victim == null || !this.victim.isAlive() || ++this.age > 12
            || MC.screen != null || me.isUsingItem()) {
            this.finish(me);
            return;
        }
        var inv = me.getInventory();
        switch (this.stage) {
            case CRYSTAL -> {
                this.base = this.bestBase(me);
                if (this.base == null) {
                    BlockPos spot = (Boolean)this.obsidian.get() ? this.obsidianSpot(me) : null;
                    int obby = spot == null ? -1 : CombatUtil.hotbar(s -> s.is(Items.OBSIDIAN));
                    if (obby < 0) {
                        this.finish(me);
                        return;
                    }
                    inv.setSelectedSlot(obby);
                    BlockPos under = spot.below();
                    MC.gameMode.useItemOn(me, InteractionHand.MAIN_HAND, new BlockHitResult(new Vec3(under.getX() + 0.5, under.getY() + 1.0, under.getZ() + 0.5), Direction.UP, under, false));
                    me.swing(InteractionHand.MAIN_HAND);
                    return; // next tick the obsidian is there: crystal on it
                }
                int crystal = CombatUtil.hotbar(s -> s.is(Items.END_CRYSTAL));
                if (crystal < 0) {
                    this.finish(me);
                    return;
                }
                inv.setSelectedSlot(crystal);
                Vec3 hit = new Vec3(this.base.getX() + 0.5, this.base.getY() + 1.0, this.base.getZ() + 0.5);
                MC.gameMode.useItemOn(me, InteractionHand.MAIN_HAND, new BlockHitResult(hit, Direction.UP, this.base, false));
                me.swing(InteractionHand.MAIN_HAND);
                this.stage = Stage.BREAK;
            }
            case BREAK -> {
                // the crystal shows up once the server has it (a tick or two with ping): hit it straight away
                AABB at = new AABB(this.base.above()).inflate(0.5);
                for (EndCrystal c : MC.level.getEntitiesOfClass(EndCrystal.class, at)) {
                    if (c.isAlive() && me.getEyePosition().distanceTo(c.position()) <= me.entityInteractionRange() + 0.5) {
                        MC.gameMode.attack(me, c);
                        me.swing(InteractionHand.MAIN_HAND);
                        this.finish(me);
                        return;
                    }
                }
            }
            default -> this.finish(me);
        }
    }

    @Override
    public void onDisable() {
        this.finish(MC.player);
    }
}
