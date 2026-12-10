package com.pockyl.diegesis.impl.client.render;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import com.pockyl.diegesis.platform.ClientPlatform;

/**
 * Items drawn as things at a station (laid in a slot, carried, hung): in the item frame's transform, but the model the item has
 * in the hand. A 3D item pack keeps a flat picture for frames and the ground; at a station it showed that picture and the
 * thing turned flat as it was put down (a bucket).
 */
public final class WorldItems {
    private WorldItems() {
    }

    public static void render(ItemStack stack, int light, PoseStack poseStack, MultiBufferSource buffers, Level level, int seed) {
        render(stack, ItemDisplayContext.FIXED, light, poseStack, buffers, level, seed);
    }

    /** In {@code context}'s transform; the GUI's keeps the icon. */
    public static void render(ItemStack stack, ItemDisplayContext context, int light, PoseStack poseStack, MultiBufferSource buffers,
            Level level, int seed) {
        if (stack.isEmpty()) {
            return;
        }
        ItemRenderer renderer = Minecraft.getInstance().getItemRenderer();
        BakedModel model = renderer.getModel(stack, level, null, seed);
        if (context != ItemDisplayContext.GUI) {
            model = ClientPlatform.INSTANCE.worldModel(model);
        }
        renderer.render(stack, context, false, poseStack, buffers, light, OverlayTexture.NO_OVERLAY, model);
    }
}
