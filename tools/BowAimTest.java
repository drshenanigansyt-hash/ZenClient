import fr.allan.zenclient.module.modules.BowAim;

/**
 * Bow Aim's pitch against an independent copy of vanilla's arrow physics (AbstractArrow.tick: position += motion, then
 * motion *= 0.99, then motion.y -= 0.05), for targets near and far, above and below. Also shows how far the
 * drag-free textbook formula would miss, which is why it is not used.
 */
public class BowAimTest {
    /** Vanilla arrow flight: the height (relative to the shot) at horizontal distance x, or NaN. */
    static double fly(double x, double pitch, double speed) {
        double r = Math.toRadians(-pitch);
        double vx = Math.cos(r) * speed;
        double vy = Math.sin(r) * speed;
        double px = 0;
        double py = 0;
        for (int t = 0; t < 400; t++) {
            if (px + vx >= x) {
                return py + vy * (x - px) / vx;
            }
            px += vx;
            py += vy;
            vx *= 0.99;
            vy = vy * 0.99 - 0.05;
        }
        return Double.NaN;
    }

    static float textbook(double x, double y, double v) {
        double g = 0.05;
        double v2 = v * v;
        double root = v2 * v2 - g * (g * x * x + 2 * y * v2);
        return root < 0 ? -45f : (float)-Math.toDegrees(Math.atan((v2 - Math.sqrt(root)) / (g * x)));
    }

    public static void main(String[] args) {
        int fails = 0;
        double speed = 3.0; // a full draw
        for (double x : new double[]{8, 15, 25, 40, 60}) {
            for (double y : new double[]{-6, 0, 6}) {
                float pitch = BowAim.pitchFor(x, y, speed);
                double miss = Math.abs(fly(x, pitch, speed) - y);
                double old = Math.abs(fly(x, textbook(x, y, speed), speed) - y);
                boolean ok = miss < 0.3;
                fails += ok ? 0 : 1;
                System.out.printf("%s %4.0f blocks, %+2.0f up: pitch %6.2f, misses by %.3f (textbook formula: %.2f)%n", ok ? "ok  " : "FAIL", x, y, pitch, miss, old);
            }
        }
        float weak = BowAim.pitchFor(15, 0, 1.2); // a half draw, in range
        boolean weakOk = Math.abs(fly(15, weak, 1.2)) < 0.3;
        System.out.printf("%s half draw at 15 blocks: pitch %.2f, misses by %.3f%n", weakOk ? "ok  " : "FAIL", weak, Math.abs(fly(15, weak, 1.2)));
        fails += weakOk ? 0 : 1;
        float far = BowAim.pitchFor(30, 0, 1.2); // a half draw cannot reach 30 blocks: the furthest shot
        boolean farOk = far == -42.0F;
        System.out.printf("%s half draw at 30 blocks is out of reach: furthest shot (pitch %.1f)%n", farOk ? "ok  " : "FAIL", far);
        fails += farOk ? 0 : 1;
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
