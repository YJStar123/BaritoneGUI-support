package baritonegui.flight;

/**
 * Shared visual language: palette, blending and easing curves used by every screen.
 *
 * <p>The palette is switchable at runtime ({@link #apply(boolean, double)}) so both
 * GUIs can offer a dark / light theme and a surface opacity regulator. All fields are
 * plain static ints so the draw code can keep referencing them directly.
 */
public final class Theme {

    private Theme() {
    }

    // Surfaces
    public static int PANEL = 0xF2181B24;
    public static int PANEL_SOLID = 0xFF181B24;
    public static int SIDEBAR = 0xCC12151C;
    public static int CARD = 0xB0232836;
    public static int CARD_HOVER = 0xE02B3245;
    public static int CARD_ACTIVE = 0xFF333D56;
    public static int INPUT = 0xFF1D2230;
    public static int INPUT_FOCUS = 0xFF262D40;
    public static int TRACK = 0xFF2A3041;
    public static int BORDER = 0x26FFFFFF;
    public static int BORDER_SOFT = 0x14FFFFFF;
    public static int SHADOW = 0x55000000;
    /** Generic low-alpha tint (white on dark, black on light) for hover fills and highlights. */
    public static int TINT = 0xFFFFFFFF;
    /** Screen dimming color behind an open panel. */
    public static int OVERLAY = 0xFF07090E;

    // Text
    public static int TEXT = 0xFFF3F6FB;
    public static int TEXT_DIM = 0xFFB7C0D2;
    public static int MUTED = 0xFF8B95AA;
    public static int FAINT = 0xFF5E6779;
    /** Emphasised text: brighter than TEXT on dark, deeper than TEXT on light. */
    public static int TEXT_BRIGHT = 0xFFFFFFFF;

    // Accents
    public static int ACCENT = 0xFF7C9CFF;
    public static int ACCENT_HOVER = 0xFF9AB2FF;
    public static int ACCENT_2 = 0xFF5EEAD4;
    public static int SUCCESS = 0xFF4ADE80;
    public static int WARNING = 0xFFFBBF24;
    public static int DANGER = 0xFFF87171;
    public static int FAVORITE = 0xFFFACC15;
    public static int ON_ACCENT = 0xFF0F1424;

    public static int[] CATEGORY_ICONS = {
            0xFF7C9CFF, 0xFF5EEAD4, 0xFFFBBF24, 0xFFF472B6, 0xFFA78BFA, 0xFF60A5FA, 0xFF94A3B8, 0xFF34D399, 0xFFFB7185
    };

    private static final int[] DARK_ICONS = {
            0xFF7C9CFF, 0xFF5EEAD4, 0xFFFBBF24, 0xFFF472B6, 0xFFA78BFA, 0xFF60A5FA, 0xFF94A3B8, 0xFF34D399, 0xFFFB7185
    };
    private static final int[] LIGHT_ICONS = {
            0xFF4C6EF5, 0xFF0D9488, 0xFFD97706, 0xFFDB2777, 0xFF7C3AED, 0xFF2563EB, 0xFF64748B, 0xFF059669, 0xFFE11D48
    };

    public static boolean isDark() {
        return dark;
    }

    private static boolean dark = true;

    /** Applies the dark/light palette and scales surface transparency by {@code opacity}. */
    public static void apply(boolean darkMode, double opacity) {
        dark = darkMode;
        double op = Math.max(0.35, Math.min(1.0, opacity));
        if (darkMode) {
            PANEL = 0xF2181B24;
            PANEL_SOLID = 0xFF181B24;
            SIDEBAR = 0xCC12151C;
            CARD = 0xB0232836;
            CARD_HOVER = 0xE02B3245;
            CARD_ACTIVE = 0xFF333D56;
            INPUT = 0xFF1D2230;
            INPUT_FOCUS = 0xFF262D40;
            TRACK = 0xFF2A3041;
            BORDER = 0x26FFFFFF;
            BORDER_SOFT = 0x14FFFFFF;
            SHADOW = 0x55000000;
            TINT = 0xFFFFFFFF;
            OVERLAY = 0xFF07090E;
            TEXT = 0xFFF3F6FB;
            TEXT_DIM = 0xFFB7C0D2;
            MUTED = 0xFF8B95AA;
            FAINT = 0xFF5E6779;
            TEXT_BRIGHT = 0xFFFFFFFF;
            ACCENT = 0xFF7C9CFF;
            ACCENT_HOVER = 0xFF9AB2FF;
            ACCENT_2 = 0xFF5EEAD4;
            SUCCESS = 0xFF4ADE80;
            WARNING = 0xFFFBBF24;
            DANGER = 0xFFF87171;
            FAVORITE = 0xFFFACC15;
            ON_ACCENT = 0xFF0F1424;
            CATEGORY_ICONS = DARK_ICONS.clone();
        } else {
            PANEL = 0xF6F5F7FC;
            PANEL_SOLID = 0xFFF5F7FC;
            SIDEBAR = 0xCCE7EBF5;
            CARD = 0xC4FFFFFF;
            CARD_HOVER = 0xF0FFFFFF;
            CARD_ACTIVE = 0xFFE1E8F8;
            INPUT = 0xFFEDF1F9;
            INPUT_FOCUS = 0xFFF9FBFF;
            TRACK = 0xFFD8DEEB;
            BORDER = 0x261E293B;
            BORDER_SOFT = 0x141E293B;
            SHADOW = 0x33101828;
            TINT = 0xFF000000;
            OVERLAY = 0xFF1B2433;
            TEXT = 0xFF1B2233;
            TEXT_DIM = 0xFF3D475C;
            MUTED = 0xFF6B7489;
            FAINT = 0xFF939CB0;
            TEXT_BRIGHT = 0xFF070B14;
            ACCENT = 0xFF4C6EF5;
            ACCENT_HOVER = 0xFF6F8CF8;
            ACCENT_2 = 0xFF0D9488;
            SUCCESS = 0xFF15803D;
            WARNING = 0xFFB45309;
            DANGER = 0xFFDC2626;
            FAVORITE = 0xFFCA8A04;
            ON_ACCENT = 0xFFFFFFFF;
            CATEGORY_ICONS = LIGHT_ICONS.clone();
        }
        // Surface opacity: scales the alpha of every background surface.
        PANEL = withAlpha(PANEL, op);
        PANEL_SOLID = withAlpha(PANEL_SOLID, op);
        SIDEBAR = withAlpha(SIDEBAR, op);
        CARD = withAlpha(CARD, op);
        CARD_HOVER = withAlpha(CARD_HOVER, op);
        CARD_ACTIVE = withAlpha(CARD_ACTIVE, op);
        INPUT = withAlpha(INPUT, op);
        INPUT_FOCUS = withAlpha(INPUT_FOCUS, op);
        TRACK = withAlpha(TRACK, op);
        SHADOW = withAlpha(SHADOW, op);
    }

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
