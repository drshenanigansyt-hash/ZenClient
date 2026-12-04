package fr.allan.zenclient.module.bedwars;

import fr.allan.zenclient.gui.HudPanel;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** The closest enemies with their armour tier and what they hold, so you know who to fight and who to run from. */
public class EnemyGear extends BwModule {
    private final Setting.Number range = this.add(new Setting.Number("Range", "Blocks", 32.0, 8.0, 96.0));
    private final Setting.Number max = this.add(new Setting.Number("Players", "How many enemies to list", 5.0, 1.0, 10.0));
    private List<String[]> rows = List.of();
    private long ticks;

    public EnemyGear() {
        super("Enemy Gear", "Lists the closest enemies with their armour tier and weapon.");
    }

    /** Bed Wars armour upgrades change the leggings and boots; the chestplate and helmet stay leather. */
    static String armour(Player p) {
        String path = BuiltInRegistries.ITEM.getKey(p.getItemBySlot(EquipmentSlot.LEGS).getItem()).getPath();
        if (path.startsWith("netherite")) {
            return "Netherite";
        }
        if (path.startsWith("diamond")) {
            return "Diamond";
        }
        if (path.startsWith("iron")) {
            return "Iron";
        }
        if (path.startsWith("chainmail")) {
            return "Chain";
        }
        return path.startsWith("leather") ? "Leather" : "None";
    }

    static String weapon(ItemStack s) {
        if (s.isEmpty()) {
            return Lang.t("hand");
        }
        String path = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
        if (path.endsWith("_sword") || path.endsWith("_axe")) {
            String mat = path.substring(0, path.indexOf('_'));
            return Character.toUpperCase(mat.charAt(0)) + mat.substring(1, Math.min(mat.length(), 4)) + ". " + Lang.t(path.endsWith("_sword") ? "sword" : "axe");
        }
        return s.getHoverName().getString();
    }

    @Override
    public void onTick() {
        if (MC.level == null || MC.player == null || ++this.ticks % 10L != 0L) {
            return;
        }
        List<Player> enemies = new ArrayList<>();
        for (Player p : MC.level.players()) {
            if (Bedwars.enemy(p) && p.distanceTo(MC.player) <= this.range.get()) {
                enemies.add(p);
            }
        }
        enemies.sort(Comparator.comparingDouble((Player p) -> p.distanceTo(MC.player)));
        List<String[]> out = new ArrayList<>();
        for (Player p : enemies.subList(0, Math.min(enemies.size(), this.max.get().intValue()))) {
            out.add(new String[]{p.getName().getString(), Lang.t(armour(p)) + " · " + weapon(p.getMainHandItem())});
        }
        if (out.isEmpty()) {
            out.add(new String[]{Lang.t("No enemy near"), ""});
        }
        this.rows = out;
    }

    @Override
    public void renderHud(GuiGraphics g) {
        if (Bedwars.showPanels()) {
            HudPanel.draw(g, "Enemy Gear", 6, 300, Lang.t("Enemies"), this.rows, 0xFFFF9F8A);
        }
    }
}
