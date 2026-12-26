package com.pockyl.diegesis.api.client.book;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import com.pockyl.diegesis.api.client.StationView;

import java.util.List;

/**
 * What a {@link Book} lists and what happens when a page is picked: the only part a station must write. Everything but
 * {@link #pages} has a default; with the defaults the book only shows its pages.
 */
public interface BookSource {
    /**
     * Every page, asked again four times a second while the book is open. Return the same list while nothing changed: the book then
     * skips reading it.
     */
    List<BookPage> pages(StationView view);

    /** What lies in the station already, counted as the player's when the book tells what can be made (besides the inventory). */
    default List<ItemStack> inStation(StationView view) {
        return List.of();
    }

    /**
     * The player picked a page: a click on its place on the list or on the result at the head of the right page. A station lays the
     * recipe here (fills its slots); {@code shift}: as many as fit. Nothing by default, for a book that only shows.
     */
    default void picked(StationView view, BookPage page, boolean shift) {
    }

    /** The key of the page the station is making now (what lies in it), to open the book there; null for none. */
    default Object current(StationView view) {
        return null;
    }

    /**
     * The tabs over the list, the first usually {@link BookTab#all}; one with {@link BookTab#RECENT} keeps the pages picked lately.
     * Tabs with nothing in them are left out, and with fewer than three left the book shows none.
     */
    default List<BookTab> tabs(StationView view) {
        return List.of();
    }

    /**
     * The name the book's memory is kept under on the client (the tab chosen, open or shut, the pages picked lately): one per kind of
     * book, as {@code "mymod:press"}. Books with the same name share it.
     */
    default String memory() {
        return "";
    }

    /** Whether the book has the switch "only what can be made now", a tab over the right page. */
    default boolean hasFilter() {
        return false;
    }

    /** The icon on the switch: the station whose work it filters. */
    default ItemStack filterIcon() {
        return new ItemStack(Items.CRAFTING_TABLE);
    }

    /**
     * Whether the switch is on. A source that keeps it where it likes (the vanilla recipe book's setting) overrides both this and
     * {@link #setFiltering}; by default the book keeps it in its memory.
     */
    default boolean filtering() {
        return Boolean.parseBoolean(com.pockyl.diegesis.impl.client.book.BookMemory.get(memory() + ".filter"));
    }

    default void setFiltering(boolean value) {
        com.pockyl.diegesis.impl.client.book.BookMemory.put(memory() + ".filter", value ? "true" : null);
    }

    /** Whether the book opens by itself until the player shuts it: a station worked only through its book. */
    default boolean openByDefault() {
        return false;
    }

    /** Whether the book is there at all now (a config switch that hides books); hidden, its node is hidden too. */
    default boolean shown() {
        return true;
    }

    /** Whether the page is new to the player: it is listed first, with a red mark, and its tab nods. */
    default boolean isNew(BookPage page) {
        return false;
    }

    /** A new page was shown on the list. */
    default void seen(BookPage page) {
    }

    /**
     * Whether the list is ordered by name within its bands (new, ready, the rest); false keeps the order {@link #pages} gives, the
     * bands still applying: a station whose choices are numbered by their place, as the loom's patterns.
     */
    default boolean sorted() {
        return true;
    }

    /** The page under the cursor on the list or at the head of the right page, every frame; null for none. */
    default void hovered(StationView view, BookPage page) {
    }

    /**
     * Whether the right page shows the station's {@link #current} page when the one picked is no longer listed: a station whose list
     * changes with what lies in it.
     */
    default boolean followsCurrent() {
        return false;
    }

    /**
     * Who draws the right page of {@code page}: null (the default) for the recipe layout (the result, its name, what goes in, the
     * foot); a drawer for a page of the source's own. A page drawn by its source is not laid by a click on it.
     */
    default BookPageDrawer drawer(BookPage page) {
        return null;
    }

    /**
     * Whether each page is a spread: both pages of the open book are its own, drawn by {@link #leftDrawer} and {@link #drawer},
     * and the book is read by turning (the arrows in the bottom corners, the wheel, Page Up and Down, and links the drawers put on
     * the pages, {@link PageCanvas#link}) instead of from a list on the left. The pages come in the order {@link #pages} gives,
     * so keep {@link #sorted} false. Leave the bottom corners of a spread clear: its arrows are there. False by default.
     */
    default boolean spreads() {
        return false;
    }

    /** Who draws the left page of {@code page} in a book of {@link #spreads}; null leaves it blank. */
    default BookPageDrawer leftDrawer(BookPage page) {
        return null;
    }

    /**
     * Who draws what sticks out of a book of {@link #spreads} past the outer edge of its right page, as bookmarks do; null (the
     * default) for nothing. It draws on the canvas of the right page, from x = {@link PageCanvas#width()} on, and only while that page
     * lies on its cover, never on a sheet going over; its pictures have layers up to
     * {@link PageCanvas#TOP_LAYER_BESIDE}. As far out as {@link #besideReach}, links and tooltips there answer the cursor.
     */
    default BookPageDrawer besideDrawer() {
        return null;
    }

    /** How far past the outer edge of the right page the {@link #besideDrawer} takes the cursor, in page units. */
    default float besideReach() {
        return 0.0F;
    }

    /**
     * A click on a {@link PageCanvas#link} whose key is no page of the book: something of the source's own to choose on a page, a name
     * in a list or a button. Nothing by default.
     */
    default void linked(StationView view, Object key) {
    }

    /**
     * The paper of a page of {@code page}'s spread in a book of {@link #spreads}, its left one or its right one; null (the default) for
     * the book's own. Asked every frame, so return the same object.
     */
    default PagePaper paper(BookPage page, boolean left) {
        return null;
    }

    /**
     * Whether the player knows {@code page} yet: one they do not is listed as a black shape of its result (a fish never caught),
     * its name in faint ink on a list of lines. True by default.
     */
    default boolean known(BookPage page) {
        return true;
    }

    /**
     * Whether the list shows its pages as lines, a table of contents (each result's icon, its name, the page's {@link BookPage#note}
     * at the right), instead of a grid of icons: a book read more than worked from, as a journal. False by default.
     */
    default boolean listedAsLines() {
        return false;
    }

    /**
     * Whether the list washes the wells of what can be made now with green and fades what cannot: true for a recipe book, false
     * for a book whose pages are not made (a journal), which lists them all alike.
     */
    default boolean marksReady() {
        return true;
    }
}
