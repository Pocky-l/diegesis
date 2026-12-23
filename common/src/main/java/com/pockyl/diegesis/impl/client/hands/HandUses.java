package com.pockyl.diegesis.impl.client.hands;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;

import com.pockyl.diegesis.DiegesisMod;
import com.pockyl.diegesis.api.client.HandUse;
import com.pockyl.diegesis.api.client.WorldHand;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;

/**
 * Whose a tracked hand's grip is: the stations', or one of the uses mods registered for the hands in the world
 * ({@link HandUse}). Told where the hands are and what the stations reach, and knows nothing of the client, so the order of the
 * claims is tested without one. {@link Hands} feeds it.
 */
public final class HandUses {
    private static final int HANDS = InteractionHand.values().length;

    private final List<Named> uses = new CopyOnWriteArrayList<>();
    /** The use that has each hand whole, as of the last tick. */
    private final HandUse[] takers = new HandUse[HANDS];
    /** The use that would get a grip of each open hand, as of the last tick. */
    private final HandUse[] wanting = new HandUse[HANDS];
    /** The use whose grip each shut hand is. */
    private final HandUse[] owners = new HandUse[HANDS];
    /** Whether each hand's grip is the stations', now and as of the last tick. */
    private final boolean[] stations = new boolean[HANDS];
    private final boolean[] stationsBefore = new boolean[HANDS];

    /** A mod's use behind a guard: one that fails is told of once and not asked any more, as a station's code is. */
    private static final class Named implements HandUse {
        private final ResourceLocation id;
        private final HandUse use;
        private boolean failed;

        Named(ResourceLocation id, HandUse use) {
            this.id = id;
            this.use = use;
        }

        ResourceLocation id() {
            return id;
        }

        private boolean ask(BooleanSupplier question) {
            if (failed) {
                return false;
            }
            try {
                return question.getAsBoolean();
            } catch (RuntimeException e) {
                failed = true;
                DiegesisMod.LOGGER.error("Hand use {} failed and is not used any more", id, e);
                return false;
            }
        }

        private void tell(Runnable what) {
            ask(() -> {
                what.run();
                return true;
            });
        }

        @Override
        public boolean wants(WorldHand hand) {
            return ask(() -> use.wants(hand));
        }

        @Override
        public boolean takesHand(InteractionHand hand) {
            return ask(() -> use.takesHand(hand));
        }

        @Override
        public boolean stillsSwing(InteractionHand hand) {
            return ask(() -> use.stillsSwing(hand));
        }

        @Override
        public boolean stillsUse(InteractionHand hand) {
            return ask(() -> use.stillsUse(hand));
        }

        @Override
        public void press(WorldHand hand) {
            tell(() -> use.press(hand));
        }

        @Override
        public void hold(WorldHand hand) {
            tell(() -> use.hold(hand));
        }

        @Override
        public void release(InteractionHand hand) {
            tell(() -> use.release(hand));
        }
    }

    public synchronized void register(ResourceLocation id, HandUse use) {
        if (uses.stream().anyMatch(named -> named.id().equals(id))) {
            throw new IllegalStateException("Hand use " + id + " is registered twice");
        }
        uses.add(new Named(id, use));
    }

    public boolean isEmpty() {
        return uses.isEmpty();
    }

    /**
     * Once a tick for each hand, before the stations look at it.
     *
     * @param at        the hand, null while it cannot work (not tracked, a screen open)
     * @param atStation whether the stations have something for a grip of the hand now; asked only when it matters
     */
    public void tick(InteractionHand hand, WorldHand at, BooleanSupplier atStation) {
        int i = hand.ordinal();
        // A hand the stations have a grip of stays theirs until they have seen it open: they put down what it held there.
        takers[i] = stations[i] || stationsBefore[i] ? null : taker(hand);
        stationsBefore[i] = stations[i];
        wanting[i] = null;
        if (owners[i] != null) {
            if (at == null) {
                release(hand);
            } else {
                owners[i].hold(at);
            }
        } else if (at != null && !stations[i] && !atStation.getAsBoolean()) {
            wanting[i] = wanting(at);
        }
    }

    /** No hand is tracked any more: every use's grip ends and no hand is taken. */
    public void lose() {
        for (InteractionHand hand : InteractionHand.values()) {
            if (owners[hand.ordinal()] != null) {
                release(hand);
            }
            takers[hand.ordinal()] = null;
            wanting[hand.ordinal()] = null;
        }
    }

    /**
     * The hand shut: the stations have it when something of theirs is there, else the use that wants it, else the stations again
     * (a hand shut at nothing). A hand that is a use's whole is never the stations'. False when the grip is nobody's.
     *
     * @param at the hand, null while it cannot work
     */
    public boolean press(InteractionHand hand, WorldHand at, BooleanSupplier atStation) {
        int i = hand.ordinal();
        if (isShut(hand)) {
            return true;
        }
        if (at != null && (takers[i] != null || !atStation.getAsBoolean())) {
            // The use that said so in the last tick keeps its word when the hand has moved a little since.
            HandUse use = wanting[i] != null ? wanting[i] : wanting(at);
            if (use != null) {
                owners[i] = use;
                wanting[i] = null;
                use.press(new WorldHand(hand, at.position(), at.rotation(), at.velocity(), true));
                return true;
            }
        }
        stations[i] = takers[i] == null;
        return stations[i];
    }

    /** The hand opened, or its grip ended otherwise. */
    public void release(InteractionHand hand) {
        int i = hand.ordinal();
        stations[i] = false;
        HandUse use = owners[i];
        owners[i] = null;
        if (use != null) {
            use.release(hand);
        }
    }

    /** Whether the hand is not there for the stations: a use's whole, or shut in a use's grip. */
    public boolean isHidden(InteractionHand hand) {
        return takers[hand.ordinal()] != null || owners[hand.ordinal()] != null;
    }

    /** Whether a use would get a grip of the hand, as of the last tick. */
    public boolean isWanted(InteractionHand hand) {
        return wanting[hand.ordinal()] != null;
    }

    /** Whether the hand is shut in a grip of the stations. */
    public boolean isStations(InteractionHand hand) {
        return stations[hand.ordinal()];
    }

    /** Whether the hand is shut in anybody's grip. */
    public boolean isShut(InteractionHand hand) {
        return stations[hand.ordinal()] || owners[hand.ordinal()] != null;
    }

    /** Whether a use asks that this hand's swings are nothing to the VR mod now. */
    public boolean stillsSwing(InteractionHand hand) {
        for (Named named : uses) {
            if (named.stillsSwing(hand)) {
                return true;
            }
        }
        return false;
    }

    /** Whether a use keeps the VR mod from using what the hand holds near the face. */
    public boolean stillsUse(InteractionHand hand) {
        for (Named named : uses) {
            if (named.stillsUse(hand)) {
                return true;
            }
        }
        return false;
    }

    private HandUse taker(InteractionHand hand) {
        for (Named named : uses) {
            if (named.takesHand(hand)) {
                return named;
            }
        }
        return null;
    }

    private HandUse wanting(WorldHand at) {
        HandUse taker = takers[at.hand().ordinal()];
        if (taker != null) {
            return taker.wants(at) ? taker : null;
        }
        for (Named named : uses) {
            if (named.wants(at)) {
                return named;
            }
        }
        return null;
    }

    /**
     * Whether a hand's trigger is down, from what is known: what the source {@code said}, or when it cannot tell whether the hand is
     * shut, unless that was by the grip.
     */
    public static boolean isTriggerDown(Boolean said, boolean shut, com.pockyl.diegesis.api.client.HandButton by) {
        return said != null ? said : shut && by != com.pockyl.diegesis.api.client.HandButton.GRIP;
    }
}
