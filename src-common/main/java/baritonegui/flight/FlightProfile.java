package baritonegui.flight;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Historical flight data shared across trips. A trip must cover at least a few
 * hundred blocks before it contributes, so a short hop cannot poison the
 * per-block averages used to forecast distant flights.
 */
public final class FlightProfile {

    private static final FlightProfile INSTANCE = new FlightProfile();

    private double totalDistance;
    private double totalSeconds;
    private long totalRockets;
    private long totalDurability;
    private int trips;
    private Path file;

    private FlightProfile() {
    }

    public static FlightProfile get() {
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
        try {
            totalDistance = Double.parseDouble(p.getProperty("totalDistance", "0"));
            totalSeconds = Double.parseDouble(p.getProperty("totalSeconds", "0"));
            totalRockets = Long.parseLong(p.getProperty("totalRockets", "0"));
            totalDurability = Long.parseLong(p.getProperty("totalDurability", "0"));
            trips = Integer.parseInt(p.getProperty("trips", "0"));
        } catch (NumberFormatException ignored) {
            totalDistance = totalSeconds = 0;
            totalRockets = totalDurability = 0;
            trips = 0;
        }
    }

    public void save() {
        if (file == null) return;
        Properties p = new Properties();
        p.setProperty("totalDistance", Double.toString(totalDistance));
        p.setProperty("totalSeconds", Double.toString(totalSeconds));
        p.setProperty("totalRockets", Long.toString(totalRockets));
        p.setProperty("totalDurability", Long.toString(totalDurability));
        p.setProperty("trips", Integer.toString(trips));
        try {
            if (file.getParent() != null) Files.createDirectories(file.getParent());
            try (Writer w = Files.newBufferedWriter(file)) {
                p.store(w, "BaritoneGUI flight profile");
            }
        } catch (IOException ignored) {
        }
    }

    public void record(double distance, double seconds, long rockets, long durability) {
        if (!(distance >= 128) || !(seconds >= 4) || !Double.isFinite(distance) || !Double.isFinite(seconds)) return;
        totalDistance += distance;
        totalSeconds += seconds;
        totalRockets += Math.max(0, rockets);
        totalDurability += Math.max(0, durability);
        trips++;
        save();
    }

    public boolean hasData() {
        return trips > 0 && totalDistance >= 128 && totalSeconds > 0;
    }

    /** Forecast for a distance using historical averages, or null when data is insufficient. */
    public Estimate estimate(double distance) {
        if (!hasData() || !(distance >= 0)) return null;
        double blocksPerSecond = totalDistance / totalSeconds;
        if (blocksPerSecond <= 0) return null;
        double seconds = distance / blocksPerSecond;
        long rockets = Math.round(distance * totalRockets / totalDistance);
        long durability = Math.round(distance * totalDurability / totalDistance);
        return new Estimate(Math.round(seconds), rockets, durability);
    }

    public Summary summary() {
        return new Summary(totalDistance, totalSeconds, totalRockets, totalDurability, trips);
    }

    /** File-name-safe encoding for world + player keys. */
    public static String safeKey(String raw) {
        try {
            return URLEncoder.encode(raw == null ? "unknown" : raw, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "unknown";
        }
    }

    public static String decodeKey(String encoded) {
        try {
            return URLDecoder.decode(encoded, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return encoded;
        }
    }

    public record Estimate(long seconds, long rockets, long durability) {
    }

    public record Summary(double blocks, double seconds, long rockets, long durability, int trips) {
        public double blocksPerMinute() {
            return seconds > 0 ? blocks / seconds * 60.0 : 0;
        }
    }
}
