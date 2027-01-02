package addterrain.stack;

import addterrain.arches.Headland;
import addterrain.settings.TerrainExtras;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import etcodehome.freeterraforged.data.worldgen.preset.settings.Preset;
import etcodehome.freeterraforged.world.worldgen.GeneratorContext;
import etcodehome.freeterraforged.world.worldgen.cell.Cell;
import java.io.DataOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * A lab, not a test: the coast of a real world, stage by stage, without the game. COAST_LAB=preset.json;terrain.json;seed;out dir and
 * COAST_AT=name:x:z:r,... write for each place a file of heights over the sea (blocks): raw, after the big pass, after FreeTerraForged's
 * own filters, finished; and a file of the finished blocks (name.vox) with what the sea has worn out of them. A place named find is
 * looked round for headlands instead (r squares): the nearest few of every kind are the places. Skipped otherwise.
 */
class CoastLabTest {
    /** LAB_DROPS=a,b,c+d: the steps of the fine pass at each place with all filters, then without a, without b, without c and d. */
    @Test
    void drops() throws Exception {
        String drops = System.getenv("LAB_DROPS"), spec = System.getenv("COAST_LAB");
        Assumptions.assumeTrue(drops != null && !drops.isBlank() && spec != null);
        String[] p = spec.split(";");
        BigPassTest.world();
        BigPassTest.usePreset(Preset.DIRECT_CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of(p[0])))).getOrThrow());
        FineTiles.BUILD_AHEAD = false;
        for (String drop : ("none," + drops).split(",")) {
            FilterSettings settings = FilterSettings.CODEC.parse(JsonOps.INSTANCE, without(JsonParser.parseString(Files.readString(Path.of(p[1]))), drop)).getOrThrow();
            GeneratorContext ctx = BigPassTest.withBigPass(settings, Long.parseLong(p[2].trim()));
            try {
                for (String place : System.getenv("COAST_AT").split(",")) {
                    String[] q = place.split(":");
                    steps(q[0] + " without " + drop, Terrain.tiles(ctx), ctx.levels.unit, ctx.levels.water, Integer.parseInt(q[1]), Integer.parseInt(q[2]));
                }
            } finally {
                ctx.close();
            }
        }
    }

    @Test
    void lab() throws Exception {
        Assumptions.assumeTrue(System.getenv("LAB_DROPS") == null);
        String spec = System.getenv("COAST_LAB"), at = System.getenv("COAST_AT");
        Assumptions.assumeTrue(spec != null && !spec.isBlank() && at != null);
        String[] p = spec.split(";");
        BigPassTest.world();
        Preset preset = Preset.DIRECT_CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of(p[0])))).getOrThrow();
        FilterSettings settings = FilterSettings.CODEC.parse(JsonOps.INSTANCE, without(JsonParser.parseString(Files.readString(Path.of(p[1]))), System.getenv("LAB_DROP"))).getOrThrow();
        if (System.getenv("LAB_FILL") != null) {
            System.out.println("LAB places given their filters: " + PlaceFilters.fill(settings));
        }
        BigPassTest.usePreset(preset);
        addterrain.feature.ServerExtras.set(new TerrainExtras(java.util.Map.of(addterrain.Feature.SEA_ARCHES, true)));
        GeneratorContext ctx = BigPassTest.withBigPass(settings, Long.parseLong(p[2].trim()));
        try {
            FineTiles.BUILD_AHEAD = false;
            BigPass big = BigPass.of(ctx);
            FineTiles tiles = Terrain.tiles(ctx);
            float unit = ctx.levels.unit, sea = ctx.levels.water;
            java.util.List<String> places = new java.util.ArrayList<>();
            for (String place : at.split(",")) {
                if (place.startsWith("find:")) {
                    places.addAll(find(big, place.split(":")));
                } else {
                    places.add(place);
                }
            }
            if (System.getenv("LAB_TYPES") != null) {
                // for every terrain type a place 640 blocks wide on dry land that is all its own (the highest found)
                java.util.TreeMap<String, String> found = new java.util.TreeMap<>();
                java.util.Map<String, Float> high = new java.util.HashMap<>();
                int far = Integer.parseInt(System.getenv("LAB_TYPES"));
                for (int z = -far; z <= far; z += 5) {
                    for (int x = -far; x <= far; x += 5) {
                        int t = big.placement().at(x, z);
                        if (t < 0 || big.placement().at(x + 5, z) != t || big.placement().at(x - 5, z) != t || big.placement().at(x, z + 5) != t || big.placement().at(x, z - 5) != t) {
                            continue;
                        }
                        Cell c = new Cell();
                        ctx.heightmap.applyTerrain(c, (x << 6) + 32, (z << 6) + 32);
                        String name = settings.typesOrDefault().list.get(t).name;
                        if ((c.height - sea) / unit > high.getOrDefault(name, 40.0F)) {
                            high.put(name, (c.height - sea) / unit);
                            found.put(name, ((x << 6) + 32) + ":" + ((z << 6) + 32) + " " + Math.round(high.get(name)));
                        }
                    }
                }
                found.forEach((name, where) -> System.out.println("LAB type " + name + " at " + where));
            }
            boolean steps = System.getenv("LAB_STEPS") != null;
            if (System.getenv("LAB_SEAMS") != null) {
                for (String s : System.getenv("LAB_SEAMS").split(",")) {
                    int tx = Integer.parseInt(s.split(":")[0]), tz = Integer.parseInt(s.split(":")[1]);
                    seam(tiles, unit, tx, tz, tx + 1, tz);
                    seam(tiles, unit, tx, tz, tx, tz + 1);
                }
            }
            for (String place : places) {
                String[] q = place.split(":");
                if (steps) {
                    steps(q[0], tiles, unit, sea, Integer.parseInt(q[1]), Integer.parseInt(q[2]));
                }
                int cx = Integer.parseInt(q[1]), cz = Integer.parseInt(q[2]), r = Integer.parseInt(q[3]), n = 2 * r;
                float[][] out = new float[4][n * n];
                for (int z = 0; z < n; z++) {
                    for (int x = 0; x < n; x++) {
                        int wx = cx - r + x, wz = cz - r + z, i = z * n + x;
                        Cell c = new Cell();
                        big.raw(c, wx, wz);
                        out[0][i] = (c.height - sea) / unit;
                        Cell b = new Cell();
                        ctx.heightmap.applyTerrain(b, wx, wz);
                        out[1][i] = (b.height - sea) / unit;
                        Cell k = ctx.rawChunkCache.getRawChunk(wx >> 4, wz >> 4)[(wz & 15) * 16 + (wx & 15)];
                        out[2][i] = (k.height - sea) / unit;
                    }
                }
                for (int tz = (cz - r) >> 8; tz <= (cz + r - 1) >> 8; tz++) {
                    for (int tx = (cx - r) >> 8; tx <= (cx + r - 1) >> 8; tx++) {
                        FineTiles.Data d = tiles.tile(tx, tz);
                        for (int z = 0; z < 256; z++) {
                            for (int x = 0; x < 256; x++) {
                                int ox = tx * 256 + x - cx + r, oz = tz * 256 + z - cz + r;
                                if (ox >= 0 && oz >= 0 && ox < n && oz < n) {
                                    out[3][oz * n + ox] = (d.height(x, z) - sea) / unit;
                                }
                            }
                        }
                    }
                }
                Files.createDirectories(Path.of(p[3]));
                try (DataOutputStream o = new DataOutputStream(new java.io.BufferedOutputStream(Files.newOutputStream(Path.of(p[3], q[0] + ".bin"))))) {
                    o.writeInt(n);
                    o.writeInt(cx - r);
                    o.writeInt(cz - r);
                    o.writeInt(out.length);
                    for (float[] f : out) {
                        for (float v : f) {
                            o.writeFloat(v);
                        }
                    }
                }
                carved(big, out[3], cx - r, cz - r, n, ctx.levels.waterY, Path.of(p[3], q[0] + ".vox"));
                reaches(ctx, q[0], cx, cz, r);
                for (SandBar b : big.sandBars().near(cx - r, cz - r, cx + r, cz + r)) {
                    System.out.println("LAB " + q[0] + ": " + b);
                }
                for (Headland h : big.headlands().near(cx - r, cz - r, cx + r, cz + r)) {
                    System.out.println("LAB " + q[0] + ": " + h);
                }
                java.util.TreeMap<String, Integer> types = new java.util.TreeMap<>();
                for (int z = cz - r; z < cz + r; z += 16) {
                    for (int x = cx - r; x < cx + r; x += 16) {
                        int t = big.placement().at(x >> 6, z >> 6);
                        types.merge(t < 0 ? "none" : settings.typesOrDefault().list.get(t).name, 1, Integer::sum);
                    }
                }
                System.out.println("LAB " + q[0] + " terrain types (64ths): " + types);
            }
        } finally {
            addterrain.feature.ServerExtras.clear();
            ctx.close();
        }
    }

    /** FreeTerraForged's planned rivers and lakes round a place: how long, from where to where, how wide. */
    private static void reaches(GeneratorContext ctx, String name, int cx, int cz, int r) {
        Cell c = new Cell();
        ctx.heightmap.applyTerrain(c, cx, cz);
        var graph = ctx.heightmap.continent().getRivermap(c.continentX, c.continentZ).getHydrologyGraph();
        if (graph == null) {
            return;
        }
        var left = java.util.Set.of(TinyStreams.without(graph, ctx.levels.unit, ctx.levels.water).reaches);
        System.out.println("LAB " + name + ": " + left.size() + " of " + graph.reaches.length + " streams left");
        for (var a : graph.reaches) {
            boolean in = false;
            double length = 0.0;
            int n = a.xs.length;
            for (int k = 0; k < n; k++) {
                in |= Math.abs(a.xs[k] - cx) <= r + 16 && Math.abs(a.zs[k] - cz) <= r + 16;
                length += k == 0 ? 0.0 : Math.hypot(a.xs[k] - a.xs[k - 1], a.zs[k] - a.zs[k - 1]);
            }
            if (in && System.getenv("LAB_REACH_POINTS") != null) {
                float u = ctx.levels.unit;
                for (int k = 0; k < n; k += 4) {
                    Cell p = new Cell(), t = new Cell();
                    ctx.heightmap.sampleHydrologyTerrain(p, a.xs[k], a.zs[k], ctx.heightmap.controlPoints().shallowOcean);
                    ctx.heightmap.applyTerrain(t, a.xs[k], a.zs[k]);
                    System.out.printf(java.util.Locale.ROOT, "LAB   at %.0f %.0f water %.1f planned land %.1f, land asked %.1f, terrain %.1f, bed %.1f deep %.1f%n", a.xs[k], a.zs[k], a.waterY[k] / u, a.terrainY[k] / u, p.height / u, t.height / u, a.bedRadius[k], a.bedDepth[k] / u);
                }
            }
            if (in) {
                System.out.printf(java.util.Locale.ROOT, "LAB %s%s reach %d order %d%s%s%s: %.0f long, %d points, from %.0f %.0f water %.1f land %.1f to %.0f %.0f water %.1f land %.1f, bed %.1f to %.1f%n", name, left.contains(a) ? "" : " LEFT OUT", a.id, a.strahlerOrder,
                    a.endorheic ? " endorheic" : "", a.distributary ? " distributary" : "", a.floodplainBraid ? " braid" : "", length, n, a.xs[0], a.zs[0], a.waterY[0], a.terrainY[0], a.xs[n - 1], a.zs[n - 1], a.waterY[n - 1], a.terrainY[n - 1], a.bedRadius[0], a.bedRadius[n - 1]);
                if (System.getenv("LAB_REACH") != null) {
                    // its way: how far along, the place, and in blocks over the sea its water and the land there before rivers
                    StringBuilder b = new StringBuilder();
                    double way = 0.0;
                    for (int k = 0; k < n; k++) {
                        way += k == 0 ? 0.0 : Math.hypot(a.xs[k] - a.xs[k - 1], a.zs[k] - a.zs[k - 1]);
                        if (k % Math.max(1, n / 40) == 0 || k == n - 1) {
                            Cell g = new Cell();
                            ctx.heightmap.applyTerrain(g, a.xs[k], a.zs[k]);
                            b.append(String.format(java.util.Locale.ROOT, " | %.0f: %.0f %.0f water %.0f land %.0f", way, a.xs[k], a.zs[k], (a.waterY[k] - ctx.levels.water) / ctx.levels.unit, (g.height - ctx.levels.water) / ctx.levels.unit));
                        }
                    }
                    System.out.println("LAB " + name + " way of " + a.id + b);
                }
            }
        }
        for (var l : graph.lakes) {
            for (int k = 0; k < l.cellXs.length; k++) {
                if (Math.abs(l.cellXs[k] - cx) <= r + 16 && Math.abs(l.cellZs[k] - cz) <= r + 16) {
                    System.out.printf(java.util.Locale.ROOT, "LAB %s lake %d water %.1f, %d cells, one at %.0f %.0f%n", name, l.id, l.waterY, l.cellXs.length, l.cellXs[k], l.cellZs[k]);
                    break;
                }
            }
        }
    }

    /** How far two neighbouring tiles differ along their common edge after every step of the fine pass (blocks: on average, at most). */
    private static void seam(FineTiles tiles, float unit, int ax, int az, int bx, int bz) {
        java.util.Map<String, float[]> a = SEEN.computeIfAbsent(ax + " " + az, k -> heights(tiles, ax, az)), b = SEEN.computeIfAbsent(bx + " " + bz, k -> heights(tiles, bx, bz));
        int t = FineTiles.TOTAL, e = FineTiles.BORDER;
        for (String step : a.keySet()) {
            double sum = 0, most = 0;
            for (int k = e; k < t - e; k++) {
                // the first column (or row) of the second tile, in both
                int i = bx > ax ? k * t + e + 256 : (e + 256) * t + k, j = bx > ax ? k * t + e : e * t + k;
                double d = Math.abs(a.get(step)[i] - b.get(step)[j]) / unit;
                sum += d;
                most = Math.max(most, d);
            }
            System.out.printf(java.util.Locale.ROOT, "LAB seam %d %d | %d %d %-16s %.2f on average, %.2f at most%n", ax, az, bx, bz, step, sum / 256, most);
        }
    }

    private static final java.util.Map<String, java.util.Map<String, float[]>> SEEN = new java.util.HashMap<>();

    private static java.util.Map<String, float[]> heights(FineTiles tiles, int tx, int tz) {
        java.util.Map<String, float[]> out = new java.util.LinkedHashMap<>();
        FineTiles.LOOK = (step, cells) -> {
            float[] h = new float[cells.length];
            for (int i = 0; i < h.length; i++) {
                h[i] = cells[i].height;
            }
            out.put(step, h);
        };
        try {
            tiles.tile(tx, tz);
        } finally {
            FineTiles.LOOK = null;
        }
        return out;
    }

    /** What every step of the fine pass does to the land round a place: how rough it is (mean step against its four neighbours) and how far it moved. */
    private static void steps(String name, FineTiles tiles, float unit, float sea, int wx, int wz) {
        int tx = wx >> 8, tz = wz >> 8, mx = wx - tx * 256 + FineTiles.BORDER, mz = wz - tz * 256 + FineTiles.BORDER, t = FineTiles.TOTAL, r = 48;
        float[][] last = new float[1][];
        java.util.function.BiConsumer<String, float[]> say = (step, h) -> {
            double rough = 0, moved = 0;
            int k = 0;
            for (int z = Math.max(1, mz - r); z < Math.min(t - 1, mz + r); z++) {
                for (int x = Math.max(1, mx - r); x < Math.min(t - 1, mx + r); x++) {
                    int i = z * t + x;
                    if (h[i] > sea + 4 * unit) {
                        rough += Math.abs(4 * h[i] - h[i - 1] - h[i + 1] - h[i - t] - h[i + t]) / 4 / unit;
                        moved += last[0] == null ? 0 : (h[i] - last[0][i]) / unit;
                        k++;
                    }
                }
            }
            System.out.printf(java.util.Locale.ROOT, "LAB step %s %-40s rough %.3f moved %+.2f%n", name, step, rough / Math.max(1, k), moved / Math.max(1, k));
            last[0] = h.clone();
        };
        FineTiles.LOOK = (step, cells) -> {
            float[] h = new float[cells.length];
            for (int i = 0; i < h.length; i++) {
                h[i] = cells[i].height;
            }
            say.accept(step, h);
        };
        try {
            tiles.tile(tx, tz);
        } finally {
            FineTiles.LOOK = null;
        }
    }

    /** The settings without the filters named (a list of their ids, or null). */
    private static com.google.gson.JsonElement without(com.google.gson.JsonElement e, String names) {
        if (names == null || names.isBlank()) {
            return e;
        }
        java.util.Set<String> gone = java.util.Set.of(names.split("\\+"));
        if (e.isJsonObject()) {
            com.google.gson.JsonObject to = new com.google.gson.JsonObject();
            for (var x : e.getAsJsonObject().entrySet()) {
                if (!gone.contains(x.getKey().substring(x.getKey().lastIndexOf('/') + 1))) {
                    to.add(x.getKey(), without(x.getValue(), names));
                }
            }
            return to;
        }
        if (e.isJsonArray()) {
            com.google.gson.JsonArray to = new com.google.gson.JsonArray();
            for (var x : e.getAsJsonArray()) {
                if (!(x.isJsonPrimitive() && gone.contains(x.getAsString().substring(x.getAsString().lastIndexOf('/') + 1)))) {
                    to.add(without(x, names));
                }
            }
            return to;
        }
        return e;
    }

    /** The nearest headlands round a place, a few of every kind, as places to look at. */
    private static java.util.List<String> find(BigPass big, String[] q) {
        int cx = Integer.parseInt(q[1]), cz = Integer.parseInt(q[2]), r = Integer.parseInt(q[3]), g = addterrain.arches.Headlands.GRID;
        java.util.List<Headland> all = new java.util.ArrayList<>();
        for (int gz = Math.floorDiv(cz, g) - r; gz <= Math.floorDiv(cz, g) + r; gz++) {
            for (int gx = Math.floorDiv(cx, g) - r; gx <= Math.floorDiv(cx, g) + r; gx++) {
                all.addAll(java.util.List.of(big.headlands().square(gx, gz)));
            }
        }
        all.sort(java.util.Comparator.comparingDouble(h -> Math.hypot(h.x - cx, h.z - cz)));
        java.util.Map<String, Integer> count = new java.util.TreeMap<>();
        boolean only = System.getenv("LAB_BARS") != null;
        java.util.List<String> out = new java.util.ArrayList<>();
        for (Headland h : all) {
            String kind = h.openings.length > 1 ? "double" : h.leaning ? "lopsided" : h.kind.name().toLowerCase(java.util.Locale.ROOT);
            int k = count.merge(kind, 1, Integer::sum), most = kind.equals("arch") ? 3 : kind.equals("double") || kind.equals("stack") ? 2 : 1;
            String wanted = System.getenv("LAB_KINDS");
            if (wanted != null ? k <= 4 && wanted.contains(kind) : k <= most && !only) {
                out.add(kind + k + ":" + h.x + ":" + h.z + ":112");
                int[] a = h.lookFrom(1, 45.0), b = h.lookFrom(-1, 45.0);
                Cell c = new Cell(), d = new Cell();
                big.raw(c, a[0], a[1]);
                big.raw(d, b[0], b[1]);
                a = c.height <= d.height ? a : b;
                System.out.println("LAB look " + kind + k + " " + (a[0] - h.x) + " " + (a[1] - h.z) + " " + h);
            }
        }
        java.util.List<Isle> isles = new java.util.ArrayList<>();
        int i0 = Math.max(1, r * g / Isles.GRID);
        for (int gz = Math.floorDiv(cz, Isles.GRID) - i0; gz <= Math.floorDiv(cz, Isles.GRID) + i0; gz++) {
            for (int gx = Math.floorDiv(cx, Isles.GRID) - i0; gx <= Math.floorDiv(cx, Isles.GRID) + i0; gx++) {
                isles.addAll(java.util.List.of(big.isles().square(gx, gz)));
            }
        }
        isles.sort(java.util.Comparator.comparingDouble(i -> Math.hypot(i.x - cx, i.z - cz)));
        java.util.Map<String, Integer> sorts = new java.util.TreeMap<>();
        for (Isle i : isles) {
            String kind = "isle" + i.kind.name().toLowerCase(java.util.Locale.ROOT) + (i.arch == null ? "" : i.arch.leaning ? "lop" : "arch");
            String wanted = System.getenv("LAB_KINDS");
            if (sorts.merge(kind, 1, Integer::sum) <= (kind.endsWith("lop") ? 2 : 1) && (wanted == null || wanted.contains("isle"))) {
                out.add(kind + sorts.get(kind) + ":" + i.x + ":" + i.z + ":" + (i.kind == Isle.Kind.GREAT || i.kind == Isle.Kind.LOW ? 224 : 160));
                System.out.println("LAB isle " + i);
            }
        }
        System.out.println("LAB isles " + sorts + " in " + (2 * i0 + 1) * (2 * i0 + 1) + " squares of " + Isles.GRID + "; turned down " + new java.util.TreeMap<>(Isles.WHY));
        int bars = 0;
        int b0 = Math.max(1, r * g / SandBars.GRID);
        java.util.List<SandBar> sand = new java.util.ArrayList<>();
        for (int gz = Math.floorDiv(cz, SandBars.GRID) - b0; gz <= Math.floorDiv(cz, SandBars.GRID) + b0; gz++) {
            for (int gx = Math.floorDiv(cx, SandBars.GRID) - b0; gx <= Math.floorDiv(cx, SandBars.GRID) + b0; gx++) {
                sand.addAll(java.util.List.of(big.sandBars().square(gx, gz)));
            }
        }
        sand.sort(java.util.Comparator.comparingDouble(b -> Math.hypot(b.middle()[0] - cx, b.middle()[1] - cz)));
        for (SandBar b : System.getenv("LAB_KINDS") != null ? java.util.List.<SandBar>of() : sand) {
            if (++bars <= 2) {
                out.add("tombolo" + bars + ":" + b.middle()[0] + ":" + b.middle()[1] + ":160");
                System.out.println("LAB bar " + b);
            }
        }
        java.util.List<addterrain.arches.SeaCave> caves = new java.util.ArrayList<>();
        int c0 = r * g / addterrain.arches.SeaCaves.GRID;
        for (int gz = Math.floorDiv(cz, addterrain.arches.SeaCaves.GRID) - c0; gz <= Math.floorDiv(cz, addterrain.arches.SeaCaves.GRID) + c0; gz++) {
            for (int gx = Math.floorDiv(cx, addterrain.arches.SeaCaves.GRID) - c0; gx <= Math.floorDiv(cx, addterrain.arches.SeaCaves.GRID) + c0; gx++) {
                caves.addAll(java.util.List.of(big.seaCaves().square(gx, gz)));
            }
        }
        caves.sort(java.util.Comparator.comparingDouble(c -> Math.hypot(c.ox - cx, c.oz - cz)));
        for (int k = 0; k < Math.min(System.getenv("LAB_KINDS") == null || System.getenv("LAB_KINDS").contains("seacave") ? 3 : 0, caves.size()); k++) {
            int[] m = caves.get(k).at(0.0), o = caves.get(k).at(-45.0);
            out.add("seacave" + (k + 1) + ":" + m[0] + ":" + m[1] + ":80");
            System.out.println("LAB look seacave" + (k + 1) + " " + (o[0] - m[0]) + " " + (o[1] - m[1]) + " " + caves.get(k));
        }
        System.out.println("LAB sea caves " + caves.size() + " in " + (2 * c0 + 1) * (2 * c0 + 1) + " squares of " + addterrain.arches.SeaCaves.GRID);
        System.out.println("LAB bars " + bars + " in " + (2 * b0 + 1) * (2 * b0 + 1) + " squares of " + SandBars.GRID);
        System.out.println("LAB found " + count + " in " + (2 * r + 1) * (2 * r + 1) + " squares; turned down " + addterrain.arches.Headlands.turnedDown());
        return out;
    }

    static final int LOW = 24, LEVELS = 128;

    /** The blocks from LOW under the sea's top up, a byte each (0 air, 1 rock, 2 water): carved as the game carves them. */
    private static void carved(BigPass big, float[] done, int x0, int z0, int n, int seaY, Path file) throws java.io.IOException {
        addterrain.arches.ArchFill.Ground ground = (x, z) -> x < x0 || z < z0 || x >= x0 + n || z >= z0 + n ? 4096 : seaY + Math.round(done[(z - z0) * n + x - x0]);
        byte[] vox = new byte[n * n * LEVELS];
        int y0 = seaY - LOW;
        for (int i = 0; i < n * n; i++) {
            int top = seaY + Math.round(done[i]);
            for (int k = 0; k < LEVELS; k++) {
                vox[i * LEVELS + k] = (byte) (y0 + k <= top ? 1 : y0 + k <= seaY ? 2 : 0);
            }
        }
        addterrain.arches.ArchFill.Blocks blocks = new addterrain.arches.ArchFill.Blocks() {
            private int at(int x, int y, int z) {
                return x < x0 || z < z0 || x >= x0 + n || z >= z0 + n || y < y0 || y >= y0 + LEVELS ? -1 : ((z - z0) * n + x - x0) * LEVELS + y - y0;
            }

            @Override
            public boolean solid(int x, int y, int z) {
                int i = this.at(x, y, z);
                return i < 0 ? y <= ground.top(x, z) : vox[i] == 1;
            }

            @Override
            public void fill(int x, int y, int z) {
            }

            @Override
            public void open(int x, int y, int z, boolean underSea) {
                int i = this.at(x, y, z);
                if (i >= 0) {
                    vox[i] = (byte) (underSea ? 2 : 0);
                }
            }
        };
        int cut = 0, loose = 0, thin = 0, under = 0;
        for (int cz = z0 >> 4; cz <= (z0 + n - 1) >> 4; cz++) {
            for (int cx = x0 >> 4; cx <= (x0 + n - 1) >> 4; cx++) {
                int bx = cx << 4, bz = cz << 4;
                int[] a = addterrain.arches.ArchFill.carve(big.headlands().near(bx, bz, bx + 15, bz + 15), bx, bz, -64, 300, seaY + 1, blocks, ground);
                int[] u = addterrain.arches.ArchFill.undercut(big.cliffCoasts(), big::cliffAt, big.headlands().near(bx, bz, bx + 15, bz + 15),
                    big.seaCaves().near(bx, bz, bx + 15, bz + 15), bx, bz, -64, 300, seaY + 1, blocks, ground);
                under += u[0];
                loose += u[1];
                int[] b = addterrain.arches.ArchFill.coast(bx, bz, -64, 300, seaY + 1, blocks, ground,
                    addterrain.arches.ArchFill.opened(big.cliffCoasts(), big::cliffAt, big.headlands().near(bx, bz, bx + 15, bz + 15),
                        big.seaCaves().near(bx, bz, bx + 15, bz + 15), 300, seaY + 1, ground));
                cut += a[0];
                loose += a[1] + b[2];
                thin += b[1];
            }
        }
        int swept = 0;
        for (int cz = (z0 >> 4) + 1; cz < (z0 + n - 1) >> 4; cz++) {
            for (int cx = (x0 >> 4) + 1; cx < (x0 + n - 1) >> 4; cx++) {
                swept += addterrain.arches.ArchFill.sweep(cx << 4, cz << 4, seaY + 1, blocks, ground);
            }
        }
        System.out.println("LAB " + file.getFileName() + ": " + swept + " swept, " + cut + " blocks carved, " + under + " under cliffs, " + loose + " loose, " + thin + " thin");
        Files.write(file, vox);
    }
}
