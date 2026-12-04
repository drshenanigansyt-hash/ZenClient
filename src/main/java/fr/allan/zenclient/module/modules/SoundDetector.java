package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.Draw;
import fr.allan.zenclient.gui.HudLayout;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.late.Access;
import fr.allan.zenclient.mixin.EntityBoundSoundInstanceAccessor;
import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.WorldKey;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.EntityBoundSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Everything you can hear, shown where it came from: a round radar of the last sounds turned with your view, a
 * subtitle-style list with an arrow and the distance, and short pings in the world. It listens at SoundManager.play
 * (SoundManagerMixin), so it gets what the game plays: sounds the server sends and the ones the game makes itself.
 * A sound bound to an entity names it; another one is put on the player (else mob) standing within 2 blocks of it.
 * LeakFinder keeps lasting marks of telling sounds; this is the live view.
 */
public class SoundDetector extends EspModule {
    // clockwise from straight ahead, in steps of 45 degrees
    private static final String[] ARROWS = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
    private static final long MERGE_MS = 2000L;
    private static final int KEEP = 64;
    private final Setting.Bool players = this.add(new Setting.Bool("Players", "What players do: eating, armour, hits, bows, pearls, totems", true));
    private final Setting.Bool footsteps = this.add(
        new Setting.Bool("Footsteps", "Steps of players and mobs: busy, but shows who is walking up to you (sneaking makes none)", true)
    );
    private final Setting.Bool hostile = this.add(new Setting.Bool("Hostile mobs", "Zombies, skeletons, creepers hissing and the like", true));
    private final Setting.Bool animals = this.add(
        new Setting.Bool("Animals and items", "Animals, plus thrown items and arrows, which the game files with them", false)
    );
    private final Setting.Bool blocks = this.add(
        new Setting.Bool("Blocks", "Doors, chests, pistons, blocks broken and placed, note blocks, jukeboxes", true)
    );
    private final Setting.Bool radar = this.add(new Setting.Bool("Radar", "A round map with a dot for each sound, turned with your view", true));
    private final Setting.Bool list = this.add(new Setting.Bool("List", "The last sounds, each with an arrow to where it came from and how far", true));
    private final Setting.Bool labels = this.add(new Setting.Bool("Labels", "Name each sound in the world where it happened", true));
    private final Setting.Number duration = this.add(new Setting.Number("Show for", "Seconds a sound stays shown", 6.0, 1.0, 60.0));
    private final Setting.Number range = this.add(
        new Setting.Number("Radar range", "Blocks from the radar's centre to its edge (farther sounds sit on the edge)", 24.0, 8.0, 128.0)
    );
    private final Setting.Number size = this.add(new Setting.Number("Radar size", "Diameter of the radar on screen", 90.0, 50.0, 200.0));
    private final Setting.Number lines = this.add(new Setting.Number("List lines", "How many sounds the list shows", 6.0, 1.0, 15.0));
    private final Setting.Number near = this.add(new Setting.Number("Ignore near you", "Skip sounds within this many blocks of you (your own)", 3.0, 0.0, 8.0));
    private final Setting.Choice<Notifications.Corner> corner = this.add(
        new Setting.Choice<>("Position", "Where the radar and the list sit on the screen", Notifications.Corner.TOP_RIGHT)
    );
    // newest first
    private final ArrayDeque<SoundDetector.Ping> pings = new ArrayDeque<>();
    private final Map<Identifier, String> names = new HashMap<>();
    private final List<EspModule.Target> targets = new ArrayList<>();
    private String context = "";
    private long lastAction;

    public SoundDetector() {
        super(
            "Sound Detector",
            "Everything you can hear, shown where it came from: a radar, a list with arrows and distances, and pings in the world, naming the player or mob that made it."
        );
    }

    private enum Group {
        PLAYER(0xFFFF5C5C),
        STEP(0xFFDDDDDD),
        HOSTILE(0xFFFF9A3C),
        ANIMAL(0xFF6BE38F),
        BLOCK(0xFF5CC8FF);

        final int color;

        Group(int color) {
            this.color = color;
        }
    }

    private static final class Ping {
        final Identifier id;
        final SoundDetector.Group group;
        final String what;
        final String who;
        double x;
        double y;
        double z;
        long time;
        int count = 1;

        Ping(Identifier id, SoundDetector.Group group, String what, String who, double x, double y, double z, long time) {
            this.id = id;
            this.group = group;
            this.what = what;
            this.who = who;
            this.x = x;
            this.y = y;
            this.z = z;
            this.time = time;
        }
    }

    /** Called from SoundManagerMixin on the render thread for each sound the game starts. */
    public void onSound(SoundInstance sound) {
        if (!this.isActive() || MC.player == null || MC.level == null || sound.isRelative() || sound.getAttenuation() == SoundInstance.Attenuation.NONE) {
            return;
        }
        Identifier id = sound.getIdentifier();
        SoundDetector.Group group = groupOf(sound.getSource(), id.getPath());
        if (group == null || !this.shows(group)) {
            return;
        }
        Entity entity = sound instanceof EntityBoundSoundInstance ? Access.of(EntityBoundSoundInstanceAccessor.class, sound).zenclient$entity() : null;
        // yours: you, your arrows/pearls/tridents
        if (entity == MC.player || entity instanceof Projectile projectile && projectile.getOwner() == MC.player) {
            return;
        }
        double x = sound.getX();
        double y = sound.getY();
        double z = sound.getZ();
        double ignore = (Double)this.near.get();
        double d2 = MC.player.position().distanceToSqr(x, y, z);
        if (d2 < ignore * ignore) {
            return;
        }
        // blocks you break, place, open or hit within reach while you click
        if (System.currentTimeMillis() - this.lastAction < 700L && d2 < 49.0) {
            return;
        }
        if (entity == null && group != SoundDetector.Group.BLOCK) {
            entity = nearest(x, y, z);
        }
        String who = entity == null ? null : entity.getName().getString();
        long now = System.currentTimeMillis();
        // the same sound again from the same spot (mining, walking, a farm) is counted on one ping
        for (Iterator<SoundDetector.Ping> it = this.pings.iterator(); it.hasNext(); ) {
            SoundDetector.Ping p = it.next();
            if (now - p.time < MERGE_MS && p.id.equals(id) && Objects.equals(p.who, who) && dist2(p, x, y, z) < 9.0) {
                it.remove();
                p.count++;
                p.time = now;
                p.x = x;
                p.y = y;
                p.z = z;
                this.pings.addFirst(p);
                return;
            }
        }
        this.pings.addFirst(new SoundDetector.Ping(id, group, this.name(id), who, x, y, z, now));
        while (this.pings.size() > KEEP) {
            this.pings.removeLast();
        }
    }

    private static SoundDetector.Group groupOf(SoundSource source, String path) {
        // block.stone.step, entity.zombie.step...
        if (path.endsWith(".step") || path.contains(".step.")) {
            return SoundDetector.Group.STEP;
        }
        return switch (source) {
            case PLAYERS -> SoundDetector.Group.PLAYER;
            case HOSTILE -> SoundDetector.Group.HOSTILE;
            case NEUTRAL -> SoundDetector.Group.ANIMAL;
            case BLOCKS, RECORDS -> SoundDetector.Group.BLOCK;
            default -> null;
        };
    }

    private boolean shows(SoundDetector.Group group) {
        return switch (group) {
            case PLAYER -> this.players.get();
            case STEP -> this.footsteps.get();
            case HOSTILE -> this.hostile.get();
            case ANIMAL -> this.animals.get();
            case BLOCK -> this.blocks.get();
        };
    }

    /** The player within 2 blocks of the sound, else the closest other entity there. */
    private static Entity nearest(double x, double y, double z) {
        Entity player = null;
        Entity other = null;
        double bestPlayer = 4.0;
        double bestOther = 4.0;
        for (Entity e : MC.level.entitiesForRendering()) {
            if (e == MC.player) {
                continue;
            }
            double d = e.getBoundingBox().getCenter().distanceToSqr(x, y, z);
            if (e instanceof Player) {
                if (d < bestPlayer) {
                    bestPlayer = d;
                    player = e;
                }
            } else if (d < bestOther) {
                bestOther = d;
                other = e;
            }
        }
        return player != null ? player : other;
    }

    private static double dist2(SoundDetector.Ping p, double x, double y, double z) {
        double dx = p.x - x;
        double dy = p.y - y;
        double dz = p.z - z;
        return dx * dx + dy * dy + dz * dz;
    }

    /** The game's own subtitle for the sound ("Chest opens", "Footsteps"), else words from its id. */
    private String name(Identifier id) {
        return this.names.computeIfAbsent(id, k -> {
            WeighedSoundEvents events = MC.getSoundManager().getSoundEvent(k);
            Component subtitle = events == null ? null : events.getSubtitle();
            if (subtitle != null && !subtitle.getString().isBlank()) {
                return subtitle.getString();
            }
            String[] parts = k.getPath().split("\\.");
            String tail = parts.length >= 2 ? parts[parts.length - 2] + " " + parts[parts.length - 1] : k.getPath();
            tail = tail.replace('_', ' ');
            return tail.isEmpty() ? k.getPath() : Character.toUpperCase(tail.charAt(0)) + tail.substring(1);
        });
    }

    @Override
    public void onTick() {
        if (MC.level == null || MC.player == null) {
            this.pings.clear();
            this.targets.clear();
            return;
        }
        String now = WorldKey.current() + "|" + MC.level.dimension().identifier();
        if (!now.equals(this.context)) {
            this.context = now;
            this.pings.clear();
            // subtitles follow the game's language
            this.names.clear();
        }
        long time = System.currentTimeMillis();
        if (MC.options.keyAttack.isDown() || MC.options.keyUse.isDown() || MC.gameMode != null && MC.gameMode.isDestroying()) {
            this.lastAction = time;
        }
        long keep = (long)((Double)this.duration.get() * 1000.0);
        this.pings.removeIf(p -> time - p.time > keep);
        this.targets.clear();
        for (SoundDetector.Ping p : this.pings) {
            double h = 0.2 + Math.min(4, p.count) * 0.05;
            this.targets.add(new EspModule.Target(new AABB(p.x - h, p.y - h, p.z - h, p.x + h, p.y + h, p.z + h), p.group.color, p, p.what));
        }
        this.setCount(this.pings.size());
    }

    @Override
    public void onDisable() {
        this.pings.clear();
        this.targets.clear();
    }

    @Override
    public void collect(Vec3 cameraPos, float tickDelta, List<EspModule.Target> out) {
        out.addAll(this.targets);
    }

    private String describe(SoundDetector.Ping p, Vec3 me) {
        String text = p.count > 1 ? p.what + " x" + p.count : p.what;
        if (p.who != null) {
            text = text + " · " + p.who;
        }
        int dy = (int)Math.round(p.y - me.y);
        String height = Math.abs(dy) >= 3 ? (dy > 0 ? " (+" + dy + ")" : " (" + dy + ")") : "";
        return text + " · " + Math.round(Math.sqrt(me.distanceToSqr(p.x, p.y, p.z))) + "m" + height;
    }

    public void renderLabels(GuiGraphics g, DeltaTracker tracker) {
        if (this.isActive() && this.labels.get() && !this.pings.isEmpty() && !MC.options.hideGui && MC.screen == null && MC.player != null) {
            Vec3 me = MC.player.position();
            int shown = 0;
            for (SoundDetector.Ping p : this.pings) {
                if (shown++ >= 12) {
                    break;
                }
                LeakFinder.drawTag(g, new Vec3(p.x, p.y + 0.6, p.z), this.describe(p, me), p.group.color);
            }
        }
    }

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        boolean showRadar = this.radar.get();
        boolean showList = this.list.get();
        if (!this.isActive() || MC.player == null || MC.level == null || MC.options.hideGui || !showRadar && !showList) {
            return;
        }
        Theme t = ThemeManager.current();
        Font font = MC.font;
        int r = ((Double)this.size.get()).intValue() / 2;
        int maxLines = ((Double)this.lines.get()).intValue();
        List<SoundDetector.Ping> rows = new ArrayList<>();
        for (SoundDetector.Ping p : this.pings) {
            if (rows.size() >= maxLines) {
                break;
            }
            rows.add(p);
        }
        int w = Math.max(showRadar ? 2 * r + 1 : 0, showList ? 180 : 0);
        int listH = showList ? Math.max(1, rows.size()) * 10 + 4 : 0;
        int h = (showRadar ? 2 * r + 1 : 0) + (showRadar && showList ? 4 : 0) + listH;
        Notifications.Corner c = this.corner.get();
        boolean right = c == Notifications.Corner.TOP_RIGHT || c == Notifications.Corner.BOTTOM_RIGHT;
        boolean bottom = c == Notifications.Corner.BOTTOM_RIGHT || c == Notifications.Corner.BOTTOM_LEFT;
        int x = right ? g.guiWidth() - w - 6 : 6;
        int y = bottom ? g.guiHeight() - h - 48 : 52;
        HudLayout.push(g, "Sound Detector", x, y, w, h);
        float partial = tracker.getGameTimeDeltaPartialTick(false);
        double px = MC.player.xOld + (MC.player.getX() - MC.player.xOld) * partial;
        double pz = MC.player.zOld + (MC.player.getZ() - MC.player.zOld) * partial;
        Vec3 me = new Vec3(px, MC.player.yOld + (MC.player.getY() - MC.player.yOld) * partial, pz);
        double yaw = Math.toRadians(MC.player.getViewYRot(partial));
        long now = System.currentTimeMillis();
        double keep = (Double)this.duration.get() * 1000.0;
        if (showRadar) {
            int cx = x + w / 2;
            int cy = y + r;
            for (int dy = -r; dy <= r; dy++) {
                int half = (int)Math.sqrt((double)r * r - dy * dy);
                g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, -1609560040);
                g.fill(cx - half, cy + dy, cx - half + 1, cy + dy + 1, t.accent);
                g.fill(cx + half, cy + dy, cx + half + 1, cy + dy + 1, t.accent);
            }
            g.fill(cx - r + 4, cy, cx + r - 3, cy + 1, Draw.fade(t.border, 0.6F));
            g.fill(cx, cy - r + 4, cx + 1, cy + r - 3, Draw.fade(t.border, 0.6F));
            double scale = r / (Double)this.range.get();
            // oldest first, so the newest sounds are drawn on top
            for (Iterator<SoundDetector.Ping> it = this.pings.descendingIterator(); it.hasNext(); ) {
                SoundDetector.Ping p = it.next();
                float alpha = (float)Math.max(0.3, 1.0 - (now - p.time) / keep);
                blip(g, cx, cy, r, px, pz, yaw, scale, p.x, p.z, Draw.fade(p.group.color, alpha), p.count > 2 ? 4 : 3);
            }
            g.fill(cx - 1, cy - 3, cx + 2, cy + 3, -1);
            g.fill(cx - 2, cy - 1, cx + 3, cy + 1, -1);
        }
        if (showList) {
            int ly = y + (showRadar ? 2 * r + 5 : 0);
            g.fill(x, ly, x + w, ly + listH, -1609560040);
            g.fill(x, ly, x + 1, ly + listH, t.accent);
            if (rows.isEmpty()) {
                g.drawString(font, Lang.t("Listening…"), x + 5, ly + 3, Draw.fade(t.headerText, 0.6F), false);
            }
            int row = 0;
            for (SoundDetector.Ping p : rows) {
                float alpha = (float)Math.max(0.35, 1.0 - (now - p.time) / keep);
                String text = arrow(p, px, pz, yaw) + " " + this.describe(p, me);
                g.drawString(font, font.plainSubstrByWidth(text, w - 9), x + 5, ly + 3 + row * 10, Draw.fade(p.group.color, alpha), false);
                row++;
            }
        }
        HudLayout.pop(g);
    }

    /** Where the sound is compared with where you look (Radar's turn: right on screen, forward up). */
    private static String arrow(SoundDetector.Ping p, double px, double pz, double yaw) {
        double dx = p.x - px;
        double dz = p.z - pz;
        double right = dx * -Math.cos(yaw) + dz * -Math.sin(yaw);
        double forward = dx * -Math.sin(yaw) + dz * Math.cos(yaw);
        int i = (int)Math.round(Math.atan2(right, forward) / (Math.PI / 4.0)) & 7;
        return ARROWS[i];
    }

    private static void blip(GuiGraphics g, int cx, int cy, int r, double px, double pz, double yaw, double scale, double x, double z, int color, int dot) {
        double dx = x - px;
        double dz = z - pz;
        double right = dx * -Math.cos(yaw) + dz * -Math.sin(yaw);
        double forward = dx * -Math.sin(yaw) + dz * Math.cos(yaw);
        double sx = right * scale;
        double sy = -forward * scale;
        double distance = Math.sqrt(sx * sx + sy * sy);
        double edge = r - dot - 1;
        // a sound past the range sits on the edge, so you still see which way it was
        if (distance > edge) {
            sx = sx / distance * edge;
            sy = sy / distance * edge;
        }
        int x0 = cx + (int)Math.round(sx) - dot / 2;
        int y0 = cy + (int)Math.round(sy) - dot / 2;
        g.fill(x0, y0, x0 + dot, y0 + dot, color);
    }
}
