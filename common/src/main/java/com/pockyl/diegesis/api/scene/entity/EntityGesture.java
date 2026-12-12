package com.pockyl.diegesis.api.scene.entity;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.pockyl.diegesis.impl.codec.StrictCodecs;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A movement of an entity's own model at an entity station: parts of the model, found by the names the game gives them
 * ({@code head}, {@code body}, {@code tail}, {@code right_front_leg}...), turned and moved over time on top of what the game's
 * own animation does with them. A part the model lacks is left out, so one gesture serves many animals. Written in a scene's
 * {@code entity.gestures}; the library's own ({@link #PRESETS}) are there by name for every scene.
 *
 * @param seconds how long one play lasts
 * @param loop    plays again from the start until it is stopped (a tail that keeps wagging)
 * @param fade    seconds it takes to come in and to go back, so it never jumps
 * @param parts   by part name: how that part turns and moves
 */
public record EntityGesture(float seconds, boolean loop, float fade, Map<String, Track> parts) {
    /**
     * A point of a track: at {@code time} seconds the part is at {@code value}. Written as {@code [time, x, y, z]}.
     */
    public record Key(float time, Vector3fc value) {
        public static final Codec<Key> CODEC = Codec.FLOAT.listOf().comapFlatMap(list -> list.size() == 4
                        ? DataResult.success(new Key(list.get(0), new Vector3f(list.get(1), list.get(2), list.get(3))))
                        : DataResult.error(() -> "A key is [time, x, y, z], got " + list.size() + " numbers"),
                key -> List.of(key.time, key.value.x(), key.value.y(), key.value.z()));

        public Key {
            value = new Vector3f(value);
        }

        public Key(float time, float x, float y, float z) {
            this(time, new Vector3f(x, y, z));
        }
    }

    /**
     * How one part goes: {@code rotate} in degrees about the part's own axes as the game's animation turns it (x tips it
     * forward and down, y turns it to the side, z rolls it), {@code move} in pixels (y up). Between keys it eases; before the
     * first and after the last it stays at that key.
     */
    public record Track(List<Key> rotate, List<Key> move) {
        public static final Codec<Track> CODEC = StrictCodecs.record(instance -> instance.group(
                StrictCodecs.optional(Key.CODEC.listOf(), "rotate", List.of()).forGetter(Track::rotate),
                StrictCodecs.optional(Key.CODEC.listOf(), "move", List.of()).forGetter(Track::move)
        ).apply(instance, Track::new));

        public Track {
            rotate = sorted(rotate);
            move = sorted(move);
        }

        private static List<Key> sorted(List<Key> keys) {
            return keys.stream().sorted(java.util.Comparator.comparingDouble(Key::time)).toList();
        }
    }

    public static final Codec<EntityGesture> CODEC = StrictCodecs.record(instance -> instance.group(
            StrictCodecs.optional(Codec.floatRange(0.05F, 60.0F), "seconds", 1.0F).forGetter(EntityGesture::seconds),
            StrictCodecs.optional(Codec.BOOL, "loop", false).forGetter(EntityGesture::loop),
            StrictCodecs.optional(Codec.floatRange(0.0F, 5.0F), "fade", 0.2F).forGetter(EntityGesture::fade),
            StrictCodecs.optional(Codec.unboundedMap(Codec.STRING, Track.CODEC), "parts", Map.of()).forGetter(EntityGesture::parts)
    ).apply(instance, EntityGesture::new));

    public EntityGesture {
        parts = Map.copyOf(parts);
    }

    /** Where the track's {@code keys} have the part at {@code time} seconds, into {@code out}; zero without keys. */
    public static Vector3f sample(List<Key> keys, float time, Vector3f out) {
        if (keys.isEmpty()) {
            return out.zero();
        }
        Key first = keys.get(0);
        if (time <= first.time()) {
            return out.set(first.value());
        }
        for (int i = 1; i < keys.size(); i++) {
            Key next = keys.get(i);
            if (time <= next.time()) {
                Key previous = keys.get(i - 1);
                float span = next.time() - previous.time();
                float t = span <= 0.0F ? 1.0F : (time - previous.time()) / span;
                float eased = t * t * (3.0F - 2.0F * t);
                return out.set(previous.value()).lerp(next.value(), eased);
            }
        }
        return out.set(keys.get(keys.size() - 1).value());
    }

    /**
     * The library's gestures, by name, for the parts vanilla's animals have ({@code tail} of a wolf, {@code tail1} of a cat;
     * {@code head}, {@code body} and the legs of all four-legged ones):
     * {@code wag} (the tail, looping), {@code tilt} (the head to one side, a dog's question), {@code nod}, {@code shake_head},
     * {@code nuzzle} (the head pushed up and into a hand), {@code chew}, {@code paw} (a front paw given), {@code rub} (the body
     * and head leaned and rubbed to one side, a cat at a leg), {@code perk} (the head up, alert).
     */
    public static final Map<String, EntityGesture> PRESETS = presets();

    private static Map<String, EntityGesture> presets() {
        Map<String, EntityGesture> presets = new LinkedHashMap<>();
        Track wag = new Track(List.of(new Key(0.0F, 0, 0, 0), new Key(0.125F, 0, 32, 0), new Key(0.375F, 0, -32, 0),
                new Key(0.5F, 0, 0, 0)), List.of());
        presets.put("wag", new EntityGesture(0.5F, true, 0.25F, Map.of("tail", wag, "tail1", wag)));
        presets.put("tilt", new EntityGesture(1.8F, false, 0.2F, Map.of("head", rotate(
                new Key(0.0F, 0, 0, 0), new Key(0.35F, -6, 0, 24), new Key(1.3F, -6, 0, 24), new Key(1.8F, 0, 0, 0)))));
        presets.put("nod", new EntityGesture(1.0F, false, 0.1F, Map.of("head", rotate(
                new Key(0.0F, 0, 0, 0), new Key(0.25F, 16, 0, 0), new Key(0.5F, 0, 0, 0), new Key(0.75F, 16, 0, 0),
                new Key(1.0F, 0, 0, 0)))));
        presets.put("shake_head", new EntityGesture(0.9F, false, 0.1F, Map.of("head", rotate(
                new Key(0.0F, 0, 0, 0), new Key(0.15F, 0, 22, 0), new Key(0.35F, 0, -22, 0), new Key(0.55F, 0, 16, 0),
                new Key(0.75F, 0, -10, 0), new Key(0.9F, 0, 0, 0)))));
        presets.put("nuzzle", new EntityGesture(1.6F, false, 0.2F, Map.of("head", new Track(List.of(
                new Key(0.0F, 0, 0, 0), new Key(0.35F, -18, 0, 14), new Key(0.7F, -14, 6, -12), new Key(1.05F, -18, -4, 14),
                new Key(1.6F, 0, 0, 0)), List.of(new Key(0.0F, 0, 0, 0), new Key(0.35F, 0, 0.5F, -1.0F),
                new Key(1.05F, 0, 0.5F, -1.0F), new Key(1.6F, 0, 0, 0))))));
        presets.put("chew", new EntityGesture(1.2F, false, 0.1F, Map.of("head", rotate(
                new Key(0.0F, 0, 0, 0), new Key(0.15F, 7, 0, 0), new Key(0.3F, 0, 0, 0), new Key(0.45F, 7, 0, 0),
                new Key(0.6F, 0, 0, 0), new Key(0.75F, 7, 0, 0), new Key(0.9F, 0, 0, 0), new Key(1.05F, 5, 0, 0),
                new Key(1.2F, 0, 0, 0)))));
        presets.put("paw", new EntityGesture(1.6F, false, 0.2F, Map.of(
                "right_front_leg", rotate(new Key(0.0F, 0, 0, 0), new Key(0.35F, -72, 0, -8), new Key(1.2F, -72, 0, -8),
                        new Key(1.6F, 0, 0, 0)),
                "head", rotate(new Key(0.0F, 0, 0, 0), new Key(0.4F, -10, 0, -8), new Key(1.2F, -10, 0, -8),
                        new Key(1.6F, 0, 0, 0)))));
        presets.put("rub", new EntityGesture(1.8F, false, 0.25F, Map.of(
                "body", rotate(new Key(0.0F, 0, 0, 0), new Key(0.45F, 0, 0, 9), new Key(0.9F, 0, 0, -3),
                        new Key(1.35F, 0, 0, 9), new Key(1.8F, 0, 0, 0)),
                "head", rotate(new Key(0.0F, 0, 0, 0), new Key(0.45F, -6, 28, 12), new Key(0.9F, -6, 10, 4),
                        new Key(1.35F, -6, 28, 12), new Key(1.8F, 0, 0, 0)),
                "tail1", rotate(new Key(0.0F, 0, 0, 0), new Key(0.6F, -20, 10, 0), new Key(1.2F, -20, -10, 0),
                        new Key(1.8F, 0, 0, 0)))));
        presets.put("perk", new EntityGesture(1.4F, false, 0.15F, Map.of("head", new Track(List.of(
                new Key(0.0F, 0, 0, 0), new Key(0.2F, -16, 0, 0), new Key(1.0F, -16, 0, 0), new Key(1.4F, 0, 0, 0)),
                List.of(new Key(0.0F, 0, 0, 0), new Key(0.2F, 0, 0.5F, 0), new Key(1.0F, 0, 0.5F, 0), new Key(1.4F, 0, 0, 0))))));
        return Map.copyOf(presets);
    }

    private static Track rotate(Key... keys) {
        return new Track(List.of(keys), List.of());
    }

    /** The library's gesture {@code name}, if it has one. */
    public static Optional<EntityGesture> preset(String name) {
        return Optional.ofNullable(PRESETS.get(name));
    }
}
