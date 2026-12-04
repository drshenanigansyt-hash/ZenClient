package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.Draw;
import fr.allan.zenclient.gui.HudLayout;
import fr.allan.zenclient.gui.HudText;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Small card for the entity you are fighting: last one you hit (5 s), else the enemy under the crosshair. */
public class TargetHud extends Module {
    private static final EquipmentSlot[] GEAR = new EquipmentSlot[]{
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND
    };
    private static final long HOLD_MS = 5000L;
    private final Setting.Bool armor = this.add(new Setting.Bool("Target armour", "Show the target's armour and held item", true));
    private final Setting.Bool pops = this.add(new Setting.Bool("Totem pops", "Count the totems the target has popped", true));
    private final Setting.Bool glint = this.add(
        new Setting.Bool("Target gear glint", "Show the enchantment shimmer on the icons. Shimmering icons are redrawn every frame, which costs FPS", false)
    );

    private Entity attacked;
    private long attackedAt;
    private LivingEntity target;
    private final ItemStack[] source = new ItemStack[GEAR.length];
    private final ItemStack[] icons = new ItemStack[GEAR.length];
    private String nameText = "";
    private int popsNow;
    private final Map<Integer, Integer> popMap = new HashMap<>();
    private Object levelSeen;
    private int shownId = -1;
    private float shownHealth;
    private long lastFrameNs;

    public TargetHud() {
        super("Target HUD", "A small card with the health, armour and distance of who you are fighting.", Category.HUD);
        for (int i = 0; i < GEAR.length; i++) {
            this.source[i] = ItemStack.EMPTY;
            this.icons[i] = ItemStack.EMPTY;
        }
    }

    /** Called by the lead from the existing attack hook. */
    public void onAttack(Entity e) {
        if (e instanceof LivingEntity) {
            this.attacked = e;
            this.attackedAt = System.currentTimeMillis();
        }
    }

    /** Called by the lead from the existing entity-event-35 (totem) hook. */
    public void onTotemPop(Entity e) {
        if (e != null) {
            if (this.popMap.size() > 256) {
                this.popMap.clear();
            }
            this.popMap.merge(e.getId(), 1, Integer::sum);
        }
    }

    @Override
    public void onTick() {
        if (MC.level == null || MC.player == null) {
            this.target = null;
            return;
        }
        if (this.levelSeen != MC.level) {
            this.levelSeen = MC.level;
            this.popMap.clear();
            this.attacked = null;
        }

        LivingEntity pick = null;
        if (this.attacked instanceof LivingEntity le && System.currentTimeMillis() - this.attackedAt < HOLD_MS && le.isAlive() && !le.isRemoved() && le != MC.player) {
            pick = le;
        } else {
            Player aim = CombatUtil.aimed();
            if (aim != null && aim != MC.player) {
                pick = aim;
            }
        }

        if (pick != this.target) {
            this.target = pick;
            if (pick != null) {
                this.nameText = pick.getName().getString();
            }
        }

        if (pick == null) {
            return;
        }

        this.popsNow = this.popMap.getOrDefault(pick.getId(), 0);
        boolean keepGlint = this.glint.get();
        for (int i = 0; i < GEAR.length; i++) {
            ItemStack now = pick.getItemBySlot(GEAR[i]);
            if (!ItemStack.matches(now, this.source[i])) {
                this.source[i] = now.copy();
                ItemStack icon = now.copy();
                if (!keepGlint && icon.hasFoil()) {
                    icon.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false);
                }
                this.icons[i] = icon;
            }
        }
    }

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        LivingEntity e = this.target;
        if (!this.isActive() || MC.options.hideGui || MC.player == null || e == null || e.isRemoved() || !e.isAlive() && e.deathTime > 20) {
            this.shownId = -1;
            return;
        }

        long nowNs = System.nanoTime();
        float dt = this.lastFrameNs == 0L ? 0.016F : Math.min(0.25F, (nowNs - this.lastFrameNs) / 1.0E9F);
        this.lastFrameNs = nowNs;
        float hp = Math.max(0.0F, e.getHealth());
        float max = Math.max(1.0F, e.getMaxHealth());
        if (this.shownId != e.getId()) {
            this.shownId = e.getId();
            this.shownHealth = hp;
        } else {
            this.shownHealth += (hp - this.shownHealth) * Math.min(1.0F, dt * 8.0F);
        }

        Font font = MC.font;
        Theme t = ThemeManager.current();
        boolean gear = this.armor.get();
        int w = gear ? 128 : 104;
        int h = 40 + (gear ? 20 : 0);
        int x = g.guiWidth() / 2 + 24;
        int y = g.guiHeight() / 2 + 28;
        HudLayout.push(g, "Target HUD", x, y, w, h);
        Draw.bordered(g, x, y, x + w, y + h, -1442840576, t.border);

        int faceX = x + 4;
        int faceY = y + 4;
        boolean face = false;
        if (e instanceof Player p && MC.getConnection() != null) {
            PlayerInfo info = MC.getConnection().getPlayerInfo(p.getUUID());
            if (info != null) {
                PlayerFaceRenderer.draw(g, info.getSkin(), faceX, faceY, 20);
                face = true;
            }
        }
        if (!face) {
            g.fill(faceX, faceY, faceX + 20, faceY + 20, 0xFF303030);
            g.drawCenteredString(font, "?", faceX + 10, faceY + 6, -1);
        }

        g.drawString(font, HudText.of(this.nameText), x + 28, y + 4, -1);
        g.drawString(font, HudText.of(Lang.f("%.1f m", MC.player.distanceTo(e))), x + 28, y + 14, 0xFFB0B0B0);

        int barX = x + 4;
        int barY = y + 27;
        int barW = w - 8;
        float frac = Math.min(1.0F, this.shownHealth / max);
        int color = frac > 0.6F ? 0xFF55DD55 : (frac > 0.3F ? 0xFFEEBB33 : 0xFFEE4444);
        g.fill(barX, barY, barX + barW, barY + 6, 0xFF202020);
        g.fill(barX, barY, barX + Math.round(barW * frac), barY + 6, color);
        float absorb = e.getAbsorptionAmount();
        if (absorb > 0.0F) {
            int aw = Math.round(barW * Math.min(1.0F, absorb / max));
            g.fill(barX, barY + 4, barX + aw, barY + 6, 0xFFFFD84A);
        }
        String hpText = String.format("%.1f", hp) + (absorb > 0.0F ? "+" + String.format("%.1f", absorb) : "");
        g.drawString(font, HudText.of(hpText), x + w - 4 - font.width(HudText.of(hpText)), y + 4, color);

        if (this.pops.get() && this.popsNow > 0) {
            String pt = Lang.f("Pops: %d", this.popsNow);
            g.drawString(font, HudText.of(pt), x + w - 4 - font.width(HudText.of(pt)), y + 14, 0xFFFFD84A);
        }

        if (gear) {
            int ix = x + 4;
            for (int i = 0; i < GEAR.length; i++) {
                if (!this.icons[i].isEmpty()) {
                    g.renderItem(this.icons[i], ix, y + 36);
                    g.renderItemDecorations(font, this.source[i], ix, y + 36);
                }
                ix += 18;
            }
        }
        HudLayout.pop(g);
    }
}
