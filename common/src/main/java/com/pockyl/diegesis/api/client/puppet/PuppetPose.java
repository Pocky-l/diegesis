package com.pockyl.diegesis.api.client.puppet;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** How a {@link ModelPuppet} has a player's model stand in a frame. Every field is for the puppet to write. */
public final class PuppetPose {
    /** Where the model's soles are, in the world. */
    public Vec3 feet = Vec3.ZERO;
    /** How high (blocks) that is off the ground: the shadow stays down there. */
    public float air;
    /** The way it faces, degrees, as entities do. */
    public float yaw;
    /** Where the top of its head is, in the world, for the name over it. */
    public Vec3 crown = Vec3.ZERO;

    public final Part head = new Part();
    public final Part body = new Part();
    public final Part rightArm = new Part();
    public final Part leftArm = new Part();
    public final Part rightLeg = new Part();
    public final Part leftLeg = new Part();

    /** The whole model tipped forward and to its right, radians, about a point {@link #tipAt} pixels over its soles. */
    public float tipForward;
    public float tipRight;
    public float tipAt = 12.0F;
    /** Squash and stretch from the soles up: how tall and how wide it is drawn, 1 as it is. */
    public float tall = 1.0F;
    public float wide = 1.0F;

    /** What its hands hold. What the player really holds is not shown. */
    public ItemStack rightHand = ItemStack.EMPTY;
    public ItemStack leftHand = ItemStack.EMPTY;
    /** How large those are drawn, of how the game draws a held thing. */
    public float heldSize = 1.0F;

    /** Set once the model of a player who left is back with them: the library takes it from there. */
    public boolean gone;

    /** One part of the model, in the game's model space: y goes down, the soles at 24, the front towards -z. */
    public static final class Part {
        /** Where its pivot is, model pixels. */
        public final Vector3f at = new Vector3f();
        /** Its turn about x, y and z, radians, as the game's model parts take it. */
        public final Vector3f turn = new Vector3f();
        /** How long it is drawn, of its own length: a leg a little shorter takes a step or a low stance without sliding. */
        public float length = 1.0F;
    }
}
