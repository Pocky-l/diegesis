package com.pockyl.diegesis.api.client.book;

/**
 * The pages of a {@link Book} ({@link BookStyle#pages}): how large they are on its covers, their ink, and what the book itself puts on
 * them. {@link #DEFAULT} is the book as it always was.
 *
 * @param size   how large the pages are: 1 leaves the wide rim of the covers, 1.1 a narrow one with more room for the page on the
 *               screen; from 0.5 to {@value #LARGEST}. A page is 72 x 96 units whatever its size
 * @param ink    the colour, ARGB, of the text without a colour of its own and of the page arrows ({@link PageCanvas#ink})
 * @param ribbon whether the ribbon that shuts the book hangs on the right page. Without it the player shuts the book by leaving the
 *               station, so leave it only where the book is all there is
 * @param arrows whether the arrows in the bottom corners of a spread always show. False: only under the cursor, for pages drawn down
 *               to their foot; the corners turn the page all the same
 */
public record PageStyle(float size, int ink, boolean ribbon, boolean arrows) {
    /** The largest pages that still leave a rim of the covers round them. */
    public static final float LARGEST = 1.15F;
    private static final float SMALLEST = 0.5F;
    public static final PageStyle DEFAULT = new PageStyle(1.0F, 0xFF4A3418, true, true);

    public PageStyle {
        size = Math.max(SMALLEST, Math.min(LARGEST, size));
    }

    public PageStyle withSize(float size) {
        return new PageStyle(size, ink, ribbon, arrows);
    }

    public PageStyle withInk(int ink) {
        return new PageStyle(size, ink, ribbon, arrows);
    }

    public PageStyle withRibbon(boolean ribbon) {
        return new PageStyle(size, ink, ribbon, arrows);
    }

    public PageStyle withArrows(boolean arrows) {
        return new PageStyle(size, ink, ribbon, arrows);
    }
}
