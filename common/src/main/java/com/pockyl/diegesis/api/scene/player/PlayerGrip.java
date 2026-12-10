package com.pockyl.diegesis.api.scene.player;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.pockyl.diegesis.impl.codec.StrictCodecs;

import java.util.Locale;
import java.util.Optional;

/**
 * Where the model's hand holds a thing of the scene: a point of a node, in the node's own pixels, that goes with the node as
 * it moves, turns and is animated. While the player holds or works that node the hand is on this point, wherever the cursor
 * is: the cursor moves the thing, the hand goes with the thing. A ladle is held by the top of its handle while its bowl goes
 * round the pot.
 *
 * <p>Written in the scene's {@code player.grips} under the node's id, as {@code [x, y, z]} or as an object with more to say.
 *
 * @param at    where the working hand holds the node, in the node's own pixels
 * @param other where the other hand holds it too (a rolling pin by both ends); empty: one hand holds it
 * @param when  when the hand is on it
 */
public record PlayerGrip(Vector3fc at, Optional<Vector3fc> other, When when) {
    /** The grip of a node the scene gives none: its own place. */
    public static final PlayerGrip ORIGIN = at(0.0F, 0.0F, 0.0F);

    private static final Codec<PlayerGrip> FULL = StrictCodecs.record(instance -> instance.group(
            StrictCodecs.VEC3.fieldOf("at").forGetter(grip -> new Vector3f(grip.at)),
            StrictCodecs.optional(StrictCodecs.VEC3, "other").forGetter(grip -> grip.other.map(Vector3f::new)),
            StrictCodecs.optional(When.CODEC, "when", When.WORKED).forGetter(PlayerGrip::when)
    ).apply(instance, (at, other, when) -> new PlayerGrip(at, other.map(point -> (Vector3fc) point), when)));

    public static final Codec<PlayerGrip> CODEC = Codec.either(StrictCodecs.VEC3, FULL).xmap(
            either -> either.map(point -> new PlayerGrip(point, Optional.empty(), When.WORKED), grip -> grip),
            grip -> grip.other.isEmpty() && grip.when == When.WORKED ? Either.left(new Vector3f(grip.at)) : Either.right(grip));

    public PlayerGrip {
        at = new Vector3f(at);
        other = other.map(Vector3f::new);
    }

    /** A grip of one hand at {@code [x, y, z]} of the node, while the player works it. */
    public static PlayerGrip at(float x, float y, float z) {
        return new PlayerGrip(new Vector3f(x, y, z), Optional.empty(), When.WORKED);
    }

    /** This grip with the other hand on the node too, at {@code [x, y, z]} of it. */
    public PlayerGrip withOther(float x, float y, float z) {
        return new PlayerGrip(at, Optional.of(new Vector3f(x, y, z)), when);
    }

    /** This grip, held at another time. */
    public PlayerGrip when(When value) {
        return new PlayerGrip(at, other, value);
    }

    /** When the hand is on a node's grip. */
    public enum When implements StringRepresentable {
        /**
         * While the player works the node: carries it, strokes it, drags or turns its control, pushes it, or while the station's
         * code asks for it ({@code StationView.holdNode}). A cursor that is only over it brings the hand to the grip, ready.
         */
        WORKED,
        /** Whenever the node is shown: a tool the station brings in by itself, a hammer that is only there while it strikes. */
        SHOWN;

        public static final Codec<When> CODEC = StringRepresentable.fromEnum(When::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
