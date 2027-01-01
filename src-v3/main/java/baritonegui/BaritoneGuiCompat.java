package baritonegui;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.Screen;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Small reflection shims for API differences between Minecraft 26.1, 26.2 and
 * 26.3 (screen accessors, HUD accessor, key type names). All of these exist in
 * every 26.x release, only their location changed.
 */
public final class BaritoneGuiCompat {

    private BaritoneGuiCompat() {
    }

    public static Screen currentScreen(Minecraft mc) {
        try {
            Field f = Minecraft.class.getField("screen");
            Object v = f.get(mc);
            return v instanceof Screen ? (Screen) v : null;
        } catch (Throwable ignored) {
        }
        try {
            Method m = mc.gui.getClass().getMethod("screen");
            Object v = m.invoke(mc.gui);
            return v instanceof Screen ? (Screen) v : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void openScreen(Minecraft mc, Screen screen) {
        try {
            Method m = Minecraft.class.getMethod("setScreen", Screen.class);
            m.invoke(mc, screen);
            return;
        } catch (Throwable ignored) {
        }
        try {
            Method m = mc.gui.getClass().getMethod("setScreen", Screen.class);
            m.invoke(mc.gui, screen);
        } catch (Throwable t) {
            BaritoneGuiMod.LOG.warn("Unable to switch screen: {}", t.toString());
        }
    }

    public static ChatComponent chat(Minecraft mc) {
        try {
            Field hudField = mc.gui.getClass().getField("hud");
            Object hud = hudField.get(mc.gui);
            Method getChat = hud.getClass().getMethod("getChat");
            Object chat = getChat.invoke(hud);
            return chat instanceof ChatComponent ? (ChatComponent) chat : null;
        } catch (Throwable ignored) {
        }
        try {
            Method getChat = mc.gui.getClass().getMethod("getChat");
            Object chat = getChat.invoke(mc.gui);
            return chat instanceof ChatComponent ? (ChatComponent) chat : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static boolean hudHidden(Minecraft mc) {
        try {
            Field hudField = mc.gui.getClass().getField("hud");
            Object hud = hudField.get(mc.gui);
            Method isHidden = hud.getClass().getMethod("isHidden");
            Object r = isHidden.invoke(hud);
            return r instanceof Boolean && (Boolean) r;
        } catch (Throwable ignored) {
        }
        try {
            Field f = mc.options.getClass().getField("hideGui");
            Object r = f.get(mc.options);
            return r instanceof Boolean && (Boolean) r;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean keyDown(Minecraft mc, int key) {
        try {
            Method m = InputConstants.class.getMethod("isKeyDown", int.class);
            Object r = m.invoke(null, key);
            return r instanceof Boolean && (Boolean) r;
        } catch (Throwable ignored) {
        }
        try {
            Method m = InputConstants.class.getMethod("isKeyDown", com.mojang.blaze3d.platform.Window.class, int.class);
            Object r = m.invoke(null, mc.getWindow(), key);
            return r instanceof Boolean && (Boolean) r;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static InputConstants.Type keyType() {
        try {
            return InputConstants.Type.valueOf("KEYBOARD");
        } catch (IllegalArgumentException e) {
            return InputConstants.Type.valueOf("KEYSYM");
        }
    }
}
