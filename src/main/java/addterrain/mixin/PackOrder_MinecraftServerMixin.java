package addterrain.mixin;

import addterrain.Feature;
import addterrain.feature.PackOrder;
import addterrain.guard.Guard;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.Collection;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.WorldDataConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** PACK_ORDER: when a server picks a world's packs, FTF's preset pack goes last, as the create-world screen puts it (PackOrder). */
@Mixin(MinecraftServer.class)
abstract class PackOrder_MinecraftServerMixin {
    @WrapOperation(method = "configurePackRepository", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/server/MinecraftServer;configureRepositoryWithSelection(Lnet/minecraft/server/packs/repository/PackRepository;Ljava/util/Collection;Lnet/minecraft/world/flag/FeatureFlagSet;Z)Lnet/minecraft/world/level/WorldDataConfiguration;"))
    private static WorldDataConfiguration addterrain$presetPackLast(PackRepository repository, Collection<String> selected, FeatureFlagSet features,
                                                                     boolean safeMode, Operation<WorldDataConfiguration> original,
                                                                     @Local(argsOnly = true, ordinal = 0) boolean initMode) {
        Collection<String> ordered = Guard.call(Feature.PACK_ORDER, () -> {
            boolean byDefaults = PackOrder.wantedByDefaults(selected, initMode, addterrain.settings.NewWorldDefaults.defaultsApplyHere(),
                addterrain.settings.NewWorldDefaults.defaultExtras().on(Feature.PACK_ORDER));
            boolean wanted = byDefaults || PackOrder.wanted(repository, selected);
            addterrain.AdditionalTerrain.LOG.info("Additional Terrain: pack order: new world {}, FTF's preset last {}{}", initMode, wanted,
                byDefaults ? " (for the defaults this new world gets)" : "");
            return wanted ? PackOrder.presetLast(selected, PackOrder.FTF_PRESET_PACK) : selected;
        }, selected);
        return original.call(repository, ordered, features, safeMode);
    }
}
