package com.pockyl.diegesis.api.station;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import com.pockyl.diegesis.api.state.StationState;

import java.util.Collection;

/**
 * A station in use, as its {@link StationLogic} sees it: on the server for {@link Authority#SERVER} stations, on the
 * client for {@link Authority#CLIENT} ones.
 */
public interface StationContext {
    StationType type();

    Level level();

    BlockPos pos();

    BlockState blockState();

    /** The direction the station's front faces for this use; the scene is turned to it. */
    Direction facing();

    StationState state();

    /** The players working at the station now. */
    Collection<? extends Player> users();

    /** The seat a user holds ({@code StationType.Builder.seat}); empty for someone without one. */
    default java.util.Optional<String> seatOf(Player player) {
        return java.util.Optional.empty();
    }

    /** The user holding a seat; empty while it is free. */
    default java.util.Optional<? extends Player> playerAt(String seat) {
        return users().stream().filter(player -> seatOf(player).filter(seat::equals).isPresent()).findFirst();
    }

    /** The block entity at the station, if the block has one; always null at a held station. */
    default BlockEntity blockEntity() {
        return heldHand().isPresent() ? null : level().getBlockEntity(pos());
    }

    /**
     * The hand that holds a held station's item ({@link StationType#isHeld()}); empty at a block station. At a held station
     * {@link #pos()} is only the place the library gave the scene in front of the player's face, no block to read.
     */
    default java.util.Optional<net.minecraft.world.InteractionHand> heldHand() {
        return java.util.Optional.empty();
    }

    /**
     * The stack that is this held station, as it is in the hand now: its tag holds the station's state
     * ({@link com.pockyl.diegesis.api.state.HeldStations}). {@code ItemStack.EMPTY} at a block station.
     */
    default net.minecraft.world.item.ItemStack heldStack() {
        return net.minecraft.world.item.ItemStack.EMPTY;
    }

    /**
     * The entity this entity station is at ({@link StationType#isEntity()}); empty at a block or held station. At an entity
     * station {@link #pos()} is only the cell the library keyed the station at (where the entity stood), no block to read:
     * milk, shear or feed through this entity.
     */
    default java.util.Optional<net.minecraft.world.entity.Entity> entity() {
        return java.util.Optional.empty();
    }

    default boolean isClientSide() {
        return level().isClientSide();
    }

    /**
     * Plays an effect at the station for everyone who can see it: the clients run the effect registered under
     * {@code effect} (each built-in particle style of {@code DiegesisParticles} is also an effect: a burst at the node)
     * and the station's client behaviour hears about it.
     *
     * @param node the node the effect starts at, or {@code null} for the station's centre
     * @param data extra parameters for the effect
     */
    void effect(ResourceLocation effect, String node, CompoundTag data);

    default void effect(ResourceLocation effect, String node) {
        effect(effect, node, new CompoundTag());
    }
}
