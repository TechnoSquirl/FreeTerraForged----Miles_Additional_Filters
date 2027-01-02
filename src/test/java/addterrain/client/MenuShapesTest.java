package addterrain.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import org.junit.jupiter.api.Test;

/** The create-world hooks' targets as the game and plain FTF have them: a wrong shape made the game refuse the hook once. */
class MenuShapesTest {
    private static Class<?> c(String name) throws Exception {
        return Class.forName(name, false, MenuShapesTest.class.getClassLoader());
    }

    private static Method named(Class<?> owner, String name) {
        for (Method m : owner.getDeclaredMethods()) {
            if (m.getName().equals(name)) {
                return m;
            }
        }
        throw new AssertionError(name + " not found in " + owner.getName());
    }

    @Test
    void createWorldScreen() throws Exception {
        Class<?> screen = c("net.minecraft.client.gui.screens.worldselection.CreateWorldScreen");
        Method fresh = named(screen, "openFresh");
        assertTrue(Modifier.isStatic(fresh.getModifiers()));
        assertEquals(void.class, fresh.getReturnType(), "openFresh returns nothing: a plain callback");
        Method existing = named(screen, "createFromExisting");
        assertTrue(Modifier.isStatic(existing.getModifiers()));
        assertNotEquals(void.class, existing.getReturnType(), "createFromExisting returns the screen: a returnable callback");
        Method apply = screen.getDeclaredMethod("tryApplyNewDataPacks", c("net.minecraft.server.packs.repository.PackRepository"), boolean.class,
            java.util.function.Consumer.class);
        assertEquals(void.class, apply.getReturnType());
    }

    @Test
    void ftfStagesItsPresetPack() throws Exception {
        Method export = c("etcodehome.freeterraforged.data.worldgen.preset.FTFWorldPresetDataPacks").getDeclaredMethod("exportPresetAsDatapack",
            java.nio.file.Path.class, c("etcodehome.freeterraforged.data.worldgen.preset.settings.Preset"), String.class,
            c("net.minecraft.core.HolderLookup$Provider"));
        assertTrue(Modifier.isStatic(export.getModifiers()));
        assertEquals(void.class, export.getReturnType());
    }
}
