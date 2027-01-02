package addterrain.ftffix;

import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * No band of rock along rivers. The river's biome reaches some blocks over the bank, and Still Life's ground rules have nothing for its
 * river biomes out of the water: the bank was left bare rock, five or six blocks wide (world 60, 114400 -3233). While a chunk's ground
 * is laid, a dry column in a river's biome reads as the nearest land beside it, so the bank takes the blocks of the land round it.
 */
public final class RiverBanks {
    /** How far the land is looked for (blocks): within the chunks the ground may read. */
    static final int FAR = 12;

    private RiverBanks() {
    }

    interface At<B> {
        B at(int x, int z);
    }

    /** What lies at a place, or, where that is a river's, the nearest that is not (the river's where none is near). */
    static <B> B land(At<B> biomes, Predicate<B> river, int x, int z) {
        B here = biomes.at(x, z);
        if (here == null || !river.test(here)) {
            return here;
        }
        for (int far = 2; far <= FAR; far += 2) {
            for (int k = 0; k < 8; k++) {
                int d = k < 4 ? far : Math.max(1, Math.round(far * 0.7071F));
                int dx = k == 0 || k == 4 || k == 5 ? d : k == 1 || k == 6 || k == 7 ? -d : 0, dz = k == 2 || k == 4 || k == 6 ? d : k == 3 || k == 5 || k == 7 ? -d : 0;
                B there = biomes.at(x + dx, z + dz);
                if (there != null && !river.test(there)) {
                    return there;
                }
            }
        }
        return here;
    }

    /** The finished ground round a place. */
    public interface Tops {
        /** Whether water stands there. */
        boolean wet(int x, int z);

        /** The highest block there, the water's where it is wet. */
        int top(int x, int z);
    }

    /** How far from the water a bank reaches, how high over it, and how much the land may rise close behind. */
    private static final int WIDE = 8, HIGH = 4, RISE = 4;
    /** How deep under water is still its edge. */
    private static final int SHALLOW = 5;

    /**
     * Whether ground at a place (its highest block at y) is a low bank by water. What dresses cliffs in rock (Still Life's stone_cliff, and
     * FreeTerraForged's stripping of steep ground) takes the drop into a river's bed for one: all along a river the last blocks of flat land
     * were bare rock, one patch taking the rock on from the next.
     */
    public static boolean low(Tops land, int x, int z, int y) {
        boolean by = false;
        for (int far = 1; far <= WIDE && !by; far++) {
            for (int k = 0; k < 8 && !by; k++) {
                int d = k < 4 ? far : Math.max(1, Math.round(far * 0.7071F));
                int ax = x + (k == 0 || k == 4 || k == 5 ? d : k == 1 || k == 6 || k == 7 ? -d : 0), az = z + (k == 2 || k == 4 || k == 6 ? d : k == 3 || k == 5 || k == 7 ? -d : 0);
                by = land.wet(ax, az) && y - land.top(ax, az) <= HIGH;
            }
        }
        if (!by) {
            return false;
        }
        for (int k = 0; k < 4; k++) {
            if (land.top(x + (k == 0 ? 3 : k == 1 ? -3 : 0), z + (k == 2 ? 3 : k == 3 ? -3 : 0)) > y + RISE) {
                return false;
            }
        }
        return true;
    }

    /** Whether a place is a low bank, or the water's shallow edge beside one: no cliff either way. */
    public static boolean edge(Tops land, int x, int z, int floor) {
        int y = land.top(x, z);
        return land.wet(x, z) ? y - floor <= SHALLOW : low(land, x, z, y);
    }

    /** The ground round a place as it stands while features are placed. */
    public static Tops of(net.minecraft.world.level.WorldGenLevel level) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        return new Tops() {
            @Override
            public boolean wet(int x, int z) {
                return !level.getFluidState(at.set(x, this.top(x, z), z)).isEmpty();
            }

            @Override
            public int top(int x, int z) {
                // (the level gives the first free place over it)
                return level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
            }
        };
    }

    /** The biomes a chunk's ground is laid by. */
    public static BiomeManager of(BiomeManager biomes, ChunkAccess chunk) {
        return new Dry(biomes, chunk);
    }

    private static final class Dry extends BiomeManager {
        private final BiomeManager biomes;
        private final ChunkAccess chunk;
        private final int x0, z0;
        /** For each column: null not looked at, then the biome its bank reads as, or THE_SAME. */
        private final Object[] banks = new Object[256];
        private static final Object THE_SAME = new Object();

        Dry(BiomeManager biomes, ChunkAccess chunk) {
            super((x, y, z) -> chunk.getNoiseBiome(x, y, z), 0L);
            this.biomes = biomes;
            this.chunk = chunk;
            this.x0 = chunk.getPos().getMinBlockX();
            this.z0 = chunk.getPos().getMinBlockZ();
        }

        @Override
        @SuppressWarnings("unchecked")
        public Holder<Biome> getBiome(BlockPos pos) {
            Holder<Biome> here = this.biomes.getBiome(pos);
            int x = pos.getX() - this.x0, z = pos.getZ() - this.z0;
            if (((x | z) & ~15) != 0 || !here.is(BiomeTags.IS_RIVER)) {
                return here;
            }
            Object bank = this.banks[z * 16 + x];
            if (bank == null) {
                int y = this.chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
                BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(pos.getX(), y, pos.getZ());
                boolean wet = !this.chunk.getBlockState(at).getFluidState().isEmpty() || this.chunk.getBlockState(at).is(net.minecraft.tags.BlockTags.ICE);
                Holder<Biome> land = wet ? here : land((bx, bz) -> this.biomes.getBiome(at.set(bx, y, bz)), b -> b.is(BiomeTags.IS_RIVER) || b.is(BiomeTags.IS_OCEAN), pos.getX(), pos.getZ());
                this.banks[z * 16 + x] = bank = wet || land == here ? THE_SAME : land;
            }
            return bank == THE_SAME ? here : (Holder<Biome>) bank;
        }

        @Override
        public Holder<Biome> getNoiseBiomeAtPosition(BlockPos pos) {
            return this.biomes.getNoiseBiomeAtPosition(pos);
        }

        @Override
        public Holder<Biome> getNoiseBiomeAtPosition(double x, double y, double z) {
            return this.biomes.getNoiseBiomeAtPosition(x, y, z);
        }

        @Override
        public Holder<Biome> getNoiseBiomeAtQuart(int x, int y, int z) {
            return this.biomes.getNoiseBiomeAtQuart(x, y, z);
        }

        @Override
        public BiomeManager withDifferentSource(NoiseBiomeSource source) {
            return this.biomes.withDifferentSource(source);
        }
    }
}
