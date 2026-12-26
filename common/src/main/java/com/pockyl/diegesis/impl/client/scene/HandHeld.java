package com.pockyl.diegesis.impl.client.scene;

import net.minecraft.client.resources.model.BakedModel;
import org.joml.Matrix4f;

/**
 * A painter that draws the very item the player holds, so that a held scene can leave the hand and go back into it exactly where the
 * game draws the item, as it does for a node that shows the held item itself.
 */
public interface HandHeld {
    /** Whether the scene flies by what is drawn here. */
    boolean fliesFromHand();

    /**
     * Where the item's model stands in the node: from blocks about the model's middle to the node's pixels. It does not follow what the
     * drawn thing does on its own (opening, turning a page), only how it is when it lies in the hand.
     */
    Matrix4f itemInNode(Matrix4f dest);

    /** The model with the item's place in the hand, which may be another than the one its slot shows; {@code usual} is that one. */
    BakedModel itemModel(BakedModel usual);
}
