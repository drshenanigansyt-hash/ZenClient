package fr.allan.zenclient.mixin;

import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Seed Predictor fills its terrain on its own threads: fillFromNoise would hand the work to the game's background
 * executor, which also builds the chunk meshes you see.
 */
@Mixin(NoiseBasedChunkGenerator.class)
public interface NoiseFillInvoker {
    @Invoker("doFill")
    ChunkAccess zenclient$doFill(Blender blender, StructureManager structureManager, RandomState randomState, ChunkAccess chunk, int minCellY, int cellCountY);
}
