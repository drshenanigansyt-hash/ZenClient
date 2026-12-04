package fr.allan.zenclient.module.scan;

import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class BlockView implements WorldView {
    public static final float RESISTANT = 600.0F;
    private final BlockGetter level;
    private final MutableBlockPos pos = new MutableBlockPos();

    public BlockView(BlockGetter level) {
        this.level = level;
    }

    private BlockState at(int x, int y, int z) {
        return this.level.getBlockState(this.pos.set(x, y, z));
    }

    @Override
    public boolean passable(int x, int y, int z) {
        BlockState state = this.at(x, y, z);
        return state.getCollisionShape(this.level, this.pos).isEmpty() && state.getFluidState().isEmpty();
    }

    @Override
    public boolean solid(int x, int y, int z) {
        return this.at(x, y, z).blocksMotion();
    }

    @Override
    public boolean resistant(int x, int y, int z) {
        return this.at(x, y, z).getBlock().getExplosionResistance() >= 600.0F;
    }

    @Override
    public boolean bedrock(int x, int y, int z) {
        return this.at(x, y, z).is(Blocks.BEDROCK);
    }
}
