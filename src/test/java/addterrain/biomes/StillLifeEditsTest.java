package addterrain.biomes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/** Our few changes to Still Life, made to its files as the game reads them. */
class StillLifeEditsTest {
    private static ResourceKey<?> key(net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<?>> reg, String id) {
        return ResourceKey.create((ResourceKey) reg, ResourceLocation.parse(id));
    }

    @Test
    void stillLifeGlaciersLeaveTheOverworld() {
        JsonElement dim = JsonParser.parseString("{\"generator\":{\"biome_source\":{\"biomes\":["
            + "{\"biome\":\"still_life:arctic_glacier\"},{\"biome\":\"still_life:prairie\"},{\"biome\":\"still_life:glacial_basin\"},{\"biome\":\"still_life:arctic_glacier\"}]}}}");
        String out = StillLifeEdits.edit(key(Registries.LEVEL_STEM, "minecraft:overworld"), dim).toString();
        assertFalse(out.contains("glacier") || out.contains("glacial"), out);
        assertTrue(out.contains("still_life:prairie"), out);
        assertEquals(3, StillLifeEdits.lastGlaciersOut());
    }

    @Test
    void noPinkTrumpetOnFloodplains() {
        JsonElement f = JsonParser.parseString("{\"type\":\"minecraft:random_selector\",\"config\":{\"features\":[{\"feature\":\"still_life:pf_foliage/trees/pink_trumpet_tree\",\"chance\":0.1},"
            + "{\"feature\":\"still_life:pf_foliage/trees/oak\",\"chance\":0.2}],\"default\":\"still_life:pf_foliage/trees/oak\"}}");
        String out = StillLifeEdits.edit(key(Registries.CONFIGURED_FEATURE, "still_life:cf_foliage/groups/floodplain"), f).toString();
        assertFalse(out.contains("pink_trumpet"), out);
        assertTrue(out.contains("trees/oak"), out);
    }

    @Test
    void mangrovesGrowOnMud() {
        JsonElement f = JsonParser.parseString("{\"feature\":\"x:y\",\"placement\":[{\"type\":\"minecraft:block_predicate_filter\",\"predicate\":"
            + "{\"type\":\"minecraft:matching_blocks\",\"blocks\":[\"minecraft:dirt\",\"minecraft:clay\",\"minecraft:sand\"]}}]}");
        String out = StillLifeEdits.edit(key(Registries.PLACED_FEATURE, "still_life:pf_foliage/groups/mangrove_marsh"), f).toString();
        assertTrue(out.contains("minecraft:mud"), out);
    }

    @Test
    void ourFilesLoseEntriesNoPackHas() {
        StillLifeEdits.begin(Set.of("still_life:known"), Set.of("still_life:cf_known"), Set.of("still_life:prairie"));
        try {
            JsonElement biome = JsonParser.parseString("{\"features\":[[],[\"still_life:known\",\"still_life:gone\",\"still_life_wythers:ours\"]]}");
            String out = StillLifeEdits.edit(key(Registries.BIOME, "still_life_wythers:poppy_downs"), biome).toString();
            assertTrue(out.contains("still_life:known") && out.contains("still_life_wythers:ours"), out);
            assertFalse(out.contains("still_life:gone"), out);
            JsonElement placed = JsonParser.parseString("{\"feature\":\"still_life:cf_gone\",\"placement\":[]}");
            String p = StillLifeEdits.edit(key(Registries.PLACED_FEATURE, "wythers:trees/x"), placed).toString();
            assertTrue(p.contains("minecraft:no_op"), p);
        } finally {
            StillLifeEdits.begin(Set.of(), Set.of(), Set.of());
        }
    }

    @Test
    void otherFilesAreLeftAlone() {
        JsonElement f = JsonParser.parseString("{\"feature\":\"still_life:gone\",\"placement\":[]}");
        assertSame(f, StillLifeEdits.edit(key(Registries.PLACED_FEATURE, "natures_spirit:x"), f));
    }
}
