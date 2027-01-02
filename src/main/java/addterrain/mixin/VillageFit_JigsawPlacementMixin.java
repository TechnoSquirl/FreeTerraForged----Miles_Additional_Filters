package addterrain.mixin;

import addterrain.Feature;
import addterrain.feature.VillageFit;
import addterrain.guard.Guard;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.pools.DimensionPadding;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.pools.alias.PoolAliasLookup;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** VILLAGE_FIT: each place FTF's village search tries is fitted to the land; one that fits badly is hidden, so FTF tries the next. */
@Mixin(JigsawPlacement.class)
abstract class VillageFit_JigsawPlacementMixin {
    @Inject(method = "addPieces(Lnet/minecraft/world/level/levelgen/structure/Structure$GenerationContext;Lnet/minecraft/core/Holder;"
        + "Ljava/util/Optional;ILnet/minecraft/core/BlockPos;ZLjava/util/Optional;ILnet/minecraft/world/level/levelgen/structure/pools/alias/PoolAliasLookup;"
        + "Lnet/minecraft/world/level/levelgen/structure/pools/DimensionPadding;Lnet/minecraft/world/level/levelgen/structure/templatesystem/LiquidSettings;)"
        + "Ljava/util/Optional;", at = @At("RETURN"), cancellable = true)
    private static void addterrain$fit(Structure.GenerationContext context, Holder<StructureTemplatePool> pool, Optional<ResourceLocation> jigsaw,
                                       int depth, BlockPos at, boolean expansionHack, Optional<Heightmap.Types> project, int reach,
                                       PoolAliasLookup aliases, DimensionPadding padding, LiquidSettings liquids,
                                       CallbackInfoReturnable<Optional<Structure.GenerationStub>> callback) {
        if (!VillageFit.searching()) {
            return;
        }
        Guard.run(Feature.VILLAGE_FIT, () -> callback.setReturnValue(VillageFit.place(context, callback.getReturnValue(), callback::setReturnValue)));
    }
}
