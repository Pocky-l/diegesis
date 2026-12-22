package com.pockyl.diegesis.impl.client.book;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Buffers for the icons on a page, which take the item and leave out what Jacaranda draws round it: its outline comes out many times
 * the size of an icon this small and covers the whole book. Its layers are told by their names.
 */
public final class PlainIcons {
    private static final String JACARANDA = "jacaranda";
    /** Whether a layer is Jacaranda's: its name is put together anew at every asking. */
    private static final Map<RenderType, Boolean> DECORATION = new WeakHashMap<>();
    private static final VertexConsumer NOWHERE = new VertexConsumer() {
        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            return this;
        }

        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            return this;
        }

        @Override
        public void endVertex() {
        }

        @Override
        public void defaultColor(int red, int green, int blue, int alpha) {
        }

        @Override
        public void unsetDefaultColor() {
        }
    };

    private PlainIcons() {
    }

    public static MultiBufferSource of(MultiBufferSource buffers) {
        return type -> DECORATION.computeIfAbsent(type, it -> it.toString().contains(JACARANDA)) ? NOWHERE : buffers.getBuffer(type);
    }
}
