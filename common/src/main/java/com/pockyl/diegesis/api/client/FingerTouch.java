package com.pockyl.diegesis.api.client;

/**
 * A finger on a flat face in the world, for a display worked by touch in VR: told once a frame where the fingertip is before the
 * face, it says when the finger hovers, goes down, drags and comes up. The library runs one for every node with
 * {@code "touch_screen": true}; a mod runs its own for a device held in the hand ({@link WorldHand#tip}). Plain numbers, no
 * Minecraft types: any unit does, as long as all lengths are in it. Experimental, see {@link TrackedHand}.
 *
 * <p>Nothing stops a real finger, so it goes on through the face and comes back out of it. The rules:
 * <ul>
 * <li>It goes down only by coming through the face from the front inside its edges. A finger that comes in from the side or from
 *     behind presses nothing until it was well out in front again.</li>
 * <li>Once down it stays down however deep it goes, until it is a little way out in front ({@link #LIFT}) or past the edges by a
 *     margin ({@link #EDGE}). A trembling hand at the face makes one touch, not many.</li>
 * <li>Until it has moved by {@link #SLOP} along the face the touch stays where it went down and is a tap when it comes up; from
 *     then on it is a drag and follows the finger.</li>
 * </ul>
 */
public final class FingerTouch {
    /** Before the face by less than this the finger hovers over it, in metres of the player's. */
    public static final float HOVER = 0.06F;
    /** Out in front by this much a finger that was down comes up, in metres of the player's. */
    public static final float LIFT = 0.015F;
    /** Past the edges by more than this a finger that was down comes up, in metres of the player's. */
    public static final float EDGE = 0.02F;
    /** Moved along the face by more than this a touch is a drag, in metres of the player's. */
    public static final float SLOP = 0.02F;
    /** Not told where the finger is for longer than this (seconds), a touch is over and the finger starts anew. */
    public static final double GAP = 0.25;

    /** What the finger does in this frame. */
    public enum Phase {
        /** Not at the face. */
        AWAY,
        /** Over the face, close before it. */
        HOVER,
        /** Came through the face in this frame. */
        DOWN,
        /** Down and not moved along the face yet: a tap if it comes up now. */
        HOLD,
        /** Down and moved along the face. */
        DRAG,
        /** Came up in this frame: {@link #isTap} says whether it was a tap. */
        UP
    }

    private float width;
    private float height;
    private float metre;
    private float slop = SLOP;

    private Phase phase = Phase.AWAY;
    private float across;
    private float down;
    private float downAcross;
    private float downDown;
    private boolean pressed;
    private boolean dragged;
    private boolean tap;
    /** The finger was well out in front and has not been at or behind the face since: it may press. */
    private boolean armed;
    private boolean known;
    private float lastAcross;
    private float lastDown;
    private float lastBefore;
    private double lastTime;

    /**
     * @param width  how wide the face is
     * @param height how high it is
     * @param metre  how much of the unit a metre is to the player: {@link WorldHands#scale()} when the unit is a block, 16 times
     *               that for a station's pixels
     */
    public FingerTouch(float width, float height, float metre) {
        resize(width, height, metre);
    }

    /** The face has another size now, or the player another scale; a touch goes on. */
    public void resize(float width, float height, float metre) {
        this.width = width;
        this.height = height;
        this.metre = metre;
    }

    /** A touch is a drag only past {@code metres} of the player's instead of {@link #SLOP}: a hand pointing from afar shakes more. */
    public FingerTouch slop(float metres) {
        slop = metres;
        return this;
    }

    /**
     * Where the fingertip is in this frame.
     *
     * @param across how far from the face's left edge, as it is looked at
     * @param down   how far under its top edge
     * @param before how far out in front of it; under 0 behind it
     * @param time   a clock, in seconds
     */
    public Phase feed(float across, float down, float before, double time) {
        if (known && (time - lastTime > GAP || time < lastTime)) {
            boolean ended = pressed;
            lose();
            if (ended) {
                return phase;
            }
        }
        tap = false;
        if (pressed) {
            follow(across, down, before);
        } else if (comesThrough(across, down, before)) {
            press(across, down, before);
        } else {
            if (before >= LIFT * metre) {
                armed = true;
            } else if (before <= 0.0F) {
                armed = false;
            }
            boolean over = before > 0.0F && before <= HOVER * metre && isInside(across, down, 0.0F);
            phase = over ? Phase.HOVER : Phase.AWAY;
            this.across = clamp(across, width);
            this.down = clamp(down, height);
        }
        known = true;
        lastAcross = across;
        lastDown = down;
        lastBefore = before;
        lastTime = time;
        return phase;
    }

    /**
     * The finger is not known any more (the hand is not tracked, it took hold of something): a touch ends in {@link Phase#UP} and is
     * no tap. The finger has to come from the front again.
     */
    public Phase lose() {
        phase = pressed ? Phase.UP : Phase.AWAY;
        pressed = false;
        tap = false;
        armed = false;
        known = false;
        return phase;
    }

    private boolean comesThrough(float across, float down, float before) {
        if (!armed || !known || before > 0.0F || lastBefore <= 0.0F) {
            return false;
        }
        float share = lastBefore / (lastBefore - before);
        return isInside(lastAcross + (across - lastAcross) * share, lastDown + (down - lastDown) * share, 0.0F);
    }

    /** The touch is where the finger came through, not where a quick one is by the end of the frame. */
    private void press(float across, float down, float before) {
        float share = lastBefore / (lastBefore - before);
        downAcross = clamp(lastAcross + (across - lastAcross) * share, width);
        downDown = clamp(lastDown + (down - lastDown) * share, height);
        this.across = downAcross;
        this.down = downDown;
        pressed = true;
        dragged = false;
        armed = false;
        phase = Phase.DOWN;
    }

    private void follow(float across, float down, float before) {
        boolean lifted = before > LIFT * metre;
        boolean left = !isInside(across, down, EDGE * metre);
        if (lifted || left) {
            // It comes up where it was last: the way out of a drawn-back hand is no part of the touch.
            pressed = false;
            armed = lifted;
            tap = !dragged && lifted;
            phase = Phase.UP;
            return;
        }
        if (!dragged && Math.hypot(across - downAcross, down - downDown) > slop * metre) {
            dragged = true;
        }
        if (dragged) {
            this.across = clamp(across, width);
            this.down = clamp(down, height);
        }
        phase = dragged ? Phase.DRAG : Phase.HOLD;
    }

    private boolean isInside(float across, float down, float margin) {
        return across >= -margin && across <= width + margin && down >= -margin && down <= height + margin;
    }

    private static float clamp(float value, float most) {
        return Math.max(0.0F, Math.min(most, value));
    }

    /** What the finger did in the last frame it was told about. */
    public Phase phase() {
        return phase;
    }

    /** Whether the finger is down on the face. */
    public boolean isDown() {
        return pressed;
    }

    /** Whether the finger is over the face or on it: {@link #across} and {@link #down} are a point on it then. */
    public boolean isOn() {
        return phase != Phase.AWAY;
    }

    /** In {@link Phase#UP}: the finger came up out of the face without having moved along it. */
    public boolean isTap() {
        return tap;
    }

    /** The point on the face, from its left edge; it stays where the finger went down until it drags. */
    public float across() {
        return across;
    }

    /** The point on the face, from its top edge. */
    public float down() {
        return down;
    }

    /** Where the last touch went down, from the left edge. */
    public float startAcross() {
        return downAcross;
    }

    /** Where the last touch went down, from the top edge. */
    public float startDown() {
        return downDown;
    }
}
