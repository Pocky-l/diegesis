package com.pockyl.diegesis.impl.client.vr;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.vivecraft.api.client.HeldInteractModule;
import org.vivecraft.api.client.VRClientAPI;
import org.vivecraft.api.client.VRRenderingAPI;
import org.vivecraft.api.data.VRBodyPart;
import org.vivecraft.api.data.VRBodyPartData;
import org.vivecraft.api.data.VRPose;
import org.vivecraft.api.data.VRPoseHistory;

import com.pockyl.diegesis.api.client.HandButton;
import com.pockyl.diegesis.impl.client.hands.HandPose;
import com.pockyl.diegesis.impl.client.hands.HandRide;
import com.pockyl.diegesis.impl.client.hands.HandSource;
import com.pockyl.diegesis.impl.client.hands.Hands;

/**
 * Vivecraft's controllers as the player's hands, through its mod API (Vivecraft 1.3.0 and later). The Interact key
 * (trigger and grip by default) closes a hand that is at a node of a station, or that a mod's use of the hands in the world
 * wants; Vivecraft gives it to no other use while it is held, and has it as ever otherwise.
 */
final class VivecraftHands implements HandSource, HeldInteractModule {
    private static final ResourceLocation ID = new ResourceLocation("diegesis", "station_hands");
    /** Ticks a let-go thing's speed is averaged over. */
    private static final int THROW_TICKS = 3;

    private VivecraftHands() {
    }

    static void register() {
        VivecraftHands hands = new VivecraftHands();
        VRClientAPI.instance().addClientRegistrationHandler(event -> event.registerInteractModules(hands));
        Hands.install(hands);
    }

    @Override
    public boolean isTracking() {
        VRClientAPI api = VRClientAPI.instance();
        // A seated player has no hands of their own: the mouse works the stations as ever.
        return api.isVRActive() && !api.isSeated();
    }

    @Override
    public boolean isVr() {
        return VRClientAPI.instance().isVRActive();
    }

    @Override
    public HandPose pose(InteractionHand hand) {
        VRClientAPI api = VRClientAPI.instance();
        VRPose pose = api.getWorldRenderPose();
        if (pose == null) {
            pose = api.getPreTickWorldPose();
        }
        VRBodyPartData data = pose == null ? null : pose.getHand(hand);
        if (data == null) {
            return null;
        }
        Vec3 velocity = Vec3.ZERO;
        VRPoseHistory history = api.getHistoricalVRPoses();
        if (history != null && history.ticksOfHistory() >= THROW_TICKS) {
            velocity = history.averageVelocity(VRBodyPart.fromInteractionHand(hand), THROW_TICKS);
        }
        return new HandPose(hand, data.getPos(), data.getRotation(), velocity);
    }

    /** Vivecraft's world scale (how many times bigger than the world the player is), 1 out of VR. */
    static float worldScale() {
        VRClientAPI api = VRClientAPI.instance();
        return api.isVRActive() ? api.getWorldScale() : 1.0F;
    }

    /** Whether the pass being drawn is the frame's first; true out of VR. */
    static boolean isFirstEye() {
        return !VRClientAPI.instance().isVRActive() || VRRenderingAPI.instance().isFirstRenderPass();
    }

    /** The headset as last drawn; the world's turn from the room is read off the head in both, after the same tick. */
    static VrSupport.Head head() {
        VRClientAPI api = VRClientAPI.instance();
        if (!api.isVRActive()) {
            return null;
        }
        VRPose pose = api.getWorldRenderPose();
        if (pose == null) {
            pose = api.getPreTickWorldPose();
        }
        VRBodyPartData head = pose == null ? null : pose.getHead();
        if (head == null) {
            return null;
        }
        Vector3f up = new Quaternionf(head.getRotation()).transform(new Vector3f(0.0F, 1.0F, 0.0F));
        double turn = 0.0;
        VRPose world = api.getPostTickWorldPose();
        VRPose room = api.getPostTickRoomPose();
        if (world != null && room != null && world.getHead() != null && room.getHead() != null) {
            Vector3f ahead = new Quaternionf(world.getHead().getRotation()).mul(new Quaternionf(room.getHead().getRotation()).invert())
                    .transform(new Vector3f(0.0F, 0.0F, 1.0F));
            turn = Math.atan2(-ahead.x, ahead.z);
        }
        return new VrSupport.Head(head.getPos(), head.getDir(), new Vec3(up.x, up.y, up.z), turn);
    }

    /**
     * The room as this frame is drawn: Vivecraft glides it from where it was before the tick to where it is after it, and tells
     * the headset in the room and in the world at both ends.
     */
    static HandRide.Room room(float partialTick) {
        VRClientAPI api = VRClientAPI.instance();
        if (!api.isVRActive()) {
            return null;
        }
        float scale = api.getWorldScale();
        HandRide.Room after = room(api.getPostTickWorldPose(), api.getPostTickRoomPose(), scale);
        HandRide.Room before = room(api.getPreTickWorldPose(), api.getLatestRoomPose(), scale);
        if (after == null || before == null) {
            return after == null ? before : after;
        }
        return new HandRide.Room(before.origin().lerp(after.origin(), partialTick),
                new Quaternionf(before.turn()).slerp(after.turn(), partialTick));
    }

    private static HandRide.Room room(VRPose world, VRPose room, float scale) {
        if (world == null || room == null || world.getHead() == null || room.getHead() == null) {
            return null;
        }
        // The room is only ever turned about the vertical.
        Vector3f ahead = new Quaternionf(world.getHead().getRotation()).mul(new Quaternionf(room.getHead().getRotation()).invert())
                .transform(new Vector3f(0.0F, 0.0F, 1.0F));
        Quaternionf turn = new Quaternionf().rotationY((float) Math.atan2(ahead.x, ahead.z));
        Vec3 at = room.getHead().getPos();
        Vector3f head = turn.transform(new Vector3f((float) at.x, (float) at.y, (float) at.z).mul(scale));
        return new HandRide.Room(world.getHead().getPos().subtract(head.x, head.y, head.z), turn);
    }

    @Override
    public void pulse(InteractionHand hand, float seconds, float strength) {
        pulse(hand, seconds, 160.0F, strength);
    }

    @Override
    public void pulse(InteractionHand hand, float seconds, float frequency, float strength) {
        VRClientAPI.instance().triggerHapticPulse(VRBodyPart.fromInteractionHand(hand), seconds, frequency, strength, 0.0F);
    }

    @Override
    public HandButton button(InteractionHand hand) {
        return VrSupport.button(hand);
    }

    @Override
    public Boolean triggerDown(InteractionHand hand) {
        return VrSupport.triggerDown(hand);
    }

    @Override
    public ResourceLocation getId() {
        return ID;
    }

    /** Before Vivecraft's own uses of the key (0 to 1500): a hand at a station's node means the station, one a use wants that use. */
    @Override
    public int getPriority() {
        return -100;
    }

    @Override
    public boolean isActive(LocalPlayer player, InteractionHand hand, Vec3 handPosition) {
        return Hands.wantsGrip(hand);
    }

    @Override
    public boolean onPress(LocalPlayer player, InteractionHand hand) {
        return Hands.setClosed(hand, true);
    }

    @Override
    public boolean onHoldTick(LocalPlayer player, InteractionHand hand) {
        return Hands.isShut(hand);
    }

    @Override
    public void onRelease(LocalPlayer player, InteractionHand hand) {
        Hands.setClosed(hand, false);
    }

    @Override
    public void reset(LocalPlayer player, InteractionHand hand) {
        Hands.setClosed(hand, false);
    }

    /** The model's own hand does the work: no swing of the arm on top. */
    @Override
    public boolean swingsArm() {
        return false;
    }
}
