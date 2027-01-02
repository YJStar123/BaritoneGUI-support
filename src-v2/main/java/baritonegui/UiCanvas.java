package baritonegui;

import baritonegui.ui.Canvas;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

/**
 * Adapts Yarn's {@link DrawContext} to the shared {@link Canvas}. All layout
 * coordinates are logical: push/pop, translate and the GUI zoom are applied to
 * the draw context matrix, and 1.21.10+ scissors follow that matrix as well.
 */
public final class UiCanvas implements Canvas {

    private final MinecraftClient mc;
    private final DrawContext ctx;

    public UiCanvas(MinecraftClient mc, DrawContext ctx) {
        this.mc = mc;
        this.ctx = ctx;
    }

    @Override
    public int width() {
        return ctx.getScaledWindowWidth();
    }

    @Override
    public int height() {
        return ctx.getScaledWindowHeight();
    }

    @Override
    public void fill(int x1, int y1, int x2, int y2, int color) {
        if (x2 > x1 && y2 > y1) ctx.fill(x1, y1, x2, y2, color);
    }

    @Override
    public void gradient(int x1, int y1, int x2, int y2, int top, int bottom) {
        if (x2 > x1 && y2 > y1) ctx.fillGradient(x1, y1, x2, y2, top, bottom);
    }

    @Override
    public void text(String text, int x, int y, int color, boolean shadow) {
        ctx.drawText(mc.textRenderer, Text.literal(text), x, y, color, shadow);
    }

    @Override
    public void text(String text, int x, int y, int color) {
        ctx.drawText(mc.textRenderer, Text.literal(text), x, y, color, false);
    }

    @Override
    public int textWidth(String text) {
        return mc.textRenderer.getWidth(text);
    }

    @Override
    public int lineHeight() {
        return mc.textRenderer.fontHeight;
    }

    @Override
    public void enableScissor(int x1, int y1, int x2, int y2) {
        ctx.enableScissor(x1, y1, x2, y2);
    }

    @Override
    public void disableScissor() {
        ctx.disableScissor();
    }

    @Override
    public void push() {
        ctx.getMatrices().pushMatrix();
    }

    @Override
    public void translate(float x, float y) {
        ctx.getMatrices().translate(x, y);
    }

    @Override
    public void pop() {
        ctx.getMatrices().popMatrix();
    }

    @Override
    public void setZoom(float zoom) {
        float z = zoom <= 0 ? 1f : zoom;
        if (Math.abs(z - 1f) > 0.0005f) {
            ctx.getMatrices().scale(z, z);
        }
    }
}
