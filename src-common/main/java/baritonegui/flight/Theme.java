package baritonegui.flight;

/** Shared visual language: palette, blending and easing curves used by every screen. */
public final class Theme {

    private Theme() {
    }

    // Surfaces
    public static final int PANEL = 0xF2181B24;
    public static final int PANEL_SOLID = 0xFF181B24;
    public static final int SIDEBAR = 0xCC12151C;
    public static final int CARD = 0xB0232836;
    public static final int CARD_HOVER = 0xE02B3245;
    public static final int CARD_ACTIVE = 0xFF333D56;
    public static final int INPUT = 0xFF1D2230;
    public static final int INPUT_FOCUS = 0xFF262D40;
    public static final int TRACK = 0xFF2A3041;
    public static final int BORDER = 0x26FFFFFF;
    public static final int BORDER_SOFT = 0x14FFFFFF;
    public static final int SHADOW = 0x55000000;

    // Text
    public static final int TEXT = 0xFFF3F6FB;
    public static final int TEXT_DIM = 0xFFB7C0D2;
    public static final int MUTED = 0xFF8B95AA;
    public static final int FAINT = 0xFF5E6779;

    // Accents
    public static final int ACCENT = 0xFF7C9CFF;
    public static final int ACCENT_HOVER = 0xFF9AB2FF;
    public static final int ACCENT_2 = 0xFF5EEAD4;
    public static final int SUCCESS = 0xFF4ADE80;
    public static final int WARNING = 0xFFFBBF24;
    public static final int DANGER = 0xFFF87171;
    public static final int FAVORITE = 0xFFFACC15;
    public static final int ON_ACCENT = 0xFF0F1424;

    public static final int[] CATEGORY_ICONS = {
            0xFF7C9CFF, 0xFF5EEAD4, 0xFFFBBF24, 0xFFF472B6, 0xFFA78BFA, 0xFF60A5FA, 0xFF94A3B8, 0xFF34D399, 0xFFFB7185
    };

    public static int blend(int from, int to, double t) {
        if (t <= 0) return from;
        if (t >= 1) return to;
        int a = (int) Math.round(((from >>> 24) & 0xFF) + ((((to >>> 24) & 0xFF) - ((from >>> 24) & 0xFF)) * t));
        int r = (int) Math.round(((from >>> 16) & 0xFF) + ((((to >>> 16) & 0xFF) - ((from >>> 16) & 0xFF)) * t));
        int g = (int) Math.round(((from >>> 8) & 0xFF) + ((((to >>> 8) & 0xFF) - ((from >>> 8) & 0xFF)) * t));
        int b = (int) Math.round((from & 0xFF) + (((to & 0xFF) - (from & 0xFF)) * t));
        return (clamp(a) << 24) | (clamp(r) << 16) | (clamp(g) << 8) | clamp(b);
    }

    public static int withAlpha(int color, double alpha) {
        int a = (int) Math.round(((color >>> 24) & 0xFF) * Math.max(0, Math.min(1, alpha)));
        return (color & 0x00FFFFFF) | (clamp(a) << 24);
    }

    public static int multiplyAlpha(int color, double alpha) {
        int a = (int) Math.round(((color >>> 24) & 0xFF) * Math.max(0, Math.min(1, alpha)));
        return (color & 0x00FFFFFF) | (clamp(a) << 24);
    }

    public static int hsl(float hue, float saturation, float lightness) {
        float h = ((hue % 360f) + 360f) % 360f / 360f;
        float r = lightness + saturation * (lightness < 0.5f ? lightness : 1f - lightness);
        float q = 2f * lightness - r;
        int ri = Math.round(channel(q, r, h + 1f / 3f) * 255f);
        int gi = Math.round(channel(q, r, h) * 255f);
        int bi = Math.round(channel(q, r, h - 1f / 3f) * 255f);
        return 0xFF000000 | (clamp(ri) << 16) | (clamp(gi) << 8) | clamp(bi);
    }

    private static float channel(float q, float p, float t) {
        if (t < 0) t += 1;
        if (t > 1) t -= 1;
        if (t < 1f / 6f) return q + (p - q) * 6 * t;
        if (t < 1f / 2f) return p;
        if (t < 2f / 3f) return q + (p - q) * (2f / 3f - t) * 6;
        return q;
    }

    private static int clamp(int v) {
        return v < 0 ? 0 : Math.min(255, v);
    }

    public static double easeOutCubic(double t) {
        double u = 1 - clamp01(t);
        return 1 - u * u * u;
    }

    public static double easeInCubic(double t) {
        double u = clamp01(t);
        return u * u * u;
    }

    public static double easeOutQuint(double t) {
        double u = 1 - clamp01(t);
        return 1 - u * u * u * u * u;
    }

    public static double easeInOutCubic(double t) {
        double u = clamp01(t);
        return u < 0.5 ? 4 * u * u * u : 1 - Math.pow(-2 * u + 2, 3) / 2;
    }

    public static double easeOutBack(double t) {
        double u = clamp01(t);
        double c1 = 1.70158;
        double c3 = c1 + 1;
        return 1 + c3 * Math.pow(u - 1, 3) + c1 * Math.pow(u - 1, 2);
    }

    public static double clamp01(double t) {
        return t < 0 ? 0 : Math.min(1, t);
    }

    /** Frame-rate independent exponential approach. */
    public static double approach(double current, double target, double dt, double speed) {
        return current + (target - current) * (1 - Math.exp(-dt * speed));
    }
}
