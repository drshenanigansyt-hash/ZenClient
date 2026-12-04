package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.config.Profiles;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;

/**
 * Gives you a full PvP kit (Sword, Crystal, Mace, Spear Mace, SMP, UHC) laid out like the real thing: weapon first,
 * totem in the offhand, armour worn, the rest in the hotbar and inventory. It uses vanilla commands (/clear and
 * /item replace), so it works in singleplayer (run on your own world's server, cheats or not) and on servers where you
 * are op; anywhere else the server just refuses. Optionally loads the matching "Kit ..." config too.
 */
public class KitGiver extends Module {
    public enum Kit {
        SWORD("Sword"), CRYSTAL("Crystal"), MACE("Mace"), SPEAR_MACE("Spear Mace"), SMP("SMP"), UHC("UHC");

        public final String label;

        Kit(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return this.label;
        }
    }

    private final Setting.Choice<Kit> kit = this.add(new Setting.Choice<>("Kit", "Which kit Give kit hands out", Kit.SMP));
    private final Setting.Bool clear = this.add(new Setting.Bool("Clear first", "Empty your inventory before giving the kit", true));
    private final Setting.Bool loadConfig = this.add(new Setting.Bool("Load config", "Also load the matching Kit config", true));
    private final Setting.Action give = this.add(new Setting.Action("Give kit", "Give the chosen kit now", () -> this.give(this.kit.get())));

    public KitGiver() {
        super("Kit Giver", "Gives you a full Sword, Crystal, Mace, Spear Mace, SMP or UHC kit (singleplayer, or servers where you are op).", Category.TRAINING);
        this.restoreOnLoad = false; // never hand a kit out by itself when the game starts
    }

    // ------------------------------------------------------------------ the kits (1.21.11 item syntax)

    private static String ench(String item, String enchants) {
        return "minecraft:" + item + "[minecraft:enchantments={" + enchants + "}]";
    }

    private static String potion(String kind, String potion) {
        return "minecraft:" + kind + "[minecraft:potion_contents={potion:\"minecraft:" + potion + "\"}]";
    }

    private static final String P4 = "protection:4,unbreaking:3,mending:1";

    /** Netherite armour, Protection IV (Blast Protection IV leggings for crystal). */
    private static void netherite(List<String[]> s, boolean blastLegs) {
        s.add(new String[]{"armor.head", ench("netherite_helmet", P4), "1"});
        s.add(new String[]{"armor.chest", ench("netherite_chestplate", P4), "1"});
        s.add(new String[]{"armor.legs", ench("netherite_leggings", blastLegs ? "blast_protection:4,unbreaking:3,mending:1" : P4), "1"});
        s.add(new String[]{"armor.feet", ench("netherite_boots", P4 + ",feather_falling:4"), "1"});
    }

    private static void diamond(List<String[]> s, int prot) {
        String e = "protection:" + prot + ",unbreaking:3";
        s.add(new String[]{"armor.head", ench("diamond_helmet", e), "1"});
        s.add(new String[]{"armor.chest", ench("diamond_chestplate", e), "1"});
        s.add(new String[]{"armor.legs", ench("diamond_leggings", e), "1"});
        s.add(new String[]{"armor.feet", ench("diamond_boots", e), "1"});
    }

    /** Slot, item, count for each kit. Slots are /item replace slot names. */
    public static List<String[]> slots(Kit kit) {
        List<String[]> s = new ArrayList<>();
        switch (kit) {
            case SWORD -> {
                diamond(s, 3);
                s.add(new String[]{"hotbar.0", ench("diamond_sword", "sharpness:3,unbreaking:3"), "1"});
            }
            case CRYSTAL -> {
                netherite(s, true);
                s.add(new String[]{"weapon.offhand", "minecraft:totem_of_undying", "1"});
                s.add(new String[]{"hotbar.0", ench("netherite_sword", "sharpness:5,unbreaking:3,mending:1"), "1"});
                s.add(new String[]{"hotbar.1", "minecraft:end_crystal", "64"});
                s.add(new String[]{"hotbar.2", "minecraft:obsidian", "64"});
                s.add(new String[]{"hotbar.3", "minecraft:respawn_anchor", "64"});
                s.add(new String[]{"hotbar.4", "minecraft:glowstone", "64"});
                s.add(new String[]{"hotbar.5", "minecraft:golden_apple", "64"});
                s.add(new String[]{"hotbar.6", "minecraft:ender_pearl", "16"});
                s.add(new String[]{"hotbar.7", "minecraft:experience_bottle", "64"});
                s.add(new String[]{"hotbar.8", "minecraft:totem_of_undying", "1"});
                s.add(new String[]{"inventory.0", ench("netherite_pickaxe", "efficiency:5,unbreaking:3,mending:1"), "1"});
                for (int i = 1; i <= 6; i++) {
                    s.add(new String[]{"inventory." + i, "minecraft:totem_of_undying", "1"});
                }
                s.add(new String[]{"inventory.9", "minecraft:end_crystal", "64"});
                s.add(new String[]{"inventory.10", "minecraft:obsidian", "64"});
                s.add(new String[]{"inventory.11", "minecraft:experience_bottle", "64"});
                s.add(new String[]{"inventory.12", "minecraft:glowstone", "64"});
                s.add(new String[]{"inventory.13", "minecraft:ender_pearl", "16"});
            }
            case MACE, SPEAR_MACE -> {
                netherite(s, false);
                s.add(new String[]{"weapon.offhand", "minecraft:totem_of_undying", "1"});
                s.add(new String[]{"hotbar.0", ench("netherite_sword", "sharpness:5,unbreaking:3,mending:1"), "1"});
                s.add(new String[]{"hotbar.1", ench("mace", "density:5,wind_burst:1,unbreaking:3,mending:1"), "1"});
                s.add(new String[]{"hotbar.2", "minecraft:wind_charge", "64"});
                s.add(new String[]{"hotbar.3", ench("netherite_axe", "sharpness:5,unbreaking:3,mending:1"), "1"});
                s.add(new String[]{"hotbar.4", ench("shield", "unbreaking:3,mending:1"), "1"});
                s.add(new String[]{"hotbar.5", "minecraft:golden_apple", "16"});
                s.add(new String[]{"hotbar.6", "minecraft:ender_pearl", "16"});
                s.add(new String[]{"hotbar.7", kit == Kit.SPEAR_MACE ? ench("netherite_spear", "lunge:3,unbreaking:3,mending:1") : ench("mace", "breach:4,unbreaking:3,mending:1"), "1"});
                s.add(new String[]{"hotbar.8", "minecraft:totem_of_undying", "1"});
                for (int i = 0; i < 4; i++) {
                    s.add(new String[]{"inventory." + i, "minecraft:totem_of_undying", "1"});
                }
                s.add(new String[]{"inventory.9", "minecraft:wind_charge", "64"});
                s.add(new String[]{"inventory.10", "minecraft:ender_pearl", "16"});
            }
            case SMP -> {
                netherite(s, false);
                s.add(new String[]{"weapon.offhand", "minecraft:totem_of_undying", "1"});
                s.add(new String[]{"hotbar.0", ench("netherite_sword", "sharpness:5,unbreaking:3,mending:1"), "1"});
                s.add(new String[]{"hotbar.1", ench("netherite_axe", "sharpness:5,unbreaking:3,mending:1"), "1"});
                s.add(new String[]{"hotbar.2", ench("shield", "unbreaking:3,mending:1"), "1"});
                s.add(new String[]{"hotbar.3", "minecraft:golden_apple", "32"});
                s.add(new String[]{"hotbar.4", "minecraft:ender_pearl", "16"});
                s.add(new String[]{"hotbar.5", potion("splash_potion", "strong_healing"), "1"});
                s.add(new String[]{"hotbar.6", potion("splash_potion", "strong_healing"), "1"});
                s.add(new String[]{"hotbar.7", "minecraft:experience_bottle", "64"});
                s.add(new String[]{"hotbar.8", "minecraft:totem_of_undying", "1"});
                for (int i = 0; i < 3; i++) {
                    s.add(new String[]{"inventory." + i, "minecraft:totem_of_undying", "1"});
                }
                for (int i = 3; i < 9; i++) {
                    s.add(new String[]{"inventory." + i, potion("splash_potion", "strong_healing"), "1"});
                }
                s.add(new String[]{"inventory.9", potion("splash_potion", "strong_strength"), "1"});
                s.add(new String[]{"inventory.10", potion("splash_potion", "strong_strength"), "1"});
                s.add(new String[]{"inventory.11", potion("splash_potion", "strong_swiftness"), "1"});
                s.add(new String[]{"inventory.12", potion("splash_potion", "strong_swiftness"), "1"});
                s.add(new String[]{"inventory.13", potion("splash_potion", "long_fire_resistance"), "1"});
                s.add(new String[]{"inventory.14", "minecraft:experience_bottle", "64"});
                s.add(new String[]{"inventory.15", "minecraft:golden_apple", "32"});
            }
            case UHC -> {
                diamond(s, 2);
                s.add(new String[]{"weapon.offhand", ench("shield", "unbreaking:3"), "1"});
                s.add(new String[]{"hotbar.0", ench("diamond_sword", "sharpness:3,unbreaking:3"), "1"});
                s.add(new String[]{"hotbar.1", ench("diamond_axe", "sharpness:1,unbreaking:3"), "1"});
                s.add(new String[]{"hotbar.2", ench("bow", "power:3,unbreaking:3"), "1"});
                s.add(new String[]{"hotbar.3", ench("crossbow", "piercing:1,unbreaking:3"), "1"});
                s.add(new String[]{"hotbar.4", "minecraft:water_bucket", "1"});
                s.add(new String[]{"hotbar.5", "minecraft:golden_apple", "12"});
                s.add(new String[]{"hotbar.6", "minecraft:cobweb", "8"});
                s.add(new String[]{"hotbar.7", "minecraft:lava_bucket", "1"});
                s.add(new String[]{"hotbar.8", "minecraft:oak_planks", "64"});
                s.add(new String[]{"inventory.0", "minecraft:arrow", "64"});
                s.add(new String[]{"inventory.1", "minecraft:water_bucket", "1"});
                s.add(new String[]{"inventory.2", "minecraft:lava_bucket", "1"});
                s.add(new String[]{"inventory.3", "minecraft:cobblestone", "64"});
                s.add(new String[]{"inventory.4", ench("diamond_pickaxe", "efficiency:3,unbreaking:3"), "1"});
                s.add(new String[]{"inventory.5", "minecraft:cooked_beef", "32"});
            }
        }
        return s;
    }

    /** The commands that give {@code kit} to {@code player}, without the leading slash. */
    public static List<String> commands(Kit kit, String player, boolean clear) {
        List<String> out = new ArrayList<>();
        if (clear) {
            out.add("clear " + player);
        }
        for (String[] slot : slots(kit)) {
            out.add("item replace entity " + player + " " + slot[0] + " with " + slot[1] + " " + slot[2]);
        }
        return out;
    }

    public static Kit byName(String text) {
        String q = text.toLowerCase(Locale.ROOT).replace(" ", "").replace("_", "");
        for (Kit k : Kit.values()) {
            if (k.label.toLowerCase(Locale.ROOT).replace(" ", "").equals(q)) {
                return k;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ giving

    public void give(Kit k) {
        if (MC.player == null) {
            return;
        }
        String name = MC.player.getName().getString();
        List<String> cmds = commands(k, name, (Boolean)this.clear.get());
        IntegratedServer server = MC.getSingleplayerServer();
        if (server != null) {
            // your own world: run them on its server, whatever the cheats setting
            server.execute(() -> {
                int failed = 0;
                for (String c : cmds) {
                    try {
                        server.getCommands().getDispatcher().execute(c, server.createCommandSourceStack().withSuppressedOutput());
                    } catch (Exception e) {
                        failed++;
                        org.slf4j.LoggerFactory.getLogger("ZenClient").warn("[ZenClient] Kit Giver: '{}' failed: {}", c, e.getMessage());
                    }
                }
                int f = failed;
                MC.execute(() -> this.done(k, f));
            });
        } else {
            for (String c : cmds) {
                MC.player.connection.sendCommand(c);
            }
            this.say(Lang.f("%s kit sent to the server (it only works if you are op here)", k.label));
            this.loadConfig(k);
        }
    }

    private void done(Kit k, int failed) {
        this.say(failed == 0 ? Lang.f("%s kit given", k.label) : Lang.f("%s kit given, but %d item(s) failed (see the game log)", k.label, failed));
        this.loadConfig(k);
    }

    private void loadConfig(Kit k) {
        if ((Boolean)this.loadConfig.get()) {
            Profiles.load("Kit " + k.label);
        }
    }

    private void say(String text) {
        if (MC.player != null) {
            MC.player.displayClientMessage(Component.literal("[ZenClient] " + text), false);
        }
    }

    @Override
    public void onEnable() {
        // switching it on is the same as pressing Give kit: hand it out, then turn back off
        this.give(this.kit.get());
        this.setActive(false);
    }
}
