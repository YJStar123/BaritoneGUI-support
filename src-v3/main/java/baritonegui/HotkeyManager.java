package baritonegui;

import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Holds the active hotkey list and triggers Baritone commands on key edges. */
public class HotkeyManager {

    private static List<Hotkey> hotkeys = new ArrayList<>();
    private static final Map<String, Boolean> prevPressed = new HashMap<>();

    public static void setHotkeys(List<Hotkey> list) {
        hotkeys = list;
    }

    public static List<Hotkey> getHotkeys() {
        return hotkeys;
    }

    public static void tick() {
        Minecraft client = Minecraft.getInstance();
        if (client == null) return;
        if (BaritoneGuiCompat.currentScreen(client) != null) {
            prevPressed.clear();
            return;
        }
        boolean ctrl = BaritoneGuiCompat.keyDown(client, Keys.KEY_LEFT_CONTROL) || BaritoneGuiCompat.keyDown(client, Keys.KEY_RIGHT_CONTROL);
        boolean alt = BaritoneGuiCompat.keyDown(client, Keys.KEY_LEFT_ALT) || BaritoneGuiCompat.keyDown(client, Keys.KEY_RIGHT_ALT);
        boolean shift = BaritoneGuiCompat.keyDown(client, Keys.KEY_LEFT_SHIFT) || BaritoneGuiCompat.keyDown(client, Keys.KEY_RIGHT_SHIFT);

        for (Hotkey h : hotkeys) {
            if (!h.enabled || !HotkeyRules.isAssigned(h)) {
                prevPressed.put(h.id, false);
                continue;
            }
            boolean down = BaritoneGuiCompat.keyDown(client, h.keyCode);
            boolean wasDown = prevPressed.getOrDefault(h.id, false);
            boolean modifiersMatch = (ctrl == h.ctrl) && (alt == h.alt) && (shift == h.shift);
            if (down && !wasDown && modifiersMatch) {
                trigger(h);
            }
            prevPressed.put(h.id, down);
        }
    }

    private static void trigger(Hotkey h) {
        boolean ok = BaritoneBridge.execute(h.command);
        if (BaritoneGuiMod.CONFIG.notifyInChat) {
            if (ok) {
                BaritoneGuiMod.feedback(Lang.tx1("baritonegui.feedback.exec", "[BaritoneGUI] 执行: %s", h.command).getString());
            } else {
                BaritoneGuiMod.feedback(Lang.tx1("baritonegui.feedback.execFail", "[BaritoneGUI] 执行失败(确认Baritone已安装): %s", h.command).getString());
            }
        }
        BaritoneGuiMod.LOG.info("Hotkey '{}' triggered command '{}' -> success={}", h.label, h.command, ok);
    }
}
