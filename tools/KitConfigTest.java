import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fr.allan.zenclient.config.KitConfigs;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Every module and setting named in the kit configs must exist, and every value must load into it unchanged. */
public class KitConfigTest {
    public static void main(String[] args) throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        Map<String, Module> modules = new HashMap<>();
        for (String cls : List.of("AutoTotem", "CrystalAura", "AnchorAura", "AutoMace", "AimAssist", "TriggerBot", "AutoArmor", "AutoEat", "HoleEsp",
            "PearlTracker", "CombatHud", "CombatCooldowns", "Trajectories", "AutoPot", "ShieldBreaker", "AutoXp", "MlgWater", "AutoWeb", "HitCrystal", "Surround", "SprintReset", "CritJump", "AutoRod", "BreachSwap", "WindLanding", "WindEscape", "SpearPoke", "HoleFiller", "AutoCity", "PearlCatch", "DiagonalPearlCatch", "JumpReset", "STap", "AutoStrafe", "PearlEscape", "BowAim", "AutoCrossbow", "AutoShield", "AutoLava", "WebBreaker", "DoublePop", "SafeAnchor", "DoubleHand", "InstantLunge", "LavaDrain", "WebClutch", "AutoCart", "TotemHit", "StunWeb", "PotRefill", "HoverTotem", "ActivityFinder",
            "BaseFinder", "SusChunks", "StashFinder", "RaidCheck", "SpawnerFinder", "PortalEsp", "LogoutSpots", "PlayerTracker", "EspLook", "Radar", "Waypoints",
            "InfoHud", "ElytraHud", "ExploredMap", "EntityEsp", "ItemEsp", "ItemValueEsp", "XRay", "CaveFinder", "LightOverlay", "TunnelEsp",
            "NewChunks", "LeakFinder", "SoundDetector", "StructureDetector", "ChestMemory", "ShulkerEsp", "Breadcrumbs", "ChunkBorders", "Keystrokes",
            "CpsCounter", "FpsGraph", "ModuleList", "DamageNumbers")) {
            Module m = (Module)Class.forName("fr.allan.zenclient.module.modules." + cls).getConstructor().newInstance();
            modules.put(m.name, m);
        }
        // the ESPs Tracers / Notifications draw for, then those two (they take the ESPs in their constructor)
        java.util.function.Function<String, fr.allan.zenclient.module.EspModule> esp = n -> {
            try {
                return (fr.allan.zenclient.module.EspModule)Class.forName("fr.allan.zenclient.module.modules." + n).getConstructor().newInstance();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        };
        fr.allan.zenclient.module.EspModule storage = esp.apply("StorageEsp"), players = esp.apply("PlayerEsp"), search = esp.apply("BlockSearch"),
            stash = (fr.allan.zenclient.module.EspModule)modules.get("Stash Finder"), wp = (fr.allan.zenclient.module.EspModule)modules.get("Waypoints"),
            ent = (fr.allan.zenclient.module.EspModule)modules.get("Entity ESP"), item = (fr.allan.zenclient.module.EspModule)modules.get("Item ESP"),
            logout = (fr.allan.zenclient.module.EspModule)modules.get("Logout Spots"), chest = (fr.allan.zenclient.module.EspModule)modules.get("Chest Memory");
        for (Module m : List.<Module>of(storage, players, search,
            new fr.allan.zenclient.module.modules.Tracers(storage, players, search, stash, wp, ent, item, logout, chest),
            new fr.allan.zenclient.module.modules.Notifications(storage, players, search, stash))) {
            modules.put(m.name, m);
        }
        int fails = 0;
        int checked = 0;
        for (Map.Entry<String, JsonObject> kit : KitConfigs.kits().entrySet()) {
            JsonObject mods = kit.getValue().getAsJsonObject("modules");
            int on = 0;
            for (String name : mods.keySet()) {
                Module m = modules.get(name);
                if (m == null) {
                    System.out.println("FAIL " + kit.getKey() + ": no module called '" + name + "'");
                    fails++;
                    continue;
                }
                JsonObject o = mods.getAsJsonObject(name);
                if (o.get("enabled").getAsBoolean()) {
                    on++;
                }
                if (!o.has("settings")) {
                    continue;
                }
                for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("settings").entrySet()) {
                    Setting<?> s = m.settings.stream().filter(x -> x.name.equals(e.getKey())).findFirst().orElse(null);
                    checked++;
                    if (s == null) {
                        System.out.println("FAIL " + kit.getKey() + " / " + name + ": no setting '" + e.getKey() + "'");
                        fails++;
                        continue;
                    }
                    s.load(e.getValue());
                    String back = s.save().getAsString();
                    String want = e.getValue().getAsString();
                    boolean same = back.equals(want) || (s instanceof Setting.Number && Double.parseDouble(back) == Double.parseDouble(want));
                    if (!same) {
                        System.out.println("FAIL " + kit.getKey() + " / " + name + " / " + e.getKey() + ": set " + want + ", got " + back);
                        fails++;
                    }
                }
            }
            System.out.println("ok   " + kit.getKey() + ": " + on + " modules on");
        }
        System.out.println(checked + " settings checked");
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
