import com.mojang.brigadier.StringReader;
import fr.allan.zenclient.module.modules.KitGiver;
import net.minecraft.commands.arguments.item.ItemParser;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.world.inventory.SlotRanges;

/** Every item of every kit must parse with Minecraft's own /item parser (ids, enchantments, potions) into a valid slot. */
public class KitGiverTest {
    public static void main(String[] args) throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        HolderLookup.Provider lookup = VanillaRegistries.createLookup();
        ItemParser parser = new ItemParser(lookup);
        int fails = 0;
        for (KitGiver.Kit kit : KitGiver.Kit.values()) {
            int items = 0;
            int enchanted = 0;
            java.util.Set<String> used = new java.util.HashSet<>();
            for (String[] slot : KitGiver.slots(kit)) {
                if (SlotRanges.nameToIds(slot[0]) == null) {
                    System.out.println("FAIL " + kit + ": no slot called " + slot[0]);
                    fails++;
                }
                if (!used.add(slot[0])) {
                    System.out.println("FAIL " + kit + ": slot " + slot[0] + " used twice");
                    fails++;
                }
                try {
                    ItemParser.ItemResult r = parser.parse(new StringReader(slot[1]));
                    int count = Integer.parseInt(slot[2]);
                    int max = r.item().value().getDefaultMaxStackSize();
                    if (count > max) {
                        System.out.println("FAIL " + kit + ": " + count + " x " + slot[1] + " (stacks to " + max + ")");
                        fails++;
                    }
                    var e = r.components().get(DataComponents.ENCHANTMENTS);
                    if (e != null && e.isPresent()) {
                        enchanted++;
                    }
                    items++;
                } catch (Exception e) {
                    System.out.println("FAIL " + kit + ": " + slot[1] + " -> " + e.getMessage());
                    fails++;
                }
            }
            System.out.println("ok   " + kit + ": " + items + " slots, " + enchanted + " enchanted");
        }
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
