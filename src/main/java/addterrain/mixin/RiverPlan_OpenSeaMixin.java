package addterrain.mixin;

import addterrain.stack.BigPass;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;

/** Whether water is the open sea is looked for in squares of 48 blocks, some thousands of them: on the land without our coasts. */
@Mixin(targets = "etcodehome.freeterraforged.world.worldgen.glacier.OpenSea", remap = false)
abstract class RiverPlan_OpenSeaMixin {
    @WrapMethod(method = "wet", require = 0)
    private boolean addterrain$atLarge(int x, int z, Operation<Boolean> original) {
        return BigPass.withoutCoasts(() -> original.call(x, z));
    }
}
