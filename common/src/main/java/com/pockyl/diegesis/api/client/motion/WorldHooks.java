package com.pockyl.diegesis.api.client.motion;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

import com.pockyl.diegesis.impl.client.motion.Motions;

/** What a {@link HandMotion} starts from, the same on every loader: register at client start. */
@ApiStatus.Experimental
public final class WorldHooks {
    /** The player used a block and the game (no other mod in its place) took the use; the server has not answered yet. */
    @FunctionalInterface
    public interface BlockUse {
        void used(LocalPlayer player, InteractionHand hand, BlockHitResult hit, BlockState state);
    }

    /** The server changed a block's state to another of the same block. */
    @FunctionalInterface
    public interface BlockChange {
        void changed(ClientLevel level, BlockPos pos, BlockState before, BlockState now);
    }

    /** A player's use changed a block. */
    @FunctionalInterface
    public interface PlayerChange {
        void changed(AbstractClientPlayer player, InteractionHand hand, BlockPos pos, BlockState before, BlockState now);
    }

    /** A block did something by itself, or is about to: a block event (a chest's lid, a bell's swing). */
    @FunctionalInterface
    public interface BlockEvent {
        void happened(ClientLevel level, BlockPos pos, BlockState state, int type, int data);
    }

    private WorldHooks() {
    }

    /** Calls {@code listener} after each use of {@code block} that did something, as far as the client knows. */
    public static void onBlockUse(Block block, BlockUse listener) {
        Motions.get().addUse(block, listener);
    }

    /** Calls {@code listener} when a state of {@code block} changes to another. */
    public static void onBlockChange(Block block, BlockChange listener) {
        Motions.get().addChange(block, listener);
    }

    /** {@link #onBlockUse(Block, BlockUse)} for every block whose state passes {@code which}. */
    public static void onBlockUse(Predicate<BlockState> which, BlockUse listener) {
        Motions.get().addUse(which, listener);
    }

    /**
     * Calls {@code listener} when a block's state changes to another, also of another block (a flower pot's), and {@code which} takes
     * the two: what the player's own use does at once, and what the server says. It is asked for every change of every block, so it
     * should be quick to say no.
     */
    public static void onBlockChange(BiPredicate<BlockState, BlockState> which, BlockChange listener) {
        Motions.get().addChange(which, listener);
    }

    /**
     * Calls {@code listener} when a block's change that {@code which} takes ({@link #onBlockChange(BiPredicate, BlockChange)}) is a
     * player's doing: the local player's use of it, or the use of another who swings an arm and looks at it as it changes. What
     * redstone, hoppers and villagers do is nobody's.
     */
    public static void onPlayerChange(BiPredicate<BlockState, BlockState> which, PlayerChange listener) {
        Motions.get().addPlayerChange(which, listener);
    }

    /**
     * The hand of the local player that uses the block at {@code pos} now or did within the last second, by the game's use or another
     * mod's in its place; null when none did. Says whose a block's change is.
     */
    public static @Nullable InteractionHand usedLately(BlockPos pos) {
        return Motions.get().usedLately(pos);
    }

    /**
     * Lets motions hold these sounds back ({@link HandMotion#sounds}). Each waits up to two ticks for a motion at its place (a
     * sound comes before the block's change), and is then played as ever.
     */
    public static void holdSounds(SoundEvent... events) {
        Motions.get().addSounds(() -> true, events);
    }

    /** {@link #holdSounds(SoundEvent...)} only while {@code when} says so: a sound no motion will come for should not wait. */
    public static void holdSounds(BooleanSupplier when, SoundEvent... events) {
        Motions.get().addSounds(when, events);
    }

    /**
     * Calls {@code listener} before a block whose state passes {@code which} does what the server tells it to: a motion it starts
     * there, with a {@link HandMotion#look} at that block and {@link HandMotion#sounds}, holds it back.
     */
    public static void onBlockEvent(Predicate<BlockState> which, BlockEvent listener) {
        Motions.get().addEvent(which, listener);
    }

    /**
     * Calls {@code who} with the player and the hand that did what happens at {@code pos} now, found as {@link #onPlayerChange} finds
     * them: at once, a few ticks later, or never when it is nobody's doing.
     */
    public static void byPlayer(ClientLevel level, BlockPos pos, BiConsumer<AbstractClientPlayer, InteractionHand> who) {
        Motions.get().byPlayer(level, pos, who);
    }
}
