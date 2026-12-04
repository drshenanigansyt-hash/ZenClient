package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.ChunkQueue;
import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.render.EspRenderer;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.WorldKey;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEventPacket;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.lighting.LayerLightEventListener;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class LeakFinder extends EspModule {
    private static final String[] SOUND_WORDS = {
        "chest", "barrel", "shulker_box", "door", "fence_gate", "piston", "lever", "button", "pressure_plate", "tripwire", "anvil",
        "enchantment_table", "smithing_table", "grindstone", "loom", "stonecutter", "cartography_table", "brewing_stand", "beacon",
        "respawn_anchor", "lodestone", "composter", "note_block", "bell", "crafter", "copper_bulb", "dispenser", "hopper", "jukebox", "lectern"
    };
    private static final String[] PLAYER_SOUNDS = {
        "entity.player.", "item.", "entity.generic.eat", "entity.generic.drink", "entity.firework_rocket.", "entity.ender_pearl.",
        "entity.experience_bottle.", "entity.splash_potion.", "entity.arrow.shoot", "entity.tnt.primed", "entity.wind_charge."
    };
    private static final String[] BUILT_ENDINGS = {
        "_planks", "_stairs", "_slab", "_wall", "_fence", "_fence_gate", "_door", "_trapdoor", "glass", "glass_pane", "_wool", "_carpet",
        "_concrete", "_bed", "_sign", "_banner", "_button", "_pressure_plate", "torch", "lantern", "rail", "candle", "_bricks", "chain"
    };
    private static final Set<String> BUILT = Set.of(
        "crafting_table", "redstone_wire", "repeater", "comparator", "observer", "piston", "sticky_piston", "tnt", "glowstone", "sea_lantern",
        "scaffolding", "ladder", "lever", "target", "note_block", "redstone_block", "redstone_lamp", "iron_bars", "bookshelf", "end_rod",
        "slime_block", "honey_block", "shroomlight", "jack_o_lantern"
    );
    private static final List<Property<?>> SWITCHES = List.of(
        BlockStateProperties.OPEN, BlockStateProperties.POWERED, BlockStateProperties.LIT, BlockStateProperties.EXTENDED, BlockStateProperties.POWER,
        BlockStateProperties.NOTE, BlockStateProperties.TRIGGERED, BlockStateProperties.ENABLED, BlockStateProperties.HAS_BOOK,
        BlockStateProperties.HAS_RECORD, BlockStateProperties.OCCUPIED, BlockStateProperties.BITES, BlockStateProperties.LOCKED,
        BlockStateProperties.DELAY, BlockStateProperties.MODE_COMPARATOR, BlockStateProperties.CRAFTING
    );
    private static final int MAX_MARKS = 4000;
    private final Setting.Bool lights = this.add(
        new Setting.Bool("Hidden lights", "Light the server sends from blocks it hides: a lit spot with no torch, lantern or glowstone you can see means a hidden one", true)
    );
    private final Setting.Number minLight = this.add(
        new Setting.Number("Min light", "Only hidden lights at least this bright (torch 14, lantern and glowstone 15, soul torch 10, redstone torch 7)", 10.0, 1.0, 15.0)
    );
    private final Setting.Bool skipLava = this.add(
        new Setting.Bool("Ignore lava pools", "A bright spot next to another one just as bright is taken for lava and skipped", true)
    );
    private final Setting.Bool otherDimensions = this.add(
        new Setting.Bool("Nether and End lights", "Also look for hidden lights in the Nether and the End, where many lights are natural", false)
    );
    private final Setting.Bool sounds = this.add(
        new Setting.Bool("Sounds", "Sounds the server sends from where they happen: chests, doors, pistons, anvils, placed blocks, players eating or swapping armour", true)
    );
    private final Setting.Bool mobSounds = this.add(new Setting.Bool("Mob sounds", "Also mob sounds (many in one spot underground can be a mob farm)", false));
    private final Setting.Bool blockEvents = this.add(
        new Setting.Bool("Block events", "Chests and shulker boxes opened, pistons moving, note blocks, bells and active spawners, with the real block named", true)
    );
    private final Setting.Bool breaks = this.add(new Setting.Bool("Blocks broken", "Blocks other players break, with the real block named", true));
    private final Setting.Bool changes = this.add(
        new Setting.Bool("Blocks changed", "Blocks other players place or switch (doors, levers, lamps, redstone), as the server sends them", true)
    );
    private final Setting.Bool global = this.add(
        new Setting.Bool("Server-wide events", "Wither spawns, end portals opening and dragon deaths anywhere on the server, at their coordinates", true)
    );
    private final Setting.Number near = this.add(new Setting.Number("Ignore near you", "Skip what happens within this many blocks of you (your own doing)", 6.0, 0.0, 32.0));
    private final Setting.Number keep = this.add(new Setting.Number("Keep for", "Seconds a sound or event mark stays (hidden lights stay while you are in the world)", 120.0, 10.0, 1800.0).curved(2.0));
    private final Setting.Number range = this.add(new Setting.Number("Range", "Show marks up to this far (blocks); server-wide events always show", 256.0, 32.0, 4096.0).curved(2.0));
    private final Setting.Bool labels = this.add(new Setting.Bool("Labels", "Name what was heard or seen above each mark", true));
    private final Setting.Bool alerts = this.add(new Setting.Bool("Alerts", "Tell you when something new turns up", true));
    private final Setting.Action forget = this.add(new Setting.Action("Forget all", "Clear every mark", this::clearAll));
    private final Map<String, LeakFinder.Mark> marks = new LinkedHashMap<>();
    private final Map<Long, Set<String>> lightsByChunk = new HashMap<>();
    private final List<LeakFinder.Mark> fresh = new ArrayList<>();
    private final ChunkQueue chunks = new ChunkQueue();
    private final List<EspModule.Target> targets = new ArrayList<>();
    private String context = "";
    private long ticks;

    public LeakFinder() {
        super("Leak Finder", "Shows what the server still gives away about places it hides: hidden lights, sounds, opened chests, broken and placed blocks.");
    }

    private enum Kind {
        LIGHT(0xFFFFD24A),
        SOUND(0xFF4AD7FF),
        BLOCK(0xFFB86BFF),
        BROKEN(0xFFFF8A4A),
        CHANGED(0xFF7CFF6B),
        GLOBAL(0xFFFF4A6B);

        final int color;

        Kind(int color) {
            this.color = color;
        }
    }

    private static final class Mark {
        final LeakFinder.Kind kind;
        final BlockPos pos;
        String what;
        int count = 1;
        long last;

        Mark(LeakFinder.Kind kind, BlockPos pos, String what, long now) {
            this.kind = kind;
            this.pos = pos;
            this.what = what;
            this.last = now;
        }
    }

    private static String key(LeakFinder.Kind kind, BlockPos p) {
        // Sounds and events from one spot land a block or so apart: merge them on a 2-block grid
        int shift = kind == LeakFinder.Kind.LIGHT ? 0 : 1;
        return kind.ordinal() + "|" + (p.getX() >> shift) + "|" + (p.getY() >> shift) + "|" + (p.getZ() >> shift);
    }

    private static String name(Block block) {
        return block.getName().getString();
    }

    private static String path(Block block) {
        return BuiltInRegistries.BLOCK.getKey(block).getPath();
    }

    private void clearAll() {
        this.marks.clear();
        this.lightsByChunk.clear();
        this.fresh.clear();
        this.targets.clear();
        this.chunks.clear();
    }

    @Override
    public void onDisable() {
        this.clearAll();
    }

    @Override
    public void onReload() {
        this.chunks.rescanAll();
    }

    private void mark(LeakFinder.Kind kind, BlockPos pos, String what) {
        if (this.isActive() && MC.player != null && MC.level != null) {
            double minDist = this.near.get();
            boolean anywhere = kind == LeakFinder.Kind.GLOBAL || kind == LeakFinder.Kind.LIGHT;
            if (anywhere || !(MC.player.position().distanceToSqr(Vec3.atCenterOf(pos)) < minDist * minDist)) {
                long now = System.currentTimeMillis();
                String k = key(kind, pos);
                LeakFinder.Mark m = this.marks.get(k);
                if (m == null) {
                    if (this.marks.size() >= MAX_MARKS) {
                        this.dropOldest();
                    }

                    m = new LeakFinder.Mark(kind, pos.immutable(), what, now);
                    this.marks.put(k, m);
                    this.fresh.add(m);
                } else {
                    m.count++;
                    m.what = what;
                    m.last = now;
                }
            }
        }
    }

    private void dropOldest() {
        String oldest = null;
        long time = Long.MAX_VALUE;

        for (Map.Entry<String, LeakFinder.Mark> e : this.marks.entrySet()) {
            if (e.getValue().kind != LeakFinder.Kind.LIGHT && e.getValue().last < time) {
                time = e.getValue().last;
                oldest = e.getKey();
            }
        }

        if (oldest != null) {
            this.marks.remove(oldest);
        }
    }

    public void onSound(ClientboundSoundPacket packet) {
        if (this.isActive() && this.sounds.get()) {
            String path = packet.getSound().value().location().getPath();
            boolean mob = packet.getSource() == SoundSource.HOSTILE || packet.getSource() == SoundSource.NEUTRAL;
            if (mob ? this.mobSounds.get() && path.startsWith("entity.") : interesting(path)) {
                this.mark(LeakFinder.Kind.SOUND, BlockPos.containing(packet.getX(), packet.getY(), packet.getZ()), pretty(path));
            }
        }
    }

    private static boolean interesting(String path) {
        if (path.startsWith("block.")) {
            if (path.endsWith(".place")) {
                return true;
            }

            for (String word : SOUND_WORDS) {
                if (path.contains(word)) {
                    return true;
                }
            }

            return false;
        }

        for (String start : PLAYER_SOUNDS) {
            if (path.startsWith(start)) {
                return true;
            }
        }

        return false;
    }

    private static String pretty(String path) {
        int dot = path.indexOf('.');
        return (dot >= 0 ? path.substring(dot + 1) : path).replace('.', ' ').replace('_', ' ');
    }

    public void onLevelEvent(ClientboundLevelEventPacket packet) {
        if (this.isActive()) {
            int type = packet.getType();
            BlockPos pos = packet.getPos();
            if (type == LevelEvent.SOUND_WITHER_BOSS_SPAWN || type == LevelEvent.SOUND_DRAGON_DEATH || type == LevelEvent.SOUND_END_PORTAL_SPAWN) {
                if (this.global.get()) {
                    String what = type == LevelEvent.SOUND_WITHER_BOSS_SPAWN
                        ? Lang.t("Wither spawned")
                        : (type == LevelEvent.SOUND_DRAGON_DEATH ? Lang.t("Dragon killed") : Lang.t("End portal opened"));
                    this.mark(LeakFinder.Kind.GLOBAL, pos, what);
                }
            } else if (type == LevelEvent.PARTICLES_DESTROY_BLOCK) {
                BlockState state = Block.stateById(packet.getData());
                if (this.breaks.get() && !state.isAir()) {
                    this.mark(LeakFinder.Kind.BROKEN, pos, Lang.f("%s broken", name(state.getBlock())));
                }
            } else if (this.sounds.get()) {
                String what = switch (type) {
                    case LevelEvent.SOUND_ANVIL_USED -> "anvil used";
                    case LevelEvent.SOUND_GRINDSTONE_USED -> "grindstone used";
                    case LevelEvent.SOUND_SMITHING_TABLE_USED -> "smithing table used";
                    case LevelEvent.SOUND_BREWING_STAND_BREW -> "potion brewed";
                    case LevelEvent.SOUND_DISPENSER_DISPENSE, LevelEvent.SOUND_DISPENSER_FAIL, LevelEvent.SOUND_DISPENSER_PROJECTILE_LAUNCH,
                         LevelEvent.PARTICLES_SHOOT_SMOKE -> "dispenser fired";
                    case LevelEvent.SOUND_CRAFTER_CRAFT, LevelEvent.SOUND_CRAFTER_FAIL -> "crafter used";
                    case LevelEvent.COMPOSTER_FILL -> "composter filled";
                    case LevelEvent.PARTICLES_AND_SOUND_PLANT_GROWTH -> "bone meal used";
                    case LevelEvent.SOUND_PLAY_JUKEBOX_SONG -> "jukebox playing";
                    case LevelEvent.REDSTONE_TORCH_BURNOUT -> "redstone clock";
                    case LevelEvent.END_PORTAL_FRAME_FILL -> "eye of ender placed";
                    case LevelEvent.PARTICLES_AND_SOUND_WAX_ON, LevelEvent.PARTICLES_WAX_OFF, LevelEvent.PARTICLES_SCRAPE -> "copper worked";
                    default -> null;
                };
                if (what != null) {
                    this.mark(LeakFinder.Kind.SOUND, pos, Lang.t(what));
                }
            }
        }
    }

    public void onBlockEvent(ClientboundBlockEventPacket packet) {
        if (this.isActive() && this.blockEvents.get()) {
            Block block = packet.getBlock();
            String path = path(block);
            String what = null;
            if (path.contains("chest") || path.contains("shulker_box")) {
                if (packet.getB0() == 1) {
                    what = packet.getB1() > 0 ? Lang.f("%s opened", name(block)) : Lang.f("%s closed", name(block));
                }
            } else if (block == Blocks.PISTON || block == Blocks.STICKY_PISTON) {
                what = Lang.f("%s moved", name(block));
            } else if (block == Blocks.NOTE_BLOCK) {
                what = Lang.f("%s played", name(block));
            } else if (block == Blocks.BELL) {
                what = Lang.f("%s rang", name(block));
            } else if (block == Blocks.SPAWNER || block == Blocks.TRIAL_SPAWNER) {
                what = Lang.f("%s spawning", name(block));
            }

            if (what != null) {
                this.mark(LeakFinder.Kind.BLOCK, packet.getPos(), what);
            }
        }
    }

    public void onBlockChange(BlockPos pos, BlockState old, BlockState neu) {
        if (this.isActive() && this.changes.get() && old != neu) {
            String what = describeChange(old, neu);
            if (what != null) {
                this.mark(LeakFinder.Kind.CHANGED, pos, what);
            }
        }
    }

    private static String describeChange(BlockState old, BlockState neu) {
        Block ob = old.getBlock();
        Block nb = neu.getBlock();
        if (ob instanceof LiquidBlock || nb instanceof LiquidBlock || nb == Blocks.BUBBLE_COLUMN || ob == Blocks.BUBBLE_COLUMN) {
            return null;
        }

        if (ob == nb) {
            String p = path(nb);
            if (p.contains("redstone_ore") || p.contains("sculk")) {
                return null;
            }

            for (Property<?> property : SWITCHES) {
                if (old.hasProperty(property) && !Objects.equals(old.getValues().get(property), neu.getValues().get(property))) {
                    if (property == BlockStateProperties.OPEN) {
                        return Lang.f(neu.getValue(BlockStateProperties.OPEN) ? "%s opened" : "%s closed", name(nb));
                    }

                    if (property == BlockStateProperties.LIT) {
                        return Lang.f(neu.getValue(BlockStateProperties.LIT) ? "%s lit" : "%s went out", name(nb));
                    }

                    return Lang.f("%s switched", name(nb));
                }
            }

            return null;
        }

        if (neu.isAir() || !(neu.hasBlockEntity() && !old.hasBlockEntity() || built(nb))) {
            return null;
        }

        // Placing replaces air or something soft; a solid block turning into it is the server showing what it hid
        return old.isAir() || old.canBeReplaced() ? Lang.f("%s placed", name(nb)) : Lang.f("%s revealed", name(nb));
    }

    private static boolean built(Block block) {
        String p = path(block);
        if (BUILT.contains(p)) {
            return true;
        }

        for (String end : BUILT_ENDINGS) {
            if (p.endsWith(end)) {
                return true;
            }
        }

        return false;
    }

    private boolean lightsHere() {
        return this.lights.get() && (this.otherDimensions.get() || MC.level.dimension() == Level.OVERWORLD);
    }

    private void scanLights(LevelChunk chunk) {
        ChunkPos cp = chunk.getPos();
        LayerLightEventListener light = MC.level.getLightEngine().getLayerListener(LightLayer.BLOCK);
        int min = this.minLight.get().intValue();
        Set<String> found = new HashSet<>();
        LevelChunkSection[] sections = chunk.getSections();

        for (int i = 0; i < sections.length; i++) {
            int sy = MC.level.getSectionYFromSectionIndex(i);
            DataLayer layer = light.getDataLayerData(SectionPos.of(cp.x, sy, cp.z));
            if (layer != null && !layer.isDefinitelyHomogenous()) {
                LevelChunkSection section = sections[i];

                for (int y = 0; y < 16; y++) {
                    for (int z = 0; z < 16; z++) {
                        for (int x = 0; x < 16; x++) {
                            int level = layer.get(x, y, z);
                            if (level >= min && section.getBlockState(x, y, z).getLightEmission() < level) {
                                BlockPos pos = new BlockPos(cp.getMinBlockX() + x, SectionPos.sectionToBlockCoord(sy) + y, cp.getMinBlockZ() + z);
                                if (this.isSource(light, layer, x, y, z, pos, level)) {
                                    String k = key(LeakFinder.Kind.LIGHT, pos);
                                    found.add(k);
                                    if (!this.marks.containsKey(k)) {
                                        this.mark(LeakFinder.Kind.LIGHT, pos, lightName(level));
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Set<String> before = this.lightsByChunk.put(cp.toLong(), found);
        if (before != null) {
            for (String k : before) {
                if (!found.contains(k)) {
                    this.marks.remove(k);
                }
            }
        }
    }

    // Every lit block gets its light from a neighbour one level brighter, so a block no neighbour outshines is where the light comes from
    private boolean isSource(LayerLightEventListener light, DataLayer layer, int x, int y, int z, BlockPos pos, int level) {
        for (Direction d : Direction.values()) {
            int nx = x + d.getStepX();
            int ny = y + d.getStepY();
            int nz = z + d.getStepZ();
            int other;
            if (nx >= 0 && nx < 16 && ny >= 0 && ny < 16 && nz >= 0 && nz < 16) {
                other = layer.get(nx, ny, nz);
            } else {
                BlockPos n = pos.relative(d);
                if (d.getAxis() != Direction.Axis.Y && MC.level.getChunkSource().getChunk(n.getX() >> 4, n.getZ() >> 4, ChunkStatus.FULL, false) == null) {
                    return false;
                }

                other = light.getLightValue(n);
            }

            if (other > level || other == level && level == 15 && this.skipLava.get()) {
                return false;
            }
        }

        return true;
    }

    private static String lightName(int level) {
        String guess = switch (level) {
            case 15 -> Lang.t("lantern, glowstone or lava?");
            case 14 -> Lang.t("torch?");
            case 13 -> Lang.t("lit furnace?");
            case 10 -> Lang.t("soul torch or lantern?");
            case 7 -> Lang.t("redstone torch?");
            default -> "";
        };
        return guess.isEmpty() ? Lang.f("Hidden light %d", level) : Lang.f("Hidden light %d", level) + " (" + guess + ")";
    }

    @Override
    public void onTick() {
        if (MC.level != null && MC.player != null) {
            this.ticks++;
            String now = WorldKey.current() + "|" + MC.level.dimension().identifier();
            if (!now.equals(this.context)) {
                this.context = now;
                this.clearAll();
            }

            if (this.lightsHere()) {
                ChunkPos center = MC.player.chunkPosition();
                if (this.ticks % 20L == 0L && this.chunks.isEmpty()) {
                    this.chunks.refill(MC.level, center.x, center.z, Math.min(32, MC.options.getEffectiveRenderDistance() + 1), this.ticks, 600L);
                }

                long deadline = System.nanoTime() + 600000L;
                int done = 0;

                while (!this.chunks.isEmpty() && (done == 0 || System.nanoTime() < deadline)) {
                    long pos = this.chunks.poll();
                    LevelChunk chunk = MC.level.getChunkSource().getChunk(ChunkPos.getX(pos), ChunkPos.getZ(pos), ChunkStatus.FULL, false);
                    if (chunk != null) {
                        this.scanLights(chunk);
                        this.chunks.scanned(pos, this.ticks);
                        done++;
                    }
                }
            }

            long time = System.currentTimeMillis();
            long keepMs = (long)(this.keep.get() * 1000.0);
            this.marks.values().removeIf(m -> m.kind != LeakFinder.Kind.LIGHT && time - m.last > keepMs);
            if (this.ticks % 100L == 0L) {
                this.announce();
            }

            if (this.ticks % 5L == 0L) {
                this.rebuildTargets(time, keepMs);
            }
        }
    }

    private void announce() {
        this.fresh.removeIf(m -> !this.marks.containsValue(m));
        if (!this.fresh.isEmpty() && this.alerts.get()) {
            LeakFinder.Mark first = this.fresh.get(0);
            String text = Lang.f("%s at %d %d %d", first.what, first.pos.getX(), first.pos.getY(), first.pos.getZ());
            if (this.fresh.size() > 1) {
                text = Lang.f("%s (+%d more)", text, this.fresh.size() - 1);
            }

            if (Modules.notifications != null && Modules.notifications.isActive()) {
                Modules.notifications.push("Leak Finder", text, first.kind.color);
            } else {
                MC.player.displayClientMessage(Component.literal("[Leak Finder] " + text), false);
            }
        }

        this.fresh.clear();
    }

    private void rebuildTargets(long time, long keepMs) {
        this.targets.clear();
        double max = this.range.get();
        // From the camera, not the body, so a Freecam flight shows the marks it passes
        Vec3 view = MC.gameRenderer.getMainCamera().position();

        for (Map.Entry<String, LeakFinder.Mark> e : this.marks.entrySet()) {
            LeakFinder.Mark m = e.getValue();
            if (m.kind == LeakFinder.Kind.GLOBAL || view.distanceToSqr(Vec3.atCenterOf(m.pos)) <= max * max) {
                float fade = m.kind == LeakFinder.Kind.LIGHT ? 1.0F : Math.max(0.35F, 1.0F - (float)(time - m.last) / (float)keepMs);
                this.targets.add(new EspModule.Target(new AABB(m.pos).inflate(0.05), EspRenderer.alpha(m.kind.color, fade), e.getKey(), m.what));
            }
        }

        this.setCount(this.marks.size());
    }

    @Override
    public void collect(Vec3 cameraPos, float tickDelta, List<EspModule.Target> out) {
        out.addAll(this.targets);
    }

    public void renderLabels(GuiGraphics g, DeltaTracker tracker) {
        if (this.isActive() && this.labels.get() && !this.targets.isEmpty() && !MC.options.hideGui && MC.screen == null && MC.player != null) {
            Vec3 me = MC.player.position();
            Vec3 view = MC.gameRenderer.getMainCamera().position();
            List<EspModule.Target> nearest = new ArrayList<>(this.targets);
            nearest.sort(Comparator.comparingDouble(t -> t.box().getCenter().distanceToSqr(view)));

            for (EspModule.Target t : nearest.subList(0, Math.min(24, nearest.size()))) {
                LeakFinder.Mark m = this.marks.get(t.key());
                if (m != null) {
                    String text = (m.count > 1 ? m.what + " x" + m.count : m.what) + " · " + Math.round(Math.sqrt(t.box().getCenter().distanceToSqr(me))) + "m";
                    drawTag(g, new Vec3(t.box().getCenter().x, t.box().maxY + 0.4, t.box().getCenter().z), text, m.kind.color);
                }
            }
        }
    }

    public static void drawTag(GuiGraphics g, Vec3 at, String text, int color) {
        float[] screen = EspRenderer.project(at, g.guiWidth(), g.guiHeight());
        if (screen != null) {
            Font font = MC.font;
            Theme t = ThemeManager.current();
            int w = font.width(text);
            g.pose().pushMatrix();
            g.pose().translate(screen[0], screen[1]);
            g.pose().scale(0.8F, 0.8F);
            g.fill(-w / 2 - 3, -2, w / 2 + 3, 10, -1341124584);
            g.fill(-w / 2 - 3, 10, w / 2 + 3, 11, color);
            g.drawString(font, text, -w / 2, 0, t.headerText);
            g.pose().popMatrix();
        }
    }
}
