package com.pockyl.diegesis.impl.client;

import net.minecraft.resources.ResourceLocation;

import com.pockyl.diegesis.api.client.DiegesisParticles;
import com.pockyl.diegesis.api.client.EffectHandler;
import com.pockyl.diegesis.api.client.LiquidLook;
import com.pockyl.diegesis.api.client.ParticleStyle;
import com.pockyl.diegesis.api.client.StationBehavior;
import com.pockyl.diegesis.api.scene.SceneDefinition;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** What client code registered: behaviours, code-built scenes, extra models, effects. */
@SuppressWarnings("removal")
public final class ClientRegistry {
    private static final Map<ResourceLocation, StationBehavior.Factory> BEHAVIORS = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, java.util.List<StationBehavior.Factory>> EXTRA_BEHAVIORS = new ConcurrentHashMap<>();
    private static final java.util.List<StationBehavior.Factory> EXTRA_FOR_ALL = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final Map<ResourceLocation, com.pockyl.diegesis.api.client.puppet.ModelPuppet.Factory> PUPPETS = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, SceneDefinition> SCENES = new ConcurrentHashMap<>();
    private static final Set<ResourceLocation> MODELS = ConcurrentHashMap.newKeySet();
    private static final Map<ResourceLocation, EffectHandler> EFFECTS = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, ParticleStyle> PARTICLES = new ConcurrentHashMap<>(DiegesisParticles.builtIn());
    private static final Map<ResourceLocation, LiquidLook> LIQUIDS = new ConcurrentHashMap<>();
    /** Liquids nobody described: grey water. */
    private static final LiquidLook UNKNOWN_LIQUID = LiquidLook.of(0xB0A0A0A0);

    static {
        LIQUIDS.put(new ResourceLocation("minecraft", "water"), LiquidLook.of(0xD03F76E4));
        LIQUIDS.put(new ResourceLocation("minecraft", "lava"), new LiquidLook(0xFFFFFFFF, LiquidLook.LAVA_SPRITE, true));
        LIQUIDS.put(new ResourceLocation("minecraft", "milk"), LiquidLook.of(0xF0F4F1E8));
        // Every built-in particle is also an effect: a burst at the node (data: "count", "color", "core_color").
        PARTICLES.keySet().forEach(id -> EFFECTS.put(id, (view, node, data) -> view.spawnParticles(id, node,
                data.contains("count") ? data.getInt("count") : 12, data.getInt("color"), data.getInt("core_color"))));
    }

    /** Screens that open over a station without ending it: a recipe viewer's page. */
    private static final java.util.List<java.util.function.Predicate<net.minecraft.client.gui.screens.Screen>> CHILD_SCREENS =
            new java.util.concurrent.CopyOnWriteArrayList<>();

    /** Stacks the player has beyond the inventory, kept by other mods. */
    private static final java.util.List<com.pockyl.diegesis.api.client.StackSource> STACK_SOURCES =
            new java.util.concurrent.CopyOnWriteArrayList<>();

    private ClientRegistry() {
    }

    public static void addStackSource(com.pockyl.diegesis.api.client.StackSource source) {
        STACK_SOURCES.add(source);
    }

    public static java.util.List<com.pockyl.diegesis.api.client.StackSource> stackSources() {
        return STACK_SOURCES;
    }

    public static void registerChildScreen(java.util.function.Predicate<net.minecraft.client.gui.screens.Screen> test) {
        CHILD_SCREENS.add(test);
    }

    /** Whether {@code screen} opens over a station without ending it. */
    public static boolean isChildScreen(net.minecraft.client.gui.screens.Screen screen) {
        if (screen == null) {
            return false;
        }
        for (var test : CHILD_SCREENS) {
            try {
                if (test.test(screen)) {
                    return true;
                }
            } catch (RuntimeException e) {
                // A mod's test that fails must not keep anyone at a station.
            }
        }
        return false;
    }

    public static void registerParticle(ResourceLocation id, ParticleStyle style) {
        if (PARTICLES.putIfAbsent(id, style) != null) {
            throw new IllegalStateException("Particle " + id + " is registered twice");
        }
    }

    public static void registerLiquid(ResourceLocation id, LiquidLook look) {
        LIQUIDS.put(id, look);
    }

    /** A particle style: a file's ({@code diegesis/particles/}), else one registered in code. */
    public static ParticleStyle particle(ResourceLocation id) {
        ParticleStyle file = com.pockyl.diegesis.impl.client.fx.FxLibrary.particle(id);
        return file != null ? file : PARTICLES.get(id);
    }

    public static LiquidLook liquid(ResourceLocation id) {
        return id == null ? UNKNOWN_LIQUID : LIQUIDS.getOrDefault(id, UNKNOWN_LIQUID);
    }

    public static void registerBehavior(ResourceLocation station, StationBehavior.Factory factory) {
        if (BEHAVIORS.putIfAbsent(station, factory) != null) {
            throw new IllegalStateException("Station " + station + " already has a behaviour");
        }
    }

    /** A behaviour added beside a station's own: for one station type, or for all with {@code station} null. */
    public static void addBehavior(ResourceLocation station, StationBehavior.Factory factory) {
        if (station == null) {
            EXTRA_FOR_ALL.add(factory);
        } else {
            EXTRA_BEHAVIORS.computeIfAbsent(station, key -> new java.util.concurrent.CopyOnWriteArrayList<>()).add(factory);
        }
    }

    /** The behaviours added to a station type, its own ones first, then those for every station. */
    public static java.util.List<StationBehavior.Factory> extraBehaviors(ResourceLocation station) {
        java.util.List<StationBehavior.Factory> own = EXTRA_BEHAVIORS.get(station);
        if ((own == null || own.isEmpty()) && EXTRA_FOR_ALL.isEmpty()) {
            return java.util.List.of();
        }
        java.util.List<StationBehavior.Factory> all = new java.util.ArrayList<>();
        if (own != null) {
            all.addAll(own);
        }
        all.addAll(EXTRA_FOR_ALL);
        return all;
    }

    public static void registerScene(ResourceLocation id, SceneDefinition scene) {
        SCENES.put(id, scene);
    }

    public static void registerModel(ResourceLocation model) {
        MODELS.add(model);
    }

    public static void registerEffect(ResourceLocation id, EffectHandler handler) {
        if (EFFECTS.putIfAbsent(id, handler) != null) {
            throw new IllegalStateException("Effect " + id + " is registered twice");
        }
    }

    public static Optional<StationBehavior.Factory> behavior(ResourceLocation station) {
        return Optional.ofNullable(BEHAVIORS.get(station));
    }

    public static void registerPuppet(ResourceLocation station, com.pockyl.diegesis.api.client.puppet.ModelPuppet.Factory factory) {
        if (PUPPETS.putIfAbsent(station, factory) != null) {
            throw new IllegalStateException("Station " + station + " already has a puppet");
        }
    }

    public static Optional<com.pockyl.diegesis.api.client.puppet.ModelPuppet.Factory> puppet(ResourceLocation station) {
        return Optional.ofNullable(PUPPETS.get(station));
    }

    public static Optional<SceneDefinition> codeScene(ResourceLocation id) {
        return Optional.ofNullable(SCENES.get(id));
    }

    public static Set<ResourceLocation> extraModels() {
        return Set.copyOf(MODELS);
    }

    public static Optional<EffectHandler> effect(ResourceLocation id) {
        return Optional.ofNullable(EFFECTS.get(id));
    }
}
