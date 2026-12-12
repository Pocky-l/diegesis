package com.pockyl.diegesis.api.scene.entity;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

import com.pockyl.diegesis.impl.codec.StrictCodecs;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * What the entity of an entity station does while players work at it, beyond standing still: where it looks and how its own
 * model moves. Written as {@code "entity"} in a scene file; every field is optional, and a scene of a block or held station
 * ignores it.
 *
 * @param look     what the entity's head follows
 * @param idle     a gesture played over and over while the station is open and no other plays (a wagging tail); none by default
 * @param gestures the scene's own gestures by name, beside the library's ({@link EntityGesture#PRESETS}); one of the same
 *                 name wins
 */
public record EntityOptions(Look look, Optional<String> idle, Map<String, EntityGesture> gestures) {
    /** What the entity's head follows while players work at it. */
    public enum Look implements StringRepresentable {
        /**
         * What a player holds out to it: a thing they carry in the scene or the stack on their cursor, as it moves; the player
         * when they hold out nothing.
         */
        HELD,
        /** The player who works at it. */
        PLAYER,
        /** Straight ahead, as its body faces. */
        AHEAD,
        /** Where the game turns it: the player at a station that holds the entity still, its own ways otherwise. */
        FREE;

        public static final Codec<Look> CODEC = StringRepresentable.fromEnum(Look::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final EntityOptions DEFAULT = new EntityOptions(Look.HELD, Optional.empty(), Map.of());

    public static final Codec<EntityOptions> CODEC = StrictCodecs.record(instance -> instance.group(
            StrictCodecs.optional(Look.CODEC, "look", DEFAULT.look).forGetter(EntityOptions::look),
            StrictCodecs.optional(Codec.STRING, "idle").forGetter(EntityOptions::idle),
            StrictCodecs.optional(Codec.unboundedMap(Codec.STRING, EntityGesture.CODEC), "gestures", Map.of())
                    .forGetter(EntityOptions::gestures)
    ).apply(instance, EntityOptions::new));

    public EntityOptions {
        gestures = Map.copyOf(gestures);
    }

    /** The gesture {@code name}: the scene's own, else the library's. */
    public Optional<EntityGesture> gesture(String name) {
        EntityGesture own = gestures.get(name);
        return own != null ? Optional.of(own) : EntityGesture.preset(name);
    }
}
