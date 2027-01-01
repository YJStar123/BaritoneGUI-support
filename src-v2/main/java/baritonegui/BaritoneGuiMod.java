package baritonegui;

import baritonegui.flight.FlightManager;
import baritonegui.ui.Canvas;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;

public class BaritoneGuiMod implements ClientModInitializer {

    public static final Logger LOG = LoggerFactory.getLogger("BaritoneGUI");
    public static final Settings CONFIG = new Settings();
    public static KeyBinding openGuiKey;
    public static KeyBinding flightKey;
    public static KeyBinding pauseKey;

    private static int previousFireworks = -1;
    private static Object previousPlayer;

    @Override
    public void onInitializeClient() {
        LOG.info("BaritoneGUI support mod initializing...");
        FlightManager.init(FabricLoader.getInstance().getConfigDir());
        Settings.load();
        HotkeyManager.setHotkeys(HotkeyConfig.load());

        openGuiKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.baritonegui.open", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_B,
                new KeyBinding.Category(Identifier.of("category.baritonegui"))));
        flightKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.baritonegui.flight", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F6,
                new KeyBinding.Category(Identifier.of("category.baritonegui"))));
        pauseKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.baritonegui.pause", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_U,
                new KeyBinding.Category(Identifier.of("category.baritonegui"))));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null) {
                previousPlayer = null;
                previousFireworks = -1;
            }
            if (client.currentScreen == null) {
                if (openGuiKey.wasPressed()) {
                    client.setScreen(new GuiActionPanel(null));
                } else if (flightKey.wasPressed()) {
                    client.setScreen(new GuiFlightPanel(null));
                } else if (pauseKey.wasPressed() && FlightManager.isFlying()) {
                    String error = FlightManager.togglePause();
                    if (error != null) feedback(error);
                    else if (FlightManager.message() != null) feedback(FlightManager.message());
                }
            }
            HotkeyManager.tick();
            tickFlight(client);
        });

        if (!BaritoneBridge.isAvailable()) {
            LOG.warn("Baritone was NOT detected on the classpath. Hotkeys will not execute until Baritone is installed.");
        } else {
            LOG.info("Baritone detected. GUI hotkeys ready.");
        }

        HudRenderCallback.EVENT.register((drawContext, tickDelta) -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player == null) return;
            Canvas canvas = new UiCanvas(client, drawContext);
            if (FlightHudRenderer.shouldRender(client)) {
                FlightHudRenderer.render(canvas, client);
            }
            String overlay = ChatCapture.currentOverlay();
            if (overlay != null) OverlayRenderer.draw(canvas, overlay);
        });
    }

    private static void tickFlight(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) return;
        boolean inNether = client.world.getRegistryKey() == World.NETHER;
        int durability = elytraDurability(player);
        int fireworks = countFireworks(player);
        int consumed = 0;
        if (previousPlayer == player && previousFireworks >= 0 && fireworks < previousFireworks) {
            consumed = Math.min(4, previousFireworks - fireworks);
        }
        previousPlayer = player;
        previousFireworks = fireworks;
        FlightManager.tick(
                (int) Math.floor(player.getX()),
                (int) Math.floor(player.getY()),
                (int) Math.floor(player.getZ()),
                durability,
                isFallFlying(player),
                inNether,
                consumed,
                worldKey(client, player),
                System.nanoTime());
    }

    private static boolean isFallFlying(ClientPlayerEntity player) {
        try {
            try {
                Method m = player.getClass().getMethod("isGliding");
                Object r = m.invoke(player);
                return r instanceof Boolean && (Boolean) r;
            } catch (NoSuchMethodException e) {
                Method m = player.getClass().getMethod("isFallFlying");
                Object r = m.invoke(player);
                return r instanceof Boolean && (Boolean) r;
            }
        } catch (Throwable ignored) {
            return false;
        }
    }

    static int elytraDurability(ClientPlayerEntity player) {
        ItemStack chest = player.getEquippedStack(EquipmentSlot.CHEST);
        if (chest == null || chest.getItem() != Items.ELYTRA) return -1;
        return Math.max(0, chest.getMaxDamage() - chest.getDamage());
    }

    static int countFireworks(ClientPlayerEntity player) {
        int total = 0;
        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (stack != null && !stack.isEmpty() && stack.getItem() == Items.FIREWORK_ROCKET) {
                total += stack.getCount();
            }
        }
        return total;
    }

    static String worldKey(MinecraftClient client, ClientPlayerEntity player) {
        String dimension = client.world == null ? "?" : client.world.getRegistryKey().getValue().toString();
        String playerName = "";
        try {
            Object profile = player.getGameProfile();
            if (profile != null) {
                try {
                    Method m = profile.getClass().getMethod("name");
                    playerName = String.valueOf(m.invoke(profile));
                } catch (NoSuchMethodException e) {
                    Method m = profile.getClass().getMethod("getName");
                    playerName = String.valueOf(m.invoke(profile));
                }
            }
        } catch (Throwable ignored) {
        }
        return dimension + "|" + playerName + "|" + (client.isInSingleplayer() ? "sp" : "mp");
    }

    /** Send a local chat message as user feedback. */
    public static void feedback(String message) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null && client.inGameHud != null && client.inGameHud.getChatHud() != null) {
            client.inGameHud.getChatHud().addMessage(Text.literal(message));
        }
    }

    /** Mod-wide settings. */
    public static class Settings {
        public boolean notifyInChat = true;
        public boolean exitAfterExecute = false;

        private static Path file() {
            return FabricLoader.getInstance().getConfigDir().resolve("baritonegui_settings.txt");
        }

        public static void load() {
            Path f = file();
            if (!Files.exists(f)) return;
            try (BufferedReader r = Files.newBufferedReader(f)) {
                String line;
                while ((line = r.readLine()) != null) {
                    line = line.trim();
                    if (line.startsWith("exitAfterExecute=")) {
                        CONFIG.exitAfterExecute = Boolean.parseBoolean(line.substring("exitAfterExecute=".length()).trim());
                    }
                }
            } catch (IOException ignored) {
            }
        }

        public static void save() {
            Path f = file();
            try {
                if (f.getParent() != null) Files.createDirectories(f.getParent());
                try (BufferedWriter w = Files.newBufferedWriter(f)) {
                    w.write("exitAfterExecute=" + CONFIG.exitAfterExecute + "\n");
                }
            } catch (IOException ignored) {
            }
        }
    }
}
