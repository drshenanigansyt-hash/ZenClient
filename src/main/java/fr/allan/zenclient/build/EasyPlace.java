package fr.allan.zenclient.build;

import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Rot;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public final class EasyPlace {
    private EasyPlace() {
    }

    private static boolean missing(ClientLevel level, Function<BlockPos, BlockState> wanted, BlockPos pos) {
        BlockState want = wanted.apply(pos);
        if (want != null && !want.isAir()) {
            BlockState have = level.getBlockState(pos);
            return have.getBlock() != want.getBlock() && have.canBeReplaced();
        } else {
            return false;
        }
    }

    public static BlockPos aimedCell(Minecraft mc, Function<BlockPos, BlockState> wanted) {
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1.0F);
        double limit = player.blockInteractionRange();
        BlockHitResult var10000;
        if (mc.hitResult instanceof BlockHitResult hit && hit.getType() == Type.BLOCK) {
            var10000 = hit;
        } else {
            var10000 = null;
        }

        BlockHitResult solid = var10000;
        if (solid != null) {
            limit = Math.min(limit, eye.distanceTo(solid.getLocation()) + 0.01);
        }

        AABB body = player.getBoundingBox();
        BlockPos last = null;

        for (double d = 0.0; d <= limit; d += 0.05) {
            BlockPos pos = BlockPos.containing(eye.add(look.scale(d)));
            if (!pos.equals(last)) {
                last = pos;
                if (!body.intersects(new AABB(pos)) && missing(level, wanted, pos)) {
                    return pos;
                }
            }
        }

        if (solid != null) {
            BlockPos next = solid.getBlockPos().relative(solid.getDirection());
            if (!body.intersects(new AABB(next)) && missing(level, wanted, next)) {
                return next;
            }
        }

        return null;
    }

    public static EasyPlace.Outcome place(Minecraft mc, BlockPos target, Function<BlockPos, BlockState> wanted) {
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        BlockState state = wanted.apply(target);
        Item item = state.getBlock().asItem();
        if (item == Items.AIR) {
            return EasyPlace.Outcome.NO_SUPPORT;
        }

        WalkBuilder.Cell cell = new WalkBuilder.Cell(target, state);
        Vec3 eye = player.getEyePosition();
        double reach = player.blockInteractionRange();
        boolean anySupport = false;
        BlockPos support = null;
        Direction face = null;
        Vec3 hit = null;
        float yaw = 0.0F;
        float pitch = 0.0F;
        int best = -1;

        for (Direction d : Direction.values()) {
            BlockPos n = target.relative(d);
            if (WalkBuilder.isSolidSupport(level.getBlockState(n))) {
                anySupport = true;
                Direction clicked = d.getOpposite();

                for (double f : WalkBuilder.fractions(clicked)) {
                    Vec3 point = WalkBuilder.hitPoint(n, clicked, f);
                    if (!(eye.distanceTo(point) > reach)) {
                        float[] angles = new float[2];
                        int score = WalkBuilder.bestRotation(level, player, cell, item, n, clicked, point, angles);
                        if (score > best) {
                            best = score;
                            support = n;
                            face = clicked;
                            hit = point;
                            yaw = angles[0];
                            pitch = angles[1];
                        }
                    }
                }
            }
        }

        if (support == null) {
            return anySupport ? EasyPlace.Outcome.TOO_FAR : EasyPlace.Outcome.NO_SUPPORT;
        }

        if (best < 1000) {
            for (Direction d : WalkBuilder.exactSides(level, player, cell)) {
                BlockPos n = target.relative(d);
                if (WalkBuilder.isSolidSupport(level.getBlockState(n))) {
                    return EasyPlace.Outcome.TOO_FAR;
                }

                BlockState neighbour = wanted.apply(n);
                if (neighbour != null && !neighbour.isAir()) {
                    return EasyPlace.Outcome.NEEDS_NEIGHBOUR;
                }
            }
        }

        if (!WalkBuilder.ensureItem(mc, player, item)) {
            return EasyPlace.Outcome.MISSING_ITEM;
        }

        float oldYaw = player.getYRot();
        float oldPitch = player.getXRot();
        float oldYawO = player.yRotO;
        float oldPitchO = player.xRotO;
        player.connection.send(new Rot(yaw, pitch, player.onGround(), player.horizontalCollision));
        player.setYRot(yaw);
        player.setXRot(pitch);
        player.yRotO = yaw;
        player.xRotO = pitch;

        InteractionResult result;
        try {
            result = mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, new BlockHitResult(hit, face, support, false));
        } finally {
            player.setYRot(oldYaw);
            player.setXRot(oldPitch);
            player.yRotO = oldYawO;
            player.xRotO = oldPitchO;
            player.connection.send(new Rot(oldYaw, oldPitch, player.onGround(), player.horizontalCollision));
        }

        if (result.consumesAction()) {
            player.swing(InteractionHand.MAIN_HAND);
        }

        return EasyPlace.Outcome.PLACED;
    }

    public static String itemName(BlockState state) {
        return new ItemStack(state.getBlock().asItem()).getHoverName().getString();
    }

    public enum Outcome {
        PLACED,
        MISSING_ITEM,
        NO_SUPPORT,
        NEEDS_NEIGHBOUR,
        TOO_FAR;
    }
}
