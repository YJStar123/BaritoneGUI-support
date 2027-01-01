package baritonegui;

import baritonegui.ui.Canvas;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

import java.util.ArrayDeque;
import java.util.Deque;

/** Adapts Yarn's {@link DrawContext} to the shared {@link Canvas} with offset-based translation. */
public final class UiCanvas implements Canvas {

    private final MinecraftClient mc;
    private final DrawContext ctx;
    private int ox;
    private int oy;
    private final Deque<int[]> stack = new ArrayDeque<>();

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
        if (x2 > x1 && y2 > y1) ctx.fill(x1 + ox, y1 + oy, x2 + ox, y2 + oy, color);
    }

    @Override
    public void gradient(int x1, int y1, int x2, int y2, int top, int bottom) {
        if (x2 > x1 && y2 > y1) ctx.fillGradient(x1 + ox, y1 + oy, x2 + ox, y2 + oy, top, bottom);
    }

    @Override
    public void text(String text, int x, int y, int color, boolean shadow) {
        ctx.drawText(mc.textRenderer, Text.literal(text), x + ox, y + oy, color, shadow);
    }

    @Override
    public void text(String text, int x, int y, int color) {
        ctx.drawText(mc.textRenderer, Text.literal(text), x + ox, y + oy, color, false);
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
        ctx.enableScissor(x1 + ox, y1 + oy, x2 + ox, y2 + oy);
    }

    @Override
    public void disableScissor() {
        ctx.disableScissor();
    }

    @Override
    public void push() {
        stack.push(new int[]{ox, oy});
    }

    @Override
    public void translate(float x, float y) {
        ox += Math.round(x);
        oy += Math.round(y);
    }

    @Override
    public void pop() {
        if (!stack.isEmpty()) {
            int[] prev = stack.pop();
            ox = prev[0];
            oy = prev[1];
        }
    }
}
