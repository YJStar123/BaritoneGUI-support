package baritonegui.ui;

import baritonegui.flight.Theme;

/**
 * Reusable immediate-mode drawing helpers built only on {@link Canvas}, so every
 * Minecraft mapping generation shares the same visual language.
 */
public final class Ui {

    private Ui() {
    }

    public static int pad(int value) {
        return value;
    }

    public static void rounded(Canvas c, int x, int y, int w, int h, int radius, int color) {
        if (w <= 0 || h <= 0 || (color >>> 24) == 0) return;
        int r = Math.min(radius, Math.min(w, h) / 2);
        if (r <= 1) {
            c.fill(x, y, x + w, y + h, color);
            return;
        }
        c.fill(x + r, y, x + w - r, y + h, color);
        c.fill(x, y + r, x + w, y + h - r, color);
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
        c.gradient(x + r, y, x + w - r, y + h, top, bottom);
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            int inset = r - (int) Math.round(Math.sqrt(Math.max(0, (double) r * r - dy * dy)));
            int colTop = Theme.blend(top, bottom, (double) i / h);
            int colBottom = Theme.blend(top, bottom, (double) (h - 1 - i) / h);
            c.fill(x + inset, y + i, x + w - inset, y + i + 1, colTop);
            c.fill(x + inset, y + h - 1 - i, x + w - inset, y + h - i, colBottom);
        }
        for (int i = r; i < h - r; i++) {
            int col = Theme.blend(top, bottom, (double) i / Math.max(1, h - 1));
            c.fill(x, y + i, x + w, y + i + 1, col);
        }
    }

    public static void shadow(Canvas c, int x, int y, int w, int h, int radius) {
        for (int i = 4; i >= 1; i--) {
            rounded(c, x - i, y - i + 3, w + i * 2, h + i * 2, radius + i, Theme.withAlpha(0xFF000000, 0.045 * (5 - i)));
        }
    }

    public static void panel(Canvas c, int x, int y, int w, int h, int radius) {
        shadow(c, x, y, w, h, radius);
        rounded(c, x, y, w, h, radius, Theme.withAlpha(0xFF8FA3C8, 0.22));
        rounded(c, x + 1, y + 1, w - 2, h - 2, Math.max(1, radius - 1), Theme.PANEL);
        // Subtle top sheen inside the panel.
        c.fill(x + radius, y + 1, x + w - radius, y + 2, Theme.withAlpha(0xFFFFFFFF, 0.06));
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
                top = Theme.blend(Theme.ACCENT, Theme.blend(Theme.ACCENT, 0xFFFFFFFF, 0.22), hover);
                bottom = Theme.blend(Theme.blend(Theme.ACCENT, Theme.ACCENT_2, 0.35), Theme.blend(Theme.ACCENT, 0xFFFFFFFF, 0.12), hover);
                fg = Theme.ON_ACCENT;
            }
            case DANGER -> {
                top = Theme.blend(Theme.withAlpha(Theme.DANGER, 0.22), Theme.withAlpha(Theme.DANGER, 0.34), hover);
                bottom = top;
                fg = Theme.DANGER;
            }
            case GHOST -> {
                top = Theme.blend(0x00000000, Theme.withAlpha(0xFFFFFFFF, 0.08), hover);
                bottom = top;
                fg = Theme.blend(Theme.TEXT_DIM, Theme.TEXT, hover);
            }
            case SOFT -> {
                top = Theme.blend(Theme.withAlpha(Theme.ACCENT, 0.14), Theme.withAlpha(Theme.ACCENT, 0.24), hover);
                bottom = top;
                fg = Theme.blend(Theme.ACCENT, Theme.ACCENT_HOVER, hover);
            }
            default -> {
                top = Theme.blend(Theme.CARD_HOVER, Theme.blend(Theme.CARD_HOVER, 0xFFFFFFFF, 0.10), hover);
                bottom = top;
                fg = Theme.blend(Theme.TEXT, 0xFFFFFFFF, hover);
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
            rounded(c, x, y + oy, w, h, radius, Theme.withAlpha(0xFFFFFFFF, 0.07 + 0.05 * hover));
            rounded(c, x + 1, y + oy + 1, w - 2, h - 2, Math.max(1, radius - 1), top);
        }
        int tw = c.textWidth(label);
        c.text(label, x + (w - tw) / 2, y + oy + (h - 8) / 2, fg);
    }

    public static void switchControl(Canvas c, int x, int y, boolean on, double anim, double hover) {
        int w = 28;
        int h = 15;
        int track = Theme.blend(Theme.TRACK, Theme.ACCENT, anim);
        track = Theme.blend(track, Theme.ACCENT_HOVER, hover * 0.25);
        rounded(c, x, y, w, h, h / 2, track);
        int knob = Theme.blend(0xFF9AA4B8, 0xFFFFFFFF, anim);
        int kx = x + 2 + (int) Math.round((w - h) * anim);
        rounded(c, kx, y + 2, h - 4, h - 4, (h - 4) / 2, knob);
        if (anim > 0.05) {
            rounded(c, kx - 1, y + 1, h - 2, h - 2, (h - 2) / 2, Theme.withAlpha(Theme.ACCENT, 0.25 * anim));
            rounded(c, kx, y + 2, h - 4, h - 4, (h - 4) / 2, knob);
        }
    }

    public static void toggle(Canvas c, int x, int y, int w, int h, boolean on, double anim, double hover) {
        switchControl(c, x, y + (h - 15) / 2, on, anim, hover);
        String label = on ? "ON" : "OFF";
        c.text(label, x + 34, y + (h - 8) / 2, Theme.blend(Theme.MUTED, on ? Theme.SUCCESS : Theme.MUTED, anim));
    }

    public static void chip(Canvas c, int x, int y, String text, int fg, int bg) {
        int w = c.textWidth(text) + 12;
        rounded(c, x, y, w, 14, 7, bg);
        c.text(text, x + 6, y + 3, fg);
        // caller measures with chipWidth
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
        rounded(c, x, y, 3, h, 1, Theme.withAlpha(0xFFFFFFFF, 0.05));
        int thumbH = Math.max(24, (int) Math.round((double) h * viewport / total));
        double maxScroll = total - viewport;
        int thumbY = y + (int) Math.round((h - thumbH) * Theme.clamp01(scroll / maxScroll));
        rounded(c, x, thumbY, 3, thumbH, 1, Theme.withAlpha(Theme.TEXT, 0.28));
    }

    public static String ellipsize(Canvas c, String text, int maxWidth) {
        if (text == null) return "";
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
}
