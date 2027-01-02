package baritonegui;

import baritonegui.flight.FlightFormat;
import baritonegui.flight.FlightManager;
import baritonegui.flight.FlightSettings;
import baritonegui.flight.Theme;
import baritonegui.ui.Canvas;
import baritonegui.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;

/** Compact in-game HUD for the active flight or exploration. */
public final class FlightHudRenderer {

    private FlightHudRenderer() {
    }

    public static boolean shouldRender(Minecraft client) {
        if (!FlightManager.settings.hud) return false;
        if (client.player == null) return false;
        if (BaritoneGuiCompat.hudHidden(client)) return false;
        Object screen = BaritoneGuiCompat.currentScreen(client);
        if (screen != null && !(screen instanceof ChatScreen)) return false;
        return FlightManager.isFlying() || FlightManager.isSurveyActive();
    }

    public static void render(Canvas c, Minecraft client) {
        FlightSettings s = FlightManager.settings;
        double remaining = FlightManager.remainingXZ((int) Math.floor(client.player.getX()), (int) Math.floor(client.player.getZ()));
        boolean paused = FlightManager.isPaused();
        String time;
        if (paused) {
            time = Lang.tx("baritonegui.hud.paused", "已暂停").getString();
        } else {
            long eta = FlightManager.displayedSeconds(remaining);
            time = eta >= 0 ? FlightFormat.compactDuration(eta) : "--";
        }
        String dist = FlightFormat.compactDistance(remaining, s.useTenThousands, false);
        String content = time + "  ·  " + dist;
        if (FlightManager.isSurveyActive()) {
            content += "  ·  " + Lang.tx1("baritonegui.hud.explore", "探索 %s", FlightManager.surveyReached() + 1).getString();
        }
        // The pill always hugs its text but never grows past the screen edges.
        int viewportW = Math.max(24, c.width());
        int maxW = Math.max(24, viewportW - 16);
        String shown = Ui.ellipsize(c, content, Math.max(8, maxW - 24));
        int w = Math.min(maxW, c.textWidth(shown) + 24);
        int h = 18;
        int x = anchorAxis(s.hudAnchor % 3, viewportW, w, s.hudOffsetX);
        int y = anchorY(s.hudAnchor, c.height(), h, s.hudOffsetY);
        Ui.rounded(c, x, y, w, h, 8, Theme.withAlpha(Theme.PANEL_SOLID, 0.82));
        Ui.rounded(c, x, y, w, h, 8, Theme.withAlpha(Theme.TINT, 0.08));
        Ui.rounded(c, x + 1, y + 1, w - 2, h - 2, 7, Theme.withAlpha(Theme.PANEL_SOLID, 0.86));
        int dot = paused ? Theme.WARNING : Theme.SUCCESS;
        if (!paused) {
            double pulse = 0.65 + 0.35 * (0.5 + 0.5 * Math.sin(System.nanoTime() / 2.6e8));
            Ui.rounded(c, x + 7, y + 6, 6, 6, 3, Theme.withAlpha(dot, pulse));
        } else {
            Ui.rounded(c, x + 7, y + 6, 6, 6, 3, dot);
        }
        c.text(shown, x + 17, y + 5, paused ? Theme.WARNING : Theme.TEXT);
    }

    private static int anchorAxis(int align, int viewport, int extent, int offset) {
        int edge = Math.max(0, viewport - extent);
        int margin = Math.min(8, edge / 2);
        int origin = switch (align) {
            case 0 -> margin;
            case 2 -> edge - margin;
            default -> edge / 2;
        };
        return Math.max(0, Math.min(edge, origin + offset));
    }

    private static int anchorY(int anchor, int viewport, int extent, int offset) {
        int origin = anchorAxis(anchor / 3, viewport, extent, 0);
        if (anchor == 4) origin = Math.min(origin + 26, Math.max(0, viewport - extent));
        return Math.max(0, Math.min(Math.max(0, viewport - extent), origin + offset));
    }
}
