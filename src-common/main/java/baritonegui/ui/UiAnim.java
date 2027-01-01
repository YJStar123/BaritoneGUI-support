package baritonegui.ui;

/** Frame-rate independent 0..1 eased value used for hover, focus and toggle animations. */
public final class UiAnim {

    private double value;
    private long lastNanos;
    private long pressNanos;
    private boolean pressed;

    public double update(boolean target, double speed) {
        long now = System.nanoTime();
        double dt = lastNanos == 0 ? 0.016 : Math.min(0.08, Math.max(0, (now - lastNanos) / 1e9));
        lastNanos = now;
        value += ((target ? 1 : 0) - value) * (1 - Math.exp(-dt * speed));
        if (Math.abs((target ? 1 : 0) - value) < 0.001) value = target ? 1 : 0;
        return value;
    }

    public double value() {
        return value;
    }

    public void set(double v) {
        this.value = v;
        this.lastNanos = 0;
    }

    public void press() {
        this.pressNanos = System.nanoTime();
        this.pressed = true;
    }

    /** 0..1 decaying after a click, for a small press flash. */
    public double pressPulse() {
        if (!pressed) return 0;
        double t = (System.nanoTime() - pressNanos) / 220_000_000.0;
        if (t >= 1) {
            pressed = false;
            return 0;
        }
        return 1 - t;
    }

    public float frameDelta() {
        long now = System.nanoTime();
        double dt = lastNanos == 0 ? 0.016 : Math.min(0.08, Math.max(0, (now - lastNanos) / 1e9));
        return (float) dt;
    }
}
