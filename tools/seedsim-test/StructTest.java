// Prints what SeedStructures finds for a seed around a chunk, outside the game. Run like SeedTest (see its top):
//   java -cp "%TEMP%\seedtest;<contents of zen-cp.txt>" StructTest <seed> <chunkX> <chunkZ> [radius] [overworld|nether|end]
import fr.allan.zenclient.util.SeedStructures;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;

public class StructTest {
    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        long seed = Long.parseLong(args[0]);
        int cx = Integer.parseInt(args[1]);
        int cz = Integer.parseInt(args[2]);
        int radius = args.length > 3 ? Integer.parseInt(args[3]) : 32;
        String dim = args.length > 4 ? args[4] : "overworld";
        var level = dim.equals("nether") ? Level.NETHER : dim.equals("end") ? Level.END : Level.OVERWORLD;
        long t = System.nanoTime();
        SeedStructures s = SeedStructures.create(seed, level);
        var spots = s.around(cx, cz, radius);
        Map<String, Integer> count = new TreeMap<>();
        for (var spot : spots) {
            count.merge(spot.id(), 1, Integer::sum);
        }
        System.out.printf("%d spots in %d ms%n", spots.size(), (System.nanoTime() - t) / 1_000_000);
        count.forEach((k, v) -> System.out.printf("  %-24s %d%n", k, v));
        spots.stream().limit(12).forEach(p -> System.out.printf("  %s at block %d %d%n", p.id(), p.chunkX() * 16 + 8, p.chunkZ() * 16 + 8));
        System.exit(0);
    }
}
