package com.pockyl.diegesis.impl.client.book;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.pockyl.diegesis.api.client.SceneBuffers;
import net.minecraft.client.renderer.rendertype.RenderType;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Buffers for the icons on a page, which take the item and leave out what Jacaranda draws round it: its outline comes out many times
 * the size of an icon this small and covers the whole book. Its layers are told by their names.
 */
public final class PlainIcons {
    private static final String JACARANDA = "jacaranda";
    /** The item itself, drawn by Jacaranda in the place of the game's own layer: it stays. */
    private static final String JACARANDA_ITEM = "jacaranda_item";
    /** Whether a layer is Jacaranda's: its name is put together anew at every asking. */
    private static final Map<RenderType, Boolean> DECORATION = new WeakHashMap<>();
    private static final VertexConsumer NOWHERE = new VertexConsumer() {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer setColor(int argb) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv3(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(float width) {
            return this;
        }
    };

    private PlainIcons() {
    }

    public static SceneBuffers of(SceneBuffers buffers) {
        return type -> DECORATION.computeIfAbsent(type, PlainIcons::decoration) ? NOWHERE : buffers.getBuffer(type);
    }

    private static boolean decoration(RenderType type) {
        String name = type.toString();
        return name.contains(JACARANDA) && !name.contains(JACARANDA_ITEM);
    }
}
