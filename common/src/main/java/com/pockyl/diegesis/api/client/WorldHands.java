package com.pockyl.diegesis.api.client;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;

import com.pockyl.diegesis.impl.client.DiegesisClientRuntime;
import com.pockyl.diegesis.impl.client.hands.AirThings;
import com.pockyl.diegesis.impl.client.hands.HandLooks;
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
     * the surface of a block when the real one is inside it, and where a mod has it when it is placed ({@link #placeHand}).
     */
    public static Optional<WorldHand> drawnHand(InteractionHand hand) {
        return Optional.ofNullable(Hands.drawn(hand));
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
     * Has the hand drawn with its palm at a point of the world for one frame, whatever the controller does: on the knob of a
     * crank it turns, on the face of a display it was pushed through. What it holds goes with it. Only the drawing: {@link #hand}
     * stays the real hand. Say it every frame, best from {@link HandLook#frame} or a station's own frame; said later, while the
     * eyes are being drawn, it counts for the next frame, so that both see the hand at one place. Once it is said no more, the
     * drawn hand goes back to the real one over about an eighth of a second. Nothing without a tracked hand.
     */
    public static void placeHand(InteractionHand hand, Vec3 at) {
        Hands.place(hand, at);
    }

    /**
     * The button the hand's grip was last shut with, for a {@link HandUse} that does one thing by the trigger and another by the
     * grip: ask it in {@link HandUse#press}. Often {@link HandButton#UNKNOWN}, see there.
     */
    public static HandButton button(InteractionHand hand) {
        return Hands.button(hand);
    }

    /**
     * Whether the hand's trigger is down as this frame has it: for the main hand the button the game's attack is bound to. Unlike
     * {@link HandUse#release}, which comes with a tick and only once the grip is let go as well, it tells the very frame the finger
     * opened: for a throw. Where the VR mod cannot tell it, the hand being shut by anything but the grip.
     */
    public static boolean isTriggerDown(InteractionHand hand) {
        return Hands.isTriggerDown(hand);
    }

    /**
     * Opens the station of the block at {@code pos} (any part of it) for the tracked hands, as a use of the block would, whoever comes
     * upon it: a machine that starts as the player steps up to it. False when there is none that opens now, or no hand is tracked.
     */
    public static boolean openStation(net.minecraft.core.BlockPos pos) {
        return DiegesisClientRuntime.openForHands(pos);
    }

    /** The station in the world the tracked hands work at, opened beside them with no screen; a held one is not it. */
    public static Optional<StationView> station() {
        return Optional.ofNullable(com.pockyl.diegesis.impl.client.hands.HandsSession.station());
    }

    /**
     * Whether the picture being drawn is the frame's first: the VR mod draws the level once per eye (and once for each camera of
     * its own), and what moves by the frame is to be stepped only then. True out of VR.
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
     * Adds a look for stacks held in tracked hands: what it draws, the game and the VR mod do not. Call it while the client
     * starts; the first one registered is asked first.
     *
     * @throws IllegalStateException when {@code id} has a look already
     */
    public static void registerLook(ResourceLocation id, HandLook look) {
        HandLooks.register(id, look);
    }

    /**
     * Adds a thing that hangs in the air for the hands to work: drawn once per eye while it says it is shown. Call it while the client
     * starts.
     *
     * @throws IllegalStateException when {@code id} has a thing already
     */
    public static void registerThing(ResourceLocation id, AirThing thing) {
        AirThings.register(id, thing);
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
