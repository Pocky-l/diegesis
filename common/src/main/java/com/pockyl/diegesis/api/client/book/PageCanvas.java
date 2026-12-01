package com.pockyl.diegesis.api.client.book;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * A right page of a {@link Book} to draw on, for a {@link BookPageDrawer}. Measures are page units: the page is {@link #width()}
 * across and {@link #height()} down, from its top left corner (the fold is at the left, its shade {@link #left()} wide); a line of
 * text at scale 1 is 9 units high. Nothing drawn on the page is see-through, so it stays readable under shader packs.
 */
public interface PageCanvas {
    /** The page's width, units. */
    float width();

    /** The page's height, units. */
    float height();

    /** Where the open part of the page starts, clear of the shade in the fold. */
    float left();

    /** The middle of the page's open part: things standing alone are centred on it. */
    float middle();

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
