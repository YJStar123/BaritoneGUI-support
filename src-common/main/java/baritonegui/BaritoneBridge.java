package baritonegui;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;

/**
 * Reflection bridge to Baritone's public API.
 *
 * <p>Baritone is an OPTIONAL runtime dependency: nothing in this mod references
 * Baritone classes at compile time, so the mod builds and loads without it and
 * stays compatible across Baritone builds that keep the public
 * {@code baritone.api} surface.
 *
 * <p>Resolved call chain:
 * <pre>
 *   BaritoneAPI.getProvider()
 *     .getPrimaryBaritone()
 *       .getCommandManager().execute(String)
 *       .getElytraProcess().pathTo(Goal) / isLoaded() / isActive() / currentDestination()
 *       .getCustomGoalProcess().setGoal(Goal)
 *       .getPathingBehavior().cancelEverything()
 * </pre>
 */
public final class BaritoneBridge {

    private static boolean initialized = false;
    private static boolean available = false;
    private static Object commandManager = null;
    private static Object primary = null;
    private static Object elytraProcess = null;
    private static Object customGoalProcess = null;
    private static Object pathingBehavior = null;
    private static Object settingsObject = null;
    private static Method executeMethod = null;
    private static Method elytraPathToGoal = null;
    private static Method elytraIsLoaded = null;
    private static Method elytraIsActive = null;
    private static Method elytraCurrentDestination = null;
    private static Method customSetGoal = null;
    private static Method cancelEverything = null;
    private static Constructor<?> goalXZConstructor = null;
    private static Field byLowerNameField = null;

    private BaritoneBridge() {
    }

    private static synchronized void init() {
        if (initialized) return;
        initialized = true;
        try {
            Class<?> api = Class.forName("baritone.api.BaritoneAPI");
            Method getProvider = api.getMethod("getProvider");
            Object provider = getProvider.invoke(null);

            Method getPrimary = provider.getClass().getMethod("getPrimaryBaritone");
            primary = getPrimary.invoke(provider);

            Method getCmd = primary.getClass().getMethod("getCommandManager");
            commandManager = getCmd.invoke(primary);
            executeMethod = commandManager.getClass().getMethod("execute", String.class);

            try {
                Method getElytra = primary.getClass().getMethod("getElytraProcess");
                elytraProcess = getElytra.invoke(primary);
                if (elytraProcess != null) {
                    Class<?> goalClass = Class.forName("baritone.api.pathing.goals.Goal");
                    elytraPathToGoal = elytraProcess.getClass().getMethod("pathTo", goalClass);
                    elytraPathToGoal.setAccessible(true);
                    elytraIsLoaded = elytraProcess.getClass().getMethod("isLoaded");
                    elytraIsLoaded.setAccessible(true);
                    elytraIsActive = elytraProcess.getClass().getMethod("isActive");
                    elytraIsActive.setAccessible(true);
                    try {
                        elytraCurrentDestination = elytraProcess.getClass().getMethod("currentDestination");
                        elytraCurrentDestination.setAccessible(true);
                    } catch (NoSuchMethodException ignored) {
                        elytraCurrentDestination = null;
                    }
                }
            } catch (Throwable t) {
                elytraProcess = null;
                BaritoneGuiMod.LOG.warn("Baritone elytra API unavailable: {}", t.toString());
            }

            try {
                Class<?> goalXZ = Class.forName("baritone.api.pathing.goals.GoalXZ");
                goalXZConstructor = goalXZ.getConstructor(int.class, int.class);
            } catch (Throwable t) {
                goalXZConstructor = null;
            }

            try {
                Method getCustomGoal = primary.getClass().getMethod("getCustomGoalProcess");
                customGoalProcess = getCustomGoal.invoke(primary);
                Class<?> goalClass = Class.forName("baritone.api.pathing.goals.Goal");
                customSetGoal = customGoalProcess.getClass().getMethod("setGoal", goalClass);
                customSetGoal.setAccessible(true);
            } catch (Throwable t) {
                customGoalProcess = null;
                customSetGoal = null;
            }

            try {
                Method getPathing = primary.getClass().getMethod("getPathingBehavior");
                pathingBehavior = getPathing.invoke(primary);
                cancelEverything = pathingBehavior.getClass().getMethod("cancelEverything");
                cancelEverything.setAccessible(true);
            } catch (Throwable t) {
                pathingBehavior = null;
                cancelEverything = null;
            }

            try {
                Method getSettings = api.getMethod("getSettings");
                settingsObject = getSettings.invoke(null);
                if (settingsObject != null) {
                    Field f = settingsObject.getClass().getField("byLowerName");
                    f.setAccessible(true);
                    byLowerNameField = f;
                }
            } catch (Throwable t) {
                settingsObject = null;
                byLowerNameField = null;
            }

            available = commandManager != null && executeMethod != null;
            BaritoneGuiMod.LOG.info("Baritone API bridged successfully. elytra={}",
                    elytraProcess != null ? "yes" : "no");
        } catch (Throwable t) {
            available = false;
            BaritoneGuiMod.LOG.warn("Baritone not found / could not be bridged: {}", t.toString());
        }
    }

    public static boolean isAvailable() {
        init();
        return available;
    }

    /** Execute a Baritone command (without the leading dot). Returns success. */
    public static boolean execute(String command) {
        init();
        if (!available || command == null || command.trim().isEmpty()) return false;
        if (command.startsWith(".")) command = command.substring(1);
        try {
            if (commandManager == null || executeMethod == null) init();
            if (commandManager == null || executeMethod == null) return false;
            Object result = executeMethod.invoke(commandManager, command);
            return result instanceof Boolean ? (Boolean) result : true;
        } catch (Throwable t) {
            BaritoneGuiMod.LOG.error("Failed to execute Baritone command '{}': {}", command, t.toString());
            return false;
        }
    }

    /** Convenience: cancel any current Baritone pathing/process. */
    public static boolean stop() {
        return execute("cancel");
    }

    // ---- Elytra process ------------------------------------------------------

    /** True when Baritone exposes an elytra process we can drive. */
    public static boolean elytraAvailable() {
        init();
        return elytraProcess != null && elytraPathToGoal != null && goalXZConstructor != null;
    }

    /** True when the native elytra pathfinder loaded on this system. */
    public static boolean elytraLoaded() {
        init();
        if (elytraProcess == null || elytraIsLoaded == null) return false;
        try {
            Object r = elytraIsLoaded.invoke(elytraProcess);
            return r instanceof Boolean && (Boolean) r;
        } catch (Throwable t) {
            return false;
        }
    }

    /** True while Baritone's elytra process currently controls the player. */
    public static boolean elytraActive() {
        init();
        if (elytraProcess == null || elytraIsActive == null) return false;
        try {
            Object r = elytraIsActive.invoke(elytraProcess);
            return r instanceof Boolean && (Boolean) r;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Start (or redirect) Baritone's elytra flight to an X/Z target. */
    public static boolean elytraPathTo(int x, int z) {
        init();
        if (!elytraAvailable()) return false;
        try {
            Object goal = goalXZConstructor.newInstance(x, z);
            if (customSetGoal != null && customGoalProcess != null) {
                try {
                    customSetGoal.invoke(customGoalProcess, goal);
                } catch (Throwable ignored) {
                }
            }
            elytraPathToGoal.invoke(elytraProcess, goal);
            return true;
        } catch (Throwable t) {
            BaritoneGuiMod.LOG.error("elytraPathTo({}, {}) failed: {}", x, z, t.toString());
            return false;
        }
    }

    /** Current destination X of the elytra process, or Integer.MIN_VALUE when unknown. */
    public static int elytraDestinationX() {
        Object dest = currentDestination();
        if (dest == null) return Integer.MIN_VALUE;
        try {
            return ((Number) dest.getClass().getMethod("getX").invoke(dest)).intValue();
        } catch (Throwable t) {
            try {
                return ((Number) dest.getClass().getMethod("x").invoke(dest)).intValue();
            } catch (Throwable ignored) {
                return Integer.MIN_VALUE;
            }
        }
    }

    public static int elytraDestinationZ() {
        Object dest = currentDestination();
        if (dest == null) return Integer.MIN_VALUE;
        try {
            return ((Number) dest.getClass().getMethod("getZ").invoke(dest)).intValue();
        } catch (Throwable t) {
            try {
                return ((Number) dest.getClass().getMethod("z").invoke(dest)).intValue();
            } catch (Throwable ignored) {
                return Integer.MIN_VALUE;
            }
        }
    }

    private static Object currentDestination() {
        init();
        if (elytraProcess == null || elytraCurrentDestination == null) return null;
        try {
            return elytraCurrentDestination.invoke(elytraProcess);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Stop Baritone pathing (including the elytra process if it is running). */
    public static boolean cancelEverything() {
        init();
        if (pathingBehavior == null || cancelEverything == null) return false;
        try {
            Object r = cancelEverything.invoke(pathingBehavior);
            return !(r instanceof Boolean) || (Boolean) r;
        } catch (Throwable t) {
            BaritoneGuiMod.LOG.warn("cancelEverything failed: {}", t.toString());
            return false;
        }
    }

    // ---- Settings (live Baritone Settings object) ----------------------------

    /** Read a Baritone setting by name; returns null when unavailable. */
    public static Object getSetting(String name) {
        init();
        Object setting = findSetting(name);
        if (setting == null) return null;
        try {
            return setting.getClass().getMethod("get").invoke(setting);
        } catch (Throwable t) {
            try {
                Field value = setting.getClass().getField("value");
                return value.get(setting);
            } catch (Throwable ignored) {
                return null;
            }
        }
    }

    /** Write a Baritone setting by name (boolean/integer/double/long/String). */
    public static boolean setSetting(String name, Object value) {
        init();
        Object setting = findSetting(name);
        if (setting == null) return false;
        try {
            Field valueField = setting.getClass().getField("value");
            Object current = valueField.get(setting);
            Object converted = convert(current, value);
            if (converted == null) return false;
            valueField.set(setting, converted);
            return true;
        } catch (Throwable t) {
            BaritoneGuiMod.LOG.warn("Failed to set Baritone setting {}: {}", name, t.toString());
            return false;
        }
    }

    private static Object findSetting(String name) {
        if (settingsObject == null || byLowerNameField == null || name == null) return null;
        try {
            Map<?, ?> map = (Map<?, ?>) byLowerNameField.get(settingsObject);
            if (map == null) return null;
            return map.get(name.toLowerCase(java.util.Locale.ROOT));
        } catch (Throwable t) {
            return null;
        }
    }

    private static Object convert(Object current, Object value) {
        if (current == null) return value;
        if (current instanceof Boolean) {
            if (value instanceof Boolean) return value;
            return Boolean.parseBoolean(String.valueOf(value));
        }
        if (current instanceof Integer) {
            if (value instanceof Number) return ((Number) value).intValue();
            try {
                return Integer.parseInt(String.valueOf(value).trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        if (current instanceof Long) {
            if (value instanceof Number) return ((Number) value).longValue();
            try {
                return Long.parseLong(String.valueOf(value).trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        if (current instanceof Double) {
            if (value instanceof Number) return ((Number) value).doubleValue();
            try {
                return Double.parseDouble(String.valueOf(value).trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        if (current instanceof Float) {
            if (value instanceof Number) return ((Number) value).floatValue();
            try {
                return Float.parseFloat(String.valueOf(value).trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        if (current instanceof String) return String.valueOf(value);
        return value;
    }
}
