package addterrain.feature;

import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;

/** A world's structures, with the search for its strongholds (StrongholdsInBackground_StructureStateMixin). */
public interface RingSearchHolder {
    /** The search for a placement's structures, or null where the game does it its own way. */
    RingSearch addterrain$ringSearch(ConcentricRingsStructurePlacement placement);
}
