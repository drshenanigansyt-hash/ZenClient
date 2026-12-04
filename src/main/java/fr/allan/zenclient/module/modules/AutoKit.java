package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.config.Profiles;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Looks at your inventory, works out which PvP kit you are holding (Spear Mace, Mace, Crystal, UHC, SMP, Sword) and loads
 * the matching "Kit ..." config. It waits until the same kit is seen twice in a row (a second apart), so picking up one
 * stray item does not flip configs, and an empty or unknown inventory keeps the current one.
 */
public class AutoKit extends Module {
    private final Setting.Bool announce = this.add(new Setting.Bool("Announce", "Say in chat which kit config was loaded", true));
    private String applied = "";
    private String seen = "";
    private long ticks;

    public AutoKit() {
        super("Auto Kit", "Sees which PvP kit is in your inventory (Sword, Crystal, Mace, Spear Mace, SMP, UHC) and loads its config by itself.", Category.UTILITY);
    }

    private static boolean has(List<ItemStack> items, java.util.function.Predicate<ItemStack> p) {
        for (ItemStack s : items) {
            if (!s.isEmpty() && p.test(s)) {
                return true;
            }
        }
        return false;
    }

    private static String path(ItemStack s) {
        return BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
    }

    /** The kit config these items belong to, or "" when they do not look like any kit. */
    public static String classify(List<ItemStack> items) {
        boolean mace = has(items, s -> s.is(Items.MACE));
        boolean spear = has(items, s -> path(s).endsWith("_spear"));
        boolean crystal = has(items, s -> s.is(Items.END_CRYSTAL) || s.is(Items.RESPAWN_ANCHOR));
        boolean totem = has(items, s -> s.is(Items.TOTEM_OF_UNDYING));
        boolean webs = has(items, s -> s.is(Items.COBWEB));
        boolean water = has(items, s -> s.is(Items.WATER_BUCKET));
        boolean bow = has(items, s -> s.is(Items.BOW) || s.is(Items.CROSSBOW));
        boolean splash = has(items, s -> s.is(Items.SPLASH_POTION) || s.is(Items.POTION));
        boolean shield = has(items, s -> s.is(Items.SHIELD));
        boolean axe = has(items, s -> path(s).endsWith("_axe"));
        boolean sword = has(items, s -> path(s).endsWith("_sword"));
        boolean gapple = has(items, s -> s.is(Items.GOLDEN_APPLE) || s.is(Items.ENCHANTED_GOLDEN_APPLE));
        boolean pearl = has(items, s -> s.is(Items.ENDER_PEARL));
        if (mace) {
            return spear ? "Kit Spear Mace" : "Kit Mace";
        }
        if (crystal) {
            return "Kit Crystal";
        }
        if (!totem && (webs || water) && (bow || webs && water)) {
            return "Kit UHC"; // UHC: webs, water and bows, never totems
        }
        if (splash || totem && (shield || axe)) {
            return "Kit SMP";
        }
        if (sword && !totem && !gapple && !pearl && !shield && !bow) {
            return "Kit Sword"; // the sword kit is a sword and armour, nothing else
        }
        return "";
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null || ++this.ticks % 20L != 0L) {
            return;
        }
        List<ItemStack> items = new ArrayList<>();
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            items.add(inv.getItem(i));
        }
        String kit = classify(items);
        if (kit.isEmpty()) {
            this.seen = "";
            return; // dead, empty or a lobby inventory: keep what is loaded
        }
        if (!kit.equals(this.seen)) {
            this.seen = kit; // wait for a second look
            return;
        }
        if (kit.equals(this.applied)) {
            return;
        }
        this.applied = kit;
        boolean ok = Profiles.load(kit);
        if ((Boolean)this.announce.get()) {
            p.displayClientMessage(Component.literal("[ZenClient] " + (ok
                ? Lang.f("%s detected: its config is loaded", kit.replace("Kit ", ""))
                : Lang.f("%s detected, but the config \"%s\" is missing", kit.replace("Kit ", ""), kit))), false);
        }
    }

    @Override
    public void onReload() {
        // new world or server: look again from scratch
        this.applied = "";
        this.seen = "";
    }
}
