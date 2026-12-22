package com.pockyl.diegesis.impl.client.hands;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import com.pockyl.diegesis.DiegesisMod;
import com.pockyl.diegesis.api.client.HandLook;
import com.pockyl.diegesis.api.client.WorldHand;
import com.pockyl.diegesis.api.client.WorldHands;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * What the tracked hands are shown to hold: the looks mods registered ({@link HandLook}), drawn at the drawn hands, and what is
 * left for the game and the VR mod to draw there.
 */
public final class HandLooks {
    private static final List<Named> LOOKS = new CopyOnWriteArrayList<>();
    /** The looks that threw: logged once, and the game draws their stacks again. */
    private static final Set<ResourceLocation> FAILED = new HashSet<>();

    private record Named(ResourceLocation id, HandLook look) {
    }

    private HandLooks() {
    }

    public static synchronized void register(ResourceLocation id, HandLook look) {
        if (LOOKS.stream().anyMatch(named -> named.id().equals(id))) {
            throw new IllegalStateException("Hand look " + id + " is registered twice");
        }
        LOOKS.add(new Named(id, look));
    }

    /** What the game (or the VR mod, through the game's own method) draws in the hand instead of {@code stack}. */
    public static ItemStack shown(InteractionHand hand, ItemStack stack) {
        return stack.isEmpty() || !Hands.isActive() || !isAway(hand) && lookOf(hand, stack) == null ? stack : ItemStack.EMPTY;
    }

    /**
     * Whether the hand has laid its hotbar stack aside: tracked hands at a station take things in the fist, and the selected stack
     * (or the off hand's, which is never moved aside) stayed in the hand meanwhile. Not a hand that is a mod's own use of it in the
     * world: what it holds is that use's (a device in the hand).
     */
    private static boolean isAway(InteractionHand hand) {
        return HandsSession.station() != null && !Hands.uses().isHidden(hand);
    }

    private static Named lookOf(InteractionHand hand, ItemStack stack) {
        for (Named named : LOOKS) {
            if (!FAILED.contains(named.id()) && (stack.isEmpty() ? named.look().drawsEmpty(hand) : named.look().draws(hand, stack))) {
                return named;
            }
        }
        return null;
    }

    /** Whether there may be anything to draw in this frame. */
    public static boolean isNeeded() {
        return !LOOKS.isEmpty() && Hands.isActive();
    }

    /** Once a frame, before the hands are drawn. */
    public static void frame(float partialTick) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (!isNeeded() || player == null || player.isSpectator()) {
            return;
        }
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            Named named = isAway(hand) ? null : lookOf(hand, stack);
            HandPose pose = named == null ? null : Hands.trackedPose(hand);
            if (pose == null) {
                continue;
            }
            try {
                named.look().frame(Hands.inWorld(new HandPose(hand, pose.position().add(HandSolid.ownOffset(hand)), pose.rotation(),
                        pose.velocity())), stack, partialTick);
            } catch (RuntimeException e) {
                fail(named, e);
            }
        }
    }

    private static void fail(Named named, RuntimeException e) {
        if (FAILED.add(named.id())) {
            DiegesisMod.LOGGER.error("Hand look {} failed and is not used any more", named.id(), e);
        }
    }

    /**
     * Draws what mods draw in the hands, for the eye being drawn.
     *
     * @param poseStack the level's pose, the camera at its origin
     */
    public static void render(PoseStack poseStack, MultiBufferSource buffers, Vec3 camera, float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        ClientLevel level = minecraft.level;
        if (player == null || level == null || player.isSpectator()) {
            return;
        }
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            WorldHand at = isAway(hand) ? null : WorldHands.drawnHand(hand).orElse(null);
            Named named = at == null ? null : lookOf(hand, stack);
            if (named == null) {
                continue;
            }
            PoseStack own = new PoseStack();
            own.last().pose().set(poseStack.last().pose());
            own.last().normal().set(poseStack.last().normal());
            own.translate(at.position().x - camera.x, at.position().y - camera.y, at.position().z - camera.z);
            own.mulPose(new Quaternionf(at.rotation()));
            float scale = WorldHands.scale();
            own.scale(scale, scale, scale);
            try {
                named.look().draw(at, stack, own, buffers, lightAt(level, at.position(), player), partialTick);
            } catch (RuntimeException e) {
                fail(named, e);
            }
        }
    }

    /** The light at the hand; a hand inside a block (a wall) is lit as the player's eyes are, as there is none in there. */
    private static int lightAt(ClientLevel level, Vec3 at, LocalPlayer player) {
        BlockPos pos = BlockPos.containing(at);
        return LevelRenderer.getLightColor(level, level.getBlockState(pos).isSolidRender(level, pos)
                ? BlockPos.containing(player.getEyePosition()) : pos);
    }
}
