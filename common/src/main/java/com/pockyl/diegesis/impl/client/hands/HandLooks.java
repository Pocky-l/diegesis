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
import com.pockyl.diegesis.impl.client.vr.VrSupport;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The stacks in tracked hands that mods draw by themselves ({@link HandLook}). Who draws what is settled once a frame, so that
 * both eyes and the hiding of the game's own item ({@code HeldStackMixin}) agree.
 */
public final class HandLooks {
    private static final int HANDS = InteractionHand.values().length;
    private static final List<Named> LOOKS = new CopyOnWriteArrayList<>();
    /** What draws each hand's stack this frame, null for none, and that stack. */
    private static final Named[] DRAWING = new Named[HANDS];
    private static final ItemStack[] STACKS = new ItemStack[HANDS];
    /** The looks that threw: logged once, and the game draws their stacks again from the next frame on. */
    private static final Set<ResourceLocation> FAILED = ConcurrentHashMap.newKeySet();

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

    /** Once a frame, before any eye is drawn. */
    static void frame(float partialTick) {
        if (LOOKS.isEmpty()) {
            return;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        for (InteractionHand hand : InteractionHand.values()) {
            HandPose pose = player == null || player.isSpectator() || !isShown(hand) ? null : Hands.trackedPose(hand);
            ItemStack stack = pose == null ? ItemStack.EMPTY : player.getItemInHand(hand);
            Named look = pose == null ? null : look(hand, stack);
            DRAWING[hand.ordinal()] = look;
            STACKS[hand.ordinal()] = stack;
            if (look != null) {
                WorldHand at = Hands.inWorld(new HandPose(hand, Hands.ownPlace(pose), pose.rotation(), pose.velocity()));
                try {
                    look.look().frame(at, stack, partialTick);
                } catch (RuntimeException e) {
                    fail(look, e);
                }
            }
        }
    }

    /**
     * At a station a hand holds nothing of the hotbar (the fist takes other things there), unless it is a mod's own use of it. The
     * item whose own station is open is drawn by that station's scene.
     */
    private static boolean isShown(InteractionHand hand) {
        return !HandsSession.isHolder(hand) && (HandsSession.station() == null || Hands.uses().isHidden(hand));
    }

    private static Named look(InteractionHand hand, ItemStack stack) {
        for (Named named : LOOKS) {
            try {
                if (!FAILED.contains(named.id()) && (stack.isEmpty() ? named.look().drawsEmpty(hand) : named.look().draws(hand, stack))) {
                    return named;
                }
            } catch (RuntimeException e) {
                fail(named, e);
            }
        }
        return null;
    }

    /** Whether a mod draws what this hand holds, so that the game and the VR mod draw it bare. */
    public static boolean draws(InteractionHand hand) {
        return DRAWING[hand.ordinal()] != null && Hands.isActive();
    }

    /** Whether there is anything to draw this frame. */
    public static boolean isAny() {
        return draws(InteractionHand.MAIN_HAND) || draws(InteractionHand.OFF_HAND);
    }

    /** Draws the stacks for one eye; the pose stack is the level's (camera at the origin). */
    public static void render(PoseStack poseStack, MultiBufferSource buffers, Vec3 camera, float partialTick) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        for (InteractionHand hand : InteractionHand.values()) {
            WorldHand at = draws(hand) ? Hands.drawn(hand) : null;
            if (at == null) {
                continue;
            }
            Vec3 palm = at.position();
            // A stack of its own: a look that fails halfway leaves the level's as it was.
            PoseStack own = new PoseStack();
            own.last().pose().set(poseStack.last().pose());
            own.last().normal().set(poseStack.last().normal());
            own.translate(palm.x - camera.x, palm.y - camera.y, palm.z - camera.z);
            own.mulPose(new Quaternionf(at.rotation()));
            float scale = VrSupport.worldScale();
            own.scale(scale, scale, scale);
            try {
                DRAWING[hand.ordinal()].look().draw(at, STACKS[hand.ordinal()], own, buffers, light(level, palm), partialTick);
            } catch (RuntimeException e) {
                fail(DRAWING[hand.ordinal()], e);
            }
        }
    }

    /** The light at the palm; a hand inside a wall is lit as the player's eyes are, as there is none in there. */
    private static int light(ClientLevel level, Vec3 palm) {
        BlockPos pos = BlockPos.containing(palm);
        LocalPlayer player = Minecraft.getInstance().player;
        return LevelRenderer.getLightColor(level, player != null && level.getBlockState(pos).isSolidRender(level, pos)
                ? BlockPos.containing(player.getEyePosition()) : pos);
    }

    private static void fail(Named look, RuntimeException e) {
        if (FAILED.add(look.id())) {
            DiegesisMod.LOGGER.error("Hand look {} failed and is not used any more", look.id(), e);
        }
    }
}
