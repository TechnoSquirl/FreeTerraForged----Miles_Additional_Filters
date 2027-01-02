package addterrain.guard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import addterrain.Feature;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A feature whose code fails is switched off for the session, and the game goes on. */
class GuardTest {
    @BeforeEach
    void fresh() {
        Guard.resetForTests();
    }

    @Test
    void guardSwitchesFeatureOff() {
        Guard.run(Feature.VILLAGE_FIT, () -> {
            throw new IllegalStateException("FTF changed under us");
        });
        assertFalse(Guard.enabled(Feature.VILLAGE_FIT));
        assertTrue(Guard.enabled(Feature.DEEP_MONUMENTS));
    }

    @Test
    void callReturnsFallback() {
        int got = Guard.call(Feature.DEEP_MONUMENTS, () -> {
            throw new NoSuchMethodError("gone");
        }, 7);
        assertEquals(7, got);
        assertFalse(Guard.enabled(Feature.DEEP_MONUMENTS));
    }

    @Test
    void switchedOffFeatureRunsNothing() {
        Guard.run(Feature.PACK_ORDER, () -> {
            throw new IllegalStateException();
        });
        int[] ran = {0};
        Guard.run(Feature.PACK_ORDER, () -> ran[0]++);
        assertEquals(0, ran[0]);
    }

    @Test
    void pluginSkipsMissingTarget() {
        SoftMixinPlugin plugin = new SoftMixinPlugin();
        assertFalse(plugin.shouldApplyMixin("no.such.Clazz", "addterrain.mixin.VillageFit_JigsawMixin"));
        assertFalse(Guard.enabled(Feature.VILLAGE_FIT));
    }

    @Test
    void pluginAppliesPresentTarget() {
        SoftMixinPlugin plugin = new SoftMixinPlugin();
        assertTrue(plugin.shouldApplyMixin("java.lang.String", "addterrain.mixin.PackOrder_StringMixin"));
        assertTrue(Guard.enabled(Feature.PACK_ORDER));
    }
}
