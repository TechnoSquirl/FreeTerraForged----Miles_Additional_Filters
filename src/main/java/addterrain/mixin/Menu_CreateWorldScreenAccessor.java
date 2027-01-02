package addterrain.mixin;

import java.nio.file.Path;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The world-creation screen's pack folder (vanilla's), where FTF's customizer stages the world's packs. */
@Mixin(CreateWorldScreen.class)
public interface Menu_CreateWorldScreenAccessor {
    @Accessor("tempDataPackDir")
    Path addterrain$tempDataPackDir();
}
