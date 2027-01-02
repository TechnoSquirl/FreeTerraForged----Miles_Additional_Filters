package addterrain.client;

import addterrain.Feature;
import addterrain.guard.Guard;
import addterrain.settings.CoastAmounts;
import etcodehome.freeterraforged.client.gui.screen.page.LinkedPageScreen.Page;
import etcodehome.freeterraforged.client.gui.screen.presetconfig.PresetConfigScreen;
import etcodehome.freeterraforged.client.gui.screen.presetconfig.PresetEditorPage;
import java.util.Optional;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * "Additional Features" in the customizer's side menu: at the top the big switches for our terrain, coasts and biomes; then the coast
 * sliders under their headings (kept with FreeTerraForged's preset too), greyed out where our coasts are off; then one yes/no for each fix,
 * its tip on hover. One whose hook this FreeTerraForged lacks shows greyed out. The choice goes into the world's own
 * settings pack when the customizer's Done creates or Re-Creates the world (see {@link WorldPackHook}).
 */
public final class FeaturesPage extends PresetEditorPage {
    public FeaturesPage(PresetConfigScreen screen) {
        super(screen);
    }

    @Override
    public Component title() {
        return Component.translatable(MenuText.pageKey(MenuOrder.FEATURES));
    }

    @Override
    public void init() {
        super.init();
        try {
            FeaturesModel model = WorldPackHook.model(this.screen);
            WorldPackHook.follow(model);
            TerrainModel terrain = WorldPackHook.terrain(this.screen);
            this.left.addWidget(Widgets.label(Component.translatable(MenuText.BIG)));
            this.left.addWidget(BigSwitch.of(MenuText.BIG_TERRAIN, terrain.on(), on -> {
                terrain.on(on);
                TerrainPage.changed(this, terrain);
            }));
            this.left.addWidget(big(model, MenuText.BIG_COASTS, Feature.SEA_ARCHES, () -> {
                this.changed(model);
                this.screen.setPage(new FeaturesPage(this.screen));
            }));
            this.left.addWidget(big(model, MenuText.BIG_BIOMES, Feature.OUR_BIOMES, () -> {
            }));
            boolean coasts = model.extras().on(Feature.SEA_ARCHES);
            CoastAmounts.Group group = null;
            for (CoastAmounts.Slider s : CoastAmounts.Slider.values()) {
                if (s.group() != group) {
                    group = s.group();
                    this.left.addWidget(Widgets.label(Component.translatable(MenuText.groupKey(group))));
                    this.left.addWidget(Widgets.label(Component.translatable(MenuText.aboutKey(group)).withStyle(net.minecraft.ChatFormatting.GRAY)));
                }
                var row = Widgets.slider(Math.max(s.least(), s.of(model.coast())), s.least(), s.most(), MenuText.sliderKey(s), (slider, value) -> {
                    model.coast(s, (float) slider.scaleValue(value));
                    this.changed(model);
                    return value;
                });
                // (the variation is of FreeTerraForged's own control points, with or without our coasts)
                row.active = coasts || s == CoastAmounts.Slider.VARIATION;
                this.left.addWidget(row);
            }
            this.left.addWidget(Widgets.label(Component.translatable(MenuText.SWITCHES)));
            this.left.addWidget(Widgets.label(Component.translatable(MenuText.SWITCHES_ABOUT).withStyle(net.minecraft.ChatFormatting.GRAY)));
            for (Feature f : FeaturesModel.listed()) {
                this.left.addWidget(toggle(model, f));
            }
        } catch (Throwable t) {
            MenuLog.once("the Additional Features page", t);
        }
    }

    /** The previews follow the coast sliders. */
    private void changed(FeaturesModel model) {
        addterrain.feature.ServerExtras.preview(model.coast());
        try {
            this.regeneratePreviews();
        } catch (Throwable t) {
            MenuLog.once("the previews after a coast change", t);
        }
    }

    /** The big switch of a feature; then: what follows once it is set. */
    private static CycleButton<Boolean> big(FeaturesModel model, String key, Feature f, Runnable then) {
        CycleButton<Boolean> b = BigSwitch.of(key, model.extras().on(f), on -> {
            if (on != model.extras().on(f)) {
                model.toggle(f);
            }
            then.run();
        });
        if (!Guard.enabled(f)) {
            b.active = false;
            b.setTooltip(Tooltip.create(Component.translatable(key + ".tip").append("\n").append(Component.translatable(MenuText.NOT_HERE))));
        }
        return b;
    }

    private static CycleButton<Boolean> toggle(FeaturesModel model, Feature f) {
        boolean switchedOff = model.available(f) && !Guard.enabled(f);
        MutableComponent tip = Component.translatable(MenuText.tipKey(f));
        if (switchedOff) {
            tip.append("\n").append(Component.translatable(MenuText.NOT_HERE));
        }
        Tooltip tooltip = Tooltip.create(tip);
        CycleButton<Boolean> button = CycleButton.booleanBuilder(CommonComponents.GUI_YES, CommonComponents.GUI_NO)
            .withInitialValue(model.extras().on(f))
            .withTooltip(value -> tooltip)
            .create(0, 0, 200, 20, Component.translatable(MenuText.labelKey(f)), (b, value) -> {
                if (value != model.extras().on(f)) {
                    model.toggle(f);
                }
            });
        button.active = model.available(f) && !switchedOff;
        return button;
    }

    @Override
    public Optional<Page> previous() {
        return MenuLayout.neighbour(this.screen, MenuOrder.FEATURES, -1);
    }

    @Override
    public Optional<Page> next() {
        return MenuLayout.neighbour(this.screen, MenuOrder.FEATURES, 1);
    }
}
