package com.pockyl.diegesis.impl.client.render;

/**
 * The size of the smooth pass's fine target, in its own pixels. What it draws (an open book that sways, a page being turned)
 * covers a box that differs by a pixel or two in nearly every frame, and making a target anew for each costs more than drawing
 * into it. So the target grows in steps and keeps its size while the box fits, and only the part in use is drawn on; one far
 * too large for a while is given up for a fitting one.
 */
public final class FineSize {
    /** Sizes are whole steps: 64 pixels of the screen at four samples each way. */
    public static final int STEP = 256;
    /** The target keeps both its largest width and height up to this many pixels, or {@link #ROOM} times what is needed. */
    public static final long KEPT_PIXELS = 12_000_000L;
    private static final double ROOM = 1.5;
    /** Draws in a row that a target more than twice too large is kept: a turned page is back long before. */
    public static final int PATIENCE = 120;

    private int width;
    private int height;
    private int loose;

    /** Makes room for a box of {@code neededWidth} x {@code neededHeight}; true when the size changed. */
    public boolean fit(int neededWidth, int neededHeight) {
        int snugWidth = stepped(neededWidth);
        int snugHeight = stepped(neededHeight);
        long snug = (long) snugWidth * snugHeight;
        if (neededWidth <= width && neededHeight <= height) {
            loose = (long) width * height > 2 * snug ? loose + 1 : 0;
            if (loose < PATIENCE) {
                return false;
            }
            width = snugWidth;
            height = snugHeight;
        } else {
            int widest = Math.max(width, snugWidth);
            int highest = Math.max(height, snugHeight);
            boolean both = (long) widest * highest <= Math.max(KEPT_PIXELS, (long) (snug * ROOM));
            width = both ? widest : snugWidth;
            height = both ? highest : snugHeight;
        }
        loose = 0;
        return true;
    }

    /** Forgets the size: the target is gone. */
    public void clear() {
        width = 0;
        height = 0;
        loose = 0;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    private static int stepped(int pixels) {
        return (pixels + STEP - 1) / STEP * STEP;
    }
}
