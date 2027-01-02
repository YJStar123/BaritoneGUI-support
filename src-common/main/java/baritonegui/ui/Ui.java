package baritonegui.ui;

import baritonegui.flight.Theme;

/**
 * Reusable immediate-mode drawing helpers built only on {@link Canvas}, so every
 * Minecraft mapping generation shares the same visual language.
 */
public final class Ui {

    /** Standard toggle switch geometry. */
    public static final int SWITCH_W = 28;
    public static final int SWITCH_H = 15;

    private Ui() {
    }

    public static int pad(int value) {
        return value;
    }

    /**
     * Rounded rectangle drawn row by row so translucent colors never overlap
     * themselves (overlapping alpha fills produced visible seams / bright bands).
     */
    public static void rounded(Canvas c, int x, int y, int w, int h, int radius, int color) {
        if (w <= 0 || h <= 0 || (color >>> 24) == 0) return;
        int r = Math.min(radius, Math.min(w, h) / 2);
        if (r <= 1) {
            c.fill(x, y, x + w, y + h, color);
            return;
        }
        if (h > 2 * r) {
            c.fill(x, y + r, x + w, y + h - r, color);
        }
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            int inset = r - (int) Math.round(Math.sqrt(Math.max(0, (double) r * r - dy * dy)));
            c.fill(x + inset, y + i, x + w - inset, y + i + 1, color);
            c.fill(x + inset, y + h - 1 - i, x + w - inset, y + h - i, color);
        }
    }

    public static void roundedGradient(Canvas c, int x, int y, int w, int h, int radius, int top, int bottom) {
        if (w <= 0 || h <= 0) return;
        int r = Math.min(radius, Math.min(w, h) / 2);
        if (r <= 1) {
            c.gradient(x, y, x + w, y + h, top, bottom);
            return;
        }
        int denom = Math.max(1, h - 1);
        if (h > 2 * r) {
            int gradTop = Theme.blend(top, bottom, (double) r / denom);
            int gradBottom = Theme.blend(top, bottom, (double) (h - r - 1) / denom);
            c.gradient(x, y + r, x + w, y + h - r, gradTop, gradBottom);
        }
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            int inset = r - (int) Math.round(Math.sqrt(Math.max(0, (double) r * r - dy * dy)));
            int colTop = Theme.blend(top, bottom, (double) i / denom);
            int colBottom = Theme.blend(top, bottom, (double) (h - 1 - i) / denom);
            c.fill(x + inset, y + i, x + w - inset, y + i + 1, colTop);
            c.fill(x + inset, y + h - 1 - i, x + w - inset, y + h - i, colBottom);
        }
    }

    public static void shadow(Canvas c, int x, int y, int w, int h, int radius) {
        for (int i = 4; i >= 1; i--) {
            rounded(c, x - i, y - i + 3, w + i * 2, h + i * 2, radius + i, Theme.withAlpha(0xFF000000, 0.045 * (5 - i)));
        }
    }

    public static void panel(Canvas c, int x, int y, int w, int h, int radius) {
        shadow(c, x, y, w, h, radius);
        rounded(c, x, y, w, h, radius, Theme.withAlpha(Theme.ACCENT, 0.20));
        rounded(c, x + 1, y + 1, w - 2, h - 2, Math.max(1, radius - 1), Theme.PANEL);
        // Subtle top sheen inside the panel.
        if (w > radius * 2 + 2) c.fill(x + radius, y + 1, x + w - radius, y + 2, Theme.withAlpha(Theme.TINT, 0.06));
    }

    public static void card(Canvas c, int x, int y, int w, int h, double hover, boolean active, int accent) {
        int base = Theme.blend(Theme.CARD, Theme.CARD_HOVER, hover);
        if (active) base = Theme.blend(base, Theme.CARD_ACTIVE, 0.85);
        rounded(c, x, y, w, h, 10, base);
        if (hover > 0.01) {
            rounded(c, x, y, w, h, 10, Theme.withAlpha(accent, 0.10 * hover));
        }
        // Left accent stripe grows with hover.
        int stripeH = (int) Math.round(h * (0.35 + 0.35 * hover));
        int sy = y + (h - stripeH) / 2;
        rounded(c, x, sy, 3, stripeH, 1, Theme.blend(Theme.withAlpha(accent, 0.55), accent, hover));
    }

    public enum Style {PRIMARY, SECONDARY, GHOST, DANGER, SOFT}

    public static void button(Canvas c, int x, int y, int w, int h, String label, Style style,
                              double hover, double press, boolean enabled) {
        int radius = Math.min(10, h / 2);
        int top;
        int bottom;
        int fg;
        switch (style) {
            case PRIMARY -> {
                top = Theme.blend(Theme.ACCENT, Theme.blend(Theme.ACCENT, Theme.TINT, 0.22), hover);
                bottom = Theme.blend(Theme.blend(Theme.ACCENT, Theme.ACCENT_2, 0.35), Theme.blend(Theme.ACCENT, Theme.TINT, 0.12), hover);
                fg = Theme.ON_ACCENT;
            }
            case DANGER -> {
                top = Theme.blend(Theme.withAlpha(Theme.DANGER, 0.22), Theme.withAlpha(Theme.DANGER, 0.34), hover);
                bottom = top;
                fg = Theme.DANGER;
            }
            case GHOST -> {
                top = Theme.blend(0x00000000, Theme.withAlpha(Theme.TINT, 0.10), hover);
                bottom = top;
                fg = Theme.blend(Theme.TEXT_DIM, Theme.TEXT, hover);
            }
            case SOFT -> {
                top = Theme.blend(Theme.withAlpha(Theme.ACCENT, 0.14), Theme.withAlpha(Theme.ACCENT, 0.24), hover);
                bottom = top;
                fg = Theme.blend(Theme.ACCENT, Theme.ACCENT_HOVER, hover);
            }
            default -> {
                top = Theme.blend(Theme.CARD_HOVER, Theme.blend(Theme.CARD_HOVER, Theme.TINT, 0.10), hover);
                bottom = top;
                fg = Theme.blend(Theme.TEXT, Theme.TEXT_BRIGHT, hover);
            }
        }
        if (!enabled) {
            top = Theme.withAlpha(Theme.TRACK, 0.7);
            bottom = top;
            fg = Theme.FAINT;
        }
        int oy = press > 0.02 ? 1 : 0;
        int colTop = Theme.withAlpha(top, press > 0.02 ? 0.85 : 1);
        int colBottom = Theme.withAlpha(bottom, press > 0.02 ? 0.85 : 1);
        if (style == Style.PRIMARY) roundedGradient(c, x, y + oy, w, h, radius, colTop, colBottom);
        else rounded(c, x, y + oy, w, h, radius, colTop);
        if (style == Style.SECONDARY || style == Style.SOFT) {
            rounded(c, x, y + oy, w, h, radius, Theme.withAlpha(Theme.TINT, 0.09 + 0.05 * hover));
            rounded(c, x + 1, y + oy + 1, w - 2, h - 2, Math.max(1, radius - 1), top);
        }
        int tw = c.textWidth(label);
        if (tw > w - 6) label = ellipsize(c, label, w - 6);
        tw = c.textWidth(label);
        c.text(label, x + (w - tw) / 2, y + oy + (h - 8) / 2, fg);
    }

    public static void switchControl(Canvas c, int x, int y, boolean on, double anim, double hover) {
        int w = SWITCH_W;
        int h = SWITCH_H;
        double a = Theme.clamp01(anim);
        int track = Theme.blend(Theme.TRACK, Theme.ACCENT, a);
        track = Theme.blend(track, Theme.ACCENT_HOVER, hover * 0.25);
        rounded(c, x, y, w, h, h / 2, track);
        int knob = Theme.blend(Theme.MUTED, 0xFFFFFFFF, a);
        int kx = x + 2 + (int) Math.round((w - h) * a);
        if (a > 0.05) {
            rounded(c, kx - 1, y + 1, h - 2, h - 2, (h - 2) / 2, Theme.withAlpha(Theme.ACCENT, 0.25 * a));
        }
        rounded(c, kx, y + 2, h - 4, h - 4, (h - 4) / 2, knob);
    }

    /** Total visual width of {@link #toggle}. */
    public static int toggleWidth(Canvas c, boolean on) {
        return 34 + c.textWidth(on ? "ON" : "OFF");
    }

    /** Draws a compact switch + ON/OFF label inside the given row box (vertically centred). */
    public static void toggle(Canvas c, int x, int y, int w, int h, boolean on, double anim, double hover) {
        switchControl(c, x, y + (h - SWITCH_H) / 2, on, anim, hover);
        String label = on ? "ON" : "OFF";
        c.text(label, x + 34, y + (h - 8) / 2, Theme.blend(Theme.MUTED, on ? Theme.SUCCESS : Theme.MUTED, Theme.clamp01(anim)));
    }

    public static void chip(Canvas c, int x, int y, String text, int fg, int bg) {
        int w = c.textWidth(text) + 12;
        rounded(c, x, y, w, 14, 7, bg);
        c.text(text, x + 6, y + 3, fg);
    }

    public static int chipWidth(Canvas c, String text) {
        return c.textWidth(text) + 12;
    }

    public static void progress(Canvas c, int x, int y, int w, int h, double value, int color) {
        rounded(c, x, y, w, h, h / 2, Theme.TRACK);
        int fill = (int) Math.round(w * Theme.clamp01(value));
        if (fill > 0) rounded(c, x, y, Math.max(h, fill), h, h / 2, color);
    }

    public static void scrollbar(Canvas c, int x, int y, int h, int viewport, int total, int scroll) {
        if (total <= viewport) return;
        rounded(c, x, y, 3, h, 1, Theme.withAlpha(Theme.TINT, 0.06));
        int thumbH = Math.max(24, (int) Math.round((double) h * viewport / total));
        double maxScroll = total - viewport;
        int thumbY = y + (int) Math.round((h - thumbH) * Theme.clamp01(scroll / maxScroll));
        rounded(c, x, thumbY, 3, thumbH, 1, Theme.withAlpha(Theme.TEXT, 0.28));
    }

    public static String ellipsize(Canvas c, String text, int maxWidth) {
        if (text == null) return "";
        if (maxWidth <= 0) return "";
        if (c.textWidth(text) <= maxWidth) return text;
        String ellipsis = "…";
        int ellW = c.textWidth(ellipsis);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            String next = sb.toString() + text.charAt(i);
            if (c.textWidth(next) + ellW > maxWidth) break;
            sb.append(text.charAt(i));
        }
        return sb + ellipsis;
    }

    public static void textRight(Canvas c, String text, int rightX, int y, int color) {
        c.text(text, rightX - c.textWidth(text), y, color);
    }

    public static void textCentered(Canvas c, String text, int cx, int y, int color) {
        c.text(text, cx - c.textWidth(text) / 2, y, color);
    }

    public static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    /**
     * Horizontal slider: track drawn from {@code x} to {@code x + w}; value is mapped
     * between {@code min} and {@code max}. Returns the value the pointer would select
     * (useful for click / drag handling), or NaN when the pointer is outside the
     * (padded) track area.
     */
    public static double sliderValue(int x, int y, int w, double mx, double my, double min, double max) {
        if (mx < x - 6 || mx > x + w + 6 || my < y - 9 || my > y + 15) return Double.NaN;
        double t = Theme.clamp01((mx - x) / Math.max(1, w));
        return min + (max - min) * t;
    }

    public static void slider(Canvas c, int x, int y, int w, double value, double min, double max, int color) {
        double t = Theme.clamp01((value - min) / Math.max(1e-9, max - min));
        rounded(c, x, y + 4, w, 6, 3, Theme.TRACK);
        int fill = (int) Math.round(w * t);
        if (fill > 0) rounded(c, x, y + 4, Math.max(6, fill), 6, 3, color);
        int kx = x + (int) Math.round((w - 8) * t);
        rounded(c, kx - 1, y + 1, 10, 12, 5, Theme.withAlpha(color, 0.35));
        rounded(c, kx, y + 2, 8, 10, 4, 0xFFFFFFFF);
        rounded(c, kx + 1, y + 3, 6, 8, 3, color);
    }

    public static double snap(double value, double min, double max, double step) {
        double v = Math.max(min, Math.min(max, value));
        if (step <= 0) return v;
        return Math.round(v / step) * step;
    }
}
