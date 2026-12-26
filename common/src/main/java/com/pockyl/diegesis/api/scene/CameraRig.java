package com.pockyl.diegesis.api.scene;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.pockyl.diegesis.impl.codec.StrictCodecs;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Where the camera goes while a player works at the block. Coordinates are Blockbench pixels relative to the block's
 * corner, for a block facing north (its front on the -Z side, as Blockbench shows a block model); the library turns
 * them with the block.
 *
 * @param position   the camera's position
 * @param target     the point the camera looks at
 * @param fov        vertical field of view in degrees while focused; 0 keeps the player's setting
 * @param transition seconds the camera takes to fly in and out
 * @param inventory  a second shot the camera glides to while the scene's inventory is shown (a {@code toggle} layout
 *                   opened with Tab, or an item on the cursor): frame the inventory and the slots it fills together,
 *                   and back when it hides. Without it the camera stays put
 * @param glances    other places the player's look can go to: the cursor at an edge of the screen, or code, glides the
 *                   camera there and back
 * @param seats      the view from each seat of the station ({@code StationType.Builder.seat}), by seat id: a player in a
 *                   seat sees that shot instead of {@code position} and {@code target}. Who has no seat, or a seat without
 *                   a shot, sees the rig's own
 * @param neighbors  going over to a station standing next to this one, by the cursor at an edge of the screen
 * @param keepWidth  the narrowest window shape (width / height) that sees the whole width of the shot: a narrower window, such
 *                   as 4:3 or a game snapped to half a screen, gets a wider vertical field of view instead of losing the sides.
 *                   Only with a {@code fov} of the rig's own; 0 keeps the vertical field of view in any window
 * @param interactiveAt the share of the flight in, 0..1, from which the player may already click: 1 (the default) waits until the
 *                   camera has arrived. A station used all the time takes clicks during the last part of the flight
 * @param heldFrom   where a held station's scene comes from as it opens, and goes back to as it closes
 * @param orbit      turning the camera round the target by dragging, and nearer or further by the wheel; none by default
 * @param backdrop   the world behind the shot darkened while working here; none by default
 * @param parallax   the camera leaning after the cursor; none by default
 */
public record CameraRig(Vector3fc position, Vector3fc target, float fov, float transition, Optional<CameraShot> inventory,
        List<CameraGlance> glances, Map<String, CameraShot> seats, CameraNeighbors neighbors, float keepWidth, float interactiveAt,
        HeldFrom heldFrom, Optional<CameraOrbit> orbit, Optional<CameraBackdrop> backdrop, Optional<CameraParallax> parallax) {
    /** 16:9, the shape most screens have and stations are framed for. */
    public static final float WIDE = 16.0F / 9.0F;

    /** Looks down at the top of the block from the front, like a person standing at a table. */
    public static final CameraRig DEFAULT = new CameraRig(new Vector3f(8.0F, 36.0F, -12.0F), new Vector3f(8.0F, 16.0F, 7.0F), 0.0F, 0.4F,
            Optional.empty(), List.of(), Map.of(), CameraNeighbors.DEFAULT, WIDE, 1.0F);

    /**
     * A held station's shot when its scene keeps the block shot ({@link #forHeld()}): the eyes 8 pixels above and 12 in front of
     * the target, so a subject round the middle of the cell floats about three quarters of a block ahead and a little below them,
     * clear of the inventory at the bottom of the screen. The rig's position is put at the player's eyes.
     */
    public static final CameraRig HELD = new CameraRig(new Vector3f(8.0F, 14.0F, -4.0F), new Vector3f(8.0F, 6.0F, 8.0F), 0.0F, 0.35F,
            Optional.empty(), List.of(), Map.of(), CameraNeighbors.DEFAULT, WIDE, 1.0F);

    public static final Codec<CameraRig> CODEC = StrictCodecs.record(instance -> instance.group(
            StrictCodecs.optional(StrictCodecs.VEC3, "position", new Vector3f(DEFAULT.position)).forGetter(r -> new Vector3f(r.position)),
            StrictCodecs.optional(StrictCodecs.VEC3, "target", new Vector3f(DEFAULT.target)).forGetter(r -> new Vector3f(r.target)),
            StrictCodecs.optional(Codec.floatRange(0.0F, 170.0F), "fov", DEFAULT.fov).forGetter(CameraRig::fov),
            StrictCodecs.optional(Codec.floatRange(0.0F, 10.0F), "transition", DEFAULT.transition).forGetter(CameraRig::transition),
            StrictCodecs.optional(CameraShot.CODEC, "inventory").forGetter(CameraRig::inventory),
            StrictCodecs.optional(CameraGlance.CODEC.listOf(), "glances", List.of()).forGetter(CameraRig::glances),
            StrictCodecs.optional(Codec.unboundedMap(Codec.STRING, CameraShot.CODEC), "seats", Map.of()).forGetter(CameraRig::seats),
            StrictCodecs.optional(CameraNeighbors.CODEC, "neighbors", CameraNeighbors.DEFAULT).forGetter(CameraRig::neighbors),
            StrictCodecs.optional(Codec.floatRange(0.0F, 10.0F), "keep_width", WIDE).forGetter(CameraRig::keepWidth),
            StrictCodecs.optional(Codec.floatRange(0.0F, 1.0F), "interactive_at", 1.0F).forGetter(CameraRig::interactiveAt),
            StrictCodecs.optional(HeldFrom.CODEC, "held_from", HeldFrom.HAND).forGetter(CameraRig::heldFrom),
            StrictCodecs.optional(CameraOrbit.CODEC, "orbit").forGetter(CameraRig::orbit),
            StrictCodecs.optional(CameraBackdrop.CODEC, "backdrop").forGetter(CameraRig::backdrop),
            StrictCodecs.optional(CameraParallax.CODEC, "parallax").forGetter(CameraRig::parallax)
    ).apply(instance, CameraRig::new));

    public CameraRig {
        position = new Vector3f(position);
        target = new Vector3f(target);
        glances = List.copyOf(glances);
        seats = Map.copyOf(seats);
    }

    /** A rig whose camera keeps still under the cursor, as before there was a parallax. */
    public CameraRig(Vector3fc position, Vector3fc target, float fov, float transition, Optional<CameraShot> inventory,
            List<CameraGlance> glances, Map<String, CameraShot> seats, CameraNeighbors neighbors, float keepWidth, float interactiveAt,
            HeldFrom heldFrom, Optional<CameraOrbit> orbit, Optional<CameraBackdrop> backdrop) {
        this(position, target, fov, transition, inventory, glances, seats, neighbors, keepWidth, interactiveAt, heldFrom, orbit, backdrop,
                Optional.empty());
    }

    /** A rig whose held scene comes from the hand, without an orbit or a backdrop. */
    public CameraRig(Vector3fc position, Vector3fc target, float fov, float transition, Optional<CameraShot> inventory,
            List<CameraGlance> glances, Map<String, CameraShot> seats, CameraNeighbors neighbors, float keepWidth, float interactiveAt) {
        this(position, target, fov, transition, inventory, glances, seats, neighbors, keepWidth, interactiveAt, HeldFrom.HAND,
                Optional.empty(), Optional.empty());
    }

    /** A rig that takes clicks once the camera has arrived. */
    public CameraRig(Vector3fc position, Vector3fc target, float fov, float transition, Optional<CameraShot> inventory,
            List<CameraGlance> glances, Map<String, CameraShot> seats, CameraNeighbors neighbors, float keepWidth) {
        this(position, target, fov, transition, inventory, glances, seats, neighbors, keepWidth, 1.0F);
    }

    /** A rig that keeps the width of a 16:9 shot in narrower windows. */
    public CameraRig(Vector3fc position, Vector3fc target, float fov, float transition, Optional<CameraShot> inventory,
            List<CameraGlance> glances, Map<String, CameraShot> seats, CameraNeighbors neighbors) {
        this(position, target, fov, transition, inventory, glances, seats, neighbors, WIDE);
    }

    /** A rig with the default {@link CameraNeighbors}. */
    public CameraRig(Vector3fc position, Vector3fc target, float fov, float transition, Optional<CameraShot> inventory,
            List<CameraGlance> glances, Map<String, CameraShot> seats) {
        this(position, target, fov, transition, inventory, glances, seats, CameraNeighbors.DEFAULT, WIDE);
    }

    /** A camera at {@code position} looking at {@code target}, with the player's field of view. */
    public static CameraRig of(Vector3fc position, Vector3fc target) {
        return new CameraRig(position, target, 0.0F, DEFAULT.transition, Optional.empty(), List.of(), Map.of(), CameraNeighbors.DEFAULT,
                WIDE, 1.0F);
    }

    /**
     * This rig for a held station: one that keeps the block shot's position and target (a scene without its own camera) takes
     * {@link #HELD}'s, and the transition of {@link #HELD} when it keeps the block one; everything else stays.
     */
    public CameraRig forHeld() {
        if (!position.equals(DEFAULT.position) || !target.equals(DEFAULT.target)) {
            return this;
        }
        float time = transition == DEFAULT.transition ? HELD.transition : transition;
        return new CameraRig(HELD.position, HELD.target, fov, time, inventory, glances, seats, neighbors, keepWidth, interactiveAt, heldFrom,
                orbit, backdrop, parallax);
    }

    /** The same rig gliding to {@code shot} while the inventory is shown. */
    public CameraRig withInventoryShot(CameraShot shot) {
        return new CameraRig(position, target, fov, transition, Optional.of(shot), glances, seats, neighbors, keepWidth, interactiveAt,
                heldFrom, orbit, backdrop, parallax);
    }

    /** The same rig with one more place to look at. */
    public CameraRig withGlance(CameraGlance glance) {
        List<CameraGlance> all = new ArrayList<>(glances);
        all.add(glance);
        return new CameraRig(position, target, fov, transition, inventory, all, seats, neighbors, keepWidth, interactiveAt, heldFrom,
                orbit, backdrop, parallax);
    }

    /** The same rig with the view from one more seat. */
    public CameraRig withSeat(String seat, CameraShot shot) {
        Map<String, CameraShot> all = new java.util.HashMap<>(seats);
        all.put(seat, shot);
        return new CameraRig(position, target, fov, transition, inventory, glances, all, neighbors, keepWidth, interactiveAt, heldFrom,
                orbit, backdrop, parallax);
    }

    /** The same rig with other rules for going over to neighbouring stations ({@link CameraNeighbors#NONE}: never). */
    public CameraRig withNeighbors(CameraNeighbors value) {
        return new CameraRig(position, target, fov, transition, inventory, glances, seats, value, keepWidth, interactiveAt, heldFrom,
                orbit, backdrop, parallax);
    }

    /** The same rig keeping the width of a shot of this shape (width / height) in narrower windows; 0: never. */
    public CameraRig withKeepWidth(float value) {
        return new CameraRig(position, target, fov, transition, inventory, glances, seats, neighbors, value, interactiveAt, heldFrom,
                orbit, backdrop, parallax);
    }

    /** The same rig taking clicks from this share of the flight in, 0..1. */
    public CameraRig withInteractiveAt(float value) {
        return new CameraRig(position, target, fov, transition, inventory, glances, seats, neighbors, keepWidth, value, heldFrom,
                orbit, backdrop, parallax);
    }

    /** The same rig with its held scene coming from {@code value}. */
    public CameraRig withHeldFrom(HeldFrom value) {
        return new CameraRig(position, target, fov, transition, inventory, glances, seats, neighbors, keepWidth, interactiveAt, value,
                orbit, backdrop, parallax);
    }

    /** The same rig turned round its target by dragging ({@link CameraOrbit#DEFAULT} for the usual feel). */
    public CameraRig withOrbit(CameraOrbit value) {
        return new CameraRig(position, target, fov, transition, inventory, glances, seats, neighbors, keepWidth, interactiveAt, heldFrom,
                Optional.of(value), backdrop, parallax);
    }

    /** The same rig darkening the world behind its shot ({@link CameraBackdrop#DEFAULT}). */
    public CameraRig withBackdrop(CameraBackdrop value) {
        return new CameraRig(position, target, fov, transition, inventory, glances, seats, neighbors, keepWidth, interactiveAt, heldFrom,
                orbit, Optional.of(value), parallax);
    }

    /** The same rig leaning after the cursor ({@link CameraParallax#DEFAULT} for the usual feel). */
    public CameraRig withParallax(CameraParallax value) {
        return new CameraRig(position, target, fov, transition, inventory, glances, seats, neighbors, keepWidth, interactiveAt, heldFrom,
                orbit, backdrop, Optional.of(value));
    }

    /** The glance with this id. */
    public Optional<CameraGlance> glance(String id) {
        return glances.stream().filter(glance -> glance.id().equals(id)).findFirst();
    }

    /** Where a held station's scene comes from as it opens. */
    public enum HeldFrom implements StringRepresentable {
        /** Out of the hand that holds the item, where the item is seen in first person, flying with the camera. */
        HAND("hand"),
        /** Up from below the view, straight. */
        BELOW("below");

        public static final Codec<HeldFrom> CODEC = StringRepresentable.fromEnum(HeldFrom::values);

        private final String name;

        HeldFrom(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }
}
