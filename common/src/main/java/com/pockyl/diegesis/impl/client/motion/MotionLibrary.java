package com.pockyl.diegesis.impl.client.motion;

import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.Reader;
import java.util.HashMap;
import java.util.Map;

import com.pockyl.diegesis.DiegesisMod;

/** The motion clips, {@code assets/<namespace>/diegesis/motions/<path>.json}, loaded with the scenes. */
public final class MotionLibrary {
    private static final String DIR = "diegesis/motions";
    private static volatile Map<Identifier, MotionClip> clips = Map.of();

    private MotionLibrary() {
    }

    public static Map<Identifier, MotionClip> load(ResourceManager manager) {
        Map<Identifier, MotionClip> loaded = new HashMap<>();
        manager.listResources(DIR, path -> path.getPath().endsWith(".json")).forEach((file, resource) -> {
            Identifier id = Identifier.fromNamespaceAndPath(file.getNamespace(),
                    file.getPath().substring(DIR.length() + 1, file.getPath().length() - ".json".length()));
            try (Reader reader = resource.openAsReader()) {
                loaded.put(id, MotionClip.parse(JsonParser.parseReader(reader).getAsJsonObject()));
            } catch (Exception e) {
                DiegesisMod.LOGGER.error("Motion {} ({}) is broken: {}", id, file, e.toString());
            }
        });
        return loaded;
    }

    public static void apply(Map<Identifier, MotionClip> loaded) {
        clips = Map.copyOf(loaded);
    }

    static MotionClip clip(Identifier id) {
        return clips.get(id);
    }
}
