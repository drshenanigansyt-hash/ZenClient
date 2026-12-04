package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.Draw;
import fr.allan.zenclient.gui.HudLayout;
import fr.allan.zenclient.gui.HudText;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** Remembers that you are in a fight with a player, shows a timer, and asks before you leave while it runs. Never blocks. */
public class CombatTag extends Module {
    private final Setting.Number tagTime = this.add(new Setting.Number("Tag time", "Seconds you count as in combat after hitting or being hit by a player", 15.0, 3.0, 60.0));
    private final Setting.Bool confirm = this.add(new Setting.Bool("Confirm disconnect", "Ask first when you press Disconnect or Save and Quit while tagged", true));
    private final Setting.Bool showTimer = this.add(new Setting.Bool("Tag timer", "Show a small timer while tagged", true));

    private long tagUntil;
    private int seenStamp = Integer.MIN_VALUE;
    private Object levelSeen;
    private String text = "";
    private long textSecond = -1L;

    public CombatTag() {
        super("Combat Tag", "A timer while you are in a fight with a player, and a confirmation before you disconnect during it.", Category.COMBAT);
        // Swap the pause menu's Disconnect / Save and Quit button for one that asks first while you are tagged.
        // (A Fabric screen event, not a mixin: mixin handlers in this project can't call Screen methods on "this".)
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof net.minecraft.client.gui.screens.PauseScreen pause) {
                fr.allan.zenclient.util.Safe.run(this, "pause menu", () -> this.wrapDisconnect(pause));
            }
        });
    }

    private static boolean isDisconnect(net.minecraft.client.gui.components.AbstractWidget w) {
        return w instanceof net.minecraft.client.gui.components.Button
            && w.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
            && (t.getKey().equals("menu.disconnect") || t.getKey().equals("menu.returnToMenu"));
    }

    private void wrapDisconnect(net.minecraft.client.gui.screens.PauseScreen pause) {
        java.util.List<net.minecraft.client.gui.components.AbstractWidget> buttons = net.fabricmc.fabric.api.client.screen.v1.Screens.getButtons(pause);
        for (int i = 0; i < buttons.size(); i++) {
            if (!isDisconnect(buttons.get(i))) {
                continue;
            }
            net.minecraft.client.gui.components.Button orig = (net.minecraft.client.gui.components.Button)buttons.get(i);
            net.minecraft.client.gui.components.Button repl = net.minecraft.client.gui.components.Button.builder(orig.getMessage(), b -> {
                net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
                if (this.isActive() && this.needsConfirm()) {
                    mc.setScreen(new net.minecraft.client.gui.screens.ConfirmScreen(
                        yes -> {
                            if (yes) {
                                orig.onPress(null);
                            } else {
                                mc.setScreen(pause);
                            }
                        },
                        net.minecraft.network.chat.Component.literal(Lang.t("You are in combat")),
                        net.minecraft.network.chat.Component.literal(Lang.f("You fought a player %d seconds ago. Leave anyway?", this.secondsLeft())),
                        net.minecraft.network.chat.Component.literal(Lang.t("Leave")),
                        net.minecraft.network.chat.CommonComponents.GUI_CANCEL
                    ));
                } else {
                    orig.onPress(null);
                }
            }).bounds(orig.getX(), orig.getY(), orig.getWidth(), orig.getHeight()).build();
            repl.active = orig.active;
            buttons.set(i, repl);
            return;
        }
    }

    /** Lead hook (optional): a player damaged you. The module also detects this itself every tick. */
    public void onHurtByPlayer() {
        this.tag();
    }

    /** Lead hook: you attacked an entity. Only players tag you. */
    public void onAttack(Entity e) {
        if (this.isActive() && e instanceof Player p && p != MC.player) {
            this.tag();
        }
    }

    private void tag() {
        this.tagUntil = System.currentTimeMillis() + Math.round(this.tagTime.get() * 1000.0);
    }

    public boolean tagged() {
        return this.isActive() && System.currentTimeMillis() < this.tagUntil;
    }

    /** Used by the pause-screen mixin: true when leaving should ask first. */
    public boolean needsConfirm() {
        return this.confirm.get() && this.tagged();
    }

    public long secondsLeft() {
        return Math.max(0L, (this.tagUntil - System.currentTimeMillis() + 999L) / 1000L);
    }

    @Override
    public String info() {
        return this.tagged() ? this.secondsLeft() + "s" : "";
    }

    @Override
    public void onDisable() {
        this.tagUntil = 0L;
    }

    @Override
    public void onTick() {
        if (MC.player == null || MC.level == null) {
            this.tagUntil = 0L;
            return;
        }
        if (this.levelSeen != MC.level) {
            this.levelSeen = MC.level;
            this.tagUntil = 0L;
            this.seenStamp = MC.player.getLastHurtByMobTimestamp();
        }
        if (MC.player.isDeadOrDying()) {
            this.tagUntil = 0L;
            return;
        }
        int stamp = MC.player.getLastHurtByMobTimestamp();
        if (stamp != this.seenStamp) {
            this.seenStamp = stamp;
            LivingEntity by = MC.player.getLastHurtByMob();
            if (by instanceof Player p && p != MC.player) {
                this.onHurtByPlayer();
            }
        }
    }

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        if (!this.tagged() && !HudLayout.editing || !this.isActive() || MC.options.hideGui || !this.showTimer.get()) {
            return;
        }
        long left = this.tagged() ? this.secondsLeft() : 15L;
        if (left != this.textSecond) {
            this.textSecond = left;
            this.text = Lang.f("In combat: %ds", left);
        }
        Font font = MC.font;
        int w = font.width(HudText.of(this.text)) + 12;
        int x = g.guiWidth() / 2 - w / 2;
        int y = 40;
        HudLayout.push(g, "Combat Tag", x, y, w, 16);
        Draw.bordered(g, x, y, x + w, y + 16, -1442840576, 0xFFEE4444);
        g.drawString(font, HudText.of(this.text), x + 6, y + 4, 0xFFFF8080);
        HudLayout.pop(g);
    }
}
