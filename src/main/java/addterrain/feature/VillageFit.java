package addterrain.feature;

import com.mojang.datafixers.util.Either;
import etcodehome.freeterraforged.world.worldgen.FTFRandomState;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import etcodehome.freeterraforged.world.worldgen.densityfunction.CellSampler;
import etcodehome.freeterraforged.world.worldgen.runtime.TerraForgedChunkGenerator;
import etcodehome.freeterraforged.world.worldgen.runtime.WorldgenPlans;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;

/**
 * VILLAGE_FIT: villages on the land as it lies. Every house of a village stands on a floor of its own height, and the game heaps up
 * rock under it: on a hillside that became a shelf out in the air with a house on it. Houses that would hang over a hollow or lie
 * buried are left out, and FTF's village search takes the place where most fit. And each kind of structure is placed without a look
 * at the others: pyramids and ruins stood in the middle of villages; they keep away from where a village may stand.
 *
 * <p>How it joins FTF: FTF's own village search (its JigsawStructure mixin) tries up to eight places and takes the first whose
 * pieces miss the rivers. Our hook on {@code JigsawPlacement.addPieces} sees each place it tries: it fits the village there, hands
 * back a place that fits well, and hides one that does not, so FTF tries the next; when none fits well, {@code Structure.findValidGenerationPoint}
 * takes the best of them (VillageFit_StructureMixin).
 */
public final class VillageFit {
    /** How far over the ground, and how far under it (blocks) a house's floor may lie, and on how much of it. */
    private static final int OVER = 4, INTO = 6;
    private static final float SOME = 0.12F, MUCH = 0.3F;
    /** How much of a village must fit to be taken at once, and to be taken as the best of the tries. */
    static final float WELL = 0.85F, ENOUGH = 0.55F;
    /** How far (chunks) other structures on the ground keep from where a village may stand. */
    private static final int AWAY = 9;
    /** How far (chunks) villages keep from each other: the largest reach out some seven. */
    private static final int APART = 14;
    /** FTF's village search: a place needs this many pieces. */
    private static final int FTF_MIN_PIECES = 2;
    /** A piece that is no house (a street): it follows the ground. */
    static final int NOT_A_HOUSE = Integer.MIN_VALUE;

    /** The world whose chunk is being given its structures on this thread (VillageFit_ChunkGeneratorMixin). */
    private static final ThreadLocal<World> WORLD = new ThreadLocal<>();
    /** The village FTF is looking a place for on this thread (VillageFit_StructureMixin). */
    private static final ThreadLocal<Search> SEARCH = new ThreadLocal<>();

    private record World(ChunkGeneratorStructureState state, BiomeSource biomes, GeneratorContext context) {
    }

    /** The land's height (top block) at a column. */
    @FunctionalInterface
    interface Ground {
        int at(int x, int z);
    }

    private VillageFit() {
    }

    // ---- the game's side -------------------------------------------------------------------------------------------------------

    /** The FTF land of a world's structures, or null where FTF doesn't make it. */
    public static GeneratorContext land(RandomState randomState) {
        return (Object) randomState instanceof FTFRandomState state && state.isTerraForged() ? state.generatorContext() : null;
    }

    /**
     * The placing of a chunk's structures begins (ChunkGenerator.createStructures): the world is known on this thread till leave.
     * Null where the world has VILLAGE_FIT off or isn't FTF's.
     */
    public static Object enter(ChunkGeneratorStructureState state, BiomeSource biomes) {
        GeneratorContext context = ServerExtras.on(addterrain.Feature.VILLAGE_FIT) ? land(state.randomState()) : null;
        if (context == null) {
            return null;
        }
        Scope scope = new Scope(WORLD.get());
        WORLD.set(new World(state, biomes, context));
        return scope;
    }

    public static void leave(Object scope) {
        World outer = ((Scope) scope).outer;
        if (outer == null) {
            WORLD.remove();
        } else {
            WORLD.set(outer);
        }
    }

    private record Scope(World outer) {
    }

    /** The search FTF makes for a village, while a structure looks for its place (Structure.findValidGenerationPoint, asked by the making of chunks and by /locate); null for any other. */
    public static Search begin(Structure structure, ChunkGenerator generator, RandomState randomState) {
        if (!ServerExtras.on(addterrain.Feature.VILLAGE_FIT) || !(generator instanceof TerraForgedChunkGenerator ftf)) {
            return null;
        }
        GeneratorContext context = land(randomState);
        if (context == null || ftf.activeStructurePlan().adaptation(structure) != WorldgenPlans.StructureAdaptation.VILLAGE) {
            return null;
        }
        Search search = new Search(context, SEARCH.get());
        SEARCH.set(search);
        return search;
    }

    public static void end(Search search) {
        if (search.outer == null) {
            SEARCH.remove();
        } else {
            SEARCH.set(search.outer);
        }
    }

    /** The best place FTF tried for the village, when it took none of them and enough of the best fits; else null. */
    public static Structure.GenerationStub fallback(Search search) {
        return search.where == null ? null : search.choice.fallback();
    }

    /** One village's search: the best of the places FTF tried. */
    public static final class Search {
        final GeneratorContext context;
        final Search outer;
        final Choice<Structure.GenerationStub> choice = new Choice<>();
        Structure.GenerationContext where;

        /** The structure's context FTF tried its places in. */
        public Structure.GenerationContext where() {
            return this.where;
        }

        Search(GeneratorContext context, Search outer) {
            this.context = context;
            this.outer = outer;
        }
    }

    /**
     * A place FTF's village search found (JigsawPlacement.addPieces returned it): what FTF gets back. The pieces are made here once,
     * at the moment FTF would make them, so the village and FTF's further tries come out as they would without us.
     */
    /** Whether FTF is looking for a village's place on this thread. */
    public static boolean searching() {
        return SEARCH.get() != null;
    }

    public static Optional<Structure.GenerationStub> place(Structure.GenerationContext where, Optional<Structure.GenerationStub> found,
                                                    java.util.function.Consumer<Optional<Structure.GenerationStub>> answer) {
        Search search = SEARCH.get();
        if (search == null || found.isEmpty()) {
            return found;
        }
        Structure.GenerationStub stub = found.get();
        StructurePiecesBuilder pieces = stub.getPiecesBuilder();
        Optional<Structure.GenerationStub> whole = Optional.of(new Structure.GenerationStub(stub.position(), Either.right(pieces)));
        // from here on FTF gets the very pieces it would have made, whatever happens below
        answer.accept(whole);
        // FTF leaves a place with too few pieces, or with a piece over a river: given back whole, it does so
        if (pieces.build().pieces().size() < FTF_MIN_PIECES || overRiver(pieces, search.context)) {
            return whole;
        }
        Fitted fitted = fit(pieces, search.context);
        Structure.GenerationStub placed = new Structure.GenerationStub(stub.position(), Either.right(fitted.pieces()));
        search.where = where;
        // one that fits well is FTF's; one that does not is hidden from it, so it tries the next place
        return search.choice.offer(placed, fitted.fits()) ? Optional.of(placed) : Optional.empty();
    }

    /** The village fitted, with the houses that fit, and how many of them (0 to 1) do; fits is 0 where its middle does not. */
    record Fitted(StructurePiecesBuilder pieces, float fits) {
    }

    static Fitted fit(StructurePiecesBuilder builder, GeneratorContext context) {
        List<StructurePiece> pieces = builder.build().pieces();
        BoundingBox[] boxes = new BoundingBox[pieces.size()];
        int[] floors = new int[pieces.size()];
        for (int i = 0; i < boxes.length; i++) {
            StructurePiece piece = pieces.get(i);
            boxes[i] = piece.getBoundingBox();
            floors[i] = house(piece) ? boxes[i].minY() + ((PoolElementStructurePiece) piece).getGroundLevelDelta() : NOT_A_HOUSE;
        }
        boolean[] out = leaveOut(boxes, floors, (x, z) -> context.levels.scale(CellSampler.getCachedOrLookup(context.lookup, x, z, false).height));
        float fits = fits(out, floors);
        boolean gone = false;
        for (boolean o : out) {
            gone |= o;
        }
        if (!gone) {
            return new Fitted(builder, fits);
        }
        StructurePiecesBuilder made = new StructurePiecesBuilder();
        for (int i = 0; i < out.length; i++) {
            if (!out[i]) {
                made.addPiece(pieces.get(i));
            }
        }
        return new Fitted(made, fits);
    }

    /** A piece with a floor of one height; streets follow the ground. */
    private static boolean house(StructurePiece piece) {
        return piece instanceof PoolElementStructurePiece pool && pool.getElement().getProjection() == StructureTemplatePool.Projection.RIGID;
    }

    /** FTF's own test of a village's place: any piece over a river (its boxes every 4 blocks and their edges). */
    static boolean overRiver(StructurePiecesBuilder builder, GeneratorContext context) {
        for (StructurePiece piece : builder.build().pieces()) {
            BoundingBox box = piece.getBoundingBox();
            int minX = box.minX(), maxX = box.maxX(), minZ = box.minZ(), maxZ = box.maxZ();
            for (int x = minX; x <= maxX; x += 4) {
                for (int z = minZ; z <= maxZ; z += 4) {
                    if (river(context, x, z)) {
                        return true;
                    }
                }
                if ((maxZ - minZ) % 4 != 0 && river(context, x, maxZ)) {
                    return true;
                }
            }
            if ((maxX - minX) % 4 != 0) {
                for (int z = minZ; z <= maxZ; z += 4) {
                    if (river(context, maxX, z)) {
                        return true;
                    }
                }
                if ((maxZ - minZ) % 4 != 0 && river(context, maxX, maxZ)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean river(GeneratorContext context, int x, int z) {
        return CellSampler.getCachedOrLookup(context.lookup, x, z, false).terrain.isRiver();
    }

    /** Whether a structure on the ground would stand where a village may, or a village where another one does that comes first. */
    public static boolean inVillage(Holder<Structure> structure, int chunkX, int chunkZ) {
        World world = WORLD.get();
        if (world == null || structure.value().step() != GenerationStep.Decoration.SURFACE_STRUCTURES) {
            return false;
        }
        boolean village = structure.is(StructureTags.VILLAGE);
        int away = village ? APART : AWAY;
        long seed = world.state.getLevelSeed();
        for (Holder<StructureSet> set : world.state.possibleStructureSets()) {
            if (!(set.value().placement() instanceof RandomSpreadStructurePlacement spread) || set.value().structures().isEmpty()
                || !set.value().structures().stream().allMatch(entry -> entry.structure().is(StructureTags.VILLAGE))) {
                continue;
            }
            int side = spread.spacing(), x0 = Math.floorDiv(chunkX - away, side), z0 = Math.floorDiv(chunkZ - away, side);
            for (int rx = x0; rx * side <= chunkX + away; rx++) {
                for (int rz = z0; rz * side <= chunkZ + away; rz++) {
                    ChunkPos at = spread.getPotentialStructureChunk(seed, rx * side, rz * side);
                    if (Math.abs(at.x - chunkX) > away || Math.abs(at.z - chunkZ) > away || at.x == chunkX && at.z == chunkZ
                        || village && turn(seed, at.x, at.z) >= turn(seed, chunkX, chunkZ)) {
                        continue;
                    }
                    if (grows(world, set.value(), at)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Whether a village of the set can stand in the biomes there (it looks for its place up to two chunks off). */
    private static boolean grows(World world, StructureSet set, ChunkPos at) {
        for (int k = 0; k < 5; k++) {
            int x = at.getMiddleBlockX() + (k == 1 ? 30 : k == 2 ? -30 : 0), z = at.getMiddleBlockZ() + (k == 3 ? 30 : k == 4 ? -30 : 0);
            Cell cell = CellSampler.getCachedOrLookup(world.context.lookup, x, z, false);
            if (cell.terrain.isRiver() || cell.height <= world.context.levels.water) {
                continue;
            }
            Holder<Biome> biome = world.biomes.getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(world.context.levels.scale(cell.height)),
                QuartPos.fromBlock(z), world.state.randomState().sampler());
            for (StructureSet.StructureSelectionEntry entry : set.structures()) {
                if (entry.structure().value().biomes().contains(biome)) {
                    return true;
                }
            }
        }
        return false;
    }

    // ---- the rules (no game needed) --------------------------------------------------------------------------------------------

    /**
     * Which pieces of a village are left out: a house (floors[i] its floor; NOT_A_HOUSE for a street) that does not stand on the
     * ground, and every house built onto one that goes. Piece 0 is the village's middle.
     */
    static boolean[] leaveOut(BoundingBox[] boxes, int[] floors, Ground ground) {
        boolean[] out = new boolean[boxes.length];
        for (int i = 0; i < out.length; i++) {
            if (floors[i] != NOT_A_HOUSE) {
                out[i] = !stands(boxes[i], floors[i], ground);
            }
        }
        if (out.length == 0 || out[0]) {
            return out;
        }
        // what is built onto a house that goes, goes with it
        for (boolean more = true; more; ) {
            more = false;
            for (int i = 1; i < out.length; i++) {
                for (int k = 1; !out[i] && k < out.length && floors[i] != NOT_A_HOUSE; k++) {
                    if (out[k] && onto(boxes[i], boxes[k])) {
                        out[i] = more = true;
                    }
                }
            }
        }
        return out;
    }

    /** How much of a village fits (0 to 1): the share of its houses kept; 0 where its middle goes. */
    static float fits(boolean[] out, int[] floors) {
        int houses = 0, gone = 0;
        for (int i = 0; i < out.length; i++) {
            if (floors[i] != NOT_A_HOUSE) {
                houses++;
                gone += out[i] ? 1 : 0;
            }
        }
        if (houses == 0) {
            return 1.0F;
        }
        if (out[0]) {
            return 0.0F;
        }
        return 1.0F - gone / (float) houses;
    }

    /** Whether one box reaches into the other by more than its edge. */
    private static boolean onto(BoundingBox a, BoundingBox b) {
        return a.minX() < b.maxX() && b.minX() < a.maxX() && a.minZ() < b.maxZ() && b.minZ() < a.maxZ() && a.minY() <= b.maxY()
            && b.minY() <= a.maxY();
    }

    /** Whether a house with its floor at floor stands on the ground: over it or buried in it on too little of its box. */
    static boolean stands(BoundingBox box, int floor, Ground ground) {
        int step = box.getXSpan() < 9 && box.getZSpan() < 9 ? 2 : 3, asked = 0, over = 0, into = 0;
        for (int x = box.minX(); x <= box.maxX(); x += step) {
            for (int z = box.minZ(); z <= box.maxZ(); z += step) {
                int above = floor - 1 - ground.at(x, z);
                asked++;
                over += above > OVER ? 1 : 0;
                into += -above > INTO ? 1 : 0;
            }
        }
        return over <= SOME * asked && into <= MUCH * asked;
    }

    /** Which of two villages too near to each other stays: the same seen from both. */
    static long turn(long seed, int x, int z) {
        long h = seed ^ x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL;
        h = (h ^ h >>> 31) * 0xBF58476D1CE4E5B9L;
        return h ^ h >>> 29;
    }

    /** The places tried for one village: one that fits well is taken at once, else the best if enough of it fits. */
    static final class Choice<T> {
        private T best;
        private float bestFit;
        private boolean taken;

        /** Whether this place is taken at once. */
        boolean offer(T place, float fits) {
            if (fits >= WELL) {
                this.taken = true;
                return true;
            }
            if (fits > this.bestFit) {
                this.bestFit = fits;
                this.best = place;
            }
            return false;
        }

        /** The best of the places not taken, when no place was taken and enough of it fits; else null. */
        T fallback() {
            return !this.taken && this.bestFit >= ENOUGH ? this.best : null;
        }

        T best() {
            return this.best;
        }
    }
}
