package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.HudPanel;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * Session panel: time played this session and on this server, kills and deaths (a player you hit in the last 5 seconds
 * who dies counts as your kill), and combos (hits in a row without being hurt, ended after 3 seconds without a hit).
 */
public class SessionHud extends Module {
    private final Setting.Bool timer = this.add(new Setting.Bool("Play time", "Time played this session and on this server", true));
    private final Setting.Bool kills = this.add(new Setting.Bool("Kills and deaths", "Players you killed and your deaths this session", true));
    private final Setting.Bool combo = this.add(new Setting.Bool("Combo", "Hits in a row without being hurt, and your best", true));
    private final long started = System.currentTimeMillis();
    private long serverSince;
    private ClientLevel level;
    private final Map<UUID, Long> hitPlayers = new HashMap<>();
    private int kills0;
    private int deaths;
    private boolean dead;
    private int comboNow;
    private int comboBest;
    private long lastHit;
    private float lastHealth = -1.0F;

    public SessionHud() {
        super("Session HUD", "Time played this session and on this server, your kills and deaths, and your combo of hits in a row.", Category.HUD);
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (world.isClientSide() && player == MC.player && entity instanceof LivingEntity) {
                long now = System.currentTimeMillis();
                this.comboNow = now - this.lastHit > 3000L ? 1 : this.comboNow + 1;
                this.comboBest = Math.max(this.comboBest, this.comboNow);
                this.lastHit = now;
                if (entity instanceof Player p) {
                    this.hitPlayers.put(p.getUUID(), now);
                }
            }
            return InteractionResult.PASS;
        });
    }

    @Override
    public void onTick() {
        if (MC.player == null || MC.level == null) {
            // out of the world: the next one joined starts the server timer again
            this.level = null;
            return;
        }
        long now = System.currentTimeMillis();
        if (MC.level != this.level) {
            if (this.level == null || MC.getCurrentServer() == null) {
                this.serverSince = now;
            }
            this.level = MC.level;
            this.hitPlayers.clear();
        }
        // a player hit lately who is now dying: a kill (once)
        this.hitPlayers.entrySet().removeIf(e -> {
            if (now - e.getValue() > 5000L) {
                return true;
            }
            Player p = MC.level.getPlayerByUUID(e.getKey());
            if (p != null && p.isDeadOrDying()) {
                this.kills0++;
                return true;
            }
            return false;
        });
        boolean deadNow = MC.player.isDeadOrDying();
        if (deadNow && !this.dead) {
            this.deaths++;
            this.comboNow = 0;
        }
        this.dead = deadNow;
        float hp = MC.player.getHealth();
        if (this.lastHealth >= 0.0F && hp < this.lastHealth - 0.01F) {
            this.comboNow = 0;
        }
        this.lastHealth = hp;
        if (now - this.lastHit > 3000L) {
            this.comboNow = 0;
        }
    }

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        if (!this.isActive() || MC.player == null || MC.options.hideGui) {
            return;
        }
        long now = System.currentTimeMillis();
        List<String[]> rows = new ArrayList<>();
        if (this.timer.get()) {
            rows.add(new String[]{Lang.t("Session"), HudPanel.time(now - this.started)});
            if (MC.getCurrentServer() != null && this.serverSince > 0L) {
                rows.add(new String[]{Lang.t("On this server"), HudPanel.time(now - this.serverSince)});
            }
        }
        if (this.kills.get()) {
            String kd = this.deaths == 0 ? String.valueOf(this.kills0) : String.format("%.2f", (double)this.kills0 / this.deaths);
            rows.add(new String[]{Lang.t("Kills / deaths"), this.kills0 + " / " + this.deaths + "  (" + kd + ")"});
        }
        if (this.combo.get()) {
            rows.add(new String[]{Lang.t("Combo"), this.comboNow + "  (" + Lang.t("best") + " " + this.comboBest + ")"});
        }
        if (!rows.isEmpty()) {
            HudPanel.draw(g, "Session HUD", 6, 240, Lang.t("Session"), rows, 0xFF5CE07A);
        }
    }
}
