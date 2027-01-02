package addterrain.mixin;

import addterrain.client.WorldPackHook;
import etcodehome.freeterraforged.data.worldgen.preset.FTFWorldPresetDataPacks;
import java.nio.file.Path;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * FTF stages its preset pack for a new world (also when its customizer was never opened, from the create-world screen's Create):
 * where no settings pack of ours is staged in that folder yet, our defaults go beside it, so every new FTF world gets them.
 */
@Mixin(FTFWorldPresetDataPacks.class)
abstract class Menu_FTFWorldPresetDataPacksMixin {
    @Inject(method = "exportPresetAsDatapack", at = @At("HEAD"), remap = false)
    private static void addterrain$defaultsBeside(Path outputPath, etcodehome.freeterraforged.data.worldgen.preset.settings.Preset preset,
                                                 String presetName, net.minecraft.core.HolderLookup.Provider registries, CallbackInfo ci) {
        try {
            if (outputPath != null && outputPath.getParent() != null) {
                WorldPackHook.defaultsIfNone(outputPath.getParent());
            }
        } catch (Throwable t) {
            // FTF's pack is staged all the same
        }
    }
}
