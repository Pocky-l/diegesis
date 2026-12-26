package com.pockyl.diegesis.impl.client;

import com.mojang.blaze3d.platform.NativeImage;

import com.pockyl.diegesis.impl.PixelMath;

/**
 * A picture and its smaller copies, each half the size of the one before, for a texture that is drawn smoothly. Colours are averaged by
 * how opaque they are, and clear pixels take the colour of what is beside them, so a line keeps its colour up to its edge.
 */
public record SmoothLevels(NativeImage[] images) {
    /** Copies beside the picture itself: down to an eighth of its size. */
    private static final int COPIES = 3;

    /** Takes the picture over: it is closed with its copies. */
    public static SmoothLevels of(NativeImage picture) {
        int copies = 0;
        while (copies < COPIES && (Math.min(picture.getWidth(), picture.getHeight()) >> copies + 1) > 0) {
            copies++;
        }
        NativeImage[] images = new NativeImage[copies + 1];
        images[0] = picture;
        for (int level = 1; level <= copies; level++) {
            images[level] = half(images[level - 1]);
        }
        for (NativeImage image : images) {
            spreadColours(image);
        }
        return new SmoothLevels(images);
    }

    private static NativeImage half(NativeImage from) {
        NativeImage to = new NativeImage(from.getWidth() / 2, from.getHeight() / 2, false);
        for (int y = 0; y < to.getHeight(); y++) {
            for (int x = 0; x < to.getWidth(); x++) {
                to.setPixelRGBA(x, y, PixelMath.average(from.getPixelRGBA(x * 2, y * 2), from.getPixelRGBA(x * 2 + 1, y * 2),
                        from.getPixelRGBA(x * 2, y * 2 + 1), from.getPixelRGBA(x * 2 + 1, y * 2 + 1)));
            }
        }
        return to;
    }

    /** Clear pixels beside a line are blended with it when smoothed: they get its colour, still clear. */
    private static void spreadColours(NativeImage image) {
        int width = image.getWidth();
        int height = image.getHeight();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (image.getPixelRGBA(x, y) >>> 24 == 0) {
                    int beside = PixelMath.average(x > 0 ? image.getPixelRGBA(x - 1, y) : 0, x < width - 1 ? image.getPixelRGBA(x + 1, y) : 0,
                            y > 0 ? image.getPixelRGBA(x, y - 1) : 0, y < height - 1 ? image.getPixelRGBA(x, y + 1) : 0);
                    image.setPixelRGBA(x, y, beside & 0xFFFFFF);
                }
            }
        }
    }
}
