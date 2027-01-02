package addterrain.settings;

import addterrain.AdditionalTerrain;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

/** Where a world keeps its Additional Terrain settings: one entry of our own datapack registry, in a pack of its own. */
public final class WorldSettings {
    public static final ResourceKey<Registry<TerrainExtras>> REGISTRY = ResourceKey.createRegistryKey(
        ResourceLocation.fromNamespaceAndPath(AdditionalTerrain.MOD_ID, "extras"));
    public static final ResourceKey<TerrainExtras> WORLD = ResourceKey.create(REGISTRY,
        ResourceLocation.fromNamespaceAndPath(AdditionalTerrain.MOD_ID, "world"));
    /** The pack's file in the world's datapacks folder, and the entry's path in it. */
    public static final String PACK = "additional-terrain.zip";
    /** The game's id of the pack in a datapacks folder. */
    public static final String PACK_ID = "file/" + PACK;
    /** The entry's path in the pack's data of our namespace, and in the pack. */
    public static final String ENTRY_PATH = "additional_terrain/extras/world.json";
    static final String ENTRY = "data/" + AdditionalTerrain.MOD_ID + "/" + ENTRY_PATH;
    /** Minecraft 1.21.1's data pack format. */
    static final int PACK_FORMAT = 48;

    private WorldSettings() {
    }

    /** The world's settings; none (all off) where the world has no entry. */
    public static TerrainExtras of(RegistryAccess access) {
        return find(access).orElse(TerrainExtras.none());
    }

    /** The world's settings, if it has any (a world made without our pack has none). */
    public static Optional<TerrainExtras> find(RegistryAccess access) {
        Optional<TerrainExtras> own = access.registry(REGISTRY).flatMap(r -> r.getOptional(WORLD));
        return own.isPresent() ? own : Optional.ofNullable(NewWorldDefaults.sessionExtras());
    }

    /** The world's own settings, from its pack only (not the defaults a new world got this session). */
    public static Optional<TerrainExtras> findOwn(RegistryAccess access) {
        return access.registry(REGISTRY).flatMap(r -> r.getOptional(WORLD));
    }

    public static void writePack(Path worldFolder, TerrainExtras extras) throws IOException {
        writePackInto(worldFolder.resolve("datapacks"), extras);
    }

    /**
     * Writes the pack into a datapacks folder: a world's, or the folder the world-creation screen stages packs in (FTF's customizer
     * puts its own preset pack there; the game copies the folder into the new world).
     */
    public static void writePackInto(Path datapacks, TerrainExtras extras) throws IOException {
        JsonElement json = TerrainExtras.CODEC.encodeStart(JsonOps.INSTANCE, extras).getOrThrow();
        writeEntry(datapacks, ENTRY, new GsonBuilder().setPrettyPrinting().create().toJson(json));
    }

    /**
     * Writes one entry of the pack in a datapacks folder (the pack made if missing), keeping its other entries (the features beside
     * the terrain stack's settings, and the other way round). Written via a .part file and a move.
     */
    static void writeEntry(Path datapacks, String entry, String text) throws IOException {
        Files.createDirectories(datapacks);
        Path pack = datapacks.resolve(PACK);
        java.util.Map<String, byte[]> kept = new java.util.LinkedHashMap<>();
        if (Files.isRegularFile(pack)) {
            try (ZipFile old = new ZipFile(pack.toFile())) {
                for (java.util.Enumeration<? extends ZipEntry> all = old.entries(); all.hasMoreElements(); ) {
                    ZipEntry e = all.nextElement();
                    if (!e.isDirectory() && !e.getName().equals("pack.mcmeta") && !e.getName().equals(entry)) {
                        try (java.io.InputStream in = old.getInputStream(e)) {
                            kept.put(e.getName(), in.readAllBytes());
                        }
                    }
                }
            } catch (IOException e) {
                // a broken pack is written anew
                kept.clear();
            }
        }
        String meta = "{\"pack\":{\"pack_format\":" + PACK_FORMAT + ",\"description\":\"Additional Terrain settings of this world\"}}";
        Path part = datapacks.resolve(PACK + ".part");
        try (OutputStream out = Files.newOutputStream(part); ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("pack.mcmeta"));
            zip.write(meta.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry(entry));
            zip.write(text.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            for (java.util.Map.Entry<String, byte[]> e : kept.entrySet()) {
                zip.putNextEntry(new ZipEntry(e.getKey()));
                zip.write(e.getValue());
                zip.closeEntry();
            }
        }
        Files.move(part, pack, StandardCopyOption.REPLACE_EXISTING);
    }

    /** The settings in a datapacks folder's pack; none (all off) when the folder or the pack isn't there. */
    public static TerrainExtras readPackIn(Path datapacks) throws IOException {
        return findPackIn(datapacks).orElse(TerrainExtras.none());
    }

    /** The settings in a datapacks folder's pack, if the folder has our pack. */
    public static Optional<TerrainExtras> findPackIn(Path datapacks) throws IOException {
        if (datapacks == null || !Files.isRegularFile(datapacks.resolve(PACK))) {
            return Optional.empty();
        }
        return Optional.of(readPack(datapacks.resolve(PACK)));
    }

    /** The settings in the pack's entry; none (all off) when it doesn't parse. */
    public static TerrainExtras parse(Reader entry) {
        return TerrainExtras.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(entry)).result().orElse(TerrainExtras.none());
    }

    /** The selected pack ids with ours added last, once, when the game has found it. */
    public static List<String> withOurPack(Collection<String> selected, boolean available) {
        List<String> out = new ArrayList<>(selected);
        if (available && !out.contains(PACK_ID)) {
            out.add(PACK_ID);
        }
        return out;
    }

    public static TerrainExtras readPack(Path zipFile) throws IOException {
        try (ZipFile zip = new ZipFile(zipFile.toFile())) {
            ZipEntry e = zip.getEntry(ENTRY);
            if (e == null) {
                return TerrainExtras.none();
            }
            try (InputStreamReader r = new InputStreamReader(zip.getInputStream(e), StandardCharsets.UTF_8)) {
                return parse(r);
            }
        }
    }
}
