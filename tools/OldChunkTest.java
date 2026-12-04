import fr.allan.zenclient.module.scan.OldChunkScan;
import fr.allan.zenclient.module.scan.OldChunkScan.Result;
import fr.allan.zenclient.module.scan.OldChunkScan.Source;
import fr.allan.zenclient.module.scan.OldChunkScan.Verdict;
import java.util.Random;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Headless test of OldChunkScan on chunks built from REAL vanilla block states (Bootstrap.bootStrap()).
 * Builds synthetic 1.16-style, 1.17-style and 1.18+-style chunks and checks the verdicts; expects "ALL OK".
 * Run like tools/ScanWorldTest.java: javac -proc:none -cp build/classes/java/main;CP -d out tools/OldChunkTest.java
 */
public class OldChunkTest {
    static int failures = 0;

    static final class Chunk implements Source {
        final BlockState[] data;
        final int minY;
        final int maxY;
        final BlockState air = Blocks.AIR.defaultBlockState();

        Chunk(int minY, int maxY) {
            this.minY = minY;
            this.maxY = maxY;
            this.data = new BlockState[16 * 16 * (maxY - minY)];
            java.util.Arrays.fill(this.data, this.air);
        }

        int idx(int x, int y, int z) {
            return ((y - this.minY) * 16 + z) * 16 + x;
        }

        void set(int x, int y, int z, Block b) {
            this.data[this.idx(x, y, z)] = b.defaultBlockState();
        }

        @Override
        public BlockState get(int x, int y, int z) {
            return y < this.minY || y >= this.maxY ? this.air : this.data[this.idx(x, y, z)];
        }

        @Override
        public int minY() {
            return this.minY;
        }

        @Override
        public int maxY() {
            return this.maxY;
        }
    }

    /** Pre-1.18: bedrock Y 0 (+ random 1..4), stone up to 62, grass 63, nothing under 0, world top 256. */
    static Chunk oldChunk(Random r, boolean copper, boolean ocean) {
        Chunk c = new Chunk(-64, 320);
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                c.set(x, 0, z, Blocks.BEDROCK);
                for (int y = 1; y < 5; y++) {
                    c.set(x, y, z, r.nextInt(5) > y ? Blocks.BEDROCK : Blocks.STONE);
                }

                for (int y = 5; y < 62; y++) {
                    Block b = Blocks.STONE;
                    int n = r.nextInt(100);
                    if (n < 3) {
                        b = Blocks.ANDESITE;
                    } else if (n < 4) {
                        b = Blocks.COAL_ORE;
                    } else if (copper && n < 5 && y > 20) {
                        b = Blocks.COPPER_ORE;
                    } else if (copper && n < 6 && y < 30) {
                        b = Blocks.TUFF;
                    }

                    c.set(x, y, z, b);
                }

                c.set(x, 62, z, ocean ? Blocks.SAND : Blocks.DIRT);
                c.set(x, 63, z, ocean ? Blocks.WATER : Blocks.GRASS_BLOCK);
            }
        }

        return c;
    }

    /** 1.18+: bedrock Y -64..-60, deepslate to -1, gradient to 8, stone, copper, tuff, dripstone/geode bits. */
    static Chunk newChunk(Random r, boolean ocean) {
        Chunk c = new Chunk(-64, 320);
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                c.set(x, -64, z, Blocks.BEDROCK);
                for (int y = -63; y < -59; y++) {
                    c.set(x, y, z, r.nextInt(5) > (y + 63) ? Blocks.BEDROCK : Blocks.DEEPSLATE);
                }

                for (int y = -59; y < 0; y++) {
                    c.set(x, y, z, r.nextInt(60) == 0 ? Blocks.DEEPSLATE_IRON_ORE : Blocks.DEEPSLATE);
                }

                for (int y = 0; y < 8; y++) {
                    c.set(x, y, z, r.nextInt(8) > y ? Blocks.DEEPSLATE : Blocks.STONE);
                }

                for (int y = 8; y < 62; y++) {
                    Block b = Blocks.STONE;
                    int n = r.nextInt(100);
                    if (n < 3) {
                        b = Blocks.GRANITE;
                    } else if (n < 4) {
                        b = Blocks.COPPER_ORE;
                    } else if (n < 5) {
                        b = Blocks.TUFF;
                    }

                    c.set(x, y, z, b);
                }

                c.set(x, 62, z, ocean ? Blocks.SAND : Blocks.DIRT);
                c.set(x, 63, z, ocean ? Blocks.WATER : Blocks.GRASS_BLOCK);
            }
        }

        return c;
    }

    static void expect(String name, boolean ok, Object detail) {
        if (!ok) {
            failures++;
            System.out.println("FAIL " + name + " -> " + detail);
        } else {
            System.out.println("ok   " + name + " -> " + detail);
        }
    }

    static String show(Result r) {
        return (r.isNew() ? "NEW" : "score " + r.score()) + (r.era117() ? " (1.17)" : "") + " [" + r.reasonText() + "]";
    }

    public static void main(String[] args) {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        Random r = new Random(7);

        Result old16 = OldChunkScan.classify(oldChunk(r, false, false));
        expect("1.16 land is OLD, full score", old16.verdict(70) == Verdict.OLD && old16.score() == 100, show(old16));
        Result oldOcean = OldChunkScan.classify(oldChunk(r, false, true));
        expect("1.16 ocean is OLD", oldOcean.verdict(70) == Verdict.OLD, show(oldOcean));
        Result old17 = OldChunkScan.classify(oldChunk(r, true, false));
        expect("1.17 chunk is OLD, flagged 1.17, lower score", old17.verdict(70) == Verdict.OLD && old17.era117() && old17.score() == 90, show(old17));
        Result fresh = OldChunkScan.classify(newChunk(r, false));
        expect("1.18+ land is NEW", fresh.verdict(0) == Verdict.NEW, show(fresh));
        Result freshOcean = OldChunkScan.classify(newChunk(r, true));
        expect("1.18+ ocean is NEW", freshOcean.verdict(0) == Verdict.NEW, show(freshOcean));
        // 1.18 upgrade with below-zero retrogen: new ground (bedrock -64, deepslate) under the old chunk, old floor gone
        Chunk retro = oldChunk(r, false, false);
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                retro.set(x, -64, z, Blocks.BEDROCK);
                for (int y = -63; y < 5; y++) {
                    retro.set(x, y, z, Blocks.DEEPSLATE);
                }
            }
        }
        Result rg = OldChunkScan.classify(retro);
        expect("upgraded old chunk (retrogen underground) is OLD", rg.verdict(70) == Verdict.OLD, show(rg));

        // Only a partial floor and nothing else known: must not pass the default 70 (agreement needed)
        Chunk partial = oldChunk(r, true, false);
        for (int i = 0; i < 256; i++) {
            if (i % 16 > 7) {
                partial.set(i % 16, 0, i / 16, Blocks.STONE);
            }
        }

        Result p = OldChunkScan.classify(partial);
        expect("partial floor + 1.17 blocks stays UNKNOWN at 70", p.verdict(70) == Verdict.UNKNOWN, show(p));

        // A hidden-underground server that hides stone: air only, no floor -> UNKNOWN
        Chunk hidden = new Chunk(-64, 320);
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                hidden.set(x, 64, z, Blocks.GRASS_BLOCK);
            }
        }

        expect("floating grass only is UNKNOWN", OldChunkScan.classify(hidden, 70) == Verdict.UNKNOWN, show(OldChunkScan.classify(hidden)));

        // An old chunk with player blocks below Y 0 loses the "empty below" points but still shows old with the rest
        Chunk built = oldChunk(r, false, false);
        built.set(3, -2, 3, Blocks.STONE);
        Result b = OldChunkScan.classify(built);
        expect("old chunk with a block under Y 0 scores 80", b.verdict(70) == Verdict.OLD && b.score() == 80, show(b));

        // Short worlds (custom height / pre-1.18 protocol) are never judged
        Chunk shortWorld = new Chunk(0, 256);
        expect("0..255 world is UNKNOWN", OldChunkScan.classify(shortWorld, 70) == Verdict.UNKNOWN, show(OldChunkScan.classify(shortWorld)));

        // Fresh worlds must (almost) never be OLD: 300 random new chunks, a few with a bedrock bunker at Y 0 (player build)
        int falseOld = 0;
        for (int i = 0; i < 300; i++) {
            Chunk c = newChunk(r, r.nextInt(4) == 0);
            if (i % 3 == 0) {
                for (int k = 0; k < 40; k++) {
                    c.set(r.nextInt(16), 0, r.nextInt(16), Blocks.BEDROCK);
                }
            }

            if (OldChunkScan.classify(c, 70) == Verdict.OLD) {
                falseOld++;
            }
        }

        expect("0 of 300 fresh chunks marked OLD", falseOld == 0, falseOld);

        // Random old chunks must all be found
        int missed = 0;
        for (int i = 0; i < 300; i++) {
            if (OldChunkScan.classify(oldChunk(r, r.nextBoolean(), r.nextInt(4) == 0), 70) != Verdict.OLD) {
                missed++;
            }
        }

        expect("0 of 300 old chunks missed", missed == 0, missed);
        System.out.println(failures == 0 ? "ALL OK" : failures + " FAILED");
        if (failures != 0) {
            System.exit(1);
        }
    }
}
