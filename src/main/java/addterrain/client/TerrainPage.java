package addterrain.client;

import addterrain.stack.types.TerrainType;
import etcodehome.freeterraforged.client.gui.screen.page.LinkedPageScreen.Page;
import etcodehome.freeterraforged.client.gui.screen.presetconfig.PresetConfigScreen;
import etcodehome.freeterraforged.client.gui.screen.presetconfig.PresetEditorPage;
import etcodehome.freeterraforged.client.gui.widget.Slider;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * "Additional Terrain" in the customizer's side menu: the world's terrain types, one row each: on/off with its name, its rarity (its
 * weight in the roll for an area), its sprinkle (the share of patches inside others' areas it takes) and Edit, which opens the type
 * (TypePage). The choice goes into the world's own pack on Done (WorldPackHook); FTF's previews are made with it as it changes.
 */
public final class TerrainPage extends PresetEditorPage {
    public TerrainPage(PresetConfigScreen screen) {
        super(screen);
    }

    @Override
    public Component title() {
        return Component.translatable(MenuText.pageKey(MenuOrder.TERRAIN));
    }

    @Override
    public void init() {
        super.init();
        try {
            TerrainModel model = WorldPackHook.terrain(this.screen);
            this.left.addWidget(BigSwitch.of(MenuText.BIG_TERRAIN, model.on(), on -> {
                model.on(on);
                changed(this, model);
                this.screen.setPage(new TerrainPage(this.screen));
            }));
            if (!model.on()) {
                this.left.addWidget(Widgets.label(Component.translatable(MenuText.NONE)));
                return;
            }
            this.left.addWidget(Widgets.label(Component.translatable(MenuText.AREAS)));
            for (TerrainType t : model.types()) {
                if (t.point) {
                    // (no land of theirs yet: a row would do nothing)
                    continue;
                }
                this.left.addWidget(row(this, model, t, true));
            }
        } catch (Throwable t) {
            MenuLog.once("the Additional Terrain page", t);
        }
    }

    /** The previews follow the change. */
    static void changed(PresetEditorPage page, TerrainModel model) {
        WorldPackHook.preview(model);
        try {
            page.regeneratePreviews();
        } catch (Throwable t) {
            MenuLog.once("the previews after a terrain change", t);
        }
    }

    /** A type's row: on/off and name, rarity, sprinkle, and (edit) the button that opens it. */
    static TypeRow row(PresetEditorPage page, TerrainModel model, TerrainType t, boolean edit) {
        CycleButton<Boolean> on = CycleButton.booleanBuilder(CommonComponents.OPTION_ON, CommonComponents.OPTION_OFF)
            .withInitialValue(t.on)
            .create(0, 0, 100, 20, Component.literal(t.name), (b, value) -> {
                t.on = value;
                changed(page, model);
            });
        on.setTooltip(Tooltip.create(Component.translatable(t.point ? MenuText.POINT_TIP : MenuText.TYPE_TIP)));
        Slider rarity = Widgets.slider(t.rarity, 0.0F, TerrainType.MOST_RARITY, MenuText.RARITY, (slider, value) -> {
            t.rarity = (float)slider.scaleValue(value);
            changed(page, model);
            return value;
        });
        rarity.active = !t.point;
        rarity.setTooltip(Tooltip.create(Component.translatable(t.point ? MenuText.RARITY_POINT_TIP : MenuText.RARITY_TIP)));
        Slider sprinkle = Widgets.slider(t.sprinkle * 100.0F, 0.0F, 100.0F, MenuText.SPRINKLE, (slider, value) -> {
            t.sprinkle = (float)slider.scaleValue(value) / 100.0F;
            changed(page, model);
            return value;
        });
        sprinkle.setTooltip(Tooltip.create(Component.translatable(MenuText.SPRINKLE_TIP)));
        if (!edit) {
            return new TypeRow(Component.literal(t.name), List.<AbstractWidget>of(on, rarity, sprinkle), new float[] {0.4F, 0.3F, 0.3F});
        }
        Button open = Button.builder(Component.translatable(MenuText.EDIT), b -> {
            try {
                screenOf(page).setPage(new TypePage(screenOf(page), t.name));
            } catch (Throwable e) {
                MenuLog.once("opening a terrain type", e);
            }
        }).build();
        return new TypeRow(Component.literal(t.name), List.<AbstractWidget>of(on, rarity, sprinkle, open),
            new float[] {0.34F, 0.25F, 0.25F, 0.16F});
    }

    static PresetConfigScreen screenOf(PresetEditorPage page) {
        return page instanceof TerrainPage p ? p.screen : page instanceof TypePage q ? q.screen() : null;
    }

    @Override
    public Optional<Page> previous() {
        return MenuLayout.neighbour(this.screen, MenuOrder.TERRAIN, -1);
    }

    @Override
    public Optional<Page> next() {
        return MenuLayout.neighbour(this.screen, MenuOrder.TERRAIN, 1);
    }
}
