package fr.allan.zenclient.module.modules;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;

/**
 * The old 1.8 sword block, as a look only: holding right click with a sword tilts it across your view like 1.8 did.
 * Nothing changes for the server (swords can't block since 1.9). "Swing" adds a 1.7-style slide or a stab to the hit swing.
 */
public class SwordBlock extends Module {
    private final Setting.Bool block = this.add(new Setting.Bool("Block pose", "Hold right click with a sword to show the 1.8 block pose", true));
    private final Setting.Choice<Swing> swing = this.add(new Setting.Choice<>("Swing", "Vanilla, Slide (the sword slides down and back like 1.7) or Stab (a short push forward)", Swing.VANILLA));
    private final Setting.Number speed = this.add(new Setting.Number("Swing speed", "How fast the hit swing looks (look only, the real swing timing does not change)", 1.0, 0.5, 2.0));
    private float smooth;

    public enum Swing {
        VANILLA("Vanilla"),
        SLIDE("Slide"),
        STAB("Stab"),
        SPIN("Spin"),
        CHOP("Chop"),
        PUSH("Push"),
        SMOOTH("Smooth");

        private final String label;

        Swing(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return this.label;
        }
    }

    public SwordBlock() {
        super("Sword Block", "The 1.8 sword block pose when you hold right click with a sword, and other hit swings. A look only.", Category.STYLE);
    }

    @Override
    public boolean showInList() {
        return false;
    }

    private boolean blocking(ItemStack stack) {
        return this.block.get() && stack.is(ItemTags.SWORDS) && MC.screen == null && MC.options.keyUse.isDown();
    }

    /** First-person main-hand item, before the item's own transform: the 1.8 block pose and the swing styles. */
    public void transform(PoseStack pose, ItemStack stack, HumanoidArm arm, float swingProgress) {
        float side = arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
        float target = this.blocking(stack) ? 1.0F : 0.0F;
        this.smooth += (target - this.smooth) * 0.35F; // eases in and out over a few frames
        if (this.smooth > 0.01F) {
            float k = this.smooth;
            pose.translate(-0.18F * side * k, 0.08F * k, 0.0F);
            pose.mulPose(Axis.YP.rotationDegrees(30.0F * side * k));
            pose.mulPose(Axis.XP.rotationDegrees(-80.0F * k));
            pose.mulPose(Axis.YP.rotationDegrees(60.0F * side * k));
        }
        if (swingProgress > 0.0F) {
            // Look-only speed: reshape the 0..1 progress (ends stay 0 and 1, the real swing timing is untouched).
            float p = Math.min(1.0F, swingProgress);
            double speed = this.speed.get();
            if (Math.abs(speed - 1.0) > 0.01) {
                p = (float)Math.pow(p, 1.0 / speed);
            }
            float s = (float)Math.sin(Math.sqrt(p) * Math.PI);
            float arc = (float)Math.sin(p * Math.PI);
            switch (this.swing.get()) {
                case SLIDE -> {
                    pose.translate(0.0F, -0.12F * s, 0.04F * s);
                    pose.mulPose(Axis.XP.rotationDegrees(-25.0F * s));
                }
                case STAB -> pose.translate(0.0F, 0.0F, -0.22F * s);
                case SPIN -> pose.mulPose(Axis.ZP.rotationDegrees(360.0F * p * side));
                case CHOP -> {
                    pose.translate(0.0F, -0.18F * arc, -0.12F * arc);
                    pose.mulPose(Axis.XP.rotationDegrees(-70.0F * arc));
                    pose.mulPose(Axis.ZP.rotationDegrees(15.0F * side * arc));
                }
                case PUSH -> pose.translate(-0.1F * side * arc, 0.02F * arc, -0.3F * arc);
                case SMOOTH -> {
                    pose.translate(0.0F, -0.08F * arc, -0.03F * arc);
                    pose.mulPose(Axis.XP.rotationDegrees(-18.0F * arc));
                }
                default -> {
                }
            }
        }
    }
}
