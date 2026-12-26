package com.pockyl.diegesis.api.client.book;

import net.minecraft.resources.ResourceLocation;

import com.pockyl.diegesis.api.Diegesis;

import java.util.Objects;
import java.util.function.DoubleSupplier;

/**
 * How a {@link Book} looks and what it offers. {@link #DEFAULT} is the library's green cloth book; change a part with the
 * {@code with} methods.
 *
 * @param node       the scene node the book hangs at and is clicked at: {@code book_open} by default
 * @param cover      the model's texture, 64 x 32, laid out as {@code diegesis:textures/entity/book.png}
 * @param paper      the pages' texture, 128 x 128, laid out as {@code diegesis:textures/entity/book_paper.png}: the page (72 x 96,
 *                   its fold on the left) in the top left corner, the ribbon (6 x 13) at u 80 and lit at u 88
 * @param volume     how loud the book's sounds are, 0 to 1, asked each time one plays (a config value)
 * @param search     whether the book has the search tab over the right page
 * @param movable    whether the player can move the open book (dragging its cover or empty paper), size it (its top right corner)
 *                   and put it back (a right click there)
 * @param leastLight the least light, block and sky, 0 to 15, the book is drawn in, so it stays readable in a dark room
 * @param keepPointed whether the right page keeps the recipe pointed at last after the cursor leaves the list (the book before
 *                    1.0.0-beta.28). Off by default: off the list the right page shows the recipe picked by a click, so the
 *                    recipes the cursor crosses on its way over to read it do not take its place
 * @param pages      the size and ink of the pages, and whether the ribbon and the page arrows are on them
 * @param body       the book's own body instead of the library's model and {@code cover}; null for that
 * @param fromHand   whether the book flies out of the player's hand and back into it with the camera, for a held station whose item
 *                   it is; otherwise it grows where it hangs
 * @param sway       how much the open book floats up and down and tilts as it hangs, a share of the usual; 0 for not at all. The usual is
 *                   0.28 of a scene pixel up and down whatever the book's size, so a book close to the camera wants far less
 * @param stillAtLinks whether it stops floating while the cursor is on a link or an arrow, so that what is to be clicked keeps still
 */
public record BookStyle(String node, ResourceLocation cover, ResourceLocation paper, DoubleSupplier volume, boolean search,
        boolean movable, int leastLight, boolean keepPointed, PageStyle pages, BookBody body, boolean fromHand,
        float sway, boolean stillAtLinks) {
    public static final BookStyle DEFAULT = new BookStyle("book_open", ResourceLocation.fromNamespaceAndPath(Diegesis.MOD_ID, "textures/entity/book.png"),
            ResourceLocation.fromNamespaceAndPath(Diegesis.MOD_ID, "textures/entity/book_paper.png"), () -> 1.0, true, true, 12, false, PageStyle.DEFAULT, null, false, 1.0F, false);

    public BookStyle {
        Objects.requireNonNull(node, "node");
        Objects.requireNonNull(cover, "cover");
        Objects.requireNonNull(paper, "paper");
        Objects.requireNonNull(volume, "volume");
        Objects.requireNonNull(pages, "pages");
        if (!(sway >= 0.0F)) {
            throw new IllegalArgumentException("sway " + sway);
        }
        leastLight = Math.max(0, Math.min(15, leastLight));
    }

    /** The style as it was made before {@code pages}: the pages as they always were. */
    public BookStyle(String node, ResourceLocation cover, ResourceLocation paper, DoubleSupplier volume, boolean search,
            boolean movable, int leastLight, boolean keepPointed) {
        this(node, cover, paper, volume, search, movable, leastLight, keepPointed, PageStyle.DEFAULT, null, false, 1.0F, false);
    }

    /** The style as it was made before {@code keepPointed}: the right page goes back to the recipe picked off the list. */
    public BookStyle(String node, ResourceLocation cover, ResourceLocation paper, DoubleSupplier volume, boolean search,
            boolean movable, int leastLight) {
        this(node, cover, paper, volume, search, movable, leastLight, false);
    }

    public BookStyle withNode(String node) {
        return new BookStyle(node, cover, paper, volume, search, movable, leastLight, keepPointed, pages, body, fromHand, sway, stillAtLinks);
    }

    public BookStyle withTextures(ResourceLocation cover, ResourceLocation paper) {
        return new BookStyle(node, cover, paper, volume, search, movable, leastLight, keepPointed, pages, body, fromHand, sway, stillAtLinks);
    }

    public BookStyle withVolume(DoubleSupplier volume) {
        return new BookStyle(node, cover, paper, volume, search, movable, leastLight, keepPointed, pages, body, fromHand, sway, stillAtLinks);
    }

    public BookStyle withSearch(boolean search) {
        return new BookStyle(node, cover, paper, volume, search, movable, leastLight, keepPointed, pages, body, fromHand, sway, stillAtLinks);
    }

    public BookStyle withMovable(boolean movable) {
        return new BookStyle(node, cover, paper, volume, search, movable, leastLight, keepPointed, pages, body, fromHand, sway, stillAtLinks);
    }

    public BookStyle withLeastLight(int leastLight) {
        return new BookStyle(node, cover, paper, volume, search, movable, leastLight, keepPointed, pages, body, fromHand, sway, stillAtLinks);
    }

    public BookStyle withKeepPointed(boolean keepPointed) {
        return new BookStyle(node, cover, paper, volume, search, movable, leastLight, keepPointed, pages, body, fromHand, sway, stillAtLinks);
    }

    public BookStyle withPages(PageStyle pages) {
        return new BookStyle(node, cover, paper, volume, search, movable, leastLight, keepPointed, pages, body, fromHand, sway, stillAtLinks);
    }

    public BookStyle withBody(BookBody body) {
        return new BookStyle(node, cover, paper, volume, search, movable, leastLight, keepPointed, pages, body, fromHand, sway, stillAtLinks);
    }

    public BookStyle withFromHand(boolean fromHand) {
        return new BookStyle(node, cover, paper, volume, search, movable, leastLight, keepPointed, pages, body, fromHand, sway, stillAtLinks);
    }

    /** @see #sway */
    public BookStyle withSway(float sway, boolean stillAtLinks) {
        return new BookStyle(node, cover, paper, volume, search, movable, leastLight, keepPointed, pages, body, fromHand, sway, stillAtLinks);
    }
}
