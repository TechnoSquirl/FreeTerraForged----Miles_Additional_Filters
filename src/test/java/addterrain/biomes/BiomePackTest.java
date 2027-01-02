package addterrain.biomes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** The biome pack: our own files only, and only ids the game will have. */
class BiomePackTest {
    private static Path root() throws Exception {
        return Path.of(BiomePackTest.class.getResource("/" + OurBiomes.PACK_FOLDER + "/pack.mcmeta").toURI()).getParent();
    }

    private static List<Path> files() throws Exception {
        try (Stream<Path> s = Files.walk(root())) {
            return s.filter(Files::isRegularFile).toList();
        }
    }

    private static String rel(Path p) throws Exception {
        return root().relativize(p).toString().replace('\\', '/');
    }

    @Test
    void everyBiomeWePlaceIsInThePack() throws Exception {
        for (String id : WythersPatches.ids()) {
            String[] k = id.split(":");
            // (biomes made from William Wythers' mod are not in the published source: built without them, the places they had keep their own biome)
            if (k[0].equals("wythers") && !Files.isDirectory(root().resolve("data/wythers/worldgen/biome"))) {
                continue;
            }
            assertTrue(Files.isRegularFile(root().resolve("data/" + k[0] + "/worldgen/biome/" + k[1] + ".json")), id);
        }
    }

    @Test
    void noCopyOfStillLifeNaturalizedOrMinecraft() throws Exception {
        for (Path p : files()) {
            String r = rel(p);
            for (String not : List.of("data/still_life/worldgen/", "data/still_life_naturalized/worldgen/", "data/minecraft/worldgen/", "data/minecraft/dimension/")) {
                assertFalse(r.startsWith(not), r);
            }
            assertTrue(r.equals("pack.mcmeta") || r.startsWith("data/"), r);
        }
    }

    @Test
    void namesNoFreeTerraForgedFeatureAndOnlyOurRegisteredTypes() throws Exception {
        Pattern ours = Pattern.compile("\"(additional_terrain:[a-z_/]+)\"");
        Set<String> used = new TreeSet<>();
        for (Path p : files()) {
            String t = Files.readString(p);
            assertFalse(t.contains("\"freeterraforged:"), rel(p) + " names something only the fork had");
            Matcher m = ours.matcher(t);
            while (m.find()) {
                used.add(m.group(1));
            }
        }
        // only types the mod registers (some are used only by Wythers' own files, kept out of the repository in local/wwoo)
        assertTrue(new TreeSet<>(OurBiomes.CODE_IDS).containsAll(used), "types the mod does not register: " + used);
    }

    @Test
    void biomesKeepTheirNamespace() throws Exception {
        long ours = files().stream().map(Path::toString).map(s -> s.replace('\\', '/')).filter(s -> s.contains("/data/still_life_wythers/worldgen/biome/")).count();
        assertTrue(ours >= 56, "our biomes, under still_life_wythers as saved worlds know them: " + ours);
    }
}
