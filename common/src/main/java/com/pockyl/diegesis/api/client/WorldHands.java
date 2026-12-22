package com.pockyl.diegesis.api.client;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;

import com.pockyl.diegesis.impl.client.hands.HandLooks;
import com.pockyl.diegesis.impl.client.hands.HandPose;
import com.pockyl.diegesis.impl.client.hands.HandSolid;
import com.pockyl.diegesis.impl.client.hands.HandTyping;
import com.pockyl.diegesis.impl.client.hands.Hands;
import com.pockyl.diegesis.impl.client.vr.VrSupport;

import java.util.Optional;

/**
 * The local player's tracked hands and headset (VR) in the world, away from any station too: for hand work that is not at a
 * block, such as a device held in the hand or a pet stroked. Works with whatever VR mod the library knows (Vivecraft 1.3.0 and
 * later) and names none of its types. Without one, or with VR off, everything here is empty or false. Client only.
 * Experimental, see {@link TrackedHand}.
 *
 * <p>A hand at a station is given to the station's own code as {@link StationView#trackedHand(InteractionHand)}, in its pixels.
 */
public final class WorldHands {
    private WorldHands() {
    }

    /** Whether the player is in VR, standing with tracked hands or seated without. */
    public static boolean isVr() {
        return Hands.isVr();
    }

    /** Whether the player's hands are tracked now: standing VR, hand work not switched off. */
    public static boolean isTracking() {
        return Hands.isActive();
    }

    /** The hand for work: empty when it is not tracked, and while a screen of the game is open, which has the hands then. */
    public static Optional<WorldHand> hand(InteractionHand hand) {
        return Optional.ofNullable(Hands.workPose(hand)).map(Hands::inWorld);
    }

    /**
     * The hand for drawing what is in it, also under a screen of the game: where the hand is drawn this frame, which is on
     * the surface of a block when the real one is inside it.
     */
    public static Optional<WorldHand> drawnHand(InteractionHand hand) {
        HandPose pose = Hands.trackedPose(hand);
        return pose == null ? Optional.empty() : Optional.of(Hands.inWorld(
                new HandPose(hand, pose.position().add(HandSolid.offset(hand)), pose.rotation(), pose.velocity())));
    }

    /** The headset, seated too; empty out of VR. */
    public static Optional<WorldHead> head() {
        return Optional.ofNullable(Hands.head()).map(head -> new WorldHead(head.position(), head.forward(), head.up()));
    }

    /**
     * The VR mod's world scale: how many times bigger than the world the player is, 1 without VR. What is drawn at a hand is
     * drawn this many times bigger, so that it keeps its size to the player.
     */
    public static float scale() {
        return VrSupport.worldScale();
    }

    /**
     * The hand feels one of the library's named feels at {@code share} (0 to 1) of its strength; asked again before its own
     * length is over it is one feel. Nothing without a tracked hand.
     */
    public static void feel(InteractionHand hand, HandFeel feel, float share) {
        Hands.feel(hand, feel, share);
    }

    /**
     * Draws the hand at {@code at} (world) in this frame instead of where the controller is: on a crank's knob, on the face of a
     * display it was pushed through. What it holds goes with it. Call it every frame it is so, before the hands are drawn;
     * {@link #hand} stays the real one, for work.
     */
    public static void placeHand(InteractionHand hand, Vec3 at) {
        HandSolid.place(hand, at);
    }

    /**
     * Whether the level is being drawn for the first time in this frame: VR draws it once for each eye, and what moves by itself
     * steps only once. Always true without VR.
     */
    public static boolean isFirstEye() {
        return VrSupport.isFirstEye();
    }

    /**
     * Gives what the player types to {@code sink} while no screen of the game is open, and brings up the VR mod's keyboard; null
     * ends it and puts the keyboard away. Letters and keys do not reach the game meanwhile (a real keyboard's too, F1 to F25
     * aside), so nothing walks or throws by them. It ends by itself with Escape, when the player puts the keyboard away, and as the
     * world is left; {@link TypeSink#onKey} then hears an Escape. At a station use {@link DiegesisClient#textInput}.
     */
    public static void typeInto(TypeSink sink) {
        HandTyping.typeInto(sink);
    }

    /**
     * Adds a way of drawing what a hand holds. Call it while the client starts; the first one registered is asked first.
     *
     * @throws IllegalStateException when {@code id} has a look already
     */
    public static void registerLook(ResourceLocation id, HandLook look) {
        HandLooks.register(id, look);
    }

    /**
     * Adds a use of the hands in the world. Call it while the client starts, as the {@link DiegesisClient} register methods; the
     * first one registered is asked first.
     *
     * @throws IllegalStateException when {@code id} has a use already
     */
    public static void register(ResourceLocation id, HandUse use) {
        Hands.uses().register(id, use);
    }
}
