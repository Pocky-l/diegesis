package com.pockyl.diegesis.api.client.book;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

import java.util.List;
import java.util.Objects;

/**
 * One page of a {@link Book}: a recipe, or anything else made of things that go in. The left page lists its {@code result};
 * the right page shows the result, its name, the {@code ingredients} in rows of three (an empty ingredient is a gap that needs
 * nothing, as in a shaped recipe's grid), and at its foot the small things in {@code foot} followed by {@code note}.
 *
 * @param key   what the page is known by while the book reads its source again, and in the book's memory (its {@code toString}
 *              is kept in a file): a recipe id is a good one
 * @param note  a line after the foot's things (a time, a temperature); null for none
 * @param kind  the kind of page for the tabs ({@link BookTab#kind()}); null: only under "all"
 * @param group pages of one group and kind share one place on the list, as the vanilla book shows the colours of wool as one
 *              button: the place goes through them, a right click lays them out on a card; null or empty: a place of its own
 */
public record BookPage(Object key, ItemStack result, List<Ingredient> ingredients, List<ItemStack> foot, Component note,
        String kind, String group) {
    public BookPage {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(result, "result");
        ingredients = List.copyOf(ingredients);
        foot = foot == null ? List.of() : List.copyOf(foot);
    }

    /** A page with no foot, note, kind or group. */
    public BookPage(Object key, ItemStack result, List<Ingredient> ingredients) {
        this(key, result, ingredients, List.of(), null, null, null);
    }

    /** A page of a kind (for the tabs), with no foot, note or group. */
    public BookPage(Object key, ItemStack result, List<Ingredient> ingredients, String kind) {
        this(key, result, ingredients, List.of(), null, kind, null);
    }

    /** What the page's place on the list is known by: its group, or the page itself when it has none. */
    public Object place() {
        return group == null || group.isEmpty() ? key : kind + "/" + group;
    }
}
