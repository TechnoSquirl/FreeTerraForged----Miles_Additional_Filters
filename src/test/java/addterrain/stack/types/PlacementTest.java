package addterrain.stack.types;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Which terrain type each place gets: rarity rolls per area, sprinkles inside others' areas, point-like types never winning. */
class PlacementTest {
    private static final List<String> ALL = TerrainType.CLIMATES;
    private static final List<String> BOTH = TerrainType.GROUNDS;

    /** Land of blobs of mountains (each blob of a 30-cell grid square one range), climate by bands of 3,000 blocks. */
    static final Placement.Land BLOBS = new Placement.Land() {
        @Override
        public boolean high(int cx, int cz) {
            return Placement.smooth(cx, cz, 9.0F, 5) > 0.62F;
        }

        @Override
        public long range(int cx, int cz) {
            return Placement.key(Math.floorDiv(cx, 30), Math.floorDiv(cz, 30));
        }

        @Override
        public float[] middle(long range) {
            return new float[] {(int)(range >> 32) * 30 + 15, (int)range * 30 + 15};
        }

        @Override
        public int climate(int x, int z) {
            return Math.floorMod(Math.floorDiv(x, 3000), 6);
        }
    };

    private static TerrainTypes types(TerrainType... t) {
        return new TerrainTypes(List.of(t));
    }

    @Test
    @DisplayName("Over 2,000 areas each type wins its rarity's share, within 5%; point-like types never win")
    void rarityShares() {
        TerrainTypes types = types(
            new TerrainType("A", true, 1.0F, 0.0F, ALL, BOTH, false),
            new TerrainType("B", true, 3.0F, 0.0F, ALL, BOTH, false),
            new TerrainType("C", true, 6.0F, 0.0F, ALL, BOTH, false),
            new TerrainType("Off", false, 9.0F, 0.0F, ALL, BOTH, false),
            new TerrainType("Volcanoes", true, 9.0F, 0.5F, ALL, BOTH, true));
        for (int seed : new int[] {1, 42, 987654}) {
            Placement p = new Placement(types, seed, BLOBS);
            int[] won = new int[5];
            for (int i = 0; i < 2000; i++) {
                won[p.winner(Placement.key(i * 7 - 3000, i % 13), i % 6, i % 2)]++;
            }
            assertEquals(0, won[3], "a type switched off never wins");
            assertEquals(0, won[4], "a point-like type never wins an area");
            assertEquals(0.1, won[0] / 2000.0, 0.05, "A's share, seed " + seed);
            assertEquals(0.3, won[1] / 2000.0, 0.05, "B's share, seed " + seed);
            assertEquals(0.6, won[2] / 2000.0, 0.05, "C's share, seed " + seed);
        }
    }

    @Test
    @DisplayName("Only the types that fit an area's climate and ground take part in its roll")
    void onlyFitting() {
        TerrainTypes types = types(
            new TerrainType("Cold mountains", true, 1.0F, 0.0F, List.of("cold_wet"), List.of("mountains"), false),
            new TerrainType("Everywhere", true, 1.0F, 0.0F, ALL, BOTH, false));
        Placement p = new Placement(types, 7, BLOBS);
        for (int i = 0; i < 500; i++) {
            assertEquals(1, p.winner(Placement.key(i, 3), 2, Placement.MOUNTAINS), "temperate: only Everywhere fits");
            assertEquals(1, p.winner(Placement.key(i, 3), 1, Placement.LOWLANDS), "cold lowlands: only Everywhere fits");
        }
        Placement none = new Placement(types(new TerrainType("Cold mountains", true, 1.0F, 0.0F, List.of("cold_wet"), List.of("mountains"), false)), 7, BLOBS);
        assertEquals(-1, none.winner(Placement.key(1, 1), 4, Placement.LOWLANDS), "nothing fits: no type");
    }

    @Test
    @DisplayName("A sprinkle of 0 never appears outside its own areas; other sprinkles do, about as often as they say")
    void sprinkleZero() {
        TerrainTypes types = types(
            new TerrainType("A", true, 1.0F, 0.3F, ALL, BOTH, false),
            new TerrainType("B", true, 1.0F, 0.0F, ALL, BOTH, false),
            new TerrainType("C", true, 1.0F, 0.2F, ALL, BOTH, false));
        Placement p = new Placement(types, 99, BLOBS);
        int bCells = 0, aSprinkled = 0, notA = 0;
        for (int cz = -200; cz < 200; cz++) {
            for (int cx = -200; cx < 200; cx++) {
                int at = p.at(cx, cz), won = p.winnerAt(cx, cz);
                if (at == 1) {
                    bCells++;
                    assertEquals(1, won, "B (sprinkle 0) at " + cx + " " + cz + " in an area won by " + won);
                }
                if (won != 0) {
                    notA++;
                    if (at == 0) {
                        aSprinkled++;
                    }
                }
            }
        }
        assertTrue(bCells > 10000, "B wins areas of its own: " + bCells);
        double share = aSprinkled / (double)notA;
        System.out.printf("A sprinkled into %.1f%% of the cells of areas others won%n", 100 * share);
        assertTrue(share > 0.15 && share < 0.40, "A's sprinkle (0.3) shows in others' areas: " + share);
    }

    @Test
    @DisplayName("Point-like types are only sprinkled, where they fit")
    void points() {
        TerrainTypes types = types(
            new TerrainType("A", true, 1.0F, 0.0F, ALL, BOTH, false),
            new TerrainType("Glaciers", true, 5.0F, 0.5F, List.of("cold_dry", "cold_wet"), BOTH, true));
        Placement p = new Placement(types, 3, BLOBS);
        Set<Integer> climatesWithGlaciers = new HashSet<>();
        int glaciers = 0;
        for (int cz = -100; cz < 100; cz++) {
            for (int cx = -300; cx < 300; cx++) {
                assertEquals(0, p.at(cx, cz), "a point-like type never takes a cell's land");
                if (p.point(cx, cz) == 1) {
                    glaciers++;
                    climatesWithGlaciers.add(p.climate(cx, cz));
                }
            }
        }
        assertTrue(glaciers > 0, "glaciers are sprinkled");
        assertTrue(Set.of(0, 1).containsAll(climatesWithGlaciers), "only in the cold: " + climatesWithGlaciers);
    }

    @Test
    @DisplayName("Lowland regions are a few kilometres across, every one of them whole, the same for the same seed")
    void regions() {
        TerrainTypes types = types(new TerrainType("A", true, 1.0F, 0.1F, ALL, BOTH, false), new TerrainType("B", true, 1.0F, 0.1F, ALL, BOTH, false));
        Placement p = new Placement(types, 5, BLOBS), q = new Placement(types, 5, BLOBS);
        Map<Long, Integer> size = new HashMap<>();
        for (int cz = -150; cz < 150; cz++) {
            for (int cx = -150; cx < 150; cx++) {
                assertEquals(p.at(cx, cz), q.at(cx, cz));
                if (!BLOBS.high(cx, cz)) {
                    size.merge(p.area(cx, cz), 1, Integer::sum);
                }
            }
        }
        double mean = size.values().stream().mapToInt(Integer::intValue).average().orElse(0);
        // whole regions are 40 by 40 cells (2.56 km); those cut by the square's edge or by mountains are smaller
        assertTrue(mean > 300 && mean < 2400, "cells a lowland region: " + mean);
    }
}
