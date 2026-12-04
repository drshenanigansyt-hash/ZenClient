package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.config.Safety;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.duel.Fighter;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Insane Crystals: manual crystal PvP at full speed. Everything happens on your crosshair (no head turns, no aiming for
 * you):
 * - Optimizer: a crystal you hit vanishes on your screen at once, so the next one can go on the same block without
 *   waiting for the server's "removed" packet (what crystal-optimizer mods do). Not when your hit cannot break it
 *   (Weakness without Strength and a weak item).
 * - Place delay: crystals place every tick while you hold use (vanilla waits 4 ticks between two right-clicks).
 * - Auto break: a crystal under your crosshair is hit the tick it appears.
 * - Auto place: a crystal goes on the obsidian / bedrock under your crosshair while you hold crystals.
 * Auto break skips crystals whose blast would hurt you more than Max self damage or leave you under Min health
 * (Safeguards master switch).
 */
public class InsaneCrystals extends Module {
    private final Setting.Bool optimizer = this.add(new Setting.Bool("Optimizer", "A crystal you hit vanishes on your screen at once, so the next one goes on the same block right away", true));
    private final Setting.Number placeDelay = this.add(new Setting.Number("Place delay", "Ticks between two crystal right-clicks (vanilla: 4)", 0.0, 0.0, 4.0));
    private final Setting.Bool autoBreak = this.add(new Setting.Bool("Auto break", "Hits a crystal under your crosshair the tick it appears", true));
    private final Setting.Bool autoPlace = this.add(new Setting.Bool("Auto place", "Places a crystal on the obsidian or bedrock under your crosshair while you hold crystals", true));
    private final Setting.Bool needEnemy = this.add(new Setting.Bool("Only in a fight", "Auto break / place only with an enemy within 12 blocks", true));
    private final Setting.Bool mobs = this.add(new Setting.Bool("Mobs", "Hostile mobs (monsters, the Practice dummy) count as a fight; never animals, villagers or pets", true));
    private final Setting.Number maxSelf = this.add(new Setting.Number("Max self damage", "Auto break skips a crystal that would hurt you more than this (Safeguards)", 8.0, 0.0, 36.0));
    private final Setting.Number minHealth = this.add(new Setting.Number("Min health", "Auto break never leaves you under this much health (Safeguards; absorption counts)", 4.0, 0.0, 20.0));
    private long lastBreakTick = -1;
    private int lastBroken = -1;

    public InsaneCrystals() {
        super("Insane Crystals", "Manual crystal PvP at full speed: instant break on your screen, no place delay, auto break and place on your crosshair.", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    private static boolean holdsCrystal(LocalPlayer p) {
        return p.getMainHandItem().is(Items.END_CRYSTAL) || p.getOffhandItem().is(Items.END_CRYSTAL);
    }

    /** Whether your hit does damage at all (Weakness can bring it to 0, and then the crystal stays). */
    private static boolean hitBreaks(LocalPlayer p) {
        return !p.hasEffect(MobEffects.WEAKNESS) || p.getAttributeValue(Attributes.ATTACK_DAMAGE) > 0.0;
    }

    /** The right-click delay to use after this click, or -1 to leave vanilla's. Called by MinecraftMixin. */
    public int placeDelay() {
        LocalPlayer p = MC.player;
        return this.isActive() && p != null && holdsCrystal(p) ? this.placeDelay.get().intValue() : -1;
    }

    /** Called right after every attack you send (MultiPlayerGameModeMixin, TAIL). */
    public void afterAttack(Entity target) {
        LocalPlayer p = MC.player;
        if (this.isActive() && (Boolean)this.optimizer.get() && target instanceof EndCrystal && p != null && MC.level != null && hitBreaks(p)) {
            MC.level.removeEntity(target.getId(), Entity.RemovalReason.KILLED);
        }
    }

    private boolean safeToBreak(LocalPlayer p, Vec3 at) {
        if (!Safety.isOn()) {
            return true;
        }
        Fighter self = CrystalAura.fighter(p);
        float dmg = CrystalAura.damage(p, self, at, true);
        return dmg <= this.maxSelf.get() && p.getHealth() + p.getAbsorptionAmount() - dmg >= this.minHealth.get();
    }

    private boolean fight() {
        return !(Boolean)this.needEnemy.get() || CombatUtil.nearestTarget(12.0, (Boolean)this.mobs.get()) != null;
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null || MC.level == null || MC.gameMode == null || MC.screen != null || p.isSpectator() || p.isUsingItem() || !this.fight()) {
            return;
        }
        long now = MC.level.getGameTime();
        // break first: the crystal under the crosshair, once (the server answers with its removal)
        if ((Boolean)this.autoBreak.get() && MC.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof EndCrystal c && c.isAlive()
            && hitBreaks(p) && !(c.getId() == this.lastBroken && now - this.lastBreakTick < 4) && this.safeToBreak(p, c.position())) {
            MC.gameMode.attack(p, c);
            p.swing(InteractionHand.MAIN_HAND);
            this.lastBroken = c.getId();
            this.lastBreakTick = now;
            return; // the optimizer cleared it: the place goes next tick, on the block now under the crosshair
        }
        if (!(Boolean)this.autoPlace.get() || !holdsCrystal(p) || !(MC.hitResult instanceof BlockHitResult bh) || bh.getType() != BlockHitResult.Type.BLOCK) {
            return;
        }
        BlockPos base = bh.getBlockPos();
        var state = MC.level.getBlockState(base);
        if (!state.is(Blocks.OBSIDIAN) && !state.is(Blocks.BEDROCK)) {
            return;
        }
        BlockPos above = base.above();
        if (!MC.level.isEmptyBlock(above)
            || !MC.level.getEntities(null, new AABB(above.getX(), above.getY(), above.getZ(), above.getX() + 1.0, above.getY() + 2.0, above.getZ() + 1.0)).isEmpty()) {
            return; // vanilla would refuse: no room, or something stands there (a crystal not yet broken)
        }
        InteractionHand hand = p.getMainHandItem().is(Items.END_CRYSTAL) ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        if (MC.gameMode.useItemOn(p, hand, bh).consumesAction()) {
            p.swing(hand);
        }
    }
}
