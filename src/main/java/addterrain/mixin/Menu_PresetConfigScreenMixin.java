package addterrain.mixin;

import addterrain.client.MenuLayout;
import addterrain.client.WorldPackHook;
import etcodehome.freeterraforged.client.gui.screen.presetconfig.PresetConfigScreen;
import java.nio.file.Path;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.server.packs.repository.PackRepository;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The world's own settings pack (see WorldPackHook). Opening FTF's customizer reads the pack staged for the world; its Done
 * (applyPreset, the path that stages freeterraforged-preset.zip) writes ours beside FTF's and selects it. The arguments pass through
 * unchanged, so a failure on our side never stops FTF's.
 */
@Mixin(PresetConfigScreen.class)
abstract class Menu_PresetConfigScreenMixin {
    @Inject(method = "<init>(Lnet/minecraft/client/gui/screens/worldselection/CreateWorldScreen;)V", at = @At("RETURN"))
    private void addterrain$open(CreateWorldScreen parent, CallbackInfo ci) {
        try {
            Path staging = parent == null ? null : ((Menu_CreateWorldScreenAccessor) (Object) parent).addterrain$tempDataPackDir();
            WorldPackHook.open(this, staging, MenuLayout.recreate((PresetConfigScreen) (Object) this));
        } catch (Throwable t) {
            // the pack is read again when the world is staged
        }
    }

    @ModifyArg(method = "applyPreset", at = @At(value = "INVOKE",
        target = "Letcodehome/freeterraforged/client/gui/screen/presetconfig/PresetConfigScreen;exportAsDatapack(Ljava/nio/file/Path;Letcodehome/freeterraforged/client/gui/screen/presetconfig/PresetListPage$PresetEntry;)V"),
        index = 0)
    private Path addterrain$writeOurPack(Path ftfPack) {
        try {
            if (ftfPack != null && ftfPack.getParent() != null) {
                WorldPackHook.write(this, ftfPack.getParent());
            }
        } catch (Throwable t) {
            // FTF's pack is staged all the same
        }
        return ftfPack;
    }

    @ModifyArg(method = "applyPreset", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/screens/worldselection/CreateWorldScreen;tryApplyNewDataPacks(Lnet/minecraft/server/packs/repository/PackRepository;ZLjava/util/function/Consumer;)V"),
        index = 0)
    private PackRepository addterrain$selectOurPack(PackRepository repository) {
        try {
            WorldPackHook.select(repository);
        } catch (Throwable t) {
            // FTF's packs are applied all the same
        }
        return repository;
    }
}
