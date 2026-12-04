package fr.allan.zenclient.module.bedwars;

import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Dropped iron, gold, diamonds and emeralds on the ground, in their colours, with the stack size. */
public class ResourceEsp extends BwEsp {
    private final Setting.Bool iron = this.add(new Setting.Bool("Iron", "Show dropped iron", false));
    private final Setting.Bool gold = this.add(new Setting.Bool("Gold", "Show dropped gold", true));
    private final Setting.Number range = this.add(new Setting.Number("Range", "Blocks", 48.0, 8.0, 128.0));
    private long ticks;

    public ResourceEsp() {
        super("Resource ESP", "Dropped iron, gold, diamonds and emeralds, with how many are in each pile.");
    }

    private int color(ItemStack s) {
        if (s.is(Items.EMERALD)) {
            return GeneratorEsp.EMERALD;
        }
        if (s.is(Items.DIAMOND)) {
            return GeneratorEsp.DIAMOND;
        }
        if (s.is(Items.GOLD_INGOT) && (Boolean)this.gold.get()) {
            return 0xFFFFD34D;
        }
        if (s.is(Items.IRON_INGOT) && (Boolean)this.iron.get()) {
            return 0xFFE6E6E6;
        }
        return 0;
    }

    @Override
    public void onTick() {
        if (MC.level == null || MC.player == null || ++this.ticks % 5L != 0L) {
            return;
        }
        this.targets.clear();
        this.tags.clear();
        for (ItemEntity item : MC.level.getEntitiesOfClass(ItemEntity.class, MC.player.getBoundingBox().inflate(this.range.get()), i -> this.color(i.getItem()) != 0)) {
            int c = this.color(item.getItem());
            this.targets.add(new EspModule.Target(item.getBoundingBox().inflate(0.1), c, item.getUUID(), null));
            this.tag(item.position().add(0.0, 0.6, 0.0), "×" + item.getItem().getCount(), c);
        }
        this.setCount(this.targets.size());
    }
}
