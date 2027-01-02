package addterrain.stack;

import addterrain.AdditionalTerrain;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.cell.terrain.meta.MetaRegionFeature;
import etcodehome.freeterraforged.world.worldgen.cell.terrain.meta.MetaRegionInstance;
import etcodehome.freeterraforged.world.worldgen.cell.terrain.meta.MetaRegionLayer;
import java.lang.reflect.Field;
import org.jetbrains.annotations.Nullable;

/**
 * A landform FreeTerraForged lays over the finished terrain (its volcanoes), with our coast made after it: made before, the shelf and
 * the headlands would stand under it and be raised by the whole landform once more, a coast pushed out to sea and arches buried in it.
 */
final class CoastAfterVolcano implements MetaRegionFeature {
    /** Our coast at a place, once the landform is on it. */
    interface Coast {
        void after(Cell cell, float x, float z);
    }

    private final MetaRegionFeature inner;
    private final Coast coast;

    private CoastAfterVolcano(MetaRegionFeature inner, Coast coast) {
        this.inner = inner;
        this.coast = coast;
    }

    /** Puts our coast after every landform of a world's layer; false where that could not be done (the coast is then made before). */
    static boolean wrap(@Nullable MetaRegionLayer layer, Coast coast) {
        if (layer == null || layer.isEmpty()) {
            return false;
        }
        try {
            Field field = MetaRegionLayer.class.getDeclaredField("features");
            field.setAccessible(true);
            MetaRegionFeature[] features = (MetaRegionFeature[]) field.get(layer);
            for (int i = 0; i < features.length; i++) {
                // (a heightmap made again around the same layer: the newest pass is asked)
                MetaRegionFeature inner = features[i] instanceof CoastAfterVolcano ours ? ours.inner : features[i];
                features[i] = new CoastAfterVolcano(inner, coast);
            }
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            AdditionalTerrain.LOG.warn("Additional Terrain: the coast by volcanoes is made before them: {}", e.toString());
            return false;
        }
    }

    @Override
    public String id() {
        return this.inner.id();
    }

    @Override
    public float maxBoundingRadius() {
        return this.inner.maxBoundingRadius();
    }

    @Override
    @Nullable
    public MetaRegionInstance tryCreate(int cellX, int cellZ, float centerX, float centerZ, int cellSeed, float centerControlPoint, boolean withinSpawnRadius) {
        MetaRegionInstance made = this.inner.tryCreate(cellX, cellZ, centerX, centerZ, cellSeed, centerControlPoint, withinSpawnRadius);
        return made == null ? null : new MetaRegionInstance(made.cellX, made.cellZ, made.centerX, made.centerZ, made.boundingRadius, made.oceanic, this, made.payload);
    }

    @Override
    public void apply(Cell cell, float worldX, float worldZ, MetaRegionInstance instance) {
        this.inner.apply(cell, worldX, worldZ, instance);
        this.coast.after(cell, worldX, worldZ);
    }
}
