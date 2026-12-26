package com.pockyl.diegesis.api.client.book;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * A page of a {@link Book} to draw on, for a {@link BookPageDrawer}: the right page, or either page of a spread
 * ({@link BookSource#spreads}). Measures are page units: the page is {@link #width()} across and {@link #height()} down, from its
 * top left corner (on a right page the fold is at the left, its shade {@link #left()} wide; on a left page it is at the right);
 * a line of text at scale 1 is 9 units high. Nothing drawn on the page is see-through, so it stays readable under shader packs.
 */
public interface PageCanvas {
    /** The highest layer of a page: above it stand items and text. */
    int TOP_LAYER = 3;
    /** The highest layer beside the page ({@link BookSource#besideDrawer}), where a row of things may overlap one after another. */
    int TOP_LAYER_BESIDE = 15;

    /** The page's width, units. */
    float width();

    /** The page's height, units. */
    float height();

    /** Where the open part of the page starts, clear of the shade in the fold (0 on a left page, whose fold is at the right). */
    float left();

    /** The middle of the page's open part: things standing alone are centred on it. */
    float middle();

    /** Whether this is the left page of a spread, its fold at the right edge ({@link BookSource#spreads}). */
    boolean leftPage();

    /** Whether this is the resting page, which answers the cursor; false on a sheet being turned over. */
    boolean live();

    /** Seconds since the book was made, for things that move (a pulse, a slow turn). */
    float time();

    /** The colour of the book's ink, ARGB: text without a colour of its own is drawn in it. */
    int ink();

    /**
     * A filled rectangle on {@code layer} 0 to 3: a higher layer lies over a lower one (a bar's fill over its groove), all of them
     * under items and text.
     */
    void rect(float x, float y, float width, float height, int argb, int layer);

    /** The edge of a rectangle, a unit thick, on {@code layer} 0 to 3. */
    void outline(float x, float y, float width, float height, int argb, int layer);

    /**
     * A picture from {@code texture} ({@code textureWidth} x {@code textureHeight} pixels): the part from {@code u}, {@code v},
     * {@code uWidth} x {@code vHeight} pixels, drawn into the rectangle, multiplied by {@code argb} (0xFFFFFFFF for its own colours),
     * on {@code layer} 0 to 3 as {@link #rect}. Its see-through pixels show the paper; half see-through ones blend.
     */
    void image(ResourceLocation texture, int textureWidth, int textureHeight, float u, float v, float uWidth, float vHeight, float x,
            float y, float width, float height, int argb, int layer);

    /**
     * A click in the rectangle turns the book to the page known by {@code pageKey} ({@link BookPage#key}): in a book of spreads that
     * spread, else the page shown on the right. Given while drawing, as tooltips are; nothing when no page has that key.
     * A key that is no page of the book goes to {@link BookSource#linked} instead.
     */
    void link(float x, float y, float width, float height, Object pageKey);

    /** An item lit as in the GUI in a square of {@code size}; on the live page it grows a little under the cursor. */
    void item(ItemStack stack, float x, float y, float size);

    /** An item in one flat colour ({@code argb}, opaque): its shape only, as a thing not found yet. */
    void silhouette(ItemStack stack, float x, float y, float size, int argb);

    /** Text from its top left corner at {@code scale}, never wrapped; its own colours, else the ink. Returns the width drawn. */
    float text(Component text, float x, float y, float scale);

    /** Text centred on {@link #middle()}, never wrapped, made smaller when wider than the open page. Returns the scale drawn at. */
    float centred(Component text, float y, float scale);

    /**
     * Text broken into lines no wider than {@code width}, at most {@code maxLines} of them (the last cut short with an ellipsis).
     * Returns the height drawn.
     */
    float wrapped(Component text, float x, float y, float width, float scale, int maxLines);

    /** How wide {@code text} is at {@code scale}. */
    float measure(Component text, float scale);

    /** Whether the cursor is in the rectangle; always false on a page that is not {@link #live()}. */
    boolean hovered(float x, float y, float width, float height);

    /** Lines shown next to the cursor while it is in the rectangle (the first as the title). */
    void tooltip(float x, float y, float width, float height, List<Component> lines);

    /** An item's own tooltip shown next to the cursor while it is in the rectangle, as over a slot. */
    void tooltip(float x, float y, float width, float height, ItemStack stack);
}
