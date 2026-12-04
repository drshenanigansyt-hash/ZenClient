package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.HashMap;
import java.util.UUID;
import java.util.regex.Pattern;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;

/**
 * Keeps fake players (server-side NPCs, anticheat bait, "bots" that are not on the tab list) out of every combat module:
 * {@code CombatUtil.enemy} asks {@link #filtered}. Defaults only drop players that are missing from the tab list or have
 * an impossible name, so ordinary players, and Practice-style bots that ARE in the tab list, are never filtered.
 * Answers are cached for one game tick (the checks run many times per tick).
 */
public class AntiBot extends Module {
    public enum TeamMode {
        OFF("Off"),
        NAME_COLOR("Name colour"),
        ARMOR_COLOR("Armour colour");

        private final String label;

        TeamMode(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return this.label;
        }
    }

    private static final Pattern VALID_NAME = Pattern.compile("^[A-Za-z0-9_]{3,16}$");
    private static final String OK = "";

    /** Set by the constructor so CombatUtil can reach the module without Modules.java. */
    public static AntiBot instance;

    private final Setting.Bool notInTab = this.add(new Setting.Bool("Not in tab list", "Skip players that are not on the tab list (server NPCs)", true));
    private final Setting.Bool noPing = this.add(new Setting.Bool("No ping", "Skip players with 0 ping that have no game mode or have never moved", false));
    private final Setting.Bool invalidName = this.add(new Setting.Bool("Invalid name", "Skip players whose name is not a valid Minecraft name (3-16 letters, digits, _). Off by default: Bedrock players (names starting with .) would be skipped", false));
    private final Setting.Choice<TeamMode> teams = this.add(new Setting.Choice<>("Teams", "Treat players with your name colour or your dyed chestplate colour as teammates", TeamMode.OFF));
    @SuppressWarnings("unused")
    private final Setting.Action check = this.add(new Setting.Action("Check", "Print, for players within 16 blocks, whether each is filtered and why", AntiBot::report));

    private final HashMap<UUID, String> cache = new HashMap<>();
    private long cacheTick = Long.MIN_VALUE;

    public AntiBot() {
        super("Anti Bot", "Makes combat modules ignore fake players (not on the tab list, invalid names, optional team colours).", Category.COMBAT);
        this.restoreOnLoad = false;
        instance = this;
    }

    /** True when Anti Bot is switched on and rejects this player. Cheap: cached per tick. */
    public static boolean filtered(Player p) {
        AntiBot a = instance;
        return a != null && a.isActive() && a.reason(p) != null;
    }

    /** Why Anti Bot rejects this player, or null when it does not (or is off). */
    public static String why(Player p) {
        AntiBot a = instance;
        return a != null && a.isActive() ? a.reason(p) : null;
    }

    private String reason(Player p) {
        if (MC.player == null || MC.level == null || p == null || p == MC.player) {
            return null;
        }
        long now = MC.level.getGameTime();
        if (now != this.cacheTick) {
            this.cache.clear();
            this.cacheTick = now;
        }
        String r = this.cache.get(p.getUUID());
        if (r == null) {
            String c = this.compute(p);
            r = c == null ? OK : c;
            this.cache.put(p.getUUID(), r);
        }
        return r == OK ? null : r;
    }

    private String compute(Player p) {
        PlayerInfo info = MC.getConnection() == null ? null : MC.getConnection().getPlayerInfo(p.getUUID());
        if (this.notInTab.get() && info == null) {
            return "not on the tab list";
        }
        if (this.invalidName.get() && !VALID_NAME.matcher(p.getName().getString()).matches()) {
            return "invalid name (" + p.getName().getString() + ")";
        }
        if (this.noPing.get() && info != null && info.getLatency() == 0) {
            boolean still = p.tickCount > 60 && p.getX() == p.xOld && p.getY() == p.yOld && p.getZ() == p.zOld;
            if (info.getGameMode() == null || still) {
                return "0 ping and " + (info.getGameMode() == null ? "no game mode" : "not moving");
            }
        }
        TeamMode mode = this.teams.get();
        if (mode == TeamMode.NAME_COLOR) {
            int mine = nameColor(MC.player, MC.getConnection() == null ? null : MC.getConnection().getPlayerInfo(MC.player.getUUID()));
            if (mine != -1 && mine == nameColor(p, info)) {
                return "same name colour as you";
            }
        } else if (mode == TeamMode.ARMOR_COLOR) {
            int mine = armorColor(MC.player);
            if (mine != -1 && mine == armorColor(p)) {
                return "same chestplate colour as you";
            }
        }
        return null;
    }

    /** RGB of the scoreboard team colour, else the tab-list name colour; -1 when it has none. */
    private static int nameColor(Player p, PlayerInfo info) {
        var team = p.getTeam();
        if (team != null && team.getColor() != null && team.getColor().getColor() != null) {
            return team.getColor().getColor();
        }
        if (info != null) {
            Component n = info.getTabListDisplayName();
            if (n != null && n.getStyle().getColor() != null) {
                return n.getStyle().getColor().getValue();
            }
        }
        return -1;
    }

    /** RGB of a dyed leather chestplate; -1 when the chest slot is not dyed leather. */
    private static int armorColor(Player p) {
        ItemStack chest = p.getItemBySlot(EquipmentSlot.CHEST);
        if (chest.isEmpty() || !chest.is(net.minecraft.world.item.Items.LEATHER_CHESTPLATE)) {
            return -1;
        }
        return DyedItemColor.getOrDefault(chest, -1) == -1 ? -1 : DyedItemColor.getOrDefault(chest, -1) & 0xFFFFFF;
    }

    private static void report() {
        if (MC.player == null || MC.level == null) {
            return;
        }
        boolean was = instance != null && instance.isActive();
        int n = 0;
        for (Player p : MC.level.players()) {
            if (p == MC.player || p.distanceTo(MC.player) > 16.0F) {
                continue;
            }
            n++;
            String r = instance == null ? null : instance.reason(p);
            String line = p.getName().getString() + ": " + (r == null ? Lang.t("not filtered") : Lang.t("filtered") + " - " + r);
            MC.player.displayClientMessage(Component.literal("[Anti Bot] " + line), false);
        }
        if (n == 0) {
            MC.player.displayClientMessage(Component.literal("[Anti Bot] " + Lang.t("No other players within 16 blocks")), false);
        } else if (!was) {
            MC.player.displayClientMessage(Component.literal("[Anti Bot] " + Lang.t("Anti Bot is off, so nothing is actually filtered")), false);
        }
    }

    @Override
    public String info() {
        return this.teams.get() == TeamMode.OFF ? "" : this.teams.get().toString();
    }
}
