package addterrain.mixin.biomes;

import addterrain.biomes.ShoreClimate;
import addterrain.feature.CoastLandIsLand;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.runtime.BiomeReplacementPlan;
import etcodehome.freeterraforged.world.worldgen.runtime.WorldgenBiomeSelection;
import etcodehome.freeterraforged.world.worldgen.runtime.WorldgenPlans;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** COAST_LAND_IS_LAND: while a biome is chosen, the shore's step (CoastLandIsLand_ShoreMixin) can ask for climates as this choice does. */
@Mixin(WorldgenBiomeSelection.Executable.class)
abstract class CoastLandIsLand_ExecutableMixin {
    @Shadow
    @Final
    private WorldgenPlans.SamplerDecoration samplerDecoration;

    @WrapMethod(method = "select")
    private Holder<Biome> addterrain$shoreClimate(WorldgenPlans.SpatialResult spatial, Climate.TargetPoint target, int quartX, int quartY, int quartZ, Climate.Sampler sampler,
        GeneratorContext context, Operation<Holder<Biome>> original) {
        if (!CoastLandIsLand.on()) {
            return original.call(spatial, target, quartX, quartY, quartZ, sampler, context);
        }
        ShoreClimate.Sample before = ShoreClimate.enter(this.samplerDecoration, sampler);
        try {
            return original.call(spatial, target, quartX, quartY, quartZ, sampler, context);
        } finally {
            ShoreClimate.leave(before);
        }
    }

    @WrapMethod(method = "resolveDetailedOwnedInCell")
    private BiomeReplacementPlan.PreviewSelection addterrain$shoreClimateShown(int quartX, int quartY, int quartZ, Climate.Sampler sampler, long cellX, long cellZ,
        Operation<BiomeReplacementPlan.PreviewSelection> original) {
        if (!CoastLandIsLand.on()) {
            return original.call(quartX, quartY, quartZ, sampler, cellX, cellZ);
        }
        ShoreClimate.Sample before = ShoreClimate.enter(this.samplerDecoration, sampler);
        try {
            return original.call(quartX, quartY, quartZ, sampler, cellX, cellZ);
        } finally {
            ShoreClimate.leave(before);
        }
    }
}
