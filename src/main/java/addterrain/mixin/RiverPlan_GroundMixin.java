package addterrain.mixin;

import addterrain.stack.BigPass;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.Heightmap;
import org.spongepowered.asm.mixin.Mixin;

/** Tall falls' streams are laid on the land as it will stand, without what we make in the sea (BigPass.forRivers). */
@Mixin(targets = "etcodehome.freeterraforged.world.worldgen.glacier.Ground", remap = false)
abstract class RiverPlan_GroundMixin {
    @WrapMethod(method = "sample", require = 0)
    private static boolean addterrain$asItWillStand(Heightmap land, Cell cell, float x, float z, float shallow, Operation<Boolean> original) {
        return BigPass.forRivers(() -> original.call(land, cell, x, z, shallow));
    }
}
