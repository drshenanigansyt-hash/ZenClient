package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.WorldDrawable;
import fr.allan.zenclient.render.EspRenderer;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A measuring wand (a stick by default): left click a block for corner A, right click for corner B. Shows the box with
 * its size, volume and the distance between the corners; Count blocks lists what is inside (loaded chunks only).
 * The clicks with the wand stay in your client: no block is broken or used.
 */
public class SelectionTool extends Module implements WorldDrawable {
    private static final int MAX_COUNT = 2_000_000;
    private final Setting.Color color = this.add(new Setting.Color("Colour", "", 0xFFFFD34D));
    private final Setting.Action count = this.add(new Setting.Action("Count blocks", "List the blocks inside the selection in chat", this::countBlocks));
    private final Setting.Action clear = this.add(new Setting.Action("Clear selection", "Forget both corners", () -> {
        this.a = null;
        this.b = null;
    }));
    private BlockPos a;
    private BlockPos b;

    public SelectionTool() {
        super(
            "Selection Tool",
            "Hold a stick: left click a block for corner A, right click for corner B. Shows the size, volume and distance, and can count the blocks inside.",
            Category.BUILD
        );
        AttackBlockCallback.EVENT.register((player, world, hand, pos, dir) -> {
            if (this.isActive() && world.isClientSide() && player == MC.player && player.getMainHandItem().is(Items.STICK)) {
                this.a = pos.immutable();
                this.report();
                return InteractionResult.FAIL;
            }
            return InteractionResult.PASS;
        });
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (this.isActive() && world.isClientSide() && player == MC.player && player.getItemInHand(hand).is(Items.STICK)) {
                this.b = hit.getBlockPos().immutable();
                this.report();
                return InteractionResult.FAIL;
            }
            return InteractionResult.PASS;
        });
    }

    private void say(String text) {
        if (MC.player != null) {
            MC.player.displayClientMessage(Component.literal("[Selection] " + text), false);
        }
    }

    private void report() {
        if (this.a == null || this.b == null) {
            this.say(Lang.f(this.a != null ? "Corner A set at %s" : "Corner B set at %s", (this.a != null ? this.a : this.b).toShortString()));
            return;
        }
        int dx = Math.abs(this.a.getX() - this.b.getX()) + 1;
        int dy = Math.abs(this.a.getY() - this.b.getY()) + 1;
        int dz = Math.abs(this.a.getZ() - this.b.getZ()) + 1;
        double dist = Math.sqrt(this.a.distSqr(this.b));
        MC.player.displayClientMessage(
            Component.literal("[Selection] " + Lang.f("%d x %d x %d = %d blocks, %.1f m corner to corner", dx, dy, dz, (long)dx * dy * dz, dist)), true
        );
    }

    private void countBlocks() {
        if (MC.level == null || this.a == null || this.b == null) {
            this.say(Lang.t("Set both corners first (left and right click with a stick)"));
            return;
        }
        BlockPos min = BlockPos.min(this.a, this.b);
        BlockPos max = BlockPos.max(this.a, this.b);
        long volume = (long)(max.getX() - min.getX() + 1) * (max.getY() - min.getY() + 1) * (max.getZ() - min.getZ() + 1);
        if (volume > MAX_COUNT) {
            this.say(Lang.f("Too big to count (%d blocks, %d at most)", volume, MAX_COUNT));
            return;
        }
        Map<Block, Integer> counts = new HashMap<>();
        for (BlockPos p : BlockPos.betweenClosed(min, max)) {
            BlockState s = MC.level.getBlockState(p);
            if (!s.isAir()) {
                counts.merge(s.getBlock(), 1, Integer::sum);
            }
        }
        List<Map.Entry<Block, Integer>> list = new ArrayList<>(counts.entrySet());
        list.sort((x, y) -> y.getValue() - x.getValue());
        int total = counts.values().stream().mapToInt(Integer::intValue).sum();
        this.say(Lang.f("%d blocks (without air), %d kinds:", total, list.size()));
        for (int i = 0; i < Math.min(12, list.size()); i++) {
            Map.Entry<Block, Integer> e = list.get(i);
            int stacks = e.getValue() / 64;
            this.say("  " + e.getKey().getName().getString() + ": " + e.getValue() + (stacks > 0 ? " (" + stacks + " x 64 + " + e.getValue() % 64 + ")" : ""));
        }
    }

    @Override
    public void draw(EspRenderer.Drawer d) {
        int c = this.color.get();
        if (this.a != null) {
            box(d, this.a, this.a, 0xFF5CE07A);
        }
        if (this.b != null) {
            box(d, this.b, this.b, 0xFF4DA6FF);
        }
        if (this.a != null && this.b != null) {
            box(d, BlockPos.min(this.a, this.b), BlockPos.max(this.a, this.b), c);
        }
    }

    private static void box(EspRenderer.Drawer d, BlockPos min, BlockPos max, int c) {
        double x1 = min.getX(), y1 = min.getY(), z1 = min.getZ();
        double x2 = max.getX() + 1, y2 = max.getY() + 1, z2 = max.getZ() + 1;
        d.line(x1, y1, z1, x2, y1, z1, c);
        d.line(x2, y1, z1, x2, y1, z2, c);
        d.line(x2, y1, z2, x1, y1, z2, c);
        d.line(x1, y1, z2, x1, y1, z1, c);
        d.line(x1, y2, z1, x2, y2, z1, c);
        d.line(x2, y2, z1, x2, y2, z2, c);
        d.line(x2, y2, z2, x1, y2, z2, c);
        d.line(x1, y2, z2, x1, y2, z1, c);
        d.line(x1, y1, z1, x1, y2, z1, c);
        d.line(x2, y1, z1, x2, y2, z1, c);
        d.line(x2, y1, z2, x2, y2, z2, c);
        d.line(x1, y1, z2, x1, y2, z2, c);
    }
}
