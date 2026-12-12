package com.pockyl.diegesis.impl.client.body;

import net.minecraft.client.player.AbstractClientPlayer;

import com.pockyl.diegesis.DiegesisMod;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Other mods that pose or draw the player. Most pose the game's own model parts, and the station's stance is laid over what
 * they left (the model hook runs after theirs), so they need nothing here.
 *
 * <p>Player Animation Library plays whole animations on a player, and some mods keep one playing always (Custom Player
 * Animations: standing, walking). With such a set installed the station's model comes first: from the moment the model sets
 * off till it is back, what is drawn of that player is given a manager that plays nothing in place of the player's own
 * ({@link #keepOut}). The player's own goes on ticking meanwhile, so nothing of theirs is lost. Without one, an animation that
 * plays is an action (an emote): the model gives way to it. Where the manager cannot be swapped the station's model steps back
 * while any animation plays (the player is drawn where they stand, as that mod draws them) and comes back when it ends.
 *
 * <p>A mod that draws the player with a model of its own (the others of {@link OtherAnimations}) owns that player for as
 * long as it does: the station's model steps back the same way.
 */
public final class BodyCompat {
    private static boolean looked;
    /** Player Animation Library: a player's animation manager and whether it plays. */
    private static Method managerOf;
    private static Method isActive;
    /** Gives what is drawn of a player its manager, and makes one that plays nothing; null where that cannot be done. */
    private static Method giveManager;
    private static Constructor<?> newManager;
    /** The managers that play nothing, one for each player that has needed one. */
    private static final Map<AbstractClientPlayer, Object> SILENT = new WeakHashMap<>();

    private BodyCompat() {
    }

    private static void look() {
        if (!looked) {
            looked = true;
            findLibrary();
        }
    }

    /**
     * Whether another mod owns the look of {@code player} now: it draws the whole model, or an action of its plays there (an
     * emote started at the station). Sets that play all the time are kept out instead ({@link OtherAnimations}).
     */
    static boolean yields(AbstractClientPlayer player) {
        return playsAnimation(player) && giveManager == null || OtherAnimations.takesFromStation(player);
    }

    /** Whether an animation of a mod on Player Animation Library plays on {@code player} (an emote, a weapon's swing). */
    public static boolean playsAnimation(AbstractClientPlayer player) {
        look();
        if (managerOf == null || !managerOf.getDeclaringClass().isInstance(player)) {
            return false;
        }
        try {
            Object manager = managerOf.invoke(player);
            return manager != null && (Boolean) isActive.invoke(manager);
        } catch (ReflectiveOperationException | RuntimeException e) {
            DiegesisMod.LOGGER.warn("Could not ask Player Animation Library about a player's animation; it is not asked again", e);
            managerOf = null;
            return false;
        }
    }

    /**
     * After {@code player} was read into {@code state} for drawing: unless all of another mod's animation stays in the model
     * ({@code theirs} 1), the state plays none of it, so the model, its armour and what it holds are posed by the game and
     * the station only. The library plays all or nothing: there is no way between.
     */
    static void keepOut(AbstractClientPlayer player, Object state, float theirs) {
        look();
        if (giveManager == null || theirs >= 0.999F || !giveManager.getDeclaringClass().isInstance(state)) {
            return;
        }
        try {
            Object silent = SILENT.get(player);
            if (silent == null) {
                silent = newManager.newInstance(player);
                SILENT.put(player, silent);
            }
            giveManager.invoke(state, silent);
        } catch (ReflectiveOperationException | RuntimeException e) {
            DiegesisMod.LOGGER.warn("Could not keep Player Animation Library's animations out of a station's model; the model"
                    + " steps back for them instead", e);
            giveManager = null;
        }
    }

    private static void findLibrary() {
        ClassLoader loader = BodyCompat.class.getClassLoader();
        try {
            Method manager = Class.forName("com.zigythebird.playeranim.accessors.IAnimatedAvatar", false, loader)
                    .getMethod("playerAnimLib$getAnimManager");
            isActive = manager.getReturnType().getMethod("isActive");
            managerOf = manager;
        } catch (ClassNotFoundException | LinkageError e) {
            managerOf = null;
            return;
        } catch (ReflectiveOperationException | RuntimeException e) {
            DiegesisMod.LOGGER.warn("Player Animation Library is here but not as expected: its animations and the stations' may"
                    + " mix", e);
            managerOf = null;
            return;
        }
        try {
            Class<?> managerType = managerOf.getReturnType();
            Constructor<?> found = null;
            for (Constructor<?> constructor : managerType.getConstructors()) {
                Class<?>[] taken = constructor.getParameterTypes();
                if (taken.length == 1 && taken[0].isAssignableFrom(AbstractClientPlayer.class)) {
                    found = constructor;
                    break;
                }
            }
            if (found == null) {
                throw new NoSuchMethodException("no " + managerType.getName() + " made from a player");
            }
            Method give = Class.forName("com.zigythebird.playeranim.accessors.IAvatarAnimationState", false, loader)
                    .getMethod("playerAnimLib$setAnimManager", managerType);
            newManager = found;
            giveManager = give;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            DiegesisMod.LOGGER.warn("Player Animation Library's animations cannot be kept out of a station's model here: the"
                    + " model steps back while one plays", e);
            giveManager = null;
        }
    }
}
