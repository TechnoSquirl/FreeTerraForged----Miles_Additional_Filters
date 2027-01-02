package addterrain.mixin;

import addterrain.ftffix.RiverBanks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.Levels;
import etcodehome.freeterraforged.world.worldgen.feature.ScreeFeature;
import etcodehome.freeterraforged.world.worldgen.noise.module.Noise;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** FreeTerraForged's stripping of steep ground to the rock leaves low banks by water alone (RiverBanks.low). */
@Mixin(value = ScreeFeature.class, remap = false)
abstract class FtfRivers_ScreeFeatureMixin {
    @WrapOperation(method = "place", remap = true, at = @At(value = "INVOKE", remap = true,
        target = "Letcodehome/freeterraforged/world/worldgen/feature/ScreeFeature;erodeColumn(Letcodehome/freeterraforged/world/worldgen/feature/ScreeFeature$Config;Letcodehome/freeterraforged/world/worldgen/cell/heightmap/Levels;Letcodehome/freeterraforged/world/worldgen/noise/module/Noise;Letcodehome/freeterraforged/world/worldgen/noise/module/Noise;Letcodehome/freeterraforged/world/worldgen/noise/module/Noise;Letcodehome/freeterraforged/world/worldgen/noise/module/Noise;Lnet/minecraft/world/level/chunk/ChunkGenerator;Lnet/minecraft/world/level/chunk/ChunkAccess;Letcodehome/freeterraforged/world/worldgen/cell/Cell;Lnet/minecraft/core/BlockPos$MutableBlockPos;I)V"))
    private void addterrain$notTheBanks(ScreeFeature.Config config, Levels levels, Noise rand, Noise cluster, Noise warpX, Noise warpZ, ChunkGenerator generator, ChunkAccess chunk,
        Cell cell, BlockPos.MutableBlockPos at, int y, Operation<Void> original, @Local WorldGenLevel level) {
        // (flat ground is left alone by it anyway)
        if (cell.gradient + Math.abs(config.slopeModifier()) > config.dirtSteepness() && RiverBanks.low(RiverBanks.of(level), at.getX(), at.getZ(), y)) {
            return;
        }
        original.call(config, levels, rand, cluster, warpX, warpZ, generator, chunk, cell, at, y);
    }
}
