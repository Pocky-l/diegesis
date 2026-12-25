package com.pockyl.diegesis.api.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

import com.pockyl.diegesis.impl.client.SmoothLevels;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * A picture drawn smoothly (linear filtering, with smaller copies of itself for when it is seen smaller) instead of in crisp pixels:
 * a painted page, a drawing, a photograph. {@link #of} gives the id to draw it by, wherever a texture's id is asked for
 * ({@link com.pockyl.diegesis.api.client.book.PageCanvas#image}, {@code RenderType.text}...); the picture's own id goes on drawing it
 * in pixels. The filter belongs to the texture and not to a render type, so shader packs see the types they know.
 *
 * <p>Once made it stays with the game's textures and is read again when the resources are reloaded. Render thread only.
 */
public final class SmoothTexture extends AbstractTexture {
    private static final String PREFIX = "smooth/";
    /** Pictures being read in the background, by their own ids. */
    private static final Map<ResourceLocation, CompletableFuture<SmoothLevels>> COMING = new HashMap<>();

    private final ResourceLocation picture;
    /** Read beforehand, for the first load alone; null: read when loaded. */
    private SmoothLevels ready;

    private SmoothTexture(ResourceLocation picture, SmoothLevels ready) {
        this.picture = picture;
        this.ready = ready;
    }

    /**
     * The id {@code picture} (as {@code mymod:textures/page/plate.png}) is drawn smoothly by. The first call reads the picture, which
     * a large one makes felt as a hitch: call {@link #prepare} a moment before. Keep the id instead of asking every frame.
     */
    public static ResourceLocation of(ResourceLocation picture) {
        ResourceLocation id = picture.withPrefix(PREFIX);
        CompletableFuture<SmoothLevels> coming = COMING.remove(picture);
        if (coming != null) {
            register(id, picture, finished(coming));
        } else if (!isThere(id)) {
            register(id, picture, null);
        }
        return id;
    }

    /** Reads {@code picture} in the background, so that {@link #of} finds it ready; nothing when it is there or on its way. */
    public static void prepare(ResourceLocation picture) {
        if (COMING.containsKey(picture) || isThere(picture.withPrefix(PREFIX))) {
            return;
        }
        ResourceManager resources = Minecraft.getInstance().getResourceManager();
        CompletableFuture<SmoothLevels> coming = CompletableFuture.supplyAsync(() -> {
            try {
                return read(resources, picture);
            } catch (IOException e) {
                throw new CompletionException(e);
            }
        }, Util.ioPool());
        COMING.put(picture, coming);
        coming.whenCompleteAsync((levels, failure) -> {
            // Asked for in the meantime, it has been registered already.
            if (COMING.remove(picture, coming)) {
                register(picture.withPrefix(PREFIX), picture, levels);
            }
        }, Minecraft.getInstance());
    }

    private static boolean isThere(ResourceLocation id) {
        return textures().getTexture(id, null) != null;
    }

    private static TextureManager textures() {
        return Minecraft.getInstance().getTextureManager();
    }

    private static void register(ResourceLocation id, ResourceLocation picture, SmoothLevels ready) {
        textures().register(id, new SmoothTexture(picture, ready));
    }

    /** What was read, or null when it failed: the load tries again and reports it as the game reports any missing texture. */
    private static SmoothLevels finished(CompletableFuture<SmoothLevels> coming) {
        try {
            return coming.join();
        } catch (CompletionException e) {
            return null;
        }
    }

    private static SmoothLevels read(ResourceManager resources, ResourceLocation picture) throws IOException {
        try (InputStream file = resources.open(picture)) {
            return SmoothLevels.of(NativeImage.read(file));
        }
    }

    @Override
    public void load(ResourceManager resources) throws IOException {
        SmoothLevels levels = ready != null ? ready : read(resources, picture);
        ready = null;
        if (RenderSystem.isOnRenderThreadOrInit()) {
            upload(levels);
        } else {
            RenderSystem.recordRenderCall(() -> upload(levels));
        }
    }

    private void upload(SmoothLevels levels) {
        NativeImage[] images = levels.images();
        TextureUtil.prepareImage(getId(), images.length - 1, images[0].getWidth(), images[0].getHeight());
        for (int level = 0; level < images.length; level++) {
            NativeImage image = images[level];
            // Clamped: smoothed, the picture's edge would else take on the colour of the opposite one.
            image.upload(level, 0, 0, 0, 0, image.getWidth(), image.getHeight(), true, true, true, true);
        }
    }

    /** Render types set the filter they were made with, crisp as a rule: this texture keeps its own. */
    @Override
    public void setFilter(boolean blur, boolean mipmap) {
        super.setFilter(true, true);
    }
}
