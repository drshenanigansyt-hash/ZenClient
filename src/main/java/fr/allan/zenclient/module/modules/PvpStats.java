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
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;

/**
 * Crystal PvP numbers for the session: crystals you placed and broke, totems you used, and totems popped by the players
 * around you (a player holding a totem who no longer does, still alive, after losing health), with a chat line per pop.
 */
public class PvpStats extends Module {
    private final Setting.Bool chat = this.add(new Setting.Bool("Pop messages", "Say in chat (only to you) when a player pops a totem", true));
    private final Setting.Bool hud = this.add(new Setting.Bool("Show panel", "The stats panel on the HUD", true));
    private int placed;
    private int broken;
    private int myPops;
    private int theirPops;
    private int myTotems = -1;
    private final Map<UUID, Boolean> held = new HashMap<>();
    private final Map<UUID, Float> health = new HashMap<>();
    private final Map<UUID, Integer> pops = new HashMap<>();

    public PvpStats() {
        super("PvP Stats", "Counts crystals you place and break and the totems you and the players around you pop, with a chat line for each pop.", Category.HUD);
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (this.isActive() && world.isClientSide() && player == MC.player && entity instanceof EndCrystal) {
                this.broken++;
            }
            return InteractionResult.PASS;
        });
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (this.isActive() && world.isClientSide() && player == MC.player && player.getItemInHand(hand).is(Items.END_CRYSTAL)) {
                this.placed++;
            }
            return InteractionResult.PASS;
        });
    }

    private static boolean holdsTotem(Player p) {
        return p.getMainHandItem().is(Items.TOTEM_OF_UNDYING) || p.getOffhandItem().is(Items.TOTEM_OF_UNDYING);
    }

    @Override
    public void onTick() {
        if (MC.player == null || MC.level == null) {
            return;
        }
        // your own totems: fewer than before while you are alive
        int mine = MC.player.getInventory().countItem(Items.TOTEM_OF_UNDYING);
        if (this.myTotems >= 0 && mine < this.myTotems && MC.player.isAlive() && MC.screen == null) {
            this.myPops += this.myTotems - mine;
        }
        this.myTotems = mine;
        for (Player p : MC.level.players()) {
            if (p == MC.player) {
                continue;
            }
            UUID id = p.getUUID();
            boolean now = holdsTotem(p);
            Boolean before = this.held.put(id, now);
            Float hpBefore = this.health.put(id, p.getHealth());
            // the totem left the hand while alive, and health is down to the 1 a totem leaves (not a plain item switch): a pop
            if (Boolean.TRUE.equals(before) && !now && p.isAlive() && hpBefore != null && p.getHealth() <= 2.0F) {
                this.theirPops++;
                int n = this.pops.merge(id, 1, Integer::sum);
                if (this.chat.get()) {
                    MC.player.displayClientMessage(Component.literal("[PvP Stats] " + Lang.f("%s popped a totem (%d)", p.getName().getString(), n)), false);
                }
            }
        }
    }

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        if (!this.isActive() || !this.hud.get() || MC.player == null || MC.options.hideGui) {
            return;
        }
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{Lang.t("Crystals placed"), String.valueOf(this.placed)});
        rows.add(new String[]{Lang.t("Crystals broken"), String.valueOf(this.broken)});
        rows.add(new String[]{Lang.t("Your totems used"), String.valueOf(this.myPops)});
        rows.add(new String[]{Lang.t("Enemy pops"), String.valueOf(this.theirPops)});
        HudPanel.draw(g, "PvP Stats", 6, 300, Lang.t("PvP"), rows, 0xFF5CE07A);
    }
}
