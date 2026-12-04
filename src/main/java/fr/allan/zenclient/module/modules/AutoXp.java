package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;

/**
 * Repairs Mending armour in the gaps of a fight: XP bottles at your feet while a piece is worn down, as soon as nobody
 * is close and you are not being hit, fast (crystal players throw several a tick), stopping the moment an enemy closes
 * in or you take a hit. Healing comes first: below the heal line it leaves the hands to Auto Pot / Auto Eat.
 */
public class AutoXp extends Module {
    private final Setting.Number below = this.add(new Setting.Number("Repair below", "Start when a Mending armour piece is under this durability, in %", 70.0, 10.0, 99.0));
    private final Setting.Number safe = this.add(new Setting.Number("Safe distance", "Only while no enemy is closer than this, in blocks", 8.0, 0.0, 32.0));
    private final Setting.Number perTick = this.add(new Setting.Number("Bottles per tick", "How fast to throw", 2.0, 1.0, 5.0));
    private final Setting.Number minHealth = this.add(new Setting.Number("Min health", "Leave the hands to healing under this much health", 8.0, 0.0, 20.0));
    private boolean repairing;
    private int calm;

    public AutoXp() {
        super("Auto XP", "Throws XP bottles at your feet to repair Mending armour when it is worn down and nobody is close (SMP kit).", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    private static boolean mending(ItemStack s) {
        var reg = MC.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        return EnchantmentHelper.getItemEnchantmentLevel(reg.getOrThrow(Enchantments.MENDING), s) > 0;
    }

    /** The lowest durability left among worn Mending pieces, in % (100 when none needs it). */
    private static double lowest(LocalPlayer p) {
        double low = 100.0;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack s = p.getItemBySlot(slot);
            if (s.isDamageableItem() && s.getMaxDamage() > 0 && mending(s)) {
                low = Math.min(low, 100.0 * (s.getMaxDamage() - s.getDamageValue()) / s.getMaxDamage());
            }
        }
        return low;
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null || MC.level == null || MC.screen != null) {
            return;
        }
        // a hit or an enemy close resets the calm: wait a moment before throwing again
        boolean threat = p.hurtTime > 0 || this.safe.get() > 0.0 && CombatUtil.threatNear(this.safe.get());
        this.calm = threat ? 0 : this.calm + 1;
        double low = lowest(p);
        this.repairing = this.repairing ? low < 99.0 : low < this.below.get();
        if (!this.repairing || this.calm < 5 || p.getHealth() < this.minHealth.get() || !p.onGround() || CombatUtil.busy()) {
            return;
        }
        int slot = CombatUtil.hotbarOrRefill(s -> s.is(Items.EXPERIENCE_BOTTLE));
        if (slot < 0) {
            return;
        }
        int n = Math.min(this.perTick.get().intValue(), p.getInventory().getItem(slot).getCount());
        for (int i = 0; i < n; i++) {
            CombatUtil.useDown(slot, i == n - 1);
        }
    }
}
