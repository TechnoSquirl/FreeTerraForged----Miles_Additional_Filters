package addterrain.client;

import addterrain.client.MenuGeometry.Rect;
import etcodehome.freeterraforged.client.gui.screen.page.BisectedPage;
import etcodehome.freeterraforged.client.gui.screen.page.LinkedPageScreen;
import etcodehome.freeterraforged.client.gui.screen.page.LinkedPageScreen.Page;
import etcodehome.freeterraforged.client.gui.screen.presetconfig.Preview3D;
import etcodehome.freeterraforged.client.gui.screen.presetconfig.PresetConfigScreen;
import etcodehome.freeterraforged.client.gui.screen.presetconfig.PresetEditorPage;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/**
 * Our layout of FTF's preset customizer, as our fork had it: a menu of every page down the left side, the page's settings next to it,
 * and FTF's two previews on the right-hand side, the 2D map on top of the 3D view. Pages that edit a preset (his and ours) get it;
 * the preset list and the validation page keep FTF's own layout.
 *
 * <p>Everything here reaches FTF by name and is guarded: if any part is missing, that screen keeps FTF's own layout and menu.
 */
public final class MenuLayout {
    private static final String FTF_PAGES = "etcodehome.freeterraforged.client.gui.screen.presetconfig.";

    /** A menu entry: its label, the class of its page (to mark the page shown) and how to open it. */
    record Tab(Supplier<Component> label, Class<?> type, Function<PresetConfigScreen, ? extends Page> page) {
    }

    private static final MenuOrder<Tab> ORDER = new MenuOrder<>();

    static {
        for (MenuOrder.FtfPage p : MenuOrder.FTF_PAGES) {
            Tab tab = ftfTab(p);
            if (tab != null) {
                ORDER.register(p.id(), tab);
            }
        }
        ORDER.register(MenuOrder.TERRAIN, new Tab(() -> Component.translatable(MenuText.pageKey(MenuOrder.TERRAIN)), TerrainPage.class,
            TerrainPage::new));
        ORDER.register(MenuOrder.FEATURES, new Tab(() -> Component.translatable(MenuText.pageKey(MenuOrder.FEATURES)), FeaturesPage.class,
            FeaturesPage::new));
    }

    private MenuLayout() {
    }

    /**
     * Adds a page to the side menu, or gives an entry already there (such as {@link MenuOrder#TERRAIN}) a new page; it keeps its place.
     * The page is made for the screen it opens in.
     */
    public static void register(String id, Component label, Class<? extends Page> type, Function<PresetConfigScreen, ? extends Page> page) {
        ORDER.register(id, new Tab(() -> label, type, page));
    }

    /** The page before or after one of ours in the menu, for its << and >> buttons. */
    static Optional<Page> neighbour(PresetConfigScreen screen, String id, int step) {
        return ORDER.neighbour(id, step, recreate(screen)).map(n -> ORDER.page(n).page().apply(screen));
    }

    /**
     * Called by our mixin right after FTF's screen laid out its page: moves the page's settings and previews into our layout. False
     * (and nothing moved) when the screen isn't FTF's customizer, the page doesn't edit a preset, or something isn't where we expect it.
     */
    public static boolean arrange(Object screenObject) {
        if (!(screenObject instanceof PresetConfigScreen screen)) {
            return false;
        }
        try {
            if (!(currentPage(screen) instanceof PresetEditorPage editor)) {
                return false;
            }
            arrangeEditor(editor, geometry(screen));
            return true;
        } catch (Throwable t) {
            MenuLog.once("the customizer's layout", t);
            return false;
        }
    }

    /** Called by our mixin at the end of the screen's layout, when {@link #arrange} moved the page: adds the side menu. */
    public static void addMenu(Object screenObject) {
        try {
            PresetConfigScreen screen = (PresetConfigScreen) screenObject;
            Object page = currentPage(screen);
            List<String> ids = ORDER.ids(recreate(screen));
            MenuGeometry g = geometry(screen);
            int height = MenuGeometry.menuButtonHeight(screen.height, ids.size());
            int y = MenuGeometry.MENU_TOP;
            for (String id : ids) {
                Tab tab = ORDER.page(id);
                boolean current = tab.type() == page.getClass();
                Component label = tab.label().get();
                Button button = Button.builder(current ? Component.literal("> ").append(label).withStyle(ChatFormatting.YELLOW) : label,
                        b -> open(screen, tab))
                    .bounds(MenuGeometry.MENU_LEFT, y, g.menu().w(), height)
                    .build();
                button.active = !current;
                screen.addWidgetToScreen(button);
                y += height + 2;
            }
        } catch (Throwable t) {
            MenuLog.once("the side menu", t);
        }
    }

    private static void open(PresetConfigScreen screen, Tab tab) {
        try {
            screen.setPage(tab.page().apply(screen));
        } catch (Throwable t) {
            MenuLog.once("opening a page from the side menu", t);
        }
    }

    static MenuGeometry geometry(PresetConfigScreen screen) {
        List<String> ids = ORDER.ids(recreate(screen));
        Font font = Minecraft.getInstance().font;
        int widest = 0;
        for (String id : ids) {
            widest = Math.max(widest, font.width(ORDER.page(id).label().get()) + font.width("> "));
        }
        return MenuGeometry.of(screen.width, screen.height, MenuGeometry.menuWidth(widest, screen.width), ids.size());
    }

    /** Moves FTF's widgets of a preset page. Everything is found first, so a failure leaves the page as FTF laid it out. */
    private static void arrangeEditor(PresetEditorPage page, MenuGeometry g) throws ReflectiveOperationException {
        AbstractWidget list = (AbstractWidget) get(BisectedPage.class, "left", page);
        AbstractWidget map = widget(page, "preview2D");
        Preview3D view = (Preview3D) widget(page, "preview3D");
        AbstractWidget zoom2D = widget(page, "zoom2D");
        AbstractWidget zoom3D = widget(page, "zoom3D");
        AbstractWidget mode2D = widget(page, "renderMode2D");
        AbstractWidget mode3D = widget(page, "renderMode3D");
        AbstractWidget seed = widget(page, "seedEdit");
        AbstractWidget dice = widget(page, "seedRandomize");
        Object navigation = get(PresetEditorPage.class, "previewNavigation", page);
        AbstractWidget search = (AbstractWidget) call(navigation, "input");
        AbstractWidget searchButton = (AbstractWidget) call(navigation, "submitButton");
        if (list == null || navigation == null || search == null || searchButton == null) {
            throw new IllegalStateException("a widget of FTF's page is missing");
        }

        list.setX(g.list().x());
        list.setWidth(g.list().w());
        place(map, g.map().preview());
        place(search, g.map().field());
        place(searchButton, g.map().button());
        place(zoom2D, g.map().zoom());
        place(mode2D, g.map().mode());
        Rect v = g.view().preview();
        view.updateBounds(v.x(), v.y(), v.w(), v.h());
        place(seed, g.view().field());
        place(dice, g.view().button());
        place(zoom3D, g.view().zoom());
        place(mode3D, g.view().mode());
        if (search instanceof EditBox box) {
            fitHint(box, "freeterraforged.gui.preset_preview.short_hint");
        }
        if (seed instanceof EditBox box) {
            box.moveCursorToStart(false);
        }
    }

    private static void place(AbstractWidget w, Rect r) {
        w.setX(r.x());
        w.setY(r.y());
        w.setWidth(r.w());
        w.setHeight(r.h());
    }

    /** FTF cut the search field's hint to the field's old width; cut it again to the new one. */
    private static void fitHint(EditBox box, String key) {
        Font font = Minecraft.getInstance().font;
        String text = Component.translatable(key).getString();
        int room = box.getWidth() - 8;
        if (font.width(text) > room) {
            text = font.plainSubstrByWidth(text, Math.max(0, room - font.width("…"))) + "…";
        }
        box.setHint(Component.literal(text));
    }

    private static AbstractWidget widget(PresetEditorPage page, String name) throws ReflectiveOperationException {
        Object w = get(PresetEditorPage.class, name, page);
        if (w == null) {
            throw new IllegalStateException("FTF's " + name + " is not there");
        }
        return (AbstractWidget) w;
    }

    private static Object get(Class<?> owner, String name, Object of) throws ReflectiveOperationException {
        Field f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(of);
    }

    private static Object call(Object of, String name) throws ReflectiveOperationException {
        if (of == null) {
            return null;
        }
        Method m = of.getClass().getDeclaredMethod(name);
        m.setAccessible(true);
        return m.invoke(of);
    }

    /** Whether the screen re-creates an FTF world (FTF then starts on its World page and keeps away from the preset list). */
    public static boolean recreate(PresetConfigScreen screen) {
        try {
            return (boolean) get(PresetConfigScreen.class, "recreatedFtfSession", screen);
        } catch (Throwable t) {
            MenuLog.once("telling a Re-Create from a new world (the menu shows Presets)", t);
            return false;
        }
    }

    private static Tab ftfTab(MenuOrder.FtfPage p) {
        try {
            Class<?> type = Class.forName(FTF_PAGES + p.className(), false, PresetConfigScreen.class.getClassLoader());
            Constructor<?> make = type.getDeclaredConstructor(PresetConfigScreen.class);
            make.setAccessible(true);
            Supplier<Component> label = p.labelKey() != null
                ? () -> Component.translatable(p.labelKey())
                : () -> Component.literal(MenuOrder.shortLabel(Component.translatable(p.titleKey()).getString()));
            return new Tab(label, type, screen -> {
                try {
                    return (Page) make.newInstance(screen);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            });
        } catch (Throwable t) {
            MenuLog.once("FTF's page " + p.className() + " in the side menu", t);
            return null;
        }
    }

    /** The page an FTF page screen shows (its protected currentPage). */
    private static Object currentPage(Object screen) throws ReflectiveOperationException {
        return get(LinkedPageScreen.class, "currentPage", screen);
    }
}
