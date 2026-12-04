package fr.allan.zenclient.module.modules;

import com.mojang.blaze3d.platform.InputConstants;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public class Freelook extends Module {
    private final Setting.Bool thirdPerson = this.add(new Setting.Bool("Third person", "Turn around your player from behind, instead of from its eyes", true));
    private final Setting.Number distance = this.add(new Setting.Number("Distance", "How far behind your player the camera goes (blocks)", 4.0, 1.0, 16.0));
    private boolean looking;
    private float yaw;
    private float pitch;
    private float prevYaw;
    private float prevPitch;

    public Freelook() {
        super("Freelook", "Hold its key to look around without turning your player.", Category.CAMERA);
        this.defaultKey(342);
    }

    @Override
    public boolean holdsKey() {
        return true;
    }

    @Override
    public void onTick() {
        boolean down = MC.player != null && MC.screen == null && this.keybind >= 0 && InputConstants.isKeyDown(MC.getWindow(), this.keybind);
        if (down && !this.looking) {
            this.yaw = MC.player.getYRot();
            this.pitch = MC.player.getXRot();
            this.prevYaw = this.yaw;
            this.prevPitch = this.pitch;
        }

        this.looking = down;
    }

    @Override
    public void onDisable() {
        this.looking = false;
    }

    public boolean looking() {
        return this.isActive() && this.looking;
    }

    public void turn(double dx, double dy) {
        this.prevYaw = this.yaw;
        this.prevPitch = this.pitch;
        this.yaw += (float)dx * 0.15F;
        this.pitch = Mth.clamp(this.pitch + (float)dy * 0.15F, -90.0F, 90.0F);
    }

    public float getYaw(float partialTick) {
        return Mth.rotLerp(partialTick, this.prevYaw, this.yaw);
    }

    public float getPitch(float partialTick) {
        return Mth.lerp(partialTick, this.prevPitch, this.pitch);
    }

    public Vec3 cameraPosition(Vec3 eyes, float partialTick) {
        if (!(Boolean)this.thirdPerson.get()) {
            return eyes;
        }

        double y = Math.toRadians(this.getYaw(partialTick));
        double p = Math.toRadians(this.getPitch(partialTick));
        Vec3 look = new Vec3(-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p));
        return eyes.subtract(look.scale((Double)this.distance.get()));
    }

    public boolean thirdPerson() {
        return (Boolean)this.thirdPerson.get();
    }
}
