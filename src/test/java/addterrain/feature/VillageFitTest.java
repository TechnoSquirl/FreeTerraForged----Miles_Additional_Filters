package addterrain.feature;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;

/** Houses that would hang over a hollow or lie buried are left out of their village; the place is chosen by how many fit. */
class VillageFitTest {
    private static final int FLOOR = 70;
    /** Flat land whose top block is at FLOOR - 1: a floor at FLOOR stands on it. */
    private static final VillageFit.Ground FLAT = (x, z) -> FLOOR - 1;

    @Test
    void houseOnFlatGroundStands() {
        assertTrue(VillageFit.stands(new BoundingBox(0, FLOOR, 0, 8, FLOOR + 6, 8), FLOOR, FLAT));
    }

    @Test
    void houseOverAHollowIsLeftOut() {
        // a hollow 10 blocks deep under the house's whole east half
        VillageFit.Ground hollow = (x, z) -> x >= 104 ? FLOOR - 11 : FLOOR - 1;
        BoundingBox start = new BoundingBox(0, FLOOR, 0, 8, FLOOR + 6, 8);
        BoundingBox house = new BoundingBox(100, FLOOR, 0, 108, FLOOR + 6, 8);
        boolean[] out = VillageFit.leaveOut(new BoundingBox[] {start, house}, new int[] {FLOOR, FLOOR}, hollow);
        assertArrayEquals(new boolean[] {false, true}, out);
        assertEquals(0.5F, VillageFit.fits(out, new int[] {FLOOR, FLOOR}), 1e-6);
    }

    @Test
    void aFewColumnsOverAGapAreAllowed() {
        // one column of the 9 asked is 8 blocks over the land: not over 12%, it stands
        VillageFit.Ground notch = (x, z) -> x == 0 && z == 0 ? FLOOR - 9 : FLOOR - 1;
        assertTrue(VillageFit.stands(new BoundingBox(0, FLOOR, 0, 8, FLOOR + 6, 8), FLOOR, notch));
    }

    @Test
    void buriedHouseIsLeftOut() {
        // the land stands 8 blocks over the floor everywhere: deeper than 6 on more than 30% of it
        VillageFit.Ground hill = (x, z) -> FLOOR + 7;
        assertFalse(VillageFit.stands(new BoundingBox(0, FLOOR, 0, 8, FLOOR + 6, 8), FLOOR, hill));
    }

    @Test
    void whatIsBuiltOntoAHouseThatGoesGoesWithIt() {
        VillageFit.Ground hollow = (x, z) -> x >= 100 && x <= 106 ? FLOOR - 11 : FLOOR - 1;
        BoundingBox start = new BoundingBox(0, FLOOR, 0, 8, FLOOR + 6, 8);
        BoundingBox house = new BoundingBox(100, FLOOR, 0, 108, FLOOR + 6, 8);
        // a porch reaching into the house, its own ground fine
        BoundingBox porch = new BoundingBox(107, FLOOR, 2, 112, FLOOR + 3, 6);
        // a street piece (not rigid) touching the house stays: streets follow the ground
        BoundingBox street = new BoundingBox(107, FLOOR - 1, 0, 120, FLOOR, 8);
        int[] floors = {FLOOR, FLOOR, FLOOR, VillageFit.NOT_A_HOUSE};
        boolean[] out = VillageFit.leaveOut(new BoundingBox[] {start, house, porch, street}, floors, hollow);
        assertArrayEquals(new boolean[] {false, true, true, false}, out);
        assertEquals(1.0F / 3.0F, VillageFit.fits(out, floors), 1e-6);
    }

    @Test
    void aVillageWhoseMiddleHangsDoesNotFitAtAll() {
        VillageFit.Ground hollow = (x, z) -> x <= 8 ? FLOOR - 11 : FLOOR - 1;
        BoundingBox start = new BoundingBox(0, FLOOR, 0, 8, FLOOR + 6, 8);
        BoundingBox house = new BoundingBox(100, FLOOR, 0, 108, FLOOR + 6, 8);
        boolean[] out = VillageFit.leaveOut(new BoundingBox[] {start, house}, new int[] {FLOOR, FLOOR}, hollow);
        assertEquals(0.0F, VillageFit.fits(out, new int[] {FLOOR, FLOOR}), 1e-6);
    }

    @Test
    void streetsOnlyFitWhole() {
        boolean[] out = {false, false};
        assertEquals(1.0F, VillageFit.fits(out, new int[] {VillageFit.NOT_A_HOUSE, VillageFit.NOT_A_HOUSE}), 1e-6);
    }

    @Test
    void ofTwoVillagesTooNearOneStaysSeenFromBoth() {
        long seed = 4413180762110032872L;
        long a = VillageFit.turn(seed, 10, 20), b = VillageFit.turn(seed, 30, 5);
        assertNotEquals(a, b);
        assertEquals(a, VillageFit.turn(seed, 10, 20));
    }

    @Test
    void aPlaceThatFitsWellIsTakenAtOnce() {
        VillageFit.Choice<String> choice = new VillageFit.Choice<>();
        assertTrue(choice.offer("good", 0.9F));
        assertNull(choice.fallback());
    }

    @Test
    void otherwiseTheBestOfTheTriesIfMoreThanHalfFits() {
        VillageFit.Choice<String> choice = new VillageFit.Choice<>();
        assertFalse(choice.offer("some", 0.6F));
        assertFalse(choice.offer("more", 0.7F));
        assertFalse(choice.offer("less", 0.65F));
        assertEquals("more", choice.fallback());

        VillageFit.Choice<String> poor = new VillageFit.Choice<>();
        poor.offer("poor", 0.5F);
        assertNull(poor.fallback());
    }

    @Test
    void noFallbackOnceAPlaceWasTaken() {
        VillageFit.Choice<String> choice = new VillageFit.Choice<>();
        choice.offer("some", 0.7F);
        choice.offer("good", 0.95F);
        assertNull(choice.fallback());
    }
}
