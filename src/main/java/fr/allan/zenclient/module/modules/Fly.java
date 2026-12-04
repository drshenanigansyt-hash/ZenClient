package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;

/**
 * Flight outside creative mode. Creative mode switches on the game's own creative flight (same controls, Speed sets the
 * flying speed); Velocity mode sets the player's motion every tick from the movement keys, so it stops dead when you let go.
 * Nothing here hides it: a server that does not allow flight kicks you after a few seconds in the air, anticheats flag it,
 * and the server still counts the fall when you land.
 */
public class Fly extends Module {
    // vanilla creative flight (flying speed 0.05) moves about 10.9 blocks a second
    private static final double CREATIVE_BLOCKS_PER_SECOND = 10.9;
    private static final float CREATIVE_FLYING_SPEED = 0.05F;
    private final Setting.Choice<Fly.Mode> mode = this.add(
        new Setting.Choice<>(
            "Mode",
            "Creative uses the game's own creative flight; Velocity moves you at a fixed speed and stops as soon as you let go",
            Fly.Mode.CREATIVE
        )
    );
    private final Setting.Number speed = this.add(
        new Setting.Number("Speed", "Horizontal speed in blocks per second (creative flight is about 11)", 11.0, 1.0, 100.0).curved(2.0)
    );
    private final Setting.Number vertical = this.add(
        new Setting.Number("Vertical speed", "Velocity mode: blocks per second up (jump) and down (sneak)", 8.0, 1.0, 50.0)
    );
    private boolean hadMayfly;
    private boolean wasFlying;
    private float oldFlyingSpeed = CREATIVE_FLYING_SPEED;
    private boolean warned;

    public Fly() {
        super(
            "Fly",
            "Fly outside creative. Servers that don't allow flight kick you after a few seconds in the air and anticheats flag it; the fall still counts when you land.",
            Category.MOVEMENT
        );
        this.restoreOnLoad = false;
    }

    @Override
    public void onEnable() {
        LocalPlayer player = MC.player;
        if (player == null) {
            return;
        }
        Abilities abilities = player.getAbilities();
        this.hadMayfly = abilities.mayfly;
        this.wasFlying = abilities.flying;
        this.oldFlyingSpeed = abilities.getFlyingSpeed();
        if (!this.warned && !MC.isLocalServer()) {
            this.warned = true;
            player.displayClientMessage(
                Component.literal("[ZenClient] " + Lang.t("Servers that don't allow flight kick you after a few seconds in the air, and anticheats flag flying")),
                false
            );
        }
    }

    @Override
    public void onTick() {
        LocalPlayer player = MC.player;
        if (player == null) {
            return;
        }
        Abilities abilities = player.getAbilities();
        if (this.mode.get() == Fly.Mode.CREATIVE) {
            abilities.mayfly = true;
            abilities.flying = true;
            abilities.setFlyingSpeed((float)(CREATIVE_FLYING_SPEED * (Double)this.speed.get() / CREATIVE_BLOCKS_PER_SECOND));
            return;
        }
        if (!player.isCreative() && !player.isSpectator()) {
            abilities.flying = false;
        }
        // the same turn by yaw the game uses for walking input (strafe on x, forward on y)
        Vec2 move = player.input.getMoveVector();
        Input keys = player.input.keyPresses;
        double perTick = (Double)this.speed.get() / 20.0;
        double yaw = Math.toRadians(player.getYRot());
        double sin = Math.sin(yaw);
        double cos = Math.cos(yaw);
        double x = (move.x * cos - move.y * sin) * perTick;
        double z = (move.y * cos + move.x * sin) * perTick;
        double up = (Double)this.vertical.get() / 20.0;
        double y = keys.jump() == keys.shift() ? 0.0 : keys.jump() ? up : -up;
        player.setDeltaMovement(x, y, z);
    }

    @Override
    public void onDisable() {
        LocalPlayer player = MC.player;
        if (player == null) {
            return;
        }
        Abilities abilities = player.getAbilities();
        abilities.setFlyingSpeed(this.oldFlyingSpeed);
        if (!player.isCreative() && !player.isSpectator()) {
            // keeps flight a server gave you (like /fly); otherwise you fall
            abilities.mayfly = this.hadMayfly;
            abilities.flying = this.hadMayfly && this.wasFlying;
        }
    }

    @Override
    public String info() {
        return Lang.t(this.mode.get().toString());
    }

    public enum Mode {
        CREATIVE("Creative"),
        VELOCITY("Velocity");

        private final String label;

        Mode(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return this.label;
        }
    }
}
