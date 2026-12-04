package com.pockyl.diegesis.impl.client.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * A model whose every face is drawn from another sprite of the block atlas, at the same place on it as on its own: a model
 * {@code Visual} with a {@code texture}. Kept per model and sprite; a reload bakes new models, so the old ones go with them.
 */
final class Retextured implements BakedModel {
    private static final int STRIDE = DefaultVertexFormat.BLOCK.getVertexSize() / 4;
    /** Where a vertex keeps its texture coordinates, after its position and colour. */
    private static final int UV = 4;
    private static final Map<BakedModel, Map<ResourceLocation, Retextured>> MADE = new WeakHashMap<>();

    private final BakedModel model;
    private final TextureAtlasSprite sprite;
    /** Per side (the last for the unsided quads): the model's own list last seen, and its faces from the sprite. */
    private final Object[] seen = new Object[7];
    private final Object[] drawn = new Object[7];

    private Retextured(BakedModel model, TextureAtlasSprite sprite) {
        this.model = model;
        this.sprite = sprite;
    }

    static BakedModel of(BakedModel model, ResourceLocation texture) {
        return MADE.computeIfAbsent(model, key -> new HashMap<>()).computeIfAbsent(texture, key -> new Retextured(model,
                Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(key)));
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
        List<BakedQuad> own = model.getQuads(state, side, random);
        int at = side == null ? 6 : side.get3DDataValue();
        // A plain model gives the same list every time: its faces are moved once. One that changes with its state is moved anew.
        if (seen[at] != own) {
            seen[at] = own;
            drawn[at] = move(own);
        }
        return (List<BakedQuad>) drawn[at];
    }

    private List<BakedQuad> move(List<BakedQuad> quads) {
        List<BakedQuad> moved = new ArrayList<>(quads.size());
        for (BakedQuad quad : quads) {
            TextureAtlasSprite from = quad.getSprite();
            int[] data = quad.getVertices().clone();
            for (int vertex = 0; vertex < data.length / STRIDE; vertex++) {
                int u = vertex * STRIDE + UV;
                float across = (Float.intBitsToFloat(data[u]) - from.getU0()) / (from.getU1() - from.getU0());
                float down = (Float.intBitsToFloat(data[u + 1]) - from.getV0()) / (from.getV1() - from.getV0());
                data[u] = Float.floatToRawIntBits(sprite.getU0() + across * (sprite.getU1() - sprite.getU0()));
                data[u + 1] = Float.floatToRawIntBits(sprite.getV0() + down * (sprite.getV1() - sprite.getV0()));
            }
            moved.add(new BakedQuad(data, quad.getTintIndex(), quad.getDirection(), sprite, quad.isShade()));
        }
        return moved;
    }

    @Override
    public boolean useAmbientOcclusion() {
        return model.useAmbientOcclusion();
    }

    @Override
    public boolean isGui3d() {
        return model.isGui3d();
    }

    @Override
    public boolean usesBlockLight() {
        return model.usesBlockLight();
    }

    @Override
    public boolean isCustomRenderer() {
        return false;
    }

    @Override
    public TextureAtlasSprite getParticleIcon() {
        return sprite;
    }

    @Override
    public ItemTransforms getTransforms() {
        return model.getTransforms();
    }

    @Override
    public ItemOverrides getOverrides() {
        return model.getOverrides();
    }
}
