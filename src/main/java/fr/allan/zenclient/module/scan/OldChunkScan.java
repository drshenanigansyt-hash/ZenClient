package fr.allan.zenclient.module.scan;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Decides whether a chunk was generated before 1.18 (world height 0..255, bedrock floor at Y 0..4) or after (Y -64..319).
 * No game state: it reads blocks through {@link Source}, so it runs headless (tools/OldChunkTest.java).
 *
 * Signals, strongest first (see the module note for how well each is founded):
 *  1. Bedrock at Y 0 in (nearly) every column. A chunk the game generated in 1.17 or earlier has its bedrock floor at Y 0..4.
 *     A chunk generated in 1.18+ has bedrock at Y -64..-60 and never at Y 0. An upgraded world keeps old chunks as they were.
 *  2. Nothing at all below Y 0 (the upgrade does not fill the new -64..-1 range of an old chunk).
 *  3. No deepslate in Y 0..7 where new terrain has the 0..8 gradient (needs enough stone there to mean something).
 *  4. No 1.17+ blocks (copper ore, amethyst geodes, dripstone, tuff, calcite, moss) in enough stone above Y 0.
 * Upgraded worlds: vanilla 1.18 may rebuild Y -64..4 of old chunks ("below-zero retrogen"), so 1.18-style ground below
 * Y 0 is NOT proof of a new chunk. The seam decides: an old chunk is pure stone at Y 5..7, a new one always mixes
 * deepslate in there (the 0..8 gradient). Hard NEW proof: deepslate in Y 5..7.
 */
public final class OldChunkScan {
    public static final int FLOOR_FULL = 200;
    public static final int FLOOR_PARTIAL = 100;
    public static final int NEW_FLOOR_COLUMNS = 100;
    public static final int NEW_DEEPSLATE = 24;
    public static final int GRADIENT_STONE = 200;
    /** Stone blocks needed in Y 5..7 (768 max) before "no deepslate there" means a pre-1.18 seam. */
    public static final int SEAM_STONE = 300;
    public static final int FEATURE_STONE = 2000;
    public static final int FEATURE_TOP = 100;
    public static final int MODERN_POINTS = 3;

    private OldChunkScan() {
    }

    public enum Verdict {
        OLD, NEW, UNKNOWN
    }

    /** Blocks of one chunk. x and z are 0..15 inside the chunk, y is the world Y. */
    public interface Source {
        BlockState get(int x, int y, int z);

        /** Lowest world Y of the chunk (-64 in a 1.18+ overworld). */
        int minY();

        /** One above the highest world Y (320 in a 1.18+ overworld). */
        int maxY();

        /** True when the 16-high section starting at secMinY holds only air (lets the game skip it fast). */
        default boolean sectionEmpty(int secMinY) {
            return false;
        }

        /** False only when the section certainly holds no state matching p (palette check in the game); true when unsure. */
        default boolean sectionMayHave(int secMinY, Predicate<BlockState> p) {
            return true;
        }
    }

    /** score = how sure we are the chunk is pre-1.18 (0..100); isNew = a hard proof of 1.18+ generation was found. */
    public record Result(boolean isNew, int score, boolean era117, List<String> reasons) {
        public Verdict verdict(int minConfidence) {
            if (this.isNew) {
                return Verdict.NEW;
            }

            return this.score >= minConfidence ? Verdict.OLD : Verdict.UNKNOWN;
        }

        public String reasonText() {
            return String.join("; ", this.reasons);
        }
    }

    public static boolean isDeepslate(BlockState s) {
        return s.is(Blocks.DEEPSLATE) || s.is(Blocks.DEEPSLATE_COAL_ORE) || s.is(Blocks.DEEPSLATE_IRON_ORE) || s.is(Blocks.DEEPSLATE_COPPER_ORE)
            || s.is(Blocks.DEEPSLATE_GOLD_ORE) || s.is(Blocks.DEEPSLATE_REDSTONE_ORE) || s.is(Blocks.DEEPSLATE_LAPIS_ORE)
            || s.is(Blocks.DEEPSLATE_DIAMOND_ORE) || s.is(Blocks.DEEPSLATE_EMERALD_ORE);
    }

    public static boolean isStoneLike(BlockState s) {
        return s.is(Blocks.STONE) || s.is(Blocks.ANDESITE) || s.is(Blocks.DIORITE) || s.is(Blocks.GRANITE);
    }

    /** Weight of a block that only exists in worlds generated with 1.17+ features (0 = not one). */
    public static int modernWeight(BlockState s) {
        if (s.is(Blocks.COPPER_ORE) || s.is(Blocks.DEEPSLATE_COPPER_ORE) || s.is(Blocks.BUDDING_AMETHYST)) {
            return 3;
        }

        if (s.is(Blocks.AMETHYST_BLOCK) || s.is(Blocks.AMETHYST_CLUSTER) || s.is(Blocks.SMALL_AMETHYST_BUD) || s.is(Blocks.CALCITE)
            || s.is(Blocks.DRIPSTONE_BLOCK) || s.is(Blocks.POINTED_DRIPSTONE) || s.is(Blocks.MOSS_BLOCK)) {
            return 2;
        }

        return s.is(Blocks.TUFF) ? 1 : 0;
    }

    private static boolean modernCandidate(BlockState s) {
        return modernWeight(s) > 0;
    }

    public static Result classify(Source src) {
        List<String> why = new ArrayList<>();
        int minY = src.minY();
        if (minY > -64 || src.maxY() < 64) {
            why.add("world is not the 1.18 height layout");
            return new Result(false, 0, false, why);
        }

        // Hard proof 1: the 1.18+ bedrock floor
        int newFloor = 0;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                if (src.get(x, -64, z).is(Blocks.BEDROCK)) {
                    newFloor++;
                }
            }
        }

        // Deepslate under Y 0, the deepslate gradient above it (Y 0..7), and its upper part (Y 5..7) on its own: the
        // 1.18 upgrade ("below-zero retrogen") may rebuild Y -64..4 of an old chunk, but never touches Y 5+.
        int deepBelow = 0;
        int deepTop = 0;
        int stoneTop = 0;
        int deepUpper = 0;
        int stoneUpper = 0;
        int solidBelow = 0;
        for (int y = -8; y < 8; y++) {
            int secMin = Math.floorDiv(y, 16) * 16;
            if (src.sectionEmpty(secMin)) {
                continue;
            }

            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    BlockState s = src.get(x, y, z);
                    if (s.isAir()) {
                        continue;
                    }

                    if (y < 0) {
                        solidBelow++;
                    }

                    if (isDeepslate(s)) {
                        if (y < 0) {
                            deepBelow++;
                        } else {
                            deepTop++;
                            if (y >= 5) {
                                deepUpper++;
                            }
                        }
                    } else if (y >= 0 && isStoneLike(s)) {
                        stoneTop++;
                        if (y >= 5) {
                            stoneUpper++;
                        }
                    }
                }
            }
        }

        // Hard NEW proof: the deepslate gradient in Y 5..7 (1.18+ terrain; the upgrade never writes there)
        if (deepUpper >= 8) {
            why.add("deepslate gradient at Y 5..7 (generated in 1.18+)");
            return new Result(true, 0, false, why);
        }

        int score = 0;
        if (newFloor >= NEW_FLOOR_COLUMNS || deepBelow >= NEW_DEEPSLATE) {
            // 1.18-style ground below Y 0. Either a new chunk, or an old one whose underground the upgrade rebuilt:
            // the seam tells them apart (pure stone right above, where a new chunk always mixes in deepslate).
            if (stoneUpper >= SEAM_STONE) {
                score += 60;
                why.add("upgraded old chunk: 1.18 ground under pre-1.18 stone (no deepslate at Y 5..7)");
                return withFeatures(src, score, why);
            }
            why.add(newFloor >= NEW_FLOOR_COLUMNS ? "bedrock floor at Y -64 (generated in 1.18+)" : "deepslate below Y 0 (generated in 1.18+)");
            return new Result(true, 0, false, why);
        }

        // Signal 1: bedrock floor at Y 0
        int floor0 = 0;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                if (src.get(x, 0, z).is(Blocks.BEDROCK)) {
                    floor0++;
                }
            }
        }

        if (floor0 >= FLOOR_FULL) {
            score += 60;
            why.add("bedrock floor at Y 0 (" + floor0 + "/256 columns)");
        } else if (floor0 >= FLOOR_PARTIAL) {
            score += 25;
            why.add("partial bedrock floor at Y 0 (" + floor0 + "/256)");
        }

        if (floor0 < 20 && deepTop >= 8) {
            why.add("deepslate gradient at Y 0..7 (generated in 1.18+)");
            return new Result(true, 0, false, why);
        }

        if (floor0 < FLOOR_PARTIAL) {
            why.add("no old bedrock floor found");
            return new Result(false, score, false, why);
        }

        // Signal 2: nothing below Y 0
        if (solidBelow == 0) {
            score += 20;
            why.add("empty below Y 0");
        }

        // Signal 3: no deepslate gradient in Y 0..7 although there is stone to show it
        if (deepTop == 0 && stoneTop >= GRADIENT_STONE) {
            score += 10;
            why.add("no deepslate at Y 0..7");
        }

        return withFeatures(src, score, why);
    }

    /** Signal 4: 1.17+ blocks above Y 0 (copper ore, geodes, dripstone, tuff...); adds to the score or marks 1.17. */
    private static Result withFeatures(Source src, int score, List<String> why) {
        int top = Math.min(src.maxY(), FEATURE_TOP);
        int stone = 0;
        int modern = 0;
        for (int base = 0; base < top; base += 16) {
            if (src.sectionEmpty(base)) {
                continue;
            }

            boolean mayModern = src.sectionMayHave(base, OldChunkScan::modernCandidate);
            boolean mayStone = src.sectionMayHave(base, OldChunkScan::isStoneLike);
            if (!mayModern && !mayStone) {
                continue;
            }

            int end = Math.min(base + 16, top);
            for (int y = base; y < end; y++) {
                for (int x = 0; x < 16; x++) {
                    for (int z = 0; z < 16; z++) {
                        BlockState s = src.get(x, y, z);
                        if (isStoneLike(s)) {
                            stone++;
                        } else if (mayModern) {
                            modern += modernWeight(s);
                        }
                    }
                }
            }
        }

        boolean era117 = modern >= MODERN_POINTS;
        if (era117) {
            why.add("1.17 blocks above Y 0 (copper/geode/tuff: generated in 1.17, not 1.16)");
        } else if (stone >= FEATURE_STONE && modern == 0) {
            score += 10;
            why.add("no copper/geode/dripstone/tuff in " + stone + " stone blocks");
        }

        return new Result(false, Math.min(100, score), era117, why);
    }

    public static Verdict classify(Source src, int minConfidence) {
        return classify(src).verdict(minConfidence);
    }
}
