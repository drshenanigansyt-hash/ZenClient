package fr.allan.zenclient.module.modules;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.WorldKey;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Tells whether a base Base Finder found, or a stash Stash Finder found, has been raided, from what the client can see
 * once its chunks are loaded: signs raiders leave ("raided by", "rip", "gg"...), containers and spawners gone since the
 * last look (counts remembered per server in config/zenclient/raidcheck.json), dropped items lying about, and lava or fire
 * placed inside. It cannot see inside chests (the server only sends that when one is opened), so a looted base whose
 * chests were left standing reads as intact.
 */
public class RaidCheck extends Module {
    private static final Pattern RAID_WORDS = Pattern.compile(
        "\\b(raid(ed)?|rip|gg|grief(ed)?|loot(ed)?|taken|stolen|cleared|robbed|ez|was here|l+ ?bozo|nice base|thanks? for)\\b"
    );
    private final Setting.Bool bases = this.add(new Setting.Bool("Bases", "Check the bases Base Finder found", true));
    private final Setting.Bool stashes = this.add(new Setting.Bool("Stashes", "Check the stashes Stash Finder found", true));
    private final Setting.Number margin = this.add(new Setting.Number("Margin", "Also look this many blocks around each base", 8.0, 0.0, 32.0));
    private final Setting.Number debris = this.add(new Setting.Number("Dropped items", "This many items on the ground there counts as raid debris", 6.0, 1.0, 64.0));
    private final Setting.Bool labels = this.add(new Setting.Bool("Labels", "Show the verdict above each base", true));
    private final Setting.Bool alerts = this.add(new Setting.Bool("Alerts", "Tell you when a base turns out raided", true));
    private final Setting.Action forget = this.add(new Setting.Action("Forget counts", "Forget the container counts remembered for this server", this::forgetCounts));
    private final Map<String, RaidCheck.Verdict> verdicts = new HashMap<>();
    private JsonObject memory;
    private String memoryServer = "";
    private boolean memoryDirty;
    private long ticks;

    public RaidCheck() {
        super(
            "Raid Check",
            "Tells whether the bases Base Finder and Stash Finder show have been raided: raid signs, containers or spawners gone since you last saw them, dropped items, lava or fire.",
            Category.UTILITY
        );
    }

    public enum Level {
        RAIDED(0xFFFF4D4D, "Raided"),
        LIKELY(0xFFFF8A3D, "Likely raided"),
        SIGNS(0xFFFFD24D, "Signs of a raid"),
        INTACT(0xFF5CE07A, "Looks intact");

        final int color;
        final String label;

        Level(int color, String label) {
            this.color = color;
            this.label = label;
        }
    }

    public record Verdict(RaidCheck.Level level, String why, AABB box, int containers, int spawners) {
    }

    private record Area(String key, String name, AABB box) {
    }

    /** The verdict for a Base Finder find, or null when its chunks have not been looked at. */
    public RaidCheck.Verdict verdict(String key) {
        return this.verdicts.get(key);
    }

    private List<RaidCheck.Area> areas() {
        List<RaidCheck.Area> out = new ArrayList<>();
        String dim = MC.level.dimension().identifier().toString();
        double m = (Double)this.margin.get();
        if (this.bases.get() && Modules.baseFinder != null) {
            for (BaseFinder.Found f : Modules.baseFinder.all()) {
                if (f.dimension.equals(dim) && f.box != null) {
                    out.add(new RaidCheck.Area("base|" + dim + "|" + f.cx + "," + f.cz, "Base", f.box.inflate(m)));
                }
            }
        }
        if (this.stashes.get() && Modules.stashFinder != null) {
            for (StashFinder.Stash s : Modules.stashFinder.sorted(dim)) {
                AABB box = new AABB(s.minX, s.minY, s.minZ, s.maxX + 1, s.maxY + 1, s.maxZ + 1).inflate(m);
                out.add(new RaidCheck.Area("stash|" + dim + "|" + s.chunkX + "," + s.chunkZ, "Stash", box));
            }
        }
        return out;
    }

    @Override
    public void onTick() {
        if (MC.level == null || MC.player == null) {
            return;
        }
        this.ticks++;
        if (this.ticks % 40L != 0L) {
            return;
        }
        this.loadMemory();
        for (RaidCheck.Area a : this.areas()) {
            if (this.loaded(a.box())) {
                this.check(a);
            }
        }
        if (this.memoryDirty) {
            this.saveMemory();
        }
    }

    /** Every chunk under the area is loaded, so the counts are complete. */
    private boolean loaded(AABB box) {
        for (int cx = SectionPos.blockToSectionCoord(box.minX); cx <= SectionPos.blockToSectionCoord(box.maxX); cx++)
            for (int cz = SectionPos.blockToSectionCoord(box.minZ); cz <= SectionPos.blockToSectionCoord(box.maxZ); cz++)
                if (MC.level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false) == null) return false;
        return true;
    }

    private void check(RaidCheck.Area a) {
        AABB box = a.box();
        int containers = 0;
        int spawners = 0;
        String sign = null;
        int hazards = 0;
        for (int cx = SectionPos.blockToSectionCoord(box.minX); cx <= SectionPos.blockToSectionCoord(box.maxX); cx++) {
            for (int cz = SectionPos.blockToSectionCoord(box.minZ); cz <= SectionPos.blockToSectionCoord(box.maxZ); cz++) {
                LevelChunk chunk = MC.level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                for (Map.Entry<BlockPos, BlockEntity> e : chunk.getBlockEntities().entrySet()) {
                    BlockPos p = e.getKey();
                    if (!box.contains(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5)) continue;
                    BlockEntity be = e.getValue();
                    if (be instanceof ChestBlockEntity || be instanceof BarrelBlockEntity || be instanceof ShulkerBoxBlockEntity) containers++;
                    else if (be instanceof SpawnerBlockEntity) spawners++;
                    else if (sign == null && be instanceof SignBlockEntity s) sign = raidSign(s);
                }
                hazards += hazards(chunk, box);
            }
        }
        int items = 0;
        for (ItemEntity item : MC.level.getEntitiesOfClass(ItemEntity.class, box)) items += item.getItem().getCount();

        // compare with the counts remembered from earlier looks
        JsonObject seen = this.memory.has(a.key()) ? this.memory.getAsJsonObject(a.key()) : null;
        int beforeContainers = seen == null ? containers : seen.get("containers").getAsInt();
        int beforeSpawners = seen == null ? spawners : seen.get("spawners").getAsInt();
        if (seen == null || containers > beforeContainers || spawners > beforeSpawners) {
            JsonObject o = new JsonObject();
            o.addProperty("containers", Math.max(containers, beforeContainers));
            o.addProperty("spawners", Math.max(spawners, beforeSpawners));
            this.memory.add(a.key(), o);
            this.memoryDirty = true;
            beforeContainers = Math.max(containers, beforeContainers);
            beforeSpawners = Math.max(spawners, beforeSpawners);
        }
        int lostContainers = beforeContainers - containers;
        int lostSpawners = beforeSpawners - spawners;

        RaidCheck.Level level;
        String why;
        if (sign != null) {
            level = RaidCheck.Level.RAIDED;
            why = Lang.f("sign: \"%s\"", sign);
        } else if (lostSpawners > 0 || beforeContainers >= 3 && lostContainers * 10 >= beforeContainers * 3) {
            level = RaidCheck.Level.LIKELY;
            why = Lang.f("%d containers and %d spawners gone since you last saw it", lostContainers, lostSpawners);
        } else if (containers == 0 && spawners == 0 && (items >= (Double)this.debris.get() || hazards > 0)) {
            level = RaidCheck.Level.LIKELY;
            why = Lang.t("no containers left, and debris or lava/fire");
        } else if (items >= (Double)this.debris.get() || hazards > 0) {
            level = RaidCheck.Level.SIGNS;
            why = hazards > 0 ? Lang.f("%d lava or fire blocks inside", hazards) : Lang.f("%d dropped items lying there", items);
        } else {
            level = RaidCheck.Level.INTACT;
            why = Lang.f("%d containers, %d spawners", containers, spawners);
        }
        RaidCheck.Verdict v = new RaidCheck.Verdict(level, why, a.box(), containers, spawners);
        RaidCheck.Verdict old = this.verdicts.put(a.key(), v);
        boolean worse = old == null ? level.ordinal() <= RaidCheck.Level.LIKELY.ordinal() : level.ordinal() < old.level().ordinal();
        if (worse && this.alerts.get()) {
            Vec3 c = box.getCenter();
            String text = Lang.f("%s at %d %d: %s (%s)", Lang.t(a.name()), (int)c.x, (int)c.z, Lang.t(level.label), why);
            if (Modules.notifications != null && Modules.notifications.isActive()) {
                Modules.notifications.push("Raid Check", text, level.color);
            } else {
                MC.player.displayClientMessage(Component.literal("[Raid Check] " + text), false);
            }
        }
    }

    /** The text of a sign raiders leave, or null. */
    private static String raidSign(SignBlockEntity sign) {
        StringBuilder text = new StringBuilder();
        for (boolean front : new boolean[]{true, false}) {
            for (int i = 0; i < 4; i++) {
                String line = (front ? sign.getFrontText() : sign.getBackText()).getMessage(i, false).getString().trim();
                if (!line.isEmpty()) text.append(text.length() > 0 ? " " : "").append(line);
            }
        }
        String t = text.toString();
        return RAID_WORDS.matcher(t.toLowerCase(Locale.ROOT)).find() ? (t.length() > 40 ? t.substring(0, 40) + "…" : t) : null;
    }

    /** Lava and fire placed inside the area (sections without any are skipped by their palette). */
    private static int hazards(LevelChunk chunk, AABB box) {
        int n = 0;
        LevelChunkSection[] sections = chunk.getSections();
        int baseX = chunk.getPos().getMinBlockX();
        int baseZ = chunk.getPos().getMinBlockZ();
        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection s = sections[i];
            if (s == null || s.hasOnlyAir() || !s.getStates().maybeHas(RaidCheck::hazard)) continue;
            int baseY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
            if (baseY + 16 < box.minY || baseY > box.maxY) continue;
            for (int y = 0; y < 16; y++)
                for (int z = 0; z < 16; z++)
                    for (int x = 0; x < 16; x++)
                        if (hazard(s.getBlockState(x, y, z)) && box.contains(baseX + x + 0.5, baseY + y + 0.5, baseZ + z + 0.5)) n++;
        }
        return n;
    }

    private static boolean hazard(BlockState state) {
        return state.is(Blocks.LAVA) || state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE);
    }

    // ---- memory per server ----

    private Path memoryFile() {
        return Config.directory().resolve("raidcheck.json");
    }

    private void loadMemory() {
        String server = WorldKey.current();
        if (this.memory != null && server.equals(this.memoryServer)) {
            return;
        }
        this.memoryServer = server;
        this.verdicts.clear();
        JsonObject all;
        try {
            all = JsonParser.parseString(Files.readString(this.memoryFile())).getAsJsonObject();
        } catch (IOException | RuntimeException e) {
            all = new JsonObject();
        }
        this.memory = all.has(server) ? all.getAsJsonObject(server) : new JsonObject();
    }

    private void saveMemory() {
        this.memoryDirty = false;
        try {
            JsonObject all;
            try {
                all = JsonParser.parseString(Files.readString(this.memoryFile())).getAsJsonObject();
            } catch (IOException | RuntimeException e) {
                all = new JsonObject();
            }
            all.add(this.memoryServer, this.memory);
            Files.createDirectories(this.memoryFile().getParent());
            Files.writeString(this.memoryFile(), all.toString());
        } catch (IOException ignored) {
        }
    }

    private void forgetCounts() {
        if (this.memory != null) {
            this.memory = new JsonObject();
            this.memoryDirty = true;
            this.verdicts.clear();
        }
    }

    public void renderLabels(GuiGraphics g, DeltaTracker tracker) {
        if (!this.isActive() || !this.labels.get() || this.verdicts.isEmpty() || MC.options.hideGui || MC.screen != null || MC.player == null) {
            return;
        }
        Vec3 me = MC.player.position();
        for (RaidCheck.Verdict v : this.verdicts.values()) {
            Vec3 c = v.box().getCenter();
            if (c.distanceToSqr(me) > 512 * 512) continue;
            LeakFinder.drawTag(g, new Vec3(c.x, v.box().maxY + 1.4, c.z), Lang.t(v.level().label) + " · " + v.why(), v.level().color);
        }
    }
}
