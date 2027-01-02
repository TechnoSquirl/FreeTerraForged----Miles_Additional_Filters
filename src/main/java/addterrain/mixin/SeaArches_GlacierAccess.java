package addterrain.mixin;

import etcodehome.freeterraforged.world.worldgen.glacier.Glaciers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The line of a glacier's meltwater river, which ends at the sea or in another river. */
@Mixin(value = Glaciers.Glacier.class, remap = false)
public interface SeaArches_GlacierAccess {
    @Accessor("px")
    float[] addterrain$px();

    @Accessor("pz")
    float[] addterrain$pz();

    @Accessor("half")
    float[] addterrain$half();

    /** The water's height along it (block y). */
    @Accessor("level")
    float[] addterrain$level();

    @Accessor("mouth")
    int addterrain$mouth();
}
