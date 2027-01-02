package addterrain.mixin;

import addterrain.Feature;
import addterrain.feature.ServerExtras;
import addterrain.guard.Guard;
import addterrain.stack.CoastSeam;
import addterrain.stack.CoastWobble;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.continent.uplift.UpliftContinentGenerator;
import etcodehome.freeterraforged.world.worldgen.cell.continent.advanced.AbstractContinent;
import etcodehome.freeterraforged.world.worldgen.noise.module.Noise;
import etcodehome.freeterraforged.world.worldgen.util.Seed;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * TERRAIN: the step its measure makes where the shallows begin is taken out (CoastSeam), and where the world's "Coast Variation" slider is over 0, its control points wander from place to place (CoastWobble): the measure
 * from the sea to the inland is changed as the continent makes it, so its land, sea, climates and rivers all see one coast.
 */
@Mixin(value = UpliftContinentGenerator.class, remap = false)
abstract class Terrain_UpliftContinentGeneratorMixin extends AbstractContinent {
    @Shadow
    protected float frequency;
    @Shadow
    protected Noise cliffNoise;
    @Shadow
    @Final
    protected float coastalComplexity;
    @Unique
    private CoastWobble addterrain$wobble;
    @Unique
    private boolean addterrain$seam;

    /** Never run: it lets the control points the target inherits be read (a shadow of them would be refused). */
    private Terrain_UpliftContinentGeneratorMixin(Seed seed, GeneratorContext context) {
        super(seed, context);
    }

    @Inject(method = "<init>(Letcodehome/freeterraforged/world/worldgen/util/Seed;Letcodehome/freeterraforged/world/worldgen/GeneratorContext;)V", at = @At("TAIL"))
    private void addterrain$wobble(Seed seed, GeneratorContext context, CallbackInfo ci) {
        Guard.run(Feature.TERRAIN, () -> {
            this.addterrain$seam = ServerExtras.on(Feature.SEA_ARCHES);
            float amount = ServerExtras.coast().wobble();
            if (amount > 0.0F && this.frequency > 0.0F) {
                var cp = context.preset.world().controlPoints;
                this.addterrain$wobble = new CoastWobble(context.seed.root(), amount, cp.deepOcean, cp.shallowOcean, cp.beach, cp.coast, cp.inland).rugged(CoastWobble.RISE * this.frequency);
            }
        });
    }

    // (the whole method: it writes over its distance, and a hook at its end would get that)
    @WrapMethod(method = "getCoastalDistanceValue")
    private float addterrain$wander(float x, float y, float distance, Operation<Float> original) {
        float measure = original.call(x, y, distance);
        if (this.addterrain$seam && distance > this.controlPoints.shallowOcean && measure < this.controlPoints.shallowOcean) {
            float cliff = 1.0F + (this.cliffNoise.compute(x, y, 0) - 1.0F) * this.coastalComplexity;
            measure = CoastSeam.at(distance, measure, this.controlPoints.shallowOcean, this.controlPoints.inland, cliff);
        }
        CoastWobble wobble = this.addterrain$wobble;
        return wobble == null ? measure : wobble.at(x / (double) this.frequency, y / (double) this.frequency, measure);
    }
}
