package addterrain.stack.types;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Which terrain type each place has. The land is split into areas: every mountain range is one (MountainRanges), and the low ground
 * into regions a few kilometres across whose borders wind (a jittered grid, its coordinates warped by smooth noise). Each area has
 * one winner, drawn by rarity among the types switched on that fit its climate and ground. Inside an area, patches of about half a
 * kilometre (borders winding too) may each go to another type that fits, by that type's sprinkle. Point-like types never win an area;
 * they are only sprinkled ({@link #point}). Everything is worked out on cells of 64 blocks (MountainRanges.CELL) and is a pure function
 * of the seed, the types and the land.
 */
public final class Placement {
    /** What the placement needs to know of the land, on cells of 64 blocks. */
    public interface Land {
        /** Whether a cell is mountains (part of a range). */
        boolean high(int cellX, int cellZ);

        /** The range a high cell belongs to. */
        long range(int cellX, int cellZ);

        /** The middle of a range (cells), or null where it is not known. */
        float[] middle(long range);

        /** The climate (index into TerrainType.CLIMATES) at a block. */
        int climate(int x, int z);
    }

    /** Cells across a lowland region (2.56 km), and how far (cells) its borders wind. */
    public static final int REGION = 40;
    static final float REGION_WARP = 11.0F;
    /** Cells across a sprinkled patch (512 blocks), and how far its borders wind. */
    public static final int PATCH = 8;
    static final float PATCH_WARP = 3.0F;
    /** Cells across a patch a point-like type may be sprinkled in (256 blocks). */
    public static final int POINT = 4;

    public static final int MOUNTAINS = 0;
    public static final int LOWLANDS = 1;
    private static final long RANGE_TAG = 0x5A5A000000000000L;
    private static final long REGION_TAG = 0x3C3C000000000000L;

    private final List<TerrainType> types;
    private final int seed;
    private final Land land;
    private final ConcurrentHashMap<Long, Integer> cells = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, int[]> areas = new ConcurrentHashMap<>();

    public Placement(TerrainTypes types, int seed, Land land) {
        this.types = types.copy().list;
        this.seed = seed;
        this.land = land;
    }

    public List<TerrainType> types() {
        return this.types;
    }

    public void clear() {
        this.cells.clear();
        this.areas.clear();
    }

    static long key(int x, int z) {
        return (long)x << 32 ^ (long)z & 0xFFFFFFFFL;
    }

    /** The area a cell lies in: its range (mountains) or lowland region, as a key. */
    public long area(int cx, int cz) {
        if (this.land.high(cx, cz)) {
            return this.land.range(cx, cz) ^ RANGE_TAG;
        }
        int[] p = nearest(cx, cz, REGION, REGION_WARP, this.seed + 101);
        return key(p[0], p[1]) ^ REGION_TAG;
    }

    /** The ground (MOUNTAINS or LOWLANDS) of a cell's area. */
    public int ground(int cx, int cz) {
        return this.land.high(cx, cz) ? MOUNTAINS : LOWLANDS;
    }

    /** Winner, climate and ground of the area a cell lies in. */
    private int[] areaOf(int cx, int cz) {
        long area = this.area(cx, cz);
        int[] known = this.areas.get(area);
        if (known != null) {
            return known;
        }
        int ground = this.ground(cx, cz);
        int climate;
        if (ground == MOUNTAINS) {
            float[] mid = this.land.middle(this.land.range(cx, cz));
            climate = mid == null ? this.land.climate(cx * 64 + 32, cz * 64 + 32) : this.land.climate((int)(mid[0] * 64 + 32), (int)(mid[1] * 64 + 32));
        } else {
            int[] p = nearest(cx, cz, REGION, REGION_WARP, this.seed + 101);
            climate = this.land.climate(p[2] * 64 + 32, p[3] * 64 + 32);
        }
        int[] made = {this.winner(area, climate, ground), climate, ground};
        int[] was = this.areas.putIfAbsent(area, made);
        return was != null ? was : made;
    }

    /** The climate (index into TerrainType.CLIMATES) a cell's area is judged by. */
    public int climate(int cx, int cz) {
        return this.areaOf(cx, cz)[1];
    }

    /** The type that won the area a cell lies in, or -1 where none fits. */
    public int winnerAt(int cx, int cz) {
        return this.areaOf(cx, cz)[0];
    }

    /** The type (index into types()) a cell has, the sprinkled ones included, or -1 where none fits. */
    public int at(int cx, int cz) {
        long k = key(cx, cz);
        Integer known = this.cells.get(k);
        if (known != null) {
            return known;
        }
        int[] area = this.areaOf(cx, cz);
        int out = area[0];
        int[] patch = nearest(cx, cz, PATCH, PATCH_WARP, this.seed + 202);
        int sprinkled = this.sprinkle(key(patch[0], patch[1]) ^ this.area(cx, cz), area[1], area[2], out, false);
        if (sprinkled >= 0) {
            out = sprinkled;
        }
        if (this.cells.size() > 1 << 20) {
            this.cells.clear();
        }
        this.cells.put(k, out);
        return out;
    }

    /** The point-like type sprinkled into a cell's patch (POINT cells across), or -1. */
    public int point(int cx, int cz) {
        int[] area = this.areaOf(cx, cz);
        return this.sprinkle(key(Math.floorDiv(cx, POINT), Math.floorDiv(cz, POINT)) * 31 + 7, area[1], area[2], -1, true);
    }

    /** The winner of an area: a roll weighted by rarity among the types that may win it, or -1 where none may. */
    public int winner(long area, int climate, int ground) {
        float total = 0.0F;
        for (TerrainType t : this.types) {
            if (t.wins(climate, ground)) {
                total += t.rarity;
            }
        }
        if (total <= 0.0F) {
            return -1;
        }
        float roll = hash(area, this.seed, 1) * total;
        int last = -1;
        for (int i = 0; i < this.types.size(); i++) {
            TerrainType t = this.types.get(i);
            if (!t.wins(climate, ground)) {
                continue;
            }
            last = i;
            roll -= t.rarity;
            if (roll < 0.0F) {
                return i;
            }
        }
        return last;
    }

    /**
     * The type a patch is sprinkled with, or -1: each type that may be sprinkled there (not the area's own winner) takes it when its own
     * roll falls under its sprinkle; of several, the one furthest under. Point-like types only where points is set, the others otherwise.
     */
    int sprinkle(long patch, int climate, int ground, int winner, boolean points) {
        int best = -1;
        float bestScore = Float.MAX_VALUE;
        for (int i = 0; i < this.types.size(); i++) {
            TerrainType t = this.types.get(i);
            if (i == winner || t.point != points || !t.sprinkles(climate, ground)) {
                continue;
            }
            float u = hash(patch, this.seed + 31 * i, 2);
            if (u < t.sprinkle && u / t.sprinkle < bestScore) {
                bestScore = u / t.sprinkle;
                best = i;
            }
        }
        return best;
    }

    /**
     * The point of a jittered grid (size cells apart) nearest to a cell whose coordinates are warped by smooth noise (up to warp cells):
     * {grid x, grid z, point's cell x, point's cell z}.
     */
    static int[] nearest(int cx, int cz, int size, float warp, int seed) {
        float wx = cx + warp * (2.0F * smooth(cx, cz, size * 0.45F, seed) - 1.0F);
        float wz = cz + warp * (2.0F * smooth(cx, cz, size * 0.45F, seed + 1) - 1.0F);
        int gx = Math.floorDiv((int)Math.floor(wx), size), gz = Math.floorDiv((int)Math.floor(wz), size);
        float best = Float.MAX_VALUE;
        int[] out = new int[4];
        for (int j = gz - 1; j <= gz + 1; j++) {
            for (int i = gx - 1; i <= gx + 1; i++) {
                float px = (i + 0.15F + 0.7F * hash(key(i, j), seed, 3)) * size, pz = (j + 0.15F + 0.7F * hash(key(i, j), seed, 4)) * size;
                float d = (px - wx) * (px - wx) + (pz - wz) * (pz - wz);
                if (d < best) {
                    best = d;
                    out[0] = i;
                    out[1] = j;
                    out[2] = (int)Math.floor(px);
                    out[3] = (int)Math.floor(pz);
                }
            }
        }
        return out;
    }

    /** Smooth value noise, 0 to 1, with features about `scale` cells across (two octaves). */
    static float smooth(int x, int z, float scale, int seed) {
        return 0.7F * value(x / scale, z / scale, seed) + 0.3F * value(x / (scale * 0.4F), z / (scale * 0.4F), seed + 17);
    }

    private static float value(float x, float z, int seed) {
        int ix = (int)Math.floor(x), iz = (int)Math.floor(z);
        float fx = x - ix, fz = z - iz;
        fx = fx * fx * (3.0F - 2.0F * fx);
        fz = fz * fz * (3.0F - 2.0F * fz);
        float a = hash(key(ix, iz), seed, 5), b = hash(key(ix + 1, iz), seed, 5), c = hash(key(ix, iz + 1), seed, 5), d = hash(key(ix + 1, iz + 1), seed, 5);
        return (a + (b - a) * fx) * (1.0F - fz) + (c + (d - c) * fx) * fz;
    }

    /** 0 (inclusive) to 1 (exclusive), well mixed. */
    static float hash(long k, int seed, int which) {
        long h = k * 0x9E3779B97F4A7C15L + seed * 0xC2B2AE3D27D4EB4FL + which * 0x165667B19E3779F9L;
        h = (h ^ (h >>> 33)) * 0xFF51AFD7ED558CCDL;
        h = (h ^ (h >>> 33)) * 0xC4CEB9FE1A85EC53L;
        h ^= h >>> 33;
        return (h >>> 40) / (float)(1L << 24);
    }
}
