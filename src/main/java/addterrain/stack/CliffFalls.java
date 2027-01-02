package addterrain.stack;

import addterrain.arches.ArchNoise;
import etcodehome.freeterraforged.data.worldgen.preset.settings.RiverSettings;
import etcodehome.freeterraforged.world.worldgen.cell.heightmap.Heightmap;
import etcodehome.freeterraforged.world.worldgen.cell.rivermap.voronoi.HydrologyGraph;
import etcodehome.freeterraforged.world.worldgen.cell.rivermap.voronoi.VoronoiRiverCarver;
import etcodehome.freeterraforged.world.worldgen.glacier.Extra;
import etcodehome.freeterraforged.world.worldgen.glacier.OpenSea;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Streams that fall into the sea off our cliffs. FreeTerraForged lays a stream down a tall cliff where it finds one in the land at large
 * (TallFalls); the cliffs the sea has cut are lower than it asks for, and it does not know of them. Here it is shown some of them, and lays
 * the streams as its own: the brook over the land, the lip, the fall, the pool.
 */
public final class CliffFalls {
    /** The lowest fall (blocks), how far two lie apart, how far apart cliffs are tried and how many at most, and the squares they are looked for in. */
    private static final float LEAST = 11.0F;
    private static final double APART = 1100.0, TRIED = 300.0;
    private static final int TRIES = 28, LOOK = 48;

    record Spot(float x, float z, float dirX, float dirZ, float drop) {
    }

    private CliffFalls() {
    }

    /** FreeTerraForged's own works for them, none of them open to others. */
    private record Works(Constructor<?> falls, Constructor<?> cliff, Method lip, Method stream, Method copy) {
        private static final Works FOUND = find();

        private static Works find() {
            try {
                Class<?> falls = Class.forName("etcodehome.freeterraforged.world.worldgen.glacier.TallFalls", false, CliffFalls.class.getClassLoader());
                Class<?> cliff = Class.forName("etcodehome.freeterraforged.world.worldgen.glacier.TallFalls$Cliff", false, CliffFalls.class.getClassLoader());
                Constructor<?> f = falls.getDeclaredConstructor(Heightmap.class, int.class, int.class, OpenSea.class, VoronoiRiverCarver.class, float.class);
                Constructor<?> c = cliff.getDeclaredConstructor(float.class, float.class, float.class, float.class, float.class);
                Method lip = falls.getDeclaredMethod("lip", cliff), stream = falls.getDeclaredMethod("stream", cliff, HydrologyGraph.class, RiverSettings.class, long.class);
                Method copy = Extra.class.getDeclaredMethod("copy", HydrologyGraph.RiverReach.class, int.class);
                f.setAccessible(true);
                c.setAccessible(true);
                lip.setAccessible(true);
                stream.setAccessible(true);
                copy.setAccessible(true);
                return new Works(f, c, lip, stream, copy);
            } catch (ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
    }

    static boolean works() {
        return Works.FOUND != null;
    }

    /** The plan with streams off some of our sea cliffs; the same one where none is laid. */
    public static HydrologyGraph add(HydrologyGraph graph, Heightmap land, RiverSettings settings, long seed, int x, int z, BigPass big, float much) throws ReflectiveOperationException {
        if (Works.FOUND == null || much <= 0.0F || big == null || big.shore() == null || settings == null || settings.waterfalls == null || !settings.waterfalls.enabled) {
            return graph;
        }
        List<Spot> tried = spread(cliffs(graph, land, big), seed, much);
        OpenSea open = new OpenSea(land, land.levels().water, true);
        VoronoiRiverCarver carver = new VoronoiRiverCarver(graph, land.levels(), settings, seed);
        List<HydrologyGraph.RiverReach> all = new ArrayList<>(Arrays.asList(graph.reaches));
        int id = all.stream().mapToInt(r -> r.id + 1).max().orElse(0);
        List<Spot> taken = new ArrayList<>();
        for (Spot s : tried) {
            if (near(taken, s, APART / Math.sqrt(much))) {
                continue;
            }
            Object falls = Works.FOUND.falls.newInstance(land, x, z, open, carver, LEAST), lip = Works.FOUND.lip.invoke(falls, Works.FOUND.cliff.newInstance(s.x, s.z, s.dirX, s.dirZ, s.drop));
            Object stream = lip == null ? null : Works.FOUND.stream.invoke(falls, lip, graph, settings, seed);
            if (stream != null) {
                all.add((HydrologyGraph.RiverReach) Works.FOUND.copy.invoke(null, stream, id++));
                taken.add(s);
            }
        }
        if (taken.isEmpty()) {
            return graph;
        }
        for (Spot s : taken) {
            addterrain.AdditionalTerrain.LOG.info("Additional Terrain: a stream falls into the sea at {} {}, {} blocks", Math.round(s.x), Math.round(s.z), Math.round(s.drop));
        }
        return new HydrologyGraph(graph.domainMinX, graph.domainMinZ, graph.domainMaxX, graph.domainMaxZ, all.toArray(new HydrologyGraph.RiverReach[0]), graph.lakes, graph.deltas, graph.floodplains, graph.stats);
    }

    /** The cliffs of ours over a region that stand high enough at the sea, away from its rivers. */
    private static List<Spot> cliffs(HydrologyGraph graph, Heightmap land, BigPass big) {
        List<Spot> found = new ArrayList<>();
        for (int z = graph.domainMinZ; z < graph.domainMaxZ; z += LOOK) {
            for (int x = graph.domainMinX; x < graph.domainMaxX; x += LOOK) {
                float d = big.shore().distance(x, z);
                if (d < 2.0F || d > 50.0F || big.standsInSea(x, z)) {
                    continue;
                }
                CoastCliffs.Place p = big.cliffAt(x, z);
                if (p == null || p.high() < LEAST + 3.0) {
                    continue;
                }
                float dx = big.shore().distance(x - 12, z) - big.shore().distance(x + 12, z), dz = big.shore().distance(x, z - 12) - big.shore().distance(x, z + 12), far = (float) Math.hypot(dx, dz);
                if (far > 4.0F && !river(graph, x, z)) {
                    found.add(new Spot(x, z, dx / far, dz / far, (float) p.high()));
                }
            }
        }
        return found;
    }

    private static boolean river(HydrologyGraph graph, float x, float z) {
        for (HydrologyGraph.RiverReach r : graph.reaches) {
            if (x < r.minX - 90.0F || x > r.maxX + 90.0F || z < r.minZ - 90.0F || z > r.maxZ + 90.0F) {
                continue;
            }
            for (int i = 0; i < r.xs.length; i++) {
                if (Math.hypot(r.xs[i] - x, r.zs[i] - z) < 90.0) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Those to try: the higher and the luckier first, spread out, more for more. */
    static List<Spot> spread(List<Spot> all, long seed, float much) {
        List<Spot> by = new ArrayList<>(all), look = new ArrayList<>();
        by.sort(Comparator.comparingDouble(s -> -s.drop * (0.6 + 0.8 * ArchNoise.unit(seed + 77, Math.round(s.x), Math.round(s.z)))));
        int most = Math.round(TRIES * much);
        for (Spot s : by) {
            if (look.size() < most && !near(look, s, TRIED)) {
                look.add(s);
            }
        }
        return look;
    }

    private static boolean near(List<Spot> all, Spot s, double apart) {
        for (Spot o : all) {
            if (Math.hypot(o.x - s.x, o.z - s.z) < apart) {
                return true;
            }
        }
        return false;
    }
}
