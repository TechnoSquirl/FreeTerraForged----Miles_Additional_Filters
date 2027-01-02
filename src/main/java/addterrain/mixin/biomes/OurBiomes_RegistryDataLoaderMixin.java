package addterrain.mixin.biomes;

import addterrain.Feature;
import addterrain.biomes.OurBiomes;
import addterrain.biomes.StillLifeEdits;
import addterrain.guard.Guard;
import com.google.gson.JsonElement;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Where the game reads the data packs' worldgen files: StillLifeEdits sees each one before it is decoded (where our biome pack is in). */
@Mixin(RegistryDataLoader.class)
abstract class OurBiomes_RegistryDataLoaderMixin {
    @Inject(method = "load(Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/core/RegistryAccess;Ljava/util/List;)Lnet/minecraft/core/RegistryAccess$Frozen;",
        at = @At("HEAD"))
    private static void addterrain$begin(ResourceManager manager, RegistryAccess access, List<RegistryDataLoader.RegistryData<?>> registries,
        CallbackInfoReturnable<RegistryAccess.Frozen> info) {
        if (OurBiomes.data()) {
            Guard.run(Feature.OUR_BIOMES, () -> StillLifeEdits.begin(manager));
        }
    }

    /** Each file just as it was read (the JSON read is the same in every NeoForge build; the locals around it are not). */
    @ModifyExpressionValue(method = "loadElementFromResource", at = @At(value = "INVOKE", target = "Lcom/google/gson/JsonParser;parseReader(Ljava/io/Reader;)Lcom/google/gson/JsonElement;"))
    private static JsonElement addterrain$edit(JsonElement json, @Local(argsOnly = true) ResourceKey<?> key) {
        if (!OurBiomes.data()) {
            return json;
        }
        return Guard.call(Feature.OUR_BIOMES, () -> StillLifeEdits.edit(key, json), json);
    }
}
