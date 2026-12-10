package com.pockyl.diegesis.impl.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.gizmos.DrawableGizmoPrimitives;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.client.renderer.texture.UvMapping;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.jspecify.annotations.Nullable;

import com.pockyl.diegesis.api.client.SceneBuffers;

import java.util.List;

/**
 * A submit collector that draws at once into a scene's buffers: what the game's feature renderers would do with an item, a model,
 * a block model, text or custom geometry, the same quads into {@link SceneBuffers#getBuffer}. Outlines are the library's own
 * (see {@code SceneRenderer}); shadows, name tags, flames, leashes, particles and gizmos have no place in a scene and are left out.
 */
public final class BufferSubmits implements SubmitNodeCollector {
    private static final Direction[] DIRECTIONS = Direction.values();
    private final SceneBuffers buffers;
    private final QuadInstance quad = new QuadInstance();
    /** Set: items are not drawn, their poses go here instead. */
    private final java.util.function.@Nullable Consumer<org.joml.Matrix4fc> itemPoses;

    public BufferSubmits(SceneBuffers buffers) {
        this(buffers, null);
    }

    private BufferSubmits(SceneBuffers buffers, java.util.function.@Nullable Consumer<org.joml.Matrix4fc> itemPoses) {
        this.buffers = buffers;
        this.itemPoses = itemPoses;
    }

    /**
     * Where an item state puts its model: the pose of each item submitted to {@code poses} (display transform and the model's own
     * transformation included), nothing drawn. Special items (a shield, a trident) give none.
     */
    public static void itemPoses(ItemStackRenderState state, java.util.function.Consumer<org.joml.Matrix4fc> poses) {
        state.submit(new PoseStack(), new BufferSubmits(new RecordedBuffers(), poses), 0, 0, 0);
    }

    @Override
    public OrderedSubmitNodeCollector order(int order) {
        return this;
    }

    @Override
    public void submitShadow(PoseStack poseStack, float radius, List<EntityRenderState.ShadowPiece> pieces) {
    }

    @Override
    public void submitNameTag(PoseStack poseStack, @Nullable Vec3 nameTagAttachment, int offset, Component name, boolean seeThrough,
            int lightCoords, CameraRenderState camera) {
    }

    @Override
    public void submitText(PoseStack poseStack, float x, float y, FormattedCharSequence string, boolean dropShadow,
            Font.DisplayMode displayMode, int lightCoords, int color, int backgroundColor, int outlineColor) {
        Font font = Minecraft.getInstance().font;
        Matrix4f pose = new Matrix4f(poseStack.last().pose());
        if (outlineColor == 0) {
            font.prepareText(string, x, y, color, dropShadow, false, backgroundColor).visit(glyphs(pose, displayMode, lightCoords));
        } else {
            // As the game draws outlined text (a glowing sign): the outline first, then the text over it, offset.
            font.prepare8xTextOutline(string, x, y, outlineColor).visit(glyphs(pose, Font.DisplayMode.NORMAL, lightCoords));
            font.prepareText(string, x, y, color, false, false, 0).visit(glyphs(pose, Font.DisplayMode.POLYGON_OFFSET, lightCoords));
        }
    }

    @Override
    public void submitTextBackground(PoseStack poseStack, float x0, float y0, float x1, float y1, int color, Font.DisplayMode displayMode,
            int lightCoords) {
        glyphs(new Matrix4f(poseStack.last().pose()), displayMode, lightCoords)
                .acceptRenderable(Minecraft.getInstance().font.prepareBackground(x0, y0, x1, y1, color));
    }

    private Font.GlyphVisitor glyphs(Matrix4fc pose, Font.DisplayMode displayMode, int lightCoords) {
        return new Font.GlyphVisitor() {
            @Override
            public void acceptRenderable(TextRenderable renderable) {
                renderable.render(pose, buffers.getBuffer(renderable.renderType(displayMode)), lightCoords, false);
            }
        };
    }

    @Override
    public void submitFlame(PoseStack poseStack, EntityRenderState renderState, Quaternionf rotation) {
    }

    @Override
    public void submitLeash(PoseStack poseStack, EntityRenderState.LeashState leashState) {
    }

    @Override
    public <S> void submitModel(Model<? super S> model, S state, PoseStack poseStack, RenderType renderType, int lightCoords,
            int overlayCoords, int tintedColor, @Nullable UvMapping uvMapping, int outlineColor) {
        VertexConsumer buffer = buffers.getBuffer(renderType);
        if (uvMapping != null) {
            buffer = uvMapping.wrap(buffer);
        }
        model.setupAnim(state);
        model.renderToBuffer(poseStack, buffer, lightCoords, overlayCoords, tintedColor);
    }

    @Override
    public <S> void submitCrumblingOverlay(Model<? super S> model, S state, PoseStack poseStack, RenderType renderType, int lightCoords,
            int overlayCoords, int tintedColor, ModelFeatureRenderer.CrumblingOverlay crumblingOverlay) {
    }

    @Override
    public void submitMovingBlock(PoseStack poseStack, MovingBlockRenderState movingBlockRenderState, int outlineColor) {
    }

    @Override
    public void submitBlockModel(PoseStack poseStack, RenderType renderType, List<BlockStateModelPart> parts, int[] tintLayers,
            int lightCoords, int overlayCoords, int outlineColor) {
        putBlockModel(poseStack.last(), buffers.getBuffer(renderType), parts, tintLayers, -1, lightCoords, overlayCoords);
    }

    /** A block model's quads, every side and the rest, as the game's block model feature draws them. */
    public static void putBlockModel(PoseStack.Pose pose, VertexConsumer buffer, List<BlockStateModelPart> parts, int[] tintLayers,
            int tint, int lightCoords, int overlayCoords) {
        QuadInstance instance = new QuadInstance();
        instance.setLightCoords(lightCoords);
        instance.setOverlayCoords(overlayCoords);
        for (BlockStateModelPart part : parts) {
            for (Direction direction : DIRECTIONS) {
                for (BakedQuad quad : part.getQuads(direction)) {
                    putBlockQuad(pose, quad, instance, tint, tintLayers, buffer);
                }
            }
            for (BakedQuad quad : part.getQuads(null)) {
                putBlockQuad(pose, quad, instance, tint, tintLayers, buffer);
            }
        }
    }

    private static void putBlockQuad(PoseStack.Pose pose, BakedQuad quad, QuadInstance instance, int tint, int[] tintLayers,
            VertexConsumer buffer) {
        int tintIndex = quad.materialInfo().tintIndex();
        boolean layered = tintIndex != -1 && tintIndex < tintLayers.length;
        instance.setColor(layered ? ARGB.multiply(tint, tintLayers[tintIndex]) : tint);
        buffer.putBakedQuad(pose, quad, instance);
    }

    @Override
    public void submitBreakingBlockModel(PoseStack poseStack, List<BlockStateModelPart> parts, int progress, boolean isBlockTranslucent) {
    }

    @Override
    public void submitShapeOutline(PoseStack poseStack, VoxelShape shape, RenderType renderType, int color, float width,
            boolean afterTerrain) {
    }

    @Override
    public void submitItem(PoseStack poseStack, ItemDisplayContext displayContext, int lightCoords, int overlayCoords, int outlineColor,
            int[] tintLayers, ItemQuads quads, ItemStackRenderState.FoilType foilType) {
        if (itemPoses != null) {
            itemPoses.accept(poseStack.last().pose());
            return;
        }
        // As the game's item feature draws one, glint and all.
        PoseStack.Pose pose = poseStack.last();
        // The special glint (a compass, a clock) has a vertex element of its own, the glint's place on its decal: written without
        // it, the game's buffer stopped the frame with "Missing elements in vertex" (a lodestone compass at the anvil).
        PoseStack.Pose decalPose = foilType == ItemStackRenderState.FoilType.SPECIAL ? foilDecalPose(displayContext, pose) : null;
        quad.setLightCoords(lightCoords);
        quad.setOverlayCoords(overlayCoords);
        for (BakedQuad baked : quads.all()) {
            BakedQuad.MaterialInfo material = baked.materialInfo();
            RenderType renderType = switch (foilType) {
                case NONE -> material.itemRenderType();
                case STANDARD -> material.itemGlintRenderType();
                case SPECIAL -> material.itemGlintSpecialRenderType();
            };
            int tintIndex = material.tintIndex();
            quad.setColor(material.isTinted() && tintIndex < tintLayers.length ? tintLayers[tintIndex] : -1);
            if (decalPose != null) {
                buffers.getBuffer(renderType).putBakedQuadWithGlint(pose, baked, quad, decalPose);
            } else {
                buffers.getBuffer(renderType).putBakedQuad(pose, baked, quad);
            }
        }
    }

    /** The special glint's decal pose, as the game's item feature computes it: finer in the GUI and in first person. */
    private static PoseStack.Pose foilDecalPose(ItemDisplayContext context, PoseStack.Pose pose) {
        PoseStack.Pose decal = pose.copy();
        if (context == ItemDisplayContext.GUI) {
            com.mojang.math.MatrixUtil.mulComponentWise(decal.pose(), 0.5F);
        } else if (context.firstPerson()) {
            com.mojang.math.MatrixUtil.mulComponentWise(decal.pose(), 0.75F);
        }
        return decal;
    }

    @Override
    public void submitCustomGeometry(PoseStack poseStack, RenderType renderType, CustomGeometryRenderer customGeometryRenderer) {
        customGeometryRenderer.render(poseStack.last(), buffers.getBuffer(renderType));
    }

    @Override
    public void submitQuadParticleGroup(QuadParticleRenderState particles) {
    }

    @Override
    public void submitGizmoPrimitives(DrawableGizmoPrimitives.Group group, CameraRenderState camera, boolean onTop) {
    }
}
