package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Stun web (UHC / mace tech): the moment you stun someone, a cobweb goes under their feet so they can't walk out of the
 * follow-up. Two stuns count: an axe hit on a raised shield (it is disabled for 5 seconds, by you or Shield Breaker) and a
 * mace smash from a fall. The web goes down within "Window" ticks of the hit, one web per stun.
 */
public class StunWeb extends Module {
    private final Setting.Number range = this.add(new Setting.Number("Range", "Reach to the enemy's feet, in blocks", 4.0, 2.0, 5.0));
    private final Setting.Number window = this.add(new Setting.Number("Window", "Ticks after the stun to place the web", 10.0, 2.0, 40.0));
    private final Setting.Bool shields = this.add(new Setting.Bool("After shield break", "Web after your axe disables a shield", true));
    private final Setting.Bool maces = this.add(new Setting.Bool("After mace smash", "Web after a mace hit from a fall of 1.5+ blocks", true));
    private final Setting.Bool mobs = this.add(new Setting.Bool("Mobs", "Also hostile mobs (the Practice dummy)", false));
    private final Setting.Bool switchBack = this.add(new Setting.Bool("Switch back", "Go back to the slot you held", true));
    private LivingEntity target;
    private int left;

    public StunWeb() {
        super("Stun Web", "A cobweb lands under the enemy right after you disable their shield or mace-smash them, so they can't walk away (UHC / mace tech).", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    /** Called right after one of your attacks goes out (any module or your own click). */
    public void afterAttack(Entity hit) {
        LocalPlayer me = MC.player;
        if (!this.isActive() || me == null || !(hit instanceof LivingEntity victim)) {
            return;
        }
        boolean valid = victim instanceof Player p ? CombatUtil.enemy(p) : this.mobs.get() && CombatUtil.hostile(victim);
        if (!valid) {
            return;
        }
        boolean shieldBreak = this.shields.get() && victim instanceof Player p && p.isBlocking() && me.getMainHandItem().is(ItemTags.AXES)
            && ShieldBreaker.facing(p, me);
        boolean smash = this.maces.get() && me.getMainHandItem().is(Items.MACE) && me.fallDistance >= 1.5;
        if (shieldBreak || smash) {
            this.target = victim;
            this.left = this.window.get().intValue();
        }
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (this.target == null || p == null || MC.level == null || MC.gameMode == null || MC.screen != null) {
            return;
        }
        if (this.left-- <= 0 || !this.target.isAlive()) {
            this.target = null;
            return;
        }
        if (CombatUtil.busy()) {
            return;
        }
        BlockPos feet = this.target.blockPosition();
        if (MC.level.getBlockState(feet).is(Blocks.COBWEB)) {
            this.target = null;
            return;
        }
        BlockPos below = feet.below();
        if (!MC.level.getBlockState(feet).canBeReplaced() || MC.level.getBlockState(below).canBeReplaced()
            || feet.equals(p.blockPosition()) || feet.equals(p.blockPosition().above())) {
            return;
        }
        Vec3 hit = new Vec3(below.getX() + 0.5, below.getY() + 1.0, below.getZ() + 0.5);
        if (p.getEyePosition().distanceTo(hit) > this.range.get()) {
            return;
        }
        int web = CombatUtil.hotbarOrRefill(s -> s.is(Items.COBWEB));
        if (web < 0) {
            return;
        }
        var inv = p.getInventory();
        int prev = inv.getSelectedSlot();
        inv.setSelectedSlot(web);
        if (MC.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, new BlockHitResult(hit, Direction.UP, below, false)).consumesAction()) {
            p.swing(InteractionHand.MAIN_HAND);
            CombatUtil.acted();
            this.target = null;
        }
        if (this.switchBack.get()) {
            inv.setSelectedSlot(prev);
        }
    }
}
