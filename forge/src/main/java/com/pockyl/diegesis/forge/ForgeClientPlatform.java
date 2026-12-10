package com.pockyl.diegesis.forge;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;

import com.pockyl.diegesis.impl.network.Packets;
import com.pockyl.diegesis.platform.ClientPlatform;

public final class ForgeClientPlatform implements ClientPlatform {
    @Override
    public boolean serverHasChannel() {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        return connection != null && ForgeNetwork.present(connection.getConnection());
    }

    @Override
    public void sendToServer(Packets.ClientPacket packet) {
        if (serverHasChannel()) {
            ForgeNetwork.sendToServer(packet);
        }
    }

    @Override
    public BakedModel getModel(ResourceLocation id) {
        return Minecraft.getInstance().getModelManager().getModel(id);
    }

    @Override
    public BakedModel guiModel(BakedModel model, com.mojang.blaze3d.vertex.PoseStack poseStack) {
        return model.applyTransform(net.minecraft.world.item.ItemDisplayContext.GUI, poseStack, false);
    }

    @Override
    public BakedModel worldModel(BakedModel model) {
        // A separate-transforms model gives its base for no context: the thing itself, not an icon named for some contexts.
        return model.applyTransform(net.minecraft.world.item.ItemDisplayContext.NONE, new com.mojang.blaze3d.vertex.PoseStack(), false);
    }
}
