package baritonegui;


import java.util.HashMap;
import java.util.Map;

/** Friendly names for GLFW key codes (independent of Minecraft mappings). */
public final class KeyNames {

    private static final Map<Integer, String> NAMES = new HashMap<>();

    static {
        for (int c = 'A'; c <= 'Z'; c++) NAMES.put(c, String.valueOf((char) c));
        for (int c = '0'; c <= '9'; c++) NAMES.put(c, String.valueOf((char) c));

        NAMES.put(Keys.KEY_SPACE, "Space");
        NAMES.put(Keys.KEY_APOSTROPHE, "'");
        NAMES.put(Keys.KEY_COMMA, ",");
        NAMES.put(Keys.KEY_MINUS, "-");
        NAMES.put(Keys.KEY_PERIOD, ".");
        NAMES.put(Keys.KEY_SLASH, "/");
        NAMES.put(Keys.KEY_SEMICOLON, ";");
        NAMES.put(Keys.KEY_EQUAL, "=");
        NAMES.put(Keys.KEY_LEFT_BRACKET, "[");
        NAMES.put(Keys.KEY_BACKSLASH, "\\");
        NAMES.put(Keys.KEY_RIGHT_BRACKET, "]");
        NAMES.put(Keys.KEY_GRAVE_ACCENT, "`");
        NAMES.put(Keys.KEY_ESCAPE, "Esc");
        NAMES.put(Keys.KEY_ENTER, "Enter");
        NAMES.put(Keys.KEY_TAB, "Tab");
        NAMES.put(Keys.KEY_BACKSPACE, "Backspace");
        NAMES.put(Keys.KEY_INSERT, "Insert");
        NAMES.put(Keys.KEY_DELETE, "Delete");
        NAMES.put(Keys.KEY_RIGHT, "Right");
        NAMES.put(Keys.KEY_LEFT, "Left");
        NAMES.put(Keys.KEY_DOWN, "Down");
        NAMES.put(Keys.KEY_UP, "Up");
        NAMES.put(Keys.KEY_PAGE_UP, "PageUp");
        NAMES.put(Keys.KEY_PAGE_DOWN, "PageDown");
        NAMES.put(Keys.KEY_HOME, "Home");
        NAMES.put(Keys.KEY_END, "End");
        NAMES.put(Keys.KEY_CAPS_LOCK, "CapsLock");
        NAMES.put(Keys.KEY_SCROLL_LOCK, "ScrollLock");
        NAMES.put(Keys.KEY_NUM_LOCK, "NumLock");
        NAMES.put(Keys.KEY_PRINT_SCREEN, "PrintScreen");
        NAMES.put(Keys.KEY_PAUSE, "Pause");
        NAMES.put(Keys.KEY_LEFT_SHIFT, "LShift");
        NAMES.put(Keys.KEY_RIGHT_SHIFT, "RShift");
        NAMES.put(Keys.KEY_LEFT_CONTROL, "LCtrl");
        NAMES.put(Keys.KEY_RIGHT_CONTROL, "RCtrl");
        NAMES.put(Keys.KEY_LEFT_ALT, "LAlt");
        NAMES.put(Keys.KEY_RIGHT_ALT, "RAlt");
        NAMES.put(Keys.KEY_LEFT_SUPER, "LSuper");
        NAMES.put(Keys.KEY_RIGHT_SUPER, "RSuper");
        NAMES.put(Keys.KEY_MENU, "Menu");

        for (int i = 0; i <= 9; i++) NAMES.put(Keys.KEY_KP_0 + i, "Num" + i);
        for (int i = 1; i <= 25; i++) NAMES.put(Keys.KEY_F1 + (i - 1), "F" + i);
    }

    public static String name(int code) {
        if (code < 0) return Lang.tx("baritonegui.key.none", "无").getString();
        String s = NAMES.get(code);
        if (s != null) return s;
        return "Key#" + code;
    }

    private KeyNames() {
    }
}
