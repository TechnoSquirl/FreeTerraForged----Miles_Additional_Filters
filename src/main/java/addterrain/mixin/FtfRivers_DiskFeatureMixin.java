package addterrain.mixin;

import addterrain.ftffix.RiverBanks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import etcodehome.freeterraforged.world.worldgen.FTFRandomState;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.DiskFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** In FreeTerraForged's worlds no patch of cliff rock is laid over the soil of a low river bank, nor on the bed along it (RiverBanks.edge). */
@Mixin(DiskFeature.class)
abstract class FtfRivers_DiskFeatureMixin {
    @WrapOperation(method = "placeColumn", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/WorldGenLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"))
    private boolean addterrain$noRockOnBanks(WorldGenLevel level, BlockPos at, BlockState state, int flags, Operation<Boolean> original) {
        boolean rock = state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(Blocks.CALCITE);
        if (rock || state.is(Blocks.GRAVEL)) {
            BlockState was = level.getBlockState(at);
            boolean soil = was.is(BlockTags.DIRT) || was.is(Blocks.CLAY);
            if ((soil || rock && was.is(Blocks.GRAVEL)) && (Object) level.getLevel().getChunkSource().randomState() instanceof FTFRandomState ftf && ftf.generatorContext() != null) {
                RiverBanks.Tops land = RiverBanks.of(level);
                // (gravel belongs on a bed, not on the bank)
                if ((rock || !land.wet(at.getX(), at.getZ())) && RiverBanks.edge(land, at.getX(), at.getZ(), at.getY())) {
                    return false;
                }
            }
        }
        return original.call(level, at, state, flags);
    }
}
