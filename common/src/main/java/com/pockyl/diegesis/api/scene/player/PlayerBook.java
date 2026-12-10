package com.pockyl.diegesis.api.scene.player;

import com.mojang.serialization.Codec;
import net.minecraft.resources.ResourceLocation;

import com.pockyl.diegesis.impl.codec.StrictCodecs;

import java.util.List;

/**
 * The player reading at the station, written as {@code "book"} in a scene's {@code "player"} block. While the player looks
 * into the station's book of recipes (their cursor is on it), their model takes a book of its own out, holds it open in both
 * hands and looks down into it; when they turn back to their work it shuts the book and puts it away. Everyone around sees
 * it. A station whose book is the node {@code book_open}, as the library's own {@code Book} is, gets it without a word.
 *
 * @param enabled the model reads; false: it is left as it stands while the player reads, its hand at rest
 * @param nodes   the nodes of the scene that are the book, by id: the cursor on one of them is the player reading
 * @param texture the texture the model's book is drawn in, laid out as the game's enchanting table book
 * @param size    how big the book in the model's hands is, 1 being the library's
 * @param linger  how long (seconds) the model goes on reading once the cursor has left the book: crossing from the book to
 *                the scene and back it does not put the book away and take it out again
 * @param pose    the pose it reads in, by name ({@code read} is the built-in one)
 */
public record PlayerBook(boolean enabled, List<String> nodes, ResourceLocation texture, float size, float linger, String pose) {
    /** The node the library's own book is, and the books of the stations made before this record. */
    public static final String BOOK_NODE = "book_open";
    /** The game's own book, as it lies open on an enchanting table. */
    public static final ResourceLocation BOOK_TEXTURE = ResourceLocation.withDefaultNamespace("textures/entity/enchanting_table_book.png");
    public static final PlayerBook DEFAULT = new PlayerBook(true, List.of(BOOK_NODE), BOOK_TEXTURE, 1.0F, 0.9F, "read");
    /** The model does not read. */
    public static final PlayerBook OFF = new PlayerBook(false, List.of(), BOOK_TEXTURE, 1.0F, 0.0F, "read");

    public static final Codec<PlayerBook> CODEC = StrictCodecs.record(instance -> instance.group(
            StrictCodecs.optional(Codec.BOOL, "enabled", DEFAULT.enabled).forGetter(PlayerBook::enabled),
            StrictCodecs.optional(Codec.STRING.listOf(), "nodes", DEFAULT.nodes).forGetter(PlayerBook::nodes),
            StrictCodecs.optional(ResourceLocation.CODEC, "texture", DEFAULT.texture).forGetter(PlayerBook::texture),
            StrictCodecs.optional(Codec.floatRange(0.25F, 4.0F), "size", DEFAULT.size).forGetter(PlayerBook::size),
            StrictCodecs.optional(Codec.floatRange(0.0F, 10.0F), "linger", DEFAULT.linger).forGetter(PlayerBook::linger),
            StrictCodecs.optional(Codec.STRING, "pose", DEFAULT.pose).forGetter(PlayerBook::pose)
    ).apply(instance, PlayerBook::new));

    public PlayerBook {
        nodes = List.copyOf(nodes);
    }

    /** Whether the node {@code node} is the book: the cursor on it is the player reading. */
    public boolean isBook(String node) {
        return enabled && node != null && nodes.contains(node);
    }

    /** This book with those nodes of the scene as the book. */
    public PlayerBook withNodes(String... ids) {
        return new PlayerBook(enabled, List.of(ids), texture, size, linger, pose);
    }

    /** This book drawn in {@code texture}, {@code size} times the library's. */
    public PlayerBook withLook(ResourceLocation bookTexture, float bookSize) {
        return new PlayerBook(enabled, nodes, bookTexture, bookSize, linger, pose);
    }

    /** This book read in the pose {@code name}, for {@code seconds} after the cursor has left it. */
    public PlayerBook withPose(String name, float seconds) {
        return new PlayerBook(enabled, nodes, texture, size, seconds, name);
    }
}
