package com.pockyl.diegesis.fabric.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.renderer.v1.Renderer;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MeshView;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableMesh;
import net.fabricmc.fabric.api.client.renderer.v1.render.FabricOrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.world.item.ItemDisplayContext;
import org.jspecify.annotations.Nullable;

import java.util.List;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import com.pockyl.diegesis.api.client.SceneBuffers;
import com.pockyl.diegesis.impl.client.render.BufferSubmits;

/**
 * Items whose model emits its quads into a Fabric renderer mesh (Create Fly's water wheel, shaft and cogwheel) reach a submit
 * collector through Fabric's own {@code submitItem} with the mesh; its default passes on only the plain quads, which such a model
 * leaves empty, so those items were not drawn in a scene at all. Drawn here as Indigo's item feature draws them.
 */
@Mixin(value = BufferSubmits.class, remap = false)
public abstract class BufferSubmitsMeshMixin implements FabricOrderedSubmitNodeCollector {
    /** Light of an emissive quad, as the game's full brightness. */
    @Unique
    private static final int diegesis$FULL_BRIGHT = 0xF000F0;
    /** The mesh copied to be lit and tinted per draw; the render thread only. */
    @Unique
    private static @Nullable MutableMesh diegesis$scratch;

    @Shadow
    @Final
    private SceneBuffers buffers;

    @Shadow
    @Final
    private java.util.function.@Nullable Consumer<org.joml.Matrix4fc> itemPoses;

    @Override
    public void submitItem(PoseStack poseStack, ItemDisplayContext displayContext, int lightCoords, int overlayCoords, int outlineColor,
            int[] tintLayers, List<BakedQuad> quads, MeshView mesh, ItemStackRenderState.FoilType foilType) {
        // The plain quads (and, when only poses are wanted, the item's pose) as before.
        ((SubmitNodeCollector) (Object) this).submitItem(poseStack, displayContext, lightCoords, overlayCoords, outlineColor, tintLayers,
                quads, foilType);
        if (itemPoses != null || mesh.size() == 0) {
            return;
        }
        MutableMesh scratch = diegesis$scratch;
        if (scratch == null) {
            scratch = Renderer.get().mutableMesh();
            diegesis$scratch = scratch;
        }
        scratch.clear();
        mesh.outputTo(scratch.emitter());
        PoseStack.Pose pose = poseStack.last();
        scratch.forEachMutable(quad -> {
            if (quad.emissive()) {
                quad.lightmap(diegesis$FULL_BRIGHT, diegesis$FULL_BRIGHT, diegesis$FULL_BRIGHT, diegesis$FULL_BRIGHT);
            } else {
                quad.minLightmap(lightCoords);
            }
            int tint = quad.tintIndex();
            if (tint >= 0 && tint < tintLayers.length) {
                quad.multiplyColor(tintLayers[tint]);
            }
            ItemStackRenderState.FoilType foil = quad.foilType() != null ? quad.foilType() : foilType;
            // As the plain quads are drawn on this line: the glint a layer of its own over the quad.
            if (foil != ItemStackRenderState.FoilType.NONE) {
                quad.buffer(overlayCoords, pose, buffers.getBuffer(ItemFeatureRenderer.getFoilRenderType(quad.itemRenderType(), true)));
            }
            quad.buffer(overlayCoords, pose, buffers.getBuffer(quad.itemRenderType()));
        });
        scratch.clear();
    }
}
