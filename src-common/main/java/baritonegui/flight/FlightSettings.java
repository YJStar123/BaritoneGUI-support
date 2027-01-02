package baritonegui.flight;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Persistent preferences for the elytra flight panel, HUD and exploration. */
public final class FlightSettings {

    private static final FlightSettings INSTANCE = new FlightSettings();

    // HUD
    public boolean hud = true;
    public int hudAnchor = 4;
    public int hudOffsetX = 0;
    public int hudOffsetY = 0;
    public boolean useTenThousands = true;

    // Flight
    public double fireworkSpeed = 1.2;
    public int rocketSlot = 9;
    public int foodSlot = 6;
    public boolean refillHotbar = true;

    // Exploration
    public int surveyCenterX = 0;
    public int surveyCenterZ = 0;
    public boolean surveyCenterSet = false;
    public int surveyRadius = 2048;
    public int surveySpacing = 512;
    public int surveyLimit = 0;
    public int surveySwitchDistance = 96;
    public boolean surveyRandom = true;
    public int surveyMinLeg = 512;
    public int surveyMaxLeg = 4096;
    public int surveyDirection = 0;
    public boolean surveyClockwise = true;

    // Interface appearance (shared by the main panel and the flight panel)
    public boolean uiDark = true;
    public double uiOpacity = 1.0;
    public double uiScale = 1.0;
    public double uiSize = 1.0;

    private Path file;

    private FlightSettings() {
    }

    public static FlightSettings get() {
        return INSTANCE;
    }

    public void load(Path path) {
        this.file = path;
        if (path == null || !Files.isRegularFile(path)) return;
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(path)) {
            p.load(r);
        } catch (IOException | IllegalArgumentException e) {
            return;
        }
        hud = readBool(p, "hud", hud);
        hudAnchor = readInt(p, "hudAnchor", hudAnchor, 0, 8);
        hudOffsetX = readInt(p, "hudOffsetX", hudOffsetX, -10000, 10000);
        hudOffsetY = readInt(p, "hudOffsetY", hudOffsetY, -10000, 10000);
        useTenThousands = readBool(p, "useTenThousands", useTenThousands);
        fireworkSpeed = readDouble(p, "fireworkSpeed", fireworkSpeed, 0.0, 10.0);
        rocketSlot = readInt(p, "rocketSlot", rocketSlot, 1, 9);
        foodSlot = readInt(p, "foodSlot", foodSlot, 1, 9);
        refillHotbar = readBool(p, "refillHotbar", refillHotbar);
        surveyCenterX = readInt(p, "surveyCenterX", surveyCenterX, -30000000, 30000000);
        surveyCenterZ = readInt(p, "surveyCenterZ", surveyCenterZ, -30000000, 30000000);
        surveyCenterSet = readBool(p, "surveyCenterSet", surveyCenterSet);
        surveyRadius = readInt(p, "surveyRadius", surveyRadius, 160, 1000000);
        surveySpacing = readInt(p, "surveySpacing", surveySpacing, 160, 16384);
        surveyLimit = readInt(p, "surveyLimit", surveyLimit, 0, 100000);
        surveySwitchDistance = readInt(p, "surveySwitchDistance", surveySwitchDistance, 52, 8192);
        surveyRandom = readBool(p, "surveyRandom", surveyRandom);
        surveyMinLeg = readInt(p, "surveyMinLeg", surveyMinLeg, 64, 2000000);
        surveyMaxLeg = readInt(p, "surveyMaxLeg", surveyMaxLeg, 64, 2000000);
        surveyDirection = readInt(p, "surveyDirection", surveyDirection, 0, 3);
        surveyClockwise = readBool(p, "surveyClockwise", surveyClockwise);
        uiDark = readBool(p, "uiDark", uiDark);
        uiOpacity = readDouble(p, "uiOpacity", uiOpacity, 0.35, 1.0);
        uiScale = readDouble(p, "uiScale", uiScale, 0.75, 1.40);
        uiSize = readDouble(p, "uiSize", uiSize, 0.75, 1.30);
        applyUi();
    }

    /** Pushes the palette and opacity preferences into {@link Theme}. */
    public void applyUi() {
        Theme.apply(uiDark, uiOpacity);
    }

    /** Restores the default appearance and persists it. */
    public void resetUi() {
        uiDark = true;
        uiOpacity = 1.0;
        uiScale = 1.0;
        uiSize = 1.0;
        applyUi();
        save();
    }

    public void save() {
        if (file == null) return;
        Properties p = new Properties();
        p.setProperty("hud", Boolean.toString(hud));
        p.setProperty("hudAnchor", Integer.toString(hudAnchor));
        p.setProperty("hudOffsetX", Integer.toString(hudOffsetX));
        p.setProperty("hudOffsetY", Integer.toString(hudOffsetY));
        p.setProperty("useTenThousands", Boolean.toString(useTenThousands));
        p.setProperty("fireworkSpeed", Double.toString(fireworkSpeed));
        p.setProperty("rocketSlot", Integer.toString(rocketSlot));
        p.setProperty("foodSlot", Integer.toString(foodSlot));
        p.setProperty("refillHotbar", Boolean.toString(refillHotbar));
        p.setProperty("surveyCenterX", Integer.toString(surveyCenterX));
        p.setProperty("surveyCenterZ", Integer.toString(surveyCenterZ));
        p.setProperty("surveyCenterSet", Boolean.toString(surveyCenterSet));
        p.setProperty("surveyRadius", Integer.toString(surveyRadius));
        p.setProperty("surveySpacing", Integer.toString(surveySpacing));
        p.setProperty("surveyLimit", Integer.toString(surveyLimit));
        p.setProperty("surveySwitchDistance", Integer.toString(surveySwitchDistance));
        p.setProperty("surveyRandom", Boolean.toString(surveyRandom));
        p.setProperty("surveyMinLeg", Integer.toString(surveyMinLeg));
        p.setProperty("surveyMaxLeg", Integer.toString(surveyMaxLeg));
        p.setProperty("surveyDirection", Integer.toString(surveyDirection));
        p.setProperty("surveyClockwise", Boolean.toString(surveyClockwise));
        p.setProperty("uiDark", Boolean.toString(uiDark));
        p.setProperty("uiOpacity", Double.toString(uiOpacity));
        p.setProperty("uiScale", Double.toString(uiScale));
        p.setProperty("uiSize", Double.toString(uiSize));
        try {
            if (file.getParent() != null) Files.createDirectories(file.getParent());
            try (Writer w = Files.newBufferedWriter(file)) {
                p.store(w, "BaritoneGUI flight settings");
            }
        } catch (IOException ignored) {
        }
    }

    private static boolean readBool(Properties p, String key, boolean def) {
        String v = p.getProperty(key);
        return v == null ? def : Boolean.parseBoolean(v);
    }

    private static int readInt(Properties p, String key, int def, int min, int max) {
        try {
            int v = Integer.parseInt(p.getProperty(key, Integer.toString(def)).trim());
            return Math.max(min, Math.min(max, v));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static double readDouble(Properties p, String key, double def, double min, double max) {
        try {
            double v = Double.parseDouble(p.getProperty(key, Double.toString(def)).trim());
            return Double.isFinite(v) ? Math.max(min, Math.min(max, v)) : def;
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
