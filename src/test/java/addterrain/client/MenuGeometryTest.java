package addterrain.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import addterrain.client.MenuGeometry.Block;
import addterrain.client.MenuGeometry.Rect;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The customizer's layout: side menu, settings list, and FTF's two previews stacked on the right. */
class MenuGeometryTest {
    /** Common GUI-scaled screen sizes (1080p at scales 4, 3, 2; 1366x768 at 3; 720p at 3, 2) and the smallest. */
    private static final int[][] SIZES = {{480, 270}, {640, 360}, {960, 540}, {455, 256}, {427, 240}, {640, 360}, {1280, 720}, {320, 240}};
    /** The widest label ("> Additional Features") in the vanilla font, about. */
    private static final int WIDEST = 104;

    private static List<Rect> parts(MenuGeometry g) {
        List<Rect> all = new ArrayList<>();
        all.add(g.menu());
        all.add(g.list());
        for (Block b : List.of(g.map(), g.view())) {
            all.add(b.field());
            all.add(b.button());
            all.add(b.zoom());
            all.add(b.mode());
            all.add(b.preview());
            all.add(b.legend());
        }
        return all;
    }

    @Test
    void nothingOverlapsAndAllFits() {
        for (int[] s : SIZES) {
            MenuGeometry g = MenuGeometry.of(s[0], s[1], MenuGeometry.menuWidth(WIDEST, s[0]), 13);
            List<Rect> all = parts(g);
            String at = s[0] + "x" + s[1];
            for (Rect r : all) {
                assertTrue(r.x() >= 0 && r.right() <= s[0], at + " inside across: " + r);
                assertTrue(r.y() >= 0 && r.bottom() <= s[1] - MenuGeometry.BOTTOM_MARGIN, at + " inside down: " + r);
                assertTrue(r.w() > 0 && r.h() > 0, at + " not empty: " + r);
            }
            for (int i = 0; i < all.size(); i++) {
                for (int j = i + 1; j < all.size(); j++) {
                    assertFalse(all.get(i).overlaps(all.get(j)), at + ": " + all.get(i) + " overlaps " + all.get(j));
                }
            }
        }
    }

    @Test
    void previewsStackedOnTheRight() {
        for (int[] s : SIZES) {
            MenuGeometry g = MenuGeometry.of(s[0], s[1], MenuGeometry.menuWidth(WIDEST, s[0]), 13);
            Rect map = g.map().preview();
            Rect view = g.view().preview();
            String at = s[0] + "x" + s[1];
            assertEquals(map.w(), map.h(), at + " square");
            assertEquals(map.w(), view.w(), at + " same size");
            assertEquals(view.w(), view.h(), at + " square");
            assertEquals(map.x(), view.x(), at + " one above the other");
            assertTrue(view.y() > map.bottom(), at + " the 2D map on top");
            assertTrue(map.x() > g.list().right(), at + " right of the settings");
            assertTrue(map.w() >= 48, at + " big enough to see: " + map.w());
        }
    }

    @Test
    void controlsUnderTheMenuWhereThereIsRoom() {
        // the user's screen (1920x1080 at GUI scale 2): the previews' controls in the free room under the page menu, the previews alone
        // on the right and bigger
        MenuGeometry g = MenuGeometry.of(960, 540, MenuGeometry.menuWidth(WIDEST, 960), 13);
        for (Block b : List.of(g.map(), g.view())) {
            for (MenuGeometry.Rect r : List.of(b.field(), b.button(), b.zoom(), b.mode())) {
                assertTrue(r.x() >= g.menu().x() && r.right() <= g.menu().right(), "in the menu's column: " + r);
                assertTrue(r.y() > g.menu().bottom(), "under the menu: " + r);
            }
        }
        assertTrue(g.view().field().y() > g.map().mode().bottom(), "the map's controls first, then the view's");
        assertTrue(g.map().preview().w() >= 200, "big previews (as tall as the screen lets them): " + g.map().preview().w());
        // too little room under the menu: the controls stay by the previews
        MenuGeometry small = MenuGeometry.of(640, 360, MenuGeometry.menuWidth(WIDEST, 640), 13);
        assertTrue(small.map().zoom().x() > small.list().right(), "by the previews on a small screen");
    }

    @Test
    void usesTheRoomOnCommonScreens() {
        assertTrue(MenuGeometry.of(480, 270, MenuGeometry.menuWidth(WIDEST, 480), 13).map().preview().w() >= 70);
        assertTrue(MenuGeometry.of(640, 360, MenuGeometry.menuWidth(WIDEST, 640), 13).map().preview().w() >= 110);
        assertTrue(MenuGeometry.of(960, 540, MenuGeometry.menuWidth(WIDEST, 960), 13).map().preview().w() >= 190);
        assertTrue(MenuGeometry.of(640, 360, MenuGeometry.menuWidth(WIDEST, 640), 13).list().w() >= 200);
    }

    @Test
    void menuAsTheForkHadIt() {
        assertEquals(70, MenuGeometry.menuWidth(20, 640));
        assertEquals(104 + 16, MenuGeometry.menuWidth(104, 960));
        assertEquals(80, MenuGeometry.menuWidth(104, 480));
        assertEquals(10 + 80 + 8, MenuGeometry.contentLeft(80));
        MenuGeometry g = MenuGeometry.of(480, 270, 80, 13);
        assertEquals(10, g.menu().x());
        assertEquals(30, g.menu().y());
        assertEquals(MenuGeometry.contentLeft(80), g.list().x());
        assertEquals(30, g.list().y());
        int button = MenuGeometry.menuButtonHeight(270, 13);
        assertTrue(button >= 12 && button <= 20);
        assertEquals(13 * (button + 2) - 2, g.menu().h());
    }
}
