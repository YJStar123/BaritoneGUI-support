package baritonegui;

import baritonegui.flight.Theme;
import baritonegui.ui.Ui;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/** Renders the transient toast used for Baritone hints and mod feedback. */
public final class OverlayRenderer {

    private OverlayRenderer() {
    }

    public static void draw(DrawContext g, String text) {
        if (text == null || text.isEmpty()) return;
        UiCanvas c = new UiCanvas(MinecraftClient.getInstance(), g);
        draw(c, text);
    }

    public static void draw(baritonegui.ui.Canvas c, String text) {
        if (text == null) return;
        String clean = text.replaceAll("§.", "");
        if (clean.isEmpty()) return;
        String shown = Ui.ellipsize(c, clean, Math.max(40, c.width() - 60));
        int w = Math.min(c.width() - 24, Math.max(c.textWidth(shown) + 28, 60));
        int x = (c.width() - w) / 2;
        int y = 16;
        Ui.shadow(c, x, y, w, 22, 11);
        Ui.rounded(c, x, y, w, 22, 11, Theme.withAlpha(Theme.ACCENT, 0.35));
        Ui.rounded(c, x + 1, y + 1, w - 2, 20, 10, Theme.PANEL_SOLID);
        Ui.rounded(c, x + 9, y + 8, 5, 5, 3, Theme.ACCENT_2);
        c.text(Ui.ellipsize(c, clean, w - 36), x + 19, y + 7, Theme.TEXT);
    }
}
