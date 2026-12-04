package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Friends;
import fr.allan.zenclient.util.Lang;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

/**
 * Rings when a player who isn't on your friend list comes near your base. Set the base with "Set base here". The client
 * only sees players in the chunks the server sends you, so it works while you are at or near the base (AFK, farming,
 * sleeping), not from the other side of the map.
 */
public class BaseAlarm extends Module {
    private final Setting.Text base = this.add(new Setting.Text("Base", "x y z and dimension of your base (set it with Set base here)", ""));
    private final Setting.Action set = this.add(new Setting.Action("Set base here", "Use where you stand as the base", this::setHere));
    private final Setting.Number radius = this.add(new Setting.Number("Radius", "Ring when a player comes this close to the base (blocks)", 64.0, 8.0, 256.0));
    private final Setting.Bool sound = this.add(new Setting.Bool("Sound", "Ring a bell, not just a message", true));
    private final Setting.Number again = this.add(new Setting.Number("Repeat after", "Minutes before the same player rings again", 2.0, 0.5, 30.0));
    private final Map<String, Long> last = new HashMap<>();
    private long ticks;

    public BaseAlarm() {
        super("Base Alarm", "Rings when a player who isn't your friend comes near your base. Set the base with Set base here.", Category.UTILITY);
    }

    private void setHere() {
        if (MC.player == null || MC.level == null) return;
        this.base.set(MC.player.getBlockX() + " " + MC.player.getBlockY() + " " + MC.player.getBlockZ() + " " + MC.level.dimension().identifier());
        fr.allan.zenclient.config.Config.save();
        MC.player.displayClientMessage(Component.literal("[Base Alarm] " + Lang.f("Base set to %s", this.base.get())), false);
    }

    @Override
    public void onTick() {
        if (MC.player == null || MC.level == null || ++this.ticks % 10L != 0L) return;
        String[] p = this.base.get().trim().split("\\s+");
        if (p.length < 4 || !p[3].equals(MC.level.dimension().identifier().toString())) return;
        Vec3 home;
        try {
            home = new Vec3(Double.parseDouble(p[0]) + 0.5, Double.parseDouble(p[1]), Double.parseDouble(p[2]) + 0.5);
        } catch (NumberFormatException e) {
            return;
        }
        double r = (Double)this.radius.get();
        long now = System.currentTimeMillis();
        long repeat = (long)((Double)this.again.get() * 60_000.0);
        for (AbstractClientPlayer other : MC.level.players()) {
            if (other == MC.player || Friends.is(other) || other.position().distanceToSqr(home) > r * r) continue;
            String name = other.getName().getString();
            Long was = this.last.get(name);
            if (was != null && now - was < repeat) continue;
            this.last.put(name, now);
            String text = Lang.f("%s is %d blocks from your base (%d %d %d)", name, (int)Math.sqrt(other.position().distanceToSqr(home)), other.getBlockX(), other.getBlockY(), other.getBlockZ());
            if (Modules.notifications != null && Modules.notifications.isActive()) Modules.notifications.push("Base Alarm", text, 0xFFFF4D4D);
            MC.player.displayClientMessage(Component.literal("§c[Base Alarm] " + text), false);
            if (this.sound.get()) MC.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BELL_BLOCK, 1.0F, 1.0F));
        }
    }
}
