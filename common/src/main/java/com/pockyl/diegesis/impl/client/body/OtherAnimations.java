package com.pockyl.diegesis.impl.client.body;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.player.Player;

import com.pockyl.diegesis.DiegesisMod;
import com.pockyl.diegesis.platform.Platform;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Other mods that animate the player, and whether one does now: what a hand motion, a bed and a station's model give way to
 * (where an installed mod animates the same thing, it plays and ours do not, so a player who combines animation mods keeps
 * theirs). Each mod is found once, by mod id or class name, and a probe that fails is not asked again.
 *
 * <p>Sets that play all the time (Serious Player Animations, Custom Player Animations: standing, walking) are no overlap: ours
 * are laid over them for a motion's length. They play through playerAnimator, which does not tell whose animation plays, so
 * while one of them is installed playerAnimator is not asked at all.
 */
public final class OtherAnimations {
    /**
     * Mods that pose the model whenever they are installed: mod id, name, and what of ours gives way to them (M hand motions, B
     * beds, S a station's model). Yes Steve Model draws players without the game's model; a station finds such a draw by itself,
     * player by player ({@code BodyAnimator}'s players drawn by others). Touch'n Motion moves the arm at doors and chests as ours
     * do, not in bed or at a station.
     */
    private static final String[][] WHOLE = {
            {"yes_steve_model", "Yes Steve Model", "MB"},
            {"mobends", "Mo' Bends", "MBS"},
            {"animation_overhaul", "Animation Overhaul", "MB"},
            {"touch_n_motion", "Touch'n Motion", "M"}};
    /** Sets of animations that play all the time. */
    private static final String[] AMBIENT = {"seriousplayeranimations", "cpa"};
    /** Where a resource pack puts an animated player model for Entity Model Features. */
    private static final String[] EMF_PLAYER = {"optifine/cem/player.jem", "optifine/cem/player_slim.jem", "emf/cem/player.jem",
            "emf/cem/player_slim.jem"};
    private static final long EMF_RECHECK = 5000L;

    private static boolean looked;
    private static final List<String> wholeFound = new ArrayList<>();
    /** Whether a mod of {@link #WHOLE} is installed that hand motions, beds, a station's model give way to. */
    private static boolean wholeMotion;
    private static boolean wholeBed;
    private static boolean wholeStation;
    private static boolean ambient;
    private static boolean emf;
    private static long emfCheckedAt = Long.MIN_VALUE;
    private static boolean emfPlayer;
    /** ParCool!: a player's animation capability and whether it has an animator now (a parkour action). */
    private static Method parCoolOf;
    private static Method parCoolAnimates;
    /** Quark: the emote a player plays, and whether it is done. */
    private static Method quarkEmoteOf;
    private static Method quarkDone;
    /** What Are They Up To: the status of a player seen in a screen, and its own switch for those poses. */
    private static Method watutStatuses;
    private static Method watutStatusOf;
    private static Method watutScreenOf;
    private static Field watutShows;
    /** Real Camera: whether it binds the first-person view to the model's head now. */
    private static Method realCameraActive;
    /** Punchy!: draws the first-person hands itself. */
    private static boolean punchy;

    /** Mod ids each addon asks to give way to as well, by addon; and those of them that are installed. */
    private static final Map<String, Set<String>> asked = new ConcurrentHashMap<>();
    private static volatile List<String> askedFound = List.of();

    private OtherAnimations() {
    }

    /** Whether another mod has {@code player}'s model now, for a hand motion: it draws it its own way, or plays an animation on it. */
    public static boolean takesFromMotion(AbstractClientPlayer player) {
        look();
        return wholeMotion || !askedFound.isEmpty() || takesNow(player) || inScreen(player);
    }

    /**
     * The same for a bed. A sleeper is in the game's bed screen, so the pose of a player in a screen (What Are They Up To) does
     * not count.
     */
    public static boolean takesFromBed(AbstractClientPlayer player) {
        look();
        return wholeBed || !askedFound.isEmpty() || takesNow(player);
    }

    /**
     * The same for a station's model, which gives way only where ours would not be seen or an action plays there: not to the
     * mods addons named for motions, nor to the pose in a screen (the station may have one of its own).
     */
    static boolean takesFromStation(AbstractClientPlayer player) {
        look();
        return wholeStation || takesNow(player);
    }

    /** Whether another mod draws {@code player}'s model its own way now, or plays an action on it. */
    private static boolean takesNow(AbstractClientPlayer player) {
        return emfPlayerModel() || BodyCompat.drawnByEpicFight(player) || !ambient && BodyCompat.playsAnimation(player)
                || parCool(player) || quarkEmote(player);
    }

    /** Whether another mod draws the player's own hands in the first person. */
    public static boolean drawsOwnHands() {
        look();
        return punchy;
    }

    /** Whether another mod moves the player's own view with the model's head now. */
    public static boolean movesOwnView() {
        look();
        if (realCameraActive == null) {
            return false;
        }
        try {
            return (Boolean) realCameraActive.invoke(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            DiegesisMod.LOGGER.warn("Could not ask Real Camera whether it is on; it is not asked again", e);
            realCameraActive = null;
            return false;
        }
    }

    /** Sets the mod ids {@code addon} asks to give way to as well (players' lists in its config); replaces what it asked before. */
    public static void giveWayTo(String addon, Collection<String> modIds) {
        Set<String> ids = new LinkedHashSet<>();
        for (String id : modIds) {
            String trimmed = id.trim().toLowerCase(Locale.ROOT);
            if (!trimmed.isEmpty()) {
                ids.add(trimmed);
            }
        }
        asked.put(addon, ids);
        Set<String> found = new LinkedHashSet<>();
        asked.values().forEach(each -> each.stream().filter(Platform.INSTANCE::isModLoaded).forEach(found::add));
        askedFound = List.copyOf(found);
    }

    /** The installed mods that motions giving way give way to, by name, for a settings screen. */
    public static List<String> installed() {
        look();
        Set<String> names = new LinkedHashSet<>(wholeFound);
        if (!ambient) {
            add(names, "playeranimator", "playerAnimator");
        }
        add(names, "epicfight", "Epic Fight");
        add(names, "entity_model_features", "Entity Model Features");
        found(names, parCoolOf, "ParCool!");
        found(names, quarkEmoteOf, "Quark");
        found(names, watutStatuses, "What Are They Up To");
        found(names, realCameraActive, "Real Camera");
        if (punchy) {
            names.add("Punchy!");
        }
        names.addAll(askedFound);
        return List.copyOf(names);
    }

    private static void add(Set<String> names, String modId, String name) {
        if (Platform.INSTANCE.isModLoaded(modId)) {
            names.add(name);
        }
    }

    private static void found(Set<String> names, Object probe, String name) {
        if (probe != null) {
            names.add(name);
        }
    }

    private static void look() {
        if (looked) {
            return;
        }
        looked = true;
        for (String[] mod : WHOLE) {
            if (Platform.INSTANCE.isModLoaded(mod[0])) {
                wholeFound.add(mod[1]);
                wholeMotion |= mod[2].contains("M");
                wholeBed |= mod[2].contains("B");
                wholeStation |= mod[2].contains("S");
            }
        }
        for (String id : AMBIENT) {
            ambient |= Platform.INSTANCE.isModLoaded(id);
        }
        emf = Platform.INSTANCE.isModLoaded("entity_model_features");
        ClassLoader loader = OtherAnimations.class.getClassLoader();
        try {
            Class<?> animation = Class.forName("com.alrex.parcool.common.capability.Animation", false, loader);
            parCoolOf = animation.getMethod("get", Player.class);
            parCoolAnimates = animation.getMethod("hasAnimator");
        } catch (ClassNotFoundException | LinkageError e) {
            parCoolOf = null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            DiegesisMod.LOGGER.warn("ParCool! is here but not as expected: its actions and our motions may mix", e);
            parCoolOf = null;
        }
        try {
            Class<?> emotes = Class.forName("org.violetmoon.quark.content.tweaks.client.emote.EmoteHandler", false, loader);
            quarkEmoteOf = emotes.getMethod("getPlayerEmote", Player.class);
            quarkDone = quarkEmoteOf.getReturnType().getMethod("isDone");
        } catch (ClassNotFoundException | LinkageError e) {
            quarkEmoteOf = null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            DiegesisMod.LOGGER.warn("Quark is here but its emotes not as expected: they and our motions may mix", e);
            quarkEmoteOf = null;
        }
        try {
            Class<?> watut = Class.forName("com.corosus.watut.WatutMod", false, loader);
            Method manager = watut.getMethod("getPlayerStatusManagerClient");
            watutStatusOf = manager.getReturnType().getMethod("getStatus", Player.class);
            watutScreenOf = watutStatusOf.getReturnType().getMethod("getPlayerGuiState");
            watutShows = Class.forName("com.corosus.watut.config.ConfigClient", false, loader).getField("showPlayerAnimations");
            watutStatuses = manager;
        } catch (ClassNotFoundException | LinkageError e) {
            watutStatuses = null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            DiegesisMod.LOGGER.warn("What Are They Up To is here but not as expected: its poses and our motions may mix", e);
            watutStatuses = null;
        }
        try {
            realCameraActive = Class.forName("com.xtracr.realcamera.RealCameraCore", false, loader).getMethod("isActive");
        } catch (ClassNotFoundException | LinkageError e) {
            realCameraActive = null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            DiegesisMod.LOGGER.warn("Real Camera is here but not as expected: its view and ours may mix", e);
            realCameraActive = null;
        }
        try {
            Class.forName("punchy.api.PunchyApi", false, loader);
            punchy = true;
        } catch (ClassNotFoundException | LinkageError e) {
            punchy = false;
        }
    }

    /** Whether a resource pack gives Entity Model Features an animated player model: it poses the model over every other mod. */
    private static boolean emfPlayerModel() {
        if (!emf) {
            return false;
        }
        long now = Util.getMillis();
        if (now - emfCheckedAt > EMF_RECHECK) {
            emfCheckedAt = now;
            ResourceManager resources = Minecraft.getInstance().getResourceManager();
            boolean found = false;
            for (String path : EMF_PLAYER) {
                found |= resources.getResource(ResourceLocation.withDefaultNamespace(path)).isPresent();
            }
            emfPlayer = found;
        }
        return emfPlayer;
    }

    private static boolean parCool(AbstractClientPlayer player) {
        if (parCoolOf == null) {
            return false;
        }
        try {
            Object animation = parCoolOf.invoke(null, player);
            return animation != null && (Boolean) parCoolAnimates.invoke(animation);
        } catch (ReflectiveOperationException | RuntimeException e) {
            DiegesisMod.LOGGER.warn("Could not ask ParCool! about a player's action; it is not asked again", e);
            parCoolOf = null;
            return false;
        }
    }

    private static boolean quarkEmote(AbstractClientPlayer player) {
        if (quarkEmoteOf == null) {
            return false;
        }
        try {
            Object emote = quarkEmoteOf.invoke(null, player);
            return emote != null && !(Boolean) quarkDone.invoke(emote);
        } catch (ReflectiveOperationException | RuntimeException e) {
            DiegesisMod.LOGGER.warn("Could not ask Quark about a player's emote; it is not asked again", e);
            quarkEmoteOf = null;
            return false;
        }
    }

    /** Whether What Are They Up To shows another player in a screen, with their arms raised to it. It never poses one's own. */
    private static boolean inScreen(AbstractClientPlayer player) {
        if (watutStatuses == null || player == Minecraft.getInstance().player) {
            return false;
        }
        try {
            if (!watutShows.getBoolean(null)) {
                return false;
            }
            Object manager = watutStatuses.invoke(null);
            Object status = manager == null ? null : watutStatusOf.invoke(manager, player);
            Object screen = status == null ? null : watutScreenOf.invoke(status);
            return screen instanceof Enum<?> state && !state.name().equals("NONE");
        } catch (ReflectiveOperationException | RuntimeException e) {
            DiegesisMod.LOGGER.warn("Could not ask What Are They Up To about a player; it is not asked again", e);
            watutStatuses = null;
            return false;
        }
    }
}
