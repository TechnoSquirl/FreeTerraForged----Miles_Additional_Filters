package addterrain.mixin;

import addterrain.Feature;
import addterrain.feature.ServerExtras;
import addterrain.glaciers.GlacierHooks;
import addterrain.guard.Guard;
import etcodehome.freeterraforged.world.worldgen.FTFRandomState;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.runtime.TerraForgedChunkGenerator;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** GLACIERS: a column's height before its blocks are made (structures, spawn): the ice's top over the ice, the carved ground or water by its lake and river. */
@Mixin(TerraForgedChunkGenerator.class)
abstract class Glaciers_ChunkGeneratorMixin {
    @Inject(method = "getBaseHeight", at = @At("RETURN"), cancellable = true)
    private void addterrain$overIce(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random, CallbackInfoReturnable<Integer> cir) {
        if (!ServerExtras.on(Feature.GLACIERS) || !((Object) random instanceof FTFRandomState ftf)) {
            return;
        }
        GeneratorContext context = ftf.generatorContext();
        int was = cir.getReturnValueI();
        boolean fluid = type.isOpaque().test(Blocks.WATER.defaultBlockState());
        int height = Guard.call(Feature.GLACIERS, () -> GlacierHooks.baseHeight(context, x, z, was, fluid), was);
        if (height != was) {
            cir.setReturnValue(height);
        }
    }
}
