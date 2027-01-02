package addterrain.mixin;

import addterrain.client.MenuLayout;
import etcodehome.freeterraforged.client.gui.screen.page.LinkedPageScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Our layout of FTF's preset customizer (see MenuLayout): right after FTF lays out the page, its settings and previews move; at the
 * end the side menu is added, only when the move worked. No shadows: if FTF changed, the injections find nothing or MenuLayout says
 * no, and FTF's own layout stays.
 */
@Mixin(LinkedPageScreen.class)
abstract class Menu_LinkedPageScreenMixin {
    @Unique
    private boolean addterrain$arranged;

    @Inject(method = "init()V", at = @At(value = "INVOKE",
        target = "Letcodehome/freeterraforged/client/gui/screen/page/LinkedPageScreen$Page;init()V", shift = At.Shift.AFTER))
    private void addterrain$arrange(CallbackInfo ci) {
        try {
            this.addterrain$arranged = MenuLayout.arrange(this);
        } catch (Throwable t) {
            this.addterrain$arranged = false;
        }
    }

    @Inject(method = "init()V", at = @At("TAIL"))
    private void addterrain$addMenu(CallbackInfo ci) {
        if (this.addterrain$arranged) {
            try {
                MenuLayout.addMenu(this);
            } catch (Throwable t) {
                // the menu is left out; the page stays usable with FTF's << and >>
            }
        }
    }
}
