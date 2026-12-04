package fr.allan.zenclient.module.modules;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.WorldKey;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Remembers your pearl stasis chambers (a trapdoor over flowing water holding a suspended ender pearl) per server,
 * marks them in the world, and releases the nearest one with a click when you walk up to it. A stasis chamber lets
 * you teleport back to a saved spot: throw a pearl into the chamber so it hangs in stasis, then opening the trapdoor
 * drops it into the water and the throw teleports you. This just keeps track of where yours are and triggers the
 * nearest one; it cannot pull a pearl you are not standing next to (that needs redstone or a second account).
 */
public class StasisChamber extends EspModule {
    private final Setting.Number range = this.add(
        new Setting.Number("Range", "Mark chambers up to this far from the camera (blocks)", 128.0, 16.0, 1024.0).curved(2.0)
    );
    private final Setting.Action addHere = this.add(new Setting.Action("Add here", "Save the block your crosshair is on as a stasis chamber", this::addHere));
    private final Setting.Action trigger = this.add(new Setting.Action("Release nearest", "Open the nearest saved chamber's trapdoor in reach to drop its pearl", this::triggerNearest));
    private final Setting.Action forget = this.add(new Setting.Action("Forget all", "Clear the saved chambers of this server", this::forgetAll));
    private final List<StasisChamber.Chamber> chambers = new ArrayList<>();
    private final List<EspModule.Target> targets = new ArrayList<>();
    private String loadedWorld = "";
    private long ticks;

    public StasisChamber() {
        super("Stasis Chamber", "Remembers your pearl stasis chambers per server, marks them, and releases the nearest one with a click.", Category.UTILITY);
        this.restoreOnLoad = false;
    }

    private static final class Chamber {
        final String dimension;
        final BlockPos pos;
        String name;

        Chamber(String dimension, BlockPos pos, String name) {
            this.dimension = dimension;
            this.pos = pos;
            this.name = name;
        }
    }

    private String dimension() {
        return MC.level == null ? "" : MC.level.dimension().identifier().toString();
    }

    private Path file() {
        return Config.directory().resolve("stasis").resolve(this.loadedWorld + ".json");
    }

    private void ensureLoaded() {
        String key = WorldKey.current();
        if (!key.equals(this.loadedWorld)) {
            this.save();
            this.loadedWorld = key;
            this.chambers.clear();
            this.targets.clear();
            Path f = this.file();
            if (Files.exists(f)) {
                try {
                    for (JsonElement e : JsonParser.parseString(Files.readString(f)).getAsJsonArray()) {
                        JsonObject o = e.getAsJsonObject();
                        this.chambers.add(new StasisChamber.Chamber(o.get("d").getAsString(), BlockPos.of(o.get("p").getAsLong()), o.get("n").getAsString()));
                    }
                } catch (RuntimeException | IOException var6) {
                    this.chambers.clear();
                }
            }
        }
    }

    private void save() {
        if (!this.loadedWorld.isEmpty()) {
            JsonArray array = new JsonArray();
            for (StasisChamber.Chamber c : this.chambers) {
                JsonObject o = new JsonObject();
                o.addProperty("d", c.dimension);
                o.addProperty("p", c.pos.asLong());
                o.addProperty("n", c.name);
                array.add(o);
            }
            try {
                Files.createDirectories(this.file().getParent());
                Files.writeString(this.file(), array.toString());
            } catch (IOException var4) {
            }
        }
    }

    private void say(String text) {
        if (MC.player != null) {
            MC.player.displayClientMessage(Component.literal("[Stasis] " + text), false);
        }
    }

    private void addHere() {
        if (MC.player == null || MC.level == null) {
            return;
        }
        this.ensureLoaded();
        if (!(MC.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            this.say(Lang.t("Look at the trapdoor of your stasis chamber, then use Add here."));
            return;
        }
        BlockPos pos = hit.getBlockPos();
        String dim = this.dimension();
        for (StasisChamber.Chamber c : this.chambers) {
            if (c.dimension.equals(dim) && c.pos.equals(pos)) {
                this.say(Lang.t("That chamber is already saved."));
                return;
            }
        }
        String name = Lang.f("Stasis %d", this.chambers.size() + 1);
        this.chambers.add(new StasisChamber.Chamber(dim, pos.immutable(), name));
        this.save();
        this.say(Lang.f("Saved %s at %d %d %d", name, pos.getX(), pos.getY(), pos.getZ()));
    }

    private void triggerNearest() {
        LocalPlayer me = MC.player;
        if (me == null || MC.level == null || MC.gameMode == null) {
            return;
        }
        this.ensureLoaded();
        String dim = this.dimension();
        Vec3 eye = me.getEyePosition();
        double reach = me.blockInteractionRange();
        StasisChamber.Chamber best = null;
        StasisChamber.Chamber nearestOut = null;
        double bestSq = reach * reach;
        double nearestSq = Double.MAX_VALUE;
        for (StasisChamber.Chamber c : this.chambers) {
            if (c.dimension.equals(dim)) {
                double d = eye.distanceToSqr(Vec3.atCenterOf(c.pos));
                if (d <= bestSq) {
                    bestSq = d;
                    best = c;
                }
                if (d < nearestSq) {
                    nearestSq = d;
                    nearestOut = c;
                }
            }
        }
        if (best == null) {
            if (nearestOut == null) {
                this.say(Lang.t("No chambers saved here. Look at a trapdoor and use Add here."));
            } else {
                BlockPos p = nearestOut.pos;
                this.say(Lang.f("Nearest chamber %s is %d blocks away at %d %d %d - walk closer.", nearestOut.name, (int)Math.sqrt(nearestSq), p.getX(), p.getY(), p.getZ()));
            }
            return;
        }
        Vec3 centre = Vec3.atCenterOf(best.pos);
        Direction face = Direction.getApproximateNearest(eye.subtract(centre));
        Vec3 hitPoint = centre.add(face.getUnitVec3().scale(0.5));
        MC.gameMode.useItemOn(me, InteractionHand.MAIN_HAND, new BlockHitResult(hitPoint, face, best.pos, false));
        me.swing(InteractionHand.MAIN_HAND);
        this.say(Lang.f("Released %s", best.name));
    }

    private void forgetAll() {
        this.ensureLoaded();
        this.chambers.clear();
        this.targets.clear();
        this.save();
        this.say(Lang.t("Cleared this server's chambers."));
    }

    @Override
    public void onDisable() {
        this.save();
    }

    @Override
    public void onTick() {
        if (MC.level != null) {
            this.ensureLoaded();
            if (this.ticks++ % 10L == 0L) {
                this.rebuildTargets();
            }
        }
    }

    private void rebuildTargets() {
        this.targets.clear();
        String dim = this.dimension();
        double max = this.range.get();
        Vec3 me = MC.gameRenderer.getMainCamera().position();
        for (StasisChamber.Chamber c : this.chambers) {
            if (c.dimension.equals(dim) && Vec3.atCenterOf(c.pos).distanceToSqr(me) <= max * max) {
                this.targets.add(new EspModule.Target(new AABB(c.pos).inflate(0.03), 0xFF40D0FF, c, c.name));
            }
        }
        this.setCount(this.targets.size());
    }

    @Override
    public void collect(Vec3 cameraPos, float tickDelta, List<EspModule.Target> out) {
        out.addAll(this.targets);
    }
}
