package addterrain.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The side menu: FTF's own pages in our order, then "Additional Terrain" and "Additional Features". */
class MenuOrderTest {
    private static final List<String> STANDARD = List.of("presets", "world", "surface", "underground", "climate", "terrain", "river",
        "island", "filters", "miscellaneous", "validation", MenuOrder.TERRAIN, MenuOrder.FEATURES);

    private static MenuOrder<String> standard() {
        MenuOrder<String> order = new MenuOrder<>();
        for (MenuOrder.FtfPage p : MenuOrder.FTF_PAGES) {
            order.register(p.id(), p.className());
        }
        order.register(MenuOrder.TERRAIN, "TerrainPage");
        order.register(MenuOrder.FEATURES, "FeaturesPage");
        return order;
    }

    @Test
    void standardOrder() {
        assertEquals(STANDARD, standard().ids(false));
    }

    @Test
    void ftfPagesAreHisClasses() {
        assertEquals(List.of("PresetListPage", "WorldSettingsPage", "SurfaceSettingsPage", "UndergroundSettingsPage", "ClimateSettingsPage",
            "TerrainSettingsPage", "RiverSettingsPage", "IslandSettingsPage", "ErosionFilterSettingsPage", "MiscellaneousPage",
            "PresetValidationPage"), MenuOrder.FTF_PAGES.stream().map(MenuOrder.FtfPage::className).toList());
    }

    @Test
    void recreateHidesPresetList() {
        List<String> ids = standard().ids(true);
        assertFalse(ids.contains("presets"));
        assertEquals(STANDARD.subList(1, STANDARD.size()), ids);
    }

    @Test
    void registerReplacesInPlace() {
        MenuOrder<String> order = standard();
        order.register(MenuOrder.TERRAIN, "Phase2TerrainPage");
        assertEquals(STANDARD, order.ids(false));
        assertEquals("Phase2TerrainPage", order.page(MenuOrder.TERRAIN));
    }

    @Test
    void registerNewGoesLast() {
        MenuOrder<String> order = standard();
        order.register("more", "MorePage");
        List<String> ids = order.ids(false);
        assertEquals("more", ids.get(ids.size() - 1));
        assertEquals(STANDARD.size() + 1, ids.size());
    }

    @Test
    void neighboursFollowTheMenu() {
        MenuOrder<String> order = standard();
        assertEquals(Optional.of("validation"), order.neighbour(MenuOrder.TERRAIN, -1, false));
        assertEquals(Optional.of(MenuOrder.FEATURES), order.neighbour(MenuOrder.TERRAIN, 1, false));
        assertEquals(Optional.of(MenuOrder.TERRAIN), order.neighbour(MenuOrder.FEATURES, -1, false));
        assertTrue(order.neighbour(MenuOrder.FEATURES, 1, false).isEmpty());
        assertTrue(order.neighbour("presets", -1, false).isEmpty());
        assertTrue(order.neighbour("nope", 1, false).isEmpty());
    }

    @Test
    void stripsSettingsFromTitles() {
        assertEquals("World", MenuOrder.shortLabel("World Settings"));
        assertEquals("Climate", MenuOrder.shortLabel("Climate Settings"));
        assertEquals("Welt", MenuOrder.shortLabel("Welt"));
    }
}
