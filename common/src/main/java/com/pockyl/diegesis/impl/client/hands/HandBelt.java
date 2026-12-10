package com.pockyl.diegesis.impl.client.hands;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import com.pockyl.diegesis.api.client.HandFeel;
import com.pockyl.diegesis.api.client.SceneBuffers;

/**
 * A tool belt for tracked hands: a thing in the fist let go at the hip hangs there, drawn at the belt, and a hand shut there
 * takes it back; a hand coming near a hung thing feels it, so it is found without looking. Three places: the right hip, the
 * left hip and a pouch at the front right. What hangs there never leaves its inventory slot: the belt only shows where it
 * is, and lets it go once that slot holds something else.
 */
final class HandBelt {
    /** The belt's height over the feet, blocks. */
    private static final double HIP = 0.82;
    /** The places: blocks to the player's right and forward of the middle of the body. */
    private static final double[][] PLACES = {{0.3, 0.0}, {-0.3, 0.0}, {0.17, 0.2}};
    /** A thing let go this near a free place hangs there; a hand shut this near a hung thing takes it. Blocks. */
    private static final double PUT_WITHIN = 0.2;
    private static final double TAKE_WITHIN = 0.16;
    /** How big a hung thing is drawn, blocks. */
    private static final float SIZE = 0.32F;

    /** A hung thing: the inventory slot it is in, and what it is (how many of that stack hang). */
    record Hung(int slot, ItemStack stack) {
    }

    private static final Hung[] HUNG = new Hung[PLACES.length];
    /** Per hand: the place it was near last tick, -1 for none. */
    private static final int[] NEAR = {-1, -1};

    private HandBelt() {
    }

    /** Where place {@code i} is in the world now. */
    private static Vec3 place(LocalPlayer player, int i, float partialTick) {
        float yaw = Mth.lerp(partialTick, player.yBodyRotO, player.yBodyRot) * Mth.DEG_TO_RAD;
        Vec3 feet = player.getPosition(partialTick);
        double forwardX = -Mth.sin(yaw);
        double forwardZ = Mth.cos(yaw);
        double rightX = -Mth.cos(yaw);
        double rightZ = -Mth.sin(yaw);
        double right = PLACES[i][0];
        double forward = PLACES[i][1];
        return new Vec3(feet.x + rightX * right + forwardX * forward, feet.y + HIP, feet.z + rightZ * right + forwardZ * forward);
    }

    /** Every tick: what is no longer in its slot leaves the belt; a hand that comes near a hung thing feels it. */
    static void tick(LocalPlayer player) {
        for (int i = 0; i < HUNG.length; i++) {
            Hung hung = HUNG[i];
            if (hung != null && !ItemStack.isSameItemSameComponents(player.getInventory().getItem(hung.slot()), hung.stack())) {
                HUNG[i] = null;
            }
        }
        for (InteractionHand hand : InteractionHand.values()) {
            HandPose pose = Hands.pose(hand);
            int near = pose == null || HandProps.holds(hand) ? -1 : nearest(player, pose.position(), TAKE_WITHIN, true);
            if (near >= 0 && near != NEAR[hand.ordinal()]) {
                Hands.feel(hand, HandFeel.TICK, 0.8F);
            }
            NEAR[hand.ordinal()] = near;
        }
    }

    /** The nearest place within {@code within} of the point, hung ({@code hung}) or free; -1 for none. */
    private static int nearest(LocalPlayer player, Vec3 at, double within, boolean hung) {
        int best = -1;
        double bestDistance = within * within;
        for (int i = 0; i < PLACES.length; i++) {
            if (HUNG[i] != null != hung) {
                continue;
            }
            double distance = place(player, i, 1.0F).distanceToSqr(at);
            if (distance <= bestDistance) {
                bestDistance = distance;
                best = i;
            }
        }
        return best;
    }

    /** Let go at {@code at}: hangs at the nearest free place within reach. True when it hangs there. */
    static boolean put(LocalPlayer player, int slot, ItemStack stack, Vec3 at) {
        int free = nearest(player, at, PUT_WITHIN, false);
        if (free < 0 || stack.isEmpty()) {
            return false;
        }
        for (int i = 0; i < HUNG.length; i++) {
            if (HUNG[i] != null && HUNG[i].slot() == slot) {
                // One slot hangs once: moved to the new place.
                HUNG[i] = null;
            }
        }
        HUNG[free] = new Hung(slot, stack.copy());
        return true;
    }

    /** A hand shut at {@code at}: the hung thing there, taken off the belt; null when none is in reach. */
    static Hung take(LocalPlayer player, Vec3 at) {
        int near = nearest(player, at, TAKE_WITHIN, true);
        if (near < 0) {
            return null;
        }
        Hung hung = HUNG[near];
        HUNG[near] = null;
        return hung;
    }

    /** For the test driver: what hangs where. */
    static String describe() {
        StringBuilder text = new StringBuilder("belt");
        for (int i = 0; i < HUNG.length; i++) {
            text.append(' ').append(i).append('=').append(HUNG[i] == null ? "-" : HUNG[i].stack().getItem() + "@" + HUNG[i].slot());
        }
        return text.toString();
    }

    /** Draws the hung things at the belt, handle up; the pose stack is the level's (camera at the origin). */
    static void render(PoseStack poseStack, SceneBuffers buffers, Vec3 camera, float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null) {
            return;
        }
        float yaw = Mth.lerp(partialTick, player.yBodyRotO, player.yBodyRot);
        for (int i = 0; i < HUNG.length; i++) {
            Hung hung = HUNG[i];
            if (hung == null) {
                continue;
            }
            Vec3 at = place(player, i, partialTick);
            poseStack.pushPose();
            poseStack.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
            // Along the body, the tool's head down: as a hammer or a knife hangs in a loop of the belt.
            poseStack.mulPose(Axis.YP.rotationDegrees(-yaw + (PLACES[i][0] > 0.0 ? 90.0F : -90.0F)));
            poseStack.mulPose(Axis.ZP.rotationDegrees(135.0F));
            poseStack.scale(SIZE, SIZE, SIZE);
            com.pockyl.diegesis.impl.client.render.SceneDraw.item(hung.stack(), ItemDisplayContext.FIXED,
                    LevelRenderer.getLightCoords(minecraft.level, BlockPos.containing(at)), OverlayTexture.NO_OVERLAY, poseStack, buffers,
                    minecraft.level, 0);
            poseStack.popPose();
        }
    }
}
