package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.InvSeeScreen;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.util.Lang;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public class InvSee extends Module {
    public InvSee() {
        super(
            "Inv See",
            "Look at a player and see their armour, held items, enchantments and durability, and what is in a shulker box they hold.",
            Category.UTILITY
        );
        this.restoreOnLoad = false;
    }

    public static Player target() {
        LocalPlayer self = MC.player;
        if (self != null && MC.level != null) {
            if (MC.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof Player p && p != self) {
                return p;
            } else {
                Vec3 eye = self.getEyePosition();
                Vec3 look = self.getViewVector(1.0F);
                Player best = null;
                double bestAngle = 12.0;

                for (Player p : MC.level.players()) {
                    if (p != self && !p.isSpectator()) {
                        Vec3 to = p.getBoundingBox().getCenter().subtract(eye);
                        double d = to.length();
                        if (d > 0.01 && d <= 128.0) {
                            double angle = Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, look.dot(to) / d))));
                            if (angle < bestAngle) {
                                bestAngle = angle;
                                best = p;
                            }
                        }
                    }
                }

                return best;
            }
        } else {
            return null;
        }
    }

    @Override
    public void onEnable() {
        Player p = target();
        if (p == null) {
            if (MC.player != null) {
                MC.player.displayClientMessage(Component.literal("[Inv See] " + Lang.t("Look at a player first")), true);
            }
        } else {
            MC.setScreen(new InvSeeScreen(p));
        }

        this.setActive(false);
    }
}
