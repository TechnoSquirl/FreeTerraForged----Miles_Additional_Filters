package addterrain.mixin;

import addterrain.ftffix.BridgeSnow;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import etcodehome.freeterraforged.world.worldgen.feature.DecorateSnowFeature;
import etcodehome.freeterraforged.world.worldgen.feature.ScreeFeature;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lifeforged's snow hooks on FreeTerraForged 1.0.0096 (BridgeSnow); SoftMixinPlugin.preApply puts the read of the smooth setting back. */
@Mixin(value = DecorateSnowFeature.class, remap = false)
abstract class BridgeSnow_DecorateSnowMixin {
   @WrapOperation(method = "decorateChunk", at = @At(value = "INVOKE",
      target = "Letcodehome/freeterraforged/world/worldgen/feature/DecorateSnowFeature;snowErosion(Letcodehome/freeterraforged/world/worldgen/feature/ScreeFeature$Config;F)Z"))
   private static boolean additionalTerrain$bridgeCliffs(ScreeFeature.Config config, float steepness, Operation<Boolean> original,
      @Local BlockPos.MutableBlockPos pos) {
      Boolean bare = BridgeSnow.erosion(config, pos.getX(), pos.getZ(), steepness);
      return bare != null ? bare : original.call(config, steepness);
   }
}
