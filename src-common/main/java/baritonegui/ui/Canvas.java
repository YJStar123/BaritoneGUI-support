package baritonegui.ui;

/** Minimal drawing surface implemented by each Minecraft mapping generation. */
public interface Canvas {

    int width();

    int height();

    void fill(int x1, int y1, int x2, int y2, int color);

    /** Vertical gradient: {@code top} at y1, {@code bottom} at y2. */
    void gradient(int x1, int y1, int x2, int y2, int top, int bottom);

    void text(String text, int x, int y, int color, boolean shadow);

    void text(String text, int x, int y, int color);

    int textWidth(String text);

    int lineHeight();

    void enableScissor(int x1, int y1, int x2, int y2);

    void disableScissor();

    /** Push a translation on the pose stack (for slide / press effects). */
    void push();

    void translate(float x, float y);

    void pop();

    /**
     * Applies an additional global zoom factor to every following draw call of the
     * current frame (logical coordinates stay the same, pixels scale by {@code zoom}).
     */
    void setZoom(float zoom);
}
