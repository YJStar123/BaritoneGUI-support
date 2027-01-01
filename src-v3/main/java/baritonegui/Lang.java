package baritonegui;

import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;

/** Small i18n helper with literal fallbacks when a key is absent. */
public final class Lang {

    private Lang() {
    }

    private static boolean has(String key) {
        return Language.getInstance().has(key);
    }

    public static Component tx(String key, String fallback) {
        return has(key) ? Component.translatable(key) : Component.literal(fallback);
    }

    public static Component tx1(String key, String fallback, Object a) {
        return has(key) ? Component.translatable(key, a) : Component.literal(String.format(fallback, a));
    }

    public static Component tx2(String key, String fallback, Object a, Object b) {
        return has(key) ? Component.translatable(key, a, b) : Component.literal(String.format(fallback, a, b));
    }
}
