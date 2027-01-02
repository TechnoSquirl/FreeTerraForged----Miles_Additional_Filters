package addterrain.locate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The locate command's search: rings of squares, nearest first, and where it stops. */
class RingsTest {
   static final int GRID = 100;

   /** Things at fixed places, each in the square it lies in; every square asked is written down. */
   static final class Field implements Rings.Squares<int[]> {
      final List<int[]> things;
      final List<int[]> asked = new ArrayList<>();

      Field(int[]... things) {
         this.things = List.of(things);
      }

      @Override
      public List<int[]> of(int gx, int gz) {
         this.asked.add(new int[] {gx, gz});
         List<int[]> out = new ArrayList<>();
         for (int[] t : this.things) {
            if (Math.floorDiv(t[0], GRID) == gx && Math.floorDiv(t[1], GRID) == gz) {
               out.add(t);
            }
         }
         return out;
      }
   }

   static Rings.Result<int[]> find(Field f, int x, int z, int radius) {
      return Rings.nearest(x, z, GRID, 0, radius, f, t -> t, t -> false, () -> false, () -> 0L, 1L);
   }

   @Test
   @DisplayName("A ring's squares, the one nearest the place first")
   void ringOrder() {
      assertEquals(1, Rings.ring(0, 0, 0, 50, 50, GRID).size());
      List<int[]> one = Rings.ring(0, 0, 1, 95, 50, GRID);
      assertEquals(8, one.size());
      assertArrayEquals(new int[] {1, 0}, one.get(0), "the square beside the place first");
      for (int i = 1; i < one.size(); i++) {
         assertTrue(Rings.nearest(one.get(i)[0], one.get(i)[1], 95, 50, GRID) >= Rings.nearest(one.get(i - 1)[0], one.get(i - 1)[1], 95, 50, GRID));
      }
      assertEquals(16, Rings.ring(0, 0, 2, 0, 0, GRID).size());
   }

   @Test
   @DisplayName("One that does not fit is passed over for the next nearest; where none fits there is none")
   void fitting() {
      Field f = new Field(new int[] {60, 50}, new int[] {90, 50}, new int[] {250, 50});
      java.util.List<Integer> tried = new ArrayList<>();
      Rings.Result<int[]> r = Rings.fitting(skip -> Rings.nearest(50, 50, GRID, 0, 1000, f, t -> t, skip, () -> false, () -> 0L, 1L), t -> {
         tried.add(t[0]);
         return t[0] > 80;
      });
      assertEquals(90, r.found()[0]);
      assertEquals(List.of(60, 90), tried, "only as many tried as needed");
      Rings.Result<int[]> none = Rings.fitting(skip -> Rings.nearest(50, 50, GRID, 0, 1000, f, t -> t, skip, () -> false, () -> 0L, 1L), t -> false);
      assertEquals(Rings.Outcome.NONE_WITHIN, none.outcome());
      assertNull(none.found());
   }

   @Test
   @DisplayName("Ring by ring: every square of a ring before any of the next")
   void searchOrder() {
      Field f = new Field();
      find(f, 50, 50, 350);
      int last = 0;
      for (int[] sq : f.asked) {
         int ring = Math.max(Math.abs(sq[0]), Math.abs(sq[1]));
         assertTrue(ring >= last, "rings in order");
         last = ring;
      }
      assertArrayEquals(new int[] {0, 0}, f.asked.get(0), "its own square first");
   }

   @Test
   @DisplayName("The nearest, even when it lies a ring further out than another")
   void nearestAcrossRings() {
      // the place near the east side of its square: the thing two squares east is nearer than the one a square west
      Field f = new Field(new int[] {-90, 50}, new int[] {210, 50});
      Rings.Result<int[]> r = find(f, 95, 50, 5000);
      assertEquals(Rings.Outcome.FOUND, r.outcome());
      assertArrayEquals(new int[] {210, 50}, r.found());
      assertEquals(115.0, r.distance(), 1.0E-9);
   }

   @Test
   @DisplayName("It stops once no further square can hold anything nearer")
   void stopsEarly() {
      Field f = new Field(new int[] {60, 60});
      Rings.Result<int[]> r = find(f, 50, 50, 100000);
      assertEquals(Rings.Outcome.FOUND, r.outcome());
      for (int[] sq : f.asked) {
         assertTrue(Math.max(Math.abs(sq[0]), Math.abs(sq[1])) <= 1, "no square past the first ring");
      }
   }

   @Test
   @DisplayName("Nothing within the radius: it gives up, having looked only within it")
   void radius() {
      Field f = new Field(new int[] {900, 0});
      Rings.Result<int[]> r = find(f, 50, 50, 500);
      assertEquals(Rings.Outcome.NONE_WITHIN, r.outcome());
      assertNull(r.found());
      for (int[] sq : f.asked) {
         assertTrue(Rings.nearest(sq[0], sq[1], 50, 50, GRID) <= 500, "only squares within the radius are looked at");
      }
      assertTrue(r.squares() <= 13 * 13, "at most the squares round it: " + r.squares());
   }

   @Test
   @DisplayName("Passed-over things are not found; a deadline or a stop ends the search")
   void skipDeadlineStop() {
      Field f = new Field(new int[] {60, 60}, new int[] {350, 50});
      Rings.Result<int[]> r = Rings.nearest(50, 50, GRID, 0, 5000, f, t -> t, t -> t[0] == 60, () -> false, () -> 0L, 1L);
      assertArrayEquals(new int[] {350, 50}, r.found());
      long[] now = {0};
      Rings.Result<int[]> late = Rings.nearest(50, 50, GRID, 0, 5000, new Field(), t -> t, t -> false, () -> false, () -> now[0]++, 5L);
      assertEquals(Rings.Outcome.TIMED_OUT, late.outcome());
      assertTrue(late.squares() <= 6);
      Rings.Result<int[]> stopped = Rings.nearest(50, 50, GRID, 0, 5000, new Field(), t -> t, t -> false, () -> true, () -> 0L, 1L);
      assertEquals(Rings.Outcome.STOPPED, stopped.outcome());
      assertEquals(0, stopped.squares());
   }

   @Test
   @DisplayName("Things may lie a little outside their square (slack): the search goes one ring further for them")
   void slack() {
      // a thing planned in square (3, 0) but lying at x 285 (235 off), nearer than one at x -190 (240 off): the square's own nearest
      // point is 250 off, so without the slack it would be passed over
      Rings.Squares<int[]> s = (gx, gz) -> gx == 3 && gz == 0 ? List.of(new int[] {285, 50}) : gx == -2 && gz == 0 ? List.of(new int[] {-190, 50}) : List.of();
      assertArrayEquals(new int[] {285, 50}, Rings.nearest(50, 50, GRID, 40, 5000, s, t -> t, t -> false, () -> false, () -> 0L, 1L).found());
      assertArrayEquals(new int[] {-190, 50}, Rings.nearest(50, 50, GRID, 0, 5000, s, t -> t, t -> false, () -> false, () -> 0L, 1L).found());
   }

   @Test
   @DisplayName("The command's kinds")
   void words() {
      assertEquals(List.of("arch", "double", "great", "lopsided", "isle", "broken", "cave", "stack", "seacave", "sandbar", "tombolo", "dunes", "tidepools", "chalk", "rockarch", "rockbroken", "rockstack", "rockfallen", "karst"), LocateCommand.words());
      assertEquals(Map.of(), Map.of());
   }
}
