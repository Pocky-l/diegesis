package com.pockyl.diegesis.impl.book;

import org.joml.Vector3f;

import java.util.Locale;
import java.util.Optional;

/**
 * The book's arithmetic ({@code api.client.book.Book}), kept apart from the client so that the game tests can check it on a
 * server: turning pages, leafing through them with a held arrow, and what a search matches.
 */
public final class BookMath {
    /** A held arrow turns one page at once, then waits this long, seconds, before it goes on by itself. */
    public static final float REPEAT_DELAY = 0.35F;
    /** Then it turns this many pages a second, and from {@link #FAST_FROM} seconds on the faster rate. */
    public static final float REPEAT_RATE = 8.0F;
    public static final float FAST_FROM = 1.5F;
    public static final float FAST_RATE = 16.0F;

    private BookMath() {
    }

    /**
     * The page after turning {@code by} from {@code page} in a list of {@code pages}: kept within the list, or, with {@code wrap},
     * going round from the last page to the first and back.
     */
    public static int turned(int page, int by, int pages, boolean wrap) {
        if (pages <= 1) {
            return 0;
        }
        int next = page + by;
        if (wrap) {
            return Math.floorMod(next, pages);
        }
        return Math.max(0, Math.min(pages - 1, next));
    }

    /** How many pages a held arrow has turned once it has been held {@code seconds}: one at once, then more and more quickly. */
    public static int turnsDue(float seconds) {
        if (seconds < REPEAT_DELAY) {
            return 1;
        }
        float slow = Math.min(seconds, FAST_FROM) - REPEAT_DELAY;
        float fast = Math.max(0.0F, seconds - FAST_FROM);
        return 2 + (int) (slow * REPEAT_RATE) + (int) (fast * FAST_RATE);
    }

    /** Whether a held arrow that has turned {@code done} pages turns one more now. */
    public static boolean repeatDue(float seconds, int done) {
        return turnsDue(seconds) > done;
    }

    /**
     * Whether a recipe called {@code name}, with the id {@code id}, is found by {@code query}: each word typed is somewhere in the
     * name or the id, case aside. Nothing typed finds everything.
     */
    public static boolean matches(String query, String name, String id) {
        String typed = query.trim().toLowerCase(Locale.ROOT);
        if (typed.isEmpty()) {
            return true;
        }
        String in = name.toLowerCase(Locale.ROOT) + "\n" + id.toLowerCase(Locale.ROOT);
        for (String word : typed.split("\\s+")) {
            if (!in.contains(word)) {
                return false;
            }
        }
        return true;
    }

    /**
     * How far over (0 to 1) a page is whose edge was taken {@code reach} out from the spine and is now {@code across} from it, on its own
     * side under 0: upright over the spine at a half.
     */
    public static float over(float across, float reach) {
        double part = Math.max(-1.0, Math.min(1.0, across / Math.max(reach, 1.0e-3F)));
        return (float) (Math.acos(-part) / Math.PI);
    }

    /** How far on (0 to 1) a page turning by itself is when it is {@code over} of the way over: the smooth step the other way round. */
    public static float flipAt(float over) {
        double clamped = Math.max(0.0, Math.min(1.0, over));
        return (float) (0.5 - Math.sin(Math.asin(1.0 - 2.0 * clamped) / 3.0));
    }

    /** Behind a face by no more than this (pixels) a hand still points at it: its tip went a little into the paper. */
    private static final float INTO = 3.0F;

    /** Where a line from {@code from} along {@code way} comes down from above on the level plane at {@code height}; empty for none. */
    public static Optional<Vector3f> onPlane(Vector3f from, Vector3f way, float height) {
        if (from == null || way == null || way.y > -0.05F * way.length() || from.y < height - INTO) {
            return Optional.empty();
        }
        return Optional.of(new Vector3f(way).mul((height - from.y) / way.y).add(from));
    }

    /**
     * The same on the pages of an open book: they rise from the fold, {@code fold} high at x 0, by {@code rise} for each pixel out. A few
     * steps find the height of the page where the line comes down on it.
     */
    public static Optional<Vector3f> onPages(Vector3f from, Vector3f way, float fold, float rise) {
        float height = fold;
        Optional<Vector3f> at = Optional.empty();
        for (int step = 0; step < 4; step++) {
            at = onPlane(from, way, height);
            if (at.isEmpty()) {
                return at;
            }
            height = fold + Math.abs(at.get().x) * rise;
        }
        return at;
    }
}
