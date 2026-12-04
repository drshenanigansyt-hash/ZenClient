package fr.allan.zenclient.config;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Ready-made configs for the usual PvP kits (tier-test style): each switches on the modules that fit the items that kit
 * really has (no totem modules in Sword or UHC, no crystal modules outside Crystal...) with settings tuned for it, and
 * switches off every other combat module so nothing from another kit keeps running.
 * Written into the profiles folder as "Kit ..." configs. A file still marked with an older kit version is refreshed;
 * one the player saved over (no mark) is left alone.
 */
public final class KitConfigs {
    private static final int VERSION = 10;
    /** Every module a kit decides about: the ones not listed as "on" in a kit are switched off. */
    private static final List<String> COMBAT = List.of(
        "Auto Totem", "Crystal Aura", "Anchor Aura", "Auto Mace", "Aim Assist", "Trigger Bot", "Auto Armor", "Auto Eat", "Hole ESP",
        "Pearl Tracker", "Combat HUD", "Combat Cooldowns", "Trajectories", "Auto Pot", "Shield Breaker", "Auto XP", "MLG Water", "Auto Web",
        "Hit Crystal", "Surround", "Sprint Reset", "Crit Jump", "Auto Rod",
        "Breach Swap", "Wind Landing", "Wind Escape", "Spear Poke", "Hole Filler", "Auto City",
        "Pearl Catch", "Diagonal Pearl Catch",
        "Jump Reset", "S-Tap", "Auto Strafe", "Pearl Escape",
        "Bow Aim", "Auto Crossbow", "Auto Shield", "Auto Lava", "Web Breaker",
        "Double Pop", "Safe Anchor", "Double Hand", "Instant Lunge", "Lava Drain", "Web Clutch",
        "Auto Cart", "Totem Hit", "Stun Web", "Pot Refill", "Hover Totem"
    );

    /**
     * What the Base Hunt config decides about: the finders that point at bases, a small HUD, and the screen-fillers it
     * switches off. Combat modules (Auto Totem...) are left as they are.
     */
    private static final List<String> BASE_HUNT = List.of(
        "Base Finder", "Sus Chunks", "Stash Finder", "Storage ESP", "Spawner Finder", "Player ESP", "Logout Spots", "Player Tracker",
        "Portal ESP", "Raid Check", "Tracers", "Notifications", "Waypoints", "Radar", "Info HUD", "Elytra HUD", "Explored Map", "ESP Look",
        "Entity ESP", "Item ESP", "Item Value ESP", "Block Search", "X-Ray", "Cave Finder", "Light Overlay", "Hole ESP", "Tunnel ESP",
        "New Chunks", "Leak Finder", "Activity Finder", "Sound Detector", "Structure Detector", "Chest Memory", "Shulker ESP", "Breadcrumbs", "Chunk Borders",
        "Trajectories", "Pearl Tracker", "Combat HUD", "Combat Cooldowns", "Keystrokes", "CPS Counter", "FPS Graph", "Module List", "Damage Numbers"
    );

    private KitConfigs() {
    }

    private static final class Kit {
        final Map<String, JsonObject> on = new LinkedHashMap<>();

        Kit mod(String name, Object... settings) {
            JsonObject s = new JsonObject();
            for (int i = 0; i + 1 < settings.length; i += 2) {
                Object v = settings[i + 1];
                if (v instanceof Boolean b) {
                    s.addProperty((String)settings[i], b);
                } else if (v instanceof Number n) {
                    s.addProperty((String)settings[i], n.doubleValue());
                } else {
                    s.addProperty((String)settings[i], String.valueOf(v));
                }
            }
            this.on.put(name, s);
            return this;
        }

        JsonObject json() {
            return this.json(COMBAT);
        }

        JsonObject json(List<String> decided) {
            JsonObject modules = new JsonObject();
            for (String name : decided) {
                JsonObject o = new JsonObject();
                JsonObject settings = this.on.get(name);
                o.addProperty("enabled", settings != null);
                if (settings != null) {
                    o.add("settings", settings);
                }
                modules.add(name, o);
            }
            JsonObject root = new JsonObject();
            root.addProperty("zenKit", VERSION);
            root.add("modules", modules);
            return root;
        }
    }

    /** What every kit shows: hit markers / damage direction, and attack charge + item cooldowns + shield warning. */
    private static Kit base() {
        return new Kit()
            .mod("Combat HUD", "Damage direction", true, "Hit markers", true, "Hit sound", true)
            .mod("Combat Cooldowns", "Attack charge", true, "Item cooldowns", true, "Shield warning", true);
    }

    public static Map<String, JsonObject> kits() {
        Map<String, JsonObject> kits = new LinkedHashMap<>();
        // Sword: diamond sword + diamond armour only. Spacing and crits: a light aim help and hits on full charge.
        kits.put("Kit Sword", base()
            .mod("Aim Assist", "Range", 4.0, "Max angle", 40.0, "Strength", 20.0, "Max speed", 4.0, "Aim at", "HITBOX", "Priority", "CROSSHAIR",
                "Vertical", true, "Players", true, "Mobs", true, "Visible only", true, "Only while attacking", true, "Weapon only", true)
            .mod("Trigger Bot", "Cooldown", 95.0, "Players", true, "Mobs", true, "Weapon only", true, "Hold attack key", false, "Crits only", true)
            .mod("Sprint Reset", "Delay", 1.0)
            .mod("Crit Jump", "Charge", 75.0, "Reach", 3.2, "Mobs", true)
            .mod("Jump Reset", "Chance", 100.0, "Enemy range", 6.0)
            .mod("S-Tap", "Ticks", 3.0, "Delay", 0.0)
            .mod("Auto Strafe", "Range", 4.5, "Swap every", 12.0, "Mobs", true)
            .mod("Totem Hit", "Range", 3.0, "Charge", 92.0, "Window", 3.0, "Best weapon", true, "Switch back", true)
            .json());
        // Crystal: netherite, totems, crystals + obsidian, anchors + glowstone, gapples, pearls, XP bottles.
        kits.put("Kit Crystal", base()
            .mod("Auto Totem", "Delay", 0.0, "Replace offhand", true, "Below health", 20.0, "Use hotbar", true, "Alerts", true)
            // the hit-crystal technique in place of Crystal Aura (turn Crystal Aura on yourself for fully automatic crystals)
            .mod("Hit Crystal", "Min damage", 4.0, "Max self damage", 6.0, "Place obsidian", true, "Mobs", true, "Switch back", true)
            .mod("Surround", "Only when still", true, "Enemy range", 8.0, "Blocks per tick", 2.0, "Switch back", true)
            .mod("Hole Filler", "Enemy range", 6.0, "Around enemy", 2.0, "Delay", 3.0, "Switch back", true)
            .mod("Auto City", "Enemy range", 5.0, "Max self damage", 8.0, "Switch back", true)
            .mod("Anchor Aura", "Target range", 7.0, "Place range", 4.5, "Min damage", 8.0, "Max self damage", 4.0, "Suicide guard", true,
                "Min health", 10.0, "Action delay", 1.0, "Mobs", true, "Ignore team", true, "Switch back", true)
            .mod("Auto Armor", "Prefer", "BLAST", "Swap at uses left", 10.0, "Keep elytra", false, "Delay", 2.0)
            .mod("Auto Eat", "Hunger", 14.0, "Gapple health", 12.0, "Enchanted first", false, "Gapples for hunger", false)
            .mod("Hole ESP", "Range", 8.0, "Vertical range", 4.0, "Double holes", true, "Weak holes", false, "Flat boxes", true)
            .mod("Pearl Tracker", "Own pearls", false)
            .mod("Auto XP", "Repair below", 60.0, "Safe distance", 6.0, "Bottles per tick", 3.0, "Min health", 8.0)
            .mod("Double Pop", "Range", 6.0)
            .mod("Safe Anchor", "Range", 5.0, "Switch back", true)
            .mod("Double Hand", "Below health", 8.0, "Enemy range", 8.0)
            .mod("Hover Totem", "Delay", 1.0, "Hotbar slot", 0.0)
            .json());
        // Mace: netherite, mace, wind charges, pearls, shield + axe, totems, gapples.
        kits.put("Kit Mace", mace(false).json());
        // Spear Mace: the mace kit plus a spear: instant lunge in (Instant Lunge does the dash, not Auto Mace), then slam.
        kits.put("Kit Spear Mace", mace(true).json());
        // SMP: netherite (Protection), sword + axe + shield, totems, gapples, pearls, splash potions, XP bottles.
        kits.put("Kit SMP", base()
            .mod("Auto Totem", "Delay", 0.0, "Replace offhand", true, "Below health", 20.0, "Use hotbar", true, "Alerts", true)
            .mod("Auto Armor", "Prefer", "PROTECTION", "Swap at uses left", 10.0, "Keep elytra", false, "Delay", 2.0)
            .mod("Auto Eat", "Hunger", 14.0, "Gapple health", 12.0, "Enchanted first", false, "Gapples for hunger", false)
            .mod("Auto Pot", "Heal below", 10.0, "Double below", 6.0, "Buffs", true, "Refresh at", 3.0, "Drink buffs", true, "Drink safe distance", 8.0, "Delay", 8.0, "Switch back", true)
            .mod("Shield Breaker", "Switch back", true, "Charge", 0.0, "Reach", 3.0)
            .mod("Auto XP", "Repair below", 50.0, "Safe distance", 10.0, "Bottles per tick", 2.0, "Min health", 10.0)
            .mod("Aim Assist", "Range", 4.5, "Max angle", 45.0, "Strength", 22.0, "Max speed", 5.0, "Aim at", "HITBOX", "Priority", "CROSSHAIR",
                "Vertical", true, "Players", true, "Mobs", true, "Visible only", true, "Only while attacking", true, "Weapon only", true)
            .mod("Trigger Bot", "Cooldown", 95.0, "Players", true, "Mobs", true, "Weapon only", true, "Hold attack key", false, "Crits only", true)
            .mod("Sprint Reset", "Delay", 1.0)
            .mod("Crit Jump", "Charge", 75.0, "Reach", 3.2, "Mobs", true)
            .mod("Pearl Tracker", "Own pearls", false)
            .mod("Trajectories", "Bow when idle", false)
            .mod("Jump Reset", "Chance", 100.0, "Enemy range", 6.0)
            .mod("S-Tap", "Ticks", 3.0, "Delay", 0.0)
            .mod("Auto Strafe", "Range", 4.5, "Swap every", 12.0, "Mobs", true)
            .mod("Pearl Escape", "Below health", 6.0, "Enemy range", 5.0, "Only without totems", true, "Throw angle", 25.0)
            .mod("Double Hand", "Below health", 6.0, "Enemy range", 8.0)
            .mod("Pot Refill", "Healing in hotbar", 2.0, "Buffs", true, "Enemy distance", 10.0, "Delay", 3.0)
            .mod("Totem Hit", "Range", 3.0, "Charge", 92.0, "Window", 3.0, "Best weapon", true, "Switch back", true)
            .mod("Hover Totem", "Delay", 1.0, "Hotbar slot", 0.0)
            .json());
        // UHC: diamond (Protection), sword + axe, bow + crossbow, gapples / golden heads, webs, water + lava, shield.
        // No totems and no natural regeneration: gapples go in earlier.
        kits.put("Kit UHC", base()
            .mod("Auto Armor", "Prefer", "PROTECTION", "Swap at uses left", 10.0, "Keep elytra", false, "Delay", 2.0)
            .mod("Auto Eat", "Hunger", 14.0, "Gapple health", 14.0, "Enchanted first", false, "Gapples for hunger", false)
            .mod("MLG Water", "Min fall", 4.0, "Pick back up", true, "Put out fire", true, "Switch back", true)
            .mod("Auto Web", "Range", 4.0, "Delay", 20.0, "Only when they rush", true, "Mobs", true, "Switch back", true)
            .mod("Shield Breaker", "Switch back", true, "Charge", 0.0, "Reach", 3.0)
            .mod("Aim Assist", "Range", 4.5, "Max angle", 45.0, "Strength", 22.0, "Max speed", 5.0, "Aim at", "HITBOX", "Priority", "CROSSHAIR",
                "Vertical", true, "Players", true, "Mobs", true, "Visible only", true, "Only while attacking", true, "Weapon only", true)
            .mod("Trigger Bot", "Cooldown", 95.0, "Players", true, "Mobs", true, "Weapon only", true, "Hold attack key", false, "Crits only", true)
            .mod("Sprint Reset", "Delay", 1.0)
            .mod("Crit Jump", "Charge", 75.0, "Reach", 3.2, "Mobs", true)
            .mod("Trajectories", "Bow when idle", true)
            .mod("Auto Rod", "Min distance", 3.5, "Max distance", 8.0, "Max angle", 8.0, "Delay", 30.0, "Mobs", true)
            .mod("Bow Aim", "Strength", 30.0, "Max speed", 6.0, "Max angle", 25.0, "Range", 60.0, "Auto release", true, "Mobs", true)
            .mod("Auto Crossbow", "Min distance", 4.0, "Max distance", 25.0, "Max angle", 3.0, "Reload", true, "Mobs", true)
            .mod("Auto Shield", "Warning time", 8.0, "Hold", 4.0)
            .mod("Lava Drain", "Range", 4.0, "Drain after", 2.0, "Delay", 4.0, "Mobs", true)
            .mod("Web Clutch", "Min fall", 5.0, "Switch back", true)
            .mod("Web Breaker", "Switch back", true)
            .mod("Stun Web", "Range", 4.0, "Window", 10.0, "After shield break", true, "After mace smash", false, "Mobs", true, "Switch back", true)
            .json());
        kits.put("Base Hunt", baseHunt());
        return kits;
    }

    /**
     * Base hunting that leaves the screen free: only the finders that point at bases, each with a sensible range, boxes as
     * corners, tracers only to stashes / players / logouts, small labels, and a small HUD (coordinates, radar, 3 pop-ups).
     */
    private static JsonObject baseHunt() {
        return new Kit()
            // the finders: alert + a label on what really looks like a base, remembered between sessions
            .mod("Base Finder", "Min score", 30.0, "Range", 512.0, "Ignore structures", true, "Player activity", true, "Remember", true, "Labels", true, "Alerts", true)
            .mod("Sus Chunks", "Range", 384.0, "Farms", true, "Areas", true, "Labels", false, "Alerts", true, "Remember", true)
            .mod("Stash Finder", "Minimum storage", 6.0, "Snapshots", false, "Auto export CSV", true)
            .mod("Raid Check", "Labels", true, "Alerts", true)
            .mod("Spawner Finder", "Labels", true, "Alerts", true)
            // people active underground right now (torches, redstone): the freshest lead there is
            .mod("Activity Finder", "Max height", 0.0, "Range", 512.0, "Labels", true, "Alerts", true, "Sound", true)
            .mod("Portal ESP", "Nether portals", true, "End portals", true)
            // containers only close by (they are what you loot, not what you look for from afar)
            .mod("Storage ESP", "Range", 48.0, "Chests", true, "Barrels", true, "Shulker boxes", true, "Ender chests", true, "Other", false, "Remember", false)
            // people: who is around, where they logged out, where you last saw them; small labels, no gear icons
            .mod("Player ESP", "Show names", true, "Show health", true, "Show armour", false, "Show gear", false, "Range", 256.0, "Label scale", 0.8, "Distance colours", true)
            .mod("Logout Spots", "Labels", true)
            .mod("Player Tracker", "Coordinates on labels", true, "Last seen markers", true, "Marker range", 1000.0)
            .mod("Tracers", "Stash Finder", true, "Player ESP", true, "Logout Spots", true, "Storage ESP", false, "Block Search", false,
                "Waypoints", false, "Entity ESP", false, "Item ESP", false, "Chest Memory", false)
            .mod("ESP Look", "Style", "CORNERS", "Fill opacity", 0.1, "Fade in", true, "Gradient tracers", true)
            // HUD: coordinates on top, radar top left, 3 short pop-ups bottom right
            .mod("Waypoints", "Labels", true, "Beams", false, "Death waypoint", true, "Label scale", 0.8)
            .mod("Radar", "Size", 80.0, "Range", 128.0, "Position", "TOP_LEFT", "Players", true, "Hostile mobs", false, "Waypoints", true, "Stashes", true)
            .mod("Info HUD", "Coordinates", true, "Height", false, "Clock", false, "Ping", true, "FPS", false, "Position", "TOP_CENTER", "Scale", 0.9)
            .mod("Notifications", "Max shown", 3.0, "Duration", 6.0, "Position", "BOTTOM_RIGHT", "Sound", true, "Also in chat", false)
            .mod("Elytra HUD")
            .mod("Explored Map")
            .json(BASE_HUNT);
    }

    private static Kit mace(boolean spear) {
        Kit k = maceBase(spear);
        return spear ? k.mod("Spear Poke", "Charge", 90.0, "Mobs", true).mod("Instant Lunge", "Auto", true, "Cooldown", 3.0, "Mobs", true) : k;
    }

    private static Kit maceBase(boolean spear) {
        return base()
            .mod("Auto Mace", "Min fall", 2.5, "Auto wind charge", true, "Launch range", 4.0, "Spear mace", spear, "Lunge dash", false,
                "Lunge range", 8.0, "Stun slam", "SHIELD", "Switch back", true, "Mobs", true, "Ignore team", true)
            .mod("Auto Totem", "Delay", 0.0, "Replace offhand", true, "Below health", 20.0, "Use hotbar", true, "Alerts", true)
            .mod("Auto Eat", "Hunger", 14.0, "Gapple health", 10.0, "Enchanted first", false, "Gapples for hunger", false)
            .mod("Shield Breaker", "Switch back", true, "Charge", 0.0, "Reach", 3.0)
            .mod("Aim Assist", "Range", 5.0, "Max angle", 45.0, "Strength", 15.0, "Max speed", 4.0, "Aim at", "BODY", "Priority", "CROSSHAIR",
                "Vertical", true, "Players", true, "Mobs", true, "Visible only", true, "Only while attacking", true, "Weapon only", false)
            .mod("Trajectories", "Bow when idle", false)
            .mod("Pearl Tracker", "Own pearls", false)
            .mod("Sprint Reset", "Delay", 1.0)
            .mod("Breach Swap", "Mobs", true, "Any mace", true)
            .mod("Wind Landing", "Min fall", 8.0, "Slam range", 4.0, "Switch back", true)
            .mod("Wind Escape", "Below health", 8.0, "Enemy range", 3.5, "Delay", 4.0, "Switch back", true)
            .mod("Pearl Catch", "Auto", true, "Wind delay", 1.0, "Cooldown", 8.0, "Mobs", true)
            .mod("Diagonal Pearl Catch", "Auto", true, "Angle", 40.0, "Wind delay", 1.0, "Cooldown", 10.0, "Mobs", true)
            .mod("Hover Totem", "Delay", 1.0, "Hotbar slot", 0.0);
    }

    /** Writes the kit configs that are missing or still at an older kit version. */
    static void ensure(Path dir) {
        for (Map.Entry<String, JsonObject> kit : kits().entrySet()) {
            Path file = Profiles.fileFor(kit.getKey());
            boolean write = !Files.isRegularFile(file);
            if (!write) {
                try {
                    JsonObject old = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                    write = old.has("zenKit") && old.get("zenKit").getAsInt() < VERSION;
                } catch (Exception e) {
                    write = false;
                }
            }
            if (write) {
                Profiles.writeRaw(kit.getKey(), kit.getValue());
            }
        }
    }

    public static Set<String> names() {
        return kits().keySet();
    }
}
