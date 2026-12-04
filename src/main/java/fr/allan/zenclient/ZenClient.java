package fr.allan.zenclient;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.fun.Achievements;
import fr.allan.zenclient.fun.ServerHistory;
import fr.allan.zenclient.fun.SessionStats;
import fr.allan.zenclient.gui.ClickGuiScreen;
import fr.allan.zenclient.gui.ExploredMapScreen;
import fr.allan.zenclient.gui.LibraryScreen;
import fr.allan.zenclient.gui.LoadingArt;
import fr.allan.zenclient.gui.ScreenExtras;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.gui.TitleExtras;
import fr.allan.zenclient.late.LateBoot;
import fr.allan.zenclient.module.Module;
import net.minecraft.network.chat.Component;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.render.EspRenderer;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.RunningMarker;
import fr.allan.zenclient.util.Updater;
import fr.allan.zenclient.util.ZenSounds;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping.Category;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.resources.Identifier;

public class ZenClient implements ClientModInitializer {
    private static final Category CATEGORY = Category.register(Identifier.fromNamespaceAndPath("zenclient", "main"));
    private static KeyMapping guiKey;
    private static KeyMapping reloadKey;
    private static KeyMapping waypointKey;
    private static KeyMapping mapKey;
    private static KeyMapping askKey;
    private static KeyMapping catchKey;
    private static KeyMapping diagonalCatchKey;
    private static KeyMapping lungeKey;
    private static KeyMapping cartKey;
    private static KeyMapping anchorMacroKey;
    private static KeyMapping pearlKeyKey;
    private static KeyMapping pearlAimKey;
    private static KeyMapping stealKey;
    private static KeyMapping dumpKey;
    private Object lastLevel;
    private final Set<Integer> heldKeys = new HashSet<>();

    public static boolean isGuiKey(KeyEvent event) {
        return guiKey != null && guiKey.matches(event);
    }

    @Override
    public void onInitializeClient() {
        Modules.init();
        // /predictseed <seed>: types the seed into Seed Predictor (client side only, the server never sees it)
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> registerCommands(dispatcher));
        Config.load();
        guiKey = key("key.zenclient.gui", 344);
        reloadKey = key("key.zenclient.reload", 269);
        waypointKey = key("key.zenclient.waypoint", 66);
        mapKey = key("key.zenclient.map", 77);
        askKey = key("key.zenclient.ask", 59);
        catchKey = key("key.zenclient.catch", -1);
        diagonalCatchKey = key("key.zenclient.catch_diagonal", -1);
        lungeKey = key("key.zenclient.lunge", -1);
        cartKey = key("key.zenclient.cart", -1);
        anchorMacroKey = key("key.zenclient.anchor_macro", -1);
        pearlKeyKey = key("key.zenclient.pearl_key", -1);
        pearlAimKey = key("key.zenclient.pearl_aim", -1);
        stealKey = key("key.zenclient.chest_steal", -1);
        dumpKey = key("key.zenclient.chest_dump", -1);
        if (Modules.chestSteal != null) {
            Modules.chestSteal.keys(stealKey, dumpKey);
        }
        HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "koan"),
            (g, tracker) -> fr.allan.zenclient.util.Safe.hud(Modules.koan, g, () -> Modules.koan.renderHud(g, tracker)));
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "module_list"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.moduleList, g, () -> Modules.moduleList.render(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD module_list", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "practice"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.practice, g, () -> Modules.practice.renderHud(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD practice", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "player_labels"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.playerEsp, g, () -> Modules.playerEsp.renderLabels(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD player_labels", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "item_labels"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.itemEsp, g, () -> Modules.itemEsp.renderLabels(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD item_labels", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT,
            Identifier.fromNamespaceAndPath("zenclient", "logout_labels"),
            (g, tracker) -> fr.allan.zenclient.util.Safe.hud(Modules.logoutSpots, g, () -> Modules.logoutSpots.renderLabels(g, tracker))
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT,
            Identifier.fromNamespaceAndPath("zenclient", "tracker_labels"),
            (g, tracker) -> fr.allan.zenclient.util.Safe.hud(Modules.playerTracker, g, () -> Modules.playerTracker.renderLabels(g, tracker))
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "base_labels"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.baseFinder, g, () -> Modules.baseFinder.renderLabels(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD base_labels", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "sus_labels"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.susChunks, g, () -> Modules.susChunks.renderLabels(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD sus_labels", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "leak_labels"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.leakFinder, g, () -> Modules.leakFinder.renderLabels(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD leak_labels", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "map_wall_labels"),
            (g, tracker) -> fr.allan.zenclient.util.Safe.hud(Modules.mapWallFinder, g, () -> Modules.mapWallFinder.renderLabels(g, tracker))
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "trail_finder"),
            (g, tracker) -> fr.allan.zenclient.util.Safe.hud(Modules.trailFinder, g, () -> Modules.trailFinder.renderLabels(g, tracker))
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "portal_math"),
            (g, tracker) -> fr.allan.zenclient.util.Safe.hud(Modules.portalMath, g, () -> Modules.portalMath.renderLabels(g, tracker))
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "danger_hud"),
            (g, tracker) -> fr.allan.zenclient.util.Safe.hud(Modules.dangerHud, g, () -> Modules.dangerHud.renderHud(g, tracker))
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "combat_tag"),
            (g, tracker) -> fr.allan.zenclient.util.Safe.hud(Modules.combatTag, g, () -> Modules.combatTag.renderHud(g, tracker))
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "mending_reminder"),
            (g, tracker) -> fr.allan.zenclient.util.Safe.hud(Modules.mendingReminder, g, () -> Modules.mendingReminder.renderHud(g, tracker))
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "target_hud"),
            (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.targetHud, g, () -> Modules.targetHud.renderHud(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD target_hud", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "item_counter"),
            (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.itemCounter, g, () -> Modules.itemCounter.renderHud(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD item_counter", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "activity_labels"),
            (g, tracker) -> fr.allan.zenclient.util.Safe.hud(Modules.activityFinder, g, () -> Modules.activityFinder.renderLabels(g, tracker))
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "reveal_labels"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.revealProbe, g, () -> Modules.revealProbe.renderLabels(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD reveal_labels", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "seed_labels"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.seedWorld, g, () -> Modules.seedWorld.renderLabels(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD seed_labels", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "seed_diff_labels"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.seedDiff, g, () -> Modules.seedDiff.renderLabels(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD seed_diff_labels", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT,
            Identifier.fromNamespaceAndPath("zenclient", "seed_predictor_labels"),
            (g, tracker) -> fr.allan.zenclient.util.Safe.hud(Modules.seedPredictor, g, () -> Modules.seedPredictor.renderLabels(g, tracker))
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "radar"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.radar, g, () -> Modules.radar.renderHud(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD radar", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "sound_detector"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.soundDetector, g, () -> Modules.soundDetector.renderHud(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD sound_detector", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "sound_labels"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.soundDetector, g, () -> Modules.soundDetector.renderLabels(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD sound_labels", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT,
            Identifier.fromNamespaceAndPath("zenclient", "structure_labels"),
            (g, tracker) -> fr.allan.zenclient.util.Safe.hud(Modules.structureDetector, g, () -> Modules.structureDetector.renderLabels(g, tracker))
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "raid_labels"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.raidCheck, g, () -> Modules.raidCheck.renderLabels(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD raid_labels", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "spawner_labels"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.spawnerFinder, g, () -> Modules.spawnerFinder.renderLabels(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD spawner_labels", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "shulker_labels"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.shulkerEsp, g, () -> Modules.shulkerEsp.renderLabels(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD shulker_labels", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "item_value_labels"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.itemValueEsp, g, () -> Modules.itemValueEsp.renderLabels(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD item_value_labels", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "villager_labels"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.villagerScanner, g, () -> Modules.villagerScanner.renderLabels(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD villager_labels", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "spawner_profit"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.spawnerProfit, g, () -> Modules.spawnerProfit.renderHud(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD spawner_profit", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "armor_hud"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.armorHud, g, () -> Modules.armorHud.renderHud(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD armor_hud", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "lag_meter"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.lagMeter, g, () -> Modules.lagMeter.renderHud(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD lag_meter", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "keystrokes"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.keystrokes, g, () -> Modules.keystrokes.renderHud(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD keystrokes", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "compass"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.compass, g, () -> Modules.compass.renderHud(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD compass", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "combat_hud"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.combatHud, g, () -> Modules.combatHud.renderHud(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD combat_hud", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "health_bar"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.healthBar, g, () -> Modules.healthBar.renderHud(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD health_bar", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "fps_graph"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.fpsGraph, g, () -> Modules.fpsGraph.renderHud(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD fps_graph", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "watermark"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.watermark, g, () -> Modules.watermark.renderHud(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD watermark", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "replay"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.replay, g, () -> Modules.replay.renderHud(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD replay", zcPerf); }
        );
        HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath("zenclient", "warp_exit"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); LoadingArt.drawExit(g, g.guiWidth(), g.guiHeight()); fr.allan.zenclient.util.Perf.stop("HUD warp_exit", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "player_info"), (g, tracker) -> fr.allan.zenclient.util.Safe.hud(Modules.playerInfo, g, () -> Modules.playerInfo.renderLabels(g, tracker)));
        HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "potion_timers"), (g, tracker) -> fr.allan.zenclient.util.Safe.hud(Modules.potionTimers, g, () -> Modules.potionTimers.renderHud(g, tracker)));
        HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "cps_counter"), (g, tracker) -> fr.allan.zenclient.util.Safe.hud(Modules.cpsCounter, g, () -> Modules.cpsCounter.renderHud(g, tracker)));
        HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "inventory_preview"), (g, tracker) -> fr.allan.zenclient.util.Safe.hud(Modules.inventoryPreview, g, () -> Modules.inventoryPreview.renderHud(g, tracker)));
        HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "session_hud"), (g, tracker) -> fr.allan.zenclient.util.Safe.hud(Modules.sessionHud, g, () -> Modules.sessionHud.renderHud(g, tracker)));
        HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "pvp_stats"), (g, tracker) -> fr.allan.zenclient.util.Safe.hud(Modules.pvpStats, g, () -> Modules.pvpStats.renderHud(g, tracker)));
        HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "damage_numbers"), (g, tracker) -> fr.allan.zenclient.util.Safe.hud(Modules.damageNumbers, g, () -> Modules.damageNumbers.renderLabels(g, tracker)));
        HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "combat_cooldowns"), (g, tracker) -> fr.allan.zenclient.util.Safe.hud(Modules.combatCooldowns, g, () -> Modules.combatCooldowns.renderHud(g, tracker)));
        HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "low_health"), (g, tracker) -> fr.allan.zenclient.util.Safe.hud(Modules.lowHealth, g, () -> Modules.lowHealth.renderHud(g, tracker)));
        HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "build_stats"), (g, tracker) -> fr.allan.zenclient.util.Safe.hud(Modules.buildStats, g, () -> Modules.buildStats.renderHud(g, tracker)));
        HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "elytra_hud"), (g, tracker) -> fr.allan.zenclient.util.Safe.hud(Modules.elytraHud, g, () -> Modules.elytraHud.renderHud(g, tracker)));
        HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "wallet"), (g, tracker) -> fr.allan.zenclient.util.Safe.hud(Modules.wallet, g, () -> Modules.wallet.renderHud(g, tracker)));
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("zenclient", "dimension_fade"), (g, tracker) -> fr.allan.zenclient.util.Safe.hud(Modules.ambience, g, () -> Modules.ambience.renderHud(g, tracker)));
        ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> {
            fr.allan.zenclient.util.Safe.run(Modules.newChunks, "chunk load", () -> Modules.newChunks.onChunkLoad(chunk));
            fr.allan.zenclient.util.Safe.run(Modules.exploredMap, "chunk load", () -> Modules.exploredMap.onChunkLoad(level, chunk));
            fr.allan.zenclient.util.Safe.run(Modules.revealProbe, "chunk load", () -> Modules.revealProbe.onChunkLoad(chunk));
            fr.allan.zenclient.util.Safe.run(Modules.chunkCache, "chunk load", () -> Modules.chunkCache.onChunkLoad(chunk));
        });
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "info_hud"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.infoHud, g, () -> Modules.infoHud.renderHud(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD info_hud", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "waypoints"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.waypoints, g, () -> Modules.waypoints.renderLabels(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD waypoints", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(
            VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "notifications"), (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.util.Safe.hud(Modules.notifications, g, () -> Modules.notifications.renderHud(g, tracker)); fr.allan.zenclient.util.Perf.stop("HUD notifications", zcPerf); }
        );
        HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zenclient", "bedwars"),
            (g, tracker) -> { long zcPerf = fr.allan.zenclient.util.Perf.start(); fr.allan.zenclient.module.bedwars.Bedwars.renderAll(g, tracker); fr.allan.zenclient.util.Perf.stop("HUD bedwars", zcPerf); });
        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
        ClientTickEvents.END_CLIENT_TICK.register(fr.allan.zenclient.gui.GuiSelfTest::tick);
        TitleExtras.register();
        ScreenExtras.register();
        SessionStats.register();
        ServerHistory.register();
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            Modules.freecam.setActive(false);
            Modules.practice.abandon();
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> Config.save());
        if (!LateBoot.isLate()) {
            // An injected ZenClient is not in the mods folder: there is no jar for the updater to replace
            Updater.start();
        }

        RunningMarker.write();
    }

    // Fabric refuses key bindings once the game's options exist, so an injected ZenClient makes plain ones (they work,
    // but are not saved in options.txt or listed in Controls)
    private static KeyMapping key(String id, int code) {
        KeyMapping mapping = new KeyMapping(id, code, CATEGORY);
        return LateBoot.isLate() ? mapping : KeyBindingHelper.registerKeyBinding(mapping);
    }

    /** A screen to open on the next tick (commands run while the chat is still closing). */
    public static java.util.function.Supplier<Screen> openNextTick;

    private static void registerCommands(CommandDispatcher<FabricClientCommandSource> dispatcher) {
        ZenCommands.register(dispatcher);
        dispatcher.register(
            ClientCommandManager.literal("predictseed")
                .then(ClientCommandManager.argument("seed", StringArgumentType.greedyString()).executes(c -> {
                    Modules.seedPredictor.typeSeed(StringArgumentType.getString(c, "seed"));
                    return 1;
                }))
                .executes(c -> {
                    Modules.seedPredictor.typeSeed("");
                    return 1;
                })
        );
        // /zen, /zen status: what is running (version, injected or installed, hooks, modules on, server setup, sync)
        dispatcher.register(
            ClientCommandManager.literal("zen")
                .executes(c -> zenStatus())
                .then(ClientCommandManager.literal("status").executes(c -> zenStatus()))
                .then(ClientCommandManager.literal("detach").executes(c -> zenSay(LateBoot.requestDetach() ? "Detached: modules off, hooks removed. /zen reattach puts it back" : "Nothing to detach (not injected, or already detached)")))
                .then(ClientCommandManager.literal("reattach").executes(c -> zenSay(LateBoot.requestReattach() ? "Re-attached: hooks back in, your modules are on again" : "Nothing to re-attach (not detached)")))
        );
        // /friend add|remove <name>, /friend list: the Friends module's list (client side only)
        dispatcher.register(
            ClientCommandManager.literal("friend")
                .then(ClientCommandManager.literal("add").then(ClientCommandManager.argument("name", StringArgumentType.word()).executes(c -> {
                    String n = StringArgumentType.getString(c, "name");
                    Modules.friends.say(fr.allan.zenclient.util.Friends.add(n) ? Lang.f("%s is now a friend", n) : Lang.f("%s was already a friend", n));
                    return 1;
                })))
                .then(ClientCommandManager.literal("remove").then(ClientCommandManager.argument("name", StringArgumentType.word()).executes(c -> {
                    String n = StringArgumentType.getString(c, "name");
                    Modules.friends.say(fr.allan.zenclient.util.Friends.remove(n) ? Lang.f("%s is no longer a friend", n) : Lang.f("%s was not a friend", n));
                    return 1;
                })))
                .then(ClientCommandManager.literal("list").executes(c -> {
                    var list = fr.allan.zenclient.util.Friends.list();
                    Modules.friends.say(list.isEmpty() ? Lang.t("No friends yet: /friend add <name>") : Lang.f("Friends: %s", String.join(", ", list)));
                    return 1;
                }))
        );
    }

    /** Starts ZenClient inside a game that is already running (see {@code late/LateBoot}). */
    public static void lateStart() {
        new ZenClient().onInitializeClient();
        // Commands are normally added when the player joins a world: add them now if one is open
        CommandDispatcher<FabricClientCommandSource> open = ClientCommandManager.getActiveDispatcher();
        if (open != null) {
            registerCommands(open);
        }
    }

    private static int zenSay(String text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.displayClientMessage(Component.literal("[ZenClient] " + Lang.t(text)), false);
        }
        return 1;
    }

    private static int zenStatus() {
        Minecraft mc = Minecraft.getInstance();
        java.util.List<String> lines = new java.util.ArrayList<>();
        boolean late = LateBoot.isLate();
        lines.add(Lang.f("ZenClient V%d, %s", fr.allan.zenclient.util.Updater.currentRelease(), Lang.t(late ? "injected" : "installed in the mods folder")));
        if (late) {
            lines.add(
                LateBoot.isDetached()
                    ? Lang.t("Detached: modules off, hooks removed")
                    : Lang.f("Hooks: %s of %s applied", System.getProperty("zenclient.late.done", "?"), System.getProperty("zenclient.late.total", "?"))
            );
            String failed = System.getProperty("zenclient.late.failed", "");
            if (!failed.isEmpty()) {
                lines.add(Lang.f("Not applied: %s", failed.replace(";", ", ")));
            }
        }
        long on = Modules.ALL.stream().filter(Module::isActive).count();
        lines.add(Lang.f("Modules on: %d of %d", on, Modules.ALL.size()));
        String server = fr.allan.zenclient.module.modules.ServerProfiles.serverKey();
        String setup = Modules.serverProfiles == null ? null : Modules.serverProfiles.activeProfile();
        lines.add(server == null ? Lang.t("Server: singleplayer") : Lang.f("Server: %s%s", server, setup == null ? "" : Lang.t(" (its own setup)")));
        if (Modules.configSync != null && Modules.configSync.isActive()) {
            lines.add(Lang.f("Config sync: last %s", Modules.configSync.lastSyncText()));
        }
        if (mc.player != null) {
            for (String line : lines) {
                mc.player.displayClientMessage(Component.literal("[ZenClient] " + line), false);
            }
        }
        return 1;
    }

    private static int heldModifiers(Minecraft mc) {
        Window w = mc.getWindow();
        return (!InputConstants.isKeyDown(w, 340) && !InputConstants.isKeyDown(w, 344) ? 0 : 1)
            | (!InputConstants.isKeyDown(w, 341) && !InputConstants.isKeyDown(w, 345) ? 0 : 2)
            | (!InputConstants.isKeyDown(w, 342) && !InputConstants.isKeyDown(w, 346) ? 0 : 4);
    }

    private static List<Module> modulesFor(int key, int held) {
        List<Module> combos = Modules.ALL.stream().filter(m -> m.keybind == key && m.keyMods != 0 && (m.keyMods & held) == m.keyMods).toList();
        return combos.isEmpty() ? Modules.ALL.stream().filter(m -> m.keybind == key && m.keyMods == 0).toList() : combos;
    }

    private static void toggleSound(Module m) {
        if (Modules.interfaceModule != null && Modules.interfaceModule.toggleSounds()) {
            ZenSounds.play(m.isActive() ? ZenSounds.TOGGLE_ON : ZenSounds.TOGGLE_OFF, 0.4F);
        }
    }

    public static void reloadAll() {
        EspRenderer.reset();
        Modules.reload();
        ThemeManager.load(ThemeManager.current().name);
    }

    private void onTick(Minecraft mc) {
        if (LateBoot.pendingAnnounce != null && mc.player != null) {
            mc.player.displayClientMessage(Component.literal("[ZenClient] " + LateBoot.pendingAnnounce), false);
            LateBoot.pendingAnnounce = null;
        }
        if (LateBoot.isDetached()) {
            return;
        }

        if (Lang.autoDetectPending && mc.options != null) {
            Lang.autoDetect(mc.options.languageCode);
            Config.save();
        }

        if (openNextTick != null && mc.screen == null) {
            Screen s = openNextTick.get();
            openNextTick = null;
            mc.setScreen(s);
        }

        while (guiKey.consumeClick()) {
            mc.setScreen(Modules.interfaceModule.libraryMenu() ? new LibraryScreen() : new ClickGuiScreen());
        }

        while (reloadKey.consumeClick()) {
            reloadAll();
        }

        while (waypointKey.consumeClick()) {
            if (mc.player != null) {
                Modules.waypoints.addHere("");
            }
        }

        while (catchKey.consumeClick()) {
            if (mc.player != null && mc.screen == null) {
                Modules.pearlCatch.start(true);
            }
        }

        while (diagonalCatchKey.consumeClick()) {
            if (mc.player != null && mc.screen == null) {
                Modules.diagonalPearlCatch.start(true);
            }
        }

        while (cartKey.consumeClick()) {
            if (mc.player != null && mc.screen == null && fr.allan.zenclient.module.modules.AutoCart.get() != null) {
                fr.allan.zenclient.module.modules.AutoCart.get().start(true);
            }
        }

        while (anchorMacroKey.consumeClick()) {
            if (mc.player != null && mc.screen == null && fr.allan.zenclient.module.modules.AnchorMacro.get() != null) {
                fr.allan.zenclient.module.modules.AnchorMacro.get().start(true);
            }
        }

        while (pearlKeyKey.consumeClick()) {
            if (mc.player != null && mc.screen == null && fr.allan.zenclient.module.modules.PearlKey.get() != null) {
                fr.allan.zenclient.module.modules.PearlKey.get().start(true);
            }
        }

        while (pearlAimKey.consumeClick()) {
            if (mc.player != null && mc.screen == null && fr.allan.zenclient.module.modules.PearlAim.get() != null) {
                fr.allan.zenclient.module.modules.PearlAim.get().start(true);
            }
        }

        while (lungeKey.consumeClick()) {
            if (mc.player != null && mc.screen == null) {
                Modules.instantLunge.lunge(true);
            }
        }

        while (askKey.consumeClick()) {
            if (mc.player != null && mc.screen == null) {
                if (!Modules.koan.isActive()) {
                    Modules.koan.setActive(true); // the key means "I want to ask": link up now
                }
                mc.setScreen(new fr.allan.zenclient.koan.KoanScreen());
            }
        }

        while (mapKey.consumeClick()) {
            if (mc.player != null && Modules.exploredMap.isActive()) {
                mc.setScreen(new ExploredMapScreen((Screen)null, Modules.exploredMap));
            }
        }

        if (mc.level != this.lastLevel) {
            this.lastLevel = mc.level;
            EspRenderer.reset();
            Modules.reload();
            Modules.freecam.setActive(false);
        }

        Modules.practice.restorePending();
        TitleExtras.tick(mc);
        ScreenExtras.tick(mc);
        SessionStats.tick(mc);
        Achievements.tick(mc);
        if (mc.player != null && mc.screen == null) {
            int held = heldModifiers(mc);

            for (Module m : Modules.ALL) {
                if (m.keybind >= 0) {
                    boolean down = InputConstants.isKeyDown(mc.getWindow(), m.keybind);
                    if (down && this.heldKeys.add(m.keybind)) {
                        for (Module target : modulesFor(m.keybind, held)) {
                            if (!target.holdsKey()) {
                                target.toggle();
                                toggleSound(target);
                                Config.save();
                            }
                        }
                    } else if (!down) {
                        this.heldKeys.remove(m.keybind);
                    }
                }
            }
        }

        Modules.susChunks.backgroundTick();
        try {
            fr.allan.zenclient.module.bedwars.Bedwars.tick();
        } catch (RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("ZenClient").warn("[ZenClient] Bed Wars tracking failed", e);
        }
        Modules.tick();
    }
}
