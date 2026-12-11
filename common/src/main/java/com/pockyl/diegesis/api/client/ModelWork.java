package com.pockyl.diegesis.api.client;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.function.Consumer;

/**
 * One piece of work a player's model does at a station, given by the station's own code on each client
 * ({@link DiegesisClient#queueWork}): the model takes {@link #item} in its working hand, walks round the station to the thing
 * ({@code player.walk.follow}), plays {@link #gesture} there, and at the gesture's touch ({@code touch} of the scene's gesture)
 * lets go of the item and calls {@link #done}. Several pieces queue up and are done one after another, quicker the more wait.
 *
 * <p>For work the players around should see done by the model itself (an ornament hung by the model's hand): the station's
 * code shows its result when {@link #done} is called, on each client by itself, so everyone sees it happen as their own client
 * draws the model.
 *
 * @param point    where the thing is, scene pixels
 * @param gesture  the scene's gesture the model plays at it; one the scene does not have is done on arrival
 * @param item     what the model carries there in its working hand; empty for nothing
 * @param distance how far (scene pixels) from the station's middle the model stands to do it, at a round station
 *                 ({@code walk.round}); 0: on the circle it stands on
 * @param done     called once, on the client thread: with where the hand is (world) at the touch, or with null when the
 *                 model does not get there (its player left the station, went out of sight, the station is gone). Never
 *                 kept back for good: the station's code can always show its result here
 */
public record ModelWork(Vector3fc point, String gesture, ItemStack item, float distance, Consumer<Vec3> done) {
    public ModelWork {
        point = new Vector3f(point);
        item = item.copy();
    }

    /** Work at {@code point} with {@code gesture}, nothing in the hand, from the circle the model stands on. */
    public static ModelWork at(Vector3fc point, String gesture, Consumer<Vec3> done) {
        return new ModelWork(point, gesture, ItemStack.EMPTY, 0.0F, done);
    }

    /** This work with {@code stack} carried there in the working hand. */
    public ModelWork carrying(ItemStack stack) {
        return new ModelWork(point, gesture, stack, distance, done);
    }

    /** This work done standing {@code pixels} from the station's middle. */
    public ModelWork from(float pixels) {
        return new ModelWork(point, gesture, item, pixels, done);
    }
}
