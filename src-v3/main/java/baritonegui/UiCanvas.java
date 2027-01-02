package baritonegui;

import baritonegui.ui.Canvas;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Adapts Minecraft 26.x's {@link GuiGraphicsExtractor} to the shared {@link Canvas}. */
public final class UiCanvas implements Canvas {

    private final Minecraft mc;
    private final GuiGraphicsExtractor g;
    private float zoom = 1f;

    public UiCanvas(Minecraft mc, GuiGraphicsExtractor g) {
        this.mc = mc;
        this.g = g;
    }

    @Override
    public int width() {
        return g.guiWidth();
    }

    @Override
    public int height() {
        return g.guiHeight();
    }

    @Override
    public void fill(int x1, int y1, int x2, int y2, int color) {
        if (x2 > x1 && y2 > y1) g.fill(x1, y1, x2, y2, color);
    }

    @Override
    public void gradient(int x1, int y1, int x2, int y2, int top, int bottom) {
        if (x2 > x1 && y2 > y1) g.fillGradient(x1, y1, x2, y2, top, bottom);
    }

    @Override
    public void text(String text, int x, int y, int color, boolean shadow) {
        g.text(mc.font, text, x, y, color, shadow);
    }

    @Override
    public void text(String text, int x, int y, int color) {
        g.text(mc.font, text, x, y, color, false);
    }

    @Override
    public int textWidth(String text) {
        return mc.font.width(text);
    }

    @Override
    public int lineHeight() {
        return mc.font.lineHeight;
    }

    @Override
    public void enableScissor(int x1, int y1, int x2, int y2) {
        g.enableScissor(x1, y1, x2, y2);
    }

    @Override
    public void disableScissor() {
        g.disableScissor();
    }

    @Override
    public void push() {
        g.pose().pushMatrix();
    }

    @Override
    public void translate(float x, float y) {
        g.pose().translate(x, y);
    }

    @Override
    public void pop() {
        g.pose().popMatrix();
    }

    @Override
    public void setZoom(float zoom) {
        this.zoom = zoom <= 0 ? 1f : zoom;
        if (Math.abs(this.zoom - 1f) > 0.0005f) {
            g.pose().scale(this.zoom, this.zoom);
        }
    }
}
