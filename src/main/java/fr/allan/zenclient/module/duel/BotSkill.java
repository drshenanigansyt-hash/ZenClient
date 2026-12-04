package fr.allan.zenclient.module.duel;

public final class BotSkill {
    public int reaction = 6;
    public int actionGap = 5;
    public int breakDelay = 4;
    public double noise = 0.2;
    public double selfWeight = 0.8;
    public boolean timing = false;
    public boolean popChain = false;
    public boolean antiCrystal = true;
    public double placeReach = 4.0;
    public double breakReach = 3.0;
    public int meleeCooldown = 13;
    public double meleeBias = 1.0;
    public int gapples = 3;
    public double eatBelow = 6.0;
    public int retotem = 8;
    public double speed = 0.21;
    public double accel = 0.07;
    public double turn = 25.0;
    public int strafeEvery = 26;
    public double holdDistance = 3.2;
    public int maxLive = 1;
    public double mistake = 0.1;
    public double minScore = 2.5;
    public double minDamage = 3.0;
    public double dodge = 0.6;
    public double jumpChance = 0.0;

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    public static BotSkill forLevel(int step) {
        double[] curve = new double[]{0.0, 0.25, 0.5, 0.72, 1.0};
        return forSkill(curve[Math.max(0, Math.min(4, step))]);
    }

    public static BotSkill forSkill(double s) {
        s = Math.max(0.0, Math.min(1.0, s));
        BotSkill b = new BotSkill();
        b.reaction = (int)Math.round(lerp(14.0, 1.0, s));
        b.actionGap = (int)Math.round(lerp(12.0, 1.0, s));
        b.breakDelay = (int)Math.round(lerp(10.0, 1.0, s));
        b.noise = lerp(0.6, 0.0, s);
        b.selfWeight = lerp(0.2, 1.15, s);
        b.timing = s >= 0.6;
        b.popChain = s >= 0.3;
        b.antiCrystal = s >= 0.15;
        b.placeReach = lerp(3.2, 4.5, s);
        b.breakReach = lerp(2.6, 3.0, s);
        b.meleeCooldown = (int)Math.round(lerp(20.0, 12.0, s));
        b.meleeBias = lerp(2.5, 0.6, s);
        b.gapples = (int)Math.round(lerp(0.0, 8.0, s));
        b.eatBelow = lerp(0.0, 8.0, s);
        b.retotem = (int)Math.round(lerp(16.0, 1.0, s));
        b.speed = lerp(0.15, 0.27, s);
        b.accel = lerp(0.05, 0.12, s);
        b.turn = lerp(8.0, 180.0, s * s);
        b.strafeEvery = (int)Math.round(lerp(50.0, 12.0, s));
        b.holdDistance = lerp(2.4, 3.7, s);
        b.maxLive = s >= 0.5 ? 2 : 1;
        b.mistake = lerp(0.35, 0.0, s);
        b.minScore = lerp(4.0, 1.5, s);
        b.minDamage = lerp(4.0, 2.0, s);
        b.dodge = lerp(0.0, 1.0, s);
        b.jumpChance = s >= 0.7 ? lerp(0.0, 0.03, (s - 0.7) / 0.3) : 0.0;
        return b;
    }
}
