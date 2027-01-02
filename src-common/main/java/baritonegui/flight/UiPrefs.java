package baritonegui.flight;

/**
 * Convenience accessors for the shared interface-appearance preferences
 * (panel size, zoom ratio, opacity and light/dark palette). All screen layout
 * works in <em>logical</em> coordinates: {@code logical = screenPixels / zoom},
 * while {@link baritonegui.ui.Canvas#setZoom(float)} applies the pixel scaling.
 */
public final class UiPrefs {

    private UiPrefs() {
    }

    public static FlightSettings settings() {
        return FlightManager.settings;
    }

    /** Global zoom factor (0.75 .. 1.40). */
    public static double zoom() {
        double z = FlightManager.settings.uiScale;
        return Math.max(0.5, Math.min(2.0, z));
    }

    public static float zoomF() {
        return (float) zoom();
    }

    /** Panel size factor (0.75 .. 1.30). */
    public static double size() {
        double z = FlightManager.settings.uiSize;
        return Math.max(0.6, Math.min(1.6, z));
    }

    public static int logicalW(int screenWidth) {
        return (int) Math.max(1, Math.round(screenWidth / zoom()));
    }

    public static int logicalH(int screenHeight) {
        return (int) Math.max(1, Math.round(screenHeight / zoom()));
    }

    /** Converts a raw mouse coordinate into logical panel coordinates. */
    public static int toLogical(double raw) {
        return (int) Math.floor(raw / zoom());
    }
}
