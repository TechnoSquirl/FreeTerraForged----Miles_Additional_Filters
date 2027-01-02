package addterrain.mixin;

import addterrain.Feature;
import addterrain.guard.Guard;
import addterrain.feature.ServerExtras;
import addterrain.stack.BigPass;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.glacier.Glaciers;
import etcodehome.freeterraforged.world.worldgen.glacier.WCell;
import java.util.Arrays;
import java.util.List;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** SEA_ARCHES: a glacier's meltwater river that ends at the sea runs on out through our beaches and bars, as the other rivers do (RiverMouths). */
@Mixin(value = Glaciers.class, remap = false)
public abstract class SeaArches_MeltMixin {
    @Shadow
    @Final
    private GeneratorContext context;

    @Inject(method = "land(Ljava/util/List;[Letcodehome/freeterraforged/world/worldgen/glacier/WCell;III[Letcodehome/freeterraforged/world/worldgen/glacier/WCell;)[Letcodehome/freeterraforged/world/worldgen/glacier/WCell;", at = @At("RETURN"))
    private void addterrain$meltToTheSea(List<Glaciers.Glacier> near, WCell[] cells, int x0, int z0, int n, WCell[] wet, CallbackInfoReturnable<WCell[]> cir) {
        if (near.isEmpty() || !ServerExtras.on(Feature.SEA_ARCHES)) {
            return;
        }
        Guard.run(Feature.SEA_ARCHES, () -> {
            BigPass big = BigPass.of(this.context);
            if (big == null) {
                return;
            }
            for (Glaciers.Glacier g : near) {
                SeaArches_GlacierAccess a = (SeaArches_GlacierAccess) (Object) g;
                float[] px = a.addterrain$px(), pz = a.addterrain$pz(), half = a.addterrain$half(), level = a.addterrain$level();
                int end = px == null ? -1 : px.length - 1;
                if (g.riverLength <= 0.0F || end < 1 || level == null || level[end] > this.context.levels.waterLevel + 1 || Math.abs(px[end] - x0 - n / 2) > 320 + n / 2 || Math.abs(pz[end] - z0 - n / 2) > 320 + n / 2) {
                    continue;
                }
                int from = Math.min(a.addterrain$mouth(), end - 1);
                float[] xs = Arrays.copyOfRange(px, from, end + 1), zs = Arrays.copyOfRange(pz, from, end + 1);
                double wide = half == null || half.length <= end ? 4.0 : Math.max(2.5, half[end]);
                for (int i = 0; i < n * n; i++) {
                    big.riverMouth(cells[i], x0 + i % n, z0 + i / n, g, xs, zs, wide);
                }
            }
        });
    }
}
