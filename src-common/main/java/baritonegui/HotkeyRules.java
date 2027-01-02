package baritonegui;

import java.util.List;

/** Shared hotkey combination / conflict rules (no Minecraft dependencies). */
public final class HotkeyRules {

    private HotkeyRules() {
    }

    /** True for raw modifier key codes (Ctrl/Alt/Shift/Super), which never form a valid binding. */
    public static boolean isModifierKey(int code) {
        return code == Keys.KEY_LEFT_SHIFT || code == Keys.KEY_RIGHT_SHIFT
                || code == Keys.KEY_LEFT_CONTROL || code == Keys.KEY_RIGHT_CONTROL
                || code == Keys.KEY_LEFT_ALT || code == Keys.KEY_RIGHT_ALT
                || code == Keys.KEY_LEFT_SUPER || code == Keys.KEY_RIGHT_SUPER;
    }

    public static boolean isAssigned(Hotkey h) {
        return h != null && h.keyCode >= 0 && !isModifierKey(h.keyCode);
    }

    /** True when both hotkeys listen to the exact same key + modifier combination. */
    public static boolean sameCombo(Hotkey a, Hotkey b) {
        if (a == null || b == null) return false;
        return a.keyCode == b.keyCode && a.ctrl == b.ctrl && a.alt == b.alt && a.shift == b.shift;
    }

    private static boolean sameIdentity(Hotkey a, Hotkey b) {
        if (a == b) return true;
        return a != null && b != null && a.id != null && a.id.equals(b.id);
    }

    /**
     * Conflict check against the other entries of {@code list}. The candidate itself
     * (matched by object identity or id) is ignored, unassigned bindings are ignored
     * and a binding only conflicts with another <em>enabled</em> binding.
     */
    public static boolean conflicts(List<Hotkey> list, Hotkey candidate) {
        if (list == null || candidate == null) return false;
        if (!candidate.enabled || !isAssigned(candidate)) return false;
        for (Hotkey h : list) {
            if (sameIdentity(h, candidate)) continue;
            if (h == null || !h.enabled || !isAssigned(h)) continue;
            if (sameCombo(h, candidate)) return true;
        }
        return false;
    }
}
