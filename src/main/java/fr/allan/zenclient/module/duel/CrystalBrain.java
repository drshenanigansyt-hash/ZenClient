package fr.allan.zenclient.module.duel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Random;

public final class CrystalBrain {
    private static final double TOTEM_VALUE = 9.0;
    public final BotSkill skill;
    private final Random rng;
    private int lastAct = -1000;
    private int lastMelee = -1000;
    private int eatUntil = -1;
    private int nextEatOk;
    private int gapples;
    private int foePops;
    private int chainAt = -1;
    private int strafe = 1;
    private int nextStrafe;
    private final HashMap<Integer, Integer> noticed = new HashMap<>();
    public int statPlaced;
    public int statBroken;
    public int statMelee;
    public int statEaten;

    public CrystalBrain(BotSkill skill, long seed) {
        this.skill = skill;
        this.rng = new Random(seed);
        this.gapples = skill.gapples;
    }

    public int gapplesLeft() {
        return this.gapples;
    }

    private static boolean overlaps(Fighter f, int x, int y, int z) {
        return f.x - f.width / 2.0 < x + 1
            && f.x + f.width / 2.0 > x
            && f.y < y + 2
            && f.y + f.height > y
            && f.z - f.width / 2.0 < z + 1
            && f.z + f.width / 2.0 > z;
    }

    private boolean canBreak(Fighter me, CrystalBrain.Crystal c) {
        return CrystalMath.distToBox(me.x, me.y + me.eye, me.z, c.x - 1.0, c.y, c.z - 1.0, c.x + 1.0, c.y + 2.0, c.z + 1.0) <= this.skill.breakReach;
    }

    private boolean canHit(Fighter me, Fighter foe) {
        return CrystalMath.distToBox(
                me.x,
                me.y + me.eye,
                me.z,
                foe.x - foe.width / 2.0,
                foe.y,
                foe.z - foe.width / 2.0,
                foe.x + foe.width / 2.0,
                foe.y + foe.height,
                foe.z + foe.width / 2.0
            )
            <= 3.0;
    }

    private static boolean foeNear(Fighter foe, CrystalBrain.Crystal c) {
        return CrystalMath.distToBox(foe.x, foe.y + foe.eye, foe.z, c.x - 1.0, c.y, c.z - 1.0, c.x + 1.0, c.y + 2.0, c.z + 1.0) <= 3.2;
    }

    private float dmg(Fighter f, double cx, double cy, double cz, float seen, CrystalBrain.Arena a, int ahead) {
        return CrystalMath.expected(f, cx, cy, cz, seen, a.difficulty(), ahead, this.skill.timing);
    }

    private static double resources(Fighter f) {
        return f.ehp() + 9.0 * ((f.totemReady ? 1 : 0) + f.spareTotems);
    }

    private double trade(Fighter me, Fighter foe, double df, double dm) {
        double rm = Math.max(1.0, resources(me));
        double rf = Math.max(1.0, resources(foe));
        double cost = dm;
        if (dm >= me.ehp() - 0.5) {
            cost = dm + (me.totemReady ? 9.0 : 1000.0);
        }

        return df - this.skill.selfWeight * cost * (rf / rm);
    }

    public CrystalBrain.Plan think(int tick, Fighter me, Fighter foe, List<CrystalBrain.Crystal> crystals, CrystalBrain.Arena arena) {
        CrystalBrain.Plan p = new CrystalBrain.Plan();
        p.lookX = foe.x;
        p.lookY = foe.y + foe.height * 0.6;
        p.lookZ = foe.z;
        if (!(me.health <= 0.0F) && !(foe.health <= 0.0F)) {
            if (foe.pops > this.foePops) {
                this.foePops = foe.pops;
                this.chainAt = tick + this.skill.reaction;
            }

            this.noticed.keySet().removeIf(id -> {
                for (CrystalBrain.Crystal cx : crystals) {
                    if (cx.id == id) {
                        return false;
                    }
                }

                return true;
            });

            for (CrystalBrain.Crystal c : crystals) {
                this.noticed.putIfAbsent(c.id, tick);
            }

            boolean eating = tick < this.eatUntil;
            if (this.eatUntil == tick) {
                p.eatDone = true;
                this.eatUntil = -1;
            }

            boolean canClick = tick - this.lastAct >= this.skill.actionGap;
            List<CrystalBrain.Cand> cands = new ArrayList<>();
            double hp = me.ehp();
            boolean threat = false;
            int live = 0;

            for (CrystalBrain.Crystal c : crystals) {
                if (c.mine) {
                    live++;
                } else if (CrystalMath.dist(me.x, me.y, me.z, c.x, c.y, c.z) < 9.0) {
                    threat = true;
                }
            }

            boolean chase = this.skill.popChain && foe.ehp() <= 12.0F && !foe.totemReady;
            if (!eating && this.gapples > 0 && hp <= this.skill.eatBelow && tick >= this.nextEatOk && !threat && !chase) {
                CrystalBrain.Cand e = new CrystalBrain.Cand();
                e.act = CrystalBrain.Act.EAT;
                e.prio = hp <= 6.0 ? 150.0 : 35.0;
                e.why = "low health";
                cands.add(e);
            }

            if (canClick) {
                for (CrystalBrain.Crystal c : crystals) {
                    if (this.canBreak(me, c)) {
                        float sf = arena.seen(c.x, c.y, c.z, foe);
                        float sm = arena.seen(c.x, c.y, c.z, me);
                        float df = this.dmg(foe, c.x, c.y, c.z, sf, arena, 0);
                        float dm = this.dmg(me, c.x, c.y, c.z, sm, arena, 0);
                        boolean survive = dm < hp - 0.5 || me.totemReady;
                        double value = this.trade(me, foe, df, dm);
                        boolean kill = df >= foe.ehp() && !foe.totemReady;
                        if (c.mine) {
                            if (tick - c.born >= this.skill.breakDelay) {
                                boolean stale = tick - c.born > 30 && dm < 0.2 * hp;
                                boolean deny = foeNear(foe, c) && value > -2.0;
                                boolean worth = value >= this.skill.minDamage * 0.7;
                                if (survive && (kill || worth || deny || stale)) {
                                    CrystalBrain.Cand b = new CrystalBrain.Cand();
                                    b.act = CrystalBrain.Act.BREAK;
                                    b.a = c.id;
                                    b.prio = (kill ? 200.0 : 60.0) + value;
                                    b.why = kill ? "kill" : (worth ? "blast" : (deny ? "deny" : "stale"));
                                    cands.add(b);
                                }
                            }
                        } else if (this.skill.antiCrystal && tick >= this.noticed.getOrDefault(c.id, tick) + this.skill.reaction) {
                            boolean cheap = dm <= Math.max(1.0, 0.2 * hp);
                            if (survive && (cheap || value >= 0.0 || kill)) {
                                CrystalBrain.Cand b = new CrystalBrain.Cand();
                                b.act = CrystalBrain.Act.BREAK;
                                b.a = c.id;
                                b.prio = 100.0 + df;
                                b.why = cheap ? "defuse" : "trade";
                                cands.add(b);
                            }
                        }
                    }
                }
            }

            if (canClick && !eating && live < this.skill.maxLive && tick >= this.chainAt) {
                CrystalBrain.Cand pl = this.bestPlacement(me, foe, crystals, arena, chase);
                if (pl != null) {
                    cands.add(pl);
                }
            }

            if (canClick && tick - this.lastMelee >= this.skill.meleeCooldown && this.canHit(me, foe) && (!this.skill.timing || foe.invulnerableTime <= 10)) {
                CrystalBrain.Cand m = new CrystalBrain.Cand();
                m.act = CrystalBrain.Act.MELEE;
                m.prio = 30.0 * this.skill.meleeBias;
                m.why = "sword";
                cands.add(m);
            }

            CrystalBrain.Cand best = null;

            for (CrystalBrain.Cand c : cands) {
                if (best == null || c.prio > best.prio) {
                    best = c;
                }
            }

            if (best != null && best.act != CrystalBrain.Act.EAT && best.prio < 150.0 && this.skill.mistake > 0.0 && this.rng.nextDouble() < this.skill.mistake
                )
             {
                this.lastAct = tick;
                best = null;
            }

            if (best != null) {
                p.act = best.act;
                p.why = best.why;
                if (best.act == CrystalBrain.Act.PLACE) {
                    p.bx = best.a;
                    p.by = best.b;
                    p.bz = best.c;
                    p.lookX = best.a + 0.5;
                    p.lookY = best.b + 1.0;
                    p.lookZ = best.c + 0.5;
                    this.lastAct = tick;
                    this.statPlaced++;
                } else if (best.act == CrystalBrain.Act.BREAK) {
                    p.crystal = best.a;

                    for (CrystalBrain.Crystal c : crystals) {
                        if (c.id == best.a) {
                            p.lookX = c.x;
                            p.lookY = c.y + 1.0;
                            p.lookZ = c.z;
                        }
                    }

                    this.lastAct = tick;
                    this.statBroken++;
                } else if (best.act == CrystalBrain.Act.MELEE) {
                    this.lastAct = tick;
                    this.lastMelee = tick;
                    this.statMelee++;
                } else if (best.act == CrystalBrain.Act.EAT) {
                    this.eatUntil = tick + 32;
                    this.nextEatOk = tick + 60;
                    this.gapples--;
                    this.statEaten++;
                    eating = true;
                }
            }

            this.steer(tick, p, me, foe, crystals, arena, eating || tick < this.eatUntil);
            return p;
        } else {
            return p;
        }
    }

    private CrystalBrain.Cand bestPlacement(Fighter me, Fighter foe, List<CrystalBrain.Crystal> crystals, CrystalBrain.Arena a, boolean chase) {
        int ahead = this.skill.breakDelay;
        double ex = me.x;
        double ey = me.y + me.eye;
        double ez = me.z;
        int fx = (int)Math.floor(foe.x);
        int fz = (int)Math.floor(foe.z);
        int fy = (int)Math.floor(foe.y) - 1;
        int k = 8;
        double[] topScore = new double[k];
        int[][] topPos = new int[k][3];
        int n = 0;

        for (int x = fx - 5; x <= fx + 5; x++) {
            for (int z = fz - 5; z <= fz + 5; z++) {
                if (a.inside(x + 0.5, z + 0.5)) {
                    int by = a.base(x, z, fy);
                    if (by != Integer.MIN_VALUE) {
                        double cx = x + 0.5;
                        double cy = by + 1.0;
                        double cz = z + 0.5;
                        if (!(CrystalMath.dist(ex, ey, ez, cx, cy, cz) > this.skill.placeReach) && !overlaps(me, x, by + 1, z) && !overlaps(foe, x, by + 1, z)) {
                            boolean taken = false;

                            for (CrystalBrain.Crystal c : crystals) {
                                if (Math.abs(c.x - cx) < 1.0 && Math.abs(c.z - cz) < 1.0 && c.y < cy + 2.0 && c.y + 2.0 > cy) {
                                    taken = true;
                                    break;
                                }
                            }

                            if (!taken) {
                                double approx = this.trade(me, foe, this.dmg(foe, cx, cy, cz, 1.0F, a, ahead), this.dmg(me, cx, cy, cz, 1.0F, a, ahead));
                                int at = n;
                                if (n != k || !(approx <= topScore[k - 1])) {
                                    if (n < k) {
                                        n++;
                                    } else {
                                        at = k - 1;
                                    }

                                    while (at > 0 && topScore[at - 1] < approx) {
                                        topScore[at] = topScore[at - 1];
                                        topPos[at][0] = topPos[at - 1][0];
                                        topPos[at][1] = topPos[at - 1][1];
                                        topPos[at][2] = topPos[at - 1][2];
                                        at--;
                                    }

                                    topScore[at] = approx;
                                    topPos[at][0] = x;
                                    topPos[at][1] = by;
                                    topPos[at][2] = z;
                                }
                            }
                        }
                    }
                }
            }
        }

        CrystalBrain.Cand best = null;
        double hp = me.ehp();

        for (int i = 0; i < n; i++) {
            int x = topPos[i][0];
            int by = topPos[i][1];
            int z = topPos[i][2];
            double cx = x + 0.5;
            double cy = by + 1.0;
            double cz = z + 0.5;
            float df = this.dmg(foe, cx, cy, cz, a.seen(cx, cy, cz, foe), a, ahead);
            float dm = this.dmg(me, cx, cy, cz, a.seen(cx, cy, cz, me), a, ahead);
            boolean kill = df >= foe.ehp() && !foe.totemReady;
            if (!(dm >= hp - 0.5) || me.totemReady || kill) {
                double score = this.trade(me, foe, df, dm);
                if (this.skill.noise > 0.0) {
                    score *= 1.0 + this.skill.noise * (this.rng.nextDouble() * 2.0 - 1.0);
                }

                double minScore = chase ? this.skill.minScore * 0.5 : this.skill.minScore;
                if (kill || !(df < this.skill.minDamage) && !(score < minScore)) {
                    double rank = score + (kill ? 100.0 : 0.0);
                    if (best == null || rank > best.score) {
                        CrystalBrain.Cand c = new CrystalBrain.Cand();
                        c.act = CrystalBrain.Act.PLACE;
                        c.a = x;
                        c.b = by;
                        c.c = z;
                        c.score = rank;
                        c.prio = 40.0 + Math.max(0.0, rank);
                        c.why = kill ? "kill shot" : "crystal";
                        best = c;
                    }
                }
            }
        }

        return best;
    }

    private void steer(int tick, CrystalBrain.Plan p, Fighter me, Fighter foe, List<CrystalBrain.Crystal> crystals, CrystalBrain.Arena a, boolean eating) {
        double dx = foe.x - me.x;
        double dz = foe.z - me.z;
        double d = Math.hypot(dx, dz);
        if (d < 1.0E-6) {
            dx = 1.0;
            dz = 0.0;
            d = 1.0;
        }

        double ux = dx / d;
        double uz = dz / d;
        if (tick >= this.nextStrafe) {
            this.strafe = this.rng.nextBoolean() ? 1 : -1;
            this.nextStrafe = tick + (int)(this.skill.strafeEvery * (0.6 + 0.8 * this.rng.nextDouble()));
        }

        double hold = this.skill.holdDistance;
        double radial;
        double side;
        if (d > hold + 1.2) {
            radial = 1.0;
            side = 0.25;
        } else if (d > hold - 0.6) {
            radial = Math.max(-0.4, Math.min(0.8, (d - hold) * 0.9));
            side = 0.9;
        } else {
            radial = -0.9;
            side = 0.5;
        }

        double wx = -uz * this.strafe * side + ux * radial;
        double wz = ux * this.strafe * side + uz * radial;
        double hp = me.ehp();
        if (this.skill.dodge > 0.0) {
            for (CrystalBrain.Crystal c : crystals) {
                if (!c.mine) {
                    float dm = CrystalMath.expected(me, c.x, c.y, c.z, 1.0F, a.difficulty(), 0, false);
                    if (dm >= 0.2 * hp) {
                        double cdx = me.x - c.x;
                        double cdz = me.z - c.z;
                        double cd = Math.max(0.5, Math.hypot(cdx, cdz));
                        double weight = this.skill.dodge * Math.min(1.0, dm / (0.5 * hp)) * 1.6;
                        wx += cdx / cd * weight;
                        wz += cdz / cd * weight;
                    }
                }
            }
        }

        double edge = Math.max(Math.abs(me.x), Math.abs(me.z));
        if (edge > 6.5) {
            double k = Math.min(2.0, (edge - 6.5) / 1.5);
            double len = Math.max(0.5, Math.hypot(me.x, me.z));
            wx -= me.x / len * k;
            wz -= me.z / len * k;
        }

        double len = Math.hypot(wx, wz);
        if (len > 1.0) {
            wx /= len;
            wz /= len;
        }

        double sp = this.skill.speed * (eating ? 0.35 : 1.0);
        p.wishX = wx * sp;
        p.wishZ = wz * sp;
        p.jump = me.onGround && this.skill.jumpChance > 0.0 && d < 5.0 && this.rng.nextDouble() < this.skill.jumpChance;
    }

    public enum Act {
        NONE,
        PLACE,
        BREAK,
        MELEE,
        EAT;
    }

    public interface Arena {
        int base(int i, int j, int k);

        float seen(double d, double e, double f, Fighter fighter);

        boolean inside(double d, double e);

        int difficulty();
    }

    private static final class Cand {
        CrystalBrain.Act act;
        double prio;
        int a;
        int b;
        int c;
        String why = "";
        double score;
    }

    public static class Crystal {
        public int id;
        public double x;
        public double y;
        public double z;
        public boolean mine;
        public int born;
    }

    public static final class Plan {
        public CrystalBrain.Act act = CrystalBrain.Act.NONE;
        public int bx;
        public int by;
        public int bz;
        public int crystal;
        public double wishX;
        public double wishZ;
        public boolean jump;
        public double lookX;
        public double lookY;
        public double lookZ;
        public boolean eatDone;
        public String why = "";
    }
}
