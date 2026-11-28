package com.pockyl.diegesis.api.client.book;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * A tab over a {@link Book}'s list: the kind of page it shows ({@link BookPage#kind()}; null: all of them; {@link #RECENT}: the
 * pages picked lately), drawn as {@code icon}, named in its tooltip. A tab whose kind holds nothing is not offered.
 */
public record BookTab(String kind, ItemStack icon, Component name) {
    /** The kind of the "made lately" tab: the pages picked last, newest first, kept over restarts. */
    public static final String RECENT = "#recent";

    /** The tab of every page. */
    public static BookTab all(ItemStack icon, Component name) {
        return new BookTab(null, icon, name);
    }

    /** The tab of the pages picked lately. */
    public static BookTab recent(ItemStack icon, Component name) {
        return new BookTab(RECENT, icon, name);
    }
}
