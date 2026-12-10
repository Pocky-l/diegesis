package com.pockyl.diegesis.fabric.mixin;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.renderer.v1.mesh.MeshView;
import net.fabricmc.fabric.api.renderer.v1.render.ItemRenderTypeGetter;
import net.fabricmc.fabric.impl.client.indigo.renderer.accessor.AccessRenderCommandQueue;
import net.fabricmc.fabric.impl.client.indigo.renderer.render.ItemRenderContext;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.item.ItemDisplayContext;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import com.pockyl.diegesis.impl.client.render.BufferSubmits;

/**
 * Items whose model emits its quads into a Fabric renderer mesh (Create Fly's water wheel, shaft and cogwheel): Indigo hands
 * such an item only to a collector that takes its mesh ({@link AccessRenderCommandQueue}, Indigo's own, no public API on this
 * line) and gives any other just the plain quads, which such a model leaves empty, so those items were not drawn in a scene at
 * all. Drawn here as Indigo's item feature draws them. Applied only with Indigo in the game; under another renderer (Sodium's)
 * Indigo never calls it.
 */
@Mixin(value = BufferSubmits.class, remap = false)
public abstract class BufferSubmitsMeshMixin implements AccessRenderCommandQueue {
    /** Indigo's item drawer; the render thread only. */
    @Unique
    private static @Nullable ItemRenderContext diegesis$items;

    @Shadow
    @Final
    private MultiBufferSource source;

    @Shadow
    @Final
    private java.util.function.@Nullable Consumer<org.joml.Matrix4fc> itemPoses;

    @Override
    public void fabric_submitItem(PoseStack poseStack, ItemDisplayContext displayContext, int lightCoords, int overlayCoords,
            int outlineColor, int[] tintLayers, List<BakedQuad> quads, RenderType renderType, ItemStackRenderState.FoilType foilType,
            MeshView mesh, ItemRenderTypeGetter renderTypeGetter) {
        if (itemPoses != null) {
            itemPoses.accept(poseStack.last().pose());
            return;
        }
        ItemRenderContext items = diegesis$items;
        if (items == null) {
            items = new ItemRenderContext();
            diegesis$items = items;
        }
        // The plain quads and the mesh together, glint and all.
        items.renderItem(displayContext, poseStack, source, lightCoords, overlayCoords, tintLayers, quads, mesh, renderType,
                renderTypeGetter, foilType, false);
    }
}
