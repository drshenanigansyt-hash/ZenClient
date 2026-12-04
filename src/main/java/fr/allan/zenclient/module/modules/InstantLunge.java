package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.PiercingWeapon;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;

/**
 * Instant lunge (spear tech): a Lunge spear dashes you forward when it stabs. Swapping to it, stabbing and swapping back
 * all in one tick gives the dash with no time spent holding the spear: you shoot in with your mace / sword already in
 * hand. Runs from its key in Controls ("Instant lunge"), /zen lunge, or (Auto) by itself when an enemy is 4 to 9 blocks
 * ahead of you. The dash needs food (more than 3 drumsticks), like vanilla's.
 */
public class InstantLunge extends Module {
    private static InstantLunge instance;
    private final Setting.Bool auto = this.add(new Setting.Bool("Auto", "Lunge by itself at an enemy 4 to 9 blocks ahead of you", true));
    private final Setting.Number cooldown = this.add(new Setting.Number("Cooldown", "Auto: seconds between two lunges", 3.0, 0.5, 20.0));
    private final Setting.Bool mobs = this.add(new Setting.Bool("Mobs", "Auto: also hostile mobs (monsters, the Practice dummy); never animals, villagers or pets", false));
    private long last;

    public InstantLunge() {
        super("Instant Lunge", "Swaps to your Lunge spear, stabs and swaps back in one tick: the dash with your mace already in hand (Spear Mace tech).", Category.COMBAT);
        this.restoreOnLoad = false;
        instance = this;
    }

    public static InstantLunge get() {
        return instance;
    }

    private static int lungeSpear(LocalPlayer p) {
        var reg = MC.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        var lunge = reg.getOrThrow(Enchantments.LUNGE);
        int best = -1;
        for (int i = 0; i < 9; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.has(DataComponents.PIERCING_WEAPON) && EnchantmentHelper.getItemEnchantmentLevel(lunge, s) > 0) {
                best = i;
            }
        }
        return best;
    }

    /** Lunges now. Returns false (with a reason when {@code tell}) when it cannot. */
    public boolean lunge(boolean tell) {
        LocalPlayer p = MC.player;
        if (p == null || MC.level == null || MC.gameMode == null) {
            return false;
        }
        int spear = lungeSpear(p);
        if (spear < 0 || !p.getFoodData().hasEnoughFood() && !p.getAbilities().mayfly) {
            if (tell) {
                p.displayClientMessage(net.minecraft.network.chat.Component.literal("[ZenClient] "
                    + fr.allan.zenclient.util.Lang.t(spear < 0 ? "Instant lunge needs a spear with Lunge in your hotbar" : "Instant lunge needs more food (vanilla's lunge does)")), true);
            }
            return false;
        }
        var inv = p.getInventory();
        int held = inv.getSelectedSlot();
        inv.setSelectedSlot(spear);
        PiercingWeapon weapon = inv.getItem(spear).get(DataComponents.PIERCING_WEAPON);
        MC.gameMode.piercingAttack(weapon); // sends the spear slot, stabs, and dashes (lungeForwardMaybe)
        p.swing(InteractionHand.MAIN_HAND);
        inv.setSelectedSlot(held); // same tick: the mace / sword is back in hand
        CombatUtil.acted();
        this.last = System.currentTimeMillis();
        return true;
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null || !(Boolean)this.auto.get() || MC.screen != null || !p.onGround() || CombatUtil.busy()
            || System.currentTimeMillis() - this.last < this.cooldown.get() * 1000.0) {
            return;
        }
        LivingEntity t = CombatUtil.nearestTarget(9.0, (Boolean)this.mobs.get());
        if (t == null || p.distanceTo(t) < 4.0 || !p.hasLineOfSight(t)) {
            return;
        }
        Vec3 look = p.getViewVector(1.0F).multiply(1.0, 0.0, 1.0).normalize();
        Vec3 to = t.position().subtract(p.position()).multiply(1.0, 0.0, 1.0).normalize();
        if (look.dot(to) > 0.96) { // facing them (within ~15 degrees): the dash goes where you look
            this.lunge(false);
        }
    }
}
