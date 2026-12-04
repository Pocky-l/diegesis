package com.pockyl.diegesis.impl.client.render;

import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * A model whose every face is drawn from another sprite of the block atlas, at the same place on it as on its own: a model
 * {@code Visual} with a {@code texture}. Kept per model and sprite; a reload bakes new models, so the old ones go with them.
 */
final class Retextured implements BlockStateModel {
    private static final Map<BlockStateModel, Map<Identifier, Retextured>> MADE = new WeakHashMap<>();

    private final BlockStateModel model;
    private final TextureAtlasSprite sprite;
    /** The model's own parts, each with its faces from the sprite. */
    private final Map<BlockStateModelPart, Part> parts = new WeakHashMap<>();
    private final List<BlockStateModelPart> own = new ArrayList<>();

    private Retextured(BlockStateModel model, TextureAtlasSprite sprite) {
        this.model = model;
        this.sprite = sprite;
    }

    static BlockStateModel of(BlockStateModel model, Identifier texture) {
        return MADE.computeIfAbsent(model, key -> new HashMap<>()).computeIfAbsent(texture,
                key -> new Retextured(model, SceneDraw.blockSprite(key)));
    }

    @Override
    public void collectParts(RandomSource random, List<BlockStateModelPart> into) {
        own.clear();
        model.collectParts(random, own);
        for (BlockStateModelPart part : own) {
            into.add(parts.computeIfAbsent(part, Part::new));
        }
    }

    @Override
    public Material.Baked particleMaterial() {
        return model.particleMaterial();
    }

    @Override
    public int materialFlags() {
        return model.materialFlags();
    }

    private List<BakedQuad> move(List<BakedQuad> quads) {
        List<BakedQuad> moved = new ArrayList<>(quads.size());
        for (BakedQuad quad : quads) {
            BakedQuad.MaterialInfo material = quad.materialInfo();
            TextureAtlasSprite from = material.sprite();
            moved.add(new BakedQuad(quad.position0(), quad.position1(), quad.position2(), quad.position3(), move(from, quad.packedUV0()),
                    move(from, quad.packedUV1()), move(from, quad.packedUV2()), move(from, quad.packedUV3()), quad.direction(),
                    new BakedQuad.MaterialInfo(sprite, material.layer(), material.itemRenderType(), material.itemGlintRenderType(),
                            material.itemGlintSpecialRenderType(), material.tintIndex(), material.shadeDirectionOverride(),
                            material.lightEmission())));
        }
        return moved;
    }

    /** A vertex's place on its own sprite, as the same place on this one. */
    private long move(TextureAtlasSprite from, long uv) {
        float across = (UVPair.unpackU(uv) - from.getU0()) / (from.getU1() - from.getU0());
        float down = (UVPair.unpackV(uv) - from.getV0()) / (from.getV1() - from.getV0());
        return UVPair.pack(sprite.getU0() + across * (sprite.getU1() - sprite.getU0()), sprite.getV0() + down * (sprite.getV1() - sprite.getV0()));
    }

    private final class Part implements BlockStateModelPart {
        private final BlockStateModelPart part;
        /** Per side (the last for the unsided quads): the part's own list last seen, and its faces from the sprite. */
        private final Object[] seen = new Object[7];
        private final Object[] drawn = new Object[7];

        private Part(BlockStateModelPart part) {
            this.part = part;
        }

        @Override
        @SuppressWarnings("unchecked")
        public List<BakedQuad> getQuads(@Nullable Direction side) {
            List<BakedQuad> quads = part.getQuads(side);
            int at = side == null ? 6 : side.get3DDataValue();
            // A plain part gives the same list every time: its faces are moved once.
            if (seen[at] != quads) {
                seen[at] = quads;
                drawn[at] = move(quads);
            }
            return (List<BakedQuad>) drawn[at];
        }

        @Override
        public boolean useAmbientOcclusion() {
            return part.useAmbientOcclusion();
        }

        @Override
        public Material.Baked particleMaterial() {
            return part.particleMaterial();
        }

        @Override
        public int materialFlags() {
            return part.materialFlags();
        }
    }
}
