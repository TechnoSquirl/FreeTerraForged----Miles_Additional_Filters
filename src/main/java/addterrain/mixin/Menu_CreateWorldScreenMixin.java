package addterrain.mixin;

import addterrain.settings.NewWorldDefaults;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The create-world screen opens for a new world or a Re-Create: a new world made without opening FreeTerraForged's customizer gets our
 * defaults (NewWorldDefaults), a Re-Create keeps what the old world had.
 */
@Mixin(CreateWorldScreen.class)
abstract class Menu_CreateWorldScreenMixin {
    @Inject(method = "openFresh", at = @At("HEAD"))
    private static void addterrain$fresh(CallbackInfo ci) {
        NewWorldDefaults.creating(true);
    }

    /** Every pack change of the screen (FTF's Create stages its pack this way): ours is selected with FTF's once staged. */
    @Inject(method = "tryApplyNewDataPacks", at = @At("HEAD"))
    private void addterrain$selectOurs(net.minecraft.server.packs.repository.PackRepository repository, boolean confirm,
                                       java.util.function.Consumer<net.minecraft.world.level.WorldDataConfiguration> callback, CallbackInfo ci) {
        try {
            addterrain.client.WorldPackHook.select(repository);
        } catch (Throwable t) {
            // the screen's packs apply all the same
        }
    }

    @Inject(method = "createFromExisting", at = @At("HEAD"))
    private static void addterrain$recreate(CallbackInfoReturnable<CreateWorldScreen> cir) {
        NewWorldDefaults.creating(false);
    }
}
