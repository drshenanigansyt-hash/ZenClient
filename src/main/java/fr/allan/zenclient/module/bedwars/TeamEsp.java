package fr.allan.zenclient.module.bedwars;

import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.world.entity.player.Player;

/** Players boxed in their team colour (scoreboard team, or the dye of their leather armour). */
public class TeamEsp extends BwEsp {
    private final Setting.Bool teammates = this.add(new Setting.Bool("Teammates", "Also box your own team", false));
    private final Setting.Bool labels = this.add(new Setting.Bool("Labels", "Name, health and distance", false));
    private final Setting.Number range = this.add(new Setting.Number("Range", "Blocks", 96.0, 16.0, 256.0));

    public TeamEsp() {
        super("Team ESP", "Every player boxed in their team colour, so you can tell teams apart at a glance.");
    }

    @Override
    public void onTick() {
        if (MC.level == null || MC.player == null) {
            return;
        }
        this.targets.clear();
        this.tags.clear();
        double r = this.range.get();
        for (Player p : MC.level.players()) {
            if (p == MC.player || p.isSpectator() || p.distanceTo(MC.player) > r) {
                continue;
            }
            boolean mate = Bedwars.teammate(p);
            if (mate && !(Boolean)this.teammates.get()) {
                continue;
            }
            int c = Bedwars.colorOf(p);
            this.targets.add(new EspModule.Target(p.getBoundingBox(), c, p.getUUID(), null));
            if ((Boolean)this.labels.get()) {
                this.tag(p.position().add(0.0, p.getBbHeight() + 0.5, 0.0), p.getName().getString() + " · " + Math.round(p.getHealth()) + "♥ · " + meters(p.position()), c);
            }
        }
        this.setCount(this.targets.size());
    }
}
