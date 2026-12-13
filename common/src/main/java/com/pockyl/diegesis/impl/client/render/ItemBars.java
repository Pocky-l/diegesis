package com.pockyl.diegesis.impl.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Vanilla's durability bar on an item in a scene, read as a GUI slot reads it ({@link ItemStack#isBarVisible()},
 * {@link ItemStack#getBarWidth()}, {@link ItemStack#getBarColor()}: an item's own bar, such as energy, shows too): a black track 13
 * by 2 of the item's pixels over its lowest rows, the top row filled to the item's width in its colour. Turned to the camera
 * however the item lies, stands or turns, and brought towards the camera past the item's own reach, so the item never covers or
 * cuts it and it fights with no face; it keeps the size it would have at the item. Drawn in the text type, as the counts and the
 * name tags: plain under shaders.
 */
final class ItemBars {
    /** The track's width and height in the item's pixels, and how far below the item's middle it starts (a slot's rows 13 and 14). */
    private static final float WIDTH = 13.0F;
    private static final float HEIGHT = 2.0F;
    private static final float BELOW = 5.0F;
    private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath("diegesis", "block/white");

    private ItemBars() {
    }

    /**
     * Draws the stack's bar, if a GUI slot would show one.
     *
     * @param poseStack at the item's middle; its turn does not matter
     * @param pixel     one of the item's pixels in the pose's units
     * @param reach     how far (pose units) the item reaches from its middle: the bar stands that much nearer the camera
     */
    static void paint(ItemStack stack, PoseStack poseStack, float pixel, float reach, MultiBufferSource buffers) {
        if (stack.isEmpty() || !stack.isBarVisible()) {
            return;
        }
        // The level's pose is in the world's axes, around the camera: keep where the item's middle is, drop every turn of the scene
        // and turn the bar as the camera looks (as a name tag).
        Matrix4f pose = poseStack.last().pose();
        Vector3f at = pose.getTranslation(new Vector3f());
        float unit = new Vector3f(pose.m00(), pose.m01(), pose.m02()).length();
        float distance = at.length();
        float nearer = 1.0F;
        if (distance > 1.0E-4F) {
            // Along the line of sight: on the screen the bar stays where it would be at the item, only its depth changes.
            nearer = Math.max(distance * 0.1F, distance - reach * unit) / distance;
            at.mul(nearer);
        }
        float size = pixel * unit * nearer;
        Matrix4f matrix = new Matrix4f().translation(at).rotate(Minecraft.getInstance().gameRenderer.getMainCamera().rotation())
                .scale(size, -size, size);
        TextureAtlasSprite white = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(WHITE);
        VertexConsumer consumer = buffers.getBuffer(RenderType.text(TextureAtlas.LOCATION_BLOCKS));
        float left = -WIDTH / 2.0F;
        float filled = left + stack.getBarWidth();
        // Three faces side by side, none over another: nothing to fight.
        rect(consumer, matrix, white, left, BELOW, filled, BELOW + 1.0F, 0xFF000000 | stack.getBarColor());
        rect(consumer, matrix, white, filled, BELOW, left + WIDTH, BELOW + 1.0F, 0xFF000000);
        rect(consumer, matrix, white, left, BELOW + 1.0F, left + WIDTH, BELOW + HEIGHT, 0xFF000000);
    }

    /** A flat colour from (x0, y0) to (x1, y1), y down the screen, wound as the font's glyphs. */
    private static void rect(VertexConsumer consumer, Matrix4f matrix, TextureAtlasSprite white, float x0, float y0, float x1, float y1,
            int argb) {
        if (x1 <= x0) {
            return;
        }
        int a = argb >>> 24;
        int r = argb >> 16 & 0xFF;
        int g = argb >> 8 & 0xFF;
        int b = argb & 0xFF;
        int light = LightTexture.FULL_BRIGHT;
        consumer.addVertex(matrix, x0, y0, 0.0F).setColor(r, g, b, a).setUv(white.getU0(), white.getV0()).setLight(light);
        consumer.addVertex(matrix, x0, y1, 0.0F).setColor(r, g, b, a).setUv(white.getU0(), white.getV1()).setLight(light);
        consumer.addVertex(matrix, x1, y1, 0.0F).setColor(r, g, b, a).setUv(white.getU1(), white.getV1()).setLight(light);
        consumer.addVertex(matrix, x1, y0, 0.0F).setColor(r, g, b, a).setUv(white.getU1(), white.getV0()).setLight(light);
    }
}
