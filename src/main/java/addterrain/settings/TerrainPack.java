package addterrain.settings;

import addterrain.AdditionalTerrain;
import addterrain.stack.FilterSettings;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

/**
 * The terrain stack's settings of a world (FilterSettings): one entry of our own datapack registry, in the same pack as the
 * features (WorldSettings.PACK). A world whose pack has none, or no pack at all, has no stack: plain FreeTerraForged.
 */
public final class TerrainPack {
    public static final ResourceKey<Registry<FilterSettings>> REGISTRY = ResourceKey.createRegistryKey(
        ResourceLocation.fromNamespaceAndPath(AdditionalTerrain.MOD_ID, "terrain"));
    public static final ResourceKey<FilterSettings> WORLD = ResourceKey.create(REGISTRY,
        ResourceLocation.fromNamespaceAndPath(AdditionalTerrain.MOD_ID, "world"));
    static final String ENTRY = "data/additional_terrain/additional_terrain/terrain/world.json";

    private TerrainPack() {
    }

    /**
     * What a new world starts with: our presets (Base, Realms, Fantasy and the real places, with their filters, as the fork's Base
     * preset has them) as terrain types, all of them on (TerrainTypes.fromPicks).
     */
    public static FilterSettings defaults() {
        try (Reader r = new InputStreamReader(TerrainPack.class.getResourceAsStream("/additional_terrain/types/base.json"), StandardCharsets.UTF_8)) {
            FilterSettings s = FilterSettings.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(r)).getOrThrow();
            s.enabled = true;
            s.types = s.typesOrDefault();
            addterrain.stack.PlaceFilters.fill(s);
            return s;
        } catch (IOException | RuntimeException e) {
            AdditionalTerrain.LOG.error("Additional Terrain: could not read the default terrain types", e);
            return FilterSettings.makeDefault();
        }
    }

    /** The world's stack settings, if it has any. */
    public static Optional<FilterSettings> find(RegistryAccess access) {
        Optional<FilterSettings> own = access.registry(REGISTRY).flatMap(r -> r.getOptional(WORLD));
        return own.isPresent() ? own : Optional.ofNullable(NewWorldDefaults.sessionTerrain());
    }

    /** The world's own stack settings, from its pack only. */
    public static Optional<FilterSettings> findOwn(RegistryAccess access) {
        return access.registry(REGISTRY).flatMap(r -> r.getOptional(WORLD));
    }

    /** Writes the stack settings into the pack of a datapacks folder (made if missing), keeping whatever else is in it. */
    public static void writeInto(Path datapacks, FilterSettings settings) throws IOException {
        JsonElement json = FilterSettings.CODEC.encodeStart(JsonOps.INSTANCE, settings).getOrThrow();
        WorldSettings.writeEntry(datapacks, ENTRY, new GsonBuilder().setPrettyPrinting().create().toJson(json));
    }

    /** The stack settings in a datapacks folder's pack; none when the folder, the pack or the entry isn't there. */
    public static Optional<FilterSettings> readIn(Path datapacks) throws IOException {
        if (datapacks == null || !Files.isRegularFile(datapacks.resolve(WorldSettings.PACK))) {
            return Optional.empty();
        }
        try (ZipFile zip = new ZipFile(datapacks.resolve(WorldSettings.PACK).toFile())) {
            ZipEntry e = zip.getEntry(ENTRY);
            if (e == null) {
                return Optional.empty();
            }
            try (Reader r = new InputStreamReader(zip.getInputStream(e), StandardCharsets.UTF_8)) {
                return FilterSettings.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(r)).result();
            }
        }
    }

    /**
     * The filters of a world made with our fork of FreeTerraForged, imported once: from its preset pack (freeterraforged-preset.zip,
     * whose preset holds them as "filters") or a preset file of its own. None where there are none.
     */
    public static Optional<FilterSettings> importFrom(Path presetPackOrFile) throws IOException {
        if (presetPackOrFile.getFileName().toString().endsWith(".zip")) {
            try (ZipFile zip = new ZipFile(presetPackOrFile.toFile())) {
                for (Enumeration<? extends ZipEntry> all = zip.entries(); all.hasMoreElements(); ) {
                    ZipEntry e = all.nextElement();
                    if (e.isDirectory() || !e.getName().endsWith(".json") || !e.getName().contains("/preset/")) {
                        continue;
                    }
                    try (Reader r = new InputStreamReader(zip.getInputStream(e), StandardCharsets.UTF_8)) {
                        Optional<FilterSettings> found = fromPreset(JsonParser.parseReader(r));
                        if (found.isPresent()) {
                            return found;
                        }
                    }
                }
            }
            return Optional.empty();
        }
        try (Reader r = Files.newBufferedReader(presetPackOrFile, StandardCharsets.UTF_8)) {
            return fromPreset(JsonParser.parseReader(r));
        }
    }

    private static Optional<FilterSettings> fromPreset(JsonElement preset) {
        if (!preset.isJsonObject() || !preset.getAsJsonObject().has("filters") || !preset.getAsJsonObject().get("filters").isJsonObject()) {
            return Optional.empty();
        }
        JsonObject filters = preset.getAsJsonObject().getAsJsonObject("filters");
        return FilterSettings.CODEC.parse(JsonOps.INSTANCE, filters).result();
    }
}
