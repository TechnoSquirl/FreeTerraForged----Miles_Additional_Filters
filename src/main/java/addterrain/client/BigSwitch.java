package addterrain.client;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/** One of the big switches at the top of our pages: Enabled (green) or Disabled (red). */
final class BigSwitch {
    private BigSwitch() {
    }

    static CycleButton<Boolean> of(String key, boolean on, Consumer<Boolean> set) {
        CycleButton<Boolean> b = CycleButton.booleanBuilder(
                Component.translatable(MenuText.ENABLED).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD),
                Component.translatable(MenuText.DISABLED).withStyle(ChatFormatting.RED, ChatFormatting.BOLD))
            .withInitialValue(on)
            .create(0, 0, 200, 20, Component.translatable(key).withStyle(ChatFormatting.BOLD), (button, value) -> set.accept(value));
        b.setTooltip(Tooltip.create(Component.translatable(key + ".tip")));
        return b;
    }
}
