package com.pockyl.diegesis.impl.client.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.EntityRenderPipelineVariant;
import net.minecraft.client.renderer.pipeline.variant.EntityRenderPipelineVariant.Lighting;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

import com.pockyl.diegesis.mixin.client.RenderTypeAccessor;

import java.util.function.Function;

/**
 * The library's own render types, and the game's it draws scenes with. Since Minecraft 26.x a render type is a pipeline (shaders,
 * blending, depth) and a setup (textures, lightmap, layering). Since 26.4 the game builds its entity pipelines from a variant
 * record, one pipeline for each stage of improved transparency: the library's pipelines are variants of its own, the game's
 * entity variants with a change or two, built by the same factory. A see-through variant that supports improved transparency is
 * drawn by it without sorting; one that does not cannot be drawn while that option is on.
 */
public final class DiegesisRenderTypes {
    /** The entity pipelines' depth test (Minecraft 26.x keeps depth reversed: nearer is greater). */
    private static final CompareOp DEPTH_TEST = CompareOp.GREATER_THAN_OR_EQUAL;

    /**
     * Light falling on a surface: the colour drawn multiplies what is already there and adds it back
     * ({@code dst * (1 + src)}), so wood gets brighter and warmer with its grain intact instead of hazed over. Drawn on both sides,
     * tested against the depth but writing none.
     */
    private static final EntityRenderPipelineVariant LIGHT_POOL = new EntityRenderPipelineVariant("diegesis_light_pool",
            new ColorTargetState(new BlendFunction(BlendFactor.DST_COLOR, BlendFactor.ONE)), new DepthStencilState(DEPTH_TEST, false),
            Lighting.PER_FACE, true, true, true, false, false, true, false, false, false);
    /** The translucent entity pipeline (culled), writing no depth. */
    private static final EntityRenderPipelineVariant TRANSLUCENT_CULL_NO_DEPTH = new EntityRenderPipelineVariant(
            "diegesis_translucent_cull_no_depth", new ColorTargetState(BlendFunction.TRANSLUCENT), new DepthStencilState(DEPTH_TEST, false),
            Lighting.DEFAULT, true, true, true, true, false, false, false, false, false);
    /** The translucent entity pipeline (not culled), writing no depth. */
    private static final EntityRenderPipelineVariant TRANSLUCENT_NO_DEPTH = new EntityRenderPipelineVariant(
            "diegesis_translucent_no_depth", new ColorTargetState(BlendFunction.TRANSLUCENT), new DepthStencilState(DEPTH_TEST, false),
            Lighting.DEFAULT, true, true, true, false, false, false, false, false, false);
    /**
     * The translucent entity pipeline (culled) that neither tests nor writes depth: a tracked hand's ghost ({@code HandGhost})
     * shows inside the block its drawn hand rests on. Improved transparency cannot draw it.
     */
    private static final EntityRenderPipelineVariant TRANSLUCENT_CULL_SEE_THROUGH = new EntityRenderPipelineVariant(
            "diegesis_translucent_see_through", new ColorTargetState(BlendFunction.TRANSLUCENT),
            new DepthStencilState(CompareOp.ALWAYS_PASS, false), Lighting.DEFAULT, false, true, true, true, false, false, false, false,
            false);

    private static final Function<Identifier, RenderType> GHOST_HAND_TYPE = Util.memoize(texture -> create("diegesis_ghost_hand",
            RenderSetup.builder(pipelines(TRANSLUCENT_CULL_SEE_THROUGH))
                    .withTexture("Sampler0", texture)
                    .useLightmap()
                    .useOverlay()
                    .sortOnUpload()
                    .createRenderSetup()));
    private static final Function<Identifier, RenderType> LIGHT_POOL_TYPE = Util.memoize(texture -> create("diegesis_light_pool",
            RenderSetup.builder(pipelines(LIGHT_POOL))
                    .withTexture("Sampler0", texture)
                    .useOverlay()
                    .setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING)
                    .createRenderSetup()));
    private static final Function<Identifier, RenderType> GHOST_TYPE = Util.memoize(texture -> create("diegesis_ghost",
            RenderSetup.builder(pipelines(TRANSLUCENT_NO_DEPTH))
                    .withTexture("Sampler0", texture)
                    .useLightmap()
                    .useOverlay()
                    .sortOnUpload()
                    .createRenderSetup()));
    private static final RenderType ITEM = create("diegesis_item", RenderSetup.builder(pipelines(EntityRenderPipelineVariant.TRANSLUCENT_CULL))
            .withTexture("Sampler0", TextureAtlas.LOCATION_BLOCKS)
            .useLightmap()
            .useOverlay()
            .sortOnUpload()
            .setOutline(RenderSetup.OutlineProperty.AFFECTS_OUTLINE)
            .createRenderSetup());
    private static final RenderType CLEAR = create("diegesis_clear", RenderSetup.builder(pipelines(TRANSLUCENT_CULL_NO_DEPTH))
            .withTexture("Sampler0", TextureAtlas.LOCATION_BLOCKS)
            .useLightmap()
            .useOverlay()
            .sortOnUpload()
            .setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING)
            .setOutline(RenderSetup.OutlineProperty.AFFECTS_OUTLINE)
            .createRenderSetup());

    static {
        // A shader pack draws the game's entity pipelines with its own programs; these are those pipelines with a change or two.
        ShaderPipelines.assign(pipeline(LIGHT_POOL, null), "EMISSIVE_ENTITIES");
        ShaderPipelines.assign(pipeline(TRANSLUCENT_CULL_NO_DEPTH, null), "ENTITIES_TRANSLUCENT");
        ShaderPipelines.assign(pipeline(TRANSLUCENT_NO_DEPTH, null), "ENTITIES_TRANSLUCENT");
        ShaderPipelines.assign(pipeline(TRANSLUCENT_CULL_SEE_THROUGH, null), "ENTITIES_TRANSLUCENT");
    }

    private DiegesisRenderTypes() {
    }

    /** The game's entity pipeline of a variant for one stage of improved transparency ({@code null}: drawn without it). */
    private static RenderPipeline pipeline(EntityRenderPipelineVariant variant, @Nullable OitStage stage) {
        return RenderPipelines.entity(new RenderPipelines.EntityParameters(variant, stage));
    }

    /** A variant's pipelines for each stage; none for a stage of a variant improved transparency cannot draw. */
    private static Function<@Nullable OitStage, @Nullable RenderPipeline> pipelines(EntityRenderPipelineVariant variant) {
        return stage -> stage != null && !variant.supportsOit() ? null : pipeline(variant, stage);
    }

    private static RenderType create(String name, RenderSetup setup) {
        return RenderTypeAccessor.diegesis$create(name, setup);
    }

    /** A tracked hand's ghost ({@code HandGhost}): translucent, seen through whatever is in front of it, writing no depth. */
    static RenderType ghostHand(Identifier texture) {
        return GHOST_HAND_TYPE.apply(texture);
    }

    /** A pool of light on a surface; the texture's colour is the light's falloff (black outside). */
    static RenderType lightPool(Identifier texture) {
        return LIGHT_POOL_TYPE.apply(texture);
    }

    /**
     * An entity fading out of the way of the camera: like the translucent entity type, but it writes no depth, so that what is drawn
     * after it behind it (a scene) is not cut away by something nobody should see any more.
     */
    public static RenderType ghostEntity(Identifier texture) {
        return GHOST_TYPE.apply(texture);
    }

    /**
     * Items in a scene: the block atlas' translucent entity type, which writes depth as the game's does. The scene draws that type
     * as {@link #clearBlockSheet()}, where an item's own faces have no depth between them.
     */
    static RenderType itemSheet() {
        return ITEM;
    }

    /**
     * See-through things that stand in each other: glass, the liquid in it, a stream running through. Like the block atlas'
     * translucent entity type, sorted back to front, but it writes no depth: a big pane cannot cut away what is sorted
     * after it, however the two lie. A polygon offset settles it for what lies on something solid, a glass standing on a table
     * or a liquid against the walls of a sink: the depth test would flicker between the two, now the see-through layer wins.
     */
    static RenderType clearBlockSheet() {
        return CLEAR;
    }

    /** Block-atlas geometry drawn like an entity, cut out: what {@code Sheets.cutoutBlockSheet()} was before Minecraft 26.x. */
    public static RenderType cutoutBlockSheet() {
        return RenderTypes.entityCutout(TextureAtlas.LOCATION_BLOCKS);
    }

    /** Block-atlas geometry drawn like an entity, see-through and culled: {@code Sheets.translucentCullBlockSheet()} before 26.x. */
    public static RenderType translucentCullBlockSheet() {
        return RenderTypes.entityTranslucentCull(TextureAtlas.LOCATION_BLOCKS);
    }

    /** Block-atlas geometry drawn like an entity, solid: {@code Sheets.solidBlockSheet()} before Minecraft 26.x. */
    public static RenderType solidBlockSheet() {
        return RenderTypes.entitySolid(TextureAtlas.LOCATION_BLOCKS);
    }
}
