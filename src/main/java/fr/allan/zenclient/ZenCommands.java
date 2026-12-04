package fr.allan.zenclient;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.config.Profiles;
import fr.allan.zenclient.gui.ClickGuiScreen;
import fr.allan.zenclient.gui.HudEditorScreen;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.Updater;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;

/**
 * Chat commands (client side only, the server never sees them):
 * /zen toggle|on|off &lt;module&gt;, /zen bind &lt;key&gt; &lt;module&gt;, /zen unbind &lt;module&gt;, /zen list [on],
 * /zen config list|load|save &lt;name&gt;, /zen code copy|paste [code], /zen waypoint [name], /zen hud, /zen menu, /zen update.
 */
public final class ZenCommands {
    private static final Map<String, String> KEY_ALIASES = Map.of(
        "rshift", "right.shift", "lshift", "left.shift", "rctrl", "right.control", "lctrl", "left.control",
        "ralt", "right.alt", "lalt", "left.alt", "esc", "escape", "del", "delete", "ins", "insert", "caps", "caps.lock"
    );

    private ZenCommands() {
    }

    private static final SuggestionProvider<FabricClientCommandSource> MODULES = (c, b) ->
        SharedSuggestionProvider.suggest(Modules.ALL.stream().map(m -> m.name), b);
    private static final SuggestionProvider<FabricClientCommandSource> CONFIGS = (c, b) -> SharedSuggestionProvider.suggest(Profiles.names(), b);

    public static void register(CommandDispatcher<FabricClientCommandSource> d) {
        d.register(
            ClientCommandManager.literal("zen")
                .then(switchCmd("toggle", 0))
                .then(switchCmd("on", 1))
                .then(switchCmd("off", 2))
                .then(ClientCommandManager.literal("bind")
                    .then(ClientCommandManager.argument("key", StringArgumentType.word())
                        .then(ClientCommandManager.argument("module", StringArgumentType.greedyString()).suggests(MODULES).executes(ZenCommands::bind))))
                .then(ClientCommandManager.literal("unbind")
                    .then(ClientCommandManager.argument("module", StringArgumentType.greedyString()).suggests(MODULES).executes(c -> {
                        Module m = find(c);
                        if (m != null) {
                            m.keybind = -1;
                            m.keyMods = 0;
                            Config.save();
                            say(Lang.f("%s has no key now", Lang.t(m.name)));
                        }
                        return 1;
                    })))
                .then(ClientCommandManager.literal("list")
                    .executes(c -> list(false))
                    .then(ClientCommandManager.literal("on").executes(c -> list(true))))
                .then(ClientCommandManager.literal("config")
                    .then(ClientCommandManager.literal("list").executes(c -> {
                        List<String> names = Profiles.names();
                        say(names.isEmpty() ? Lang.t("No saved config yet: /zen config save <name>") : Lang.f("Configs: %s", String.join(", ", names)));
                        return 1;
                    }))
                    .then(ClientCommandManager.literal("load").then(ClientCommandManager.argument("name", StringArgumentType.greedyString()).suggests(CONFIGS).executes(c -> {
                        String n = StringArgumentType.getString(c, "name");
                        say(Profiles.load(n) ? Lang.f("Loaded %s", n) : Lang.f("No config called %s", n));
                        return 1;
                    })))
                    .then(ClientCommandManager.literal("save").then(ClientCommandManager.argument("name", StringArgumentType.greedyString()).executes(c -> {
                        String n = StringArgumentType.getString(c, "name").trim();
                        Profiles.saveCurrent(n);
                        say(Lang.f("Saved %s", n));
                        return 1;
                    }))))
                .then(ClientCommandManager.literal("code")
                    .then(ClientCommandManager.literal("copy").executes(c -> {
                        String code = Profiles.shareCode();
                        Minecraft.getInstance().keyboardHandler.setClipboard(code);
                        say(Lang.f("Config code copied (%d characters). Send it to a friend: they use /zen code paste", code.length()));
                        return 1;
                    }))
                    .then(ClientCommandManager.literal("paste")
                        .executes(c -> paste(Minecraft.getInstance().keyboardHandler.getClipboard()))
                        .then(ClientCommandManager.argument("code", StringArgumentType.greedyString()).executes(c -> paste(StringArgumentType.getString(c, "code"))))))
                .then(ClientCommandManager.literal("waypoint")
                    .executes(c -> waypoint(""))
                    .then(ClientCommandManager.literal("at")
                        .then(ClientCommandManager.argument("x", com.mojang.brigadier.arguments.IntegerArgumentType.integer())
                            .then(ClientCommandManager.argument("y", com.mojang.brigadier.arguments.IntegerArgumentType.integer())
                                .then(ClientCommandManager.argument("z", com.mojang.brigadier.arguments.IntegerArgumentType.integer())
                                    .executes(c -> {
                                        fr.allan.zenclient.module.modules.ChatWaypoints.add(com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "x"), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "y"), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "z"), "");
                                        return 1;
                                    })
                                    .then(ClientCommandManager.argument("name", StringArgumentType.greedyString()).executes(c -> {
                                        fr.allan.zenclient.module.modules.ChatWaypoints.add(com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "x"), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "y"), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "z"), StringArgumentType.getString(c, "name"));
                                        return 1;
                                    }))))))
                    .then(ClientCommandManager.argument("name", StringArgumentType.greedyString()).executes(c -> waypoint(StringArgumentType.getString(c, "name")))))
                .then(ClientCommandManager.literal("selftest").executes(c -> {
                    for (String line : fr.allan.zenclient.util.SelfTest.run()) {
                        say(line);
                    }
                    return 1;
                }))
                .then(ClientCommandManager.literal("hud").executes(c -> {
                    ZenClient.openNextTick = () -> new HudEditorScreen(null);
                    return 1;
                }))
                .then(ClientCommandManager.literal("menu").executes(c -> {
                    ZenClient.openNextTick = ClickGuiScreen::new;
                    return 1;
                }))
                .then(ClientCommandManager.literal("update").executes(c -> {
                    say(Lang.t("Checking for a newer ZenClient..."));
                    Updater.checkAsync();
                    return 1;
                }))
                .then(ClientCommandManager.literal("catch")
                    .executes(c -> {
                        Modules.pearlCatch.start(true);
                        return 1;
                    })
                    .then(ClientCommandManager.literal("diagonal").executes(c -> {
                        Modules.diagonalPearlCatch.start(true);
                        return 1;
                    })))
                .then(ClientCommandManager.literal("lunge").executes(c -> {
                    Modules.instantLunge.lunge(true);
                    return 1;
                }))
                .then(ClientCommandManager.literal("anchor").executes(c -> {
                    if (fr.allan.zenclient.module.modules.AnchorMacro.get() != null) {
                        fr.allan.zenclient.module.modules.AnchorMacro.get().start(true);
                    }
                    return 1;
                }))
                .then(ClientCommandManager.literal("pearl").executes(c -> {
                    if (fr.allan.zenclient.module.modules.PearlKey.get() != null) {
                        fr.allan.zenclient.module.modules.PearlKey.get().start(true);
                    }
                    return 1;
                }))
                .then(ClientCommandManager.literal("pearlaim").executes(c -> {
                    if (fr.allan.zenclient.module.modules.PearlAim.get() != null) {
                        fr.allan.zenclient.module.modules.PearlAim.get().start(true);
                    }
                    return 1;
                }))
                .then(ClientCommandManager.literal("cart").executes(c -> {
                    if (fr.allan.zenclient.module.modules.AutoCart.get() != null) {
                        fr.allan.zenclient.module.modules.AutoCart.get().start(true);
                    }
                    return 1;
                }))
                .then(ClientCommandManager.literal("why").executes(c -> {
                    whyTargets();
                    return 1;
                }))
                .then(ClientCommandManager.literal("kit").then(ClientCommandManager.argument("name", StringArgumentType.greedyString())
                    .suggests((c, b) -> SharedSuggestionProvider.suggest(java.util.Arrays.stream(fr.allan.zenclient.module.modules.KitGiver.Kit.values()).map(k -> k.label), b))
                    .executes(c -> {
                        String n = StringArgumentType.getString(c, "name");
                        var k = fr.allan.zenclient.module.modules.KitGiver.byName(n);
                        if (k == null) {
                            say(Lang.f("No kit called %s (Sword, Crystal, Mace, Spear Mace, SMP, UHC)", n));
                        } else {
                            Modules.kitGiver.give(k);
                        }
                        return 1;
                    })))
                .then(ClientCommandManager.literal("ask").then(ClientCommandManager.argument("question", StringArgumentType.greedyString()).executes(c -> {
                    Modules.koan.ask(StringArgumentType.getString(c, "question"));
                    return 1;
                })))
                .then(ClientCommandManager.literal("help").executes(c -> help()))
        );
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<FabricClientCommandSource> switchCmd(String word, int how) {
        return ClientCommandManager.literal(word)
            .then(ClientCommandManager.argument("module", StringArgumentType.greedyString()).suggests(MODULES).executes(c -> {
                Module m = find(c);
                if (m != null) {
                    m.setActive(how == 0 ? !m.isActive() : how == 1);
                    Config.save();
                    say(Lang.t(m.name) + " " + Lang.t(m.isActive() ? "is on" : "is off"));
                }
                return 1;
            }));
    }

    /** Module by name, ignoring case and spaces ("storageesp", "Storage ESP"); tells the player when nothing matches. */
    public static Module byName(String text) {
        String q = text.toLowerCase(Locale.ROOT).replace(" ", "").replace("_", "").replace("-", "");
        Module partial = null;
        for (Module m : Modules.ALL) {
            String a = m.name.toLowerCase(Locale.ROOT).replace(" ", "");
            String b = Lang.t(m.name).toLowerCase(Locale.ROOT).replace(" ", "");
            if (a.equals(q) || b.equals(q)) {
                return m;
            }
            if (partial == null && (a.startsWith(q) || b.startsWith(q))) {
                partial = m;
            }
        }
        return partial;
    }

    private static Module find(CommandContext<FabricClientCommandSource> c) {
        String text = StringArgumentType.getString(c, "module");
        Module m = byName(text);
        if (m == null) {
            say(Lang.f("No module called %s (/zen list shows them all)", text));
        }
        return m;
    }

    private static int bind(CommandContext<FabricClientCommandSource> c) {
        Module m = find(c);
        if (m == null) {
            return 1;
        }
        String k = StringArgumentType.getString(c, "key").toLowerCase(Locale.ROOT);
        k = KEY_ALIASES.getOrDefault(k, k);
        InputConstants.Key key;
        try {
            key = InputConstants.getKey("key.keyboard." + k);
        } catch (RuntimeException e) {
            key = InputConstants.UNKNOWN;
        }
        if (key == InputConstants.UNKNOWN || key.getValue() < 0) {
            say(Lang.f("Unknown key %s (examples: r, f6, rshift, kp.1)", k));
            return 1;
        }
        m.keybind = key.getValue();
        m.keyMods = 0;
        Config.save();
        say(Lang.f("%s is now on %s", Lang.t(m.name), key.getDisplayName().getString()));
        return 1;
    }

    private static int list(boolean onlyOn) {
        List<String> names = Modules.ALL.stream().filter(m -> !onlyOn || m.isActive()).map(m -> Lang.t(m.name)).sorted().toList();
        say(Lang.f(onlyOn ? "%d on: %s" : "%d modules: %s", names.size(), String.join(", ", names)));
        return 1;
    }

    private static int paste(String code) {
        say(Profiles.applyShareCode(code) ? Lang.t("Config code applied") : Lang.t("That is not a ZenClient config code (they start with ZEN1:)"));
        return 1;
    }

    private static int waypoint(String name) {
        if (Minecraft.getInstance().player != null) {
            Modules.waypoints.addHere(name);
        }
        return 1;
    }

    private static int help() {
        for (String line : new String[]{
            "/zen toggle|on|off <module>", "/zen bind <key> <module>, /zen unbind <module>", "/zen list [on]",
            "/zen config list|load|save <name>", "/zen code copy|paste [code]", "/zen waypoint [name], /zen waypoint at <x> <y> <z> [name]", "/zen selftest", "/zen kit <Sword|Crystal|Mace|Spear Mace|SMP|UHC>", "/zen ask <question>", "/zen catch [diagonal], /zen lunge, /zen cart, /zen anchor, /zen pearl, /zen pearlaim, /zen why", "/zen hud, /zen menu, /zen update, /zen status"
        }) {
            say(line);
        }
        return 1;
    }

    /** /zen why: for every player within 16 blocks, whether the combat modules may target it and, if not, why. */
    private static void whyTargets() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        int n = 0;
        for (net.minecraft.world.entity.player.Player p : mc.level.players()) {
            if (p == mc.player || p.distanceTo(mc.player) > 16.0F) {
                continue;
            }
            n++;
            String why = fr.allan.zenclient.module.CombatUtil.whyNot(p);
            var info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(p.getUUID());
            String extra = " (" + String.format("%.1f", p.distanceTo(mc.player)) + " m, team " + (p.getTeam() == null ? "none" : p.getTeam().getName())
                + ", tab list " + (info == null ? "no" : info.getGameMode().getName()) + ")";
            say(p.getName().getString() + ": " + (why == null ? Lang.t("valid target") : Lang.t("skipped") + ": " + why) + extra);
        }
        if (n == 0) {
            say(Lang.t("No player within 16 blocks. Mobs: only hostile ones are targeted, with each module's Mobs setting on."));
        }
    }

    static void say(String text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.displayClientMessage(Component.literal("[ZenClient] " + text), false);
        }
    }
}
