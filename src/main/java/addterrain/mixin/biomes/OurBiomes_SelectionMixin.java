package addterrain.mixin.biomes;

import addterrain.Feature;
import addterrain.biomes.BiomeHooks;
import addterrain.guard.Guard;
import etcodehome.freeterraforged.world.worldgen.runtime.WorldgenBiomeSelection;
import etcodehome.freeterraforged.world.worldgen.runtime.WorldgenPlan;
import java.util.Collections;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Our biomes are placed by the land, not by any climate table, so FTF's plan has none of them: they join its possible biomes (for their
 * features, carvers and spawns to be planned) where the world has them on. The fork's WorldgenBiomeSelection.withLandBiomes.
 */
@Mixin(WorldgenBiomeSelection.class)
abstract class OurBiomes_SelectionMixin {
    @Inject(method = "possibleBiomes(Letcodehome/freeterraforged/world/worldgen/runtime/WorldgenPlan;)Ljava/util/Set;", at = @At("RETURN"), cancellable = true)
    private static void addterrain$withOurs(WorldgenPlan plan, CallbackInfoReturnable<Set<Holder<Biome>>> cir) {
        Set<Holder<Biome>> possible = cir.getReturnValue();
        if (possible == null) {
            return;
        }
        Set<Holder<Biome>> more = Guard.call(Feature.OUR_BIOMES, () -> BiomeHooks.possible(plan, possible), possible);
        if (more != possible) {
            cir.setReturnValue(Collections.unmodifiableSet(more));
        }
    }
}
