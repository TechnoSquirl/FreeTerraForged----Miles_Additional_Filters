package addterrain.client;

/**
 * Where everything goes in FTF's preset customizer with our layout: the page menu down the left (as our fork had it), the page's
 * settings list next to it, and FTF's two previews on the right-hand side, the 2D map on top of the 3D view. The previews' controls
 * (the map: search field and button, zoom, render mode; the view: seed field and dice, zoom, render mode) go in the room under the
 * menu where it has it (the user's wish, 2026-12-30), the previews then alone on the right; else each beside its preview when there is
 * room, above it otherwise. No game classes, so it can be tested.
 */
public record MenuGeometry(Rect menu, Rect list, Block map, Block view) {
    public static final int MENU_LEFT = 10;
    public static final int MENU_TOP = 30;
    /** FTF's own: its settings list starts 30 down and stops 35 above the bottom (its <<, Cancel, Done, >> row is 25 up). */
    public static final int LIST_TOP = 30;
    public static final int LIST_BOTTOM_GAP = 35;
    /** Nothing of ours comes lower than this above the screen's bottom (FTF's button row). */
    public static final int BOTTOM_MARGIN = 28;
    static final int TOP = 8;
    static final int RIGHT_MARGIN = 6;
    static final int ROW = 20;
    static final int BUTTON = 20;
    static final int GAP = 4;

    public record Rect(int x, int y, int w, int h) {
        public int right() {
            return this.x + this.w;
        }

        public int bottom() {
            return this.y + this.h;
        }

        public boolean overlaps(Rect o) {
            return this.x < o.right() && o.x < this.right() && this.y < o.bottom() && o.y < this.bottom();
        }
    }

    /**
     * One preview and its controls. field/button: the map's search (FTF's PreviewNavigation) or the view's seed and dice; legend: the
     * room FTF's legend lines take below the preview.
     */
    public record Block(Rect field, Rect button, Rect zoom, Rect mode, Rect preview, Rect legend) {
    }

    /** Our fork's menu width: the widest label plus room, at least 70, at most a sixth of the screen. */
    public static int menuWidth(int widestLabel, int screenWidth) {
        return Math.min(Math.max(widestLabel + 16, 70), Math.max(70, screenWidth / 6));
    }

    /** Where a page's own content starts, right of the menu. */
    public static int contentLeft(int menuWidth) {
        return MENU_LEFT + menuWidth + 8;
    }

    public static int menuButtonHeight(int screenHeight, int entries) {
        int n = Math.max(1, entries);
        return Math.max(12, Math.min(20, (screenHeight - MENU_TOP - LIST_BOTTOM_GAP) / n - 2));
    }

    public static MenuGeometry of(int screenWidth, int screenHeight, int menuWidth, int entries) {
        boolean small = screenHeight < 256;
        int step = small ? 21 : 22;
        int legend = small ? 36 : 40;
        int controls = 2 * step + ROW;
        int left = contentLeft(menuWidth);
        int available = Math.max(1, screenWidth - left - RIGHT_MARGIN);
        int height = screenHeight - BOTTOM_MARGIN - TOP;
        int cw = clamp(available / 4, 64, 130);
        int minList = Math.min(200, available * 45 / 100);
        int maxRight = Math.max(1, available - minList - 8);
        int bh = menuButtonHeight(screenHeight, entries);
        Rect menu = new Rect(MENU_LEFT, MENU_TOP, menuWidth, Math.max(1, entries) * (bh + 2) - 2);

        // the controls under the menu, the previews alone on the right
        int under = menu.bottom() + UNDER_GAP;
        if (under + 2 * controls + UNDER_GAP <= screenHeight - BOTTOM_MARGIN) {
            int s = Math.max(16, Math.min(maxRight, (height - GAP - 2 * legend) / 2));
            int x = screenWidth - RIGHT_MARGIN - s;
            Block map = underBlock(menu, under, step, new Rect(x, TOP, s, s), new Rect(x, TOP + s, s, legend));
            int viewTop = TOP + s + legend + GAP;
            Block view = underBlock(menu, under + controls + UNDER_GAP, step, new Rect(x, viewTop, s, s), new Rect(x, viewTop + s, s, legend));
            Rect list = new Rect(left, LIST_TOP, Math.max(1, x - 8 - left), screenHeight - LIST_TOP - LIST_BOTTOM_GAP);
            return new MenuGeometry(menu, list, map, view);
        }

        // controls beside each preview
        int sBeside = Math.min(maxRight - cw - GAP, (height - 2 * legend - GAP) / 2);
        int besideBlock = Math.max(sBeside + legend, controls);
        boolean besideFits = sBeside > 0 && 2 * besideBlock + GAP <= height;
        // controls above each preview
        int sAbove = Math.min(maxRight, (height - GAP - 2 * (2 * step + legend)) / 2);
        boolean beside = besideFits && sBeside >= sAbove;
        int s = Math.max(16, beside ? sBeside : sAbove);

        int used = beside ? s + GAP + cw : s;
        int x = screenWidth - RIGHT_MARGIN - used;
        int blockHeight = beside ? Math.max(s + legend, controls) : 2 * step + s + legend;
        Block map = beside ? besideBlock(x, TOP, s, cw, step, legend) : aboveBlock(x, TOP, s, step, legend);
        int viewTop = TOP + blockHeight + GAP;
        Block view = beside ? besideBlock(x, viewTop, s, cw, step, legend) : aboveBlock(x, viewTop, s, step, legend);

        Rect list = new Rect(left, LIST_TOP, Math.max(1, x - 8 - left), screenHeight - LIST_TOP - LIST_BOTTOM_GAP);
        return new MenuGeometry(menu, list, map, view);
    }

    /** How far under the menu the controls start, and between the map's and the view's. */
    static final int UNDER_GAP = 8;

    /** One preview's controls in the menu's column from y top: field and button, then zoom, then render mode. */
    private static Block underBlock(Rect menu, int top, int step, Rect preview, Rect legend) {
        return new Block(
            new Rect(menu.x(), top, menu.w() - BUTTON - GAP, ROW),
            new Rect(menu.right() - BUTTON, top, BUTTON, ROW),
            new Rect(menu.x(), top + step, menu.w(), ROW),
            new Rect(menu.x(), top + 2 * step, menu.w(), ROW),
            preview, legend);
    }

    private static Block besideBlock(int x, int top, int s, int cw, int step, int legend) {
        int cx = x + s + GAP;
        return new Block(
            new Rect(cx, top, cw - BUTTON - GAP, ROW),
            new Rect(cx + cw - BUTTON, top, BUTTON, ROW),
            new Rect(cx, top + step, cw, ROW),
            new Rect(cx, top + 2 * step, cw, ROW),
            new Rect(x, top, s, s),
            new Rect(x, top + s, s, legend));
    }

    private static Block aboveBlock(int x, int top, int s, int step, int legend) {
        int half = (s - GAP) / 2;
        return new Block(
            new Rect(x, top, s - BUTTON - GAP, ROW),
            new Rect(x + s - BUTTON, top, BUTTON, ROW),
            new Rect(x, top + step, half, ROW),
            new Rect(x + half + GAP, top + step, s - half - GAP, ROW),
            new Rect(x, top + 2 * step, s, s),
            new Rect(x, top + 2 * step + s, s, legend));
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
