package com.pockyl.diegesis.impl.client.motion;

import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.Reader;
import java.util.HashMap;
import java.util.Map;

import com.pockyl.diegesis.DiegesisMod;

/** The motion clips, {@code assets/<namespace>/diegesis/motions/<path>.json}, loaded with the scenes. */
@SuppressWarnings("removal")
public final class MotionLibrary {
    private static final String DIR = "diegesis/motions";
    private static volatile Map<ResourceLocation, MotionClip> clips = Map.of();

    private MotionLibrary() {
    }

    public static Map<ResourceLocation, MotionClip> load(ResourceManager manager) {
        Map<ResourceLocation, MotionClip> loaded = new HashMap<>();
        manager.listResources(DIR, path -> path.getPath().endsWith(".json")).forEach((file, resource) -> {
            ResourceLocation id = new ResourceLocation(file.getNamespace(),
                    file.getPath().substring(DIR.length() + 1, file.getPath().length() - ".json".length()));
            try (Reader reader = resource.openAsReader()) {
                loaded.put(id, MotionClip.parse(JsonParser.parseReader(reader).getAsJsonObject()));
            } catch (Exception e) {
                DiegesisMod.LOGGER.error("Motion {} ({}) is broken: {}", id, file, e.toString());
            }
        });
        return loaded;
    }

    public static void apply(Map<ResourceLocation, MotionClip> loaded) {
        clips = Map.copyOf(loaded);
    }

    static MotionClip clip(ResourceLocation id) {
        return clips.get(id);
    }
}
