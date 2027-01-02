package addterrain.mixin;

import addterrain.ftffix.FallSides;
import addterrain.glaciers.GlacierClimate;
import addterrain.stack.FineTiles;
import addterrain.stack.Terrain;
import com.llamalad7.mixinextras.sugar.Local;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.rivermap.voronoi.HydrologyGraph;
import etcodehome.freeterraforged.world.worldgen.glacier.Glaciers;
import etcodehome.freeterraforged.world.worldgen.glacier.WCell;
import java.util.Arrays;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * FreeTerraForged's glaciers (1.0.0090) are planned from the filtered land, so the terrain stack's tiles round a glacier are built while
 * it is planned, before its lake and meltwater river are in FTF's rivers; kept, they gave the chunks a small lake and no river out of it.
 * When a square comes back with glaciers, the tiles over it and its margin are dropped once, and are built again with them.
 */
@Mixin(value = Glaciers.class, remap = false)
public abstract class FtfGlaciers_GlaciersMixin {
    /** FTF's square and the margin its glaciers and their rivers may reach past it (Glaciers.CORE, Glaciers.MARGIN). */
    @Unique
    private static final int ADDITIONAL_TERRAIN$CORE = 6144, ADDITIONAL_TERRAIN$MARGIN = 1800;

    @Shadow
    @Final
    private GeneratorContext context;

    @Unique
    private final Set<Long> additionalTerrain$fresh = ConcurrentHashMap.newKeySet();

    @Inject(method = "square(II)[Letcodehome/freeterraforged/world/worldgen/glacier/Glaciers$Glacier;", at = @At("RETURN"))
    private void additionalTerrain$freshTiles(int sx, int sz, CallbackInfoReturnable<Glaciers.Glacier[]> cir) {
        Glaciers.Glacier[] made = cir.getReturnValue();
        if (made == null || made.length == 0 || !this.additionalTerrain$fresh.add((long) sx << 32 ^ (sz & 0xFFFFFFFFL))) {
            return;
        }
        FineTiles tiles = Terrain.tiles(this.context);
        if (tiles != null) {
            int m = ADDITIONAL_TERRAIN$MARGIN, c = ADDITIONAL_TERRAIN$CORE;
            tiles.forgetArea(sx * c - m, sz * c - m, (sx + 1) * c + m, (sz + 1) * c + m);
        }
    }

    /** None in warm country, however high its mountains: neither the whole square's nor one that comes out at the warm end of it. */
    @Inject(method = "make(IILetcodehome/freeterraforged/world/worldgen/glacier/Glaciers$Made;)[Letcodehome/freeterraforged/world/worldgen/glacier/Glaciers$Glacier;", at = @At("HEAD"), cancellable = true)
    private void additionalTerrain$notInTheWarm(CallbackInfoReturnable<Glaciers.Glacier[]> cir, @Local(argsOnly = true, ordinal = 0) int sx, @Local(argsOnly = true, ordinal = 1) int sz) {
        boolean warm = true;
        for (int i = 0; warm && i < 9; i++) {
            warm = this.additionalTerrain$warm(sx * ADDITIONAL_TERRAIN$CORE + i % 3 * 3072, sz * ADDITIONAL_TERRAIN$CORE + i / 3 * 3072);
        }
        if (warm) {
            cir.setReturnValue(new Glaciers.Glacier[0]);
        }
    }

    @Inject(method = "make(IILetcodehome/freeterraforged/world/worldgen/glacier/Glaciers$Made;)[Letcodehome/freeterraforged/world/worldgen/glacier/Glaciers$Glacier;", at = @At("RETURN"), cancellable = true)
    private void additionalTerrain$warmOnesOut(CallbackInfoReturnable<Glaciers.Glacier[]> cir) {
        Glaciers.Glacier[] made = cir.getReturnValue();
        if (made == null || made.length == 0) {
            return;
        }
        Glaciers.Glacier[] left = Arrays.stream(made).filter(g -> !this.additionalTerrain$warm(g.snoutX, g.snoutZ)).toArray(Glaciers.Glacier[]::new);
        if (left.length < made.length) {
            cir.setReturnValue(left);
        }
    }

    @Unique
    private boolean additionalTerrain$warm(int x, int z) {
        return GlacierClimate.tooWarm(GlacierClimate.bridgeTemperature(this.context, x, z));
    }

    /** The land beside its river goes by all of the river round it where it falls, not by the nearest water alone: no straight wall beside a fall. */
    @ModifyVariable(method = "notch(Letcodehome/freeterraforged/world/worldgen/glacier/WCell;Letcodehome/freeterraforged/world/worldgen/cell/rivermap/voronoi/HydrologyGraph$RiverReach;IIII)V",
        at = @At(value = "INVOKE", target = "Letcodehome/freeterraforged/world/worldgen/glacier/GlacierMath;noise(FFI)F", ordinal = 0), ordinal = 1)
    private float additionalTerrain$fallSides(float water, WCell c, HydrologyGraph.RiverReach r, int from, int to, int x, int z) {
        return FallSides.water(r.xs, r.zs, r.waterY, r.bedRadius, from, to, x, z, water, this.context.levels.unit);
    }
}
