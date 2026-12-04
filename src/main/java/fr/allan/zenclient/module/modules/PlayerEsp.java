package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.Draw;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.render.EspRenderer;
import fr.allan.zenclient.setting.Setting;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

public class PlayerEsp extends EspModule {
    private static final EquipmentSlot[] GEAR = new EquipmentSlot[]{
        EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final int ICON = 12;
    private static final float BASE_SCALE = 0.8F;
    private static final int NEAR_COLOR = -10682502;
    private static final int MID_COLOR = -11684;
    private static final int FAR_COLOR = -41892;
    private static final int ARMOR_COLOR = -8402689;
    private final Setting.Bool sneakColorOn = this.add(new Setting.Bool("Sneak colour", "Use another colour for sneaking players", true));
    private final Setting.Bool names = this.add(new Setting.Bool("Show names", "Show the player name and distance above each player", true));
    private final Setting.Bool health = this.add(new Setting.Bool("Show health", "Show a health bar with the exact value", true));
    private final Setting.Bool armor = this.add(new Setting.Bool("Show armour", "Show the armour level (0 to 20)", true));
    private final Setting.Bool gear = this.add(new Setting.Bool("Show gear", "Show held items and armour above each player", true));
    private final Setting.Number gearRange = this.add(
        new Setting.Number("Gear range", "Show gear icons only for players closer than this (blocks)", 64.0, 8.0, 1024.0).curved(2.0)
    );
    private final Setting.Bool glint = this.add(
        new Setting.Bool("Gear glint", "Show the enchantment shimmer on gear icons. Shimmering icons are redrawn every frame, which costs FPS", false)
    );
    private final Setting.Bool distanceColors = this.add(new Setting.Bool("Distance colours", "Green when close, yellow, then red when far", true));
    private final Setting.Number nearDistance = this.add(
        new Setting.Number("Near distance", "Green up to this distance (blocks)", 20.0, 1.0, 1024.0).curved(2.0)
    );
    private final Setting.Number farDistance = this.add(new Setting.Number("Far distance", "Red from this distance (blocks)", 70.0, 2.0, 2048.0).curved(2.0));
    private final Setting.Bool colorBoxes = this.add(new Setting.Bool("Colour the boxes", "Also use the distance colour for the ESP boxes and tracers", true));
    private final Setting.Number labelScale = this.add(new Setting.Number("Label scale", "Size of the labels", 1.0, 0.1, 5.0));
    private final Setting.Number range = this.add(new Setting.Number("Range", "Maximum distance in blocks", 128.0, 8.0, 4096.0).curved(2.0));
    private final Setting.Color color = this.add(new Setting.Color("Colour", "Box colour when distance colours are off", -10696449));
    private final Setting.Color sneakColor = this.add(new Setting.Color("Sneak colour value", "", -41860));

    public PlayerEsp() {
        super("Player ESP", "Highlights players and shows their name, health, armour and gear.");
        this.defaultKey(74);
    }

    private int distanceColor(double distance) {
        double near = (Double)this.nearDistance.get();
        double far = Math.max(near + 1.0, (Double)this.farDistance.get());
        float t = (float)Math.max(0.0, Math.min(1.0, (distance - near) / (far - near)));
        return t < 0.5F ? Draw.lerp(-10682502, -11684, t * 2.0F) : Draw.lerp(-11684, -41892, (t - 0.5F) * 2.0F);
    }

    @Override
    public void collect(Vec3 cameraPos, float tickDelta, List<EspModule.Target> out) {
        if (MC.level != null && MC.player != null) {
            double maxSq = (Double)this.range.get() * (Double)this.range.get();

            for (AbstractClientPlayer p : MC.level.players()) {
                if (p != MC.player && !p.isSpectator() && !(p.distanceToSqr(cameraPos) > maxSq)) {
                    double dx = p.xOld + (p.getX() - p.xOld) * tickDelta - p.getX();
                    double dy = p.yOld + (p.getY() - p.yOld) * tickDelta - p.getY();
                    double dz = p.zOld + (p.getZ() - p.zOld) * tickDelta - p.getZ();
                    int c;
                    if ((Boolean)this.distanceColors.get() && (Boolean)this.colorBoxes.get()) {
                        c = this.distanceColor(Math.sqrt(p.distanceToSqr(cameraPos)));
                    } else {
                        c = this.sneakColorOn.get() && p.isCrouching() ? (Integer)this.sneakColor.get() : (Integer)this.color.get();
                    }
                    if (fr.allan.zenclient.util.Friends.is(p)) {
                        c = fr.allan.zenclient.util.Friends.COLOR;
                    }

                    out.add(new EspModule.Target(p.getBoundingBox().move(dx, dy, dz), c, p.getUUID(), p.getName().getString()));
                }
            }
        }
    }

    public void renderLabels(GuiGraphics g, DeltaTracker tracker) {
        boolean anything = (Boolean)this.names.get() || (Boolean)this.health.get() || (Boolean)this.armor.get() || (Boolean)this.gear.get();
        if (this.isActive() && anything && MC.level != null && MC.player != null && !MC.options.hideGui && MC.screen == null) {
            float tickDelta = tracker.getGameTimeDeltaPartialTick(false);
            Vec3 cam = EspRenderer.lastCameraPos;
            double maxSq = (Double)this.range.get() * (Double)this.range.get();
            Font font = MC.font;
            Theme t = ThemeManager.current();
            float scale = ((Double)this.labelScale.get()).floatValue() * 0.8F;
            List<AbstractClientPlayer> players = new ArrayList<>(MC.level.players());
            players.sort(Comparator.<AbstractClientPlayer>comparingDouble(px -> px.distanceToSqr(cam)).reversed());

            for (AbstractClientPlayer p : players) {
                if (p != MC.player && !p.isSpectator() && !(p.distanceToSqr(cam) > maxSq)) {
                    double x = p.xOld + (p.getX() - p.xOld) * tickDelta;
                    double y = p.yOld + (p.getY() - p.yOld) * tickDelta;
                    double z = p.zOld + (p.getZ() - p.zOld) * tickDelta;
                    float[] screen = EspRenderer.project(new Vec3(x, y + p.getBbHeight() + 0.35, z), g.guiWidth(), g.guiHeight());
                    if (screen != null) {
                        double distance = Math.sqrt(p.distanceToSqr(cam));
                        int tone = this.distanceColors.get() ? this.distanceColor(distance) : -1;
                        boolean withGear = (Boolean)this.gear.get() && distance <= (Double)this.gearRange.get();
                        ItemStack[] stacks = new ItemStack[GEAR.length];
                        int shown = 0;

                        for (int i = 0; i < GEAR.length; i++) {
                            stacks[i] = withGear ? p.getItemBySlot(GEAR[i]) : ItemStack.EMPTY;
                            if (!stacks[i].isEmpty()) {
                                shown++;
                            }
                        }

                        String var10000 = p.getName().getString();
                        String title = var10000 + "  " + Math.round(distance) + "m";
                        float hp = p.getHealth();
                        float maxHp = Math.max(1.0F, p.getMaxHealth());
                        float absorption = p.getAbsorptionAmount();
                        int armorValue = p.getArmorValue();
                        var10000 = formatHealth(hp);
                        String hpText = var10000 + (absorption > 0.0F ? " +" + formatHealth(absorption) : "");
                        boolean showCoords = Modules.playerTracker != null && Modules.playerTracker.coordsOnLabels();
                        String coordText = showCoords
                            ? (long)Math.floor(x)
                                + " "
                                + (long)Math.floor(y)
                                + " "
                                + (long)Math.floor(z)
                                + "  "
                                + PlayerTracker.compass(x - MC.player.getX(), z - MC.player.getZ())
                            : "";
                        int width = 62;
                        if ((Boolean)this.names.get()) {
                            width = Math.max(width, font.width(title) + 12);
                        }

                        if (showCoords) {
                            width = Math.max(width, font.width(coordText) + 12);
                        }

                        if ((Boolean)this.health.get()) {
                            width = Math.max(width, 52 + font.width(hpText) + 12);
                        }

                        if (withGear && shown > 0) {
                            width = Math.max(width, shown * 12 + 6);
                        }

                        int height = 4;
                        height += this.names.get() ? 10 : 0;
                        height += showCoords ? 9 : 0;
                        height += this.health.get() ? 9 : 0;
                        height += this.armor.get() ? 9 : 0;
                        height += withGear && shown > 0 ? 14 : 0;
                        if (height > 4) {
                            g.pose().pushMatrix();
                            g.pose().translate(screen[0], screen[1]);
                            g.pose().scale(scale, scale);
                            int left = -width / 2;
                            int top = -height;
                            Draw.bordered(g, left, top, left + width, top + height, -1342177280, Draw.fade(tone, 0.7F));
                            g.fill(left + 3, top, left + width - 3, top + 1, tone);
                            int rowY = top + 3;
                            if ((Boolean)this.names.get()) {
                                g.drawString(font, title, -font.width(title) / 2, rowY + 2, tone);
                                rowY += 10;
                            }

                            if (showCoords) {
                                g.drawString(font, coordText, -font.width(coordText) / 2, rowY + 1, -4668200);
                                rowY += 9;
                            }

                            if ((Boolean)this.health.get()) {
                                drawHealth(g, left + 6, rowY, width - 12 - font.width(hpText) - 4, hp, absorption, maxHp, t);
                                g.drawString(font, hpText, left + width - 6 - font.width(hpText), rowY, healthColor(hp / maxHp));
                                rowY += 9;
                            }

                            if ((Boolean)this.armor.get()) {
                                drawArmor(g, font, left + 6, rowY, armorValue);
                                rowY += 9;
                            }

                            if (withGear && shown > 0) {
                                int ix = -(shown * 12) / 2;

                                for (ItemStack stack : stacks) {
                                    if (!stack.isEmpty()) {
                                        ItemStack icon = stack;
                                        if (!(Boolean)this.glint.get() && stack.hasFoil()) {
                                            icon = stack.copy();
                                            icon.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false);
                                        }

                                        g.pose().pushMatrix();
                                        g.pose().translate(ix, rowY);
                                        g.pose().scale(0.75F, 0.75F);
                                        g.renderItem(icon, 0, 0);
                                        g.renderItemDecorations(font, stack, 0, 0);
                                        g.pose().popMatrix();
                                        ix += 12;
                                    }
                                }
                            }

                            g.pose().popMatrix();
                        }
                    }
                }
            }
        }
    }

    private static String formatHealth(float value) {
        return value == Math.floor(value) ? String.valueOf((int)value) : String.format("%.1f", value);
    }

    private static int healthColor(float ratio) {
        float r = Math.max(0.0F, Math.min(1.0F, ratio));
        return r < 0.5F ? Draw.lerp(-41892, -11684, r * 2.0F) : Draw.lerp(-11684, -10682502, (r - 0.5F) * 2.0F);
    }

    private static void drawHealth(GuiGraphics g, int x, int y, int width, float hp, float absorption, float maxHp, Theme t) {
        int w = Math.max(10, width);
        g.fill(x, y + 2, x + w, y + 7, -15066590);
        int fill = Math.round(w * Math.max(0.0F, Math.min(1.0F, hp / maxHp)));
        g.fill(x, y + 2, x + fill, y + 7, healthColor(hp / maxHp));
        g.fill(x, y + 2, x + fill, y + 3, Draw.fade(-1, 0.35F));
        if (absorption > 0.0F) {
            int extra = Math.round(w * Math.min(1.0F, absorption / maxHp));
            g.fill(x, y + 7, x + Math.min(w, extra), y + 8, -10496);
        }

        for (float mark = 5.0F; mark < maxHp; mark += 5.0F) {
            int mx = x + Math.round(w * mark / maxHp);
            g.fill(mx, y + 2, mx + 1, y + 7, Draw.fade(-16777216, 0.6F));
        }
    }

    private static void drawArmor(GuiGraphics g, Font font, int x, int y, int armor) {
        int c = armor > 0 ? -8402689 : -11509652;
        g.fill(x, y + 1, x + 7, y + 5, c);
        g.fill(x + 1, y + 5, x + 6, y + 6, c);
        g.fill(x + 2, y + 6, x + 5, y + 7, c);
        g.fill(x + 3, y + 7, x + 4, y + 8, c);

        for (int i = 0; i < 10; i++) {
            int px = x + 11 + i * 4;
            boolean full = armor >= (i + 1) * 2;
            boolean half = !full && armor == i * 2 + 1;
            g.fill(px, y + 3, px + 3, y + 6, -15066590);
            if (full) {
                g.fill(px, y + 3, px + 3, y + 6, -8402689);
            } else if (half) {
                g.fill(px, y + 3, px + 1, y + 6, -8402689);
            }
        }

        g.drawString(font, String.valueOf(armor), x + 11 + 40 + 3, y, armor > 0 ? -8402689 : -11509652);
    }
}
