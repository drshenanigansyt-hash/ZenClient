package fr.allan.zenclient.module.bedwars;

import fr.allan.zenclient.gui.HudLayout;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.util.Safe;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.entity.BedBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

/**
 * Shared Bed Wars state for the Bed Wars modules: whether a game is on (from the sidebar title and the start / end chat
 * lines), the sidebar text, the beds and generators around you, which bed is yours, and the chat lines each module reads.
 * Nothing here is server specific beyond reading text: it is written for Hypixel-style Bed Wars and works on most clones.
 */
public final class Bedwars {
    private static final Minecraft MC = Minecraft.getInstance();
    private static final Pattern TEAM_LINE = Pattern.compile("^([A-Z]) ([A-Za-z ]+?):\\s*(.*)$");
    private static final Pattern SPAWNS_IN = Pattern.compile("(\\d+)\\s*(?:second|sec|s\\b)", Pattern.CASE_INSENSITIVE);
    private static final Pattern TIER = Pattern.compile("Tier\\s+([IVX]+)", Pattern.CASE_INSENSITIVE);

    /** Hooks a Bed Wars module can use. */
    public interface Hooks {
        default void onChat(String text) {
        }

        default void renderHud(GuiGraphics g) {
        }

        default void onGameStart() {
        }

        default void onGameEnd() {
        }
    }

    public record Bed(BlockPos head, BlockPos foot, DyeColor color) {
        public AABB box() {
            AABB a = new AABB(this.head).minmax(new AABB(this.foot));
            return new AABB(a.minX, a.minY, a.minZ, a.maxX, a.minY + 0.5625, a.maxZ);
        }

        public Vec3 center() {
            return this.box().getCenter();
        }

        public String name() {
            String n = this.color.getName().replace('_', ' ');
            return Character.toUpperCase(n.charAt(0)) + n.substring(1);
        }

        public int rgb() {
            return 0xFF000000 | this.color.getTextColor();
        }
    }

    public record Generator(Vec3 pos, boolean diamond, int seconds, String tier) {
    }

    public record Team(String letter, String name, String status, boolean you) {
    }

    public static final List<Module> MODULES = new ArrayList<>();
    public static boolean inGame;
    public static boolean ended;
    public static long gameStart;
    public static Vec3 spawn;
    public static List<Bed> beds = List.of();
    public static Bed myBed;
    public static boolean myBedGone;
    public static List<Generator> generators = List.of();
    public static String sidebarTitle = "";
    public static List<String> sidebar = List.of();
    private static long ticks;
    private static Object lastLevel;
    private static boolean registered;

    private Bedwars() {
    }

    public static <M extends Module> M add(M module) {
        MODULES.add(module);
        if (!registered) {
            registered = true;
            ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
                if (!overlay) {
                    chat(strip(message.getString()));
                }
            });
        }
        return module;
    }

    public static String strip(String s) {
        return s == null ? "" : s.replaceAll("§.", "");
    }

    private static boolean anyActive() {
        for (Module m : MODULES) {
            if (m.isActive()) {
                return true;
            }
        }
        return false;
    }

    private static void reset() {
        inGame = false;
        ended = false;
        spawn = null;
        beds = List.of();
        myBed = null;
        myBedGone = false;
        generators = List.of();
    }

    /** Called every client tick (ZenClient), before the modules tick. */
    public static void tick() {
        if (MC.level != lastLevel) {
            lastLevel = MC.level;
            reset();
        }
        if (MC.level == null || MC.player == null || !anyActive()) {
            return;
        }
        ticks++;
        if (ticks % 10L == 0L) {
            readSidebar();
            if (!inGame && looksLikeBedwars()) {
                start();
            }
            scanGenerators();
        }
        if (ticks % 20L == 0L) {
            scanBeds();
        }
    }

    private static boolean looksLikeBedwars() {
        String t = sidebarTitle.toUpperCase(Locale.ROOT).replace(" ", "");
        if (t.contains("BEDWARS")) {
            return true;
        }
        int teams = 0;
        for (Team team : teams()) {
            if (!team.status().isEmpty()) {
                teams++;
            }
        }
        return teams >= 2 && (sidebar.stream().anyMatch(l -> l.contains("Diamond") || l.contains("Emerald") || l.contains("Bed")));
    }

    private static void start() {
        inGame = true;
        ended = false;
        gameStart = System.currentTimeMillis();
        spawn = MC.player.position();
        myBed = null;
        myBedGone = false;
        for (Module m : MODULES) {
            if (m.isActive() && m instanceof Hooks h) {
                Safe.run(m, "game start", h::onGameStart);
            }
        }
    }

    private static void end() {
        if (inGame && !ended) {
            ended = true;
            for (Module m : MODULES) {
                if (m.isActive() && m instanceof Hooks h) {
                    Safe.run(m, "game end", h::onGameEnd);
                }
            }
        }
    }

    private static void chat(String text) {
        if (MC.player == null || !anyActive()) {
            return;
        }
        if (text.contains("Protect your bed and destroy the enemy beds") || text.contains("Protect your bed and destroy")) {
            start();
        }
        if (text.contains("1st Killer") || text.contains("Reward Summary") || text.trim().startsWith("Winner") || text.contains("VICTORY!") || text.contains("GAME OVER!")) {
            end();
        }
        if (text.contains("BED DESTRUCTION") && text.contains("Your Bed")) {
            myBedGone = true;
        }
        for (Module m : MODULES) {
            if (m.isActive() && m instanceof Hooks h) {
                Safe.run(m, "chat", () -> h.onChat(text));
            }
        }
    }

    // ------------------------------------------------------------------ sidebar

    private static void readSidebar() {
        Scoreboard sb = MC.level.getScoreboard();
        Objective o = sb.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (o == null) {
            sidebarTitle = "";
            sidebar = List.of();
            return;
        }
        sidebarTitle = strip(o.getDisplayName().getString());
        List<PlayerScoreEntry> entries = new ArrayList<>(sb.listPlayerScores(o));
        entries.removeIf(PlayerScoreEntry::isHidden);
        entries.sort(Comparator.comparingInt(PlayerScoreEntry::value).reversed());
        List<String> lines = new ArrayList<>();
        for (PlayerScoreEntry e : entries) {
            String line = e.display() != null ? e.display().getString()
                : PlayerTeam.formatNameForTeam(sb.getPlayersTeam(e.owner()), e.ownerName()).getString();
            lines.add(strip(line).trim());
        }
        sidebar = lines;
    }

    /** The team lines of the sidebar ("R Red: ✓", "B Blue: 2", "G Green: ✗ YOU"). */
    public static List<Team> teams() {
        List<Team> out = new ArrayList<>();
        for (String line : sidebar) {
            Matcher m = TEAM_LINE.matcher(line);
            if (m.matches() && m.group(2).length() <= 12) {
                String status = m.group(3).trim();
                boolean you = status.contains("YOU");
                out.add(new Team(m.group(1), m.group(2).trim(), status.replace("YOU", "").trim(), you));
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ world scans

    private static void scanBeds() {
        Map<BlockPos, Bed> found = new HashMap<>();
        ChunkPos c = MC.player.chunkPosition();
        int r = MC.options.getEffectiveRenderDistance() + 1;
        for (int cx = c.x - r; cx <= c.x + r; cx++) {
            for (int cz = c.z - r; cz <= c.z + r; cz++) {
                LevelChunk chunk = MC.level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be instanceof BedBlockEntity) {
                        BlockState s = be.getBlockState();
                        if (s.getBlock() instanceof BedBlock bed && s.getValue(BedBlock.PART) == BedPart.HEAD) {
                            Direction facing = s.getValue(BedBlock.FACING);
                            BlockPos head = be.getBlockPos().immutable();
                            found.put(head, new Bed(head, head.relative(facing.getOpposite()), bed.getColor()));
                        }
                    }
                }
            }
        }
        beds = List.copyOf(found.values());
        if (myBed != null && !found.containsKey(myBed.head())) {
            // gone (broken) when we are close enough for it to be loaded
            if (MC.player.position().distanceTo(myBed.center()) < 48.0) {
                myBedGone = true;
            }
        } else if (myBed == null && inGame && spawn != null && !myBedGone) {
            Bed best = null;
            for (Bed b : beds) {
                double d = b.center().distanceTo(spawn);
                if (d < 40.0 && (best == null || d < best.center().distanceTo(spawn))) {
                    best = b;
                }
            }
            myBed = best;
        }
    }

    private static void scanGenerators() {
        List<Generator> out = new ArrayList<>();
        Map<Long, List<ArmorStand>> groups = new HashMap<>();
        for (ArmorStand s : MC.level.getEntitiesOfClass(ArmorStand.class, MC.player.getBoundingBox().inflate(160.0), a -> a.getCustomName() != null)) {
            groups.computeIfAbsent(BlockPos.asLong(s.getBlockX(), 0, s.getBlockZ()), k -> new ArrayList<>()).add(s);
        }
        for (List<ArmorStand> g : groups.values()) {
            boolean diamond = false;
            boolean emerald = false;
            int seconds = -1;
            String tier = "";
            double low = Double.MAX_VALUE;
            Vec3 pos = null;
            for (ArmorStand s : g) {
                String n = strip(s.getCustomName().getString());
                diamond |= n.contains("Diamond");
                emerald |= n.contains("Emerald");
                if (n.toLowerCase(Locale.ROOT).contains("spawn")) {
                    Matcher m = SPAWNS_IN.matcher(n);
                    if (m.find()) {
                        seconds = Integer.parseInt(m.group(1));
                    }
                }
                Matcher t = TIER.matcher(n);
                if (t.find()) {
                    tier = t.group(1);
                }
                if (s.getY() < low) {
                    low = s.getY();
                    pos = s.position();
                }
            }
            if ((diamond || emerald) && pos != null) {
                out.add(new Generator(pos, diamond, seconds, tier));
            }
        }
        generators = out;
    }

    // ------------------------------------------------------------------ helpers

    public static boolean teammate(Player p) {
        Player me = MC.player;
        if (me == null || p == me) {
            return true;
        }
        if (me.isAlliedTo(p)) {
            return true;
        }
        int a = colorOf(me);
        return a != 0xFFFFFFFF && a == colorOf(p);
    }

    /** A player's team colour: the scoreboard team colour, else the dye of their leather chestplate, else white. */
    public static int colorOf(Player p) {
        int c = p.getTeamColor();
        if ((c & 0xFFFFFF) != 0xFFFFFF) {
            return 0xFF000000 | c;
        }
        ItemStack chest = p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST);
        DyedItemColor dye = chest.get(DataComponents.DYED_COLOR);
        return dye != null ? 0xFF000000 | dye.rgb() : 0xFFFFFFFF;
    }

    public static boolean enemy(Player p) {
        return p != MC.player && !p.isSpectator() && !teammate(p);
    }

    public static int count(Item item) {
        int n = 0;
        var inv = MC.player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(item)) {
                n += s.getCount();
            }
        }
        return n;
    }

    /** Draw the Bed Wars HUD elements (one HUD layer for all of them). */
    public static void renderAll(GuiGraphics g, DeltaTracker tracker) {
        if (MC.player == null || MC.options.hideGui) {
            return;
        }
        for (Module m : MODULES) {
            if (m.isActive() && m instanceof Hooks h) {
                Safe.hud(m, g, () -> h.renderHud(g));
            }
        }
    }

    /** HUD panels show during a game, and always while the HUD editor is open. */
    public static boolean showPanels() {
        return HudLayout.editing || inGame && MC.screen == null;
    }

    public static void ping(float pitch) {
        MC.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING, pitch));
    }

    public static void notify(String title, String text, int color) {
        if (Modules.notifications != null) {
            Modules.notifications.push(title, text, color);
        }
    }

    /** Big centred warning text (scaled pixel font), y as a fraction of the screen height. */
    public static void banner(GuiGraphics g, String text, int color, float yFrac, float scale) {
        var font = MC.font;
        int w = g.guiWidth();
        int h = g.guiHeight();
        g.pose().pushMatrix();
        g.pose().translate(w / 2.0F, h * yFrac);
        g.pose().scale(scale, scale);
        int tw = font.width(text);
        g.fill(-tw / 2 - 5, -3, tw / 2 + 5, 11, 0x99000000);
        g.drawString(font, text, -tw / 2, 0, color, true);
        g.pose().popMatrix();
    }
}
