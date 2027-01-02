package addterrain.mixin.biomes;

import addterrain.Feature;
import addterrain.biomes.BankPockets;
import addterrain.biomes.OurBiomes;
import addterrain.guard.Guard;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatusTasks;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.chunk.status.WorldGenContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The light step: every neighbour has placed its features, nothing writes into this chunk any more (BankPockets). */
@Mixin(ChunkStatusTasks.class)
abstract class OurBiomes_ChunkLightMixin {
    @Inject(method = "light", at = @At("HEAD"))
    private static void addterrain$pockets(WorldGenContext context, ChunkStep step, StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk,
        CallbackInfoReturnable<CompletableFuture<ChunkAccess>> info) {
        if (OurBiomes.worldOn() && context.level().dimension() == Level.OVERWORLD) {
            Guard.run(Feature.OUR_BIOMES, () -> BankPockets.fill(chunk));
        }
    }
}
