package addterrain.stack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ShoreTest {
    /** The shore along x = 0.3 z: land to the west up to 60 high, the sea floor falling away fast to 45 deep. */
    static float land(double x, double z) {
        double e = x - 0.3 * z;
        return (float) (e < 0 ? Math.min(60, -0.7 * e) : -Math.min(45, 0.5 * e));
    }

    static float out(double x, double z) {
        return (float) ((x - 0.3 * z) / Math.hypot(1, 0.3));
    }

    @Test
    @DisplayName("The distance from the shore runs evenly, and is the same whichever place is asked first")
    void distance() {
        Shore a = new Shore(ShoreTest::land, (x, z) -> 1), b = new Shore(ShoreTest::land, (x, z) -> 1);
        b.distance(900, -900);
        for (int z = -400; z < 400; z += 37) {
            for (int x = -250; x < 250; x += 13) {
                float d = a.distance(x, z), want = -out(x, z);
                assertEquals(d, b.distance(x, z), 0.0F);
                assertTrue(Math.abs(d - want) < 6 + 0.13 * Math.abs(want), x + " " + z + ": " + d + " for " + want);
                assertTrue(Math.abs(a.distance(x + 1, z) - d) < 1.6, "jumps at " + x + " " + z);
            }
        }
    }

    @Test
    @DisplayName("Read smoothly it has no kinks along the lines of its grid: they showed as straight lines on the sea floor (world 69, 95226 232)")
    void noLines() {
        // a coast that winds
        Shore.Land winding = (x, z) -> land(x + 30.0 * Math.sin(z / 40.0), z + 25.0 * Math.sin(x / 33.0));
        Shore s = new Shore(winding, (x, z) -> 1, 13.0, 46.0, 3.0F).smooth();
        double most = 0.0;
        for (int z = -300; z < 300; z += 7) {
            for (int x = -250; x < 250; x++) {
                double bend = s.distance(x - 1, z) - 2.0 * s.distance(x, z) + s.distance(x + 1, z);
                most = Math.max(most, Math.abs(bend));
            }
        }
        System.out.printf("smooth distance bends by %.3f a block at most%n", most);
        assertTrue(most < 0.13, "kinks of " + most);
    }

    @Test
    @DisplayName("Over a very deep sea floor too: no pit with an edge where the floor there passes some depth")
    void noPits() {
        // a hole 140 deep 60 out from the shore, its sides sloping 2 a block
        Shore.Land hole = (x, z) -> (float) Math.max(Math.min(land(x, z), 0) + (x < 0.3 * z ? land(x, z) : 0), -999) - (float) Math.max(0, 140 - 2 * Math.hypot(x - 100, z));
        Shore cliff = new Shore(hole, (x, z) -> 1);
        float last = Float.NaN;
        for (int x = 25; x < 180; x++) {
            float was = hole.at(x, 0), now = cliff.shelf(was, x, 0, 5L);
            if (!Float.isNaN(last)) {
                assertTrue(Math.abs(now - last) < 3.0F, "an edge at " + x + ": " + last + " to " + now + ", floor " + was);
            }
            last = now;
        }
    }

    @Test
    @DisplayName("Off cliffs the sea is shallow far out and falls slowly to the deep; off other coasts, on land and in the deep it is as it was")
    void shallows() {
        Shore cliff = new Shore(ShoreTest::land, (x, z) -> 1), beach = new Shore(ShoreTest::land, (x, z) -> 0);
        double near = 0, mid = 0, last = 0;
        int n = 0;
        for (int z = -300; z < 300; z += 11) {
            for (int o = 0; o <= 300; o++) {
                double x = 0.3 * z + o * Math.hypot(1, 0.3);
                float was = land(x, z), now = cliff.shelf(was, x, z, 5L);
                assertEquals(was, beach.shelf(was, x, z, 5L), 0.0F);
                assertTrue(now >= was && now <= Math.max(was, -1.2F), o + " out: " + was + " to " + now);
                if (o > 0) {
                    assertTrue(Math.abs(now - last) < 0.75, "a step at " + o + " out: " + last + " to " + now);
                }
                last = now;
                if (o == 30) {
                    near += now;
                    n++;
                }
                mid += o == 90 ? now : 0;
                if (o > 262) {
                    assertEquals(was, now, 0.0F, "the deep at " + o);
                }
            }
        }
        System.out.printf("sea floor 30 out: %.1f (was %.1f), 90 out: %.1f (was %.1f)%n", near / n, land(31, 0), mid / n, land(94, 0));
        assertTrue(near / n > -5 && mid / n > -11 && mid / n < near / n - 2);
        assertEquals(12.0F, cliff.shelf(12.0F, -17, 0, 5L), 0.0F);
    }
}
