package com.pockyl.diegesis.impl.client.book;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import org.joml.Matrix4fc;

import com.pockyl.diegesis.api.client.SceneBuffers;

/**
 * What the book drew with calls Minecraft 26.x no longer has: text into a scene's buffers, as {@code Font.drawInBatch} drew it into
 * a buffer source (the game only submits text now, so it goes through the buffers' submit collector, which writes it into them
 * at once), and the items of an ingredient, as {@code Ingredient.getItems()} gave them.
 */
public final class SceneText {
    private SceneText() {
    }

    /** {@code Font.drawInBatch(text, x, y, color, shadow, matrix, buffers, mode, background, light)}. */
    public static void drawInBatch(FormattedCharSequence text, float x, float y, int color, boolean shadow, Matrix4fc matrix,
            SceneBuffers buffers, Font.DisplayMode mode, int background, int light) {
        PoseStack at = new PoseStack();
        at.last().pose().set(matrix);
        buffers.submits().submitText(at, x, y, text, shadow, mode, light, color, background, 0);
    }

    public static void drawInBatch(Component text, float x, float y, int color, boolean shadow, Matrix4fc matrix, SceneBuffers buffers,
            Font.DisplayMode mode, int background, int light) {
        drawInBatch(text.getVisualOrderText(), x, y, color, shadow, matrix, buffers, mode, background, light);
    }

    /** A stack of each item {@code ingredient} takes. */
    public static ItemStack[] items(Ingredient ingredient) {
        return ingredient.items().map(ItemStack::new).toArray(ItemStack[]::new);
    }
}
