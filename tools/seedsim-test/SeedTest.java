// Checks SeedSim against the game's own ore code, outside the game (System.out.println is swallowed by the game's
// logger after Bootstrap, so everything prints with printf). From zenclient-src, after .\gradlew.bat compileJava:
//   set ZEN_CP_OUT=%TEMP%\zen-cp.txt
//   .\gradlew.bat -I tools\seedsim-test\cp.gradle zenPrintCp
//   javac -cp "<contents of zen-cp.txt>" -d %TEMP%\seedtest tools\seedsim-test\SeedTest.java
//   java -Xmx3G -cp "%TEMP%\seedtest;<contents of zen-cp.txt>" SeedTest <seed> [overworld|nether] [chunks]
// It exits with 0 when every chunk came out block for block the same as vanilla's placeWithBiomeCheck.
import fr.allan.zenclient.util.SeedSim;
import it.unimi.dsi.fastutil.ints.IntArraySet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.objects.ObjectArraySet;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.SharedConstants;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.tags.TagLoader;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import net.minecraft.world.level.levelgen.feature.ScatteredOreFeature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/** Runs SeedSim and the game's own feature code on the same terrain and checks they put the same ores in the same places. */
public class SeedTest {
    public static void main(String[] args) throws Exception {
        long seed = Long.parseLong(args[0]);
        String dim = args.length > 1 ? args[1] : "overworld";
        int chunks = args.length > 2 ? Integer.parseInt(args[2]) : 12;
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        RegistryAccess.Frozen access = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        try (MultiPackResourceManager rm = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(ServerPacksSource.createVanillaPackSource()))) {
            TagLoader.loadTagsForExistingRegistries(rm, access).forEach(Registry.PendingTags::apply);
        }

        boolean nether = dim.equals("nether");
        ResourceKey<Level> level = nether ? Level.NETHER : Level.OVERWORLD;
        ExecutorService pool = Executors.newFixedThreadPool(4);
        long t0 = System.nanoTime();
        SeedSim.vanilla();
        long t1 = System.nanoTime();
        SeedSim sim = SeedSim.create(seed, level, true, access, pool);
        long t2 = System.nanoTime();
        System.out.printf("registries %d ms, sim %d ms, ores %d, unsupported %s%n", (t1 - t0) / 1000000, (t2 - t1) / 1000000, sim.predictable().size(), sim.unsupported());
        Set<Block> wanted = nether
            ? Set.of(Blocks.ANCIENT_DEBRIS, Blocks.NETHER_QUARTZ_ORE, Blocks.NETHER_GOLD_ORE, Blocks.MAGMA_BLOCK, Blocks.BLACKSTONE)
            : sim.family(Set.of(Blocks.DIAMOND_ORE, Blocks.GOLD_ORE, Blocks.EMERALD_ORE, Blocks.LAPIS_ORE, Blocks.REDSTONE_ORE, Blocks.COAL_ORE, Blocks.IRON_ORE, Blocks.COPPER_ORE, Blocks.GRAVEL, Blocks.DIRT));
        System.out.printf("wanted %d blocks%n", wanted.size());

        Random pick = new Random(seed);
        int ok = 0;
        int bad = 0;
        long simTime = 0;
        long vanillaTime = 0;
        Map<Block, Integer> totals = new TreeMap<>(Comparator.comparing(b -> BuiltInRegistries.BLOCK.getKey(b).toString()));

        for (int i = 0; i < chunks; i++) {
            int cx = pick.nextInt(400) - 200;
            int cz = pick.nextInt(400) - 200;
            // Fresh sim each time: no ores from neighbours, like the vanilla run below
            SeedSim fresh = SeedSim.create(seed, level, true, access, pool);
            long a = System.nanoTime();
            List<SeedSim.Found> found = fresh.decorate(cx, cz, wanted);
            long b = System.nanoTime();
            Map<Long, Block> mine = new HashMap<>();
            for (SeedSim.Found f : found) {
                mine.put(BlockPos.asLong(f.x(), f.y(), f.z()), f.block());
            }
            Vanilla v = vanilla(seed, nether ? LevelStem.NETHER : LevelStem.OVERWORLD, fresh, cx, cz, wanted);
            long c = System.nanoTime();
            simTime += b - a;
            vanillaTime += c - b;
            // Big noise veins are in the terrain before any ore: keep only blocks ores put in
            mine.keySet().removeIf(v.before::contains);
            boolean same = mine.equals(v.placed);
            if (same) {
                ok++;
            } else {
                bad++;
                Set<Long> onlyMine = new HashSet<>(mine.keySet());
                onlyMine.removeAll(v.placed.keySet());
                Set<Long> onlyVanilla = new HashSet<>(v.placed.keySet());
                onlyVanilla.removeAll(mine.keySet());
                System.out.printf("chunk %d %d DIFFERS: mine %d vanilla %d, only mine %d, only vanilla %d%n", cx, cz, mine.size(), v.placed.size(), onlyMine.size(), onlyVanilla.size());
                onlyMine.stream().limit(5).forEach(k -> System.out.printf("  only mine %s %s%n", BlockPos.of(k), mine.get(k)));
                onlyVanilla.stream().limit(5).forEach(k -> System.out.printf("  only vanilla %s %s%n", BlockPos.of(k), v.placed.get(k)));
                mine.keySet().stream().filter(k -> v.placed.containsKey(k) && mine.get(k) != v.placed.get(k)).limit(6)
                    .forEach(k -> System.out.printf("  kind %s mine %s vanilla %s%n", BlockPos.of(k), mine.get(k), v.placed.get(k)));
            }
            v.placed.values().forEach(bl -> totals.merge(bl, 1, Integer::sum));
        }

        System.out.printf("%d chunks identical, %d different; sim %.1f ms/chunk (incl. 3x3 terrain), vanilla run %.1f ms/chunk%n", ok, bad, simTime / 1e6 / chunks, vanillaTime / 1e6 / chunks);
        totals.forEach((bl, n) -> System.out.printf("  %-28s %.1f per chunk%n", BuiltInRegistries.BLOCK.getKey(bl).getPath(), n / (double)chunks));

        // Terrain speed alone
        long t = System.nanoTime();
        for (int i = 0; i < 8; i++) {
            sim.buildChunk(1000 + i, 1000);
        }
        System.out.printf("terrain %.1f ms/chunk (one thread)%n", (System.nanoTime() - t) / 1e6 / 8);
        pool.shutdownNow();
        System.exit(bad == 0 ? 0 : 1);
    }

    record Vanilla(Map<Long, Block> placed, Set<Long> before) {
    }

    static Vanilla vanilla(long seed, ResourceKey<LevelStem> stemKey, SeedSim sim, int cx, int cz, Set<Block> wanted) {
        HolderLookup.Provider lookup = SeedSim.vanilla();
        LevelStem stem = WorldPresets.createNormalWorldDimensions(lookup).dimensions().get(stemKey);
        NoiseBasedChunkGenerator gen = (NoiseBasedChunkGenerator)stem.generator();
        RandomState rs = RandomState.create(gen.generatorSettings().value(), lookup.lookupOrThrow(Registries.NOISE), seed);
        Map<Long, ProtoChunk> chunks = new HashMap<>();
        java.util.function.BiFunction<Integer, Integer, ProtoChunk> get = (x, z) -> chunks.computeIfAbsent(ChunkPos.asLong(x, z), k -> {
            ProtoChunk c = sim.buildChunk(x, z);
            c.fillBiomesFromNoise(gen.getBiomeSource(), rs.sampler());
            c.setPersistedStatus(net.minecraft.world.level.chunk.status.ChunkStatus.CARVERS);
            return c;
        });
        int minY = sim.minY();
        int height = sim.maxY() - sim.minY();
        BiomeManager[] manager = new BiomeManager[1];
        InvocationHandler h = (proxy, m, a) -> {
            switch (m.getName()) {
                case "getMinY": return minY;
                case "getHeight":
                    if (a == null || a.length == 0) return height;
                    int hx = (Integer)a[1], hz = (Integer)a[2];
                    return get.apply(hx >> 4, hz >> 4).getHeight((Heightmap.Types)a[0], hx & 15, hz & 15) + 1;
                case "getChunk":
                    if (a[0] instanceof BlockPos p) return get.apply(p.getX() >> 4, p.getZ() >> 4);
                    return get.apply((Integer)a[0], (Integer)a[1]);
                case "getBlockState": {
                    BlockPos p = (BlockPos)a[0];
                    return get.apply(p.getX() >> 4, p.getZ() >> 4).getBlockState(p);
                }
                case "setBlock": {
                    BlockPos p = (BlockPos)a[0];
                    if (Math.abs((p.getX() >> 4) - cx) > 1 || Math.abs((p.getZ() >> 4) - cz) > 1) return false;
                    get.apply(p.getX() >> 4, p.getZ() >> 4).setBlockState(p, (BlockState)a[1], (Integer)a[2]);
                    return true;
                }
                case "ensureCanWrite": {
                    BlockPos p = (BlockPos)a[0];
                    return Math.abs((p.getX() >> 4) - cx) <= 1 && Math.abs((p.getZ() >> 4) - cz) <= 1;
                }
                case "getBiomeManager": return manager[0];
                case "getBiome": return manager[0].getBiome((BlockPos)a[0]);
                case "getNoiseBiome": return get.apply(QuartPos.toSection((Integer)a[0]), QuartPos.toSection((Integer)a[2])).getNoiseBiome((Integer)a[0], (Integer)a[1], (Integer)a[2]);
                case "getSeed": return seed;
                case "hashCode": return System.identityHashCode(proxy);
                case "equals": return proxy == a[0];
                case "toString": return "SeedTestLevel";
                case "setCurrentlyGenerating": return null;
                default:
                    if (m.isDefault()) return InvocationHandler.invokeDefault(proxy, m, a);
                    throw new UnsupportedOperationException(m.toString());
            }
        };
        WorldGenLevel level = (WorldGenLevel)Proxy.newProxyInstance(SeedTest.class.getClassLoader(), new Class<?>[]{WorldGenLevel.class}, h);
        manager[0] = new BiomeManager((x, y, z) -> get.apply(QuartPos.toSection(x), QuartPos.toSection(z)).getNoiseBiome(x, y, z), BiomeManager.obfuscateSeed(seed));

        Set<Long> before = new HashSet<>();
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                scan(get.apply(cx + dx, cz + dz), minY, wanted, (k, bl) -> before.add(k));

        // ChunkGenerator.applyBiomeDecoration with structures off and only the ore features
        List<FeatureSorter.StepFeatureData> steps = FeatureSorter.buildFeaturesPerStep(
            List.copyOf(gen.getBiomeSource().possibleBiomes()), b -> b.value().getGenerationSettings().features(), true
        );
        ProtoChunk center = get.apply(cx, cz);
        SectionPos sectionPos = SectionPos.of(center.getPos(), level.getMinSectionY());
        BlockPos origin = sectionPos.origin();
        WorldgenRandom random = new WorldgenRandom(new XoroshiroRandomSource(RandomSupport.generateUniqueSeed()));
        long l = random.setDecorationSeed(seed, origin.getX(), origin.getZ());
        Set<Holder<Biome>> set = new ObjectArraySet<>();
        ChunkPos.rangeClosed(sectionPos.chunk(), 1).forEach(p -> {
            for (LevelChunkSection s : get.apply(p.x, p.z).getSections()) s.getBiomes().getAll(set::add);
        });
        set.retainAll(gen.getBiomeSource().possibleBiomes());
        for (int k = 0; k < steps.size(); k++) {
            IntSet intSet = new IntArraySet();
            for (Holder<Biome> holder : set) {
                List<HolderSet<PlacedFeature>> list3 = holder.value().getGenerationSettings().features();
                if (k < list3.size()) {
                    FeatureSorter.StepFeatureData data = steps.get(k);
                    list3.get(k).stream().map(Holder::value).forEach(pf -> intSet.add(data.indexMapping().applyAsInt(pf)));
                }
            }
            int[] is = intSet.toIntArray();
            Arrays.sort(is);
            for (int p : is) {
                PlacedFeature pf = steps.get(k).features().get(p);
                ConfiguredFeature<?, ?> cf = pf.feature().value();
                if (cf.feature() instanceof OreFeature || cf.feature() instanceof ScatteredOreFeature) {
                    random.setFeatureSeed(l, p, k);
                    pf.placeWithBiomeCheck(level, gen, random, origin);
                }
            }
        }

        Map<Long, Block> placed = new HashMap<>();
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                scan(get.apply(cx + dx, cz + dz), minY, wanted, (k, bl) -> {
                    if (!before.contains(k)) placed.put(k, bl);
                });
        return new Vanilla(placed, before);
    }

    static void scan(ProtoChunk c, int minY, Set<Block> wanted, java.util.function.BiConsumer<Long, Block> out) {
        LevelChunkSection[] sections = c.getSections();
        for (int s = 0; s < sections.length; s++) {
            LevelChunkSection sec = sections[s];
            if (sec.hasOnlyAir() || !sec.maybeHas(st -> wanted.contains(st.getBlock()))) continue;
            for (int y = 0; y < 16; y++)
                for (int z = 0; z < 16; z++)
                    for (int x = 0; x < 16; x++) {
                        Block b = sec.getBlockState(x, y, z).getBlock();
                        if (wanted.contains(b)) out.accept(BlockPos.asLong(c.getPos().getMinBlockX() + x, minY + s * 16 + y, c.getPos().getMinBlockZ() + z), b);
                    }
        }
    }
}
