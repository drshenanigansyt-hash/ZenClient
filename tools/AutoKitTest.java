import fr.allan.zenclient.module.modules.AutoKit;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Real kit inventories (tier-test style) must each be recognised as their own kit. */
public class AutoKitTest {
    static int fails;

    static void check(String want, Item... items) {
        List<ItemStack> inv = new ArrayList<>();
        for (Item i : items) {
            inv.add(new ItemStack(i));
        }
        String got = AutoKit.classify(inv);
        System.out.println((got.equals(want) ? "ok   " : "FAIL ") + (want.isEmpty() ? "(nothing)" : want) + " <- got " + (got.isEmpty() ? "(nothing)" : got));
        if (!got.equals(want)) {
            fails++;
        }
    }

    public static void main(String[] args) {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        check("Kit Sword", Items.DIAMOND_SWORD, Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS);
        check("Kit Crystal", Items.NETHERITE_SWORD, Items.END_CRYSTAL, Items.OBSIDIAN, Items.RESPAWN_ANCHOR, Items.GLOWSTONE, Items.TOTEM_OF_UNDYING,
            Items.ENCHANTED_GOLDEN_APPLE, Items.ENDER_PEARL, Items.EXPERIENCE_BOTTLE);
        check("Kit Mace", Items.MACE, Items.WIND_CHARGE, Items.NETHERITE_SWORD, Items.NETHERITE_AXE, Items.SHIELD, Items.TOTEM_OF_UNDYING, Items.ENDER_PEARL, Items.GOLDEN_APPLE);
        check("Kit Spear Mace", Items.MACE, Items.NETHERITE_SPEAR, Items.WIND_CHARGE, Items.TOTEM_OF_UNDYING, Items.ENDER_PEARL);
        check("Kit SMP", Items.NETHERITE_SWORD, Items.NETHERITE_AXE, Items.SHIELD, Items.TOTEM_OF_UNDYING, Items.GOLDEN_APPLE, Items.ENDER_PEARL,
            Items.SPLASH_POTION, Items.EXPERIENCE_BOTTLE);
        check("Kit UHC", Items.DIAMOND_SWORD, Items.DIAMOND_AXE, Items.BOW, Items.CROSSBOW, Items.GOLDEN_APPLE, Items.COBWEB, Items.WATER_BUCKET,
            Items.LAVA_BUCKET, Items.OAK_PLANKS, Items.SHIELD);
        check("", Items.COMPASS, Items.PAPER); // a lobby: keep the current config
        check("");                             // dead / empty inventory
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
