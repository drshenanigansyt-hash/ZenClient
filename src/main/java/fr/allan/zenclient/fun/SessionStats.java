package fr.allan.zenclient.fun;

import fr.allan.zenclient.gui.SessionRecapScreen;
import fr.allan.zenclient.module.Modules;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Map.Entry;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class SessionStats {
    private static long start;
    private static String server = "";
    private static double distance;
    private static double topSpeed;
    private static double speedNow;
    private static double highest;
    private static double lowest;
    private static int broken;
    private static int placed;
    private static int kills;
    private static int deaths;
    private static float damage;
    private static Vec3 last;
    private static float lastHealth = -1.0F;
    private static boolean wasDead;
    private static final Map<Entity, Long> HIT = new HashMap<>();
    private static SessionStats.Recap pending;

    private SessionStats() {
    }

    public static void register() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            ServerData data = client.getCurrentServer();
            reset(!client.isLocalServer() && data != null ? data.name : "");
            pending = null;
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            if (start != 0L && seconds() >= 60L && Modules.interfaceModule.sessionRecap()) {
                pending = recap();
            }

            start = 0L;
        });
    }

    private static void reset(String serverName) {
        start = System.currentTimeMillis();
        server = serverName;
        distance = 0.0;
        topSpeed = 0.0;
        speedNow = 0.0;
        highest = Double.NEGATIVE_INFINITY;
        lowest = Double.POSITIVE_INFINITY;
        broken = 0;
        placed = 0;
        kills = 0;
        deaths = 0;
        damage = 0.0F;
        last = null;
        lastHealth = -1.0F;
        wasDead = false;
        HIT.clear();
    }

    public static SessionStats.Recap recap() {
        return new SessionStats.Recap(
            server,
            seconds(),
            distance,
            broken,
            placed,
            kills,
            deaths,
            damage,
            topSpeed,
            Double.isInfinite(highest) ? 0 : (int)Math.floor(highest),
            Double.isInfinite(lowest) ? 0 : (int)Math.floor(lowest)
        );
    }

    public static long seconds() {
        return start == 0L ? 0L : (System.currentTimeMillis() - start) / 1000L;
    }

    public static double distance() {
        return distance;
    }

    public static double speedNow() {
        return speedNow;
    }

    public static int kills() {
        return kills;
    }

    public static int broken() {
        return broken;
    }

    public static int placed() {
        return placed;
    }

    public static void onAttack(Entity target) {
        if (target instanceof LivingEntity) {
            HIT.put(target, System.currentTimeMillis());
        }
    }

    public static void onBroken() {
        broken++;
    }

    public static void onPlaced() {
        placed++;
    }

    public static void tick(Minecraft mc) {
        if (pending != null && (mc.screen instanceof TitleScreen || mc.screen instanceof JoinMultiplayerScreen)) {
            SessionStats.Recap r = pending;
            pending = null;
            mc.setScreen(new SessionRecapScreen(mc.screen, r));
        }

        if (mc.player != null && start != 0L) {
            Vec3 here = mc.player.position();
            if (last != null) {
                double moved = here.distanceTo(last);
                if (moved < 5.0) {
                    distance += moved;
                    double dx = here.x - last.x;
                    double dz = here.z - last.z;
                    speedNow = Math.sqrt(dx * dx + dz * dz) * 20.0;
                    topSpeed = Math.max(topSpeed, speedNow);
                }
            }

            last = here;
            highest = Math.max(highest, here.y);
            lowest = Math.min(lowest, here.y);
            float health = mc.player.getHealth();
            if (lastHealth >= 0.0F && health < lastHealth) {
                damage = damage + (lastHealth - health);
            }

            lastHealth = health;
            boolean dead = mc.player.isDeadOrDying();
            if (dead && !wasDead) {
                deaths++;
            } else if (!dead && wasDead) {
                Achievements.unlock(Achievements.PHOENIX);
            }

            wasDead = dead;
            long now = System.currentTimeMillis();
            Iterator<Entry<Entity, Long>> it = HIT.entrySet().iterator();

            while (it.hasNext()) {
                Entry<Entity, Long> e = it.next();
                if (e.getKey() instanceof LivingEntity living && living.isDeadOrDying()) {
                    kills++;
                    it.remove();
                } else if (now - e.getValue() > 4000L || e.getKey().isRemoved()) {
                    it.remove();
                }
            }
        }
    }

    public record Recap(
        String server, long seconds, double distance, int broken, int placed, int kills, int deaths, float damage, double topSpeed, int highest, int lowest
    ) {
    }
}
