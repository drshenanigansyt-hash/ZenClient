package fr.allan.zenclient.util;

import it.unimi.dsi.fastutil.objects.Object2IntMap.Entry;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

public final class Gear {
    private Gear() {
    }

    public static int level(ItemStack stack, ResourceKey<Enchantment> key) {
        if (stack.isEmpty()) {
            return 0;
        }

        for (Entry<Holder<Enchantment>> e : stack.getEnchantments().entrySet()) {
            if (((Holder)e.getKey()).is(key)) {
                return e.getIntValue();
            }
        }

        return 0;
    }

    public static int usesLeft(ItemStack stack) {
        return stack.isDamageableItem() ? stack.getMaxDamage() - stack.getDamageValue() : Integer.MAX_VALUE;
    }
}
