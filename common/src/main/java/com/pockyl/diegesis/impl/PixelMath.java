package com.pockyl.diegesis.impl;

/** Sums with packed colours, apart from the client's classes so that the game tests reach them. */
public final class PixelMath {
    private PixelMath() {
    }

    /** The mean of four colours (alpha in the top byte), each counted by its alpha; clear when all are. */
    public static int average(int one, int two, int three, int four) {
        int alphas = (one >>> 24) + (two >>> 24) + (three >>> 24) + (four >>> 24);
        if (alphas == 0) {
            return 0;
        }
        int colour = 0;
        for (int shift = 0; shift < 24; shift += 8) {
            int sum = weighted(one, shift) + weighted(two, shift) + weighted(three, shift) + weighted(four, shift);
            colour |= (sum + alphas / 2) / alphas << shift;
        }
        return (alphas + 2) / 4 << 24 | colour;
    }

    private static int weighted(int colour, int shift) {
        return (colour >> shift & 0xFF) * (colour >>> 24);
    }
}
