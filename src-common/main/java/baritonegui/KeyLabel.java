package baritonegui;

/** Resolves the display name of a (possibly version-specific) key mapping via reflection. */
public final class KeyLabel {

    private KeyLabel() {
    }

    public static String of(Object keyMapping, String fallback) {
        if (keyMapping == null) return fallback;
        String[] methods = {"getTranslatedKeyMessage", "getBoundKeyLocalizedText", "getKeyLocalizedText", "getLocalizedKeyText"};
        for (String name : methods) {
            try {
                Object r = keyMapping.getClass().getMethod(name).invoke(keyMapping);
                String s = text(r);
                if (s != null && !s.isEmpty()) return s;
            } catch (Throwable ignored) {
            }
        }
        return fallback;
    }

    private static String text(Object value) {
        if (value == null) return null;
        if (value instanceof String) return (String) value;
        try {
            Object r = value.getClass().getMethod("getString").invoke(value);
            return r == null ? null : r.toString();
        } catch (Throwable ignored) {
            return String.valueOf(value);
        }
    }
}
