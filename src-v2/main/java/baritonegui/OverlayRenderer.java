package baritonegui;

import baritonegui.flight.Theme;
import baritonegui.ui.Canvas;
import baritonegui.ui.Ui;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/** Renders the transient toast used for Baritone hints and mod feedback. */
public final class OverlayRenderer {

    private OverlayRenderer() {
    }

    public static void draw(DrawContext ctx, String text) {
        if (text == null || text.isEmpty()) return;
        Canvas c = new UiCanvas(MinecraftClient.getInstance(), ctx);
        draw(c, text);
    }

    public static void draw(Canvas c, String text) {
        if (text == null) return;
        String clean = text.replaceAll("§.", "");
        if (clean.isEmpty()) return;
        int w = Math.min(c.width() - 24, Math.max(c.textWidth(clean) + 28, 60));
        int x = (c.width() - w) / 2;
        int y = 16;
        Ui.shadow(c, x, y, w, 22, 11);
        Ui.rounded(c, x, y, w, 22, 11, Theme.withAlpha(0xFF8FA3C8, 0.35));
        Ui.rounded(c, x + 1, y + 1, w - 2, 20, 10, 0xEE181B24);
        Ui.rounded(c, x + 9, y + 8, 5, 5, 3, Theme.ACCENT_2);
        c.text(Ui.ellipsize(c, clean, w - 36), x + 19, y + 7, Theme.TEXT);
    }
}
