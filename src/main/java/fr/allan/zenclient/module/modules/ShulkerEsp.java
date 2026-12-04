package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.FlipText;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.PriceBook;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Shulker boxes, placed and dropped. A dropped box carries its contents (the server sends them with the item), so its
 * label says how full it is and what it is worth at AH prices, without picking it up. A placed box's contents are only
 * sent when someone opens it.
 */
public class ShulkerEsp extends EspModule {
    private static final int PLACED = 0xFFC060FF;
    private static final int DROPPED = 0xFFFF6EC7;
    private final Setting.Bool placed = this.add(new Setting.Bool("Placed boxes", "Shulker boxes placed in the world", true));
    private final Setting.Bool dropped = this.add(new Setting.Bool("Dropped boxes", "Shulker boxes lying on the ground, with what is inside and its worth", true));
    private final Setting.Bool labels = this.add(new Setting.Bool("Labels", "Name each box (dropped ones with their contents and worth)", true));
    private final List<EspModule.Target> targets = new ArrayList<>();
    private final List<Object[]> tags = new ArrayList<>();
    private long ticks;

    public ShulkerEsp() {
        super("Shulker ESP", "Shulker boxes placed and dropped; dropped ones show how full they are and what they are worth.");
    }

    static boolean isShulker(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().endsWith("shulker_box");
    }

    /** "Full, 27 stacks · $1.2M" for a dropped box. */
    static String describe(ItemStack box) {
        ItemContainerContents contents = box.get(DataComponents.CONTAINER);
        long stacks = contents == null ? 0 : contents.nonEmptyStream().count();
        int[] unknown = {0};
        double value = PriceBook.value(box, unknown);
        String fill = stacks == 0 ? Lang.t("empty") : Lang.f("%d stacks", stacks);
        return box.getHoverName().getString() + " · " + fill + (value > 0 ? " · " + FlipText.format(value) + (unknown[0] > 0 ? "+" : "") : "");
    }

    @Override
    public void onTick() {
        if (MC.level == null || MC.player == null || ++this.ticks % 10L != 0L) return;
        this.targets.clear();
        this.tags.clear();
        if (this.placed.get()) {
            ChunkPos center = MC.player.chunkPosition();
            int r = MC.options.getEffectiveRenderDistance() + 1;
            for (int cx = center.x - r; cx <= center.x + r; cx++)
                for (int cz = center.z - r; cz <= center.z + r; cz++) {
                    LevelChunk chunk = MC.level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
                    if (chunk == null) continue;
                    for (Map.Entry<BlockPos, BlockEntity> e : chunk.getBlockEntities().entrySet()) {
                        if (e.getValue() instanceof ShulkerBoxBlockEntity) {
                            AABB box = new AABB(e.getKey());
                            this.targets.add(new EspModule.Target(box, PLACED, e.getKey().immutable(), null));
                            this.tags.add(new Object[]{box.getCenter().add(0, 0.8, 0), e.getValue().getBlockState().getBlock().getName().getString(), PLACED});
                        }
                    }
                }
        }
        if (this.dropped.get()) {
            AABB around = MC.player.getBoundingBox().inflate(MC.options.getEffectiveRenderDistance() * 16.0);
            for (ItemEntity item : MC.level.getEntitiesOfClass(ItemEntity.class, around, i -> isShulker(i.getItem()))) {
                this.targets.add(new EspModule.Target(item.getBoundingBox().inflate(0.15), DROPPED, item.getUUID(), null));
                this.tags.add(new Object[]{item.position().add(0, 0.7, 0), describe(item.getItem()), DROPPED});
            }
        }
        this.setCount(this.targets.size());
    }

    @Override
    public void onDisable() {
        this.targets.clear();
        this.tags.clear();
    }

    @Override
    public void collect(Vec3 cameraPos, float tickDelta, List<EspModule.Target> out) {
        out.addAll(this.targets);
    }

    public void renderLabels(GuiGraphics g, DeltaTracker tracker) {
        if (!this.isActive() || !this.labels.get() || MC.options.hideGui || MC.screen != null || MC.player == null) return;
        Vec3 me = MC.player.position();
        int n = 0;
        for (Object[] t : this.tags) {
            if (n++ >= 24) break;
            Vec3 at = (Vec3)t[0];
            LeakFinder.drawTag(g, at, t[1] + " · " + Math.round(Math.sqrt(at.distanceToSqr(me))) + "m", (Integer)t[2]);
        }
    }
}
