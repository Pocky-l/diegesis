package com.pockyl.diegesis.api.client.book;

/**
 * Draws a right page of its own instead of the recipe layout (the result, its name, what goes in): a book that is no recipe book,
 * as a journal, a bestiary or a log of catches. Given by {@link BookSource#drawer}; the left page still lists the pages, and the
 * tabs, search and ribbon stay the book's.
 */
@FunctionalInterface
public interface BookPageDrawer {
    /**
     * Draws {@code page} on {@code canvas}, every frame while it shows (also on a sheet being turned, then with
     * {@link PageCanvas#live()} false). Hit areas for tooltips are given while drawing, so draw the same things every frame.
     */
    void draw(PageCanvas canvas, BookPage page);
}
