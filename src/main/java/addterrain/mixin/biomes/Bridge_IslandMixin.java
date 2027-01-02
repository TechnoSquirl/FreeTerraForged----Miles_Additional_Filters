package addterrain.mixin.biomes;

import addterrain.Feature;
import addterrain.biomes.IslandLand;
import addterrain.biomes.OurBiomes;
import addterrain.guard.Guard;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.WorldLookup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Where the Still Life bridge (Lifeforged, by its own authors; its jar is not changed) asks FreeTerraForged for the cell it picks a biome by:
 * island land is handed over as land (IslandLand), in worlds with our biomes on. Without Lifeforged, or with one that no longer makes this call,
 * nothing happens. (Named Bridge_, not OurBiomes_: a game without Lifeforged must not switch our biomes off.)
 */
@Pseudo
@Mixin(targets = "stilllife.ftfbridge.StillLifeClimateBridge")
abstract class Bridge_IslandMixin {
    @WrapOperation(method = "apply0", at = @At(value = "INVOKE",
        target = "Letcodehome/freeterraforged/world/worldgen/densityfunction/CellSampler;getCachedOrLookup(Letcodehome/freeterraforged/world/worldgen/cell/heightmap/WorldLookup;IIZ)Letcodehome/freeterraforged/world/worldgen/cell/Cell;"))
    private static Cell addterrain$island(WorldLookup lookup, int x, int z, boolean climate, Operation<Cell> original) {
        if (OurBiomes.worldOn()) {
            Cell cell = Guard.call(Feature.OUR_BIOMES, () -> {
                Cell finished = IslandLand.finished(lookup, x, z, null);
                return IslandLand.forBiome(lookup, finished != null ? finished : original.call(lookup, x, z, climate));
            }, null);
            if (cell != null) {
                return cell;
            }
        }
        return original.call(lookup, x, z, climate);
    }
}
