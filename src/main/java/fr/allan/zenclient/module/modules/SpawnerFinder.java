package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Spawners in the loaded chunks with the mob they spawn (the spinning mob the server sends for the cage) and, where the
 * server shows one, the stack size from the hologram above it (DonutSMP stacks many spawners in one block). Rescanned
 * every second. Spawner Profit reads the same list.
 */
public class SpawnerFinder extends EspModule {
    private static final Pattern NUMBER = Pattern.compile("(\\d[\\d,]*)");
    private final Setting.Bool labels = this.add(new Setting.Bool("Labels", "Name the mob and stack size above each spawner", true));
    private final Setting.Bool alerts = this.add(new Setting.Bool("Alerts", "Tell you when a new spawner turns up", true));
    private final List<SpawnerFinder.Spawner> found = new ArrayList<>();
    private final List<EspModule.Target> targets = new ArrayList<>();
    private final Set<Long> announced = new HashSet<>();
    private long ticks;

    public record Spawner(BlockPos pos, String mobId, String mob, int stack) {
    }

    public SpawnerFinder() {
        super("Spawner Finder", "Spawners in the chunks around you, with the mob they spawn and their stack size when the server shows it.");
    }

    /** Every spawner in the loaded chunks within the render distance. */
    public static List<SpawnerFinder.Spawner> scan() {
        List<SpawnerFinder.Spawner> out = new ArrayList<>();
        if (MC.level == null || MC.player == null) return out;
        ChunkPos center = MC.player.chunkPosition();
        int r = MC.options.getEffectiveRenderDistance() + 1;
        for (int cx = center.x - r; cx <= center.x + r; cx++)
            for (int cz = center.z - r; cz <= center.z + r; cz++) {
                LevelChunk chunk = MC.level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                for (Map.Entry<BlockPos, BlockEntity> e : chunk.getBlockEntities().entrySet()) {
                    if (e.getValue() instanceof SpawnerBlockEntity spawner) {
                        Entity mob = spawner.getSpawner().getOrCreateDisplayEntity(MC.level, e.getKey());
                        String id = mob == null ? "" : BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getPath();
                        String name = mob == null ? Lang.t("Empty") : mob.getType().getDescription().getString();
                        out.add(new SpawnerFinder.Spawner(e.getKey().immutable(), id, name, stackSize(e.getKey())));
                    }
                }
            }
        return out;
    }

    /** The number on a hologram (text display or named entity) just above the spawner, else 1. */
    private static int stackSize(BlockPos pos) {
        AABB above = new AABB(pos).inflate(0.6, 0, 0.6).expandTowards(0, 3, 0);
        for (Entity e : MC.level.getEntitiesOfClass(Entity.class, above)) {
            String text = e instanceof Display.TextDisplay td ? td.getText().getString() : e.hasCustomName() ? e.getCustomName().getString() : null;
            if (text == null) continue;
            Matcher m = NUMBER.matcher(text);
            if (m.find()) {
                try {
                    return Math.max(1, Integer.parseInt(m.group(1).replace(",", "")));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return 1;
    }

    public List<SpawnerFinder.Spawner> found() {
        return this.found;
    }

    static int colorFor(String mob) {
        int h = mob.hashCode();
        return 0xFF000000 | (0x60 + (h & 0x7F)) << 16 | (0x60 + (h >> 8 & 0x7F)) << 8 | (0x60 + (h >> 16 & 0x7F));
    }

    @Override
    public void onTick() {
        if (MC.level == null || ++this.ticks % 20L != 0L) return;
        this.found.clear();
        this.found.addAll(scan());
        this.targets.clear();
        List<SpawnerFinder.Spawner> fresh = new ArrayList<>();
        for (SpawnerFinder.Spawner s : this.found) {
            this.targets.add(new EspModule.Target(new AABB(s.pos()), colorFor(s.mobId()), s.pos(), s.mob()));
            if (this.announced.add(s.pos().asLong())) fresh.add(s);
        }
        this.setCount(this.found.size());
        if (!fresh.isEmpty() && this.alerts.get() && MC.player != null && this.ticks > 40L) {
            SpawnerFinder.Spawner s = fresh.get(0);
            String text = Lang.f("%s spawner at %d %d %d", s.mob(), s.pos().getX(), s.pos().getY(), s.pos().getZ()) + (fresh.size() > 1 ? Lang.f(" (+%d more)", fresh.size() - 1) : "");
            if (Modules.notifications != null && Modules.notifications.isActive()) Modules.notifications.push("Spawner Finder", text, colorFor(s.mobId()));
            else MC.player.displayClientMessage(Component.literal("[Spawner Finder] " + text), false);
        }
    }

    @Override
    public void onDisable() {
        this.found.clear();
        this.targets.clear();
        this.announced.clear();
    }

    @Override
    public void collect(Vec3 cameraPos, float tickDelta, List<EspModule.Target> out) {
        out.addAll(this.targets);
    }

    public void renderLabels(GuiGraphics g, DeltaTracker tracker) {
        if (!this.isActive() || !this.labels.get() || this.found.isEmpty() || MC.options.hideGui || MC.screen != null || MC.player == null) return;
        Vec3 me = MC.player.position();
        List<SpawnerFinder.Spawner> near = new ArrayList<>(this.found);
        near.sort(Comparator.comparingDouble(s -> s.pos().getCenter().distanceToSqr(me)));
        for (SpawnerFinder.Spawner s : near.subList(0, Math.min(24, near.size()))) {
            String text = s.mob() + (s.stack() > 1 ? " ×" + s.stack() : "") + " · " + Math.round(Math.sqrt(s.pos().getCenter().distanceToSqr(me))) + "m";
            LeakFinder.drawTag(g, s.pos().getCenter().add(0, 0.9, 0), text, colorFor(s.mobId()));
        }
    }
}
