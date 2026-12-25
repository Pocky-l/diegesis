package com.pockyl.diegesis.api.client.book;

import net.minecraft.resources.ResourceLocation;

import java.util.Objects;

/**
 * The paper of one page of a spread ({@link BookSource#paper}), in place of the book's own: a texture of any size that covers the whole
 * page, with whatever shade its fold has. A painted sheet is best drawn smoothly
 * ({@link com.pockyl.diegesis.api.client.SmoothTexture}).
 *
 * @param mirrored drawn the other way round: a sheet made for a right page, its fold at the left, on a left one
 */
public record PagePaper(ResourceLocation texture, boolean mirrored) {
    public PagePaper {
        Objects.requireNonNull(texture, "texture");
    }
}
