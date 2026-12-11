package com.pockyl.diegesis.api.client.puppet;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

import com.pockyl.diegesis.api.client.ModelWork;
import com.pockyl.diegesis.api.client.StationView;

/**
 * Plays a player's model at a station from code, in place of the library's own animation of it: where it stands, how each of
 * its parts is turned. For a station whose model has a life of its own (figures that decorate a tree together); anything
 * simpler is better off with the scene's {@code player} block.
 *
 * <p>Registered for a station type with {@link com.pockyl.diegesis.api.client.DiegesisClient#registerPuppet}. Each client makes
 * one for every player it sees working there, and asks it for a pose every frame until it lets the model go. The scene's
 * {@code player} block still says whether the model is animated at all ({@code animation}) and whether its own player sees it
 * ({@code self}); everything else in it is the puppet's business.
 */
public interface ModelPuppet {
    /** Works the pose of this frame out into {@code pose}, which keeps what it was given the frame before. */
    void frame(Moment moment, PuppetPose pose);

    /** A piece of work for the model ({@code DiegesisClient.queueWork}): true takes it, and calls its {@code done} once. */
    default boolean work(ModelWork work) {
        return false;
    }

    /** Forgets a piece of work ({@code DiegesisClient.cancelWork}) and calls its {@code done} with null; false when it has not got it. */
    default boolean cancelWork(ModelWork work) {
        return false;
    }

    /** The model is the game's again, or its player is gone: work not done is given up here ({@code done} with null). */
    default void removed() {
    }

    /** Makes the puppet of a player who begins to work at the station at {@code station}. */
    @FunctionalInterface
    interface Factory {
        ModelPuppet create(BlockPos station, AbstractClientPlayer player);
    }

    /**
     * What a puppet goes by in a frame.
     *
     * @param station the station as its player sees it
     * @param seconds since the last frame
     * @param feet    where the player really stands
     * @param yaw     the way the player's body really faces, degrees
     * @param leaving the player has left the station: the model goes back to them and lets go ({@link PuppetPose#gone})
     * @param carried what the player has on the cursor; empty for nothing
     * @param pointed what the player works at, scene pixels; null for nothing
     * @param local   the player of this client
     */
    record Moment(StationView station, AbstractClientPlayer player, float seconds, Vec3 feet, float yaw, boolean leaving,
                  ItemStack carried, Vector3fc pointed, boolean local) {
    }
}
