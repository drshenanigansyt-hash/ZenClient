package fr.allan.zenclient.util;

import java.util.Set;

/**
 * Sorts block names into what world generation makes and what players make, and decides what a difference
 * between the real world and the seed world means. Names only, so it runs anywhere.
 */
public final class DiffRules {
    public static final int AIR = 0;
    public static final int GROUND = 1;
    public static final int ORE = 2;
    public static final int DECOR = 3;
    public static final int WEAK = 4;
    public static final int BUILT = 5;
    public static final int NONE = 0;
    public static final int PLACED = 1;
    public static final int WEAK_PLACED = 2;
    public static final int DUG = 3;
    public static final int MINED = 4;
    public static final int REMOVED = 5;
    private static final Set<String> GROUND_NAMES = Set.of(
        "stone", "deepslate", "granite", "diorite", "andesite", "tuff", "calcite", "dirt", "coarse_dirt", "rooted_dirt", "grass_block",
        "podzol", "mycelium", "mud", "clay", "sand", "red_sand", "gravel", "sandstone", "red_sandstone", "terracotta", "snow_block",
        "powder_snow", "packed_ice", "blue_ice", "moss_block", "pale_moss_block", "dripstone_block", "netherrack", "soul_sand", "soul_soil",
        "basalt", "smooth_basalt", "blackstone", "end_stone", "bedrock", "magma_block", "suspicious_sand", "suspicious_gravel",
        "infested_stone", "infested_deepslate", "crimson_nylium", "warped_nylium", "amethyst_block"
    );
    // Things that grow, spread, melt, flow or that the server decorates its own way (DonutSMP pastes its own trees and bushes)
    private static final Set<String> DECOR_NAMES = Set.of(
        "glow_lichen", "moss_carpet", "pale_moss_carpet", "pale_hanging_moss", "big_dripleaf", "small_dripleaf", "kelp", "kelp_plant",
        "sea_pickle", "bamboo", "sugar_cane", "cactus", "cactus_flower", "pumpkin", "melon", "sweet_berry_bush", "cave_vines",
        "cave_vines_plant", "cocoa", "snow", "ice", "frosted_ice", "water", "lava", "bubble_column", "fire", "soul_fire", "azalea",
        "flowering_azalea", "spore_blossom", "hanging_roots", "dead_bush", "leaf_litter", "wildflowers", "pink_petals", "open_eyeblossom",
        "closed_eyeblossom", "creaking_heart", "bee_nest", "pointed_dripstone", "amethyst_cluster", "large_amethyst_bud",
        "medium_amethyst_bud", "small_amethyst_bud", "budding_amethyst", "sculk", "sculk_vein", "sculk_sensor", "sculk_catalyst",
        "sculk_shrieker", "farmland", "dirt_path", "frogspawn", "turtle_egg", "sniffer_egg", "cobweb", "weeping_vines",
        "weeping_vines_plant", "twisting_vines", "twisting_vines_plant", "nether_sprouts", "nether_wart", "nether_wart_block",
        "warped_wart_block", "shroomlight", "lily_pad", "wheat", "carrots", "potatoes", "beetroots", "torchflower", "torchflower_crop",
        "pitcher_plant", "pitcher_crop", "dandelion", "poppy", "allium", "azure_bluet", "oxeye_daisy", "cornflower", "lily_of_the_valley",
        "wither_rose", "sunflower", "lilac", "rose_bush", "peony", "large_fern", "bush", "vine", "chorus_plant", "chorus_flower",
        "mangrove_roots", "muddy_mangrove_roots", "glow_berries", "pumpkin_stem", "melon_stem", "attached_pumpkin_stem", "attached_melon_stem"
    );
    private static final String[] DECOR_ENDINGS = {
        "_log", "_wood", "_stem", "_hyphae", "_leaves", "_sapling", "_mushroom", "mushroom_block", "_flower", "fern", "_vines", "_coral",
        "_coral_block", "_coral_fan", "_coral_wall_fan", "_bush", "_roots", "_fungus", "_petals", "_tulip", "_orchid", "grass", "_propagule"
    };
    private static final Set<String> WEAK_NAMES = Set.of("cobblestone", "cobbled_deepslate", "obsidian", "mossy_cobblestone");

    private DiffRules() {
    }

    private static String path(String name) {
        int colon = name.indexOf(':');
        return colon >= 0 ? name.substring(colon + 1) : name;
    }

    public static boolean isOre(String name) {
        String p = path(name);
        return p.endsWith("_ore") || p.equals("ancient_debris") || p.equals("raw_iron_block") || p.equals("raw_copper_block");
    }

    /** Natural ground: what the top of a column is made of before players or decorations touch it. Ores count too. */
    public static boolean isGround(String name) {
        String p = path(name);
        return GROUND_NAMES.contains(p) || p.endsWith("_terracotta") && !p.contains("glazed") || isOre(name);
    }

    private static boolean isDecor(String p) {
        if (DECOR_NAMES.contains(p)) {
            return true;
        }

        for (String end : DECOR_ENDINGS) {
            if (p.endsWith(end)) {
                return true;
            }
        }

        return false;
    }

    public static int kind(String name) {
        if (RegionReader.isAir(name)) {
            return AIR;
        } else if (isOre(name)) {
            return ORE;
        }

        String p = path(name);
        if (GROUND_NAMES.contains(p) || p.endsWith("_terracotta") && !p.contains("glazed")) {
            return GROUND;
        } else if (isDecor(p)) {
            return DECOR;
        } else {
            return WEAK_NAMES.contains(p) ? WEAK : BUILT;
        }
    }

    /**
     * What it means that the real world has a block of kind `real` where the seed world has a different block of kind `seed`.
     * Ground, ores and decorations in the real world never count: they are nature, or the server hiding or faking blocks.
     */
    public static int verdict(int real, int seed) {
        return switch (real) {
            case AIR -> seed == GROUND ? DUG : (seed == ORE ? MINED : (seed == BUILT || seed == WEAK ? REMOVED : NONE));
            case BUILT -> PLACED;
            case WEAK -> WEAK_PLACED;
            default -> NONE;
        };
    }
}
