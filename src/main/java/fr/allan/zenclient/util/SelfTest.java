package fr.allan.zenclient.util;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fr.allan.zenclient.config.KitConfigs;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.module.modules.AntiBot;
import fr.allan.zenclient.setting.Setting;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * "/zen selftest": checks state and logic only and reports PASS / FAIL / SKIP lines. It never attacks, places, swaps
 * or sends anything (it only reads the inventory and the loaded players, and loads each setting's own saved value back).
 */
public final class SelfTest {
    private static final Minecraft MC = Minecraft.getInstance();

    private SelfTest() {
    }

    private interface Check {
        void run(List<String> out) throws Exception;
    }

    public static List<String> run() {
        List<String> out = new ArrayList<>();
        Map<String, Check> checks = new java.util.LinkedHashMap<>();
        checks.put("Module names", SelfTest::moduleNames);
        checks.put("Setting round-trip", SelfTest::roundTrip);
        checks.put("French names", SelfTest::french);
        checks.put("Player filters", SelfTest::playerFilters);
        checks.put("Nearest target", SelfTest::nearestTarget);
        checks.put("Hotbar finders", SelfTest::hotbar);
        checks.put("info() calls", SelfTest::infoCalls);
        checks.put("Kit configs", SelfTest::kits);
        for (Map.Entry<String, Check> c : checks.entrySet()) {
            try {
                c.getValue().run(out);
            } catch (Throwable t) {
                out.add("FAIL " + c.getKey() + ": threw " + t);
            }
        }
        long fails = out.stream().filter(s -> s.startsWith("FAIL")).count();
        out.add((fails == 0 ? "PASS" : "FAIL") + " summary: " + fails + " failed check line(s)");
        return out;
    }

    private static void moduleNames(List<String> out) {
        Set<String> seen = new HashSet<>();
        int bad = 0;
        for (Module m : Modules.ALL) {
            if (m.name == null || m.name.isEmpty() || !seen.add(m.name)) {
                out.add("FAIL Module names: empty or duplicate name '" + m.name + "'");
                bad++;
            }
            Set<String> own = new HashSet<>();
            for (Setting<?> s : m.settings) {
                if (!own.add(s.name)) {
                    out.add("FAIL Module names: " + m.name + " has two settings named '" + s.name + "'");
                    bad++;
                }
            }
        }
        if (bad == 0) {
            out.add("PASS Module names: " + Modules.ALL.size() + " modules, all names unique, no repeated setting names");
        }
    }

    private static void roundTrip(List<String> out) {
        int checked = 0;
        int bad = 0;
        for (Module m : Modules.ALL) {
            for (Setting<?> s : m.settings) {
                if (!s.persistent()) {
                    continue;
                }
                try {
                    JsonElement a = s.save();
                    s.load(a);
                    JsonElement b = s.save();
                    checked++;
                    if (a == null ? b != null : !a.equals(b)) {
                        if (bad++ < 10) {
                            out.add("FAIL Setting round-trip: " + m.name + " / " + s.name + ": " + a + " -> " + b);
                        }
                    }
                } catch (Throwable t) {
                    if (bad++ < 10) {
                        out.add("FAIL Setting round-trip: " + m.name + " / " + s.name + " threw " + t);
                    }
                }
            }
        }
        if (bad == 0) {
            out.add("PASS Setting round-trip: " + checked + " settings save -> load -> save unchanged");
        } else if (bad > 10) {
            out.add("FAIL Setting round-trip: " + bad + " in total (first 10 shown)");
        }
    }

    private static void french(List<String> out) {
        List<String> missing = new ArrayList<>();
        int total = 0;
        for (Module m : Modules.ALL) {
            String[] texts = {m.name, m.description};
            for (String t : texts) {
                total++;
                if (!Lang.hasFrench(t)) {
                    missing.add(m.name + ": " + shorten(t));
                }
            }
            for (Setting<?> s : m.settings) {
                for (String t : new String[]{s.name, s.description}) {
                    total++;
                    if (!Lang.hasFrench(t)) {
                        missing.add(m.name + " / " + s.name + ": " + shorten(t));
                    }
                }
            }
        }
        if (missing.isEmpty()) {
            out.add("PASS French names: all " + total + " module/setting texts have a French entry");
            return;
        }
        out.add("FAIL French names: " + missing.size() + " of " + total + " texts have no French entry (first 10):");
        for (int i = 0; i < Math.min(10, missing.size()); i++) {
            out.add("  missing: " + missing.get(i));
        }
    }

    private static String shorten(String s) {
        return s == null ? "null" : (s.length() > 60 ? s.substring(0, 57) + "..." : s);
    }

    private static void playerFilters(List<String> out) {
        if (MC.level == null || MC.player == null) {
            out.add("SKIP Player filters: not in a world");
            return;
        }
        int players = 0;
        int enemies = 0;
        int rejected = 0;
        int bots = 0;
        int mismatch = 0;
        for (Player p : MC.level.players()) {
            if (p == MC.player) {
                String why = CombatUtil.whyNot(p);
                if (CombatUtil.enemy(p) || why == null) {
                    out.add("FAIL Player filters: you count as an enemy of yourself");
                    mismatch++;
                }
                continue;
            }
            players++;
            boolean enemy = CombatUtil.enemy(p);
            String why = CombatUtil.whyNot(p);
            boolean filtered = AntiBot.filtered(p);
            if (enemy) {
                enemies++;
            } else {
                rejected++;
            }
            if (filtered) {
                bots++;
            }
            if (enemy != (why == null)) {
                mismatch++;
                out.add("FAIL Player filters: " + p.getName().getString() + " enemy()=" + enemy + " but whyNot()=" + why);
            }
            if (enemy && filtered) {
                mismatch++;
                out.add("FAIL Player filters: " + p.getName().getString() + " is an enemy although Anti Bot filters it");
            }
        }
        out.add((mismatch == 0 ? "PASS" : "FAIL") + " Player filters: " + players + " other players, " + enemies + " enemies, "
            + rejected + " rejected, " + bots + " filtered by Anti Bot");
    }

    private static void nearestTarget(List<String> out) {
        if (MC.level == null || MC.player == null) {
            out.add("SKIP Nearest target: not in a world");
            return;
        }
        Mob dummy = null;
        for (Mob m : MC.level.getEntitiesOfClass(Mob.class, MC.player.getBoundingBox().inflate(16.0))) {
            if (m.isAlive() && m.hasCustomName() && "ZC Dummy".equals(m.getCustomName().getString()) && m.distanceTo(MC.player) <= 16.0F
                && (dummy == null || m.distanceTo(MC.player) < dummy.distanceTo(MC.player))) {
                dummy = m;
            }
        }
        if (dummy == null) {
            out.add("SKIP Nearest target: no Practice dummy (ZC Dummy) within 16 blocks");
            return;
        }
        var found = CombatUtil.nearestTarget(16.0, true);
        if (found == null) {
            out.add("FAIL Nearest target: the ZC Dummy is " + String.format("%.1f", dummy.distanceTo(MC.player)) + " blocks away but nearestTarget(16, mobs) found nothing");
        } else if (found == dummy || found.distanceTo(MC.player) <= dummy.distanceTo(MC.player)) {
            out.add("PASS Nearest target: returned " + found.getName().getString() + (found == dummy ? " (the dummy)" : " (something closer than the dummy)"));
        } else {
            out.add("FAIL Nearest target: returned " + found.getName().getString() + ", farther than the dummy");
        }
    }

    private static void hotbar(List<String> out) {
        if (MC.player == null) {
            out.add("SKIP Hotbar finders: not in a world");
            return;
        }
        Map<String, Item> items = new java.util.LinkedHashMap<>();
        items.put("totem", Items.TOTEM_OF_UNDYING);
        items.put("crystal", Items.END_CRYSTAL);
        items.put("pearl", Items.ENDER_PEARL);
        items.put("web", Items.COBWEB);
        items.put("mace", Items.MACE);
        int bad = 0;
        StringBuilder found = new StringBuilder();
        for (Map.Entry<String, Item> e : items.entrySet()) {
            Item item = e.getValue();
            Predicate<ItemStack> wanted = s -> s.is(item);
            int expectFirst = -1;
            int expectCount = 0;
            for (int i = 0; i < 9; i++) {
                if (MC.player.getInventory().getItem(i).is(item)) {
                    expectCount++;
                    if (expectFirst < 0) {
                        expectFirst = i;
                    }
                }
            }
            int slot = CombatUtil.hotbar(wanted);
            int count = CombatUtil.hotbarCount(wanted);
            if (slot != expectFirst || count != expectCount) {
                bad++;
                out.add("FAIL Hotbar finders: " + e.getKey() + " finder says slot " + slot + " x" + count + ", inventory has slot " + expectFirst + " x" + expectCount);
            }
            if (slot >= 0) {
                found.append(' ').append(e.getKey()).append('@').append(slot + 1);
            }
        }
        if (bad == 0) {
            out.add("PASS Hotbar finders: consistent with the inventory (found:" + (found.length() == 0 ? " none" : found) + ")");
        }
    }

    private static void infoCalls(List<String> out) {
        int bad = 0;
        long slowest = 0;
        String slowName = "";
        for (Module m : Modules.ALL) {
            try {
                long t0 = System.nanoTime();
                m.info();
                long dt = System.nanoTime() - t0;
                if (dt > slowest) {
                    slowest = dt;
                    slowName = m.name;
                }
            } catch (Throwable t) {
                bad++;
                out.add("FAIL info() calls: " + m.name + " threw " + t);
            }
        }
        if (bad == 0) {
            out.add("PASS info() calls: " + Modules.ALL.size() + " modules, none threw (slowest " + slowName + " " + slowest / 1000 + " us)");
        }
    }

    private static void kits(List<String> out) {
        Map<String, Module> byName = new HashMap<>();
        for (Module m : Modules.ALL) {
            byName.put(m.name, m);
        }
        int fails = 0;
        int checked = 0;
        for (Map.Entry<String, JsonObject> kit : KitConfigs.kits().entrySet()) {
            JsonObject mods = kit.getValue().getAsJsonObject("modules");
            if (mods == null) {
                continue;
            }
            for (String name : mods.keySet()) {
                Module m = byName.get(name);
                if (m == null) {
                    out.add("FAIL Kit configs: " + kit.getKey() + " names unknown module '" + name + "'");
                    fails++;
                    continue;
                }
                JsonObject o = mods.getAsJsonObject(name);
                if (!o.has("settings")) {
                    continue;
                }
                for (String sn : o.getAsJsonObject("settings").keySet()) {
                    checked++;
                    if (m.settings.stream().noneMatch(x -> x.name.equals(sn))) {
                        out.add("FAIL Kit configs: " + kit.getKey() + " / " + name + " has no setting '" + sn + "'");
                        fails++;
                    }
                }
            }
        }
        if (fails == 0) {
            out.add("PASS Kit configs: " + KitConfigs.kits().size() + " kits, " + checked + " settings all exist");
        }
    }
}
