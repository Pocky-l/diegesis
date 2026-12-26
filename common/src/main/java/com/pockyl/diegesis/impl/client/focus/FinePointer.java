package com.pockyl.diegesis.impl.client.focus;

/**
 * The cursor between the GUI's pixels. The game hands a screen its place cut to whole ones while drawing, up to four or more pixels of
 * the window each, but tells the exact place with every movement: a frame without a movement then put what the cursor drags
 * back by a part of a GUI pixel, and a slowly dragged book jerked to and fro.
 */
public final class FinePointer {
    private FinePointer() {
    }

    /**
     * The exact place along one axis: {@code raw} of the window's {@code window} pixels, on a GUI {@code gui} wide. {@code whole} is
     * the place the game gave; it stands where it is not that of the mouse (a mod's own cursor, for a controller).
     */
    public static double exact(double raw, int window, int gui, int whole) {
        if (window <= 0) {
            return whole;
        }
        double exact = raw * gui / window;
        return (int) exact == whole ? exact : whole;
    }
}
