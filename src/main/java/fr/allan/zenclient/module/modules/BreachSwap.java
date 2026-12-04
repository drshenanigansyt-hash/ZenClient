package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;

/**
 * Mace breach swap (attribute swap): you swing your sword, and in the same tick your Breach mace takes its place. In
 * 1.21.11 the server only refreshes your attack damage on its next tick, so that hit deals your sword's damage with the
 * mace's enchantments on top (Breach ignores armour, and a falling mace adds its smash bonus). Next tick you are back
 * on the sword. Only on sword hits on a fighter: axe hits (shield breaking) and mace hits are left alone.
 */
public class BreachSwap extends Module {
    private final Setting.Bool mobs = this.add(new Setting.Bool("Mobs", "Also on hostile mobs (monsters, the Practice dummy); never animals, villagers or pets", false));
    private final Setting.Bool anyMace = this.add(new Setting.Bool("Any mace", "Use a mace without Breach too (its smash bonus when you fall)", true));
    private int back = -1;

    public BreachSwap() {
        super("Breach Swap", "Your sword hit lands with your Breach mace swapped in the same tick: sword damage plus Breach (Mace kits).", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    private static int breach(ItemStack s) {
        if (!s.is(Items.MACE) || MC.level == null) {
            return -1;
        }
        var reg = MC.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        return EnchantmentHelper.getItemEnchantmentLevel(reg.getOrThrow(Enchantments.BREACH), s);
    }

    /** Called by the attack hook before the hit goes out: swaps the mace in so the hit carries it. */
    public void beforeAttack(Entity target) {
        LocalPlayer p = MC.player;
        if (!this.isActive() || p == null || !(target instanceof LivingEntity) || this.back >= 0) {
            return;
        }
        boolean fighter = target instanceof Player pl ? CombatUtil.enemy(pl) : (Boolean)this.mobs.get() && CombatUtil.hostile(target);
        String held = BuiltInRegistries.ITEM.getKey(p.getMainHandItem().getItem()).getPath();
        if (!fighter || !held.endsWith("_sword")) {
            return;
        }
        var inv = p.getInventory();
        int best = -1;
        int bestLevel = -1;
        for (int i = 0; i < 9; i++) {
            int level = breach(inv.getItem(i));
            if (level > bestLevel && (level > 0 || (Boolean)this.anyMace.get())) {
                bestLevel = level;
                best = i;
            }
        }
        if (best < 0) {
            return;
        }
        this.back = inv.getSelectedSlot();
        inv.setSelectedSlot(best); // MultiPlayerGameMode.attack sends this slot before the hit
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (this.back >= 0 && p != null) {
            p.getInventory().setSelectedSlot(this.back);
        }
        this.back = -1;
    }

    @Override
    public void onDisable() {
        this.onTick();
    }
}
