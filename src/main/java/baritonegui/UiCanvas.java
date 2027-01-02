package baritonegui;

import baritonegui.ui.Canvas;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Adapts Yarn's {@link DrawContext} to the shared {@link Canvas}.
 *
 * <p>This source tree spans Minecraft 1.20.1 through 1.21.8. Up to 1.21.5 the
 * draw-context matrix is a {@code MatrixStack} and scissor rectangles are not
 * transformed by it; 1.21.6+ uses JOML's {@code Matrix3x2fStack} and scissors
 * follow the matrix. The matrix calls are therefore resolved reflectively once
 * per canvas, and scissors are mapped to screen space manually on the older
 * versions so the GUI zoom stays pixel-accurate everywhere.
 */
public final class UiCanvas implements Canvas {

    private final MinecraftClient mc;
    private final DrawContext ctx;
    private final Object matrices;
    private final boolean joml;
    private final Method mPush;
    private final Method mPop;
    private final Method mTranslate;
    private final Method mScale;
    private final int translateArgs;
    private final Deque<float[]> offsets = new ArrayDeque<>();
    private float zoom = 1f;
    private float offX;
    private float offY;

    public UiCanvas(MinecraftClient mc, DrawContext ctx) {
        this.mc = mc;
        this.ctx = ctx;
        Object m = null;
        Method push = null;
        Method pop = null;
        Method translate = null;
        Method scale = null;
        int tArgs = 2;
        boolean isJoml = false;
        try {
            m = ctx.getMatrices();
            Method pushMatrix = find(m, "pushMatrix", 0);
            if (pushMatrix != null) {
                isJoml = true;
                push = pushMatrix;
                pop = find(m, "popMatrix", 0);
                translate = find(m, "translate", 2);
                scale = find(m, "scale", 2);
                tArgs = 2;
            } else {
                push = find(m, "push", 0);
                pop = find(m, "pop", 0);
                translate = find(m, "translate", 3);
                scale = find(m, "scale", 3);
                tArgs = 3;
            }
        } catch (Throwable ignored) {
        }
        this.matrices = m;
        this.joml = isJoml;
        this.mPush = push;
        this.mPop = pop;
        this.mTranslate = translate;
        this.mScale = scale;
        this.translateArgs = tArgs;
    }

    private static Method find(Object target, String name, int argCount) {
        if (target == null) return null;
        for (Method method : target.getClass().getMethods()) {
            if (method.getName().equals(name) && method.getParameterCount() == argCount) {
                return method;
            }
        }
        return null;
    }

    private void call(Method method, Object... args) {
        if (method == null || matrices == null) return;
        try {
            method.invoke(matrices, args);
        } catch (Throwable ignored) {
        }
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
        if (joml) {
            ctx.enableScissor(x1, y1, x2, y2);
            return;
        }
        // Old draw contexts ignore the matrix for scissors: apply zoom + offset here.
        int sw = ctx.getScaledWindowWidth();
        int sh = ctx.getScaledWindowHeight();
        int sx1 = clamp(Math.round((x1 + offX) * zoom), 0, sw);
        int sy1 = clamp(Math.round((y1 + offY) * zoom), 0, sh);
        int sx2 = clamp(Math.round((x2 + offX) * zoom), 0, sw);
        int sy2 = clamp(Math.round((y2 + offY) * zoom), 0, sh);
        ctx.enableScissor(sx1, sy1, Math.max(sx1, sx2), Math.max(sy1, sy2));
    }

    private static int clamp(int v, int lo, int hi) {
        return v < lo ? lo : Math.min(v, hi);
    }

    @Override
    public void disableScissor() {
        ctx.disableScissor();
    }

    @Override
    public void push() {
        offsets.push(new float[]{offX, offY});
        call(mPush);
    }

    @Override
    public void translate(float x, float y) {
        offX += x;
        offY += y;
        if (translateArgs == 2) {
            call(mTranslate, Float.valueOf(x), Float.valueOf(y));
        } else {
            call(mTranslate, Float.valueOf(x), Float.valueOf(y), Float.valueOf(0f));
        }
    }

    @Override
    public void pop() {
        if (!offsets.isEmpty()) {
            float[] prev = offsets.pop();
            offX = prev[0];
            offY = prev[1];
        }
        call(mPop);
    }

    @Override
    public void setZoom(float zoom) {
        this.zoom = zoom <= 0 ? 1f : zoom;
        if (Math.abs(this.zoom - 1f) > 0.0005f) {
            if (joml) {
                call(mScale, Float.valueOf(this.zoom), Float.valueOf(this.zoom));
            } else {
                call(mScale, Float.valueOf(this.zoom), Float.valueOf(this.zoom), Float.valueOf(1f));
            }
        }
    }
}
