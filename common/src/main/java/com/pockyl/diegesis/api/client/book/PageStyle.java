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
 * @param arrowSize how large the arrows of a spread are, 1 as in the recipe book; smaller ones stand closer to the corner
 * @param curls  whether a page bends as it is turned: its outer edge goes ahead, the rest of the sheet follows over its own shade.
 *               False: it goes over flat, as a board
 */
public record PageStyle(float size, int ink, boolean ribbon, boolean arrows, float arrowSize, boolean curls) {
    /** The largest pages that still leave a rim of the covers round them. */
    public static final float LARGEST = 1.15F;
    private static final float SMALLEST = 0.5F;
    private static final float LEAST_ARROW = 0.3F;
    public static final PageStyle DEFAULT = new PageStyle(1.0F, 0xFF4A3418, true, true, 1.0F, false);

    public PageStyle {
        size = Math.max(SMALLEST, Math.min(LARGEST, size));
        arrowSize = Math.max(LEAST_ARROW, Math.min(1.0F, arrowSize));
    }

    public PageStyle withSize(float size) {
        return new PageStyle(size, ink, ribbon, arrows, arrowSize, curls);
    }

    public PageStyle withInk(int ink) {
        return new PageStyle(size, ink, ribbon, arrows, arrowSize, curls);
    }

    public PageStyle withRibbon(boolean ribbon) {
        return new PageStyle(size, ink, ribbon, arrows, arrowSize, curls);
    }

    public PageStyle withArrows(boolean arrows) {
        return new PageStyle(size, ink, ribbon, arrows, arrowSize, curls);
    }

    public PageStyle withArrowSize(float arrowSize) {
        return new PageStyle(size, ink, ribbon, arrows, arrowSize, curls);
    }

    public PageStyle withCurls(boolean curls) {
        return new PageStyle(size, ink, ribbon, arrows, arrowSize, curls);
    }
}
