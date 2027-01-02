package addterrain.feature;

import etcodehome.freeterraforged.world.worldgen.FTFRandomState;
import etcodehome.freeterraforged.world.worldgen.structure.OceanMonumentBuildingFix;
import java.util.List;
import java.util.Optional;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;

/**
 * DEEP_MONUMENTS in the game (DeepMonuments_OceanMonumentMixin): FTF sets a monument on the highest sea floor under it; here it goes
 * no higher than the water allows (OceanMonumentSeaLevel), and none is built where the sea is too shallow even so. Works with FTF's
 * own monument mixin in either order: FTF moves the building once and marks it, and so do we.
 */
public final class DeepMonuments {
    /** FTF's samples across a monument's footprint (5 x 5). */
    private static final int STEPS = 4;

    private DeepMonuments() {
    }

    private static boolean ftf(RandomState randomState) {
        return (Object) randomState instanceof FTFRandomState state && state.isTerraForged();
    }

    /** The place the game found for a monument, or none where the sea there cannot hold one. */
    public static Optional<Structure.GenerationStub> onlyInDeepWater(Structure.GenerationContext context, Optional<Structure.GenerationStub> found) {
        if (found.isEmpty() || !ftf(context.randomState())) {
            return found;
        }
        int x = context.chunkPos().getMinBlockX() - 29, z = context.chunkPos().getMinBlockZ() - 29;
        int floor = highestOceanFloor(context, new BoundingBox(x, 0, z, x + 57, 22, z + 57));
        return OceanMonumentSeaLevel.deepEnough(floor, context.chunkGenerator().getSeaLevel()) ? found : Optional.empty();
    }

    /** The monument's building, set on the sea floor but no higher than the water allows. */
    public static void sink(StructurePiecesBuilder builder, Structure.GenerationContext context) {
        if (!ftf(context.randomState())) {
            return;
        }
        List<StructurePiece> pieces = builder.build().pieces();
        if (pieces.isEmpty() || !(pieces.getLast() instanceof OceanMonumentBuildingFix building)) {
            return;
        }
        BoundingBox box = pieces.getLast().getBoundingBox();
        // FTF may have set it on the sea floor already; if not, we do it here (and FTF leaves it, marked)
        int seaFloor = building.ftf$isOceanDepthAdjusted() ? box.minY() : highestOceanFloor(context, box);
        int dy = OceanMonumentSeaLevel.floor(seaFloor, context.chunkGenerator().getSeaLevel()) - box.minY();
        if (dy != 0) {
            building.ftf$moveBuilding(dy);
        }
        building.ftf$markOceanDepthAdjusted();
    }

    /** A monument read back from the save stands where it was saved: FTF must not move it again when it is built. */
    public static void keepSavedHeight(PiecesContainer regenerated) {
        if (!regenerated.isEmpty() && regenerated.pieces().getFirst() instanceof OceanMonumentBuildingFix building) {
            building.ftf$markOceanDepthAdjusted();
        }
    }

    /** FTF's sample of the highest sea floor under a box. */
    private static int highestOceanFloor(Structure.GenerationContext context, BoundingBox box) {
        int highest = context.heightAccessor().getMinBuildHeight();
        for (int ix = 0; ix <= STEPS; ix++) {
            int x = box.minX() + Math.round((box.maxX() - box.minX()) * (ix / (float) STEPS));
            for (int iz = 0; iz <= STEPS; iz++) {
                int z = box.minZ() + Math.round((box.maxZ() - box.minZ()) * (iz / (float) STEPS));
                highest = Math.max(highest, context.chunkGenerator().getFirstOccupiedHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG,
                    context.heightAccessor(), context.randomState()));
            }
        }
        return highest;
    }
}
