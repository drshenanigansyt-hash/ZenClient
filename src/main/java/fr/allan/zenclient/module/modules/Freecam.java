package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.fun.Achievements;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

public class Freecam extends Module {
    private final Setting.Number speed = this.add(new Setting.Number("Speed", "Camera speed", 1.0, 0.01, 500.0).curved(3.0));
    private final Setting.Bool sprintBoost = this.add(new Setting.Bool("Sprint boost", "Hold sprint to move faster", true));
    private final Setting.Bool toggleOnHurt = this.add(new Setting.Bool("Off on damage", "Return to the player when it takes damage", true));
    private final Setting.Bool lockInteractions = this.add(new Setting.Bool("Block interactions", "Ignore attack, use and pick block while in freecam", true));
    private boolean previousSmartCull = true;
    private Vec3 pos = Vec3.ZERO;
    private Vec3 prevPos = Vec3.ZERO;
    private float yaw;
    private float pitch;
    private float prevYaw;
    private float prevPitch;

    public Freecam() {
        super("Freecam", "Move the camera freely while your player stays in place.", Category.CAMERA);
        this.restoreOnLoad = false;
        this.defaultKey(71);
    }

    @Override
    public void onEnable() {
        if (MC.player == null) {
            this.setActive(false);
        } else {
            Achievements.unlock(Achievements.GHOST);
            this.previousSmartCull = MC.smartCull;
            MC.smartCull = false;
            MC.levelRenderer.needsUpdate();
            this.pos = MC.gameRenderer.getMainCamera().position();
            this.prevPos = this.pos;
            this.yaw = MC.player.getYRot();
            this.pitch = MC.player.getXRot();
            this.prevYaw = this.yaw;
            this.prevPitch = this.pitch;
        }
    }

    @Override
    public void onDisable() {
        MC.smartCull = this.previousSmartCull;
        if (MC.levelRenderer != null) {
            MC.levelRenderer.needsUpdate();
        }
    }

    @Override
    public void onTick() {
        if (MC.player == null || MC.level == null) {
            this.setActive(false);
        } else if ((Boolean)this.toggleOnHurt.get() && MC.player.hurtTime > 0) {
            this.setActive(false);
        }
    }

    public void placeCamera(Vec3 at, float yaw, float pitch) {
        this.pos = at;
        this.prevPos = at;
        this.yaw = yaw;
        this.pitch = Mth.clamp(pitch, -90.0F, 90.0F);
        this.prevYaw = this.yaw;
        this.prevPitch = this.pitch;
    }

    public boolean blocksInteractions() {
        return this.isActive() && (Boolean)this.lockInteractions.get();
    }

    public void handleInput(Input keys) {
        this.prevPos = this.pos;
        this.prevYaw = this.yaw;
        this.prevPitch = this.pitch;
        double forward = (keys.forward() ? 1 : 0) - (keys.backward() ? 1 : 0);
        double strafe = (keys.left() ? 1 : 0) - (keys.right() ? 1 : 0);
        double vertical = (keys.jump() ? 1 : 0) - (keys.shift() ? 1 : 0);
        if (forward != 0.0 || strafe != 0.0 || vertical != 0.0) {
            double yawRad = Math.toRadians(this.yaw);
            double pitchRad = Math.toRadians(this.pitch);
            Vec3 look = new Vec3(-Math.sin(yawRad) * Math.cos(pitchRad), -Math.sin(pitchRad), Math.cos(yawRad) * Math.cos(pitchRad));
            Vec3 left = new Vec3(Math.cos(yawRad), 0.0, Math.sin(yawRad));
            Vec3 move = look.scale(forward).add(left.scale(strafe)).add(0.0, vertical, 0.0);
            if (move.lengthSqr() > 1.0E-7) {
                move = move.normalize();
            }

            double perTick = (Double)this.speed.get() * 0.4 * (this.sprintBoost.get() && keys.sprint() ? 2.0 : 1.0);
            this.pos = this.pos.add(move.scale(perTick));
        }
    }

    public void turn(double dx, double dy) {
        this.yaw += (float)dx * 0.15F;
        this.pitch = Mth.clamp(this.pitch + (float)dy * 0.15F, -90.0F, 90.0F);
    }

    public Vec3 getPos(float partialTick) {
        return this.prevPos.lerp(this.pos, partialTick);
    }

    public float getYaw(float partialTick) {
        return Mth.rotLerp(partialTick, this.prevYaw, this.yaw);
    }

    public float getPitch(float partialTick) {
        return Mth.lerp(partialTick, this.prevPitch, this.pitch);
    }
}
