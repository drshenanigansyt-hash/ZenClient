import fr.allan.zenclient.module.scan.TrailScan;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

/** Runs TrailScan against a fake BlockGetter of real vanilla block states. Expects "ALL OK". */
public class TrailTest {
    static final class Fake implements BlockGetter {
        final Map<Long, BlockState> m = new HashMap<>();

        void put(int x, int y, int z, Block b) {
            this.m.put(BlockPos.asLong(x, y, z), b.defaultBlockState());
        }

        void fill(int x1, int y1, int z1, int x2, int y2, int z2, Block b) {
            for (int x = x1; x <= x2; x++) {
                for (int y = y1; y <= y2; y++) {
                    for (int z = z1; z <= z2; z++) {
                        this.put(x, y, z, b);
                    }
                }
            }
        }

        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return null;
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return this.m.getOrDefault(pos.asLong(), Blocks.AIR.defaultBlockState());
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return Fluids.EMPTY.defaultFluidState();
        }

        @Override
        public int getHeight() {
            return 128;
        }

        @Override
        public int getMinY() {
            return 0;
        }
    }

    static final java.io.PrintStream OUT = System.out;
    static int fails;

    static void check(boolean ok, String what) {
        OUT.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static List<TrailScan.Segment> run(Fake w, boolean highway, int minLen) {
        TrailScan.Cells cells = new TrailScan.Cells();
        for (int cx = -2; cx <= 8; cx++) {
            for (int cz = -2; cz <= 8; cz++) {
                TrailScan.scanChunk(w, cx, cz, 0, 127, highway, y -> true, cells);
            }
        }
        return TrailScan.segments(cells, EnumSet.allOf(TrailScan.Kind.class), minLen);
    }

    static long count(List<TrailScan.Segment> l, TrailScan.Kind k) {
        return l.stream().filter(s -> s.kind() == k).count();
    }

    public static void main(String[] args) {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();

        // ice road, 3 wide, 60 long, on stone
        Fake w = new Fake();
        w.fill(0, 63, 9, 70, 63, 13, Blocks.STONE);
        w.fill(0, 64, 10, 59, 64, 12, Blocks.PACKED_ICE);
        List<TrailScan.Segment> r = run(w, false, 24);
        check(r.size() == 1 && r.get(0).kind() == TrailScan.Kind.ICE_ROAD, "ice road found once: " + r.size());
        check(r.size() == 1 && r.get(0).length() == 60 && r.get(0).width() == 3, "ice road length 60 width 3: " + (r.isEmpty() ? "-" : r.get(0).length() + "x" + r.get(0).width()));
        check(r.size() == 1 && TrailScan.compass(r.get(0).x2() - r.get(0).x1(), r.get(0).z2() - r.get(0).z1()).equals("E"), "heading E");

        // an ice sheet is not a road
        w = new Fake();
        w.fill(0, 64, 0, 39, 64, 39, Blocks.BLUE_ICE);
        check(run(w, false, 24).isEmpty(), "ice sheet ignored");

        // short ice (under Min length)
        w = new Fake();
        w.fill(0, 64, 0, 14, 64, 1, Blocks.BLUE_ICE);
        check(run(w, false, 24).isEmpty(), "short ice ignored");

        // nether highway: 3x3 tunnel through netherrack, 60 long along X
        w = new Fake();
        w.fill(-2, 40, -5, 70, 50, 8, Blocks.NETHERRACK);
        w.fill(0, 44, 0, 59, 46, 2, Blocks.AIR);
        r = run(w, true, 24);
        check(count(r, TrailScan.Kind.HIGHWAY) == 1, "highway along X found once: " + count(r, TrailScan.Kind.HIGHWAY));
        check(r.stream().anyMatch(s -> s.kind() == TrailScan.Kind.HIGHWAY && s.length() == 60), "highway length 60");
        check(count(run(w, false, 24), TrailScan.Kind.HIGHWAY) == 0, "highway off outside the nether switch");

        // diagonal highway
        w = new Fake();
        w.fill(-2, 40, -5, 80, 50, 90, Blocks.NETHERRACK);
        for (int i = 0; i < 40; i++) {
            w.fill(i, 44, i, i, 46, i + 2, Blocks.AIR);
        }
        r = run(w, true, 24);
        check(count(r, TrailScan.Kind.HIGHWAY) == 1 && r.stream().anyMatch(s -> s.dirX() != 0 && s.dirZ() != 0), "diagonal highway found: " + count(r, TrailScan.Kind.HIGHWAY));

        // a big cavern is not a highway
        w = new Fake();
        w.fill(-2, 40, -5, 70, 50, 60, Blocks.NETHERRACK);
        w.fill(0, 44, 0, 40, 46, 40, Blocks.AIR);
        check(count(run(w, true, 24), TrailScan.Kind.HIGHWAY) == 0, "cavern ignored");

        // torch line: 6 torches every 6 blocks along Z
        w = new Fake();
        for (int i = 0; i < 6; i++) {
            w.put(20, 70, 10 + i * 6, Blocks.TORCH);
        }
        r = run(w, false, 24);
        check(count(r, TrailScan.Kind.TORCH_LINE) == 1 && r.get(0).length() >= 30, "torch line found: " + count(r, TrailScan.Kind.TORCH_LINE));
        w = new Fake();
        w.put(20, 70, 10, Blocks.TORCH);
        w.put(24, 70, 13, Blocks.TORCH);
        w.put(31, 70, 12, Blocks.TORCH);
        w.put(33, 70, 40, Blocks.TORCH);
        w.put(38, 70, 22, Blocks.TORCH);
        check(run(w, false, 24).isEmpty(), "scattered torches ignored");

        // dirt path: alone vs next to a village bell
        w = new Fake();
        w.fill(0, 64, 10, 39, 64, 10, Blocks.DIRT_PATH);
        check(count(run(w, false, 24), TrailScan.Kind.PATH) == 1, "path found");
        w.put(20, 65, 14, Blocks.BELL);
        check(count(run(w, false, 24), TrailScan.Kind.PATH) == 0, "path near a bell ignored");

        // rails: alone vs mineshaft look (fences + cobwebs)
        w = new Fake();
        w.fill(0, 30, 10, 39, 30, 10, Blocks.RAIL);
        check(count(run(w, false, 24), TrailScan.Kind.RAILS) == 1, "rails found");
        w.put(10, 31, 11, Blocks.COBWEB);
        w.put(11, 30, 11, Blocks.OAK_FENCE);
        w.put(12, 31, 9, Blocks.OAK_FENCE);
        check(count(run(w, false, 24), TrailScan.Kind.RAILS) == 0, "mineshaft rails ignored");

        // bridge: obsidian over air vs on the ground
        w = new Fake();
        w.fill(0, 70, 10, 39, 70, 10, Blocks.OBSIDIAN);
        check(count(run(w, false, 24), TrailScan.Kind.BRIDGE) == 1, "bridge over air found");
        w = new Fake();
        w.fill(0, 69, 9, 39, 69, 11, Blocks.STONE);
        w.fill(0, 70, 10, 39, 70, 10, Blocks.OBSIDIAN);
        check(count(run(w, false, 24), TrailScan.Kind.BRIDGE) == 0, "obsidian on the ground ignored");

        // compass
        check(TrailScan.compass(0, -5).equals("N") && TrailScan.compass(5, 5).equals("SE") && TrailScan.compass(-5, 0).equals("W"), "compass");

        OUT.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
