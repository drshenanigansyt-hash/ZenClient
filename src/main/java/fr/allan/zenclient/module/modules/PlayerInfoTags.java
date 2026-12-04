package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Friends;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * A tag above other players with what the vanilla name tag leaves out: health, ping, and the durability of their armour
 * (the most worn piece, in %). Friends are green.
 */
public class PlayerInfoTags extends Module {
    private final Setting.Number range = this.add(new Setting.Number("Range", "Players up to this far get a tag (blocks)", 48.0, 8.0, 128.0));
    private final Setting.Bool health = this.add(new Setting.Bool("Health", "", true));
    private final Setting.Bool ping = this.add(new Setting.Bool("Ping", "", true));
    private final Setting.Bool armor = this.add(new Setting.Bool("Armour", "The most worn piece of armour, in % left", true));
    private final Setting.Number max = this.add(new Setting.Number("Max tags", "Most tags at once, nearest first", 10.0, 1.0, 40.0));

    public PlayerInfoTags() {
        super("Player Info", "Tags above other players with their health, ping and how worn their armour is.", Category.RENDER);
    }

    private static int worstArmour(Player p) {
        int worst = -1;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack s = p.getItemBySlot(slot);
            if (!s.isEmpty() && s.isDamageableItem()) {
                int pct = (int)Math.round(100.0 * (s.getMaxDamage() - s.getDamageValue()) / s.getMaxDamage());
                worst = worst < 0 ? pct : Math.min(worst, pct);
            }
        }
        return worst;
    }

    public void renderLabels(GuiGraphics g, DeltaTracker tracker) {
        if (!this.isActive() || MC.level == null || MC.player == null || MC.options.hideGui) {
            return;
        }
        float delta = tracker.getGameTimeDeltaPartialTick(true);
        double r = this.range.get();
        List<Player> players = new ArrayList<>();
        for (Player p : MC.level.players()) {
            if (p != MC.player && !p.isInvisible() && p.distanceTo(MC.player) <= r) {
                players.add(p);
            }
        }
        players.sort(Comparator.comparingDouble(p -> p.distanceTo(MC.player)));
        int shown = 0;
        for (Player p : players) {
            if (shown++ >= this.max.get().intValue()) {
                break;
            }
            List<String> parts = new ArrayList<>();
            if (this.health.get()) {
                parts.add(String.format("%.1f❤", p.getHealth() + p.getAbsorptionAmount()));
            }
            if (this.ping.get()) {
                PlayerInfo info = MC.getConnection() == null ? null : MC.getConnection().getPlayerInfo(p.getUUID());
                if (info != null) {
                    parts.add(info.getLatency() + "ms");
                }
            }
            if (this.armor.get()) {
                int a = worstArmour(p);
                if (a >= 0) {
                    parts.add("⛨" + a + "%");
                }
            }
            if (parts.isEmpty()) {
                continue;
            }
            Vec3 at = p.getPosition(delta).add(0.0, p.getBbHeight() + 0.75, 0.0);
            float hp = p.getHealth() / Math.max(1.0F, p.getMaxHealth());
            int color = Friends.is(p.getName().getString()) ? 0xFF5CE07A : hp > 0.6F ? 0xFFFFFFFF : hp > 0.3F ? 0xFFFFD34D : 0xFFE04848;
            LeakFinder.drawTag(g, at, String.join("  ", parts), color);
        }
    }
}
