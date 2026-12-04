package fr.allan.zenclient.module.bedwars;

import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Warns you the moment there is nothing under you but the void, and optionally when you are about to walk off into it. */
public class VoidWarning extends BwModule {
    private final Setting.Bool edge = this.add(new Setting.Bool("Edge warning", "Also warn while you sprint towards the void", false));
    private String warning = "";
    private boolean wasWarning;

    public VoidWarning() {
        super("Void Warning", "Warns you with a sound when you are falling into, or running towards, the void.");
    }

    private static boolean voidAt(Vec3 pos) {
        int minY = MC.level.getMinY();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(Math.floor(pos.x), Math.floor(pos.y) - 1, Math.floor(pos.z));
        for (int y = p.getY(); y >= minY; y--) {
            p.setY(y);
            if (!MC.level.getBlockState(p).isAir()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void onTick() {
        this.warning = "";
        if (MC.player == null || MC.level == null || MC.player.isSpectator() || MC.player.getAbilities().flying) {
            this.wasWarning = false;
            return;
        }
        Vec3 pos = MC.player.position();
        if (!MC.player.onGround() && voidAt(pos)) {
            this.warning = Lang.t("VOID BELOW YOU");
        } else if ((Boolean)this.edge.get() && MC.player.isSprinting()) {
            Vec3 v = MC.player.getDeltaMovement().multiply(1.0, 0.0, 1.0);
            if (v.lengthSqr() > 0.01 && voidAt(pos.add(v.normalize().scale(1.5)))) {
                this.warning = Lang.t("VOID AHEAD");
            }
        }
        boolean now = !this.warning.isEmpty();
        if (now && !this.wasWarning) {
            Bedwars.ping(0.5F);
        }
        this.wasWarning = now;
    }

    @Override
    public void renderHud(GuiGraphics g) {
        if (!this.warning.isEmpty() && MC.screen == null) {
            Bedwars.banner(g, this.warning, 0xFFFF3B30, 0.62F, 1.6F);
        }
    }
}
