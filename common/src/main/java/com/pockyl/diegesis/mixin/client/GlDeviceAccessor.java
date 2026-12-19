package com.pockyl.diegesis.mixin.client;

import com.mojang.renderpearl.backend.opengl.GlStateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The OpenGL device's GL state record, package-private in plain Minecraft: since 26.4 the record is the device's own, no longer
 * static.
 */
@Mixin(targets = "com.mojang.renderpearl.backend.opengl.GlDevice")
public interface GlDeviceAccessor {
    @Accessor("stateManager")
    GlStateManager diegesis$stateManager();
}
