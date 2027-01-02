package addterrain.mixin.biomes;

import addterrain.Feature;
import addterrain.biomes.BiomeHooks;
import addterrain.biomes.OurBiomeTable;
import addterrain.guard.Guard;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.runtime.WorldgenBiomeSelection;
import etcodehome.freeterraforged.world.worldgen.runtime.WorldgenPlans;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Our last word on each biome FTF's plan picks: select() is where every pick of a place ends (after its sampler decoration, provider
 * selection, selection decoration and replacement, so after the Still Life bridge's hooks into those). Its per-column shortcut
 * (createColumnResolver) works a column out once from the climate table, without select(): in a world with our biomes it is not used, as in
 * the fork (WorldgenBiomeSelection.finish, finishesAsPicked).
 */
@Mixin(WorldgenBiomeSelection.Executable.class)
abstract class OurBiomes_ExecutableMixin {
    @Unique
    private static final Object addterrain$NONE = new Object();
    @Unique
    private volatile Object addterrain$table;

    @Inject(method = "select", at = @At("RETURN"), cancellable = true)
    private void addterrain$ourBiome(WorldgenPlans.SpatialResult spatial, Climate.TargetPoint target, int quartX, int quartY, int quartZ, Climate.Sampler sampler,
        GeneratorContext context, CallbackInfoReturnable<Holder<Biome>> cir) {
        OurBiomeTable table = this.addterrain$table();
        Holder<Biome> given = cir.getReturnValue();
        if (table == null || context == null || given == null) {
            return;
        }
        Holder<Biome> out = Guard.call(Feature.OUR_BIOMES, () -> table.apply(context, quartX, quartZ, given), given);
        if (out != given) {
            cir.setReturnValue(out);
        }
    }

    @Inject(method = "createColumnResolver(Lnet/minecraft/world/level/biome/Climate$Sampler;Lnet/minecraft/world/level/levelgen/RandomState;)Letcodehome/freeterraforged/world/worldgen/runtime/WorldgenBiomeSelection$ColumnResolver;",
        at = @At("HEAD"), cancellable = true)
    private void addterrain$noColumnShortcut(Climate.Sampler sampler, RandomState state, CallbackInfoReturnable<WorldgenBiomeSelection.ColumnResolver> cir) {
        if (Guard.enabled(Feature.OUR_BIOMES) && this.addterrain$table() != null) {
            cir.setReturnValue(null);
        }
    }

    @Unique
    private OurBiomeTable addterrain$table() {
        Object t = this.addterrain$table;
        if (t == null) {
            WorldgenBiomeSelection.Executable self = (WorldgenBiomeSelection.Executable) (Object) this;
            OurBiomeTable made = Guard.call(Feature.OUR_BIOMES, () -> BiomeHooks.table(self), null);
            t = made == null ? addterrain$NONE : made;
            this.addterrain$table = t;
        }
        return t instanceof OurBiomeTable table ? table : null;
    }
}
