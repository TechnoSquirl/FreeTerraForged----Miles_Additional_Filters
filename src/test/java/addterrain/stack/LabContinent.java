package addterrain.stack;

import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.continent.Continent;
import etcodehome.freeterraforged.world.worldgen.cell.continent.uplift.UpliftContinentGenerator;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

/** A world's continents with the coast's variation, as Terrain_UpliftContinentGeneratorMixin makes them in the game: no mixin runs in tests. */
final class LabContinent extends UpliftContinentGenerator {
   private final CoastWobble wobble;

   private LabContinent(UpliftContinentGenerator of, GeneratorContext ctx, float amount) throws IllegalAccessException {
      super(ctx.seed, ctx);
      // (all of it as the one the world was made with: its noises were drawn from the seeds of that moment)
      for (Class<?> c = UpliftContinentGenerator.class; c != Object.class; c = c.getSuperclass()) {
         for (Field f : c.getDeclaredFields()) {
            if (!Modifier.isStatic(f.getModifiers())) {
               f.setAccessible(true);
               f.set(this, f.get(of));
            }
         }
      }
      var cp = ctx.preset.world().controlPoints;
      this.wobble = new CoastWobble(ctx.seed.root(), amount, cp.deepOcean, cp.shallowOcean, cp.beach, cp.coast, cp.inland).rugged(CoastWobble.RISE * this.frequency);
   }

   static Continent of(Continent plain, GeneratorContext ctx, float amount) {
      if (!(amount > 0.0F) || !(plain instanceof UpliftContinentGenerator of)) {
         return plain;
      }
      try {
         return new LabContinent(of, ctx, amount);
      } catch (IllegalAccessException e) {
         throw new IllegalStateException(e);
      }
   }

   @Override
   protected float getCoastalDistanceValue(float x, float y, float distance) {
      float v = super.getCoastalDistanceValue(x, y, distance);
      if (distance > this.controlPoints.shallowOcean && v < this.controlPoints.shallowOcean) {
         v = CoastSeam.at(distance, v, this.controlPoints.shallowOcean, this.controlPoints.inland, 1.0F + (this.cliffNoise.compute(x, y, 0) - 1.0F) * this.coastalComplexity);
      }
      return this.wobble == null ? v : this.wobble.at(x / (double) this.frequency, y / (double) this.frequency, v);
   }
}
