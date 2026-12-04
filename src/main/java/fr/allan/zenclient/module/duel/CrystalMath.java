package fr.allan.zenclient.module.duel;

public final class CrystalMath {
    public static final double RADIUS2 = 12.0;

    private CrystalMath() {
    }

    public static double dist(double ax, double ay, double az, double bx, double by, double bz) {
        double dx = ax - bx;
        double dy = ay - by;
        double dz = az - bz;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    public static float rawDamage(double distance, float seen) {
        double d = distance / 12.0;
        if (d > 1.0) {
            return 0.0F;
        }

        double e = (1.0 - d) * seen;
        return (float)((e * e + e) / 2.0 * 7.0 * 12.0 + 1.0);
    }

    public static float scaleDifficulty(float damage, int difficulty) {
        if (difficulty == 0) {
            return 0.0F;
        } else if (difficulty == 1) {
            return Math.min(damage / 2.0F + 1.0F, damage);
        } else {
            return difficulty == 3 ? damage * 3.0F / 2.0F : damage;
        }
    }

    public static float afterArmor(float damage, double armor, double toughness) {
        float i = 2.0F + (float)toughness / 4.0F;
        float j = Math.max((float)armor * 0.2F, Math.min(20.0F, (float)armor - damage / i));
        return damage * (1.0F - j / 25.0F);
    }

    public static float afterResistance(float damage, int amplifier) {
        return amplifier < 0 ? damage : Math.max(damage * (25 - (amplifier + 1) * 5) / 25.0F, 0.0F);
    }

    public static float afterProtection(float damage, float points) {
        float p = Math.max(0.0F, Math.min(20.0F, points));
        return damage * (1.0F - p / 25.0F);
    }

    public static float expected(Fighter f, double cx, double cy, double cz, float seen, int difficulty, int ahead, boolean useCooldown) {
        float raw = rawDamage(dist(f.x, f.y, f.z, cx, cy, cz), seen);
        if (raw <= 0.0F) {
            return 0.0F;
        }

        if (f.player) {
            raw = scaleDifficulty(raw, difficulty);
        }

        if (useCooldown && f.invulnerableTime - ahead > 10) {
            if (raw <= f.lastHurt) {
                return 0.0F;
            }

            raw -= f.lastHurt;
        }

        float d = afterArmor(raw, f.armor, f.toughness);
        d = afterResistance(d, f.resistance);
        return afterProtection(d, f.protection);
    }

    public static double distToBox(double px, double py, double pz, double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        double dx = Math.max(Math.max(minX - px, 0.0), px - maxX);
        double dy = Math.max(Math.max(minY - py, 0.0), py - maxY);
        double dz = Math.max(Math.max(minZ - pz, 0.0), pz - maxZ);
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
