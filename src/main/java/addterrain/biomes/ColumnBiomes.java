package addterrain.biomes;

import java.util.function.IntFunction;
import org.jetbrains.annotations.Nullable;

/**
 * The biomes of one chunk as it is filled. Over the ground every cell of a column has the same one: FreeTerraForged, the Still Life bridge
 * and our own biomes all go by the column there, yet each of some 170 cells to the sky was worked out anew, with its climate, half a
 * chunk's work. Once a column's first cell clear of the ground is known, its topmost is asked too; where the two are the same, the cells
 * between take it. (They lie between them: of entries in a climate table the nearer one's lead grows or shrinks steadily with the height
 * over the ground, so one that is the nearest at both ends is so all the way.) Where they differ, every cell is asked as before.
 */
public final class ColumnBiomes<B> {
    private static final int ALL = 16;
    private final int top;
    private final int[] from = new int[ALL];
    private final Object[] sky = new Object[ALL];
    private final boolean[] asked = new boolean[ALL];
    private int kept;

    /** @param top the highest cell of the world (in fours of blocks) */
    public ColumnBiomes(int top) {
        this.top = top;
        java.util.Arrays.fill(this.from, Integer.MAX_VALUE);
    }

    /** What lies clear of a column's ground, from which cell up (in fours of blocks). */
    public interface Ground {
        int clear();
    }

    /** The biome of a cell: a known one, or as it is worked out (by). */
    @SuppressWarnings("unchecked")
    @Nullable
    public B at(int quartX, int quartY, int quartZ, Ground ground, IntFunction<B> by) {
        int i = (quartX & 3) << 2 | quartZ & 3;
        if (!this.asked[i]) {
            this.asked[i] = true;
            this.from[i] = ground.clear();
        }
        if (quartY < this.from[i] || quartY > this.top) {
            return by.apply(quartY);
        }
        if (this.sky[i] == null) {
            B low = by.apply(quartY), high = quartY == this.top ? low : by.apply(this.top);
            if (low == null || low != high) {
                this.from[i] = Integer.MAX_VALUE;
                return low;
            }
            this.sky[i] = low;
            this.from[i] = quartY;
            return low;
        }
        this.kept++;
        return (B) this.sky[i];
    }

    /** How many cells were not worked out. */
    public int kept() {
        return this.kept;
    }
}
