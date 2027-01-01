package baritonegui.flight;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Live measurements for the current flight. It tracks horizontal distance,
 * fireworks consumed, elytra wear and derives a progress-based forecast once a
 * useful sample window is available.
 */
public final class FlightTracker {

    private boolean running;
    private double distance;
    private long rockets;
    private int durabilityUsed;
    private int lastDurability = -1;
    private double activeSeconds;
    private double lastX;
    private double lastZ;
    private boolean hasLast;
    private long lastTickNanos;
    private int lastWholeSecond = -1;
    private final Deque<Sample> samples = new ArrayDeque<>();

    public void start(double x, double z, int durability) {
        running = true;
        distance = 0;
        rockets = 0;
        durabilityUsed = 0;
        lastDurability = durability >= 0 ? durability : -1;
        activeSeconds = 0;
        lastX = x;
        lastZ = z;
        hasLast = true;
        lastTickNanos = 0;
        lastWholeSecond = -1;
        samples.clear();
    }

    public void reset() {
        running = false;
        samples.clear();
        hasLast = false;
    }

    public boolean isRunning() {
        return running;
    }

    public double distance() {
        return distance;
    }

    public long rocketsUsed() {
        return rockets;
    }

    public int durabilityUsed() {
        return durabilityUsed;
    }

    public double seconds() {
        return activeSeconds;
    }

    public double blocksPerMinute() {
        return activeSeconds > 0 ? distance / activeSeconds * 60.0 : 0;
    }

    /**
     * Advance the tracker one client tick.
     *
     * @param x              player X
     * @param z              player Z
     * @param fallFlying     whether the player is gliding right now
     * @param durability     remaining elytra durability, or -1 when unavailable
     * @param rocketsUsedNow fireworks consumed since the previous tick
     * @param paused         true while the flight is paused / taken over
     * @param active         true when Baritone's elytra process is running
     */
    public void tick(double x, double z, boolean fallFlying, int durability, int rocketsUsedNow,
                     boolean paused, boolean active, long nowNanos) {
        if (!running) return;
        if (lastTickNanos != 0 && !paused && active) {
            double dt = Math.min(0.25, Math.max(0, (nowNanos - lastTickNanos) / 1e9));
            activeSeconds += dt;
        }
        lastTickNanos = nowNanos;

        if (hasLast && !paused) {
            double dx = x - lastX;
            double dz = z - lastZ;
            double step = Math.hypot(dx, dz);
            if (step < 20 && (fallFlying || step > 0.02)) {
                distance += step;
            }
        }
        lastX = x;
        lastZ = z;
        hasLast = true;

        if (rocketsUsedNow > 0 && !paused) {
            rockets += Math.min(4, rocketsUsedNow);
        }
        if (durability >= 0) {
            if (lastDurability >= 0 && durability < lastDurability) {
                int loss = lastDurability - durability;
                if (loss <= 4) durabilityUsed += loss;
            }
            lastDurability = durability;
        }

        if (!paused && active) {
            int whole = (int) Math.floor(activeSeconds);
            if (whole != lastWholeSecond) {
                lastWholeSecond = whole;
                samples.addLast(new Sample(activeSeconds, distance, rockets, durabilityUsed));
                while (samples.size() > 2 && activeSeconds - samples.peekFirst().seconds > 60) {
                    samples.removeFirst();
                }
            }
        }
    }

    /** Progress-based forecast for the remaining distance, or null without enough samples. */
    public Estimate liveEstimate(double remaining) {
        if (samples.size() < 2 || !(remaining >= 0)) return null;
        Sample first = samples.peekFirst();
        Sample last = samples.peekLast();
        double span = last.seconds - first.seconds;
        double progress = last.distance - first.distance;
        if (span < 8 || progress < 16) return null;
        double factor = remaining / progress;
        long rocketsLeft = last.rockets == first.rockets ? -1 : (long) Math.ceil((last.rockets - first.rockets) * factor);
        long wearLeft = last.durability == first.durability ? -1 : (long) Math.ceil((last.durability - first.durability) * factor);
        return new Estimate(Math.round(span * factor), rocketsLeft, wearLeft);
    }

    /** Record the finished trip into the shared profile. */
    public void finish() {
        if (!running) return;
        FlightProfile.get().record(distance, activeSeconds, rockets, durabilityUsed);
        running = false;
        samples.clear();
    }

    public record Estimate(long seconds, long rockets, long durability) {
    }

    private record Sample(double seconds, double distance, long rockets, long durability) {
    }
}
