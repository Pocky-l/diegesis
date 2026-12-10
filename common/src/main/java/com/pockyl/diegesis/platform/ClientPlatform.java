package com.pockyl.diegesis.platform;

import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;

import com.pockyl.diegesis.impl.network.Packets;

/** What the client code needs from the mod loader; only loaded on clients. */
public interface ClientPlatform {
    ClientPlatform INSTANCE = Platform.load(ClientPlatform.class);

    /** Whether the server we are connected to has the library's channel. */
    boolean serverHasChannel();

    void sendToServer(Packets.ClientPacket packet);

    /** A model registered as an extra model (see {@code ModelRegistry}); the missing model when it is unknown. */
    BakedModel getModel(ResourceLocation id);

    /**
     * Applies a model's GUI transform to {@code poseStack} and gives the model to draw after it: on Forge a model can give another
     * one for the GUI (separate transforms), so the loader applies its own; this is vanilla's.
     */
    default BakedModel guiModel(BakedModel model, com.mojang.blaze3d.vertex.PoseStack poseStack) {
        model.getTransforms().getTransform(net.minecraft.world.item.ItemDisplayContext.GUI).apply(false, poseStack);
        return model;
    }

    /**
     * The model of an item as a thing in the world rather than as an icon: on NeoForge a model may name another one for some
     * contexts (separate transforms), as 3D item packs do to keep a flat picture in item frames and on the ground, and the
     * stations draw items in the item frame's context; this gives the base model, which is then drawn with its own transform.
     * Vanilla has one model for all contexts.
     */
    default BakedModel worldModel(BakedModel model) {
        return model;
    }
}
