package addterrain.client;

import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

/** Several widgets side by side in one row of FTF's settings list (which holds one widget a row), each a share of the row's width. */
final class TypeRow extends AbstractWidget {
    private final List<AbstractWidget> parts;
    private final float[] shares;
    private AbstractWidget pressed;

    TypeRow(Component name, List<AbstractWidget> parts, float[] shares) {
        super(0, 0, 200, 20, name);
        this.parts = parts;
        this.shares = shares;
    }

    private void lay() {
        int x = this.getX();
        int gap = 2;
        float total = 0.0F;
        for (float s : this.shares) {
            total += s;
        }
        for (int i = 0; i < this.parts.size(); i++) {
            AbstractWidget p = this.parts.get(i);
            int w = i == this.parts.size() - 1 ? this.getX() + this.getWidth() - x : Math.max(10, (int)(this.getWidth() * this.shares[i] / total) - gap);
            p.setX(x);
            p.setY(this.getY());
            p.setWidth(w);
            p.setHeight(this.getHeight());
            x += w + gap;
        }
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.lay();
        for (AbstractWidget p : this.parts) {
            p.render(graphics, mouseX, mouseY, partialTick);
        }
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        this.lay();
        for (AbstractWidget p : this.parts) {
            if (p.visible && p.active && p.isMouseOver(x, y) && p.mouseClicked(x, y, button)) {
                this.pressed = p;
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return this.pressed != null && this.pressed.mouseDragged(x, y, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        AbstractWidget p = this.pressed;
        this.pressed = null;
        return p != null && p.mouseReleased(x, y, button);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        this.defaultButtonNarrationText(output);
    }
}
