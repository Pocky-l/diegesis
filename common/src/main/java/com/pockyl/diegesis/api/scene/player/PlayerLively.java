package com.pockyl.diegesis.api.scene.player;

import com.mojang.serialization.Codec;

import com.pockyl.diegesis.impl.codec.StrictCodecs;

import java.util.Map;
import java.util.Optional;

/**
 * A lively walk round a round station ({@code walk.lively}): the model's ways bend a little off the circle, each its own, it
 * sets off and slows down as a body does, walks in a gait that suits the way (a few small steps for a thing close by, a glad
 * skip after its work, a stroll while it waits), now and then stops on a stroll to look, and while it stands it shifts its
 * weight and glances about. Its eyes go to a new thing before it sets off. One pose flows into the next: every gesture comes
 * and goes softly, one that leads to another passes into it, and the body follows on a spring that sets off gently. Without it
 * the model walks and moves as before.
 *
 * @param wander how far (pixels) a way bends off the circle at the most, more on longer ways; each way its own, the same on
 *               every client
 * @param pause  the share of strolls that stop half way for a look
 * @param notice seconds the eyes are on a new thing before the body turns and sets off
 * @param shift  seconds, about, between two shifts of its weight from one foot to the other while it stands; 0: none
 * @param glance the share of those shifts that come with a glance about (up the station, round it), then back
 * @param flow   seconds, about, the body takes from one pose to the next, and the least a gesture takes to come and to go
 * @param gaits  the scene's own gaits by name, beside and over the built-in ones ({@link PlayerGait#BUILT_IN})
 * @param work   the gait to a piece of work (or a thing a gesture plays at); several apart by commas, each may be weighted
 *               ({@code walk*2,shuffle})
 * @param near   the gait for a way of a step or two
 * @param done   the gait to its place after the last piece of work
 * @param stroll the gait of an idle stroll
 * @param back   the gait of the steps back after work ({@code walk.step_back})
 * @param stances the poses it stands in while it waits, one after another every several seconds, each flowing into the next;
 *               apart by commas, each may be weighted ({@code merry*2,calm}); empty: always the scene's {@code idle}
 */
public record PlayerLively(float wander, float pause, float notice, float shift, float glance, float flow, Map<String, PlayerGait> gaits,
        String work, String near, String done, String stroll, String back, String stances) {
    public static final PlayerLively DEFAULT = new PlayerLively(5.0F, 0.35F, 0.25F, 4.0F, 0.4F, 0.35F, Map.of(), "walk", "shuffle", "skip",
            "amble", "back", "");

    public static final Codec<PlayerLively> CODEC = StrictCodecs.<PlayerLively>record(instance -> instance.group(
            StrictCodecs.optional(Codec.floatRange(0.0F, 16.0F), "wander", DEFAULT.wander).forGetter(PlayerLively::wander),
            StrictCodecs.optional(Codec.floatRange(0.0F, 1.0F), "pause", DEFAULT.pause).forGetter(PlayerLively::pause),
            StrictCodecs.optional(Codec.floatRange(0.0F, 1.5F), "notice", DEFAULT.notice).forGetter(PlayerLively::notice),
            StrictCodecs.optional(Codec.floatRange(0.0F, 30.0F), "shift", DEFAULT.shift).forGetter(PlayerLively::shift),
            StrictCodecs.optional(Codec.floatRange(0.0F, 1.0F), "glance", DEFAULT.glance).forGetter(PlayerLively::glance),
            StrictCodecs.optional(Codec.floatRange(0.0F, 1.5F), "flow", DEFAULT.flow).forGetter(PlayerLively::flow),
            StrictCodecs.optional(Codec.unboundedMap(Codec.STRING, PlayerGait.CODEC), "gaits", Map.of()).forGetter(PlayerLively::gaits),
            StrictCodecs.optional(Codec.STRING, "work", DEFAULT.work).forGetter(PlayerLively::work),
            StrictCodecs.optional(Codec.STRING, "near", DEFAULT.near).forGetter(PlayerLively::near),
            StrictCodecs.optional(Codec.STRING, "done", DEFAULT.done).forGetter(PlayerLively::done),
            StrictCodecs.optional(Codec.STRING, "stroll", DEFAULT.stroll).forGetter(PlayerLively::stroll),
            StrictCodecs.optional(Codec.STRING, "back", DEFAULT.back).forGetter(PlayerLively::back),
            StrictCodecs.optional(Codec.STRING, "stances", DEFAULT.stances).forGetter(PlayerLively::stances)
    ).apply(instance, PlayerLively::new)).comapFlatMap(PlayerLively::validate, lively -> lively);

    public PlayerLively {
        gaits = Map.copyOf(gaits);
    }

    /** A gait by name: the scene's own, else a built-in one. */
    public Optional<PlayerGait> gait(String name) {
        PlayerGait own = gaits.get(name);
        return own != null ? Optional.of(own) : Optional.ofNullable(PlayerGait.BUILT_IN.get(name));
    }

    /** The names of a list such as {@code walk*2,shuffle}, without their weights. */
    public static java.util.List<String> names(String list) {
        java.util.List<String> names = new java.util.ArrayList<>();
        for (String entry : list.split(",")) {
            int star = entry.indexOf('*');
            String name = (star < 0 ? entry : entry.substring(0, star)).trim();
            if (!name.isEmpty()) {
                names.add(name);
            }
        }
        return names;
    }

    private static com.mojang.serialization.DataResult<PlayerLively> validate(PlayerLively lively) {
        for (String list : new String[] {lively.work, lively.near, lively.done, lively.stroll, lively.back}) {
            for (String name : names(list)) {
                if (lively.gait(name).isEmpty()) {
                    return com.mojang.serialization.DataResult.error(() -> "\"lively\": no gait \"" + name + "\"; there are "
                            + PlayerGait.BUILT_IN.keySet() + " and the scene's own " + lively.gaits.keySet());
                }
            }
        }
        return com.mojang.serialization.DataResult.success(lively);
    }
}
