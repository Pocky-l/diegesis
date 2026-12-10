package com.pockyl.diegesis.impl.client.hands;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.pockyl.diegesis.api.client.HandFeel;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.scene.NodeInstance;
import com.pockyl.diegesis.impl.client.scene.SceneInstance;

/**
 * Pull to the hand, as with gravity gloves: an open hand pointing at a thing out of its reach (an item in a slot of the station
 * worked at, a stack of the inventory board, a thing lying about) lights it, and a tick is felt each time that changes; shut
 * on it, a flick of the wrist towards oneself (the hand drawn back, or its point thrown up) brings it flying to the hand in an
 * arc, caught if the hand is still shut. For seated play and slots out of reach.
 */
final class HandPull {
    /** How far off a thing may be pointed at, in blocks. */
    private static final double REACH = 4.0;
    /** Station pixels a block. */
    private static final float PIXELS = 16.0F;
    /** A flick: the hand drawn towards the eyes this fast (blocks a tick, over {@link #FLICK_TICKS}) or its point turned up so far. */
    private static final double FLICK_SPEED = 0.07;
    private static final double FLICK_TURN = Math.toRadians(25.0);
    private static final int FLICK_TICKS = 4;
    /** Shut on a thing, the hand has this many ticks for its flick. */
    private static final int ARMED_FOR = 30;

    /** What a hand points at: a node of the open station, a slot of the board, or a thing lying at a place. */
    private record Aim(ClientStation station, NodeInstance node, int slot, Vec3 lying, Vec3 at) {
        boolean same(Aim other) {
            return other != null && node == other.node && slot == other.slot
                    && (lying == null ? other.lying == null : other.lying != null && lying.distanceToSqr(other.lying) < 1.0e-4);
        }
    }

    private static final Aim[] AIMED = new Aim[InteractionHand.values().length];
    private static final Aim[] ARMED = new Aim[InteractionHand.values().length];
    private static final int[] ARMED_TICKS = new int[InteractionHand.values().length];
    private static final boolean[] WAS_CLOSED = new boolean[InteractionHand.values().length];
    /** The last few poses of each hand, newest last: where it was and where it pointed. */
    private static final Vec3[][] PLACES = new Vec3[InteractionHand.values().length][FLICK_TICKS + 1];
    private static final Vec3[][] POINTS = new Vec3[InteractionHand.values().length][FLICK_TICKS + 1];

    private HandPull() {
    }

    /** Whether a grip of the hand is the pull's: it points at a thing to pull, is shut on one, or one is on its way to it. */
    static boolean aims(InteractionHand hand) {
        return AIMED[hand.ordinal()] != null || ARMED[hand.ordinal()] != null || HandProps.pulling(hand);
    }

    /** Every client tick, after the grips of the stations and of the things in the air. */
    static void tick(LocalPlayer player) {
        int board = -1;
        for (InteractionHand hand : InteractionHand.values()) {
            int i = hand.ordinal();
            HandPose pose = Hands.pose(hand);
            boolean closed = Hands.isClosed(hand);
            boolean shut = closed && !WAS_CLOSED[i];
            WAS_CLOSED[i] = closed;
            remember(i, pose);
            if (pose == null) {
                aim(hand, null);
                ARMED[i] = null;
                continue;
            }
            if (!closed) {
                ARMED[i] = null;
                aim(hand, HandProps.holds(hand) || HandProps.pulling(hand) || HandsSession.isBusy(hand) || Hands.touch(pose) != null
                        || HandProps.wants(hand) ? null : find(player, pose));
            } else if (shut && AIMED[i] != null && !HandProps.holds(hand) && !HandsSession.isBusy(hand)) {
                ARMED[i] = AIMED[i];
                ARMED_TICKS[i] = 0;
            } else if (ARMED[i] != null) {
                if (flicked(player, i)) {
                    pull(player, hand, ARMED[i]);
                    ARMED[i] = null;
                    aim(hand, null);
                } else if (++ARMED_TICKS[i] > ARMED_FOR) {
                    ARMED[i] = null;
                }
            }
            Aim shown = ARMED[i] != null ? ARMED[i] : AIMED[i];
            if (shown != null && shown.slot >= 0) {
                board = shown.slot;
            }
        }
        HandTray.aimed = board;
    }

    /** The hand points at a new thing, or at none: the old one is no longer lit, the new one is, and the change is felt. */
    private static void aim(InteractionHand hand, Aim aim) {
        int i = hand.ordinal();
        Aim before = AIMED[i];
        if (aim == null ? before == null : aim.same(before)) {
            return;
        }
        AIMED[i] = aim;
        if (before != null && before.node != null && before.node != Hands.at(InteractionHand.MAIN_HAND)
                && before.node != Hands.at(InteractionHand.OFF_HAND)) {
            before.node.setHovered(false);
        }
        if (aim != null) {
            if (aim.node != null) {
                aim.node.setHovered(true);
            }
            Hands.feel(hand, HandFeel.TICK, 0.7F);
        }
    }

    /** The nearest thing along the hand's line within reach that can be pulled, or null. */
    private static Aim find(LocalPlayer player, HandPose pose) {
        Vec3 origin = pose.position();
        Vector3f way = pose.direction();
        Vec3 direction = new Vec3(way.x, way.y, way.z);
        Aim best = null;
        double bestDistance = REACH;
        Vec3 onBoard = HandTray.meets(origin, direction);
        int slot = onBoard == null ? -1 : HandTray.slotAt(player, onBoard);
        if (slot >= 0 && origin.distanceTo(onBoard) < bestDistance) {
            best = new Aim(null, null, slot, null, HandTray.placeOf(slot));
            bestDistance = origin.distanceTo(onBoard);
        }
        ClientStation station = HandsSession.station();
        SceneInstance scene = station == null || !HandsSession.isConfirmed() ? null : station.scene();
        if (scene != null) {
            Matrix4f toStation = new Matrix4f();
            Vector3f palm = Hands.palmAt(station, pose, toStation);
            Vector3f along = toStation.transformDirection(new Vector3f(way)).normalize();
            SceneInstance.Hit hit = scene.pick(palm, along, node -> node.isEnabled() && node.definition().slot().isPresent()
                    && !HandItems.itemAtNode(station, node).isEmpty());
            double distance = hit == null ? Double.MAX_VALUE : hit.distance() / PIXELS;
            if (hit != null && distance < bestDistance) {
                best = new Aim(station, hit.node(), -1, null, hit.node().worldPosition());
                bestDistance = distance;
            }
        }
        Vec3 lying = HandProps.lyingAlong(origin, direction, bestDistance);
        if (lying != null) {
            best = new Aim(null, null, -1, lying, lying);
        }
        return best;
    }

    private static void remember(int i, HandPose pose) {
        Vec3[] places = PLACES[i];
        Vec3[] points = POINTS[i];
        System.arraycopy(places, 1, places, 0, places.length - 1);
        System.arraycopy(points, 1, points, 0, points.length - 1);
        places[places.length - 1] = pose == null ? null : pose.position();
        Vector3f way = pose == null ? null : pose.direction();
        points[points.length - 1] = way == null ? null : new Vec3(way.x, way.y, way.z);
    }

    /** Whether the hand was flicked towards the player in the last few ticks: drawn back towards the eyes, or its point thrown up. */
    private static boolean flicked(LocalPlayer player, int i) {
        Vec3 then = PLACES[i][0];
        Vec3 now = PLACES[i][FLICK_TICKS];
        Vec3 pointedThen = POINTS[i][0];
        Vec3 pointedNow = POINTS[i][FLICK_TICKS];
        if (then == null || now == null || pointedThen == null || pointedNow == null) {
            return false;
        }
        Vec3 toEyes = player.getEyePosition().subtract(then);
        double drawn = toEyes.lengthSqr() < 1.0e-6 ? 0.0 : now.subtract(then).dot(toEyes.normalize()) / FLICK_TICKS;
        double raised = Math.asin(Math.max(-1.0, Math.min(1.0, pointedNow.y))) - Math.asin(Math.max(-1.0, Math.min(1.0, pointedThen.y)));
        return drawn >= FLICK_SPEED || raised >= FLICK_TURN;
    }

    /** Sends the aimed thing flying to the hand. */
    private static void pull(LocalPlayer player, InteractionHand hand, Aim aim) {
        boolean started;
        if (aim.slot >= 0) {
            started = HandProps.pull(player, hand, aim.slot, 1, aim.at);
        } else if (aim.lying != null) {
            started = HandProps.pullLying(hand, aim.lying);
        } else {
            // Out of the station into the inventory first, as a grip at the slot takes it; what it took then flies to the hand.
            ItemStack before = HandItems.itemAtNode(aim.station, aim.node);
            int slot = before.isEmpty() || !HandsSession.isAt(aim.station) ? -1 : HandItems.takeInto(aim.station, aim.node, player);
            started = slot >= 0 && HandProps.pull(player, hand, slot, HandItems.lastTaken, aim.at);
        }
        if (started) {
            Hands.feel(hand, HandFeel.TICK);
        }
    }
}
