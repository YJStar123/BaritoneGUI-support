package baritonegui.flight;

import baritonegui.Lang;
import baritonegui.ui.Canvas;
import baritonegui.ui.Ui;

import java.util.Locale;

/**
 * Shared appearance controls (panel size, zoom ratio, opacity, light/dark theme)
 * drawn inside both the main GUI's settings screen and the flight panel.
 *
 * <p>Rows compress automatically when the caller provides a tight height budget
 * (small game windows at high zoom), so the block never overflows its panel.
 */
public final class AppearanceUi {

    public static final int HEADER_H = 20;
    public static final int ROW_H = 32;
    public static final int FOOTER_H = 28;
    private static final int LABEL_W = 72;
    private static final int VALUE_W = 46;

    private AppearanceUi() {
    }

    public static int height() {
        return height(0);
    }

    public static int height(int maxH) {
        return HEADER_H + rowHeight(maxH) * 4 + FOOTER_H;
    }

    private static int rowHeight(int maxH) {
        if (maxH <= 0) return ROW_H;
        int avail = Math.max(100, maxH);
        return Math.max(19, Math.min(ROW_H, (avail - HEADER_H - FOOTER_H) / 4));
    }

    private static String t(String key, String fallback) {
        return Lang.tx(key, fallback).getString();
    }

    private static int trackX(int x) {
        return x + LABEL_W + 6;
    }

    private static int trackW(int w) {
        return Math.max(24, w - LABEL_W - 6 - VALUE_W - 4);
    }

    private static int rowY(int y, int row, int rh) {
        return y + HEADER_H + row * rh;
    }

    private static int sliderY(int ry, int rh) {
        return ry + Math.max(2, (rh - 14) / 2);
    }

    private static int textY(int ry, int rh) {
        return ry + Math.max(2, (rh - 8) / 2);
    }

    private static int footerY(int y, int rh) {
        return y + HEADER_H + rh * 4 + Math.max(2, (FOOTER_H - 20) / 2);
    }

    public static void draw(Canvas c, int x, int y, int w, int mx, int my) {
        draw(c, x, y, w, 0, mx, my);
    }

    public static void draw(Canvas c, int x, int y, int w, int maxH, int mx, int my) {
        FlightSettings s = FlightManager.settings;
        int rh = rowHeight(maxH);
        Ui.rounded(c, x, y, w, height(maxH), 10, Theme.withAlpha(Theme.INPUT, 0.80));
        c.text(t("baritonegui.appear.title", "界面外观"), x + 8, y + 6, Theme.ACCENT);
        String hint = t("baritonegui.appear.hint", "点击或拖动滑块调整");
        if (c.textWidth(hint) < w - 110) {
            Ui.textRight(c, hint, x + w - 8, y + 6, Theme.FAINT);
        }

        int tx = trackX(x);
        int tw = trackW(w);
        drawSlider(c, s, x, y, rh, tx, tw, w, 0, "baritonegui.appear.size", "大小",
                s.uiSize, 0.75, 1.30, 0.05, Theme.ACCENT);
        drawSlider(c, s, x, y, rh, tx, tw, w, 1, "baritonegui.appear.scale", "比例",
                s.uiScale, 0.75, 1.40, 0.05, Theme.ACCENT_2);
        drawSlider(c, s, x, y, rh, tx, tw, w, 2, "baritonegui.appear.opacity", "透明度",
                s.uiOpacity, 0.35, 1.00, 0.05, Theme.WARNING);

        // Row 3: theme selector (dark / light)
        int ry = rowY(y, 3, rh);
        c.text(t("baritonegui.appear.theme", "亮暗色"), x + 8, textY(ry, rh), Theme.TEXT_DIM);
        int segW = Math.min(62, Math.max(44, (w - LABEL_W - 12) / 2 - 4));
        int bx = x + LABEL_W + 6;
        int bh = Math.min(20, Math.max(16, rh - 4));
        int by = ry + (rh - bh) / 2;
        boolean dark = s.uiDark;
        boolean hovDark = Ui.inside(mx, my, bx, by, segW, bh);
        boolean hovLight = Ui.inside(mx, my, bx + segW + 6, by, segW, bh);
        Ui.button(c, bx, by, segW, bh, t("baritonegui.appear.dark", "深色"), dark ? Ui.Style.PRIMARY : Ui.Style.SECONDARY, hovDark ? 1 : 0, 0, true);
        Ui.button(c, bx + segW + 6, by, segW, bh, t("baritonegui.appear.light", "浅色"), dark ? Ui.Style.SECONDARY : Ui.Style.PRIMARY, hovLight ? 1 : 0, 0, true);

        // Footer: reset
        int fy = footerY(y, rh);
        int rw = Math.min(96, w - 16);
        boolean hovReset = Ui.inside(mx, my, x + 8, fy, rw, 20);
        Ui.button(c, x + 8, fy, rw, 20, t("baritonegui.appear.reset", "恢复默认"), Ui.Style.GHOST, hovReset ? 1 : 0, 0, true);
        String desc = dark ? t("baritonegui.appear.themeDarkDesc", "当前：深色主题") : t("baritonegui.appear.themeLightDesc", "当前：浅色主题");
        if (c.textWidth(desc) < w - rw - 28) {
            Ui.textRight(c, desc, x + w - 8, fy + 6, Theme.MUTED);
        }
    }

    private static void drawSlider(Canvas c, FlightSettings s, int x, int y, int rh, int tx, int tw, int w, int row,
                                   String key, String fallback, double value, double min, double max,
                                   double step, int color) {
        int ry = rowY(y, row, rh);
        c.text(t(key, fallback), x + 8, textY(ry, rh), Theme.TEXT_DIM);
        Ui.slider(c, tx, sliderY(ry, rh), tw, value, min, max, color);
        String pct = String.format(Locale.ROOT, "%d%%", (int) Math.round(value * 100));
        Ui.textRight(c, pct, x + w - 8, textY(ry, rh), Theme.TEXT);
    }

    /**
     * Handles a click / drag at logical coordinates. Returns true when a control
     * changed a value (callers keep forwarding drags while the pointer is down).
     */
    public static boolean click(int x, int y, int w, int mx, int my) {
        return click(x, y, w, 0, mx, my);
    }

    public static boolean click(int x, int y, int w, int maxH, int mx, int my) {
        FlightSettings s = FlightManager.settings;
        int rh = rowHeight(maxH);
        int tx = trackX(x);
        int tw = trackW(w);
        boolean changed = false;
        double[][] sliders = {
                {s.uiSize, 0.75, 1.30, 0.05},
                {s.uiScale, 0.75, 1.40, 0.05},
                {s.uiOpacity, 0.35, 1.00, 0.05},
        };
        for (int i = 0; i < 3; i++) {
            int ry = rowY(y, i, rh);
            int sy = sliderY(ry, rh);
            double t = Ui.sliderValue(tx, sy, tw, mx, my, 0, 1);
            if (!Double.isNaN(t)) {
                double min = sliders[i][1];
                double max = sliders[i][2];
                double step = sliders[i][3];
                double v = Ui.snap(min + (max - min) * t, min, max, step);
                if (i == 0) s.uiSize = v;
                else if (i == 1) s.uiScale = v;
                else s.uiOpacity = v;
                changed = true;
                break;
            }
        }
        if (!changed) {
            int ry = rowY(y, 3, rh);
            int segW = Math.min(62, Math.max(44, (w - LABEL_W - 12) / 2 - 4));
            int bx = x + LABEL_W + 6;
            int bh = Math.min(20, Math.max(16, rh - 4));
            int by = ry + (rh - bh) / 2;
            if (Ui.inside(mx, my, bx, by, segW, bh)) {
                if (s.uiDark) changed = true;
                s.uiDark = true;
            } else if (Ui.inside(mx, my, bx + segW + 6, by, segW, bh)) {
                if (!s.uiDark) changed = true;
                s.uiDark = false;
            } else {
                int fy = footerY(y, rh);
                int rw = Math.min(96, w - 16);
                if (Ui.inside(mx, my, x + 8, fy, rw, 20)) {
                    s.resetUi();
                    return true;
                }
            }
        }
        if (changed) {
            s.applyUi();
            s.save();
        }
        return changed;
    }
}
