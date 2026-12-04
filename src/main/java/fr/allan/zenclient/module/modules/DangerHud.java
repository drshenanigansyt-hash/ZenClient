package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.Draw;
import fr.allan.zenclient.gui.HudLayout;
import fr.allan.zenclient.gui.HudText;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.duel.CrystalMath;
import fr.allan.zenclient.module.duel.Fighter;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Shows the worst explosion (end crystal or charged respawn anchor) near you, and how much of your health it would take. */
public class DangerHud extends Module {
    private static final double CRYSTAL_RANGE = 12.0;
    private static final int ANCHOR_RANGE = 8;
    private static final int MAX_CRYSTALS = 10;

    private final Setting.Bool crystals = this.add(new Setting.Bool("Danger crystals", "Count end crystals within 12 blocks", true));
    private final Setting.Bool anchors = this.add(new Setting.Bool("Danger anchors", "Count charged respawn anchors within 8 blocks (not in the Nether, where they do not explode)", true));
    private final Setting.Bool warn = this.add(new Setting.Bool("Warn sound", "Play a sound once when the danger turns red", true));
    private final Setting.Bool alwaysShow = this.add(new Setting.Bool("Danger always show", "Keep the box visible even with nothing nearby", false));

    private float worst;
    private boolean anchorWorst;
    private double worstDist;
    private float ehp;
    private int totems;
    private int level; // 0 none, 1 safe (green), 2 yellow, 3 red
    private int hasThreat;
    private String line1 = "";
    private String line2 = "";
    private Object levelSeen;

    public DangerHud() {
        super("Danger HUD", "Shows how much damage the nearest crystal or charged anchor would do to you right now.", Category.HUD);
    }

    @Override
    public String info() {
        return this.hasThreat == 0 ? "" : String.format("%.0f", this.worst);
    }

    @Override
    public void onDisable() {
        this.reset();
    }

    private void reset() {
        this.worst = 0.0F;
        this.hasThreat = 0;
        this.level = 0;
    }

    private static int countTotems(Player p) {
        int n = p.getOffhandItem().is(Items.TOTEM_OF_UNDYING) ? p.getOffhandItem().getCount() : 0;
        int size = Math.min(36, p.getInventory().getContainerSize());
        for (int i = 0; i < size; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.is(Items.TOTEM_OF_UNDYING)) {
                n += s.getCount();
            }
        }
        return n;
    }

    @Override
    public void onTick() {
        Player me = MC.player;
        if (me == null || MC.level == null) {
            this.reset();
            return;
        }
        if (this.levelSeen != MC.level) {
            this.levelSeen = MC.level;
            this.reset();
        }
        if (me.isDeadOrDying() || me.isSpectator()) {
            this.reset();
            return;
        }

        Fighter self = CrystalAura.fighter(me);
        int difficulty = MC.level.getDifficulty().getId();
        float best = 0.0F;
        boolean bestAnchor = false;
        double bestDist = 0.0;
        boolean any = false;

        if (this.crystals.get()) {
            AABB box = me.getBoundingBox().inflate(CRYSTAL_RANGE);
            int seen = 0;
            for (EndCrystal c : MC.level.getEntitiesOfClass(EndCrystal.class, box)) {
                if (c.isRemoved() || seen++ >= MAX_CRYSTALS) {
                    continue;
                }
                double d = Math.sqrt(me.distanceToSqr(c));
                if (d > CRYSTAL_RANGE) {
                    continue;
                }
                any = true;
                float dmg = CrystalAura.damage(me, self, c.position(), true);
                if (dmg > best || best == 0.0F && bestDist == 0.0) {
                    best = Math.max(best, dmg);
                    bestAnchor = false;
                    bestDist = d;
                }
            }
        }

        if (this.anchors.get() && MC.level.dimension() != Level.NETHER) {
            BlockPos base = me.blockPosition();
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int dx = -ANCHOR_RANGE; dx <= ANCHOR_RANGE; dx++) {
                for (int dy = -ANCHOR_RANGE; dy <= ANCHOR_RANGE; dy++) {
                    for (int dz = -ANCHOR_RANGE; dz <= ANCHOR_RANGE; dz++) {
                        pos.set(base.getX() + dx, base.getY() + dy, base.getZ() + dz);
                        BlockState st = MC.level.getBlockState(pos);
                        if (!st.is(net.minecraft.world.level.block.Blocks.RESPAWN_ANCHOR) || st.getValue(RespawnAnchorBlock.CHARGE) <= 0) {
                            continue;
                        }
                        Vec3 centre = Vec3.atCenterOf(pos);
                        double d = Math.sqrt(me.distanceToSqr(centre));
                        if (d > ANCHOR_RANGE) {
                            continue;
                        }
                        any = true;
                        float dmg = anchorDamage(me, self, centre, difficulty);
                        if (dmg > best || best == 0.0F && bestDist == 0.0) {
                            best = Math.max(best, dmg);
                            bestAnchor = true;
                            bestDist = d;
                        }
                    }
                }
            }
        }

        if (!any) {
            this.reset();
            return;
        }

        this.hasThreat = 1;
        this.worst = best;
        this.anchorWorst = bestAnchor;
        this.worstDist = bestDist;
        this.ehp = me.getHealth() + me.getAbsorptionAmount();
        this.totems = countTotems(me);
        int old = this.level;
        if (best >= this.ehp) {
            this.level = 3;
        } else if (best > this.ehp * 0.5F) {
            this.level = 2;
        } else {
            this.level = 1;
        }
        if (this.level == 3 && old != 3 && this.warn.get()) {
            MC.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ANVIL_LAND, 1.4F, 0.8F));
        }

        String what = this.anchorWorst ? Lang.t("Anchor") : Lang.t("Crystal");
        this.line1 = Lang.f("%s %.1f m: %.1f dmg", what, this.worstDist, this.worst);
        String verdict = this.level == 3 ? (this.totems > 0 ? Lang.t("Would pop a totem") : Lang.t("LETHAL")) : (this.level == 2 ? Lang.t("Dangerous") : Lang.t("Safe"));
        this.line2 = Lang.f("HP %.1f | Totems %d | %s", this.ehp, this.totems, verdict);
    }

    /** Explosion power 5 (radius 10), same damage chain as the crystal estimate. */
    private static float anchorDamage(Player me, Fighter f, Vec3 centre, int difficulty) {
        double dist = CrystalMath.dist(f.x, f.y, f.z, centre.x, centre.y, centre.z) / 10.0;
        if (dist > 1.0) {
            return 0.0F;
        }
        float seen = ServerExplosion.getSeenPercent(centre, me);
        double e = (1.0 - dist) * seen;
        float raw = (float)((e * e + e) / 2.0 * 7.0 * 10.0 + 1.0);
        if (f.player) {
            raw = CrystalMath.scaleDifficulty(raw, difficulty);
        }
        float d = CrystalMath.afterArmor(raw, f.armor, f.toughness);
        d = CrystalMath.afterResistance(d, f.resistance);
        return CrystalMath.afterProtection(d, f.protection);
    }

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        if (!this.isActive() || MC.options.hideGui || MC.player == null) {
            return;
        }
        boolean editing = HudLayout.editing;
        if (this.hasThreat == 0 && !this.alwaysShow.get() && !editing) {
            return;
        }
        Font font = MC.font;
        Theme t = ThemeManager.current();
        String l1 = this.hasThreat == 0 ? Lang.t("Danger: none nearby") : this.line1;
        String l2 = this.hasThreat == 0 ? "" : this.line2;
        int w = Math.max(110, Math.max(font.width(HudText.of(l1)), font.width(HudText.of(l2))) + 12);
        int h = this.hasThreat == 0 ? 20 : 32;
        int x = g.guiWidth() / 2 - w / 2;
        int y = g.guiHeight() / 2 + 60;
        int color = switch (this.hasThreat == 0 ? 1 : this.level) {
            case 3 -> 0xFFEE4444;
            case 2 -> 0xFFEEBB33;
            default -> 0xFF55DD55;
        };
        HudLayout.push(g, "Danger HUD", x, y, w, h);
        Draw.bordered(g, x, y, x + w, y + h, -1442840576, color);
        g.drawString(font, HudText.of(l1), x + 6, y + 5, color);
        if (this.hasThreat != 0) {
            g.drawString(font, HudText.of(l2), x + 6, y + 18, 0xFFE0E0E0);
        }
        HudLayout.pop(g);
    }
}
