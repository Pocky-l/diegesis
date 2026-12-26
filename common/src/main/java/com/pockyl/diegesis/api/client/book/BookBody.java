package com.pockyl.diegesis.api.client.book;

import net.minecraft.resources.ResourceLocation;

import com.pockyl.diegesis.api.client.DiegesisClient;

import java.util.Objects;

/**
 * A body of a {@link Book}'s own ({@link BookStyle#body}), in place of the library's cloth book: five block models that are the
 * parts of one shut book, so that the book opened is the very one the player held. Cut the book's item model into
 * {@code <models>_spine}, {@code _front_cover}, {@code _back_cover}, {@code _front_pages} and {@code _back_pages}, all left where they
 * are in the whole: the book stands upright about the block's middle, its spine towards +X, its front cover to the north (-Z), and
 * its halves meet at z 8. Whatever hangs on a cover or between the pages (a clasp, a pencil, tabs) belongs into that part's model.
 * The covers turn about the inner edges of the spine, the blocks of pages rise and lie down on them.
 *
 * @param models     the start of the five models' ids
 * @param hinge      where the pages meet the spine, pixels along x
 * @param pageWidth  a block of pages from {@code hinge} to its outer edge, pixels. The paper drawn on it is three quarters as wide as
 *                   high: make the block so too, or its paper stands over
 * @param pageHeight its height, pixels; the paper of {@link PageStyle#size} 1.0 and any other size is fitted to it
 * @param pages      how thick one block of pages is, pixels
 * @param rim        how far the covers stand out over the pages, pixels
 * @param inHand     the model whose first-person display places the book in the hand, for {@link BookStyle#fromHand}: needed when the
 *                   item's own model is another one, such as a flat sprite for its slot; null for the item's own
 */
public record BookBody(ResourceLocation models, float hinge, float pageWidth, float pageHeight, float pages, float rim, ResourceLocation inHand) {
    public BookBody {
        Objects.requireNonNull(models, "models");
        if (!(pageWidth > 0.0F && pageHeight > 0.0F && pages > 0.0F)) {
            throw new IllegalArgumentException("A book without pages: " + pageWidth + " x " + pageHeight + " x " + pages);
        }
    }

    public BookBody(ResourceLocation models, float hinge, float pageWidth, float pageHeight, float pages, float rim) {
        this(models, hinge, pageWidth, pageHeight, pages, rim, null);
    }

    /** The same book, held in the hand as {@code model} is; it is loaded with the others. */
    public BookBody withInHand(ResourceLocation model) {
        return new BookBody(models, hinge, pageWidth, pageHeight, pages, rim, model);
    }

    /** Has the five models loaded; call it once when the client starts, as {@link DiegesisClient#registerModel}. */
    public BookBody register() {
        DiegesisClient.registerModel(spine());
        DiegesisClient.registerModel(frontCover());
        DiegesisClient.registerModel(backCover());
        DiegesisClient.registerModel(frontPages());
        DiegesisClient.registerModel(backPages());
        if (inHand != null) {
            DiegesisClient.registerModel(inHand);
        }
        return this;
    }

    public ResourceLocation spine() {
        return models.withSuffix("_spine");
    }

    public ResourceLocation frontCover() {
        return models.withSuffix("_front_cover");
    }

    public ResourceLocation backCover() {
        return models.withSuffix("_back_cover");
    }

    public ResourceLocation frontPages() {
        return models.withSuffix("_front_pages");
    }

    public ResourceLocation backPages() {
        return models.withSuffix("_back_pages");
    }
}
