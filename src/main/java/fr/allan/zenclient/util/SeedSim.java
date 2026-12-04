package fr.allan.zenclient.util;

import fr.allan.zenclient.mixin.HeightRangePlacementAccessor;
import fr.allan.zenclient.mixin.NoiseFillInvoker;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.IdMapper;
import net.minecraft.core.QuartPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.CarvingMask;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.Strategy;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.carver.CarvingContext;
import net.minecraft.world.level.levelgen.carver.ConfiguredWorldCarver;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import net.minecraft.world.level.levelgen.feature.ScatteredOreFeature;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import net.minecraft.world.level.levelgen.heightproviders.HeightProvider;
import net.minecraft.world.level.levelgen.placement.BiomeFilter;
import net.minecraft.world.level.levelgen.placement.CountPlacement;
import net.minecraft.world.level.levelgen.placement.HeightRangePlacement;
import net.minecraft.world.level.levelgen.placement.InSquarePlacement;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.RarityFilter;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/**
 * Works out where vanilla 1.21.11 world generation puts ores for a seed, with no world and no server.
 *
 * <p>Terrain is the game's own code run on private chunks: noise fill (aquifers, noise caves, the big copper/iron
 * veins), the bedrock layers of the surface rules and the carvers (old caves, canyons). Ores then follow
 * {@code ChunkGenerator.applyBiomeDecoration}: same decoration and feature seeds, same feature order, the placement
 * modifiers and {@code OreFeature}/{@code ScatteredOreFeature} replayed block by block on that terrain, so the random
 * numbers line up vein after vein. Left out: structures (mineshafts, the terrain they bend), earlier features
 * (geodes, lava lakes, dungeons) and the surface layer, so a few predictions near those are off.
 *
 * <p>Terrain can be built on any thread (it goes to the pool given to {@link #create}); {@link #decorate},
 * {@link #forget} and {@link #resetDecorations} must all be called from one thread.
 */
public final class SeedSim {
    /**
     * Blocks an ore blob can turn stone into without changing where later ores go (they still pass the ores' target tests):
     * they only decide between the stone and the deepslate kind of a later ore.
     */
    private static final Set<Block> FILLER = Set.of(Blocks.STONE, Blocks.DEEPSLATE, Blocks.GRANITE, Blocks.DIORITE, Blocks.ANDESITE, Blocks.TUFF);
    /** What the noise step's big ore veins are made of (OreVeinifier). */
    private static final Set<Block> VEIN_BLOCKS = Set.of(
        Blocks.COPPER_ORE, Blocks.RAW_COPPER_BLOCK, Blocks.DEEPSLATE_IRON_ORE, Blocks.RAW_IRON_BLOCK
    );
    private static volatile HolderLookup.Provider vanilla;

    public final long seed;
    public final ResourceKey<Level> level;
    private final boolean simulateTerrain;
    private final RegistryAccess registryAccess;
    private final Executor pool;
    private final NoiseBasedChunkGenerator generator;
    private final NoiseGeneratorSettings settings;
    private final BiomeSource biomeSource;
    private final RandomState randomState;
    private final Climate.Sampler sampler;
    private final LevelHeightAccessor height;
    private final WorldGenerationContext context;
    private final PalettedContainerFactory containers;
    private final Aquifer.FluidPicker fluids;
    private final BiomeManager carverBiomes;
    private final PositionalRandomFactory bedrockFloor;
    private final PositionalRandomFactory bedrockRoof;
    private final PositionalRandomFactory deepslateRandom;
    private final boolean roof;
    private final boolean deepslate;
    private final int minY;
    private final int maxY;
    private final int minQuart;
    private final int maxQuart;
    private final long zoomSeed;
    private final List<SeedSim.Ore> order = new ArrayList<>();
    private final Set<Block> predictable = new HashSet<>();
    private final List<String> unsupported = new ArrayList<>();
    private final Map<Long, CompletableFuture<SeedSim.Terrain>> terrains = new ConcurrentHashMap<>();
    private final Map<Long, BiomeGenerationSettings> carverSettings = new ConcurrentHashMap<>();
    // Blocks the ores simulated so far put in (only those that change what later ores do), and who put them there
    private final Long2ObjectOpenHashMap<BlockState> overlay = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectOpenHashMap<LongArrayList> written = new Long2ObjectOpenHashMap<>();
    private int nextVein;
    private volatile boolean closed;

    /** One block the seed puts there; blocks of the same vein share {@code vein}. */
    public record Found(int x, int y, int z, Block block, int vein) {
    }

    /** An ore feature in decoration order: its step and index pick its random seed. */
    private record Ore(
        PlacedFeature placed, OreConfiguration config, boolean scattered, int step, int index, Object[] modifiers, Set<Block> blocks
    ) {
    }

    /** One chunk of seed terrain. {@code sections} is null when terrain is not simulated: then it is all stone. */
    private static final class Terrain {
        final LevelChunkSection[] sections;
        final int[] floor;
        final Holder<Biome>[] cells;

        @SuppressWarnings("unchecked")
        Terrain(LevelChunkSection[] sections, int[] floor, int quarts) {
            this.sections = sections;
            this.floor = floor;
            this.cells = (Holder<Biome>[])new Holder[16 * quarts];
        }
    }

    /** Vanilla's world generation registries (biomes, features, noise), built from the game's code. Slow the first time. */
    public static HolderLookup.Provider vanilla() {
        HolderLookup.Provider p = vanilla;
        if (p == null) {
            synchronized (SeedSim.class) {
                p = vanilla;
                if (p == null) {
                    vanilla = p = VanillaRegistries.createLookup();
                }
            }
        }

        return p;
    }

    /** Null for a dimension without vanilla ores (the End) or with a custom generator. */
    public static SeedSim create(long seed, ResourceKey<Level> level, boolean simulateTerrain, RegistryAccess registryAccess, Executor pool) {
        ResourceKey<LevelStem> stem;
        if (level == Level.OVERWORLD) {
            stem = LevelStem.OVERWORLD;
        } else if (level == Level.NETHER) {
            stem = LevelStem.NETHER;
        } else {
            return null;
        }

        HolderLookup.Provider lookup = vanilla();
        LevelStem dimension = WorldPresets.createNormalWorldDimensions(lookup).dimensions().get(stem);
        if (dimension == null || !(dimension.generator() instanceof NoiseBasedChunkGenerator generator)) {
            return null;
        }

        return new SeedSim(seed, level, simulateTerrain, registryAccess, pool, lookup, dimension.type().value(), generator, stem == LevelStem.NETHER);
    }

    private SeedSim(
        long seed,
        ResourceKey<Level> level,
        boolean simulateTerrain,
        RegistryAccess registryAccess,
        Executor pool,
        HolderLookup.Provider lookup,
        DimensionType type,
        NoiseBasedChunkGenerator generator,
        boolean roof
    ) {
        this.seed = seed;
        this.level = level;
        this.simulateTerrain = simulateTerrain;
        this.registryAccess = registryAccess;
        this.pool = pool;
        this.generator = generator;
        this.settings = generator.generatorSettings().value();
        this.biomeSource = generator.getBiomeSource();
        this.randomState = RandomState.create(this.settings, lookup.lookupOrThrow(Registries.NOISE), seed);
        this.sampler = this.randomState.sampler();
        this.height = LevelHeightAccessor.create(type.minY(), type.height());
        this.context = new WorldGenerationContext(generator, this.height);
        this.minY = this.height.getMinY();
        this.maxY = this.minY + this.height.getHeight();
        this.minQuart = QuartPos.fromBlock(this.minY);
        this.maxQuart = this.minQuart + QuartPos.fromBlock(this.height.getHeight()) - 1;
        this.zoomSeed = BiomeManager.obfuscateSeed(seed);
        this.roof = roof;
        this.fluids = fluidPicker(this.settings);
        this.carverBiomes = new BiomeManager((x, y, z) -> this.biomeSource.getNoiseBiome(x, y, z, this.sampler), this.zoomSeed);
        this.bedrockFloor = this.randomState.getOrCreateRandomFactory(Identifier.withDefaultNamespace("bedrock_floor"));
        this.bedrockRoof = this.randomState.getOrCreateRandomFactory(Identifier.withDefaultNamespace("bedrock_roof"));
        this.deepslateRandom = this.randomState.getOrCreateRandomFactory(Identifier.withDefaultNamespace("deepslate"));
        this.deepslate = level == Level.OVERWORLD;
        IdMapper<Holder<Biome>> biomeIds = new IdMapper<>();
        lookup.lookupOrThrow(Registries.BIOME).listElements().forEach(biomeIds::add);
        this.containers = new PalettedContainerFactory(
            Strategy.createForBlockStates(Block.BLOCK_STATE_REGISTRY),
            Blocks.AIR.defaultBlockState(),
            null,
            Strategy.createForBiomes(biomeIds),
            lookup.lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS),
            null
        );
        // Same feature order as ChunkGenerator.featuresPerStep, so the indexes (and so the seeds) are the server's
        List<FeatureSorter.StepFeatureData> steps = FeatureSorter.buildFeaturesPerStep(
            List.copyOf(this.biomeSource.possibleBiomes()), biome -> biome.value().getGenerationSettings().features(), true
        );

        for (int step = 0; step < steps.size(); step++) {
            List<PlacedFeature> features = steps.get(step).features();

            for (int index = 0; index < features.size(); index++) {
                SeedSim.Ore ore = ore(features.get(index), step, index);
                if (ore != null) {
                    this.order.add(ore);
                    this.predictable.addAll(ore.blocks());
                }
            }
        }

        if (simulateTerrain && this.settings.oreVeinsEnabled()) {
            this.predictable.addAll(VEIN_BLOCKS);
        }
    }

    private SeedSim.Ore ore(PlacedFeature placed, int step, int index) {
        ConfiguredFeature<?, ?> configured = placed.feature().value();
        boolean scattered = configured.feature() instanceof ScatteredOreFeature;
        if (!(configured.feature() instanceof OreFeature) && !scattered || !(configured.config() instanceof OreConfiguration config)) {
            return null;
        }

        List<PlacementModifier> placement = placed.placement();
        Object[] modifiers = new Object[placement.size()];

        for (int i = 0; i < modifiers.length; i++) {
            PlacementModifier m = placement.get(i);
            if (m instanceof HeightRangePlacement h) {
                modifiers[i] = heightOf(h);
            } else if (m instanceof CountPlacement || m instanceof InSquarePlacement || m instanceof RarityFilter || m instanceof BiomeFilter) {
                modifiers[i] = m;
            } else {
                // Not used by vanilla ores; better to show nothing than wrong places
                this.unsupported.add(configured.feature() + " " + m.type());
                return null;
            }
        }

        Set<Block> blocks = new HashSet<>();

        for (OreConfiguration.TargetBlockState target : config.targetStates) {
            blocks.add(target.state.getBlock());
        }

        return new SeedSim.Ore(placed, config, scattered, step, index, modifiers, Set.copyOf(blocks));
    }

    private static HeightProvider heightOf(HeightRangePlacement h) {
        // The mixin accessor when it is applied, reflection when ZenClient was injected into a running game (or in tests)
        return fr.allan.zenclient.late.Access.of(HeightRangePlacementAccessor.class, h).zenclient$height();
    }

    // NoiseBasedChunkGenerator.createFluidPicker: lava under y -54, the default fluid (water) under sea level
    private static Aquifer.FluidPicker fluidPicker(NoiseGeneratorSettings settings) {
        Aquifer.FluidStatus lava = new Aquifer.FluidStatus(-54, Blocks.LAVA.defaultBlockState());
        int sea = settings.seaLevel();
        Aquifer.FluidStatus water = new Aquifer.FluidStatus(sea, settings.defaultFluid());
        return (x, y, z) -> y < Math.min(-54, sea) ? lava : water;
    }

    /** Every block this dimension's ores (and big ore veins, with terrain) can be. */
    public Set<Block> predictable() {
        return this.predictable;
    }

    /** Features this simulation had to leave out (none in vanilla). */
    public List<String> unsupported() {
        return this.unsupported;
    }

    /** {@code wanted} plus the other blocks the same ores turn into (diamond ore brings deepslate diamond ore). */
    public Set<Block> family(Set<Block> wanted) {
        Set<Block> all = new HashSet<>(wanted);

        for (SeedSim.Ore ore : this.order) {
            for (Block b : ore.blocks()) {
                if (wanted.contains(b)) {
                    all.addAll(ore.blocks());
                    break;
                }
            }
        }

        return all;
    }

    public int minY() {
        return this.minY;
    }

    public int maxY() {
        return this.maxY;
    }

    /** The biome the server stores at this quart position (what it sends to clients), for checking the seed. */
    public Holder<Biome> biomeAt(int qx, int qy, int qz) {
        return this.biomeSource.getNoiseBiome(qx, Mth.clamp(qy, this.minQuart, this.maxQuart), qz, this.sampler);
    }

    /** Starts building this chunk's terrain in the pool if it is not there yet. */
    public void prefetch(int cx, int cz) {
        this.future(cx, cz);
    }

    private CompletableFuture<SeedSim.Terrain> future(int cx, int cz) {
        return this.terrains.computeIfAbsent(ChunkPos.asLong(cx, cz), k -> CompletableFuture.supplyAsync(() -> this.build(cx, cz), this.pool));
    }

    private SeedSim.Terrain terrain(int cx, int cz) {
        return this.future(cx, cz).join();
    }

    /** Drops terrain more than {@code keep} chunks away from (cx, cz). */
    public void trim(int cx, int cz, int keep) {
        this.terrains.keySet().removeIf(k -> Math.abs(ChunkPos.getX(k) - cx) > keep || Math.abs(ChunkPos.getZ(k) - cz) > keep);
        if (this.carverSettings.size() > 40000) {
            this.carverSettings.clear();
        }
    }

    public int terrainCount() {
        return this.terrains.size();
    }

    /** Stops the work still queued for this seed (it finishes at once with nothing), for when the seed or dimension changes. */
    public void close() {
        this.closed = true;
        this.terrains.clear();
    }

    private SeedSim.Terrain build(int cx, int cz) {
        int quarts = this.maxQuart - this.minQuart + 1;
        if (!this.simulateTerrain || this.closed) {
            return new SeedSim.Terrain(null, null, quarts);
        }

        ProtoChunk chunk = this.buildChunk(cx, cz);
        int[] floor = new int[256];

        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                // WorldGenRegion.getHeight: the first free block above the ground or sea floor
                floor[x | z << 4] = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) + 1;
            }
        }

        // Only the sections are kept: the chunk (and its large noise caches) can go
        return new SeedSim.Terrain(chunk.getSections(), floor, quarts);
    }

    /** The seed's terrain for one chunk as it is when ores are placed (public for tests). */
    public ProtoChunk buildChunk(int cx, int cz) {
        ProtoChunk chunk = new ProtoChunk(new ChunkPos(cx, cz), UpgradeData.EMPTY, this.height, this.containers, null);
        // No structures: the noise chunk is made here so the generator never asks for a StructureManager
        NoiseChunk noise = chunk.getOrCreateNoiseChunk(
            c -> NoiseChunk.forChunk(c, this.randomState, Beardifier.EMPTY, this.settings, this.fluids, Blender.empty())
        );
        this.fill(chunk);
        this.surface(chunk);
        this.carve(chunk, noise);
        return chunk;
    }

    private void fill(ProtoChunk chunk) {
        // As fillFromNoise does, but on this thread
        NoiseSettings noise = this.settings.noiseSettings().clampToHeightAccessor(chunk.getHeightAccessorForGeneration());
        int cellHeight = noise.getCellHeight();
        int minCell = Mth.floorDiv(noise.minY(), cellHeight);
        int cells = Mth.floorDiv(noise.height(), cellHeight);
        if (cells > 0) {
            fr.allan.zenclient.late.Access.of(NoiseFillInvoker.class, this.generator).zenclient$doFill(Blender.empty(), null, this.randomState, chunk, minCell, cells);
        }
    }

    // The surface rules' bedrock and deepslate (SurfaceRuleData). The rest of the surface (grass, sand...) is left out:
    // it is only near the top, and ores only care whether a block is stone or deepslate to pick the ore's kind.
    private void surface(ProtoChunk chunk) {
        int bottom = this.context.getMinGenY();
        int top = bottom + this.context.getGenDepth() - 1;
        BlockState stone = this.settings.defaultBlock();
        BlockState bedrock = Blocks.BEDROCK.defaultBlockState();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int x0 = chunk.getPos().getMinBlockX();
        int z0 = chunk.getPos().getMinBlockZ();

        for (int y = bottom; y < bottom + 5; y++) {
            this.bedrockLayer(chunk, pos, x0, z0, y, stone, bedrock, false, bottom, top);
        }

        if (this.roof) {
            for (int y = top - 4; y <= top; y++) {
                this.bedrockLayer(chunk, pos, x0, z0, y, stone, bedrock, true, bottom, top);
            }
        }

        if (this.deepslate) {
            BlockState deep = Blocks.DEEPSLATE.defaultBlockState();

            for (int y = bottom; y < 8; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        pos.set(x0 + x, y, z0 + z);
                        if (chunk.getBlockState(pos) == stone && gradient(this.deepslateRandom, x0 + x, y, z0 + z, 0, 8)) {
                            chunk.setBlockState(pos, deep);
                        }
                    }
                }
            }
        }
    }

    private boolean deepslateAt(int x, int y, int z) {
        return this.deepslate && y < 8 && gradient(this.deepslateRandom, x, y, z, 0, 8);
    }

    private void bedrockLayer(ProtoChunk chunk, BlockPos.MutableBlockPos pos, int x0, int z0, int y, BlockState stone, BlockState bedrock, boolean roof, int bottom, int top) {
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                pos.set(x0 + x, y, z0 + z);
                if (chunk.getBlockState(pos) == stone && this.bedrockAt(x0 + x, y, z0 + z, roof, bottom, top)) {
                    chunk.setBlockState(pos, bedrock);
                }
            }
        }
    }

    private boolean bedrockAt(int x, int y, int z, boolean roof, int bottom, int top) {
        return roof ? !gradient(this.bedrockRoof, x, y, z, top - 5, top) : gradient(this.bedrockFloor, x, y, z, bottom, bottom + 5);
    }

    private boolean bedrockAt(int x, int y, int z) {
        int bottom = this.context.getMinGenY();
        int top = bottom + this.context.getGenDepth() - 1;
        return y < bottom + 5 && this.bedrockAt(x, y, z, false, bottom, top) || this.roof && y > top - 5 && this.bedrockAt(x, y, z, true, bottom, top);
    }

    // SurfaceRules.VerticalGradientConditionSource
    private static boolean gradient(PositionalRandomFactory random, int x, int y, int z, int trueAtAndBelow, int falseAtAndAbove) {
        if (y <= trueAtAndBelow) {
            return true;
        } else if (y >= falseAtAndAbove) {
            return false;
        } else {
            double chance = Mth.map((double)y, (double)trueAtAndBelow, (double)falseAtAndAbove, 1.0, 0.0);
            return random.at(x, y, z).nextFloat() < chance;
        }
    }

    // NoiseBasedChunkGenerator.applyCarvers, minus the WorldGenRegion
    private void carve(ProtoChunk chunk, NoiseChunk noise) {
        ChunkPos pos = chunk.getPos();
        CarvingContext carving = new CarvingContext(
            this.generator, this.registryAccess, chunk.getHeightAccessorForGeneration(), noise, this.randomState, this.settings.surfaceRule()
        );
        CarvingMask mask = chunk.getOrCreateCarvingMask();
        Aquifer aquifer = noise.aquifer();
        WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0L));
        Function<BlockPos, Holder<Biome>> biomes = this.carverBiomes::getBiome;

        for (int dx = -8; dx <= 8; dx++) {
            for (int dz = -8; dz <= 8; dz++) {
                ChunkPos start = new ChunkPos(pos.x + dx, pos.z + dz);
                int index = 0;

                for (Holder<ConfiguredWorldCarver<?>> holder : this.carverSettings(start).getCarvers()) {
                    ConfiguredWorldCarver<?> carver = holder.value();
                    random.setLargeFeatureSeed(this.seed + index, start.x, start.z);
                    if (carver.isStartChunk(random)) {
                        carver.carve(carving, chunk, biomes, random, aquifer, start, mask);
                    }

                    index++;
                }
            }
        }
    }

    private BiomeGenerationSettings carverSettings(ChunkPos start) {
        return this.carverSettings
            .computeIfAbsent(
                start.toLong(),
                k -> this.biomeSource
                    .getNoiseBiome(QuartPos.fromBlock(start.getMinBlockX()), 0, QuartPos.fromBlock(start.getMinBlockZ()), this.sampler)
                    .value()
                    .getGenerationSettings()
            );
    }

    /** Forgets the blocks a decorated chunk put down, before it is decorated again or dropped. */
    public void forget(long chunk) {
        LongArrayList list = this.written.remove(chunk);
        if (list != null) {
            for (int i = 0; i < list.size(); i++) {
                this.overlay.remove(list.getLong(i));
            }
        }
    }

    public void resetDecorations() {
        this.overlay.clear();
        this.written.clear();
    }

    /** Simulates every ore of chunk (cx, cz) and returns where blocks of {@code wanted} end up (also just over its edges). */
    public List<SeedSim.Found> decorate(int cx, int cz, Set<Block> wanted) {
        if (this.closed) {
            return List.of();
        }

        long self = ChunkPos.asLong(cx, cz);
        this.forget(self);
        SeedSim.Region region = new SeedSim.Region(cx, cz, self, wanted);
        WorldgenRandom random = new WorldgenRandom(new XoroshiroRandomSource(0L));
        long decoration = random.setDecorationSeed(this.seed, SectionPos.sectionToBlockCoord(cx), SectionPos.sectionToBlockCoord(cz));
        BlockPos origin = new BlockPos(SectionPos.sectionToBlockCoord(cx), SectionPos.sectionToBlockCoord(this.height.getMinSectionY()), SectionPos.sectionToBlockCoord(cz));

        for (SeedSim.Ore ore : this.order) {
            random.setFeatureSeed(decoration, ore.index(), ore.step());
            this.walk(ore, 0, origin, random, region);
        }

        if (this.simulateTerrain) {
            region.scanVeins();
        }

        return region.found;
    }

    private static boolean deepslateKind(Block block) {
        return block == Blocks.DEEPSLATE || block == Blocks.TUFF;
    }

    // PlacedFeature.placeWithContext: the modifiers' streams are flat-mapped depth first, so each position runs to the
    // end (and the ore is placed) before the next one is drawn. The random numbers come in that order.
    private void walk(SeedSim.Ore ore, int i, BlockPos pos, RandomSource random, SeedSim.Region region) {
        Object[] modifiers = ore.modifiers();
        if (i == modifiers.length) {
            region.vein = this.nextVein++;
            if (ore.scattered()) {
                this.placeScattered(ore.config(), pos, random, region);
            } else {
                this.placeOre(ore.config(), pos, random, region);
            }
        } else {
            Object m = modifiers[i];
            if (m instanceof HeightProvider h) {
                this.walk(ore, i + 1, pos.atY(h.sample(random, this.context)), random, region);
            } else if (m instanceof BiomeFilter) {
                if (region.biomes.getBiome(pos).value().getGenerationSettings().hasFeature(ore.placed())) {
                    this.walk(ore, i + 1, pos, random, region);
                }
            } else {
                // Count, in square and rarity never read the context
                for (BlockPos next : (Iterable<BlockPos>)((PlacementModifier)m).getPositions(null, random, pos)::iterator) {
                    this.walk(ore, i + 1, next, random, region);
                }
            }
        }
    }

    // OreFeature.place
    private boolean placeOre(OreConfiguration config, BlockPos origin, RandomSource random, SeedSim.Region level) {
        float f = random.nextFloat() * (float)Math.PI;
        float g = config.size / 8.0F;
        int i = Mth.ceil((config.size / 16.0F * 2.0F + 1.0F) / 2.0F);
        double d = origin.getX() + Math.sin(f) * g;
        double e = origin.getX() - Math.sin(f) * g;
        double h = origin.getZ() + Math.cos(f) * g;
        double j = origin.getZ() - Math.cos(f) * g;
        double l = origin.getY() + random.nextInt(3) - 2;
        double m = origin.getY() + random.nextInt(3) - 2;
        int n = origin.getX() - Mth.ceil(g) - i;
        int o = origin.getY() - 2 - i;
        int p = origin.getZ() - Mth.ceil(g) - i;
        int q = 2 * (Mth.ceil(g) + i);
        int r = 2 * (2 + i);

        for (int s = n; s <= n + q; s++) {
            for (int t = p; t <= p + q; t++) {
                if (o <= level.floor(s, t)) {
                    return this.doPlace(level, random, config, d, e, h, j, l, m, n, o, p, q, r);
                }
            }
        }

        return false;
    }

    // OreFeature.doPlace
    private boolean doPlace(
        SeedSim.Region level, RandomSource random, OreConfiguration config, double d, double e, double f, double g, double h, double i, int j, int k, int l, int m, int n
    ) {
        int o = 0;
        java.util.BitSet bitSet = new java.util.BitSet(m * n * m);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int p = config.size;
        double[] ds = new double[p * 4];

        for (int q = 0; q < p; q++) {
            float r = (float)q / p;
            double s = Mth.lerp(r, d, e);
            double t = Mth.lerp(r, h, i);
            double u = Mth.lerp(r, f, g);
            double v = random.nextDouble() * p / 16.0;
            double w = ((Mth.sin((float)Math.PI * r) + 1.0F) * v + 1.0) / 2.0;
            ds[q * 4 + 0] = s;
            ds[q * 4 + 1] = t;
            ds[q * 4 + 2] = u;
            ds[q * 4 + 3] = w;
        }

        for (int q = 0; q < p - 1; q++) {
            if (!(ds[q * 4 + 3] <= 0.0)) {
                for (int x = q + 1; x < p; x++) {
                    if (!(ds[x * 4 + 3] <= 0.0)) {
                        double s = ds[q * 4 + 0] - ds[x * 4 + 0];
                        double t = ds[q * 4 + 1] - ds[x * 4 + 1];
                        double u = ds[q * 4 + 2] - ds[x * 4 + 2];
                        double v = ds[q * 4 + 3] - ds[x * 4 + 3];
                        if (v * v > s * s + t * t + u * u) {
                            if (v > 0.0) {
                                ds[x * 4 + 3] = -1.0;
                            } else {
                                ds[q * 4 + 3] = -1.0;
                            }
                        }
                    }
                }
            }
        }

        for (int x = 0; x < p; x++) {
            double s = ds[x * 4 + 3];
            if (!(s < 0.0)) {
                double t = ds[x * 4 + 0];
                double u = ds[x * 4 + 1];
                double v = ds[x * 4 + 2];
                int y = Math.max(Mth.floor(t - s), j);
                int z = Math.max(Mth.floor(u - s), k);
                int aa = Math.max(Mth.floor(v - s), l);
                int ab = Math.max(Mth.floor(t + s), y);
                int ac = Math.max(Mth.floor(u + s), z);
                int ad = Math.max(Mth.floor(v + s), aa);

                for (int ae = y; ae <= ab; ae++) {
                    double af = (ae + 0.5 - t) / s;
                    if (af * af < 1.0) {
                        for (int ag = z; ag <= ac; ag++) {
                            double ah = (ag + 0.5 - u) / s;
                            if (af * af + ah * ah < 1.0) {
                                for (int ai = aa; ai <= ad; ai++) {
                                    double aj = (ai + 0.5 - v) / s;
                                    if (af * af + ah * ah + aj * aj < 1.0 && !level.outside(ag)) {
                                        int ak = ae - j + (ag - k) * m + (ai - l) * m * n;
                                        if (!bitSet.get(ak)) {
                                            bitSet.set(ak);
                                            pos.set(ae, ag, ai);
                                            if (level.canWrite(ae, ai)) {
                                                BlockState state = level.get(ae, ag, ai);

                                                for (OreConfiguration.TargetBlockState target : config.targetStates) {
                                                    if (OreFeature.canPlaceOre(state, level.getter, random, config, target, pos)) {
                                                        level.set(ae, ag, ai, target.state);
                                                        o++;
                                                        break;
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        return o > 0;
    }

    // ScatteredOreFeature.place (ancient debris)
    private void placeScattered(OreConfiguration config, BlockPos origin, RandomSource random, SeedSim.Region level) {
        int count = random.nextInt(config.size + 1);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        for (int j = 0; j < count; j++) {
            int range = Math.min(j, 7);
            int dx = Math.round((random.nextFloat() - random.nextFloat()) * range);
            int dy = Math.round((random.nextFloat() - random.nextFloat()) * range);
            int dz = Math.round((random.nextFloat() - random.nextFloat()) * range);
            pos.setWithOffset(origin, dx, dy, dz);
            BlockState state = level.get(pos.getX(), pos.getY(), pos.getZ());

            for (OreConfiguration.TargetBlockState target : config.targetStates) {
                if (OreFeature.canPlaceOre(state, level.getter, random, config, target, pos)) {
                    // WorldGenRegion.setBlock refuses what is out of reach or of the world
                    if (level.canWrite(pos.getX(), pos.getZ()) && !level.outside(pos.getY())) {
                        level.set(pos.getX(), pos.getY(), pos.getZ(), target.state);
                    }

                    break;
                }
            }
        }
    }

    /** The world the ores of one chunk see: seed terrain plus what earlier ores put in. */
    private final class Region {
        final int cx;
        final int cz;
        final long self;
        final Set<Block> wanted;
        final List<SeedSim.Found> found = new ArrayList<>();
        final SeedSim.Terrain[] near = new SeedSim.Terrain[9];
        final BiomeManager biomes;
        final Function<BlockPos, BlockState> getter = pos -> this.get(pos.getX(), pos.getY(), pos.getZ());
        int vein;

        Region(int cx, int cz, long self, Set<Block> wanted) {
            this.cx = cx;
            this.cz = cz;
            this.self = self;
            this.wanted = wanted;
            this.biomes = new BiomeManager(this::noiseBiome, SeedSim.this.zoomSeed);
        }

        SeedSim.Terrain terrain(int x, int z) {
            int dx = x - this.cx + 1;
            int dz = z - this.cz + 1;
            if (dx >= 0 && dx < 3 && dz >= 0 && dz < 3) {
                SeedSim.Terrain t = this.near[dx + dz * 3];
                if (t == null) {
                    this.near[dx + dz * 3] = t = SeedSim.this.terrain(x, z);
                }

                return t;
            } else {
                return SeedSim.this.terrain(x, z);
            }
        }

        boolean outside(int y) {
            return y < SeedSim.this.minY || y >= SeedSim.this.maxY;
        }

        // WorldGenRegion.ensureCanWrite for features: the chunk and the ones around it
        boolean canWrite(int x, int z) {
            return Math.abs(SectionPos.blockToSectionCoord(x) - this.cx) <= 1 && Math.abs(SectionPos.blockToSectionCoord(z) - this.cz) <= 1;
        }

        BlockState get(int x, int y, int z) {
            if (this.outside(y)) {
                return Blocks.VOID_AIR.defaultBlockState();
            }

            BlockState placed = SeedSim.this.overlay.get(BlockPos.asLong(x, y, z));
            if (placed != null) {
                return placed;
            }

            SeedSim.Terrain t = this.terrain(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z));
            if (t.sections == null) {
                if (SeedSim.this.bedrockAt(x, y, z)) {
                    return Blocks.BEDROCK.defaultBlockState();
                }

                return SeedSim.this.deepslateAt(x, y, z) ? Blocks.DEEPSLATE.defaultBlockState() : SeedSim.this.settings.defaultBlock();
            }

            return t.sections[(y - SeedSim.this.minY) >> 4].getBlockState(x & 15, y & 15, z & 15);
        }

        int floor(int x, int z) {
            SeedSim.Terrain t = this.terrain(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z));
            return t.floor == null ? Integer.MAX_VALUE : t.floor[(x & 15) | (z & 15) << 4];
        }

        void set(int x, int y, int z, BlockState state) {
            Block block = state.getBlock();
            // Granite over deepslate or tuff over stone only matters for which kind of ore comes later there
            if (!FILLER.contains(block) || deepslateKind(block) != deepslateKind(this.get(x, y, z).getBlock())) {
                long key = BlockPos.asLong(x, y, z);
                SeedSim.this.overlay.put(key, state);
                SeedSim.this.written.computeIfAbsent(this.self, k -> new LongArrayList()).add(key);
            }

            if (this.wanted.contains(block)) {
                this.found.add(new SeedSim.Found(x, y, z, block, this.vein));
            }
        }

        // What the chunk stores (ChunkAccess.getNoiseBiome clamps the height)
        Holder<Biome> noiseBiome(int qx, int qy, int qz) {
            int q = Mth.clamp(qy, SeedSim.this.minQuart, SeedSim.this.maxQuart);
            SeedSim.Terrain t = this.terrain(QuartPos.toSection(qx), QuartPos.toSection(qz));
            int i = (q - SeedSim.this.minQuart) * 16 + (qz & 3) * 4 + (qx & 3);
            Holder<Biome> biome = t.cells[i];
            if (biome == null) {
                t.cells[i] = biome = SeedSim.this.biomeSource.getNoiseBiome(qx, q, qz, SeedSim.this.sampler);
            }

            return biome;
        }

        // The big copper and iron veins come with the terrain itself
        void scanVeins() {
            boolean any = false;

            for (Block b : VEIN_BLOCKS) {
                any |= this.wanted.contains(b);
            }

            SeedSim.Terrain t = this.terrain(this.cx, this.cz);
            if (any && t.sections != null) {
                for (int s = 0; s < t.sections.length; s++) {
                    LevelChunkSection section = t.sections[s];
                    if (!section.hasOnlyAir() && section.maybeHas(state -> this.wanted.contains(state.getBlock()) && VEIN_BLOCKS.contains(state.getBlock()))) {
                        int vein = SeedSim.this.nextVein++;
                        int y0 = SeedSim.this.minY + (s << 4);

                        for (int y = 0; y < 16; y++) {
                            for (int z = 0; z < 16; z++) {
                                for (int x = 0; x < 16; x++) {
                                    Block block = section.getBlockState(x, y, z).getBlock();
                                    if (VEIN_BLOCKS.contains(block) && this.wanted.contains(block)) {
                                        this.found.add(new SeedSim.Found((this.cx << 4) + x, y0 + y, (this.cz << 4) + z, block, vein));
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
