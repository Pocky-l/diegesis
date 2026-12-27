package com.pockyl.diegesis.impl.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.LightCoordsUtil;
import org.joml.Matrix4f;

import com.pockyl.diegesis.mixin.client.RenderSetupAccessor;
import com.pockyl.diegesis.mixin.client.RenderTypeAccessor;

/**
 * The game's improved transparency (a video setting) draws every blended submit in passes of its own, and stops the game at a
 * render type that has no pipelines for them: see-through text, a banner's pattern, a tracked hand's ghost.
 */
final class ImprovedTransparency {
    private ImprovedTransparency() {
    }

    /** Whether what is blended in {@code collector} is drawn by the improved transparency. */
    static boolean draws(OrderedSubmitNodeCollector collector) {
        return collector instanceof SubmitNodeCollection submits && submits.translucentCustomGeometry == submits.oitTranslucent;
    }

    /**
     * Submits geometry of any type. One the improved transparency cannot draw goes to the solid pass, blended over what is solid,
     * as the game itself submits a banner's patterns.
     */
    static void submitGeometry(OrderedSubmitNodeCollector collector, RenderType type, SubmitNodeCollector.CustomGeometryRenderer geometry) {
        PoseStack pose = new PoseStack();
        if (draws(collector) && isUnsupported(type)) {
            ((SubmitNodeCollection) collector).solid.submit(new CustomFeatureRenderer.Submit(pose.last().copy(), type, geometry));
        } else {
            collector.submitCustomGeometry(pose, type, geometry);
        }
    }

    /**
     * Text over everything, by the game's own see-through pass, which comes after the improved transparency. That pass draws the
     * farthest pose first, and texts of one pose as they came.
     */
    static void submitTextOnTop(OrderedSubmitNodeCollector collector, String text, float x, float y, int color, Matrix4f matrix) {
        PoseStack pose = new PoseStack();
        pose.last().pose().set(matrix);
        collector.submitText(pose, x, y, Component.literal(text).getVisualOrderText(), false, Font.DisplayMode.SEE_THROUGH,
                LightCoordsUtil.FULL_BRIGHT, color, 0, 0);
    }

    /** Whether {@code type} is blended and has no pipelines for the improved transparency. */
    static boolean isUnsupported(RenderType type) {
        if (!type.hasBlending() || type.isOutline()) {
            return false;
        }
        RenderSetupAccessor setup = (RenderSetupAccessor) (Object) ((RenderTypeAccessor) type).diegesis$state();
        return setup.diegesis$pipelineProvider().apply(OitStage.values()[0]) == null;
    }
}
