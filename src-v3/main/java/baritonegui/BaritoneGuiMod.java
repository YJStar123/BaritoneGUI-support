package baritonegui;

import baritonegui.flight.FlightManager;
import baritonegui.ui.Canvas;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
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
    public static KeyMapping openGuiKey;
    public static KeyMapping flightKey;
    public static KeyMapping pauseKey;

    private static int previousFireworks = -1;
    private static Object previousPlayer;

    @Override
    public void onInitializeClient() {
        LOG.info("BaritoneGUI support mod initializing...");
        FlightManager.init(FabricLoader.getInstance().getConfigDir());
        Settings.load();
        HotkeyManager.setHotkeys(HotkeyConfig.load());

        KeyMapping.Category category = new KeyMapping.Category(Identifier.fromNamespaceAndPath("baritonegui", "general"));
        openGuiKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.baritonegui.open", BaritoneGuiCompat.keyType(), Keys.KEY_B, category));
        flightKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.baritonegui.flight", BaritoneGuiCompat.keyType(), Keys.KEY_F6, category));
        pauseKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.baritonegui.pause", BaritoneGuiCompat.keyType(), Keys.KEY_U, category));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null) {
                previousPlayer = null;
                previousFireworks = -1;
            }
            if (BaritoneGuiCompat.currentScreen(client) == null) {
                if (openGuiKey.consumeClick()) {
                    BaritoneGuiCompat.openScreen(client, new GuiActionPanel(null));
                } else if (flightKey.consumeClick()) {
                    BaritoneGuiCompat.openScreen(client, new GuiFlightPanel(null));
                } else if (pauseKey.consumeClick() && FlightManager.isFlying()) {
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

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("baritonegui", "hud"), (extractor, delta) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null) return;
            Canvas canvas = new UiCanvas(client, extractor);
            if (FlightHudRenderer.shouldRender(client)) {
                FlightHudRenderer.render(canvas, client);
            }
            String overlay = ChatCapture.currentOverlay();
            if (overlay != null) OverlayRenderer.draw(canvas, overlay);
        });
    }

    private static void tickFlight(Minecraft client) {
        LocalPlayer player = client.player;
        if (player == null || client.level == null) return;
        boolean inNether = client.level.dimension() == Level.NETHER;
        int durability = elytraDurability(player);
        int fireworks = countFireworks(player);
        int consumed = 0;
        if (previousPlayer == player && previousFireworks >= 0 && fireworks < previousFireworks) {
            consumed = Math.min(4, previousFireworks - fireworks);
        }
        previousPlayer = player;
        previousFireworks = fireworks;
        String worldKey = worldKey(client, player);
        FlightManager.tick(
                (int) Math.floor(player.getX()),
                (int) Math.floor(player.getY()),
                (int) Math.floor(player.getZ()),
                durability,
                player.isFallFlying(),
                inNether,
                consumed,
                worldKey,
                System.nanoTime());
    }

    static int elytraDurability(LocalPlayer player) {
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (chest == null || chest.getItem() != Items.ELYTRA) return -1;
        return Math.max(0, chest.getMaxDamage() - chest.getDamageValue());
    }

    static int countFireworks(LocalPlayer player) {
        int total = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack != null && !stack.isEmpty() && stack.getItem() == Items.FIREWORK_ROCKET) {
                total += stack.getCount();
            }
        }
        return total;
    }

    static String worldKey(Minecraft client, LocalPlayer player) {
        String dimension = client.level == null ? "?" : client.level.dimension().identifier().toString();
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
        ServerData server = client.getCurrentServer();
        String serverKey = server != null ? server.ip : "local";
        return dimension + "|" + playerName + "|" + serverKey;
    }

    /** Send a local chat message as user feedback. */
    public static void feedback(String message) {
        Minecraft client = Minecraft.getInstance();
        if (client == null) return;
        net.minecraft.client.gui.components.ChatComponent chat = BaritoneGuiCompat.chat(client);
        if (chat != null) chat.addClientSystemMessage(net.minecraft.network.chat.Component.literal(message));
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
