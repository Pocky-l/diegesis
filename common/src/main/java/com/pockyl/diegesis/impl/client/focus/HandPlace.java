package com.pockyl.diegesis.impl.client.focus;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.pockyl.diegesis.mixin.client.GameRendererInvoker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

/**
 * Where the first-person hand holds its item in the view (view space, before the model's own display transform), so that a held scene
 * can leave the hand and come back into it without a step: the walk's bob and the hand's lag behind a turning head are in it.
 */
public final class HandPlace {
    /** Where the game holds an item in first person ({@code ItemInHandRenderer.applyItemArmTransform}). */
    private static final float ASIDE = 0.56F;
    private static final float DOWN = -0.52F;
    private static final float AHEAD = -0.72F;
    /** The hand follows the turning head by this share of its lag ({@code ItemInHandRenderer.renderHandsWithItems}). */
    private static final float LAG = 0.1F;
    /** An older picture of the hand (milliseconds) is not the last one the player saw: the hand was hidden since. */
    private static final long FRESH = 250L;

    private static final Drawn RIGHT = new Drawn();
    private static final Drawn LEFT = new Drawn();

    private HandPlace() {
    }

    /** The game draws {@code stack} in the first-person hand now, at {@code place} in the view. */
    public static void drawn(boolean right, ItemStack stack, Matrix4f place) {
        Drawn hand = right ? RIGHT : LEFT;
        hand.place.set(place);
        hand.item = stack.getItem();
        hand.at = Util.getMillis();
    }

    /** Where the hand was last seen holding {@code stack}, swing, other mods' poses and all; where it rests if it was not seen just now. */
    static Matrix4f lastSeen(boolean right, ItemStack stack, LocalPlayer player, float partialTick) {
        Drawn hand = right ? RIGHT : LEFT;
        return hand.item == stack.getItem() && Util.getMillis() - hand.at <= FRESH ? new Matrix4f(hand.place) : resting(right, player, partialTick);
    }

    /** Where the game would draw the hand's item this frame, the hand up and at rest. */
    static Matrix4f resting(boolean right, LocalPlayer player, float partialTick) {
        return bob(partialTick)
                .rotate(Axis.XP.rotationDegrees((player.getViewXRot(partialTick) - Mth.lerp(partialTick, player.xBobO, player.xBob)) * LAG))
                .rotate(Axis.YP.rotationDegrees((player.getViewYRot(partialTick) - Mth.lerp(partialTick, player.yBobO, player.yBob)) * LAG))
                .translate(right ? ASIDE : -ASIDE, DOWN, AHEAD);
    }

    /** The walk's bob, which the game lays over the world and the hand alike. */
    static Matrix4f bob(float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        PoseStack pose = new PoseStack();
        if (minecraft.options.bobView().get() && minecraft.getCameraEntity() instanceof Player) {
            ((GameRendererInvoker) minecraft.gameRenderer).diegesis$bobView(pose, partialTick);
        }
        return new Matrix4f(pose.last().pose());
    }

    private static final class Drawn {
        private final Matrix4f place = new Matrix4f();
        private Item item;
        private long at;
    }
}
