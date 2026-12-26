package com.pockyl.diegesis.api.client.motion;

import net.minecraft.client.player.AbstractClientPlayer;
import org.jetbrains.annotations.ApiStatus;

import java.util.Collection;
import java.util.List;

import com.pockyl.diegesis.impl.client.body.OtherAnimations;

/**
 * Other mods that animate the player, which a motion that gives way ({@link HandMotion#givesWay}, {@link BedMotion#givesWay})
 * leaves the player to. Known to the library: playerAnimator's actions (Emotecraft, Better Combat, Combat Roll...), Epic Fight,
 * ParCool!, Quark's emotes, What Are They Up To, an Entity Model Features player model, Yes Steve Model, Mo' Bends, Animation
 * Overhaul, Touch'n Motion, Punchy!'s hands and Real Camera's view. Sets that play all the time (Serious Player Animations,
 * Custom Player Animations) are not given way to: a motion is laid over them for its length.
 */
@ApiStatus.Experimental
public final class OtherAnimationMods {
    private OtherAnimationMods() {
    }

    /**
     * Mod ids a motion that gives way also gives way to, for mods the library does not know: while one is installed, players'
     * models do no motion. Replaces what {@code addon} (its mod id) set before; other addons' lists are kept.
     */
    public static void giveWayTo(String addon, Collection<String> modIds) {
        OtherAnimations.giveWayTo(addon, modIds);
    }

    /**
     * Whether another mod has {@code player}'s model now, or plays an action on it: what a mod's own pose of a player gives way
     * to, as motions do.
     */
    public static boolean animates(AbstractClientPlayer player) {
        return OtherAnimations.takesFromMotion(player);
    }

    /**
     * The same for a player who is in a screen of yours and is posed for it: the pose another mod gives everyone in a screen
     * (What Are They Up To) does not count.
     */
    public static boolean animatesInScreen(AbstractClientPlayer player) {
        return OtherAnimations.takesFromBed(player);
    }

    /** The installed mods a motion that gives way gives way to, by name, for a settings screen. */
    public static List<String> installed() {
        return OtherAnimations.installed();
    }
}
