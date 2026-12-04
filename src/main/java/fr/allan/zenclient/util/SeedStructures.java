package fr.allan.zenclient.util;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;

/**
 * Where a seed puts structures, from vanilla's own placement on the vanilla worldgen registries (SeedSim.vanilla):
 * the random-spread grid (with its frequency and exclusion rules) and the stronghold rings, then the same weighted pick
 * between a set's structures as ChunkGenerator.createStructures, each checked against the biome at the start chunk.
 * There is no terrain, so a start the game drops for its shape (a village on a steep slope) can still be listed, and
 * the biome is tried at a few heights (deep ones like ancient cities sit far below the surface biome). Slow parts
 * (the stronghold rings) run on the caller's thread: call it off the game thread.
 */
public final class SeedStructures {
    public record Spot(String id, int chunkX, int chunkZ) {
    }

    private final long seed;
    private final BiomeSource biomes;
    private final Climate.Sampler sampler;
    private final ChunkGeneratorStructureState state;
    private final int[] heights;

    private SeedStructures(long seed, BiomeSource biomes, Climate.Sampler sampler, ChunkGeneratorStructureState state, int[] heights) {
        this.seed = seed;
        this.biomes = biomes;
        this.sampler = sampler;
        this.state = state;
        this.heights = heights;
    }

    /** Null for a dimension without the vanilla generator. */
    public static SeedStructures create(long seed, ResourceKey<Level> level) {
        ResourceKey<LevelStem> stem;
        int[] heights;
        if (level == Level.OVERWORLD) {
            stem = LevelStem.OVERWORLD;
            heights = new int[]{-51, -27, 0, 40, 64, 100};
        } else if (level == Level.NETHER) {
            stem = LevelStem.NETHER;
            heights = new int[]{32, 64, 96};
        } else if (level == Level.END) {
            stem = LevelStem.END;
            heights = new int[]{64};
        } else {
            return null;
        }
        HolderLookup.Provider lookup = SeedSim.vanilla();
        LevelStem dimension = WorldPresets.createNormalWorldDimensions(lookup).dimensions().get(stem);
        if (dimension == null || !(dimension.generator() instanceof NoiseBasedChunkGenerator generator)) {
            return null;
        }
        RandomState random = RandomState.create(generator.generatorSettings().value(), lookup.lookupOrThrow(Registries.NOISE), seed);
        // The datagen lookup's biome tags throw when read ("can't be dereferenced during construction"), so this does
        // createForNormal's job itself: keep the sets with a structure that can be in this dimension (tags read from
        // the game's data files), and give the stronghold rings a plain list of their preferred biomes.
        HolderLookup.RegistryLookup<Biome> biomeRegistry = lookup.lookupOrThrow(Registries.BIOME);
        Set<String> here = new HashSet<>();
        for (Holder<Biome> b : generator.getBiomeSource().possibleBiomes()) {
            b.unwrapKey().ifPresent(k -> here.add(k.identifier().toString()));
        }
        List<Holder<StructureSet>> sets = new ArrayList<>();
        lookup.lookupOrThrow(Registries.STRUCTURE_SET).listElements().forEach(ref -> {
            StructureSet set = ref.value();
            boolean fitsHere = set.structures().stream().anyMatch(e -> biomeIds(e.structure().value().biomes()).stream().anyMatch(here::contains));
            if (!fitsHere) {
                return;
            }
            if (set.placement() instanceof ConcentricRingsStructurePlacement rings) {
                List<Holder<Biome>> preferred = new ArrayList<>();
                for (String id : biomeIds(rings.preferredBiomes())) {
                    biomeRegistry.get(ResourceKey.create(Registries.BIOME, Identifier.parse(id))).ifPresent(preferred::add);
                }
                StructurePlacement plain = new ConcentricRingsStructurePlacement(rings.distance(), rings.spread(), rings.count(), HolderSet.direct(preferred));
                sets.add(Holder.direct(new StructureSet(set.structures(), plain)));
            } else {
                sets.add(ref);
            }
        });
        // createForNormal and createForFlat both run that tag filter again, so the constructor is called directly
        // (as createForNormal does: the level seed also seeds the stronghold rings)
        ChunkGeneratorStructureState state;
        try {
            var constructor = ChunkGeneratorStructureState.class.getDeclaredConstructor(
                RandomState.class, BiomeSource.class, long.class, long.class, List.class
            );
            constructor.setAccessible(true);
            state = constructor.newInstance(random, generator.getBiomeSource(), seed, seed, sets);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("ChunkGeneratorStructureState changed", e);
        }
        return new SeedStructures(seed, generator.getBiomeSource(), random.sampler(), state, heights);
    }

    /** The biome ids of a biome set: a tag from the game's data files, else its own entries. */
    private static Set<String> biomeIds(HolderSet<Biome> set) {
        Optional<TagKey<Biome>> tag = set.unwrapKey();
        if (tag.isPresent()) {
            return tagBiomes(tag.get().location().toString());
        }
        Set<String> out = new HashSet<>();
        try {
            set.stream().forEach(h -> h.unwrapKey().ifPresent(k -> out.add(k.identifier().toString())));
        } catch (RuntimeException ignored) {
        }
        return out;
    }

    /** Every structure start within {@code radius} chunks of the chunk. */
    public List<SeedStructures.Spot> around(int centerX, int centerZ, int radius) {
        List<SeedStructures.Spot> out = new ArrayList<>();
        for (Holder<StructureSet> set : this.state.possibleStructureSets()) {
            try {
                this.collect(set, centerX, centerZ, radius, out);
            } catch (RuntimeException e) {
                // one kind the datagen registries can't work out (unbound tags) doesn't stop the others
            }
        }
        return out;
    }

    private void collect(Holder<StructureSet> set, int centerX, int centerZ, int radius, List<SeedStructures.Spot> out) {
        {
            StructurePlacement placement = set.value().placement();
            if (placement instanceof ConcentricRingsStructurePlacement rings) {
                for (ChunkPos p : this.state.getRingPositionsFor(rings)) {
                    if (Math.abs(p.x - centerX) <= radius && Math.abs(p.z - centerZ) <= radius) {
                        this.pick(set.value(), p.x, p.z, out);
                    }
                }
            } else {
                for (int x = centerX - radius; x <= centerX + radius; x++) {
                    for (int z = centerZ - radius; z <= centerZ + radius; z++) {
                        if (placement.isStructureChunk(this.state, x, z)) {
                            this.pick(set.value(), x, z, out);
                        }
                    }
                }
            }
        }
    }

    /** The structure the set would try first that fits the biome there (vanilla's weighted order). */
    private void pick(StructureSet set, int cx, int cz, List<SeedStructures.Spot> out) {
        List<StructureSet.StructureSelectionEntry> entries = new ArrayList<>(set.structures());
        if (entries.size() == 1) {
            if (this.fits(entries.get(0), cx, cz)) {
                out.add(new SeedStructures.Spot(id(entries.get(0)), cx, cz));
            }
            return;
        }
        WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0L));
        random.setLargeFeatureSeed(this.seed, cx, cz);
        int total = 0;
        for (StructureSet.StructureSelectionEntry e : entries) {
            total += e.weight();
        }
        while (!entries.isEmpty() && total > 0) {
            int roll = random.nextInt(total);
            int i = 0;
            for (StructureSet.StructureSelectionEntry e : entries) {
                roll -= e.weight();
                if (roll < 0) {
                    break;
                }
                i++;
            }
            StructureSet.StructureSelectionEntry chosen = entries.get(i);
            if (this.fits(chosen, cx, cz)) {
                out.add(new SeedStructures.Spot(id(chosen), cx, cz));
                return;
            }
            entries.remove(i);
            total -= chosen.weight();
        }
    }

    private boolean fits(StructureSet.StructureSelectionEntry entry, int cx, int cz) {
        int qx = QuartPos.fromBlock((cx << 4) + 8);
        int qz = QuartPos.fromBlock((cz << 4) + 8);
        // the structure's biome tag (has_structure/...) read from the game's data files
        Set<String> allowed = biomeIds(entry.structure().value().biomes());
        for (int y : this.heights) {
            Holder<Biome> biome = this.biomes.getNoiseBiome(qx, QuartPos.fromBlock(y), qz, this.sampler);
            if (allowed.contains(biome.unwrapKey().map(k -> k.identifier().toString()).orElse(""))) {
                return true;
            }
        }
        return false;
    }

    private static final Map<String, Set<String>> TAGS = new ConcurrentHashMap<>();
    /** The biome ids in a biome tag, from data/<ns>/tags/worldgen/biome/<path>.json in the game jar, nested tags included. */
    private static Set<String> tagBiomes(String id) {
        Set<String> known = TAGS.get(id);
        if (known != null) {
            return known;
        }
        Set<String> out = new HashSet<>();
        TAGS.put(id, out);
        int colon = id.indexOf(':');
        String file = "/data/" + id.substring(0, colon) + "/tags/worldgen/biome/" + id.substring(colon + 1) + ".json";
        try (InputStream in = Biome.class.getResourceAsStream(file)) {
            if (in != null) {
                JsonObject json = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
                for (JsonElement e : json.getAsJsonArray("values")) {
                    String v = e.isJsonObject() ? e.getAsJsonObject().get("id").getAsString() : e.getAsString();
                    if (v.startsWith("#")) {
                        out.addAll(tagBiomes(v.substring(1)));
                    } else {
                        out.add(v.contains(":") ? v : "minecraft:" + v);
                    }
                }
            }
        } catch (IOException | RuntimeException ignored) {
        }
        return out;
    }

    private static String id(StructureSet.StructureSelectionEntry entry) {
        return entry.structure().unwrapKey().map(k -> k.identifier().getPath()).orElse("");
    }
}
