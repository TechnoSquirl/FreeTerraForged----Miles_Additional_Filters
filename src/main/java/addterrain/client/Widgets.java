package addterrain.client;

import etcodehome.freeterraforged.client.gui.widget.Label;
import etcodehome.freeterraforged.client.gui.widget.Slider;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

/** FTF's own label and slider widgets, made as its (package-private) PresetWidgets makes them. */
final class Widgets {
    private Widgets() {
    }

    static Label label(Component text) {
        return new Label(-1, -1, -1, -1, text);
    }

    /** A slider named by a language key; its tip is the key's ".tip", where the language has one. */
    static Slider slider(float value, float min, float max, String key, Slider.Callback callback) {
        Slider s = new Slider(-1, -1, -1, -1, value, min, max, Component.translatable(key), Slider.Format.FLOAT, callback);
        if (I18n.exists(key + ".tip")) {
            s.setTooltip(Tooltip.create(Component.translatable(key + ".tip")));
        }
        return s;
    }
}
